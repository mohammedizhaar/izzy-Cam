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
import kotlin.math.roundToInt

enum class VideoFilter(
    val label: String,
    val previewMatrix: FloatArray?,
    val glMatrix: FloatArray?
) {
    CLEAN("Clean", null, null),
    NOIR(
        "Noir",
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
        "16mm",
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
        "Cine",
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
        "Log",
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
    FILTER("Filter"),
    CLIP_LEN("Clip Len"),
    ZOOM("Zoom"),
    LENS("Lens"),
    SHUTTER("Shutter"),
    ISO("ISO")
}

data class RecordedClip(val file: File, val durationMs: Long, val filter: VideoFilter)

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
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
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

    // Dial Mode & Parameter Values
    var activeParam by remember { mutableStateOf(DialParam.FILTER) }

    val filterList = VideoFilter.entries
    var filterIndex by remember { mutableIntStateOf(0) }
    val selectedFilter = filterList[filterIndex]

    val clipDurations = listOf(1500L to "1.5s", 3000L to "3.0s", 5000L to "5.0s", 8000L to "8.0s")
    var durationIndex by remember { mutableIntStateOf(1) }
    val selectedDurationMs = clipDurations[durationIndex].first

    var zoomRatio by remember { mutableFloatStateOf(1.0f) } // 0.6x to 5.0x

    val lensOptions = listOf("0.6× UW" to 0.6f, "1× WIDE" to 1.0f, "2× TELE" to 2.0f, "FRONT" to -1.0f)
    var lensIndex by remember { mutableIntStateOf(1) }
    val useFrontCamera = lensOptions[lensIndex].second < 0f

    // Shutter speeds in nanoseconds (null = Auto)
    val shutterOptions = listOf(
        "AUTO" to null,
        "1/30" to 33_333_333L,
        "1/50" to 20_000_000L,
        "1/60" to 16_666_666L,
        "1/120" to 8_333_333L,
        "1/250" to 4_000_000L,
        "1/500" to 2_000_000L
    )
    var shutterIndex by remember { mutableIntStateOf(0) }

    // ISO values (null = Auto)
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

    // Recording & Export States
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
        }
    }

    // Apply live hardware ColorMatrix filter directly to PreviewView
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
    LaunchedEffect(useFrontCamera) {
        val cameraProvider = ProcessCameraProvider.getInstance(context).get()
cameraProvider.unbindAll()
val preview = Preview.Builder().build().also {
it.setSurfaceProvider(previewView.surfaceProvider)
}
val recorder = Recorder.Builder()
.setQualitySelector(QualitySelector.from(Quality.FHD))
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
zoomRatio = lensOptions[lensIndex].second.coerceAtLeast(0.6f)
}
}
// Apply Zoom
LaunchedEffect(zoomRatio, camera) {
camera?.cameraControl?.setZoomRatio(zoomRatio)
}
// Apply Manual Shutter & ISO via Camera2Interop
LaunchedEffect(shutterIndex, isoIndex, camera) {
val cam = camera ?: return@LaunchedEffect
val shutterNs = shutterOptions[shutterIndex].second
val isoVal = isoOptions[isoIndex].second
val c2Control = Camera2CameraControl.from(cam.cameraControl)
val builder = CaptureRequestOptions.Builder()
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
// Auto-Stop Timer Loop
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
val shutterScale by animateFloatAsState(if (isRecording) 0.88f else 1.0f, label = "shutterScale")
// Compute normalized dial progress (0f..1f) and active value label for current DialParam
val (dialNormalized, dialReadout) = when (activeParam) {
DialParam.FILTER -> (filterIndex.toFloat() / (filterList.size - 1)) to selectedFilter.label.uppercase()
DialParam.CLIP_LEN -> (durationIndex.toFloat() / (clipDurations.size - 1)) to clipDurations[durationIndex].second
DialParam.ZOOM -> ((zoomRatio - 0.6f) / (5.0f - 0.6f)).coerceIn(0f, 1f) to "${String.format("%.1f", zoomRatio)}×"
DialParam.LENS -> (lensIndex.toFloat() / (lensOptions.size - 1)) to lensOptions[lensIndex].first
DialParam.SHUTTER -> (shutterIndex.toFloat() / (shutterOptions.size - 1)) to shutterOptions[shutterIndex].first
DialParam.ISO -> (isoIndex.toFloat() / (isoOptions.size - 1)) to "ISO ${isoOptions[isoIndex].first}"
}
// MAIN SPLIT LAYOUT: Clean Viewfinder on Top, Tactile Control Deck on Bottom
Column(
modifier = Modifier
.fillMaxSize()
.background(Color(0xFF0B0B0C))
.statusBarsPadding()
.navigationBarsPadding()
) {
// ==========================================
// 1. CLEAN VIEWFINDER AREA (Top Section)
// ==========================================
Box(
modifier = Modifier
.weight(1f)
.fillMaxWidth()
.padding(horizontal = 10.dp, vertical = 8.dp)
.clip(RoundedCornerShape(22.dp))
.border(
width = if (isRecording) 2.dp else 1.dp,
color = if (isRecording) Color(0xFFFF3B30) else Color.White.copy(alpha = 0.14f),
shape = RoundedCornerShape(22.dp)
)
) {
AndroidView(
factory = { previewView },
modifier = Modifier.fillMaxSize()
)
// Minimal Segmented Clip Bar + Undo/Save floating cleanly at top edge
Column(
modifier = Modifier
.fillMaxWidth()
.align(Alignment.TopCenter)
.padding(12.dp)
) {
Row(
modifier = Modifier
.fillMaxWidth()
.height(4.dp),
horizontalArrangement = Arrangement.spacedBy(4.dp)
) {
recordedClips.forEach { _ ->
Box(
modifier = Modifier
.weight(1f)
.fillMaxHeight()
.clip(CircleShape)
.background(Color.White)
)
}
if (isRecording || recordedClips.isEmpty()) {
Box(
modifier = Modifier
.weight(1f)
.fillMaxHeight()
.clip(CircleShape)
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
Spacer(modifier = Modifier.height(10.dp))
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
// Minimal Live Status Badge
Row(
verticalAlignment = Alignment.CenterVertically,
modifier = Modifier
.background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
.padding(horizontal = 10.dp, vertical = 5.dp)
) {
Box(
modifier = Modifier
.size(7.dp)
.clip(CircleShape)
.background(if (isRecording) Color(0xFFFF3B30) else Color(0xFF30D158))
)
Spacer(modifier = Modifier.width(6.dp))
val totalSec = (recordedClips.sumOf { it.durationMs } + (if (isRecording) elapsedMs else 0L)) / 1000.0
Text(
text = if (isRecording) "REC ${String.format("%.1fs", totalSec)}"
else "${recordedClips.size} CLIPS • ${String.format("%.1fs", totalSec)}",
color = Color.White,
fontSize = 11.sp,
fontWeight = FontWeight.Bold
)
}
// Undo & Save Actions (only shown when clips exist)
if (recordedClips.isNotEmpty() && !isRecording) {
Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
Box(
modifier = Modifier
.clip(RoundedCornerShape(8.dp))
.background(Color.Black.copy(alpha = 0.65f))
.border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
.clickable(enabled = !isExporting) {
recordedClips.removeLastOrNull()?.file?.delete()
}
.padding(horizontal = 10.dp, vertical = 6.dp)
) {
Text("Undo", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
}
ExportButton(
clipCount = recordedClips.size,
isExporting = isExporting,
onExport = { isExporting = true }
)
}
}
}
}
}
// ==========================================
// 2. HARDWARE CONTROL DECK (Bottom Section)
// ==========================================
Column(
modifier = Modifier
.fillMaxWidth()
.background(Color(0xFF121214))
.border(1.dp, Color.White.copy(alpha = 0.08f))
.padding(top = 8.dp, bottom = 14.dp)
) {
// A. Programmable Ruler Dial with Tick Marks
ProgrammableRulerDial(
normalizedValue = dialNormalized,
readout = dialReadout,
enabled = !isRecording,
onValueChange = { newNorm ->
when (activeParam) {
DialParam.FILTER -> {
filterIndex = (newNorm * (filterList.size - 1)).roundToInt()
.coerceIn(0, filterList.size - 1)
}
DialParam.CLIP_LEN -> {
durationIndex = (newNorm * (clipDurations.size - 1)).roundToInt()
.coerceIn(0, clipDurations.size - 1)
}
DialParam.ZOOM -> {
zoomRatio = (0.6f + newNorm * (5.0f - 0.6f)).coerceIn(0.6f, 5.0f)
}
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
}
}
)
// B. 6-Slot Parameter Selector Strip (Filter | Clip Len | Zoom | Lens | Shu | ISO)
Row(
modifier = Modifier
.fillMaxWidth()
.padding(horizontal = 10.dp)
.clip(RoundedCornerShape(10.dp))
.background(Color(0xFF1C1C1F))
.border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp)),
verticalAlignment = Alignment.CenterVertically
) {
DialParam.entries.forEachIndexed { idx, param ->
val isSelected = activeParam == param
val subValue = when (param) {
DialParam.FILTER -> selectedFilter.label
DialParam.CLIP_LEN -> clipDurations[durationIndex].second
DialParam.ZOOM -> "${String.format("%.1f", zoomRatio)}×"
DialParam.LENS -> lensOptions[lensIndex].first.substringBefore(" ")
DialParam.SHUTTER -> shutterOptions[shutterIndex].first
DialParam.ISO -> isoOptions[isoIndex].first
}
Column(
horizontalAlignment = Alignment.CenterHorizontally,
modifier = Modifier
.weight(1f)
.background(if (isSelected) Color(0xFFFFD60A) else Color.Transparent)
.clickable(enabled = !isRecording) { activeParam = param }
.padding(vertical = 8.dp, horizontal = 2.dp)
) {
Text(
text = param.label,
color = if (isSelected) Color.Black else Color.White,
fontSize = 11.sp,
fontWeight = FontWeight.ExtraBold,
maxLines = 1,
textAlign = TextAlign.Center
)
Spacer(modifier = Modifier.height(2.dp))
Text(
text = subValue,
color = if (isSelected) Color.Black.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.55f),
fontSize = 9.sp,
fontWeight = FontWeight.Bold,
maxLines = 1,
textAlign = TextAlign.Center
)
}
if (idx < DialParam.entries.lastIndex) {
Box(
modifier = Modifier
.width(1.dp)
.height(28.dp)
.background(Color.White.copy(alpha = 0.1f))
)
}
}
}
Spacer(modifier = Modifier.height(16.dp))
// C. Dual Action Buttons Row (Left: Pause/Stop or Flip | Right: Primary Shutter)
Row(
modifier = Modifier
.fillMaxWidth()
.padding(horizontal = 44.dp),
horizontalArrangement = Arrangement.SpaceEvenly,
verticalAlignment = Alignment.CenterVertically
) {
// Left Button: Pause/Cut early while recording, or Flip Camera when idle
Box(
contentAlignment = Alignment.Center,
modifier = Modifier
.size(64.dp)
.clip(CircleShape)
.background(Color(0xFF1F1F23))
.border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
.clickable(enabled = !isExporting) {
if (isRecording) {
// Stop current clip early (Pause/Cut)
activeRecording?.stop()
isRecording = false
currentProgress = 0f
elapsedMs = 0L
} else {
// Toggle between Front & 1x Back camera
lensIndex = if (useFrontCamera) 1 else 3
}
}
) {
if (isRecording) {
// Dual vertical pause bars matching your sketch ("||")
Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
Box(
modifier = Modifier
.width(4.dp)
.height(20.dp)
.clip(RoundedCornerShape(2.dp))
.background(Color.White)
)
Box(
modifier = Modifier
.width(4.dp)
.height(20.dp)
.clip(RoundedCornerShape(2.dp))
.background(Color.White)
)
}
} else {
Text(
text = "⇄",
color = Color.White,
fontSize = 22.sp,
fontWeight = FontWeight.Bold
)
}
}
// Right Button: Large Primary Record Shutter
Box(
contentAlignment = Alignment.Center,
modifier = Modifier
.size(76.dp)
.scale(shutterScale)
.clip(CircleShape)
.border(3.dp, Color.White, CircleShape)
.padding(6.dp)
.clip(CircleShape)
.background(if (isRecording) Color(0xFFFF3B30) else Color.White)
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
.size(22.dp)
.clip(RoundedCornerShape(4.dp))
.background(Color.White)
)
}
}
}
}
}
// Exporting Overlay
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
.background(Color.Black.copy(alpha = 0.75f))
) {
Column(
horizontalAlignment = Alignment.CenterHorizontally,
modifier = Modifier
.clip(RoundedCornerShape(20.dp))
.background(Color(0xFF1C1C1E))
.border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
.padding(horizontal = 32.dp, vertical = 24.dp)
) {
CircularProgressIndicator(color = Color(0xFFFFD60A), strokeWidth = 3.dp)
Spacer(modifier = Modifier.height(14.dp))
Text("Stitching & Grading...", color = Color.White, fontWeight = FontWeight.Bold)
}
}
}
}
@Composable
fun ProgrammableRulerDial(
normalizedValue: Float,
readout: String,
enabled: Boolean,
onValueChange: (Float) -> Unit
) {
var currentNorm by remember(normalizedValue) { mutableFloatStateOf(normalizedValue) }
Column(
horizontalAlignment = Alignment.CenterHorizontally,
modifier = Modifier
.fillMaxWidth()
.padding(bottom = 8.dp)
) {
// Active Dial Value Readout Pill
Text(
text = readout,
color = Color(0xFFFFD60A),
fontSize = 12.sp,
fontWeight = FontWeight.ExtraBold,
letterSpacing = 1.sp
)
Spacer(modifier = Modifier.height(4.dp))
// Interactive Tick-Mark Ruler Canvas
Box(
modifier = Modifier
.fillMaxWidth()
.height(42.dp)
.pointerInput(enabled) {
if (!enabled) return@pointerInput
detectHorizontalDragGestures { change, dragAmount ->
change.consume()
// Dragging left increases value (like turning a physical lens ring)
val delta = -dragAmount / (size.width * 0.65f)
currentNorm = (currentNorm + delta).coerceIn(0f, 1f)
onValueChange(currentNorm)
}
}
) {
Canvas(modifier = Modifier.fillMaxSize()) {
val centerX = size.width / 2f
val tickSpacing = 14.dp.toPx()
val totalTicks = 40
val offsetPx = (currentNorm - 0.5f) * (totalTicks * tickSpacing * 0.6f)
for (i in -totalTicks..totalTicks) {
val x = centerX + (i * tickSpacing) - offsetPx
if (x < 16.dp.toPx() || x > size.width - 16.dp.toPx()) continue
val isMajor = i % 5 == 0
val tickHeight = if (isMajor) 20.dp.toPx() else 10.dp.toPx()
val alpha = (1f - (kotlin.math.abs(x - centerX) / (size.width / 2f))).coerceIn(0.15f, 1f)
drawLine(
color = Color.White.copy(alpha = alpha * (if (isMajor) 0.9f else 0.45f)),
start = Offset(x, size.height - tickHeight),
end = Offset(x, size.height),
strokeWidth = if (isMajor) 2.dp.toPx() else 1.2.dp.toPx()
)
}
// Fixed Yellow Center Indicator Needle
drawLine(
color = Color(0xFFFFD60A),
start = Offset(centerX, 2.dp.toPx()),
end = Offset(centerX, size.height),
strokeWidth = 2.5.dp.toPx()
)
}
}
}
}
@Composable
fun ExportButton(clipCount: Int, isExporting: Boolean, onExport: () -> Unit) {
Box(
modifier = Modifier
.clip(RoundedCornerShape(8.dp))
.background(Color(0xFFFFD60A))
.clickable(enabled = !isExporting) { onExport() }
.padding(horizontal = 12.dp, vertical = 6.dp)
) {
Text(
text = "Save ($clipCount)",
color = Color.Black,
fontSize = 11.sp,
fontWeight = FontWeight.ExtraBold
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
