package rozklad.app.o.data

import rozklad.app.o.core.tr

import kotlinx.serialization.Serializable
import rozklad.app.o.core.FxMath

@Serializable
enum class ThemeMode(private val key: String) {
    DARK("Темна (за замовчуванням)"), AMOLED("Темна AMOLED (чорний фон)"), LIGHT("Світла"), SYSTEM("Як у системі");

    /** Назва мовою застосунку (перекладається при показі: enum вантажиться ще до вибору мови). */
    val title: String get() = tr(key)
}

/** Готові кольори акценту + свій. */
@Serializable
enum class Accent(private val key: String, val argb: Long) {
    EMERALD("Смарагдовий", 0xFF2E8B57),
    RED("Червоний", 0xFFE53935),
    ORANGE("Помаранчевий", 0xFFFB8C00),
    YELLOW("Жовтий", 0xFFFDD835),
    GREEN("Зелений", 0xFF43A047),
    CYAN("Блакитний", 0xFF29B6F6),
    BLUE("Синій", 0xFF1E88E5),
    VIOLET("Фіолетовий", 0xFF8E24AA),
    WHITE("Білий (за замовчуванням)", 0xFFF1F8F3),
    CUSTOM("Свій колір", 0xFF2E8B57);

    /** Назва мовою застосунку (перекладається при показі: enum вантажиться ще до вибору мови). */
    val title: String get() = tr(key)
}

/** Вигляд одного блоку головного екрана. Кольори null — як у темі. */
@Serializable
data class BlockStyle(
    val scale: Int = 100,          // розмір тексту 70–150 %
    val bg: Long? = null,
    val fg: Long? = null,
    val alpha: Int = 100,          // непрозорість фону блоку, %
    val blur: Int? = null,         // розмиття шпалер під блоком; null — як загалом
    /** Заокруглення кутів, dp: лівий верхній, правий верхній, правий нижній, лівий нижній; null — як у темі. */
    val corners: List<Int>? = null,
)

@Serializable
data class PhotoItem(
    val file: String,
    val w: Int = 1,                // ширина в клітинках сітки
    val h: Int = 1,                // висота в клітинках
    val alpha: Int = 100,
    val blur: Int = 0,
    val invert: Boolean = false,
    val tint: Long? = null,        // накладання кольору
    val tintStrength: Int = 50,
    val mono: Boolean = false,     // «відтінок»: усе фото в кольорі tint
)

enum class BlockKind(private val key: String, val custom: Boolean = false) {
    STATUS("Картка «Зараз»"),
    BELLS("Час"), LESSONS("Розклад подій"), YEAR("Календар"), MEALS("Харчування"),
    EVACUATION("Евакуація"), DUTY("Чергування"), PHOTOS("Фото", true), FX("Конвертер валют", true),
    TABLE("Своя таблиця"), TEXT("Нотатка", true), CHECK("Чек-лист", true), COUNTDOWN("Відлік", true);

    /** Назва мовою застосунку (перекладається при показі: enum вантажиться ще до вибору мови). */
    val title: String get() = tr(key)
}

@Serializable
data class HomeBlock(
    val id: String,
    val kind: String,
    val hidden: Boolean = false,
    val style: BlockStyle = BlockStyle(),
    val title: String = "",
    // фото
    val photos: List<PhotoItem> = emptyList(),
    val columns: Int = 2,
    val cellHeight: Int = 160,
    val gap: Int = 4,
    val width: Int = 100,
    val frame: Boolean = false,
    // конвертер: перша пара (її бачать і старіші версії) і всі пари, до трьох
    val fxFrom: String = "USD",
    val fxTo: String = "UAH",
    /** Пари конвертера, кожна зі своїми валютами (порожньо — одна пара [fxFrom] → [fxTo], як у старих блоках). */
    val fxPairs: List<FxPair> = emptyList(),
    /** Ширина в рядку: із 4 частин (4 — уся ширина, 2 — половина, 1 — чверть). Сусідні вужчі блоки стають поруч. */
    val span: Int = 4,
    /** Своя таблиця розкладу, яку показує блок TABLE. */
    val tableId: String = "",
    /** Текст блоку TEXT. */
    val text: String = "",
    /** Не показувати заголовок блоку. */
    val hideTitle: Boolean = false,
    /** Пункти чек-листа (CHECK). */
    val checks: List<CheckItem> = emptyList(),
    /** Відлік (COUNTDOWN): до якої миті, «2026-12-31T00:00». */
    val target: String = "",
) {
    val blockKind: BlockKind get() = BlockKind.entries.firstOrNull { it.name == kind } ?: BlockKind.LESSONS

    /** Пари конвертера: від однієї до трьох. */
    val pairs: List<FxPair> get() = fxPairs.ifEmpty { listOf(FxPair(fxFrom, fxTo)) }.take(FxMath.MAX_PAIRS)

    /** Інші пари конвертера; перша лишається й у [fxFrom] / [fxTo]. Без жодної пари блок не лишається. */
    fun withPairs(p: List<FxPair>): HomeBlock =
        if (p.isEmpty()) this else copy(fxPairs = p.take(FxMath.MAX_PAIRS), fxFrom = p[0].from, fxTo = p[0].to)
}

/** Пара конвертера валют: з якої валюти й у яку. */
@Serializable
data class FxPair(val from: String = "USD", val to: String = "UAH")

/** Пункт чек-листа: текст і галочка. */
@Serializable
data class CheckItem(val text: String, val done: Boolean = false)

fun defaultBlocks(): List<HomeBlock> = listOf(
    BlockKind.STATUS, BlockKind.BELLS, BlockKind.LESSONS, BlockKind.YEAR, BlockKind.MEALS, BlockKind.EVACUATION, BlockKind.DUTY,
).map { HomeBlock(it.name.lowercase(), it.name) }

@Serializable
data class WallpaperSettings(
    val file: String? = null,
    val cx: Double = 0.5,
    val cy: Double = 0.5,
    val zoom: Double = 1.0,
    val dim: Int = 0,              // затемнення 0–90
    val clear: Int = 40,           // прозорість таблиць над фото 0–100
    val blur: Int = 0,             // розмиття під таблицями 0–100
)

/** Віджет (один, підлаштовується під розмір). */
@Serializable
data class WidgetSettings(
    val show: String = "auto",     // auto | lessons | bells | both
    val ownColor: Long? = null,    // null — кольори теми застосунку
    val alpha: Float = 0.88f,      // непрозорість фону
    val textScale: Float = 1f,
    val radius: Int = 22,
    val accentNow: Boolean = true, // подія «зараз» кольором акценту
    val photo: Boolean = false,    // шпалери застосунку під віджетом
    /** Що показати у вільному місці великого віджета: "next" — наступний день, "none" — нічого. */
    val extra: String = "next",
)

@Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accent: Accent = Accent.WHITE,
    val customAccent: Long = 0xFF2E8B57,
    val customBackground: Long? = null,
    val customSurface: Long? = null,
    val nowColor: Long? = null,    // підсвітка «зараз»; null — акцент
    val nextColor: Long? = null,   // підсвітка «далі»; null — приглушений акцент
    val fontScale: Float = 1f,
    val animations: Boolean = true,
    val radius: Int = 16,          // заокруглення кутів, dp
    val tableLines: Boolean = true, // лінії між рядками й стовпцями таблиць
    val cls: String? = null,       // своя група
    val wallpaper: WallpaperSettings = WallpaperSettings(),
    val blocks: List<HomeBlock> = defaultBlocks(),
    val widget: WidgetSettings = WidgetSettings(),
    val authorName: String = "",
    /** Закріплені автори: id розкладу → відкритий ключ (base64), щоб підробку оновлення було видно. */
    val pins: Map<String, String> = emptyMap(),
    val introShown: Boolean = false,
    /** Кольори теми — від шпалер. */
    val accentFromWallpaper: Boolean = false,
    /** Мова: "system", "uk", "ru", "en". */
    val language: String = "uk",
    /** Вигляд розкладу: "list" — усе вниз одним списком, "pages" — кожен день на своїй сторінці, гортати вбік. */
    val layout: String = "list",
    /** Ефект перегортання сторінок (як у робочого столу HyperOS). */
    val pageEffect: String = "classic",
    /** Вібрація при перемиканні днів: 0 — вимкнено, 1 — легка, 2 — середня, 3 — сильна. */
    val haptic: Int = 1,
    /** Прозорість таблиць без шпалер, % (зі шпалерами — wallpaper.clear). */
    val plainClear: Int = 0,
    /** Смуга дня в картці «Сьогодні»: події відрізками за часом, де ми зараз. */
    val dayBar: Boolean = true,
    /** Блоки на сторінці (режим сторінок): "top" — зверху, "center" — посередині. */
    val pageAlign: String = "top",
    /** Вибрана група для кожного збереженого розкладу (id розкладу → група). */
    val clsBy: Map<String, String> = emptyMap(),
    /** Збережені стилі: шпалери, кольори, розстановка блоків, сторінки чи список. */
    val styles: List<SavedStyle> = emptyList(),
)

/** Як розставлено блок у стилі (без вмісту: текст нотаток, чек-листи й фото лишаються свої). */
@Serializable
data class StyleBlock(val id: String, val hidden: Boolean = false, val style: BlockStyle = BlockStyle(), val span: Int = 4, val hideTitle: Boolean = false)

/** Збережений стиль вигляду. */
@Serializable
data class SavedStyle(
    val id: String,
    val name: String,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val accent: Accent = Accent.GREEN,
    val customAccent: Long = 0xFF2E8B57,
    val customBackground: Long? = null,
    val customSurface: Long? = null,
    val nowColor: Long? = null,
    val nextColor: Long? = null,
    val fontScale: Float = 1f,
    val radius: Int = 16,
    val tableLines: Boolean = true,
    val wallpaper: WallpaperSettings = WallpaperSettings(),
    val accentFromWallpaper: Boolean = false,
    val layout: String = "list",
    val pageEffect: String = "classic",
    val pageAlign: String = "top",
    val dayBar: Boolean = true,
    val blocks: List<StyleBlock> = emptyList(),
    val plainClear: Int = 0,
)

/** Зняти поточний вигляд у стиль. */
fun AppSettings.toStyle(id: String, name: String) = SavedStyle(
    id, name, themeMode, accent, customAccent, customBackground, customSurface, nowColor, nextColor, fontScale, radius, tableLines,
    wallpaper, accentFromWallpaper, layout, pageEffect, pageAlign, dayBar,
    blocks.map { StyleBlock(it.id, it.hidden, it.style, it.span, it.hideTitle) },
    plainClear,
)

/**
 * Застосувати стиль: кольори, шпалери й вигляд — зі стилю; блоки стають у його порядку й вигляді,
 * але вміст кожного (нотатки, чек-листи, фото) лишається теперішнім. Нові блоки, яких стиль не знав, — у кінці.
 */
fun AppSettings.withStyle(t: SavedStyle): AppSettings {
    val byId = blocks.associateBy { it.id }
    val ordered = t.blocks.mapNotNull { sb -> byId[sb.id]?.copy(hidden = sb.hidden, style = sb.style, span = sb.span, hideTitle = sb.hideTitle) }
    val rest = blocks.filter { b -> t.blocks.none { it.id == b.id } }
    return copy(
        themeMode = t.themeMode, accent = t.accent, customAccent = t.customAccent, customBackground = t.customBackground,
        customSurface = t.customSurface, nowColor = t.nowColor, nextColor = t.nextColor, fontScale = t.fontScale, radius = t.radius,
        tableLines = t.tableLines, wallpaper = t.wallpaper.takeIf { w -> w.file == null || java.io.File(w.file).isFile } ?: t.wallpaper.copy(file = null),
        accentFromWallpaper = t.accentFromWallpaper, layout = t.layout, pageEffect = t.pageEffect, pageAlign = t.pageAlign, dayBar = t.dayBar, plainClear = t.plainClear,
        blocks = if (t.blocks.isEmpty()) blocks else ordered + rest,
    )
}

/** Ефекти перегортання сторінок: id → назва. */
val PAGE_EFFECTS = listOf(
    "classic" to tr("Класичний (з відскоком)"),
    "classic_no_overshoot" to tr("Класичний без відскоку"),
    "cube" to tr("Куб"),
    "fade" to tr("Згасання (fade out)"),
    "fall" to tr("Падіння (fall down)"),
    "left_page" to tr("Ліва сторінка (внутрішній куб)"),
    "rotate" to tr("Обертання"),
    "stack" to tr("Стос"),
)
