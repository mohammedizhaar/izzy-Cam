package com.izzy.cam

import android.content.ContentValues
import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.util.Size
import android.view.Surface
import android.view.TextureView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal class Camera2LensCaptureController(
    private val context: Context,
    private val onStatus: (String) -> Unit,
    private val onPhotoSaved: (Boolean, String) -> Unit,
    private val onRecordingState: (Boolean) -> Unit,
    private val onVideoSaved: (Boolean, String) -> Unit
) {
    private val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val thread = HandlerThread("IzzyCam-Camera2").apply { start() }
    private val handler = Handler(thread.looper)
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    private var previewSurface: Surface? = null
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var selectedId: String? = null
    private var openingId: String? = null
    private var activeAfMode: Int = CaptureRequest.CONTROL_AF_MODE_OFF
    @Volatile private var stabilizationMode: String = "OFF"
    @Volatile private var manualShutterNorm: Float? = null
    @Volatile private var manualIsoNorm: Float? = null
    @Volatile private var manualEvNorm: Float? = 0.5f
    @Volatile private var manualFocusNorm: Float? = null
    @Volatile private var manualFps: Int = 24
    @Volatile private var manualPhotoMode: Boolean = false
    private var activeVideo = false
    private var activeVlogMode = true
    private var activeVideoLandscape = false
    @Volatile private var pendingFrameCallback: ((ByteArray?) -> Unit)? = null
    @Volatile private var photoFilter: FilmFilter = FilmFilter.NATURAL
    @Volatile private var photoAdjustments: FilmLookAdjustments = FilmLookAdjustments()
    @Volatile private var saveOriginalPhoto: Boolean = false
    @Volatile private var videoFilter: FilmFilter = FilmFilter.NATURAL
    @Volatile private var videoAdjustments: FilmLookAdjustments = FilmLookAdjustments()
    @Volatile private var saveOriginalVideo: Boolean = false
    private var videoGradeStartedAtMs: Long = 0L
    private val videoGradeTimeline = mutableListOf<VideoGradeSegment>()

    fun setVideoGrade(filter: FilmFilter, adjustments: FilmLookAdjustments, saveOriginal: Boolean) {
        val changed = filter != videoFilter || adjustments != videoAdjustments
        videoFilter = filter
        videoAdjustments = adjustments
        saveOriginalVideo = saveOriginal
        if (changed) handler.post {
            if (activeVideo && videoGradeStartedAtMs > 0L) {
                val elapsed = (android.os.SystemClock.elapsedRealtime() - videoGradeStartedAtMs).coerceAtLeast(0L)
                val last = videoGradeTimeline.lastOrNull()
                if (last != null && (last.filter != filter || last.settings != adjustments)) {
                    videoGradeTimeline[videoGradeTimeline.lastIndex] = last.copy(endMs = elapsed.coerceAtLeast(last.startMs + 1L))
                    videoGradeTimeline.add(VideoGradeSegment(elapsed, Long.MAX_VALUE, filter, adjustments))
                }
            }
        }
    }

    fun setPhotoGrade(filter: FilmFilter, adjustments: FilmLookAdjustments, saveOriginal: Boolean) {
        photoFilter = filter
        photoAdjustments = adjustments
        saveOriginalPhoto = saveOriginal
    }

    private var released = false

    fun setStabilizationMode(mode: String) {
        stabilizationMode = mode
        handler.post {
            val camera = device ?: return@post
            val activeSession = session ?: return@post
            val preview = previewSurface ?: return@post
            if (activeVideo) return@post
            runCatching {
                val id = selectedId ?: return@runCatching
                val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                    addTarget(preview)
                    set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                    applyManualControls(this, id)
                    applyStabilization(this)
                }.build()
                activeSession.setRepeatingRequest(request, null, handler)
            }
        }
    }

    fun setManualControls(
        shutterNorm: Float?,
        isoNorm: Float?,
        evNorm: Float?,
        focusNorm: Float?,
        fps: Int,
        photoMode: Boolean
    ) {
        manualShutterNorm = shutterNorm
        manualIsoNorm = isoNorm
        manualEvNorm = evNorm
        manualFocusNorm = focusNorm
        manualFps = fps.coerceAtLeast(1)
        manualPhotoMode = photoMode
        handler.post {
            val camera = device ?: return@post
            val activeSession = session ?: return@post
            val preview = previewSurface ?: return@post
            if (activeVideo) return@post
            runCatching {
                val id = selectedId ?: return@runCatching
                val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                    addTarget(preview)
                    set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                    applyManualControls(this, id)
                    applyStabilization(this)
                }.build()
                activeSession.setRepeatingRequest(request, null, handler)
            }.onFailure { onStatus("Manual controls unavailable: ${it.message}") }
        }
    }

    private fun applyManualControls(builder: CaptureRequest.Builder, id: String) {
        val chars = manager.getCameraCharacteristics(id)
        val capabilities = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()
        val manualSensor = CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR in capabilities
        val exposureRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val sensitivityRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val maxFrameDuration = chars.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION) ?: 1_000_000_000L
        val frameIntervalNs = 1_000_000_000L / manualFps.coerceAtLeast(1)
        val useManualExposure = manualSensor && exposureRange != null && sensitivityRange != null &&
            (manualShutterNorm != null || manualIsoNorm != null)

        if (useManualExposure) {
            val exposure = exposureRange ?: return
            val sensitivity = sensitivityRange ?: return
            val minExposure = exposure.lower.coerceAtLeast(1L)
            val frameLimit = if (manualPhotoMode) 30_000_000_000L else frameIntervalNs
            val maxExposure = minOf(exposure.upper, maxFrameDuration, frameLimit).coerceAtLeast(minExposure)
            val exposureNs = manualShutterNorm?.let { norm ->
                val minLog = kotlin.math.ln(minExposure.toDouble())
                val maxLog = kotlin.math.ln(maxExposure.toDouble())
                kotlin.math.exp(minLog + norm.coerceIn(0f, 1f) * (maxLog - minLog)).toLong()
            } ?: frameIntervalNs.coerceIn(minExposure, maxExposure)
            val iso = manualIsoNorm?.let { norm ->
                (sensitivity.lower + norm.coerceIn(0f, 1f) *
                    (sensitivity.upper - sensitivity.lower)).toInt()
            } ?: 400.coerceIn(sensitivity.lower, sensitivity.upper)
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, exposureNs.coerceIn(minExposure, maxExposure))
            builder.set(CaptureRequest.SENSOR_SENSITIVITY, iso.coerceIn(sensitivity.lower, sensitivity.upper))
            builder.set(CaptureRequest.SENSOR_FRAME_DURATION, maxOf(exposureNs, frameIntervalNs).coerceAtMost(maxFrameDuration))
        } else {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            val evRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
            val evStep = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)
            if (manualEvNorm != null && evRange != null && evStep != null && evRange.upper > evRange.lower) {
                val index = (evRange.lower + manualEvNorm!!.coerceIn(0f, 1f) *
                    (evRange.upper - evRange.lower)).roundToInt()
                builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, index.coerceIn(evRange.lower, evRange.upper))
            } else {
                builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, 0)
            }
        }

        val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
        if (manualFocusNorm != null && minFocus > 0f) {
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, (manualFocusNorm!!.coerceIn(0f, 1f) * minFocus))
        } else {
            builder.set(CaptureRequest.CONTROL_AF_MODE, activeAfMode)
        }
    }

    private fun applyStabilization(builder: CaptureRequest.Builder) {
        builder.set(
            CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
            if (stabilizationMode == "OIS") CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
            else CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF
        )
        builder.set(
            CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
            if (stabilizationMode == "EIS") CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
            else CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
        )
    }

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
                ?.maxByOrNull { it.width.toLong() * it.height }
                ?: throw IllegalStateException("JPEG output is not supported")
            val surfaceTexture = textureView.surfaceTexture
                ?: throw IllegalStateException("Preview surface unavailable")
            // Match the preview stream to the actual TextureView shape instead
            // of forcing every auxiliary camera into a 16:9 buffer. Some UW and
            // macro modules expose different native preview aspect ratios; a
            // mismatched fixed buffer can make the live image appear stretched.
            val previewSizes = map.getOutputSizes(android.graphics.SurfaceTexture::class.java)
                ?.toList().orEmpty()
            val viewWidth = textureView.width.coerceAtLeast(1)
            val viewHeight = textureView.height.coerceAtLeast(1)
            // Compare against the view's shape after accounting for the sensor
            // orientation. Auxiliary modules can report different orientations.
            val sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
            val viewRatio = if (sensorOrientation % 180 != 0) {
                viewHeight.toDouble() / viewWidth.coerceAtLeast(1).toDouble()
            } else {
                viewWidth.toDouble() / viewHeight.coerceAtLeast(1).toDouble()
            }
            val previewSize = previewSizes.minByOrNull { size ->
                val ratio = size.width.toDouble() / size.height.toDouble()
                val ratioPenalty = kotlin.math.abs(kotlin.math.ln(ratio / viewRatio))
                val resolutionPenalty = kotlin.math.abs(
                    kotlin.math.ln((size.width.toDouble() * size.height) /
                        (viewWidth.toDouble() * viewHeight).coerceAtLeast(1.0))
                ) * 0.08
                ratioPenalty + resolutionPenalty
            } ?: throw IllegalStateException("Preview output is not supported")
            surfaceTexture.setDefaultBufferSize(previewSize.width, previewSize.height)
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
                    val frameCallback = pendingFrameCallback
                    if (frameCallback != null) {
                        pendingFrameCallback = null
                        frameCallback(bytes)
                    } else {
                        handler.post { saveJpeg(bytes, id) }
                    }
                }, handler)
            }
            onStatus("Opening Camera2 ID $id • JPEG ${jpegSize.width}×${jpegSize.height}")
            openingId = id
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
                            applyManualControls(this, id)
                            applyStabilization(this)
                        }.build()
                        configured.setRepeatingRequest(request, null, handler)
                        onStatus("PREVIEW RUNNING • CAMERA2 ID $id")
                    } catch (error: Exception) {
                        onStatus("ID $id preview failed: ${error.message}")
                    }
                }
                override fun onConfigureFailed(configured: CameraCaptureSession) {
                    onStatus("ID $id preview session configuration failed")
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
        val preview = previewSurface ?: run { onPhotoSaved(false, "Preview surface is unavailable"); return }
        if (activeVideo) { onPhotoSaved(false, "Stop video before taking a photo"); return }
        try {
            val id = selectedId ?: return
            val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(preview)
                addTarget(jpeg)
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                applyManualControls(this, id)
                set(CaptureRequest.JPEG_ORIENTATION, 90)
            }.build()
            activeSession.capture(request, object : CameraCaptureSession.CaptureCallback() {
                private fun restorePreview() {
                    runCatching {
                        val previewRequest = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                            addTarget(preview)
                            set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                            applyManualControls(this, id)
                            applyStabilization(this)
                        }.build()
                        activeSession.setRepeatingRequest(previewRequest, null, handler)
                    }
                }
                override fun onCaptureCompleted(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    result: android.hardware.camera2.TotalCaptureResult
                ) {
                    restorePreview()
                }
                override fun onCaptureFailed(session: CameraCaptureSession, request: CaptureRequest, failure: android.hardware.camera2.CaptureFailure) {
                    restorePreview()
                    onPhotoSaved(false, "Photo capture failed • reason ${failure.reason}")
                }
            }, handler)
            onStatus("Capturing from Camera2 ID ${id}…")
        } catch (error: Exception) {
            onPhotoSaved(false, "Photo capture failed: ${error.message}")
        }
    }

    fun captureTimelapseFrame(outputFile: File, onComplete: (Boolean) -> Unit) {
        handler.post {
            val camera = device
            val activeSession = session
            val jpeg = reader?.surface
            val preview = previewSurface
            val id = selectedId
            if (camera == null || activeSession == null || jpeg == null || preview == null || id == null || activeVideo) {
                onComplete(false)
                return@post
            }
            if (pendingFrameCallback != null) {
                onComplete(false)
                return@post
            }
            pendingFrameCallback = { bytes ->
                val saved = runCatching {
                    if (bytes == null || bytes.isEmpty()) false
                    else {
                        outputFile.parentFile?.mkdirs()
                        outputFile.writeBytes(bytes)
                        outputFile.length() > 0L
                    }
                }.getOrDefault(false)
                onComplete(saved)
            }
            try {
                val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                    addTarget(preview)
                    addTarget(jpeg)
                    set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                    applyManualControls(this, id)
                    set(CaptureRequest.JPEG_ORIENTATION, 90)
                }.build()
                activeSession.capture(request, object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureFailed(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        failure: android.hardware.camera2.CaptureFailure
                    ) {
                        pendingFrameCallback?.let { callback ->
                            pendingFrameCallback = null
                            callback(null)
                        }
                    }
                }, handler)
            } catch (_: Exception) {
                pendingFrameCallback?.let { callback ->
                    pendingFrameCallback = null
                    callback(null)
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    fun startVideo(fps: Int, record1080p: Boolean, deviceOrientationDegrees: Int, vlogMode: Boolean = true) {
        handler.post {
            val camera = device
            val preview = previewSurface
            val id = selectedId
            if (camera == null || preview == null || id == null) {
                onVideoSaved(false, "Selected lens preview is not ready")
                return@post
            }
            if (activeVideo) return@post
            try {
                val chars = manager.getCameraCharacteristics(id)
                val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    ?: throw IllegalStateException("No stream configuration map")
                val videoSizes = map.getOutputSizes(MediaRecorder::class.java)?.toList().orEmpty()
                if (videoSizes.isEmpty()) throw IllegalStateException("This lens exposes no MediaRecorder video output")
                val targetShortEdge = if (record1080p) 1080 else 720
                fun longEdge(size: Size) = max(size.width, size.height)
                fun shortEdge(size: Size) = min(size.width, size.height)
                fun aspectDistance(size: Size): Float =
                    abs(longEdge(size).toFloat() / shortEdge(size).coerceAtLeast(1) - (16f / 9f))
                val exactSixteenNine = videoSizes.filter { aspectDistance(it) <= 0.015f }
                val sizeCandidates = exactSixteenNine.ifEmpty { videoSizes }
                val size = sizeCandidates
                    .filter { shortEdge(it) <= targetShortEdge }
                    .maxByOrNull { it.width.toLong() * it.height }
                    ?: sizeCandidates.minByOrNull { abs(shortEdge(it) - targetShortEdge) }!!
                val sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
                val lensFacing = chars.get(CameraCharacteristics.LENS_FACING)
                val deviceOrientation = (((deviceOrientationDegrees + 45) / 90) * 90) % 360
                val orientationHint = if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) {
                    (sensorOrientation + deviceOrientation) % 360
                } else {
                    (sensorOrientation - deviceOrientation + 360) % 360
                }
                val rotatesVideo = orientationHint == 90 || orientationHint == 270
                activeVideoLandscape = if (rotatesVideo) size.height > size.width else size.width > size.height
                val selectedAspect = String.format(
                    Locale.US, "%.2f:1",
                    longEdge(size).toFloat() / shortEdge(size).coerceAtLeast(1)
                )
                val fpsRanges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)?.toList().orEmpty()
                val fpsRange = fpsRanges.filter { fps in it.lower..it.upper }
                    .minByOrNull { it.upper - it.lower }
                    ?: fpsRanges.minByOrNull { kotlin.math.abs(it.upper - fps) }
                val chosenFps = fpsRange?.let { fps.coerceIn(it.lower, it.upper) } ?: fps.coerceAtLeast(15)
                val fileName = "IZZY_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.mp4"
                val temp = File(context.cacheDir, fileName)
                val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
                mediaRecorder.apply {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                    setVideoSource(MediaRecorder.VideoSource.SURFACE)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setOutputFile(temp.absolutePath)
                    setVideoEncodingBitRate(if (size.height >= 1080) 12_000_000 else 6_000_000)
                    setVideoFrameRate(chosenFps.coerceAtLeast(15))
                    setVideoSize(size.width, size.height)
                    setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioEncodingBitRate(128000)
                    setAudioSamplingRate(44100)
                    setOrientationHint(orientationHint)
                    prepare()
                }
                val recorderSurface = mediaRecorder.surface
                session?.close()
                session = null
                camera.createCaptureSession(listOf(preview, recorderSurface), object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(configured: CameraCaptureSession) {
                        if (released || selectedId != id) {
                            configured.close()
                            mediaRecorder.release()
                            temp.delete()
                            return
                        }
                        try {
                            val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                                addTarget(preview)
                                addTarget(recorderSurface)
                                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                                applyManualControls(this, id)
                                if ((manualShutterNorm == null && manualIsoNorm == null) &&
                                    chars.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE) == true
                                ) {
                                    set(CaptureRequest.CONTROL_AE_LOCK, true)
                                }
                                fpsRange?.let { set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
                                applyStabilization(this)
                            }.build()
                            configured.setRepeatingRequest(request, null, handler)
                            mediaRecorder.start()
                            session = configured
                            recorder = mediaRecorder
                            recordingFile = temp
                            activeVlogMode = vlogMode
                            activeVideo = true
                            videoGradeStartedAtMs = android.os.SystemClock.elapsedRealtime()
                            videoGradeTimeline.clear()
                            videoGradeTimeline.add(VideoGradeSegment(0L, Long.MAX_VALUE, videoFilter, videoAdjustments))
                            onRecordingState(true)
                            onStatus("RECORDING • CAMERA2 ID $id • ${size.width}×${size.height} • ${selectedAspect} • ${chosenFps}FPS • rotation ${orientationHint}°")
                        } catch (error: Exception) {
                            configured.close()
                            runCatching { mediaRecorder.reset(); mediaRecorder.release() }
                            temp.delete()
                            onRecordingState(false)
                            onVideoSaved(false, "Could not start video: ${error.message}")
                            createPreviewSession(camera, id)
                        }
                    }
                    override fun onConfigureFailed(configured: CameraCaptureSession) {
                        configured.close()
                        runCatching { mediaRecorder.reset(); mediaRecorder.release() }
                        temp.delete()
                        onRecordingState(false)
                        onVideoSaved(false, "Video session configuration failed for ID $id")
                        createPreviewSession(camera, id)
                    }
                }, handler)
            } catch (error: Exception) {
                onRecordingState(false)
                onVideoSaved(false, "Video unavailable for ID ${id}: ${error.message}")
            }
        }
    }

    fun stopVideo() {
        handler.post {
            if (!activeVideo) return@post
            activeVideo = false
            val currentRecorder = recorder
            val file = recordingFile
            recorder = null
            recordingFile = null
            try {
                currentRecorder?.stop()
            } catch (error: RuntimeException) {
                file?.delete()
                onRecordingState(false)
                onVideoSaved(false, "Video was too short or failed: ${error.message}")
            } finally {
                runCatching { currentRecorder?.reset(); currentRecorder?.release() }
            }
            if (file != null && file.exists() && file.length() > 0L) {
                val elapsed = (android.os.SystemClock.elapsedRealtime() - videoGradeStartedAtMs).coerceAtLeast(1L)
                val gradeTimeline = videoGradeTimeline.toList().mapIndexed { index, segment ->
                    if (index == videoGradeTimeline.lastIndex) segment.copy(endMs = elapsed.coerceAtLeast(segment.startMs + 1L))
                    else segment.copy(endMs = segment.endMs.coerceAtMost(elapsed).coerceAtLeast(segment.startMs + 1L))
                }.filter { it.endMs > it.startMs }
                videoGradeTimeline.clear()
                videoGradeStartedAtMs = 0L
                val outputVlogMode = activeVlogMode
                val outputLandscape = activeVideoLandscape
                val outputCameraId = selectedId ?: "camera"
                val originalCopy = if (saveOriginalVideo) {
                    File(file.parentFile, file.nameWithoutExtension + "_ORIGINAL.mp4").also { file.copyTo(it, overwrite = true) }
                } else null
                processRecordedVideoFile(context, file, gradeTimeline) { graded, gradeMessage ->
                    val saved = saveVideo(file, outputCameraId, outputVlogMode, outputLandscape)
                    val originalSaved = originalCopy?.let { saveVideo(it, outputCameraId, outputVlogMode, outputLandscape) } ?: true
                    file.delete()
                    originalCopy?.delete()
                    if (saved && originalSaved) onVideoSaved(true, if (originalCopy != null) "Graded video and original saved to DCIM/Izzy Cam" else "Graded video saved to DCIM/Izzy Cam")
                    else onVideoSaved(false, if (!graded) gradeMessage else "Could not save video to DCIM/Izzy Cam")
                }
            }
            onRecordingState(false)
            val camera = device
            val id = selectedId
            if (camera != null && id != null) createPreviewSession(camera, id)
        }
    }

    private fun saveVideo(source: File, id: String, vlogMode: Boolean, landscape: Boolean): Boolean {
        var uri: Uri? = null
        return try {
            val outputFolder = if (!vlogMode) "Normal" else if (landscape) "Landscape" else "Portrait"
            val name = "IZZY_CAM2_${id}_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/Izzy Cam/$outputFolder")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                } else {
                    val directory = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
                        "Izzy Cam/$outputFolder"
                    ).apply { if (!exists()) mkdirs() }
                    put(MediaStore.Video.Media.DATA, File(directory, name).absolutePath)
                }
            }
            uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore insert failed")
            context.contentResolver.openOutputStream(uri)?.use { output ->
                source.inputStream().use { input -> input.copyTo(output) }
            } ?: throw IllegalStateException("Could not open video output")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val ready = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                context.contentResolver.update(uri, ready, null, null)
            }
            true
        } catch (_: Exception) {
            uri?.let { runCatching { context.contentResolver.delete(it, null, null) } }
            false
        }
    }

    private fun saveJpeg(bytes: ByteArray, id: String) {
        var uri: Uri? = null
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
            // Preserve Camera2's original JPEG, including its device-specific orientation and metadata.
            val gradedBytes = bytes
            uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore insert failed")
            context.contentResolver.openOutputStream(uri)?.use { it.write(gradedBytes) }
                ?: throw IllegalStateException("Could not write camera JPEG")
            if (saveOriginalPhoto) {
                val originalValues = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name.removeSuffix(".jpg") + "_ORIGINAL.jpg")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/Izzy Cam")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val originalUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, originalValues)
                    ?: throw IllegalStateException("Could not create original photo")
                context.contentResolver.openOutputStream(originalUri)?.use { it.write(bytes) }
                    ?: throw IllegalStateException("Could not write original photo")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.update(originalUri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                context.contentResolver.update(uri, ready, null, null)
            }
            onPhotoSaved(true, "Saved original Camera2 ID $id photo")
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
        if (activeVideo) stopVideo()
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
