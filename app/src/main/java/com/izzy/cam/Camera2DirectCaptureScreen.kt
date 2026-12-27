package com.izzy.cam

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.view.Surface
import android.view.TextureView
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private class Camera2DirectCaptureController(
    private val context: Context,
    private val onStatus: (String) -> Unit,
    private val onPhotoSaved: (Boolean, String) -> Unit
) {
    private val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val thread = HandlerThread("IzzyCam-Camera2-Test").apply { start() }
    private val handler = Handler(thread.looper)
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    private var previewSurface: Surface? = null
    private var selectedId: String? = null
    private var released = false

    fun open(id: String, textureView: TextureView) {
        closeCamera()
        selectedId = id
        if (!textureView.isAvailable) {
            onStatus("Waiting for preview surface • ID $id")
            return
        }
        try {
            val characteristics = manager.getCameraCharacteristics(id)
            val map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?: throw IllegalStateException("No stream configuration map")
            val jpegSize = map.getOutputSizes(android.graphics.ImageFormat.JPEG)
                ?.maxByOrNull { it.width.toLong() * it.height } ?: android.util.Size(1600, 1200)
            val surfaceTexture = textureView.surfaceTexture
                ?: throw IllegalStateException("Preview surface unavailable")
            surfaceTexture.setDefaultBufferSize(1280, 720)
            previewSurface = Surface(surfaceTexture)
            reader = ImageReader.newInstance(jpegSize.width, jpegSize.height, android.graphics.ImageFormat.JPEG, 2).also { imageReader ->
                imageReader.setOnImageAvailableListener({ source ->
                    val image = source.acquireNextImage() ?: return@setOnImageAvailableListener
                    val bytes = try {
                        val buffer = image.planes[0].buffer
                        ByteArray(buffer.remaining()).also(buffer::get)
                    } finally {
                        image.close()
                    }
                    handler.post { saveJpeg(bytes, id) }
                }, handler)
            }
            onStatus("Opening Camera2 ID $id • JPEG ${jpegSize.width}×${jpegSize.height}")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                manager.openCamera(id, object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        if (released || selectedId != id) { camera.close(); return }
                        device = camera
                        createPreviewSession(camera, id)
                    }
                    override fun onDisconnected(camera: CameraDevice) {
                        camera.close()
                        if (device === camera) device = null
                        onStatus("ID $id disconnected")
                    }
                    override fun onError(camera: CameraDevice, error: Int) {
                        camera.close()
                        if (device === camera) device = null
                        onStatus("ID $id open error: ${cameraError(error)}")
                    }
                }, handler)
            } else {
                manager.openCamera(id, object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        device = camera
                        createPreviewSession(camera, id)
                    }
                    override fun onDisconnected(camera: CameraDevice) { camera.close(); onStatus("ID $id disconnected") }
                    override fun onError(camera: CameraDevice, error: Int) { camera.close(); onStatus("ID $id open error: ${cameraError(error)}") }
                }, handler)
            }
        } catch (error: Exception) {
            onStatus("ID $id unavailable: ${error.javaClass.simpleName}: ${error.message ?: "no details"}")
        }
    }

    private fun createPreviewSession(camera: CameraDevice, id: String) {
        val preview = previewSurface ?: return
        val jpeg = reader?.surface ?: return
        try {
            camera.createCaptureSession(listOf(preview, jpeg), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(configured: CameraCaptureSession) {
                    if (released || selectedId != id) { configured.close(); return }
                    session = configured
                    try {
                        val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                            addTarget(preview)
                            set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                            set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                        }.build()
                        configured.setRepeatingRequest(request, null, handler)
                        onStatus("PREVIEW RUNNING • CAMERA2 ID $id")
                    } catch (error: Exception) {
                        onStatus("ID $id preview failed: ${error.message}")
                    }
                }
                override fun onConfigureFailed(configured: CameraCaptureSession) {
                    onStatus("ID $id session configuration failed")
                }
            }, handler)
        } catch (error: Exception) {
            onStatus("ID $id session error: ${error.message}")
        }
    }

    fun capture() {
        val camera = device ?: run { onStatus("No camera is open"); return }
        val activeSession = session ?: run { onStatus("Preview is not ready"); return }
        val jpeg = reader?.surface ?: run { onStatus("JPEG output is unavailable"); return }
        try {
            val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(jpeg)
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                set(CaptureRequest.JPEG_ORIENTATION, 90)
            }.build()
            activeSession.capture(request, object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureFailed(session: CameraCaptureSession, request: CaptureRequest, failure: android.hardware.camera2.CaptureFailure) {
                    onStatus("Capture failed • reason ${failure.reason}")
                }
            }, handler)
            onStatus("Capturing from Camera2 ID ${selectedId ?: "?"}…")
        } catch (error: Exception) {
            onStatus("Capture request failed: ${error.message}")
        }
    }

    private fun saveJpeg(bytes: ByteArray, id: String) {
        var uri: android.net.Uri? = null
        try {
            val name = "IZZY_CAM2_${id}_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/Izzy Cam")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore insert failed")
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("Could not write JPEG")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                context.contentResolver.update(uri, ready, null, null)
            }
            onPhotoSaved(true, "Saved Camera2 ID $id photo")
        } catch (error: Exception) {
            uri?.let { runCatching { context.contentResolver.delete(it, null, null) } }
            onPhotoSaved(false, "JPEG save failed: ${error.message}")
        }
    }

    private fun cameraError(error: Int): String = when (error) {
        CameraDevice.StateCallback.ERROR_CAMERA_IN_USE -> "camera in use"
        CameraDevice.StateCallback.ERROR_MAX_CAMERAS_IN_USE -> "maximum cameras in use"
        CameraDevice.StateCallback.ERROR_CAMERA_DISABLED -> "camera disabled"
        CameraDevice.StateCallback.ERROR_CAMERA_DEVICE -> "device error"
        CameraDevice.StateCallback.ERROR_CAMERA_SERVICE -> "camera service error"
        else -> "code $error"
    }

    private fun closeCamera() {
        runCatching { session?.stopRepeating() }
        runCatching { session?.close() }
        session = null
        runCatching { device?.close() }
        device = null
        runCatching { reader?.close() }
        reader = null
        runCatching { previewSurface?.release() }
        previewSurface = null
    }

    fun release() {
        released = true
        closeCamera()
        thread.quitSafely()
    }
}

@Composable
fun Camera2DirectCaptureScreen(discoveryReport: Camera2DiscoveryReport, initialCameraId: String? = null, onClose: () -> Unit) {
    val context = LocalContext.current
    // Direct open is only attempted for standalone IDs. Physical child cameras need
    // their parent logical camera's output-routing API and are intentionally excluded here.
    val testableEntries = remember(discoveryReport) {
        discoveryReport.entries.filter { it.metadataAvailable && it.parentLogicalId == null }
            .distinctBy { it.cameraId }
            .sortedBy { if (it.discoverySource == "CANDIDATE ID PROBE") 0 else 1 }
    }
    val status = remember { mutableStateOf("Select a candidate camera ID to test") }
    val savedMessage = remember { mutableStateOf("") }
    val selectedId = remember(testableEntries, initialCameraId) { mutableStateOf(initialCameraId?.takeIf { id -> testableEntries.any { it.cameraId == id } } ?: testableEntries.firstOrNull()?.cameraId.orEmpty()) }
    val textureView = remember { TextureView(context) }
    val controller = remember {
        Camera2DirectCaptureController(
            context,
            { status.value = it },
            { success, message ->
                savedMessage.value = message
                if (success) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                else status.value = message
            }
        )
    }
    LaunchedEffect(selectedId.value) {
        if (selectedId.value.isNotBlank() && textureView.isAvailable) controller.open(selectedId.value, textureView)
    }
    DisposableEffect(controller) {
        onDispose { controller.release() }
    }
    Column(Modifier.fillMaxSize().background(Color.Black).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("CAMERA2 DEVICE TEST", color = Color.White, fontSize = 15.sp)
            Text("CLOSE ✕", color = Color(0xFFC8E655), fontSize = 12.sp, modifier = Modifier.clickable { onClose() }.padding(8.dp))
        }
        Text("Direct Camera2 open • CameraX engine remains separate", color = Color.LightGray, fontSize = 10.sp)
        if (testableEntries.isEmpty()) {
            Text("No standalone cameras with readable metadata were discovered. Check Settings → Camera2 diagnostics.", color = Color(0xFFFFC66D), fontSize = 11.sp)
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                testableEntries.forEach { entry ->
                    Text(
                        if (selectedId.value == entry.cameraId) "● ID ${entry.cameraId}" else "○ ID ${entry.cameraId}",
                        color = if (selectedId.value == entry.cameraId) Color(0xFFC8E655) else Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFF202020))
                            .clickable { selectedId.value = entry.cameraId }.padding(10.dp)
                    )
                }
            }
            testableEntries.firstOrNull { it.cameraId == selectedId.value }?.let { entry ->
                Text("${entry.discoverySource} • ${entry.focalLengthsMm.joinToString { "${it}mm" }.ifBlank { "focal length unavailable" }}", color = Color.LightGray, fontSize = 9.sp)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF111111))) {
            AndroidView(
                factory = {
                    textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                            selectedId.value.takeIf { it.isNotBlank() }?.let { controller.open(it, textureView) }
                        }
                        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit
                        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = true
                        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                    }
                    textureView
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        Text(status.value, color = Color.White, fontSize = 11.sp)
        if (savedMessage.value.isNotBlank()) Text(savedMessage.value, color = Color(0xFFC8E655), fontSize = 10.sp)
        Spacer(Modifier.height(12.dp))
        Text(
            "TAKE PHOTO",
            color = Color.Black,
            fontSize = 14.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(30.dp))
                .background(Color(0xFFC8E655))
                .clickable { controller.capture() }
                .padding(horizontal = 34.dp, vertical = 15.dp)
        )
    }
}
