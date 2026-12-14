package com.maru.upscaler.beauty

import android.graphics.PointF
import kotlin.math.max
import kotlin.math.min

/** ดวงตา (ตาสว่าง รอยคล้ำใต้ตา), คอนทัวร์ (เงา/ไฮไลต์), เสริมไฟ */
internal object FaceOps {

    fun applyFace(px: IntArray, w: Int, h: Int, faces: List<FaceGeo>, p: BeautyParams, skin: SkinStage?) {
        if (p.darkCircle <= 0f && p.eyeBright <= 0f && p.contourShadow <= 0f && p.contourLight <= 0f) return
        for (face in faces) {
            val m = FaceMetrics(face, w, h)
            if (!m.valid) continue
            if (p.darkCircle > 0f) darkCircles(px, w, h, m, p.darkCircle)
            if (p.eyeBright > 0f) eyeBright(px, w, h, m, p.eyeBright)
            if (p.contourShadow > 0f || p.contourLight > 0f) contour(px, w, h, m, p.contourShadow, p.contourLight, skin)
        }
    }

    // ---------------------------------------------------------------- รอยคล้ำใต้ตา
    private fun darkCircles(px: IntArray, w: Int, h: Int, m: FaceMetrics, amount: Float) {
        for (e in m.eyes) {
            val cx = e.cx
            val cy = e.cy + 0.38f * e.width
            val rx = 0.70f * e.width
            val ry = 0.26f * e.width
            val mask = Masks.build(w, h, cx - rx, cy - ry, cx + rx, cy + ry, 1, true) { canvas, paint ->
                Masks.softEllipse(canvas, paint, cx, cy, rx, ry, 0f)
            } ?: continue
            for (yy in 0 until mask.rh) {
                for (xx in 0 until mask.rw) {
                    val a = mask.a[yy * mask.rw + xx] * amount * 0.8f
                    if (a <= 0.004f) continue
                    val i = (mask.y0 + yy) * w + (mask.x0 + xx)
                    val c = px[i]
                    val l = Px.luma(c)
                    // ลดสีคล้ำ (ม่วง/น้ำเงิน) แล้วยกความสว่างขึ้น
                    var r = l + (Px.r(c) - l) * 0.75f
                    var g = l + (Px.g(c) - l) * 0.75f
                    var b = l + (Px.b(c) - l) * 0.75f
                    r += (255f - r) * 0.35f
                    g += (255f - g) * 0.35f
                    b += (255f - b) * 0.35f
                    px[i] = Px.pack(Px.r(c) + a * (r - Px.r(c)), Px.g(c) + a * (g - Px.g(c)), Px.b(c) + a * (b - Px.b(c)))
                }
            }
        }
    }

    // ---------------------------------------------------------------- ตาสว่าง
    private fun eyeBright(px: IntArray, w: Int, h: Int, m: FaceMetrics, amount: Float) {
        for (pts in listOf(m.leftEyePts, m.rightEyePts)) {
            if (pts.size < 3) continue
            val box = bounds(pts)
            val mask = Masks.build(w, h, box[0] - 3f, box[1] - 3f, box[2] + 3f, box[3] + 3f, 1, false, soften = false) { canvas, paint ->
                canvas.drawPath(hullPathPx(pts, 1.05f), paint)
            } ?: continue
            for (yy in 0 until mask.rh) {
                for (xx in 0 until mask.rw) {
                    val a = mask.a[yy * mask.rw + xx] * amount
                    if (a <= 0.004f) continue
                    val i = (mask.y0 + yy) * w + (mask.x0 + xx)
                    val c = px[i]
                    val l = Px.luma(c)
                    val sat = (max(Px.r(c), max(Px.g(c), Px.b(c))) - min(Px.r(c), min(Px.g(c), Px.b(c)))).toFloat()
                    var r = Px.r(c).toFloat()
                    var g = Px.g(c).toFloat()
                    var b = Px.b(c).toFloat()
                    if (sat < 70f && l > 95f) {
                        // ตาขาว: ขาวขึ้น
                        r += a * 0.40f * (255f - r)
                        g += a * 0.40f * (255f - g)
                        b += a * 0.40f * (255f - b)
                    } else if (l < 90f) {
                        // ม่านตา/ขนตา: เข้มขึ้นให้ตาลึกและชัด
                        val k = 1f - a * 0.18f
                        r *= k
                        g *= k
                        b *= k
                    }
                    px[i] = Px.pack(r, g, b)
                }
            }
        }
    }

    // ---------------------------------------------------------------- คอนทัวร์
    private fun contour(px: IntArray, w: Int, h: Int, m: FaceMetrics, shadow: Float, light: Float, skin: SkinStage?) {
        val fw = m.faceW
        val fh = m.faceH
        val topY = m.noseTopY
        val botY = m.noseBottomY
        val midNoseY = (topY + botY) / 2f
        val left = m.minX - fw * 0.1f
        val top = m.minY - fh * 0.05f
        val right = m.maxX + fw * 0.1f
        val bottom = m.maxY + fh * 0.05f

        if (shadow > 0f) {
            val mask = Masks.build(w, h, left, top, right, bottom, 2, true) { c, p ->
                // สองข้างสันจมูก
                for (s in listOf(-1f, 1f)) {
                    Masks.softEllipse(c, p, m.noseCx + s * 0.075f * fw, midNoseY, 0.045f * fw, max(4f, (botY - topY) / 2f), 0f)
                }
                // โหนกแก้มด้านล่าง ลากเฉียงจากข้างหูลงมุมปาก
                for (ch in m.cheeks) {
                    val out = if (ch.x < m.axisX) -1f else 1f
                    Masks.softEllipse(c, p, ch.x + out * 0.06f * fw, ch.y + 0.07f * fh, 0.16f * fw, 0.06f * fh, -out * 22f)
                }
                // มุมกราม
                for (s in listOf(-1f, 1f)) {
                    Masks.softEllipse(c, p, m.axisX + s * 0.38f * fw, m.minY + 0.78f * fh, 0.07f * fw, 0.10f * fh, 0f)
                }
            }
            if (mask != null) blendMask(px, w, h, mask, shadow * 0.22f, skin, true)
        }
        if (light > 0f) {
            val mask = Masks.build(w, h, left, top, right, bottom, 2, true) { c, p ->
                // สันจมูก หน้าผาก คาง
                Masks.softEllipse(c, p, m.noseCx, midNoseY - 0.02f * fh, 0.022f * fw, max(4f, 0.4f * (botY - topY)), 0f)
                Masks.softEllipse(c, p, m.axisX, m.minY + 0.18f * fh, 0.22f * fw, 0.07f * fh, 0f)
                Masks.softEllipse(c, p, m.axisX, m.maxY - 0.09f * fh, 0.13f * fw, 0.05f * fh, 0f)
                // โหนกแก้มด้านบน
                for (ch in m.cheeks) {
                    val out = if (ch.x < m.axisX) -1f else 1f
                    Masks.softEllipse(c, p, ch.x + out * 0.03f * fw, ch.y - 0.06f * fh, 0.12f * fw, 0.04f * fh, -out * 18f)
                }
            }
            if (mask != null) blendMask(px, w, h, mask, light * 0.22f, skin, false)
        }
    }

    /** เงา: คูณให้มืดลง; ไฮไลต์: ผสมไปทางขาว คูณกับน้ำหนักผิวหน้าเพื่อไม่ให้โดนผม/ตา/ปาก */
    private fun blendMask(px: IntArray, w: Int, h: Int, mask: ShapeMask, k: Float, skin: SkinStage?, darken: Boolean) {
        for (yy in 0 until mask.rh) {
            for (xx in 0 until mask.rw) {
                var a = mask.a[yy * mask.rw + xx] * k
                if (a <= 0.004f) continue
                val x = mask.x0 + xx
                val y = mask.y0 + yy
                if (skin != null) a *= skin.skinWeightAt((x + 0.5f) / w, (y + 0.5f) / h)
                if (a <= 0.004f) continue
                val i = y * w + x
                val c = px[i]
                if (darken) {
                    // เงาโทนอุ่น (ลดน้ำเงิน/เขียวมากกว่าแดง) ไม่ให้เป็นสีเทาสกปรก
                    px[i] = Px.pack(Px.r(c) * (1f - a * 0.70f), Px.g(c) * (1f - a * 0.95f), Px.b(c) * (1f - a * 1.15f))
                } else {
                    px[i] = Px.pack(
                        Px.r(c) + (255f - Px.r(c)) * a,
                        Px.g(c) + (255f - Px.g(c)) * a,
                        Px.b(c) + (255f - Px.b(c)) * a
                    )
                }
            }
        }
    }

    // ---------------------------------------------------------------- เสริมไฟ
    /**
     * เสริมไฟบนตัวคน: ไล่แสงจากด้านที่เลือก (dir -1 ซ้าย .. 1 ขวา) บวกไฟเติมหน้าเป็นวงนุ่มรอบใบหน้า
     * ไม่มีหน้ากากตัวคนจะใช้ทั้งภาพ
     */
    fun relight(px: IntArray, w: Int, h: Int, faces: List<FaceGeo>, person: PersonMask?, amount: Float, dir: Float) {
        if (amount <= 0f) return
        val box = person?.bounds() ?: floatArrayOf(0f, 0f, 1f, 1f)
        val x0 = (box[0] * w).toInt().coerceIn(0, w - 1)
        val x1 = (box[2] * w).toInt().coerceIn(0, w - 1)
        val y0 = (box[1] * h).toInt().coerceIn(0, h - 1)
        val y1 = (box[3] * h).toInt().coerceIn(0, h - 1)
        val pw = max(1f, (x1 - x0).toFloat())
        val cxBody = (x0 + x1) / 2f

        var fcx = cxBody
        var fcy = y0 + (y1 - y0) * 0.25f
        var fr = pw * 0.5f
        if (faces.isNotEmpty()) {
            val m = FaceMetrics(faces[0], w, h)
            if (m.valid) {
                fcx = m.axisX
                fcy = (m.minY + m.maxY) / 2f
                fr = m.faceW * 1.3f
            }
        }
        val fr2 = fr * fr

        for (y in y0..y1) {
            for (x in x0..x1) {
                val mk = person?.sample((x + 0.5f) / w, (y + 0.5f) / h) ?: 1f
                if (mk <= 0.01f) continue
                val side = if (dir == 0f) 0.5f else (0.5f + 0.5f * dir * ((x - cxBody) / (pw * 0.5f)).coerceIn(-1f, 1f))
                val dx = x - fcx
                val dy = y - fcy
                val radial = max(0f, 1f - (dx * dx + dy * dy) / fr2)
                val gain = (amount * (0.38f * side + 0.22f * radial) - amount * 0.10f * (1f - side) * abs(dir)) * mk
                val i = y * w + x
                val c = px[i]
                if (gain > 0f) {
                    val k = gain * 0.6f
                    px[i] = Px.pack(
                        Px.r(c) + (255f - Px.r(c)) * k + gain * 10f,
                        Px.g(c) + (255f - Px.g(c)) * k + gain * 4f,
                        Px.b(c) + (255f - Px.b(c)) * k - gain * 6f
                    )
                } else if (gain < 0f) {
                    val f = 1f + gain
                    px[i] = Px.pack(Px.r(c) * f, Px.g(c) * f, Px.b(c) * f)
                }
            }
        }
    }

    private fun abs(v: Float): Float = if (v < 0f) -v else v

    private fun bounds(pts: List<PointF>): FloatArray {
        var x0 = Float.MAX_VALUE
        var y0 = Float.MAX_VALUE
        var x1 = -Float.MAX_VALUE
        var y1 = -Float.MAX_VALUE
        for (p in pts) {
            x0 = min(x0, p.x)
            y0 = min(y0, p.y)
            x1 = max(x1, p.x)
            y1 = max(y1, p.y)
        }
        return floatArrayOf(x0, y0, x1, y1)
    }
}
