package com.maru.upscaler

import android.graphics.Bitmap
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater

/**
 * เขียนไฟล์ PNG (RGB 8 บิต ไม่มีช่องอัลฟา เพราะภาพผลลัพธ์ทึบแสงเสมอ) ทีละแถว
 * ใช้หน่วยความจำเพิ่มแค่ไม่กี่ร้อย KB ไม่ว่าภาพจะใหญ่แค่ไหน
 * (Bitmap.compress ของระบบเตรียมข้อมูลทั้งภาพ ซึ่งกับภาพ x4 ขนาดใหญ่เสี่ยงหน่วยความจำไม่พอแล้วแอปปิดตัว)
 */
object PngWriter {

    private val SIGNATURE = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    )

    fun write(bitmap: Bitmap, out: OutputStream) {
        val w = bitmap.width
        val h = bitmap.height
        require(w > 0 && h > 0) { "empty bitmap" }

        out.write(SIGNATURE)

        val header = ByteArray(13)
        putInt(header, 0, w)
        putInt(header, 4, h)
        header[8] = 8   // bit depth
        header[9] = 2   // color type 2 = RGB
        header[10] = 0  // compression
        header[11] = 0  // filter method
        header[12] = 0  // no interlace
        writeChunk(out, "IHDR", header, header.size)

        val pixels = IntArray(w)
        val raw = ByteArray(w * 3)
        val line = ByteArray(1 + w * 3)
        val compressed = ByteArray(64 * 1024)
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION)
        try {
            for (y in 0 until h) {
                bitmap.getPixels(pixels, 0, w, 0, y, w, 1)
                var o = 0
                for (x in 0 until w) {
                    val p = pixels[x]
                    raw[o++] = (p shr 16).toByte()
                    raw[o++] = (p shr 8).toByte()
                    raw[o++] = p.toByte()
                }
                // ตัวกรอง Sub (ชนิด 1): ค่าแต่ละไบต์ลบด้วยไบต์ของพิกเซลก่อนหน้า ช่วยให้บีบอัดได้ดีขึ้นมาก
                line[0] = 1
                for (i in raw.indices) {
                    val left = if (i >= 3) raw[i - 3].toInt() else 0
                    line[1 + i] = (raw[i].toInt() - left).toByte()
                }
                deflater.setInput(line, 0, line.size)
                while (!deflater.needsInput()) {
                    val n = deflater.deflate(compressed)
                    if (n > 0) writeChunk(out, "IDAT", compressed, n)
                }
            }
            deflater.finish()
            while (!deflater.finished()) {
                val n = deflater.deflate(compressed)
                if (n > 0) writeChunk(out, "IDAT", compressed, n)
            }
        } finally {
            deflater.end()
        }
        writeChunk(out, "IEND", ByteArray(0), 0)
    }

    private fun writeChunk(out: OutputStream, type: String, data: ByteArray, length: Int) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        val lenBytes = ByteArray(4)
        putInt(lenBytes, 0, length)
        out.write(lenBytes)
        out.write(typeBytes)
        if (length > 0) out.write(data, 0, length)
        val crc = CRC32()
        crc.update(typeBytes)
        if (length > 0) crc.update(data, 0, length)
        val crcBytes = ByteArray(4)
        putInt(crcBytes, 0, crc.value.toInt())
        out.write(crcBytes)
    }

    private fun putInt(dst: ByteArray, offset: Int, value: Int) {
        dst[offset] = (value ushr 24).toByte()
        dst[offset + 1] = (value ushr 16).toByte()
        dst[offset + 2] = (value ushr 8).toByte()
        dst[offset + 3] = value.toByte()
    }
}
