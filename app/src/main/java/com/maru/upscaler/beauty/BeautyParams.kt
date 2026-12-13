package com.maru.upscaler.beauty

import android.graphics.PointF

/** หนึ่งเส้นที่ผู้ใช้ปาดด้วยแปรงรีทัช: kind 0 = ลบจุด, 1 = ปัดเนียน, 2 = ปัดขาว; พิกัดเป็นสัดส่วน 0..1 ของภาพ */
class BrushStroke(val kind: Int, val radius: Float, val points: List<PointF>)

/** ค่าทั้งหมดที่ผู้ใช้ปรับในหน้าแต่งรูป (ค่า 0..1 ยกเว้นที่ระบุว่า -1..1) */
data class BeautyParams(
    // ฟิลเตอร์ / ปรับสี
    val filter: Int = 0,
    val filterStrength: Float = 1f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    // ปรับแต่งรูปหน้า
    val slim: Float = 0f,
    val vChin: Float = 0f,
    val nose: Float = 0f,
    val lips: Float = 0f,            // -1..1 (เล็กลง .. ใหญ่ขึ้น)
    // สัดส่วน
    val legs: Float = 0f,
    val bodySlim: Float = 0f,
    // AI เสริมความงาม / รีทัชอัตโนมัติ
    val aiStyle: Int = 0,            // 0 = ปิด, 1.. = สไตล์ใน AI_STYLES
    val aiStrength: Float = 0.7f,
    val auto: Float = 0f,
    // ทำผม
    val hairColor: Int = -1,         // -1 = ไม่เปลี่ยนสี
    val hairStrength: Float = 0.85f,
    val hairShine: Float = 0f,
    // เมคอัพ
    val lipColor: Int = -1,
    val lipStrength: Float = 0.7f,
    val blushColor: Int = -1,
    val blushStrength: Float = 0.6f,
    val shadowColor: Int = -1,
    val shadowStrength: Float = 0.6f,
    val brows: Float = 0f,
    // ใบหน้าอิ่มเอิบ
    val plumpCheek: Float = 0f,
    val plumpForehead: Float = 0f,
    val fillShadow: Float = 0f,
    // ดวงตา
    val eyes: Float = 0f,
    val eyeBright: Float = 0f,
    val darkCircle: Float = 0f,
    // คอนทัวร์
    val contourShadow: Float = 0f,
    val contourLight: Float = 0f,
    // โทนสีผิว / รายละเอียดผิว
    val whiten: Float = 0f,
    val skinTone: Float = 0f,        // ชมพู(-) .. ทองแทน(+)
    val smooth: Float = 0f,
    val blemish: Float = 0f,
    val texture: Float = 0.65f,      // เก็บเนื้อผิวไว้มากน้อย (ค่ามาก = ผิวธรรมชาติ)
    // เสริมไฟ
    val light: Float = 0f,
    val lightDir: Float = 0f,        // -1 = ไฟจากซ้าย .. 1 = ไฟจากขวา
    // รีทัชด้วยแปรง
    val strokes: List<BrushStroke> = emptyList()
)

/** ส่วนที่ต้องคำนวณหนักและไม่เกี่ยวกับสี/ฟิลเตอร์ ใช้เป็นกุญแจจำผลลัพธ์ */
fun BeautyParams.geometryKey(): BeautyParams = copy(
    filter = 0, filterStrength = 1f, brightness = 0f, contrast = 0f, saturation = 0f, warmth = 0f,
    strokes = emptyList()
)

// ============================================================ สไตล์ AI และรีทัชอัตโนมัติ

/** ชุดค่าสำเร็จรูปที่ผสมหลายฟีเจอร์ให้ผลลัพธ์ในปุ่มเดียว (ใช้กฎที่ตั้งไว้ ไม่ใช่โมเดล AI ที่สร้างภาพ) */
class AiStyle(
    val nameTh: String,
    val nameEn: String,
    val smooth: Float,
    val whiten: Float,
    val eyes: Float,
    val slim: Float,
    val dark: Float,
    val fill: Float,
    val shadow: Float = 0f,
    val light: Float = 0f,
    val blush: Int = -1,
    val lip: Int = -1,
    val bright: Float = 0f
)

val AI_STYLES: List<AiStyle> = listOf(
    AiStyle("ธรรมชาติ", "Natural", smooth = 0.35f, whiten = 0.12f, eyes = 0.10f, slim = 0.08f, dark = 0.25f, fill = 0.15f),
    AiStyle("ใสละมุน", "Glow", smooth = 0.45f, whiten = 0.30f, eyes = 0.12f, slim = 0.10f, dark = 0.35f, fill = 0.25f, bright = 0.04f),
    AiStyle("หวานนุ่ม", "Sweet", smooth = 0.45f, whiten = 0.22f, eyes = 0.22f, slim = 0.15f, dark = 0.30f, fill = 0.20f, blush = 0, lip = 0),
    AiStyle("มีมิติ", "Sculpted", smooth = 0.25f, whiten = 0.08f, eyes = 0.08f, slim = 0.18f, dark = 0.20f, fill = 0.10f, shadow = 0.45f, light = 0.45f)
)

/** ค่าจริงที่ใช้ประมวลผล: รวมผลของสไตล์ AI และรีทัชอัตโนมัติเข้ากับสิ่งที่ผู้ใช้ปรับเอง */
fun BeautyParams.effective(): BeautyParams {
    var p = this
    if (aiStyle in 1..AI_STYLES.size) {
        val a = AI_STYLES[aiStyle - 1]
        val k = aiStrength
        p = p.copy(
            smooth = (p.smooth + a.smooth * k).coerceAtMost(1f),
            whiten = (p.whiten + a.whiten * k).coerceAtMost(1f),
            eyes = (p.eyes + a.eyes * k).coerceAtMost(1f),
            slim = (p.slim + a.slim * k).coerceAtMost(1f),
            darkCircle = (p.darkCircle + a.dark * k).coerceAtMost(1f),
            fillShadow = (p.fillShadow + a.fill * k).coerceAtMost(1f),
            contourShadow = (p.contourShadow + a.shadow * k).coerceAtMost(1f),
            contourLight = (p.contourLight + a.light * k).coerceAtMost(1f),
            brightness = (p.brightness + a.bright * k).coerceAtMost(1f)
        )
        if (a.blush >= 0 && p.blushColor < 0) p = p.copy(blushColor = a.blush, blushStrength = 0.6f * k)
        if (a.lip >= 0 && p.lipColor < 0) p = p.copy(lipColor = a.lip, lipStrength = 0.5f * k)
    }
    if (auto > 0f) {
        val k = auto
        p = p.copy(
            smooth = (p.smooth + 0.55f * k).coerceAtMost(1f),
            whiten = (p.whiten + 0.15f * k).coerceAtMost(1f),
            darkCircle = (p.darkCircle + 0.50f * k).coerceAtMost(1f),
            eyes = (p.eyes + 0.12f * k).coerceAtMost(1f),
            slim = (p.slim + 0.10f * k).coerceAtMost(1f),
            fillShadow = (p.fillShadow + 0.25f * k).coerceAtMost(1f)
        )
    }
    return p
}

// ============================================================ สีเมคอัพและสีผม (ARGB)

val LIP_COLORS: List<Int> = listOf(
    0xFFD95A78.toInt(), // ชมพูกุหลาบ
    0xFFE8705A.toInt(), // ส้มคอรัล
    0xFFC62833.toInt(), // แดงคลาสสิก
    0xFFC98C7C.toInt(), // นู้ด
    0xFF9B2D5E.toInt(), // เบอร์รี
    0xFFEB6A3A.toInt()  // ส้มสด
)

val BLUSH_COLORS: List<Int> = listOf(
    0xFFF08CA0.toInt(), // ชมพู
    0xFFF2A07B.toInt(), // พีช
    0xFFE8756B.toInt(), // คอรัล
    0xFFD9667E.toInt()  // กุหลาบ
)

val SHADOW_COLORS: List<Int> = listOf(
    0xFF8C6A55.toInt(), // น้ำตาล
    0xFFC98B93.toInt(), // โรสโกลด์
    0xFF8E78A8.toInt(), // ม่วง
    0xFFC8A25A.toInt(), // ทอง
    0xFF5A5560.toInt()  // สโมกกี้
)

val HAIR_COLORS: List<Int> = listOf(
    0xFF1A1A1E.toInt(), // ดำ
    0xFF3B2417.toInt(), // น้ำตาลเข้ม
    0xFF6B3A22.toInt(), // เกาลัด
    0xFFA0642F.toInt(), // คาราเมล
    0xFFD9B26A.toInt(), // บลอนด์
    0xFF9AA0A6.toInt(), // เทาอ่อน
    0xFFA6342B.toInt(), // แดง
    0xFFE27BA3.toInt(), // ชมพู
    0xFF7A4BB5.toInt(), // ม่วง
    0xFF3A6FD8.toInt(), // น้ำเงิน
    0xFF2AA198.toInt()  // เขียวหยก
)

// ============================================================ รายการโหมดรีทัช (เรียงตามหน้าเมนู)

class RetouchMode(val id: Int, val nameTh: String, val nameEn: String)

val RETOUCH_MODES: List<RetouchMode> = listOf(
    RetouchMode(0, "ปรับแต่ง", "Shape"),
    RetouchMode(1, "สัดส่วน", "Body"),
    RetouchMode(2, "AI เสริมความงาม", "AI Beauty"),
    RetouchMode(3, "ทำผม", "Hair"),
    RetouchMode(4, "เมคอัพ", "Makeup"),
    RetouchMode(5, "ใบหน้าอิ่มเอิบ", "Plump"),
    RetouchMode(6, "ดวงตา", "Eyes"),
    RetouchMode(7, "คอนทัวร์", "Contour"),
    RetouchMode(8, "โทนสีผิว", "Skin tone"),
    RetouchMode(9, "รายละเอียดผิว", "Skin detail"),
    RetouchMode(10, "เสริมไฟ", "Lighting"),
    RetouchMode(11, "รีทัชอัตโนมัติ", "Auto retouch"),
    RetouchMode(12, "รีทัช", "Retouch")
)

// ============================================================ ฟิลเตอร์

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
    val tint: Float = 0f,
    val fade: Float = 0f,
    val mono: Float = 0f,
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

/** จุดสัดส่วน 0..1 ที่ใช้ในแปรงรีทัช (ให้ UI สร้างได้โดยไม่ต้อง import android.graphics เอง) */
fun brushPoint(x: Float, y: Float): PointF = PointF(x, y)
