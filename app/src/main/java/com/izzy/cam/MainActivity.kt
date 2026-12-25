package com.izzy.cam

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.hardware.camera2.CaptureRequest
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.Toast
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
    LENS("LENS"),
    SHUTTER("SPEED"),
    ISO("ISO"),
    ZOOM("ZOOM"),
    FILTER("LOOK"),
    CLIP_LEN("CLIP")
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
        IzzyCameraScreen()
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
fun IzzyCameraScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var activeParam by remember { mutableStateOf(DialParam.LENS) }

    val lensOptions = listOf(
        "14MM" to 0.6f,
        "25MM" to 1.0f,
        "50MM" to 2.0f,
        "SELF" to -1.0f
    )
    var lensIndex by remember { mutableIntStateOf(1) }
    val useFrontCamera = lensOptions[lensIndex].second < 0f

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

    var zoomRatio by remember { mutableFloatStateOf(1.0f) }

    val filterList = VideoFilter.entries
    var filterIndex by remember { mutableIntStateOf(0) }
    val selectedFilter = filterList[filterIndex]

    val clipDurations = listOf(1500L to "1.5S", 3000L to "3.0S", 5000L to "5.0S", 8000L to "8.0S")
    var durationIndex by remember { mutableIntStateOf(1) }
    val selectedDurationMs = clipDurations[durationIndex].first

    var isRecording by remember { mutableStateOf(false) }
    var currentProgress by remember { mutableFloatStateOf(0f) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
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

    // Rebind CameraX cleanly when switching front/back; reset manual exposure on front camera so it isn't dark
    LaunchedEffect(useFrontCamera) {
        val cameraProvider = ProcessCameraProvider.getInstance(context).get()
        cameraProvider.unbindAll()

        if (useFrontCamera) {
            shutterIndex = 0
            isoIndex = 0
            zoomRatio = 1.0f
        }

        val preview = Preview.Builder().build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
        }

        val qualitySelector = if (useFrontCamera) {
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

    // Clamp zoom to actual supported sensor zoom range (prevents front camera stretching/distortion)
    LaunchedEffect(zoomRatio, camera) {
        val cam = camera ?: return@LaunchedEffect
        val zoomState = cam.cameraInfo.zoomState.value
        val minZ = zoomState?.minZoomRatio ?: 1.0f
        val maxZ = zoomState?.maxZoomRatio ?: 4.0f
        cam.cameraControl.setZoomRatio(zoomRatio.coerceIn(minZ, maxZ))
    }

    // Apply Manual Shutter & ISO via Camera2Interop (Back camera only; front stays bright Auto AE)
    LaunchedEffect(shutterIndex, isoIndex, useFrontCamera, camera) {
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
        c2Control.setCaptureRequestOptions(builder.build())
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            val startTime = System.currentTimeMillis()
            while (isRecording) {
                val elapsed = System.currentTimeMillis() - startTime
                elapsedMs = elapsed
                currentProgress = (elapsed.toFloat() / selectedDurationMs).coerceIn(0f, 1f)
                if (elapsed >= selectedDurationMs) {
                    activeRecording?.stop()
                    isRecording = false
                    currentProgress = 0f
                    elapsedMs = 0L
                    break
                }
                delay(16)
            }
        }
    }

    val shutterScale by animateFloatAsState(if (isRecording) 0.94f else 1.0f, label = "shutterScale")

    val (dialNormalized, dialReadout) = when (activeParam) {
        DialParam.LENS -> (lensIndex.toFloat() / (lensOptions.size - 1)) to lensOptions[lensIndex].first
        DialParam.SHUTTER -> (shutterIndex.toFloat() / (shutterOptions.size - 1)) to shutterOptions[shutterIndex].first
        DialParam.ISO -> (isoIndex.toFloat() / (isoOptions.size - 1)) to isoOptions[isoIndex].first
        DialParam.ZOOM -> ((zoomRatio - 0.6f) / (5.0f - 0.6f)).coerceIn(0f, 1f) to "${String.format("%.1f", zoomRatio)}×"
        DialParam.FILTER -> (filterIndex.toFloat() / (filterList.size - 1)) to selectedFilter.label
        DialParam.CLIP_LEN -> (durationIndex.toFloat() / (clipDurations.size - 1)) to clipDurations[durationIndex].second
    }

    val isManualMode = !useFrontCamera && (shutterOptions[shutterIndex].second != null || isoOptions[isoIndex].second != null)
    val limeAccent = Color(0xFFCCFF00)
    val gridBorderColor = Color.White.copy(alpha = 0.16f)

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

            // Minimal Segmented Clip Bar + Undo/Save floating at top
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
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
                    val totalSec = (recordedClips.sumOf { it.durationMs } + (if (isRecording) elapsedMs else 0L)) / 1000.0
                    Text(
                        text = if (isRecording) "REC ${String.format("%.1fs", totalSec)}"
                        else "${recordedClips.size} CLIPS • ${String.format("%.1fs", totalSec)}",
                        color = if (isRecording) Color(0xFFFF3B30) else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )

                    if (recordedClips.isNotEmpty() && !isRecording) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                                    .clickable(enabled = !isExporting) {
                                        recordedClips.removeLastOrNull()?.file?.delete()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text("UNDO", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(
                                modifier = Modifier
                                    .background(limeAccent, RoundedCornerShape(4.dp))
                                    .clickable(enabled = !isExporting) { isExporting = true }
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text("SAVE (${recordedClips.size})", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }

            // Minimal bottom-right aspect badge matching reference
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("9:16", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 2. HARDWARE PRO GRID CONTROL DECK (Matching Reference Image)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black)
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(gridBorderColor))

            // ROW 1: LENS | SPEED | ISO | PROGRAMMABLE RULER DIAL
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProGridCell(
                    label = "LENS",
                    value = lensOptions[lensIndex].first,
                    isActive = activeParam == DialParam.LENS,
                    modifier = Modifier.weight(1f),
                    onClick = { activeParam = DialParam.LENS }
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(gridBorderColor))

                ProGridCell(
                    label = "SPEED",
                    value = shutterOptions[shutterIndex].first,
                    isActive = activeParam == DialParam.SHUTTER,
                    modifier = Modifier.weight(1f),
                    onClick = { activeParam = DialParam.SHUTTER }
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(gridBorderColor))

                ProGridCell(
                    label = "ISO",
                    value = isoOptions[isoIndex].first,
                    isActive = activeParam == DialParam.ISO,
                    modifier = Modifier.weight(1f),
                    onClick = { activeParam = DialParam.ISO }
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(gridBorderColor))

                // 4th Cell: Live Programmable Tick-Mark Dial + Readout
                Box(
                    modifier = Modifier
                        .weight(1.45f)
                        .fillMaxHeight()
                        .background(Color(0xFF0A0A0A))
                ) {
                    ProgrammableCellDial(
                        paramKey = activeParam,
                        paramLabel = activeParam.label,
                        normalizedValue = dialNormalized,
                        readout = dialReadout,
                        accentColor = limeAccent,
                        enabled = !isRecording,
                        onValueChange = { newNorm ->
                            when (activeParam) {
                                DialParam.LENS -> {
                                    val newIdx = (newNorm * (lensOptions.size - 1)).roundToInt()
                                        .coerceIn(0, lensOptions.size - 1)
                                    if (newIdx != lensIndex) {
                                        lensIndex = newIdx
                                        val targetZoom = lensOptions[newIdx].second
                                        if (targetZoom > 0f) zoomRatio = targetZoom
                                    }
                                }
                                DialParam.SHUTTER -> {
                                    shutterIndex = (newNorm * (shutterOptions.size - 1)).roundToInt()
                                        .coerceIn(0, shutterOptions.size - 1)
                                }
                                DialParam.ISO -> {
                                    isoIndex = (newNorm * (isoOptions.size - 1)).roundToInt()
                                        .coerceIn(0, isoOptions.size - 1)
                                }
                                DialParam.ZOOM -> {
                                    zoomRatio = (0.6f + newNorm * (5.0f - 0.6f)).coerceIn(0.6f, 5.0f)
                                }
                                DialParam.FILTER -> {
                                    filterIndex = (newNorm * (filterList.size - 1)).roundToInt()
                                        .coerceIn(0, filterList.size - 1)
                                }
                                DialParam.CLIP_LEN -> {
                                    durationIndex = (newNorm * (clipDurations.size - 1)).roundToInt()
                                        .coerceIn(0, clipDurations.size - 1)
                                }
                            }
                        }
                    )
                }
            }

            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(gridBorderColor))

            // ROW 2: MODE | LOOK | CLIP | STRETCHED SHUTTER BUTTON (No Pause Button)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProGridCell(
                    label = "MODE",
                    value = if (isManualMode) "PRO" else "AUTO",
                    isActive = activeParam == DialParam.ZOOM,
                    subLabel = "ZOOM ${String.format("%.1f", zoomRatio)}×",
                    modifier = Modifier.weight(1f),
                    onClick = { activeParam = DialParam.ZOOM }
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(gridBorderColor))

                ProGridCell(
                    label = "LOOK",
                    value = selectedFilter.label,
                    isActive = activeParam == DialParam.FILTER,
                    modifier = Modifier.weight(1f),
                    onClick = { activeParam = DialParam.FILTER }
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(gridBorderColor))

                ProGridCell(
                    label = "CLIP",
                    value = clipDurations[durationIndex].second,
                    isActive = activeParam == DialParam.CLIP_LEN,
                    modifier = Modifier.weight(1f),
                    onClick = { activeParam = DialParam.CLIP_LEN }
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(gridBorderColor))

                // Stretched Stadium-Pill Shutter Button
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1.45f)
                        .fillMaxHeight()
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .scale(shutterScale)
                            .clip(CircleShape)
                            .background(if (isRecording) Color(0xFFFF3B30) else limeAccent)
                            .clickable(enabled = !isRecording && !isExporting) {
                                val vc = videoCapture ?: return@clickable
                                val clipFile = File(context.cacheDir, "izzy_${System.currentTimeMillis()}.mp4")
                                val outputOptions = FileOutputOptions.Builder(clipFile).build()
                                val capturedFilter = selectedFilter
                                val capturedDuration = selectedDurationMs
                                activeRecording = vc.output
                                    .prepareRecording(context, outputOptions)
                                    .withAudioEnabled()
                                    .start(ContextCompat.getMainExecutor(context)) { event ->
                                        when (event) {
                                            is VideoRecordEvent.Start -> isRecording = true
                                            is VideoRecordEvent.Finalize -> {
                                                isRecording = false
                                                currentProgress = 0f
                                                elapsedMs = 0L
                                                if (!event.hasError()) {
                                                    recordedClips.add(
                                                        RecordedClip(clipFile, capturedDuration, capturedFilter)
                                                    )
                                                } else {
                                                    clipFile.delete()
                                                }
                                            }
                                        }
                                    }
                            }
                    ) {
                        if (isRecording) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.White)
                            )
                        } else {
                            Canvas(modifier = Modifier.size(26.dp)) {
                                val c = size.width / 2f
                                drawLine(Color.Black, Offset(0f, c), Offset(size.width, c), strokeWidth = 2.dp.toPx())
                                drawLine(Color.Black, Offset(c, 4.dp.toPx()), Offset(c, size.height - 4.dp.toPx()), strokeWidth = 2.dp.toPx())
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
            recordedClips.forEach { it.file.delete() }
            recordedClips.clear()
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
                .background(Color.Black.copy(alpha = 0.8f))
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF141414))
                    .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 32.dp, vertical = 24.dp)
            ) {
                CircularProgressIndicator(color = limeAccent, strokeWidth = 3.dp)
                Spacer(modifier = Modifier.height(14.dp))
                Text("STITCHING & GRADING...", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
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
            .fillMaxHeight()
            .background(if (isActive) Color(0xFF161618) else Color.Black)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 10.dp),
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
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            if (subLabel != null) {
                Text(
                    text = subLabel,
                    color = if (isActive) Color(0xFFCCFF00) else Color.White.copy(alpha = 0.3f),
                    fontSize = 9.sp,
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
