package rozklad.app.o.core

/**
 * Мови застосунку: українська (рядки в коді), російська й англійська (словники в [I18nData]).
 * Мова обирається на старті застосунку; зміна мови — перезапуск (так оновлюються й назви днів, і все інше).
 */
object I18n {
    /** "uk", "ru" або "en". */
    @Volatile var lang: String = "uk"

    /** "system" → мова телефона, якщо вона одна з трьох (інакше англійська); інакше — як вибрано. */
    fun resolve(choice: String, systemLang: String): String = when (choice) {
        "uk", "ru", "en" -> choice
        else -> when (systemLang) { "uk", "ru" -> systemLang; else -> "en" }
    }
}

/** Переклад рядка (ключ — український текст; %1, %2… — підстановки, %% — знак відсотка). */
fun tr(key: String, vararg args: Any?): String {
    val text = when (I18n.lang) {
        "ru" -> I18nData.RU[key]
        "en" -> I18nData.EN[key]
        else -> null
    } ?: key
    if (args.isEmpty() && '%' !in text) return text
    val sb = StringBuilder(text.length + 16)
    var i = 0
    while (i < text.length) {
        val c = text[i]
        if (c == '%' && i + 1 < text.length) {
            val n = text[i + 1]
            if (n == '%') { sb.append('%'); i += 2; continue }
            if (n.isDigit()) {
                var j = i + 1
                while (j < text.length && text[j].isDigit()) j++
                val k = text.substring(i + 1, j).toInt() - 1
                sb.append(args.getOrNull(k)?.toString() ?: "")
                i = j; continue
            }
        }
        sb.append(c); i++
    }
    return sb.toString()
}
