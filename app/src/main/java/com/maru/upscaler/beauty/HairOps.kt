package com.maru.upscaler.beauty

import android.graphics.Bitmap
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * ทำผม: เปลี่ยนสีผมและเพิ่มความเงางาม
 * หาผมจาก "พิกเซลที่มืดกว่าผิวมาก" แล้วขยายพื้นที่ออกจากเส้นผมเหนือหน้าผาก (region growing) ให้ได้เฉพาะผมที่ต่อเนื่องกับศีรษะ
 * ครอบคลุมหน้าม้า เส้นผมที่พาดผ่านใบหน้า และผมยาวลงไหล่ โดยตัดตา คิ้ว ปาก จมูกออกด้วยรูปทรงใบหน้า
 * ลงสีโดยคงแสงเงาของเส้นผมเดิม จึงยังเห็นเส้นผมและไฮไลต์ ไม่ย้อมทับพื้นหลังหรือเสื้อผ้าที่ไม่ได้ติดกับผม
 */
internal class HairStage(
    private val src: Bitmap,
    private val faces: List<FaceGeo>,
    private val person: PersonMask?
) {
    private companion object {
        const val DS_EDGE = 640f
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
        val lum = FloatArray(mw * mh)
        for (i in lum.indices) lum[i] = Px.luma(px[i])

        // ความสว่างเฉลี่ยของผิว (แถบแก้ม)
        var sumL = 0.0
        var cnt = 0
        val cx0 = (m.axisX - 0.25f * m.faceW).toInt().coerceIn(0, mw - 1)
        val cx1 = (m.axisX + 0.25f * m.faceW).toInt().coerceIn(0, mw - 1)
        val cy0 = (m.minY + 0.50f * m.faceH).toInt().coerceIn(0, mh - 1)
        val cy1 = (m.minY + 0.70f * m.faceH).toInt().coerceIn(0, mh - 1)
        for (y in cy0..cy1) for (x in cx0..cx1) {
            sumL += lum[y * mw + x]
            cnt++
        }
        if (cnt == 0) return
        val skinL = (sumL / cnt).toFloat()

        // แถบเหนือหน้าผาก: ใช้หาระดับความสว่างของผม (เปอร์เซ็นไทล์ที่ 90) และเป็นจุดเริ่มขยายพื้นที่
        var sa0 = 0
        var sa1 = 0
        var sb0 = 0
        var sb1 = 0
        val stripVals = ArrayList<Float>()
        for (spread in listOf(0.30f, 0.55f)) {
            stripVals.clear()
            sa0 = (m.axisX - spread * m.faceW).toInt().coerceIn(0, mw - 1)
            sa1 = (m.axisX + spread * m.faceW).toInt().coerceIn(0, mw - 1)
            sb0 = (m.minY - 0.30f * m.faceH).toInt().coerceIn(0, mh - 1)
            sb1 = (m.minY + 0.02f * m.faceH).toInt().coerceIn(0, mh - 1)
            for (y in sb0..sb1) for (x in sa0..sa1) {
                val pm = person?.sample((x + 0.5f) / mw, (y + 0.5f) / mh) ?: 1f
                if (pm >= 0.5f) stripVals.add(lum[y * mw + x])
            }
            if (stripVals.size >= 25) break
        }
        if (stripVals.size < 25) return
        stripVals.sort()
        val p90 = stripVals[(stripVals.size * 0.9f).toInt().coerceIn(0, stripVals.size - 1)]
        val lmax = max(60f, min(p90 + 30f, 0.62f * skinL))

        // รูปทรงที่ไม่ใช่ผม: ตา คิ้ว ปาก จมูก
        val excl = Masks.build(mw, mh, 0f, 0f, (mw - 1).toFloat(), (mh - 1).toFloat(), 0, false, soften = false) { canvas, paint ->
            for (e in m.eyes) if (e.pts.size >= 3) canvas.drawPath(hullPathPx(e.pts, 1.5f), paint)
            for (pts in listOf(m.leftBrow, m.rightBrow)) if (pts.size >= 3) canvas.drawPath(hullPathPx(pts, 1.35f), paint)
            val lip = if (m.lipsOuter.size >= 3) m.lipsOuter else m.mouthPts
            if (lip.size >= 3) canvas.drawPath(hullPathPx(lip, 1.5f), paint)
            if (m.hasNose) canvas.drawCircle(m.noseCx, m.noseBottomY, m.noseW * 0.8f, paint)
        } ?: return

        // บริเวณที่หาผม: รอบศีรษะและยาวลงถึงไหล่
        zx0 = ((m.minX - 0.9f * m.faceW) / mw).coerceIn(0f, 1f)
        zx1 = ((m.maxX + 0.9f * m.faceW) / mw).coerceIn(0f, 1f)
        zy0 = ((m.minY - 0.8f * m.faceH) / mh).coerceIn(0f, 1f)
        zy1 = ((m.maxY + 2.2f * m.faceH) / mh).coerceIn(0f, 1f)
        val ix0 = (zx0 * mw).toInt()
        val ix1 = (zx1 * mw).toInt().coerceAtMost(mw - 1)
        val iy0 = (zy0 * mh).toInt()
        val iy1 = (zy1 * mh).toInt().coerceAtMost(mh - 1)

        // น้ำหนักว่า "มืดพอจะเป็นผม" (ยังไม่ขยายพื้นที่)
        val wgt = FloatArray(mw * mh)
        for (y in iy0..iy1) {
            for (x in ix0..ix1) {
                val i = y * mw + x
                var c = 1f - Px.smoothstep(lmax - 15f, lmax + 20f, lum[i])
                if (c <= 0.01f) continue
                if (person != null) {
                    c *= 0.25f + 0.75f * Px.smoothstep(0.15f, 0.5f, person.sample((x + 0.5f) / mw, (y + 0.5f) / mh))
                }
                c *= 1f - excl.at(x, y)
                wgt[i] = c
            }
        }

        // ขยายพื้นที่ออกจากเส้นผมเหนือหน้าผาก (เดิน 4 ทิศผ่านพิกเซลที่มืดต่อเนื่องกัน)
        val grown = BooleanArray(mw * mh)
        val queue = IntArray(mw * mh)
        var head = 0
        var tail = 0
        for (y in sb0..sb1) for (x in sa0..sa1) {
            val i = y * mw + x
            if (wgt[i] > 0.5f && !grown[i]) {
                grown[i] = true
                queue[tail++] = i
            }
        }
        if (tail < 10) return
        while (head < tail) {
            val i = queue[head++]
            val x = i % mw
            val y = i / mw
            if (x > ix0 && !grown[i - 1] && wgt[i - 1] > 0.3f) { grown[i - 1] = true; queue[tail++] = i - 1 }
            if (x < ix1 && !grown[i + 1] && wgt[i + 1] > 0.3f) { grown[i + 1] = true; queue[tail++] = i + 1 }
            if (y > iy0 && !grown[i - mw] && wgt[i - mw] > 0.3f) { grown[i - mw] = true; queue[tail++] = i - mw }
            if (y < iy1 && !grown[i + mw] && wgt[i + mw] > 0.3f) { grown[i + mw] = true; queue[tail++] = i + mw }
        }

        var total = 0f
        var weightedL = 0.0
        hairW = FloatArray(mw * mh)
        for (i in hairW.indices) {
            if (grown[i]) {
                hairW[i] = wgt[i]
                total += wgt[i]
                weightedL += wgt[i] * lum[i]
            }
        }
        if (total < 80f) return
        meanL = (weightedL / total).toFloat()
        hairW = BoxFilter.mean(BoxFilter.mean(hairW, mw, mh, 1), mw, mh, 1)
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
}
