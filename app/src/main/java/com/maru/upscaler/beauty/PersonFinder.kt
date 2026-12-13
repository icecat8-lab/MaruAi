package com.maru.upscaler.beauty

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlin.math.floor
import kotlin.math.min

/** หน้ากากตัวคน: ค่า 0 (พื้นหลัง) .. 1 (ตัวคน) ความละเอียดต่ำ เรียกอ่านด้วยพิกัดสัดส่วน 0..1 ของภาพ */
class PersonMask(private val w: Int, private val h: Int, private val data: FloatArray) {

    /** กรอบตัวคน (สัดส่วน 0..1) เป็น [ซ้าย, บน, ขวา, ล่าง] หรือ null ถ้าไม่มี */
    fun bounds(threshold: Float = 0.5f): FloatArray? {
        var x0 = w
        var y0 = h
        var x1 = -1
        var y1 = -1
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (data[y * w + x] > threshold) {
                    if (x < x0) x0 = x
                    if (x > x1) x1 = x
                    if (y < y0) y0 = y
                    if (y > y1) y1 = y
                }
            }
        }
        if (x1 < 0) return null
        return floatArrayOf(x0.toFloat() / w, y0.toFloat() / h, (x1 + 1f) / w, (y1 + 1f) / h)
    }

    /** ขอบซ้าย-ขวาของตัวคนที่แถว ny (สัดส่วน 0..1) เป็น [ซ้าย, ขวา] หรือ null ถ้าแถวนั้นไม่มีตัวคน */
    fun rowExtent(ny: Float, threshold: Float = 0.5f): FloatArray? {
        val y = (ny * h).toInt().coerceIn(0, h - 1)
        var l = -1
        var r = -1
        for (x in 0 until w) {
            if (data[y * w + x] > threshold) {
                if (l < 0) l = x
                r = x
            }
        }
        if (l < 0) return null
        return floatArrayOf(l.toFloat() / w, (r + 1f) / w)
    }

    fun sample(nx: Float, ny: Float): Float {
        val fx = nx * w - 0.5f
        val fy = ny * h - 0.5f
        val x0 = floor(fx).toInt()
        val y0 = floor(fy).toInt()
        val tx = fx - x0
        val ty = fy - y0
        val xa = x0.coerceIn(0, w - 1)
        val xb = (x0 + 1).coerceIn(0, w - 1)
        val ya = y0.coerceIn(0, h - 1)
        val yb = (y0 + 1).coerceIn(0, h - 1)
        val top = data[ya * w + xa] * (1f - tx) + data[ya * w + xb] * tx
        val bottom = data[yb * w + xa] * (1f - tx) + data[yb * w + xb] * tx
        return top * (1f - ty) + bottom * ty
    }
}

/** แยกตัวคนออกจากพื้นหลังด้วย ML Kit Selfie Segmentation (ฝังโมเดลมากับแอป ทำงานในเครื่อง) */
object PersonFinder {

    /** คืน null ถ้าไม่พบตัวคนในภาพ (พื้นที่ตัวคนน้อยกว่า 2% ของภาพ) */
    suspend fun detect(bitmap: Bitmap): PersonMask? {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .enableRawSizeMask()
            .build()
        val segmenter = Segmentation.getClient(options)
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val mask = suspendCoroutine<SegmentationMask> { cont ->
                segmenter.process(image)
                    .addOnSuccessListener { result -> cont.resume(result) }
                    .addOnFailureListener { e -> cont.resumeWithException(e) }
            }
            val w = mask.width
            val h = mask.height
            if (w <= 0 || h <= 0) return null
            val floats = mask.buffer.order(ByteOrder.nativeOrder()).asFloatBuffer()
            val data = FloatArray(w * h)
            floats.get(data, 0, min(data.size, floats.remaining()))

            // ทำให้ขอบคมขึ้นเล็กน้อยแต่ยังนุ่ม (smoothstep ช่วง 0.3..0.7) และนับพื้นที่ตัวคน
            var foreground = 0
            for (i in data.indices) {
                val t = ((data[i] - 0.3f) / 0.4f).coerceIn(0f, 1f)
                val m = t * t * (3f - 2f * t)
                data[i] = m
                if (m > 0.5f) foreground++
            }
            if (foreground < data.size * 0.02f) return null
            return PersonMask(w, h, data)
        } finally {
            segmenter.close()
        }
    }
}
