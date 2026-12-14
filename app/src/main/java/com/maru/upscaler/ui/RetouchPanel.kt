package com.maru.upscaler.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maru.upscaler.beauty.AI_STYLES
import com.maru.upscaler.beauty.BLUSH_COLORS
import com.maru.upscaler.beauty.BeautyParams
import com.maru.upscaler.beauty.HAIR_COLORS
import com.maru.upscaler.beauty.LIP_COLORS
import com.maru.upscaler.beauty.RETOUCH_MODES
import com.maru.upscaler.beauty.SHADOW_COLORS

/** ปุ่มโหมดรีทัชกลมพร้อมไอคอนและชื่อ (หน้าเลือกโหมด) */
@Composable
internal fun ModeButton(mode: Int, label: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(76.dp)
            .iosClickable(pressedScale = 0.94f, role = Role.Button, onClick = onClick)
    ) {
        Box(
            modifier = Modifier.size(58.dp).clip(CircleShape).background(cs.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            RetouchIcon(kind = mode, tint = cs.onBackground, modifier = Modifier.size(28.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            color = cs.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.height(32.dp)
        )
    }
}

/** แถวหัวของโหมด: ปุ่มย้อนกลับ ชื่อโหมด และรีเซ็ต */
@Composable
internal fun ModeHeader(title: String, resetLabel: String, canReset: Boolean, onBack: () -> Unit, onReset: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(34.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(cs.surfaceVariant)
                .iosClickable { onBack() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = cs.onBackground,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = title,
            color = cs.onBackground,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f).padding(start = 10.dp),
            maxLines = 1
        )
        Text(
            text = resetLabel,
            color = if (canReset) cs.onBackground else cs.onSurfaceVariant.copy(alpha = 0.4f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .iosClickable(enabled = canReset) { onReset() }
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/** แถวสีให้เลือก (วงกลมสี) พร้อมปุ่ม "ไม่ใช้" เป็นวงกลมขีดทแยง */
@Composable
internal fun SwatchRow(colors: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(40.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(cs.surfaceVariant)
                .border(2.dp, if (selected < 0) cs.onBackground else Color.Transparent, CircleShape)
                .iosClickable(pressedScale = 0.92f, role = Role.RadioButton) { onSelect(-1) },
            contentAlignment = Alignment.Center
        ) {
            val slash = cs.onSurfaceVariant
            Canvas(modifier = Modifier.size(16.dp)) {
                drawLine(slash, Offset(0f, size.height), Offset(size.width, 0f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        colors.forEachIndexed { i, argb ->
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(2.dp, if (selected == i) cs.onBackground else Color.Transparent, CircleShape)
                    .iosClickable(pressedScale = 0.92f, role = Role.RadioButton) { onSelect(i) }
            )
        }
    }
}

/** แถวตัวเลือกเป็นแคปซูลเลื่อนได้ (สไตล์ AI, โทนผิวสำเร็จรูป) */
@Composable
internal fun ChipRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(40.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(if (on) cs.onBackground else cs.surfaceVariant)
                    .iosClickable(pressedScale = 0.95f, role = Role.RadioButton) { onSelect(i) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (on) cs.background else cs.onSurface,
                    fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SmallPill(text: String, enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(cs.surfaceVariant)
            .iosClickable(enabled = enabled, pressedScale = 0.95f) { onClick() }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.4f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/** ตัวควบคุมของแต่ละโหมดรีทัช ใช้ update { it.copy(...) } เพื่อแก้ค่าจากค่าล่าสุดเสมอ */
@Composable
internal fun ModePanel(
    mode: Int,
    lang: String,
    params: BeautyParams,
    update: ((BeautyParams) -> BeautyParams) -> Unit,
    faceReady: Boolean,
    personReady: Boolean,
    makeupTab: String,
    onMakeupTab: (String) -> Unit,
    brushKind: Int,
    onBrushKind: (Int) -> Unit,
    brushSize: Float,
    onBrushSize: (Float) -> Unit
) {
    fun tr(th: String, en: String) = if (lang == "th") th else en
    val noFace = tr("ไม่พบใบหน้าในรูปนี้ โหมดนี้ใช้ไม่ได้", "No face found in this photo, so this tool is unavailable")
    val noPerson = tr("ไม่พบตัวคนในรูปนี้ โหมดนี้ใช้ไม่ได้", "No person found in this photo, so this tool is unavailable")

    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        when (mode) {
            0 -> {
                SliderRow(tr("หน้าเรียว", "Slim face"), params.slim, 0f..1f, faceReady) { v -> update { it.copy(slim = v) } }
                SliderRow(tr("คางเรียว", "V-line chin"), params.vChin, 0f..1f, faceReady) { v -> update { it.copy(vChin = v) } }
                SliderRow(tr("จมูก", "Nose"), params.nose, 0f..1f, faceReady) { v -> update { it.copy(nose = v) } }
                SliderRow(tr("ริมฝีปาก", "Lips"), params.lips, -1f..1f, faceReady) { v -> update { it.copy(lips = v) } }
                if (!faceReady) Caption(noFace)
            }

            1 -> {
                SliderRow(tr("ขายาว", "Longer legs"), params.legs, 0f..1f, personReady) { v -> update { it.copy(legs = v) } }
                SliderRow(tr("ตัวเพรียว", "Slimmer body"), params.bodySlim, 0f..1f, personReady) { v -> update { it.copy(bodySlim = v) } }
                Spacer(modifier = Modifier.height(6.dp))
                Caption(
                    if (!personReady) noPerson
                    else tr(
                        "ใช้กรอบตัวคนโดยประมาณ ได้ผลดีกับรูปเต็มตัวที่ยืนตรง ปรับเบาๆ จะดูเป็นธรรมชาติ",
                        "Uses the outline of the person; works best on upright full-body photos. Subtle settings look natural"
                    )
                )
            }

            2 -> {
                val labels = listOf(tr("ปิด", "Off")) + AI_STYLES.map { if (lang == "th") it.nameTh else it.nameEn }
                ChipRow(labels, params.aiStyle) { i -> update { it.copy(aiStyle = i) } }
                SliderRow(tr("ความแรง", "Strength"), params.aiStrength, 0f..1f, params.aiStyle > 0 && faceReady) { v ->
                    update { it.copy(aiStrength = v) }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Caption(
                    if (!faceReady) noFace
                    else tr(
                        "ผสมเรียบเนียน ผิวใส ตา หน้า เงา และสีให้อัตโนมัติ ปรับต่อในโหมดอื่นได้",
                        "Blends skin, glow, eyes, face and shading automatically. You can fine-tune in other modes"
                    )
                )
            }

            3 -> {
                SwatchRow(HAIR_COLORS, params.hairColor) { i -> update { it.copy(hairColor = i) } }
                SliderRow(tr("ความเข้มสี", "Color strength"), params.hairStrength, 0f..1f, personReady && params.hairColor >= 0) { v ->
                    update { it.copy(hairStrength = v) }
                }
                SliderRow(tr("เงางาม", "Shine"), params.hairShine, 0f..1f, personReady && faceReady) { v ->
                    update { it.copy(hairShine = v) }
                }
                if (!personReady || !faceReady) Caption(if (!faceReady) noFace else noPerson)
            }

            4 -> {
                IosSegmented(
                    options = listOf(
                        "lip" to tr("ลิป", "Lips"),
                        "blush" to tr("แก้ม", "Blush"),
                        "shadow" to tr("อายแชโดว์", "Eyeshadow"),
                        "brow" to tr("คิ้ว", "Brows")
                    ),
                    selectedKey = makeupTab,
                    onSelect = onMakeupTab,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                when (makeupTab) {
                    "lip" -> {
                        SwatchRow(LIP_COLORS, params.lipColor) { i -> update { it.copy(lipColor = i) } }
                        SliderRow(tr("ความเข้ม", "Intensity"), params.lipStrength, 0f..1f, faceReady && params.lipColor >= 0) { v ->
                            update { it.copy(lipStrength = v) }
                        }
                    }
                    "blush" -> {
                        SwatchRow(BLUSH_COLORS, params.blushColor) { i -> update { it.copy(blushColor = i) } }
                        SliderRow(tr("ความเข้ม", "Intensity"), params.blushStrength, 0f..1f, faceReady && params.blushColor >= 0) { v ->
                            update { it.copy(blushStrength = v) }
                        }
                    }
                    "shadow" -> {
                        SwatchRow(SHADOW_COLORS, params.shadowColor) { i -> update { it.copy(shadowColor = i) } }
                        SliderRow(tr("ความเข้ม", "Intensity"), params.shadowStrength, 0f..1f, faceReady && params.shadowColor >= 0) { v ->
                            update { it.copy(shadowStrength = v) }
                        }
                    }
                    else -> {
                        SliderRow(tr("คิ้วเข้ม", "Brow depth"), params.brows, 0f..1f, faceReady) { v -> update { it.copy(brows = v) } }
                        if (!faceReady) Caption(noFace)
                    }
                }
            }

            5 -> {
                SliderRow(tr("แก้มอิ่ม", "Fuller cheeks"), params.plumpCheek, 0f..1f, faceReady) { v -> update { it.copy(plumpCheek = v) } }
                SliderRow(tr("หน้าผากอิ่ม", "Fuller forehead"), params.plumpForehead, 0f..1f, faceReady) { v -> update { it.copy(plumpForehead = v) } }
                SliderRow(tr("เติมเงาบุ๋ม", "Fill hollows"), params.fillShadow, 0f..1f, faceReady) { v -> update { it.copy(fillShadow = v) } }
                if (!faceReady) Caption(noFace)
            }

            6 -> {
                SliderRow(tr("ตาโต", "Bigger eyes"), params.eyes, 0f..1f, faceReady) { v -> update { it.copy(eyes = v) } }
                SliderRow(tr("ตาสว่าง", "Brighter eyes"), params.eyeBright, 0f..1f, faceReady) { v -> update { it.copy(eyeBright = v) } }
                SliderRow(tr("ลบรอยคล้ำ", "Dark circles"), params.darkCircle, 0f..1f, faceReady) { v -> update { it.copy(darkCircle = v) } }
                if (!faceReady) Caption(noFace)
            }

            7 -> {
                SliderRow(tr("แรเงา", "Shadow"), params.contourShadow, 0f..1f, faceReady) { v -> update { it.copy(contourShadow = v) } }
                SliderRow(tr("ไฮไลต์", "Highlight"), params.contourLight, 0f..1f, faceReady) { v -> update { it.copy(contourLight = v) } }
                Spacer(modifier = Modifier.height(6.dp))
                Caption(if (!faceReady) noFace else tr("แรเงาข้างจมูก แก้ม กราม และไฮไลต์สันจมูก หน้าผาก คาง ให้หน้ามีมิติ", "Shades the nose, cheeks and jaw, and highlights the nose, forehead and chin"))
            }

            8 -> {
                ChipRow(
                    listOf(tr("ธรรมชาติ", "Natural"), tr("ขาวใส", "Fair"), tr("ชมพู", "Rosy"), tr("ทองแทน", "Golden")),
                    -1
                ) { i ->
                    update {
                        when (i) {
                            0 -> it.copy(whiten = 0f, skinTone = 0f)
                            1 -> it.copy(whiten = 0.35f, skinTone = -0.1f)
                            2 -> it.copy(whiten = 0.2f, skinTone = -0.6f)
                            else -> it.copy(whiten = 0f, skinTone = 0.7f)
                        }
                    }
                }
                SliderRow(tr("ผิวสว่าง", "Brighten"), params.whiten, 0f..1f, faceReady) { v -> update { it.copy(whiten = v) } }
                SliderRow(tr("สีผิว", "Skin tone"), params.skinTone, -1f..1f, faceReady) { v -> update { it.copy(skinTone = v) } }
                if (!faceReady) Caption(noFace)
            }

            9 -> {
                SliderRow(tr("เรียบเนียน", "Smooth"), params.smooth, 0f..1f, faceReady) { v -> update { it.copy(smooth = v) } }
                SliderRow(tr("ลบสิว/ฝ้า", "Blemishes"), params.blemish, 0f..1f, faceReady) { v -> update { it.copy(blemish = v) } }
                SliderRow(tr("เนื้อผิว", "Texture"), params.texture, 0f..1f, faceReady) { v -> update { it.copy(texture = v) } }
                Spacer(modifier = Modifier.height(4.dp))
                Caption(if (!faceReady) noFace else tr("เนื้อผิวมาก = ผิวธรรมชาติ น้อย = เนียนเรียบแบบรีทัช ไม่เบลอผม คิ้ว ตา ปาก", "More texture = natural skin, less = smoother. Hair, brows, eyes and lips stay sharp"))
            }

            10 -> {
                SliderRow(tr("ความสว่างไฟ", "Light"), params.light, 0f..1f, true) { v -> update { it.copy(light = v) } }
                SliderRow(tr("ทิศทางไฟ", "Direction"), params.lightDir, -1f..1f, true) { v -> update { it.copy(lightDir = v) } }
                Spacer(modifier = Modifier.height(6.dp))
                Caption(tr("ซ้าย = ไฟจากซ้าย ขวา = ไฟจากขวา กลาง = ไฟเต็มหน้า เสริมเฉพาะตัวคน", "Left = light from the left, right = from the right, center = soft front light. Only the person is lit"))
            }

            11 -> {
                val key = when {
                    params.auto <= 0f -> "0"
                    params.auto < 0.5f -> "1"
                    params.auto < 0.8f -> "2"
                    else -> "3"
                }
                IosSegmented(
                    options = listOf("0" to tr("ปิด", "Off"), "1" to tr("เบา", "Light"), "2" to tr("กลาง", "Medium"), "3" to tr("แรง", "Strong")),
                    selectedKey = key,
                    onSelect = { k -> update { it.copy(auto = when (k) { "1" -> 0.35f; "2" -> 0.65f; "3" -> 1f; else -> 0f }) } },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                SliderRow(tr("ความแรง", "Strength"), params.auto, 0f..1f, faceReady) { v -> update { it.copy(auto = v) } }
                Spacer(modifier = Modifier.height(4.dp))
                Caption(if (!faceReady) noFace else tr("เรียบเนียนผิว ลบรอยคล้ำ ตาโตเล็กน้อย หน้าเรียวเล็กน้อย ในปุ่มเดียว", "Smooths skin, clears dark circles, slightly bigger eyes and slimmer face in one tap"))
            }

            else -> {
                IosSegmented(
                    options = listOf("0" to tr("ลบจุด", "Spot"), "1" to tr("ปัดเนียน", "Smooth"), "2" to tr("ปัดขาว", "Brighten")),
                    selectedKey = brushKind.toString(),
                    onSelect = { onBrushKind(it.toInt()) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                SliderRow(tr("ขนาดแปรง", "Brush size"), brushSize, 0.012f..0.08f, true) { v -> onBrushSize(v) }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallPill(tr("ย้อนกลับ", "Undo"), params.strokes.isNotEmpty()) {
                        update { it.copy(strokes = it.strokes.dropLast(1)) }
                    }
                    SmallPill(tr("ล้างทั้งหมด", "Clear"), params.strokes.isNotEmpty()) {
                        update { it.copy(strokes = emptyList()) }
                    }
                    Text(
                        text = tr("ปาดหรือแตะที่ภาพ", "Drag or tap on the photo"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

/** ชื่อโหมดรีทัชตามภาษา */
internal fun modeName(mode: Int, lang: String): String {
    val m = RETOUCH_MODES.firstOrNull { it.id == mode } ?: return ""
    return if (lang == "th") m.nameTh else m.nameEn
}

/** รหัสเครื่องมือ: 0..12 = โหมดรีทัช, 13 = ฟิลเตอร์, 14 = ปรับสี */
internal const val TOOL_FILTER = 13
internal const val TOOL_ADJUST = 14

internal fun toolName(tool: Int, lang: String): String = when (tool) {
    TOOL_FILTER -> if (lang == "th") "ฟิลเตอร์" else "Filters"
    TOOL_ADJUST -> if (lang == "th") "ปรับสี" else "Adjust"
    else -> modeName(tool, lang)
}

/** เครื่องมือทั้งหมดในหน้าแต่งรูป เรียงตามแถบด้านล่าง */
internal val EDITOR_TOOLS: List<Int> = listOf(TOOL_FILTER, TOOL_ADJUST) + RETOUCH_MODES.map { it.id }

/** แถวหัวของเครื่องมือ: ชื่อเครื่องมือ สถานะ (พบใบหน้า/ตัวคน) และรีเซ็ต */
@Composable
internal fun ToolHeader(title: String, status: String, resetLabel: String, canReset: Boolean, onReset: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(30.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = cs.onBackground,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Text(
            text = status,
            color = cs.onSurfaceVariant,
            fontSize = 12.sp,
            maxLines = 1,
            modifier = Modifier.weight(1f).padding(start = 10.dp)
        )
        Text(
            text = resetLabel,
            color = if (canReset) cs.onBackground else cs.onSurfaceVariant.copy(alpha = 0.4f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .iosClickable(enabled = canReset) { onReset() }
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/** แถบไอคอนเครื่องมือด้านล่างภาพ สลับเครื่องมือได้ทันทีโดยไม่ต้องกลับหน้าหลัก */
@Composable
internal fun ToolStrip(selected: Int, lang: String, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    val itemPx = with(LocalDensity.current) { 68.dp.toPx() }
    LaunchedEffect(Unit) {
        val idx = EDITOR_TOOLS.indexOf(selected)
        if (idx > 1) scroll.scrollTo(((idx - 1) * itemPx).toInt())
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scroll)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        EDITOR_TOOLS.forEach { tool ->
            val on = tool == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(64.dp)
                    .iosClickable(pressedScale = 0.94f, role = Role.Tab) { onSelect(tool) }
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(if (on) cs.onBackground else cs.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    RetouchIcon(
                        kind = tool,
                        tint = if (on) cs.background else cs.onBackground,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = toolName(tool, lang),
                    color = if (on) cs.onBackground else cs.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
