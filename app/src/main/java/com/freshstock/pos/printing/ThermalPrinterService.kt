package com.freshstock.pos.printing

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import com.freshstock.pos.data.local.dao.ReportsDao
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

sealed class PrinterTarget {
    data class BluetoothMac(val macAddress: String) : PrinterTarget()
    data class LanTcp(val host: String, val port: Int = 9100) : PrinterTarget()
    data class UsbDeviceTarget(val vendorId: Int, val productId: Int) : PrinterTarget()
}

@Singleton
class ThermalPrinterService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reportsDao: ReportsDao
) {
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    suspend fun flushPrintQueue(target: PrinterTarget): Int {
        val pending = reportsDao.getPendingOrFailedPrintJobs()
        var printedCount = 0
        for (job in pending) {
            val result = sendBytes(target, job.escposPayload)
            if (result.isSuccess) {
                reportsDao.updatePrintJobStatus(job.id, "PRINTED", null)
                printedCount++
            } else {
                reportsDao.updatePrintJobStatus(
                    job.id,
                    "FAILED",
                    result.exceptionOrNull()?.message ?: "Printer unreachable"
                )
                break
            }
        }
        return printedCount
    }

    suspend fun sendBytes(target: PrinterTarget, payload: ByteArray): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (target) {
                    is PrinterTarget.BluetoothMac -> sendOverBluetooth(target.macAddress, payload)
                    is PrinterTarget.LanTcp -> sendOverTcp(target.host, target.port, payload)
                    is PrinterTarget.UsbDeviceTarget -> sendOverUsb(target.vendorId, target.productId, payload)
                }
            }
        }

    @SuppressLint("MissingPermission")
    private fun sendOverBluetooth(macAddress: String, payload: ByteArray) {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter = manager.adapter ?: error("Bluetooth adapter unavailable")
        val device = adapter.getRemoteDevice(macAddress)
        adapter.cancelDiscovery()
        device.createRfcommSocketToServiceRecord(sppUuid).use { socket ->
            socket.connect()
            socket.outputStream.use { out ->
                out.write(payload)
                out.flush()
            }
        }
    }

    private fun sendOverTcp(host: String, port: Int, payload: ByteArray) {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), 4000)
            socket.getOutputStream().use { out ->
                out.write(payload)
                out.flush()
            }
        }
    }

    private fun sendOverUsb(vendorId: Int, productId: Int, payload: ByteArray) {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        val device: UsbDevice = usbManager.deviceList.values.firstOrNull {
            it.vendorId == vendorId && it.productId == productId
        } ?: error("USB thermal printer not connected")

        require(usbManager.hasPermission(device)) { "USB printer permission not granted" }
        val intf = device.getInterface(0)
        val endpoint = (0 until intf.endpointCount)
            .map { intf.getEndpoint(it) }
            .firstOrNull {
                it.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                    it.direction == UsbConstants.USB_DIR_OUT
            } ?: error("No bulk OUT endpoint on USB printer")

        val conn = usbManager.openDevice(device) ?: error("Could not open USB printer")
        try {
            conn.claimInterface(intf, true)
            val transferred = conn.bulkTransfer(endpoint, payload, payload.size, 5000)
            require(transferred >= 0) { "USB bulkTransfer failed" }
        } finally {
            conn.releaseInterface(intf)
            conn.close()
        }
    }
}
