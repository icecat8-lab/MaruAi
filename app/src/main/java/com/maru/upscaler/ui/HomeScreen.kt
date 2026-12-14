package com.maru.upscaler.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** โลโก้ Maru AI (ตัว M สามชิ้น) วาดด้วยโค้ด บนกระเบื้องมุมมนสีเข้มแบบไอคอนแอป ใช้ได้ทุกขนาดโดยไม่เบลอ */
@Composable
fun MaruLogo(size: Dp, modifier: Modifier = Modifier) {
    val tileShape = RoundedCornerShape(size * 0.225f)
    Box(
        modifier = modifier
            .size(size)
            .clip(tileShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF1A2029), Color(0xFF0D1117))))
            .border(1.dp, Color.White.copy(alpha = 0.10f), tileShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // โลโก้เดิมกว้าง 272 สูง 250 (พิกัด 120..392, 130..380) ย่อให้กว้างราว 52% ของกระเบื้องแล้ววางกึ่งกลาง
            val s = this.size.width * 0.52f / 272f
            val ox = (this.size.width - 272f * s) / 2f - 120f * s
            val oy = (this.size.height - 250f * s) / 2f - 130f * s
            fun fx(x: Float) = ox + x * s
            fun fy(y: Float) = oy + y * s

            val left = Path().apply {
                moveTo(fx(120f), fy(380f))
                lineTo(fx(120f), fy(160f))
                cubicTo(fx(120f), fy(140f), fx(135f), fy(130f), fx(150f), fy(140f))
                lineTo(fx(256f), fy(230f))
                lineTo(fx(256f), fy(290f))
                lineTo(fx(160f), fy(210f))
                lineTo(fx(160f), fy(380f))
                close()
            }
            val right = Path().apply {
                moveTo(fx(392f), fy(380f))
                lineTo(fx(392f), fy(160f))
                cubicTo(fx(392f), fy(140f), fx(377f), fy(130f), fx(362f), fy(140f))
                lineTo(fx(256f), fy(230f))
                lineTo(fx(256f), fy(290f))
                lineTo(fx(352f), fy(210f))
                lineTo(fx(352f), fy(380f))
                close()
            }
            val center = Path().apply {
                moveTo(fx(256f), fy(250f))
                lineTo(fx(310f), fy(195f))
                lineTo(fx(310f), fy(135f))
                lineTo(fx(256f), fy(180f))
                lineTo(fx(202f), fy(135f))
                lineTo(fx(202f), fy(195f))
                close()
            }
            drawPath(
                left,
                Brush.linearGradient(
                    listOf(Color(0xFF0052D4), Color(0xFF4364F7)),
                    start = Offset(fx(120f), fy(380f)),
                    end = Offset(fx(256f), fy(140f))
                )
            )
            drawPath(
                right,
                Brush.linearGradient(
                    listOf(Color(0xFF00F2FE), Color(0xFF4FACFE)),
                    start = Offset(fx(392f), fy(380f)),
                    end = Offset(fx(256f), fy(140f))
                )
            )
            drawPath(center, Color(0xFF00E5FF))
        }
    }
}

/** รหัสพิเศษของปุ่มอัปสเกลบนหน้าหลัก (ที่เหลือคือรหัสเครื่องมือแต่งรูป) */
internal const val HOME_UPSCALE = -1

/** เมนูบนหน้าหลัก เรียงเป็นตาราง 4 คอลัมน์: อัปสเกลภาพ ฟิลเตอร์ ปรับสี แล้วตามด้วย 13 โหมดรีทัช */
private val HOME_ITEMS: List<Int> = listOf(HOME_UPSCALE, TOOL_FILTER, TOOL_ADJUST) + (0..12)

/**
 * หน้าหลักตอนเปิดแอป: โลโก้ ชื่อแอป และเมนูแยกทุกเครื่องมือเป็นปุ่มของตัวเอง
 * อัปสเกลภาพ -> ไปหน้าอัปสเกล; เครื่องมืออื่น -> เลือกรูปแล้วเปิดหน้าแต่งรูปตรงเครื่องมือนั้น
 */
@Composable
fun HomeContent(lang: String, onUpscale: () -> Unit, onTool: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme

    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val appear by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(650),
        label = "homeLogo"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(4.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                alpha = appear
                val sc = 0.92f + 0.08f * appear
                scaleX = sc
                scaleY = sc
            }
        ) {
            MaruLogo(size = 96.dp)
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Maru AI",
                color = cs.onBackground,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(24.dp))

        HOME_ITEMS.chunked(4).forEach { rowItems ->
            Row(modifier = Modifier.fillMaxWidth()) {
                rowItems.forEach { item ->
                    HomeTile(
                        item = item,
                        lang = lang,
                        modifier = Modifier.weight(1f),
                        onClick = { if (item == HOME_UPSCALE) onUpscale() else onTool(item) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(text = "© 2026 icecat", fontSize = 13.sp, color = cs.onSurfaceVariant)
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun HomeTile(item: Int, lang: String, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val primary = item == HOME_UPSCALE
    val kind = if (primary) 15 else item
    val label = if (primary) (if (lang == "th") "อัปสเกลภาพ" else "Upscale") else toolName(item, lang)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.iosClickable(pressedScale = 0.94f, role = Role.Button, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .then(
                    if (primary) Modifier.background(Brush.linearGradient(listOf(Color(0xFF0052D4), Color(0xFF00B4E6))))
                    else Modifier.background(cs.surfaceVariant)
                ),
            contentAlignment = Alignment.Center
        ) {
            RetouchIcon(
                kind = kind,
                tint = if (primary) Color.White else cs.onBackground,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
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
