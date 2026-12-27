package com.izzy.cam

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build

/**
 * Read-only Camera2 inventory. This class never opens a camera or creates a capture session.
 * It deliberately keeps advertised, physical-child and candidate-probe records separate.
 */
data class Camera2DiscoveryEntry(
    val cameraId: String,
    val parentLogicalId: String?,
    val discoverySource: String,
    val facing: Int?,
    val hardwareLevel: Int?,
    val focalLengthsMm: List<Float>,
    val sensorWidthMm: Float?,
    val sensorHeightMm: Float?,
    val pixelWidth: Int?,
    val pixelHeight: Int?,
    val activeArrayWidth: Int?,
    val activeArrayHeight: Int?,
    val minimumFocusDistance: Float?,
    val autofocusModes: List<Int>,
    val capabilities: List<Int>,
    val maxDigitalZoom: Float?,
    val zoomRatioRange: String?,
    val metadataAvailable: Boolean
)

data class Camera2ProbeAttempt(
    val cameraId: String,
    val accepted: Boolean,
    val detail: String
)

data class Camera2DiscoveryReport(
    val entries: List<Camera2DiscoveryEntry>,
    val probeAttempts: List<Camera2ProbeAttempt>,
    val advertisedCameraIds: List<String>,
    val physicalChildIds: List<String>
)

object Camera2LensDiscoverer {
    // Experimental candidates only. These are not documented Android camera IDs.
    private val candidateIds = ((0..10).map { it.toString() } +
        listOf("20", "21", "22", "23", "24", "40", "41", "50", "100", "101"))
        .distinct()

    fun discover(context: Context): Camera2DiscoveryReport {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val entries = linkedMapOf<String, Camera2DiscoveryEntry>()
        val attempts = mutableListOf<Camera2ProbeAttempt>()
        val advertisedIds = try {
            manager.cameraIdList.toList().sorted()
        } catch (error: Exception) {
            emptyList()
        }
        val physicalIds = linkedSetOf<String>()

        fun addEntry(
            id: String,
            parentId: String?,
            source: String,
            characteristics: CameraCharacteristics?
        ) {
            val chars = characteristics
            val pixelArray = chars?.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            val activeArray = chars?.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            val sensorSize = chars?.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            val zoomRange = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                chars?.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)?.let { "${it.lower}–${it.upper}" }
            } else null
            val key = "${parentId.orEmpty()}|$id"
            entries.putIfAbsent(
                key,
                Camera2DiscoveryEntry(
                    cameraId = id,
                    parentLogicalId = parentId,
                    discoverySource = source,
                    facing = chars?.get(CameraCharacteristics.LENS_FACING),
                    hardwareLevel = chars?.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL),
                    focalLengthsMm = chars?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.toList().orEmpty(),
                    sensorWidthMm = sensorSize?.width,
                    sensorHeightMm = sensorSize?.height,
                    pixelWidth = pixelArray?.width,
                    pixelHeight = pixelArray?.height,
                    activeArrayWidth = activeArray?.width(),
                    activeArrayHeight = activeArray?.height(),
                    minimumFocusDistance = chars?.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE),
                    autofocusModes = chars?.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.toList().orEmpty(),
                    capabilities = chars?.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.toList().orEmpty(),
                    maxDigitalZoom = chars?.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM),
                    zoomRatioRange = zoomRange,
                    metadataAvailable = chars != null
                )
            )
        }

        // 1. Enumerate every ID explicitly advertised by CameraService.
        advertisedIds.forEach { id ->
            val chars = try {
                manager.getCameraCharacteristics(id)
            } catch (_: Exception) {
                null
            }
            addEntry(id, null, "ADVERTISED ID", chars)

            // 2. Expand logical multi-camera parents without assuming their children
            // are independently openable.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && chars != null) {
                val children = try { chars.physicalCameraIds.toList().sorted() }
                catch (_: Exception) { emptyList() }
                children.forEach { childId ->
                    physicalIds += childId
                    val childChars = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        try { manager.getCameraCharacteristics(childId) }
                        catch (_: Exception) { null }
                    } else null
                    addEntry(
                        childId,
                        id,
                        "PHYSICAL CHILD",
                        childChars
                    )
                }
            }
        }

        // 3. Probe candidate IDs not already advertised or known as physical children.
        // A rejected probe is recorded as inconclusive, not proof that hardware is absent.
        val knownIds = advertisedIds.toSet() + physicalIds
        candidateIds.filterNot { it in knownIds }.forEach { id ->
            try {
                val chars = manager.getCameraCharacteristics(id)
                addEntry(id, null, "CANDIDATE ID PROBE", chars)
                attempts += Camera2ProbeAttempt(id, true, "CameraCharacteristics returned metadata")
            } catch (error: Exception) {
                attempts += Camera2ProbeAttempt(
                    id,
                    false,
                    error::class.java.simpleName.ifBlank { "Unavailable" }
                )
            }
        }

        return Camera2DiscoveryReport(
            entries = entries.values.toList(),
            probeAttempts = attempts,
            advertisedCameraIds = advertisedIds,
            physicalChildIds = physicalIds.toList().sorted()
        )
    }
}
