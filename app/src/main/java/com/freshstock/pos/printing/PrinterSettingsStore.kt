package com.freshstock.pos.printing

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

enum class PrinterTransportType {
    BLUETOOTH,
    LAN_TCP,
    USB_OTG
}

data class PrinterSettings(
    val transportType: PrinterTransportType = PrinterTransportType.BLUETOOTH,
    val bluetoothMac: String = "",
    val bluetoothName: String = "",
    val lanHost: String = "192.168.1.200",
    val lanPort: Int = 9100,
    val usbVendorId: Int = 0,
    val usbProductId: Int = 0,
    val paperWidthMm: Int = 58
) {
    fun toPrinterTargetOrNull(): PrinterTarget? = when (transportType) {
        PrinterTransportType.BLUETOOTH ->
            bluetoothMac.takeIf { it.isNotBlank() }?.let { PrinterTarget.BluetoothMac(it) }
        PrinterTransportType.LAN_TCP ->
            lanHost.takeIf { it.isNotBlank() }?.let { PrinterTarget.LanTcp(it, lanPort) }
        PrinterTransportType.USB_OTG ->
            if (usbVendorId != 0 && usbProductId != 0) PrinterTarget.UsbDeviceTarget(usbVendorId, usbProductId) else null
    }

    fun targetSummary(): String = when (transportType) {
        PrinterTransportType.BLUETOOTH ->
            if (bluetoothMac.isNotBlank()) "BT: ${bluetoothName.ifBlank { "Printer" }} ($bluetoothMac)" else "Bluetooth (Not paired)"
        PrinterTransportType.LAN_TCP -> "LAN TCP: $lanHost:$lanPort"
        PrinterTransportType.USB_OTG ->
            if (usbVendorId != 0 && usbProductId != 0) "USB VID=$usbVendorId PID=$usbProductId" else "USB OTG (Not configured)"
    }
}

data class PrinterProfile(
    val id: String,
    val name: String,
    val settings: PrinterSettings,
    val isDefault: Boolean = false
)

@Singleton
class PrinterSettingsStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.getSharedPreferences("freshstock_printer_prefs", Context.MODE_PRIVATE)

    fun load(): PrinterSettings {
        val typeName = prefs.getString("transport_type", PrinterTransportType.BLUETOOTH.name)!!
        val transport = runCatching { PrinterTransportType.valueOf(typeName) }
            .getOrDefault(PrinterTransportType.BLUETOOTH)
        return PrinterSettings(
            transportType = transport,
            bluetoothMac = prefs.getString("bt_mac", "") ?: "",
            bluetoothName = prefs.getString("bt_name", "") ?: "",
            lanHost = prefs.getString("lan_host", "192.168.1.200") ?: "192.168.1.200",
            lanPort = prefs.getInt("lan_port", 9100),
            usbVendorId = prefs.getInt("usb_vid", 0),
            usbProductId = prefs.getInt("usb_pid", 0),
            paperWidthMm = prefs.getInt("paper_width_mm", 58)
        )
    }

    fun save(settings: PrinterSettings) {
        prefs.edit()
            .putString("transport_type", settings.transportType.name)
            .putString("bt_mac", settings.bluetoothMac)
            .putString("bt_name", settings.bluetoothName)
            .putString("lan_host", settings.lanHost)
            .putInt("lan_port", settings.lanPort)
            .putInt("usb_vid", settings.usbVendorId)
            .putInt("usb_pid", settings.usbProductId)
            .putInt("paper_width_mm", settings.paperWidthMm)
            .apply()
    }

    fun loadProfiles(): List<PrinterProfile> {
        val raw = prefs.getString("printer_profiles_json", null)
        if (!raw.isNullOrBlank()) {
            val parsed = runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { idx ->
                    val o = arr.getJSONObject(idx)
                    val t = runCatching { PrinterTransportType.valueOf(o.optString("transportType", "BLUETOOTH")) }
                        .getOrDefault(PrinterTransportType.BLUETOOTH)
                    PrinterProfile(
                        id = o.optString("id", "printer-${idx + 1}"),
                        name = o.optString("name", "Counter Printer ${idx + 1}"),
                        settings = PrinterSettings(
                            transportType = t,
                            bluetoothMac = o.optString("bluetoothMac", ""),
                            bluetoothName = o.optString("bluetoothName", ""),
                            lanHost = o.optString("lanHost", "192.168.1.200"),
                            lanPort = o.optInt("lanPort", 9100),
                            usbVendorId = o.optInt("usbVendorId", 0),
                            usbProductId = o.optInt("usbProductId", 0),
                            paperWidthMm = o.optInt("paperWidthMm", 58)
                        ),
                        isDefault = o.optBoolean("isDefault", false)
                    )
                }
            }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                return if (parsed.any { it.isDefault }) parsed else parsed.mapIndexed { i, p -> p.copy(isDefault = i == 0) }
            }
        }
        val legacy = load()
        return listOf(
            PrinterProfile(
                id = "printer-default-1",
                name = "Primary Receipt Printer",
                settings = legacy,
                isDefault = true
            )
        )
    }

    fun saveProfiles(profiles: List<PrinterProfile>) {
        if (profiles.isEmpty()) return
        val normalized = if (profiles.any { it.isDefault }) {
            var seenDefault = false
            profiles.map {
                if (it.isDefault && !seenDefault) {
                    seenDefault = true
                    it
                } else {
                    it.copy(isDefault = false)
                }
            }
        } else {
            profiles.mapIndexed { i, p -> p.copy(isDefault = i == 0) }
        }
        val arr = JSONArray()
        normalized.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("transportType", p.settings.transportType.name)
                    .put("bluetoothMac", p.settings.bluetoothMac)
                    .put("bluetoothName", p.settings.bluetoothName)
                    .put("lanHost", p.settings.lanHost)
                    .put("lanPort", p.settings.lanPort)
                    .put("usbVendorId", p.settings.usbVendorId)
                    .put("usbProductId", p.settings.usbProductId)
                    .put("paperWidthMm", p.settings.paperWidthMm)
                    .put("isDefault", p.isDefault)
            )
        }
        prefs.edit().putString("printer_profiles_json", arr.toString()).apply()
        normalized.firstOrNull { it.isDefault }?.let { save(it.settings) }
    }
}
