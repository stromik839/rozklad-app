package rozklad.app.o.ui.settings

import rozklad.app.o.core.tr

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import rozklad.app.o.ui.LocalNav
import rozklad.app.o.ui.Screen
import rozklad.app.o.ui.components.Hint

/**
 * Пошук, який прощає описки: «шпалиры», «віджит», «пароль» без однієї літери — усе одно знайде.
 * Кожне слово запиту має збігтися з якимось словом тексту (або його початком) з точністю до 1–2 літер.
 * Повертає 0, якщо не підходить; що більше — то краще.
 */
fun fuzzyScore(query: String, text: String): Int {
    val q = norm(query).split(' ').filter { it.isNotEmpty() }
    if (q.isEmpty()) return 0
    val words = norm(text).split(' ').filter { it.isNotEmpty() }
    var total = 0
    for (t in q) {
        var best = 0
        for (w in words) {
            val sc = when {
                w == t -> 10
                w.startsWith(t) -> 8
                w.contains(t) && t.length >= 3 -> 6
                else -> {
                    val allowed = when { t.length <= 3 -> 0; t.length <= 6 -> 1; else -> 2 }
                    if (allowed == 0) 0
                    else {
                        // ціле слово з опискою важить більше, ніж схожий початок довшого слова
                        val whole = dist(t, w)
                        val head = if (w.length > t.length) dist(t, w.substring(0, t.length)) else 99
                        when {
                            whole <= allowed -> 5 - whole
                            head <= allowed -> 3 - head
                            else -> 0
                        }
                    }
                }
            }
            if (sc > best) best = sc
        }
        if (best == 0) return 0
        total += best
    }
    return total
}

/** Нижній регістр, без розділових знаків; схожі українські й російські літери — однаково (і → и, є → е …). */
private fun norm(s: String): String = buildString {
    for (c in s.lowercase()) append(
        when (c) {
            'ё', 'є', 'э' -> 'е'; 'ї', 'і', 'ы' -> 'и'; 'ґ' -> 'г'; 'й' -> 'и'
            '’', '\'', 'ʼ', 'ъ', 'ь' -> continue
            in 'a'..'z', in 'а'..'я', in '0'..'9' -> c
            else -> ' '
        },
    )
}

/** Відстань Дамерау–Левенштейна: скільки літер замінити, додати, прибрати чи переставити. */
private fun dist(a: String, b: String): Int {
    val d = Array(a.length + 1) { IntArray(b.length + 1) }
    for (i in 0..a.length) d[i][0] = i
    for (j in 0..b.length) d[0][j] = j
    for (i in 1..a.length) for (j in 1..b.length) {
        val c = if (a[i - 1] == b[j - 1]) 0 else 1
        d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + c)
        if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
    }
    return d[a.length][b.length]
}

/** Питання, відповідь і, якщо це місце в застосунку, — кнопка туди. */
class HelpItem(val question: String, val answer: String, val go: Screen? = null)

private fun helpItems() = listOf(
    HelpItem(tr("Як отримати розклад від іншої людини?"),
        tr("Налаштування → Розклад → Отримати: скануйте QR-код, вставте код текстом або відкрийте файл. Перед прийняттям видно, що саме прийде, і можна вибрати лише потрібні частини."), Screen.Receive),
    HelpItem(tr("Як поділитися своїм розкладом?"),
        tr("Налаштування → Розклад → Поділитися: QR-код, код текстом або файл. Можна віддати все або лише частини (наприклад, тільки час), для всіх чи для однієї групи."), Screen.Share),
    HelpItem(tr("Як змінити події, час чи дні?"),
        tr("Налаштування → Розклад → Змінити. Там дні тижня, час (можна свій на кожен день), події для кожної групи, календар і свої таблиці."), Screen.Editor()),
    HelpItem(tr("Як тримати кілька розкладів і перемикатися між ними?"),
        tr("Кожен отриманий чи складений розклад зберігається в Налаштування → Розклад → «Мої розклади». Торкніться потрібного — він стане головним. Якщо розкладів кілька, перемкнутися можна й торкнувшись назви вгорі головного екрана."), Screen.ScheduleInfo),
    HelpItem(tr("Як вибрати свою групу?"),
        tr("Якщо в розкладі кілька груп (класів, команд, змін…), натисніть кнопку з назвою групи вгорі головного екрана або виберіть її в Налаштування → Розклад. Ваші рядки підсвічуються, а віджет показує саме ваш розклад."), Screen.ScheduleInfo),
    HelpItem(tr("Як додати нотатку, чек-лист, відлік чи фото?"),
        tr("Кнопка «+» вгорі головного екрана. Новий блок з’явиться на головному екрані; його можна пересунути, сховати чи налаштувати в Налаштування → Головний екран."), Screen.Blocks),
    HelpItem(tr("Як поставити своє фото на фон?"),
        tr("Налаштування → Вигляд → Шпалери. Там же затемнення фото, прозорість таблиць і розмиття під ними."), Screen.Wallpaper),
    HelpItem(tr("Як зберегти кілька виглядів і перемикатися між ними?"),
        tr("Налаштуйте вигляд (шпалери, кольори, блоки, сторінки чи список) і в Налаштування → Вигляд → Стилі натисніть «Зберегти поточний вигляд як стиль». Потім стиль вмикається одним дотиком. Нотатки, чек-листи й фото від стилю не залежать."), Screen.Appearance),
    HelpItem(tr("Як гортати сторінки вбік, а не одним списком?"),
        tr("Налаштування → Головний екран → «Сторінками». Там же ефект перегортання і «Блоки посередині сторінки»."), Screen.Blocks),
    HelpItem(tr("Що за смуга в картці «Сьогодні»?"),
        tr("Це весь день: кожна подія — відрізок за своїм часом, проміжки — вільний час. Минулі приглушені, теперішня заповнюється, наступна обведена, а тонка риска — зараз. Вимикається в Налаштування → Головний екран."), Screen.Blocks),
    HelpItem(tr("Як додати віджет на робочий стіл?"),
        tr("Затисніть порожнє місце на робочому столі → Віджети → «Розклад». Віджет один, а показує більше чи менше залежно від розміру. Кольори й вміст — у Налаштування → Віджет."), Screen.WidgetSettings),
    HelpItem(tr("Як захистити застосунок PIN-кодом чи відбитком?"),
        tr("Налаштування → Захист. Можна вибрати, коли блокувати: одразу, через хвилину, через 5 хвилин чи лише після перезапуску."), Screen.Protection),
    HelpItem(tr("Забув PIN-код — що робити?"),
        tr("На екрані замка натисніть «Забули PIN-код?». Відкрити без нього не можна, тож застосунок почне наново: розклад, налаштування й фото з цього телефона видаляться. Розклад потім можна отримати знову за QR-кодом чи файлом.")),
    HelpItem(tr("Чи потрібен інтернет і чи надсилаються кудись мої дані?"),
        tr("Ні. Усе зберігається лише в телефоні. Інтернет потрібен тільки блоку «Конвертер валют», щоб узяти курси. Розклад іде до інших лише тоді, коли ви самі ним ділитеся.")),
    HelpItem(tr("Що означає «Без підпису» чи «інший автор» при отриманні?"),
        tr("Кожен розклад підписує ключ автора. Якщо оновлення прийшло від того самого автора — усе гаразд. «Інший автор» чи «Без підпису» — перевірте, від кого розклад, перш ніж приймати: так видно підробку."), Screen.ScheduleInfo),
    HelpItem(tr("Щось не працює чи застосунок закрився — що робити?"),
        tr("Налаштування → Про застосунок → «Надіслати журнал» і надішліть файл автору, наприклад у Telegram. У журналі лише технічні дані (модель телефона, версія Android, де сталася помилка) — без вашого розкладу й нотаток."), Screen.About),
    HelpItem(tr("Як подивитися, як усе виглядатиме під час події?"),
        tr("Налаштування → Про застосунок → Перевірка: «Уявний час». Виберіть день і годину — застосунок і віджет поводитимуться так, ніби зараз саме тоді."), Screen.About),
)

@Composable
private fun HelpCard(item: HelpItem) {
    val nav = LocalNav.current
    var open by rememberSaveable(item.question) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().animateContentSize(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.clickable { open = !open }.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.question, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
            }
            if (open) {
                Text(item.answer, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                item.go?.let { s -> Button({ nav.push(s) }) { Text(tr("Відкрити")) } }
            }
        }
    }
}

/** «Питання й відповіді» (кнопка «?» у налаштуваннях): пошук по питаннях, кожне з кнопкою «Відкрити». */
@Composable
fun HelpScreen() {
    var query by rememberSaveable { mutableStateOf("") }
    val items = remember { helpItems() }
    Page(tr("Питання й відповіді")) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text(tr("Що шукаєте? Наприклад: фон, віджет, пароль")) }, leadingIcon = { Icon(Icons.Filled.Search, null) })
        val shown = if (query.isBlank()) items
        else items.map { it to fuzzyScore(query, it.question + " " + it.answer) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
        if (shown.isEmpty()) Hint(tr("Нічого не знайдено. Спробуйте інше слово."))
        shown.forEach { HelpCard(it) }
    }
}
