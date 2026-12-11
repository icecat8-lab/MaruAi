package com.maru.upscaler.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** หน้าตั้งค่าสไตล์ iOS: ชื่อหน้าใหญ่ การ์ดแบบ inset grouped และตัวเลือกแบบ segmented */
@Composable
fun MaruSettingsScreen(
    themeMode: Int,
    onThemeChange: (Int) -> Unit,
    lang: String,
    onLangChange: (String) -> Unit,
    onBack: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    fun tr(th: String, en: String) = if (lang == "th") th else en

    Surface(modifier = Modifier.fillMaxSize(), color = cs.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(44.dp)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(cs.surfaceVariant)
                        .iosClickable { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = tr("ย้อนกลับ", "Back"),
                        tint = cs.onBackground,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Text(
                text = tr("ตั้งค่า", "Settings"),
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                color = cs.onBackground,
                modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 24.dp)
            )

            SectionHeader(tr("ทั่วไป", "GENERAL"))
            GroupCard {
                SettingSegment(
                    title = tr("ภาษา", "Language"),
                    options = listOf("th" to "ไทย", "en" to "English"),
                    selectedKey = lang,
                    onSelect = { onLangChange(it) }
                )
                HorizontalDivider(
                    color = cs.surfaceVariant,
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(start = 16.dp)
                )
                SettingSegment(
                    title = tr("ธีมแอป", "App theme"),
                    options = listOf(
                        "0" to tr("ตามระบบ", "System"),
                        "1" to tr("สว่าง", "Light"),
                        "2" to tr("มืด", "Dark")
                    ),
                    selectedKey = themeMode.toString(),
                    onSelect = { onThemeChange(it.toInt()) }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)
    )
}

@Composable
private fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface),
        content = content
    )
}

@Composable
private fun SettingSegment(
    title: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(10.dp))
        IosSegmented(
            options = options,
            selectedKey = selectedKey,
            onSelect = onSelect,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
