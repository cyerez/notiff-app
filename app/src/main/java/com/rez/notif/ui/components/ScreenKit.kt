package com.rez.notif.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rez.notif.ui.theme.LocalGlass

private fun mixK(a: Color, b: Color, f: Float) = Color(
    red = a.red + (b.red - a.red) * f, green = a.green + (b.green - a.green) * f, blue = a.blue + (b.blue - a.blue) * f, alpha = 1f,
)

/** One number on a hero card: a small label and a big value (white, or [color]). */
data class HeroStat(val label: String, val value: String, val color: Color? = null)

/**
 * The colored card at the top of an inner screen (like the main card of the home): [color]'s glossy gradient,
 * a glass icon bubble, the title and a line, a big faint icon as a watermark, and up to three numbers.
 */
@Composable
fun ScreenHero(
    icon: ImageVector,
    title: String,
    subtitle: String,
    color: Color? = null,
    stats: List<HeroStat> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val g = LocalGlass.current
    val c = color ?: g.accent
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .softShadow(shape, g.shadow, blur = 12.dp, offsetY = 4.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(mixK(c, Color.White, 0.08f), mixK(c, Color(0xFF0B1230), 0.35f))))
            .border(0.6.dp, Color.White.copy(alpha = 0.18f), shape),
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.subhead(), color = Color.White.copy(alpha = 0.78f))
                }
            }
            if (stats.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    stats.forEach { s ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(s.label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                            Text(s.value, style = MaterialTheme.typography.titleSmall, color = s.color ?: Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** A small rounded square with an icon in [color], for list rows. */
@Composable
fun IconTile(icon: ImageVector, color: Color, size: androidx.compose.ui.unit.Dp = 40.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(color),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.56f)) }
}
