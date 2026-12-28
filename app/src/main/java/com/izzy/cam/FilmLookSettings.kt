package com.izzy.cam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import java.io.ByteArrayOutputStream
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight

internal data class FilmLookAdjustments(
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val fade: Float = 0f,
    val blur: Float = 0f
) {
    fun toJson(): org.json.JSONObject = org.json.JSONObject().apply {
        put("brightness", brightness); put("contrast", contrast); put("saturation", saturation)
        put("temperature", temperature); put("tint", tint); put("highlights", highlights)
        put("shadows", shadows); put("fade", fade); put("blur", blur)
    }
    companion object {
        fun fromJson(json: org.json.JSONObject?) = FilmLookAdjustments(
            brightness = json?.optDouble("brightness", 0.0)?.toFloat() ?: 0f,
            contrast = json?.optDouble("contrast", 1.0)?.toFloat() ?: 1f,
            saturation = json?.optDouble("saturation", 1.0)?.toFloat() ?: 1f,
            temperature = json?.optDouble("temperature", 0.0)?.toFloat() ?: 0f,
            tint = json?.optDouble("tint", 0.0)?.toFloat() ?: 0f,
            highlights = json?.optDouble("highlights", 0.0)?.toFloat() ?: 0f,
            shadows = json?.optDouble("shadows", 0.0)?.toFloat() ?: 0f,
            fade = json?.optDouble("fade", 0.0)?.toFloat() ?: 0f,
            blur = json?.optDouble("blur", 0.0)?.toFloat() ?: 0f
        )
    }
}

internal fun filmLookColorMatrix(filter: FilmFilter, a: FilmLookAdjustments): ColorMatrix {
    val base = ColorMatrix(filter.matrix4x5.copyOf())
    val sat = ColorMatrix().apply { setSaturation(a.saturation.coerceIn(0f, 2f)) }
    base.postConcat(sat)
    val c = a.contrast.coerceIn(0.5f, 1.8f)
    val b = a.brightness.coerceIn(-0.35f, 0.35f) * 255f
    val temp = a.temperature.coerceIn(-1f, 1f) * 22f
    val tint = a.tint.coerceIn(-1f, 1f) * 14f
    val fade = a.fade.coerceIn(0f, 0.35f) * 255f
    val adjust = ColorMatrix(floatArrayOf(
        c, 0f, 0f, 0f, b + temp + fade,
        0f, c, 0f, 0f, b + tint + fade,
        0f, 0f, c, 0f, b - temp + fade,
        0f, 0f, 0f, 1f, 0f
    ))
    base.postConcat(adjust)
    return base
}

internal fun gradeJpegBytes(
    source: ByteArray,
    filter: FilmFilter,
    adjustments: FilmLookAdjustments
): ByteArray {
    if (filter == FilmFilter.NATURAL && adjustments == FilmLookAdjustments()) return source
    val decoded = BitmapFactory.decodeByteArray(source, 0, source.size) ?: return source
    val output = Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(filmLookColorMatrix(filter, adjustments))
    }
    AndroidCanvas(output).drawBitmap(decoded, 0f, 0f, paint)
    decoded.recycle()
    val graded = if (adjustments.blur > 0.01f) boxBlur(output, adjustments.blur) else output
    val stream = ByteArrayOutputStream()
    graded.compress(Bitmap.CompressFormat.JPEG, 95, stream)
    if (graded !== output) graded.recycle()
    output.recycle()
    return stream.toByteArray()
}

private fun boxBlur(source: Bitmap, amount: Float): Bitmap {
    val radius = (amount * 5f).toInt().coerceIn(1, 5)
    val w = source.width; val h = source.height
    val input = IntArray(w * h); val output = IntArray(w * h)
    source.getPixels(input, 0, w, 0, 0, w, h)
    for (y in 0 until h) for (x in 0 until w) {
        var aa = 0; var rr = 0; var gg = 0; var bb = 0; var n = 0
        for (dy in -radius..radius step 2) for (dx in -radius..radius step 2) {
            val xx = (x + dx).coerceIn(0, w - 1); val yy = (y + dy).coerceIn(0, h - 1)
            val p = input[yy * w + xx]; aa += p ushr 24; rr += (p shr 16) and 255
            gg += (p shr 8) and 255; bb += p and 255; n++
        }
        output[y * w + x] = (aa / n shl 24) or (rr / n shl 16) or (gg / n shl 8) or (bb / n)
    }
    val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    result.setPixels(output, 0, w, 0, 0, w, h)
    source.recycle()
    return result
}

@Composable
internal fun FilmLookEditor(
    selected: FilmFilter,
    onSelect: (FilmFilter) -> Unit,
    adjustments: FilmLookAdjustments,
    onAdjustments: (FilmLookAdjustments) -> Unit
) {
    val filters = listOf(FilmFilter.CINE, FilmFilter.MONOCHROME, FilmFilter.LEICA_BW, FilmFilter.NIHON)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("FILM LOOKS", color = Color(0xFF9B9B9B), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            filters.forEach { filter ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(6.dp))
                    .background(if (selected == filter) Color(0xFFB8F34A) else Color(0xFF242426))
                    .clickable { onSelect(filter) }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                    Text(filter.label, color = if (selected == filter) Color.Black else Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            ReferencePhoto(false, selected, adjustments, Modifier.weight(1f))
            ReferencePhoto(true, selected, adjustments, Modifier.weight(0.72f))
        }
        Text("LIVE REFERENCE • LANDSCAPE + PORTRAIT", color = Color(0xFF929292), fontSize = 9.sp)
        AdjustmentSlider("BRIGHTNESS", adjustments.brightness, -0.35f, 0.35f, "0.00") { onAdjustments(adjustments.copy(brightness = it)) }
        AdjustmentSlider("CONTRAST", adjustments.contrast, 0.5f, 1.8f, "1.00") { onAdjustments(adjustments.copy(contrast = it)) }
        AdjustmentSlider("SATURATION", adjustments.saturation, 0f, 2f, "1.00") { onAdjustments(adjustments.copy(saturation = it)) }
        AdjustmentSlider("TEMPERATURE", adjustments.temperature, -1f, 1f, "0.00") { onAdjustments(adjustments.copy(temperature = it)) }
        AdjustmentSlider("TINT", adjustments.tint, -1f, 1f, "0.00") { onAdjustments(adjustments.copy(tint = it)) }
        AdjustmentSlider("HIGHLIGHTS", adjustments.highlights, -1f, 1f, "0.00") { onAdjustments(adjustments.copy(highlights = it)) }
        AdjustmentSlider("SHADOWS", adjustments.shadows, -1f, 1f, "0.00") { onAdjustments(adjustments.copy(shadows = it)) }
        AdjustmentSlider("FADE", adjustments.fade, 0f, 0.35f, "0.00") { onAdjustments(adjustments.copy(fade = it)) }
        AdjustmentSlider("BLUR", adjustments.blur, 0f, 1f, "0.00") { onAdjustments(adjustments.copy(blur = it)) }
        Text("Each look keeps its own saved slider values. Changes update the camera preview and still-photo processing.", color = Color(0xFF858585), fontSize = 10.sp)
    }
}

@Composable
private fun AdjustmentSlider(label: String, value: Float, min: Float, max: Float, fallback: String, onChange: (Float) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color(0xFFE6E6E6), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Text(String.format(java.util.Locale.US, "%.2f", value), color = Color(0xFFB8F34A), fontSize = 10.sp)
        }
        Slider(value = value, onValueChange = onChange, valueRange = min..max)
    }
}

@Composable
private fun ReferencePhoto(portrait: Boolean, filter: FilmFilter, adjustments: FilmLookAdjustments, modifier: Modifier) {
    val matrix = filmLookColorMatrix(filter, adjustments)
    val color = Color(
        red = (0.42f + adjustments.temperature * 0.08f).coerceIn(0f, 1f),
        green = (0.48f + adjustments.tint * 0.04f).coerceIn(0f, 1f),
        blue = 0.58f
    )
    Canvas(modifier.height(if (portrait) 188.dp else 132.dp).clip(RoundedCornerShape(8.dp)).background(color)
        .then(if (adjustments.blur > 0.02f) Modifier.blur((adjustments.blur * 8f).dp) else Modifier)) {
        val w = size.width; val h = size.height
        drawRect(Color(0xFF92B8C8), size = size)
        drawCircle(Color(0xFFFFD18A), radius = w * 0.12f, center = androidx.compose.ui.geometry.Offset(w * 0.76f, h * 0.25f))
        val back = Path().apply { moveTo(0f,h*0.68f); lineTo(w*0.3f,h*0.25f); lineTo(w*0.56f,h*0.68f); lineTo(w*0.78f,h*0.38f); lineTo(w,h*0.72f); lineTo(w,h); lineTo(0f,h); close() }
        drawPath(back, Color(0xFF617D78))
        val front = Path().apply { moveTo(0f,h*0.78f); lineTo(w*0.42f,h*0.52f); lineTo(w*0.72f,h*0.82f); lineTo(w,h*0.58f); lineTo(w,h); lineTo(0f,h); close() }
        drawPath(front, Color(0xFF354F48))
        drawRect(Color.Black.copy(alpha = 0.08f), size = size)
    }
}
