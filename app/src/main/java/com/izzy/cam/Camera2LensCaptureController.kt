package com.izzy.cam

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal class Camera2LensCaptureController(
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
    private var openingId: String? = null
    private var activeAfMode: Int = CaptureRequest.CONTROL_AF_MODE_OFF
    private var released = false

    fun open(id: String, textureView: TextureView) {
        if (selectedId == id && (device != null || openingId == id)) return
        closeCamera()
        selectedId = id
        if (!textureView.isAvailable) {
            onStatus("Waiting for preview surface • ID $id")
            return
        }
        try {
            val characteristics = manager.getCameraCharacteristics(id)
            val supportedAfModes = characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.toList().orEmpty()
            activeAfMode = when {
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE in supportedAfModes -> CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                CaptureRequest.CONTROL_AF_MODE_AUTO in supportedAfModes -> CaptureRequest.CONTROL_AF_MODE_AUTO
                else -> CaptureRequest.CONTROL_AF_MODE_OFF
            }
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
            openingId = id
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                manager.openCamera(id, object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        if (released || selectedId != id) { camera.close(); return }
                        openingId = null
                        device = camera
                        createPreviewSession(camera, id)
                    }
                    override fun onDisconnected(camera: CameraDevice) {
                        openingId = null
                        camera.close()
                        if (device === camera) device = null
                        onStatus("ID $id disconnected")
                    }
                    override fun onError(camera: CameraDevice, error: Int) {
                        openingId = null
                        camera.close()
                        if (device === camera) device = null
                        onStatus("ID $id open error: ${cameraError(error)}")
                    }
                }, handler)
            } else {
                manager.openCamera(id, object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        openingId = null
                        device = camera
                        createPreviewSession(camera, id)
                    }
                    override fun onDisconnected(camera: CameraDevice) { openingId = null; camera.close(); onStatus("ID $id disconnected") }
                    override fun onError(camera: CameraDevice, error: Int) { openingId = null; camera.close(); onStatus("ID $id open error: ${cameraError(error)}") }
                }, handler)
            }
        } catch (error: Exception) {
            openingId = null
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
                            set(CaptureRequest.CONTROL_AF_MODE, activeAfMode)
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
        val camera = device ?: run { onPhotoSaved(false, "Selected lens is not ready yet"); return }
        val activeSession = session ?: run { onPhotoSaved(false, "Selected lens preview is not ready"); return }
        val jpeg = reader?.surface ?: run { onPhotoSaved(false, "JPEG output is unavailable"); return }
        try {
            val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(jpeg)
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                set(CaptureRequest.JPEG_ORIENTATION, 90)
            }.build()
            activeSession.capture(request, object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureFailed(session: CameraCaptureSession, request: CaptureRequest, failure: android.hardware.camera2.CaptureFailure) {
                    onPhotoSaved(false, "Photo capture failed • reason ${failure.reason}")
                }
            }, handler)
            onStatus("Capturing from Camera2 ID ${selectedId ?: "?"}…")
        } catch (error: Exception) {
            onPhotoSaved(false, "Photo capture failed: ${error.message}")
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
        openingId = null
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

    fun close() {
        selectedId = null
        closeCamera()
    }

    fun release() {
        released = true
        closeCamera()
        thread.quitSafely()
    }
}
