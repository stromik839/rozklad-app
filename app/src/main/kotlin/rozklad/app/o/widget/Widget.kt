package rozklad.app.o.widget

import rozklad.app.o.core.tr

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import rozklad.app.o.MainActivity
import rozklad.app.o.R
import rozklad.app.o.RozkladApp
import rozklad.app.o.core.Now
import rozklad.app.o.core.Schedule
import rozklad.app.o.core.autoDay
import rozklad.app.o.core.dayInfo
import rozklad.app.o.core.lessonsOf
import rozklad.app.o.core.nextActiveDay
import rozklad.app.o.core.stateAt
import rozklad.app.o.core.DAY_WHEN
import rozklad.app.o.core.ddmm
import rozklad.app.o.data.AppSettings
import rozklad.app.o.ui.theme.scheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ScheduleWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) = WidgetUpdater.update(context)
    override fun onAppWidgetOptionsChanged(context: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) = WidgetUpdater.update(context)
    override fun onEnabled(context: Context) = WidgetUpdater.update(context)
}

/** Будильник у момент зміни (початок чи кінець події): перемалювати віджет. */
class WidgetTick : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = WidgetUpdater.update(context)
}

/** Змінили час, дату, перезавантажили телефон чи оновили застосунок. */
class TimeChanged : BroadcastReceiver() {
    // лише справжні системні події (чужий застосунок не може змушувати віджет перемальовуватись без кінця)
    private val known = setOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED,
        Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)
    override fun onReceive(context: Context, intent: Intent) { if (intent.action in known) WidgetUpdater.update(context) }
}

object WidgetUpdater {
    fun update(context: Context) {
        val app = context.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        val ids = mgr.getAppWidgetIds(ComponentName(app, ScheduleWidget::class.java))
        if (ids.isEmpty()) return
        val store = RozkladApp.store
        val s = store.schedule.value
        val st = store.settings.value
        // «уявний час» з перевірки діє і на віджет (поки застосунок не перезапущено)
        val now = rozklad.app.o.data.TestClock.now()
        for (id in ids) {
            val o = mgr.getAppWidgetOptions(id)
            val portrait = app.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
            val wDp = (if (portrait) o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) else o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)).takeIf { it > 0 } ?: 250
            val hDp = (if (portrait) o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) else o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)).takeIf { it > 0 } ?: 110
            // Android 12+: картинка на кожен розмір, який може показати робочий стіл (екран стоячи й лежачи);
            // система сама бере потрібну. Малюючи лише «під поточну орієнтацію», віджет розтягувався, якщо
            // оновився, поки гра тримала екран лежачи (високі вузькі літери, підпис налазив на відлік).
            val sizes = if (Build.VERSION.SDK_INT >= 31) o.getParcelableArrayList<android.util.SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES) else null
            if (Build.VERSION.SDK_INT >= 31 && !sizes.isNullOrEmpty()) {
                val map = LinkedHashMap<android.util.SizeF, RemoteViews>()
                for (sz in sizes.distinct().take(4)) views(app, s, st, now, sz.width.toInt(), sz.height.toInt())?.let { map[sz] = it }
                if (map.isNotEmpty()) { mgr.updateAppWidget(id, RemoteViews(map)); continue }
            }
            val rv = views(app, s, st, now, wDp, hDp) ?: continue
            mgr.updateAppWidget(id, rv)
        }
        scheduleNext(app, s, st, now)
    }

    /** Віджет одного розміру: картинка і живий відлік поверх неї. */
    private fun views(app: Context, s: Schedule?, st: AppSettings, now: LocalDateTime, wDp: Int, hDp: Int): RemoteViews? {
        val bmp = runCatching { render(app, s, st, now, wDp, hDp) }.getOrNull() ?: return null
        val rv = RemoteViews(app.packageName, R.layout.widget)
        rv.setImageViewBitmap(R.id.widget_image, bmp)
        // живий відлік: Chronometer сам тікає щосекунди, картинку перемальовувати не треба
        val today = now.toLocalDate()
        val left = s?.let { sch ->
            val cls = st.cls?.takeIf { cc -> sch.classes.any { it.name == cc } }
            if (wDp < 200 || hDp < 140) null else nextBell(sch, cls, now)?.first
        }
        val place = if (left != null) lastTimerPlace else 0
        val dark = (app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val bg = st.widget.ownColor?.toInt() ?: st.scheme(dark).surfaceContainer.toArgb()
        val fgc = if (ColorUtils.calculateLuminance(ColorUtils.compositeColors(bg, if (dark) 0xFF000000.toInt() else -1)) > 0.5) 0xFF111111.toInt() else -1
        for ((vid, mine, size) in listOf(Triple(R.id.widget_timer, 1, 22f), Triple(R.id.widget_timer_bottom, 2, 30f), Triple(R.id.widget_timer_row, 3, 36f))) {
            if (place == mine && left != null) {
                rv.setViewVisibility(vid, android.view.View.VISIBLE)
                rv.setChronometer(vid, android.os.SystemClock.elapsedRealtime() + left, null, true)
                rv.setChronometerCountDown(vid, true)
                rv.setTextColor(vid, fgc)
                rv.setTextViewTextSize(vid, android.util.TypedValue.COMPLEX_UNIT_SP, size * st.widget.textScale)
                if (mine == 3 && android.os.Build.VERSION.SDK_INT >= 31) {
                    // блок «підпис + цифри» займає відведений прямокутник і центрується в ньому сам
                    val (bl, bt, br, bb) = timerBox
                    val k = wDp * app.resources.displayMetrics.density / timerBmpW   // картинка розтягується на весь віджет
                    val dm = android.util.TypedValue.COMPLEX_UNIT_PX
                    rv.setViewLayoutMargin(R.id.widget_timer_box, RemoteViews.MARGIN_START, bl * k, dm)
                    rv.setViewLayoutMargin(R.id.widget_timer_box, RemoteViews.MARGIN_END, (timerBmpW - br) * k, dm)
                    // висота — через нижній відступ (блок на всю висоту між відступами), бо пряма висота
                    // в деяких лаунчерах не застосовується і блок липне догори
                    val kv = hDp * app.resources.displayMetrics.density / timerBmpH
                    // По центру вільного місця — самі цифри (головне), підпис «До початку» стоїть над ними.
                    // Система центрує весь стовпчик за рядками шрифту, тож зсуваємо його так, щоб у центрі
                    // опинилась середина видимих цифр; підпис при цьому не має підійти до таблиці ближче 4dp.
                    val sd = app.resources.displayMetrics.scaledDensity
                    val dens = app.resources.displayMetrics.density
                    val dP = android.graphics.Paint().apply { textSize = size * st.widget.textScale * sd; typeface = android.graphics.Typeface.DEFAULT_BOLD }
                    val lP = android.graphics.Paint().apply { textSize = 12 * st.widget.textScale * dens }
                    val dB = android.graphics.Rect().also { dP.getTextBounds("0123456789:", 0, 11, it) }
                    val dm2 = dP.fontMetrics; val lm = lP.fontMetrics
                    val lh = lm.descent - lm.ascent
                    val gapL = 2 * dens
                    val blockH = lh + gapL + (dm2.descent - dm2.ascent)
                    val areaH = (bb - bt) * kv
                    val off = maxOf(-lh / 2f - gapL / 2f + (dm2.descent + dm2.ascent) / 2f - (dB.top + dB.bottom) / 2f,
                        4 * dens - (areaH - blockH) / 2f)
                    rv.setViewLayoutMargin(R.id.widget_timer_box, RemoteViews.MARGIN_TOP, (bt * kv + off).coerceAtLeast(0f), dm)
                    rv.setViewLayoutMargin(R.id.widget_timer_box, RemoteViews.MARGIN_BOTTOM, ((timerBmpH - bb) * kv - off).coerceAtLeast(0f), dm)
                    rv.setTextViewText(R.id.widget_timer_label, timerLabel(timerToEnd))
                    rv.setTextColor(R.id.widget_timer_label, ColorUtils.setAlphaComponent(fgc, 170))
                    rv.setTextViewTextSize(R.id.widget_timer_label, android.util.TypedValue.COMPLEX_UNIT_DIP, 12 * st.widget.textScale)
                    rv.setViewVisibility(R.id.widget_timer_box, android.view.View.VISIBLE)
                }
            } else {
                rv.setChronometer(vid, 0, null, false)
                rv.setViewVisibility(vid, android.view.View.GONE)
                if (mine == 3) rv.setViewVisibility(R.id.widget_timer_box, android.view.View.GONE)
            }
        }
        val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        rv.setOnClickPendingIntent(R.id.widget_root, open)
        return rv
    }

    /** Наступна зміна: початок чи кінець події сьогодні, інакше — північ. */
    private fun scheduleNext(context: Context, s: Schedule?, st: AppSettings, now: LocalDateTime) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val today = now.toLocalDate()
        val sec = now.toLocalTime().toSecondOfDay()
        var next: LocalDateTime = today.plusDays(1).atStartOfDay().plusSeconds(5)
        if (s != null && s.dayInfo(today, st.cls).active) {
            val day = today.dayOfWeek.value
            s.bellsFor(day).flatMap { listOf(it.startMin * 60, it.endMin * 60) }.firstOrNull { it > sec }?.let {
                next = today.atStartOfDay().plusSeconds(it.toLong() + 1)
            }
        }
        // next — в уявному часі; будильник ставиться на відповідну справжню мить
        val shiftMs = rozklad.app.o.data.TestClock.shift?.toMillis() ?: 0L
        val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() - shiftMs
        val pi = PendingIntent.getBroadcast(context, 1, Intent(context, WidgetTick::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC, at, pi)
        else am.setWindow(AlarmManager.RTC, at, 60_000L, pi)
    }

    /** Де намальовано місце для відліку в останній картинці: 0 — немає, 1 — вгорі праворуч, 2 — унизу, 3 — у рядку події праворуч. */
    private var lastTimerPlace = 0
    /** Для місця 3: верх рядка, його висота і правий відступ (у пікселях картинки) та ширина картинки. */
    /** Місце для великого відліку (left, top, right, bottom) у пікселях картинки. */
    private var timerBox = floatArrayOf(0f, 0f, 0f, 0f)
    private var timerBmpW = 1f
    private var timerBmpH = 1f
    private var timerToEnd = false


    private data class Line(val num: String, val time: String, val text: String, val now: Boolean, val next: Boolean)

    fun render(context: Context, s: Schedule?, st: AppSettings, now: LocalDateTime, wDp: Int, hDp: Int): Bitmap {
        lastTimerPlace = 0
        val dm = context.resources.displayMetrics
        val d = dm.density
        val w = (wDp * d).toInt().coerceIn(80, 1600)
        val h = (hDp * d).toInt().coerceIn(60, 1600)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val cs = st.scheme(dark)
        val ws = st.widget
        val bgColor = ws.ownColor?.toInt() ?: cs.surfaceContainer.toArgb()
        val r = ws.radius * d
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val wp = st.wallpaper.file?.takeIf { ws.photo }?.let { runCatching { BitmapFactory.decodeFile(it, BitmapFactory.Options().apply { inSampleSize = 2 }) }.getOrNull() }
        if (wp != null) {
            val m = Matrix()
            val scale = maxOf(w.toFloat() / wp.width, h.toFloat() / wp.height)
            m.setScale(scale, scale)
            m.postTranslate((w - wp.width * scale) / 2f, (h - wp.height * scale) / 2f)
            bgPaint.shader = BitmapShader(wp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }
            c.drawRoundRect(rect, r, r, bgPaint)
            bgPaint.shader = null
            bgPaint.color = ColorUtils.setAlphaComponent(bgColor, (ws.alpha * 160).toInt())
        } else {
            bgPaint.color = ColorUtils.setAlphaComponent(bgColor, (ws.alpha * 255).toInt())
        }
        c.drawRoundRect(rect, r, r, bgPaint)

        val lum = ColorUtils.calculateLuminance(ColorUtils.compositeColors(bgPaint.color, if (dark) 0xFF000000.toInt() else -1))
        val fg = if (lum > 0.5) 0xFF111111.toInt() else -1
        val dim = ColorUtils.setAlphaComponent(fg, 170)
        val accent = cs.primary.toArgb()
        val pad = 12 * d
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fg; textSize = 14 * d * ws.textScale }
        val bold = Paint(text).apply { typeface = Typeface.DEFAULT_BOLD }

        fun draw(t: String, x: Float, y: Float, p: Paint, maxW: Float) {
            val e = TextUtils.ellipsize(t, android.text.TextPaint(p), maxW, TextUtils.TruncateAt.END).toString()
            c.drawText(e, x, y, p)
        }

        if (s == null) {
            draw(tr("Розклад"), pad, pad + bold.textSize, bold, w - 2 * pad)
            draw(tr("Відкрийте застосунок і отримайте розклад"), pad, pad + bold.textSize * 2.3f, text.apply { color = dim }, w - 2 * pad)
            return bmp
        }
        val today = now.toLocalDate()
        val cls = st.cls?.takeIf { cc -> s.classes.any { it.name == cc } }
        val info = s.dayInfo(today, cls)
        val day = s.autoDay(today, cls)
        val bells = s.bellsFor(day)
        val lessons = s.lessonsOf(cls, day)
        val state: Now? = if (info.active) stateAt(now.toLocalTime().toSecondOfDay(), bells, lessons) else null
        fun name(i: Int) = lessons.getOrNull(i)?.takeIf { it.isNotEmpty() } ?: "${s.names.slot} ${i + 1}"

        // Заголовок як у картці «Зараз» у застосунку: дрібно кольором акценту, нижче — крупно головне
        val (label, big, sub) = when {
            !info.active -> Triple(tr("Сьогодні"), info.text, s.nextActiveDay(today, cls)?.let { tr("Далі ") + DAY_WHEN[it.dayOfWeek.value] + ", " + ddmm(it) } ?: "")
            state is Now.Lesson -> Triple("${s.names.now} · ${s.names.slot.lowercase()} ${state.cur + 1}", name(state.cur), tr("до ") + bells[state.cur].end + if (!state.last) tr(" · далі ") + name(state.next) else "")
            state is Now.Break -> Triple(s.names.now + " · " + s.names.gap.lowercase(), tr("До: %1 %2", s.names.slot.lowercase(), state.next + 1), tr("о %1 · ", bells[state.next].start) + name(state.next))
            state is Now.Before -> Triple(tr("Сьогодні"), tr("Далі: ") + name(state.next), tr("о %1 · ", bells[state.next].start).removeSuffix(" · "))
            state is Now.After -> Triple(tr("Сьогодні"), tr("На сьогодні все"), "")
            else -> Triple(tr("Сьогодні"), tr("Нічого немає"), "")
        }
        val small = Paint(bold).apply { textSize = 12.5f * d * ws.textScale; color = accent }
        val bigP = Paint(bold).apply { textSize = 18 * d * ws.textScale; color = fg }
        val showSub = sub.isNotEmpty() && h > 90 * d
        // де закінчиться заголовок
        val yHead = pad + small.textSize + bigP.textSize * 1.25f + (if (showSub) text.textSize * 1.35f else 0f) + text.textSize * 0.7f

        val showLessons = s.classes.isNotEmpty() && cls != null && ws.show != "bells"
        val showTimes = ws.show == "both" || ws.show == "bells" || (ws.show == "auto" && w > 220 * d)
        val lines = buildList {
            if (showLessons) {
                val last = lessons.indexOfLast { it.isNotEmpty() }
                for (i in 0..last) add(Line("${i + 1}", bells.getOrNull(i)?.let { "${it.start}–${it.end}" } ?: "", lessons[i].ifEmpty { "—" },
                    state?.isNow(i) == true, state?.isNext(i) == true))
            } else bells.forEachIndexed { i, b ->
                add(Line("${i + 1}", "${b.start}–${b.end}", bells.getOrNull(i + 1)?.let { s.names.gap.lowercase() + " " + tr("%1 хв", it.startMin - b.endMin) } ?: "",
                    state?.isNow(i) == true, state?.isNext(i) == true))
            }
        }
        // Рядки стискаються (до мінімуму), щоб уміщалися всі події; відлік — унизу, якщо там лишається місце, інакше вгорі
        val ideal = text.textSize * 1.75f
        val minRow = text.textSize * 1.3f
        val bottomTimerH = 64 * d * ws.textScale
        val avail = h - yHead - pad * 0.6f
        val bell = if (wDp < 200 || hDp < 140) null else nextBell(s, cls, now)
        val wantTimer = bell != null
        val toEnd = bell?.second == true
        val numW = text.measureText("10") + 14 * d
        val timeW = if (showTimes) text.measureText("00:00–00:00") + 16 * d else 0f
        // Великий відлік окремою колонкою праворуч від таблиці (на широкому віджеті); таблиця тоді вужча
        val colW = maxOf(118 * d, w * 0.36f)
        // великий віджет: таблиця на всю ширину, відлік по центру під нею, а нижче — дві однакові таблиці поруч
        val bigLayout = wantTimer && lines.isNotEmpty() && android.os.Build.VERSION.SDK_INT >= 31 && wDp >= 280 && hDp >= 360
        lastTimerPlace = when {
            !wantTimer -> 0
            bigLayout -> 3
            lines.isNotEmpty() && lines.size * ideal + bottomTimerH <= avail -> 2
            wDp >= 200 -> 1
            else -> 0
        }
        val rowH = if (lines.isEmpty()) ideal else when (lastTimerPlace) {
            2 -> ideal
            else -> (avail / lines.size).coerceIn(minRow, ideal)
        }
        val timerW = if (lastTimerPlace == 1) 96 * d * ws.textScale else 0f

        var y = pad + small.textSize
        draw(label, pad, y, small, w - 2 * pad - timerW)
        if (lastTimerPlace == 1) {
            val tl = Paint(text).apply { textSize = 11 * d * ws.textScale; color = dim; textAlign = Paint.Align.RIGHT }
            c.drawText(timerLabel(toEnd), w - pad, y, tl)
        }
        y += bigP.textSize * 1.25f
        draw(big, pad, y, bigP, w - 2 * pad - timerW)
        if (showSub) { y += text.textSize * 1.35f; draw(sub, pad, y, Paint(text).apply { color = dim }, w - 2 * pad) }
        y += text.textSize * 0.7f

        val room = ((h - y - pad * 0.6f - (if (lastTimerPlace == 2) bottomTimerH else 0f)) / rowH + 0.01f).toInt()
        if (room < 1 || lines.isEmpty()) return bmp
        // показуємо вікно навколо «зараз», якщо всі не вміщаються навіть стиснуті
        val focus = lines.indexOfFirst { it.now }.takeIf { it >= 0 } ?: lines.indexOfFirst { it.next }.coerceAtLeast(0)
        val start = (focus - 1).coerceIn(0, maxOf(0, lines.size - room))
        // «решітка» — колір тексту з прозорістю, як у застосунку (видно на будь-якому фоні)
        val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(fg, if (lum > 0.5) 40 else 56); strokeWidth = 1 * d }
        val shown = lines.drop(start).take(room)
        // з колонкою праворуч таблиця вужча
        val tableR = if (lastTimerPlace == 3) w - pad - colW else w - pad
        val hr = (r * 0.4f).coerceAtMost(rowH / 2)
        /** Таблиця в стилі застосунку: номер, час, текст; лінії між рядками й стовпцями; підсвітка «зараз»/«далі». */
        fun table(rows: List<Line>, top0: Float, left: Float, right: Float, times: Boolean, rh: Float, nums: Boolean = true): Float {
            var yy = top0
            val tw = if (times) text.measureText("00:00–00:00") + 16 * d else 0f
            val nw = if (nums) numW else 6 * d
            c.drawLine(left, yy, right, yy, grid)
            for ((k, ln) in rows.withIndex()) {
                val top = yy
                if (ln.now || ln.next) {
                    val box = RectF(left, top, right, top + rh)
                    c.drawRoundRect(box, hr, hr, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(accent, if (ln.now) 80 else 36) })
                    if (ln.now && ws.accentNow) {
                        val sw = 1.5f * d
                        c.drawRoundRect(RectF(box.left + sw / 2, box.top + sw / 2, box.right - sw / 2, box.bottom - sw / 2), hr, hr,
                            Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw; color = accent })
                    }
                }
                val base = top + rh / 2 + text.textSize * 0.36f
                val p = if (ln.now) bold else text
                // номер — посередині свого стовпця (однаковий відступ до краю й до лінії)
                if (nums) c.drawText(ln.num, (left + left + nw - 7 * d) / 2f, base, Paint(p).apply { color = accent; textAlign = Paint.Align.CENTER })
                if (times) c.drawText(ln.time, left + nw, base, Paint(text).apply { color = dim })
                if (ln.text.isNotEmpty()) draw(ln.text, left + nw + tw, base, Paint(p).apply { color = if (times) fg else dim }, right - (left + nw + tw) - 4 * d)
                yy += rh
                if (k < rows.lastIndex) c.drawLine(left, yy, right, yy, grid)
            }
            if (nums) c.drawLine(left + nw - 7 * d, top0, left + nw - 7 * d, yy, grid)
            if (times) c.drawLine(left + nw + tw - 8 * d, top0, left + nw + tw - 8 * d, yy, grid)
            return yy
        }
        if (lastTimerPlace == 3) {
            val tl = Paint(text).apply { textSize = 12 * d * ws.textScale; color = dim; textAlign = Paint.Align.CENTER }
            val digitsH = 36 * ws.textScale * context.resources.displayMetrics.scaledDensity
            val tGap = 14 * d   // цифри нижче підпису, не впритул
            val timerH = 8 * d + tl.textSize + tGap + digitsH + 10 * d
            val hp = Paint(bold).apply { textSize = 12.5f * d * ws.textScale; color = accent }
            val headH = hp.textSize * 1.9f
            // нижні таблиці: зліва — наступний день з подіями, справа — час (сьогоднішні, з підсвіткою)
            val nd = if (ws.extra == "next") s.nextActiveDay(today, cls) else null
            val leftRows = nd?.let { day ->
                val nl = s.lessonsOf(cls, day.dayOfWeek.value)
                if (s.classes.isNotEmpty() && cls != null) (0..nl.indexOfLast { it.isNotEmpty() }).map { i -> Line("${i + 1}", "", nl[i].ifEmpty { "—" }, false, false) }
                else s.bellsFor(day.dayOfWeek.value).mapIndexed { i, b -> Line("${i + 1}", "", "${b.start}–${b.end}", false, false) }
            } ?: emptyList()
            val bellDay = if (bells.isNotEmpty()) bells else nd?.let { s.bellsFor(it.dayOfWeek.value) } ?: emptyList()
            val rightRows = bellDay.mapIndexed { i, b ->
                val live = bells.isNotEmpty()
                Line("${i + 1}", "${b.start}–${b.end}", bellDay.getOrNull(i + 1)?.let { tr("%1 хв", it.startMin - b.endMin) } ?: "—",
                    live && state?.isNow(i) == true, live && state?.isNext(i) == true)
            }
            val rowsB = maxOf(leftRows.size, rightRows.size)
            val free = h - y - pad * 0.6f - timerH
            var rh = if (rowsB > 0) ((free - headH) / (lines.size + rowsB)).coerceAtMost(ideal) else 0f
            val withBottom = rowsB > 0 && rh >= minRow
            if (!withBottom) rh = (free / lines.size).coerceIn(minRow, ideal)
            val fitTop = (free / rh).toInt().coerceIn(1, lines.size)
            val topRows = if (withBottom) lines else lines.drop((focus - 1).coerceIn(0, maxOf(0, lines.size - fitTop))).take(fitTop)
            y = table(topRows, y, pad, w - pad, showTimes, rh)
            // Відлік — по центру ширини і рівно посередині між верхньою таблицею і нижніми: блок
            // «підпис + цифри» — живі тексти віджета в одному стовпчику, система центрує їх у цьому місці
            // за справжнім шрифтом, тож проміжки зверху й знизу однакові за будь-якого системного шрифту.
            val areaTop = y
            y = areaTop + timerH
            val hb = android.graphics.Rect().also { hp.getTextBounds("ДЧ", 0, 2, it) }
            // низ вільного місця — верх заголовків нижніх таблиць (або край, якщо їх немає)
            val areaBottom = if (withBottom) y + hp.textSize + hb.top else y - 4 * d
            timerBox = floatArrayOf(0f, areaTop, w.toFloat(), areaBottom); timerBmpW = w.toFloat(); timerBmpH = h.toFloat(); timerToEnd = toEnd
            if (withBottom) {
                val g = 12 * d
                val cw = (w - 2 * pad - g) / 2f
                val lx = pad; val rx = pad + cw + g
                if (nd != null) draw(tr("Далі ") + DAY_WHEN[nd.dayOfWeek.value] + ", " + ddmm(nd), lx, y + hp.textSize, hp, cw)
                draw(s.names.times, rx, y + hp.textSize, hp, cw)
                y += headH
                // однакова висота: коротша таблиця доповнюється порожніми рядками
                val blank = Line("", "", "", false, false)
                table(leftRows + List(rowsB - leftRows.size) { blank }, y, lx, lx + cw, false, rh)
                table(rightRows + List(rowsB - rightRows.size) { blank }, y, rx, rx + cw, true, rh, nums = false)
            }
            return bmp
        }
        val tableTop = y
        y = table(shown, y, pad, tableR, showTimes, rowH)
        val tableBottom = y
        // Вільне місце під таблицею (великий віджет): наступний день — така сама таблиця
        val bottomLimit = h - pad * 0.6f - (if (lastTimerPlace == 2) bottomTimerH else 0f)
        if (ws.extra == "next" && bottomLimit - y > rowH * 3f) {
            val nd = s.nextActiveDay(today, cls)
            if (nd != null) {
                val nday = nd.dayOfWeek.value
                val nLessons = s.lessonsOf(cls, nday)
                val nBells = s.bellsFor(nday)
                val nLines = if (s.classes.isNotEmpty() && cls != null)
                    (0..nLessons.indexOfLast { it.isNotEmpty() }).map { i -> Line("${i + 1}", nBells.getOrNull(i)?.let { "${it.start}–${it.end}" } ?: "", nLessons[i].ifEmpty { "—" }, false, false) }
                else nBells.mapIndexed { i, b -> Line("${i + 1}", "${b.start}–${b.end}", "", false, false) }
                if (nLines.isNotEmpty()) {
                    y += rowH * 0.55f
                    val hp = Paint(bold).apply { textSize = 12.5f * d * ws.textScale; color = accent }
                    c.drawText(tr("Далі ") + DAY_WHEN[nday] + ", " + ddmm(nd), pad, y + hp.textSize, hp)
                    y += hp.textSize * 1.7f
                    val fit = ((bottomLimit - y) / minRow).toInt()
                    if (fit >= 1) {
                        val rows = nLines.take(fit)
                        val rh = ((bottomLimit - y) / rows.size).coerceIn(minRow, rowH)
                        y = table(rows, y, pad, tableR, showTimes, rh)
                    }
                }
            }
        }
        // колонка праворуч: відлік, а під ним (якщо є місце) — розклад часу з перервами
        if (lastTimerPlace == 3) {
            val tl = Paint(text).apply { textSize = 12 * d * ws.textScale; color = dim; textAlign = Paint.Align.CENTER }
            val digitsH = 36 * ws.textScale * context.resources.displayMetrics.scaledDensity
            val gap = 6 * d
            val groupH = tl.textSize + gap + digitsH
            // час дня, що показаний у таблиці (або наступного дня з подіями)
            val colBells = if (bells.isNotEmpty()) bells else s.nextActiveDay(today, cls)?.let { s.bellsFor(it.dayOfWeek.value) } ?: emptyList()
            val bellRow = minRow
            val bellsH = if (colBells.isEmpty()) 0f else text.textSize * 1.8f + colBells.size * bellRow
            val withBells = colBells.isNotEmpty() && h - pad - (tableTop) >= groupH + 14 * d + bellsH
            // без часу — відлік по центру висоти віджета; з часом — по центру над ним
            val top = if (!withBells) h / 2f - groupH / 2f
                else maxOf(tableTop, ((h - pad * 0.6f - bellsH - 10 * d) + tableTop) / 2f - groupH / 2f)
            timerBox = floatArrayOf(tableR, top - 8 * d, w.toFloat(), top + groupH + 8 * d); timerBmpW = w.toFloat(); timerBmpH = h.toFloat(); timerToEnd = toEnd
            if (withBells) {
                val cl = tableR + 10 * d; val cr = w - pad
                var by = h - pad * 0.6f - bellsH
                val hp = Paint(bold).apply { textSize = 12.5f * d * ws.textScale; color = accent }
                c.drawText(s.names.times, cl, by + hp.textSize, hp)
                by += text.textSize * 1.8f
                c.drawLine(cl, by, cr, by, grid)
                val small = Paint(text).apply { textSize = 12.5f * d * ws.textScale }
                colBells.forEachIndexed { i, b ->
                    val base = by + bellRow / 2 + small.textSize * 0.36f
                    val nowRow = bells.isNotEmpty() && state?.isNow(i) == true
                    c.drawText("${b.start}–${b.end}", cl + 2 * d, base, Paint(small).apply { color = if (nowRow) accent else fg; if (nowRow) typeface = Typeface.DEFAULT_BOLD })
                    colBells.getOrNull(i + 1)?.let { nb ->
                        c.drawText(tr("%1 хв", nb.startMin - b.endMin), cr - 2 * d, base, Paint(small).apply { color = dim; textAlign = Paint.Align.RIGHT })
                    }
                    by += bellRow
                    if (i < colBells.lastIndex) c.drawLine(cl, by, cr, by, grid)
                }
            }
        }
        // відлік унизу: підпис і лінія над ним; самі цифри — Chronometer поверх картинки
        if (lastTimerPlace == 2) {
            val ly = h - pad * 0.6f - bottomTimerH
            c.drawLine(pad, ly + 6 * d, w - pad, ly + 6 * d, grid)
            val tl = Paint(text).apply { textSize = 11.5f * d * ws.textScale; color = dim; textAlign = Paint.Align.CENTER }
            c.drawText(timerLabel(toEnd), w / 2f, ly + 6 * d + tl.textSize * 1.6f, tl)
        }
        return bmp
    }
}

@Suppress("unused")
private val unusedDate: LocalDate? = null

/** Підпис під відліком. */
private fun timerLabel(toEnd: Boolean): String = if (toEnd) tr("До кінця") else tr("До початку")

/**
 * Відлік до найближчої зміни (мс) і чи це кінець події: на події — до кінця, на перерві — до початку наступного,
 * зранку — до першого, після подій і у вихідні — до першого рядка часу наступного дня з подіями.
 */
internal fun nextBell(s: Schedule, cls: String?, now: LocalDateTime): Pair<Long, Boolean>? {
    val today = now.toLocalDate()
    val sec = now.toLocalTime().toSecondOfDay()
    if (s.dayInfo(today, cls).active) {
        val day = today.dayOfWeek.value
        when (val st = stateAt(sec, s.bellsFor(day), s.lessonsOf(cls, day))) {
            is Now.Lesson -> return st.leftSec * 1000L to true
            is Now.Break -> return st.leftSec * 1000L to false
            is Now.Before -> return st.leftSec * 1000L to false
            else -> {}
        }
    }
    val nd = s.nextActiveDay(today, cls) ?: return null
    val first = s.bellsFor(nd.dayOfWeek.value).firstOrNull() ?: return null
    val at = nd.atStartOfDay().plusMinutes(first.startMin.toLong())
    return java.time.Duration.between(now, at).toMillis().takeIf { it > 0 }?.let { it to false }
}
