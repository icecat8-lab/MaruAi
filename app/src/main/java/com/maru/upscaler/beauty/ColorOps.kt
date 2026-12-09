package com.maru.upscaler.beauty

/** ปรับสี + ฟิลเตอร์ ทำทีละพิกเซลบนอาร์เรย์ ARGB (ภาพทึบแสง) */
object ColorOps {

    /** คืน true ถ้ามีการเปลี่ยนสีจริง */
    fun apply(px: IntArray, p: BeautyParams): Boolean {
        val preset = FILTERS[p.filter.coerceIn(0, FILTERS.size - 1)]
        val k = p.filterStrength.coerceIn(0f, 1f)
        val brightness = p.brightness + preset.brightness * k
        val contrast = p.contrast + preset.contrast * k
        val saturation = p.saturation + preset.saturation * k
        val warmth = p.warmth + preset.warmth * k
        val tint = preset.tint * k
        val fade = preset.fade * k
        val mono = preset.mono * k

        if (brightness == 0f && contrast == 0f && saturation == 0f && warmth == 0f &&
            tint == 0f && fade == 0f && mono == 0f
        ) return false

        val brightAdd = brightness * 70f
        val contrastFactor = if (contrast >= 0f) 1f + contrast * 0.9f else 1f + contrast * 0.7f
        val satFactor = (1f + saturation).coerceIn(0f, 2.5f)
        val redAdd = warmth * 22f
        val blueSub = warmth * 22f
        val greenAdd = tint * 14f
        val fadeLift = fade * 45f
        val fadeScale = 1f - fadeLift / 255f

        for (i in px.indices) {
            val c = px[i]
            var r = ((c shr 16) and 0xFF).toFloat() + redAdd
            var g = ((c shr 8) and 0xFF).toFloat() + greenAdd
            var b = (c and 0xFF).toFloat() - blueSub

            r = (r - 128f) * contrastFactor + 128f + brightAdd
            g = (g - 128f) * contrastFactor + 128f + brightAdd
            b = (b - 128f) * contrastFactor + 128f + brightAdd

            val gray = 0.299f * r + 0.587f * g + 0.114f * b
            r = gray + (r - gray) * satFactor
            g = gray + (g - gray) * satFactor
            b = gray + (b - gray) * satFactor

            if (mono > 0f) {
                val g2 = 0.299f * r + 0.587f * g + 0.114f * b
                r += (g2 - r) * mono
                g += (g2 - g) * mono
                b += (g2 - b) * mono
            }

            if (fade > 0f) {
                r = r * fadeScale + fadeLift
                g = g * fadeScale + fadeLift
                b = b * fadeScale + fadeLift
            }

            px[i] = (0xFF shl 24) or (clamp255(r) shl 16) or (clamp255(g) shl 8) or clamp255(b)
        }
        return true
    }

    private fun clamp255(v: Float): Int =
        if (v <= 0f) 0 else if (v >= 255f) 255 else (v + 0.5f).toInt()
}
