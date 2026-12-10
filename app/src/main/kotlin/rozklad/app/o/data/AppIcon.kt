package rozklad.app.o.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import kotlin.math.abs

/**
 * Колір значка на робочому столі (як у Malachite).
 *
 * Android не вміє перефарбувати значок встановленого застосунку, зате дозволяє кілька входів
 * (activity-alias) з різними значками, з яких увімкнено один. Значок є в кольорах усіх акцентів,
 * для свого кольору береться найближчий за відтінком, для білого/чорного/сірого — сірий.
 * Перемикається лише коли користувач виходить із застосунку: деякі лаунчери при цьому перемальовують
 * або переставляють значок.
 */
object AppIcon {
    private val ALIASES = mapOf(
        Accent.MALACHITE to "IconMalachite", Accent.RED to "IconRed", Accent.ORANGE to "IconOrange",
        Accent.YELLOW to "IconYellow", Accent.GREEN to "IconGreen", Accent.CYAN to "IconCyan",
        Accent.BLUE to "IconBlue", Accent.VIOLET to "IconViolet",
    )
    private const val GREY = "IconGrey"
    private const val DEFAULT = "IconGrey" // увімкнений у маніфесті (білий акцент за замовчуванням — сірий значок)
    private val ALL = ALIASES.values + GREY

    fun wanted(s: AppSettings): String {
        val wall = if (s.accentFromWallpaper) rozklad.app.o.ui.theme.WallColors.seed(s.wallpaper.file) else null
        if (wall == null && s.accent == Accent.WHITE) return GREY
        if (wall == null && s.accent != Accent.CUSTOM) return ALIASES.getValue(s.accent)
        val color = wall?.toLong() ?: s.customAccent
        val hsl = FloatArray(3).also { androidx.core.graphics.ColorUtils.colorToHSL(color.toInt(), it) }
        if (hsl[1] < 0.10f || hsl[2] > 0.94f || hsl[2] < 0.06f) return GREY // як нейтральна тема в Theme.kt
        fun hue(c: Long) = FloatArray(3).also { Color.colorToHSV(c.toInt(), it) }[0]
        fun dist(a: Float, b: Float) = abs(a - b).let { minOf(it, 360f - it) }
        val h = hue(color)
        return ALIASES.minBy { dist(hue(it.key.argb), h) }.value
    }

    fun apply(context: Context, s: AppSettings) {
        runCatching {
            val pm = context.packageManager
            val want = wanted(s)
            fun c(alias: String) = ComponentName(context.packageName, "rozklad.app.o.$alias")
            fun on(alias: String) = when (pm.getComponentEnabledSetting(c(alias))) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
                else -> alias == DEFAULT
            }
            if (on(want) && ALL.none { it != want && on(it) }) return
            // спершу новий — щоб не було миті без значка
            pm.setComponentEnabledSetting(c(want), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            for (a in ALL) if (a != want && on(a))
                pm.setComponentEnabledSetting(c(a), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }
}
