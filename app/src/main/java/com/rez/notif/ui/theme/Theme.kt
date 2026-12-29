package com.rez.notif.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.rez.notif.R
import com.rez.notif.data.Accent
import com.rez.notif.data.AppStyle
import com.rez.notif.data.Season
import com.rez.notif.data.Settings
import com.rez.notif.i18n.Lang
import com.rez.notif.data.ThemeMode

/** All colors of the glass look. One instance for light, one for dark, tinted by the chosen accent. */
@Immutable
data class GlassColors(
    val isDark: Boolean,
    val accent: Color,
    val accent2: Color,
    /** Page background gradient, top to bottom. */
    val bgTop: Color,
    val bgBottom: Color,
    /** Soft colored light spots behind the glass. */
    val blobs: List<Color>,
    /** Glass panel fill, top and bottom of the panel. */
    val glassTop: Color,
    val glassBottom: Color,
    /** Thin bright edge of glass panels. */
    val edge: Color,
    val text: Color,
    val textDim: Color,
    val shadow: Color,
    val animations: Boolean,
    val style: AppStyle = AppStyle.GLASS,
    /** How strong neon glows are (1 = glass, lower = calm flat styles). */
    val glow: Float = 1f,
    /** How much bright category colors are softened toward [paper] (0 = not at all). */
    val pastel: Float = 0f,
    val paper: Color = Color.White,
    /** Vector landscape drawn behind everything, or null for the glowing color spots. */
    val scene: ScenePalette? = null,
    /** How panels are cut and outlined (rounded glass, cyber cut corners, brass, pixel, cartoon). */
    val frame: Frame = Frame.ROUND,
    /** What is drawn behind everything when there is no [scene]. */
    val backdrop: Backdrop = Backdrop.BLOBS,
    /** Solid color for dialogs and sheets. */
    val surface: Color? = null,
    /** Money in, money out (soft, not alarming), and moves between the user's own accounts. */
    val moneyIn: Color = Color(0xFF3FA56B),
    val moneyOut: Color = Color(0xFFE0604E),
    val moneyOwn: Color = Color(0xFF9AA0A6),
    /**
     * 3D treatment (0 = flat like the old night-blue, 1 = full). It adds an extruded edge under every panel, a
     * lit top line, a diagonal sheen and a soft ground shadow, so panels sit above the page like pieces of glass.
     */
    val depth: Float = 1f,
    /** Top surface of 3D pieces: buttons, day rings, the cow coin. */
    val raiseTop: Color = Color(0xFF4C8DFF),
    /** Bottom of the raised surface (the gradient that makes it look rounded). */
    val raiseBottom: Color = Color(0xFF1A3FB8),
    /** Side wall under raised pieces (the extruded edge, like the side of a thick keycap). */
    val raiseSide: Color = Color(0xFF0F2A7A),
    /** Light that hits the main 3D surface from above (a soft highlight in the top half). */
    val sheen: Color = Color.White,
)

enum class Frame { ROUND, CUT, BRASS, PIXEL, CARTOON, MORPH }
enum class Backdrop { BLOBS, CYBER, STEAM, PIXEL, MEADOW }

/** Softens a bright color for calm styles. */
fun GlassColors.soft(c: Color): Color = if (pastel > 0f) lerp(c, paper, pastel) else c

/** The style really shown: a Pro style falls back to the calm default until Pro is unlocked. */
fun effectiveStyle(s: Settings): AppStyle = if (s.style.pro && !com.rez.notif.data.ProStore.isPro) AppStyle.MIDNIGHT else s.style

/**
 * Every style uses the same 3D glass template (the night-blue home with the new depth); each one brings its
 * own palette, backdrop and raised-button colors.
 */
fun themeColors(dark: Boolean, settings: Settings): GlassColors = baseColors(dark, settings).copy(frame = Frame.MORPH)

private fun baseColors(dark: Boolean, settings: Settings): GlassColors = when (effectiveStyle(settings)) {
    AppStyle.PISTACHIO -> pistachioColors(dark, settings.animations)
    AppStyle.GLASS -> glassColors(dark, settings.accent, settings.animations)
    AppStyle.PEACH -> peachColors(dark, settings.animations)
    AppStyle.SEASONS -> seasonColors(dark, settings.season, settings.animations)
    AppStyle.CYBER -> cyberColors(dark, settings.animations)
    AppStyle.STEAM -> steamColors(dark, settings.animations)
    AppStyle.RETRO -> retroColors(dark, settings.animations)
    AppStyle.MEADOW -> meadowColors(dark, settings.animations)
    // Night or day, following the light/dark setting.
    AppStyle.MIDNIGHT -> midnightColors(dark, settings.animations)
}

/**
 * The default style, Apple-inspired: a near-black night (or a soft system gray day) with white / dark
 * elevated cards, one blue accent, iOS-like greens and reds for money, and very calm background light.
 */
private fun midnightColors(dark: Boolean, animations: Boolean) = if (dark) GlassColors(
    isDark = true, accent = Color(0xFF0A84FF), accent2 = Color(0xFF64D2FF),
    bgTop = Color(0xFF0A0E1A), bgBottom = Color(0xFF05070C),
    blobs = listOf(Color(0xFF0A84FF).copy(alpha = 0.22f), Color(0xFF1C3D8F).copy(alpha = 0.28f), Color(0xFF3D5AFE).copy(alpha = 0.14f)),
    glassTop = Color(0xFF1C1C1E).copy(alpha = 0.88f), glassBottom = Color(0xFF1C1C1E).copy(alpha = 0.94f),
    edge = Color.White.copy(alpha = 0.12f),
    text = Color(0xFFF5F5F7), textDim = Color(0xFF98989F),
    shadow = Color.Black.copy(alpha = 0.45f),
    animations = animations, style = AppStyle.MIDNIGHT,
    glow = 0.1f, surface = Color(0xFF1C1C1E), frame = Frame.MORPH,
    moneyIn = Color(0xFF30D158), moneyOut = Color(0xFFFF453A), moneyOwn = Color(0xFF8E8E93),
    depth = 1f, raiseTop = Color(0xFF4C8DFF), raiseBottom = Color(0xFF1F56E0), raiseSide = Color(0xFF0E2F86),
) else GlassColors(
    isDark = false, accent = Color(0xFF007AFF), accent2 = Color(0xFF32ADE6),
    // Day: system grouped background (soft gray), white cards.
    bgTop = Color(0xFFF2F2F7), bgBottom = Color(0xFFE9E9EF),
    blobs = listOf(Color(0xFFB3C7FF).copy(alpha = 0.25f), Color(0xFFD7E1FF).copy(alpha = 0.25f), Color(0xFFFFE2B8).copy(alpha = 0.18f)),
    glassTop = Color.White, glassBottom = Color.White,
    edge = Color(0xFF000000).copy(alpha = 0.06f),
    text = Color(0xFF1C1C1E), textDim = Color(0xFF6C6C70),
    shadow = Color(0xFF000000).copy(alpha = 0.06f),
    animations = animations, style = AppStyle.MIDNIGHT,
    glow = 0.06f, surface = Color(0xFFFFFFFF),
    moneyIn = Color(0xFF248A3D), moneyOut = Color(0xFFD70015), moneyOwn = Color(0xFF8E8E93),
    depth = 1f, raiseTop = Color(0xFF4C8DFF), raiseBottom = Color(0xFF1F56E0), raiseSide = Color(0xFF0E2F86),
)

/**
 * "شاخ گاو" original: pistachio as the main color, saffron for buttons and the daily joke, pomegranate for
 * spending. It sits on a warm cream-to-pistachio glow (day) or a plum night with pistachio light (dark).
 */
private fun pistachioColors(dark: Boolean, animations: Boolean) = if (!dark) GlassColors(
    isDark = false, accent = Color(0xFF7FAE5A), accent2 = Color(0xFFF2A93B),
    bgTop = Color(0xFFFBF6E4), bgBottom = Color(0xFFE4F0D4),
    blobs = listOf(Color(0xFFA9D18A).copy(alpha = 0.42f), Color(0xFFF7C66B).copy(alpha = 0.38f), Color(0xFFFFE7A8).copy(alpha = 0.30f)),
    glassTop = Color(0xFFFFFEF8).copy(alpha = 0.90f), glassBottom = Color(0xFFF7F1DF).copy(alpha = 0.86f),
    edge = Color.White.copy(alpha = 0.85f),
    text = Color(0xFF2D2236), textDim = Color(0xFF7D7186),
    shadow = Color(0xFF3C4A22).copy(alpha = 0.20f),
    animations = animations, style = AppStyle.PISTACHIO,
    glow = 0.25f, surface = Color(0xFFFFFBF0),
    moneyIn = Color(0xFF4E9A3A), moneyOut = Color(0xFFE0604E), moneyOwn = Color(0xFF9AA0A6),
    depth = 1f, raiseTop = Color(0xFFB4D694), raiseBottom = Color(0xFF6E9E49), raiseSide = Color(0xFF45682A),
) else GlassColors(
    isDark = true, accent = Color(0xFF94C470), accent2 = Color(0xFFF2A93B),
    bgTop = Color(0xFF211B2B), bgBottom = Color(0xFF14111C),
    blobs = listOf(Color(0xFF94C470).copy(alpha = 0.32f), Color(0xFFF2A93B).copy(alpha = 0.22f), Color(0xFF6C4E9E).copy(alpha = 0.30f)),
    glassTop = Color(0xFF332C40).copy(alpha = 0.88f), glassBottom = Color(0xFF261F31).copy(alpha = 0.92f),
    edge = Color.White.copy(alpha = 0.14f),
    text = Color(0xFFF3EDF5), textDim = Color(0xFFA99FB2),
    shadow = Color.Black.copy(alpha = 0.5f),
    animations = animations, style = AppStyle.PISTACHIO,
    glow = 0.3f, surface = Color(0xFF2B2533),
    moneyIn = Color(0xFF8BC77A), moneyOut = Color(0xFFEE7E6E), moneyOwn = Color(0xFF9AA0A6),
    depth = 1f, raiseTop = Color(0xFFA9D486), raiseBottom = Color(0xFF5F8F3F), raiseSide = Color(0xFF33501F),
)

/** Cyberpunk HUD: red and cyan lines, cut corners in the backdrop. Dark = red-black night screen, light = pale daylight HUD. */
private fun cyberColors(dark: Boolean, animations: Boolean) = if (!dark) GlassColors(
    isDark = false, accent = Color(0xFFD7263D), accent2 = Color(0xFF00838F),
    bgTop = Color(0xFFF6ECEC), bgBottom = Color(0xFFD4E3E6),
    blobs = listOf(Color(0xFFD7263D).copy(alpha = 0.16f), Color(0xFF00838F).copy(alpha = 0.18f), Color(0xFFD7263D).copy(alpha = 0.08f)),
    glassTop = Color(0xFFFFFFFF).copy(alpha = 0.90f), glassBottom = Color(0xFFEFF4F5).copy(alpha = 0.86f),
    edge = Color(0xFFD7263D).copy(alpha = 0.55f),
    text = Color(0xFF1B1F22), textDim = Color(0xFF7A4B50),
    shadow = Color(0xFF7A1F2B).copy(alpha = 0.22f),
    animations = animations, style = AppStyle.CYBER,
    glow = 0.5f, frame = Frame.CUT, backdrop = Backdrop.CYBER, surface = Color(0xFFFFFFFF),
    depth = 1f, raiseTop = Color(0xFFF04A5E), raiseBottom = Color(0xFFB51A30), raiseSide = Color(0xFF6E0E1C),
) else GlassColors(
    isDark = true, accent = Color(0xFFFF5C5C), accent2 = Color(0xFF5CE1E6),
    bgTop = Color(0xFF2A0F14), bgBottom = Color(0xFF0B1418),
    blobs = listOf(Color(0xFFFF5C5C).copy(alpha = 0.26f), Color(0xFF5CE1E6).copy(alpha = 0.22f), Color(0xFFFF5C5C).copy(alpha = 0.14f)),
    glassTop = Color(0xFF1E282D).copy(alpha = 0.86f), glassBottom = Color(0xFF141B1F).copy(alpha = 0.90f),
    edge = Color(0xFFFF5C5C).copy(alpha = 0.60f),
    text = Color(0xFFF2E6E6), textDim = Color(0xFFB07A7A),
    shadow = Color.Black.copy(alpha = 0.6f),
    animations = animations, style = AppStyle.CYBER,
    glow = 0.8f, frame = Frame.CUT, backdrop = Backdrop.CYBER, surface = Color(0xFF1A2226),
    depth = 1f, raiseTop = Color(0xFFFF6B6B), raiseBottom = Color(0xFFC92A36), raiseSide = Color(0xFF7A1220),
)

/** Steampunk: dark leather and brass outside, parchment cards with brown ink. */
private fun steamColors(dark: Boolean, animations: Boolean) = if (dark) {
    GlassColors(
        isDark = true, accent = Color(0xFFD4A24C), accent2 = Color(0xFFB8452F),
        bgTop = Color(0xFF33231A), bgBottom = Color(0xFF110B07),
        blobs = listOf(Color(0xFFD4A24C).copy(alpha = 0.26f), Color(0xFFB8452F).copy(alpha = 0.22f), Color(0xFFE0A050).copy(alpha = 0.16f)),
        glassTop = Color(0xFF44301F).copy(alpha = 0.90f), glassBottom = Color(0xFF2E2118).copy(alpha = 0.94f),
        edge = Color(0xFFC9963F).copy(alpha = 0.75f),
        text = Color(0xFFF3E3C3), textDim = Color(0xFFC2A57A),
        shadow = Color.Black.copy(alpha = 0.6f),
        animations = animations, style = AppStyle.STEAM,
        glow = 0.45f, pastel = 0.2f, paper = Color(0xFFE9D5AE), frame = Frame.BRASS, backdrop = Backdrop.STEAM,
        surface = Color(0xFF3A2A1E),
        depth = 1f, raiseTop = Color(0xFFE2B864), raiseBottom = Color(0xFFA87424), raiseSide = Color(0xFF5E3E12),
    )
} else {
    GlassColors(
        isDark = false, accent = Color(0xFFA0522D), accent2 = Color(0xFFB8862B),
        bgTop = Color(0xFFF4E6C6), bgBottom = Color(0xFFC9A46B),
        blobs = listOf(Color(0xFFE8C77A).copy(alpha = 0.40f), Color(0xFFB8452F).copy(alpha = 0.14f), Color(0xFFFFE9B0).copy(alpha = 0.30f)),
        glassTop = Color(0xFFFBF3DF).copy(alpha = 0.92f), glassBottom = Color(0xFFEBDCBC).copy(alpha = 0.90f),
        edge = Color(0xFFB8862B).copy(alpha = 0.8f),
        text = Color(0xFF3B2416), textDim = Color(0xFF7A5A3E),
        shadow = Color(0xFF3A2414).copy(alpha = 0.34f),
        animations = animations, style = AppStyle.STEAM,
        glow = 0.25f, pastel = 0.35f, paper = Color(0xFFF6EBD3), frame = Frame.BRASS, backdrop = Backdrop.STEAM,
        surface = Color(0xFFF6EBD3),
        depth = 1f, raiseTop = Color(0xFFE6C27A), raiseBottom = Color(0xFFA87424), raiseSide = Color(0xFF5E3E12),
    )
}

/** Retro pixel: chunky panels in the new depth look. Dark = black screen and lime; light = old handheld green-grey. */
private fun retroColors(dark: Boolean, animations: Boolean) = if (!dark) GlassColors(
    isDark = false, accent = Color(0xFF3F6E12), accent2 = Color(0xFF1F6F8B),
    bgTop = Color(0xFFE3EAD0), bgBottom = Color(0xFFBCCB98),
    blobs = listOf(Color(0xFF9FBF6A).copy(alpha = 0.30f), Color(0xFF7FC6B5).copy(alpha = 0.20f), Color(0xFFE8D98A).copy(alpha = 0.22f)),
    glassTop = Color(0xFFF8FBEE).copy(alpha = 0.92f), glassBottom = Color(0xFFE9EFD8).copy(alpha = 0.90f),
    edge = Color(0xFF26301A).copy(alpha = 0.85f),
    text = Color(0xFF1C2414), textDim = Color(0xFF5B6748),
    shadow = Color(0xFF26301A).copy(alpha = 0.55f),
    animations = animations, style = AppStyle.RETRO,
    glow = 0.3f, frame = Frame.PIXEL, backdrop = Backdrop.PIXEL, surface = Color(0xFFF3F6E6),
    depth = 1f, raiseTop = Color(0xFF7FB33D), raiseBottom = Color(0xFF3F6E12), raiseSide = Color(0xFF223B08),
) else GlassColors(
    isDark = true, accent = Color(0xFFB6F23C), accent2 = Color(0xFF7DD3FC),
    bgTop = Color(0xFF0D0F10), bgBottom = Color(0xFF191C20),
    blobs = listOf(Color(0xFFB6F23C).copy(alpha = 0.22f), Color(0xFF7DD3FC).copy(alpha = 0.20f), Color(0xFFB6F23C).copy(alpha = 0.10f)),
    glassTop = Color(0xFF22262A).copy(alpha = 0.90f), glassBottom = Color(0xFF171A1D).copy(alpha = 0.94f),
    edge = Color(0xFF6A737A).copy(alpha = 0.8f),
    text = Color(0xFFE8ECEF), textDim = Color(0xFF8A939A),
    shadow = Color.Black.copy(alpha = 0.8f),
    animations = animations, style = AppStyle.RETRO,
    glow = 0.6f, frame = Frame.PIXEL, backdrop = Backdrop.PIXEL, surface = Color(0xFF1C1F21),
    depth = 1f, raiseTop = Color(0xFFC8FA54), raiseBottom = Color(0xFF7FB320), raiseSide = Color(0xFF3C5A0C),
)

/** A calm meadow in the style of hand-drawn animated films (original art): sky, clouds, hills, a big tree. */
private fun meadowColors(dark: Boolean, animations: Boolean) = if (dark) {
    GlassColors(
        isDark = true, accent = Color(0xFF9BD4A0), accent2 = Color(0xFFF6D56B),
        bgTop = Color(0xFF14203F), bgBottom = Color(0xFF1C3A2E),
        blobs = listOf(Color(0xFF6FA8E0).copy(alpha = 0.28f), Color(0xFF9BD4A0).copy(alpha = 0.24f), Color(0xFFF6D56B).copy(alpha = 0.16f)),
        glassTop = Color(0xFF22304D).copy(alpha = 0.86f), glassBottom = Color(0xFF1A2938).copy(alpha = 0.90f),
        edge = Color(0xFFA9C4E6).copy(alpha = 0.22f),
        text = Color(0xFFEAF2F8), textDim = Color(0xFFA7B8C9),
        shadow = Color.Black.copy(alpha = 0.5f),
        animations = animations, style = AppStyle.MEADOW,
        glow = 0.35f, pastel = 0.2f, paper = Color(0xFFDCE7F0), frame = Frame.CARTOON, backdrop = Backdrop.MEADOW,
        surface = Color(0xFF1F2B45),
        depth = 1f, raiseTop = Color(0xFFA9DDAE), raiseBottom = Color(0xFF4C8E5A), raiseSide = Color(0xFF234A2C),
    )
} else {
    GlassColors(
        isDark = false, accent = Color(0xFF3E8E5A), accent2 = Color(0xFFE77B5C),
        bgTop = Color(0xFF9FD3EE), bgBottom = Color(0xFF8CCB7E),
        blobs = listOf(Color(0xFFFFF2C4).copy(alpha = 0.50f), Color(0xFF8FD0F0).copy(alpha = 0.40f), Color(0xFFC8E8A8).copy(alpha = 0.35f)),
        glassTop = Color(0xFFFFFEF8).copy(alpha = 0.90f), glassBottom = Color(0xFFF1F3E4).copy(alpha = 0.88f),
        edge = Color.White.copy(alpha = 0.9f),
        text = Color(0xFF2C3A40), textDim = Color(0xFF6A7B82),
        shadow = Color(0xFF1F3A44).copy(alpha = 0.24f),
        animations = animations, style = AppStyle.MEADOW,
        glow = 0.25f, pastel = 0.3f, paper = Color(0xFFFFFEF8), frame = Frame.CARTOON, backdrop = Backdrop.MEADOW,
        surface = Color(0xFFFFFEF8),
        depth = 1f, raiseTop = Color(0xFF6FC28A), raiseBottom = Color(0xFF2F7A4A), raiseSide = Color(0xFF174A28),
    )
}

/** 0 spring, 1 summer, 2 autumn, 3 winter, by the Persian calendar (Farvardin = spring). */
fun persianSeason(): Int {
    val cal = android.icu.util.Calendar.getInstance(android.icu.util.ULocale("fa_IR@calendar=persian"))
    return cal.get(android.icu.util.Calendar.MONTH) / 3
}

private fun seasonColors(dark: Boolean, choice: Season, animations: Boolean): GlassColors {
    val index = if (choice == Season.AUTO) persianSeason() else choice.ordinal - 1
    val (scene, accent, accent2) = when (index) {
        0 -> Triple(Spring, Color(0xFF3FA06D), Color(0xFFF08DB0))
        1 -> Triple(Summer, Color(0xFFF08A24), Color(0xFF2FB3C9))
        2 -> Triple(Autumn, Color(0xFFD2603A), Color(0xFFE3A23C))
        else -> Triple(Winter, Color(0xFF5B84C4), Color(0xFF8FB3E0))
    }
    if (dark) {
        val night = scene.atNight()
        val na = lerp(accent, Color.White, 0.2f)
        return peachColors(true, animations).copy(
            accent = na, accent2 = lerp(accent2, Color.White, 0.2f),
            scene = night, style = AppStyle.SEASONS, bgTop = night.skyTop, bgBottom = night.groundFront,
            raiseTop = lerp(na, Color.White, 0.25f), raiseBottom = lerp(na, Color.Black, 0.25f), raiseSide = lerp(na, Color.Black, 0.65f),
            blobs = listOf(na.copy(alpha = 0.26f), accent2.copy(alpha = 0.20f), Color(0xFF1E1830).copy(alpha = 0.30f)),
        )
    }
    return peachColors(false, animations).copy(
        accent = accent, accent2 = accent2, scene = scene, style = AppStyle.SEASONS,
        bgTop = scene.skyTop, bgBottom = scene.groundFront,
        text = Color(0xFF3B3940), textDim = Color(0xFF7A7682),
        glassTop = Color(0xFFFFFDFB).copy(alpha = 0.88f), glassBottom = Color(0xFFFBF8F5).copy(alpha = 0.8f),
        raiseTop = lerp(accent, Color.White, 0.28f), raiseBottom = lerp(accent, Color.Black, 0.18f), raiseSide = lerp(accent, Color.Black, 0.55f),
        blobs = listOf(accent.copy(alpha = 0.20f), accent2.copy(alpha = 0.16f), Color.White.copy(alpha = 0.25f)),
    )
}

private fun peachColors(dark: Boolean, animations: Boolean): GlassColors = if (dark) {
    GlassColors(
        isDark = true, accent = Color(0xFFF2A07E), accent2 = Color(0xFFC98BB0),
        bgTop = PeachNight.skyTop, bgBottom = PeachNight.groundFront,
        blobs = listOf(Color(0xFFF2A07E).copy(alpha = 0.24f), Color(0xFFC98BB0).copy(alpha = 0.26f), Color(0xFF6E4A8A).copy(alpha = 0.30f)),
        glassTop = Color(0xFF2E2640).copy(alpha = 0.84f), glassBottom = Color(0xFF2A2236).copy(alpha = 0.76f),
        edge = Color.White.copy(alpha = 0.16f),
        text = Color(0xFFF8ECE4), textDim = Color(0xFFC2AAB5),
        shadow = Color.Black.copy(alpha = 0.45f),
        animations = animations, style = AppStyle.PEACH,
        glow = 0.45f, pastel = 0.15f, paper = Color(0xFFF3D9CF), scene = PeachNight,
        depth = 1f, raiseTop = Color(0xFFF7B495), raiseBottom = Color(0xFFC76E88), raiseSide = Color(0xFF6E3550),
    )
} else {
    GlassColors(
        isDark = false, accent = Color(0xFFEE8466), accent2 = Color(0xFFF5B38C),
        bgTop = PeachDay.skyTop, bgBottom = PeachDay.groundFront,
        blobs = listOf(Color(0xFFFFD9C4).copy(alpha = 0.50f), Color(0xFFF7A98F).copy(alpha = 0.28f), Color(0xFFFFF1E0).copy(alpha = 0.40f)),
        glassTop = Color(0xFFFFF8F3).copy(alpha = 0.88f), glassBottom = Color(0xFFFFF1E8).copy(alpha = 0.8f),
        edge = Color.White.copy(alpha = 0.9f),
        text = Color(0xFF4A3634), textDim = Color(0xFF8E716B),
        shadow = Color(0xFF7A4B3E).copy(alpha = 0.22f),
        animations = animations, style = AppStyle.PEACH,
        glow = 0.35f, pastel = 0.3f, paper = Color(0xFFFFF4EC), scene = PeachDay,
        depth = 1f, raiseTop = Color(0xFFF5A98C), raiseBottom = Color(0xFFD0664A), raiseSide = Color(0xFF7A3524),
    )
}

val LocalGlass = staticCompositionLocalOf { glassColors(true, Accent.NEON_BLUE, true) }

fun glassColors(dark: Boolean, accent: Accent, animations: Boolean): GlassColors {
    val a = Color(accent.color)
    val b = Color(accent.second)
    return if (dark) {
        GlassColors(
            isDark = true, accent = a, accent2 = b,
            bgTop = Color(0xFF0E1220), bgBottom = Color(0xFF1A2033),
            blobs = listOf(a.copy(alpha = 0.55f), b.copy(alpha = 0.45f), Color(0xFFFF8A3D).copy(alpha = 0.25f)),
            glassTop = Color.White.copy(alpha = 0.14f), glassBottom = Color.White.copy(alpha = 0.05f),
            edge = Color.White.copy(alpha = 0.22f),
            text = Color(0xFFF1F5F9), textDim = Color(0xFF94A3B8),
            shadow = Color.Black.copy(alpha = 0.5f),
            animations = animations,
            depth = 1f, raiseTop = lerp(a, Color.White, 0.18f), raiseBottom = lerp(a, Color.Black, 0.22f), raiseSide = lerp(a, Color.Black, 0.62f),
        )
    } else {
        GlassColors(
            isDark = false, accent = a, accent2 = b,
            bgTop = Color(0xFFF3EEE9), bgBottom = Color(0xFFDDE6F3),
            blobs = listOf(a.copy(alpha = 0.35f), b.copy(alpha = 0.30f), Color(0xFFF9C6D3).copy(alpha = 0.6f)),
            glassTop = Color.White.copy(alpha = 0.72f), glassBottom = Color.White.copy(alpha = 0.42f),
            edge = Color.White.copy(alpha = 0.95f),
            text = Color(0xFF0F172A), textDim = Color(0xFF64748B),
            shadow = Color(0xFF1E293B).copy(alpha = 0.18f),
            animations = animations,
            depth = 1f, raiseTop = lerp(a, Color.White, 0.22f), raiseBottom = lerp(a, Color.Black, 0.16f), raiseSide = lerp(a, Color.Black, 0.55f),
        )
    }
}

/** Playful display font for the app name (Lalezar, SIL Open Font License). */
val Lalezar = FontFamily(Font(R.font.lalezar, FontWeight.Normal))

val Vazirmatn = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
    Font(R.font.vazirmatn_black, FontWeight.Black),
)

private fun typography(): Typography {
    val base = Typography()
    // Tabular figures everywhere: amounts line up and do not jump while counting (like SF Pro's monospaced digits).
    fun TextStyle.v() = copy(fontFamily = Vazirmatn, fontFeatureSettings = "tnum")
    return Typography(
        displayLarge = base.displayLarge.v(),
        displayMedium = base.displayMedium.v(),
        displaySmall = base.displaySmall.v(),
        headlineLarge = base.headlineLarge.v().copy(fontWeight = FontWeight.Black),
        headlineMedium = base.headlineMedium.v().copy(fontWeight = FontWeight.Bold),
        headlineSmall = base.headlineSmall.v().copy(fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.v().copy(fontWeight = FontWeight.Bold),
        titleMedium = base.titleMedium.v().copy(fontWeight = FontWeight.Bold),
        titleSmall = base.titleSmall.v().copy(fontWeight = FontWeight.Medium),
        bodyLarge = base.bodyLarge.v().copy(lineHeight = 26.sp),
        bodyMedium = base.bodyMedium.v().copy(lineHeight = 22.sp),
        bodySmall = base.bodySmall.v().copy(lineHeight = 18.sp),
        labelLarge = base.labelLarge.v().copy(fontWeight = FontWeight.Bold),
        labelMedium = base.labelMedium.v(),
        labelSmall = base.labelSmall.v(),
    )
}

@Composable
fun NotifTheme(settings: Settings, content: @Composable () -> Unit) {
    val wantDark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val glass = themeColors(wantDark, settings)
    val dark = glass.isDark
    val scheme = if (dark) {
        darkColorScheme(
            primary = glass.accent, secondary = glass.accent2, background = glass.bgTop,
            surface = glass.surface ?: if (glass.scene != null) Color(0xFF2E2640) else Color(0xFF1B2133), onSurface = glass.text, onBackground = glass.text,
            surfaceContainerLow = glass.surface ?: if (glass.scene != null) Color(0xFF2E2640) else Color(0xFF1B2133),
            surfaceContainer = glass.surface ?: if (glass.scene != null) Color(0xFF362D4A) else Color(0xFF20273B),
            surfaceContainerHigh = glass.surface ?: if (glass.scene != null) Color(0xFF3B3150) else Color(0xFF262E45),
        )
    } else {
        lightColorScheme(
            primary = glass.accent, secondary = glass.accent2, background = glass.bgTop,
            surface = glass.surface ?: if (glass.scene != null) Color(0xFFFFF6F0) else Color(0xFFF8FAFC), onSurface = glass.text, onBackground = glass.text,
            surfaceContainerHigh = glass.surface ?: if (glass.scene != null) Color(0xFFFFEFE6) else Color(0xFFF1F5F9),
            surfaceContainerLow = glass.surface ?: Color(0xFFF8FAFC),
            surfaceContainer = glass.surface ?: Color(0xFFF1F5F9),
        )
    }
    MaterialTheme(colorScheme = scheme, typography = typography()) {
        CompositionLocalProvider(
            LocalGlass provides glass,
            // Follows the app language (not the phone's): Persian right-to-left, English left-to-right.
            LocalLayoutDirection provides if (settings.language == Lang.FA) LayoutDirection.Rtl else LayoutDirection.Ltr,
            content = content,
        )
    }
}
