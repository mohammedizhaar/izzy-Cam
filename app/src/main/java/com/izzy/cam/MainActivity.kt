package com.izzy.cam

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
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

enum class VideoFilter(
    val label: String,
    val previewMatrix: FloatArray?,
    val glMatrix: FloatArray?
) {
    CLEAN("Clean", null, null),
    NOIR(
        "B&W Noir",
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
        "16mm Warm",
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
        "Teal & Gold",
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
        "Log Flat",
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

@SuppressLint("MissingPermission")
@Composable
fun IzzyCameraScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedDurationMs by remember { mutableLongStateOf(3000L) }
    var selectedFilter by remember { mutableStateOf(VideoFilter.CLEAN) }
    var zoomRatio by remember { mutableFloatStateOf(1.0f) }
    var useFrontCamera by remember { mutableStateOf(false) }

    var isRecording by remember { mutableStateOf(false) }
    var currentProgress by remember { mutableFloatStateOf(0f) }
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

    // Apply live hardware ColorMatrix filter directly to the PreviewView layer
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

    // Bind camera when switching front/back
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
        zoomRatio = 1.0f
    }

    LaunchedEffect(zoomRatio) {
        camera?.cameraControl?.setZoomRatio(zoomRatio)
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            val startTime = System.currentTimeMillis()
            while (isRecording) {
                val elapsed = System.currentTimeMillis() - startTime
                currentProgress = (elapsed.toFloat() / selectedDurationMs).coerceIn(0f, 1f)
                if (elapsed >= selectedDurationMs) {
                    activeRecording?.stop()
                    isRecording = false
                    currentProgress = 0f
                    break
                }
                delay(16)
            }
        }
    }

    val shutterScale by animateFloatAsState(if (isRecording) 0.82f else 1.0f, label = "shutter")

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // Fullscreen Camera Preview
        AndroidView(
            factory = { previewView },
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(24.dp))
        )

// Subtle Top & Bottom Gradient Scrims for Crisp Readability
Box(
modifier = Modifier
.fillMaxWidth()
.height(140.dp)
.align(Alignment.TopCenter)
.background(
Brush.verticalGradient(
listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
)
)
)
Box(
modifier = Modifier
.fillMaxWidth()
.height(260.dp)
.align(Alignment.BottomCenter)
.background(
Brush.verticalGradient(
listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
)
)
)
// Top Segmented Timeline & Action Header
Column(
modifier = Modifier
.fillMaxWidth()
.statusBarsPadding()
.padding(horizontal = 16.dp, vertical = 12.dp)
) {
// Segmented Clip Progress Bar
Row(
modifier = Modifier
.fillMaxWidth()
.height(5.dp),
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
Spacer(modifier = Modifier.height(14.dp))
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
// Brand Pill
Row(
verticalAlignment = Alignment.CenterVertically,
modifier = Modifier
.background(Color.Black.copy(alpha = 0.45f), CircleShape)
.border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)
.padding(horizontal = 12.dp, vertical = 6.dp)
) {
Box(
modifier = Modifier
.size(7.dp)
.clip(CircleShape)
.background(if (isRecording) Color(0xFFFF3B30) else Color(0xFF34C759))
)
Spacer(modifier = Modifier.width(8.dp))
Text(
text = "IZZY CAM",
color = Color.White,
fontWeight = FontWeight.ExtraBold,
fontSize = 12.sp,
letterSpacing = 1.sp
)
if (recordedClips.isNotEmpty()) {
val totalSec = recordedClips.sumOf { it.durationMs } / 1000.0
Text(
text = "  •  ${recordedClips.size} (${String.format("%.1fs", totalSec)})",
color = Color.White.copy(alpha = 0.8f),
fontSize = 12.sp,
fontWeight = FontWeight.Medium
)
}
}
// Undo & Export Buttons
if (recordedClips.isNotEmpty() && !isRecording) {
Row(
horizontalArrangement = Arrangement.spacedBy(8.dp),
verticalAlignment = Alignment.CenterVertically
) {
Box(
modifier = Modifier
.clip(CircleShape)
.background(Color.Black.copy(alpha = 0.5f))
.border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
.clickable(enabled = !isExporting) {
recordedClips.removeLastOrNull()?.file?.delete()
}
.padding(horizontal = 12.dp, vertical = 7.dp)
) {
Text("Undo", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
}
ExportButton(
clipCount = recordedClips.size,
isExporting = isExporting,
onExport = {
isExporting = true
}
)
}
}
}
}
// Trigger Media3 Transformer Export when isExporting becomes true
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
}
// Bottom Camera Controls
Column(
modifier = Modifier
.align(Alignment.BottomCenter)
.navigationBarsPadding()
.padding(bottom = 24.dp),
horizontalAlignment = Alignment.CenterHorizontally
) {
// Lens Selector (Back Camera only)
if (!useFrontCamera) {
Row(
horizontalArrangement = Arrangement.spacedBy(6.dp),
modifier = Modifier
.background(Color.Black.copy(alpha = 0.45f), CircleShape)
.border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
.padding(4.dp)
) {
listOf(0.6f to "0.6×", 1.0f to "1×", 2.0f to "2×").forEach { (ratio, label) ->
val active = zoomRatio == ratio
Box(
modifier = Modifier
.clip(CircleShape)
.background(if (active) Color.White.copy(alpha = 0.2f) else Color.Transparent)
.clickable(enabled = !isRecording) { zoomRatio = ratio }
.padding(horizontal = 10.dp, vertical = 4.dp)
) {
Text(
text = label,
color = if (active) Color(0xFFFFD60A) else Color.White,
fontWeight = FontWeight.Bold,
fontSize = 12.sp
)
}
}
}
Spacer(modifier = Modifier.height(14.dp))
}
// Horizontal Filter Carousel
LazyRow(
contentPadding = PaddingValues(horizontal = 24.dp),
horizontalArrangement = Arrangement.spacedBy(8.dp)
) {
items(VideoFilter.entries) { filter ->
val selected = selectedFilter == filter
Box(
modifier = Modifier
.clip(CircleShape)
.background(if (selected) Color.White else Color.Black.copy(alpha = 0.45f))
.border(
1.dp,
if (selected) Color.White else Color.White.copy(alpha = 0.18f),
CircleShape
)
.clickable(enabled = !isRecording) { selectedFilter = filter }
.padding(horizontal = 14.dp, vertical = 7.dp)
) {
Text(
text = filter.label,
color = if (selected) Color.Black else Color.White,
fontSize = 12.sp,
fontWeight = FontWeight.Bold
)
}
}
}
Spacer(modifier = Modifier.height(16.dp))
// Clip Duration Pills
Row(
horizontalArrangement = Arrangement.spacedBy(10.dp),
modifier = Modifier
.background(Color.Black.copy(alpha = 0.4f), CircleShape)
.padding(horizontal = 8.dp, vertical = 4.dp)
) {
listOf(1500L to "1.5s", 3000L to "3.0s", 5000L to "5.0s").forEach { (ms, label) ->
val selected = selectedDurationMs == ms
Text(
text = label,
color = if (selected) Color(0xFFFF3B30) else Color.White.copy(alpha = 0.7f),
fontWeight = FontWeight.ExtraBold,
fontSize = 13.sp,
modifier = Modifier
.clickable(enabled = !isRecording) { selectedDurationMs = ms }
.padding(horizontal = 10.dp, vertical = 4.dp)
)
}
}
Spacer(modifier = Modifier.height(22.dp))
// Shutter Row (Spacer + Shutter + Flip Camera)
Row(
modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
Spacer(modifier = Modifier.size(46.dp))
// Shutter Button
Box(
modifier = Modifier
.size(80.dp)
.scale(shutterScale)
.border(4.dp, Color.White, CircleShape)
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
)
// Flip Camera Button
Box(
contentAlignment = Alignment.Center,
modifier = Modifier
.size(46.dp)
.clip(CircleShape)
.background(Color.Black.copy(alpha = 0.5f))
.border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
.clickable(enabled = !isRecording && !isExporting) {
useFrontCamera = !useFrontCamera
}
) {
Text("⇄", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
}
}
}
}
}
@Composable
fun ExportButton(clipCount: Int, isExporting: Boolean, onExport: () -> Unit) {
Box(
modifier = Modifier
.clip(CircleShape)
.background(Color.White)
.clickable(enabled = !isExporting) { onExport() }
.padding(horizontal = 14.dp, vertical = 7.dp)
) {
Text(
text = if (isExporting) "Saving..." else "Save ($clipCount)",
color = Color.Black,
fontSize = 12.sp,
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
        val editedItems = clips.map { clip ->
            val videoEffects = mutableListOf<Effect>()
            clip.filter.glMatrix?.let { matrix ->
                videoEffects.add(RgbMatrix { _, _ -> matrix })
            }
            EditedMediaItem.Builder(MediaItem.fromUri(clip.file.toURI().toString()))
                .setEffects(Effects(emptyList(), videoEffects))
                .build()
        }
        val sequence = EditedMediaItemSequence.Builder(editedItems).build()
        val composition = Composition.Builder(listOf(sequence)).build()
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
