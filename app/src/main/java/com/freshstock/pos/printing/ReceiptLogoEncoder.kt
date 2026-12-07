package com.freshstock.pos.printing

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Encodes an uploaded company logo image file into monochrome ESC/POS GS v 0 raster bytes.
 */
object ReceiptLogoEncoder {
    fun encodeEscPosLogo(logoPath: String, printerWidthMm: Int = 58): ByteArray? {
        if (logoPath.isBlank()) return null
        val file = File(logoPath)
        if (!file.exists() || !file.isFile) return null

        val original = BitmapFactory.decodeFile(file.absolutePath) ?: return null
        val maxTargetWidth = if (printerWidthMm >= 80) 320 else 224
        val maxTargetHeight = 140
        val scale = min(
            maxTargetWidth.toFloat() / original.width.coerceAtLeast(1),
            maxTargetHeight.toFloat() / original.height.coerceAtLeast(1)
        ).coerceAtMost(1f)

        val rawW = (original.width * scale).roundToInt().coerceAtLeast(8)
        val widthPx = ((rawW + 7) / 8) * 8
        val heightPx = (original.height * scale).roundToInt().coerceAtLeast(8)

        val scaled = if (widthPx == original.width && heightPx == original.height) {
            original
        } else {
            Bitmap.createScaledBitmap(original, widthPx, heightPx, true).also {
                if (it != original) original.recycle()
            }
        }

        val widthBytes = widthPx / 8
        val out = ByteArrayOutputStream(8 + widthBytes * heightPx)
        // GS v 0 m xL xH yL yH (raster bit image, normal density m = 0)
        out.write(0x1D)
        out.write(0x76)
        out.write(0x30)
        out.write(0x00)
        out.write(widthBytes and 0xFF)
        out.write((widthBytes shr 8) and 0xFF)
        out.write(heightPx and 0xFF)
        out.write((heightPx shr 8) and 0xFF)

        val rowPixels = IntArray(widthPx)
        for (y in 0 until heightPx) {
            scaled.getPixels(rowPixels, 0, widthPx, 0, y, widthPx, 1)
            for (byteIdx in 0 until widthBytes) {
                var b = 0
                for (bit in 0 until 8) {
                    val pixel = rowPixels[byteIdx * 8 + bit]
                    val alpha = Color.alpha(pixel)
                    if (alpha >= 96) {
                        val r = Color.red(pixel)
                        val g = Color.green(pixel)
                        val bl = Color.blue(pixel)
                        val lum = (0.299 * r + 0.587 * g + 0.114 * bl)
                        if (lum < 165.0) {
                            b = b or (1 shl (7 - bit))
                        }
                    }
                }
                out.write(b)
            }
        }
        scaled.recycle()
        return out.toByteArray()
    }
}
