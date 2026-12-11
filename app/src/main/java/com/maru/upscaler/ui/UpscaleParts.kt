package com.maru.upscaler.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** การ์ดบนหน้าอัปสเกลตอนยังไม่เลือกรูป: กรอบเส้นประแบบ iOS แตะที่ไหนก็ได้เพื่อเลือกรูป */
@Composable
fun IdleCard(lang: String, onPick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    fun tr(th: String, en: String) = if (lang == "th") th else en
    val dashColor = cs.onSurfaceVariant.copy(alpha = 0.35f)
    val plusColor = cs.onBackground

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(cs.surface)
            .iosClickable(pressedScale = 0.985f, role = Role.Button) { onPick() }
            .drawBehind {
                val stroke = 1.5f.dp.toPx()
                drawRoundRect(
                    color = dashColor,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(24.dp.toPx()),
                    style = Stroke(
                        width = stroke,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f))
                    )
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            Box(
                modifier = Modifier.size(76.dp).clip(CircleShape).background(cs.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(28.dp)) {
                    val w = 3.dp.toPx()
                    val c = size.width / 2f
                    drawLine(plusColor, Offset(c, 2f), Offset(c, size.height - 2f), strokeWidth = w, cap = StrokeCap.Round)
                    drawLine(plusColor, Offset(2f, c), Offset(size.width - 2f, c), strokeWidth = w, cap = StrokeCap.Round)
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = tr("เลือกรูปภาพ", "Select an image"),
                color = cs.onSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = tr("แตะเพื่อเลือกรูปที่ต้องการขยาย x4", "Tap to choose a photo to upscale 4x"),
                color = cs.onSurfaceVariant,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** การ์ดแสดงข้อผิดพลาด: ไอคอนเครื่องหมายตกใจในวงกลม + ข้อความ */
@Composable
fun ErrorCard(text: String) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(cs.surface),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 28.dp)
        ) {
            Box(
                modifier = Modifier.size(64.dp).clip(CircleShape).background(cs.error.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Text("!", color = cs.error, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = text,
                color = cs.onSurface,
                fontSize = 15.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** โลโก้ที่จางเข้า-ออกเบาๆ ระหว่างประมวลผล */
@Composable
fun PulsingLogo(size: Dp) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val a by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    MaruLogo(size = size, modifier = Modifier.graphicsLayer { alpha = a })
}
