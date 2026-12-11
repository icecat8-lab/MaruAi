package com.maru.upscaler.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * หน้าปรับแต่งเครื่อง (บังคับ) ที่ขึ้นตอนเข้าเมนูอัปสเกลครั้งแรก: ทดสอบ GPU และวัดความเร็วของแต่ละโมเดล
 * เพื่อเลือกค่าที่เร็วที่สุดสำหรับเครื่องนี้ ต้องทำให้เสร็จก่อนจึงเข้าเมนูอัปสเกลได้ (กดย้อนกลับเพื่อกลับหน้าหลัก)
 * onCalibrate คืน null เมื่อสำเร็จ หรือข้อความ error
 */
@Composable
fun CalibrationScreen(
    lang: String,
    onCalibrate: suspend ((Int, String) -> Unit, () -> Boolean) -> String?,
    onDone: () -> Unit,
    onBack: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    fun tr(th: String, en: String) = if (lang == "th") th else en

    var progress by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    val leaving = remember { booleanArrayOf(false) }

    DisposableEffect(Unit) {
        onDispose { leaving[0] = true }
    }
    BackHandler(onBack = onBack)

    LaunchedEffect(attempt) {
        error = null
        progress = 0
        status = tr("กำลังเตรียมระบบ...", "Preparing...")
        val result = onCalibrate({ p, t ->
            progress = p
            status = t
        }, { leaving[0] })
        if (result == null) onDone() else if (!leaving[0]) error = result
    }

    val fraction by animateFloatAsState(
        targetValue = (progress / 100f).coerceIn(0f, 1f),
        animationSpec = tween(400),
        label = "calibrationProgress"
    )

    Column(
        modifier = Modifier.fillMaxSize().background(cs.background).padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.weight(1f))

        MaruLogo(size = 96.dp)
        Spacer(modifier = Modifier.height(28.dp))
        Text(
            text = tr("ปรับแต่งเครื่อง", "Device setup"),
            color = cs.onBackground,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = tr(
                "ทำครั้งเดียวตอนใช้งานครั้งแรก แอปกำลังทดสอบ GPU เพื่อเลือกค่าที่เร็วที่สุดสำหรับเครื่องนี้ อาจใช้เวลาสักครู่ กรุณาเปิดแอปค้างไว้",
                "One time only. The app is testing your GPU to pick the fastest settings for this device. This can take a moment; please keep the app open."
            ),
            color = cs.onSurfaceVariant,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(32.dp))

        if (error == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(cs.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(cs.onBackground)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = status,
                color = cs.onSurfaceVariant,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = "$progress%", color = cs.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        } else {
            Text(
                text = error ?: "",
                color = cs.error,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            IosButton(
                text = tr("ลองอีกครั้ง", "Try again"),
                onClick = { attempt++ },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            IosButton(
                text = tr("กลับหน้าหลัก", "Back to home"),
                onClick = onBack,
                filled = false,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.weight(1.3f))
    }
}
