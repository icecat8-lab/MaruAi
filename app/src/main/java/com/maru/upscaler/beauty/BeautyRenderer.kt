package com.maru.upscaler.beauty

import android.graphics.Bitmap

/**
 * ประมวลผลภาพทั้งหมดตามลำดับ: ผิว -> รูปทรงใบหน้า -> สี/ฟิลเตอร์
 * ผลของสองขั้นแรก (ซึ่งหนัก) ถูกจำไว้ ถ้าผู้ใช้ปรับแค่สี/ฟิลเตอร์จะไม่ต้องคำนวณใหม่
 * ใช้ได้ทั้งภาพพรีวิวขนาดเล็กและภาพความละเอียดเต็มตอนบันทึก (ตำแหน่งใบหน้าเก็บเป็นสัดส่วน 0..1)
 */
class BeautyRenderer(
    private val base: Bitmap,
    private val faces: List<FaceGeo>,
    private val person: PersonMask? = null
) {

    private val w = base.width
    private val h = base.height
    private val basePx: IntArray = IntArray(w * h).also { base.getPixels(it, 0, w, 0, 0, w, h) }

    private var skin: SkinStage? = null
    private var geoPx: IntArray? = null
    private var geoSmooth = -1f
    private var geoWhiten = -1f
    private var geoTone = 2f
    private var geoSlim = -1f
    private var geoEyes = -1f

    @Synchronized
    fun render(p: BeautyParams): Bitmap {
        val geo = geometry(p)
        val px = geo.copyOf()
        val changed = ColorOps.apply(px, p)
        val mask = person
        // ฟิลเตอร์/ปรับสีใช้เฉพาะตัวคนเสมอ (ถ้าหาตัวคนเจอ): พื้นหลังคืนเป็นพิกเซลก่อนปรับสี
        if (changed && mask != null) restoreBackground(px, geo, mask)
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun restoreBackground(edited: IntArray, original: IntArray, mask: PersonMask) {
        for (y in 0 until h) {
            val ny = (y + 0.5f) / h
            for (x in 0 until w) {
                val a = mask.sample((x + 0.5f) / w, ny)
                if (a >= 0.999f) continue
                val i = y * w + x
                if (a <= 0.001f) {
                    edited[i] = original[i]
                    continue
                }
                val e = edited[i]
                val o = original[i]
                val r = mix((o shr 16) and 0xFF, (e shr 16) and 0xFF, a)
                val g = mix((o shr 8) and 0xFF, (e shr 8) and 0xFF, a)
                val b = mix(o and 0xFF, e and 0xFF, a)
                edited[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    private fun mix(orig: Int, edited: Int, a: Float): Int {
        val v = orig + a * (edited - orig)
        return if (v <= 0f) 0 else if (v >= 255f) 255 else (v + 0.5f).toInt()
    }

    private fun geometry(p: BeautyParams): IntArray {
        val needSkin = faces.isNotEmpty() && (p.smooth > 0f || p.whiten > 0f || p.skinTone != 0f)
        val needShape = faces.isNotEmpty() && (p.slim > 0f || p.eyes > 0f)
        if (!needSkin && !needShape) return basePx

        val cached = geoPx
        if (cached != null && geoSmooth == p.smooth && geoWhiten == p.whiten && geoTone == p.skinTone &&
            geoSlim == p.slim && geoEyes == p.eyes
        ) return cached

        val px = basePx.copyOf()
        // หน้ากากผิวใช้ทั้งตอนเกลี่ยผิวและตอนทำหน้าเรียว (ให้ผมกับมือไม่ขยับตาม)
        var stage = skin
        if (stage == null && (needSkin || p.slim > 0f)) {
            stage = SkinStage(base, faces)
            stage.prepare()
            skin = stage
        }
        if (needSkin && stage != null) stage.apply(px, w, h, p.smooth, p.whiten, p.skinTone)
        if (needShape) Reshape.apply(px, w, h, faces, p.slim, p.eyes, stage)

        geoPx = px
        geoSmooth = p.smooth
        geoWhiten = p.whiten
        geoTone = p.skinTone
        geoSlim = p.slim
        geoEyes = p.eyes
        return px
    }
}
