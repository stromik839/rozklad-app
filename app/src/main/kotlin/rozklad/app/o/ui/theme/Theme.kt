package rozklad.app.o.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import rozklad.app.o.data.Accent
import rozklad.app.o.data.AppSettings
import rozklad.app.o.data.ThemeMode

enum class Shade { DARK, AMOLED, LIGHT }

private fun hslRaw(h: Float, s: Float, l: Float): Color {
    val arr = floatArrayOf(((h % 360) + 360) % 360, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    return Color(ColorUtils.HSLToColor(arr))
}

private fun toHsl(c: Color): FloatArray = FloatArray(3).also { ColorUtils.colorToHSL(c.toArgb(), it) }

/**
 * Уся схема кольорів з одного акценту (формула Malachite): темна — темний фон з відтінком
 * акценту, AMOLED — чорний, світла — м’який білий.
 */
fun schemeFromSeed(seed: Color, shade: Shade, background: Color? = null, surface: Color? = null): ColorScheme {
    val hslSeed = toHsl(seed)
    val h = hslSeed[0]
    val s0 = hslSeed[1]
    val l0 = hslSeed[2]
    // Білий, чорний чи сірий акцент не має свого відтінку: його «відтінок» 0° — це червоний.
    // Такий акцент дає нейтральну сіру тему (як у Malachite для чорно-білих обкладинок), а не червонувату.
    val k = if (s0 < 0.10f || l0 > 0.94f || l0 < 0.06f) 0f else 1f
    val grey = 1f - k
    fun hsl(hh: Float, ss: Float, ll: Float) = hslRaw(hh, ss * k, ll)
    val s = s0.coerceIn(0.15f, 0.85f)
    return when (shade) {
        Shade.LIGHT -> {
            val bg = background ?: hsl(h, 0.25f, 0.97f)
            lightColorScheme(
                primary = hsl(h, s, 0.34f - 0.22f * grey), onPrimary = Color.White,
                primaryContainer = hsl(h, s * 0.6f, 0.86f), onPrimaryContainer = hsl(h, 0.6f, 0.12f),
                secondary = hsl(h, s * 0.4f, 0.38f), onSecondary = Color.White,
                secondaryContainer = hsl(h, s * 0.35f, 0.89f), onSecondaryContainer = hsl(h, 0.4f, 0.14f),
                tertiary = hsl(h + 40, 0.4f, 0.38f), onTertiary = Color.White,
                tertiaryContainer = hsl(h + 40, 0.35f, 0.88f), onTertiaryContainer = hsl(h + 40, 0.4f, 0.14f),
                background = bg, onBackground = hsl(h, 0.12f, 0.10f),
                surface = surface ?: bg, onSurface = hsl(h, 0.12f, 0.10f),
                surfaceVariant = hsl(h, 0.18f, 0.90f), onSurfaceVariant = hsl(h, 0.10f, 0.32f),
                surfaceContainerLowest = Color.White, surfaceContainerLow = hsl(h, 0.22f, 0.95f),
                surfaceContainer = hsl(h, 0.2f, 0.93f), surfaceContainerHigh = hsl(h, 0.18f, 0.91f),
                surfaceContainerHighest = hsl(h, 0.16f, 0.88f),
                outline = hsl(h, 0.10f, 0.50f), outlineVariant = hsl(h, 0.14f, 0.80f),
            )
        }
        Shade.DARK, Shade.AMOLED -> {
            val amoled = shade == Shade.AMOLED
            val bg = background ?: if (amoled) Color.Black else hsl(h, 0.22f, 0.055f)
            fun cont(l: Float) = if (amoled) hsl(h, 0.12f, l * 0.75f) else hsl(h, 0.20f, l)
            darkColorScheme(
                primary = hsl(h, minOf(s, 0.62f), 0.55f + 0.37f * grey), onPrimary = hsl(h, 0.5f, 0.09f),
                primaryContainer = hsl(h, s * 0.75f, 0.20f), onPrimaryContainer = hsl(h, 0.5f, 0.86f),
                secondary = hsl(h, s * 0.45f, 0.62f), onSecondary = hsl(h, 0.4f, 0.10f),
                secondaryContainer = hsl(h, s * 0.40f, 0.17f), onSecondaryContainer = hsl(h, 0.3f, 0.86f),
                tertiary = hsl(h + 40, 0.42f, 0.64f), onTertiary = hsl(h + 40, 0.4f, 0.10f),
                tertiaryContainer = hsl(h + 40, 0.3f, 0.19f), onTertiaryContainer = hsl(h + 40, 0.3f, 0.86f),
                background = bg, onBackground = hsl(h, 0.10f, 0.91f),
                surface = surface ?: bg, onSurface = hsl(h, 0.10f, 0.91f),
                surfaceVariant = cont(0.15f), onSurfaceVariant = hsl(h, 0.12f, 0.72f),
                surfaceContainerLowest = if (amoled) Color.Black else hsl(h, 0.22f, 0.04f),
                surfaceContainerLow = cont(0.075f), surfaceContainer = cont(0.095f),
                surfaceContainerHigh = cont(0.12f), surfaceContainerHighest = cont(0.15f),
                outline = hsl(h, 0.16f, 0.40f), outlineVariant = hsl(h, 0.18f, 0.22f),
            )
        }
    }
}

fun AppSettings.accentColor(): Color =
    (if (accentFromWallpaper) WallColors.seed(wallpaper.file)?.let { Color(it) } else null)
        ?: if (accent == Accent.CUSTOM) Color(customAccent.toInt()) else Color(accent.argb.toInt())

/**
 * Колір теми зі шпалер (як у Malachite з обкладинки): яскравий колір фото; чорно-біле фото дає
 * нейтральну тему — сірий колір, з якого [schemeFromSeed] будує сіру схему. Рахується раз на фото.
 */
object WallColors {
    private var path: String? = null
    private var cached: Int? = null

    @Synchronized fun seed(file: String?): Int? {
        if (file == null) return null
        if (file == path) return cached
        val bmp = runCatching {
            android.graphics.BitmapFactory.decodeFile(file, android.graphics.BitmapFactory.Options().apply { inSampleSize = 16 })
        }.getOrNull()
        cached = bmp?.let { b ->
            val p = runCatching { androidx.palette.graphics.Palette.from(b).maximumColorCount(16).generate() }.getOrNull()
            val sw = p?.vibrantSwatch ?: p?.lightVibrantSwatch ?: p?.dominantSwatch
            if (sw == null) null else if (colourfulness(b) < 0.25f) 0xFF9E9E9E.toInt() else sw.rgb
        }
        path = file
        return cached
    }

    /** Яка частка пікселів справді кольорова (0 — чорно-біле фото … 1). */
    private fun colourfulness(b: android.graphics.Bitmap): Float {
        val small = android.graphics.Bitmap.createScaledBitmap(b, 48, 48, true)
        val px = IntArray(48 * 48); small.getPixels(px, 0, 48, 0, 0, 48, 48)
        var counted = 0; var colourful = 0
        for (c in px) {
            val r = (c shr 16) and 255; val g = (c shr 8) and 255; val bl = c and 255
            val mx = maxOf(r, g, bl); val mn = minOf(r, g, bl)
            if ((mx + mn) / 2 !in 20..240) continue
            counted++
            if (mx - mn > 38) colourful++
        }
        if (counted < px.size / 20) return 0f
        return ((colourful.toFloat() / counted - 0.04f) / 0.18f).coerceIn(0f, 1f)
    }
}

fun AppSettings.shade(systemDark: Boolean): Shade = when (themeMode) {
    ThemeMode.DARK -> Shade.DARK
    ThemeMode.AMOLED -> Shade.AMOLED
    ThemeMode.LIGHT -> Shade.LIGHT
    ThemeMode.SYSTEM -> if (systemDark) Shade.DARK else Shade.LIGHT
}

fun AppSettings.scheme(systemDark: Boolean): ColorScheme = schemeFromSeed(
    accentColor(), shade(systemDark),
    customBackground?.let { Color(it.toInt()) }, customSurface?.let { Color(it.toInt()) },
)

/** Кольори розкладу: підсвітка «зараз» і «далі», радіус кутів. */
data class RozkladLook(val now: Color, val next: Color, val radius: Int, val light: Boolean)

val LocalLook = staticCompositionLocalOf { RozkladLook(Color(0xFF2E8B57), Color(0x552E8B57), 16, false) }

@Composable
fun RozkladTheme(s: AppSettings, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    // зміна кольору (інший акцент, інші шпалери) — плавно, як у Malachite
    val seed by androidx.compose.animation.animateColorAsState(s.accentColor(), androidx.compose.animation.core.tween(350), label = "seed")
    val scheme = schemeFromSeed(seed, s.shade(dark), s.customBackground?.let { Color(it.toInt()) }, s.customSurface?.let { Color(it.toInt()) })
    val light = s.shade(dark) == Shade.LIGHT
    val look = RozkladLook(
        now = s.nowColor?.let { Color(it.toInt()) } ?: scheme.primary,
        next = s.nextColor?.let { Color(it.toInt()) } ?: scheme.primary.copy(alpha = 0.35f),
        radius = s.radius, light = light,
    )
    val base = Typography()
    fun TextStyle.scaled() = copy(fontSize = fontSize * s.fontScale, lineHeight = lineHeight * s.fontScale)
    val typo = Typography(
        displaySmall = base.displaySmall.scaled(), headlineMedium = base.headlineMedium.scaled(),
        headlineSmall = base.headlineSmall.scaled(), titleLarge = base.titleLarge.scaled(),
        titleMedium = base.titleMedium.scaled(), titleSmall = base.titleSmall.scaled(),
        bodyLarge = base.bodyLarge.scaled(), bodyMedium = base.bodyMedium.scaled(), bodySmall = base.bodySmall.scaled(),
        labelLarge = base.labelLarge.scaled(), labelMedium = base.labelMedium.scaled(), labelSmall = base.labelSmall.scaled(),
    )
    val r = s.radius.coerceIn(0, 40)
    val shapes = Shapes(
        extraSmall = RoundedCornerShape((r / 3).dp), small = RoundedCornerShape((r / 2).dp),
        medium = RoundedCornerShape(r.dp), large = RoundedCornerShape((r * 1.25f).dp), extraLarge = RoundedCornerShape((r * 1.6f).dp),
    )
    CompositionLocalProvider(LocalLook provides look) {
        MaterialTheme(colorScheme = scheme, typography = typo, shapes = shapes, content = content)
    }
}
