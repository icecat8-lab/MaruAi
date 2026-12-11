package com.maru.upscaler.beauty

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * ปรับสี + ฟิลเตอร์ ทำบนอาร์เรย์ ARGB (ภาพทึบแสง) ด้วยวิธีแบบแอปแต่งรูปมืออาชีพ:
 * - ความสว่างเป็นเส้นโค้งแกมมา (ไม่ดันสีดำให้เทา) คอนทราสต์เป็นเส้นโค้งรูปตัว S (ไม่ตัดไฮไลต์/เงา)
 * - โทนอุ่น/เย็นเป็นการคูณสีของแต่ละช่อง ไม่ใช่บวกสีทื่อๆ
 * - ความสดแบบ vibrance: เพิ่มให้สีจืดมากกว่าสีที่จัดอยู่แล้ว และเบาลงกับสีผิว ผิวคนจึงไม่ส้มจัด
 * - split toning: เติมสีในส่วนมืดและส่วนสว่างต่างกัน (เช่น เงาเขียวอมฟ้า ไฮไลต์อุ่น)
 */
object ColorOps {
    private const val FADE_LIFT = 0.09f

    /** คืน true ถ้ามีการเปลี่ยนสีจริง */
    fun apply(px: IntArray, p: BeautyParams): Boolean {
        val preset = FILTERS[p.filter.coerceIn(0, FILTERS.size - 1)]
        val k = p.filterStrength.coerceIn(0f, 1f)
        val brightness = p.brightness + preset.brightness * k
        val contrast = p.contrast + preset.contrast * k
        val saturation = (p.saturation + preset.saturation * k).coerceIn(-1f, 1.2f)
        val warmth = p.warmth + preset.warmth * k
        val tint = preset.tint * k
        val fade = preset.fade * k
        val mono = preset.mono * k
        val shR = preset.shadowR * k
        val shG = preset.shadowG * k
        val shB = preset.shadowB * k
        val hiR = preset.highR * k
        val hiG = preset.highG * k
        val hiB = preset.highB * k
        val toning = shR != 0f || shG != 0f || shB != 0f || hiR != 0f || hiG != 0f || hiB != 0f

        if (brightness == 0f && contrast == 0f && saturation == 0f && warmth == 0f &&
            tint == 0f && fade == 0f && mono == 0f && !toning
        ) return false

        val lutR = buildLut(1f + warmth * 0.10f, brightness, contrast, fade)
        val lutG = buildLut(1f + tint * 0.06f, brightness, contrast, fade)
        val lutB = buildLut(1f - warmth * 0.10f, brightness, contrast, fade)

        for (i in px.indices) {
            val c = px[i]
            var r = lutR[(c shr 16) and 0xFF]
            var g = lutG[(c shr 8) and 0xFF]
            var b = lutB[c and 0xFF]
            val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f

            if (toning) {
                val sw = (1f - lum) * (1f - lum)
                val hw = lum * lum
                r += shR * sw + hiR * hw
                g += shG * sw + hiG * hw
                b += shB * sw + hiB * hw
            }

            if (saturation != 0f) {
                val mx = max(r, max(g, b))
                val mn = min(r, min(g, b))
                val sat = (mx - mn) / 255f
                val f: Float
                if (saturation > 0f) {
                    var boost = saturation * (1f - 0.7f * sat)
                    // สีผิว (แดง > เขียว > น้ำเงิน และไม่จัดมาก) เพิ่มความสดเบาลง
                    if (r > g && g > b && (r - b) > 20f && sat < 0.6f) boost *= 0.55f
                    f = 1f + boost
                } else {
                    f = 1f + saturation
                }
                val gray = lum * 255f
                r = gray + (r - gray) * f
                g = gray + (g - gray) * f
                b = gray + (b - gray) * f
            }

            if (mono > 0f) {
                val g2 = 0.299f * r + 0.587f * g + 0.114f * b
                r += (g2 - r) * mono
                g += (g2 - g) * mono
                b += (g2 - b) * mono
            }

            px[i] = (0xFF shl 24) or (clamp255(r) shl 16) or (clamp255(g) shl 8) or clamp255(b)
        }
        return true
    }

    /** ตารางแปลงค่า 0..255 ของหนึ่งช่องสี: ตัวคูณสี -> แกมมา(ความสว่าง) -> เส้นโค้ง S(คอนทราสต์) -> ยกดำ(fade) */
    private fun buildLut(gain: Float, brightness: Float, contrast: Float, fade: Float): FloatArray {
        val lut = FloatArray(256)
        val gamma = 2.0.pow((-brightness * 0.9f).toDouble()).toFloat()
        for (i in 0..255) {
            var v = (i / 255f * gain).coerceIn(0f, 1f)
            if (gamma != 1f) v = v.pow(gamma)
            if (contrast > 0f) {
                val s = v * v * (3f - 2f * v)
                v += (s - v) * (contrast * 0.9f).coerceAtMost(1f)
            } else if (contrast < 0f) {
                v = 0.5f + (v - 0.5f) * (1f + contrast * 0.7f)
            }
            if (fade > 0f) {
                val lift = FADE_LIFT * fade
                v = lift + v * (1f - lift - 0.03f * fade)
            }
            lut[i] = v.coerceIn(0f, 1f) * 255f
        }
        return lut
    }

    private fun clamp255(v: Float): Int =
        if (v <= 0f) 0 else if (v >= 255f) 255 else (v + 0.5f).toInt()
}
