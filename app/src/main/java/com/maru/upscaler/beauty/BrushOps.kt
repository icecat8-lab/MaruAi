package com.maru.upscaler.beauty

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * แปรงรีทัช: ผู้ใช้ปาดที่ภาพ แต่ละจุดตามเส้นเป็น "หนึ่งแตะ" ที่มีขอบนุ่ม
 * - ลบจุด: เติมจากสีเฉลี่ยของวงแหวนรอบจุด (สิว ไฝ ฝุ่น หายไปกลืนกับผิวรอบข้าง)
 * - ปัดเนียน: ผสมกับค่าเฉลี่ยของบริเวณใกล้เคียง ปาดซ้ำยิ่งเนียน
 * - ปัดขาว: ยกความสว่างทีละน้อย ปาดซ้ำยิ่งขาว
 */
internal object BrushOps {

    fun apply(px: IntArray, w: Int, h: Int, strokes: List<BrushStroke>) {
        for (s in strokes) {
            val r = max(3f, s.radius * w)
            val spacing = max(2f, r * 0.35f)
            var lastX = Float.NaN
            var lastY = Float.NaN
            for (pt in s.points) {
                val x = pt.x * w
                val y = pt.y * h
                if (!lastX.isNaN() && hypot(x - lastX, y - lastY) < spacing) continue
                dab(px, w, h, s.kind, x, y, r)
                lastX = x
                lastY = y
            }
        }
    }

    private fun dab(px: IntArray, w: Int, h: Int, kind: Int, cx: Float, cy: Float, r: Float) {
        val x0 = max(0, (cx - r).toInt())
        val x1 = minOf(w - 1, (cx + r).toInt() + 1)
        val y0 = max(0, (cy - r).toInt())
        val y1 = minOf(h - 1, (cy + r).toInt() + 1)
        if (x1 <= x0 || y1 <= y0) return

        var tr = 0f
        var tg = 0f
        var tb = 0f
        if (kind == 0 || kind == 1) {
            // สุ่มสีรอบวงแหวน (kind 0: วงนอก 1.5r, kind 1: วงใน 0.6r) หาค่าเฉลี่ยเป็นสีเป้าหมาย
            val ringR = if (kind == 0) r * 1.5f else r * 0.6f
            var n = 0
            for (i in 0 until 16) {
                val a = (i * 6.2831853f) / 16f
                val sx = (cx + cos(a) * ringR).toInt().coerceIn(0, w - 1)
                val sy = (cy + sin(a) * ringR).toInt().coerceIn(0, h - 1)
                val c = px[sy * w + sx]
                tr += Px.r(c)
                tg += Px.g(c)
                tb += Px.b(c)
                n++
            }
            tr /= n
            tg /= n
            tb /= n
        }

        val r2 = r * r
        for (y in y0..y1) {
            for (x in x0..x1) {
                val dx = x - cx
                val dy = y - cy
                val d2 = dx * dx + dy * dy
                if (d2 >= r2) continue
                val t = 1f - d2 / r2
                val fall = t * t
                val i = y * w + x
                val c = px[i]
                var rr = Px.r(c).toFloat()
                var gg = Px.g(c).toFloat()
                var bb = Px.b(c).toFloat()
                when (kind) {
                    0 -> {
                        val a = fall * 0.9f
                        rr += a * (tr - rr)
                        gg += a * (tg - gg)
                        bb += a * (tb - bb)
                    }
                    1 -> {
                        val a = fall * 0.5f
                        rr += a * (tr - rr)
                        gg += a * (tg - gg)
                        bb += a * (tb - bb)
                    }
                    else -> {
                        val a = fall * 0.12f
                        rr += a * (255f - rr)
                        gg += a * (255f - gg)
                        bb += a * (255f - bb)
                    }
                }
                px[i] = Px.pack(rr, gg, bb)
            }
        }
    }
}
