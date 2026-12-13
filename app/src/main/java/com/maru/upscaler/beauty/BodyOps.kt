package com.maru.upscaler.beauty

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * สัดส่วนร่างกายแบบง่าย อาศัยกรอบตัวคนจากหน้ากากแยกตัวคน (ไม่มีการตรวจท่าทาง จึงใช้สัดส่วนโดยประมาณ)
 * - ขายาว: ยืดช่วงสะโพกถึงเข่าในแนวตั้ง ส่วนล่างสุดถูกบีบเล็กน้อยให้ภาพขนาดเท่าเดิม
 * - ตัวเพรียว: บีบลำตัวช่วงอกถึงสะโพกเข้าหากึ่งกลางตัว
 */
internal object BodyOps {

    fun apply(px: IntArray, w: Int, h: Int, person: PersonMask?, legs: Float, slim: Float) {
        if (person == null || (legs <= 0f && slim <= 0f)) return
        val box = person.bounds() ?: return
        // เพรียวก่อน แล้วยืดขา (ขายาวไม่กระทบแถวช่วงลำตัวที่บีบ)
        if (slim > 0f) slimBody(px, w, h, person, box, slim)
        if (legs > 0f) stretchLegs(px, w, h, box, legs)
    }

    private fun stretchLegs(px: IntArray, w: Int, h: Int, box: FloatArray, amount: Float) {
        val bx0 = box[0] * w
        val by0 = box[1] * h
        val bx1 = box[2] * w
        val by1 = box[3] * h
        val ph = by1 - by0
        val pw = bx1 - bx0
        if (ph < 60f || pw < 20f) return
        val a = by0 + 0.52f * ph
        val b = by0 + 0.80f * ph
        val hb = (h - 1).toFloat()
        var s = 1f + 0.20f * amount
        val maxS = (hb - 8f - a) / (b - a)
        if (s > maxS) s = maxS
        if (s <= 1.001f) return
        val bandEnd = a + (b - a) * s
        val c = (hb - b) / (hb - bandEnd)
        val margin = max(4f, pw * 0.12f)
        val xs0 = max(0, floor(bx0 - margin).toInt())
        val xs1 = min(w - 1, ceil(bx1 + margin).toInt())
        val ys0 = max(0, floor(a).toInt())
        val ys1 = h - 1
        val rw = xs1 - xs0 + 1
        val rh = ys1 - ys0 + 1
        if (rw < 2 || rh < 2) return
        val region = IntArray(rw * rh)
        for (yy in 0 until rh) System.arraycopy(px, (ys0 + yy) * w + xs0, region, yy * rw, rw)
        for (y in ys0..ys1) {
            val ySrcFull = if (y < bandEnd) a + (y - a) / s else b + (y - bandEnd) * c
            for (x in xs0..xs1) {
                val edge = min(x - xs0, xs1 - x).toFloat()
                val fx = Px.smoothstep(0f, margin, edge)
                val ySrc = y + (ySrcFull - y) * fx
                px[y * w + x] = Px.bilinear(region, rw, rh, (x - xs0).toFloat(), ySrc - ys0)
            }
        }
    }

    private fun slimBody(px: IntArray, w: Int, h: Int, person: PersonMask, box: FloatArray, amount: Float) {
        val by0 = box[1] * h
        val ph = (box[3] - box[1]) * h
        if (ph < 60f) return
        val ya = by0 + 0.22f * ph
        val yb = by0 + 0.70f * ph
        val y0 = max(0, floor(ya).toInt())
        val y1 = min(h - 1, ceil(yb).toInt())
        val rowBuf = IntArray(w)
        for (y in y0..y1) {
            val ext = person.rowExtent((y + 0.5f) / h) ?: continue
            val l = ext[0] * w
            val r = ext[1] * w
            val half = (r - l) / 2f
            if (half < 12f) continue
            val cx = (l + r) / 2f
            val t = (y - ya) / (yb - ya)
            val v = Px.smoothstep(0f, 0.25f, t) * (1f - Px.smoothstep(0.75f, 1f, t))
            if (v <= 0f) continue
            val maxShift = half * 0.14f * amount
            val xs0 = max(0, floor(l - half * 0.2f).toInt())
            val xs1 = min(w - 1, ceil(r + half * 0.2f).toInt())
            System.arraycopy(px, y * w, rowBuf, 0, w)
            for (x in xs0..xs1) {
                val dx = x - cx
                val u = abs(dx) / half
                val g = if (u <= 1f) Px.smoothstep(0.5f, 1f, u) else 1f - Px.smoothstep(1f, 1.12f, u)
                if (g <= 0f) continue
                val mk = Px.smoothstep(0.15f, 0.5f, person.sample((x + 0.5f) / w, (y + 0.5f) / h))
                if (mk <= 0.01f) continue
                val shift = maxShift * v * g * mk * (if (dx >= 0f) 1f else -1f)
                px[y * w + x] = Px.bilinearRow(rowBuf, w, x + shift)
            }
        }
    }
}
