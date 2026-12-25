package com.izzy.cam

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.RgbMatrix
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

enum class VideoFilter(
    val label: String,
    val previewMatrix: FloatArray?,
    val glMatrix: FloatArray?
) {
    CLEAN("CLEAN", null, null),
    NOIR(
        "NOIR",
        floatArrayOf(
            0.35f, 0.35f, 0.35f, 0f, -10f,
            0.35f, 0.35f, 0.35f, 0f, -10f,
            0.35f, 0.35f, 0.35f, 0f, -10f,
            0f,    0f,    0f,    1f, 0f
        ),
        floatArrayOf(
            0.35f, 0.35f, 0.35f, 0f,
            0.35f, 0.35f, 0.35f, 0f,
            0.35f, 0.35f, 0.35f, 0f,
            0f,    0f,    0f,    1f
        )
    ),
    WARM16(
        "16MM",
        floatArrayOf(
            1.14f, 0.06f, 0f,    0f, 12f,
            0.03f, 1.04f, 0f,    0f, 6f,
            0f,    0f,    0.80f, 0f, -4f,
            0f,    0f,    0f,    1f, 0f
        ),
        floatArrayOf(
            1.14f, 0.03f, 0f,    0f,
            0.06f, 1.04f, 0f,    0f,
            0f,    0f,    0.80f, 0f,
            0.04f, 0.02f, -0.02f, 1f
        )
    ),
    CINE(
        "CINE",
        floatArrayOf(
            1.08f, 0.04f, -0.05f, 0f, 6f,
            0f,    1.02f, 0.04f,  0f, 2f,
            -0.06f, 0.08f, 1.12f, 0f, 8f,
            0f,    0f,    0f,     1f, 0f
        ),
        floatArrayOf(
            1.08f, 0f,    -0.06f, 0f,
            0.04f, 1.02f, 0.08f,  0f,
            -0.05f, 0.04f, 1.12f, 0f,
            0.02f, 0.01f, 0.03f,  1f
        )
    ),
    FLAT(
        "LOG",
        floatArrayOf(
            0.84f, 0.06f, 0.06f, 0f, 18f,
            0.06f, 0.84f, 0.06f, 0f, 18f,
            0.06f, 0.06f, 0.84f, 0f, 18f,
            0f,    0f,    0f,    1f, 0f
        ),
        floatArrayOf(
            0.84f, 0.06f, 0.06f, 0f,
            0.06f, 0.84f, 0.06f, 0f,
            0.06f, 0.06f, 0.84f, 0f,
            0.07f, 0.07f, 0.07f, 1f
        )
    )
}

enum class DialParam(val label: String) {
    SHUTTER("SPEED"),
    ISO("ISO"),
    EV("EV"),
    FOCUS("FOCUS"),
    ZOOM("ZOOM"),
    CLIP_LEN("CLIP")
}

enum class TileType(val defaultSpan: Int) {
    LENS(1),
    SPEED(1),
    ISO(1),
    EV(1),
    FOCUS(1),
    LOOK(1),
    CLIP(1),
    ZOOM(1),
    DIAL(2),
    SHUTTER(2)
}

data class TileConfig(
    val type: TileType,
    val span: Int
)

enum class AppScreen {
    CAMERA,
    EDITOR,
    SETTINGS
}

data class RecordedClip(
    val file: File,
    val durationMs: Long,
    val filter: VideoFilter
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
                    CameraPermissionWrapper()
                }
            }
        }
    }
}

@Composable
fun CameraPermissionWrapper() {
    val context = LocalContext.current
    var hasPermissions by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        hasPermissions = perms.values.all { it }
    }

    LaunchedEffect(Unit) {
        if (!hasPermissions) {
            launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    if (hasPermissions) {
        IzzyAppRoot()
    } else {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Button(
                onClick = {
                    launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFCCFF00), contentColor = Color.Black)
            ) {
                Text("Enable Camera & Microphone", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalCamera2Interop::class)
@SuppressLint("MissingPermission")
@Composable
fun IzzyAppRoot() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentScreen by remember { mutableStateOf(AppScreen.CAMERA) }
    var isEditingTiles by remember { mutableStateOf(false) }

    // App Settings
    var showRuleOfThirds by remember { mutableStateOf(true) }
    var useFhdQuality by remember { mutableStateOf(true) }
    var recordAudioEnabled by remember { mutableStateOf(true) }
    var clearAfterExport by remember { mutableStateOf(false) }

    // Customizable Windows Phone Style Tiles (4 columns per row)
    val tiles = remember {
        mutableStateListOf(
            TileConfig(TileType.LENS, 1),
            TileConfig(TileType.SPEED, 1),
            TileConfig(TileType.ISO, 1),
            TileConfig(TileType.EV, 1),
            TileConfig(TileType.FOCUS, 1),
            TileConfig(TileType.LOOK, 1),
            TileConfig(TileType.CLIP, 1),
            TileConfig(TileType.ZOOM, 1),
            TileConfig(TileType.DIAL, 2),
            TileConfig(TileType.SHUTTER, 2)
        )
    }

    var activeDialParam by remember { mutableStateOf(DialParam.EV) }

    // Direct Toggle Parameters: LENS & LOOK
    val lensOptions = listOf(
        "14MM" to 0.6f,
        "25MM" to 1.0f,
        "50MM" to 2.0f,
        "SELF" to -1.0f
    )
    var lensIndex by remember { mutableIntStateOf(1) }
    val useFrontCamera = lensOptions[lensIndex].second < 0f

    val filterList = VideoFilter.entries
    var filterIndex by remember { mutableIntStateOf(0) }
    val selectedFilter = filterList[filterIndex]

    // Slider-Mapped Parameters: SPEED, ISO, EV, FOCUS, ZOOM, CLIP
    val shutterOptions = listOf(
        "AUTO" to null,
        "15" to 66_666_666L,
        "30" to 33_333_333L,
        "50" to 20_000_000L,
        "60" to 16_666_666L,
        "120" to 8_333_333L,
        "250" to 4_000_000L
    )
    var shutterIndex by remember { mutableIntStateOf(0) }

    val isoOptions = listOf(
        "AUTO" to null,
        "100" to 100,
        "200" to 200,
        "400" to 400,
        "800" to 800,
        "1600" to 1600,
        "3200" to 3200
    )
    var isoIndex by remember { mutableIntStateOf(0) }

    var evIndex by remember { mutableIntStateOf(0) }
    var focusNorm by remember { mutableFloatStateOf(0f) }
    var zoomRatio by remember { mutableFloatStateOf(1.0f) }

    // Clip Durations (0L = FREE / Manual stop only)
    val clipDurations = listOf(
        1500L to "1.5S",
        3000L to "3.0S",
        5000L to "5.0S",
        8000L to "8.0S",
        0L to "FREE"
    )
    var durationIndex by remember { mutableIntStateOf(1) }
    val selectedDurationMs = clipDurations[durationIndex].first

    // Recording & Clips State
    var isRecording by remember { mutableStateOf(false) }
    var currentProgress by remember { mutableFloatStateOf(0f) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var lastRecordedActualMs by remember { mutableLongStateOf(0L) }
    val recordedClips = remember { mutableStateListOf<RecordedClip>() }
    var isExporting by remember { mutableStateOf(false) }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    LaunchedEffect(selectedFilter) {
        val matrix = selectedFilter.previewMatrix
        if (matrix != null) {
            val paint = Paint().apply {
                colorFilter = ColorMatrixColorFilter(matrix)
            }
            previewView.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
        } else {
            previewView.setLayerType(View.LAYER_TYPE_NONE, null)
        }
    }

    // Bind CameraX
    LaunchedEffect(useFrontCamera, useFhdQuality, currentScreen) {
        if (currentScreen != AppScreen.CAMERA) return@LaunchedEffect
        val cameraProvider = ProcessCameraProvider.getInstance(context).get()
        cameraProvider.unbindAll()

        if (useFrontCamera) {
            shutterIndex = 0
            isoIndex = 0
            zoomRatio = 1.0f
            focusNorm = 0f
        }

        val preview = Preview.Builder().build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
        }

        val qualitySelector = if (useFrontCamera || !useFhdQuality) {
            QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))
        } else {
            QualitySelector.from(Quality.FHD, FallbackStrategy.lowerQualityOrHigherThan(Quality.HD))
        }

        val recorder = Recorder.Builder()
            .setQualitySelector(qualitySelector)
            .build()
        val vc = VideoCapture.withOutput(recorder)
        videoCapture = vc

        val selector = if (useFrontCamera) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }

        camera = cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, vc)
        if (!useFrontCamera) {
            val targetZoom = lensOptions[lensIndex].second
            if (targetZoom > 0f) zoomRatio = targetZoom
        }
    }

    // Apply Zoom (works live during recording)
    LaunchedEffect(zoomRatio, camera) {
        val cam = camera ?: return@LaunchedEffect
        val zoomState = cam.cameraInfo.zoomState.value
        val minZ = zoomState?.minZoomRatio ?: 1.0f
        val maxZ = zoomState?.maxZoomRatio ?: 4.0f
        cam.cameraControl.setZoomRatio(zoomRatio.coerceIn(minZ, maxZ))
    }

    // Apply EV Exposure Compensation (works live during recording)
    LaunchedEffect(evIndex, camera) {
        val cam = camera ?: return@LaunchedEffect
        val range = cam.cameraInfo.exposureState.exposureCompensationRange
        if (range.upper > range.lower) {
            val clamped = evIndex.coerceIn(range.lower, range.upper)
            cam.cameraControl.setExposureCompensationIndex(clamped)
        }
    }

    // Apply Camera2 Manual Shutter, ISO, and Focus (works live during recording)
    LaunchedEffect(shutterIndex, isoIndex, focusNorm, useFrontCamera, camera) {
        val cam = camera ?: return@LaunchedEffect
        val c2Control = Camera2CameraControl.from(cam.cameraControl)
        val builder = CaptureRequestOptions.Builder()

        val shutterNs = if (useFrontCamera) null else shutterOptions[shutterIndex].second
        val isoVal = if (useFrontCamera) null else isoOptions[isoIndex].second

        if (shutterNs == null && isoVal == null) {
            builder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AE_MODE,
                CaptureRequest.CONTROL_AE_MODE_ON
            )
        } else {
            builder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AE_MODE,
                CaptureRequest.CONTROL_AE_MODE_OFF
            )
            builder.setCaptureRequestOption(
                CaptureRequest.SENSOR_EXPOSURE_TIME,
                shutterNs ?: 16_666_666L
            )
            builder.setCaptureRequestOption(
                CaptureRequest.SENSOR_SENSITIVITY,
                isoVal ?: 400
            )
        }

        if (useFrontCamera || focusNorm <= 0.01f) {
            builder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AF_MODE,
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
            )
        } else {
            builder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AF_MODE,
                CaptureRequest.CONTROL_AF_MODE_OFF
            )
            builder.setCaptureRequestOption(
                CaptureRequest.LENS_FOCUS_DISTANCE,
                focusNorm * 10f
            )
        }

        c2Control.setCaptureRequestOptions(builder.build())
    }

    // Recording Timer Loop (Supports both auto-stop duration and manual stop anytime)
    LaunchedEffect(isRecording) {
        if (isRecording) {
            val startTime = System.currentTimeMillis()
            while (isRecording) {
                val elapsed = System.currentTimeMillis() - startTime
                elapsedMs = elapsed
                lastRecordedActualMs = elapsed.coerceAtLeast(250L)

                if (selectedDurationMs > 0L) {
                    currentProgress = (elapsed.toFloat() / selectedDurationMs).coerceIn(0f, 1f)
                    if (elapsed >= selectedDurationMs) {
                        lastRecordedActualMs = selectedDurationMs
                        activeRecording?.stop()
                        isRecording = false
                        currentProgress = 0f
                        elapsedMs = 0L
                        break
                    }
                } else {
                    // FREE mode: pulse progress bar gently while waiting for manual stop
                    currentProgress = ((elapsed % 2000L) / 2000f).coerceIn(0.15f, 1f)
                }
                delay(16)
            }
        }
    }

    when (currentScreen) {
        AppScreen.EDITOR -> {
            GalleryTimelineEditorScreen(
                clips = recordedClips,
                isExporting = isExporting,
                onBack = { currentScreen = AppScreen.CAMERA },
                onExport = { isExporting = true }
            )
        }
        AppScreen.SETTINGS -> {
            SettingsScreen(
                showRuleOfThirds = showRuleOfThirds,
                onToggleGrid = { showRuleOfThirds = it },
                useFhdQuality = useFhdQuality,
                onToggleFhd = { useFhdQuality = it },
                recordAudioEnabled = recordAudioEnabled,
                onToggleAudio = { recordAudioEnabled = it },
                clearAfterExport = clearAfterExport,
                onToggleClearAfter = { clearAfterExport = it },
                clipCount = recordedClips.size,
                onClearAllClips = {
                    recordedClips.forEach { it.file.delete() }
                    recordedClips.clear()
                    Toast.makeText(context, "All draft clips deleted", Toast.LENGTH_SHORT).show()
                },
                onBack = { currentScreen = AppScreen.CAMERA }
            )
        }
        AppScreen.CAMERA -> {
            val shutterScale by animateFloatAsState(if (isRecording) 0.94f else 1.0f, label = "shutterScale")
            val limeAccent = Color(0xFFCCFF00)
            val gridBorderColor = Color.White.copy(alpha = 0.16f)

            val evText = when {
                evIndex > 0 -> "+$evIndex"
                evIndex < 0 -> "$evIndex"
                else -> "0.0"
            }
            val focusText = if (focusNorm <= 0.01f) "AUTO" else "${(focusNorm * 100).roundToInt()}%"

            val (dialNormalized, dialReadout) = when (activeDialParam) {
                DialParam.SHUTTER -> (shutterIndex.toFloat() / (shutterOptions.size - 1)) to shutterOptions[shutterIndex].first
                DialParam.ISO -> (isoIndex.toFloat() / (isoOptions.size - 1)) to isoOptions[isoIndex].first
                DialParam.EV -> ((evIndex + 6).toFloat() / 12f).coerceIn(0f, 1f) to "EV $evText"
                DialParam.FOCUS -> focusNorm to "MF $focusText"
                DialParam.ZOOM -> ((zoomRatio - 0.6f) / (5.0f - 0.6f)).coerceIn(0f, 1f) to "${String.format("%.1f", zoomRatio)}×"
                DialParam.CLIP_LEN -> (durationIndex.toFloat() / (clipDurations.size - 1)) to clipDurations[durationIndex].second
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // 1. PLAIN, BORDERLESS VIEWFINDER
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (showRuleOfThirds) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val thirdW = size.width / 3f
                            val thirdH = size.height / 3f
                            val guideColor = Color.White.copy(alpha = 0.22f)
                            drawLine(guideColor, Offset(thirdW, 0f), Offset(thirdW, size.height), 1.dp.toPx())
                            drawLine(guideColor, Offset(thirdW * 2, 0f), Offset(thirdW * 2, size.height), 1.dp.toPx())
                            drawLine(guideColor, Offset(0f, thirdH), Offset(size.width, thirdH), 1.dp.toPx())
                            drawLine(guideColor, Offset(0f, thirdH * 2), Offset(size.width, thirdH * 2), 1.dp.toPx())
                        }
                    }

                    // Top Bar: Segmented Progress + Settings + Tile Edit + Gallery
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            recordedClips.forEach { _ ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .background(Color.White)
                                )
                            }
                            if (isRecording || recordedClips.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .background(Color.White.copy(alpha = 0.25f))
                                ) {
                                    if (isRecording) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(currentProgress)
                                                .fillMaxHeight()
                                                .background(Color(0xFFFF3B30))
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                // Settings Button
                                Box(
                                    modifier = Modifier
                                        .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                                        .clickable(enabled = !isRecording) { currentScreen = AppScreen.SETTINGS }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text("⚙", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }

                                // Customize Windows Phone Tiles Toggle
                                Box(
                                    modifier = Modifier
                                        .background(
                                            if (isEditingTiles) limeAccent else Color.Black.copy(alpha = 0.65f),
                                            RoundedCornerShape(4.dp)
                                        )
                                        .clickable(enabled = !isRecording) { isEditingTiles = !isEditingTiles }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (isEditingTiles) "DONE" else "TILES",
                                        color = if (isEditingTiles) Color.Black else Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }

                            val totalSec = (recordedClips.sumOf { it.durationMs } + (if (isRecording) elapsedMs else 0L)) / 1000.0
                            Text(
                                text = if (isRecording) "REC ${String.format("%.1fs", totalSec)} (TAP ■ TO STOP)"
                                else "${recordedClips.size} CLIPS • ${String.format("%.1fs", totalSec)}",
                                color = if (isRecording) Color(0xFFFF3B30) else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )

                            // Gallery / Editor Button
                            Box(
                                modifier = Modifier
                                    .background(
                                        if (recordedClips.isNotEmpty()) limeAccent else Color.Black.copy(alpha = 0.65f),
                                        RoundedCornerShape(4.dp)
                                    )
                                    .clickable(enabled = !isRecording && !isExporting) {
                                        currentScreen = AppScreen.EDITOR
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (recordedClips.isNotEmpty()) "EDIT (${recordedClips.size})" else "GALLERY",
                                    color = if (recordedClips.isNotEmpty()) Color.Black else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }

                // 2. ADJUSTABLE WINDOWS PHONE STYLE TILE DECK
                val rows = buildTileRows(tiles, maxCols = 4)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                ) {
                    rows.forEach { rowTiles ->
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(gridBorderColor))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            rowTiles.forEachIndexed { colIdx, tile ->
                                val globalIdx = tiles.indexOf(tile)
                                Box(
                                    modifier = Modifier
                                        .weight(tile.span.toFloat())
                                        .fillMaxHeight()
                                ) {
                                    when (tile.type) {
                                        TileType.LENS -> {
                                            ProGridCell(
                                                label = "LENS",
                                                value = lensOptions[lensIndex].first,
                                                subLabel = "TAP TO SWITCH",
                                                isActive = true,
                                                onClick = {
                                                    if (!isRecording) {
                                                        lensIndex = (lensIndex + 1) % lensOptions.size
                                                    }
                                                }
                                            )
                                        }
                                        TileType.LOOK -> {
                                            ProGridCell(
                                                label = "LOOK",
                                                value = selectedFilter.label,
                                                subLabel = "TAP TO SWITCH",
                                                isActive = selectedFilter != VideoFilter.CLEAN,
                                                onClick = {
                                                    filterIndex = (filterIndex + 1) % filterList.size
                                                }
                                            )
                                        }
                                        TileType.SPEED -> {
                                            ProGridCell(
                                                label = "SPEED",
                                                value = shutterOptions[shutterIndex].first,
                                                isActive = activeDialParam == DialParam.SHUTTER,
                                                onClick = { activeDialParam = DialParam.SHUTTER }
                                            )
                                        }
                                        TileType.ISO -> {
                                            ProGridCell(
                                                label = "ISO",
                                                value = isoOptions[isoIndex].first,
                                                isActive = activeDialParam == DialParam.ISO,
                                                onClick = { activeDialParam = DialParam.ISO }
                                            )
                                        }
                                        TileType.EV -> {
                                            ProGridCell(
                                                label = "EV",
                                                value = evText,
                                                isActive = activeDialParam == DialParam.EV,
                                                onClick = { activeDialParam = DialParam.EV }
                                            )
                                        }
                                        TileType.FOCUS -> {
                                            ProGridCell(
                                                label = "FOCUS",
                                                value = focusText,
                                                isActive = activeDialParam == DialParam.FOCUS,
                                                onClick = { activeDialParam = DialParam.FOCUS }
                                            )
                                        }
                                        TileType.ZOOM -> {
                                            ProGridCell(
                                                label = "ZOOM",
                                                value = "${String.format("%.1f", zoomRatio)}×",
                                                isActive = activeDialParam == DialParam.ZOOM,
                                                onClick = { activeDialParam = DialParam.ZOOM }
                                            )
                                        }
                                        TileType.CLIP -> {
                                            ProGridCell(
                                                label = "CLIP",
                                                value = clipDurations[durationIndex].second,
                                                isActive = activeDialParam == DialParam.CLIP_LEN,
                                                onClick = { activeDialParam = DialParam.CLIP_LEN }
                                            )
                                        }
                                        TileType.DIAL -> {
                                            // Slider stays active even while recording!
                                            ProgrammableCellDial(
                                                paramKey = activeDialParam,
                                                paramLabel = activeDialParam.label,
                                                normalizedValue = dialNormalized,
                                                readout = dialReadout,
                                                accentColor = limeAccent,
                                                enabled = !isEditingTiles,
                                                onValueChange = { newNorm ->
                                                    when (activeDialParam) {
                                                        DialParam.SHUTTER -> {
                                                            shutterIndex = (newNorm * (shutterOptions.size - 1)).roundToInt()
                                                                .coerceIn(0, shutterOptions.size - 1)
                                                        }
                                                        DialParam.ISO -> {
                                                            isoIndex = (newNorm * (isoOptions.size - 1)).roundToInt()
                                                                .coerceIn(0, isoOptions.size - 1)
                                                        }
                                                        DialParam.EV -> {
                                                            evIndex = ((newNorm * 12f) - 6f).roundToInt().coerceIn(-6, 6)
                                                        }
                                                        DialParam.FOCUS -> {
                                                            focusNorm = if (newNorm < 0.04f) 0f else newNorm.coerceIn(0f, 1f)
                                                        }
                                                        DialParam.ZOOM -> {
                                                            zoomRatio = (0.6f + newNorm * (5.0f - 0.6f)).coerceIn(0.6f, 5.0f)
                                                        }
                                                        DialParam.CLIP_LEN -> {
                                                            durationIndex = (newNorm * (clipDurations.size - 1)).roundToInt()
                                                                .coerceIn(0, clipDurations.size - 1)
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                        TileType.SHUTTER -> {
                                            // Tap once to start recording; tap again ANYTIME to manually stop recording regardless of clip size
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(horizontal = 8.dp, vertical = 10.dp)
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .scale(shutterScale)
                                                        .clip(CircleShape)
                                                        .background(if (isRecording) Color(0xFFFF3B30) else limeAccent)
                                                        .clickable(enabled = !isExporting && !isEditingTiles) {
                                                            if (isRecording) {
                                                                // Manual stop anytime regardless of preset clip length!
                                                                activeRecording?.stop()
                                                                isRecording = false
                                                                currentProgress = 0f
                                                                elapsedMs = 0L
                                                            } else {
                                                                val vc = videoCapture ?: return@clickable
                                                                val clipFile = File(context.cacheDir, "izzy_${System.currentTimeMillis()}.mp4")
                                                                val outputOptions = FileOutputOptions.Builder(clipFile).build()
                                                                val capturedFilter = selectedFilter
                                                                lastRecordedActualMs = 0L
                                                                val pendingRec = vc.output.prepareRecording(context, outputOptions)
                                                                val recordingWithAudio = if (recordAudioEnabled) {
                                                                    pendingRec.withAudioEnabled()
                                                                } else {
                                                                    pendingRec
                                                                }
                                                                activeRecording = recordingWithAudio
                                                                    .start(ContextCompat.getMainExecutor(context)) { event ->
                                                                        when (event) {
                                                                            is VideoRecordEvent.Start -> isRecording = true
                                                                            is VideoRecordEvent.Finalize -> {
                                                                                isRecording = false
                                                                                currentProgress = 0f
                                                                                elapsedMs = 0L
                                                                                if (!event.hasError()) {
                                                                                    val finalDur = if (lastRecordedActualMs > 0L) {
                                                                                        lastRecordedActualMs
                                                                                    } else {
                                                                                        selectedDurationMs.coerceAtLeast(500L)
                                                                                    }
                                                                                    recordedClips.add(
                                                                                        RecordedClip(clipFile, finalDur, capturedFilter)
                                                                                    )
                                                                                } else {
                                                                                    clipFile.delete()
                                                                                }
                                                                            }
                                                                        }
                                                                    }
                                                            }
                                                        }
                                                ) {
                                                    if (isRecording) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(18.dp)
                                                                    .clip(RoundedCornerShape(3.dp))
                                                                    .background(Color.White)
                                                            )
                                                            Text(
                                                                text = "STOP",
                                                                color = Color.White,
                                                                fontSize = 13.sp,
                                                                fontWeight = FontWeight.ExtraBold
                                                            )
                                                        }
                                                    } else {
                                                        Canvas(modifier = Modifier.size(24.dp)) {
                                                            val c = size.width / 2f
                                                            drawLine(Color.Black, Offset(0f, c), Offset(size.width, c), 2.dp.toPx())
                                                            drawLine(Color.Black, Offset(c, 4.dp.toPx()), Offset(c, size.height - 4.dp.toPx()), 2.dp.toPx())
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Windows Phone Live Tile Move / Resize Overlay
                                    if (isEditingTiles && globalIdx >= 0) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.72f))
                                                .border(1.5.dp, limeAccent)
                                                .padding(4.dp)
                                        ) {
                                            Text(
                                                text = tile.type.name,
                                                color = limeAccent,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.align(Alignment.TopStart)
                                            )
                                            Row(
                                                modifier = Modifier.align(Alignment.BottomCenter),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (globalIdx > 0) {
                                                    TileEditChip("◀") {
                                                        val tmp = tiles[globalIdx]
                                                        tiles[globalIdx] = tiles[globalIdx - 1]
                                                        tiles[globalIdx - 1] = tmp
                                                    }
                                                }
                                                TileEditChip(if (tile.span == 1) "2×" else "1×") {
                                                    val nextSpan = if (tile.span == 1) 2 else 1
                                                    tiles[globalIdx] = tile.copy(span = nextSpan)
                                                }
                                                if (globalIdx < tiles.lastIndex) {
                                                    TileEditChip("▶") {
                                                        val tmp = tiles[globalIdx]
                                                        tiles[globalIdx] = tiles[globalIdx + 1]
                                                        tiles[globalIdx + 1] = tmp
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (colIdx < rowTiles.lastIndex) {
                                    Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(gridBorderColor))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (isExporting) {
        LaunchedEffect(Unit) {
            val success = exportStitchedWithFilters(context, recordedClips.toList())
            if (success && clearAfterExport) {
                recordedClips.forEach { it.file.delete() }
                recordedClips.clear()
            }
            isExporting = false
            Toast.makeText(
                context,
                if (success) "Saved to Movies/IzzyCam!" else "Export failed",
                Toast.LENGTH_SHORT
            ).show()
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.82f))
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF141414))
                    .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 32.dp, vertical = 24.dp)
            ) {
                CircularProgressIndicator(color = Color(0xFFCCFF00), strokeWidth = 3.dp)
                Spacer(modifier = Modifier.height(14.dp))
                Text("STITCHING & GRADING...", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

fun buildTileRows(tiles: List<TileConfig>, maxCols: Int = 4): List<List<TileConfig>> {
    val rows = mutableListOf<List<TileConfig>>()
    var currentRow = mutableListOf<TileConfig>()
    var currentSpan = 0
    for (tile in tiles) {
        val span = tile.span.coerceIn(1, maxCols)
        if (currentSpan + span > maxCols) {
            rows.add(currentRow)
            currentRow = mutableListOf(tile)
            currentSpan = span
        } else {
            currentRow.add(tile)
            currentSpan += span
        }
    }
    if (currentRow.isNotEmpty()) rows.add(currentRow)
    return rows
}

@Composable
fun TileEditChip(text: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .background(Color(0xFFCCFF00), RoundedCornerShape(4.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text(text = text, color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun ProGridCell(
    label: String,
    value: String,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    subLabel: String? = null,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isActive) Color(0xFF161618) else Color.Black)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = if (isActive) Color(0xFFCCFF00) else Color.White.copy(alpha = 0.45f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp
        )

        Column {
            Text(
                text = value,
                color = if (isActive) Color.White else Color.White.copy(alpha = 0.45f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            if (subLabel != null) {
                Text(
                    text = subLabel,
                    color = Color(0xFFCCFF00).copy(alpha = 0.8f),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun ProgrammableCellDial(
    paramKey: DialParam,
    paramLabel: String,
    normalizedValue: Float,
    readout: String,
    accentColor: Color,
    enabled: Boolean,
    onValueChange: (Float) -> Unit
) {
    var currentNorm by remember(paramKey) { mutableFloatStateOf(normalizedValue) }
    LaunchedEffect(normalizedValue) {
        currentNorm = normalizedValue
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .pointerInput(paramKey, enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    val delta = -dragAmount / (size.width * 1.1f)
                    currentNorm = (currentNorm + delta).coerceIn(0f, 1f)
                    onValueChange(currentNorm)
                }
            }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = paramLabel,
                color = accentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(end = 6.dp)
            )

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(18.dp)
            ) {
                val centerX = size.width / 2f
                val tickSpacing = 10.dp.toPx()
                val totalTicks = 24
                val offsetPx = (currentNorm - 0.5f) * (totalTicks * tickSpacing * 0.65f)

                for (i in -totalTicks..totalTicks) {
                    val x = centerX + (i * tickSpacing) - offsetPx
                    if (x < 4.dp.toPx() || x > size.width - 4.dp.toPx()) continue

                    val isMajor = i % 4 == 0
                    val tickH = if (isMajor) 10.dp.toPx() else 4.dp.toPx()
                    val alpha = (1f - (abs(x - centerX) / (size.width / 2f))).coerceIn(0.2f, 1f)

                    drawLine(
                        color = Color.White.copy(alpha = alpha * 0.7f),
                        start = Offset(x, (size.height - tickH) / 2f),
                        end = Offset(x, (size.height + tickH) / 2f),
                        strokeWidth = if (isMajor) 1.8.dp.toPx() else 1.dp.toPx()
                    )
                }

                drawLine(
                    color = accentColor,
                    start = Offset(centerX, 0f),
                    end = Offset(centerX, size.height),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }

        Text(
            text = readout,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun GalleryTimelineEditorScreen(
    clips: MutableList<RecordedClip>,
    isExporting: Boolean,
    onBack: () -> Unit,
    onExport: () -> Unit
) {
    var selectedIdx by remember { mutableIntStateOf(0) }
    val safeIdx = if (clips.isEmpty()) -1 else selectedIdx.coerceIn(0, clips.lastIndex)
    val limeAccent = Color(0xFFCCFF00)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .background(Color(0xFF1A1A1D), RoundedCornerShape(6.dp))
                    .clickable { onBack() }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text("← CAMERA", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            Text(
                text = "TIMELINE (${clips.size} CLIPS)",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Box(
                modifier = Modifier
                    .background(if (clips.isNotEmpty()) limeAccent else Color(0xFF222225), RoundedCornerShape(6.dp))
                    .clickable(enabled = clips.isNotEmpty() && !isExporting) { onExport() }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "EXPORT",
                    color = if (clips.isNotEmpty()) Color.Black else Color.White.copy(alpha = 0.4f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF0A0A0C))
        ) {
            if (safeIdx in clips.indices) {
                val activeClip = clips[safeIdx]
                key(activeClip.file.absolutePath, safeIdx) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoURI(Uri.fromFile(activeClip.file))
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    start()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                        .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "CLIP #${safeIdx + 1} • ${String.format("%.1fs", activeClip.durationMs / 1000.0)} • ${activeClip.filter.label}",
                        color = limeAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Text(
                    text = "No clips recorded yet.\nGo back to Camera to shoot clips.",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (safeIdx in clips.indices) {
            val activeClip = clips[safeIdx]
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF111113))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EditorActionButton(
                        label = "◀ MOVE LEFT",
                        enabled = safeIdx > 0,
                        modifier = Modifier.weight(1f)
                    ) {
                        val tmp = clips[safeIdx]
                        clips[safeIdx] = clips[safeIdx - 1]
                        clips[safeIdx - 1] = tmp
                        selectedIdx = safeIdx - 1
                    }

                    EditorActionButton(
                        label = "MOVE RIGHT ▶",
                        enabled = safeIdx < clips.lastIndex,
                        modifier = Modifier.weight(1f)
                    ) {
                        val tmp = clips[safeIdx]
                        clips[safeIdx] = clips[safeIdx + 1]
                        clips[safeIdx + 1] = tmp
                        selectedIdx = safeIdx + 1
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFFF3B30).copy(alpha = 0.2f))
                            .border(1.dp, Color(0xFFFF3B30), RoundedCornerShape(8.dp))
                            .clickable {
                                val removed = clips.removeAt(safeIdx)
                                removed.file.delete()
                                selectedIdx = (safeIdx - 1).coerceAtLeast(0)
                            }
                            .padding(vertical = 10.dp)
                    ) {
                        Text("DELETE", color = Color(0xFFFF453A), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(VideoFilter.entries) { _, f ->
                        val isMatch = activeClip.filter == f
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isMatch) limeAccent else Color(0xFF1C1C1F))
                                .clickable {
                                    clips[safeIdx] = activeClip.copy(filter = f)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = f.label,
                                color = if (isMatch) Color.Black else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(clips) { idx, clip ->
                        val isSelected = idx == safeIdx
                        Column(
                            modifier = Modifier
                                .width(84.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) Color(0xFF222226) else Color(0xFF18181B))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) limeAccent else Color.White.copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { selectedIdx = idx }
                                .padding(8.dp)
                        ) {
                            Text(
                                text = "#${idx + 1}",
                                color = if (isSelected) limeAccent else Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = String.format("%.1fs", clip.durationMs / 1000.0),
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 11.sp
                            )
                            Text(
                                text = clip.filter.label,
                                color = Color.White.copy(alpha = 0.5f),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EditorActionButton(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) Color(0xFF1F1F23) else Color(0xFF141416))
            .border(1.dp, Color.White.copy(alpha = if (enabled) 0.2f else 0.06f), RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 10.dp)
    ) {
        Text(
            text = label,
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.3f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun SettingsScreen(
    showRuleOfThirds: Boolean,
    onToggleGrid: (Boolean) -> Unit,
    useFhdQuality: Boolean,
    onToggleFhd: (Boolean) -> Unit,
    recordAudioEnabled: Boolean,
    onToggleAudio: (Boolean) -> Unit,
    clearAfterExport: Boolean,
    onToggleClearAfter: (Boolean) -> Unit,
    clipCount: Int,
    onClearAllClips: () -> Unit,
    onBack: () -> Unit
) {
    val limeAccent = Color(0xFFCCFF00)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .background(Color(0xFF1A1A1D), RoundedCornerShape(6.dp))
                    .clickable { onBack() }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text("← BACK", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Text("IZZY CAM SETTINGS", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(modifier = Modifier.width(60.dp))
        }

        SettingToggleRow(
            title = "Rule-of-Thirds Grid",
            subtitle = "Show framing guide lines on viewfinder",
            checked = showRuleOfThirds,
            accentColor = limeAccent,
            onCheckedChange = onToggleGrid
        )

        SettingToggleRow(
            title = "1080p Full HD Recording",
            subtitle = "Use FHD on back camera (HD if disabled)",
            checked = useFhdQuality,
            accentColor = limeAccent,
            onCheckedChange = onToggleFhd
        )

        SettingToggleRow(
            title = "Record Microphone Audio",
            subtitle = "Capture ambient sound with each clip",
            checked = recordAudioEnabled,
            accentColor = limeAccent,
            onCheckedChange = onToggleAudio
        )

        SettingToggleRow(
            title = "Clear Drafts After Save",
            subtitle = "Delete timeline clips after exporting to Movies",
            checked = clearAfterExport,
            accentColor = limeAccent,
            onCheckedChange = onToggleClearAfter
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFFF3B30).copy(alpha = 0.18f))
                .border(1.dp, Color(0xFFFF3B30), RoundedCornerShape(10.dp))
                .clickable(enabled = clipCount > 0) { onClearAllClips() }
                .padding(vertical = 14.dp)
        ) {
            Text(
                text = "DELETE ALL DRAFT CLIPS ($clipCount)",
                color = if (clipCount > 0) Color(0xFFFF453A) else Color.White.copy(alpha = 0.35f),
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF141416))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = accentColor
            )
        )
    }
}

@OptIn(UnstableApi::class)
suspend fun exportStitchedWithFilters(context: Context, clips: List<RecordedClip>): Boolean =
    suspendCancellableCoroutine { cont ->
        if (clips.isEmpty()) {
            cont.resume(false)
            return@suspendCancellableCoroutine
        }
        val tempOut = File(context.cacheDir, "izzy_final_${System.currentTimeMillis()}.mp4")
        val editedItems: List<EditedMediaItem> = clips.map { clip ->
            val videoEffects = mutableListOf<Effect>()
            clip.filter.glMatrix?.let { matrix ->
                videoEffects.add(RgbMatrix { _, _ -> matrix })
            }
            EditedMediaItem.Builder(MediaItem.fromUri(clip.file.toURI().toString()))
                .setEffects(Effects(emptyList(), videoEffects))
                .build()
        }
        val sequence = EditedMediaItemSequence(editedItems)
        val composition: Composition = Composition.Builder(listOf(sequence)).build()
        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    try {
                        val values = ContentValues().apply {
                            put(MediaStore.Video.Media.DISPLAY_NAME, "IzzyCam_${System.currentTimeMillis()}.mp4")
                            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/IzzyCam")
                        }
                        val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                        if (uri != null) {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                tempOut.inputStream().use { input -> input.copyTo(out) }
                            }
                        }
                        tempOut.delete()
                        if (cont.isActive) cont.resume(true)
                    } catch (e: Exception) {
                        tempOut.delete()
                        if (cont.isActive) cont.resume(false)
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    tempOut.delete()
                    if (cont.isActive) cont.resume(false)
                }
            })
            .build()
        transformer.start(composition, tempOut.absolutePath)
    }
