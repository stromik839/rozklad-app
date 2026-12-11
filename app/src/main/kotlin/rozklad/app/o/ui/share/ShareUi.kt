package rozklad.app.o.ui.share

import rozklad.app.o.core.tr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import rozklad.app.o.Pending
import rozklad.app.o.RozkladApp
import rozklad.app.o.core.Part
import rozklad.app.o.core.SCHEDULE_PARTS
import rozklad.app.o.core.Shared
import rozklad.app.o.core.daysLabel
import rozklad.app.o.data.AuthorKey
import rozklad.app.o.share.Exchange
import rozklad.app.o.share.Incoming
import rozklad.app.o.share.Trust
import rozklad.app.o.ui.LocalNav
import rozklad.app.o.ui.components.Group
import rozklad.app.o.ui.components.Hint
import rozklad.app.o.ui.settings.Page
import rozklad.app.o.widget.WidgetUpdater

private fun partSummary(s: Shared, p: Part): String = when (p) {
    Part.LESSONS -> s.lessons!!.let { l -> if (l.isEmpty()) tr("без поділу") else l.joinToString(", ") { c -> c.name + (c.days?.let { " (" + daysLabel(it) + ")" } ?: "") } }
    Part.BELLS -> s.bells!!.let { b -> tr("дні %1, рядків часу: %2", daysLabel(b.days), b.bells.size) + if (b.byDay.isNotEmpty()) tr(", свої в: ") + b.byDay.keys.sorted().joinToString { rozklad.app.o.core.DAY_SHORT[it] } else "" }
    Part.CALENDAR -> s.calendar!!.let { tr("періодів %1, вихідних %2", it.terms.size, it.holidays.size) }
    Part.MEALS -> tr("%1 рядків", s.meals!!.size)
    Part.EVACUATION -> tr("%1 поверхів", s.evacuation!!.size)
    Part.DUTY -> tr("%1 днів", s.duty!!.size)
    Part.TABLES -> s.tables!!.joinToString(", ") { it.title.ifEmpty { tr("без назви") } }
    Part.LOOK -> tr("тема, акцент, кути — за замовчуванням не відмічено")
    Part.WALLPAPER -> tr("фото шпалер — за замовчуванням не відмічено")
}

@Composable
private fun TrustBanner(inc: Incoming) {
    val cs = MaterialTheme.colorScheme
    val (bg, text) = when (inc.trust) {
        Trust.NEW_AUTHOR -> cs.primaryContainer to tr("✓ Підписано автором %1 · %2. Оновлення цього розкладу прийматимуться лише з цим підписом.", inc.authorName.ifEmpty { tr("без імені") }, inc.fingerprint)
        Trust.SAME_AUTHOR -> cs.primaryContainer to tr("✓ Той самий автор, що й раніше: %1 · %2.", inc.authorName.ifEmpty { tr("без імені") }, inc.fingerprint)
        Trust.OTHER_AUTHOR -> cs.errorContainer to tr("⚠ Цей розклад раніше надсилав ІНШИЙ автор. Це може бути підробка. Прийміть лише як окремий розклад, якщо довіряєте відправнику.")
        Trust.BROKEN -> cs.errorContainer to tr("⛔ Підпис пошкоджено: розклад змінили після підпису. Попросіть автора надіслати його ще раз.")
        Trust.UNSIGNED -> cs.surfaceContainerHigh to tr("Без підпису (старий застосунок або старий файл). Перевірте вміст, перш ніж приймати.")
    }
    Surface(color = bg, shape = RoundedCornerShape(12.dp)) { Text(text, Modifier.padding(12.dp)) }
}

@Composable
fun ReceiveScreen(onScan: () -> Unit, onPaste: () -> Unit, onFile: () -> Unit) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val cur by RozkladApp.store.schedule.collectAsState()
    val inc = Pending.incoming.value
    Page(tr("Отримати розклад")) {
        if (inc == null) {
            Group(tr("Звідки")) {
                Button(onScan, Modifier.fillMaxWidth()) { Text(tr("Сканувати QR-код")) }
                OutlinedButton(onPaste, Modifier.fillMaxWidth()) { Text(tr("Вставити код з буфера обміну")) }
                OutlinedButton(onFile, Modifier.fillMaxWidth()) { Text(tr("Відкрити файл розкладу")) }
                Hint(tr("Підходять і коди та файли зі старої версії «Розкладу». Файл із Telegram можна просто відкрити — «Відкрити за допомогою» → Розклад."))
            }
            return@Page
        }
        val s = inc.shared
        TrustBanner(inc)
        if (s.errors.isNotEmpty()) {
            Group(tr("Що не так")) { s.errors.forEach { Text("• $it", color = MaterialTheme.colorScheme.error) } }
            OutlinedButton({ Pending.incoming.value = null }) { Text(tr("Скасувати")) }
            return@Page
        }
        Group(s.title.ifEmpty { tr("Розклад") }) {
            val c = cur
            if (c != null && c.id == s.id) Text(
                when {
                    s.rev > c.rev -> tr("Це новіша версія (%1) вашого розкладу.", s.rev)
                    s.rev < c.rev -> tr("Увага: це старіша версія (%1), ніж у вас (%2).", s.rev, c.rev)
                    else -> tr("Це та сама версія, що вже є.")
                }, fontWeight = FontWeight.SemiBold,
            )
            s.warnings.forEach { Text("• $it", color = MaterialTheme.colorScheme.tertiary) }
        }
        if (inc.trust == Trust.BROKEN) {
            OutlinedButton({ Pending.incoming.value = null; nav.back() }) { Text(tr("Закрити")) }
            return@Page
        }
        val available = s.parts
        var chosen by remember(inc) {
            mutableStateOf(if (inc.trust == Trust.OTHER_AUTHOR) emptySet() else available.filter { it in SCHEDULE_PARTS }.toSet())
        }
        Group(tr("Що прийняти")) {
            Hint(tr("Замінюється лише відмічене, решта лишається вашою: можна взяти події в одного, а час — свій."))
            available.forEach { p ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(p in chosen, { v -> chosen = if (v) chosen + p else chosen - p })
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        Text(p.title)
                        Text(partSummary(s, p), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        fun accept(asNew: Boolean) {
            val notes = Exchange.apply(RozkladApp.store, inc, chosen, asNew)
            Pending.incoming.value = null
            WidgetUpdater.update(context)
            Toast.makeText(context, (listOf(tr("Розклад прийнято")) + notes).joinToString("\n"), Toast.LENGTH_LONG).show()
            nav.home()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (inc.trust == Trust.OTHER_AUTHOR) {
                Button({ accept(true) }, enabled = chosen.isNotEmpty()) { Text(tr("Прийняти як окремий")) }
            } else {
                Button({ accept(false) }, enabled = chosen.isNotEmpty()) { Text(tr("Прийняти")) }
            }
            OutlinedButton({ Pending.incoming.value = null; nav.back() }) { Text(tr("Скасувати")) }
        }
    }
}

private fun shareText(context: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    rozklad.app.o.data.AppLock.goingAway(); context.startActivity(Intent.createChooser(i, tr("Надіслати код розкладу")))
}

@Composable
fun ShareScreen() {
    val context = LocalContext.current
    val s by RozkladApp.store.schedule.collectAsState()
    val st by RozkladApp.store.settings.collectAsState()
    val sch = s ?: return Page(tr("Поділитися")) { Hint(tr("Розкладу ще немає.")) }
    val available = buildList {
        add(Part.LESSONS); add(Part.BELLS)
        if (sch.terms.isNotEmpty() || sch.holidays.isNotEmpty()) add(Part.CALENDAR)
        if (sch.meals.isNotEmpty()) add(Part.MEALS)
        if (sch.evacuation.isNotEmpty()) add(Part.EVACUATION)
        if (sch.duty.isNotEmpty()) add(Part.DUTY)
        if (sch.tables.isNotEmpty()) add(Part.TABLES)
        add(Part.LOOK)
        if (st.wallpaper.file != null) add(Part.WALLPAPER)
    }
    var chosen by remember { mutableStateOf(available.filter { it in SCHEDULE_PARTS }.toSet()) }
    var onlyClass by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf<String?>(null) }
    var qr by remember { mutableStateOf<List<Bitmap>?>(null) }
    var tooBig by remember { mutableStateOf(false) }
    fun makeCode(): String? = runCatching { Exchange.code(sch, chosen, onlyClass, st) }
        .onFailure { Toast.makeText(context, tr("Не вдалося підписати: %1", it.message), Toast.LENGTH_LONG).show() }.getOrNull()
    val mine = sch.author == null || runCatching { sch.author!!.key == AuthorKey.publicKeyB64() }.getOrDefault(true)

    Page(tr("Поділитися")) {
        if (!mine) Hint(tr("Ви ділитеся розкладом іншого автора: він буде підписаний вашим ключем."))
        Group(tr("Що надіслати")) {
            available.forEach { p ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(p in chosen, { v -> chosen = if (v) chosen + p else chosen - p; code = null; qr = null })
                    Text(p.title + if (p == Part.WALLPAPER) tr(" (лише файлом)") else "")
                }
            }
        }
        if (Part.LESSONS in chosen && sch.classes.size > 1) Group(tr("Для кого")) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(onlyClass == null, { onlyClass = null; code = null; qr = null }, label = { Text(tr("Для всіх")) })
                sch.classes.forEach { c -> FilterChip(onlyClass == c.name, { onlyClass = c.name; code = null; qr = null }, label = { Text(c.name) }) }
            }
            Hint(tr("QR для одного простіше сканувати."))
        }
        Group(tr("Як")) {
            Button({
                code = makeCode()
                qr = code?.let { Exchange.qrs(it) }?.takeIf { it.isNotEmpty() }
                tooBig = code != null && qr == null
            }, Modifier.fillMaxWidth(), enabled = chosen.any { it != Part.WALLPAPER }) { Text(tr("Показати QR-код")) }
            OutlinedButton({ makeCode()?.let { shareText(context, it) } }, Modifier.fillMaxWidth(), enabled = chosen.any { it != Part.WALLPAPER }) { Text(tr("Надіслати код (Telegram, Viber…)")) }
            OutlinedButton({
                makeCode()?.let {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(tr("Розклад"), it))
                    Toast.makeText(context, tr("Код скопійовано"), Toast.LENGTH_SHORT).show()
                }
            }, Modifier.fillMaxWidth(), enabled = chosen.any { it != Part.WALLPAPER }) { Text(tr("Копіювати код")) }
            OutlinedButton({
                runCatching {
                    val uri = Exchange.file(context, sch, chosen, onlyClass, st)
                    val i = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    rozklad.app.o.data.AppLock.goingAway(); context.startActivity(Intent.createChooser(i, tr("Надіслати файл розкладу")))
                }.onFailure { Toast.makeText(context, tr("Не вдалося: %1", it.message), Toast.LENGTH_LONG).show() }
            }, Modifier.fillMaxWidth(), enabled = chosen.isNotEmpty()) { Text(tr("Надіслати файлом")) }
            Hint(tr("Код і QR підписані вашим ключем (відбиток %1). Шпалери — лише файлом.", runCatching { AuthorKey.fingerprint() }.getOrDefault("—")))
        }
        val codes = qr
        if (codes != null) {
            // a long schedule: several codes in turn; the scanner gathers them in any order
            var shown by remember(codes) { mutableStateOf(0) }
            var paused by remember(codes) { mutableStateOf(false) }
            if (codes.size > 1) LaunchedEffect(codes, paused) {
                while (!paused) { kotlinx.coroutines.delay(1400); shown = (shown + 1) % codes.size }
            }
            Box(
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Color.White).padding(8.dp)
                    .clickable(enabled = codes.size > 1) { if (paused) shown = (shown + 1) % codes.size else paused = true },
            ) {
                Image(codes[shown.coerceIn(0, codes.lastIndex)].asImageBitmap(), tr("QR-код розкладу"), Modifier.fillMaxWidth().aspectRatio(1f))
            }
            if (codes.size > 1) Hint(
                tr("Частина %1 з %2. Коди змінюються самі — тримайте сканер «Розкладу» наведеним, поки він не збере всі.", shown + 1, codes.size) +
                    (if (paused) " " + tr("Пауза: торкніться коду, щоб показати наступний.") else ""),
            )
        }
        if (tooBig) Text(tr("Розклад не вміщується в один QR-код. Виберіть когось одного або надішліть файлом."), color = MaterialTheme.colorScheme.error)
    }
}
