package com.maru.upscaler.beauty

import android.graphics.Bitmap

/**
 * ประมวลผลภาพทั้งหมดตามลำดับ: ผิว -> รูปทรงใบหน้า -> สี/ฟิลเตอร์
 * ผลของสองขั้นแรก (ซึ่งหนัก) ถูกจำไว้ ถ้าผู้ใช้ปรับแค่สี/ฟิลเตอร์จะไม่ต้องคำนวณใหม่
 * ใช้ได้ทั้งภาพพรีวิวขนาดเล็กและภาพความละเอียดเต็มตอนบันทึก (ตำแหน่งใบหน้าเก็บเป็นสัดส่วน 0..1)
 */
class BeautyRenderer(private val base: Bitmap, private val faces: List<FaceGeo>) {

    private val w = base.width
    private val h = base.height
    private val basePx: IntArray = IntArray(w * h).also { base.getPixels(it, 0, w, 0, 0, w, h) }

    private var skin: SkinStage? = null
    private var geoPx: IntArray? = null
    private var geoSmooth = -1f
    private var geoWhiten = -1f
    private var geoSlim = -1f
    private var geoEyes = -1f

    @Synchronized
    fun render(p: BeautyParams): Bitmap {
        val px = geometry(p).copyOf()
        ColorOps.apply(px, p)
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun geometry(p: BeautyParams): IntArray {
        val needSkin = faces.isNotEmpty() && (p.smooth > 0f || p.whiten > 0f)
        val needShape = faces.isNotEmpty() && (p.slim > 0f || p.eyes > 0f)
        if (!needSkin && !needShape) return basePx

        val cached = geoPx
        if (cached != null && geoSmooth == p.smooth && geoWhiten == p.whiten &&
            geoSlim == p.slim && geoEyes == p.eyes
        ) return cached

        val px = basePx.copyOf()
        if (needSkin) {
            var stage = skin
            if (stage == null) {
                stage = SkinStage(base, faces)
                stage.prepare()
                skin = stage
            }
            stage.apply(px, w, h, p.smooth, p.whiten)
        }
        if (needShape) Reshape.apply(px, w, h, faces, p.slim, p.eyes)

        geoPx = px
        geoSmooth = p.smooth
        geoWhiten = p.whiten
        geoSlim = p.slim
        geoEyes = p.eyes
        return px
    }
}
