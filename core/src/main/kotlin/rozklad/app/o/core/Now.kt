package rozklad.app.o.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/*
 * Що сьогодні і що зараз. Як у v9, але дні гнучкі: у кожної групи свої дні з подіями, у кожного
 * дня може бути свій час. Без семестрів активним вважається кожен вибраний день тижня,
 * крім канікул (так само рахують віджети).
 */

data class DayInfo(val active: Boolean, val text: String = "")

private val DDMM = DateTimeFormatter.ofPattern("dd.MM")
fun ddmm(d: LocalDate): String = d.format(DDMM)
fun ddmm(key: String): String = ddmm(LocalDate.parse(key))

fun Schedule.dayInfo(date: LocalDate, cls: String?): DayInfo {
    val k = date.toString()
    for (h in holidays) if (k >= h.from && k <= h.to) return DayInfo(false, h.name + tr(" до ") + ddmm(h.to))
    if (terms.isNotEmpty() && (k < terms.first().from || k > terms.last().to)) return DayInfo(false, if (labels == null) tr("Літні канікули") else tr("Поза періодами"))
    if (date.dayOfWeek.value !in daysOf(cls)) return DayInfo(false, tr("Сьогодні вихідний"))
    if (terms.isNotEmpty() && terms.none { k >= it.from && k <= it.to }) return DayInfo(false, if (labels == null) tr("Канікули") else tr("Вихідний період"))
    return DayInfo(true)
}

fun Schedule.nextActiveDay(date: LocalDate, cls: String?): LocalDate? {
    var x = date
    repeat(400) {
        x = x.plusDays(1)
        if (dayInfo(x, cls).active) return x
    }
    return null
}

/** День тижня, який показувати: сьогодні, а у вихідний — найближчий день з подіями. */
fun Schedule.autoDay(date: LocalDate, cls: String?): Int =
    if (dayInfo(date, cls).active) date.dayOfWeek.value
    else nextActiveDay(date, cls)?.dayOfWeek?.value ?: daysOf(cls).minOrNull() ?: 1

/**
 * Події групи в цей день. Без груп кожен рядок часу — подія (як у v9): повертаються непорожні
 * мітки, щоб «зараз/далі» рахувалися.
 */
fun Schedule.lessonsOf(cls: String?, day: Int): List<String> {
    if (classes.isEmpty()) return bellsFor(day).indices.map { names.slot + " " + (it + 1) }
    if (day !in daysOf(cls)) return emptyList()
    return cls(cls)?.lessons?.get(day) ?: emptyList()
}

sealed class Now {
    /** Уроків сьогодні немає. */
    data object None : Now()
    data class Before(val next: Int, val leftSec: Int) : Now()
    data class Lesson(val cur: Int, val next: Int, val last: Boolean, val leftSec: Int, val breakMin: Int) : Now()
    data class Break(val after: Int, val next: Int, val leftSec: Int, val breakMin: Int) : Now()
    data object After : Now()

    fun isNow(i: Int) = this is Lesson && cur == i
    fun isNext(i: Int) = when (this) {
        is Lesson -> next == i
        is Break -> next == i
        is Before -> next == i
        else -> false
    }
}

/** Перша й остання непорожня подія, що має рядок часу. */
fun span(list: List<String>, bells: Int): Pair<Int, Int> {
    var first = -1
    var last = -1
    for (i in 0 until minOf(list.size, bells)) if (list[i].isNotEmpty()) {
        if (first < 0) first = i
        last = i
    }
    return first to last
}

/** Стан у момент [sec] (секунди від початку доби) для подій [list] і часу [bells]. */
fun stateAt(sec: Int, bells: List<Bell>, list: List<String>): Now {
    val (first, last) = span(list, bells.size)
    if (first < 0) return Now.None
    fun start(i: Int) = bells[i].startMin * 60
    fun end(i: Int) = bells[i].endMin * 60
    fun brk(i: Int) = bells[i + 1].startMin - bells[i].endMin
    if (sec < start(first)) return Now.Before(first, start(first) - sec)
    for (i in first..last) {
        if (sec >= start(i) && sec < end(i)) {
            val isLast = i == last
            return Now.Lesson(i, if (isLast) -1 else i + 1, isLast, end(i) - sec, if (isLast) 0 else brk(i))
        }
        if (i < last && sec >= end(i) && sec < start(i + 1)) return Now.Break(i, i + 1, start(i + 1) - sec, brk(i))
    }
    return Now.After
}

fun fmtLeft(sec: Int): String {
    val s = maxOf(0, sec)
    val h = s / 3600
    val m = (s % 3600) / 60
    val r = s % 60
    return if (h > 0) "$h:${pad2(m)}:${pad2(r)}" else "${pad2(m)}:${pad2(r)}"
}

fun fmtIn(sec: Int): String {
    val m = (sec + 59) / 60
    val h = m / 60
    val r = m % 60
    return tr("через ") + if (h > 0) tr("%1 год", h) + (if (r > 0) tr(" %1 хв", r) else "") else tr("%1 хв", r)
}

/** Множина «ДН» для підпису: «ПН–ПТ», «ПН–СБ», «ПН, СР, ПТ». */
fun daysLabel(days: Set<Int>): String {
    val s = days.sorted()
    if (s.isEmpty()) return "—"
    val contiguous = s.zipWithNext().all { (a, b) -> b == a + 1 }
    return if (contiguous && s.size >= 3) DAY_SHORT[s.first()] + "–" + DAY_SHORT[s.last()]
    else s.joinToString(", ") { DAY_SHORT[it] }
}
