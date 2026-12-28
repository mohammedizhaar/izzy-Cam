package com.izzy.cam

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.os.Build
import android.view.View

/**
 * Preview-only color grading. Deliberately does not touch camera requests,
 * ImageCapture, MediaRecorder, VideoCapture, or Camera2 capture sessions.
 */
internal fun applyFilmLookToPreview(view: View, look: FilmFilter) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val matrix = ColorMatrix(look.matrix4x5.copyOf())
    view.setRenderEffect(
        RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix))
    )
}

internal fun clearFilmLookFromPreview(view: View) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        view.setRenderEffect(null)
    }
}
