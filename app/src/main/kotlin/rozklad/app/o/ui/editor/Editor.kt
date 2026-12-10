package rozklad.app.o.ui.editor

import rozklad.app.o.core.tr

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import rozklad.app.o.RozkladApp
import rozklad.app.o.core.Author
import rozklad.app.o.core.Bell
import rozklad.app.o.core.DAY_NAMES
import rozklad.app.o.core.DAY_SHORT
import rozklad.app.o.core.DutyDay
import rozklad.app.o.core.DutyItem
import rozklad.app.o.core.EvacFloor
import rozklad.app.o.core.EvacRow
import rozklad.app.o.core.Meal
import rozklad.app.o.core.Period
import rozklad.app.o.core.SCHEDULE_PARTS
import rozklad.app.o.core.Schedule
import rozklad.app.o.core.ScheduleGroup
import rozklad.app.o.core.WEEKDAYS
import rozklad.app.o.core.daysLabel
import rozklad.app.o.core.newId
import rozklad.app.o.core.readShared
import rozklad.app.o.core.shareJson
import rozklad.app.o.core.toSchedule
import rozklad.app.o.data.AuthorKey
import rozklad.app.o.share.Exchange
import rozklad.app.o.ui.LocalNav
import rozklad.app.o.ui.Screen
import rozklad.app.o.core.CustomTable
import rozklad.app.o.core.Labels
import rozklad.app.o.ui.components.Group
import rozklad.app.o.ui.components.Hint
import rozklad.app.o.ui.components.SettingsPage
import rozklad.app.o.ui.components.SwitchRow
import rozklad.app.o.widget.WidgetUpdater

val COMMON_SUBJECTS = listOf(
    tr("Українська мова"), tr("Українська література"), tr("Зарубіжна література"), tr("Англійська мова"),
    tr("Німецька мова"), tr("Математика"), tr("Алгебра"), tr("Геометрія"), tr("Історія України"), tr("Всесвітня історія"), tr("Громадянська освіта"),
    tr("Правознавство"), tr("Біологія"), tr("Хімія"), tr("Фізика"), tr("Астрономія"), tr("Географія"), tr("Пізнаємо природу"), tr("Інформатика"),
    tr("Технології"), tr("Мистецтво"), tr("Музичне мистецтво"), tr("Образотворче мистецтво"), tr("Фізична культура"),
    tr("Здоров’я, безпека та добробут"), tr("Захист України"),
)

/** Новий розклад: пн–пт, звичайний час, семестри й канікули 2026–2027 (як заготовка v9). */
/** Новий порожній розклад для будь-чого (не лише для навчання): свої назви, без жодного часу. */
fun emptySchedule() = Schedule(id = newId(), labels = Labels.NEUTRAL, days = WEEKDAYS)

/** Шкільний шаблон (як раніше): час, семестри, канікули; назви — подія, група, час. */
fun templateSchedule() = Schedule(
    id = newId(), year = tr("2026–2027 навчальний рік"), days = WEEKDAYS, bells = Exchange.TEMPLATE_BELLS,
    terms = listOf(Period("2026-09-01", "2026-12-25", tr("I семестр")), Period("2027-01-13", "2027-05-31", tr("II семестр"))),
    holidays = listOf(
        Period("2026-10-26", "2026-11-01", tr("Осінні канікули")), Period("2026-12-28", "2027-01-12", tr("Зимові канікули")),
        Period("2027-03-22", "2027-03-28", tr("Весняні канікули")),
    ),
)

private fun <T> List<T>.set(i: Int, v: T): List<T> = mapIndexed { k, x -> if (k == i) v else x }
private fun <T> List<T>.drop1(i: Int): List<T> = filterIndexed { k, _ -> k != i }

/** «01.09.2026» ↔ «2026-09-01». Неправильне лишається як є — перевірка скаже, що не так. */
private fun toUi(k: String) = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(k)) k.substring(8, 10) + "." + k.substring(5, 7) + "." + k.substring(0, 4) else k
private fun fromUi(s: String): String {
    val m = Regex("^(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})$").find(s.trim()) ?: return s.trim()
    return m.groupValues[3] + "-" + m.groupValues[2].padStart(2, '0') + "-" + m.groupValues[1].padStart(2, '0')
}

@Composable
fun EditorScreen(newTable: Boolean = false) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val orig = remember { RozkladApp.store.schedule.value }
    var d by remember {
        val base = orig ?: emptySchedule()
        mutableStateOf(if (newTable) base.copy(tables = base.tables + CustomTable(newId(), "", listOf("", ""), listOf(listOf("", "")))) else base)
    }
    var tab by remember { mutableIntStateOf(if (newTable) 3 else 0) }
    var errors by remember { mutableStateOf<List<String>>(emptyList()) }
    var leave by remember { mutableStateOf(false) }
    val dirty = d != (orig ?: d.takeIf { false })

    fun save() {
        val shared = readShared(shareJson(d, SCHEDULE_PARTS.toSet()))
        val (sch, err) = toSchedule(shared)
        if (sch == null) { errors = err; return }
        val me = runCatching { Author(AuthorKey.publicKeyB64(), RozkladApp.store.settings.value.authorName) }.getOrNull()
        val final = sch.copy(id = d.id, rev = d.rev + 1, author = me)
        RozkladApp.store.saveSchedule(final)
        RozkladApp.store.updateSettings { st ->
            val pins = if (me != null) st.pins + (final.id to me.key) else st.pins
            var n = st.copy(pins = pins)
            if (n.cls != null && final.classes.none { it.name == n.cls }) n = n.copy(cls = null)
            if (n.cls == null && final.classes.size == 1) n = n.copy(cls = final.classes[0].name)
            n
        }
        WidgetUpdater.update(context)
        Toast.makeText(context, tr("Збережено") + (shared.warnings.firstOrNull()?.let { "\n$it" } ?: ""), Toast.LENGTH_LONG).show()
        nav.back()
        // новий розклад із часом — одразу запропонувати поділитися; самі таблиці — ні
        if (orig == null && final.bells.isNotEmpty()) nav.push(Screen.Share)
    }

    BackHandler { if (dirty) leave = true else nav.back() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ if (dirty) leave = true else nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Назад")) }
            Text(if (orig == null) tr("Новий розклад") else tr("Змінити розклад"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Button({ save() }, Modifier.padding(end = 8.dp)) { Text(tr("Зберегти")) }
        }
        val n = d.names
        // харчування, евакуація, чергування — лише для навчального розкладу (шаблон «Школа») або якщо вже заповнені;
        // для решти є «Свої таблиці»
        val extra = d.labels == null || d.labels?.group == Labels.SCHOOL.group || d.meals.isNotEmpty() || d.evacuation.isNotEmpty() || d.duty.isNotEmpty()
        val tabs = listOf(tr("Загальне"), tr("Дні й %1", n.times.lowercase()), tr("%1 і %2", n.group, n.slots.lowercase()), tr("Свої таблиці"), tr("Календар")) +
            (if (extra) listOf(tr("Додаткові таблиці")) else emptyList())
        if (tab >= tabs.size) tab = 0
        ScrollableTabRow(tab, edgePadding = 8.dp) {
            tabs.forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) }
        }
        Box(Modifier.weight(1f)) {
            SettingsPage {
                when (tab) {
                    0 -> General(d, isNew = orig == null) { d = it }
                    1 -> DaysAndBells(d) { d = it }
                    2 -> ClassesAndLessons(d) { d = it }
                    3 -> CustomTables(d) { d = it }
                    4 -> Calendar(d) { d = it }
                    5 -> Tables(d) { d = it }
                }
            }
        }
    }

    if (errors.isNotEmpty()) AlertDialog(
        onDismissRequest = { errors = emptyList() },
        title = { Text(tr("Виправте, будь ласка")) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { errors.take(12).forEach { Text("• $it") } } },
        confirmButton = { TextButton({ errors = emptyList() }) { Text(tr("Добре")) } },
    )
    if (leave) AlertDialog(
        onDismissRequest = { leave = false },
        text = { Text(tr("Вийти без збереження? Зміни пропадуть.")) },
        confirmButton = { TextButton({ leave = false; nav.back() }) { Text(tr("Вийти"), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ leave = false }) { Text(tr("Лишитися")) } },
    )
}

@Composable
private fun DayChips(selected: Set<Int>, onToggle: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..7).forEach { day -> FilterChip(day in selected, { onToggle(day) }, label = { Text(DAY_SHORT[day]) }) }
    }
}

/** Назва, шаблон і свої назви (розклад може бути про що завгодно). */
@Composable
private fun General(d: Schedule, isNew: Boolean, set: (Schedule) -> Unit) {
    Group(tr("Назва")) {
        OutlinedTextField(d.title, { set(d.copy(title = it.take(60))) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Назва розкладу")) })
    }
    if (isNew) Group(tr("З чого почати")) {
        Hint(tr("Порожній — усе складаєте самі: час, події, свої таблиці з будь-якими стовпцями. Шкільний — готовий шаблон для навчального розкладу."))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ set(emptySchedule().copy(id = d.id, title = d.title)) }) { Text(tr("Порожній")) }
            OutlinedButton({ set(templateSchedule().copy(id = d.id, title = d.title)) }) { Text(tr("Шкільний")) }
        }
    }
    Group(tr("Свої назви")) {
        // у розкладі — як є (стандартні — українською), у полях — мовою застосунку
        val raw = d.labels ?: Labels.SCHOOL
        val l = raw.shown()
        fun upL(f: (Labels) -> Labels) = set(d.copy(labels = f(raw)))
        Hint(tr("Як називати події в цьому розкладі: «зустріч», «зміна», «тренування», «справа»… Назви видно на головному екрані й у віджеті."))
        OutlinedTextField(l.slot, { v -> upL { it.copy(slot = v.take(24)) } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Одна подія (напр. зустріч, зміна)")) })
        OutlinedTextField(l.slots, { v -> upL { it.copy(slots = v.take(24)) } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Таблиця подій (напр. справи)")) })
        OutlinedTextField(l.times, { v -> upL { it.copy(times = v.take(24)) } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Таблиця часу (напр. години)")) })
        OutlinedTextField(l.group, { v -> upL { it.copy(group = v.take(24)) } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Для кого (напр. група, команда)")) })
        OutlinedTextField(l.now, { v -> upL { it.copy(now = v.take(24)) } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Підпис картки «Зараз»")) })
        OutlinedTextField(l.groups, { v -> upL { it.copy(groups = v.take(24)) } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Кілька «для кого» (напр. групи)")) })
        OutlinedTextField(l.gap, { v -> upL { it.copy(gap = v.take(24)) } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Проміжок між подіями (напр. пауза, відпочинок)")) })
        Text(tr("Готові назви"), style = MaterialTheme.typography.labelLarge)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Labels.PRESETS.forEach { (n, p) -> androidx.compose.material3.FilterChip(raw == p, { set(d.copy(labels = p)) }, { Text(tr(n)) }) }
        }
    }
}

/** Свої таблиці: будь-яка назва, стовпці й рядки; за бажанням — свої рядки на окремі дні. */
@Composable
private fun CustomTables(d: Schedule, set: (Schedule) -> Unit) {
    var ti by remember { mutableIntStateOf((d.tables.size - 1).coerceAtLeast(0)) }
    Group(tr("Таблиці")) {
        Hint(tr("Будь-які таблиці: покупки, тренування, зміни на роботі, контакти… Кожна стає окремим блоком на головному екрані."))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            d.tables.forEachIndexed { i, t -> FilterChip(ti == i, { ti = i }, label = { Text(t.title.ifEmpty { tr("Таблиця %1", i + 1) }) }) }
        }
        OutlinedButton({
            set(d.copy(tables = d.tables + CustomTable(newId(), "", listOf("", ""), listOf(listOf("", "")))))
            ti = d.tables.size
        }) { Icon(Icons.Filled.Add, null); Text(tr("Нова таблиця")) }
    }
    val t = d.tables.getOrNull(ti) ?: return
    fun upT(f: (CustomTable) -> CustomTable) = set(d.copy(tables = d.tables.set(ti, f(t))))
    Group(t.title.ifEmpty { tr("Таблиця %1", ti + 1) }) {
        OutlinedTextField(t.title, { v -> upT { it.copy(title = v.take(40)) } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Назва таблиці / категорія")) })
        Text(tr("Стовпці"), fontWeight = FontWeight.SemiBold)
        t.columns.forEachIndexed { ci, c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(c, { v -> upT { it.copy(columns = it.columns.set(ci, v.take(40))) } }, Modifier.weight(1f), singleLine = true,
                    label = { Text(tr("Стовпець %1", ci + 1)) })
                IconButton({ upT { tt -> tt.copy(columns = tt.columns.drop1(ci), rows = tt.rows.map { r -> r.filterIndexed { k, _ -> k != ci } }) } },
                    enabled = t.columns.size > 1) { Icon(Icons.Filled.Close, tr("Прибрати стовпець")) }
            }
        }
        if (t.columns.size < 12) TextButton({ upT { tt -> tt.copy(columns = tt.columns + "", rows = tt.rows.map { it + "" }) } }) { Text(tr("+ стовпець")) }
        Text(tr("Рядки"), fontWeight = FontWeight.SemiBold)
        t.rows.forEachIndexed { ri, r ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                t.columns.indices.forEach { ci ->
                    OutlinedTextField(r.getOrElse(ci) { "" }, { v ->
                        upT { tt -> tt.copy(rows = tt.rows.set(ri, List(tt.columns.size) { k -> if (k == ci) v.take(120) else r.getOrElse(k) { "" } })) }
                    }, Modifier.weight(1f), singleLine = true, placeholder = { Text(t.columns[ci].ifEmpty { "…" }) })
                }
                IconButton({ upT { it.copy(rows = it.rows.drop1(ri)) } }) { Icon(Icons.Filled.Close, tr("Прибрати рядок")) }
            }
        }
        if (t.rows.size < 200) OutlinedButton({ upT { it.copy(rows = it.rows + listOf(List(it.columns.size) { "" })) } }) { Icon(Icons.Filled.Add, null); Text(tr("Додати рядок")) }
        TextButton({ set(d.copy(tables = d.tables.drop1(ti))); ti = 0 }) { Text(tr("Видалити таблицю"), color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun DaysAndBells(d: Schedule, set: (Schedule) -> Unit) {
    Group(tr("Дні")) {
        DayChips(d.days) { day ->
            val n = if (day in d.days) d.days - day else d.days + day
            if (n.isNotEmpty()) set(d.copy(days = n.toSortedSet()))
        }
        Hint(tr("Будь-які дні тижня. У кожного (%1) можуть бути свої дні.", d.names.group.lowercase()))
    }
    Group(tr("%1 (загальні)", d.names.times)) {
        BellList(d.bells) { set(d.copy(bells = it)) }
    }
    Group(tr("Свій час на окремі дні")) {
        Hint(tr("Наприклад, скорочена п’ятниця чи інший час у суботу. Увімкнено — у цей день діє свій час."))
        val all = (d.days + d.classes.flatMap { it.days ?: emptySet() }).sorted()
        all.forEach { day ->
            val own = d.bellsByDay[day]
            SwitchRow(DAY_NAMES[day], own != null) { v ->
                set(d.copy(bellsByDay = if (v) d.bellsByDay + (day to d.bells) else d.bellsByDay - day))
            }
            if (own != null) BellList(own) { set(d.copy(bellsByDay = d.bellsByDay + (day to it))) }
        }
    }
}

@Composable
private fun BellList(list: List<Bell>, set: (List<Bell>) -> Unit) {
    list.forEachIndexed { i, b ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${i + 1}", Modifier.width(22.dp), fontWeight = FontWeight.Bold)
            TimeField(b.start, Modifier.weight(1f)) { set(list.set(i, b.copy(start = it))) }
            Text("–")
            TimeField(b.end, Modifier.weight(1f)) { set(list.set(i, b.copy(end = it))) }
            IconButton({ set(list.drop1(i)) }) { Icon(Icons.Filled.Close, tr("Прибрати")) }
        }
    }
    if (list.size < 14) OutlinedButton({
        val last = list.lastOrNull()
        val next = last?.let {
            val s = it.endMin + 10
            val e = s + 45
            Bell("%02d:%02d".format(s / 60 % 24, s % 60), "%02d:%02d".format(e / 60 % 24, e % 60))
        } ?: Bell("08:30", "09:15")
        set(list + next)
    }) { Icon(Icons.Filled.Add, null); Text(tr("Додати час")) }
}

/** Час «08:30»: поки пишуть — як є, перевіряє збереження. */
@Composable
private fun TimeField(v: String, modifier: Modifier, set: (String) -> Unit) {
    var t by remember(v) { mutableStateOf(v) }
    OutlinedTextField(t, { x ->
        t = x.filter { it.isDigit() || it == ':' || it == '.' }.take(5)
        val m = Regex("^(\\d{1,2})[:.](\\d{2})$").find(t)
        if (m != null) set(m.groupValues[1].padStart(2, '0') + ":" + m.groupValues[2])
    }, modifier, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), placeholder = { Text("08:30") })
}

@Composable
private fun ClassesAndLessons(d: Schedule, set: (Schedule) -> Unit) {
    var ci by remember { mutableIntStateOf(0) }
    var newName by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<Int?>(null) }
    val nm = d.names
    Group(nm.groups) {
        if (d.classes.isEmpty()) Hint(tr("Цей розділ необов’язковий: без нього є лише таблиця часу, і кожен її рядок — окрема подія. Додайте, якщо в різних людей чи груп різні події."))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            d.classes.forEachIndexed { i, c -> FilterChip(ci == i, { ci = i }, label = { Text(c.name) }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(newName, { newName = it.take(12) }, Modifier.weight(1f), singleLine = true, label = { Text(tr("Додати: %1 (напр. 7-А, група 2)", nm.group.lowercase())) })
            IconButton({
                if (newName.isNotBlank()) {
                    set(d.copy(classes = d.classes + ScheduleGroup(newName.trim())))
                    ci = d.classes.size
                    newName = ""
                }
            }) { Icon(Icons.Filled.Add, tr("Додати")) }
        }
    }
    val c = d.classes.getOrNull(ci) ?: return
    fun upC(n: ScheduleGroup) = set(d.copy(classes = d.classes.set(ci, n)))
    Group(nm.group + " " + c.name) {
        OutlinedTextField(c.name, { upC(c.copy(name = it.take(12))) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Назва")) })
        SwitchRow(tr("Свої дні"), c.days != null, tr("Вимкнено — як у всьому розкладі (%1)", daysLabel(d.days))) { v -> upC(c.copy(days = if (v) d.days else null)) }
        val cd = c.days   // з іншого модуля: розумне приведення не працює
        if (cd != null) DayChips(cd) { day ->
            val n = if (day in cd) cd - day else cd + day
            if (n.isNotEmpty()) upC(c.copy(days = n.toSortedSet()))
        }
        TextButton({ deleting = ci }) { Text(tr("Видалити: %1", c.name), color = MaterialTheme.colorScheme.error) }
    }
    val used = remember(d.classes) { (COMMON_SUBJECTS + d.classes.flatMap { it.lessons.values.flatten() }).filter { it.isNotBlank() }.distinct().sorted() }
    (c.days ?: d.days).sorted().forEach { day ->
        Group(DAY_NAMES[day]) {
            val bells = d.bellsFor(day)
            val list = c.lessons[day] ?: emptyList()
            val rows = maxOf(bells.size, list.size)
            for (i in 0 until rows) {
                val b = bells.getOrNull(i)
                LessonField(i, b?.let { "${it.start}–${it.end}" } ?: tr("без часу"), list.getOrElse(i) { "" }, used) { v ->
                    val n = (list + List(maxOf(0, i + 1 - list.size)) { "" }).set(i, v.take(40))
                    upC(c.copy(lessons = c.lessons + (day to n.dropLastWhile { it.isBlank() })))
                }
            }
            if (rows == 0) Hint(tr("Цього дня немає часу — додайте його на вкладці «%1».", tr("Дні й %1", nm.times.lowercase())))
        }
    }
    val del = deleting
    if (del != null) AlertDialog(
        onDismissRequest = { deleting = null },
        text = { Text(tr("Видалити «%1» з усіма подіями?", d.classes.getOrNull(del)?.name)) },
        confirmButton = { TextButton({ set(d.copy(classes = d.classes.drop1(del))); ci = 0; deleting = null }) { Text(tr("Видалити"), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ deleting = null }) { Text(tr("Скасувати")) } },
    )
}

@Composable
private fun LessonField(i: Int, time: String, v: String, suggestions: List<String>, set: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${i + 1}", Modifier.width(22.dp), fontWeight = FontWeight.Bold)
        Box(Modifier.weight(1f)) {
            OutlinedTextField(v, set, Modifier.fillMaxWidth(), singleLine = true, label = { Text(time) },
                trailingIcon = { IconButton({ open = true }) { Icon(Icons.Filled.ArrowDropDown, tr("Підказки")) } })
            DropdownMenu(open, { open = false }) {
                DropdownMenuItem({ Text(tr("— вікно —")) }, { set(""); open = false })
                val q = v.trim().lowercase()
                suggestions.filter { q.isEmpty() || it.lowercase().contains(q) }.take(40).forEach { sub ->
                    DropdownMenuItem({ Text(sub) }, { set(sub); open = false })
                }
            }
        }
    }
}

@Composable
private fun PeriodList(title: String, list: List<Period>, set: (List<Period>) -> Unit) {
    Group(title) {
        list.forEachIndexed { i, p ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(p.name, { set(list.set(i, p.copy(name = it.take(40)))) }, Modifier.weight(1f), singleLine = true, label = { Text(tr("Назва")) })
                    IconButton({ set(list.drop1(i)) }) { Icon(Icons.Filled.Close, tr("Прибрати")) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DateField(tr("З"), p.from, Modifier.weight(1f)) { set(list.set(i, p.copy(from = it))) }
                    DateField(tr("По"), p.to, Modifier.weight(1f)) { set(list.set(i, p.copy(to = it))) }
                }
            }
        }
        OutlinedButton({ set(list + Period("", "", "")) }) { Icon(Icons.Filled.Add, null); Text(tr("Додати")) }
    }
}

@Composable
private fun DateField(label: String, v: String, modifier: Modifier, set: (String) -> Unit) {
    var t by remember(v) { mutableStateOf(toUi(v)) }
    OutlinedTextField(t, { x -> t = x.filter { it.isDigit() || it == '.' }.take(10); set(fromUi(t)) }, modifier, singleLine = true,
        label = { Text(label) }, placeholder = { Text(tr("ДД.ММ.РРРР")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
}

@Composable
private fun Calendar(d: Schedule, set: (Schedule) -> Unit) {
    Group(tr("Рік")) {
        OutlinedTextField(d.year, { set(d.copy(year = it.take(60))) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Підпис, напр. 2026–2027 або «Сезон 2027»")) })
        Hint(tr("Без періодів робочим вважається кожен вибраний день тижня, крім вихідних."))
    }
    PeriodList(tr("Періоди (сезони, етапи…)"), d.terms) { set(d.copy(terms = it)) }
    PeriodList(tr("Вихідні (відпустки, свята…)"), d.holidays) { set(d.copy(holidays = it)) }
}

private fun clsOf(s: String) = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }

@Composable
private fun Tables(d: Schedule, set: (Schedule) -> Unit) {
    val nm = d.names
    Hint(tr("Необов’язково. Кілька в рядку пишіть через кому («7-А, 7-Б») або проміжком («10–11») — ваш рядок підсвічується сам."))
    Group(tr("Харчування")) {
        d.meals.forEachIndexed { i, m ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(m.who, { set(d.copy(meals = d.meals.set(i, m.copy(who = it.take(40), cls = clsOf(it))))) }, Modifier.weight(2f), singleLine = true, label = { Text(nm.groups) })
                TimeField(m.time, Modifier.weight(1f)) { set(d.copy(meals = d.meals.set(i, m.copy(time = it)))) }
                IconButton({ set(d.copy(meals = d.meals.drop1(i))) }) { Icon(Icons.Filled.Close, tr("Прибрати")) }
            }
        }
        OutlinedButton({ set(d.copy(meals = d.meals + Meal("", ""))) }) { Icon(Icons.Filled.Add, null); Text(tr("Додати рядок")) }
    }
    Group(tr("Евакуація")) {
        d.evacuation.forEachIndexed { fi, f ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(f.floor, { set(d.copy(evacuation = d.evacuation.set(fi, f.copy(floor = it.take(40))))) }, Modifier.weight(1f), singleLine = true, label = { Text(tr("Поверх / корпус")) })
                IconButton({ set(d.copy(evacuation = d.evacuation.drop1(fi))) }) { Icon(Icons.Filled.Close, tr("Прибрати поверх")) }
            }
            f.rows.forEachIndexed { ri, r ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(r.who, { v -> set(d.copy(evacuation = d.evacuation.set(fi, f.copy(rows = f.rows.set(ri, r.copy(who = v.take(40), cls = clsOf(v))))))) }, Modifier.weight(1f), singleLine = true, label = { Text(tr("Хто")) })
                    OutlinedTextField(r.route, { v -> set(d.copy(evacuation = d.evacuation.set(fi, f.copy(rows = f.rows.set(ri, r.copy(route = v.take(80))))))) }, Modifier.weight(1.4f), singleLine = true, label = { Text(tr("Маршрут")) })
                    IconButton({ set(d.copy(evacuation = d.evacuation.set(fi, f.copy(rows = f.rows.drop1(ri))))) }) { Icon(Icons.Filled.Close, tr("Прибрати")) }
                }
            }
            TextButton({ set(d.copy(evacuation = d.evacuation.set(fi, f.copy(rows = f.rows + EvacRow("", ""))))) }) { Text(tr("+ рядок")) }
        }
        OutlinedButton({ set(d.copy(evacuation = d.evacuation + EvacFloor("", listOf(EvacRow("", ""))))) }) { Icon(Icons.Filled.Add, null); Text(tr("Додати поверх")) }
    }
    Group(tr("Чергування")) {
        (d.days + d.classes.flatMap { it.days ?: emptySet() }).sorted().forEach { day ->
            val dd = d.duty.firstOrNull { it.day == day }
            Text(DAY_NAMES[day], fontWeight = FontWeight.SemiBold)
            fun setItems(items: List<DutyItem>) {
                val others = d.duty.filter { it.day != day }
                set(d.copy(duty = (if (items.isEmpty()) others else others + DutyDay(day, items)).sortedBy { it.day }))
            }
            (dd?.items ?: emptyList()).forEachIndexed { i, it0 ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(it0.cls, { v -> setItems(dd!!.items.set(i, it0.copy(cls = v.take(12)))) }, Modifier.weight(1f), singleLine = true, label = { Text(nm.group) })
                    OutlinedTextField(it0.where, { v -> setItems(dd!!.items.set(i, it0.copy(where = v.take(60)))) }, Modifier.weight(1.6f), singleLine = true, label = { Text(tr("Де")) })
                    IconButton({ setItems(dd!!.items.drop1(i)) }) { Icon(Icons.Filled.Close, tr("Прибрати")) }
                }
            }
            TextButton({ setItems((dd?.items ?: emptyList()) + DutyItem("", "")) }) { Text("+ " + nm.group.lowercase()) }
        }
    }
}
