package rozklad.app.o.share

import rozklad.app.o.core.tr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import rozklad.app.o.core.Author
import rozklad.app.o.core.Bell
import rozklad.app.o.core.Codes
import rozklad.app.o.core.Look
import rozklad.app.o.core.Part
import rozklad.app.o.core.Schedule
import rozklad.app.o.core.Shared
import rozklad.app.o.core.Sign
import rozklad.app.o.core.Wallpaper
import rozklad.app.o.core.Crop
import rozklad.app.o.core.WEEKDAYS
import rozklad.app.o.core.buildShare
import rozklad.app.o.core.readShared
import rozklad.app.o.data.AppSettings
import rozklad.app.o.data.AuthorKey
import rozklad.app.o.data.ThemeMode
import rozklad.app.o.data.Accent
import rozklad.app.o.data.Store
import rozklad.app.o.data.appJson
import rozklad.app.o.data.b64
import rozklad.app.o.data.unb64
import java.io.ByteArrayOutputStream
import java.io.File

/** Хто автор того, що прийшло, і чи можна йому вірити. */
enum class Trust {
    /** Підпис справжній, цей розклад з таким id ще не приходив — автора закріплено. */
    NEW_AUTHOR,
    /** Підпис справжній, і це той самий автор, що й раніше. */
    SAME_AUTHOR,
    /** Підпис справжній, але раніше цей розклад надсилав ІНШИЙ автор — можлива підробка. */
    OTHER_AUTHOR,
    /** Підпис є, але не сходиться: розклад змінили після підпису. */
    BROKEN,
    /** Без підпису (старий застосунок або старий файл). */
    UNSIGNED,
}

class Incoming(
    val shared: Shared,
    val trust: Trust,
    val authorKey: ByteArray?,
    val authorName: String,
) {
    val fingerprint: String? get() = authorKey?.let { Sign.fingerprint(it) }
}

object Exchange {
    /** Звичайний час на випадок, коли прийшли події без часу (як заготовка v9). */
    val TEMPLATE_BELLS = listOf(
        Bell("08:30", "09:15"), Bell("09:20", "10:05"), Bell("10:20", "11:05"), Bell("11:20", "12:05"),
        Bell("12:20", "13:05"), Bell("13:15", "14:00"), Bell("14:05", "14:50"),
    )

    private const val MAX_FILE = 24 * 1024 * 1024

    // ---------------- отримати ----------------

    /** Код (текст, вставлений чи з QR). Помилка — IllegalArgumentException зі зрозумілим текстом. */
    fun fromCode(text: String, settings: AppSettings): Incoming {
        val d = Codes.decode(text)
        val shared = readShared(d.json)
        val name = runCatching { appJson.parseToJsonElement(d.json).let { (it as JsonObject)["author"]?.jsonPrimitive?.contentOrNull } }
            .getOrNull().orEmpty()
        val trust = when {
            !d.signed -> Trust.UNSIGNED
            !d.verified -> Trust.BROKEN
            else -> pinTrust(settings, shared.id, d.authorKey!!)
        }
        return checked(Incoming(shared, trust, d.authorKey, name))
    }

    /**
     * Порожні частини (час без жодного рядка, календар без періодів, порожній список груп) не
     * приймаються: інакше «Прийняти» стерло б свої. Якщо не лишилося нічого — це не розклад.
     */
    private fun checked(inc: Incoming): Incoming {
        var s = inc.shared
        s.bells?.let { b -> if (b.bells.isEmpty() && b.byDay.values.all { it.isEmpty() }) s = s.copy(bells = null) }
        s.calendar?.let { c -> if (c.terms.isEmpty() && c.holidays.isEmpty() && c.year.isBlank()) s = s.copy(calendar = null) }
        if (s.lessons?.isEmpty() == true) s = s.copy(lessons = null)
        if (s.parts.isEmpty()) throw IllegalArgumentException(tr("Це не розклад."))
        return if (s === inc.shared) inc else Incoming(s, inc.trust, inc.authorKey, inc.authorName)
    }

    /** Файл: підписаний (Розклад 2) або звичайний JSON (старий застосунок). */
    fun fromFile(context: Context, uri: Uri, settings: AppSettings): Incoming {
        val bytes = context.contentResolver.openInputStream(uri)?.use { s ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > MAX_FILE) throw IllegalArgumentException(tr("Файл завеликий для розкладу."))
            }
            out.toByteArray()
        } ?: throw IllegalArgumentException(tr("Не вдалося відкрити файл."))
        // a picture (a screenshot or a photo of the QR code, a QR sent in a messenger): the code is
        // read from it at full size, which works even for the densest codes
        if (isImage(bytes)) {
            val code = qrFromImage(bytes) ?: throw IllegalArgumentException(tr("На зображенні не знайдено QR-коду розкладу."))
            return fromText(code, settings)
        }
        return fromText(String(bytes, Charsets.UTF_8), settings)
    }

    private fun isImage(bytes: ByteArray): Boolean {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        return o.outWidth > 0 && o.outHeight > 0
    }

    /** The text of a QR code in a picture, or null. */
    fun qrFromImage(bytes: ByteArray): String? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var sample = 1
        while (o.outWidth / sample > 3000 || o.outHeight / sample > 3000) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
        val src = com.google.zxing.RGBLuminanceSource(w, h, px)
        val hints = mapOf(
            com.google.zxing.DecodeHintType.TRY_HARDER to true,
            com.google.zxing.DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        )
        val tries = listOf(
            { com.google.zxing.common.HybridBinarizer(src) },
            { com.google.zxing.common.GlobalHistogramBinarizer(src) },
            { com.google.zxing.common.HybridBinarizer(src.invert()) },   // a light code on a dark background
        )
        for (t in tries) {
            runCatching { return com.google.zxing.qrcode.QRCodeReader().decode(com.google.zxing.BinaryBitmap(t()), hints).text }
        }
        return null
    }

    fun fromText(text: String, settings: AppSettings): Incoming {
        val t = text.trim()
        if (!t.startsWith("{")) return fromCode(t, settings)
        val o = runCatching { appJson.parseToJsonElement(t) as JsonObject }.getOrNull()
            ?: throw IllegalArgumentException(tr("Це не розклад."))
        val data = (o["data"] as? JsonPrimitive)?.contentOrNull
        val sig = (o["sig"] as? JsonPrimitive)?.contentOrNull?.let { unb64(it) }
        val key = (o["key"] as? JsonPrimitive)?.contentOrNull?.let { unb64(it) }
        if (o["rozklad"] != null && data != null) {
            val shared = readShared(data)
            val name = runCatching { (appJson.parseToJsonElement(data) as JsonObject)["author"]?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()
            val trust = when {
                sig == null || key == null || sig.size != 64 || key.size != 65 -> Trust.UNSIGNED
                !Sign.verify(data.toByteArray(Charsets.UTF_8), sig, key) -> Trust.BROKEN
                else -> pinTrust(settings, shared.id, key)
            }
            return checked(Incoming(shared, trust, key, name))
        }
        return checked(Incoming(readShared(o), Trust.UNSIGNED, null, ""))
    }

    private fun pinTrust(settings: AppSettings, id: String, key: ByteArray): Trust {
        val pinned = settings.pins[id] ?: return Trust.NEW_AUTHOR
        return if (pinned == b64(key)) Trust.SAME_AUTHOR else Trust.OTHER_AUTHOR
    }

    /**
     * Прийняти вибрані частини. Замінюється лише відмічене, решта лишається своєю. [asNew] — прийняти
     * розклад іншого автора окремо (з новим id), не як оновлення закріпленого.
     */
    fun apply(store: Store, inc: Incoming, parts: Set<Part>, asNew: Boolean = false): List<String> {
        val notes = mutableListOf<String>()
        val s = inc.shared
        val cur = store.schedule.value
        val settings = store.settings.value
        val trusted = inc.trust == Trust.NEW_AUTHOR || inc.trust == Trust.SAME_AUTHOR
        val takesLessons = Part.LESSONS in parts && s.lessons != null
        val adopt = cur == null || takesLessons || cur.id == s.id
        var id = if (adopt) s.id else cur!!.id
        if (asNew) id = rozklad.app.o.core.newId()

        var bells = cur?.bells ?: emptyList()
        var byDay = cur?.bellsByDay ?: emptyMap()
        var days = cur?.days ?: WEEKDAYS
        if (Part.BELLS in parts && s.bells != null) {
            bells = s.bells!!.bells; byDay = s.bells!!.byDay; days = s.bells!!.days
        } else if (bells.isEmpty() && byDay.isEmpty() && s.labels == null && cur?.labels == null && takesLessons) {
            // старий розклад без часу: підставити звичайні
            bells = TEMPLATE_BELLS
            notes += tr("Часу не прийшло — підставлено звичайний. Перевірте його в «Змінити».")
        }
        val next = Schedule(
            id = id,
            rev = if (adopt) maxOf(s.rev, if (cur?.id == s.id) cur.rev else 0) else cur!!.rev,
            title = if (adopt && s.title.isNotEmpty()) s.title else cur?.title ?: s.title,
            year = if (Part.CALENDAR in parts && s.calendar != null) s.calendar!!.year else cur?.year ?: "",
            days = days, bells = bells, bellsByDay = byDay,
            classes = if (takesLessons) s.lessons!! else cur?.classes ?: emptyList(),
            terms = if (Part.CALENDAR in parts && s.calendar != null) s.calendar!!.terms else cur?.terms ?: emptyList(),
            holidays = if (Part.CALENDAR in parts && s.calendar != null) s.calendar!!.holidays else cur?.holidays ?: emptyList(),
            meals = if (Part.MEALS in parts && s.meals != null) s.meals!! else cur?.meals ?: emptyList(),
            evacuation = if (Part.EVACUATION in parts && s.evacuation != null) s.evacuation!! else cur?.evacuation ?: emptyList(),
            duty = if (Part.DUTY in parts && s.duty != null) s.duty!! else cur?.duty ?: emptyList(),
            tables = if (Part.TABLES in parts && s.tables != null) s.tables!! else cur?.tables ?: emptyList(),
            labels = if (adopt) s.labels ?: cur?.labels?.takeIf { cur.id == s.id } else cur?.labels,
            author = if (adopt && trusted && inc.authorKey != null) Author(b64(inc.authorKey), inc.authorName)
            else if (adopt) null else cur?.author,
        )
        store.saveSchedule(next)

        store.updateSettings { st ->
            var n = st
            if (trusted && inc.authorKey != null && adopt) n = n.copy(pins = n.pins + (next.id to b64(inc.authorKey)))
            if (n.cls != null && next.classes.none { it.name == n.cls }) n = n.copy(cls = null)
            if (n.cls == null && next.classes.size == 1) n = n.copy(cls = next.classes[0].name)
            if (Part.LOOK in parts) s.look?.let { n = applyLook(n, it) }
            n
        }
        if (Part.WALLPAPER in parts) s.wallpaper?.let { saveWallpaper(store, it) }
        return notes
    }

    private fun applyLook(st: AppSettings, l: Look): AppSettings {
        var n = st
        when (l.theme) {
            "light" -> n = n.copy(themeMode = ThemeMode.LIGHT)
            "dark" -> n = n.copy(themeMode = ThemeMode.DARK)
            "amoled" -> n = n.copy(themeMode = ThemeMode.AMOLED)
            "system" -> n = n.copy(themeMode = ThemeMode.SYSTEM)
        }
        l.accent?.let { a ->
            val argb = 0xFF000000 or a.removePrefix("#").toLong(16)
            n = n.copy(accent = Accent.entries.firstOrNull { it.argb == argb && it != Accent.CUSTOM } ?: Accent.CUSTOM, customAccent = argb)
        }
        val mode = if (n.themeMode == ThemeMode.LIGHT) "light" else "dark"
        l.colors?.get(mode)?.let { c ->
            fun col(k: String) = c[k]?.let { 0xFF000000 or it.removePrefix("#").toLong(16) }
            n = n.copy(customBackground = col("bg") ?: n.customBackground, nowColor = col("now") ?: n.nowColor, nextColor = col("next") ?: n.nextColor)
        }
        l.radius?.let { n = n.copy(radius = (it * 40 / 100)) }
        l.wp?.let { w -> n = n.copy(wallpaper = n.wallpaper.copy(dim = w.dim ?: n.wallpaper.dim, clear = w.clear ?: n.wallpaper.clear, blur = w.blur ?: n.wallpaper.blur)) }
        return n
    }

    private fun saveWallpaper(store: Store, w: Wallpaper) {
        val data = w.dataUrl.substringAfter("base64,", "")
        val bytes = unb64(data) ?: return
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return   // не фото — не зберігаємо
        val f = store.newPhotoFile("wallpaper")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        store.updateSettings { it.copy(wallpaper = it.wallpaper.copy(file = f.absolutePath, cx = w.crop.cx, cy = w.crop.cy, zoom = w.crop.zoom)) }
        store.cleanupPhotos()
    }

    // ---------------- поділитися ----------------

    fun currentLook(st: AppSettings): Look = Look(
        theme = when (st.themeMode) { ThemeMode.LIGHT -> "light"; ThemeMode.AMOLED -> "amoled"; ThemeMode.SYSTEM -> "system"; else -> "dark" },
        accent = "#%06x".format((if (st.accent == Accent.CUSTOM) st.customAccent else st.accent.argb) and 0xFFFFFF),
        radius = st.radius * 100 / 40,
    )

    fun wallpaperOf(st: AppSettings): Wallpaper? {
        val f = st.wallpaper.file?.let { File(it) }?.takeIf { it.isFile } ?: return null
        return Wallpaper("data:image/jpeg;base64," + b64(f.readBytes()), Crop(st.wallpaper.cx, st.wallpaper.cy, st.wallpaper.zoom))
    }

    /** Підписаний код RZ2 (для QR і тексту). Шпалери в код не входять — лише файлом. */
    fun code(s: Schedule, parts: Set<Part>, onlyClass: String?, st: AppSettings): String {
        val json = buildShare(s, parts - Part.WALLPAPER, onlyClass, if (Part.LOOK in parts) currentLook(st) else null, null, st.authorName).toString()
        return Codes.encodeSigned(json, AuthorKey.sign(json), AuthorKey.publicKey())
    }

    /** Підписаний файл (може містити й шпалери). */
    fun file(context: Context, s: Schedule, parts: Set<Part>, onlyClass: String?, st: AppSettings): Uri {
        val json = buildShare(s, parts, onlyClass, if (Part.LOOK in parts) currentLook(st) else null,
            if (Part.WALLPAPER in parts) wallpaperOf(st) else null, st.authorName).toString()
        val wrapper = buildJsonObject {
            put("rozklad", 2)
            put("data", json)
            put("sig", b64(AuthorKey.sign(json)))
            put("key", AuthorKey.publicKeyB64())
        }
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val name = "Rozklad-" + (s.title.ifEmpty { "розклад" }).replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").take(30) + ".json"
        val f = File(dir, name)
        f.writeText(wrapper.toString())
        return FileProvider.getUriForFile(context, context.packageName + ".files", f)
    }

    /** QR-коди коду: один, або кілька частин для довгого коду (показуються по черзі). */
    fun qrs(code: String): List<Bitmap> = rozklad.app.o.core.Codes.split(code).mapNotNull { qr(it) }

    /** QR-код (null — не вміщується: тоді лише файлом або по одній групі). */
    fun qr(code: String, size: Int = 900): Bitmap? = runCatching {
        val hints = mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 2)
        val m = QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, size, size, hints)
        val px = IntArray(m.width * m.height)
        for (y in 0 until m.height) for (x in 0 until m.width) px[y * m.width + x] = if (m[x, y]) 0xFF000000.toInt() else -1
        Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888)
    }.getOrNull()
}
