package com.maru.upscaler.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.maru.upscaler.beauty.BeautyParams
import com.maru.upscaler.beauty.BeautyRenderer
import com.maru.upscaler.beauty.FILTERS
import com.maru.upscaler.beauty.FaceFinder
import com.maru.upscaler.beauty.FaceGeo
import com.maru.upscaler.beauty.ImageLoader
import com.maru.upscaler.beauty.PersonFinder
import com.maru.upscaler.beauty.PersonMask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PREVIEW_EDGE = 1600

/**
 * หน้าแต่งรูป: ฟิลเตอร์ ปรับสี ผิวเรียบเนียน/สว่าง หน้าเรียว ตาโต
 * พรีวิวทำที่ภาพขนาดไม่เกิน 1600 px ให้ลื่น ตอนบันทึกจะประมวลผลซ้ำที่ความละเอียดเต็มของรูปต้นฉบับ
 * แตะค้างที่ภาพเพื่อดูภาพต้นฉบับเทียบ
 */
@Composable
fun EditorScreen(
    uri: Uri,
    lang: String,
    onBack: () -> Unit,
    onSave: suspend (Bitmap) -> Boolean,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    fun tr(th: String, en: String) = if (lang == "th") th else en

    var working by remember { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var faces by remember { mutableStateOf<List<FaceGeo>?>(null) }   // null = กำลังหาใบหน้า
    var renderer by remember { mutableStateOf<BeautyRenderer?>(null) }
    var person by remember { mutableStateOf<PersonMask?>(null) }
    var personStatus by remember { mutableStateOf(0) }   // 0 = กำลังหา, 1 = พบตัวคน, 2 = ไม่พบ
    var params by remember { mutableStateOf(BeautyParams()) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var showOriginal by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(0) }
    var saving by remember { mutableStateOf(false) }

    // โหลดรูป -> แสดงทันที -> หาใบหน้า
    LaunchedEffect(uri) {
        val bmp = withContext(Dispatchers.Default) { ImageLoader.load(context, uri, PREVIEW_EDGE) }
        if (bmp == null) {
            loadFailed = true
            return@LaunchedEffect
        }
        working = bmp
        preview = bmp
        renderer = withContext(Dispatchers.Default) { BeautyRenderer(bmp, emptyList()) }
        val found: List<FaceGeo> = try {
            withContext(Dispatchers.Default) { FaceFinder.detect(bmp) }
        } catch (e: Exception) {
            Toast.makeText(
                context,
                tr("ตรวจจับใบหน้าไม่สำเร็จ ฟีเจอร์ผิวและใบหน้าใช้ไม่ได้", "Face detection failed; skin and face tools are unavailable"),
                Toast.LENGTH_LONG
            ).show()
            emptyList()
        }
        faces = found
        if (found.isNotEmpty()) {
            renderer = withContext(Dispatchers.Default) { BeautyRenderer(bmp, found) }
        }
        val mask: PersonMask? = try {
            withContext(Dispatchers.Default) { PersonFinder.detect(bmp) }
        } catch (e: Exception) {
            null
        }
        person = mask
        personStatus = if (mask != null) 1 else 2
        if (mask != null) {
            renderer = withContext(Dispatchers.Default) { BeautyRenderer(bmp, found, mask) }
        }
    }

    // วาดพรีวิวใหม่เมื่อค่าเปลี่ยน (หน่วงนิดเดียวให้การลากสไลเดอร์ลื่น)
    LaunchedEffect(params, renderer) {
        val r = renderer ?: return@LaunchedEffect
        delay(25)
        preview = withContext(Dispatchers.Default) { r.render(params) }
    }

    fun doSave() {
        if (saving) return
        saving = true
        val faceList = faces ?: emptyList()
        val personMask = person
        val p = params
        scope.launch {
            val out: Bitmap? = try {
                withContext<Bitmap?>(Dispatchers.Default) {
                    val full = ImageLoader.load(context, uri, 0) ?: return@withContext null
                    BeautyRenderer(full, faceList, personMask).render(p)
                }
            } catch (e: Throwable) {
                null
            }
            val ok = if (out != null) onSave(out) else false
            saving = false
            Toast.makeText(
                context,
                if (ok) tr("บันทึกรูปภาพเรียบร้อย!", "Image saved successfully!")
                else tr("บันทึกไม่สำเร็จ", "Failed to save"),
                Toast.LENGTH_SHORT
            ).show()
            if (ok) onSaved()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) doSave()
    }

    fun requestSave() {
        val needsPermission = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        else doSave()
    }

    BackHandler(onBack = onBack)

    val faceReady = !faces.isNullOrEmpty()

    Column(modifier = Modifier.fillMaxSize().background(cs.background)) {
        // ---- แถบบน ----
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IosIconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = tr("ย้อนกลับ", "Back"),
                    tint = cs.onBackground
                )
            }
            Text(
                text = tr("แต่งรูป", "Edit photo"),
                color = cs.onBackground,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.size(44.dp))
        }

        // ---- พรีวิว (แตะค้างเพื่อดูต้นฉบับ) ----
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            val shown = if (showOriginal) working else preview
            if (shown != null) {
                Image(
                    bitmap = shown.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .pointerInput(Unit) {
                            detectTapGestures(onPress = {
                                showOriginal = true
                                tryAwaitRelease()
                                showOriginal = false
                            })
                        }
                )
                Text(
                    text = if (showOriginal) tr("ต้นฉบับ", "Original") else tr("แตะค้างเพื่อดูต้นฉบับ", "Hold to compare"),
                    color = cs.onSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
                )
            } else if (loadFailed) {
                Text(tr("เปิดรูปนี้ไม่ได้", "Could not open this image"), color = cs.error)
            } else {
                CircularProgressIndicator(color = cs.onBackground)
            }
        }

        // ---- แต่งสี/ฟิลเตอร์เฉพาะตัวคน ----
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr("ฟิลเตอร์/ปรับสีเฉพาะตัวคน", "Filters & colour on the person only"),
                    color = cs.onBackground,
                    fontSize = 14.sp
                )
                Text(
                    text = when {
                        !params.personOnly -> tr("ปิดอยู่: แต่งทั้งภาพ", "Off: the whole photo is edited")
                        personStatus == 0 -> tr("กำลังหาตัวคน...", "Looking for the person...")
                        personStatus == 2 -> tr("ไม่พบตัวคน: แต่งทั้งภาพ", "No person found: editing the whole photo")
                        else -> tr("พื้นหลังไม่ถูกแตะ", "The background is left untouched")
                    },
                    color = cs.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Switch(
                checked = params.personOnly,
                onCheckedChange = { params = params.copy(personOnly = it) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = cs.background,
                    checkedTrackColor = cs.onBackground,
                    uncheckedThumbColor = cs.onSurfaceVariant,
                    uncheckedTrackColor = cs.surfaceVariant
                )
            )
        }

        // ---- แท็บ ----
        val tabs = listOf(
            tr("ฟิลเตอร์", "Filters"),
            tr("ปรับสี", "Adjust"),
            tr("ผิว", "Skin"),
            tr("ใบหน้า", "Face")
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabs.forEachIndexed { index, label ->
                val on = index == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (on) cs.onBackground else cs.surfaceVariant)
                        .iosClickable(pressedScale = 0.96f, role = androidx.compose.ui.semantics.Role.Tab) { tab = index },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (on) cs.background else cs.onSurfaceVariant,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        // ---- ตัวควบคุมของแต่ละแท็บ ----
        Column(modifier = Modifier.fillMaxWidth().height(176.dp).padding(horizontal = 16.dp)) {
            when (tab) {
                0 -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FILTERS.forEachIndexed { index, preset ->
                            val on = index == params.filter
                            Box(
                                modifier = Modifier
                                    .width(84.dp)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (on) cs.onBackground else cs.surfaceVariant)
                                    .iosClickable(pressedScale = 0.95f) {
                                        params = params.copy(filter = index)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (lang == "th") preset.nameTh else preset.nameEn,
                                    color = if (on) cs.background else cs.onBackground,
                                    fontSize = 14.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    EditorSlider(
                        label = tr("ความแรง", "Strength"),
                        value = params.filterStrength,
                        range = 0f..1f,
                        enabled = params.filter != 0,
                        onChange = { params = params.copy(filterStrength = it) }
                    )
                }

                1 -> {
                    EditorSlider(tr("สว่าง", "Brightness"), params.brightness, -1f..1f, true) { params = params.copy(brightness = it) }
                    EditorSlider(tr("คอนทราสต์", "Contrast"), params.contrast, -1f..1f, true) { params = params.copy(contrast = it) }
                    EditorSlider(tr("ความสด", "Saturation"), params.saturation, -1f..1f, true) { params = params.copy(saturation = it) }
                    EditorSlider(tr("โทนสี", "Warmth"), params.warmth, -1f..1f, true) { params = params.copy(warmth = it) }
                }

                2 -> {
                    FaceHint(faces, lang)
                    EditorSlider(tr("ผิวเรียบเนียน", "Smooth"), params.smooth, 0f..1f, faceReady) { params = params.copy(smooth = it) }
                    EditorSlider(tr("ผิวสว่าง", "Brighten"), params.whiten, 0f..1f, faceReady) { params = params.copy(whiten = it) }
                }

                else -> {
                    FaceHint(faces, lang)
                    EditorSlider(tr("หน้าเรียว", "Slim face"), params.slim, 0f..1f, faceReady) { params = params.copy(slim = it) }
                    EditorSlider(tr("ตาโต", "Bigger eyes"), params.eyes, 0f..1f, faceReady) { params = params.copy(eyes = it) }
                }
            }
        }

        // ---- ปุ่มล่าง ----
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IosButton(
                text = tr("รีเซ็ต", "Reset"),
                onClick = { params = BeautyParams() },
                filled = false,
                enabled = !saving && params != BeautyParams(),
                modifier = Modifier.weight(1f)
            )
            IosButton(
                text = if (saving) tr("กำลังบันทึก...", "Saving...") else tr("บันทึก", "Save"),
                onClick = { requestSave() },
                enabled = !saving && working != null,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun FaceHint(faces: List<FaceGeo>?, lang: String) {
    val cs = MaterialTheme.colorScheme
    val text = when {
        faces == null -> if (lang == "th") "กำลังหาใบหน้า..." else "Looking for faces..."
        faces.isEmpty() -> if (lang == "th") "ไม่พบใบหน้าในรูปนี้ ใช้ได้เฉพาะรูปที่เห็นหน้าชัด" else "No face found in this photo"
        else -> if (lang == "th") "พบใบหน้า ${faces.size} คน" else "Found ${faces.size} face(s)"
    }
    Text(text = text, color = cs.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
}

@Composable
private fun EditorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onChange: (Float) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().height(40.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (enabled) cs.onBackground else cs.onSurfaceVariant,
            fontSize = 14.sp,
            maxLines = 1,
            modifier = Modifier.width(96.dp)
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = cs.onBackground,
                activeTrackColor = cs.onBackground,
                inactiveTrackColor = cs.surfaceVariant
            ),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = (value * 100f).toInt().toString(),
            color = cs.onSurfaceVariant,
            fontSize = 13.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.width(36.dp)
        )
    }
}
