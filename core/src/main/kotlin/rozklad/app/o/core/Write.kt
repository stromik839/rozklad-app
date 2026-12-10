package rozklad.app.o.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Те, чим ділимося (JSON версії 2): лише вибрані частини, події — усіх груп або одного.
 * Те саме читає [readShared]. Порядок полів сталий: підпис робиться над цим текстом.
 */
fun shareJson(
    s: Schedule,
    parts: Set<Part>,
    onlyClass: String? = null,
    look: Look? = null,
    wallpaper: Wallpaper? = null,
    authorName: String = "",
): String = buildShare(s, parts, onlyClass, look, wallpaper, authorName).toString()

fun buildShare(
    s: Schedule,
    parts: Set<Part>,
    onlyClass: String? = null,
    look: Look? = null,
    wallpaper: Wallpaper? = null,
    authorName: String = "",
): JsonObject = buildJsonObject {
    put("v", 2)
    put("id", s.id)
    put("rev", s.rev)
    if (s.title.isNotEmpty()) put("title", s.title)
    if (authorName.isNotEmpty()) put("author", clean(authorName, 40))
    s.labels?.let { l ->
        putJsonObject("labels") { put("slot", l.slot); put("group", l.group); put("times", l.times); put("slots", l.slots); put("now", l.now); put("groups", l.groups); put("gap", l.gap) }
    }
    if (Part.BELLS in parts) {
        putJsonArray("days") { s.days.sorted().forEach { add(it) } }
        putBells("bells", s.bells)
        if (s.bellsByDay.isNotEmpty()) putJsonObject("bellsByDay") {
            s.bellsByDay.toSortedMap().forEach { (d, b) -> putBells(d.toString(), b) }
        }
    }
    if (Part.CALENDAR in parts) {
        if (s.year.isNotEmpty()) put("year", s.year)
        putPeriods("terms", s.terms)
        putPeriods("holidays", s.holidays)
    }
    if (Part.LESSONS in parts) {
        val list = if (onlyClass != null) s.classes.filter { it.name == onlyClass } else s.classes
        putJsonArray("classes") {
            list.forEach { c ->
                addJsonObject {
                    put("name", c.name)
                    c.days?.let { d -> putJsonArray("days") { d.sorted().forEach { add(it) } } }
                    putJsonObject("lessons") {
                        c.lessons.toSortedMap().forEach { (d, l) ->
                            if (l.isNotEmpty()) putJsonArray(d.toString()) { l.forEach { add(it) } }
                        }
                    }
                }
            }
        }
    }
    if (Part.MEALS in parts && s.meals.isNotEmpty()) putJsonArray("meals") {
        s.meals.forEach { m -> addJsonObject { put("who", m.who); put("time", m.time); putStrings("cls", m.cls) } }
    }
    if (Part.EVACUATION in parts && s.evacuation.isNotEmpty()) putJsonArray("evacuation") {
        s.evacuation.forEach { f ->
            addJsonObject {
                put("floor", f.floor)
                putJsonArray("rows") {
                    f.rows.forEach { r -> addJsonObject { put("who", r.who); put("route", r.route); putStrings("cls", r.cls) } }
                }
            }
        }
    }
    if (Part.DUTY in parts && s.duty.isNotEmpty()) putJsonArray("duty") {
        s.duty.forEach { d ->
            addJsonObject {
                put("day", d.day)
                putJsonArray("items") { d.items.forEach { i -> addJsonObject { put("cls", i.cls); put("where", i.where) } } }
            }
        }
    }
    if (Part.TABLES in parts && s.tables.isNotEmpty()) putJsonArray("tables") {
        s.tables.forEach { t ->
            addJsonObject {
                put("id", t.id)
                put("title", t.title)
                putStrings("columns", t.columns)
                putRows("rows", t.rows)
                if (t.byDay.isNotEmpty()) putJsonObject("byDay") { t.byDay.toSortedMap().forEach { (d, r) -> putRows(d.toString(), r) } }
            }
        }
    }
    if (Part.LOOK in parts && look != null) put("look", json.encodeToJsonElement(look))
    if (Part.WALLPAPER in parts && wallpaper != null) {
        put("wallpaper", wallpaper.dataUrl)
        putJsonObject("wpCrop") { put("cx", wallpaper.crop.cx); put("cy", wallpaper.crop.cy); put("zoom", wallpaper.crop.zoom) }
    }
}

private fun JsonObjectBuilder.putBells(key: String, b: List<Bell>) =
    putJsonArray(key) { b.forEach { addJsonArray { add(it.start); add(it.end) } } }

private fun JsonObjectBuilder.putPeriods(key: String, p: List<Period>) =
    putJsonArray(key) { p.forEach { addJsonArray { add(it.from); add(it.to); add(it.name) } } }

private fun JsonObjectBuilder.putRows(key: String, rows: List<List<String>>) =
    putJsonArray(key) { rows.forEach { r -> addJsonArray { r.forEach { add(it) } } } }

private fun JsonObjectBuilder.putStrings(key: String, l: List<String>) = putJsonArray(key) { l.forEach { add(it) } }
