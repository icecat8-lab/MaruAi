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
    val slim: Float = 0f,            // หน้าเรียว
    val eyes: Float = 0f,            // ตาโต
    val personOnly: Boolean = true   // ฟิลเตอร์/ปรับสี ใช้เฉพาะตัวคน ไม่แตะพื้นหลัง
)

/** ฟิลเตอร์สำเร็จรูป: ชุดค่าปรับสีที่ผสมกับค่าที่ผู้ใช้ปรับเอง */
class FilterPreset(
    val nameTh: String,
    val nameEn: String,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,    // + = เขียวขึ้น, - = ม่วงชมพูขึ้น
    val fade: Float = 0f,    // ยกระดับสีดำให้ดูฟิล์มจางๆ
    val mono: Float = 0f     // 1 = ขาวดำเต็มที่
)

val FILTERS: List<FilterPreset> = listOf(
    FilterPreset("ต้นฉบับ", "Original"),
    FilterPreset("สดใส", "Vivid", brightness = 0.03f, contrast = 0.18f, saturation = 0.35f, warmth = 0.05f),
    FilterPreset("นุ่มละมุน", "Soft", brightness = 0.08f, contrast = -0.12f, saturation = -0.05f, warmth = 0.12f, tint = -0.05f, fade = 0.15f),
    FilterPreset("ขาวใส", "Bright", brightness = 0.18f, contrast = -0.05f, saturation = -0.10f, warmth = -0.06f, fade = 0.08f),
    FilterPreset("ครีม", "Cream", brightness = 0.06f, contrast = -0.05f, saturation = -0.08f, warmth = 0.30f, tint = -0.03f, fade = 0.18f),
    FilterPreset("ฟิล์ม", "Film", contrast = 0.10f, saturation = -0.12f, warmth = 0.10f, tint = 0.04f, fade = 0.25f),
    FilterPreset("วินเทจ", "Vintage", brightness = -0.02f, contrast = 0.05f, saturation = -0.25f, warmth = 0.35f, tint = 0.05f, fade = 0.30f),
    FilterPreset("ขาวดำ", "B&W", contrast = 0.15f, fade = 0.05f, mono = 1f)
)
