package com.maru.upscaler

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import com.maru.upscaler.ui.CalibrationScreen
import com.maru.upscaler.ui.IosButton
import com.maru.upscaler.ui.IosEasing
import com.maru.upscaler.ui.IosIconButton
import com.maru.upscaler.ui.MaruSettingsScreen
import com.maru.upscaler.ui.iosClickable
import com.maru.upscaler.ui.iosSpring
import com.vva.engine.VVAEngine
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

class ResultData(
    val full: Bitmap,
    val before: Bitmap,
    val previewAfter: Bitmap,
    val seconds: Double
)

sealed class PipelineResult {
    class Success(val data: ResultData) : PipelineResult()
    class Error(val message: String) : PipelineResult()
    object Cancelled : PipelineResult()
}

private enum class Phase { Idle, Processing, Result, Error }

private val MaruShapes = Shapes(extraSmall = RoundedCornerShape(14.dp))

private val MaruDark = darkColorScheme(
    background = Color.Black,
    surface = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFF2C2C2E),
    surfaceTint = Color.Transparent,
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFF8E8E93),
    error = Color(0xFFFF6B6B)
)

private val MaruLight = lightColorScheme(
    background = Color(0xFFF2F2F7),
    surface = Color.White,
    surfaceVariant = Color(0xFFE5E5EA),
    surfaceTint = Color.Transparent,
    onBackground = Color.Black,
    onSurface = Color.Black,
    onSurfaceVariant = Color(0xFF6C6C70),
    error = Color(0xFFD32F2F)
)

class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "MaruUpscaler"
        private const val MAX_INPUT_EDGE = 1024   // ด้านยาวสุดของภาพเข้า (ผลลัพธ์ = x4)
        private const val PREVIEW_EDGE = 2048     // ขนาดภาพพรีวิวบนจอ

        // ขนาดภาพเข้าเลือกอัตโนมัติจากความเร็ว GPU ที่วัดตอนปรับแต่งเครื่อง:
        // ใหญ่ที่สุดที่คาดว่าจะเสร็จภายใน TARGET_SECONDS (ไม่ต่ำกว่า MIN, ไม่เกิน MAX)
        private const val BENCH_PAD = 16          // เท่ากับ tile padding ค่าเริ่มต้นของ VVA
        private val BENCH_TILES = intArrayOf(96, 128, 192, 256)
        private const val TARGET_SECONDS = 50.0
        private const val MIN_INPUT_PIXELS = 512 * 512
        private const val MAX_INPUT_PIXELS = 1024 * 1024

        private const val ANIME_FILE = "maru-anime-x4.vva"
        private const val PHOTO_FILE = "maru-x4.vva"

        // โมเดลที่ผู้ใช้เลือก (เก็บใน prefs "model_mode")
        const val MODEL_PHOTO = 0
        const val MODEL_ANIME = 1

        // รูปแบบไฟล์ตอนบันทึก (เก็บใน prefs "save_format")
        const val SAVE_JPEG = 0
        const val SAVE_PNG = 1

        // เพิ่มเลขนี้เมื่อวิธีปรับแต่งเปลี่ยน เพื่อให้เครื่องที่เคยปรับแต่งแล้วทำใหม่ครั้งเดียวตอนอัปเดต
        // (2 = วัดแยกทั้งโมเดลภาพถ่ายและอนิเมะ)
        private const val CALIB_VERSION = 2
    }

    private val engineLock = Any()
    private var animeEngine: VVAEngine? = null
    private var photoEngine: VVAEngine? = null

    @Volatile
    private var activeEngine: VVAEngine? = null

    // การยกเลิกแบบอิงรอบงาน: งานรอบที่เริ่มแล้วจะถูกยกเลิกด้วยเลขรอบ งานรอบใหม่ไม่โดนผลของการยกเลิกรอบเก่า
    private val runSeqLock = Any()
    private var runSeq = 0

    @Volatile
    private var cancelledUpTo = 0

    private fun cancelAllRuns() {
        cancelledUpTo = synchronized(runSeqLock) { runSeq }
        activeEngine?.cancel()
    }

    // นับงานที่กำลังทำอยู่ ใช้เปิด/ปิด ProcessingService (foreground service) ให้ระบบไม่ฆ่าแอปตอนสลับแอป
    private val busyCount = AtomicInteger(0)

    private fun beginBusy() {
        if (busyCount.getAndIncrement() == 0) {
            try {
                ContextCompat.startForegroundService(this, Intent(this, ProcessingService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "เริ่ม ProcessingService ไม่ได้", e)
            }
        }
    }

    private fun endBusy() {
        if (busyCount.decrementAndGet() == 0) {
            try {
                stopService(Intent(this, ProcessingService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "หยุด ProcessingService ไม่ได้", e)
            }
        }
    }

    /** คัดลอกโมเดลจาก assets ไปไว้ในที่เก็บของแอป (เอนจินอ่านจากไฟล์จริง) */
    private fun modelFile(name: String): File? {
        return try {
            val dir = File(filesDir, "models").apply { mkdirs() }
            val target = File(dir, name)
            val expected = try {
                assets.openFd(name).use { it.length }
            } catch (e: Exception) {
                -1L
            }
            if (!target.exists() || (expected >= 0 && target.length() != expected)) {
                val tmp = File(dir, "$name.tmp")
                assets.open(name).use { input -> tmp.outputStream().use { input.copyTo(it) } }
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            }
            target
        } catch (e: Exception) {
            Log.e(TAG, "คัดลอกโมเดล $name ไม่สำเร็จ", e)
            null
        }
    }

    private fun loadEngine(fileName: String, gpu: Boolean = true): VVAEngine? {
        val file = modelFile(fileName) ?: return null
        val engine = VVAEngine()
        engine.setCacheDir(cacheDir.absolutePath)
        // โมเดลอัปสเกลบังคับใช้ GPU: ถ้า GPU ใช้ไม่ได้ให้ error ชัดเจน แทนที่จะเงียบๆ ไปรันบน CPU ซึ่งช้ามาก
        if (gpu) {
            engine.setDevice(VVAEngine.DEVICE_GPU)
            // tile ที่วัดได้ตอนปรับแต่งเครื่อง (GPU มือถือมักเร็วกว่าเมื่อใช้ tile เล็ก ไม่ใช่ใหญ่สุดเท่าที่หน่วยความจำพอ)
            val tile = if (fileName == ANIME_FILE) tileAnime else tilePhoto
            if (tile > 0) engine.setTileSize(tile)
        }
        if (!engine.init(file.absolutePath)) {
            Log.e(TAG, "โหลด $fileName ไม่สำเร็จ: ${engine.lastError}")
            engine.close()
            return null
        }
        return engine
    }

    /** เตรียมเอนจินล่วงหน้าตอนเปิดแอป เพื่อไม่ให้การทดสอบ GPU ครั้งแรกมาคั่นตอนกดอัปสเกล */
    private fun warmUpEngines() {
        // โหลดทีละตัวและปล่อยล็อกคั่นระหว่างตัว: ถ้าผู้ใช้กดอัปสเกลระหว่างนี้ จะรอแค่การโหลดตัวเดียว
        // (เดิมล็อกค้างจนโหลดครบทั้งสามโมเดล ทำให้การอัปสเกลครั้งแรกช้า)
        synchronized(engineLock) {
            if (!isDestroyed && animeEngine == null) animeEngine = loadEngine(ANIME_FILE)
        }
        synchronized(engineLock) {
            if (!isDestroyed && photoEngine == null) photoEngine = loadEngine(PHOTO_FILE)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cancelledUpTo = Int.MAX_VALUE
        activeEngine?.cancel()
        Thread {
            synchronized(engineLock) {
                    animeEngine?.close()
                photoEngine?.close()
                    animeEngine = null
                photoEngine = null
            }
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestMaxRefreshRate()

        // ไม่ให้หน้าจอดับขณะอยู่ในแอป (การอัปสเกลภาพใหญ่ใช้เวลานาน)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val prefs = getSharedPreferences("maru_prefs", MODE_PRIVATE)
        val savedTheme = prefs.getInt("theme_mode", 2)
        val savedLang = prefs.getString("app_lang", null) ?: if (Locale.getDefault().language == "th") "th" else "en"
        val alreadyCalibrated = prefs.getInt("calib_version", 0) >= CALIB_VERSION
        val savedModel = prefs.getInt("model_mode", MODEL_PHOTO)
        val savedFormat = prefs.getInt("save_format", SAVE_PNG)
        selectedModel = savedModel
        saveFormat = savedFormat
        budgetAnime = prefs.getInt("max_pixels_anime", MAX_INPUT_PIXELS)
        budgetPhoto = prefs.getInt("max_pixels_photo", MAX_INPUT_PIXELS)
        tileAnime = prefs.getInt("tile_anime", 0)
        tilePhoto = prefs.getInt("tile_photo", 0)

        // ครั้งแรกรอให้ผู้ใช้กดปุ่มปรับแต่งก่อน; ครั้งต่อไปเตรียมเอนจินล่วงหน้าเงียบๆ
        if (alreadyCalibrated) lifecycleScope.launch(Dispatchers.Default) { warmUpEngines() }

        enableEdgeToEdge()
        setContent {
            var themeMode by remember { mutableStateOf(savedTheme) }
            var currentLang by remember { mutableStateOf(savedLang) }
            var calibrated by remember { mutableStateOf(alreadyCalibrated) }
            var modelMode by remember { mutableStateOf(savedModel) }
            var saveFormatMode by remember { mutableStateOf(savedFormat) }

            val darkTheme = when (themeMode) {
                1 -> false
                2 -> true
                else -> isSystemInDarkTheme()
            }

            // ไอคอนแถบสถานะ/แถบนำทางให้ตรงกับธีมที่ผู้ใช้เลือก (ไม่ใช่ธีมของระบบ)
            val view = LocalView.current
            SideEffect {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }

            MaterialTheme(
                colorScheme = if (darkTheme) MaruDark else MaruLight,
                shapes = MaruShapes
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
                    if (!calibrated) {
                        CalibrationScreen(
                            lang = currentLang,
                            onCalibrate = { onProgress -> calibrate(currentLang, onProgress) },
                            onDone = {
                                calibrated = true
                                prefs.edit().putInt("calib_version", CALIB_VERSION).apply()
                            }
                        )
                    } else MainScreen(
                        themeMode = themeMode,
                        onThemeChange = { newTheme ->
                            themeMode = newTheme
                            prefs.edit().putInt("theme_mode", newTheme).apply()
                        },
                        lang = currentLang,
                        onLangChange = { newLang ->
                            currentLang = newLang
                            prefs.edit().putString("app_lang", newLang).apply()
                        },
                        modelMode = modelMode,
                        onModelModeChange = { newModel ->
                            modelMode = newModel
                            selectedModel = newModel
                            prefs.edit().putInt("model_mode", newModel).apply()
                        },
                        saveFormat = saveFormatMode,
                        onSaveFormatChange = { newFormat ->
                            saveFormatMode = newFormat
                            saveFormat = newFormat
                            prefs.edit().putInt("save_format", newFormat).apply()
                        },
                        diagnostics = { diagnosticsText(currentLang) },
                        onUpscale = { uri, lang, onProgress -> runPipeline(uri, lang, onProgress) },
                        onCancel = { cancelAllRuns() },
                        onSave = { bitmap -> saveToGallery(bitmap) }
                    )
                    }
                }
            }
        }
    }

    /** ขอให้จอทำงานที่รีเฟรชเรตสูงสุดของเครื่อง (ความละเอียดเดิม) อัตโนมัติ */
    private fun requestMaxRefreshRate() {
        try {
            @Suppress("DEPRECATION")
            val display = windowManager.defaultDisplay
            val current = display.mode
            val best = display.supportedModes
                .filter {
                    it.physicalWidth == current.physicalWidth &&
                        it.physicalHeight == current.physicalHeight
                }
                .maxByOrNull { it.refreshRate } ?: return
            val lp = window.attributes
            lp.preferredDisplayModeId = best.modeId
            lp.preferredRefreshRate = best.refreshRate
            window.attributes = lp
        } catch (e: Exception) {
            Log.w(TAG, "ตั้งค่า refresh rate สูงสุดไม่สำเร็จ", e)
        }
    }

    // ------------------------------------------------------------ diagnostics

    /** สรุปเวลาต่อ tile: tile แรก/สุดท้าย (ถ้าช้าลงเรื่อยๆ แสดงว่าเครื่องร้อน ถ้าช้าสม่ำเสมอแสดงว่า kernel ช้า) */
    private fun tileSummary(start: Long, stamps: List<Long>): String {
        if (stamps.size < 2) return ""
        val first = (stamps.first() - start) / 1000.0
        val last = (stamps.last() - stamps[stamps.size - 2]) / 1000.0
        val half = stamps.size / 2
        val firstHalf = (stamps[half - 1] - start) / 1000.0 / half
        val secondHalf = (stamps.last() - stamps[half - 1]) / 1000.0 / (stamps.size - half)
        return ", %d tiles, first %.0f s, last %.0f s, avg %.0f s -> %.0f s".format(stamps.size, first, last, firstHalf, secondHalf)
    }

    @Volatile private var benchAnime: String = ""

    @Volatile private var benchPhoto: String = ""

    @Volatile private var lastRunInfo: String = ""

    /** โมเดลอัปสเกลที่ผู้ใช้เลือก: MODEL_PHOTO (ภาพปกติ) หรือ MODEL_ANIME */
    @Volatile private var selectedModel: Int = MODEL_PHOTO

    /** รูปแบบไฟล์ตอนบันทึก: SAVE_PNG (ไม่สูญเสียคุณภาพ) หรือ SAVE_JPEG */
    @Volatile private var saveFormat: Int = SAVE_PNG

    /** จำนวนพิกเซลสูงสุดของภาพเข้า แยกตามโมเดล (ปรับอัตโนมัติตอนปรับแต่งเครื่อง) */
    @Volatile private var budgetAnime: Int = MAX_INPUT_PIXELS
    @Volatile private var budgetPhoto: Int = MAX_INPUT_PIXELS

    /** ขนาด tile ที่วัดได้ว่าเร็วที่สุดบนเครื่องนี้ แยกตามโมเดล (0 = ให้ VVA เลือกเอง) */
    @Volatile private var tileAnime: Int = 0
    @Volatile private var tilePhoto: Int = 0

    private fun budgetForSelected(): Int = if (selectedModel == MODEL_ANIME) budgetAnime else budgetPhoto

    /** ข้อความสถานะระบบสำหรับหน้าตั้งค่า (ให้ผู้ใช้แคปหน้าจอส่งมาวิเคราะห์ความช้าได้) */
    private fun diagnosticsText(lang: String): String {
        fun tr(th: String, en: String) = if (lang == "th") th else en
        fun mp(px: Int) = "%.2f MP".format(px / 1_000_000.0)
        val sb = StringBuilder()
        sb.append(tr("โมเดลอนิเมะ: ", "Anime model: "))
            .append(animeEngine?.gpuStatus ?: tr("ยังไม่ได้โหลด", "not loaded")).append('\n')
        sb.append(tr("โมเดลภาพถ่าย: ", "Photo model: "))
            .append(photoEngine?.gpuStatus ?: tr("ยังไม่ได้โหลด", "not loaded")).append('\n')
        sb.append(tr("โมเดลที่เลือก: ", "Selected model: "))
            .append(if (selectedModel == MODEL_ANIME) tr("อนิเมะ", "Anime") else tr("ภาพปกติ", "Photo")).append('\n')
        sb.append("tile (anime/photo): ")
            .append(if (tileAnime > 0) tileAnime.toString() else "auto").append(" / ")
            .append(if (tilePhoto > 0) tilePhoto.toString() else "auto").append('\n')
        if (benchAnime.isNotEmpty()) sb.append("bench anime: ").append(benchAnime).append('\n')
        if (benchPhoto.isNotEmpty()) sb.append("bench photo: ").append(benchPhoto).append('\n')
        sb.append(tr("ภาพเข้าสูงสุด (อนิเมะ/ภาพถ่าย): ", "Max input (anime/photo): "))
            .append(mp(budgetAnime)).append(" / ").append(mp(budgetPhoto)).append('\n')
        sb.append(tr("ครั้งล่าสุด: ", "Last run: "))
            .append(lastRunInfo.ifEmpty { tr("ยังไม่เคยอัปสเกล", "no upscale yet") })
        return sb.toString()
    }

    // ------------------------------------------------------------- calibrate

    private class BenchResult(val tile: Int, val budget: Int, val notes: String)

    /** คืนข้อความ error ถ้า GPU ใช้กับเอนจินนี้ไม่ได้ หรือ null ถ้าพร้อม */
    private fun gpuProblem(engine: VVAEngine?, lang: String): String? {
        fun tr(th: String, en: String) = if (lang == "th") th else en
        if (engine == null) return tr("โหลดโมเดลอัปสเกลไม่สำเร็จ", "Failed to load the upscale model")
        if (!engine.hasVulkan()) {
            return tr(
                "เครื่องนี้ไม่รองรับ Vulkan GPU ซึ่งแอปต้องใช้ในการอัปสเกล",
                "This device has no Vulkan GPU, which the app requires for upscaling"
            )
        }
        if (!engine.gpuStatus.startsWith("active")) {
            Log.e(TAG, "GPU ไม่พร้อม: ${engine.gpuStatus}")
            return tr(
                "ใช้ GPU ไม่ได้: ${engine.gpuStatus.take(120)}",
                "The GPU cannot be used: ${engine.gpuStatus.take(120)}"
            )
        }
        return null
    }

    /**
     * วัดความเร็วของเอนจินหนึ่งตัวที่ tile หลายขนาด แล้วเลือก tile ที่เร็วที่สุดกับจำนวนพิกเซลภาพเข้าสูงสุด
     * ที่คาดว่าเสร็จภายใน TARGET_SECONDS ใช้วัดแยกทุกโมเดล เพราะแต่ละโมเดลอาจใช้ความแม่นยำ (fp16/fp32) ต่างกันและเร็วไม่เท่ากัน
     * ช่วงความคืบหน้าที่ใช้คือ [from, from + 35]
     */
    private fun benchEngine(
        engine: VVAEngine,
        from: Int,
        label: String,
        lang: String,
        onProgress: (Int, String) -> Unit
    ): BenchResult? {
        fun tr(th: String, en: String) = if (lang == "th") th else en

        // อุ่นเครื่องด้วยภาพเล็กหนึ่งรอบ (GPU มือถือปรับความถี่ตามภาระงาน)
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).let { warm ->
            warm.eraseColor(0xFF808080.toInt())
            engine.upscale(warm) { _ -> true }?.recycle()
            warm.recycle()
        }
        // ลองทีละขนาด tile โดยใช้ภาพทดสอบขนาดเท่า "หนึ่ง tile พร้อม padding" พอดี (ไม่ต้องวัดซ้ำหลายรอบ)
        // แล้วคิดเวลาต่อพิกเซลของภาพจริง รวมส่วนที่ tile ซ้อนกันตรงขอบ
        var bestTile = 0
        var bestPerPixel = Double.MAX_VALUE
        val notes = StringBuilder()
        for ((i, t) in BENCH_TILES.withIndex()) {
            onProgress(from + 8 + i * 7, tr("กำลังวัดความเร็ว GPU ($label, tile $t)...", "Measuring GPU speed ($label, tile $t)..."))
            val side = t + 2 * BENCH_PAD
            val probe = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            probe.setPixels(texturedPixels(side), 0, side, 0, 0, side, side)
            engine.setTileSize(side) // ภาพ = หนึ่ง region พอดี จึงไม่ถูกแบ่ง tile
            val runStart = SystemClock.elapsedRealtime()
            val runOut = engine.upscale(probe) { _ -> true }
            val seconds = (SystemClock.elapsedRealtime() - runStart) / 1000.0
            probe.recycle()
            if (runOut == null) continue
            runOut.recycle()
            val perRegionPixel = seconds.coerceAtLeast(0.001) / (side.toDouble() * side)
            val overlap = (t + 2.0 * BENCH_PAD) / t
            val perPixel = perRegionPixel * overlap * overlap
            Log.i(TAG, "bench $label tile $t: %.2f s -> %.3g s/px".format(seconds, perPixel))
            notes.append("%d=%.1fs ".format(t, seconds))
            if (perPixel < bestPerPixel) {
                bestPerPixel = perPixel
                bestTile = t
            }
        }
        if (bestTile == 0) return null
        engine.setTileSize(bestTile)
        val budget = (TARGET_SECONDS / bestPerPixel).toLong()
            .coerceIn(MIN_INPUT_PIXELS.toLong(), MAX_INPUT_PIXELS.toLong()).toInt()
        Log.i(TAG, "bench $label -> tile $bestTile, budget $budget px")
        return BenchResult(bestTile, budget, notes.toString().trim())
    }

    /**
     * ปรับแต่งเครื่อง: โหลดทุกโมเดลเพื่อให้ VVA ทดสอบ GPU และเลือก kernel ที่เร็วที่สุดเอง
     * (ผลถูกจำไว้ในแคช) แล้ววัดความเร็วแยกทีละโมเดลเพื่อเลือก tile และขนาดภาพเข้าสูงสุด
     * คืนค่า null เมื่อสำเร็จ หรือข้อความ error
     */
    private suspend fun calibrate(lang: String, onProgress: (Int, String) -> Unit): String? {
        beginBusy()
        try {
            return calibrateInner(lang, onProgress)
        } finally {
            endBusy()
        }
    }

    private suspend fun calibrateInner(lang: String, onProgress: (Int, String) -> Unit): String? =
        withContext(Dispatchers.Default) {
            fun tr(th: String, en: String) = if (lang == "th") th else en
            synchronized(engineLock) {
                onProgress(5, tr("กำลังเตรียมระบบ...", "Preparing..."))

                // ---- โมเดลอนิเมะ ----
                onProgress(10, tr("กำลังทดสอบ GPU (โมเดลอนิเมะ)...", "Testing the GPU (anime model)..."))
                if (animeEngine == null) animeEngine = loadEngine(ANIME_FILE)
                val anime = animeEngine
                gpuProblem(anime, lang)?.let { return@withContext it }
                val animeResult = benchEngine(anime!!, 10, tr("อนิเมะ", "anime"), lang, onProgress)
                    ?: return@withContext tr("วัดความเร็ว GPU ไม่สำเร็จ", "Failed to measure the GPU speed")

                // ---- โมเดลภาพถ่าย ----
                onProgress(50, tr("กำลังทดสอบ GPU (โมเดลภาพถ่าย)...", "Testing the GPU (photo model)..."))
                if (photoEngine == null) photoEngine = loadEngine(PHOTO_FILE)
                val photo = photoEngine
                gpuProblem(photo, lang)?.let { return@withContext it }
                val photoResult = benchEngine(photo!!, 50, tr("ภาพถ่าย", "photo"), lang, onProgress)
                    ?: return@withContext tr("วัดความเร็ว GPU ไม่สำเร็จ", "Failed to measure the GPU speed")

                tileAnime = animeResult.tile
                budgetAnime = animeResult.budget
                benchAnime = animeResult.notes
                tilePhoto = photoResult.tile
                budgetPhoto = photoResult.budget
                benchPhoto = photoResult.notes
                getSharedPreferences("maru_prefs", MODE_PRIVATE).edit()
                    .putInt("tile_anime", tileAnime).putInt("max_pixels_anime", budgetAnime)
                    .putInt("tile_photo", tilePhoto).putInt("max_pixels_photo", budgetPhoto)
                    .apply()
            }
            onProgress(100, tr("เสร็จสิ้น", "Done"))
            null
        }

    /** ภาพทดสอบที่มีลายและสัญญาณรบกวน (ใกล้ภาพจริงกว่าภาพสีเทาเรียบ) */
    private fun texturedPixels(side: Int): IntArray {
        val px = IntArray(side * side)
        var seed = 12345
        for (y in 0 until side) {
            for (x in 0 until side) {
                seed = seed * 1103515245 + 12345
                val noise = (seed ushr 16) and 0x3F
                val r = ((x * 255 / side) + noise).coerceIn(0, 255)
                val g = ((y * 255 / side) + noise).coerceIn(0, 255)
                val b = (((x / 8 + y / 8) and 1) * 120 + noise).coerceIn(0, 255)
                px[y * side + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return px
    }

    // ---------------------------------------------------------------- pipeline

    private suspend fun runPipeline(
        uri: Uri,
        lang: String,
        onProgress: (Int, String) -> Unit
    ): PipelineResult {
        beginBusy()
        try {
            return runPipelineInner(uri, lang, onProgress)
        } finally {
            endBusy()
        }
    }

    private suspend fun runPipelineInner(
        uri: Uri,
        lang: String,
        onProgress: (Int, String) -> Unit
    ): PipelineResult = withContext(Dispatchers.Default) {
        fun tr(th: String, en: String) = if (lang == "th") th else en
        val started = SystemClock.elapsedRealtime()

        // เลขรอบของงานนี้ ใช้เช็กว่าถูกยกเลิกหรือยัง (การยกเลิกรอบเก่าไม่กระทบรอบใหม่)
        val myRun = synchronized(runSeqLock) { ++runSeq }
        fun cancelled() = myRun <= cancelledUpTo

        onProgress(2, tr("กำลังเริ่มระบบ AI...", "Starting AI engine..."))

        onProgress(5, tr("กำลังอ่านภาพ...", "Reading image..."))
        val input = decodeInput(uri)
            ?: return@withContext PipelineResult.Error(tr("อ่านภาพไม่สำเร็จ", "Cannot read the image"))
        if (cancelled()) return@withContext PipelineResult.Cancelled

        val out: Bitmap = synchronized(engineLock) {
            // ---- ใช้โมเดลตามที่ผู้ใช้เลือก (ภาพปกติ / อนิเมะ) ----
            // ถ้าเอนจินยังไม่ถูกโหลด (เช่น หลังอัปเดตแอปหรือล้างแคช) VVA จะทดสอบ GPU ใหม่ตอนโหลด ซึ่งอาจใช้เวลานาน
            val needsLoad = if (selectedModel == MODEL_ANIME) animeEngine == null else photoEngine == null
            onProgress(
                8,
                if (needsLoad) tr(
                    "กำลังเตรียมโมเดล (ครั้งแรกหลังอัปเดตหรือล้างแคชอาจใช้เวลานาน)...",
                    "Preparing the model (the first time after an update or cache clear can take a while)..."
                ) else tr("กำลังเตรียมโมเดล...", "Preparing the model...")
            )
            if (cancelled()) return@withContext PipelineResult.Cancelled

            val engine: VVAEngine? = if (selectedModel == MODEL_ANIME) {
                if (animeEngine == null) animeEngine = loadEngine(ANIME_FILE)
                animeEngine
            } else {
                if (photoEngine == null) photoEngine = loadEngine(PHOTO_FILE)
                photoEngine
            }
            if (engine == null) {
                return@withContext PipelineResult.Error(
                    tr(
                        "โหลดโมเดลอัปสเกลไม่สำเร็จ",
                        "Failed to load the upscale model"
                    )
                )
            }
            if (!engine.hasVulkan()) {
                return@withContext PipelineResult.Error(
                    tr(
                        "เครื่องนี้ไม่รองรับ Vulkan GPU ซึ่งแอปต้องใช้ในการอัปสเกล",
                        "This device has no Vulkan GPU, which the app requires for upscaling"
                    )
                )
            }

            val upscalingText = tr("กำลังอัปสเกล...", "Upscaling...")
            onProgress(10, upscalingText)

            activeEngine = engine
            val upscaleStart = SystemClock.elapsedRealtime()
            val tileStamps = ArrayList<Long>() // เวลาที่แต่ละ tile เสร็จ ใช้ดูว่าช้าสม่ำเสมอหรือช้าลงเรื่อยๆ (เครื่องร้อน)
            val bitmap = try {
                engine.upscale(input) { fraction ->
                    tileStamps.add(SystemClock.elapsedRealtime())
                    // เวลาที่เหลือแสดงเป็นบรรทัดแยกในหน้าประมวลผล (คำนวณที่ MainScreen) จึงไม่ใส่ซ้ำในข้อความสถานะ
                    onProgress(10 + (fraction * 85f).toInt().coerceIn(0, 85), upscalingText)
                    !cancelled()
                }
            } finally {
                activeEngine = null
            }
            val upscaleSeconds = (SystemClock.elapsedRealtime() - upscaleStart) / 1000.0
            if (bitmap != null) {
                lastRunInfo = "${input.width}x${input.height} -> ${bitmap.width}x${bitmap.height}, " +
                    "%.1f s, ".format(upscaleSeconds) +
                    (if (engine.lastDevice == VVAEngine.DEVICE_GPU) "GPU" else "CPU") +
                    (if (engine === photoEngine) ", photo" else ", anime") +
                    tileSummary(upscaleStart, tileStamps)
            }
            if (bitmap == null) {
                if (cancelled()) return@withContext PipelineResult.Cancelled
                Log.e(TAG, "upscale ล้มเหลว: ${engine.lastError} | GPU: ${engine.gpuStatus}")
                val message = engine.lastError.orEmpty()
                return@withContext PipelineResult.Error(
                    if (message.contains("memory", ignoreCase = true)) {
                        tr("หน่วยความจำไม่พอ", "Out of memory")
                    } else if (message.contains("GPU", ignoreCase = true)) {
                        tr(
                            "ใช้ GPU ไม่ได้ ลองล้างแคชของแอปแล้วเปิดใหม่",
                            "The GPU is unavailable. Clear the app cache and reopen"
                        )
                    } else {
                        tr("อัปสเกลล้มเหลว", "Upscaling failed")
                    }
                )
            }
            bitmap
        }

        val longOut = max(out.width, out.height)
        val previewAfter = if (longOut > PREVIEW_EDGE) {
            val s = PREVIEW_EDGE.toFloat() / longOut
            Bitmap.createScaledBitmap(
                out,
                (out.width * s).toInt().coerceAtLeast(1),
                (out.height * s).toInt().coerceAtLeast(1),
                true
            )
        } else out

        val seconds = (SystemClock.elapsedRealtime() - started) / 1000.0
        onProgress(100, tr("เสร็จสิ้น", "Done"))
        PipelineResult.Success(ResultData(out, input, previewAfter, seconds))
    }

    /** อ่านภาพ: ลดขนาด, หมุนตาม EXIF, ทำให้เป็น ARGB_8888 ทึบแสง */
    private fun decodeInput(uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val edge = MAX_INPUT_EDGE
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= edge) sample *= 2

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            var bmp = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            val orientation = try {
                contentResolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            } catch (e: Exception) {
                ExifInterface.ORIENTATION_NORMAL
            }

            val m = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    m.postRotate(90f)
                    m.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    m.postRotate(-90f)
                    m.postScale(-1f, 1f)
                }
                else -> Unit
            }
            if (!m.isIdentity) {
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            }
            if (bmp.config != Bitmap.Config.ARGB_8888) {
                bmp = bmp.copy(Bitmap.Config.ARGB_8888, false) ?: return null
            }
            if (bmp.hasAlpha()) {
                // โมเดลไม่รองรับ alpha: วางบนพื้นขาวก่อน
                val flat = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                AndroidCanvas(flat).apply {
                    drawColor(AndroidColor.WHITE)
                    drawBitmap(bmp, 0f, 0f, null)
                }
                bmp = flat
            }
            val longEdge = max(bmp.width, bmp.height)
            var s = 1f
            if (longEdge > edge) s = edge.toFloat() / longEdge
            val area = bmp.width.toDouble() * bmp.height * s * s
            val budget = budgetForSelected()
            if (area > budget) s *= sqrt(budget / area).toFloat()
            if (s < 1f) {
                val nw = (bmp.width * s).roundToInt().coerceAtLeast(1)
                val nh = (bmp.height * s).roundToInt().coerceAtLeast(1)
                bmp = NativeImage.resize(bmp, nw, nh) ?: Bitmap.createScaledBitmap(bmp, nw, nh, true)
            }
            bmp
        } catch (e: Exception) {
            Log.e(TAG, "decodeInput ล้มเหลว", e)
            null
        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "decodeInput หน่วยความจำไม่พอ", e)
            null
        }
    }

    private suspend fun saveToGallery(bitmap: Bitmap): Boolean = withContext(Dispatchers.IO) {
        var created: Uri? = null
        try {
            val png = saveFormat == SAVE_PNG
            val values = ContentValues().apply {
                put(
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    "MaruUpscale_${System.currentTimeMillis()}." + (if (png) "png" else "jpg")
                )
                put(MediaStore.MediaColumns.MIME_TYPE, if (png) "image/png" else "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/MaruUpscaler")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val target = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext false
            created = target

            val ok = contentResolver.openOutputStream(target)?.use {
                if (png) bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                else bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)
            } ?: false
            if (!ok) {
                contentResolver.delete(target, null, null)
                return@withContext false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                contentResolver.update(target, done, null, null)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "บันทึกภาพล้มเหลว", e)
            created?.let {
                try {
                    contentResolver.delete(it, null, null)
                } catch (_: Exception) {
                }
            }
            false
        }
    }
}

// ------------------------------------------------------------------------ UI

@Composable
fun MainScreen(
    themeMode: Int,
    onThemeChange: (Int) -> Unit,
    lang: String,
    onLangChange: (String) -> Unit,
    modelMode: Int,
    onModelModeChange: (Int) -> Unit,
    saveFormat: Int,
    onSaveFormatChange: (Int) -> Unit,
    diagnostics: () -> String,
    onUpscale: suspend (Uri, String, (Int, String) -> Unit) -> PipelineResult,
    onCancel: () -> Unit,
    onSave: suspend (Bitmap) -> Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme

    var result by remember { mutableStateOf<ResultData?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var statusText by remember { mutableStateOf("") }
    var etaSeconds by remember { mutableStateOf<Int?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var sliderPosition by remember { mutableStateOf(0.5f) }
    var userTouched by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    val runCounter = remember { intArrayOf(0) }
    val etaBase = remember { longArrayOf(0L, 0L) }   // [0] = เวลาเริ่มวัด, [1] = progress ตอนเริ่มวัด
    val lastData = remember { mutableStateOf<ResultData?>(null) }

    val phase = when {
        isProcessing -> Phase.Processing
        result != null -> Phase.Result
        errorText != null -> Phase.Error
        else -> Phase.Idle
    }
    val hasContent = phase != Phase.Idle
    val shown = result ?: lastData.value

    fun tr(th: String, en: String) = if (lang == "th") th else en

    // เก็บผลลัพธ์ล่าสุดไว้ชั่วคราว ให้แอนิเมชันตอนออกจากหน้าผลลัพธ์ยังมีภาพให้แสดง
    LaunchedEffect(result) {
        if (result != null) lastData.value = result
    }
    LaunchedEffect(phase) {
        if (phase != Phase.Result) {
            delay(500)
            lastData.value = null
        }
    }

    // เปิดหน้าผลลัพธ์: เส้นแบ่งไหลมาที่กลางภาพอย่างนุ่มนวล (หยุดทันทีถ้าผู้ใช้แตะ)
    LaunchedEffect(result) {
        if (result != null) {
            userTouched = false
            sliderPosition = 1f
            animate(
                initialValue = 1f,
                targetValue = 0.5f,
                animationSpec = spring(dampingRatio = 1f, stiffness = 70f)
            ) { v, _ -> if (!userTouched) sliderPosition = v }
        }
    }

    fun resetAll() {
        if (isProcessing) {
            job?.cancel()
            onCancel()
        }
        runCounter[0]++
        isProcessing = false
        result = null
        errorText = null
        progress = 0
        statusText = ""
        etaSeconds = null
        sliderPosition = 0.5f
    }

    fun startUpscale(uri: Uri) {
        if (isProcessing) {
            job?.cancel()
            onCancel()
        }
        val runId = ++runCounter[0]
        result = null
        errorText = null
        progress = 0
        etaSeconds = null
        etaBase[0] = 0L
        etaBase[1] = 0L
        sliderPosition = 0.5f
        statusText = tr("กำลังเตรียม...", "Preparing...")
        isProcessing = true
        job = scope.launch {
            val r = onUpscale(uri, lang) { p, s ->
                if (runId == runCounter[0]) {
                    progress = p
                    statusText = s
                    // ประมาณเวลาที่เหลือจากความเร็วของ tile ที่เสร็จแล้ว (ช่วง 10..95%)
                    if (p in 11..94) {
                        val now = SystemClock.elapsedRealtime()
                        if (etaBase[0] == 0L) {
                            etaBase[0] = now
                            etaBase[1] = p.toLong()
                        } else if (p - etaBase[1] >= 4) {
                            val perUnit = (now - etaBase[0]).toDouble() / (p - etaBase[1])
                            val raw = (perUnit * (95 - p) / 1000.0 + 0.5).toInt()
                            val prev = etaSeconds
                            etaSeconds = if (prev == null) raw else (prev * 2 + raw + 1) / 3
                        }
                    }
                }
            }
            if (runId == runCounter[0]) {
                when (r) {
                    is PipelineResult.Success -> result = r.data
                    is PipelineResult.Error -> errorText = r.message
                    PipelineResult.Cancelled -> Unit
                }
                isProcessing = false
            }
        }
    }

    fun doSave() {
        val data = result ?: return
        if (isSaving) return
        isSaving = true
        scope.launch {
            val ok = onSave(data.full)
            isSaving = false
            Toast.makeText(
                context,
                if (ok) tr("บันทึกรูปภาพเรียบร้อย!", "Image saved successfully!")
                else tr("บันทึกไม่สำเร็จ", "Failed to save"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) doSave()
        else Toast.makeText(
            context,
            tr("ต้องอนุญาตการเข้าถึงที่เก็บข้อมูลเพื่อบันทึกภาพ", "Storage permission is required to save"),
            Toast.LENGTH_SHORT
        ).show()
    }

    fun requestSave() {
        val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        else doSave()
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) startUpscale(uri)
    }

    BackHandler(enabled = showSettings || hasContent) {
        if (showSettings) showSettings = false else resetAll()
    }

    // เปลี่ยนหน้าหลัก <-> ตั้งค่า แบบ push ของ iOS (หน้าเดิมเลื่อนถอยหลังเล็กน้อย)
    AnimatedContent(
        targetState = showSettings,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (targetState) {
                (slideInHorizontally(animationSpec = iosSpring(400f)) { it }) togetherWith
                    (slideOutHorizontally(animationSpec = iosSpring(400f)) { -it / 4 } +
                        fadeOut(animationSpec = iosSpring(400f)))
            } else {
                ((slideInHorizontally(animationSpec = iosSpring(400f)) { -it / 4 } +
                    fadeIn(animationSpec = iosSpring(400f))) togetherWith
                    (slideOutHorizontally(animationSpec = iosSpring(400f)) { it })).apply {
                    targetContentZIndex = -1f
                }
            }
        },
        label = "screen"
    ) { settingsVisible ->
        if (settingsVisible) {
            MaruSettingsScreen(
                themeMode = themeMode,
                onThemeChange = onThemeChange,
                lang = lang,
                onLangChange = onLangChange,
                saveFormat = saveFormat,
                onSaveFormatChange = onSaveFormatChange,
                diagnostics = diagnostics,
                onBack = { showSettings = false }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(cs.background)
            ) {
                // ---- แถบบน: ซ้าย = กากบาท (ระหว่างประมวลผล) / ย้อนกลับ, ขวา = เมนู ----
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val leftMode = when {
                        isProcessing -> 1
                        hasContent -> 2
                        else -> 0
                    }
                    Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        AnimatedContent(
                            targetState = leftMode,
                            transitionSpec = {
                                (fadeIn(animationSpec = tween(220)) +
                                    scaleIn(initialScale = 0.6f, animationSpec = tween(220, easing = IosEasing))) togetherWith
                                    (fadeOut(animationSpec = tween(120)) +
                                        scaleOut(targetScale = 0.6f, animationSpec = tween(120)))
                            },
                            label = "leftIcon"
                        ) { mode ->
                            when (mode) {
                                1 -> IosIconButton(onClick = { resetAll() }) {
                                    Icon(Icons.Default.Close, contentDescription = tr("ยกเลิก", "Cancel"), tint = cs.onBackground)
                                }
                                2 -> IosIconButton(onClick = { resetAll() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("ย้อนกลับ", "Back"), tint = cs.onBackground)
                                }
                                else -> Spacer(modifier = Modifier.size(44.dp))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    IosIconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Menu, contentDescription = tr("เมนู", "Menu"), tint = cs.onBackground)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // ---- พื้นที่หลัก: เปลี่ยนสถานะด้วย fade + scale นุ่มๆ ----
                    AnimatedContent(
                        targetState = phase,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(350, easing = IosEasing)) +
                                scaleIn(initialScale = 0.94f, animationSpec = tween(350, easing = IosEasing))) togetherWith
                                fadeOut(animationSpec = tween(180))
                        },
                        label = "phase"
                    ) { p ->
                        when (p) {
                            Phase.Idle -> CardBox {
                                Text(
                                    text = tr("ยังไม่ได้เลือกรูปภาพ", "No image selected"),
                                    color = cs.onSurfaceVariant,
                                    fontSize = 14.sp
                                )
                            }

                            Phase.Processing -> CardBox {
                                ProcessingView(
                                    progress = progress,
                                    etaSeconds = etaSeconds,
                                    statusText = statusText,
                                    thai = lang == "th"
                                )
                            }

                            Phase.Error -> CardBox {
                                Text(
                                    text = errorText ?: "",
                                    color = cs.error,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(24.dp)
                                )
                            }

                            Phase.Result -> {
                                val data = shown
                                if (data != null) {
                                    ResultView(
                                        data = data,
                                        position = { sliderPosition },
                                        onDrag = {
                                            userTouched = true
                                            sliderPosition = it
                                        },
                                        onTap = { target ->
                                            userTouched = true
                                            scope.launch {
                                                animate(
                                                    initialValue = sliderPosition,
                                                    targetValue = target,
                                                    animationSpec = spring(dampingRatio = 1f, stiffness = 400f)
                                                ) { v, _ -> sliderPosition = v }
                                            }
                                        },
                                        beforeLabel = tr("ก่อน", "Before"),
                                        afterLabel = tr("หลัง", "After"),
                                        timeText = tr(
                                            "เสร็จใน ${formatDuration(data.seconds, true)}",
                                            "Done in ${formatDuration(data.seconds, false)}"
                                        )
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // ---- เลือกโมเดล: ภาพปกติ / อนิเมะ (ซ่อนระหว่างประมวลผล) ----
                    AnimatedVisibility(visible = phase != Phase.Processing) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            ModelPicker(selected = modelMode, lang = lang, onSelect = onModelModeChange)
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }

                    // ---- ปุ่มด้านล่าง ----
                    val buttonMode = when (phase) {
                        Phase.Result -> 2
                        Phase.Processing -> 0
                        else -> 1
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = buttonMode,
                            transitionSpec = {
                                (fadeIn(animationSpec = tween(300)) +
                                    slideInVertically(animationSpec = iosSpring(400f)) { it / 2 }) togetherWith
                                    fadeOut(animationSpec = tween(150))
                            },
                            label = "buttons"
                        ) { mode ->
                            when (mode) {
                                2 -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    IosButton(
                                        text = tr("บันทึกภาพ", "Save Image"),
                                        onClick = { requestSave() },
                                        enabled = !isSaving,
                                        modifier = Modifier.width(150.dp)
                                    )
                                    IosButton(
                                        text = tr("เลือกรูปอื่น", "Another image"),
                                        onClick = { picker.launch("image/*") },
                                        filled = false,
                                        modifier = Modifier.width(150.dp)
                                    )
                                }

                                1 -> IosButton(
                                    text = tr("เลือกรูปภาพ", "Select Image"),
                                    onClick = { picker.launch("image/*") },
                                    modifier = Modifier.width(200.dp)
                                )

                                else -> Spacer(modifier = Modifier.height(50.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "© 2026 icecat",
                        fontSize = 13.sp,
                        color = cs.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun ModelPicker(selected: Int, lang: String, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val labels = listOf(
        MainActivity.MODEL_PHOTO to (if (lang == "th") "ภาพปกติ" else "Photo"),
        MainActivity.MODEL_ANIME to (if (lang == "th") "อนิเมะ" else "Anime")
    )
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(cs.surfaceVariant)
            .padding(3.dp)
    ) {
        labels.forEach { (id, label) ->
            val on = id == selected
            Box(
                modifier = Modifier
                    .width(110.dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (on) cs.onSurface else Color.Transparent)
                    .iosClickable(pressedScale = 1f, role = Role.RadioButton) { onSelect(id) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) cs.background else cs.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CardBox(content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
        content = content
    )
}

private fun formatDuration(seconds: Double, thai: Boolean): String {
    if (seconds < 60.0) {
        val value = String.format(Locale.US, "%.1f", seconds)
        return if (thai) "$value วินาที" else "$value s"
    }
    return formatEta(seconds.roundToInt(), thai)
}

private fun formatEta(seconds: Int, thai: Boolean): String {
    val m = seconds / 60
    val s = seconds % 60
    return if (thai) {
        if (m > 0) "$m นาที $s วินาที" else "$seconds วินาที"
    } else {
        if (m > 0) "$m min $s s" else "$seconds s"
    }
}

/** หน้าระหว่างประมวลผล: เปอร์เซ็นต์ + แถบความคืบหน้า + เวลาที่เหลือ */
@Composable
private fun ProcessingView(
    progress: Int,
    etaSeconds: Int?,
    statusText: String,
    thai: Boolean
) {
    val cs = MaterialTheme.colorScheme
    val shownPercent by animateIntAsState(
        targetValue = progress,
        animationSpec = tween(450, easing = IosEasing),
        label = "percent"
    )
    val fraction by animateFloatAsState(
        targetValue = (progress / 100f).coerceIn(0f, 1f),
        animationSpec = tween(450, easing = IosEasing),
        label = "fraction"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (thai) "กำลังประมวลผล" else "Processing",
            fontSize = 14.sp,
            color = cs.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "$shownPercent%",
            fontSize = 56.sp,
            fontWeight = FontWeight.Light,
            color = cs.onSurface
        )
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
        Text(text = statusText, fontSize = 13.sp, color = cs.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (etaSeconds == null) {
                if (thai) "กำลังคำนวณเวลา..." else "Estimating time..."
            } else {
                if (thai) "เหลืออีกประมาณ ${formatEta(etaSeconds, true)}"
                else "About ${formatEta(etaSeconds, false)} left"
            },
            fontSize = 13.sp,
            color = cs.onSurfaceVariant
        )
    }
}

/** หน้าผลลัพธ์: กรอบพอดีกับสัดส่วนภาพ ไม่มีแถบดำ */
@Composable
private fun ResultView(
    data: ResultData,
    position: () -> Float,
    onDrag: (Float) -> Unit,
    onTap: (Float) -> Unit,
    beforeLabel: String,
    afterLabel: String,
    timeText: String
) {
    val cs = MaterialTheme.colorScheme
    val beforeImg = remember(data.before) { data.before.asImageBitmap() }
    val afterImg = remember(data.previewAfter) { data.previewAfter.asImageBitmap() }
    val ratio = data.before.width.toFloat() / data.before.height.toFloat()

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            CompareView(
                before = beforeImg,
                after = afterImg,
                position = position,
                onDrag = onDrag,
                onTap = onTap,
                beforeLabel = beforeLabel,
                afterLabel = afterLabel,
                modifier = Modifier
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(16.dp))
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = timeText, fontSize = 12.sp, color = cs.onSurfaceVariant)
    }
}

/** เปรียบเทียบก่อน/หลัง: ลากหรือแตะเพื่อเลื่อนเส้นแบ่ง (ซ้าย = ก่อน, ขวา = หลัง) */
@Composable
private fun CompareView(
    before: ImageBitmap,
    after: ImageBitmap,
    position: () -> Float,
    onDrag: (Float) -> Unit,
    onTap: (Float) -> Unit,
    beforeLabel: String,
    afterLabel: String,
    modifier: Modifier = Modifier
) {
    val latestOnDrag by rememberUpdatedState(onDrag)
    val latestOnTap by rememberUpdatedState(onTap)
    var dragging by remember { mutableStateOf(false) }
    val handleScale by animateFloatAsState(
        targetValue = if (dragging) 1.3f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "handleScale"
    )

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false }
                ) { change, _ ->
                    change.consume()
                    latestOnDrag((change.position.x / size.width).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    latestOnTap((offset.x / size.width).coerceIn(0f, 1f))
                }
            }
    ) {
        Image(
            bitmap = after,
            contentDescription = afterLabel,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )
        Image(
            bitmap = before,
            contentDescription = beforeLabel,
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    clipRect(right = size.width * position()) {
                        this@drawWithContent.drawContent()
                    }
                },
            contentScale = ContentScale.Fit
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val x = size.width * position()
            drawLine(
                color = Color.White,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 3f
            )
            drawCircle(
                color = Color(0x33000000),
                radius = 17.dp.toPx() * handleScale,
                center = Offset(x, size.height / 2f)
            )
            drawCircle(
                color = Color.White,
                radius = 14.dp.toPx() * handleScale,
                center = Offset(x, size.height / 2f)
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .background(Color(0x99000000), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(beforeLabel, color = Color.White, fontSize = 11.sp)
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .background(Color(0x99000000), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(afterLabel, color = Color.White, fontSize = 11.sp)
        }
    }
}
