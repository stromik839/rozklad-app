package rozklad.app.o.core

import kotlinx.serialization.Serializable

/** Рядок часу: початок і кінець події, "08:30". */
@Serializable
data class Bell(val start: String, val end: String) {
    val startMin: Int get() = minutes(start)
    val endMin: Int get() = minutes(end)
}

/** Семестр або канікули: дати "2026-09-01" включно. */
@Serializable
data class Period(val from: String, val to: String, val name: String)

/**
 * Група: назва, свої дні з подіями (null — як у всього розкладу) і події на кожен день тижня
 * (ключ 1 = понеділок … 7 = неділя; порожній рядок — «вікно»).
 */
@Serializable
data class ScheduleGroup(
    val name: String,
    val days: Set<Int>? = null,
    val lessons: Map<Int, List<String>> = emptyMap(),
)

@Serializable
data class Meal(val who: String, val time: String, val cls: List<String> = emptyList())

@Serializable
data class EvacRow(val who: String, val route: String, val cls: List<String> = emptyList())

@Serializable
data class EvacFloor(val floor: String, val rows: List<EvacRow>)

@Serializable
data class DutyItem(val cls: String, val where: String)

@Serializable
data class DutyDay(val day: Int, val items: List<DutyItem>)

/**
 * Свої назви: розклад не обов’язково шкільний. [slot] — одна подія (подія, пара, зміна…),
 * [group] — для кого (група, команда, людина), [times] — таблиця часу, [slots] — таблиця подій, [now] — «зараз».
 */
@Serializable
data class Labels(
    val slot: String = "Подія", // no-tr: зберігаються українською, перекладає [shown]
    val group: String = "Група", // no-tr
    val times: String = "Час", // no-tr
    val slots: String = "Розклад", // no-tr
    val now: String = "Зараз", // no-tr
    val groups: String = "Групи", // no-tr: кілька «для кого» (групи, команди…)
    val gap: String = "Пауза", // no-tr: проміжок між подіями
) {
    /** Для показу: стандартні назви — мовою застосунку, свої — як є. */
    fun shown() = Labels(tr(slot), tr(group), tr(times), tr(slots), tr(now), tr(groups), tr(gap))

    companion object {
        val NEUTRAL = Labels()
        val SCHOOL = Labels("Урок", "Клас", "Дзвінки", "Уроки", "Зараз", "Класи", "Перерва") // no-tr
        val UNI = Labels("Пара", "Група", "Час пар", "Пари", "Зараз", "Групи", "Перерва") // no-tr
        val WORK = Labels("Зміна", "Людина", "Години", "Зміни", "Зараз", "Люди", "Перерва") // no-tr
        val SPORT = Labels("Тренування", "Група", "Час", "Тренування", "Зараз", "Групи", "Відпочинок") // no-tr
        val PRESETS = listOf("Звичайні" to NEUTRAL, "Школа" to SCHOOL, "Університет" to UNI, "Робота" to WORK, "Спорт" to SPORT) // no-tr
    }
}

/**
 * Своя таблиця: назва, стовпці й рядки. [byDay] — свої рядки на окремі дні тижня (1…7);
 * якщо на день немає — показуються [rows].
 */
@Serializable
data class CustomTable(
    val id: String,
    val title: String,
    val columns: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val byDay: Map<Int, List<List<String>>> = emptyMap(),
) {
    fun rowsFor(day: Int): List<List<String>> = byDay[day] ?: rows
}

/** Хто склав розклад: відкритий ключ P-256 (65 байтів, base64) і, за бажанням, ім’я. */
@Serializable
data class Author(val key: String, val name: String = "")

/**
 * Розклад (версія 2). Обов’язковий лише час: груп може й не бути — тоді кожен рядок часу
 * вважається подією (як у v9).
 */
@Serializable
data class Schedule(
    val v: Int = 2,
    val id: String,
    val rev: Int = 0,
    val title: String = "",
    val year: String = "",
    /** Дні з подіями: 1 = понеділок … 7 = неділя. */
    val days: Set<Int> = WEEKDAYS,
    val bells: List<Bell> = emptyList(),
    /** Свій час на окремий день тижня (скорочена п’ятниця, інша субота). */
    val bellsByDay: Map<Int, List<Bell>> = emptyMap(),
    val classes: List<ScheduleGroup> = emptyList(),
    val terms: List<Period> = emptyList(),
    val holidays: List<Period> = emptyList(),
    val meals: List<Meal> = emptyList(),
    val evacuation: List<EvacFloor> = emptyList(),
    val duty: List<DutyDay> = emptyList(),
    val author: Author? = null,
    /** Свої назви; null — старий розклад (події, групи, час). */
    val labels: Labels? = null,
    val tables: List<CustomTable> = emptyList(),
) {
    val names: Labels get() = (labels ?: Labels.SCHOOL).shown()
    fun bellsFor(day: Int): List<Bell> = bellsByDay[day] ?: bells
    fun cls(name: String?): ScheduleGroup? = classes.firstOrNull { it.name == name }
    fun daysOf(name: String?): Set<Int> = cls(name)?.days ?: days
    /** Усі дні, коли хоч у когось є події (для віджетів і «наступного дня з подіями»). */
    val anyDays: Set<Int> get() = days + classes.flatMap { it.days ?: emptySet() }
}

/** Частини, якими можна ділитися разом або окремо. */
enum class Part(private val key: String) {
    LESSONS("Події"),
    BELLS("Час і дні"),
    CALENDAR("Календар"),
    MEALS("Харчування"),
    EVACUATION("Евакуація"),
    DUTY("Чергування"),
    TABLES("Свої таблиці"),
    LOOK("Оформлення"),
    WALLPAPER("Шпалери");

    /** Назва мовою застосунку (перекладається при показі: enum вантажиться ще до вибору мови). */
    val title: String get() = tr(key)
}

val SCHEDULE_PARTS = listOf(Part.LESSONS, Part.BELLS, Part.CALENDAR, Part.MEALS, Part.EVACUATION, Part.DUTY, Part.TABLES)

val WEEKDAYS: Set<Int> = setOf(1, 2, 3, 4, 5)
val DAY_NAMES = listOf("", tr("Понеділок"), tr("Вівторок"), tr("Середа"), tr("Четвер"), tr("П’ятниця"), tr("Субота"), tr("Неділя"))
val DAY_SHORT = listOf("", tr("ПН"), tr("ВТ"), tr("СР"), tr("ЧТ"), tr("ПТ"), tr("СБ"), tr("НД"))
val DAY_LOW = listOf("", tr("понеділок"), tr("вівторок"), tr("середа"), tr("четвер"), tr("п’ятниця"), tr("субота"), tr("неділя"))
val DAY_WHEN = listOf("", tr("у понеділок"), tr("у вівторок"), tr("у середу"), tr("у четвер"), tr("у п’ятницю"), tr("у суботу"), tr("у неділю"))

fun minutes(hm: String): Int = hm.substring(0, 2).toInt() * 60 + hm.substring(3, 5).toInt()
fun pad2(n: Int): String = if (n < 10) "0$n" else "$n"
