package com.maru.upscaler.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * หน้าปรับแต่ง (calibrate) ที่แสดงตอนเปิดแอปครั้งแรก: กดปุ่มเดียว แอปจะทดสอบ GPU
 * เลือกค่าที่เร็วที่สุดสำหรับเครื่องนี้เอง แล้วจำผลไว้ ผู้ใช้ไม่ต้องเลือกอะไรเลย
 *
 * [onCalibrate] คืนค่า null เมื่อสำเร็จ หรือข้อความ error เมื่อไม่สำเร็จ
 */
@Composable
fun CalibrationScreen(
    lang: String,
    onCalibrate: suspend ((Int, String) -> Unit) -> String?,
    onDone: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    fun tr(th: String, en: String) = if (lang == "th") th else en

    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val fraction by animateFloatAsState(
        targetValue = (progress / 100f).coerceIn(0f, 1f),
        animationSpec = tween(450, easing = IosEasing),
        label = "calibrationFraction"
    )

    Surface(modifier = Modifier.fillMaxSize(), color = cs.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = tr("ปรับแต่งให้เข้ากับเครื่อง", "Calibrate for this device"),
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = cs.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = tr(
                    "แอปจะทดสอบ GPU และเลือกการตั้งค่าที่ดีที่สุดให้เองอัตโนมัติ ทำครั้งเดียว ครั้งแรกอาจใช้เวลาหลายนาที โปรดเปิดแอปค้างไว้จนเสร็จ",
                    "The app tests your GPU and picks the best settings by itself. It only runs once, but the first run can take a few minutes. Keep the app open until it finishes."
                ),
                fontSize = 14.sp,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(32.dp))

            if (running) {
                Text(text = "$progress%", fontSize = 48.sp, fontWeight = FontWeight.Light, color = cs.onSurface)
                Spacer(modifier = Modifier.height(16.dp))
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
                            .background(cs.onSurface)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(text = status, fontSize = 13.sp, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
            } else {
                val message = error
                if (message != null) {
                    Text(text = message, fontSize = 14.sp, color = cs.error, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(20.dp))
                }
                IosButton(
                    text = if (message == null) tr("ปรับแต่งเครื่อง", "Calibrate") else tr("ลองอีกครั้ง", "Try again"),
                    onClick = {
                        running = true
                        error = null
                        progress = 0
                        status = ""
                        scope.launch {
                            val failure = onCalibrate { p, s ->
                                progress = p
                                status = s
                            }
                            running = false
                            if (failure == null) onDone() else error = failure
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
