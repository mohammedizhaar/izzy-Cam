package com.izzy.cam

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.effects.OverlayEffect
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

enum class VideoFilter(val label: String, val matrix: FloatArray?) {
    CLEAN("Clean", null),
    NOIR("B&W", floatArrayOf(
        0.33f, 0.33f, 0.33f, 0f, 0f,
        0.33f, 0.33f, 0.33f, 0f, 0f,
        0.33f, 0.33f, 0.33f, 0f, 0f,
        0f,    0f,    0f,    1f, 0f
    )),
    WARM16("16mm", floatArrayOf(
        1.15f, 0.05f, 0f,    0f, 10f,
        0.02f, 1.05f, 0f,    0f, 5f,
        0f,    0f,    0.82f, 0f, 0f,
        0f,    0f,    0f,    1f, 0f
    )),
    FLAT("Flat", floatArrayOf(
        0.85f, 0.05f, 0.05f, 0f, 15f,
        0.05f, 0.85f, 0.05f, 0f, 15f,
        0.05f, 0.05f, 0.85f, 0f, 15f,
        0f,    0f,    0f,    1f, 0f
    ))
}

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
            Button(onClick = {
                launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
            }) {
                Text("Grant Camera & Mic Permissions")
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
fun IzzyCameraScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var selectedDurationMs by remember { mutableLongStateOf(3000L) }
    var selectedFilter by remember { mutableStateOf(VideoFilter.CLEAN) }
    var zoomRatio by remember { mutableFloatStateOf(1.0f) }

    var isRecording by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    val recordedClips = remember { mutableStateListOf<File>() }
    var isStitching by remember { mutableStateOf(false) }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    val previewView = remember { PreviewView(context) }

    LaunchedEffect(selectedFilter) {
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

        val useCaseGroupBuilder = UseCaseGroup.Builder()
            .addUseCase(preview)
            .addUseCase(vc)

        selectedFilter.matrix?.let { matrixValues ->
            val overlayEffect = OverlayEffect(
                CameraEffect.PREVIEW or CameraEffect.VIDEO_CAPTURE,
                0,
                Handler(Looper.getMainLooper())
            ) {}
            val paint = Paint().apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix(matrixValues))
            }
            overlayEffect.setOnDrawListener { frame ->
                val canvas = frame.overlayCanvas
                canvas.drawPaint(paint)
                true
            }
            useCaseGroupBuilder.addEffect(overlayEffect)
        }

        camera = cameraProvider.bindToLifecycle(
            lifecycleOwner,
            CameraSelector.DEFAULT_BACK_CAMERA,
            useCaseGroupBuilder.build()
        )
        camera?.cameraControl?.setZoomRatio(zoomRatio)
    }

    LaunchedEffect(zoomRatio) {
        camera?.cameraControl?.setZoomRatio(zoomRatio)
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            val startTime = System.currentTimeMillis()
            while (isRecording) {
                val elapsed = System.currentTimeMillis() - startTime
                progress = (elapsed.toFloat() / selectedDurationMs).coerceIn(0f, 1f)
                if (elapsed >= selectedDurationMs) {
                    activeRecording?.stop()
                    isRecording = false
                    progress = 0f
                    break
                }
                delay(16)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(16.dp)
        ) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = Color.Red,
                trackColor = Color.White.copy(alpha = 0.3f)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "IZZY CAM • ${recordedClips.size} CLIPS",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )

                if (recordedClips.isNotEmpty() && !isRecording) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                recordedClips.removeLastOrNull()?.delete()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = Color.White)
                        ) {
                            Text("Undo")
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    isStitching = true
                                    val saved = stitchClipsToGallery(context, recordedClips.toList())
                                    recordedClips.forEach { it.delete() }
recordedClips.clear()
isStitching = false
Toast.makeText(
context,
if (saved) "Saved Izzy Cam video to Gallery!" else "Stitch failed",
Toast.LENGTH_SHORT
).show()
}
},
colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
) {
Text(if (isStitching) "Stitching..." else "Stitch (${recordedClips.size})")
}
}
}
}
}
Column(
modifier = Modifier
.align(Alignment.BottomCenter)
.navigationBarsPadding()
.padding(bottom = 24.dp),
horizontalAlignment = Alignment.CenterHorizontally
) {
Row(
horizontalArrangement = Arrangement.spacedBy(12.dp),
modifier = Modifier
.background(Color.Black.copy(alpha = 0.45f), CircleShape)
.padding(horizontal = 12.dp, vertical = 4.dp)
) {
listOf(0.6f to "0.6x", 1.0f to "1x", 2.0f to "2x").forEach { (ratio, label) ->
Text(
text = label,
color = if (zoomRatio == ratio) Color.Yellow else Color.White,
fontWeight = FontWeight.Bold,
fontSize = 13.sp,
modifier = Modifier
.clickable(enabled = !isRecording) { zoomRatio = ratio }
.padding(6.dp)
)
}
}
Spacer(modifier = Modifier.height(14.dp))
Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
VideoFilter.entries.forEach { filter ->
val selected = selectedFilter == filter
Text(
text = filter.label,
color = if (selected) Color.Black else Color.White,
fontSize = 12.sp,
fontWeight = FontWeight.SemiBold,
modifier = Modifier
.clip(RoundedCornerShape(16.dp))
.background(if (selected) Color.White else Color.Black.copy(alpha = 0.5f))
.clickable(enabled = !isRecording) { selectedFilter = filter }
.padding(horizontal = 12.dp, vertical = 6.dp)
)
}
}
Spacer(modifier = Modifier.height(14.dp))
Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
listOf(1500L to "1.5s", 3000L to "3s", 5000L to "5s").forEach { (ms, label) ->
val selected = selectedDurationMs == ms
Text(
text = label,
color = if (selected) Color.Red else Color.White.copy(alpha = 0.7f),
fontWeight = FontWeight.Bold,
fontSize = 14.sp,
modifier = Modifier
.clickable(enabled = !isRecording) { selectedDurationMs = ms }
.padding(horizontal = 8.dp, vertical = 4.dp)
)
}
}
Spacer(modifier = Modifier.height(20.dp))
Box(
contentAlignment = Alignment.Center,
modifier = Modifier
.size(76.dp)
.border(4.dp, Color.White, CircleShape)
.padding(6.dp)
.clip(CircleShape)
.background(if (isRecording) Color.Red else Color.White)
.clickable(enabled = !isRecording && !isStitching) {
val vc = videoCapture ?: return@clickable
val clipFile = File(context.cacheDir, "izzy_clip_${System.currentTimeMillis()}.mp4")
val outputOptions = FileOutputOptions.Builder(clipFile).build()
activeRecording = vc.output
.prepareRecording(context, outputOptions)
.withAudioEnabled()
.start(ContextCompat.getMainExecutor(context)) { event ->
when (event) {
is VideoRecordEvent.Start -> isRecording = true
is VideoRecordEvent.Finalize -> {
isRecording = false
progress = 0f
if (!event.hasError()) {
recordedClips.add(clipFile)
} else {
clipFile.delete()
}
}
}
}
}
)
}
}
}
suspend fun stitchClipsToGallery(context: Context, clips: List<File>): Boolean = withContext(Dispatchers.IO) {
if (clips.isEmpty()) return@withContext false
val tempOut = File(context.cacheDir, "izzy_stitched_${System.currentTimeMillis()}.mp4")
try {
val muxer = MediaMuxer(tempOut.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
var videoTrackIndex = -1
var audioTrackIndex = -1
val firstExtractor = MediaExtractor()
firstExtractor.setDataSource(clips[0].absolutePath)
for (i in 0 until firstExtractor.trackCount) {
val format = firstExtractor.getTrackFormat(i)
val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
if (mime.startsWith("video/") && videoTrackIndex == -1) {
videoTrackIndex = muxer.addTrack(format)
} else if (mime.startsWith("audio/") && audioTrackIndex == -1) {
audioTrackIndex = muxer.addTrack(format)
}
}
firstExtractor.release()
muxer.start()
val buffer = ByteBuffer.allocate(1024 * 1024)
val bufferInfo = MediaCodec.BufferInfo()
var videoPtsOffset = 0L
var audioPtsOffset = 0L
for (clip in clips) {
val extractor = MediaExtractor()
extractor.setDataSource(clip.absolutePath)
var maxVideoPts = 0L
var maxAudioPts = 0L
for (i in 0 until extractor.trackCount) {
val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
val targetTrack = when {
mime.startsWith("video/") -> videoTrackIndex
mime.startsWith("audio/") -> audioTrackIndex
else -> -1
}
if (targetTrack == -1) continue
extractor.selectTrack(i)
while (true) {
val sampleSize = extractor.readSampleData(buffer, 0)
if (sampleSize < 0) break
val sampleTime = extractor.sampleTime
bufferInfo.offset = 0
bufferInfo.size = sampleSize
bufferInfo.flags = extractor.sampleFlags
if (targetTrack == videoTrackIndex) {
bufferInfo.presentationTimeUs = videoPtsOffset + sampleTime
if (sampleTime > maxVideoPts) maxVideoPts = sampleTime
} else {
bufferInfo.presentationTimeUs = audioPtsOffset + sampleTime
if (sampleTime > maxAudioPts) maxAudioPts = sampleTime
}
muxer.writeSampleData(targetTrack, buffer, bufferInfo)
extractor.advance()
}
extractor.unselectTrack(i)
}
videoPtsOffset += maxVideoPts + 33333L
audioPtsOffset += maxAudioPts + 23219L
extractor.release()
}
muxer.stop()
muxer.release()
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
true
} catch (e: Exception) {
e.printStackTrace()
tempOut.delete()
false
}
}
