package rozklad.app.o.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.time.LocalDate
import java.time.format.DateTimeParseException

/*
 * Перевірка всього, що прийшло ззовні (код, QR, файл, старий застосунок): з кожного поля береться
 * лише те, що має сенс, довжини обрізаються, дати й час перевіряються. Повідомлення — ті самі, що й
 * у v9, щоб людині було зрозуміло, що виправити. Нічого з прийнятого ніколи не виконується і не
 * показується як розмітка: це лише текст і числа.
 */

/** Час, перерви й дні з подіями. */
data class BellsPart(val days: Set<Int>, val bells: List<Bell>, val byDay: Map<Int, List<Bell>>)

data class CalendarPart(val year: String, val terms: List<Period>, val holidays: List<Period>)

data class Wallpaper(val dataUrl: String, val crop: Crop)

data class Crop(val cx: Double = 0.5, val cy: Double = 0.5, val zoom: Double = 1.0)

/** Те, чим поділилися: які частини є і що в них. */
data class Shared(
    val id: String,
    val rev: Int,
    val title: String,
    val version: Int,
    val bells: BellsPart? = null,
    val calendar: CalendarPart? = null,
    val lessons: List<ScheduleGroup>? = null,
    val meals: List<Meal>? = null,
    val evacuation: List<EvacFloor>? = null,
    val duty: List<DutyDay>? = null,
    val labels: Labels? = null,
    val tables: List<CustomTable>? = null,
    val look: Look? = null,
    val wallpaper: Wallpaper? = null,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
) {
    val parts: List<Part>
        get() = buildList {
            if (lessons != null) add(Part.LESSONS)
            if (bells != null) add(Part.BELLS)
            if (calendar != null) add(Part.CALENDAR)
            if (!meals.isNullOrEmpty()) add(Part.MEALS)
            if (!evacuation.isNullOrEmpty()) add(Part.EVACUATION)
            if (!duty.isNullOrEmpty()) add(Part.DUTY)
            if (!tables.isNullOrEmpty()) add(Part.TABLES)
            if (look != null) add(Part.LOOK)
            if (wallpaper != null) add(Part.WALLPAPER)
        }
}

private val LOOKALIKE = mapOf(
    'A' to 'А', 'B' to 'В', 'E' to 'Е', 'K' to 'К', 'M' to 'М', 'H' to 'Н', 'O' to 'О', 'P' to 'Р', 'C' to 'С',
    'T' to 'Т', 'X' to 'Х', 'I' to 'І', 'a' to 'а', 'e' to 'е', 'o' to 'о', 'p' to 'р', 'c' to 'с', 'x' to 'х',
    'y' to 'у', 'i' to 'і',
)

/** «7-A» і «7-А» — та сама група: латинські літери, схожі на кириличні, замінюються. */
fun toCyr(s: String): String = buildString { s.forEach { append(LOOKALIKE[it] ?: it) } }

fun classKey(s: String): String = toCyr(s).uppercase()

private val SPACES = Regex("\\s+")
private val TIME = Regex("^(\\d{1,2})[:.](\\d{2})$")
private val ID = Regex("^[A-Za-z0-9_-]{1,40}$")
private val HEX = Regex("^#[0-9a-f]{6}$")
private val PHOTO = Regex("^data:image/(jpeg|png|webp);base64,[A-Za-z0-9+/=]*$")
private const val MAX_PHOTO = 16 * 1024 * 1024

internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; explicitNulls = false }

private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.takeIf { it.isString || it !is JsonNull }?.contentOrNull

/** Текст: пробіли стиснуті, обрізаний до [max] символів. */
fun clean(v: JsonElement?, max: Int = 60): String = clean(v.str() ?: "", max)

fun clean(s: String, max: Int = 60): String = s.replace(SPACES, " ").trim().take(max)

fun normTime(v: JsonElement?): String = normTime(v.str() ?: "")

fun normTime(s: String): String {
    val m = TIME.find(clean(s, 8)) ?: return ""
    val h = m.groupValues[1].toInt()
    val mi = m.groupValues[2].toInt()
    if (h > 23 || mi > 59) return ""
    return pad2(h) + ":" + pad2(mi)
}

fun isDateKey(s: String): Boolean {
    if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(s)) return false
    return try { LocalDate.parse(s).toString() == s } catch (e: DateTimeParseException) { false }
}

fun ddmmyyyy(k: String): String = k.substring(8, 10) + "." + k.substring(5, 7) + "." + k.substring(0, 4)

fun newId(): String = java.lang.Long.toString(System.currentTimeMillis(), 36) +
    java.lang.Long.toString((Math.random() * 2176782336.0).toLong(), 36)

private fun JsonElement?.arr(): List<JsonElement> = (this as? JsonArray) ?: emptyList()
private fun JsonElement?.obj(): JsonObject? = this as? JsonObject
private fun JsonElement?.num(): Double? = (this as? JsonPrimitive)?.let { p ->
    if (p is JsonNull) null else p.doubleOrNull ?: p.contentOrNull?.trim()?.toDoubleOrNull()
}?.takeIf { it.isFinite() }

fun normBells(list: JsonElement?, errors: MutableList<String>, label: String = ""): List<Bell> {
    val out = mutableListOf<Bell>()
    list.arr().forEachIndexed { k, b ->
        val n = (label + tr("рядок %1", k + 1)).replaceFirstChar { it.uppercase() }
        val a = if (b is JsonArray) normTime(b.getOrNull(0)) else normTime(b.obj()?.get("start"))
        val e = if (b is JsonArray) normTime(b.getOrNull(1)) else normTime(b.obj()?.get("end"))
        if (a.isEmpty() || e.isEmpty()) { errors += tr("%1: вкажіть час початку й кінця.", n); return@forEachIndexed }
        if (minutes(a) >= minutes(e)) errors += tr("%1: початок (%2) має бути раніше кінця (%3).", n, a, e)
        val prev = out.lastOrNull()
        if (prev != null && minutes(a) < minutes(prev.end)) {
            errors += tr("%1 починається (%2) раніше, ніж закінчується попередній (%3).", n, a, prev.end)
        }
        out += Bell(a, e)
    }
    if (out.size > 14) errors += label + tr("Забагато рядків на день (більше 14).")
    return out.take(14)
}

/** Множина днів 1..7 зі списку чисел; порожня або невалідна — null. */
fun normDays(v: JsonElement?): Set<Int>? {
    if (v !is JsonArray) return null
    val s = v.mapNotNull { it.num()?.toInt() }.filter { it in 1..7 }.toSortedSet()
    return s.ifEmpty { null }
}

fun normPeriods(list: JsonElement?, what: String, errors: MutableList<String>): List<Period> {
    val out = mutableListOf<Period>()
    list.arr().forEachIndexed { k, x ->
        val (a, b, name) = when (x) {
            is JsonArray -> Triple(clean(x.getOrNull(0), 10), clean(x.getOrNull(1), 10), clean(x.getOrNull(2), 40))
            is JsonObject -> Triple(clean(x["from"], 10), clean(x["to"], 10), clean(x["name"], 40))
            else -> return@forEachIndexed
        }
        if (name.isEmpty() && a.isEmpty() && b.isEmpty()) return@forEachIndexed
        val n = what + " " + (if (name.isNotEmpty()) "«$name»" else "${k + 1}")
        if (!isDateKey(a) || !isDateKey(b)) { errors += tr("%1: вкажіть обидві дати.", n); return@forEachIndexed }
        if (a > b) { errors += tr("%1: початок (%2) пізніше кінця (%3).", n, ddmmyyyy(a), ddmmyyyy(b)); return@forEachIndexed }
        if (name.isEmpty()) { errors += tr("%1 з %2: додайте назву.", what, ddmmyyyy(a)); return@forEachIndexed }
        out += Period(a, b, name)
    }
    return out.sortedBy { it.from }
}

fun normCalendar(src: JsonObject, errors: MutableList<String>): CalendarPart {
    val c = CalendarPart(clean(src["year"], 60), normPeriods(src["terms"], tr("Період"), errors),
        normPeriods(src["holidays"], tr("Вихідні"), errors))
    for (k in 1 until c.terms.size) {
        if (c.terms[k].from <= c.terms[k - 1].to) {
            errors += tr("Періоди «%1» і «%2» перетинаються.", c.terms[k - 1].name, c.terms[k].name)
        }
    }
    return c
}

private fun dayLessons(v: JsonElement?): List<String> {
    val list = v.arr().take(14).map { clean(it, 40) }.toMutableList()
    while (list.isNotEmpty() && list.last().isEmpty()) list.removeAt(list.lastIndex)
    return list
}

/** Групи й події. v1: `classes` + `schedule{клас: [пн..пт]}`; v2: `classes: [{name, days, lessons{1..7}}]`. */
fun normLessons(src: JsonObject, errors: MutableList<String>): List<ScheduleGroup> {
    val out = mutableListOf<ScheduleGroup>()
    val seen = HashSet<String>()
    fun add(raw: String, days: Set<Int>?, lessons: Map<Int, List<String>>) {
        val c = clean(raw, 12)
        if (c.isEmpty()) { errors += tr("Є група без назви."); return }
        if (!seen.add(classKey(c))) { errors += tr("«%1» записано двічі.", c); return }
        if (out.size >= 60) return
        out += ScheduleGroup(c, days, lessons.filterValues { it.isNotEmpty() })
    }
    val classes = src["classes"]
    val v2 = classes is JsonArray && classes.any { it is JsonObject }
    if (v2) {
        for (e in classes.arr()) {
            val o = e.obj() ?: continue
            val les = o["lessons"].obj()
            val map = (1..7).associateWith { d -> dayLessons(les?.get(d.toString())) }
            add(o["name"].str() ?: "", normDays(o["days"]), map)
        }
    } else {
        val sch = src["schedule"].obj() ?: JsonObject(emptyMap())
        val names = if (classes is JsonArray) classes.map { it.str() ?: "" } else sch.keys.toList()
        for (raw in names) {
            val week = (sch[raw] ?: sch[clean(raw, 12)]).arr()
            add(raw, null, (1..5).associateWith { d -> dayLessons(week.getOrNull(d - 1)) })
        }
    }
    return out
}

private fun clsList(v: JsonElement?): List<String> = v.arr().map { clean(it, 12) }.filter { it.isNotEmpty() }

fun normMeals(list: JsonElement?, errors: MutableList<String>): List<Meal> {
    val meals = list.arr().mapNotNull { m ->
        val o = m.obj() ?: return@mapNotNull null
        Meal(clean(o["who"], 40), normTime(o["time"]), clsList(o["cls"]))
    }.filter { it.who.isNotEmpty() || it.time.isNotEmpty() }
    for (m in meals) {
        if (m.who.isEmpty()) errors += tr("Харчування о %1: напишіть, для кого.", m.time)
        else if (m.time.isEmpty()) errors += tr("Харчування «%1»: вкажіть час.", m.who)
    }
    return meals.filter { it.who.isNotEmpty() && it.time.isNotEmpty() }
}

fun normEvacuation(list: JsonElement?): List<EvacFloor> = list.arr().mapNotNull { f ->
    val o = f.obj() ?: return@mapNotNull null
    val rows = o["rows"].arr().mapNotNull { r ->
        val ro = r.obj() ?: return@mapNotNull null
        EvacRow(clean(ro["who"], 40), clean(ro["route"], 80), clsList(ro["cls"]))
    }.filter { it.who.isNotEmpty() || it.route.isNotEmpty() }
    if (rows.isEmpty()) null else EvacFloor(clean(o["floor"], 40), rows)
}

fun normDuty(list: JsonElement?): List<DutyDay> = list.arr().mapNotNull { r ->
    val o = r.obj() ?: return@mapNotNull null
    val day = o["day"].num()?.toInt() ?: return@mapNotNull null
    if (day !in 1..7) return@mapNotNull null
    val items = o["items"].arr().mapNotNull { x ->
        val xo = x.obj() ?: return@mapNotNull null
        DutyItem(clean(xo["cls"], 12), clean(xo["where"], 60))
    }.filter { it.cls.isNotEmpty() }
    if (items.isEmpty()) null else DutyDay(day, items)
}.sortedBy { it.day }

fun parseCrop(v: JsonElement?): Crop {
    val o = v.obj() ?: return Crop()
    val cx = o["cx"].num()
    val cy = o["cy"].num()
    val zoom = o["zoom"].num()
    return if (cx != null && cy != null && zoom != null) Crop(cx, cy, zoom.coerceIn(1.0, 4.0)) else Crop()
}

/** Оформлення, яким поділилися: лише відомі поля в межах. */
fun normLook(v: JsonElement?): Look? {
    val src = v.obj() ?: return null
    fun int(e: JsonElement?, min: Int, max: Int): Int? = e.num()?.let { Math.round(it).toInt().coerceIn(min, max) }
    val theme = src["theme"].str()?.takeIf { it in setOf("system", "light", "dark", "amoled") }
    val accent = src["accent"].str()?.lowercase()?.takeIf { HEX.matches(it) }
    val colors = src["colors"].obj()?.let { c ->
        listOf("light", "dark").mapNotNull { mode ->
            val m = c[mode].obj() ?: return@mapNotNull null
            val one = COLOR_KEYS.mapNotNull { k -> m[k].str()?.lowercase()?.takeIf { HEX.matches(it) }?.let { k to it } }.toMap()
            if (one.isEmpty()) null else mode to one
        }.toMap().ifEmpty { null }
    }
    val wp = src["wp"].obj()?.let { w ->
        WpLook(int(w["dim"], 0, 90), int(w["clear"], 0, 100), int(w["blur"], 0, 100)).takeIf { it != WpLook() }
    }
    val widget = src["widget"].obj()?.let { w ->
        WidgetStyle(
            theme = w["theme"].str()?.takeIf { it in setOf("system", "light", "dark") },
            bg = w["bg"].str()?.takeIf { it in setOf("none", "color", "photo") },
            color = w["color"].str()?.lowercase()?.takeIf { HEX.matches(it) },
            clear = int(w["clear"], 0, 100), blur = int(w["blur"], 0, 100), dim = int(w["dim"], 0, 90),
            radius = int(w["radius"], 0, 100), scale = int(w["scale"], 70, 130),
        ).takeIf { it != WidgetStyle() }
    }
    val look = Look(theme, accent, colors, int(src["radius"], 0, 100), wp, widget)
    return look.takeIf { it != Look() }
}

/** Те, чим поділилися (будь-яка версія): частини є, якщо є їхні поля. */
fun readShared(src: JsonElement?): Shared {
    val o = src.obj() ?: return Shared("", 0, "", 0, errors = listOf(tr("Це не розклад.")))
    val errors = mutableListOf<String>()
    val warnings = mutableListOf<String>()
    val id = o["id"].str()?.takeIf { ID.matches(it) } ?: newId()
    val rev = o["rev"].num()?.toInt()?.takeIf { it > 0 } ?: 0
    val ver = o["v"].num()?.toInt() ?: 1
    val has = { k: String -> o.containsKey(k) }

    val bells = if (has("bells") || has("bellsByDay") || has("days")) {
        val main = normBells(o["bells"], errors)
        val byDay = o["bellsByDay"].obj()?.entries?.mapNotNull { (k, v) ->
            val d = k.toIntOrNull()?.takeIf { it in 1..7 } ?: return@mapNotNull null
            val b = normBells(v, errors, DAY_NAMES[d] + ", ")
            if (b.isEmpty()) null else d to b
        }?.toMap() ?: emptyMap()
        BellsPart(normDays(o["days"]) ?: WEEKDAYS, main, byDay)
    } else null
    val calendar = if (has("terms") || has("holidays")) normCalendar(o, errors) else null
    val lessons = if (has("classes") || has("schedule")) normLessons(o, errors) else null
    // як у v9: перевіряється початок (тип і base64), розмір обмежено
    val wallpaper = o["wallpaper"].str()?.takeIf { it.length < MAX_PHOTO && PHOTO.matches(it.take(64)) }
        ?.let { Wallpaper(it, parseCrop(o["wpCrop"])) }

    val s = Shared(
        id = id, rev = rev, title = clean(o["title"], 60), version = ver,
        bells = bells, calendar = calendar, lessons = lessons,
        meals = if (has("meals")) normMeals(o["meals"], errors) else null,
        evacuation = if (has("evacuation")) normEvacuation(o["evacuation"]) else null,
        duty = if (has("duty")) normDuty(o["duty"]) else null,
        labels = o["labels"].obj()?.let { normLabels(it) },
        tables = if (has("tables")) normTables(o["tables"]) else null,
        look = if (has("look")) normLook(o["look"]) else null,
        wallpaper = wallpaper,
        errors = errors, warnings = warnings,
    )
    if (s.lessons != null && s.bells != null) lessonOverflow(s.lessons, s.bells, warnings)
    return s
}

fun readShared(text: String): Shared = try {
    readShared(json.parseToJsonElement(text))
} catch (e: Exception) {
    Shared("", 0, "", 0, errors = listOf(tr("Це не розклад.")))
}

/** Події, яких не видно: їх більше, ніж часу у той день. */
fun lessonOverflow(classes: List<ScheduleGroup>, b: BellsPart, warnings: MutableList<String>) {
    for (c in classes) {
        val days = (1..7).filter { d -> (c.lessons[d]?.size ?: 0) > (b.byDay[d] ?: b.bells).size }
        if (days.isNotEmpty()) {
            warnings += tr("%1: подій більше, ніж рядків часу, — зайві не показуватимуться (", c.name) +
                days.joinToString(", ") { DAY_LOW[it] } + tr("). Додайте час у «Змінити».")
        }
    }
}

/** Свої назви: кожна — короткий рядок; порожня — як за замовчуванням. */
fun normLabels(o: JsonObject): Labels {
    val d = Labels.NEUTRAL
    fun f(k: String, def: String) = clean(o[k], 24).ifEmpty { def }
    return Labels(f("slot", d.slot), f("group", d.group), f("times", d.times), f("slots", d.slots), f("now", d.now), f("groups", d.groups), f("gap", d.gap))
}

/** Свої таблиці: до 30 таблиць, 12 стовпців, 200 рядків; кожна клітинка — короткий текст. */
fun normTables(list: JsonElement?): List<CustomTable> = list.arr().take(30).mapNotNull { e ->
    val o = e.obj() ?: return@mapNotNull null
    val cols = o["columns"].arr().take(12).map { clean(it, 40) }
    fun rows(v: JsonElement?) = v.arr().take(200).map { r -> r.arr().take(12).map { clean(it, 120) } }
    val byDay = o["byDay"].obj()?.entries?.mapNotNull { (k, v) ->
        val d = k.toIntOrNull()?.takeIf { it in 1..7 } ?: return@mapNotNull null
        d to rows(v)
    }?.toMap() ?: emptyMap()
    CustomTable(
        id = o["id"].str()?.takeIf { ID.matches(it) } ?: newId(),
        title = clean(o["title"], 40), columns = cols, rows = rows(o["rows"]), byDay = byDay,
    )
}

/** Повний розклад телефону з того, чим поділилися. Потрібне хоч щось: час, події або своя таблиця. */
fun toSchedule(s: Shared, author: Author? = null): Pair<Schedule?, List<String>> {
    val errors = s.errors.toMutableList()
    val b = s.bells ?: BellsPart(WEEKDAYS, emptyList(), emptyMap())
    val empty = b.bells.isEmpty() && b.byDay.isEmpty() && s.tables.isNullOrEmpty() &&
        s.meals.isNullOrEmpty() && s.evacuation.isNullOrEmpty() && s.duty.isNullOrEmpty() && s.calendar == null
    if (empty) errors += tr("Розклад порожній: додайте час або свою таблицю.")
    if (errors.isNotEmpty()) return null to errors
    val cal = s.calendar ?: CalendarPart("", emptyList(), emptyList())
    return Schedule(
        id = s.id, rev = s.rev, title = s.title, year = cal.year,
        labels = s.labels, tables = s.tables ?: emptyList(),
        days = b.days, bells = b.bells, bellsByDay = b.byDay,
        classes = s.lessons ?: emptyList(), terms = cal.terms, holidays = cal.holidays,
        meals = s.meals ?: emptyList(), evacuation = s.evacuation ?: emptyList(), duty = s.duty ?: emptyList(),
        author = author,
    ) to emptyList()
}

@Suppress("unused")
private fun JsonElement?.bool(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
