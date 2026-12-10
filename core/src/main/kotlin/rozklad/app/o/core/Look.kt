package rozklad.app.o.core

import kotlinx.serialization.Serializable

/** Кольори, які можна змінити окремо для світлої й темної теми. */
val COLOR_KEYS = listOf("bg", "text", "line", "now", "next")
val COLOR_TITLES = mapOf("bg" to tr("Фон"), "text" to tr("Текст"), "line" to tr("Рамки"), "now" to tr("Підсвітка «зараз»"), "next" to tr("Підсвітка «далі»"))

/** 20 готових кольорів (як у v9). */
val SWATCHES = listOf(
    "#000000", "#1c1c1e", "#0d1b2a", "#10261a", "#2a0f16",
    "#ffffff", "#f5f0e1", "#e3f2fd", "#e8f5e9", "#fff3e0",
    "#9e9e9e", "#00e5ff", "#2979ff", "#d500f9", "#ff4081",
    "#00c853", "#76ff03", "#ffd600", "#ff9100", "#ff1744",
)

@Serializable
data class WpLook(val dim: Int? = null, val clear: Int? = null, val blur: Int? = null)

/** Стиль віджетів, яким можна поділитися (без фото і без того, що показувати). */
@Serializable
data class WidgetStyle(
    val theme: String? = null,
    val bg: String? = null,
    val color: String? = null,
    val clear: Int? = null,
    val blur: Int? = null,
    val dim: Int? = null,
    val radius: Int? = null,
    val scale: Int? = null,
)

/** Оформлення: тема, акцент, кольори, кути, налаштування шпалер, стиль віджетів. */
@Serializable
data class Look(
    val theme: String? = null,
    val accent: String? = null,
    val colors: Map<String, Map<String, String>>? = null,
    val radius: Int? = null,
    val wp: WpLook? = null,
    val widget: WidgetStyle? = null,
)
