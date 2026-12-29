package com.rez.notif.ui.components

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Soft shadow or neon glow drawn by hand with a blur filter, only OUTSIDE the shape.
 *
 * We do not use Modifier.shadow here: elevation shadows show through translucent glass
 * as hard white/grey rectangles (the bug seen in v0.1).
 */
fun Modifier.softShadow(shape: Shape, color: Color, blur: Dp, offsetY: Dp = 0.dp): Modifier = drawBehind {
    val radius = blur.toPx()
    if (radius <= 0f || color.alpha <= 0f) return@drawBehind
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }.asAndroidPath()
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
    }
    drawIntoCanvas { canvas ->
        val c = canvas.nativeCanvas
        c.save()
        c.clipOutPath(path)
        c.translate(0f, offsetY.toPx())
        c.drawPath(path, paint)
        c.restore()
    }
}

/**
 * The extruded side wall under a 3D panel: [deep] copies of the shape pushed down (and a touch inward at the
 * corners by [spread]), the furthest one in [deepColor]. Together with the lit top edge it makes the panel look
 * like a thick piece of glass sitting on the page, not a flat rectangle.
 */
fun Modifier.extrude(
    shape: Shape,
    color: Color,
    depth: Dp,
    deepColor: Color = color,
    deepDepth: Dp = depth,
    spread: Dp = 2.dp,
): Modifier = drawBehind {
    val step = 0.75.dp.toPx()
    val maxPx = depth.toPx()
    if (maxPx <= 0f || color.alpha <= 0f) return@drawBehind
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply { addOutline(outline) }.asAndroidPath()
    val deep = Path().apply { addOutline(shape.createOutline(androidx.compose.ui.geometry.Size(size.width - spread.toPx() * 2, size.height), layoutDirection, this@drawBehind)) }.asAndroidPath()
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    drawIntoCanvas { canvas ->
        val c = canvas.nativeCanvas
        c.save()
        // The sides: from the shape down to the deepest layer, each one a tiny bit lower.
        var y = 0f
        while (y < maxPx) {
            val k = (y / maxPx).coerceIn(0f, 1f)
            paint.color = androidx.compose.ui.graphics.lerp(color, deepColor, k).toArgb()
            c.save()
            c.translate(spread.toPx() * k, y)
            c.drawPath(path, paint)
            c.restore()
            y += step
        }
        paint.color = deepColor.toArgb()
        c.save()
        c.translate(spread.toPx(), maxPx)
        c.drawPath(path, paint)
        c.restore()
        c.restore()
    }
}

/**
 * A raised, thick control (the 3D button): a [side]-colored wall extruded under a [top]-to-[bottom] face, a bright
 * rim light on the top edge and a soft ground shadow underneath. Used for the main buttons, day rings, icon discs.
 */
fun Modifier.raised(
    shape: Shape,
    top: Color,
    bottom: Color,
    side: Color,
    depth: Dp = 4.dp,
    rim: Color = Color.White.copy(alpha = 0.45f),
): Modifier = this
    .softShadow(shape, Color.Black.copy(alpha = 0.32f), blur = depth * 2, offsetY = depth + 1.dp)
    .extrude(shape, side, depth, side, depth + 1.dp, spread = 1.5.dp)
    .background(Brush.verticalGradient(listOf(top, bottom)), shape)
    .background(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.30f), 0.42f to Color.Transparent), shape)
    .border(1.dp, Brush.verticalGradient(listOf(rim, Color.White.copy(alpha = 0.06f), side.copy(alpha = 0.5f))), shape)
