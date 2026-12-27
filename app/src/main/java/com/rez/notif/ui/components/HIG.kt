package com.rez.notif.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rez.notif.ui.theme.LocalGlass

/**
 * Apple Human Interface Guidelines inspired design tokens.
 *
 * Rules of thumb used all over the app:
 *  - one accent color (tint) for interactive things; everything else is label / secondary label on neutral cards
 *  - grouped inset cards on the page background, rows at least 44dp tall, separators that start after the icon
 *  - big bold page titles, 17sp body text, 13sp secondary text, 12sp captions
 *  - numbers use tabular figures (set in the theme's typography) so they never jump
 */
object HIG {
    /** Side margin of pages and grouped cards. */
    val gutter = 16.dp
    /** Inner padding of a card. */
    val cardPad = 16.dp
    /** Minimum height of a tappable row (Apple: 44pt). */
    val touch = 44.dp
    /** Standard settings / list row height. */
    val row = 52.dp
    /** Corner radius of cards and sheets. */
    val corner = 22.dp
    /** Size of the colored settings icon tile. */
    val iconTile = 30.dp
    /** Where a row separator starts (after the icon tile, like iOS). */
    val separatorInset = 62.dp

    /** iOS green for on-switches, and red for destructive actions. */
    val switchOn = Color(0xFF34C759)
    val destructive = Color(0xFFFF3B30)
}

/** Large page title ("Large Title"): 30sp bold, with an optional secondary line under it. */
@Composable
fun PageTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    val g = LocalGlass.current
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp, lineHeight = 36.sp), color = g.text)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = g.textDim, modifier = Modifier.padding(top = 2.dp))
        }
        trailing()
    }
}

/** A plain grouped card (no outer padding): put rows inside, separated by [RowDivider]. */
@Composable
fun InsetGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    GlassCard(modifier.fillMaxWidth().padding(horizontal = HIG.gutter), contentPadding = 0.dp, content = content)
}

/** Hairline separator between rows of a grouped card, inset to line up with the row text. */
@Composable
fun RowDivider(start: Dp = HIG.separatorInset, end: Dp = 0.dp) {
    val g = LocalGlass.current
    Box(Modifier.padding(start = start, end = end).fillMaxWidth().height(0.5.dp).background(g.textDim.copy(alpha = 0.22f)))
}

/**
 * One row of a grouped list (like an iOS Settings row): optional colored icon tile, title, optional
 * secondary value on the trailing side and a chevron when it opens something.
 */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color? = null,
    value: String? = null,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val g = LocalGlass.current
    val base = if (onClick != null) modifier.pressable(onClick) else modifier
    Row(
        base.fillMaxWidth().defaultMinSize(minHeight = HIG.row).padding(horizontal = HIG.cardPad, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IconTile(icon, tint ?: g.accent, HIG.iconTile)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = g.text)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = g.textDim, maxLines = 2, modifier = Modifier.padding(top = 1.dp))
            // The current value goes under the title (wraps normally). On the same line it would squeeze the title
            // into a narrow column and wrap it letter by letter (e.g. "۵ و پ...ک").
            if (value != null) Text(value, style = MaterialTheme.typography.subhead(), color = g.textDim, modifier = Modifier.padding(top = 1.dp))
        }
        trailing()
        if (onClick != null) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = g.textDim.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
        }
    }
}

/** The iOS-like switch: green when on, white thumb. */
@Composable
fun HigSwitch(checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val g = LocalGlass.current
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = HIG.switchOn,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = g.textDim.copy(alpha = 0.35f),
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}

/** A row with a switch on the trailing side (title + one-line explanation). */
@Composable
fun SwitchRow(title: String, hint: String? = null, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val g = LocalGlass.current
    Row(modifier.fillMaxWidth().defaultMinSize(minHeight = HIG.row).padding(horizontal = HIG.cardPad, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = g.text)
            if (hint != null) Text(hint, style = MaterialTheme.typography.subhead(), color = g.textDim, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(12.dp))
        HigSwitch(checked, onChange, enabled)
    }
}

/** Secondary text style used for values and hints (15sp). */
@Composable
fun androidx.compose.material3.Typography.subhead() = bodyMedium.copy(fontSize = 15.sp, lineHeight = 20.sp)

/** Spacing helper: vertical gap that stays the same everywhere. */
@Composable
fun Gap(h: Dp = 8.dp) { Spacer(Modifier.height(h)) }
