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
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import com.maru.upscaler.beauty.BrushStroke
import com.maru.upscaler.beauty.ColorOps
import com.maru.upscaler.beauty.FILTERS
import com.maru.upscaler.beauty.FaceFinder
import com.maru.upscaler.beauty.FaceGeo
import com.maru.upscaler.beauty.ImageLoader
import com.maru.upscaler.beauty.PersonFinder
import com.maru.upscaler.beauty.PersonMask
import com.maru.upscaler.beauty.RETOUCH_MODES
import com.maru.upscaler.beauty.brushPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot

private const val PREVIEW_EDGE = 1280   // เล็กพอให้วาดใหม่ทันทีที่ลากสไลเดอร์
private const val THUMB_SIZE = 128
private val PanelHeight = 216.dp

/**
 * หน้าแต่งรูป (สไตล์ iOS): ฟิลเตอร์ ปรับสี และรีทัช 13 โหมด (ปรับแต่ง สัดส่วน AI ทำผม เมคอัพ ใบหน้าอิ่มเอิบ ดวงตา
 * คอนทัวร์ โทนสีผิว รายละเอียดผิว เสริมไฟ รีทัชอัตโนมัติ แปรงรีทัช)
 * พรีวิวทำที่ภาพไม่เกิน 1280 px ให้ลื่น ตอนบันทึกจะประมวลผลซ้ำที่ความละเอียดเต็มของรูปต้นฉบับ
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
    var tab by remember { mutableStateOf(0) }            // 0 ฟิลเตอร์, 1 ปรับสี, 2 รีทัช
    var mode by remember { mutableStateOf<Int?>(null) }  // โหมดรีทัชที่เปิดอยู่ (null = หน้าเลือกโหมด)
    var makeupTab by remember { mutableStateOf("lip") }
    var brushKind by remember { mutableStateOf(0) }
    var brushSize by remember { mutableStateOf(0.035f) }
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
                tr("ตรวจจับใบหน้าไม่สำเร็จ โหมดที่ต้องใช้ใบหน้าจะใช้ไม่ได้", "Face detection failed; face tools are unavailable"),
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

    // พรีวิวเรียลไทม์: ตัววาดตัวเดียววนทำงานกับค่าล่าสุดเสมอ (conflate) ทุกครั้งที่วาดเสร็จจะแสดงทันที
    LaunchedEffect(renderer) {
        val r = renderer ?: return@LaunchedEffect
        snapshotFlow { params }.conflate().collect { p ->
            preview = withContext(Dispatchers.Default) { r.render(p) }
        }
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

    // ย้อนกลับ: ถ้าเปิดโหมดรีทัชอยู่ ให้กลับไปหน้าเลือกโหมดก่อน
    BackHandler {
        if (tab == 2 && mode != null) mode = null else onBack()
    }

    val faceReady = !faces.isNullOrEmpty()
    val personReady = person != null
    val changed = params != BeautyParams()
    val canSave = !saving && working != null
    val drawing = tab == 2 && mode == 12

    fun update(f: (BeautyParams) -> BeautyParams) {
        params = f(params)
    }

    Column(modifier = Modifier.fillMaxSize().background(cs.background)) {

        // ---------------------------------------------------------- แถบบน
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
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

        // ---------------------------------------------------------- พรีวิว (โหมดแปรงรีทัช: ปาดหรือแตะที่ภาพได้)
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            val shown = preview
            if (shown != null) {
                val image = remember(shown) { shown.asImageBitmap() }
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .aspectRatio(shown.width.toFloat() / shown.height.toFloat())
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                        .pointerInput(drawing, brushKind, brushSize) {
                            if (drawing) {
                                detectTapGestures { off ->
                                    val pt = brushPoint(off.x / size.width, off.y / size.height)
                                    params = params.copy(strokes = params.strokes + BrushStroke(brushKind, brushSize, listOf(pt)))
                                }
                            }
                        }
                        .pointerInput(drawing, brushKind, brushSize) {
                            if (drawing) {
                                detectDragGestures(
                                    onDragStart = { off ->
                                        val pt = brushPoint(off.x / size.width, off.y / size.height)
                                        params = params.copy(strokes = params.strokes + BrushStroke(brushKind, brushSize, listOf(pt)))
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val pt = brushPoint(change.position.x / size.width, change.position.y / size.height)
                                        val strokes = params.strokes
                                        if (strokes.isNotEmpty()) {
                                            val last = strokes.last()
                                            val prev = last.points.last()
                                            if (hypot(pt.x - prev.x, pt.y - prev.y) > 0.004f) {
                                                params = params.copy(
                                                    strokes = strokes.dropLast(1) + BrushStroke(last.kind, last.radius, last.points + pt)
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                        }
                )
            } else if (loadFailed) {
                Text(tr("เปิดรูปนี้ไม่ได้", "Could not open this image"), color = cs.error)
            } else {
                CircularProgressIndicator(color = cs.onBackground)
            }
        }

        // ---------------------------------------------------------- แท็บหลัก
        IosSegmented(
            options = listOf(
                "0" to tr("ฟิลเตอร์", "Filters"),
                "1" to tr("ปรับสี", "Adjust"),
                "2" to tr("รีทัช", "Retouch")
            ),
            selectedKey = tab.toString(),
            onSelect = { tab = it.toInt() },
            modifier = Modifier.padding(top = 10.dp).fillMaxWidth().padding(horizontal = 16.dp)
        )

        // ---------------------------------------------------------- แผงควบคุม
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp)
                .height(PanelHeight)
                .clip(RoundedCornerShape(22.dp))
                .background(cs.surface)
        ) {
            Crossfade(targetState = tab, label = "editorTab") { t ->
                Column(modifier = Modifier.fillMaxSize().padding(top = 10.dp, bottom = 4.dp)) {
                    when (t) {
                        0 -> {
                            PanelHeader(personCaption(personStatus, lang), tr("รีเซ็ต", "Reset"), changed && !saving) {
                                params = BeautyParams()
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            // แถวฟิลเตอร์เลื่อนได้เต็มขอบการ์ด เห็นปุ่มถัดไปโผล่ครึ่งหนึ่งเป็นสัญญาณว่าเลื่อนต่อได้
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FILTERS.forEachIndexed { index, preset ->
                                    FilterThumb(
                                        name = if (lang == "th") preset.nameTh else preset.nameEn,
                                        thumb = thumbs.getOrNull(index),
                                        selected = index == params.filter,
                                        onClick = { update { it.copy(filter = index) } }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(36.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (params.filter != 0) {
                                    SliderRow(tr("ความแรง", "Strength"), params.filterStrength, 0f..1f, true) { v ->
                                        update { it.copy(filterStrength = v) }
                                    }
                                } else {
                                    Caption(tr("เลือกฟิลเตอร์เพื่อปรับความแรง", "Pick a filter to adjust its strength"))
                                }
                            }
                        }

                        1 -> {
                            PanelHeader(personCaption(personStatus, lang), tr("รีเซ็ต", "Reset"), changed && !saving) {
                                params = BeautyParams()
                            }
                            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                                SliderRow(tr("สว่าง", "Brightness"), params.brightness, -1f..1f, true) { v -> update { it.copy(brightness = v) } }
                                SliderRow(tr("คอนทราสต์", "Contrast"), params.contrast, -1f..1f, true) { v -> update { it.copy(contrast = v) } }
                                SliderRow(tr("ความสด", "Saturation"), params.saturation, -1f..1f, true) { v -> update { it.copy(saturation = v) } }
                                SliderRow(tr("โทนสี", "Warmth"), params.warmth, -1f..1f, true) { v -> update { it.copy(warmth = v) } }
                            }
                        }

                        else -> {
                            val m = mode
                            if (m == null) {
                                PanelHeader(tr("เลือกโหมดรีทัช", "Choose a retouch mode"), tr("รีเซ็ต", "Reset"), changed && !saving) {
                                    params = BeautyParams()
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    RETOUCH_MODES.forEach { rm ->
                                        ModeButton(
                                            mode = rm.id,
                                            label = if (lang == "th") rm.nameTh else rm.nameEn,
                                            onClick = { mode = rm.id }
                                        )
                                    }
                                }
                            } else {
                                ModeHeader(
                                    title = modeName(m, lang),
                                    resetLabel = tr("รีเซ็ต", "Reset"),
                                    canReset = changed && !saving,
                                    onBack = { mode = null },
                                    onReset = { params = BeautyParams() }
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                ModePanel(
                                    mode = m,
                                    lang = lang,
                                    params = params,
                                    update = { f -> update(f) },
                                    faceReady = faceReady,
                                    personReady = personReady,
                                    makeupTab = makeupTab,
                                    onMakeupTab = { makeupTab = it },
                                    brushKind = brushKind,
                                    onBrushKind = { brushKind = it },
                                    brushSize = brushSize,
                                    onBrushSize = { brushSize = it }
                                )
                            }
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
            .width(68.dp)
            .iosClickable(pressedScale = 0.95f, role = Role.RadioButton, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .border(2.dp, if (selected) cs.onBackground else Color.Transparent, RoundedCornerShape(17.dp))
                .padding(3.dp)
                .clip(RoundedCornerShape(14.dp))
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

private fun personCaption(status: Int, lang: String): String = when (status) {
    0 -> if (lang == "th") "กำลังหาตัวคน..." else "Looking for the person..."
    2 -> if (lang == "th") "ไม่พบตัวคน ปรับทั้งภาพ" else "No person found: adjusting the whole photo"
    else -> if (lang == "th") "ปรับเฉพาะตัวคน พื้นหลังไม่ถูกแตะ" else "Applied to the person only"
}

/** แถบหัวของแผง: ข้อความสถานะทางซ้าย ปุ่มรีเซ็ตทางขวา */
@Composable
internal fun PanelHeader(caption: String, resetLabel: String, canReset: Boolean, onReset: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(28.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = caption,
            color = cs.onSurfaceVariant,
            fontSize = 12.sp,
            maxLines = 1,
            modifier = Modifier.weight(1f)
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

@Composable
internal fun Caption(text: String) {
    Text(text = text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
}

@Composable
internal fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onChange: (Float) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val v = ((value - range.start) / (range.endInclusive - range.start) * 100f).toInt()
    val shown = if (range.start < 0f) ((value / range.endInclusive) * 100f).toInt() else v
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
            text = if (range.start < 0f && shown > 0) "+$shown" else "$shown",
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
