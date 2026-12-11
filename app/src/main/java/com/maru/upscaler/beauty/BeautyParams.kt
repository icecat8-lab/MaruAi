package com.maru.upscaler.beauty

/** ค่าทั้งหมดที่ผู้ใช้ปรับในหน้าแต่งรูป (ค่า 0..1 ยกเว้นที่ระบุว่า -1..1) */
data class BeautyParams(
    val filter: Int = 0,             // ลำดับใน FILTERS (0 = ต้นฉบับ)
    val filterStrength: Float = 1f,  // ความแรงของฟิลเตอร์ 0..1
    val brightness: Float = 0f,      // ความสว่าง -1..1
    val contrast: Float = 0f,        // คอนทราสต์ -1..1
    val saturation: Float = 0f,      // ความสด -1..1
    val warmth: Float = 0f,          // โทนอุ่น(+)/เย็น(-) -1..1
    val smooth: Float = 0f,          // ผิวเรียบเนียน
    val whiten: Float = 0f,          // ผิวสว่างขึ้น
    val skinTone: Float = 0f,        // สีผิว: ชมพู(-) .. ทองแทน(+) -1..1
    val slim: Float = 0f,            // หน้าเรียว
    val eyes: Float = 0f             // ตาโต
)

/**
 * ฟิลเตอร์สำเร็จรูป: ชุดค่าปรับสีที่ผสมกับค่าที่ผู้ใช้ปรับเอง
 * shadow* / high* คือสีที่เติมในส่วนมืด/ส่วนสว่าง (split toning, หน่วย 0..255) แบบที่แอปแต่งรูปมืออาชีพใช้
 */
class FilterPreset(
    val nameTh: String,
    val nameEn: String,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,    // + = เขียวขึ้น, - = ม่วงชมพูขึ้น
    val fade: Float = 0f,    // ยกระดับสีดำให้ดูฟิล์มจางๆ
    val mono: Float = 0f,    // 1 = ขาวดำเต็มที่
    val shadowR: Float = 0f,
    val shadowG: Float = 0f,
    val shadowB: Float = 0f,
    val highR: Float = 0f,
    val highG: Float = 0f,
    val highB: Float = 0f
)

val FILTERS: List<FilterPreset> = listOf(
    FilterPreset("ต้นฉบับ", "Original"),
    FilterPreset(
        "ผิวใส", "Glow",
        brightness = 0.10f, contrast = -0.04f, saturation = -0.04f, warmth = 0.03f, fade = 0.06f,
        highR = 5f, highG = 2f
    ),
    FilterPreset(
        "พีช", "Peach",
        brightness = 0.05f, contrast = -0.03f, saturation = 0.05f, warmth = 0.14f, tint = -0.03f, fade = 0.08f,
        shadowR = 2f, shadowB = 4f, highR = 8f, highG = 1f, highB = -2f
    ),
    FilterPreset(
        "ครีม", "Cream",
        brightness = 0.05f, contrast = -0.06f, saturation = -0.10f, warmth = 0.26f, fade = 0.14f,
        highR = 6f, highG = 3f, highB = -4f
    ),
    FilterPreset(
        "ขาวใส", "Clear",
        brightness = 0.14f, saturation = -0.08f, warmth = -0.05f, fade = 0.04f,
        shadowR = -1f, shadowB = 5f, highG = 2f, highB = 3f
    ),
    FilterPreset("สดใส", "Vivid", brightness = 0.03f, contrast = 0.18f, saturation = 0.35f, warmth = 0.03f),
    FilterPreset(
        "ฟิล์ม", "Film",
        contrast = 0.10f, saturation = -0.10f, warmth = 0.06f, fade = 0.20f,
        shadowR = -6f, shadowG = 2f, shadowB = 8f, highR = 8f, highG = 3f, highB = -6f
    ),
    FilterPreset(
        "วินเทจ", "Vintage",
        brightness = -0.02f, contrast = 0.04f, saturation = -0.22f, warmth = 0.30f, tint = 0.04f, fade = 0.28f,
        shadowR = 4f, shadowG = 2f, shadowB = -4f
    ),
    FilterPreset(
        "มู้ดดี้", "Moody",
        brightness = -0.08f, contrast = 0.18f, saturation = -0.15f, warmth = -0.02f, fade = 0.06f,
        shadowR = -6f, shadowB = 8f, highR = 4f, highG = 1f, highB = -2f
    ),
    FilterPreset("ขาวดำ", "B&W", contrast = 0.18f, fade = 0.04f, mono = 1f)
)
