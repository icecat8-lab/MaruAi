package com.maru.upscaler.beauty

import android.graphics.PointF
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * ปรับรูปทรงใบหน้า: หน้าเรียว (ดันขอบกรามเข้าหาแกนกลางใบหน้า) และตาโต (ขยายรอบตา)
 * ทั้งหมดเป็นการบิดภาพเฉพาะที่ ใช้เฉพาะบริเวณรอบจุดนั้น ไม่แตะส่วนอื่นของภาพ
 */
internal object Reshape {
    private const val SLIM_STRENGTH = 0.14f   // ระยะดันกรามเทียบกับระยะถึงแกนกลางที่ slim = 1
    private const val SLIM_RADIUS = 0.28f     // รัศมีของแต่ละจุดดัน เทียบกับความกว้างใบหน้า
    private const val EYE_RADIUS = 1.5f       // รัศมีขยายตา เทียบกับความกว้างตา
    private const val EYE_STRENGTH = 0.45f    // ระดับขยายตาสูงสุด

    fun apply(px: IntArray, w: Int, h: Int, faces: List<FaceGeo>, slim: Float, eyes: Float) {
        if (slim <= 0f && eyes <= 0f) return
        for (face in faces) {
            if (eyes > 0f) {
                enlargeEye(px, w, h, face.leftEye, eyes)
                enlargeEye(px, w, h, face.rightEye, eyes)
            }
            if (slim > 0f) slimFace(px, w, h, face.oval, slim)
        }
    }

    private fun enlargeEye(px: IntArray, w: Int, h: Int, pts: List<PointF>, amount: Float) {
        if (pts.size < 3) return
        var sx = 0f
        var sy = 0f
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        for (p in pts) {
            val x = p.x * w
            sx += x
            sy += p.y * h
            if (x < minX) minX = x
            if (x > maxX) maxX = x
        }
        val cx = sx / pts.size
        val cy = sy / pts.size
        val radius = (maxX - minX) * EYE_RADIUS
        if (radius < 4f) return
        magnify(px, w, h, cx, cy, radius, amount * EYE_STRENGTH)
    }

    private fun slimFace(px: IntArray, w: Int, h: Int, oval: List<PointF>, amount: Float) {
        if (oval.size < 8) return
        val hull = convexHull(oval.map { PointF(it.x * w, it.y * h) })
        if (hull.size < 6) return
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (p in hull) {
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }
        val faceW = maxX - minX
        val faceH = maxY - minY
        if (faceW < 20f || faceH < 20f) return
        val axisX = (minX + maxX) / 2f
        val midY = minY + faceH * 0.45f   // ระดับจมูก/ปาก: ดันเฉพาะกรามครึ่งล่าง
        val radius = faceW * SLIM_RADIUS

        // เลือกจุดบนขอบกรามให้ห่างกันพอ ไม่ให้การดันซ้อนกันจนเกินไป
        val minGap = radius * 0.5f
        val chosen = ArrayList<PointF>()
        for (p in hull) {
            if (p.y < midY) continue
            var ok = true
            for (c in chosen) {
                val dx = c.x - p.x
                val dy = c.y - p.y
                if (dx * dx + dy * dy < minGap * minGap) {
                    ok = false
                    break
                }
            }
            if (ok) chosen.add(p)
        }

        for (p in chosen) {
            val wy = ((p.y - midY) / (maxY - midY)).coerceIn(0f, 1f)
            val k = amount * SLIM_STRENGTH * (0.35f + 0.65f * wy)
            val mx = p.x + (axisX - p.x) * k
            warpLocal(px, w, h, p.x, p.y, mx, p.y, radius)
        }
    }

    /** ขยายรอบจุด (cx, cy) รัศมี r: ตรงกลางขยายมากที่สุด ลดลงจนเป็น 0 ที่ขอบวง */
    private fun magnify(px: IntArray, w: Int, h: Int, cx: Float, cy: Float, r: Float, amount: Float) {
        val x0 = max(0, floor(cx - r).toInt())
        val x1 = min(w - 1, ceil(cx + r).toInt())
        val y0 = max(0, floor(cy - r).toInt())
        val y1 = min(h - 1, ceil(cy + r).toInt())
        val rw = x1 - x0 + 1
        val rh = y1 - y0 + 1
        if (rw < 2 || rh < 2) return
        val region = copyRegion(px, w, x0, y0, rw, rh)
        val r2 = r * r
        for (y in y0..y1) {
            for (x in x0..x1) {
                val dx = x - cx
                val dy = y - cy
                val d2 = dx * dx + dy * dy
                if (d2 >= r2) continue
                val t = 1f - d2 / r2
                val scale = 1f - amount * t * t
                px[y * w + x] = bilinear(region, rw, rh, cx + dx * scale - x0, cy + dy * scale - y0)
            }
        }
    }

    /** ดันเนื้อภาพรอบ c ให้ไปอยู่ที่ m (Interactive Image Warping แบบ Gustafsson) */
    private fun warpLocal(
        px: IntArray, w: Int, h: Int,
        cx: Float, cy: Float, mx: Float, my: Float, r: Float
    ) {
        val x0 = max(0, floor(cx - r).toInt())
        val x1 = min(w - 1, ceil(cx + r).toInt())
        val y0 = max(0, floor(cy - r).toInt())
        val y1 = min(h - 1, ceil(cy + r).toInt())
        val rw = x1 - x0 + 1
        val rh = y1 - y0 + 1
        if (rw < 2 || rh < 2) return
        val region = copyRegion(px, w, x0, y0, rw, rh)
        val r2 = r * r
        val ux = mx - cx
        val uy = my - cy
        val mc2 = ux * ux + uy * uy
        if (mc2 < 0.0001f) return
        for (y in y0..y1) {
            for (x in x0..x1) {
                val dx = x - cx
                val dy = y - cy
                val d2 = dx * dx + dy * dy
                if (d2 >= r2) continue
                val a = r2 - d2
                val f = a / (a + mc2)
                val k = f * f
                px[y * w + x] = bilinear(region, rw, rh, x - k * ux - x0, y - k * uy - y0)
            }
        }
    }

    private fun copyRegion(px: IntArray, w: Int, x0: Int, y0: Int, rw: Int, rh: Int): IntArray {
        val region = IntArray(rw * rh)
        for (yy in 0 until rh) System.arraycopy(px, (y0 + yy) * w + x0, region, yy * rw, rw)
        return region
    }

    private fun bilinear(src: IntArray, w: Int, h: Int, fx: Float, fy: Float): Int {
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
            val v = top * (1f - ty) + bottom * ty
            val iv = if (v <= 0f) 0 else if (v >= 255f) 255 else (v + 0.5f).toInt()
            out = out or (iv shl shift)
            shift -= 8
        }
        return out
    }
}
