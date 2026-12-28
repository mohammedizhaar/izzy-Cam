package com.izzy.cam

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import android.os.Build
import android.view.View

/**
 * Preview-only color grading. Deliberately does not touch camera requests,
 * ImageCapture, MediaRecorder, VideoCapture, or Camera2 capture sessions.
 */
internal fun applyFilmLookToPreview(view: View, look: FilmFilter) {
    val colorFilter = ColorMatrixColorFilter(ColorMatrix(look.matrix4x5.copyOf()))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        view.setLayerType(View.LAYER_TYPE_NONE, null)
        view.setRenderEffect(RenderEffect.createColorFilterEffect(colorFilter))
    } else {
        // Hardware-layer paint keeps the preview grade available on API 26–30.
        view.setRenderEffectCompatUnavailable()
        view.setLayerType(
            View.LAYER_TYPE_HARDWARE,
            Paint().apply { this.colorFilter = colorFilter }
        )
    }
}

private fun View.setRenderEffectCompatUnavailable() {
    // RenderEffect is API 31+. This no-op keeps the compatibility path isolated.
}

internal fun clearFilmLookFromPreview(view: View) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        view.setRenderEffect(null)
    }
    view.setLayerType(View.LAYER_TYPE_NONE, null)
}
