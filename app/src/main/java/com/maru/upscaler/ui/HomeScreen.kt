package com.maru.upscaler.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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

/** หน้าหลักตอนเปิดแอป: โลโก้ใหญ่ ชื่อแอป และสองปุ่มใหญ่ (อัปสเกล / แต่งรูป) */
@Composable
fun HomeContent(lang: String, onUpscale: () -> Unit, onEdit: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    fun tr(th: String, en: String) = if (lang == "th") th else en

    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val appear by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(650),
        label = "homeLogo"
    )

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.weight(1f))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                alpha = appear
                val sc = 0.9f + 0.1f * appear
                scaleX = sc
                scaleY = sc
            }
        ) {
            MaruLogo(size = 176.dp)
            Spacer(modifier = Modifier.height(28.dp))
            Text(
                text = "Maru AI",
                color = cs.onBackground,
                fontSize = 38.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = tr(
                    "ขยายภาพ x4 ด้วย AI และแต่งรูปในเครื่อง ไม่ต้องใช้อินเทอร์เน็ต",
                    "4x AI upscaling and photo editing, all on your device"
                ),
                color = cs.onSurfaceVariant,
                fontSize = 15.sp,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.weight(1.1f))

        IosButton(
            text = tr("อัปสเกลรูป x4", "Upscale 4x"),
            onClick = onUpscale,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(12.dp))
        IosButton(
            text = tr("แต่งรูป", "Edit photo"),
            onClick = onEdit,
            filled = false,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(20.dp))
        Text(text = "© 2026 icecat", fontSize = 13.sp, color = cs.onSurfaceVariant)
        Spacer(modifier = Modifier.height(12.dp))
    }
}
