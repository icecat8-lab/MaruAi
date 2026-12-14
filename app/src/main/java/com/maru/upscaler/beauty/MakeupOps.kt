package com.maru.upscaler.beauty

import android.graphics.Color
import android.graphics.PointF
import kotlin.math.max
import kotlin.math.min

/** เมคอัพ: ลิป แก้ม อายแชโดว์ คิ้ว วาดเป็นหน้ากากนุ่มตามรูปทรงใบหน้า แล้วลงสีโดยคงแสงเงาและเนื้อผิวเดิม */
internal object MakeupOps {

    fun apply(px: IntArray, w: Int, h: Int, faces: List<FaceGeo>, p: BeautyParams) {
        val lip = p.lipColor in LIP_COLORS.indices && p.lipStrength > 0f
        val blush = p.blushColor in BLUSH_COLORS.indices && p.blushStrength > 0f
        val shadow = p.shadowColor in SHADOW_COLORS.indices && p.shadowStrength > 0f
        if (!lip && !blush && !shadow && p.brows <= 0f) return
        for (face in faces) {
            val m = FaceMetrics(face, w, h)
            if (!m.valid) continue
            if (lip) lips(px, w, h, m, LIP_COLORS[p.lipColor], p.lipStrength)
            if (blush) blush(px, w, h, m, BLUSH_COLORS[p.blushColor], p.blushStrength)
            if (shadow) eyeShadow(px, w, h, m, SHADOW_COLORS[p.shadowColor], p.shadowStrength)
            if (p.brows > 0f) brows(px, w, h, m, p.brows)
        }
    }

    private fun lips(px: IntArray, w: Int, h: Int, m: FaceMetrics, color: Int, strength: Float) {
        val outer = if (m.lipsOuter.size >= 3) m.lipsOuter else m.mouthPts
        if (outer.size < 3) return
        val inner = m.lipsInner
        val box = bounds(outer)
        val margin = m.mouthW * 0.15f
        val feather = max(1, (m.mouthW * 0.025f).toInt())
        val mask = Masks.build(w, h, box[0] - margin, box[1] - margin, box[2] + margin, box[3] + margin, feather, false, soften = false) { c, paint ->
            paint.color = Color.WHITE
            c.drawPath(hullPathPx(outer, 1.04f), paint)
            if (inner.size >= 3) {
                paint.color = Color.BLACK
                c.drawPath(hullPathPx(inner, 0.90f), paint)   // ไม่ทาสีทับฟันและในปาก
            }
        } ?: return
        tint(px, w, mask, color, strength, 0.70f)
    }

    private fun blush(px: IntArray, w: Int, h: Int, m: FaceMetrics, color: Int, strength: Float) {
        val r = m.faceW * 0.20f
        for (c in m.cheeks) {
            val mask = Masks.build(w, h, c.x - r, c.y - r, c.x + r, c.y + r, 0, true) { canvas, paint ->
                Masks.softEllipse(canvas, paint, c.x, c.y, r, r * 0.75f, 0f)
            } ?: continue
            tint(px, w, mask, color, strength, 0.40f)
        }
    }

    private fun eyeShadow(px: IntArray, w: Int, h: Int, m: FaceMetrics, color: Int, strength: Float) {
        for (e in m.eyes) {
            val ex = e.cx
            val ey = e.cy - 0.20f * e.width
            val rx = 0.62f * e.width
            val ry = 0.30f * e.width
            val mask = Masks.build(w, h, ex - rx, ey - ry, ex + rx, ey + ry, 1, true) { canvas, paint ->
                Masks.softEllipse(canvas, paint, ex, ey, rx, ry, 0f)
            } ?: continue
            // ไม่ทาสีทับตาเอง
            val eyePts = e.pts
            if (eyePts.size >= 3) {
                val eyeBox = bounds(eyePts)
                val eyeMask = Masks.build(w, h, eyeBox[0] - 3f, eyeBox[1] - 3f, eyeBox[2] + 3f, eyeBox[3] + 3f, 1, false, soften = false) { canvas, paint ->
                    canvas.drawPath(hullPathPx(eyePts, 1.15f), paint)
                }
                if (eyeMask != null) {
                    for (yy in 0 until mask.rh) {
                        for (xx in 0 until mask.rw) {
                            val k = yy * mask.rw + xx
                            mask.a[k] *= (1f - eyeMask.at(mask.x0 + xx, mask.y0 + yy))
                        }
                    }
                }
            }
            tint(px, w, mask, color, strength, 0.55f)
        }
    }

    private fun brows(px: IntArray, w: Int, h: Int, m: FaceMetrics, strength: Float) {
        for (pts in listOf(m.leftBrow, m.rightBrow)) {
            if (pts.size < 3) continue
            val box = bounds(pts)
            val mask = Masks.build(w, h, box[0] - 3f, box[1] - 3f, box[2] + 3f, box[3] + 3f, 1, false, soften = false) { canvas, paint ->
                canvas.drawPath(hullPathPx(pts, 1.05f), paint)
            } ?: continue
            tint(px, w, mask, 0xFF3A2A22.toInt(), strength, 0.55f)
        }
    }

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

    /**
     * ลงสีโดยใช้ความสว่างของพิกเซลเดิมกำกับ: ริมฝีปากที่เป็นเงายังเป็นเงา ผิวที่มีเนื้อยังมีเนื้อ
     * จุดสว่างจัด (แสงสะท้อน) ลงสีเบาลงเพื่อให้ยังเงา
     */
    private fun tint(px: IntArray, w: Int, mask: ShapeMask, color: Int, strength: Float, maxAlpha: Float) {
        val cr = Px.r(color).toFloat()
        val cg = Px.g(color).toFloat()
        val cb = Px.b(color).toFloat()
        val cl = max(40f, 0.299f * cr + 0.587f * cg + 0.114f * cb)
        for (yy in 0 until mask.rh) {
            for (xx in 0 until mask.rw) {
                val a0 = mask.a[yy * mask.rw + xx] * strength * maxAlpha
                if (a0 <= 0.004f) continue
                val i = (mask.y0 + yy) * w + (mask.x0 + xx)
                val c = px[i]
                val l = Px.luma(c)
                val f = ((l + 30f) / (cl + 30f)).coerceIn(0.4f, 1.25f)
                val a = if (l > 215f) a0 * 0.4f else a0
                val r = Px.r(c) + a * (cr * f - Px.r(c))
                val g = Px.g(c) + a * (cg * f - Px.g(c))
                val b = Px.b(c) + a * (cb * f - Px.b(c))
                px[i] = Px.pack(r, g, b)
            }
        }
    }
}
