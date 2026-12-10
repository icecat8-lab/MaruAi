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
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.maru.upscaler.beauty.BeautyParams
import com.maru.upscaler.beauty.BeautyRenderer
import com.maru.upscaler.beauty.ColorOps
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
private const val THUMB_SIZE = 128
private val IosGreen = Color(0xFF34C759)
private val PanelHeight = 216.dp

/**
 * หน้าแต่งรูป (สไตล์ iOS): ฟิลเตอร์ ปรับสี ผิวเรียบเนียน/สว่าง หน้าเรียว ตาโต
 * พรีวิวทำที่ภาพไม่เกิน 1600 px ให้ลื่น ตอนบันทึกจะประมวลผลซ้ำที่ความละเอียดเต็มของรูปต้นฉบับ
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
    var thumbs by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var params by remember { mutableStateOf(BeautyParams()) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var showOriginal by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(0) }
    var saving by remember { mutableStateOf(false) }

    // โหลดรูป -> แสดงทันที -> ภาพตัวอย่างฟิลเตอร์ -> หาใบหน้า -> หาตัวคน
    LaunchedEffect(uri) {
        val bmp = withContext(Dispatchers.Default) { ImageLoader.load(context, uri, PREVIEW_EDGE) }
        if (bmp == null) {
            loadFailed = true
            return@LaunchedEffect
        }
        working = bmp
        preview = bmp
        renderer = withContext(Dispatchers.Default) { BeautyRenderer(bmp, emptyList()) }
        thumbs = withContext(Dispatchers.Default) { makeFilterThumbs(bmp) }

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
    val changed = params != BeautyParams()
    val canSave = !saving && working != null

    Column(modifier = Modifier.fillMaxSize().background(cs.background)) {

        // ---------------------------------------------------------- แถบบน
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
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
            Text(
                text = tr("แต่งรูป", "Edit photo"),
                color = cs.onBackground,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(cs.onBackground.copy(alpha = if (canSave) 1f else 0.4f))
                    .iosClickable(enabled = canSave) { requestSave() }
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (saving) tr("กำลังบันทึก...", "Saving...") else tr("บันทึก", "Save"),
                    color = cs.background,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        // ---------------------------------------------------------- พรีวิว (แตะค้างเพื่อดูต้นฉบับ)
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            val shown = if (showOriginal) working else preview
            if (shown != null) {
                Image(
                    bitmap = shown.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .aspectRatio(shown.width.toFloat() / shown.height.toFloat())
                        .clip(RoundedCornerShape(18.dp))
                        .pointerInput(Unit) {
                            detectTapGestures(onPress = {
                                showOriginal = true
                                tryAwaitRelease()
                                showOriginal = false
                            })
                        }
                )
                if (showOriginal) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(tr("ต้นฉบับ", "Original"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            } else if (loadFailed) {
                Text(tr("เปิดรูปนี้ไม่ได้", "Could not open this image"), color = cs.error)
            } else {
                CircularProgressIndicator(color = cs.onBackground)
            }
        }

        // ---------------------------------------------------------- คำใบ้ + รีเซ็ต
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tr("แตะค้างที่ภาพเพื่อเทียบกับต้นฉบับ", "Hold the photo to compare with the original"),
                color = cs.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = tr("รีเซ็ต", "Reset"),
                color = if (changed && !saving) cs.onBackground else cs.onSurfaceVariant.copy(alpha = 0.5f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .iosClickable(enabled = changed && !saving) { params = BeautyParams() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        // ---------------------------------------------------------- แท็บ (segmented control)
        val tabs = listOf(
            tr("ฟิลเตอร์", "Filters"),
            tr("ปรับสี", "Adjust"),
            tr("ผิว", "Skin"),
            tr("ใบหน้า", "Face")
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(cs.surfaceVariant)
                .padding(3.dp)
        ) {
            tabs.forEachIndexed { index, label ->
                val on = index == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (on) cs.onBackground else Color.Transparent)
                        .iosClickable(pressedScale = 0.97f, role = Role.Tab) { tab = index },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (on) cs.background else cs.onSurfaceVariant,
                        fontSize = 14.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        // ---------------------------------------------------------- แผงควบคุม
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp)
                .height(PanelHeight)
                .clip(RoundedCornerShape(20.dp))
                .background(cs.surface)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Crossfade(targetState = tab, label = "editorTab") { t ->
                Column(modifier = Modifier.fillMaxSize()) {
                    when (t) {
                        0 -> {
                            PersonRow(params.personOnly, personStatus, lang) { params = params.copy(personOnly = it) }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FILTERS.forEachIndexed { index, preset ->
                                    FilterThumb(
                                        name = if (lang == "th") preset.nameTh else preset.nameEn,
                                        thumb = thumbs.getOrNull(index),
                                        selected = index == params.filter,
                                        onClick = { params = params.copy(filter = index) }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            SliderRow(tr("ความแรง", "Strength"), params.filterStrength, 0f..1f, params.filter != 0) {
                                params = params.copy(filterStrength = it)
                            }
                        }

                        1 -> {
                            PersonRow(params.personOnly, personStatus, lang) { params = params.copy(personOnly = it) }
                            SliderRow(tr("สว่าง", "Brightness"), params.brightness, -1f..1f, true) { params = params.copy(brightness = it) }
                            SliderRow(tr("คอนทราสต์", "Contrast"), params.contrast, -1f..1f, true) { params = params.copy(contrast = it) }
                            SliderRow(tr("ความสด", "Saturation"), params.saturation, -1f..1f, true) { params = params.copy(saturation = it) }
                            SliderRow(tr("โทนสี", "Warmth"), params.warmth, -1f..1f, true) { params = params.copy(warmth = it) }
                        }

                        2 -> {
                            FaceHint(faces, lang)
                            SliderRow(tr("เรียบเนียน", "Smooth"), params.smooth, 0f..1f, faceReady) { params = params.copy(smooth = it) }
                            SliderRow(tr("ผิวสว่าง", "Brighten"), params.whiten, 0f..1f, faceReady) { params = params.copy(whiten = it) }
                            Spacer(modifier = Modifier.height(8.dp))
                            Caption(tr("ปรับเฉพาะผิวหน้า ไม่เบลอผม คิ้ว ตา หรือปาก", "Only the skin is touched; hair, brows, eyes and lips stay sharp"))
                        }

                        else -> {
                            FaceHint(faces, lang)
                            SliderRow(tr("หน้าเรียว", "Slim face"), params.slim, 0f..1f, faceReady) { params = params.copy(slim = it) }
                            SliderRow(tr("ตาโต", "Bigger eyes"), params.eyes, 0f..1f, faceReady) { params = params.copy(eyes = it) }
                            Spacer(modifier = Modifier.height(8.dp))
                            Caption(tr("ปรับเบาๆ จะดูเป็นธรรมชาติที่สุด", "Subtle changes look the most natural"))
                        }
                    }
                }
            }
        }
    }
}

// ============================================================== ส่วนประกอบย่อย

/** ภาพตัวอย่างของฟิลเตอร์แต่ละแบบ: ตัดสี่เหลี่ยมจากภาพ (เอาส่วนบนที่มักเป็นใบหน้า) แล้วใส่ฟิลเตอร์เต็มความแรง */
private fun makeFilterThumbs(src: Bitmap): List<Bitmap> {
    val side = minOf(src.width, src.height)
    val x = (src.width - side) / 2
    val y = ((src.height - side) * 0.2f).toInt()
    val square = Bitmap.createBitmap(src, x, y, side, side)
    val small = Bitmap.createScaledBitmap(square, THUMB_SIZE, THUMB_SIZE, true)
    val base = IntArray(THUMB_SIZE * THUMB_SIZE)
    small.getPixels(base, 0, THUMB_SIZE, 0, 0, THUMB_SIZE, THUMB_SIZE)
    return FILTERS.indices.map { i ->
        val px = base.copyOf()
        ColorOps.apply(px, BeautyParams(filter = i, filterStrength = 1f))
        Bitmap.createBitmap(px, THUMB_SIZE, THUMB_SIZE, Bitmap.Config.ARGB_8888)
    }
}

@Composable
private fun FilterThumb(name: String, thumb: Bitmap?, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(72.dp)
            .iosClickable(pressedScale = 0.95f, role = Role.RadioButton, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .border(2.dp, if (selected) cs.onBackground else Color.Transparent, RoundedCornerShape(16.dp))
                .padding(3.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(cs.surfaceVariant)
        ) {
            if (thumb != null) {
                val image = remember(thumb) { thumb.asImageBitmap() }
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = name,
            color = if (selected) cs.onBackground else cs.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun PersonRow(checked: Boolean, status: Int, lang: String, onChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    fun tr(th: String, en: String) = if (lang == "th") th else en
    Row(
        modifier = Modifier.fillMaxWidth().height(44.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = tr("เฉพาะตัวคน", "Person only"),
                color = cs.onBackground,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = when {
                    !checked -> tr("แต่งทั้งภาพ", "Editing the whole photo")
                    status == 0 -> tr("กำลังหาตัวคน...", "Looking for the person...")
                    status == 2 -> tr("ไม่พบตัวคน แต่งทั้งภาพ", "No person found: editing the whole photo")
                    else -> tr("พื้นหลังไม่ถูกแตะ", "The background is left untouched")
                },
                color = cs.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = IosGreen,
                checkedBorderColor = IosGreen,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = cs.surfaceVariant,
                uncheckedBorderColor = cs.surfaceVariant
            )
        )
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
    Text(
        text = text,
        color = cs.onSurfaceVariant,
        fontSize = 13.sp,
        modifier = Modifier.height(28.dp).padding(top = 4.dp)
    )
}

@Composable
private fun Caption(text: String) {
    Text(text = text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onChange: (Float) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val v = (value * 100f).toInt()
    Row(
        modifier = Modifier.fillMaxWidth().height(36.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (enabled) cs.onBackground else cs.onSurfaceVariant,
            fontSize = 14.sp,
            maxLines = 1,
            modifier = Modifier.width(88.dp)
        )
        IosSlider(
            value = value,
            range = range,
            enabled = enabled,
            onChange = onChange,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = if (range.start < 0f && v > 0) "+$v" else "$v",
            color = cs.onSurfaceVariant,
            fontSize = 13.sp,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(38.dp)
        )
    }
}

/** สไลเดอร์สไตล์ iOS: รางบาง ปุ่มกลมสีขาวมีเงา สไลเดอร์ที่มีค่าติดลบได้จะเติมสีจากตรงกลาง */
@Composable
private fun IosSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val currentOnChange by rememberUpdatedState(onChange)
    val density = LocalDensity.current.density
    var widthPx by remember { mutableStateOf(1f) }
    val span = range.endInclusive - range.start
    val frac = ((value - range.start) / span).coerceIn(0f, 1f)
    val centered = range.start < 0f
    val activeColor = cs.onBackground
    val inactiveColor = cs.surfaceVariant
    val alpha = if (enabled) 1f else 0.4f
    val thumbRadiusPx = 13f * density

    fun update(x: Float) {
        val usable = (widthPx - 2f * thumbRadiusPx).coerceAtLeast(1f)
        val f = ((x - thumbRadiusPx) / usable).coerceIn(0f, 1f)
        currentOnChange(range.start + f * span)
    }

    Box(
        modifier = modifier
            .height(36.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled) {
                if (enabled) {
                    detectTapGestures { offset -> update(offset.x) }
                }
            }
            .pointerInput(enabled) {
                if (enabled) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset -> update(offset.x) },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            update(change.position.x)
                        }
                    )
                }
            }
            .drawBehind {
                val r = 13.dp.toPx()
                val trackH = 4.dp.toPx()
                val cy = size.height / 2f
                val left = r
                val right = size.width - r
                val x = left + frac * (right - left)
                val corner = CornerRadius(trackH / 2f, trackH / 2f)

                drawRoundRect(
                    color = inactiveColor.copy(alpha = alpha),
                    topLeft = Offset(left, cy - trackH / 2f),
                    size = Size(right - left, trackH),
                    cornerRadius = corner
                )
                val anchor = if (centered) left + (right - left) / 2f else left
                val from = minOf(anchor, x)
                val to = maxOf(anchor, x)
                if (to - from > 0.5f) {
                    drawRoundRect(
                        color = activeColor.copy(alpha = alpha),
                        topLeft = Offset(from, cy - trackH / 2f),
                        size = Size(to - from, trackH),
                        cornerRadius = corner
                    )
                }
                // เงาและปุ่ม
                drawCircle(
                    color = Color.Black.copy(alpha = 0.28f * alpha),
                    radius = r + 1.dp.toPx(),
                    center = Offset(x, cy + 1.5f.dp.toPx())
                )
                drawCircle(
                    color = Color.White.copy(alpha = alpha),
                    radius = r,
                    center = Offset(x, cy)
                )
            }
    )
}
