package com.izzy.cam

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.GaussianBlur
import androidx.media3.effect.RgbMatrix
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.util.Locale

internal data class VideoGradeSegment(
    val startMs: Long,
    val endMs: Long,
    val filter: FilmFilter,
    val settings: FilmLookAdjustments
)

@OptIn(UnstableApi::class)
internal fun createFilmVideoEffects(filter: FilmFilter, settings: FilmLookAdjustments): List<Effect> {
    if (filter == FilmFilter.NATURAL && settings == FilmLookAdjustments()) return emptyList()
    val matrix = object : RgbMatrix {
        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
            val base = filter.matrix4x5
            val saturation = settings.saturation.coerceIn(0f, 2f)
            val lr = 0.213f; val lg = 0.715f; val lb = 0.072f
            val sat = arrayOf(
                floatArrayOf(lr + (1f-lr)*saturation, lg-lg*saturation, lb-lb*saturation),
                floatArrayOf(lr-lr*saturation, lg+(1f-lg)*saturation, lb-lb*saturation),
                floatArrayOf(lr-lr*saturation, lg-lg*saturation, lb+(1f-lb)*saturation)
            )
            val contrast = settings.contrast.coerceIn(0.5f, 1.8f)
            val rows = Array(3) { FloatArray(3) }
            for (row in 0..2) for (col in 0..2) {
                for (k in 0..2) rows[row][col] += base[row*5+k] * sat[k][col]
                rows[row][col] *= contrast
            }
            val temp = settings.temperature.coerceIn(-1f,1f) * 0.08f
            rows[0][0] += temp; rows[2][2] -= temp
            rows[0][1] += settings.tint.coerceIn(-1f,1f) * 0.025f
            rows[1][0] -= settings.tint.coerceIn(-1f,1f) * 0.025f
            val m = FloatArray(16)
            m[0]=rows[0][0]; m[1]=rows[1][0]; m[2]=rows[2][0]
            m[4]=rows[0][1]; m[5]=rows[1][1]; m[6]=rows[2][1]
            m[8]=rows[0][2]; m[9]=rows[1][2]; m[10]=rows[2][2]
            val lift = settings.brightness.coerceIn(-0.35f, 0.35f) * 0.22f +
                settings.fade.coerceIn(0f, 0.35f) * 0.10f +
                settings.shadows.coerceIn(-1f, 1f) * 0.035f
            m[12] = lift + settings.temperature.coerceIn(-1f, 1f) * 0.018f
            m[13] = lift + settings.tint.coerceIn(-1f, 1f) * 0.012f
            m[14] = lift - settings.temperature.coerceIn(-1f, 1f) * 0.018f
            m[15]=1f
            return m
        }
    }
    return buildList {
        add(matrix)
        if (settings.blur > 0.01f) add(GaussianBlur(settings.blur.coerceIn(0f,1f) * 12f + 0.1f))
    }
}

@OptIn(UnstableApi::class)
internal fun processRecordedVideoUri(
    context: Context,
    sourceUri: Uri,
    gradeTimeline: List<VideoGradeSegment>,
    saveOriginalToo: Boolean,
    onComplete: (Boolean, String) -> Unit
) {
    if (sourceUri.scheme == "file") {
        val file = sourceUri.path?.let(::File)
        if (file == null) { onComplete(false, "Video file path unavailable"); return }
        val original = if (saveOriginalToo) File(file.parentFile, file.nameWithoutExtension + "_ORIGINAL.mp4").also { file.copyTo(it, overwrite = true) } else null
        processRecordedVideoFile(context, file, gradeTimeline) { ok, message ->
            if (original != null) {
                android.media.MediaScannerConnection.scanFile(
                    context, arrayOf(file.absolutePath, original.absolutePath),
                    arrayOf("video/mp4", "video/mp4"), null
                )
            } else if (file.exists()) {
                android.media.MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("video/mp4"), null)
            }
            onComplete(ok, if (ok && original != null) "Graded video and original saved" else message)
        }
        return
    }
    var originalUri: Uri? = null
    val resolver = context.contentResolver
    try {
        if (saveOriginalToo) {
            var name = "IZZY_VIDEO.mp4"
            var relativePath = "DCIM/Izzy Cam"
            resolver.query(sourceUri, arrayOf(MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.RELATIVE_PATH), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    name = cursor.getString(0) ?: name
                    if (!cursor.isNull(1)) relativePath = cursor.getString(1)
                }
            }
            val originalValues = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name.removeSuffix(".mp4") + "_ORIGINAL.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, relativePath)
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            originalUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, originalValues)
                ?: throw IllegalStateException("Could not create original video copy")
            resolver.openOutputStream(originalUri!!)?.use { out ->
                resolver.openInputStream(sourceUri)?.use { input -> input.copyTo(out) }
                    ?: throw IllegalStateException("Could not read original video")
            } ?: throw IllegalStateException("Could not write original video")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(originalUri!!, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            }
        }
    } catch (error: Exception) {
        originalUri?.let { resolver.delete(it, null, null) }
        onComplete(false, "Original copy failed: ${error.message}")
        return
    }
    val items = buildGradeTimelineItems(sourceUri, gradeTimeline)
    if (items.isEmpty()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) resolver.update(sourceUri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        onComplete(true, "Video saved")
        return
    }
    val temp = File(context.cacheDir, "izzy_grade_${System.currentTimeMillis()}.mp4")
    val composition = Composition.Builder(listOf(EditedMediaItemSequence(items))).build()
    val transformer = Transformer.Builder(context).addListener(object : Transformer.Listener {
        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
            try {
                resolver.openOutputStream(sourceUri, "wt")?.use { out ->
                    temp.inputStream().use { input -> input.copyTo(out) }
                } ?: throw IllegalStateException("Could not replace saved video")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    resolver.update(sourceUri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
                }
                onComplete(true, if (originalUri != null) "Graded video and original saved" else "Graded video saved")
            } catch (error: Exception) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) resolver.update(sourceUri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
                onComplete(false, "Could not publish graded video: ${error.message}")
            } finally { temp.delete() }
        }
        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) resolver.update(sourceUri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            temp.delete()
            onComplete(false, "Video grade failed: ${exportException.message}")
        }
    }).build()
    transformer.start(composition, temp.absolutePath)
}

@OptIn(UnstableApi::class)
internal fun processRecordedVideoFile(
    context: Context,
    source: File,
    gradeTimeline: List<VideoGradeSegment>,
    onComplete: (Boolean, String) -> Unit
) {
    val items = buildGradeTimelineItems(Uri.fromFile(source), gradeTimeline)
    if (items.isEmpty()) { onComplete(true, "No video grade needed"); return }
    val temp = File(context.cacheDir, "izzy_grade_${System.currentTimeMillis()}.mp4")
    val composition = Composition.Builder(listOf(EditedMediaItemSequence(items))).build()
    val transformer = Transformer.Builder(context).addListener(object : Transformer.Listener {
        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
            try {
                temp.copyTo(source, overwrite = true)
                onComplete(true, "Video graded")
            } catch (error: Exception) { onComplete(false, "Could not replace video: ${error.message}") }
            finally { temp.delete() }
        }
        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
            temp.delete()
            onComplete(false, "Video grade failed: ${exportException.message}")
        }
    }).build()
    transformer.start(composition, temp.absolutePath)
}


@OptIn(UnstableApi::class)
private fun buildGradeTimelineItems(
    sourceUri: Uri,
    gradeTimeline: List<VideoGradeSegment>
): List<EditedMediaItem> {
    val valid = gradeTimeline
        .filter { it.endMs > it.startMs }
        .sortedBy { it.startMs }
    if (valid.isEmpty()) return emptyList()
    return valid.mapNotNull { segment ->
        val effects = createFilmVideoEffects(segment.filter, segment.settings)
        val media = MediaItem.Builder()
            .setUri(sourceUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(segment.startMs)
                    .setEndPositionMs(segment.endMs)
                    .build()
            )
            .build()
        EditedMediaItem.Builder(media)
            .setEffects(Effects(emptyList(), effects))
            .build()
    }
}
