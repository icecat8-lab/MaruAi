package com.maru.upscaler.beauty

import kotlin.math.floor

/** ฟังก์ชันพิกเซล ARGB ที่ใช้ร่วมกัน */
internal object Px {
    fun r(c: Int): Int = (c shr 16) and 0xFF
    fun g(c: Int): Int = (c shr 8) and 0xFF
    fun b(c: Int): Int = c and 0xFF

    fun clamp(v: Float): Int = if (v <= 0f) 0 else if (v >= 255f) 255 else (v + 0.5f).toInt()

    fun pack(r: Float, g: Float, b: Float): Int =
        (0xFF shl 24) or (clamp(r) shl 16) or (clamp(g) shl 8) or clamp(b)

    fun luma(c: Int): Float = 0.299f * r(c) + 0.587f * g(c) + 0.114f * b(c)

    fun smoothstep(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** สุ่มภาพย่อย (region) แบบ bilinear ที่พิกัดทศนิยม คลุมขอบ */
    fun bilinear(src: IntArray, w: Int, h: Int, fx: Float, fy: Float): Int {
        val x0 = floor(fx).toInt()
        val y0 = floor(fy).toInt()
        val tx = fx - x0
        val ty = fy - y0
        val xa = x0.coerceIn(0, w - 1)
        val xb = (x0 + 1).coerceIn(0, w - 1)
        val ya = y0.coerceIn(0, h - 1)
        val yb = (y0 + 1).coerceIn(0, h - 1)
        val c00 = src[ya * w + xa]
        val c10 = src[ya * w + xb]
        val c01 = src[yb * w + xa]
        val c11 = src[yb * w + xb]
        var out = 0xFF shl 24
        var shift = 16
        while (shift >= 0) {
            val v00 = ((c00 shr shift) and 0xFF).toFloat()
            val v10 = ((c10 shr shift) and 0xFF).toFloat()
            val v01 = ((c01 shr shift) and 0xFF).toFloat()
            val v11 = ((c11 shr shift) and 0xFF).toFloat()
            val top = v00 * (1f - tx) + v10 * tx
            val bottom = v01 * (1f - tx) + v11 * tx
            out = out or (clamp(top * (1f - ty) + bottom * ty) shl shift)
            shift -= 8
        }
        return out
    }

    /** สุ่มแถวพิกเซลเดียวแบบเส้นตรงที่ตำแหน่ง fx */
    fun bilinearRow(row: IntArray, w: Int, fx: Float): Int {
        val x0 = floor(fx).toInt()
        val t = fx - x0
        val a = row[x0.coerceIn(0, w - 1)]
        val b = row[(x0 + 1).coerceIn(0, w - 1)]
        var out = 0xFF shl 24
        var shift = 16
        while (shift >= 0) {
            val va = ((a shr shift) and 0xFF).toFloat()
            val vb = ((b shr shift) and 0xFF).toFloat()
            out = out or (clamp(va + (vb - va) * t) shl shift)
            shift -= 8
        }
        return out
    }
}
