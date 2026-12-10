package rozklad.app.o.ui.settings

import rozklad.app.o.core.tr

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import rozklad.app.o.R
import rozklad.app.o.RozkladApp
import rozklad.app.o.core.Sign
import rozklad.app.o.core.daysLabel
import rozklad.app.o.data.Accent
import rozklad.app.o.data.AppSettings
import rozklad.app.o.data.AuthorKey
import rozklad.app.o.data.ThemeMode
import rozklad.app.o.data.unb64
import rozklad.app.o.ui.LocalNav
import rozklad.app.o.ui.Screen
import rozklad.app.o.ui.components.ColorDot
import rozklad.app.o.ui.components.ColorSetting
import rozklad.app.o.ui.components.FoldGroup
import rozklad.app.o.ui.components.Group
import rozklad.app.o.ui.components.Hint
import rozklad.app.o.ui.components.NavRow
import rozklad.app.o.ui.components.RadioRow
import rozklad.app.o.ui.components.SettingsPage
import rozklad.app.o.ui.components.SliderRow
import rozklad.app.o.ui.components.SwitchRow

/** Сторінка з заголовком і «назад». */
@Composable
fun Page(title: String, preview: (@Composable () -> Unit)? = null, help: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val nav = LocalNav.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Назад")) }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (help) IconButton({ nav.push(Screen.Help) }) { Icon(Icons.Filled.QuestionMark, tr("Питання й відповіді")) }
        }
        // приклад закріплений угорі: крутиш повзунок унизу — і одразу бачиш результат
        if (preview != null) {
            Box(Modifier.fillMaxWidth().padding(bottom = 6.dp)) { preview() }
            androidx.compose.material3.HorizontalDivider()
        }
        SettingsPage(content)
    }
}

fun up(f: (AppSettings) -> AppSettings) = RozkladApp.store.updateSettings(f)

/** Усі пункти налаштувань для пошуку: що шукати → куди вести. */
private data class Entry(val title: String, val words: String, val screen: Screen)

private val INDEX = listOf(
    Entry(tr("Розклад"), tr("розклад клас група мій клас автор видалити оновлення"), Screen.ScheduleInfo),
    Entry(tr("Мої розклади"), tr("кілька розкладів мої розклади перемкнути інший новий розклад список"), Screen.ScheduleInfo),
    Entry(tr("Стилі"), tr("стиль стилі тема збережені вигляд перемикати шпалери розстановка"), Screen.Appearance),
    Entry(tr("Питання й відповіді"), tr("допомога питання відповіді як зробити довідка"), Screen.Help),
    Entry(tr("Смуга дня"), tr("смуга день прогрес де зараз відрізки"), Screen.Blocks),
    Entry(tr("Блоки посередині"), tr("посередині центр симетрично вгорі сторінка вирівнювання"), Screen.Blocks),
    Entry(tr("Поділитися розкладом"), tr("поділитися qr код файл надіслати"), Screen.Share),
    Entry(tr("Отримати розклад"), tr("отримати сканувати qr вставити код файл"), Screen.Receive),
    Entry(tr("Змінити розклад"), tr("змінити редактор дзвінки уроки дні субота класи семестри канікули харчування евакуація чергування"), Screen.Editor()),
    Entry(tr("Вигляд"), tr("мова тема темна світла amoled акцент колір фон поверхні зараз далі кути заокруглення шрифт розмір тексту анімації"), Screen.Appearance),
    Entry(tr("Шпалери"), tr("шпалери фото фон затемнення прозорість розмиття"), Screen.Wallpaper),
    Entry(tr("Головний екран"), tr("блоки порядок сховати фото конвертер валют розмір прозорість сторінки вбік ефект перегортання куб стос вібрація"), Screen.Blocks),
    Entry(tr("Віджет"), tr("віджет робочий стіл фон прозорість розмір"), Screen.WidgetSettings),
    Entry(tr("Захист"), tr("захист пароль pin код відбиток пальця блокування замок"), Screen.Protection),
    Entry(tr("Про застосунок"), tr("автор канал telegram версія"), Screen.About),
    Entry(tr("Перевірка: уявний час"), tr("перевірка тест уявний час день година вівторок урок"), Screen.About),
)

/** Плитка розділу налаштувань. */
private class Tile(val icon: androidx.compose.ui.graphics.vector.ImageVector, val title: String, val subtitle: String, val onClick: () -> Unit)

/** Сітка плиток: стільки в ряд, скільки вміщується (щонайменше дві), однакової висоти в ряду. */
@Composable
private fun SettingsTiles(tiles: List<Tile>) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = (maxWidth / 170.dp).toInt().coerceIn(2, 4)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            tiles.chunked(cols).forEach { row ->
                Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { t ->
                        androidx.compose.material3.Card(
                            onClick = t.onClick, modifier = Modifier.weight(1f).fillMaxHeight(),
                            colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(t.icon, null, tint = MaterialTheme.colorScheme.primary)
                                Text(t.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                        }
                    }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen() {
    val nav = LocalNav.current
    val s by RozkladApp.store.schedule.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    Page(tr("Налаштування"), help = true) {
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text(tr("Знайти налаштування…")) }, leadingIcon = { Icon(Icons.Filled.Search, null) },
        )
        if (query.isNotBlank()) {
            val q = query.trim().lowercase()
            val found = INDEX.map { it to fuzzyScore(q, it.title + " " + it.words) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
            Group(tr("Знайдено")) {
                if (found.isEmpty()) Hint(tr("Нічого не знайдено. Спробуйте інше слово: «тема», «субота», «віджет»…"))
                found.forEach { e -> NavRow(e.title, e.words.split(' ').take(6).joinToString(", ")) { nav.push(e.screen) } }
            }
            return@Page
        }
        val lock = rozklad.app.o.data.AppLock.conf.value
        // плитки замість довгих рядків: у вузькому вікні дві в ряд, у широкому — більше
        SettingsTiles(listOf(
            Tile(Icons.Filled.CalendarMonth, tr("Розклад"), s?.title?.ifEmpty { tr("Без назви") } ?: tr("Отримати від когось або скласти свій")) { nav.push(Screen.ScheduleInfo) },
            Tile(Icons.Filled.Palette, tr("Вигляд"), tr("Стилі, тема й кольори, шпалери, мова, розмір тексту")) { nav.push(Screen.Appearance) },
            Tile(Icons.Filled.Dashboard, tr("Головний екран"), tr("Списком чи сторінками, блоки та їх порядок, смуга дня")) { nav.push(Screen.Blocks) },
            Tile(Icons.Filled.Widgets, tr("Віджет"), tr("Кольори, прозорість, що показувати")) { nav.push(Screen.WidgetSettings) },
            Tile(Icons.Filled.Lock, tr("Захист"), when {
                lock == null -> tr("Вимкнено")
                lock.bio -> if (lock.pin) tr("PIN-код і відбиток пальця") else tr("Пароль і відбиток пальця")
                else -> if (lock.pin) tr("PIN-код") else tr("Пароль")
            }) { nav.push(Screen.Protection) },
            Tile(Icons.Filled.QuestionMark, tr("Питання й відповіді"), tr("Як додати, поділитися, змінити вигляд…")) { nav.push(Screen.Help) },
            Tile(Icons.Filled.Info, tr("Про застосунок"), tr("Автор, Telegram-канал, версія, перевірка")) { nav.push(Screen.About) },
        ))
    }
}

/**
 * «Мої розклади»: усі розклади в телефоні (отримані й складені). Торкнутися — перемкнутися,
 * «Новий розклад» — скласти ще один, поточний лишається у списку.
 */
@Composable
private fun MySchedules(library: List<rozklad.app.o.data.Store.Saved>, active: String?) {
    val nav = LocalNav.current
    if (library.isEmpty() && active == null) return
    Group(tr("Мої розклади")) {
        library.forEach { r ->
            Row(Modifier.fillMaxWidth().clickable { if (r.id != active) RozkladApp.store.switchSchedule(r.id) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.title.ifEmpty { tr("Без назви") }, style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (r.id == active) FontWeight.SemiBold else FontWeight.Normal)
                    val info = listOfNotNull(r.author.takeIf { it.isNotEmpty() }?.let { tr("автор: %1", it) },
                        r.groups.takeIf { it > 1 }?.let { tr("груп: %1", it) })
                    if (info.isNotEmpty()) Text(info.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (r.id == active) Icon(Icons.Filled.Check, tr("Зараз"), tint = MaterialTheme.colorScheme.primary)
            }
        }
        OutlinedButton({ RozkladApp.store.switchSchedule(null); nav.push(Screen.Editor()) }, Modifier.fillMaxWidth()) { Text(tr("Новий розклад")) }
        Hint(tr("Кожен отриманий чи складений розклад лишається тут: можна тримати кілька й перемикатися. Вибрана група запам’ятовується для кожного окремо."))
    }
}

@Composable
fun ScheduleInfoScreen(onScan: () -> Unit, onPaste: () -> Unit, onFile: () -> Unit) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val s by RozkladApp.store.schedule.collectAsState()
    val st by RozkladApp.store.settings.collectAsState()
    var confirmDelete by remember { mutableStateOf(false) }
    val library by RozkladApp.store.library.collectAsState()
    Page(tr("Розклад")) {
        val sch = s
        MySchedules(library, sch?.id)
        if (sch == null) {
            Group(tr("Розкладу ще немає")) {
                Hint(tr("Отримайте розклад від іншої людини (QR, код, файл) або складіть свій."))
                Button(onScan, Modifier.fillMaxWidth()) { Text(tr("Сканувати QR-код")) }
                OutlinedButton(onPaste, Modifier.fillMaxWidth()) { Text(tr("Вставити код")) }
                OutlinedButton(onFile, Modifier.fillMaxWidth()) { Text(tr("Відкрити файл")) }
                OutlinedButton({ nav.push(Screen.Editor()) }, Modifier.fillMaxWidth()) { Text(tr("Скласти свій")) }
            }
            return@Page
        }
        Group(tr("Розклад")) {
            Text(sch.title.ifEmpty { tr("Без назви") }, style = MaterialTheme.typography.titleMedium)
            if (sch.year.isNotEmpty()) Hint(sch.year)
            Hint(tr("Дні: %1 · рядків часу: %2", daysLabel(sch.days), sch.bells.size) +
                (if (sch.bellsByDay.isNotEmpty()) tr(" (+ свої в окремі дні)") else "") + " · " + sch.names.groups.lowercase() + ": " + sch.classes.size + tr(" · версія %1", sch.rev))
            val a = sch.author
            val mine = a != null && runCatching { a.key == AuthorKey.publicKeyB64() }.getOrDefault(false)
            Text(
                when {
                    a == null -> tr("Без підпису автора")
                    mine -> tr("✓ Ви — автор (ваш відбиток %1)", AuthorKey.fingerprint())
                    else -> tr("✓ Автор: %1 · ", a.name.ifEmpty { tr("без імені") }) + (unb64(a.key)?.let { Sign.fingerprint(it) } ?: "")
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Hint(tr("Оновлення цього розкладу приймаються лише з тим самим підписом. Чужий підпис застосунок покаже й запитає."))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ nav.push(Screen.Share) }) { Text(tr("Поділитися")) }
                OutlinedButton({ nav.push(Screen.Editor()) }) { Text(tr("Змінити")) }
            }
        }
        if (sch.classes.isNotEmpty()) Group(sch.names.group) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                sch.classes.forEach { c ->
                    FilterChip(st.cls == c.name, { up { it.copy(cls = c.name) } }, label = { Text(c.name + (c.days?.let { " · " + daysLabel(it) } ?: "")) })
                }
            }
            Hint(tr("Ваші рядки підсвічуються в таблицях, віджет показує ваші події."))
        }
        Group(tr("Автор")) {
            var name by remember { mutableStateOf(st.authorName) }
            OutlinedTextField(name, { name = it.take(40); up { s2 -> s2.copy(authorName = name) } }, Modifier.fillMaxWidth(),
                singleLine = true, label = { Text(tr("Ваше ім’я для розкладів, якими ділитесь")) })
            Hint(tr("Ваш відбиток ключа: %1. Ключ живе лише в цьому телефоні.", runCatching { AuthorKey.fingerprint() }.getOrDefault("—")))
        }
        Group(tr("Отримати інший")) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onScan) { Text("QR") }
                OutlinedButton(onPaste) { Text(tr("Код")) }
                OutlinedButton(onFile) { Text(tr("Файл")) }
            }
        }
        Group(tr("Видалення")) {
            TextButton({ confirmDelete = true }) { Text(tr("Видалити розклад з телефона"), color = MaterialTheme.colorScheme.error) }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        text = { Text(tr("Видалити розклад? Його можна буде отримати знову за QR-кодом чи файлом.")) },
        confirmButton = { TextButton({ s?.let { RozkladApp.store.deleteSchedule(it.id) }; confirmDelete = false; nav.home()
            Toast.makeText(context, tr("Розклад видалено"), Toast.LENGTH_SHORT).show() }) { Text(tr("Видалити"), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text(tr("Скасувати")) } },
    )
}

@Composable
fun AppearanceScreen() {
    val st by RozkladApp.store.settings.collectAsState()
    val nav = LocalNav.current
    Page(tr("Вигляд"), preview = { rozklad.app.o.ui.home.HomePreview(st) }) {
        StylesGroup(st)
        Group(tr("Шпалери")) {
            NavRow(tr("Фото під розкладом"), if (st.wallpaper.file == null) tr("Не вибрано") else tr("Затемнення %1%, прозорість %2%, розмиття %3%", st.wallpaper.dim, st.wallpaper.clear, st.wallpaper.blur)) { nav.push(Screen.Wallpaper) }
        }
        val langName = mapOf("system" to "Як у системі · System", "uk" to "Українська", "ru" to "Русский", "en" to "English")[st.language] ?: "" // no-tr
        FoldGroup("Мова · Язык · Language", langName) { // no-tr
            val ctx = LocalContext.current
            listOf("system" to "Як у системі · System", "uk" to "Українська", "ru" to "Русский", "en" to "English").forEach { (v, t) -> // no-tr
                RadioRow(t, st.language, v) { lang ->
                    if (lang == st.language) return@RadioRow
                    up { it.copy(language = lang) }
                    RozkladApp.store.flushSettings()
                    // нова мова — з нового запуску (назви днів, підписи — усе одразу)
                    val i = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
                        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    if (i != null) ctx.startActivity(i)
                    Runtime.getRuntime().exit(0)
                }
            }
        }
        FoldGroup(tr("Тема"), st.themeMode.title) {
            ThemeMode.entries.forEach { m -> RadioRow(m.title, st.themeMode, m) { v -> up { it.copy(themeMode = v) } } }
        }
        Group(tr("Колір акценту")) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Accent.entries.filter { it != Accent.CUSTOM }.forEach { a ->
                    ColorDot(Color(a.argb.toInt()), st.accent == a) { up { it.copy(accent = a) } }
                }
            }
            Text(tr("Вибрано: %1", st.accent.title), style = MaterialTheme.typography.bodySmall)
            ColorSetting(tr("Свій колір акценту"), if (st.accent == Accent.CUSTOM) st.customAccent else null, allowDefault = false) { c ->
                if (c != null) up { it.copy(accent = Accent.CUSTOM, customAccent = c) }
            }
            Hint(tr("Від акценту будується вся тема: фон, картки, кнопки."))
            SwitchRow(tr("Кольори зі шпалер"), st.accentFromWallpaper,
                if (st.wallpaper.file == null) tr("Спершу виберіть шпалери (Налаштування → Шпалери)") else tr("Тема бере колір із фото шпалер; чорно-біле фото дає нейтральну тему")) { v ->
                up { it.copy(accentFromWallpaper = v) }
            }
        }
        FoldGroup(tr("Свої кольори"), if (st.customBackground != null || st.customSurface != null || st.nowColor != null || st.nextColor != null) tr("Є свої") else tr("Як у темі")) {
            ColorSetting(tr("Фон"), st.customBackground) { c -> up { it.copy(customBackground = c) } }
            ColorSetting(tr("Картки й панелі"), st.customSurface) { c -> up { it.copy(customSurface = c) } }
            ColorSetting(tr("Підсвітка «зараз»"), st.nowColor) { c -> up { it.copy(nowColor = c) } }
            ColorSetting(tr("Підсвітка «далі»"), st.nextColor) { c -> up { it.copy(nextColor = c) } }
            if (st.customBackground != null || st.customSurface != null || st.nowColor != null || st.nextColor != null) {
                OutlinedButton({ up { it.copy(customBackground = null, customSurface = null, nowColor = null, nextColor = null) } }) {
                    Text(tr("Скинути свої кольори — нехай усе йде за темою"))
                }
            }
        }
        FoldGroup(tr("Форма і текст"), tr("Кути %1 dp · текст %2%", st.radius, (st.fontScale * 100).toInt())) {
            SliderRow(tr("Заокруглення кутів"), st.radius.toFloat(), 0f..40f, { "${it.toInt()} dp" }) { v -> up { it.copy(radius = v.toInt()) } }
            SliderRow(tr("Розмір тексту"), st.fontScale, 0.8f..1.4f, { "%.0f%%".format(it * 100) }) { v -> up { it.copy(fontScale = v) } }
            SliderRow(tr("Прозорість таблиць"), st.plainClear.toFloat(), 0f..90f, { "${it.toInt()}%" }) { v -> up { it.copy(plainClear = v.toInt()) } }
            Hint(tr("Коли шпалер немає. Зі шпалерами прозорість налаштовується в «Шпалерах»."))
            SwitchRow(tr("Лінії в таблицях"), st.tableLines, tr("Тонкі лінії між рядками й стовпцями, як у таблиці на листку")) { v -> up { it.copy(tableLines = v) } }
            SwitchRow(tr("Анімації інтерфейсу"), st.animations, tr("Плавне розгортання описів і переходи")) { v -> up { it.copy(animations = v) } }
        }
    }
}

@Composable
fun AboutScreen() {
    val context = LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "" }
    Page(tr("Про застосунок")) {
        Group(tr("Розклад")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // той самий значок, що на робочому столі (у кольорі акценту)
                val st by RozkladApp.store.settings.collectAsState()
                val name = rozklad.app.o.data.AppIcon.wanted(st).removePrefix("Icon").lowercase()
                val fg = remember(name) { context.resources.getIdentifier("ic_launcher_fg_$name", "drawable", context.packageName) }
                val bg = remember(name) { context.resources.getIdentifier("icon_bg_$name", "color", context.packageName) }
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (bg != 0) Color(context.getColor(bg)) else Color(0xFF123524))) {
                    Image(painterResource(if (fg != 0) fg else R.drawable.ic_launcher_fg), null, Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(tr("Розклад"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(tr("Версія %1", version), style = MaterialTheme.typography.bodySmall)
                }
            }
            Hint(tr("Розклад чого завгодно: час і події на кожен день, свої таблиці, календар і віджет. Без сервера: усе зберігається лише в телефоні."))
        }
        Group(tr("Автор")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // знак автора на круглій плитці кольору акценту (як у старому «Розкладі»)
                Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.primary)) {
                    Image(painterResource(R.drawable.author_mark), null, Modifier.fillMaxSize(),
                        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MaterialTheme.colorScheme.onPrimary))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(rozklad.app.o.Credits.CREATOR_DISPLAY, style = MaterialTheme.typography.titleMedium)
                    Text(tr("Код написав: %1", rozklad.app.o.Credits.CODE_BY), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            NavRow(tr("Telegram-канал"), tr("Новини й оновлення застосунку")) {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rozklad.app.o.Credits.CREATOR_LINK))) }
            }
            NavRow(tr("Вихідний код"), tr("GitHub: усе відкрито, можна перевірити")) {
                rozklad.app.o.data.AppLock.goingAway()
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rozklad.app.o.Credits.SOURCE_URL))) }
            }
        }
        Group(tr("Ліцензія")) {
            Text(rozklad.app.o.Credits.LICENSE_NAME, style = MaterialTheme.typography.bodyMedium)
            Hint(tr("Код відкритий: його можна вивчати, змінювати й поширювати на тих самих умовах. Автора (ім’я та знак) прибирати не можна, а чужу зміну не можна видавати за оригінал — змінена версія має бути позначена. Застосунок дається «як є», без гарантій."))
        }
        if (rozklad.app.o.Credits.MODIFIED_BY.isNotEmpty()) Group(tr("Змінили код")) {
            rozklad.app.o.Credits.MODIFIED_BY.forEach { m ->
                NavRow(m.name, m.what) {
                    if (m.link.isNotEmpty()) runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(m.link))) }
                }
            }
        }
        Group(tr("Безпека")) {
            Hint(tr("Розклад, отриманий за QR, кодом чи файлом, — лише текст і числа: він ніколи не виконується. ") +
                tr("Кожен розклад підписано ключем автора; змінений чи підроблений підпис застосунок покаже. ") +
                tr("Інтернет потрібен лише для курсів валют (два сайти: ExchangeRate-API і CoinGecko)."))
        }
        ErrorLogGroup()
        TestClockGroup()
    }
}

/** «Якщо щось не працює»: надіслати автору журнал помилок (лише технічні дані). */
@Composable
private fun ErrorLogGroup() {
    val context = LocalContext.current
    var has by remember { mutableStateOf(rozklad.app.o.data.CrashLog.hasErrors(context)) }
    Group(tr("Якщо щось не працює")) {
        Hint(tr("Надішліть автору журнал помилок — наприклад, у Telegram. У ньому лише технічні дані: модель телефона, версія Android і де саме сталася помилка. Розкладу, нотаток та інших ваших даних там немає."))
        if (has) Text(tr("Є записані помилки."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({
                runCatching {
                    val f = rozklad.app.o.data.CrashLog.reportFile(context)
                    val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", f)
                    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
                        .putExtra(Intent.EXTRA_SUBJECT, f.name).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    rozklad.app.o.data.AppLock.goingAway()
                    context.startActivity(Intent.createChooser(i, tr("Надіслати журнал помилок")))
                }.onFailure { Toast.makeText(context, tr("Не вдалося: %1", it.message), Toast.LENGTH_LONG).show() }
            }) { Text(tr("Надіслати журнал")) }
            if (has) OutlinedButton({ rozklad.app.o.data.CrashLog.clear(context); has = false }) { Text(tr("Очистити")) }
        }
    }
}



/** «Уявний час»: подивитися, як усе виглядає під час події, навіть коли його зараз немає. */
@Composable
private fun TestClockGroup() {
    val tc = rozklad.app.o.data.TestClock
    Group(tr("Перевірка")) {
        SwitchRow(tr("Уявний час"), tc.on, tr("Застосунок поводиться так, ніби зараз вибраний день і година. Віджет теж показує уявний час. Скидається після перезапуску застосунку.")) { on -> if (on) tc.set(tc.day, tc.time) else tc.off() }
        if (tc.on) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(tr("Пн"), tr("Вт"), tr("Ср"), tr("Чт"), tr("Пт"), tr("Сб"), tr("Нд")).forEachIndexed { i, n ->
                    androidx.compose.material3.FilterChip(tc.day == i + 1, { tc.set(i + 1, tc.time) }, label = { Text(n) })
                }
            }
            SliderRow(tr("Година"), tc.time.hour.toFloat(), 0f..23f, { "%02d".format(it.toInt()) }) { v ->
                tc.set(tc.day, tc.time.withHour(v.toInt()))
            }
            SliderRow(tr("Хвилини"), tc.time.minute.toFloat(), 0f..59f, { "%02d".format(it.toInt()) }) { v ->
                tc.set(tc.day, tc.time.withMinute(v.toInt()))
            }
            Hint(tr("Зараз уявно: ") + listOf("", tr("понеділок"), tr("вівторок"), tr("середа"), tr("четвер"), tr("п’ятниця"), tr("субота"), tr("неділя"))[tc.day] +
                ", " + "%02d:%02d".format(tc.time.hour, tc.time.minute) + tr(". Поверніться на головний екран, щоб подивитися."))
        }
    }
}
