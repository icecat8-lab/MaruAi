package com.maru.upscaler.beauty

import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * ปรับรูปทรงใบหน้า: หน้าเรียว (ดันขอบกรามเข้าหาแกนกลางใบหน้า) และตาโต (ขยายรอบตา)
 * ทั้งหมดเป็นการบิดภาพเฉพาะที่ ใช้เฉพาะบริเวณรอบจุดนั้น ไม่แตะส่วนอื่นของภาพ
 */
internal object Reshape {
    private const val SLIM_MAX_SHIFT = 0.07f // ระยะที่ขอบกรามถูกดึงเข้า (ต่อข้าง) เทียบความกว้างหน้า ที่ slim = 1
    private const val EYE_RADIUS = 1.5f       // รัศมีขยายตา เทียบกับความกว้างตา
    private const val EYE_STRENGTH = 0.30f    // ระดับขยายตาสูงสุด (ไม่ให้เกินจนดูปลอม)

    fun apply(px: IntArray, w: Int, h: Int, faces: List<FaceGeo>, slim: Float, eyes: Float, skin: SkinStage? = null) {
        if (slim <= 0f && eyes <= 0f) return
        for (face in faces) {
            if (eyes > 0f) {
                enlargeEye(px, w, h, face.leftEye, eyes)
                enlargeEye(px, w, h, face.rightEye, eyes)
            }
            if (slim > 0f) slimFace(px, w, h, face.oval, slim, skin)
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

    private fun slimFace(px: IntArray, w: Int, h: Int, oval: List<PointF>, amount: Float, skin: SkinStage?) {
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
        val midY = minY + faceH * 0.45f              // ระดับจมูก/ปาก: เริ่มเรียวจากตรงนี้ลงไป
        val maxShift = faceW * SLIM_MAX_SHIFT * amount

        val x0 = max(0, floor(minX - faceW * 0.45f).toInt())
        val x1 = min(w - 1, ceil(maxX + faceW * 0.45f).toInt())
        val y0 = max(0, floor(midY).toInt())
        val y1 = min(h - 1, ceil(maxY).toInt())
        val rw = x1 - x0 + 1
        val rh = y1 - y0 + 1
        if (rw < 2 || rh < 2) return
        val region = copyRegion(px, w, x0, y0, rw, rh)
        val ext = FloatArray(2)

        // บีบเข้าหาแกนกลางใบหน้าแบบต่อเนื่องทั้งแนวกราม (ไม่ใช่ดันทีละจุด) จึงไม่เป็นก้อนหรือเป็นคลื่น:
        // แต่ละแถวหาขอบซ้าย-ขวาของใบหน้า แกนกลางของแถวนั้นคือจุดกึ่งกลาง (รองรับใบหน้าเอียง)
        // ยิ่งใกล้ขอบหน้าเนื้อภาพยิ่งถูกดึงเข้า ส่วนนอกขอบหน้าค่อยๆ ลดจนเป็น 0 ไม่ให้ภาพฉีก
        for (y in y0..y1) {
            if (!rowExtent(hull, y + 0.5f, ext)) continue
            val axis = (ext[0] + ext[1]) / 2f
            val half = (ext[1] - ext[0]) / 2f
            if (half < 4f) continue
            val t = (y - midY) / (maxY - midY)
            // มากสุดช่วงมุมกราม แล้วลดลงจนหายที่ปลายคาง
            val v = smoothstep(0f, 0.45f, t) * (1f - smoothstep(0.8f, 1.05f, t))
            if (v <= 0f) continue
            for (x in x0..x1) {
                val dx = x - axis
                val u = abs(dx) / half
                // นอกขอบหน้าลดลงเร็ว (ไม่ลากผม/มือ/พื้นหลังข้างหน้า) และคูณน้ำหนักผิวของพิกเซลนั้น:
                // เฉพาะผิวหน้าเท่านั้นที่ขยับ ส่วนผมที่ทับหน้าหรือพาดข้างแก้มอยู่กับที่
                val g = if (u <= 1f) smoothstep(0.55f, 1f, u) else 1f - smoothstep(1f, 1.12f, u)
                if (g <= 0f) continue
                val skinW = if (skin != null) skin.slimWeightAt((x + 0.5f) / w, (y + 0.5f) / h) else 1f
                if (skinW <= 0.02f) continue
                val s0 = maxShift * v * g * skinW * (if (dx >= 0f) 1f else -1f)
                // ถ้าจุดต้นทางที่จะดึงมาเป็นผมสีเข้ม ไม่ดึงมา (ไม่ให้ผมเลื้อยทับหน้า) ถ้าเป็นพื้นหลังสว่างดึงตามปกติ
                val srcLum = if (skin != null) skin.lumFactorAt((x + s0 + 0.5f) / w, (y + 0.5f) / h) else 1f
                val shift = s0 * srcLum
                px[y * w + x] = bilinear(region, rw, rh, x + shift - x0, (y - y0).toFloat())
            }
        }
    }

    /** หาขอบซ้าย-ขวาของรูปหลายเหลี่ยมนูนที่แถว y คืน false ถ้าแถวนั้นไม่ตัดรูป */
    private fun rowExtent(hull: List<PointF>, y: Float, out: FloatArray): Boolean {
        var lo = Float.MAX_VALUE
        var hi = -Float.MAX_VALUE
        var found = false
        val n = hull.size
        for (i in 0 until n) {
            val a = hull[i]
            val b = hull[(i + 1) % n]
            if ((a.y <= y && y < b.y) || (b.y <= y && y < a.y)) {
                val t = (y - a.y) / (b.y - a.y)
                val x = a.x + t * (b.x - a.x)
                if (x < lo) lo = x
                if (x > hi) hi = x
                found = true
            }
        }
        if (!found || hi - lo < 1f) return false
        out[0] = lo
        out[1] = hi
        return true
    }

    private fun smoothstep(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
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
