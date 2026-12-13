package com.maru.upscaler.beauty

import android.graphics.Bitmap

/**
 * ประมวลผลภาพตามลำดับ: ผิว -> ผม -> เมคอัพ -> ดวงตา/คอนทัวร์ -> เสริมไฟ -> รูปทรงใบหน้า -> สัดส่วนร่างกาย
 * -> สี/ฟิลเตอร์ (เฉพาะตัวคน) -> แปรงรีทัช
 * ผลของขั้นหนักก่อนสี/ฟิลเตอร์ถูกจำไว้ ถ้าผู้ใช้ปรับแค่สี/ฟิลเตอร์หรือแปรงจะไม่ต้องคำนวณใหม่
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
    private var hair: HairStage? = null
    private var geoPx: IntArray? = null
    private var geoKey: BeautyParams? = null

    @Synchronized
    fun render(requested: BeautyParams): Bitmap {
        val p = requested.effective()
        val geo = geometry(p)
        val px = geo.copyOf()
        val changed = ColorOps.apply(px, p)
        val mask = person
        // ฟิลเตอร์/ปรับสีใช้เฉพาะตัวคนเสมอ (ถ้าหาตัวคนเจอ): พื้นหลังคืนเป็นพิกเซลก่อนปรับสี
        if (changed && mask != null) restoreBackground(px, geo, mask)
        if (p.strokes.isNotEmpty()) BrushOps.apply(px, w, h, p.strokes)
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun geometry(p: BeautyParams): IntArray {
        val key = p.geometryKey()
        val cached = geoPx
        if (cached != null && geoKey == key) return cached

        val hasFaces = faces.isNotEmpty()
        val needSkin = hasFaces && (p.smooth > 0f || p.whiten > 0f || p.skinTone != 0f || p.blemish > 0f || p.fillShadow > 0f)
        val needFaceStage = hasFaces && (needSkin || p.slim > 0f || p.vChin > 0f || p.contourShadow > 0f || p.contourLight > 0f)
        val needHair = hasFaces && person != null && (p.hairColor in HAIR_COLORS.indices || p.hairShine > 0f)
        val needMakeup = hasFaces && (p.lipColor in LIP_COLORS.indices || p.blushColor in BLUSH_COLORS.indices ||
            p.shadowColor in SHADOW_COLORS.indices || p.brows > 0f)
        val needFaceOps = hasFaces && (p.darkCircle > 0f || p.eyeBright > 0f || p.contourShadow > 0f || p.contourLight > 0f)
        val needLight = p.light > 0f
        val needShape = hasFaces && (p.slim > 0f || p.vChin > 0f || p.eyes > 0f || p.nose > 0f || p.lips != 0f ||
            p.plumpCheek > 0f || p.plumpForehead > 0f)
        val needBody = person != null && (p.legs > 0f || p.bodySlim > 0f)

        if (!needSkin && !needHair && !needMakeup && !needFaceOps && !needLight && !needShape && !needBody) {
            geoPx = null
            geoKey = null
            return basePx
        }

        val px = basePx.copyOf()
        var stage = skin
        if (stage == null && needFaceStage) {
            stage = SkinStage(base, faces)
            stage.prepare()
            skin = stage
        }
        if (needSkin && stage != null) {
            stage.apply(px, w, h, p.smooth, p.whiten, p.skinTone, p.blemish, p.texture, p.fillShadow)
        }
        if (needHair) {
            var hs = hair
            if (hs == null) {
                hs = HairStage(base, faces, person)
                hair = hs
            }
            hs.apply(px, w, h, p.hairColor in HAIR_COLORS.indices,
                if (p.hairColor in HAIR_COLORS.indices) HAIR_COLORS[p.hairColor] else 0, p.hairStrength, p.hairShine)
        }
        if (needMakeup) MakeupOps.apply(px, w, h, faces, p)
        if (needFaceOps) FaceOps.applyFace(px, w, h, faces, p, stage)
        if (needLight) FaceOps.relight(px, w, h, faces, person, p.light, p.lightDir)
        if (needShape) Reshape.apply(px, w, h, faces, p, stage)
        if (needBody) BodyOps.apply(px, w, h, person, p.legs, p.bodySlim)

        geoPx = px
        geoKey = key
        return px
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
}
