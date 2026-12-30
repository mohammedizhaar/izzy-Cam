package com.izzy.cam

import android.Manifest
import android.app.Activity
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Intent
import android.media.MediaScannerConnection
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.OrientationEventListener
import android.view.Surface
import android.view.TextureView
import android.os.Environment
import android.provider.MediaStore
import android.util.Range
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import kotlin.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraFilter
import androidx.camera.core.CameraInfo
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.CameraSelector
import androidx.camera.core.AspectRatio
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class DialTarget(val label: String) {
    SHUTTER("SPEED"),
    EV("EV"),
    ISO("ISO"),
    FOCUS("FOCUS"),
    CLIP("CLIP"),
    LENS("LENS")
}

enum class FilmFilter(
    val label: String,
    val overlay: Color,
    // Android ColorMatrix layout: four rows of RGBA coefficients plus offset.
    val matrix4x5: FloatArray
) {
    NATURAL("NATURAL", Color.Transparent, floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )),
    CINE("CINE", Color.Transparent, floatArrayOf(
        1.08f, -0.025f, -0.025f, 0f, 0.018f,
        -0.015f, 1.015f, -0.01f, 0f, 0.006f,
        -0.045f, 0.035f, 0.94f, 0f, 0.018f,
        0f, 0f, 0f, 1f, 0f
    )),
    MONOCHROME("B&W", Color.Transparent, floatArrayOf(
        0.299f, 0.587f, 0.114f, 0f, 0f,
        0.299f, 0.587f, 0.114f, 0f, 0f,
        0.299f, 0.587f, 0.114f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )),
    LEICA_BW("LEICA B&W", Color.Transparent, floatArrayOf(
        0.37f, 0.73f, 0.14f, 0f, 0.035f,
        0.37f, 0.73f, 0.14f, 0f, 0.018f,
        0.37f, 0.73f, 0.14f, 0f, -0.012f,
        0f, 0f, 0f, 1f, 0f
    )),
    NIHON("NIHON", Color.Transparent, floatArrayOf(
        0.93f, -0.018f, -0.012f, 0f, 0.004f,
        -0.018f, 0.98f, 0.025f, 0f, 0.002f,
        -0.035f, 0.045f, 1.12f, 0f, 0.022f,
        0f, 0f, 0f, 1f, 0f
    ))
}

data class DetectedLens(
    // CameraX binds to a camera ID exposed by CameraManager. For a physical
    // lens inside a logical multi-camera, this is the parent logical camera ID.
    val cameraId: String,
    val mmLabel: String,
    val subLabel: String,
    val isFront: Boolean,
    val isMacro: Boolean,
    val zoomRatio: Float = 1f,
    val useDirectIdFilter: Boolean = true,
    val opticalFocalLengthMm: Float = 0f,
    val equivalentFocalLengthMm: Float = 0f,
    val physicalCameraId: String? = null
)

data class RecordedClip(
    val id: Long,
    val file: File,
    val filter: FilmFilter,
    val targetFps: Int,
    val is1080p: Boolean,
    val lensLabel: String,
    val durationSec: Float,
    val thumbnail: Bitmap?,

    val trimStartMs: Long = 0L,
    val trimEndMs: Long = -1L
)

private val BgBlack = Color(0xFF000000)
private val CellSurface = Color(0xFF0A0A0B)
private val CellSelected = Color(0xFF151519)
private val GridLine = Color(0xFF242429)
private val TextBright = Color(0xFFFFFFFF)
private val TextDim = Color(0xFF66666E)
private var NeonLime = Color(0xFFC8E655)
private val AccentPalette = listOf(Color(0xFFC8E655), Color(0xFFFF8A32), Color(0xFFB18CFF), Color(0xFF55A9FF), Color(0xFFFFD447))
private val AccentNames = listOf("LIME GREEN", "ORANGE", "PURPLE", "BLUE", "YELLOW")
private val RecRed = Color(0xFFFF3B30)

fun formatShutterTime(nanos: Long): String {
    val seconds = nanos.coerceAtLeast(1L) / 1_000_000_000.0
    return if (seconds >= 1.0) "${seconds.roundToInt()}S" else "1/${(1.0 / seconds).roundToInt().coerceAtLeast(1)}"
}

@OptIn(ExperimentalCamera2Interop::class)
fun activeLensCharacteristics(
    context: Context,
    camera: Camera?,
    lens: DetectedLens
): CameraCharacteristics? {
    val logicalCameraId = lens.cameraId.ifBlank {
        camera?.let { Camera2CameraInfo.from(it.cameraInfo).cameraId } ?: return null
    }
    return try {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val logical = manager.getCameraCharacteristics(logicalCameraId)
        if (lens.physicalCameraId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            manager.getCameraCharacteristics(lens.physicalCameraId)
        } else logical
    } catch (_: Exception) {
        null
    }
}

@OptIn(ExperimentalCamera2Interop::class)
fun supportedShutterRange(
    context: Context,
    camera: Camera?,
    lens: DetectedLens,
    photoMode: Boolean,
    fps: Int
): Range<Long>? {
    val characteristics = activeLensCharacteristics(context, camera, lens)
    val exposure = characteristics?.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        ?: camera?.let { Camera2CameraInfo.from(it.cameraInfo).getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE) }
        ?: return null
    val maxFrame = characteristics?.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION)
        ?: camera?.let { Camera2CameraInfo.from(it.cameraInfo).getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION) }
        ?: 30_000_000_000L
    val capabilities = characteristics?.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
        ?: camera?.let {
            Camera2CameraInfo.from(it.cameraInfo).getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
        }
    val manualSensor = capabilities?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) ?: false
    val lower = exposure.lower.coerceAtLeast(1L)
    val frameLimit = if (photoMode) 30_000_000_000L else 1_000_000_000L / fps.coerceAtLeast(1)
    val hardwareLimit = minOf(exposure.upper, maxFrame, frameLimit)
    val upper = if (!photoMode && !manualSensor) minOf(hardwareLimit, 66_666_666L) else hardwareLimit
    return Range(lower, upper.coerceAtLeast(lower))
}

fun getDraftsDir(context: Context): File {
    val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
    return File(base, "drafts").apply { if (!exists()) mkdirs() }
}

fun saveDraftsManifest(context: Context, clips: List<RecordedClip>) {
    try {
        val dir = getDraftsDir(context)
        val arr = JSONArray()
        for (c in clips) {
            if (!c.file.exists()) continue
            val obj = JSONObject().apply {
                put("id", c.id)
                put("fileName", c.file.name)
                put("filter", c.filter.name)
                put("targetFps", c.targetFps)
                put("is1080p", c.is1080p)
                put("lensLabel", c.lensLabel)
                put("durationSec", c.durationSec.toDouble())
                put("trimStartMs", c.trimStartMs)
                put("trimEndMs", c.trimEndMs)
            }
            arr.put(obj)
        }
        File(dir, "drafts_manifest.json").writeText(arr.toString())
    } catch (_: Exception) {
    }
}

fun loadDraftsFromDisk(context: Context): List<RecordedClip> {
    val dir = getDraftsDir(context)
    val manifest = File(dir, "drafts_manifest.json")
    val result = mutableListOf<RecordedClip>()
    val seenNames = mutableSetOf<String>()

    if (manifest.exists()) {
        try {
            val arr = JSONArray(manifest.readText())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val name = obj.optString("fileName")
                val file = File(dir, name)
                if (file.exists() && file.length() > 0L) {
                    val meta = extractClipMetadata(file)
                    val filterName = obj.optString("filter", FilmFilter.NATURAL.name)
                    val filter = when (filterName) {
                        "BW" -> FilmFilter.MONOCHROME
                        "VIVID", "LEICA", "FUJI" -> FilmFilter.NATURAL
                        else -> FilmFilter.entries.firstOrNull { it.name == filterName } ?: FilmFilter.NATURAL
                    }
                    result.add(
                        RecordedClip(
                            id = obj.optLong("id", System.nanoTime() + i),
                            file = file,
                            filter = filter,
                            targetFps = obj.optInt("targetFps", 24),
                            is1080p = obj.optBoolean("is1080p", true),
                            lensLabel = obj.optString("lensLabel", "25MM"),
                            durationSec = obj.optDouble("durationSec", meta.first.toDouble()).toFloat(),
                            thumbnail = meta.second,
                            trimStartMs = obj.optLong("trimStartMs", 0L),
                            trimEndMs = obj.optLong("trimEndMs", -1L)
                        )
                    )
                    seenNames.add(name)
                }
            }
        } catch (_: Exception) {
        }
    }

    val extraFiles = dir.listFiles { f -> f.isFile && f.extension.equals("mp4", ignoreCase = true) && f.name !in seenNames }
        ?.sortedBy { it.lastModified() }
        ?: emptyList()

    for (f in extraFiles) {
        if (f.length() > 0L) {
            val meta = extractClipMetadata(f)
            result.add(
                RecordedClip(
                    id = System.nanoTime(),
                    file = f,
                    filter = FilmFilter.NATURAL,
                    targetFps = 24,
                    is1080p = true,
                    lensLabel = "25MM",
                    durationSec = meta.first,
                    thumbnail = meta.second
                )
            )
        }
    }

    return result
}

class MainActivity : ComponentActivity() {
    var volumeUpShutterAction: (() -> Boolean)? = null

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP && event.repeatCount == 0) {
            if (volumeUpShutterAction?.invoke() == true) return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Hide the notification/status bar globally and draw the camera UI edge-to-edge.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent {
            PermissionGate()
        }
    }
}

@Composable
fun PermissionGate() {
    val context = LocalContext.current
    val corePermissions = remember {
        arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
    }
    val mediaPermissions = remember {
        when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= 33 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        }
    }
    val requestedPermissions = remember {
        (corePermissions + mediaPermissions).distinct().toTypedArray()
    }
    var coreGranted by remember {
        mutableStateOf(corePermissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        })
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        // Camera use must not be blocked if the user declines media access.
        coreGranted = corePermissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    LaunchedEffect(Unit) {
        val missing = requestedPermissions.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) launcher.launch(missing.toTypedArray())
    }

    if (coreGranted) {
        VwfndrVueCameraApp()
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgBlack),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "TAP TO GRANT CAMERA & MIC",
                color = TextBright,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { launcher.launch(requestedPermissions) }
            )
        }
    }
}

private fun isAdvancedCamera2Entry(entry: Camera2DiscoveryEntry): Boolean {
    val hasDepthOutput = entry.capabilities.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT)
    val focal = entry.focalLengthsMm.firstOrNull() ?: 0f
    val diagonal = if ((entry.sensorWidthMm ?: 0f) > 0f && (entry.sensorHeightMm ?: 0f) > 0f) {
        kotlin.math.hypot(entry.sensorWidthMm!!.toDouble(), entry.sensorHeightMm!!.toDouble()).toFloat()
    } else 0f
    val equivalent = if (focal > 0f && diagonal > 0f) focal * (43.27f / diagonal) else 0f
    val macroLike = (entry.minimumFocusDistance ?: 0f) >= 5f && equivalent in 24.1f..49.9f
    return hasDepthOutput || macroLike
}

private fun camera2LensDisplayLabel(entry: Camera2DiscoveryEntry): String {
    val focal = entry.focalLengthsMm.firstOrNull() ?: 0f
    val sensorDiagonal = if (
        (entry.sensorWidthMm ?: 0f) > 0f && (entry.sensorHeightMm ?: 0f) > 0f
    ) {
        kotlin.math.hypot(
            entry.sensorWidthMm!!.toDouble(),
            entry.sensorHeightMm!!.toDouble()
        ).toFloat()
    } else 0f
    val equivalent = if (focal > 0f && sensorDiagonal > 0f) {
        focal * (43.27f / sensorDiagonal)
    } else 0f
    // Prioritize explicit depth capability, then focal-length class. A short
    // focus distance alone must not mislabel a telephoto camera as macro.
    return when {
        entry.capabilities.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT) -> "DEPTH"
        equivalent in 1f..24f -> "UW"
        equivalent in 24.1f..49.9f && (entry.minimumFocusDistance ?: 0f) >= 5f -> "MACRO"
        equivalent >= 50f -> "TELE"
        focal > 0f -> "${focal}MM"
        else -> "CAM"
    }
}

data class CameraHardwareEntry(
    val parentCameraId: String,
    val physicalCameraId: String?,
    val facing: Int?,
    val hardwareLevel: Int?,
    val focalLengths: List<Float>,
    val minimumFocusDistance: Float?,
    val sensorWidthMm: Float?,
    val sensorHeightMm: Float?,
    val pixelWidth: Int?,
    val pixelHeight: Int?,
    val capabilities: List<Int>,
    val flashAvailable: Boolean?,
    val metadataSource: String
) {
    val key: String get() = "$parentCameraId|${physicalCameraId.orEmpty()}"
}

data class CameraXPhysicalDiagnostic(
    val parentCameraId: String,
    val logicalMultiCameraSupported: Boolean,
    val physicalCameraId: String?,
    val facing: String,
    val focalLengthsMm: List<Float>,
    val minimumFocusDistance: Float?,
    val pixelWidth: Int?,
    val pixelHeight: Int?,
    val sensorWidthMm: Float?,
    val sensorHeightMm: Float?
)

private fun probeCameraXPhysicalInventory(provider: ProcessCameraProvider): List<CameraXPhysicalDiagnostic> {
    val results = mutableListOf<CameraXPhysicalDiagnostic>()
    provider.availableCameraInfos.forEach { parentInfo ->
        val parentId = runCatching { Camera2CameraInfo.from(parentInfo).cameraId }
            .getOrElse { "Unknown parent (${parentInfo.hashCode()})" }
        val logicalSupported = runCatching { parentInfo.isLogicalMultiCameraSupported }.getOrDefault(false)
        val physicalInfos = runCatching { parentInfo.physicalCameraInfos }.getOrDefault(emptySet())
        if (physicalInfos.isEmpty()) {
            results += CameraXPhysicalDiagnostic(
                parentCameraId = parentId,
                logicalMultiCameraSupported = logicalSupported,
                physicalCameraId = null,
                facing = "No physical CameraInfo returned",
                focalLengthsMm = emptyList(),
                minimumFocusDistance = null,
                pixelWidth = null,
                pixelHeight = null,
                sensorWidthMm = null,
                sensorHeightMm = null
            )
        } else {
            physicalInfos.forEach { physicalInfo ->
                val camera2Info = runCatching { Camera2CameraInfo.from(physicalInfo) }.getOrNull()
                val physicalId = runCatching { camera2Info?.cameraId }.getOrNull()
                val focalLengths = runCatching {
                    camera2Info?.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                }.getOrNull()
                val pixelArray = runCatching {
                    camera2Info?.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
                }.getOrNull()
                val physicalSize = runCatching {
                    camera2Info?.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                }.getOrNull()
                val facing = runCatching {
                    camera2Info?.getCameraCharacteristic(CameraCharacteristics.LENS_FACING)
                }.getOrNull()
                val minFocus = runCatching {
                    camera2Info?.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
                }.getOrNull()
                results += CameraXPhysicalDiagnostic(
                    parentCameraId = parentId,
                    logicalMultiCameraSupported = logicalSupported,
                    physicalCameraId = physicalId,
                    facing = cameraFacingLabel(facing),
                    focalLengthsMm = focalLengths?.toList().orEmpty(),
                    minimumFocusDistance = minFocus,
                    pixelWidth = pixelArray?.width,
                    pixelHeight = pixelArray?.height,
                    sensorWidthMm = physicalSize?.width,
                    sensorHeightMm = physicalSize?.height
                )
            }
        }
    }
    return results.sortedWith(compareBy<CameraXPhysicalDiagnostic> { it.parentCameraId }.thenBy { it.physicalCameraId.orEmpty() })
}

data class LegacyCameraDiagnostic(val index: Int, val facing: String, val orientationDegrees: Int)

private fun probeLegacyCameraInventory(): List<LegacyCameraDiagnostic> {
    return try {
        (0 until android.hardware.Camera.getNumberOfCameras()).map { index ->
            val info = android.hardware.Camera.CameraInfo()
            android.hardware.Camera.getCameraInfo(index, info)
            LegacyCameraDiagnostic(
                index = index,
                facing = when (info.facing) {
                    android.hardware.Camera.CameraInfo.CAMERA_FACING_BACK -> "BACK"
                    android.hardware.Camera.CameraInfo.CAMERA_FACING_FRONT -> "FRONT"
                    else -> "UNKNOWN (${info.facing})"
                },
                orientationDegrees = info.orientation
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun probeCameraHardware(context: Context): List<CameraHardwareEntry> {
    val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val result = mutableListOf<CameraHardwareEntry>()
    val ids = try { manager.cameraIdList.toList() } catch (_: Exception) { emptyList() }

    fun entry(parentId: String, physicalId: String?, chars: CameraCharacteristics?, source: String) {
        result.add(
            CameraHardwareEntry(
                parentCameraId = parentId,
                physicalCameraId = physicalId,
                facing = chars?.get(CameraCharacteristics.LENS_FACING),
                hardwareLevel = chars?.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL),
                focalLengths = chars?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.toList().orEmpty(),
                minimumFocusDistance = chars?.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE),
                sensorWidthMm = chars?.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)?.width,
                sensorHeightMm = chars?.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)?.height,
                pixelWidth = chars?.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)?.width,
                pixelHeight = chars?.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)?.height,
                capabilities = chars?.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.toList().orEmpty(),
                flashAvailable = chars?.get(CameraCharacteristics.FLASH_INFO_AVAILABLE),
                metadataSource = source
            )
        )
    }

    ids.forEach { id ->
        val chars = try { manager.getCameraCharacteristics(id) } catch (_: Exception) { null }
        entry(id, null, chars, if (chars == null) "Metadata unavailable" else "Camera ID")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && chars != null) {
            val physicalIds = try { chars.physicalCameraIds.toList().sorted() } catch (_: Exception) { emptyList() }
            physicalIds.forEach { physicalId ->
                val physicalChars = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try { manager.getCameraCharacteristics(physicalId) } catch (_: Exception) { null }
                } else null
                entry(
                    id,
                    physicalId,
                    physicalChars,
                    when {
                        physicalChars != null -> "Physical camera metadata"
                        Build.VERSION.SDK_INT == Build.VERSION_CODES.P -> "Physical ID listed; Android 9 exposes parent metadata only"
                        else -> "Physical ID listed; metadata unavailable"
                    }
                )
            }
        }
    }
    return result.distinctBy { it.key }
}

private fun cameraFacingLabel(value: Int?): String = when (value) {
    CameraCharacteristics.LENS_FACING_BACK -> "BACK"
    CameraCharacteristics.LENS_FACING_FRONT -> "FRONT"
    CameraCharacteristics.LENS_FACING_EXTERNAL -> "EXTERNAL"
    null -> "UNKNOWN"
    else -> "UNKNOWN ($value)"
}

private fun cameraHardwareLevelLabel(value: Int?): String = when (value) {
    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL 3"
    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
    null -> "UNKNOWN"
    else -> "UNKNOWN ($value)"
}

private fun cameraCapabilityLabels(values: List<Int>): String = values.map { value ->
    when (value) {
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE -> "BACKWARD COMPATIBLE"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR -> "MANUAL SENSOR"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING -> "MANUAL POST-PROCESSING"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW -> "RAW"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_PRIVATE_REPROCESSING -> "PRIVATE REPROCESSING"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_READ_SENSOR_SETTINGS -> "READ SENSOR SETTINGS"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BURST_CAPTURE -> "BURST"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_YUV_REPROCESSING -> "YUV REPROCESSING"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT -> "DEPTH OUTPUT"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO -> "HIGH-SPEED VIDEO"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MOTION_TRACKING -> "MOTION TRACKING"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA -> "LOGICAL MULTI-CAMERA"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MONOCHROME -> "MONOCHROME"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_SECURE_IMAGE_DATA -> "SECURE IMAGE DATA"
        else -> "CAPABILITY $value"
    }
}.joinToString(" • ").ifBlank { "Not reported" }

private data class LensMetadata(
    val cameraId: String,
    val physicalCameraId: String?,
    val facing: Int,
    val opticalFocalLengthMm: Float,
    val equivalentFocalLengthMm: Float,
    val minFocusDiopters: Float,
    val megapixels: Float,
    val maxDigitalZoom: Float
)

private fun readLensMetadata(
    manager: CameraManager,
    cameraId: String,
    physicalCameraId: String? = null,
    characteristicsOverride: CameraCharacteristics? = null
): LensMetadata? {
    return try {
        val chars = characteristicsOverride ?: manager.getCameraCharacteristics(cameraId)
        // Keep every camera ID Android exposes, including auxiliary/depth IDs and
        // IDs with incomplete metadata. The user can hide unwanted entries in Settings.
        val facing = chars.get(CameraCharacteristics.LENS_FACING)
            ?: CameraCharacteristics.LENS_FACING_BACK
        // Some OEM auxiliary cameras omit focal-length metadata. Keep otherwise
        // usable color cameras discoverable; a zero value means "unknown".
        val opticalFocal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            ?.filter { it > 0f }
            ?.minOrNull() ?: 0f
        val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val equivalentFocal = if (opticalFocal > 0f && sensorSize != null && sensorSize.width > 0f && sensorSize.height > 0f) {
            // 35mm full-frame diagonal is approximately 43.27mm.
            // Using the reported physical sensor dimensions avoids the old fixed 5.8x guess.
            val sensorDiagonal = kotlin.math.hypot(sensorSize.width.toDouble(), sensorSize.height.toDouble()).toFloat()
            opticalFocal * (43.27f / sensorDiagonal)
        } else {
            // If focal length or sensor dimensions are missing, retain the
            // actual optical value when known; never fabricate an equivalent.
            opticalFocal
        }
        val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
        val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val megapixels = if (pixelArray != null) {
            pixelArray.width.toFloat() * pixelArray.height.toFloat() / 1_000_000f
        } else 0f
        val maxZoom = chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f
        LensMetadata(
            cameraId = cameraId,
            physicalCameraId = physicalCameraId,
            facing = facing,
            opticalFocalLengthMm = opticalFocal,
            equivalentFocalLengthMm = equivalentFocal,
            minFocusDiopters = minFocus,
            megapixels = megapixels,
            maxDigitalZoom = maxZoom
        )
    } catch (_: Exception) {
        null
    }
}

private fun focalLabel(mm: Float, fallback: String = "LENS"): String =
    if (mm > 0f) "${mm.roundToInt()}MM" else fallback

private fun lensPreferenceKey(lens: DetectedLens): String =
    "${lens.cameraId}|${lens.physicalCameraId.orEmpty()}|${lens.isFront}|${lens.subLabel}|${lens.zoomRatio}"

private fun camera2FallbackPreferenceKey(lens: DetectedLens): String =
    "${lens.cameraId}|${lens.physicalCameraId.orEmpty()}|${lens.subLabel}"

fun probeAllPhysicalLenses(context: Context): List<DetectedLens> {
    val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val cameraIds = try {
        manager.cameraIdList.toList()
    } catch (_: Exception) {
        emptyList()
    }
    if (cameraIds.isEmpty()) {
        return listOf(
            DetectedLens("", "AUTO", "BACK", false, false, useDirectIdFilter = false)
        )
    }

    val detected = mutableListOf<DetectedLens>()
    val backMetadata = mutableListOf<LensMetadata>()
    val frontMetadata = mutableListOf<LensMetadata>()
    val standaloneIds = cameraIds.toSet()

    // First collect cameras that Android exposes as independently openable IDs.
    for (id in cameraIds) {
        val metadata = readLensMetadata(manager, id) ?: continue
        if (metadata.facing == CameraCharacteristics.LENS_FACING_FRONT) frontMetadata.add(metadata)
        else backMetadata.add(metadata)
    }

    // Also inspect physical sensors hidden behind logical multi-camera IDs.
    // On Android 10+ these physical IDs can be queried but cannot be opened directly;
    // CameraX must bind their logical parent and request the corresponding zoom ratio.
    val logicalParentsWithReadablePhysicalLenses = mutableSetOf<String>()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        for (logicalId in cameraIds) {
            val logicalChars = try { manager.getCameraCharacteristics(logicalId) } catch (_: Exception) { continue }
            if (logicalChars.get(CameraCharacteristics.LENS_FACING) != CameraCharacteristics.LENS_FACING_BACK) continue
            val physicalIds = try { logicalChars.physicalCameraIds } catch (_: Exception) { emptySet<String>() }
            for (physicalId in physicalIds) {
                // IDs also listed as standalone cameras are already represented above.
                if (physicalId in standaloneIds) continue
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) continue
                val physicalChars = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try { manager.getCameraCharacteristics(physicalId) } catch (_: Exception) { null }
                } else null
                // A logical parent's metadata is not the physical sensor's metadata.
                // Never borrow it: preserve this child as unknown until the OEM exposes its own data.
                val physical = physicalChars?.let { readLensMetadata(manager, logicalId, physicalId, it) }
                    ?: LensMetadata(
                        cameraId = logicalId,
                        physicalCameraId = physicalId,
                        facing = CameraCharacteristics.LENS_FACING_BACK,
                        opticalFocalLengthMm = 0f,
                        equivalentFocalLengthMm = 0f,
                        minFocusDiopters = 0f,
                        megapixels = 0f,
                        maxDigitalZoom = 1f
                    )
                if (physical.facing != CameraCharacteristics.LENS_FACING_BACK) continue
                // Include physical children even when the parent omits focal metadata.
                // Unknown zoom/FOV is represented as 1x rather than silently dropping the lens.
                backMetadata.add(physical.copy(cameraId = logicalId, physicalCameraId = physicalId))
                logicalParentsWithReadablePhysicalLenses.add(logicalId)
            }
        }
    }

    // When a logical camera's physical children were readable, show those sensors
    // instead of also showing the aggregate logical camera as a duplicate lens tile.
    backMetadata.removeAll {
        it.physicalCameraId == null && it.cameraId in logicalParentsWithReadablePhysicalLenses
    }

    val primaryBack = backMetadata
        .filter { it.physicalCameraId == null || it.cameraId != it.physicalCameraId }
        .maxByOrNull { it.megapixels }
        ?: backMetadata.maxByOrNull { it.megapixels }
    val primaryEq = primaryBack?.equivalentFocalLengthMm ?: 0f
    // Create one tile per real rear camera. Physical children of logical cameras use
    // their parent ID and an optical zoom ratio; standalone IDs bind directly.
    for (metadata in backMetadata.distinctBy { it.cameraId to it.physicalCameraId }) {
        val relativeZoom = if (
            metadata.physicalCameraId != null &&
            primaryEq > 0f &&
            metadata.equivalentFocalLengthMm > 0f
        ) {
            metadata.equivalentFocalLengthMm / primaryEq
        } else 1f
        // Macro modules are often reported with a much shorter focal length
        // than the main camera. Do not reject them using a main-camera FOV ratio.
        // The close-focus capability plus low-resolution sensor distinguishes
        // the dedicated 2MP macro module on devices such as the Camon 20 Pro 5G.
        // Some dedicated macro modules (including fixed-focus 2MP modules)
        // report a zero minimum-focus distance. Identify those by low sensor
        // resolution and a normal/longer FOV; the ultra-wide remains separate.
        // A low-resolution macro module can also report a shorter focal length
        // than the main lens. Do not let that alone turn it into an ultra-wide.
        // Require a more substantial sensor for the automatic UW classification.
        val isUltraWideCandidate = primaryEq > 0f &&
            metadata.equivalentFocalLengthMm > 0f &&
            metadata.equivalentFocalLengthMm < primaryEq * 0.78f &&
            metadata.megapixels > 4.5f
        // Prefer close-focus evidence for low-resolution macro modules. If the
        // OEM omits focus data and the focal ratio is ambiguous, leave it as an
        // auxiliary/wide candidate rather than confidently swapping UW and macro.
        val isMacro = metadata.megapixels in 0.5f..4.5f &&
            (metadata.minFocusDiopters >= 5f ||
                metadata.equivalentFocalLengthMm <= 0f ||
                primaryEq <= 0f ||
                metadata.equivalentFocalLengthMm >= primaryEq * 0.78f)
        val isUltraWide = !isMacro && isUltraWideCandidate
        val isTele = !isMacro && primaryEq > 0f && metadata.equivalentFocalLengthMm > primaryEq * 1.25f
        val tag = when {
            isMacro -> "MACRO"
            isUltraWide -> "ULTRA WIDE"
            isTele -> "TELE"
            metadata.megapixels in 0.5f..4.5f -> "AUXILIARY"
            metadata.physicalCameraId != null && metadata.megapixels <= 0f &&
                metadata.equivalentFocalLengthMm <= 0f -> "AUXILIARY"
            metadata == primaryBack -> "MAIN"
            else -> "WIDE"
        }
        // Prefer the reported 35mm-equivalent focal length. If the OEM omits
        // focal metadata, retain a useful lens-type label instead of showing
        // the generic "LENS" placeholder for a known ultra-wide or macro.
        val missingFocalFallback = when {
            isMacro -> "MACRO"
            isUltraWide -> "UW"
            isTele -> "TELE"
            else -> "LENS"
        }
        val mm = focalLabel(metadata.equivalentFocalLengthMm, missingFocalFallback)
        val label = if (isMacro && mm.endsWith("MM")) "MACRO $mm" else mm
        detected.add(
            DetectedLens(
                cameraId = metadata.cameraId,
                mmLabel = label,
                subLabel = tag,
                isFront = false,
                isMacro = isMacro,
                zoomRatio = relativeZoom.coerceAtLeast(0.5f),
                useDirectIdFilter = true,
                opticalFocalLengthMm = metadata.opticalFocalLengthMm,
                equivalentFocalLengthMm = metadata.equivalentFocalLengthMm,
                physicalCameraId = metadata.physicalCameraId
            )
        )
    }

    for (metadata in frontMetadata) {
        detected.add(
            DetectedLens(
                cameraId = metadata.cameraId,
                mmLabel = focalLabel(metadata.equivalentFocalLengthMm, "FRONT"),
                subLabel = "FRONT",
                isFront = true,
                isMacro = false,
                useDirectIdFilter = true,
                opticalFocalLengthMm = metadata.opticalFocalLengthMm,
                equivalentFocalLengthMm = metadata.equivalentFocalLengthMm
            )
        )
    }

    // Keep explicit 2x and 3x digital crop options on the primary rear camera.
    // Their displayed focal lengths are calculated from the primary lens metadata.
    if (primaryBack != null) {
        val twoXEquivalent = primaryBack.equivalentFocalLengthMm * 2f
        detected.add(
            DetectedLens(
                cameraId = primaryBack.cameraId,
                mmLabel = focalLabel(twoXEquivalent, "2X"),
                subLabel = "2X DIGITAL",
                isFront = false,
                isMacro = false,
                zoomRatio = 2f,
                useDirectIdFilter = true,
                opticalFocalLengthMm = primaryBack.opticalFocalLengthMm,
                equivalentFocalLengthMm = twoXEquivalent
            )
        )

        // Only offer 3x when the primary camera reports that crop range.
        // This avoids showing a 3x tile that CameraX would silently clamp lower.
        if (primaryBack.maxDigitalZoom >= 3f) {
            val threeXEquivalent = primaryBack.equivalentFocalLengthMm * 3f
            detected.add(
                DetectedLens(
                    cameraId = primaryBack.cameraId,
                    mmLabel = focalLabel(threeXEquivalent, "3X"),
                    subLabel = "3X DIGITAL",
                    isFront = false,
                    isMacro = false,
                    zoomRatio = 3f,
                    useDirectIdFilter = true,
                    opticalFocalLengthMm = primaryBack.opticalFocalLengthMm,
                    equivalentFocalLengthMm = threeXEquivalent
                )
            )
        }
    }

    return detected.distinctBy { Triple(it.cameraId, it.physicalCameraId, it.subLabel) }
        .sortedWith(compareBy<DetectedLens>({ it.isFront }, { it.equivalentFocalLengthMm }, { it.subLabel }))
        .ifEmpty {
            listOf(DetectedLens("", "AUTO", "BACK", false, false, useDirectIdFilter = false))
        }
}

@OptIn(ExperimentalCamera2Interop::class, UnstableApi::class)
@SuppressLint("MissingPermission")
@Composable
fun VwfndrVueCameraApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current

    var allLensOptions by remember { mutableStateOf(listOf(DetectedLens("", "AUTO", "BACK", false, false, useDirectIdFilter = false))) }
    var allCameraHardware by remember { mutableStateOf<List<CameraHardwareEntry>>(emptyList()) }
    var legacyCameraInventory by remember { mutableStateOf<List<LegacyCameraDiagnostic>>(emptyList()) }
    var cameraXInventory by remember { mutableStateOf<List<String>>(emptyList()) }
    var cameraXPhysicalInventory by remember { mutableStateOf<List<CameraXPhysicalDiagnostic>>(emptyList()) }
    var camera2DiscoveryReport by remember { mutableStateOf(Camera2DiscoveryReport(emptyList(), emptyList(), emptyList(), emptyList())) }
    var camera2DiscoveryEnabled by remember {
        mutableStateOf(
            context.getSharedPreferences("izzy_camera_preferences", Context.MODE_PRIVATE)
                .getBoolean("camera2_lens_discovery_enabled", false)
        )
    }
    var showSettingsPage by remember { mutableStateOf(false) }
    // Standard lens inventory is deferred until the user enters lens selection.
    // Camera2 diagnostics remain restricted to Settings with discovery opted in.
    var lensInventoryRequested by remember { mutableStateOf(false) }
    LaunchedEffect(context, lensInventoryRequested, camera2DiscoveryEnabled, showSettingsPage) {
        val loadSettingsDiagnostics = showSettingsPage
        val result = withContext(Dispatchers.IO) {
            val lenses = if (lensInventoryRequested) {
                runCatching { probeAllPhysicalLenses(context) }
                    .getOrElse { listOf(DetectedLens("", "AUTO", "BACK", false, false, useDirectIdFilter = false)) }
            } else null
            val hardware = if (loadSettingsDiagnostics) {
                runCatching { probeCameraHardware(context) }.getOrElse { emptyList() }
            } else null
            val legacy = if (loadSettingsDiagnostics) {
                runCatching { probeLegacyCameraInventory() }.getOrElse { emptyList() }
            } else null
            val camera2 = if (camera2DiscoveryEnabled && loadSettingsDiagnostics) {
                runCatching { Camera2LensDiscoverer.discover(context) }
                    .getOrElse { Camera2DiscoveryReport(emptyList(), emptyList(), emptyList(), emptyList()) }
            } else null
            Triple(Triple(lenses, hardware, legacy), camera2, Unit)
        }
        result.first.first?.let { allLensOptions = it }
        result.first.second?.let { allCameraHardware = it }
        result.first.third?.let { legacyCameraInventory = it }
        result.second?.let { camera2DiscoveryReport = it }
    }
    val lensPreferences = remember {
        context.getSharedPreferences("izzy_camera_preferences", Context.MODE_PRIVATE)
    }
    var accentColorIndex by remember { mutableIntStateOf(lensPreferences.getInt("ui_accent_color", 0).coerceIn(0, AccentPalette.lastIndex)) }
    NeonLime = AccentPalette[accentColorIndex]
    LaunchedEffect(accentColorIndex) {
        NeonLime = AccentPalette[accentColorIndex]
        lensPreferences.edit().putInt("ui_accent_color", accentColorIndex).apply()
    }
    var disabledLensKeys by remember {
        mutableStateOf(lensPreferences.getStringSet("disabled_lenses", emptySet())?.toSet() ?: emptySet())
    }
    var disabledCamera2Ids by remember {
        mutableStateOf(lensPreferences.getStringSet("disabled_camera2_ids", setOf("5"))?.toSet() ?: setOf("5"))
    }
    // Newly discovered lenses must stay out of the normal selector until the user
    // explicitly enables them. Keep this separate from diagnostic visibility.
    var enabledCamera2Ids by remember {
        mutableStateOf(lensPreferences.getStringSet("enabled_camera2_lens_ids", emptySet())?.toSet() ?: emptySet())
    }
    val discoveredCamera2Entries = camera2DiscoveryReport.entries.filter { camera2DiscoveryEnabled &&
        it.metadataAvailable && it.parentLogicalId == null && it.facing == CameraCharacteristics.LENS_FACING_BACK &&
            it.cameraId !in disabledCamera2Ids && allLensOptions.none { lens -> lens.cameraId == it.cameraId }
    }.distinctBy { it.cameraId }.sortedBy { it.cameraId.toIntOrNull() ?: Int.MAX_VALUE }
    val camera2LensControlEntries = camera2DiscoveryReport.entries.filter {
        camera2DiscoveryEnabled && it.metadataAvailable && it.parentLogicalId == null &&
            it.facing == CameraCharacteristics.LENS_FACING_BACK && !isAdvancedCamera2Entry(it) &&
            allLensOptions.none { lens -> lens.cameraId == it.cameraId }
    }.distinctBy { it.cameraId }.sortedBy { it.cameraId.toIntOrNull() ?: Int.MAX_VALUE }
    // Diagnostic visibility and user opt-in are independent. Only the explicit
    // lens opt-in controls whether an eligible additional lens enters the lens rail.
    val selectableCamera2Entries = camera2LensControlEntries.filter { it.cameraId in enabledCamera2Ids }
    val advancedCamera2Entries = camera2DiscoveryReport.entries.filter {
        camera2DiscoveryEnabled && it.metadataAvailable && it.parentLogicalId == null &&
            it.facing == CameraCharacteristics.LENS_FACING_BACK && isAdvancedCamera2Entry(it)
    }.distinctBy { it.cameraId }.sortedBy { it.cameraId.toIntOrNull() ?: Int.MAX_VALUE }
    var cameraSensorNames by remember {
        mutableStateOf(runCatching {
            val json = JSONObject(lensPreferences.getString("camera_sensor_names", "{}") ?: "{}")
            buildMap { json.keys().forEach { key -> put(key, json.optString(key)) } }
        }.getOrDefault(emptyMap()))
    }
    var cameraLensNames by remember {
        mutableStateOf(runCatching {
            val json = JSONObject(lensPreferences.getString("camera_lens_names", "{}") ?: "{}")
            buildMap { json.keys().forEach { key -> put(key, json.optString(key)) } }
        }.getOrDefault(emptyMap()))
    }
    val cameraXLensOptions = allLensOptions.filter { lensPreferenceKey(it) !in disabledLensKeys && !it.isMacro }
        .map { lens ->
            cameraLensNames[lensPreferenceKey(lens)]?.takeIf { it.isNotBlank() }
                ?.let { customName -> lens.copy(mmLabel = customName) } ?: lens
        }
    val camera2EnabledLensOptions = selectableCamera2Entries.map { entry ->
        DetectedLens(
            cameraId = entry.cameraId,
            mmLabel = cameraLensNames["camera2:${entry.cameraId}"]?.takeIf { it.isNotBlank() }
                ?: camera2LensDisplayLabel(entry),
            subLabel = "CAMERA2 • ID ${entry.cameraId}",
            isFront = false,
            isMacro = false,
            useDirectIdFilter = true,
            opticalFocalLengthMm = entry.focalLengthsMm.firstOrNull() ?: 0f
        )
    }
    val lensOptions = (cameraXLensOptions + camera2EnabledLensOptions)
        .distinctBy { lensPreferenceKey(it) }
        .ifEmpty { listOf(DetectedLens("", "AUTO", "BACK", false, false, useDirectIdFilter = false)) }
    // Every enabled, eligible lens has its own discrete slider position.
    val normalLensOptions = lensOptions
    var lensIdx by remember { mutableIntStateOf(0) }
    var pendingCamera2LensSelection by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pendingCamera2LensSelection, lensOptions) {
        val cameraId = pendingCamera2LensSelection ?: return@LaunchedEffect
        val index = lensOptions.indexOfFirst { it.useDirectIdFilter && it.cameraId == cameraId }
        if (index >= 0) {
            lensIdx = index
            pendingCamera2LensSelection = null
        }
    }

    var activeFilter by remember {
        mutableStateOf(runCatching { FilmFilter.valueOf(lensPreferences.getString("active_film_filter", FilmFilter.NATURAL.name) ?: FilmFilter.NATURAL.name) }.getOrDefault(FilmFilter.NATURAL))
    }
    LaunchedEffect(activeFilter) {
        lensPreferences.edit().putString("active_film_filter", activeFilter.name).apply()
    }
    var filmAdjustmentsByFilter by remember {
        mutableStateOf(runCatching {
            val stored = JSONObject(lensPreferences.getString("film_look_adjustments", "{}") ?: "{}")
            buildMap {
                listOf(FilmFilter.CINE, FilmFilter.MONOCHROME, FilmFilter.LEICA_BW, FilmFilter.NIHON).forEach { filter ->
                    put(filter, FilmLookAdjustments.fromJson(stored.optJSONObject(filter.name)))
                }
            }
        }.getOrElse {
            listOf(FilmFilter.CINE, FilmFilter.MONOCHROME, FilmFilter.LEICA_BW, FilmFilter.NIHON).associateWith { FilmLookAdjustments() }
        })
    }
    val activeFilmAdjustments = filmAdjustmentsByFilter[activeFilter] ?: FilmLookAdjustments()
    var saveOriginalToo by remember { mutableStateOf(lensPreferences.getBoolean("save_original_too", false)) }
    fun updateFilmAdjustments(filter: FilmFilter, value: FilmLookAdjustments) {
        val updated = filmAdjustmentsByFilter + (filter to value)
        filmAdjustmentsByFilter = updated
        val json = JSONObject()
        updated.forEach { (key, adjustment) -> json.put(key.name, adjustment.toJson()) }
        lensPreferences.edit().putString("film_look_adjustments", json.toString()).apply()
    }

    var activeDialTarget by remember { mutableStateOf(DialTarget.EV) }
    var speedNorm by remember { mutableStateOf<Float?>(null) }
    var evNorm by remember { mutableFloatStateOf(0.5f) }
    var isoNorm by remember { mutableStateOf<Float?>(null) }
    var focusNorm by remember { mutableStateOf<Float?>(null) }

    var isSettingsExpanded by remember { mutableStateOf(false) }
    var showVueEditor by remember { mutableStateOf(false) }
    var showGallery by remember { mutableStateOf(false) }
    var showMoments by rememberSaveable { mutableStateOf(false) }
    var selectedCamera2LensId by remember { mutableStateOf<String?>(null) }
    var useCamera2DiscoveredLens by remember { mutableStateOf(false) }
    var discoveredLensTestStatus by remember { mutableStateOf("TEST") }
    var cameraXDiscoveryFailure by remember { mutableStateOf(false) }
    var cameraXConfirmedLensIds by remember {
        mutableStateOf(lensPreferences.getStringSet("camera_x_confirmed_lens_ids", emptySet())?.toSet() ?: emptySet())
    }
    var camera2PreferredLensKeys by remember {
        mutableStateOf(lensPreferences.getStringSet("camera2_preferred_lens_keys", emptySet())?.toSet() ?: emptySet())
    }
    val usingCamera2DiscoveredLens = selectedCamera2LensId != null && useCamera2DiscoveredLens
    var cameraRestartToken by remember { mutableIntStateOf(0) }
    LaunchedEffect(showSettingsPage) {
        if (showSettingsPage) {
            // Settings is an explicit user request to manage lens visibility.
            // Load the standard lens list here, never during app startup.
            lensInventoryRequested = true
            cameraXInventory = runCatching {
                val provider = ProcessCameraProvider.getInstance(context).get()
                provider.availableCameraInfos.map { info ->
                    runCatching { Camera2CameraInfo.from(info).cameraId }.getOrElse { info.toString() }
                }.distinct().sorted().also {
                    cameraXPhysicalInventory = probeCameraXPhysicalInventory(provider)
                }
            }.getOrElse { emptyList() }
        }
    }
    var isPhotoMode by remember { mutableStateOf(false) }
    var recordingMode by remember { mutableStateOf(lensPreferences.getString("recording_mode", "VLOG") ?: "VLOG") }
    LaunchedEffect(recordingMode) { lensPreferences.edit().putString("recording_mode", recordingMode).apply() }
    var stabilizationMode by remember { mutableStateOf("OFF") }
    var orientationLock by remember { mutableStateOf(lensPreferences.getString("orientation_lock", "AUTO") ?: "AUTO") }
    LaunchedEffect(orientationLock) { lensPreferences.edit().putString("orientation_lock", orientationLock).apply() }
    var physicalOrientationDegrees by remember { mutableIntStateOf(0) }
    var cameraTargetRotation by remember { mutableIntStateOf(Surface.ROTATION_0) }
    val landscapePreviewRotation = when {
        physicalOrientationDegrees in 45..134 -> 90f
        physicalOrientationDegrees in 225..314 -> -90f
        else -> 90f
    }
    val isLandscapeShooting = when (orientationLock) {
        "LANDSCAPE" -> true
        "PORTRAIT" -> false
        else -> physicalOrientationDegrees in 45..134 || physicalOrientationDegrees in 225..314
    }
    DisposableEffect(context) {
        val activity = context as? ComponentActivity
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                physicalOrientationDegrees = orientation
                cameraTargetRotation = when {
                    orientation in 45..134 -> Surface.ROTATION_270
                    orientation in 225..314 -> Surface.ROTATION_90
                    orientation in 135..224 -> Surface.ROTATION_180
                    else -> Surface.ROTATION_0
                }
            }
        }
        if (listener.canDetectOrientation()) listener.enable()
        onDispose { listener.disable() }
    }

    val fpsOptions = listOf(5, 8, 12, 18, 24, 30, 48, 60, 120)
    val clipDurations = listOf(1, 2, 3, 5, 8, 10, 15, 30, 0)
    if (!lensPreferences.getBoolean("720p_default_migrated", false)) {
        lensPreferences.edit().putBoolean("default_1080p", false).putBoolean("720p_default_migrated", true).apply()
    }
    var is1080p by remember { mutableStateOf(lensPreferences.getBoolean("default_1080p", false)) }
    var fpsIdx by remember { mutableIntStateOf(fpsOptions.indexOf(lensPreferences.getInt("default_fps", 24)).takeIf { it >= 0 } ?: 4) }
    var clipDurIdx by remember { mutableIntStateOf(clipDurations.indexOf(lensPreferences.getInt("default_clip_seconds", 3)).takeIf { it >= 0 } ?: 2) }
    var timelapseMode by remember { mutableStateOf(lensPreferences.getString("timelapse_mode", "OFF") ?: "OFF") }
    var customTimelapseIntervalSec by remember { mutableFloatStateOf(lensPreferences.getFloat("timelapse_custom_interval_sec", 5f).coerceIn(0.1f, 3600f)) }
    var momentsExportResolution by remember { mutableStateOf(lensPreferences.getString("moments_export_resolution", "720P") ?: "720P") }
    LaunchedEffect(momentsExportResolution) { lensPreferences.edit().putString("moments_export_resolution", momentsExportResolution).apply() }
    LaunchedEffect(timelapseMode) { lensPreferences.edit().putString("timelapse_mode", timelapseMode).apply() }
    LaunchedEffect(customTimelapseIntervalSec) { lensPreferences.edit().putFloat("timelapse_custom_interval_sec", customTimelapseIntervalSec.coerceIn(0.1f, 3600f)).apply() }
    val timelapseIntervalSec = when (timelapseMode) {
        "1S" -> 1f
        "2S" -> 2f
        "CUSTOM" -> customTimelapseIntervalSec
        else -> 0f
    }
    LaunchedEffect(is1080p) { lensPreferences.edit().putBoolean("default_1080p", is1080p).apply() }
    LaunchedEffect(fpsIdx) { lensPreferences.edit().putInt("default_fps", fpsOptions[fpsIdx.coerceIn(fpsOptions.indices)]).apply() }
    LaunchedEffect(clipDurIdx) { lensPreferences.edit().putInt("default_clip_seconds", clipDurations[clipDurIdx.coerceIn(clipDurations.indices)]).apply() }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var previewUseCase by remember { mutableStateOf<Preview?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    LaunchedEffect(cameraTargetRotation, orientationLock) {
        val rotation = when (orientationLock) {
            "LANDSCAPE" -> Surface.ROTATION_90
            "PORTRAIT" -> Surface.ROTATION_0
            else -> cameraTargetRotation
        }
        // The activity remains portrait-locked. Rotate the PreviewView itself
        // to match the rotated controls; keep its CameraX target in display
        // coordinates to avoid applying the landscape rotation twice.
        previewUseCase?.targetRotation = Surface.ROTATION_0
        imageCapture?.targetRotation = rotation
        videoCapture?.targetRotation = rotation
    }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var normalRecordingElapsedSeconds by remember { mutableLongStateOf(0L) }
    var isStartingVideo by remember { mutableStateOf(false) }
    var resumeAfterLensSwitch by remember { mutableStateOf(false) }
    var clipProgress by remember { mutableFloatStateOf(0f) }

    val recordedClips = remember { mutableStateListOf<RecordedClip>() }
    var isExporting by remember { mutableStateOf(false) }
    var isCapturingPhoto by remember { mutableStateOf(false) }
    val shutterHoleScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isCapturingPhoto) 1.38f else 1f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 100),
        label = "shutterHole"
    )
    var isTimelapseRecording by remember { mutableStateOf(false) }
    var timelapseElapsedMs by remember { mutableLongStateOf(0L) }
    var timelapseFrameCount by remember { mutableIntStateOf(0) }
    val timelapseFrames = remember { mutableStateListOf<File>() }
    var flashEnabled by remember { mutableStateOf(false) }

    val currentLens = lensOptions[lensIdx.coerceIn(0, lensOptions.lastIndex)]
    LaunchedEffect(currentLens) {
        val preferredForLens = camera2FallbackPreferenceKey(currentLens) in camera2PreferredLensKeys
        if (preferredForLens && currentLens.useDirectIdFilter && currentLens.physicalCameraId == null && currentLens.zoomRatio <= 1.01f && currentLens.cameraId.isNotBlank()) {
            selectedCamera2LensId = currentLens.cameraId
            useCamera2DiscoveredLens = true
            cameraXDiscoveryFailure = false
        } else {
            selectedCamera2LensId = null
            useCamera2DiscoveredLens = false
            cameraXDiscoveryFailure = false
        }
    }
    val activeStabilizationCharacteristics = remember(currentLens, selectedCamera2LensId, camera2DiscoveryReport) {
        runCatching {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = selectedCamera2LensId
            if (id != null) manager.getCameraCharacteristics(id)
            else activeLensCharacteristics(context, null, currentLens)
        }.getOrNull()
    }
    val supportedStabilizationModes = remember(activeStabilizationCharacteristics) {
        buildList {
            val chars = activeStabilizationCharacteristics
            if (chars?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
                    ?.contains(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON) == true) add("OIS")
            if (chars?.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
                    ?.contains(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON) == true) add("EIS")
        }
    }
    val availableStabilizationModes = listOf("OFF") + supportedStabilizationModes
    val camera2ManualSensorSupported = remember(activeStabilizationCharacteristics) {
        activeStabilizationCharacteristics?.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            ?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true
    }
    val camera2ExposureRange = remember(activeStabilizationCharacteristics) {
        activeStabilizationCharacteristics?.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
    }
    val camera2SensitivityRange = remember(activeStabilizationCharacteristics) {
        activeStabilizationCharacteristics?.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
    }
    val camera2EvRange = remember(activeStabilizationCharacteristics) {
        activeStabilizationCharacteristics?.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
    }
    val camera2MinFocusDistance = remember(activeStabilizationCharacteristics) {
        activeStabilizationCharacteristics?.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
    }
    val camera2CanSetShutter = camera2ManualSensorSupported && camera2ExposureRange != null && camera2SensitivityRange != null
    val camera2CanSetIso = camera2ManualSensorSupported && camera2ExposureRange != null && camera2SensitivityRange != null
    val camera2CanSetEv = camera2EvRange?.let { it.upper > it.lower } == true
    val camera2CanSetFocus = camera2MinFocusDistance > 0f
    LaunchedEffect(currentLens, selectedCamera2LensId, supportedStabilizationModes) {
        if (stabilizationMode !in availableStabilizationModes) stabilizationMode = "OFF"
    }
    val currentFps = fpsOptions[fpsIdx]
    val currentClipSec = clipDurations[clipDurIdx]
    val coroutineScope = rememberCoroutineScope()
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            // Preserve source aspect ratio; fit rather than stretch or crop.
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val camera2TextureView = remember { TextureView(context) }

    // Color grading is applied only to the displayed preview views. It does
    // not alter CameraX/Camera2 requests, capture output, or recording sessions.
    LaunchedEffect(activeFilter, activeFilmAdjustments, previewView, camera2TextureView) {
        applyFilmLookToPreview(previewView, activeFilter, activeFilmAdjustments)
        applyFilmLookToPreview(camera2TextureView, activeFilter, activeFilmAdjustments)
    }
    DisposableEffect(previewView, camera2TextureView) {
        onDispose {
            clearFilmLookFromPreview(previewView)
            clearFilmLookFromPreview(camera2TextureView)
        }
    }
    // The Camera2 controller owns a HandlerThread. Create it only while a
    // user-selected Camera2 lens is active, never during normal CameraX startup.
    val camera2Controller = remember(usingCamera2DiscoveredLens) {
        if (!usingCamera2DiscoveredLens) null else Camera2LensCaptureController(
            context,
            { message ->
                if (message.contains("failed", true) || message.contains("unavailable", true) || message.contains("error", true)) {
                    ContextCompat.getMainExecutor(context).execute {
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            { success, message ->
                ContextCompat.getMainExecutor(context).execute {
                    isCapturingPhoto = false
                    Toast.makeText(context, message, if (success) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
                }
            },
            { recording ->
                ContextCompat.getMainExecutor(context).execute {
                    isRecording = recording
                    if (!recording) clipProgress = 0f
                }
            },
            { success, message ->
                ContextCompat.getMainExecutor(context).execute {
                    Toast.makeText(context, message, if (success) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
                }
            }
        )
    }
    LaunchedEffect(stabilizationMode, selectedCamera2LensId, useCamera2DiscoveredLens) {
        if (usingCamera2DiscoveredLens) camera2Controller?.setStabilizationMode(stabilizationMode)
    }
    LaunchedEffect(selectedCamera2LensId, useCamera2DiscoveredLens, speedNorm, isoNorm, evNorm, focusNorm, currentFps, isPhotoMode) {
        if (usingCamera2DiscoveredLens) {
            camera2Controller?.setManualControls(
                shutterNorm = speedNorm.takeIf { camera2CanSetShutter },
                isoNorm = isoNorm.takeIf { camera2CanSetIso },
                evNorm = evNorm.takeIf { camera2CanSetEv },
                focusNorm = focusNorm.takeIf { camera2CanSetFocus },
                fps = currentFps,
                photoMode = isPhotoMode
            )
        }
    }
    DisposableEffect(camera2Controller) {
        onDispose { camera2Controller?.release() }
    }
    LaunchedEffect(selectedCamera2LensId, useCamera2DiscoveredLens) {
        val id = selectedCamera2LensId
        if (id == null || !useCamera2DiscoveredLens) {
            camera2Controller?.close()
        } else if (camera2TextureView.isAvailable) {
            camera2Controller?.open(id, camera2TextureView)
        }
    }

    fun startClipRecording(vc: VideoCapture<Recorder>?) {
        if (isRecording || isStartingVideo) return
        if (usingCamera2DiscoveredLens) {
            val deviceOrientation = when (orientationLock) {
                "LANDSCAPE" -> 90
                "PORTRAIT" -> 0
                else -> physicalOrientationDegrees
            }
            clipProgress = 0f
            camera2Controller?.setVideoGrade(activeFilter, activeFilmAdjustments, saveOriginalToo)
            camera2Controller?.startVideo(currentFps, is1080p, deviceOrientation, recordingMode == "VLOG")
            return
        }
        val capture = vc ?: return
        val fileName = "IZZY_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(java.util.Date())}.mp4"
        val videoFolder = if (recordingMode == "NORMAL") "Normal" else if (isLandscapeShooting) "Landscape" else "Portrait"
        val legacyDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
            "Izzy Cam/$videoFolder"
        ).apply { if (!exists()) mkdirs() }
        val relativeVideoPath = "DCIM/Izzy Cam/$videoFolder"
        val pendingRecording = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, relativeVideoPath)
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val mediaStoreOptions = MediaStoreOutputOptions.Builder(
                context.contentResolver,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            ).setContentValues(values).build()
            capture.output.prepareRecording(context, mediaStoreOptions)
        } else {
            val fileOptions = FileOutputOptions.Builder(File(legacyDir, fileName)).build()
            capture.output.prepareRecording(context, fileOptions)
        }

        clipProgress = 0f
        val activeCamera = camera
        val aeLockAvailable = activeCamera?.let {
            Camera2CameraInfo.from(it.cameraInfo).getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE) == true
        } == true
        val manualExposureSelected = speedNorm != null || isoNorm != null
        val beginRecording: () -> Unit = {
            isStartingVideo = false
            isRecording = true
            activeRecording = pendingRecording
                .withAudioEnabled()
                .start(ContextCompat.getMainExecutor(context)) { event ->
                    if (event is VideoRecordEvent.Finalize) {
                        isRecording = false
                        clipProgress = 0f
                        if (aeLockAvailable && !manualExposureSelected && activeCamera != null) {
                            runCatching {
                                Camera2CameraControl.from(activeCamera.cameraControl).setCaptureRequestOptions(
                                    CaptureRequestOptions.Builder()
                                        .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, false)
                                        .build()
                                )
                            }
                        }
                        if (!event.hasError()) {
                            val savedUri = event.outputResults.outputUri
                            if (savedUri != Uri.EMPTY) {
                                processRecordedVideoUri(
                                    context, savedUri, activeFilter, activeFilmAdjustments, saveOriginalToo
                                ) { graded, message ->
                                    if (!graded) Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                    if (savedUri.scheme == "file") {
                                        MediaScannerConnection.scanFile(context, arrayOf(savedUri.path ?: ""), arrayOf("video/mp4"), null)
                                    }
                                    if (resumeAfterLensSwitch) {
                                        resumeAfterLensSwitch = false
                                        startClipRecording(videoCapture)
                                    }
                                }
                            } else if (resumeAfterLensSwitch) {
                                resumeAfterLensSwitch = false
                                startClipRecording(videoCapture)
                            }
                        } else {
                            Toast.makeText(context, "Video recording failed", Toast.LENGTH_LONG).show()
                            if (resumeAfterLensSwitch) {
                                resumeAfterLensSwitch = false
                                startClipRecording(videoCapture)
                            }
                        }
                    }
                }
        }
        if (aeLockAvailable && !manualExposureSelected && activeCamera != null) {
            isStartingVideo = true
            runCatching {
                Camera2CameraControl.from(activeCamera.cameraControl).setCaptureRequestOptions(
                    CaptureRequestOptions.Builder()
                        .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, true)
                        .build()
                ).addListener({ beginRecording() }, ContextCompat.getMainExecutor(context))
            }.onFailure {
                isStartingVideo = false
                beginRecording()
            }
        } else {
            beginRecording()
        }
    }

    fun captureStillPhoto() {
        if (usingCamera2DiscoveredLens) {
            if (isCapturingPhoto || isRecording) return
            isCapturingPhoto = true
            camera2Controller?.setPhotoGrade(activeFilter, activeFilmAdjustments, saveOriginalToo)
            camera2Controller?.capture()
            return
        }
        val capture = imageCapture ?: return
        if (isCapturingPhoto || isRecording) return
        isCapturingPhoto = true
        val name = "IZZY_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(java.util.Date())}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Izzy Cam")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            } else {
                val legacyDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
                    "Izzy Cam"
                ).apply { if (!exists()) mkdirs() }
                put(MediaStore.Images.Media.DATA, File(legacyDir, name).absolutePath)
            }
        }
        // Stage the JPEG privately before publishing it through MediaStore.
        // The CameraX video pipeline is not changed.
        val temporaryPhoto = File(context.cacheDir, "still_" + System.currentTimeMillis() + ".jpg")
        val output = ImageCapture.OutputFileOptions.Builder(temporaryPhoto).build()
        capture.takePicture(output, ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                var saved = false
                try {
                    val header = ByteArray(2)
                    temporaryPhoto.inputStream().use { input ->
                        if (input.read(header) == 2 && header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte()) {
                            val originalBytes = temporaryPhoto.readBytes()
                            // Preserve the camera-produced JPEG byte-for-byte until EXIF/orientation-safe photo grading is implemented.
                            val gradedBytes = originalBytes
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                                    ?: throw IllegalStateException("Could not create photo entry")
                                try {
                                    context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                                        outputStream.write(gradedBytes)
                                    } ?: throw IllegalStateException("Could not write photo")
                                    if (saveOriginalToo) {
                                        val originalValues = ContentValues().apply {
                                            put(MediaStore.Images.Media.DISPLAY_NAME, name.removeSuffix(".jpg") + "_ORIGINAL.jpg")
                                            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                                            put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Izzy Cam")
                                            put(MediaStore.Images.Media.IS_PENDING, 1)
                                        }
                                        val originalUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, originalValues)
                                            ?: throw IllegalStateException("Could not create original photo entry")
                                        context.contentResolver.openOutputStream(originalUri)?.use { it.write(originalBytes) }
                                            ?: throw IllegalStateException("Could not write original photo")
                                        context.contentResolver.update(originalUri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                                    }
                                    val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                                    context.contentResolver.update(uri, ready, null, null)
                                    saved = true
                                } catch (error: Exception) {
                                    context.contentResolver.delete(uri, null, null)
                                    throw error
                                }
                            } else {
                                val directory = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Izzy Cam")
                                    .apply { if (!exists()) mkdirs() }
                                val destination = File(directory, name)
                                destination.writeBytes(gradedBytes)
                                val paths = mutableListOf(destination.absolutePath)
                                if (saveOriginalToo) {
                                    val original = File(directory, name.removeSuffix(".jpg") + "_ORIGINAL.jpg")
                                    original.writeBytes(originalBytes)
                                    paths.add(original.absolutePath)
                                }
                                MediaScannerConnection.scanFile(context, paths.toTypedArray(), Array(paths.size) { "image/jpeg" }, null)
                                saved = true
                            }
                        } else throw IllegalStateException("Camera returned an invalid JPEG")
                    }
                } catch (error: Exception) {
                    Toast.makeText(context, "Photo save failed: " + error.message, Toast.LENGTH_LONG).show()
                } finally {
                    temporaryPhoto.delete()
                    isCapturingPhoto = false
                }
                // Successful photo saves stay visually quiet.
            }
            override fun onError(exception: ImageCaptureException) {
                temporaryPhoto.delete()
                isCapturingPhoto = false
                Toast.makeText(context, "Photo failed: ${exception.message}", Toast.LENGTH_LONG).show()
            }
        })
    }

    fun stopClipRecording() {
        if (usingCamera2DiscoveredLens) {
            camera2Controller?.stopVideo()
            return
        }
        activeRecording?.stop()
        activeRecording = null
    }

    suspend fun captureTimelapseFrame(file: File): Boolean {
        val completed = CompletableDeferred<Boolean>()
        if (usingCamera2DiscoveredLens) {
            camera2Controller?.captureTimelapseFrame(file) { completed.complete(it) }
        } else {
            val capture = imageCapture ?: return false
            capture.takePicture(
                ImageCapture.OutputFileOptions.Builder(file).build(),
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                        completed.complete(file.exists() && file.length() > 0L)
                    }
                    override fun onError(exception: ImageCaptureException) {
                        completed.complete(false)
                    }
                }
            )
        }
        return completed.await()
    }

    fun startTimelapse() {
        if (isRecording || isExporting || timelapseIntervalSec <= 0f) return
        timelapseFrames.clear()
        timelapseFrameCount = 0
        timelapseElapsedMs = 0L
        isRecording = true
        isTimelapseRecording = true
        coroutineScope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            val intervalMs = (timelapseIntervalSec * 1000f).toLong().coerceAtLeast(100L)
            var frameIndex = 0
            val frameDirectory = File(context.cacheDir, "izzy_timelapse_frames").apply {
                if (exists()) listFiles()?.forEach { it.delete() }
                else mkdirs()
            }
            while (isTimelapseRecording) {
                val frame = File(frameDirectory, "frame_${frameIndex.toString().padStart(6, '0')}.jpg")
                val captured = runCatching { captureTimelapseFrame(frame) }.getOrDefault(false)
                if (!captured) {
                    frame.delete()
                    isTimelapseRecording = false
                    Toast.makeText(context, "Timelapse frame capture failed", Toast.LENGTH_LONG).show()
                    break
                }
                timelapseFrames.add(frame)
                frameIndex++
                timelapseFrameCount = frameIndex
                val elapsed = SystemClock.elapsedRealtime() - startedAt
                timelapseElapsedMs = elapsed
                val scheduledNextFrameAt = startedAt + frameIndex * intervalMs
                val nowAfterCapture = SystemClock.elapsedRealtime()
                val nextFrameAt = if (nowAfterCapture > scheduledNextFrameAt) nowAfterCapture + intervalMs else scheduledNextFrameAt
                while (isTimelapseRecording && SystemClock.elapsedRealtime() < nextFrameAt) {
                    timelapseElapsedMs = SystemClock.elapsedRealtime() - startedAt
                    delay(minOf(200L, (nextFrameAt - SystemClock.elapsedRealtime()).coerceAtLeast(1L)))
                }
            }
            timelapseElapsedMs = SystemClock.elapsedRealtime() - startedAt
            isRecording = false
            isTimelapseRecording = false
            if (timelapseFrames.isNotEmpty()) {
                isExporting = true
                val output = File(context.cacheDir, "izzy_timelapse_${System.currentTimeMillis()}.mp4")
                val rendered = CompletableDeferred<Pair<Boolean, String?>>()
                renderTimelapseFrames(context, timelapseFrames.toList(), output, activeFilter, activeFilmAdjustments) { ok, error ->
                    rendered.complete(ok to error)
                }
                val (renderedOk, renderError) = rendered.await()
                val saved = renderedOk && withContext(Dispatchers.IO) { saveTimelapseVideoToGallery(context, output) }
                output.delete()
                timelapseFrames.toList().forEach { it.delete() }
                timelapseFrames.clear()
                frameDirectory.delete()
                isExporting = false
                Toast.makeText(
                    context,
                    when {
                        saved -> "Timelapse saved • ${frameIndex} frames • 24 FPS"
                        !renderedOk -> renderError ?: "Timelapse encoding failed"
                        else -> "Timelapse encoded but couldn't be saved to the gallery"
                    },
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun stopTimelapse() {
        isTimelapseRecording = false
    }

    val latestVolumeUpAction by rememberUpdatedState<() -> Unit> {
        if (isTimelapseRecording) {
            stopTimelapse()
        } else if (timelapseMode != "OFF") {
            startTimelapse()
        } else if (isPhotoMode) {
            if (!isCapturingPhoto && !isExporting) captureStillPhoto()
        } else if (isRecording) {
            resumeAfterLensSwitch = false
            stopClipRecording()
        } else if (!isStartingVideo && !isExporting) {
            startClipRecording(videoCapture)
        }
    }
    val latestVolumeUpAvailable by rememberUpdatedState(
        !showGallery && !showMoments && !showSettingsPage && !showVueEditor && !isExporting
    )
    DisposableEffect(context) {
        val activity = context as? MainActivity
        activity?.volumeUpShutterAction = {
            if (latestVolumeUpAvailable) {
                latestVolumeUpAction()
                true
            } else false
        }
        onDispose {
            activity?.volumeUpShutterAction = null
        }
    }


    LaunchedEffect(isRecording, recordingMode, isTimelapseRecording) {
        if (isRecording && !isTimelapseRecording && recordingMode == "NORMAL") {
            val startedAt = SystemClock.elapsedRealtime()
            normalRecordingElapsedSeconds = 0L
            while (isRecording && !isTimelapseRecording && recordingMode == "NORMAL") {
                normalRecordingElapsedSeconds = (SystemClock.elapsedRealtime() - startedAt) / 1000L
                delay(200L)
            }
        } else {
            normalRecordingElapsedSeconds = 0L
        }
    }

    LaunchedEffect(isRecording, currentClipSec, recordingMode, isTimelapseRecording, timelapseMode) {
        if (isRecording && !isTimelapseRecording && timelapseMode == "OFF" && recordingMode == "VLOG" && currentClipSec > 0) {
            val totalMs = currentClipSec * 1000L
            val stepMs = 40L
            var elapsed = 0L
            while (isRecording && elapsed < totalMs) {
                delay(stepMs)
                elapsed += stepMs
                clipProgress = (elapsed.toFloat() / totalMs).coerceIn(0f, 1f)
            }
            if (isRecording) stopClipRecording()
        }
    }

    LaunchedEffect(lensIdx, lensOptions, allLensOptions, enabledCamera2Ids, is1080p, fpsIdx, isPhotoMode, cameraRestartToken, selectedCamera2LensId, useCamera2DiscoveredLens, stabilizationMode) {
        try {
            val provider = ProcessCameraProvider.getInstance(context).get()
            provider.unbindAll()
            if (usingCamera2DiscoveredLens) {
                camera = null
                previewUseCase = null
                videoCapture = null
                imageCapture = null
                return@LaunchedEffect
            }

        val discoveredId = selectedCamera2LensId?.takeIf { !useCamera2DiscoveredLens }
        val previewRatio = AspectRatio.RATIO_16_9
        val previewBuilder = Preview.Builder()
            .setTargetAspectRatio(previewRatio)
        Camera2Interop.Extender(previewBuilder).apply {
            if (discoveredId == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && currentLens.physicalCameraId != null) {
                setPhysicalCameraId(currentLens.physicalCameraId)
            }
            setCaptureRequestOption(
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                if (stabilizationMode == "OIS") CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                else CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF
            )
            setCaptureRequestOption(
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                if (stabilizationMode == "EIS") CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                else CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
            )
        }
        val preview = previewBuilder.build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
            previewUseCase = it
            it.targetRotation = Surface.ROTATION_0
        }

        val preferredQuality = if (is1080p && !currentLens.isMacro) Quality.FHD else Quality.HD
        val qualitySelector = QualitySelector.fromOrderedList(
            listOf(preferredQuality, Quality.HD, Quality.SD)
        )
        val recorder = Recorder.Builder()
            .setQualitySelector(qualitySelector)
            .build()
        // Give CameraX the requested capture rate as a use-case target.
        // Camera2Interop below still selects the nearest range actually exposed
        // by this lens; low-FPS modes are finalized by frame dropping on export.
        val videoBuilder = VideoCapture.Builder(recorder)
            .setTargetFrameRate(Range(currentFps, currentFps))
        Camera2Interop.Extender(videoBuilder).apply {
            if (discoveredId == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && currentLens.physicalCameraId != null) {
                setPhysicalCameraId(currentLens.physicalCameraId)
            }
            setCaptureRequestOption(
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                if (stabilizationMode == "OIS") CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                else CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF
            )
            setCaptureRequestOption(
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                if (stabilizationMode == "EIS") CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                else CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
            )
        }
        val vc = videoBuilder.build().also { it.targetRotation = cameraTargetRotation }
        videoCapture = vc
        val stillBuilder = ImageCapture.Builder()
            // Keep still capture aligned with the 9:16 portrait viewfinder.
            .setTargetAspectRatio(AspectRatio.RATIO_16_9)
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
        // Keep the front camera's still-capture request on CameraX/HAL defaults.
        // Some front-camera HALs return corrupt JPEGs when Camera2Interop options
        // are attached to ImageCapture. Rear physical-lens routing remains unchanged.
        if (!currentLens.isFront) {
            Camera2Interop.Extender(stillBuilder).apply {
                if (discoveredId == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && currentLens.physicalCameraId != null) {
                    setPhysicalCameraId(currentLens.physicalCameraId)
                }
                setCaptureRequestOption(
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                    if (stabilizationMode == "OIS") CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                    else CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF
                )
            }
        }
        val stillCapture = stillBuilder.build().also { it.targetRotation = cameraTargetRotation }
        imageCapture = stillCapture

        val selector = if (discoveredId != null) {
            CameraSelector.Builder()
                .addCameraFilter(CameraFilter { cameraInfos: List<CameraInfo> ->
                    cameraInfos.filter { info ->
                        runCatching { Camera2CameraInfo.from(info).cameraId == discoveredId }.getOrDefault(false)
                    }
                })
                .build()
        } else if (currentLens.useDirectIdFilter && currentLens.cameraId.isNotBlank()) {
            CameraSelector.Builder()
                .addCameraFilter(CameraFilter { cameraInfos: List<CameraInfo> ->
                    cameraInfos.filter { info ->
                        Camera2CameraInfo.from(info).cameraId == currentLens.cameraId
                    }
                })
                .build()
        } else if (currentLens.isFront) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }

        val cam = provider.bindToLifecycle(lifecycleOwner, selector, preview, vc, stillCapture)
        if (discoveredId != null) {
            cameraXDiscoveryFailure = false
            discoveredLensTestStatus = "TEST"
        }
        camera = cam
        val minZoom = cam.cameraInfo.zoomState.value?.minZoomRatio ?: 1f
        val maxZoom = cam.cameraInfo.zoomState.value?.maxZoomRatio ?: 4f
        val requestedZoom = if (currentLens.physicalCameraId != null) 1f else currentLens.zoomRatio
        cam.cameraControl.setZoomRatio(requestedZoom.coerceIn(minZoom, maxZoom))
        if (resumeAfterLensSwitch) startClipRecording(vc)
        } catch (e: Exception) {
            camera = null
            videoCapture = null
            imageCapture = null
            if (!useCamera2DiscoveredLens && currentLens.useDirectIdFilter && currentLens.physicalCameraId == null && currentLens.zoomRatio <= 1.01f && currentLens.cameraId.isNotBlank()) {
                selectedCamera2LensId = currentLens.cameraId
                cameraXDiscoveryFailure = true
                discoveredLensTestStatus = "CAMERAX FAILED"
            }
            if (resumeAfterLensSwitch) resumeAfterLensSwitch = false
            Toast.makeText(
                context,
                "Camera startup failed: ${e.cause?.message ?: e.message ?: "unsupported camera"}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    LaunchedEffect(camera, flashEnabled, isPhotoMode) {
        val cam = camera ?: return@LaunchedEffect
        if (!cam.cameraInfo.hasFlashUnit()) {
            if (flashEnabled) flashEnabled = false
            return@LaunchedEffect
        }
        if (isPhotoMode) {
            cam.cameraControl.enableTorch(false)
            imageCapture?.flashMode = if (flashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        } else {
            imageCapture?.flashMode = ImageCapture.FLASH_MODE_OFF
            cam.cameraControl.enableTorch(flashEnabled)
        }
    }

    LaunchedEffect(camera, speedNorm, isoNorm, evNorm, focusNorm, fpsIdx, isPhotoMode) {
        val cam = camera ?: return@LaunchedEffect
        val info = Camera2CameraInfo.from(cam.cameraInfo)
        val control = Camera2CameraControl.from(cam.cameraControl)
        val lensCharacteristics = activeLensCharacteristics(context, cam, currentLens)

        val isoRange = lensCharacteristics?.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            ?: info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            ?: Range(100, 3200)
        val expRange = lensCharacteristics?.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            ?: info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            ?: Range(1_000_000L, 100_000_000L)
        val maxFrameDuration = lensCharacteristics?.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION)
            ?: info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION)
            ?: 30_000_000_000L
        val capabilities = lensCharacteristics?.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            ?: info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
        val manualSensor = capabilities?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) ?: false
        val minFocus = lensCharacteristics?.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
            ?: info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
            ?: 0f
        val availableFpsRanges = lensCharacteristics?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            ?: info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)

        val builder = CaptureRequestOptions.Builder()

        // Request the selected FPS instead of clamping every choice to 24 FPS.
        // Camera2 only accepts ranges advertised by this specific camera. For
        // rates outside those ranges, use the closest native range; sub-24 FPS
        // is additionally applied during final export via FrameDropEffect.
        val desiredFps = currentFps
        val bestRange = availableFpsRanges?.minByOrNull { range ->
            val distance = when {
                desiredFps in range.lower..range.upper -> 0
                desiredFps < range.lower -> range.lower - desiredFps
                else -> desiredFps - range.upper
            }
            distance * 1000 + (range.upper - range.lower)
        } ?: Range(24, 30)
        builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, bestRange)

        val hasManualExposure = (speedNorm != null || isoNorm != null) && manualSensor
        if (hasManualExposure) {
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            val isoVal = isoNorm?.let {
                (isoRange.lower + it * (isoRange.upper - isoRange.lower)).roundToInt()
            } ?: 400
            val minNs = expRange.lower.coerceAtLeast(1L)
            val frameIntervalNs = 1_000_000_000L / currentFps.coerceAtLeast(1)
            val photoMaxNs = minOf(expRange.upper, maxFrameDuration, 30_000_000_000L)
            // At 5 fps this allows up to 200 ms (1/5s), if this physical
            // sensor supports manual exposure and can sustain that frame interval.
            val videoMaxNs = minOf(
                expRange.upper,
                maxFrameDuration,
                if (manualSensor) frameIntervalNs else 66_666_666L
            )
            val maxNs = if (isPhotoMode) photoMaxNs else videoMaxNs
            val expVal = speedNorm?.let { norm ->
                val minLog = kotlin.math.ln(minNs.toDouble())
                val maxLog = kotlin.math.ln(maxNs.coerceAtLeast(minNs).toDouble())
                kotlin.math.exp(minLog + norm * (maxLog - minLog)).toLong()
            } ?: 16_666_666L
            val appliedExposureNs = expVal.coerceAtMost(maxNs)
            val requestedFrameDurationNs = (if (isPhotoMode) {
                maxOf(appliedExposureNs + 1_000_000L, frameIntervalNs)
            } else {
                maxOf(appliedExposureNs, frameIntervalNs)
            }).coerceAtMost(maxFrameDuration)
            builder.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, isoVal)
            builder.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, appliedExposureNs)
            builder.setCaptureRequestOption(CaptureRequest.SENSOR_FRAME_DURATION, requestedFrameDurationNs)
        } else {
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            val evRange = cam.cameraInfo.exposureState.exposureCompensationRange
            if (evRange.upper > evRange.lower) {
                val evIdx = (evRange.lower + evNorm * (evRange.upper - evRange.lower)).roundToInt()
                cam.cameraControl.setExposureCompensationIndex(evIdx)
            }
        }

        if (focusNorm != null && minFocus > 0f) {
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            builder.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, focusNorm!! * minFocus)
        } else {
            builder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AF_MODE,
                if (isPhotoMode) CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                else CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
            )
        }

        control.setCaptureRequestOptions(builder.build())
    }

    val activeDialValue = when (activeDialTarget) {
        DialTarget.SHUTTER -> speedNorm ?: 0.35f
        DialTarget.EV -> evNorm
        DialTarget.ISO -> isoNorm ?: 0.25f
        DialTarget.FOCUS -> focusNorm ?: 0.5f
        DialTarget.CLIP -> clipDurIdx.toFloat() / (clipDurations.size - 1).coerceAtLeast(1)
        DialTarget.LENS -> if (normalLensOptions.size <= 1) 0f else normalLensOptions.indexOf(currentLens).coerceAtLeast(0).toFloat() / normalLensOptions.lastIndex
    }

    val speedButtonValue = speedNorm?.let { norm ->
        val activeRange = if (usingCamera2DiscoveredLens) {
            camera2ExposureRange?.let { range ->
                val frameLimit = if (isPhotoMode) 30_000_000_000L else 1_000_000_000L / currentFps.coerceAtLeast(1)
                val maxFrame = activeStabilizationCharacteristics?.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION) ?: frameLimit
                Range(range.lower.coerceAtLeast(1L), minOf(range.upper, maxFrame, frameLimit).coerceAtLeast(range.lower))
            }
        } else supportedShutterRange(context, camera, currentLens, isPhotoMode, currentFps)
        val minNs = activeRange?.lower?.coerceAtLeast(1L) ?: 1_000_000L
        val maxNs = activeRange?.upper ?: 66_666_666L
        val exposureNs = kotlin.math.exp(kotlin.math.ln(minNs.toDouble()) + norm * (kotlin.math.ln(maxNs.coerceAtLeast(minNs).toDouble()) - kotlin.math.ln(minNs.toDouble()))).toLong()
        formatShutterTime(exposureNs)
    } ?: "AUTO"
    val evButtonValue = formatEvFraction(evNorm)
    val isoButtonValue = isoNorm?.let {
        val range = if (usingCamera2DiscoveredLens) camera2SensitivityRange else null
        val value = if (range != null) (range.lower + it * (range.upper - range.lower)).roundToInt()
            else (100 + it * 3100).roundToInt()
        value.toString()
    } ?: "AUTO"
    val focusButtonValue = focusNorm?.let { "${(it * 100).roundToInt()}%" } ?: "AF"
    val clipButtonValue = if (currentClipSec == 0) "FREE" else "${currentClipSec}S"
    val timelapseButtonValue = when (timelapseMode) {
        "OFF" -> "OFF"
        "1S" -> "1S"
        "2S" -> "2S"
        else -> "${String.format(Locale.US, "%.1f", customTimelapseIntervalSec)}S"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .systemBarsPadding()
            .pointerInput(showGallery, showMoments, isRecording) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val beganAtRightEdge = down.position.x >= size.width - 36.dp.toPx()
                    val beganAtLeftEdge = down.position.x <= 36.dp.toPx()
                    var totalX = 0f
                    var totalY = 0f
                    var navigated = false
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        totalX += change.position.x - change.previousPosition.x
                        totalY += change.position.y - change.previousPosition.y
                        val horizontal = kotlin.math.abs(totalX) > kotlin.math.abs(totalY) * 1.25f
                        if (!navigated && !showGallery && !showMoments && !isRecording && horizontal) {
                            if (beganAtRightEdge && totalX < -64.dp.toPx()) {
                                navigated = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                showGallery = true
                            } else if (beganAtLeftEdge && totalX > 64.dp.toPx()) {
                                navigated = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                showMoments = true
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. CLEAN FULL-TOP VIEWFINDER PREVIEW (SWIPE LEFT FOR GALLERY/EDITOR)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .pointerInput(isRecording) {
                        var dy = 0f
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (dy < -50f && !isRecording) {
                                    if (isSettingsExpanded) showSettingsPage = true else isSettingsExpanded = true
                                } else if (dy > 50f) {
                                    isSettingsExpanded = false
                                }
                                dy = 0f
                            }
                        ) { _, dragAmount -> dy += dragAmount }
                    }
            ) {
                // Keep the camera preview in its natural device orientation.
                // Capture use-case target rotations still control saved media orientation.
                if (!usingCamera2DiscoveredLens) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AndroidView(
                        factory = {
                            camera2TextureView.apply {
                                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                    override fun onSurfaceTextureAvailable(surface: android.graphics.SurfaceTexture, width: Int, height: Int) {
                                        if (useCamera2DiscoveredLens) selectedCamera2LensId?.let { camera2Controller?.open(it, this@apply) }
                                    }
                                    override fun onSurfaceTextureSizeChanged(surface: android.graphics.SurfaceTexture, width: Int, height: Int) = Unit
                                    override fun onSurfaceTextureDestroyed(surface: android.graphics.SurfaceTexture): Boolean = true
                                    override fun onSurfaceTextureUpdated(surface: android.graphics.SurfaceTexture) = Unit
                                }
                                if (useCamera2DiscoveredLens) selectedCamera2LensId?.let { id ->
                                    if (isAvailable) camera2Controller?.open(id, this)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (isRecording && !isTimelapseRecording && recordingMode == "NORMAL") {
                    val landscapeTimerRotation = if (physicalOrientationDegrees in 45..134) 90f else -90f
                    Box(
                        Modifier.align(
                            if (isLandscapeShooting) {
                                if (landscapeTimerRotation > 0f) Alignment.CenterEnd else Alignment.CenterStart
                            } else Alignment.TopCenter
                        )
                            .then(if (isLandscapeShooting) Modifier.padding(horizontal = 14.dp).graphicsLayer(rotationZ = -landscapeTimerRotation) else Modifier.padding(top = 14.dp))
                            .clip(CircleShape)
                            .background(NeonLime)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            "${normalRecordingElapsedSeconds}s",
                            color = Color.Black,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
                if (selectedCamera2LensId != null &&
                    (useCamera2DiscoveredLens || cameraXDiscoveryFailure || selectedCamera2LensId !in cameraXConfirmedLensIds)
                ) {
                    Row(
                        Modifier.align(Alignment.TopCenter).padding(top = 14.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .border(1.dp, NeonLime.copy(alpha = 0.8f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            when {
                                useCamera2DiscoveredLens -> "CAMERAX → CAMERA2 • SAVED"
                                cameraXDiscoveryFailure -> "CAMERAX FAILED"
                                else -> "TEST LENS • PHOTO + VIDEO"
                            },
                            color = NeonLime, fontSize = 9.sp, fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (useCamera2DiscoveredLens) "CAMERAX" else if (cameraXDiscoveryFailure) "TRY CAMERA2" else "CAMERA2",
                            color = TextBright, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                val lensKey = camera2FallbackPreferenceKey(currentLens)
                                if (useCamera2DiscoveredLens) {
                                    camera2PreferredLensKeys = camera2PreferredLensKeys - lensKey
                                    lensPreferences.edit().putStringSet("camera2_preferred_lens_keys", camera2PreferredLensKeys).apply()
                                    useCamera2DiscoveredLens = false
                                    cameraXDiscoveryFailure = false
                                } else {
                                    camera2PreferredLensKeys = camera2PreferredLensKeys + lensKey
                                    lensPreferences.edit().putStringSet("camera2_preferred_lens_keys", camera2PreferredLensKeys).apply()
                                    useCamera2DiscoveredLens = true
                                }
                                cameraRestartToken++
                            }.padding(horizontal = 3.dp, vertical = 2.dp)
                        )
                        if (!cameraXDiscoveryFailure && !useCamera2DiscoveredLens) {
                            Text(
                                "WORKS",
                                color = NeonLime, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable {
                                    val id = selectedCamera2LensId ?: return@clickable
                                    cameraXConfirmedLensIds = cameraXConfirmedLensIds + id
                                    lensPreferences.edit().putStringSet("camera_x_confirmed_lens_ids", cameraXConfirmedLensIds).apply()
                                }.padding(horizontal = 3.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (!isRecording && !isTimelapseRecording) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 12.dp, top = 12.dp)
                            .size(42.dp)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                showMoments = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_moments_brand),
                            contentDescription = "Moments",
                            modifier = Modifier.size(30.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                }

                if (isTimelapseRecording) {
                    val elapsedSeconds = timelapseElapsedMs / 1000L
                    val elapsedLabel = String.format(Locale.US, "%02d:%02d", elapsedSeconds / 60L, elapsedSeconds % 60L)
                    val intervalLabel = String.format(Locale.US, "%.1fS", timelapseIntervalSec)
                    val outputLabel = String.format(Locale.US, "%.1fS", timelapseFrameCount / 24f)
                    Row(
                        Modifier.align(Alignment.TopCenter).padding(top = 14.dp)
                            .clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.68f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text("TIMELAPSE", color = NeonLime, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(elapsedLabel, color = NeonLime, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text("•", color = NeonLime, fontSize = 9.sp)
                        Text(intervalLabel, color = NeonLime, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text("•", color = NeonLime, fontSize = 9.sp)
                        Text("VIDEO $outputLabel", color = NeonLime, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }


            }

            // 2. DIRECT-TRACKING RULER SLIDER
            DirectRulerSlider(
                activeLabel = activeDialTarget.label,
                minLabel = when (activeDialTarget) {
                    DialTarget.SHUTTER -> supportedShutterRange(context, camera, currentLens, isPhotoMode, currentFps)?.lower?.let { formatShutterTime(it) } ?: "AUTO"
                    DialTarget.EV -> "-2.0"
                    DialTarget.ISO -> "100"
                    DialTarget.FOCUS -> "FAR"
                    DialTarget.CLIP -> "1S"
                    DialTarget.LENS -> normalLensOptions.firstOrNull()?.let { if (it.isFront) "FRONT" else it.mmLabel } ?: "AUTO"
                },
                maxLabel = when (activeDialTarget) {
                    DialTarget.SHUTTER -> supportedShutterRange(context, camera, currentLens, isPhotoMode, currentFps)?.upper?.let { formatShutterTime(it) } ?: "AUTO"
                    DialTarget.EV -> "+2.0"
                    DialTarget.ISO -> "3200"
                    DialTarget.FOCUS -> "NEAR"
                    DialTarget.CLIP -> "FREE"
                    DialTarget.LENS -> normalLensOptions.lastOrNull()?.let { if (it.isFront) "FRONT" else it.mmLabel } ?: "AUTO"
                },
                value = activeDialValue,
                detentCount = if (activeDialTarget == DialTarget.LENS) (normalLensOptions.size - 1).coerceAtLeast(1) else 24,
                onValueChange = { next ->
                    when (activeDialTarget) {
                        DialTarget.SHUTTER -> speedNorm = next
                        DialTarget.EV -> {
                            if (speedNorm != null || isoNorm != null) {
                                speedNorm = null
                                isoNorm = null
                            }
                            evNorm = next
                        }
                        DialTarget.ISO -> isoNorm = next
                        DialTarget.FOCUS -> focusNorm = next
                        DialTarget.CLIP -> {
                            clipDurIdx = (next * (clipDurations.size - 1)).roundToInt()
                                .coerceIn(0, clipDurations.lastIndex)
                        }
                        DialTarget.LENS -> {
                            if (normalLensOptions.isNotEmpty()) {
                                val index = (next * normalLensOptions.lastIndex).roundToInt().coerceIn(0, normalLensOptions.lastIndex)
                                lensIdx = lensOptions.indexOf(normalLensOptions[index]).coerceAtLeast(0)
                                selectedCamera2LensId = null
                                useCamera2DiscoveredLens = false
                            }
                        }
                    }
                },
                onDoubleTap = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    when (activeDialTarget) {
                        DialTarget.SHUTTER -> speedNorm = null
                        DialTarget.EV -> evNorm = 0.5f
                        DialTarget.ISO -> isoNorm = null
                        DialTarget.FOCUS -> focusNorm = null
                        DialTarget.CLIP -> clipDurIdx = 2
                        DialTarget.LENS -> { /* Keep the currently selected lens. */ }
                    }
                }
            )

            // 3. CLEAN 3-ROW BUTTON GRID (NO EXTRA BOTTOM ROW)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GridLine),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                // ROW 1: SPEED | EV | ISO | FOCUS
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(76.dp),
                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    VwfndrGridCell(
                        modifier = Modifier.weight(1f),
                        topLabel = "SPEED",
                        onDoubleClick = { speedNorm = null },
                        mainValue = if (!usingCamera2DiscoveredLens || camera2CanSetShutter) speedButtonValue else "N/A",
                        isSelected = (!usingCamera2DiscoveredLens || camera2CanSetShutter) && activeDialTarget == DialTarget.SHUTTER,
                        isDimmed = (usingCamera2DiscoveredLens && !camera2CanSetShutter) || (speedNorm == null && activeDialTarget != DialTarget.SHUTTER),
                        rotateText = isLandscapeShooting,
                        onClick = {
                            if (!usingCamera2DiscoveredLens || camera2CanSetShutter) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeDialTarget = DialTarget.SHUTTER
                                if (speedNorm == null) speedNorm = 0.35f
                            }
                        }
                    )
                    VwfndrGridCell(
                        modifier = Modifier.weight(1f),
                        topLabel = "EV",
                        onDoubleClick = { evNorm = 0.5f; speedNorm = null; isoNorm = null },
                        mainValue = if (!usingCamera2DiscoveredLens || camera2CanSetEv) evButtonValue else "N/A",
                        isSelected = (!usingCamera2DiscoveredLens || camera2CanSetEv) && activeDialTarget == DialTarget.EV,
                        isDimmed = usingCamera2DiscoveredLens && !camera2CanSetEv,
                        rotateText = isLandscapeShooting,
                        onClick = {
                            if (!usingCamera2DiscoveredLens || camera2CanSetEv) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeDialTarget = DialTarget.EV
                            }
                        }
                    )
                    VwfndrGridCell(
                        modifier = Modifier.weight(1f),
                        topLabel = "ISO",
                        onDoubleClick = { isoNorm = null },
                        mainValue = if (!usingCamera2DiscoveredLens || camera2CanSetIso) isoButtonValue else "N/A",
                        isSelected = (!usingCamera2DiscoveredLens || camera2CanSetIso) && activeDialTarget == DialTarget.ISO,
                        isDimmed = (usingCamera2DiscoveredLens && !camera2CanSetIso) || (isoNorm == null && activeDialTarget != DialTarget.ISO),
                        rotateText = isLandscapeShooting,
                        onClick = {
                            if (!usingCamera2DiscoveredLens || camera2CanSetIso) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeDialTarget = DialTarget.ISO
                                if (isoNorm == null) isoNorm = 0.25f
                            }
                        }
                    )
                    VwfndrGridCell(
                        modifier = Modifier.weight(1f),
                        topLabel = "FOCUS",
                        onDoubleClick = { focusNorm = null },
                        mainValue = if (!usingCamera2DiscoveredLens || camera2CanSetFocus) focusButtonValue else "N/A",
                        isSelected = (!usingCamera2DiscoveredLens || camera2CanSetFocus) && activeDialTarget == DialTarget.FOCUS,
                        isDimmed = (usingCamera2DiscoveredLens && !camera2CanSetFocus) || (focusNorm == null && activeDialTarget != DialTarget.FOCUS),
                        rotateText = isLandscapeShooting,
                        onClick = {
                            if (!usingCamera2DiscoveredLens || camera2CanSetFocus) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeDialTarget = DialTarget.FOCUS
                                if (focusNorm == null) focusNorm = 0.5f
                            }
                        }
                    )
                }

                // ROW 2: LENS | FILTER | WIDE SHUTTER BUTTON (covers 2 tiles)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(76.dp),
                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    VwfndrGridCell(
                        modifier = Modifier.weight(1f),
                        topLabel = "LENS",
                        mainValue = if (currentLens.isFront) "FRONT" else currentLens.mmLabel,
                        isSelected = false,
                        isDimmed = false,
                        rotateText = isLandscapeShooting,
                        onClick = {
                            if (!isRecording) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeDialTarget = DialTarget.LENS
                                if (!lensInventoryRequested) {
                                    lensInventoryRequested = true
                                    Toast.makeText(context, "Loading available lenses…", Toast.LENGTH_SHORT).show()
                                } else if (normalLensOptions.isNotEmpty()) {
                                    val current = normalLensOptions.indexOf(currentLens).coerceAtLeast(0)
                                    val next = (current + 1) % normalLensOptions.size
                                    lensIdx = lensOptions.indexOf(normalLensOptions[next]).coerceAtLeast(0)
                                    selectedCamera2LensId = null
                                    useCamera2DiscoveredLens = false
                                }
                            }
                        }
                    )

                    VwfndrGridCell(
                        modifier = Modifier.weight(1f),
                        topLabel = "FILTER",
                        mainValue = activeFilter.label,
                        isSelected = activeFilter != FilmFilter.NATURAL,
                        isDimmed = false,
                        rotateText = isLandscapeShooting,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val next = (activeFilter.ordinal + 1) % FilmFilter.entries.size
                            activeFilter = FilmFilter.entries[next]
                        }
                    )

                    Box(
                        modifier = Modifier
                            .weight(2f)
                            .fillMaxHeight()
                            .background(CellSurface)
                            .pointerInput(isPhotoMode, isRecording, selectedCamera2LensId) {
                                var dragX = 0f
                                var dragY = 0f
                                detectDragGestures(
                                    onDragStart = { dragX = 0f; dragY = 0f },
                                    onDrag = { change, amount ->
                                        dragX += amount.x
                                        dragY += amount.y
                                        change.consume()
                                    },
                                    onDragEnd = {
                                        if (!isRecording && kotlin.math.hypot(dragX, dragY) > 48f) {
                                            isPhotoMode = if (kotlin.math.abs(dragX) > kotlin.math.abs(dragY)) dragX > 0f else dragY < 0f
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        dragX = 0f
                                        dragY = 0f
                                    }
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isRecording -> RecRed
                                        else -> NeonLime
                                    }
                                )
                                .clickable(enabled = !isExporting && !isCapturingPhoto) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (isTimelapseRecording) {
                                        stopTimelapse()
                                    } else if (timelapseMode != "OFF") {
                                        startTimelapse()
                                    } else if (isPhotoMode) {
                                        captureStillPhoto()
                                    } else if (isRecording) {
                                        resumeAfterLensSwitch = false
                                        stopClipRecording()
                                    } else {
                                        startClipRecording(videoCapture)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isRecording && !isTimelapseRecording && recordingMode == "VLOG" && timelapseMode == "OFF" && currentClipSec > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(clipProgress.coerceIn(0.05f, 1f))
                                        .align(Alignment.CenterStart)
                                        .background(Color.Black.copy(alpha = 0.25f))
                                )
                            }
                            if (isRecording) {
                                Box(modifier = Modifier.size(18.dp).background(Color.White, RoundedCornerShape(3.dp)))
                            } else if (isPhotoMode) {
                                Box(modifier = Modifier.size(25.dp).graphicsLayer { scaleX = shutterHoleScale; scaleY = shutterHoleScale }.clip(CircleShape).background(Color.Black))
                            } else {
                                Canvas(modifier = Modifier.size(24.dp)) {
                                    val c = Color.Black
                                    val sw = 1.8.dp.toPx()
                                    drawLine(c, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), sw)
                                    drawLine(c, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), sw)
                                }
                            }
                        }
                    }
                }
            }

            // ROW 3: RESOLUTION | FRAME RATE | CLIP LENGTH | FLASH
            AnimatedVisibility(
                visible = isSettingsExpanded && !isRecording,
                enter = expandVertically(expandFrom = Alignment.Bottom),
                exit = shrinkVertically(shrinkTowards = Alignment.Bottom)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(76.dp)
                        .background(GridLine)
                        .padding(top = 1.dp),
                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    VwfndrGridCell(
                        modifier = Modifier.weight(1f),
                        topLabel = "RESOLUTION",
                        mainValue = if (is1080p) "1080P" else "720P",
                        isSelected = false,
                        isDimmed = false,
                        rotateText = isLandscapeShooting,
                        onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); is1080p = !is1080p }
                    )
                    VwfndrGridCell(
                        modifier = Modifier.weight(1f),
                        topLabel = "FRAME RATE",
                        mainValue = "${currentFps} FPS",
                        isSelected = false,
                        isDimmed = false,
                        rotateText = isLandscapeShooting,
                        onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); fpsIdx = (fpsIdx + 1) % fpsOptions.size }
                    )
                    VwfndrGridCell(
                        modifier = Modifier.weight(1f),
                        topLabel = "CLIP LENGTH",
                        mainValue = clipButtonValue,
                        isSelected = activeDialTarget == DialTarget.CLIP,
                        isDimmed = false,
                        rotateText = isLandscapeShooting,
                        onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); activeDialTarget = DialTarget.CLIP }
                    )
                    val hasFlash = camera?.cameraInfo?.hasFlashUnit() == true
                    VwfndrGridCell(
                        modifier = Modifier.weight(1f),
                        topLabel = "FLASH",
                        mainValue = if (!hasFlash) "N/A" else if (flashEnabled) "ON" else "OFF",
                        isSelected = flashEnabled && hasFlash,
                        isDimmed = !hasFlash,
                        rotateText = isLandscapeShooting,
                        onClick = { if (hasFlash) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); flashEnabled = !flashEnabled } }
                    )
                }
            }

            // ROW 4: orientation and per-lens stabilization controls.
            AnimatedVisibility(visible = isSettingsExpanded && !isRecording, enter = expandVertically(expandFrom = Alignment.Bottom), exit = shrinkVertically(shrinkTowards = Alignment.Bottom)) {
                Row(Modifier.fillMaxWidth().height(76.dp).background(GridLine).padding(top = 1.dp), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    VwfndrGridCell(Modifier.weight(1f), "ORIENTATION", orientationLock, true, false, rotateText = isLandscapeShooting, onClick = {
                        orientationLock = when (orientationLock) { "AUTO" -> "PORTRAIT"; "PORTRAIT" -> "LANDSCAPE"; else -> "AUTO" }
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    })
                    VwfndrGridCell(
                        Modifier.weight(1f),
                        "STABILIZATION",
                        if (supportedStabilizationModes.isEmpty()) "OFF" else stabilizationMode,
                        stabilizationMode != "OFF",
                        supportedStabilizationModes.isEmpty(),
                        rotateText = isLandscapeShooting,
                        onClick = {
                            val currentIndex = availableStabilizationModes.indexOf(stabilizationMode).coerceAtLeast(0)
                            stabilizationMode = availableStabilizationModes[(currentIndex + 1) % availableStabilizationModes.size]
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    )
                    VwfndrGridCell(
                        Modifier.weight(1f),
                        "RECORD MODE",
                        recordingMode,
                        recordingMode == "VLOG",
                        false,
                        rotateText = isLandscapeShooting,
                        onClick = {
                            if (!isRecording) recordingMode = if (recordingMode == "VLOG") "NORMAL" else "VLOG"
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    )
                    VwfndrGridCell(
                        Modifier.weight(1f),
                        "TIMELAPSE",
                        timelapseButtonValue,
                        timelapseMode != "OFF",
                        timelapseMode == "OFF",
                        rotateText = isLandscapeShooting,
                        onClick = {
                            timelapseMode = when (timelapseMode) {
                                "OFF" -> "1S"
                                "1S" -> "2S"
                                "2S" -> "CUSTOM"
                                else -> "OFF"
                            }
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    )
                }
            }
        }

        // Reserve both horizontal navigation edges from Android system gestures:
        // swipe right from the left edge opens Moments; swipe left from the right opens Gallery.
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(36.dp)
                .systemGestureExclusion()
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(36.dp)
                .systemGestureExclusion()
        )

        if (showSettingsPage) {
            CameraSettingsPage(
                is1080p = is1080p,
                onResolution = { is1080p = it },
                exportResolution = momentsExportResolution,
                onMomentsExportResolution = { momentsExportResolution = it },
                currentFps = currentFps,
                fpsOptions = fpsOptions,
                onFps = { fpsIdx = fpsOptions.indexOf(it).coerceAtLeast(0) },
                currentClipSec = currentClipSec,
                clipDurations = clipDurations,
                onClipDuration = { clipDurIdx = clipDurations.indexOf(it).coerceAtLeast(0) },
                customTimelapseIntervalSec = customTimelapseIntervalSec,
                onCustomTimelapseInterval = { customTimelapseIntervalSec = it.coerceIn(0.1f, 3600f) },
                accentColorIndex = accentColorIndex,
                onAccentColor = { accentColorIndex = it; NeonLime = AccentPalette[it] },
                onResetExposure = { speedNorm = null; isoNorm = null; focusNorm = null; evNorm = 0.5f },
                allLenses = allLensOptions,
                hardwareInventory = allCameraHardware,
                legacyInventory = legacyCameraInventory,
                cameraXInventory = cameraXInventory,
                cameraXPhysicalInventory = cameraXPhysicalInventory,
                camera2DiscoveryReport = camera2DiscoveryReport,
                camera2LensControlEntries = camera2LensControlEntries,
                camera2DiscoveryEnabled = camera2DiscoveryEnabled,
                onToggleCamera2Discovery = { enabled ->
                    camera2DiscoveryEnabled = enabled
                    lensPreferences.edit().putBoolean("camera2_lens_discovery_enabled", enabled).apply()
                    if (!enabled) {
                        camera2DiscoveryReport = Camera2DiscoveryReport(emptyList(), emptyList(), emptyList(), emptyList())
                        selectedCamera2LensId = null
                        useCamera2DiscoveredLens = false
                    }
                },
                disabledCamera2Ids = disabledCamera2Ids,
                enabledCamera2Ids = enabledCamera2Ids,
                onToggleCamera2Id = { id ->
                    val next = if (id in disabledCamera2Ids) disabledCamera2Ids - id else disabledCamera2Ids + id
                    disabledCamera2Ids = next
                    lensPreferences.edit().putStringSet("disabled_camera2_ids", next).apply()
                },
                onToggleCamera2Lens = { id ->
                    val next = if (id in enabledCamera2Ids) enabledCamera2Ids - id else enabledCamera2Ids + id
                    enabledCamera2Ids = next
                    lensPreferences.edit().putStringSet("enabled_camera2_lens_ids", next).apply()
                    // Bring the lens ruler into view as soon as an additional lens is enabled.
                    if (id in next) {
                        activeDialTarget = DialTarget.LENS
                        pendingCamera2LensSelection = id
                    }
                    if (selectedCamera2LensId == id && id !in next) {
                        selectedCamera2LensId = null
                        useCamera2DiscoveredLens = false
                    }
                },
                onRescanCamera2 = {
                    coroutineScope.launch {
                        camera2DiscoveryReport = withContext(Dispatchers.IO) {
                            runCatching { Camera2LensDiscoverer.discover(context) }.getOrElse {
                                Camera2DiscoveryReport(emptyList(), emptyList(), emptyList(), emptyList())
                            }
                        }
                    }
                },
                sensorNames = cameraSensorNames,
                onSensorNameChange = { key, value ->
                    val updated = cameraSensorNames.toMutableMap()
                    if (value.isBlank()) updated.remove(key) else updated[key] = value
                    cameraSensorNames = updated
                    val json = JSONObject()
                    updated.forEach { (nameKey, nameValue) -> json.put(nameKey, nameValue) }
                    lensPreferences.edit().putString("camera_sensor_names", json.toString()).apply()
                },
                lensNames = cameraLensNames,
                onLensNameChange = { key, value ->
                    val updated = cameraLensNames.toMutableMap()
                    if (value.isBlank()) updated.remove(key) else updated[key] = value
                    cameraLensNames = updated
                    val json = JSONObject()
                    updated.forEach { (nameKey, nameValue) -> json.put(nameKey, nameValue) }
                    lensPreferences.edit().putString("camera_lens_names", json.toString()).apply()
                },
                disabledLensKeys = disabledLensKeys,
                onToggleLens = { lens ->
                    val key = lensPreferenceKey(lens)
                    val next = if (key in disabledLensKeys) disabledLensKeys - key else disabledLensKeys + key
                    // Always leave at least one camera available to the viewfinder.
                    if (allLensOptions.count { lensPreferenceKey(it) !in next } >= 1) {
                        disabledLensKeys = next
                        lensPreferences.edit().putStringSet("disabled_lenses", next).apply()
                        lensIdx = 0
                    }
                },
                onOpenEditor = { },
                selectedFilter = activeFilter,
                onSelectedFilter = { activeFilter = it },
                filmAdjustments = activeFilmAdjustments,
                onFilmAdjustments = { updateFilmAdjustments(activeFilter, it) },
                saveOriginalToo = saveOriginalToo,
                onSaveOriginalToo = {
                    saveOriginalToo = it
                    lensPreferences.edit().putBoolean("save_original_too", it).apply()
                },
                onClose = { showSettingsPage = false; isSettingsExpanded = true }
            )
        }

        if (showGallery) {
            IzzyGalleryScreen(context = context, onClose = { showGallery = false })
        }
        if (showMoments) {
            IzzyMomentsScreen(
                context = context,
                exportResolution = momentsExportResolution,
                onClose = { showMoments = false }
            )
        }
    }
}


data class GalleryMedia(val uri: Uri, val mimeType: String, val displayName: String, val dateAdded: Long, val durationMs: Long = 0L, val isLandscape: Boolean? = null)

private fun queryTodaysIzzyVideos(context: Context, daysAgo: Int = 0): List<GalleryMedia> {
    return try {
    val day = java.util.Calendar.getInstance().apply {
        add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }
    val startSeconds = day.timeInMillis / 1000L
    day.add(java.util.Calendar.DAY_OF_YEAR, 1)
    val endSeconds = day.timeInMillis / 1000L
    val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    val projection = arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME,
        MediaStore.Video.Media.MIME_TYPE, MediaStore.Video.Media.DATE_ADDED, MediaStore.Video.Media.DURATION)
    val result = mutableListOf<GalleryMedia>()
    listOf("DCIM/Izzy Cam/VLOG/", "DCIM/Izzy Cam/Portrait/", "DCIM/Izzy Cam/Landscape/").forEach { folder ->
        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            "${MediaStore.Video.Media.RELATIVE_PATH} = ? AND ${MediaStore.Video.Media.DATE_ADDED} >= ? AND ${MediaStore.Video.Media.DATE_ADDED} < ?"
        else "${MediaStore.Video.Media.DATA} LIKE ? AND ${MediaStore.Video.Media.DATE_ADDED} >= ? AND ${MediaStore.Video.Media.DATE_ADDED} < ?"
        val path = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) folder else
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), folder.removePrefix("DCIM/").trimEnd('/') + "/%").absolutePath
        val args = arrayOf(path, startSeconds.toString(), endSeconds.toString())
        context.contentResolver.query(collection, projection, selection, args, "${MediaStore.Video.Media.DATE_ADDED} ASC")?.use { c ->
            val id = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val name = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val mime = c.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
            val date = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            val duration = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            while (c.moveToNext()) {
                val uri = Uri.withAppendedPath(collection, c.getLong(id).toString())
                // Dedicated Portrait/Landscape folders are authoritative. Only legacy
                // VLOG files need orientation inferred from their encoded video track.
                val isLandscape = when (folder) {
                    "DCIM/Izzy Cam/Portrait/" -> false
                    "DCIM/Izzy Cam/Landscape/" -> true
                    else -> {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(context, uri)
                            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                            if (rotation == 90 || rotation == 270) h > w else w > h
                        } catch (_: Exception) { false } finally { runCatching { retriever.release() } }
                    }
                }
                result.add(GalleryMedia(uri, c.getString(mime) ?: "video/mp4", c.getString(name) ?: "Clip",
                    c.getLong(date), c.getLong(duration).coerceAtLeast(0L), isLandscape))
            }
        }
    }
    result.distinctBy { it.uri.toString() }.sortedBy { it.dateAdded }
    } catch (_: SecurityException) {
        emptyList()
    } catch (_: Exception) {
        emptyList()
    }
}

private fun queryIzzyGallery(context: Context): List<GalleryMedia> {
    val result = mutableListOf<GalleryMedia>()
    fun collect(collection: Uri, folder: String, oldFolder: File, mime: String) {
        val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.DATE_ADDED)
        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "${MediaStore.MediaColumns.RELATIVE_PATH} = ?" else "${MediaStore.MediaColumns.DATA} LIKE ?"
        val args = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) arrayOf(folder) else arrayOf(File(oldFolder, "%").absolutePath)
        context.contentResolver.query(collection, projection, selection, args, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val mimeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val dateCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            while (c.moveToNext()) result.add(GalleryMedia(
                Uri.withAppendedPath(collection, c.getLong(idCol).toString()),
                c.getString(mimeCol) ?: mime, c.getString(nameCol) ?: "Media", c.getLong(dateCol)
            ))
        }
    }
    val izzyFolder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Izzy Cam")
    collect(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "DCIM/Izzy Cam/", izzyFolder, "image/jpeg")
    collect(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "DCIM/Izzy Cam/", izzyFolder, "video/mp4")
    listOf("VLOG", "Portrait", "Landscape", "Normal").forEach { folder ->
        collect(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "DCIM/Izzy Cam/$folder/", File(izzyFolder, folder), "video/mp4")
    }
    collect(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "DCIM/Izzy Cam/Timelapse/", File(izzyFolder, "Timelapse"), "video/mp4")
    return result.distinctBy { it.uri.toString() }.sortedByDescending { it.dateAdded }
}

private data class MomentClip(
    val media: GalleryMedia,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = media.durationMs
) {
    val keptDurationMs: Long get() = (trimEndMs - trimStartMs).coerceAtLeast(0L)
}

@OptIn(UnstableApi::class)
private fun renderMomentsMontage(
    context: Context,
    clips: List<MomentClip>,
    outputFile: File,
    landscape: Boolean = false,
    exportResolution: String = "720P",
    onComplete: (Boolean, String?) -> Unit
) {
    try {
        val sourceLongEdge = if (exportResolution == "AUTO") clips.maxOfOrNull { clip ->
            runCatching {
                MediaMetadataRetriever().let { retriever ->
                    try {
                        retriever.setDataSource(context, clip.media.uri)
                        val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                        val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                        maxOf(width, height)
                    } finally { retriever.release() }
                }
            }.getOrDefault(0)
        } ?: 0 else if (exportResolution == "1080P") 1920 else 1280
        val use1080 = when (exportResolution) { "1080P" -> true; "AUTO" -> sourceLongEdge > 1280; else -> false }
        val outputWidth = if (landscape) { if (use1080) 1920 else 1280 } else { if (use1080) 1080 else 720 }
        val outputHeight = if (landscape) { if (use1080) 1080 else 720 } else { if (use1080) 1920 else 1280 }
        val editedItems = mutableListOf<EditedMediaItem>()
        clips.forEach { clip ->
            val sourceStart = clip.trimStartMs.coerceAtLeast(0L)
            val sourceEnd = clip.trimEndMs.coerceAtLeast(sourceStart + 1L)
            val selectedDurationUs = (sourceEnd - sourceStart) * 1000L
            if (selectedDurationUs <= 0L) return@forEach
            val actualEndMs = sourceEnd
            val mediaItem = MediaItem.Builder()
                .setUri(clip.media.uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(sourceStart)
                        .setEndPositionMs(actualEndMs.coerceAtLeast(sourceStart + 1L))
                        .build()
                )
                .build()
            val effects = listOf(
                Presentation.createForWidthAndHeight(
                    outputWidth,
                    outputHeight,
                    Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                )
            )
            editedItems.add(
                EditedMediaItem.Builder(mediaItem)
                    .setEffects(Effects(emptyList(), effects))
                    .build()
            )
        }
        if (editedItems.isEmpty()) {
            onComplete(false, "There are no usable clips to make today's video.")
            return
        }
        val sequence = EditedMediaItemSequence(editedItems)
        val composition = Composition.Builder(listOf(sequence)).build()
        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    onComplete(true, null)
                }
                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    onComplete(false, exportException.message ?: "Couldn't create today's video.")
                }
            })
            .build()
        outputFile.parentFile?.mkdirs()
        transformer.start(composition, outputFile.absolutePath)
    } catch (error: Exception) {
        onComplete(false, error.message ?: "Couldn't create today's video.")
    }
}

@OptIn(UnstableApi::class)
private fun renderTimelapseFrames(
    context: Context,
    frames: List<File>,
    outputFile: File,
    filter: FilmFilter = FilmFilter.NATURAL,
    adjustments: FilmLookAdjustments = FilmLookAdjustments(),
    onComplete: (Boolean, String?) -> Unit
) {
    try {
        val editedFrames = frames.filter { it.exists() && it.length() > 0L }.map { frame ->
            val image = MediaItem.Builder()
                .setUri(Uri.fromFile(frame))
                .setImageDurationMs(42L)
                .build()
            EditedMediaItem.Builder(image)
                .setDurationUs(41_666L)
                .setFrameRate(24)
                 .setEffects(Effects(emptyList(), createFilmVideoEffects(filter, adjustments) + listOf(
                    Presentation.createForWidthAndHeight(1080, 1920, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
                )))
                .build()
        }
        if (editedFrames.isEmpty()) {
            onComplete(false, "No timelapse frames were captured.")
            return
        }
        outputFile.parentFile?.mkdirs()
        val composition = Composition.Builder(listOf(EditedMediaItemSequence(editedFrames))).build()
        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    onComplete(true, null)
                }
                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    onComplete(false, exportException.message ?: "Timelapse export failed.")
                }
            })
            .build()
        transformer.start(composition, outputFile.absolutePath)
    } catch (error: Exception) {
        onComplete(false, error.message ?: "Couldn't create timelapse video.")
    }
}

private fun saveTimelapseVideoToGallery(context: Context, sourceFile: File): Boolean {
    return try {
        val name = "IZZY_TIMELAPSE_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())}.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "DCIM/Izzy Cam/Timelapse")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            try {
                resolver.openOutputStream(uri)?.use { output ->
                    sourceFile.inputStream().use { input -> input.copyTo(output) }
                } ?: throw IllegalStateException("Could not write timelapse video")
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } catch (error: Exception) {
                resolver.delete(uri, null, null)
                throw error
            }
        } else {
            val directory = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
                "Izzy Cam/Timelapse"
            ).apply { if (!exists()) mkdirs() }
            val destination = File(directory, name)
            sourceFile.copyTo(destination, overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(destination.absolutePath), arrayOf("video/mp4"), null)
            true
        }
    } catch (_: Exception) {
        false
    }
}

private fun saveMomentsVideoToGallery(context: Context, sourceFile: File): Boolean {
    return try {
        val name = "IZZY_MOMENTS_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())}.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Izzy Cam/Moments")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { output ->
                sourceFile.inputStream().use { input -> input.copyTo(output) }
            } ?: return false
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } else {
            val directory = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "Izzy Cam/Moments"
            ).apply { if (!exists()) mkdirs() }
            sourceFile.copyTo(File(directory, name), overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(File(directory, name).absolutePath), arrayOf("video/mp4"), null)
            true
        }
    } catch (_: Exception) {
        false
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IzzyMomentsScreen(context: Context, exportResolution: String, onClose: () -> Unit) {
    var landscapeMoments by remember { mutableStateOf(false) }
    val loadedTodayClips by produceState<List<GalleryMedia>?>(initialValue = null, context, landscapeMoments) {
        if (landscapeMoments) value = null else while (true) {
            value = withContext(Dispatchers.IO) { queryTodaysIzzyVideos(context, 0) }
            delay(4_000L)
        }
    }
    val loadedYesterdayClips by produceState<List<GalleryMedia>?>(initialValue = null, context, landscapeMoments) {
        if (landscapeMoments) value = null else while (true) {
            value = withContext(Dispatchers.IO) { queryTodaysIzzyVideos(context, 1) }
            delay(4_000L)
        }
    }
    val todayClips = loadedTodayClips ?: emptyList()
    val yesterdayClips = loadedYesterdayClips ?: emptyList()
    LaunchedEffect(landscapeMoments) {
        (context as? Activity)?.requestedOrientation =
            if (landscapeMoments) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
    DisposableEffect(Unit) {
        onDispose {
            (context as? Activity)?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
    var momentDay by remember { mutableStateOf("TODAY") }
    val momentsPreferences = remember(context) { context.getSharedPreferences("izzy_moments_cache", Context.MODE_PRIVATE) }
    val clips = remember { mutableStateListOf<MomentClip>() }
    val importedClips = remember { mutableStateListOf<MomentClip>() }
    LaunchedEffect(Unit) {
        val savedUris = momentsPreferences.getStringSet("imported_clip_uris", emptySet()).orEmpty()
        val restored = withContext(Dispatchers.IO) {
            savedUris.mapNotNull { rawUri ->
                runCatching {
                    val uri = Uri.parse(rawUri)
                    val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    } ?: "Imported clip"
                    val retriever = MediaMetadataRetriever()
                    val metadata = try {
                        retriever.setDataSource(context, uri)
                        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                        val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                        val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                        val landscape = if (rotation == 90 || rotation == 270) height > width else width > height
                        duration to landscape
                    } finally { retriever.release() }
                    if (metadata.first > 0L) GalleryMedia(uri, "video/mp4", name, System.currentTimeMillis() / 1000L, metadata.first, metadata.second) else null
                }.getOrNull()
            }
        }
        importedClips.addAll(restored.map { MomentClip(it) })
        momentsPreferences.edit().putStringSet("imported_clip_uris", restored.map { it.uri.toString() }.toSet()).apply()
    }
    var selectedClipIndex by remember { mutableIntStateOf(-1) }
    var isEditingTrim by remember { mutableStateOf(false) }
    val removedClipUris = remember {
        mutableStateListOf<String>().apply {
            addAll(momentsPreferences.getStringSet("removed_clip_uris", emptySet()).orEmpty())
        }
    }
    val haptics = LocalHapticFeedback.current
    var draggingClipUri by remember { mutableStateOf<String?>(null) }
    var dragRemainderPx by remember { mutableFloatStateOf(0f) }
    fun persistMomentClipOrder() {
        val orderKey = "clip_order_${momentDay.lowercase()}_${if (landscapeMoments) "landscape" else "portrait"}"
        momentsPreferences.edit().putString(orderKey, clips.joinToString("\n") { it.media.uri.toString() }).apply()
    }
    fun moveMomentClip(from: Int, to: Int) {
        if (from !in clips.indices || to !in clips.indices || from == to) return
        val moved = clips.removeAt(from)
        clips.add(to, moved)
        selectedClipIndex = when {
            selectedClipIndex == from -> to
            from < selectedClipIndex && to >= selectedClipIndex -> selectedClipIndex - 1
            from > selectedClipIndex && to <= selectedClipIndex -> selectedClipIndex + 1
            else -> selectedClipIndex
        }
        persistMomentClipOrder()
    }
    val importVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { uri ->
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull() ?: "Imported clip"
            val metadata = runCatching {
                MediaMetadataRetriever().let { retriever ->
                    try {
                        retriever.setDataSource(context, uri)
                        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                        val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                        val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                        val landscape = if (rotation == 90 || rotation == 270) height > width else width > height
                        duration to landscape
                    } finally { retriever.release() }
                }
            }.getOrDefault(0L to false)
            if (metadata.first > 0L) {
                val media = GalleryMedia(uri, "video/mp4", name, System.currentTimeMillis() / 1000L, metadata.first, metadata.second)
                if (importedClips.none { it.media.uri == uri }) importedClips.add(MomentClip(media))
                removedClipUris.remove(uri.toString())
            } else Toast.makeText(context, "Couldn't read $name", Toast.LENGTH_SHORT).show()
        }
        momentsPreferences.edit()
            .putStringSet("imported_clip_uris", importedClips.map { it.media.uri.toString() }.toSet())
            .putStringSet("removed_clip_uris", removedClipUris.toSet())
            .apply()
    }
    LaunchedEffect(todayClips, yesterdayClips, importedClips.size, removedClipUris.size, momentDay, landscapeMoments) {
        val previous = clips.associateBy { it.media.uri.toString() }
        val daySource = if (momentDay == "YESTERDAY") yesterdayClips else todayClips
        val refreshed = if (landscapeMoments || momentDay == "CUSTOM") {
            importedClips
                .filter { it.media.isLandscape == landscapeMoments }
                .distinctBy { it.media.uri.toString() }
                .filterNot { it.media.uri.toString() in removedClipUris }
                .map { clip -> previous[clip.media.uri.toString()]?.copy(media = clip.media) ?: clip }
        } else {
            // Portrait auto-selection is capped at 60 seconds. The final auto clip
            // is trimmed to the remaining time; imported clips are manual additions
            // and are deliberately not included in this automatic limit.
            val autoSelected = mutableListOf<MomentClip>()
            var autoDurationMs = 0L
            daySource
                .filter { it.isLandscape == landscapeMoments }
                .distinctBy { it.uri.toString() }
                .filterNot { it.uri.toString() in removedClipUris }
                .sortedBy { it.dateAdded }
                .forEach { media ->
                    val remainingMs = 60_000L - autoDurationMs
                    if (remainingMs > 0L) {
                        val clip = previous[media.uri.toString()]?.copy(media = media) ?: MomentClip(media)
                        val selectedClip = if (clip.keptDurationMs > remainingMs) {
                            clip.copy(trimEndMs = (clip.trimStartMs + remainingMs).coerceAtMost(media.durationMs))
                        } else clip
                        if (selectedClip.keptDurationMs > 0L) {
                            autoSelected.add(selectedClip)
                            autoDurationMs += selectedClip.keptDurationMs
                        }
                    }
                }
            val manuallyAdded = importedClips
                .filter { it.media.isLandscape == landscapeMoments }
                .filterNot { it.media.uri.toString() in removedClipUris }
                .filterNot { imported -> autoSelected.any { it.media.uri == imported.media.uri } }
                .map { clip -> previous[clip.media.uri.toString()]?.copy(media = clip.media) ?: clip }
            autoSelected + manuallyAdded
        }
        val savedOrder = momentsPreferences.getString("clip_order_${momentDay.lowercase()}_${if (landscapeMoments) "landscape" else "portrait"}", "").orEmpty().lines().filter { it.isNotBlank() }
        val orderIndex = savedOrder.withIndex().associate { it.value to it.index }
        val ordered = refreshed.sortedWith(compareBy<MomentClip> { orderIndex[it.media.uri.toString()] ?: Int.MAX_VALUE }
            .thenBy { it.media.dateAdded })
        clips.clear()
        clips.addAll(ordered)
        selectedClipIndex = selectedClipIndex.coerceIn(-1, clips.lastIndex)
    }
    val selectedClip = clips.getOrNull(selectedClipIndex)
    var editingTrimStartMs by remember { mutableFloatStateOf(0f) }
    var editingTrimEndMs by remember { mutableFloatStateOf(1f) }
    var trimDragHandle by remember { mutableIntStateOf(0) }
    val trimFilmstrip by produceState<List<Bitmap?>>(emptyList(), selectedClip?.media?.uri) {
        val media = selectedClip?.media
        value = if (media == null) emptyList() else withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, media.uri)
                val durationUs = media.durationMs.coerceAtLeast(1L) * 1000L
                (0..6).map { index ->
                    retriever.getFrameAtTime(durationUs * index / 6L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            } catch (_: Exception) { emptyList() }
            finally { runCatching { retriever.release() } }
        }
    }
    val cacheSuffix = "${momentDay.lowercase()}_${if (landscapeMoments) "landscape" else "portrait"}"
    val cachedPreview = remember(context, cacheSuffix) { File(context.filesDir, "izzy_moments_${cacheSuffix}.mp4") }
    var previewFile by remember(cachedPreview) { mutableStateOf(cachedPreview.takeIf { it.exists() && it.length() > 0L }) }
    var isBuilding by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var buildError by remember { mutableStateOf<String?>(null) }
    var renderVersion by remember { mutableIntStateOf(0) }
    val clipSignature = clips.joinToString("|") {
        "${it.media.uri}:${it.trimStartMs}:${it.trimEndMs}"
    }
    var landscapeStitchedSignature by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(landscapeMoments, clipSignature) {
        if (landscapeMoments && landscapeStitchedSignature != clipSignature) previewFile = null
    }

    LaunchedEffect(loadedTodayClips, loadedYesterdayClips, clipSignature, momentDay, landscapeMoments, exportResolution) {
        if (landscapeMoments) {
            isBuilding = false
            buildError = null
            return@LaunchedEffect
        }
        if (loadedTodayClips == null || (momentDay == "YESTERDAY" && loadedYesterdayClips == null)) return@LaunchedEffect
        val signatureKey = "clip_signature_${cacheSuffix}_${exportResolution}"
        if (clips.isEmpty()) {
            renderVersion += 1
            previewFile = null
            cachedPreview.delete()
            momentsPreferences.edit().remove(signatureKey).apply()
            isBuilding = false
            buildError = null
        } else if (momentsPreferences.getString(signatureKey, null) != clipSignature || !cachedPreview.exists() || cachedPreview.length() == 0L) {
            renderVersion += 1
            val version = renderVersion
            val output = File(context.cacheDir, "izzy_moments_build_" + version + ".mp4")
            isBuilding = true
            buildError = null
            renderMomentsMontage(context, clips.toList(), output, landscapeMoments, exportResolution) { success, error ->
                if (renderVersion == version) {
                    isBuilding = false
                    if (success) {
                        runCatching {
                            output.copyTo(cachedPreview, overwrite = true)
                            momentsPreferences.edit().putString(signatureKey, clipSignature).apply()
                            output.delete()
                            previewFile = cachedPreview
                        }.onFailure {
                            output.delete()
                            buildError = it.message ?: "Preview cache failed."
                        }
                    } else {
                        output.delete()
                        buildError = error
                    }
                } else output.delete()
            }
        } else {
            previewFile = cachedPreview
            isBuilding = false
            buildError = null
        }
    }

    val totalSelectedMs = clips.sumOf { it.keptDurationMs }
    val montageDurationMs = totalSelectedMs
    val todayLabel = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(System.currentTimeMillis()).lowercase()
    val scope = rememberCoroutineScope()
    val stitchLandscape: () -> Unit = {
        if (landscapeMoments && clips.isNotEmpty() && !isBuilding && !isExporting) {
            isBuilding = true
            buildError = null
            val output = File(context.cacheDir, "izzy_moments_landscape_stitch_${System.currentTimeMillis()}.mp4")
            renderMomentsMontage(context, clips.toList(), output, true, exportResolution) { success, error ->
                isBuilding = false
                if (success) {
                    runCatching {
                        output.copyTo(cachedPreview, overwrite = true)
                        output.delete()
                        previewFile = cachedPreview
                        landscapeStitchedSignature = clipSignature
                        Toast.makeText(context, "Landscape clips stitched. Tap EXPORT to save.", Toast.LENGTH_LONG).show()
                    }.onFailure {
                        output.delete()
                        buildError = it.message ?: "Couldn't save stitched preview."
                    }
                } else {
                    output.delete()
                    buildError = error
                    Toast.makeText(context, error ?: "Couldn't stitch clips.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    val exportMoments: () -> Unit = {
        if (clips.isNotEmpty() && !isBuilding && !isExporting) {
            isExporting = true
            val output = File(context.cacheDir, "izzy_moments_export_${System.currentTimeMillis()}.mp4")
            renderMomentsMontage(context, clips.toList(), output, landscapeMoments, exportResolution) { success, error ->
                val saved = success && saveMomentsVideoToGallery(context, output)
                output.delete()
                isExporting = false
                Toast.makeText(context, if (saved) "Moments exported successfully" else (error ?: "Couldn't export Moments."), Toast.LENGTH_LONG).show()
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(BgBlack)) {
        val momentTools = listOf("EDIT", "TRIM", "CROP", "TRANSITION", "FILTER")
        val momentToolGlyphs = listOf("✎", "✂", "⌗", "⇄", "◐")

        val previewContent: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                when {
                    selectedClip != null -> GalleryVideoPlayer(context, selectedClip.media)
                    previewFile != null && previewFile!!.exists() -> GalleryVideoPlayer(
                        context, GalleryMedia(Uri.fromFile(previewFile!!), "video/mp4", "Moments", 0L)
                    )
                    clips.isEmpty() -> Text("NO CLIPS YET", color = TextDim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    isBuilding -> Text("PREPARING MOMENTS…", color = TextBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    else -> Text(buildError ?: "COULDN'T PREPARE MOMENTS", color = TextDim, fontSize = 10.sp)
                }
                val needsLandscapeStitch = landscapeMoments && landscapeStitchedSignature != clipSignature
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (clips.isNotEmpty() && !isBuilding && !isExporting) NeonLime else CellSurface)
                        .clickable(enabled = clips.isNotEmpty() && !isBuilding && !isExporting) {
                            if (needsLandscapeStitch) stitchLandscape() else exportMoments()
                        }
                        .padding(horizontal = 17.dp, vertical = 11.dp)
                ) {
                    Text(
                        when {
                            isBuilding -> "STITCHING…"
                            isExporting -> "EXPORTING…"
                            needsLandscapeStitch -> "STITCH CLIPS"
                            else -> "EXPORT"
                        },
                        color = if (clips.isNotEmpty() && !isBuilding && !isExporting) Color.Black else TextDim,
                        fontSize = 10.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        val removeClip: (Int) -> Unit = { index ->
            val clip = clips.getOrNull(index)
            if (clip != null) {
                removedClipUris.add(clip.media.uri.toString())
                importedClips.removeAll { it.media.uri == clip.media.uri }
                momentsPreferences.edit()
                    .putStringSet("removed_clip_uris", removedClipUris.toSet())
                    .putStringSet("imported_clip_uris", importedClips.map { it.media.uri.toString() }.toSet())
                    .apply()
                clips.removeAt(index)
                selectedClipIndex = -1
            }
        }

        val onMomentTool: (String) -> Unit = { tool ->
            val clip = clips.getOrNull(selectedClipIndex)
            when (tool) {
                "EDIT", "TRIM" -> if (clip != null) {
                    editingTrimStartMs = clip.trimStartMs.toFloat()
                    editingTrimEndMs = clip.trimEndMs.toFloat()
                    isEditingTrim = true
                } else Toast.makeText(context, "Select a clip first", Toast.LENGTH_SHORT).show()
                "CROP", "TRANSITION", "FILTER" ->
                    Toast.makeText(context, "$tool editor is coming next", Toast.LENGTH_SHORT).show()
            }
        }

        if (!landscapeMoments) {
            Column(Modifier.fillMaxSize().background(BgBlack)) {
                Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                    previewContent()

                    Box(
                        Modifier.align(Alignment.TopStart).padding(12.dp).size(76.dp)
                            .clip(RoundedCornerShape(8.dp)).background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painterResource(R.drawable.ic_moments_brand), "Moments",
                            Modifier.fillMaxSize(), contentScale = ContentScale.Fit
                        )
                    }

                    Row(
                        Modifier.align(Alignment.TopEnd).padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(Color.White)
                                .clickable { onClose() },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painterResource(R.drawable.ic_izzycam_mark), "Open camera",
                                Modifier.fillMaxSize().padding(5.dp), contentScale = ContentScale.Fit
                            )
                        }
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(Color.White)
                                .clickable {
                                    landscapeMoments = true
                                    momentDay = "CUSTOM"
                                    selectedClipIndex = -1
                                    landscapeStitchedSignature = null
                                    previewFile = null
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painterResource(R.drawable.ic_orientation_switch), "Switch to landscape",
                                Modifier.fillMaxSize().padding(5.dp), contentScale = ContentScale.Fit
                            )
                        }
                    }
                }

                Column(
                    Modifier.fillMaxWidth().background(Color(0xFF080808))
                        .padding(start = 10.dp, end = 10.dp, top = 7.dp, bottom = 8.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().height(32.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("TODAY", "YESTERDAY", "CUSTOM").forEach { period ->
                            Box(
                                Modifier.padding(start = 5.dp).clip(RoundedCornerShape(5.dp))
                                    .background(if (momentDay == period) NeonLime else CellSurface)
                                    .clickable {
                                        momentDay = period
                                        if (period == "CUSTOM") importVideoLauncher.launch(arrayOf("video/*"))
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    period, color = if (momentDay == period) Color.Black else TextDim,
                                    fontSize = 9.sp, fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth().height(46.dp).padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        momentTools.forEachIndexed { index, tool ->
                            Box(
                                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(5.dp))
                                    .background(CellSurface).clickable { onMomentTool(tool) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(momentToolGlyphs[index], color = TextBright, fontSize = 21.sp)
                            }
                        }
                        Box(
                            Modifier.size(42.dp).clip(RoundedCornerShape(5.dp))
                                .background(CellSurface)
                                .clickable { importVideoLauncher.launch(arrayOf("video/*")) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+", color = NeonLime, fontSize = 27.sp, fontWeight = FontWeight.Light)
                        }
                    }

                    LazyRow(
                        Modifier.fillMaxWidth().height(116.dp).padding(top = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        contentPadding = PaddingValues(end = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (clips.isEmpty()) {
                            item {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                                    Text("No clips for this view", color = TextDim, fontSize = 10.sp)
                                }
                            }
                        }
                        itemsIndexed(clips, key = { _, clip -> clip.media.uri.toString() }) { index, clip ->
                            val thumb by produceState<Bitmap?>(null, clip.media.uri) {
                                value = withContext(Dispatchers.IO) { loadGalleryThumbnail(context, clip.media) }
                            }
                            Box(
                                Modifier.width(61.dp).height(108.dp)
                                    .border(
                                        if (selectedClipIndex == index) 2.dp else 1.dp,
                                        if (selectedClipIndex == index) NeonLime else GridLine
                                    )
                                    .clip(RoundedCornerShape(3.dp)).background(Color.Black)
                                    .clickable { selectedClipIndex = index }
                            ) {
                                if (thumb != null) {
                                    Image(thumb!!.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                                Text(
                                    (index + 1).toString(), color = Color.White, fontSize = 9.sp,
                                    modifier = Modifier.align(Alignment.TopStart)
                                        .background(Color.Black.copy(alpha = 0.72f)).padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                                Text(
                                    "×", color = Color.White, fontSize = 16.sp,
                                    modifier = Modifier.align(Alignment.TopEnd)
                                        .background(Color.Black.copy(alpha = 0.72f), CircleShape)
                                        .clickable { removeClip(index) }.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                                Text(
                                    String.format(Locale.US, "%.1fs", clip.media.durationMs / 1000f),
                                    color = Color.White, fontSize = 8.sp,
                                    modifier = Modifier.align(Alignment.BottomStart)
                                        .background(Color.Black.copy(alpha = 0.72f)).padding(3.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxSize().background(BgBlack)) {
                Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
                    previewContent()

                    Column(
                        Modifier.align(Alignment.TopStart).padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            Modifier.size(42.dp).clip(CircleShape).background(Color.White)
                                .clickable { onClose() },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painterResource(R.drawable.ic_izzycam_mark), "Open camera",
                                Modifier.fillMaxSize().padding(5.dp), contentScale = ContentScale.Fit
                            )
                        }
                        Box(
                            Modifier.size(42.dp).clip(CircleShape).background(Color.White)
                                .clickable {
                                    landscapeMoments = false
                                    momentDay = "TODAY"
                                    selectedClipIndex = -1
                                    landscapeStitchedSignature = null
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painterResource(R.drawable.ic_orientation_switch), "Switch to portrait",
                                Modifier.fillMaxSize().padding(4.dp), contentScale = ContentScale.Fit
                            )
                        }
                    }

                    Box(
                        Modifier.align(Alignment.BottomStart).padding(11.dp).size(76.dp)
                            .clip(RoundedCornerShape(8.dp)).background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painterResource(R.drawable.ic_moments_brand), "Moments",
                            Modifier.fillMaxSize(), contentScale = ContentScale.Fit
                        )
                    }
                }

                Row(
                    Modifier.width(268.dp).fillMaxHeight()
                        .background(Color(0xFF080808)).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        Modifier.width(43.dp).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        momentTools.forEachIndexed { index, tool ->
                            Box(
                                Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(5.dp))
                                    .background(CellSurface).clickable { onMomentTool(tool) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(momentToolGlyphs[index], color = TextBright, fontSize = 19.sp)
                            }
                        }
                        Box(
                            Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(5.dp))
                                .background(CellSurface)
                                .clickable { importVideoLauncher.launch(arrayOf("video/*")) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+", color = NeonLime, fontSize = 28.sp, fontWeight = FontWeight.Light)
                        }
                    }

                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Row(
                            Modifier.fillMaxWidth().height(38.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            (if (landscapeMoments) listOf("CUSTOM") else listOf("CUSTOM", "YESTERDAY", "TODAY")).forEach { period ->
                                Box(
                                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                                        .background(if (momentDay == period) NeonLime else CellSurface)
                                        .clickable {
                                            momentDay = period
                                            if (period == "CUSTOM") importVideoLauncher.launch(arrayOf("video/*"))
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        period, color = if (momentDay == period) Color.Black else TextDim,
                                        fontSize = 7.sp, fontWeight = FontWeight.Bold, maxLines = 1
                                    )
                                }
                            }
                        }

                        Text(
                            "CLIPS", color = TextDim, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 5.dp)
                        )

                        LazyColumn(
                            Modifier.fillMaxWidth().weight(1f),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            if (clips.isEmpty()) {
                                item {
                                    Text("No clips for this view", color = TextDim, fontSize = 9.sp)
                                }
                            }
                            itemsIndexed(clips, key = { _, clip -> clip.media.uri.toString() }) { index, clip ->
                                val thumb by produceState<Bitmap?>(null, clip.media.uri) {
                                    value = withContext(Dispatchers.IO) { loadGalleryThumbnail(context, clip.media) }
                                }
                                Row(
                                    Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                                        .border(
                                            if (selectedClipIndex == index) 2.dp else 1.dp,
                                            if (selectedClipIndex == index) NeonLime else GridLine
                                        )
                                        .clip(RoundedCornerShape(4.dp)).background(CellSurface)
                                        .clickable { selectedClipIndex = index },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.weight(1f).fillMaxHeight().background(Color.Black)) {
                                        if (thumb != null) {
                                            Image(thumb!!.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        }
                                        Text(
                                            (index + 1).toString(), color = Color.White, fontSize = 9.sp,
                                            modifier = Modifier.align(Alignment.TopStart)
                                                .background(Color.Black.copy(alpha = 0.72f)).padding(3.dp)
                                        )
                                        Text(
                                            String.format(Locale.US, "%.1fs", clip.media.durationMs / 1000f),
                                            color = Color.White, fontSize = 8.sp,
                                            modifier = Modifier.align(Alignment.BottomStart)
                                                .background(Color.Black.copy(alpha = 0.72f)).padding(3.dp)
                                        )
                                    }
                                    Box(
                                        Modifier.width(25.dp).fillMaxHeight()
                                            .clickable { removeClip(index) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("×", color = RecRed, fontSize = 18.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isEditingTrim) selectedClip?.let { clip ->
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp)
                    .clip(RoundedCornerShape(12.dp)).background(Color(0xFF202024)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("TRIM CLIP", color = TextBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "DONE", color = NeonLime, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            val index = selectedClipIndex
                            val current = clips.getOrNull(index)
                            if (current != null) clips[index] = current.copy(
                                trimStartMs = editingTrimStartMs.toLong().coerceAtLeast(0L),
                                trimEndMs = editingTrimEndMs.toLong()
                                    .coerceAtLeast(editingTrimStartMs.toLong() + 500L)
                                    .coerceAtMost(current.media.durationMs)
                            )
                            selectedClipIndex = -1
                            isEditingTrim = false
                        }.padding(6.dp)
                    )
                }
                val latestEditingTrimStartMs by rememberUpdatedState(editingTrimStartMs)
                val latestEditingTrimEndMs by rememberUpdatedState(editingTrimEndMs)
                Box(
                    Modifier.fillMaxWidth().height(82.dp).clip(RoundedCornerShape(6.dp)).background(CellSurface)
                        .pointerInput(clip.media.uri, clip.media.durationMs) {
                            detectDragGestures(
                                onDragStart = { point ->
                                    val duration = clip.media.durationMs.coerceAtLeast(1L).toFloat()
                                    val startX = latestEditingTrimStartMs / duration * size.width
                                    val endX = latestEditingTrimEndMs / duration * size.width
                                    trimDragHandle = if (kotlin.math.abs(point.x - startX) <= kotlin.math.abs(point.x - endX)) 1 else 2
                                },
                                onDrag = { change, _ ->
                                    val fraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    val value = fraction * clip.media.durationMs
                                    if (trimDragHandle == 1) {
                                        editingTrimStartMs = value.coerceIn(0f, (latestEditingTrimEndMs - 500f).coerceAtLeast(0f))
                                    } else {
                                        editingTrimEndMs = value.coerceIn(
                                            (latestEditingTrimStartMs + 500f).coerceAtMost(clip.media.durationMs.toFloat()),
                                            clip.media.durationMs.toFloat()
                                        )
                                    }
                                    change.consume()
                                }
                            )
                        }
                ) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        trimFilmstrip.forEach { frame ->
                            Box(Modifier.weight(1f).fillMaxHeight().background(CellSurface)) {
                                if (frame != null) {
                                    Image(frame.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                            }
                        }
                    }
                    Canvas(Modifier.fillMaxSize()) {
                        val startX = editingTrimStartMs / clip.media.durationMs.coerceAtLeast(1L) * size.width
                        val endX = editingTrimEndMs / clip.media.durationMs.coerceAtLeast(1L) * size.width
                        drawRect(Color.Black.copy(alpha = 0.58f), Offset.Zero, androidx.compose.ui.geometry.Size(startX, size.height))
                        drawRect(Color.Black.copy(alpha = 0.58f), Offset(endX, 0f), androidx.compose.ui.geometry.Size(size.width - endX, size.height))
                        drawLine(NeonLime, Offset(startX, 0f), Offset(startX, size.height), 3.dp.toPx())
                        drawLine(NeonLime, Offset(endX, 0f), Offset(endX, size.height), 3.dp.toPx())
                        drawCircle(NeonLime, 7.dp.toPx(), Offset(startX, size.height / 2f))
                        drawCircle(NeonLime, 7.dp.toPx(), Offset(endX, size.height / 2f))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("IN  " + String.format(Locale.US, "%.1fs", editingTrimStartMs / 1000f), color = NeonLime, fontSize = 10.sp)
                    Text("OUT  " + String.format(Locale.US, "%.1fs", editingTrimEndMs / 1000f), color = NeonLime, fontSize = 10.sp)
                }
                Text("Drag either edge to trim. The original clip stays unchanged.", color = TextDim, fontSize = 9.sp)
            }
        }
    }

}

private fun loadGalleryThumbnail(context: Context, item: GalleryMedia): Bitmap? {
    val stored = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.loadThumbnail(item.uri, android.util.Size(1600, 1600), null)
        } else if (item.mimeType.startsWith("video/")) {
            MediaStore.Video.Thumbnails.getThumbnail(context.contentResolver, android.content.ContentUris.parseId(item.uri), MediaStore.Video.Thumbnails.MINI_KIND, null)
        } else {
            MediaStore.Images.Thumbnails.getThumbnail(context.contentResolver, android.content.ContentUris.parseId(item.uri), MediaStore.Images.Thumbnails.MINI_KIND, null)
        }
    }.getOrNull()
    if (stored != null) return stored
    if (item.mimeType.startsWith("video/")) {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, item.uri)
            retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (_: Exception) { null } finally { runCatching { retriever.release() } }
    }
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = android.graphics.ImageDecoder.createSource(context.contentResolver, item.uri)
            android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val scale = minOf(1f, 1600f / maxOf(info.size.width, info.size.height).toFloat())
                decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1))
            }
        } else context.contentResolver.openInputStream(item.uri)?.use { android.graphics.BitmapFactory.decodeStream(it) }
    }.getOrNull()
}

private fun loadFullGalleryImage(context: Context, uri: Uri): Bitmap? = try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
        android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val sourceWidth = info.size.width.coerceAtLeast(1)
            val sourceHeight = info.size.height.coerceAtLeast(1)
            val scale = minOf(1f, 3072f / maxOf(sourceWidth, sourceHeight).toFloat())
            decoder.setTargetSize(
                (sourceWidth * scale).roundToInt().coerceAtLeast(1),
                (sourceHeight * scale).roundToInt().coerceAtLeast(1)
            )
        }
    } else {
        context.contentResolver.openInputStream(uri)?.use { input ->
            android.graphics.BitmapFactory.decodeStream(input)
        }
    }
} catch (_: Exception) { null }

@Composable
fun IzzyGalleryScreen(context: Context, onClose: () -> Unit) {
    val media = remember { mutableStateListOf<GalleryMedia>().apply { addAll(queryIzzyGallery(context)) } }
    var selectedItem by remember { mutableStateOf<GalleryMedia?>(null) }
    var pendingDelete by remember { mutableStateOf<GalleryMedia?>(null) }
    Box(
        Modifier.fillMaxSize().background(BgBlack).systemBarsPadding()
    ) {
        Column(Modifier.fillMaxSize().then(if (selectedItem != null) Modifier.blur(18.dp) else Modifier)) {
            Row(
                Modifier.fillMaxWidth().height(76.dp).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text("Gallery", color = NeonLime, fontSize = 31.sp, fontWeight = FontWeight.Light)
                    Text(
                        "${media.size} PHOTOS & CLIPS",
                        color = TextDim,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp
                    )
                }
                CameraReturnIcon(onClick = onClose)
            }
            if (media.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Your Izzy Cam photos and clips will appear here.", color = TextDim, fontSize = 13.sp)
                }
            } else {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalItemSpacing = 2.dp
                ) {
                    itemsIndexed(media, key = { _, item -> item.uri.toString() }) { _, item ->
                        val thumbnail by produceState<Bitmap?>(null, item.uri) {
                            value = withContext(Dispatchers.IO) { loadGalleryThumbnail(context, item) }
                        }
                        val ratio = thumbnail?.let {
                            (it.width.toFloat() / it.height.coerceAtLeast(1)).coerceIn(0.45f, 2.2f)
                        } ?: 0.75f
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(ratio)
                                .border(2.dp, Color.Black)
                                .background(CellSurface)
                                .clickable { selectedItem = item },
                            contentAlignment = Alignment.Center
                        ) {
                            if (thumbnail != null) {
                                Image(thumbnail!!.asImageBitmap(), contentDescription = item.displayName,
                                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            } else Text("LOADING", color = TextDim, fontSize = 9.sp)
                            if (item.mimeType.startsWith("video/")) GalleryVideoPlayBadge(Modifier.align(Alignment.Center))
                        }
                    }
                }
            }
        }
        selectedItem?.let { item ->
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.82f)).clickable { selectedItem = null }, contentAlignment = Alignment.Center) {
                Box(
                    Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.82f)
                        .background(Color(0xFF09090A), RoundedCornerShape(12.dp))
                        .clickable(enabled = false) { }
                        .pointerInput(item.uri, media.size) {
                            var totalDx = 0f
                            detectDragGestures(
                                onDragStart = { totalDx = 0f },
                                onDrag = { change, amount -> totalDx += amount.x; change.consume() },
                                onDragEnd = {
                                    val currentIndex = media.indexOfFirst { it.uri == item.uri }
                                    if (kotlin.math.abs(totalDx) > 80.dp.toPx() && currentIndex >= 0) {
                                        val nextIndex = if (totalDx < 0f) currentIndex + 1 else currentIndex - 1
                                        if (nextIndex in media.indices) selectedItem = media[nextIndex]
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (item.mimeType.startsWith("video/")) {
                        GalleryVideoPlayer(context, item)
                    } else {
                        val fullImage by produceState<Bitmap?>(null, item.uri) {
                            value = withContext(Dispatchers.IO) {
                                loadFullGalleryImage(context, item.uri)
                            }
                        }
                        if (fullImage != null) {
                            Image(bitmap = fullImage!!.asImageBitmap(), contentDescription = item.displayName, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(8.dp))
                        }
                    }
                    Row(
                        Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "DELETE", color = RecRed, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(18.dp))
                                .clickable { pendingDelete = item }.padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                        Text(
                            "✕", color = TextBright, fontSize = 18.sp,
                            modifier = Modifier.background(Color.Black.copy(alpha = 0.72f), CircleShape)
                                .clickable { selectedItem = null }.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                    Text(
                        "${media.indexOfFirst { it.uri == item.uri } + 1} / ${media.size}",
                        color = TextBright, fontSize = 10.sp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)
                            .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
        pendingDelete?.let { itemToDelete ->
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)), contentAlignment = Alignment.Center) {
                Column(Modifier.fillMaxWidth(0.82f).clip(RoundedCornerShape(14.dp)).background(Color(0xFF202024)).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Delete this item?", color = TextBright, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("This will permanently delete ${itemToDelete.displayName}.", color = TextDim, fontSize = 12.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        Text("CANCEL", color = TextBright, fontSize = 11.sp, modifier = Modifier.clickable { pendingDelete = null }.padding(10.dp))
                        Text("DELETE", color = RecRed, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                val deleted = runCatching { context.contentResolver.delete(itemToDelete.uri, null, null) > 0 }.getOrDefault(false)
                                if (deleted) {
                                    media.removeAll { it.uri == itemToDelete.uri }
                                    selectedItem = null
                                } else Toast.makeText(context, "Couldn't delete this item", Toast.LENGTH_SHORT).show()
                                pendingDelete = null
                            }.padding(10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraReturnIcon(onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp).clip(CircleShape).background(Color.White)
            .clickable { onClick() }.padding(5.dp),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.ic_izzycam_mark),
            contentDescription = "Open camera",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
private fun GalleryVideoPlayBadge(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(44.dp)
            .background(Color.White.copy(alpha = 0.92f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(15.dp)) {
            val play = Path().apply {
                moveTo(size.width * 0.2f, size.height * 0.08f)
                lineTo(size.width * 0.88f, size.height * 0.5f)
                lineTo(size.width * 0.2f, size.height * 0.92f)
                close()
            }
            drawPath(play, color = Color(0xFF111315))
        }
    }
}

@Composable
private fun GalleryVideoPlayer(context: Context, item: GalleryMedia) {
    val player = remember(item.uri) {
        object : VideoView(context) {
            // VideoView otherwise measures itself to the source video's aspect
            // ratio, leaving a small strip inside the full-size Compose preview.
            // Match the container bounds; MediaPlayer cropping below fills them
            // like the camera's PreviewView.
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                setMeasuredDimension(
                    android.view.View.MeasureSpec.getSize(widthMeasureSpec),
                    android.view.View.MeasureSpec.getSize(heightMeasureSpec)
                )
            }
        }
    }
    DisposableEffect(player) {
        player.setVideoURI(item.uri)
        player.setOnPreparedListener { mediaPlayer ->
            mediaPlayer.isLooping = true
            // Fill the Moments viewfinder without letterbox bars; crop excess video edges.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                mediaPlayer.setVideoScalingMode(android.media.MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
            }
            player.start()
        }
        onDispose { player.stopPlayback() }
    }
    AndroidView(factory = { player }, modifier = Modifier.fillMaxSize())
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VwfndrGridCell(
    modifier: Modifier = Modifier,
    topLabel: String,
    mainValue: String,
    isSelected: Boolean,
    isDimmed: Boolean,
    rotateText: Boolean = false,
    onDoubleClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(if (isSelected) CellSelected else CellSurface)
            .combinedClickable(
                onClick = onClick,
                onDoubleClick = onDoubleClick
            )
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        if (rotateText) {
            Column(                modifier = Modifier.align(Alignment.Center).graphicsLayer { rotationZ = 90f },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = topLabel,
                    color = if (isSelected) NeonLime else TextBright,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = mainValue,
                    color = if (isDimmed) TextDim else TextBright,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        } else {
            Text(
                text = topLabel,
                color = if (isSelected) NeonLime else TextBright,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart)
            )
            Text(
                text = mainValue,
                color = if (isDimmed) TextDim else TextBright,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

@Composable
fun CameraSettingsPage(
    is1080p: Boolean,
    onResolution: (Boolean) -> Unit,
    exportResolution: String,
    onMomentsExportResolution: (String) -> Unit,
    currentFps: Int,
    fpsOptions: List<Int>,
    onFps: (Int) -> Unit,
    currentClipSec: Int,
    clipDurations: List<Int>,
    onClipDuration: (Int) -> Unit,
    customTimelapseIntervalSec: Float,
    onCustomTimelapseInterval: (Float) -> Unit,
    accentColorIndex: Int,
    onAccentColor: (Int) -> Unit,
    onResetExposure: () -> Unit,
    allLenses: List<DetectedLens>,
    hardwareInventory: List<CameraHardwareEntry>,
    legacyInventory: List<LegacyCameraDiagnostic>,
    cameraXInventory: List<String>,
    cameraXPhysicalInventory: List<CameraXPhysicalDiagnostic>,
    camera2DiscoveryReport: Camera2DiscoveryReport,
    camera2LensControlEntries: List<Camera2DiscoveryEntry>,
    camera2DiscoveryEnabled: Boolean,
    onToggleCamera2Discovery: (Boolean) -> Unit,
    disabledCamera2Ids: Set<String>,
    enabledCamera2Ids: Set<String>,
    onToggleCamera2Id: (String) -> Unit,
    onToggleCamera2Lens: (String) -> Unit,
    onRescanCamera2: () -> Unit,
    sensorNames: Map<String, String>,
    onSensorNameChange: (String, String) -> Unit,
    lensNames: Map<String, String>,
    onLensNameChange: (String, String) -> Unit,
    disabledLensKeys: Set<String>,
    onToggleLens: (DetectedLens) -> Unit,
    onOpenEditor: () -> Unit,
    selectedFilter: FilmFilter,
    onSelectedFilter: (FilmFilter) -> Unit,
    filmAdjustments: FilmLookAdjustments,
    onFilmAdjustments: (FilmLookAdjustments) -> Unit,
    saveOriginalToo: Boolean,
    onSaveOriginalToo: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    var showCameraDiagnostics by remember { mutableStateOf(false) }
    var showFilmLookEditor by remember { mutableStateOf(false) }
    var customIntervalText by remember {
        mutableStateOf(String.format(Locale.US, "%.1f", customTimelapseIntervalSec))
    }
    Box(Modifier.fillMaxSize().background(BgBlack).systemBarsPadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("settings", color = TextBright, fontSize = 34.sp, fontWeight = FontWeight.Light)
                Text("DONE  ✕", color = NeonLime, fontSize = 12.sp, modifier = Modifier.clickable { onClose() }.padding(8.dp))
            }
            Text("APPEARANCE", color = TextDim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("accent colour", color = TextBright, fontSize = 26.sp, fontWeight = FontWeight.Light)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                AccentPalette.forEachIndexed { index, colour ->
                    Column(Modifier.weight(1f).clickable { onAccentColor(index) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.fillMaxWidth().height(38.dp).background(colour).border(if (accentColorIndex == index) 3.dp else 1.dp, if (accentColorIndex == index) TextBright else GridLine))
                        Text(if (accentColorIndex == index) "✓" else AccentNames[index].take(1), color = if (accentColorIndex == index) colour else TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(CellSurface)
                    .clickable { showFilmLookEditor = !showFilmLookEditor }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("FILM LOOK EDITOR", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(if (showFilmLookEditor) "TAP TO HIDE FILTER CONTROLS" else "TAP TO SHOW FILTER CONTROLS", color = TextDim, fontSize = 9.sp)
                }
                DiagnosticsVisibilityIcon(visible = showFilmLookEditor)
            }
            AnimatedVisibility(
                visible = showFilmLookEditor,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                FilmLookEditor(selectedFilter, onSelectedFilter, filmAdjustments, onFilmAdjustments)
            }
            SettingsChoiceRow("Save original too", if (saveOriginalToo) "ON" else "OFF", "OFF BY DEFAULT • KEEP AN UNGRADED COPY") { onSaveOriginalToo(!saveOriginalToo) }
            Text("VIDEO QUALITY", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            SettingsChoiceRow("recording resolution", if (is1080p) "1080P" else "720P", "DEFAULT 720P • TAP TO CHANGE") { onResolution(!is1080p) }
            SettingsChoiceRow("Moments export", exportResolution, "720P DEFAULT • AUTO MATCHES SOURCES UP TO 1080P") {
                onMomentsExportResolution(when (exportResolution) { "720P" -> "AUTO"; "AUTO" -> "1080P"; else -> "720P" })
            }
            SettingsChoiceRow("frame rate", "$currentFps FPS", "NEXT AVAILABLE • LOW FPS APPLIED ON EXPORT") { onFps(fpsOptions[(fpsOptions.indexOf(currentFps) + 1) % fpsOptions.size]) }
            Text("The selected FPS is a capture target; CameraX and the selected lens may use the nearest supported range. Below 24 FPS is finalized during export. 48/60/120 FPS require matching camera hardware support.", color = TextDim, fontSize = 10.sp)
            SettingsChoiceRow("default clip length", if (currentClipSec == 0) "FREE" else "${currentClipSec} SEC", "NEXT AVAILABLE") { onClipDuration(clipDurations[(clipDurations.indexOf(currentClipSec) + 1) % clipDurations.size]) }
            Text("TIMELAPSE", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("custom frame interval (seconds)", color = TextBright, fontSize = 13.sp)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(CellSurface).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                BasicTextField(
                    value = customIntervalText,
                    onValueChange = { text ->
                        customIntervalText = text
                        text.toFloatOrNull()?.takeIf { it > 0f && it.isFinite() }?.let { onCustomTimelapseInterval(it.coerceIn(0.1f, 3600f)) }
                    },
                    singleLine = true,
                    textStyle = TextStyle(color = TextBright, fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.width(110.dp)
                )
                Text("SECONDS  •  POSITIVE VALUE", color = TextDim, fontSize = 9.sp)
            }
            Text("Timelapse captures one still frame at each interval and assembles the frames into a 24 FPS video.", color = TextDim, fontSize = 10.sp)
            Text("CAMERA CONTROLS", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            SettingsChoiceRow("EXPOSURE / ISO / FOCUS", "RESET TO AUTO", "CLEAR MANUAL OVERRIDES", onResetExposure)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(CellSurface)
                    .clickable { showCameraDiagnostics = !showCameraDiagnostics }.padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("CAMERA API DIAGNOSTICS", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(if (showCameraDiagnostics) "TAP TO HIDE DIAGNOSTICS" else "TAP TO SHOW DIAGNOSTICS", color = TextDim, fontSize = 9.sp)
                }
                DiagnosticsVisibilityIcon(visible = showCameraDiagnostics)
            }
            if (showCameraDiagnostics) {
                Text("CAMERA API DIAGNOSTICS", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("Independent read-only inventories. Camera1 entries are legacy indices; CameraX entries are the IDs CameraX can bind. Neither diagnostic changes the active camera session.", color = TextDim, fontSize = 10.sp)
                Text("CAMERA1 LEGACY • ${legacyInventory.size} ENTRIES", color = NeonLime, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                if (legacyInventory.isEmpty()) {
                    Text("Camera1 returned no legacy camera indices (or the legacy API is unavailable).", color = TextDim, fontSize = 10.sp)
                } else {
                    legacyInventory.forEach { legacy ->
                        Text("Index ${legacy.index}  •  ${legacy.facing}  •  orientation ${legacy.orientationDegrees}°", color = TextBright, fontSize = 11.sp)
                    }
                }
                Text("CAMERAX AVAILABLE CAMERAS • ${cameraXInventory.size} ENTRIES", color = NeonLime, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                if (cameraXInventory.isEmpty()) {
                    Text("CameraX inventory not available yet, or CameraX reported no bindable cameras.", color = TextDim, fontSize = 10.sp)
                } else {
                    cameraXInventory.forEach { cameraId ->
                        Text("CameraX ID: $cameraId", color = TextBright, fontSize = 11.sp)
                    }
                }
                Text("CAMERAX PHYSICAL CAMERA DIAGNOSTICS • ${cameraXPhysicalInventory.size} ENTRIES", color = NeonLime, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("Read-only physical CameraInfo returned by CameraX 1.4+. No camera is opened and the active preview is not rebound.", color = TextDim, fontSize = 10.sp)
                if (cameraXPhysicalInventory.isEmpty()) {
                    Text("CameraX physical-camera query has not returned results.", color = TextDim, fontSize = 10.sp)
                } else {
                    cameraXPhysicalInventory.forEach { physical ->
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .background(CellSurface).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                if (physical.physicalCameraId == null) "PARENT ${physical.parentCameraId} • NO PHYSICAL CHILDREN RETURNED"
                                else "PHYSICAL ${physical.physicalCameraId} • PARENT ${physical.parentCameraId}",
                                color = TextBright, fontSize = 11.sp, fontWeight = FontWeight.Bold
                            )
                            Text("Logical multi-camera supported: ${physical.logicalMultiCameraSupported} • Facing: ${physical.facing}", color = TextDim, fontSize = 9.sp)
                            Text("Focal lengths: ${physical.focalLengthsMm.takeIf { it.isNotEmpty() }?.joinToString { "${it}mm" } ?: "Not reported"} • Min focus: ${physical.minimumFocusDistance?.toString() ?: "Not reported"}", color = TextDim, fontSize = 9.sp)
                            Text("Pixels: ${physical.pixelWidth?.let { "${it}×${physical.pixelHeight}" } ?: "Not reported"} • Sensor: ${physical.sensorWidthMm?.let { "${it}×${physical.sensorHeightMm} mm" } ?: "Not reported"}", color = TextDim, fontSize = 9.sp)
                        }
                    }
                }
                Text("CAMERA2 DISCOVERY • OPTIONAL ADVANCED FEATURE", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Camera2 discovery is off by default. Enable it only when a standard lens appears to be missing; discovery does not open cameras.",
                    color = TextDim, fontSize = 10.sp
                )
                SettingsChoiceRow(
                    "Camera2 lens discovery",
                    if (camera2DiscoveryEnabled) "ON" else "OFF",
                    "SCAN FOR ADDITIONAL CAMERA MODULES",
                    { onToggleCamera2Discovery(!camera2DiscoveryEnabled) }
                )
                Text("DISCOVERY RESULTS • ${camera2DiscoveryReport.entries.size} ENTRIES", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                if (camera2DiscoveryEnabled) {
                    SettingsChoiceRow(
                        "rescan Camera2 inventory",
                        "${camera2DiscoveryReport.advertisedCameraIds.size} ADVERTISED • ${camera2DiscoveryReport.physicalChildIds.size} PHYSICAL",
                        "RUN READ-ONLY SCAN",
                        onRescanCamera2
                    )
                }
                if (camera2DiscoveryReport.entries.isEmpty()) {
                    Text("No Camera2 characteristics were returned.", color = TextDim, fontSize = 10.sp)
                } else {
                    camera2DiscoveryReport.entries.forEach { entry ->
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .background(CellSurface).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (
                                entry.facing == CameraCharacteristics.LENS_FACING_BACK &&
                                entry.metadataAvailable
                            ) {
                                val lensNameKey = "camera2:${entry.cameraId}"
                                val customLensName = lensNames[lensNameKey].orEmpty()
                                BasicTextField(
                                    value = customLensName,
                                    onValueChange = { onLensNameChange(lensNameKey, it) },
                                    singleLine = true,
                                    textStyle = TextStyle(color = TextBright, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                    decorationBox = { inner ->
                                        if (customLensName.isBlank()) {
                                            Text(
                                                "${camera2LensDisplayLabel(entry)} • ID ${entry.cameraId} • tap to rename",
                                                color = TextDim,
                                                fontSize = 13.sp
                                            )
                                        }
                                        inner()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                Text(
                                    "${entry.discoverySource} • ID ${entry.cameraId}" +
                                        (entry.parentLogicalId?.let { " • PARENT $it" } ?: ""),
                                    color = TextBright, fontSize = 11.sp, fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                "Facing: ${cameraFacingLabel(entry.facing)} • Hardware: ${cameraHardwareLevelLabel(entry.hardwareLevel)} • Metadata: ${if (entry.metadataAvailable) "available" else "unavailable"}",
                                color = TextDim, fontSize = 9.sp
                            )
                            Text(
                                "Focal: ${entry.focalLengthsMm.takeIf { it.isNotEmpty() }?.joinToString { "${it}mm" } ?: "Not reported"} • Min focus: ${entry.minimumFocusDistance?.toString() ?: "Not reported"}",
                                color = TextDim, fontSize = 9.sp
                            )
                            Text(
                                "Sensor: ${entry.sensorWidthMm?.let { "${it}×${entry.sensorHeightMm} mm" } ?: "Not reported"} • Pixels: ${entry.pixelWidth?.let { "${it}×${entry.pixelHeight}" } ?: "Not reported"} • Active: ${entry.activeArrayWidth?.let { "${it}×${entry.activeArrayHeight}" } ?: "Not reported"}",
                                color = TextDim, fontSize = 9.sp
                            )
                            Text(
                                "AF modes: ${entry.autofocusModes.joinToString().ifBlank { "Not reported" }} • Max zoom: ${entry.maxDigitalZoom ?: "Not reported"} • Zoom ratio: ${entry.zoomRatioRange ?: "Not reported"}",
                                color = TextDim, fontSize = 9.sp
                            )
                            Text("Capabilities: ${cameraCapabilityLabels(entry.capabilities)}", color = TextDim, fontSize = 9.sp)
                            Row(Modifier.fillMaxWidth().clickable { onToggleCamera2Id(entry.cameraId) }.padding(top = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Independent control • ID ${entry.cameraId}", color = TextBright, fontSize = 10.sp)
                                Text(if (entry.cameraId in disabledCamera2Ids) "DISABLED" else "ENABLED", color = if (entry.cameraId in disabledCamera2Ids) TextDim else NeonLime, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Text(
                    "CANDIDATE ID PROBES • ${camera2DiscoveryReport.probeAttempts.count { it.accepted }} ACCEPTED / ${camera2DiscoveryReport.probeAttempts.count { !it.accepted }} REJECTED",
                    color = NeonLime, fontSize = 10.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    "A rejected candidate only means CameraService did not return characteristics for that ID; it does not prove the physical sensor is absent.",
                    color = TextDim, fontSize = 9.sp
                )
                camera2DiscoveryReport.probeAttempts.forEach { attempt ->
                    Text(
                        "${if (attempt.accepted) "ACCEPTED" else "REJECTED"} • ID ${attempt.cameraId} • ${attempt.detail}",
                        color = if (attempt.accepted) TextBright else TextDim, fontSize = 9.sp
                    )
                }
                Text("CAMERA HARDWARE INVENTORY", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${hardwareInventory.size} entries reported by Android. Logical camera IDs and physical sensor IDs are shown separately; nothing is filtered by lens type.",
                    color = TextDim, fontSize = 10.sp
                )
                hardwareInventory.forEach { sensor ->
                    val customName = sensorNames[sensor.key].orEmpty()
                    val fallbackName = if (sensor.physicalCameraId == null) "Camera ${sensor.parentCameraId}" else "Physical sensor ${sensor.physicalCameraId}"
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .background(CellSurface).padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BasicTextField(
                            value = customName,
                            onValueChange = { onSensorNameChange(sensor.key, it) },
                            singleLine = true,
                            textStyle = TextStyle(color = TextBright, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                            decorationBox = { inner ->
                                if (customName.isBlank()) Text(fallbackName + " • tap to name", color = TextDim, fontSize = 14.sp)
                                inner()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            if (sensor.physicalCameraId == null) "LOGICAL / OPENABLE CAMERA  •  ID ${sensor.parentCameraId}"
                            else "PHYSICAL SENSOR  •  PARENT ${sensor.parentCameraId}  •  ID ${sensor.physicalCameraId}",
                            color = NeonLime, fontSize = 9.sp, fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Facing: ${cameraFacingLabel(sensor.facing)}  •  Hardware: ${cameraHardwareLevelLabel(sensor.hardwareLevel)}",
                            color = TextDim, fontSize = 9.sp
                        )
                        Text(
                            "Focal: ${sensor.focalLengths.takeIf { it.isNotEmpty() }?.joinToString { "${it}mm" } ?: "Not reported"}  •  Min focus: ${sensor.minimumFocusDistance?.let { "${it} diopters" } ?: "Not reported"}",
                            color = TextDim, fontSize = 9.sp
                        )
                        Text(
                            "Sensor: ${sensor.sensorWidthMm?.let { "${it}mm" } ?: "?"} × ${sensor.sensorHeightMm?.let { "${it}mm" } ?: "?"}  •  Pixels: ${sensor.pixelWidth?.let { "${it}×${sensor.pixelHeight}" } ?: "Not reported"}",
                            color = TextDim, fontSize = 9.sp
                        )
                        Text("Flash: ${sensor.flashAvailable?.toString() ?: "Not reported"}  •  ${sensor.metadataSource}", color = TextDim, fontSize = 9.sp)
                        Text("Capabilities: ${cameraCapabilityLabels(sensor.capabilities)}", color = TextDim, fontSize = 9.sp)
                    }
                }
                Text("CAMERA LENS CONTROLS", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("These are the current viewfinder choices. Tap to hide or restore a choice; the raw hardware inventory above is never filtered.", color = TextDim, fontSize = 10.sp)
                allLenses.forEach { lens ->
                    val key = lensPreferenceKey(lens)
                    val disabled = key in disabledLensKeys
                    val automaticName = if (lens.isFront) "FRONT • ${lens.mmLabel}" else "${lens.subLabel} • ${lens.mmLabel}"
                    val customName = lensNames[key].orEmpty()
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .background(CellSurface).padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        BasicTextField(
                            value = customName,
                            onValueChange = { onLensNameChange(key, it) },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = if (disabled) TextDim else TextBright,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            decorationBox = { inner ->
                                if (customName.isBlank()) {
                                    Text(automaticName + " • tap to name", color = TextDim, fontSize = 13.sp)
                                }
                                inner()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (!disabled && allLenses.count { lensPreferenceKey(it) !in disabledLensKeys } <= 1) return@clickable
                                onToggleLens(lens)
                            }.padding(top = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("ID ${lens.physicalCameraId ?: lens.cameraId}", color = TextDim, fontSize = 9.sp)
                            Text(if (disabled) "HIDDEN" else "VISIBLE", color = if (disabled) TextDim else NeonLime, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (camera2LensControlEntries.isNotEmpty()) {
                    Text("ADDITIONAL CAMERA2 LENSES", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("Enable a discovered lens to add it to the viewfinder lens slider. Macro and depth remain in Advanced discovery only.", color = TextDim, fontSize = 10.sp)
                    camera2LensControlEntries.forEach { entry ->
                        val enabled = entry.cameraId in enabledCamera2Ids
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(CellSurface)
                                .clickable { onToggleCamera2Lens(entry.cameraId) }.padding(13.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("${camera2LensDisplayLabel(entry)} • ID ${entry.cameraId}", color = if (enabled) TextBright else TextDim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("Camera2 additional lens", color = TextDim, fontSize = 9.sp)
                            }
                            Text(if (enabled) "ON" else "OFF",
                                color = if (enabled) NeonLime else TextDim,
                                fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.border(1.dp, if (enabled) NeonLime else GridLine, RoundedCornerShape(5.dp)).padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                }
                Text("Long photo exposures are limited by the selected camera sensor's hardware range, up to 30 seconds.", color = TextDim, fontSize = 11.sp)
    
            }
        }
    }
}

@Composable
fun SettingsChoiceRow(title: String, value: String, hint: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(CellSurface).clickable { onClick() }.padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, color = TextBright, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(hint, color = TextDim, fontSize = 9.sp)
        }
        Text(value, color = NeonLime, fontSize = 19.sp, fontWeight = FontWeight.Light)
    }
}

@Composable
fun DirectRulerSlider(
    activeLabel: String,
    minLabel: String,
    maxLabel: String,
    value: Float,
    detentCount: Int = 24,
    onValueChange: (Float) -> Unit,
    onDoubleTap: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    var lastDetent by remember(detentCount) { mutableIntStateOf((value * detentCount).roundToInt()) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .background(Color(0xFF070708))
            .border(0.5.dp, GridLine)
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { onDoubleTap() })
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val padPx = 20.dp.toPx()
                    val usableW = (size.width - padPx * 2f).coerceAtLeast(1f)

                    fun updateFromX(x: Float) {
                        val norm = ((x - padPx) / usableW).coerceIn(0f, 1f)
                        val detent = (norm * detentCount).roundToInt()
                        val snappedNorm = detent.toFloat() / detentCount.coerceAtLeast(1)
                        if (detent != lastDetent) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            lastDetent = detent
                        }
                        currentOnValueChange(snappedNorm)
                    }

                    down.consume()
                    updateFromX(down.position.x)

                    var pointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId }
                            ?: event.changes.firstOrNull()
                            ?: break
                        if (!change.pressed) break
                        pointerId = change.id
                        change.consume()
                        updateFromX(change.position.x)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val padPx = 20.dp.toPx()
            val trackStart = padPx
            val trackEnd = size.width - padPx
            val trackW = (trackEnd - trackStart).coerceAtLeast(1f)
            val thumbX = trackStart + value.coerceIn(0f, 1f) * trackW
            val centerY = size.height * 0.62f

            val totalTicks = detentCount.coerceAtLeast(1)
            for (i in 0..totalTicks) {
                val tx = trackStart + (i.toFloat() / totalTicks) * trackW
                val isMajor = i % 6 == 0
                val isMid = i % 3 == 0
                val tickH = when {
                    isMajor -> 12.dp.toPx()
                    isMid -> 9.dp.toPx()
                    else -> 6.dp.toPx()
                }
                val passed = tx <= thumbX
                drawLine(
                    color = if (passed) NeonLime.copy(alpha = 0.75f) else Color(0xFF4A4A52),
                    start = Offset(tx, centerY - tickH / 2f),
                    end = Offset(tx, centerY + tickH / 2f),
                    strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx()
                )
            }

            drawLine(
                color = NeonLime,
                start = Offset(trackStart, centerY),
                end = Offset(thumbX, centerY),
                strokeWidth = 1.6.dp.toPx()
            )

            val thumbW = 10.dp.toPx()
            val thumbH = 20.dp.toPx()
            drawRoundRect(
                color = NeonLime,
                topLeft = Offset(thumbX - thumbW / 2f, centerY - thumbH / 2f),
                size = androidx.compose.ui.geometry.Size(thumbW, thumbH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            drawLine(
                color = Color.Black,
                start = Offset(thumbX, centerY - 7.dp.toPx()),
                end = Offset(thumbX, centerY + 7.dp.toPx()),
                strokeWidth = 1.8.dp.toPx()
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = minLabel, color = TextDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text(text = activeLabel, color = NeonLime, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(text = maxLabel, color = TextDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun VueVlogEditorScreen(
    clips: List<RecordedClip>,
    isExporting: Boolean,
    onReorder: (Int, Int) -> Unit,
    onDeleteClip: (Int) -> Unit,
    onTrimClip: (Int, Long, Long) -> Unit,
    onClose: () -> Unit,
    onExport: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    var selectedIndex by remember(clips.size) { mutableIntStateOf(0) }
    var activeTool by remember { mutableStateOf("CLIPS") }
    var trimStart by remember { mutableLongStateOf(0L) }
    var trimEnd by remember { mutableLongStateOf(0L) }
    var dragHandle by remember { mutableIntStateOf(0) }
    val selected = clips.getOrNull(selectedIndex)
    val durationMs = selected?.let { (it.durationSec * 1000f).toLong().coerceAtLeast(1L) } ?: 1L
    val effectiveEnd = selected?.let { if (it.trimEndMs < 0L) durationMs else it.trimEndMs.coerceIn(1L, durationMs) } ?: 1L

    LaunchedEffect(selected?.id, selected?.trimStartMs, selected?.trimEndMs) {
        if (selected != null) {
            trimStart = selected.trimStartMs.coerceIn(0L, durationMs - 1L)
            trimEnd = effectiveEnd
        }
    }

    val filmstrip by produceState<List<Bitmap?>>(initialValue = emptyList(), selected?.file) {
        val file = selected?.file
        value = if (file == null) emptyList() else withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                val durationUs = durationMs * 1000L
                (0 until 7).map { index ->
                    retriever.getFrameAtTime((durationUs * index / 6L).coerceIn(0L, durationUs), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            } catch (_: Exception) {
                listOf(selected?.thumbnail, selected?.thumbnail, selected?.thumbnail, selected?.thumbnail, selected?.thumbnail, selected?.thumbnail, selected?.thumbnail)
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(BgBlack)) {
        Row(
            Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("← CAM", color = TextBright, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.clickable(enabled = !isExporting) { onClose() }.padding(vertical = 10.dp))
            Text("${clips.size} CLIPS", color = TextDim, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Box(
                Modifier.clip(RoundedCornerShape(5.dp))
                    .background(if (clips.isNotEmpty() && !isExporting) NeonLime else CellSurface)
                    .clickable(enabled = clips.isNotEmpty() && !isExporting) { onExport() }
                    .padding(horizontal = 15.dp, vertical = 9.dp)
            ) {
                Text(if (isExporting) "EXPORTING…" else "EXPORT", color = if (clips.isNotEmpty() && !isExporting) Color.Black else TextDim,
                    fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }

        Box(
            Modifier.weight(1f).fillMaxWidth().background(Color(0xFF080809))
                .pointerInput(Unit) {
                    var totalDx = 0f
                    detectDragGestures(
                        onDragStart = { totalDx = 0f },
                        onDrag = { change, amount -> totalDx += amount.x; change.consume() },
                        onDragEnd = { if (totalDx > 88.dp.toPx()) onClose() }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            if (selected == null) {
                Text("NO CLIPS YET", color = TextDim, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            } else {
                GalleryVideoPlayer(
                    context,
                    GalleryMedia(Uri.fromFile(selected.file), "video/mp4", selected.file.name, 0L, durationMs)
                )
            }
        }

        if (activeTool == "TRIM" && selected != null) {
            Column(Modifier.fillMaxWidth().background(Color(0xFF111114)).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("TRIM", color = TextBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        Text("✕", color = TextBright, fontSize = 20.sp, modifier = Modifier.clickable {
                            trimStart = selected.trimStartMs.coerceAtLeast(0L)
                            trimEnd = effectiveEnd
                            activeTool = "CLIPS"
                        }.padding(horizontal = 4.dp))
                        Text("✓", color = NeonLime, fontSize = 20.sp, modifier = Modifier.clickable {
                            val minimumSpan = 500L.coerceAtMost(durationMs)
                            val safeStart = trimStart.coerceIn(0L, (durationMs - minimumSpan).coerceAtLeast(0L))
                            val safeEnd = trimEnd.coerceIn((safeStart + minimumSpan).coerceAtMost(durationMs), durationMs)
                            onTrimClip(selectedIndex, safeStart, safeEnd)
                            activeTool = "CLIPS"
                        }.padding(horizontal = 4.dp))
                    }
                }
                val latestTrimStart by rememberUpdatedState(trimStart)
                val latestTrimEnd by rememberUpdatedState(trimEnd)
                Box(
                    Modifier.fillMaxWidth().height(78.dp).clip(RoundedCornerShape(5.dp)).background(CellSurface)
                        .pointerInput(selected.id, durationMs) {
                            detectDragGestures(
                                onDragStart = { point ->
                                    val sx = latestTrimStart.toFloat() / durationMs * size.width
                                    val ex = latestTrimEnd.toFloat() / durationMs * size.width
                                    dragHandle = if (kotlin.math.abs(point.x - sx) <= kotlin.math.abs(point.x - ex)) 1 else 2
                                },
                                onDrag = { change, _ ->
                                    val position = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    val value = (position * durationMs).toLong()
                                    if (dragHandle == 1) trimStart = value.coerceIn(0L, (latestTrimEnd - 500L).coerceAtLeast(0L))
                                    else trimEnd = value.coerceIn((latestTrimStart + 500L).coerceAtMost(durationMs), durationMs)
                                    change.consume()
                                }
                            )
                        }
                ) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        filmstrip.forEach { frame ->
                            Box(Modifier.weight(1f).fillMaxHeight().background(CellSurface)) {
                                if (frame != null) Image(frame.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                    Canvas(Modifier.fillMaxSize()) {
                        val sx = trimStart.toFloat() / durationMs * size.width
                        val ex = trimEnd.toFloat() / durationMs * size.width
                        drawRect(Color.Black.copy(alpha = 0.48f), Offset.Zero, androidx.compose.ui.geometry.Size(sx, size.height.toFloat()))
                        drawRect(Color.Black.copy(alpha = 0.48f), Offset(ex, 0f), androidx.compose.ui.geometry.Size(size.width.toFloat() - ex, size.height.toFloat()))
                        drawLine(NeonLime, Offset(sx, 0f), Offset(sx, size.height), 4.dp.toPx())
                        drawLine(NeonLime, Offset(ex, 0f), Offset(ex, size.height), 4.dp.toPx())
                        drawLine(Color.White, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 1.dp.toPx())
                        drawCircle(NeonLime, 7.dp.toPx(), Offset(sx, size.height / 2f))
                        drawCircle(NeonLime, 7.dp.toPx(), Offset(ex, size.height / 2f))
                    }
                }
                Canvas(Modifier.fillMaxWidth().height(16.dp)) {
                    val seconds = (durationMs / 1000L).coerceAtLeast(1L)
                    val count = seconds.coerceAtMost(30L).toInt()
                    for (i in 0..count) {
                        val x = size.width * i / count.coerceAtLeast(1)
                        val major = i % 5 == 0
                        drawLine(TextDim, Offset(x, 0f), Offset(x, if (major) 12.dp.toPx() else 6.dp.toPx()), 1.dp.toPx())
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("IN  ${String.format(Locale.US, "%.1f", trimStart / 1000f)}s", color = NeonLime, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("OUT  ${String.format(Locale.US, "%.1f", trimEnd / 1000f)}s", color = NeonLime, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Text("Drag either handle to set the cut. Original clip stays unchanged.", color = TextDim, fontSize = 9.sp)
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                listOf("CLIPS", "TRIM", "FILTER", "MUSIC", "SPEED").forEach { tool ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            activeTool = tool
                            if (tool == "TRIM" && selected != null) {
                                trimStart = selected.trimStartMs.coerceAtLeast(0L)
                                trimEnd = effectiveEnd
                            }
                        }.padding(horizontal = 5.dp, vertical = 6.dp)) {
                        Text(tool, color = if (activeTool == tool) NeonLime else TextDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        if (activeTool == tool) Spacer(Modifier.padding(top = 4.dp).width(18.dp).height(2.dp).background(NeonLime))
                    }
                }
            }
            Text(
                when (activeTool) {
                    "FILTER" -> "FILTERS COMING LATER"
                    "MUSIC" -> "MUSIC TOOLS COMING LATER"
                    "SPEED" -> "SPEED CONTROL COMING LATER"
                    else -> "PLAYBACK"
                },
                color = TextDim, fontSize = 8.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp)
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth().height(132.dp).padding(bottom = 8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(clips, key = { _, clip -> clip.id }) { index, clip ->
                    Box(
                        Modifier.width(78.dp).height(112.dp).clip(RoundedCornerShape(5.dp))
                            .border(if (selectedIndex == index) 2.dp else 1.dp, if (selectedIndex == index) NeonLime else GridLine)
                            .background(CellSurface)
                            .clickable { selectedIndex = index; activeTool = "CLIPS" }
                            .pointerInput(clips.size, index) {
                                detectDragGestures(
                                    onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        if (amount.x > 22.dp.toPx() && index < clips.lastIndex) onReorder(index, index + 1)
                                        else if (amount.x < -22.dp.toPx() && index > 0) onReorder(index, index - 1)
                                    }
                                )
                            }
                    ) {
                        if (clip.thumbnail != null) Image(clip.thumbnail.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        Text("${index + 1}", color = TextBright, fontSize = 10.sp, modifier = Modifier.align(Alignment.TopStart).background(Color.Black.copy(alpha = 0.7f)).padding(4.dp))
                        Text("×", color = RecRed, fontSize = 18.sp, modifier = Modifier.align(Alignment.TopEnd).clickable {
                            onDeleteClip(index)
                            if (selectedIndex >= clips.size - 1) selectedIndex = (clips.size - 2).coerceAtLeast(0)
                        }.padding(horizontal = 6.dp, vertical = 2.dp))
                        Text(String.format(Locale.US, "%.1fs", clip.durationSec), color = TextBright, fontSize = 9.sp,
                            modifier = Modifier.align(Alignment.BottomEnd).background(Color.Black.copy(alpha = 0.75f)).padding(4.dp))
                    }
                }
            }
        }
    }
}

fun formatEvFraction(evNorm: Float): String {
    val fifths = ((evNorm - 0.5f) * 10f).roundToInt()
    return when {
        fifths == 0 -> "0"
        fifths > 0 -> "+$fifths/5"
        else -> "$fifths/5"
    }
}

fun extractClipMetadata(file: File): Pair<Float, Bitmap?> {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.absolutePath)
        val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val thumb = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        Pair((durMs / 1000f).coerceAtLeast(0.1f), thumb)
    } catch (_: Exception) {
        Pair(1.0f, null)
    } finally {
        try {
            retriever.release()
        } catch (_: Exception) {
        }
    }
}

@OptIn(UnstableApi::class)
fun exportStitchedClips(
    context: Context,
    clips: List<RecordedClip>,
    onComplete: (Boolean, String) -> Unit
) {
    if (clips.isEmpty()) return

    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())
    val fileName = "VWFNDR_VUE_$timestamp.mp4"
    val tempExport = File(context.cacheDir, fileName)

    val use1080 = clips.first().is1080p
    val targetW = if (use1080) 1080 else 720
    val targetH = if (use1080) 1920 else 1280

    val editedItems = clips.map { clip ->
        val effects = mutableListOf<Effect>()
        if (clip.targetFps < 24) {
            effects.add(FrameDropEffect.createDefaultFrameDropEffect(clip.targetFps.toFloat()))
        }
        effects.add(
            Presentation.createForWidthAndHeight(
                targetW,
                targetH,
                Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            )
        )
        val sourceDurationMs = (clip.durationSec * 1000f).toLong().coerceAtLeast(1L)
        val trimStartMs = clip.trimStartMs.coerceIn(0L, sourceDurationMs - 1L)
        val trimEndMs = (if (clip.trimEndMs < 0L) sourceDurationMs else clip.trimEndMs)
            .coerceIn(trimStartMs + 1L, sourceDurationMs)
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.fromFile(clip.file))
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(trimStartMs)
                    .setEndPositionMs(trimEndMs)
                    .build()
            )
            .build()
        EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(emptyList(), effects))
            .build()
    }

    val sequence = EditedMediaItemSequence(editedItems)
    val composition = Composition.Builder(listOf(sequence)).build()

    val transformer = Transformer.Builder(context)
        .addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                val saved = saveVideoToGallery(context, tempExport, fileName)
                tempExport.delete()
                onComplete(saved, if (saved) "Saved to Movies/VWFNDR/$fileName" else "Export save failed")
            }

            override fun onError(
                composition: Composition,
                exportResult: ExportResult,
                exportException: ExportException
            ) {
                tempExport.delete()
                onComplete(false, "Stitch error: ${exportException.message}")
            }
        })
        .build()

    transformer.start(composition, tempExport.absolutePath)
}

fun saveVideoToGallery(context: Context, sourceFile: File, displayName: String): Boolean {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/VWFNDR")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "VWFNDR"
            )
            if (!dir.exists()) dir.mkdirs()
            val dest = File(dir, displayName)
            sourceFile.copyTo(dest, overwrite = true)
            true
        }
    } catch (_: Exception) {
        false
    }
}
@Composable
private fun DiagnosticsVisibilityIcon(visible: Boolean) {
    Canvas(Modifier.size(width = 28.dp, height = 22.dp)) {
        val eye = Path().apply {
            moveTo(size.width * 0.08f, size.height * 0.5f)
            cubicTo(size.width * 0.25f, size.height * 0.12f, size.width * 0.75f, size.height * 0.12f, size.width * 0.92f, size.height * 0.5f)
            cubicTo(size.width * 0.75f, size.height * 0.88f, size.width * 0.25f, size.height * 0.88f, size.width * 0.08f, size.height * 0.5f)
            close()
        }
        drawPath(eye, color = if (visible) NeonLime else TextDim, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6.dp.toPx()))
        drawCircle(color = if (visible) NeonLime else TextDim, radius = 3.dp.toPx(), center = Offset(size.width * 0.5f, size.height * 0.5f))
        if (!visible) {
            drawLine(color = TextDim, start = Offset(size.width * 0.18f, size.height * 0.88f), end = Offset(size.width * 0.82f, size.height * 0.12f), strokeWidth = 1.8.dp.toPx())
        }
    }
}
