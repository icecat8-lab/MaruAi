package com.maru.upscaler.beauty

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * ผิวเรียบเนียน + ผิวสว่างขึ้น
 * 1) สร้างหน้ากากผิวจากรูปทรงใบหน้า (ตัดตา คิ้ว ปากออก) แล้วคูณกับความใกล้เคียงสีผิวของคนในรูป (ไม่เอาผม/พื้นหลัง)
 * 2) เกลี่ยผิวด้วย guided filter ที่ภาพย่อ (คำนวณครั้งเดียวต่อรูป) แล้วผสมกลับตามหน้ากากและค่าที่ผู้ใช้ปรับ
 */
internal class SkinStage(private val src: Bitmap, private val faces: List<FaceGeo>) {

    private companion object {
        const val DS_EDGE = 720f        // ภาพย่อที่ใช้คำนวณ
        const val EPS = 0.006f          // ยิ่งมากยิ่งเรียบ (ขอบที่ชันกว่านี้ยังคงอยู่)
        const val MAX_SMOOTH = 0.85f    // เรียบเนียนสูงสุดที่ slider = 100
        const val SKIN_SIGMA = 16f      // ความกว้างของช่วงสีที่ถือว่าเป็นสีผิว (หน่วย Cb/Cr)
    }

    private var ready = false
    private var mw = 0
    private var mh = 0
    private var weight = FloatArray(0)
    private var lumFactor = FloatArray(0)    // 1 = สว่างพอๆ กับผิว, 0 = มืดมากเหมือนผม (ไม่ให้ดึงมาแทนที่ผิว)
    private var slimWeight = FloatArray(0)   // 1 = ผิวหน้า (ขยับตามได้), 0 = ผม/มือนอกหน้า/พื้นหลัง (ต้องอยู่กับที่)
    private var sr = FloatArray(0)
    private var sg = FloatArray(0)
    private var sb = FloatArray(0)

    // เกลี่ยแบบแรงกว่า (รัศมีกว้าง ค่า eps สูง) ใช้ลบสิว ฝ้า จุดด่างดำ คำนวณเมื่อมีการใช้ครั้งแรก
    private var s2r = FloatArray(0)
    private var s2g = FloatArray(0)
    private var s2b = FloatArray(0)
    private var blemishReady = false
    private var guideRadius = 2
    private var skinMeanY = 128f

    // ภาพย่อต้นฉบับ (ก่อนเกลี่ยผิว) ใช้แยกเนื้อผิวละเอียดที่หายไปตอนย่อภาพ
    private var orR = FloatArray(0)
    private var orG = FloatArray(0)
    private var orB = FloatArray(0)

    // กรอบบริเวณใบหน้า (สัดส่วน 0..1) ใช้จำกัดพื้นที่ที่ต้องวนประมวลผล
    private var nx0 = 0f
    private var ny0 = 0f
    private var nx1 = 1f
    private var ny1 = 1f

    fun prepare() {
        if (ready) return
        val w = src.width
        val h = src.height
        val scale = min(1f, DS_EDGE / max(w, h).toFloat())
        mw = max(8, (w * scale).roundToInt())
        mh = max(8, (h * scale).roundToInt())
        val ds = if (scale < 1f) Bitmap.createScaledBitmap(src, mw, mh, true) else src
        val px = IntArray(mw * mh)
        ds.getPixels(px, 0, mw, 0, 0, mw, mh)
        if (ds !== src) ds.recycle()

        // ---- หน้ากากจากรูปทรงใบหน้า ----
        val maskBmp = Bitmap.createBitmap(mw, mh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(maskBmp)
        canvas.drawColor(Color.BLACK)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        for (f in faces) canvas.drawPath(hullPath(f.oval, mw, mh, 1f), paint)
        paint.color = Color.BLACK
        for (f in faces) {
            for (part in listOf(f.leftEye, f.rightEye, f.leftBrow, f.rightBrow, f.mouth)) {
                if (part.size >= 3) canvas.drawPath(hullPath(part, mw, mh, 1.3f), paint)
            }
        }
        val mpx = IntArray(mw * mh)
        maskBmp.getPixels(mpx, 0, mw, 0, 0, mw, mh)
        maskBmp.recycle()
        var mask = FloatArray(mw * mh)
        for (i in mask.indices) mask[i] = (mpx[i] and 0xFF) / 255f

        // ขนาดใบหน้าที่ใหญ่ที่สุด (พิกเซลของภาพย่อ) และกรอบรวมของทุกใบหน้า
        var faceW = 0f
        var minX = 1f
        var minY = 1f
        var maxX = 0f
        var maxY = 0f
        for (f in faces) {
            var fx0 = 1f
            var fx1 = 0f
            for (p in f.oval) {
                fx0 = min(fx0, p.x)
                fx1 = max(fx1, p.x)
                minX = min(minX, p.x)
                maxX = max(maxX, p.x)
                minY = min(minY, p.y)
                maxY = max(maxY, p.y)
            }
            faceW = max(faceW, (fx1 - fx0) * mw)
        }
        nx0 = (minX - 0.05f).coerceIn(0f, 1f)
        ny0 = (minY - 0.05f).coerceIn(0f, 1f)
        nx1 = (maxX + 0.05f).coerceIn(0f, 1f)
        ny1 = (maxY + 0.05f).coerceIn(0f, 1f)

        // ขอบหน้ากากนุ่ม
        val featherR = max(1, (faceW * 0.03f).toInt())
        mask = BoxFilter.mean(BoxFilter.mean(mask, mw, mh, featherR), mw, mh, featherR)

        // ---- ความใกล้เคียงสีผิว (Cb/Cr) เทียบกับค่าเฉลี่ยของคนในรูป ----
        val cbArr = FloatArray(mw * mh)
        val crArr = FloatArray(mw * mh)
        val yArr = FloatArray(mw * mh)
        var sumCb = 0.0
        var sumCr = 0.0
        var sumY = 0.0
        var count = 0
        for (i in px.indices) {
            val c = px[i]
            val r = ((c shr 16) and 0xFF).toFloat()
            val g = ((c shr 8) and 0xFF).toFloat()
            val b = (c and 0xFF).toFloat()
            val cb = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
            val cr = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b
            val lum = 0.299f * r + 0.587f * g + 0.114f * b
            cbArr[i] = cb
            crArr[i] = cr
            yArr[i] = lum
            if (mask[i] > 0.9f) {
                sumCb += cb
                sumCr += cr
                sumY += lum
                count++
            }
        }
        weight = FloatArray(mw * mh)
        slimWeight = FloatArray(mw * mh)
        lumFactor = FloatArray(mw * mh)
        if (count >= 20) {
            val meanCb = (sumCb / count).toFloat()
            val meanCr = (sumCr / count).toFloat()
            val meanY = (sumY / count).toFloat().coerceAtLeast(30f)
            skinMeanY = meanY
            val inv = 1f / (2f * SKIN_SIGMA * SKIN_SIGMA)
            for (i in weight.indices) {
                val dcb = cbArr[i] - meanCb
                val dcr = crArr[i] - meanCr
                val colorW = exp(-(dcb * dcb + dcr * dcr) * inv)
                weight[i] = mask[i] * colorW
                // ทำหน้าเรียว: ต้องอยู่ในกรอบหน้า + สีเป็นผิว + ไม่มืดเหมือนผม เส้นผมและของที่ไม่ใช่ผิวจึงไม่ขยับตาม
                val lumF = smooth01(0.35f, 0.6f, yArr[i] / meanY)
                lumFactor[i] = lumF
                slimWeight[i] = smooth01(0.2f, 0.6f, mask[i]) * sqrt(colorW) * lumF
            }
        } else {
            for (i in weight.indices) {
                weight[i] = mask[i]
                lumFactor[i] = 1f
                slimWeight[i] = smooth01(0.2f, 0.6f, mask[i])
            }
        }

        // ---- เกลี่ยผิวที่ภาพย่อ ----
        val n = mw * mh
        val rr = FloatArray(n)
        val gg = FloatArray(n)
        val bb = FloatArray(n)
        for (i in 0 until n) {
            val c = px[i]
            rr[i] = ((c shr 16) and 0xFF) / 255f
            gg[i] = ((c shr 8) and 0xFF) / 255f
            bb[i] = (c and 0xFF) / 255f
        }
        val radius = max(2, (faceW * 0.02f).toInt())
        guideRadius = radius
        sr = BoxFilter.guided(rr, mw, mh, radius, EPS)
        sg = BoxFilter.guided(gg, mw, mh, radius, EPS)
        sb = BoxFilter.guided(bb, mw, mh, radius, EPS)
        orR = rr
        orG = gg
        orB = bb
        ready = true
    }

    private fun ensureBlemish() {
        if (blemishReady) return
        val r2 = max(3, (guideRadius * 2.2f).toInt())
        s2r = BoxFilter.guided(orR, mw, mh, r2, 0.02f)
        s2g = BoxFilter.guided(orG, mw, mh, r2, 0.02f)
        s2b = BoxFilter.guided(orB, mw, mh, r2, 0.02f)
        blemishReady = true
    }

    /** น้ำหนักผิวหน้า (กรอบหน้า x สีผิว ไม่รวมตา คิ้ว ปาก) ที่พิกัดสัดส่วน (nx, ny) */
    fun skinWeightAt(nx: Float, ny: Float): Float {
        if (!ready) prepare()
        return sample(weight, nx * mw - 0.5f, ny * mh - 0.5f)
    }

    /** น้ำหนักผิวหน้าสำหรับทำหน้าเรียว ที่พิกัดสัดส่วน (nx, ny) ของภาพ: 1 = ขยับตามได้, 0 = ต้องอยู่กับที่ (ผม มือ พื้นหลัง) */
    fun slimWeightAt(nx: Float, ny: Float): Float {
        if (!ready) prepare()
        return sample(slimWeight, nx * mw - 0.5f, ny * mh - 0.5f)
    }

    /** ความสว่างเทียบกับผิว ที่พิกัดสัดส่วน (nx, ny): ใช้เช็กว่าจุดต้นทางที่จะดึงมาเป็นผมสีเข้มหรือไม่ */
    fun lumFactorAt(nx: Float, ny: Float): Float {
        if (!ready) prepare()
        return sample(lumFactor, nx * mw - 0.5f, ny * mh - 0.5f)
    }

    private fun smooth01(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * ผสมผลลงในอาร์เรย์พิกเซลความละเอียดของ src (px.size = w*h)
     * - smooth: เกลี่ยผิวช่วงความถี่กลาง (สิว ฝ้า รอยคล้ำ) แต่เก็บเนื้อผิวละเอียดไว้บางส่วน (frequency separation)
     * - whiten: ยกความสว่างโดยคงเฉดสี ไม่ให้ผิวซีดเทา
     * - tone: สีผิว ชมพู(-) .. ทองแทน(+)
     */
    fun apply(
        px: IntArray, w: Int, h: Int,
        smooth: Float, whiten: Float, tone: Float,
        blemish: Float, texture: Float, fill: Float
    ) {
        if (!ready) prepare()
        if (smooth <= 0f && whiten <= 0f && tone == 0f && blemish <= 0f && fill <= 0f) return
        if (blemish > 0f) ensureBlemish()
        val keep = 0.25f + 0.70f * texture.coerceIn(0f, 1f)   // เก็บเนื้อผิวละเอียดไว้กี่ส่วน
        val x0 = floor(nx0 * w).toInt().coerceIn(0, w - 1)
        val x1 = floor(nx1 * w).toInt().coerceIn(0, w - 1)
        val y0 = floor(ny0 * h).toInt().coerceIn(0, h - 1)
        val y1 = floor(ny1 * h).toInt().coerceIn(0, h - 1)
        val sm = smooth * MAX_SMOOTH
        val wk = whiten * 0.30f
        val fxScale = mw.toFloat() / w
        val fyScale = mh.toFloat() / h

        for (y in y0..y1) {
            val fy = (y + 0.5f) * fyScale - 0.5f
            for (x in x0..x1) {
                val fx = (x + 0.5f) * fxScale - 0.5f
                val wgt = sample(weight, fx, fy)
                if (wgt < 0.01f) continue
                val i = y * w + x
                val c = px[i]
                var r = ((c shr 16) and 0xFF).toFloat()
                var g = ((c shr 8) and 0xFF).toFloat()
                var b = (c and 0xFF).toFloat()
                if (sm > 0f || blemish > 0f) {
                    val a = (sm + blemish * 0.6f).coerceAtMost(0.95f) * wgt
                    val texR = r - sample(orR, fx, fy) * 255f
                    val texG = g - sample(orG, fx, fy) * 255f
                    val texB = b - sample(orB, fx, fy) * 255f
                    // เป้าหมาย = ผิวที่เกลี่ยแล้ว + เนื้อผิวละเอียด (ต่างจากภาพย่อ) บางส่วน
                    var tr = sample(sr, fx, fy) * 255f + keep * texR
                    var tg = sample(sg, fx, fy) * 255f + keep * texG
                    var tb = sample(sb, fx, fy) * 255f + keep * texB
                    if (blemish > 0f) {
                        // ลบสิว/ฝ้า: ผสมกับผิวที่เกลี่ยแรงกว่า (รอยเล็กๆ หายไป เนื้อผิวเก็บครึ่งเดียว)
                        val br = sample(s2r, fx, fy) * 255f + keep * 0.5f * texR
                        val bg = sample(s2g, fx, fy) * 255f + keep * 0.5f * texG
                        val bb = sample(s2b, fx, fy) * 255f + keep * 0.5f * texB
                        tr += blemish * (br - tr)
                        tg += blemish * (bg - tg)
                        tb += blemish * (bb - tb)
                    }
                    r += a * (tr - r)
                    g += a * (tg - g)
                    b += a * (tb - b)
                }
                if (fill > 0f) {
                    // เติมเงา/รอยบุ๋มบนใบหน้า: ยกส่วนที่มืดกว่าค่าเฉลี่ยผิวขึ้น ให้หน้าอิ่มและเรียบเสมอกัน
                    val l0 = 0.299f * r + 0.587f * g + 0.114f * b
                    val lift = fill * wgt * 0.55f * max(0f, skinMeanY - l0)
                    r += lift
                    g += lift
                    b += lift
                }
                if (wk > 0f) {
                    val k = wk * wgt
                    val lum = 0.299f * r + 0.587f * g + 0.114f * b
                    if (lum > 1f) {
                        // ยกความสว่างโดยคูณทุกช่องด้วยตัวเลขเดียวกัน (คงเฉดสี) และไม่ให้ช่องใดล้น 255
                        val target = lum + k * (255f - lum) * 0.6f
                        var f = target / lum
                        val mx = max(r, max(g, b))
                        if (mx * f > 255f) f = 255f / mx
                        r *= f
                        g *= f
                        b *= f
                        val ny = lum * f
                        val desat = 1f - 0.4f * k   // ลดความอิ่มสีเล็กน้อยให้ผิวดูใสขึ้น
                        r = ny + (r - ny) * desat
                        g = ny + (g - ny) * desat
                        b = ny + (b - ny) * desat
                    }
                }
                if (tone != 0f) {
                    val t = abs(tone) * wgt
                    if (tone > 0f) {
                        r += 9f * t
                        g += 4f * t
                        b -= 9f * t
                    } else {
                        r += 8f * t
                        g -= 5f * t
                        b += 2f * t
                    }
                }
                px[i] = (0xFF shl 24) or (clamp255(r) shl 16) or (clamp255(g) shl 8) or clamp255(b)
            }
        }
    }

    private fun sample(a: FloatArray, fx: Float, fy: Float): Float {
        val x0 = floor(fx).toInt()
        val y0 = floor(fy).toInt()
        val tx = fx - x0
        val ty = fy - y0
        val xa = x0.coerceIn(0, mw - 1)
        val xb = (x0 + 1).coerceIn(0, mw - 1)
        val ya = y0.coerceIn(0, mh - 1)
        val yb = (y0 + 1).coerceIn(0, mh - 1)
        val top = a[ya * mw + xa] * (1f - tx) + a[ya * mw + xb] * tx
        val bottom = a[yb * mw + xa] * (1f - tx) + a[yb * mw + xb] * tx
        return top * (1f - ty) + bottom * ty
    }

    private fun clamp255(v: Float): Int =
        if (v <= 0f) 0 else if (v >= 255f) 255 else (v + 0.5f).toInt()
}
