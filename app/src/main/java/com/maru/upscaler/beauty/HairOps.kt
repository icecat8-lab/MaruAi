package com.maru.upscaler.beauty

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * ทำผม: เปลี่ยนสีผมและเพิ่มความเงางาม
 * หาผมจากสีเฉลี่ยของผมเหนือหน้าผาก + หน้ากากตัวคน + ไม่ใช่สีผิว (ในกรอบหน้าเอาเฉพาะส่วนหน้าม้า)
 * ลงสีโดยคงแสงเงาของเส้นผมเดิม จึงยังเห็นเส้นผมและไฮไลต์
 */
internal class HairStage(
    private val src: Bitmap,
    private val faces: List<FaceGeo>,
    private val person: PersonMask?
) {
    private companion object {
        const val DS_EDGE = 640f
        const val COLOR_SIGMA = 55f
        const val SKIN_SIGMA = 18f
    }

    private var ready = false
    var found = false
        private set
    private var mw = 0
    private var mh = 0
    private var hairW = FloatArray(0)
    private var meanL = 128f
    private var zx0 = 0f
    private var zy0 = 0f
    private var zx1 = 1f
    private var zy1 = 1f

    fun prepare() {
        if (ready) return
        ready = true
        if (faces.isEmpty()) return
        val w = src.width
        val h = src.height
        val scale = min(1f, DS_EDGE / max(w, h).toFloat())
        mw = max(8, (w * scale).roundToInt())
        mh = max(8, (h * scale).roundToInt())
        val ds = if (scale < 1f) Bitmap.createScaledBitmap(src, mw, mh, true) else src
        val px = IntArray(mw * mh)
        ds.getPixels(px, 0, mw, 0, 0, mw, mh)
        if (ds !== src) ds.recycle()

        val m = FaceMetrics(faces[0], mw, mh)
        if (!m.valid || m.faceW < 12f) return

        // สีผิวเฉลี่ย (Cb/Cr) จากแถบแก้ม
        var sumCb = 0.0
        var sumCr = 0.0
        var cnt = 0
        val sx0 = (m.axisX - 0.25f * m.faceW).toInt().coerceIn(0, mw - 1)
        val sx1 = (m.axisX + 0.25f * m.faceW).toInt().coerceIn(0, mw - 1)
        val sy0 = (m.minY + 0.50f * m.faceH).toInt().coerceIn(0, mh - 1)
        val sy1 = (m.minY + 0.70f * m.faceH).toInt().coerceIn(0, mh - 1)
        for (y in sy0..sy1) for (x in sx0..sx1) {
            val c = px[y * mw + x]
            sumCb += cb(c)
            sumCr += cr(c)
            cnt++
        }
        if (cnt == 0) return
        val skinCb = (sumCb / cnt).toFloat()
        val skinCr = (sumCr / cnt).toFloat()

        // สีผมเฉลี่ย: แถบเหนือหน้าผาก เอาเฉพาะพิกเซลที่เป็นตัวคนและไม่ใช่สีผิว
        var hr = 0.0
        var hg = 0.0
        var hb = 0.0
        var hn = 0
        for (spread in listOf(0.30f, 0.55f)) {
            hr = 0.0; hg = 0.0; hb = 0.0; hn = 0
            val ax0 = (m.axisX - spread * m.faceW).toInt().coerceIn(0, mw - 1)
            val ax1 = (m.axisX + spread * m.faceW).toInt().coerceIn(0, mw - 1)
            val ay0 = (m.minY - 0.30f * m.faceH).toInt().coerceIn(0, mh - 1)
            val ay1 = (m.minY + 0.02f * m.faceH).toInt().coerceIn(0, mh - 1)
            for (y in ay0..ay1) for (x in ax0..ax1) {
                val c = px[y * mw + x]
                val pm = person?.sample((x + 0.5f) / mw, (y + 0.5f) / mh) ?: 1f
                if (pm < 0.5f) continue
                val dcb = cb(c) - skinCb
                val dcr = cr(c) - skinCr
                if (dcb * dcb + dcr * dcr < 20f * 20f) continue
                hr += Px.r(c)
                hg += Px.g(c)
                hb += Px.b(c)
                hn++
            }
            if (hn >= 25) break
        }
        if (hn < 25) return
        val mr = (hr / hn).toFloat()
        val mg = (hg / hn).toFloat()
        val mb = (hb / hn).toFloat()
        meanL = 0.299f * mr + 0.587f * mg + 0.114f * mb

        // บริเวณที่หาผม: รอบศีรษะและยาวลงถึงไหล่
        zx0 = ((m.minX - 0.9f * m.faceW) / mw).coerceIn(0f, 1f)
        zx1 = ((m.maxX + 0.9f * m.faceW) / mw).coerceIn(0f, 1f)
        zy0 = ((m.minY - 0.8f * m.faceH) / mh).coerceIn(0f, 1f)
        zy1 = ((m.maxY + 2.2f * m.faceH) / mh).coerceIn(0f, 1f)

        val ovalMask = Masks.build(mw, mh, 0f, 0f, (mw - 1).toFloat(), (mh - 1).toFloat(), 0, false) { canvas, paint ->
            canvas.drawPath(hullPathPx(m.oval, 1.0f), paint)
        } ?: return

        val ix0 = (zx0 * mw).toInt()
        val ix1 = (zx1 * mw).toInt().coerceAtMost(mw - 1)
        val iy0 = (zy0 * mh).toInt()
        val iy1 = (zy1 * mh).toInt().coerceAtMost(mh - 1)
        hairW = FloatArray(mw * mh)
        var total = 0f
        val invColor = 1f / (2f * COLOR_SIGMA * COLOR_SIGMA)
        val invSkin = 1f / (2f * SKIN_SIGMA * SKIN_SIGMA)
        for (y in iy0..iy1) {
            for (x in ix0..ix1) {
                val pm = if (person != null) Px.smoothstep(0.35f, 0.65f, person.sample((x + 0.5f) / mw, (y + 0.5f) / mh)) else 1f
                if (pm <= 0.01f) continue
                val c = px[y * mw + x]
                val dr = Px.r(c) - mr
                val dg = Px.g(c) - mg
                val db = Px.b(c) - mb
                val colorSim = exp(-(dr * dr + dg * dg + db * db) * invColor)
                val dcb = cb(c) - skinCb
                val dcr = cr(c) - skinCr
                val notSkin = 1f - exp(-(dcb * dcb + dcr * dcr) * invSkin)
                val inside = ovalMask.at(x, y)
                // ในกรอบหน้าเอาเฉพาะส่วนหน้าม้า (ราว 22% บนสุดของใบหน้า) ไม่แตะคิ้ว ตา ปาก
                val bangs = 1f - Px.smoothstep(m.minY + 0.16f * m.faceH, m.minY + 0.26f * m.faceH, y.toFloat())
                val wgt = pm * colorSim * notSkin * (inside * bangs + (1f - inside))
                hairW[y * mw + x] = wgt
                total += wgt
            }
        }
        if (total < 80f) return
        hairW = BoxFilter.mean(hairW, mw, mh, 2)
        found = true
    }

    /** ลงสีผม (ถ้า hasColor) และเพิ่มความเงา (shine) ในอาร์เรย์พิกเซลความละเอียดของ src */
    fun apply(px: IntArray, w: Int, h: Int, hasColor: Boolean, color: Int, strength: Float, shine: Float) {
        prepare()
        if (!found) return
        val x0 = floor(zx0 * w).toInt().coerceIn(0, w - 1)
        val x1 = floor(zx1 * w).toInt().coerceIn(0, w - 1)
        val y0 = floor(zy0 * h).toInt().coerceIn(0, h - 1)
        val y1 = floor(zy1 * h).toInt().coerceIn(0, h - 1)
        val tr = Px.r(color).toFloat()
        val tg = Px.g(color).toFloat()
        val tb = Px.b(color).toFloat()
        val lc = max(30f, 0.299f * tr + 0.587f * tg + 0.114f * tb)
        val ref = if (hasColor) lc else meanL
        val fxScale = mw.toFloat() / w
        val fyScale = mh.toFloat() / h

        for (y in y0..y1) {
            val fy = (y + 0.5f) * fyScale - 0.5f
            for (x in x0..x1) {
                val fx = (x + 0.5f) * fxScale - 0.5f
                val wgt = sample(fx, fy)
                if (wgt < 0.02f) continue
                val i = y * w + x
                val c = px[i]
                val l = Px.luma(c)
                var r = Px.r(c).toFloat()
                var g = Px.g(c).toFloat()
                var b = Px.b(c).toFloat()
                if (hasColor) {
                    // สีใหม่ที่คงความสว่างของเส้นผมเดิม (เงาเข้ม ไฮไลต์สว่าง)
                    val f = (l * 0.92f + 20f) / lc
                    val a = strength * wgt
                    r += a * (tr * f - r)
                    g += a * (tg * f - g)
                    b += a * (tb * f - b)
                }
                if (shine > 0f) {
                    val l2 = 0.299f * r + 0.587f * g + 0.114f * b
                    val d = l2 - ref
                    val k = shine * wgt
                    r += k * 0.7f * d
                    g += k * 0.7f * d
                    b += k * 0.7f * d
                    if (d > 0f) {
                        r += (255f - r) * k * 0.22f
                        g += (255f - g) * k * 0.22f
                        b += (255f - b) * k * 0.22f
                    }
                }
                px[i] = Px.pack(r, g, b)
            }
        }
    }

    private fun sample(fx: Float, fy: Float): Float {
        val x0 = floor(fx).toInt()
        val y0 = floor(fy).toInt()
        val tx = fx - x0
        val ty = fy - y0
        val xa = x0.coerceIn(0, mw - 1)
        val xb = (x0 + 1).coerceIn(0, mw - 1)
        val ya = y0.coerceIn(0, mh - 1)
        val yb = (y0 + 1).coerceIn(0, mh - 1)
        val top = hairW[ya * mw + xa] * (1f - tx) + hairW[ya * mw + xb] * tx
        val bottom = hairW[yb * mw + xa] * (1f - tx) + hairW[yb * mw + xb] * tx
        return top * (1f - ty) + bottom * ty
    }

    private fun cb(c: Int): Float = 128f - 0.168736f * Px.r(c) - 0.331264f * Px.g(c) + 0.5f * Px.b(c)
    private fun cr(c: Int): Float = 128f + 0.5f * Px.r(c) - 0.418688f * Px.g(c) - 0.081312f * Px.b(c)
}
