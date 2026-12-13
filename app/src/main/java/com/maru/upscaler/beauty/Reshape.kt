package com.maru.upscaler.beauty

import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * ปรับรูปทรงใบหน้า ทั้งหมดเป็นการบิดภาพเฉพาะที่ ใช้เฉพาะบริเวณรอบจุดนั้น ไม่แตะส่วนอื่นของภาพ
 * - หน้าเรียว/คางเรียว: บีบแนวกรามเข้าหาแกนกลางต่อเนื่อง (เฉพาะผิวหน้าขยับ ผมกับมือนอกหน้าอยู่กับที่)
 * - ตาโต, ริมฝีปาก, แก้ม/หน้าผากอิ่ม: ขยาย/ย่อรอบจุดแบบไล่ระดับ
 * - จมูก: บีบด้านข้างเข้าหาสันจมูก
 */
internal object Reshape {
    private const val SLIM_MAX_SHIFT = 0.07f // ระยะที่ขอบกรามถูกดึงเข้า (ต่อข้าง) เทียบความกว้างหน้า ที่ slim = 1
    private const val CHIN_MAX_SHIFT = 0.06f
    private const val EYE_RADIUS = 1.5f       // รัศมีขยายตา เทียบกับความกว้างตา
    private const val EYE_STRENGTH = 0.30f    // ระดับขยายตาสูงสุด (ไม่ให้เกินจนดูปลอม)

    fun apply(px: IntArray, w: Int, h: Int, faces: List<FaceGeo>, p: BeautyParams, skin: SkinStage?) {
        val any = p.slim > 0f || p.vChin > 0f || p.eyes > 0f || p.nose > 0f || p.lips != 0f ||
            p.plumpCheek > 0f || p.plumpForehead > 0f
        if (!any) return
        for (face in faces) {
            val m = FaceMetrics(face, w, h)
            if (!m.valid || m.faceW < 20f || m.faceH < 20f) continue
            if (p.eyes > 0f) for (e in m.eyes) magnify(px, w, h, e.cx, e.cy, e.width * EYE_RADIUS, p.eyes * EYE_STRENGTH)
            if (p.plumpCheek > 0f) for (c in m.cheeks) magnify(px, w, h, c.x, c.y, m.faceW * 0.27f, p.plumpCheek * 0.20f)
            if (p.plumpForehead > 0f) magnify(px, w, h, m.axisX, m.minY + m.faceH * 0.20f, m.faceW * 0.36f, p.plumpForehead * 0.18f)
            if (p.lips != 0f && m.hasMouth) magnify(px, w, h, m.mouthCx, m.mouthCy, m.mouthW * 0.75f, p.lips * 0.25f)
            if (p.nose > 0f && m.hasNose) {
                squeezeX(px, w, h, m.noseCx, (m.noseTopY + m.noseBottomY) / 2f, m.noseW * 1.3f, m.faceH * 0.11f, p.nose * 0.22f)
            }
            if (p.slim > 0f) {
                squeezeJaw(px, w, h, m, p.slim, SLIM_MAX_SHIFT, skin) { t ->
                    smoothstep(0f, 0.45f, t) * (1f - smoothstep(0.8f, 1.05f, t))
                }
            }
            if (p.vChin > 0f) {
                squeezeJaw(px, w, h, m, p.vChin, CHIN_MAX_SHIFT, skin) { t ->
                    smoothstep(0.55f, 0.85f, t) * (1f - smoothstep(0.98f, 1.1f, t))
                }
            }
        }
    }

    /**
     * บีบเข้าหาแกนกลางใบหน้าแบบต่อเนื่องทั้งแนวกราม (ไม่ใช่ดันทีละจุด) จึงไม่เป็นก้อนหรือเป็นคลื่น:
     * แต่ละแถวหาขอบซ้าย-ขวาของใบหน้า แกนกลางของแถวนั้นคือจุดกึ่งกลาง (รองรับใบหน้าเอียง)
     * ยิ่งใกล้ขอบหน้าเนื้อภาพยิ่งถูกดึงเข้า ส่วนนอกขอบหน้าลดลงเร็วจนเป็น 0 ไม่ให้ภาพฉีก
     * เฉพาะผิวหน้าเท่านั้นที่ขยับ (น้ำหนักผิวต่อพิกเซล) ผมที่ทับหน้าหรือพาดข้างแก้มและของที่ไม่ใช่ผิวอยู่กับที่
     */
    private fun squeezeJaw(
        px: IntArray, w: Int, h: Int, m: FaceMetrics,
        amount: Float, maxFrac: Float, skin: SkinStage?, profile: (Float) -> Float
    ) {
        val hull = convexHull(m.oval)
        if (hull.size < 6) return
        val midY = m.minY + m.faceH * 0.45f
        val maxShift = m.faceW * maxFrac * amount
        val x0 = max(0, floor(m.minX - m.faceW * 0.45f).toInt())
        val x1 = min(w - 1, ceil(m.maxX + m.faceW * 0.45f).toInt())
        val y0 = max(0, floor(midY).toInt())
        val y1 = min(h - 1, ceil(m.maxY).toInt())
        val rw = x1 - x0 + 1
        val rh = y1 - y0 + 1
        if (rw < 2 || rh < 2) return
        val region = copyRegion(px, w, x0, y0, rw, rh)
        val ext = FloatArray(2)

        for (y in y0..y1) {
            if (!rowExtent(hull, y + 0.5f, ext)) continue
            val axis = (ext[0] + ext[1]) / 2f
            val half = (ext[1] - ext[0]) / 2f
            if (half < 4f) continue
            val t = (y - midY) / (m.maxY - midY)
            val v = profile(t)
            if (v <= 0f) continue
            for (x in x0..x1) {
                val dx = x - axis
                val u = abs(dx) / half
                val g = if (u <= 1f) smoothstep(0.55f, 1f, u) else 1f - smoothstep(1f, 1.12f, u)
                if (g <= 0f) continue
                val skinW = if (skin != null) skin.slimWeightAt((x + 0.5f) / w, (y + 0.5f) / h) else 1f
                if (skinW <= 0.02f) continue
                val s0 = maxShift * v * g * skinW * (if (dx >= 0f) 1f else -1f)
                // ถ้าจุดต้นทางที่จะดึงมาเป็นผมสีเข้ม ไม่ดึงมา (ไม่ให้ผมเลื้อยทับหน้า) ถ้าเป็นพื้นหลังสว่างดึงตามปกติ
                val srcLum = if (skin != null) skin.lumFactorAt((x + s0 + 0.5f) / w, (y + 0.5f) / h) else 1f
                val shift = s0 * srcLum
                px[y * w + x] = Px.bilinear(region, rw, rh, x + shift - x0, (y - y0).toFloat())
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

    private fun smoothstep(a: Float, b: Float, x: Float): Float = Px.smoothstep(a, b, x)

    /** ขยาย (amount > 0) หรือย่อ (amount < 0) รอบจุด (cx, cy) รัศมี r: ตรงกลางมากที่สุด ลดลงจนเป็น 0 ที่ขอบวง */
    private fun magnify(px: IntArray, w: Int, h: Int, cx: Float, cy: Float, r: Float, amount: Float) {
        if (r < 4f || amount == 0f) return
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
                px[y * w + x] = Px.bilinear(region, rw, rh, cx + dx * scale - x0, cy + dy * scale - y0)
            }
        }
    }

    /** บีบแนวนอนเข้าหาจุดกึ่งกลางภายในวงรี (rx, ry): ใช้ทำจมูกเล็กลง */
    private fun squeezeX(px: IntArray, w: Int, h: Int, cx: Float, cy: Float, rx: Float, ry: Float, amount: Float) {
        if (rx < 4f || ry < 4f || amount <= 0f) return
        val x0 = max(0, floor(cx - rx).toInt())
        val x1 = min(w - 1, ceil(cx + rx).toInt())
        val y0 = max(0, floor(cy - ry).toInt())
        val y1 = min(h - 1, ceil(cy + ry).toInt())
        val rw = x1 - x0 + 1
        val rh = y1 - y0 + 1
        if (rw < 2 || rh < 2) return
        val region = copyRegion(px, w, x0, y0, rw, rh)
        for (y in y0..y1) {
            for (x in x0..x1) {
                val nx = (x - cx) / rx
                val ny = (y - cy) / ry
                val d2 = nx * nx + ny * ny
                if (d2 >= 1f) continue
                val t = 1f - d2
                val scale = 1f + amount * t * t
                px[y * w + x] = Px.bilinear(region, rw, rh, cx + (x - cx) * scale - x0, (y - y0).toFloat())
            }
        }
    }

    private fun copyRegion(px: IntArray, w: Int, x0: Int, y0: Int, rw: Int, rh: Int): IntArray {
        val region = IntArray(rw * rh)
        for (yy in 0 until rh) System.arraycopy(px, (y0 + yy) * w + x0, region, yy * rw, rw)
        return region
    }
}
