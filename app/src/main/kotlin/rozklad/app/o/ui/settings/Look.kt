package rozklad.app.o.ui.settings

import rozklad.app.o.core.tr
import rozklad.app.o.core.FxMath

import androidx.compose.foundation.layout.padding
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import rozklad.app.o.RozkladApp
import rozklad.app.o.data.BlockKind
import rozklad.app.o.data.FxPair
import rozklad.app.o.data.HomeBlock
import rozklad.app.o.data.PhotoItem
import rozklad.app.o.data.defaultBlocks
import rozklad.app.o.ui.LocalNav
import rozklad.app.o.ui.Screen
import rozklad.app.o.ui.components.ColorSetting
import rozklad.app.o.ui.components.FoldGroup
import rozklad.app.o.ui.components.Group
import rozklad.app.o.ui.components.Hint
import rozklad.app.o.ui.components.NavRow
import rozklad.app.o.ui.components.RadioRow
import rozklad.app.o.ui.components.SliderRow
import rozklad.app.o.ui.components.SwitchRow
import rozklad.app.o.ui.home.CURRENCIES
import rozklad.app.o.widget.ScheduleWidget
import rozklad.app.o.widget.WidgetUpdater
import java.io.File

/** Фото з галереї → копія в теці застосунку (зменшена до [maxSide]). */
fun copyPhoto(context: Context, uri: Uri, prefix: String, maxSide: Int = 2048): File? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
    val bmp = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return@runCatching null
    val f = RozkladApp.store.newPhotoFile(prefix)
    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    f
}.getOrNull()

@Composable
fun WallpaperScreen() {
    val context = LocalContext.current
    val st by RozkladApp.store.settings.collectAsState()
    val w = st.wallpaper
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val f = copyPhoto(context, uri, "wallpaper")
            if (f == null) Toast.makeText(context, tr("Не вдалося відкрити фото"), Toast.LENGTH_SHORT).show()
            else { up { it.copy(wallpaper = it.wallpaper.copy(file = f.absolutePath, cx = 0.5, cy = 0.5, zoom = 1.0)) }; RozkladApp.store.cleanupPhotos() }
        }
    }
    Page(tr("Шпалери"), preview = { rozklad.app.o.ui.home.HomePreview(st) }) {
        Group(tr("Фото")) {
            val bmp = remember(w.file) { w.file?.let { runCatching { BitmapFactory.decodeFile(it, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() }.getOrNull() } }
            if (bmp != null) Image(bmp, null, Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ rozklad.app.o.data.AppLock.goingAway(); pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text(if (w.file == null) tr("Вибрати фото") else tr("Інше фото")) }
                if (w.file != null) OutlinedButton({ up { it.copy(wallpaper = it.wallpaper.copy(file = null)) }; RozkladApp.store.cleanupPhotos() }) { Text(tr("Прибрати")) }
            }
            Hint(tr("Фото копіюється в застосунок і нікуди не надсилається (лише якщо ви самі поділитеся шпалерами файлом)."))
        }
        if (w.file != null) {
            FoldGroup(tr("Положення"), "%.1f× · %.0f%% · %.0f%%".format(w.zoom, w.cx * 100, w.cy * 100)) {
                SliderRow(tr("Масштаб"), w.zoom.toFloat(), 1f..4f, { "%.1f×".format(it) }) { v -> up { it.copy(wallpaper = it.wallpaper.copy(zoom = v.toDouble())) } }
                SliderRow(tr("По горизонталі"), w.cx.toFloat(), 0f..1f, { "%.0f%%".format(it * 100) }) { v -> up { it.copy(wallpaper = it.wallpaper.copy(cx = v.toDouble())) } }
                SliderRow(tr("По вертикалі"), w.cy.toFloat(), 0f..1f, { "%.0f%%".format(it * 100) }) { v -> up { it.copy(wallpaper = it.wallpaper.copy(cy = v.toDouble())) } }
            }
            Group(tr("Як виглядає")) {
                SliderRow(tr("Затемнення"), w.dim.toFloat(), 0f..90f, { "${it.toInt()}%" }) { v -> up { it.copy(wallpaper = it.wallpaper.copy(dim = v.toInt())) } }
                SliderRow(tr("Прозорість таблиць"), w.clear.toFloat(), 0f..100f, { "${it.toInt()}%" }) { v -> up { it.copy(wallpaper = it.wallpaper.copy(clear = v.toInt())) } }
                SliderRow(tr("Розмиття під таблицями"), w.blur.toFloat(), 0f..100f, { "${it.toInt()}%" }) { v -> up { it.copy(wallpaper = it.wallpaper.copy(blur = v.toInt())) } }
                Hint(tr("Розмиття працює на Android 12 і новіших."))
            }
        }
    }
}

private fun moveBlock(list: List<HomeBlock>, i: Int, d: Int): List<HomeBlock> {
    val j = i + d
    if (j !in list.indices) return list
    val m = list.toMutableList()
    val t = m[i]; m[i] = m[j]; m[j] = t
    return m
}

@Composable
fun BlocksScreen() {
    val nav = LocalNav.current
    val st by RozkladApp.store.settings.collectAsState()
    var confirmReset by remember { mutableStateOf(false) }
    val sch by RozkladApp.store.schedule.collectAsState()
    // у списку блоків мають бути картка «Зараз» і блоки всіх своїх таблиць — щоб їх можна було пересувати й налаштовувати
    androidx.compose.runtime.LaunchedEffect(sch?.tables, st.blocks.size) {
        up { cur ->
            var list = cur.blocks
            if (list.none { it.blockKind == BlockKind.STATUS }) list = listOf(HomeBlock("status", BlockKind.STATUS.name)) + list
            val tables = sch?.tables ?: emptyList()
            val have = list.filter { it.blockKind == BlockKind.TABLE }.map { it.tableId }.toSet()
            list = list + tables.filter { it.id !in have }.map { HomeBlock("t_" + it.id, BlockKind.TABLE.name, tableId = it.id) }
            list = list.filter { it.blockKind != BlockKind.TABLE || tables.any { t -> t.id == it.tableId } }
            if (list == cur.blocks) cur else cur.copy(blocks = list)
        }
    }
    fun label(b: HomeBlock): String = b.title.ifEmpty {
        when (b.blockKind) {
            BlockKind.TABLE -> sch?.tables?.firstOrNull { it.id == b.tableId }?.title?.ifEmpty { null } ?: tr("Своя таблиця")
            BlockKind.BELLS -> sch?.names?.times ?: b.blockKind.title
            BlockKind.LESSONS -> sch?.names?.slots ?: b.blockKind.title
            else -> b.blockKind.title
        }
    } + when (b.span.coerceIn(1, 4)) { 4 -> ""; 3 -> " · ¾"; 2 -> " · ½"; else -> " · ¼" }
    Page(tr("Головний екран")) {
        Group(tr("Вигляд розкладу")) {
            RadioRow(tr("Списком — усе вниз"), st.layout, "list") { v -> up { it.copy(layout = v) } }
            RadioRow(tr("Сторінками — кожен блок на своїй сторінці, гортати вбік"), st.layout, "pages") { v -> up { it.copy(layout = v) } }
            if (st.layout == "pages") SwitchRow(tr("Блоки посередині сторінки"), st.pageAlign == "center",
                tr("Коротка сторінка стоїть по центру між шапкою й повзунками, а не вгорі")) { v -> up { it.copy(pageAlign = if (v) "center" else "top") } }
            SwitchRow(tr("Смуга дня"), st.dayBar, tr("У картці «Сьогодні»: події відрізками за часом і де ви зараз")) { v -> up { it.copy(dayBar = v) } }
        }
        if (st.layout == "pages") FoldGroup(tr("Ефект перегортання"), rozklad.app.o.data.PAGE_EFFECTS.firstOrNull { it.first == st.pageEffect }?.second ?: "") {
            rozklad.app.o.ui.home.PageEffectDemo(st.pageEffect)
            rozklad.app.o.data.PAGE_EFFECTS.forEach { (id, title) -> RadioRow(title, st.pageEffect, id) { v -> up { it.copy(pageEffect = v) } } }
            Hint(tr("Гортати пальцем вбік або повзунком сторінок унизу; під ним — повзунок днів."))
        }
        run {
            val ctx = LocalContext.current
            val levels = listOf(0 to tr("Без вібрації"), 1 to tr("Легка вібрація"), 2 to tr("Середня"), 3 to tr("Сильна"))
            FoldGroup(tr("Вібрація перемикача днів"), levels.firstOrNull { it.first == st.haptic }?.second ?: "") {
                levels.forEach { (lv, t) -> RadioRow(t, st.haptic, lv) { v -> up { it.copy(haptic = v) }; rozklad.app.o.data.Haptics.tick(ctx, v) } }
                Hint(tr("Натиснути на день — підсвітка плавно переїжджає до нього. Притиснути й вести пальцем — «тік» на кожному дні, через який проходиш."))
            }
        }
        Hint(tr("Блоки йдуть згори вниз у такому порядку. Стрілки — пересунути, око — сховати, ⚙ — вигляд блоку. ") +
            tr("Вужчі блоки (½, ¼ — у ⚙) стають поруч в один ряд; у режимі сторінок такий ряд — одна сторінка."))
        Group(tr("Блоки")) {
            st.blocks.forEachIndexed { i, b ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(label(b), Modifier.weight(1f),
                        color = if (b.hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium)
                    IconButton({ up { it.copy(blocks = moveBlock(it.blocks, i, -1)) } }, enabled = i > 0) { Icon(Icons.Filled.ArrowUpward, tr("Вище")) }
                    IconButton({ up { it.copy(blocks = moveBlock(it.blocks, i, 1)) } }, enabled = i < st.blocks.lastIndex) { Icon(Icons.Filled.ArrowDownward, tr("Нижче")) }
                    if (!b.blockKind.custom) IconButton({ up { s -> s.copy(blocks = s.blocks.map { if (it.id == b.id) it.copy(hidden = !it.hidden) else it }) } }) {
                        Icon(if (b.hidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (b.hidden) tr("Показати") else tr("Сховати"))
                    }
                    IconButton({ nav.push(Screen.BlockEdit(b.id)) }) { Icon(Icons.Filled.Tune, tr("Налаштувати")) }
                }
            }
        }
        Group(tr("Додати блок")) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton({ val id = "photos_" + System.currentTimeMillis(); up { it.copy(blocks = it.blocks + HomeBlock(id, BlockKind.PHOTOS.name)) }; nav.push(Screen.BlockEdit(id)) }) { Text(tr("Фото")) }
                OutlinedButton({ val id = "fx_" + System.currentTimeMillis(); up { it.copy(blocks = it.blocks + HomeBlock(id, BlockKind.FX.name)) }; nav.push(Screen.BlockEdit(id)) }) { Text(tr("Конвертер валют")) }
                OutlinedButton({ val id = "text_" + System.currentTimeMillis(); up { it.copy(blocks = it.blocks + HomeBlock(id, BlockKind.TEXT.name)) }; nav.push(Screen.BlockEdit(id)) }) { Text(tr("Нотатка")) }
                OutlinedButton({ val id = "check_" + System.currentTimeMillis(); up { it.copy(blocks = it.blocks + HomeBlock(id, BlockKind.CHECK.name, checks = listOf(rozklad.app.o.data.CheckItem("")))) }; nav.push(Screen.BlockEdit(id)) }) { Text(tr("Чек-лист")) }
                OutlinedButton({ val id = "count_" + System.currentTimeMillis(); up { it.copy(blocks = it.blocks + HomeBlock(id, BlockKind.COUNTDOWN.name)) }; nav.push(Screen.BlockEdit(id)) }) { Text(tr("Відлік")) }
            }
            Hint(tr("Свою таблицю додають у «Змінити розклад» → «Свої таблиці»: вона сама з’являється тут окремим блоком."))
        }
        TextButton({ confirmReset = true }) { Text(tr("Повернути все як було"), color = MaterialTheme.colorScheme.error) }
    }
    if (confirmReset) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmReset = false },
        text = { Text(tr("Повернути початковий вигляд? Свої блоки і їхні фото видаляться.")) },
        confirmButton = { TextButton({ up { it.copy(blocks = defaultBlocks()) }; RozkladApp.store.cleanupPhotos(); confirmReset = false }) { Text(tr("Повернути")) } },
        dismissButton = { TextButton({ confirmReset = false }) { Text(tr("Скасувати")) } },
    )
}

private fun upBlock(id: String, f: (HomeBlock) -> HomeBlock) = up { s -> s.copy(blocks = s.blocks.map { if (it.id == id) f(it) else it }) }

/** Валюта пари: кнопка з кодом; дотик — список усіх валют (спершу звичайні, потім криптовалюти). */
@Composable
private fun CurrencyPicker(code: String, what: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        OutlinedButton({ open = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = 6.dp)) {
            Text(code)
            Icon(Icons.Filled.ArrowDropDown, what)
        }
        androidx.compose.material3.DropdownMenu(open, { open = false }) {
            CURRENCIES.forEach { c ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(c, fontWeight = if (c == code) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { open = false; onPick(c) },
                )
            }
        }
    }
}

@Composable
fun BlockEditScreen(id: String) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val st by RozkladApp.store.settings.collectAsState()
    val b = st.blocks.firstOrNull { it.id == id }
    if (b == null) {
        androidx.compose.runtime.LaunchedEffect(id) { nav.back() }
        return
    }
    var photo by remember { mutableStateOf<Int?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(12)) { uris ->
        val files = uris.mapNotNull { copyPhoto(context, it, "block", 1600) }
        if (files.isNotEmpty()) upBlock(id) { it.copy(photos = it.photos + files.map { f -> PhotoItem(f.absolutePath) }) }
    }
    val showPreview = b.blockKind != BlockKind.PHOTOS && b.blockKind != BlockKind.FX
    val sch = RozkladApp.store.schedule.collectAsState().value
    val name = b.title.ifEmpty {
        when (b.blockKind) {
            BlockKind.TABLE -> sch?.tables?.firstOrNull { it.id == b.tableId }?.title?.ifEmpty { null } ?: b.blockKind.title
            BlockKind.BELLS -> sch?.names?.times ?: b.blockKind.title
            BlockKind.LESSONS -> sch?.names?.slots ?: b.blockKind.title
            else -> b.blockKind.title
        }
    }
    Page(name, preview = if (showPreview) ({ rozklad.app.o.ui.home.HomePreview(st, b) }) else null) {
        if (b.blockKind == BlockKind.PHOTOS) {
            Group(tr("Фото")) {
                OutlinedTextField(b.title, { t -> upBlock(id) { it.copy(title = t.take(40)) } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Назва (можна без назви)")) })
                Button({ rozklad.app.o.data.AppLock.goingAway(); pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text(tr("Додати фото")) }
                b.photos.forEachIndexed { i, p ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val bmp = remember(p.file) { runCatching { BitmapFactory.decodeFile(p.file, BitmapFactory.Options().apply { inSampleSize = 8 })?.asImageBitmap() }.getOrNull() }
                        if (bmp != null) Image(bmp, null, Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                        Spacer(Modifier.width(10.dp))
                        Text(tr("Фото %1 · %2×%3", i + 1, p.w, p.h), Modifier.weight(1f))
                        IconButton({ upBlock(id) { it.copy(photos = movePhoto(it.photos, i, -1)) } }, enabled = i > 0) { Icon(Icons.Filled.ArrowUpward, tr("Вище")) }
                        IconButton({ upBlock(id) { it.copy(photos = movePhoto(it.photos, i, 1)) } }, enabled = i < b.photos.lastIndex) { Icon(Icons.Filled.ArrowDownward, tr("Нижче")) }
                        IconButton({ photo = if (photo == i) null else i }) { Icon(Icons.Filled.Tune, tr("Налаштувати фото")) }
                    }
                    if (photo == i) PhotoEditor(id, i, p)
                }
            }
            Group(tr("Сітка")) {
                Text(tr("Стовпців у сітці"))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..4).forEach { n -> FilterChip(b.columns == n, { upBlock(id) { it.copy(columns = n) } }, label = { Text("$n") }) }
                }
                Hint(tr("Кожне фото займає стільки клітинок, скільки задано в ньому (⚙): так поруч стають великі й малі фото."))
                SliderRow(tr("Висота клітинки"), b.cellHeight.toFloat(), 60f..400f, { "${it.toInt()} dp" }) { v -> upBlock(id) { it.copy(cellHeight = v.toInt()) } }
                SliderRow(tr("Відступи"), b.gap.toFloat(), 0f..24f, { "${it.toInt()} dp" }) { v -> upBlock(id) { it.copy(gap = v.toInt()) } }
                SliderRow(tr("Ширина блоку"), b.width.toFloat(), 30f..100f, { "${it.toInt()}%" }) { v -> upBlock(id) { it.copy(width = v.toInt()) } }
                SwitchRow(tr("Рамка навколо фото"), b.frame) { v -> upBlock(id) { it.copy(frame = v) } }
            }
        }
        if (b.blockKind == BlockKind.FX) {
            Group(tr("Конвертер валют")) {
                OutlinedTextField(b.title, { t -> upBlock(id) { it.copy(title = t.take(40)) } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Назва (можна без назви)")) })
                // до трьох пар, у кожної свої валюти
                val pairs = b.pairs
                pairs.forEachIndexed { i, p ->
                    fun set(np: FxPair) = upBlock(id) { it.withPairs(it.pairs.mapIndexed { j, x -> if (j == i) np else x }) }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Пара %1", i + 1), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                        if (pairs.size > 1) IconButton({ upBlock(id) { it.withPairs(it.pairs.filterIndexed { j, _ -> j != i }) } }) {
                            Icon(Icons.Filled.Delete, tr("Прибрати пару"))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CurrencyPicker(p.from, tr("З валюти")) { c -> set(p.copy(from = c)) }
                        IconButton({ set(FxPair(p.to, p.from)) }) { Icon(Icons.Filled.SwapHoriz, tr("Поміняти місцями")) }
                        CurrencyPicker(p.to, tr("У валюту")) { c -> set(p.copy(to = c)) }
                    }
                }
                if (pairs.size < FxMath.MAX_PAIRS) OutlinedButton({
                    upBlock(id) { blk ->
                        val n = FxMath.nextPair(blk.pairs.map { it.from to it.to }, CURRENCIES)
                        blk.withPairs(blk.pairs + FxPair(n.first, n.second))
                    }
                }) {
                    Icon(Icons.Filled.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Додати пару валют"))
                }
                Hint(tr("До трьох пар в одному блоці. Суму можна писати в будь-яке з двох полів — друге порахується саме."))
                Hint(tr("Курси: ExchangeRate-API і CoinGecko, оновлюються самі; без інтернету — останній збережений. Gram — колишній Toncoin."))
            }
        }
        if (b.blockKind == BlockKind.TEXT) Group(tr("Нотатка")) {
            OutlinedTextField(b.text, { t -> upBlock(id) { it.copy(text = t.take(4000)) } }, Modifier.fillMaxWidth(), minLines = 5, label = { Text(tr("Що написати")) })
        }
        if (b.blockKind == BlockKind.CHECK) Group(tr("Пункти")) {
            b.checks.forEachIndexed { i, c ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(c.done, { v -> upBlock(id) { it.copy(checks = it.checks.mapIndexed { j, x -> if (j == i) x.copy(done = v) else x }) } })
                    OutlinedTextField(c.text, { t -> upBlock(id) { it.copy(checks = it.checks.mapIndexed { j, x -> if (j == i) x.copy(text = t.take(200)) else x }) } },
                        Modifier.weight(1f), singleLine = true)
                    IconButton({ upBlock(id) { it.copy(checks = it.checks.filterIndexed { j, _ -> j != i }) } }) { Icon(Icons.Filled.Close, tr("Прибрати")) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ upBlock(id) { it.copy(checks = it.checks + rozklad.app.o.data.CheckItem("")) } }) { Icon(Icons.Filled.Add, null); Text(tr("Пункт")) }
                if (b.checks.any { it.done }) TextButton({ upBlock(id) { it.copy(checks = it.checks.map { x -> x.copy(done = false) }) } }) { Text(tr("Зняти всі галочки")) }
            }
            Hint(tr("На головному екрані пункт відмічається дотиком."))
        }
        if (b.blockKind == BlockKind.COUNTDOWN) Group(tr("До якої миті")) {
            val cur = runCatching { java.time.LocalDateTime.parse(b.target) }.getOrNull()
            var date by remember(id) { mutableStateOf(cur?.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")) ?: "") }
            var time by remember(id) { mutableStateOf(cur?.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) ?: "00:00") }
            fun apply() {
                val d = Regex("""(\d{1,2})\.(\d{1,2})\.(\d{4})""").matchEntire(date.trim())
                val t = Regex("""(\d{1,2}):(\d{2})""").matchEntire(time.trim())
                val v = runCatching {
                    java.time.LocalDateTime.of(d!!.groupValues[3].toInt(), d.groupValues[2].toInt(), d.groupValues[1].toInt(),
                        t?.groupValues?.get(1)?.toInt() ?: 0, t?.groupValues?.get(2)?.toInt() ?: 0)
                }.getOrNull()
                if (v != null) upBlock(id) { it.copy(target = v.toString()) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(date, { date = it.take(10); apply() }, Modifier.weight(1.4f), singleLine = true, label = { Text(tr("Дата")) }, placeholder = { Text("31.12.2026") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                OutlinedTextField(time, { time = it.take(5); apply() }, Modifier.weight(1f), singleLine = true, label = { Text(tr("Час")) }, placeholder = { Text("00:00") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
            }
            Hint(if (cur == null) tr("Напишіть дату як 31.12.2026 і час як 18:30.") else tr("Відлік до %1.", cur.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))))
        }
        Group(tr("Назва й розмір")) {
            if (b.blockKind != BlockKind.PHOTOS && b.blockKind != BlockKind.FX)
                OutlinedTextField(b.title, { t -> upBlock(id) { it.copy(title = t.take(40)) } }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(tr("Своя назва (порожньо — як заведено)")) })
            SwitchRow(tr("Без заголовка"), b.hideTitle) { v -> upBlock(id) { it.copy(hideTitle = v) } }
            Text(tr("Ширина в ряду"))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(4 to tr("Уся"), 3 to "¾", 2 to "½", 1 to "¼").forEach { (v, t) ->
                    FilterChip(b.span.coerceIn(1, 4) == v, { upBlock(id) { it.copy(span = v) } }, label = { Text(t) })
                }
            }
            Hint(tr("Сусідні вужчі блоки стають поруч: ½ + ½, ¾ + ¼, ¼ + ¼ + ½…"))
        }
        Group(tr("Кути")) {
            val c = b.style.corners
            SwitchRow(tr("Свої кути (кожен окремо)"), c != null) { v ->
                upBlock(id) { it.copy(style = it.style.copy(corners = if (v) List(4) { st.radius + st.radius / 4 } else null)) }
            }
            if (c != null && c.size == 4) {
                listOf(tr("Лівий верхній"), tr("Правий верхній"), tr("Правий нижній"), tr("Лівий нижній")).forEachIndexed { k, t ->
                    SliderRow(t, c[k].toFloat(), 0f..48f, { "${it.toInt()} dp" }) { v ->
                        upBlock(id) { it.copy(style = it.style.copy(corners = c.mapIndexed { j, x -> if (j == k) v.toInt() else x })) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton({ upBlock(id) { it.copy(style = it.style.copy(corners = List(4) { 0 })) } }) { Text(tr("Усі гострі")) }
                    TextButton({ upBlock(id) { it.copy(style = it.style.copy(corners = List(4) { c[0] })) } }) { Text(tr("Усі як перший")) }
                }
            }
        }
        Group(tr("Вигляд блоку")) {
            SliderRow(tr("Розмір тексту"), b.style.scale.toFloat(), 70f..150f, { "${it.toInt()}%" }) { v -> upBlock(id) { it.copy(style = it.style.copy(scale = v.toInt())) } }
            ColorSetting(tr("Колір фону"), b.style.bg) { c -> upBlock(id) { it.copy(style = it.style.copy(bg = c)) } }
            ColorSetting(tr("Колір тексту"), b.style.fg) { c -> upBlock(id) { it.copy(style = it.style.copy(fg = c)) } }
            SliderRow(tr("Непрозорість фону"), b.style.alpha.toFloat(), 0f..100f, { "${it.toInt()}%" }) { v -> upBlock(id) { it.copy(style = it.style.copy(alpha = v.toInt())) } }
        }
        if (b.blockKind.custom) TextButton({ upBlock(id) { it }; up { s -> s.copy(blocks = s.blocks.filter { it.id != id }) }; RozkladApp.store.cleanupPhotos(); nav.back() }) {
            Icon(Icons.Filled.Delete, null); Text(tr("Видалити блок"), color = MaterialTheme.colorScheme.error)
        }
    }
}

private fun movePhoto(list: List<PhotoItem>, i: Int, d: Int): List<PhotoItem> {
    val j = i + d
    if (j !in list.indices) return list
    val m = list.toMutableList(); val t = m[i]; m[i] = m[j]; m[j] = t
    return m
}

@Composable
private fun PhotoEditor(id: String, i: Int, p: PhotoItem) {
    fun upP(f: (PhotoItem) -> PhotoItem) = upBlock(id) { b -> b.copy(photos = b.photos.mapIndexed { k, x -> if (k == i) f(x) else x }) }
    SliderRow(tr("Ширина, клітинок"), p.w.toFloat(), 1f..4f, { "${it.toInt()}" }, steps = 2) { v -> upP { it.copy(w = v.toInt()) } }
    SliderRow(tr("Висота, клітинок"), p.h.toFloat(), 1f..4f, { "${it.toInt()}" }, steps = 2) { v -> upP { it.copy(h = v.toInt()) } }
    SliderRow(tr("Непрозорість"), p.alpha.toFloat(), 10f..100f, { "${it.toInt()}%" }) { v -> upP { it.copy(alpha = v.toInt()) } }
    SliderRow(tr("Розмиття"), p.blur.toFloat(), 0f..100f, { "${it.toInt()}%" }) { v -> upP { it.copy(blur = v.toInt()) } }
    SwitchRow(tr("Інверсія кольорів"), p.invert) { v -> upP { it.copy(invert = v) } }
    ColorSetting(tr("Накладання кольору"), p.tint) { c -> upP { it.copy(tint = c) } }
    if (p.tint != null) {
        SliderRow(tr("Сила накладання"), p.tintStrength.toFloat(), 0f..100f, { "${it.toInt()}%" }) { v -> upP { it.copy(tintStrength = v.toInt()) } }
        SwitchRow(tr("Відтінок: усе фото в цьому кольорі"), p.mono) { v -> upP { it.copy(mono = v) } }
    }
    TextButton({ upBlock(id) { b -> b.copy(photos = b.photos.filterIndexed { k, _ -> k != i }) }; RozkladApp.store.cleanupPhotos() }) {
        Text(tr("Прибрати це фото"), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
fun WidgetSettingsScreen() {
    val context = LocalContext.current
    val st by RozkladApp.store.settings.collectAsState()
    val w = st.widget
    fun upW(f: (rozklad.app.o.data.WidgetSettings) -> rozklad.app.o.data.WidgetSettings) {
        up { it.copy(widget = f(it.widget)) }
        WidgetUpdater.update(context)
    }
    Page(tr("Віджет")) {
        Group(tr("Віджет «Розклад»")) {
            Hint(tr("Один віджет будь-якого розміру — розтягніть його на робочому столі. Малий: що зараз і що далі з відліком. ") +
                tr("Середній: події на сьогодні з підсвіткою. Великий: події з часом і проміжками. Оновлюється на початку й у кінці кожної події."))
            Button({
                val mgr = AppWidgetManager.getInstance(context)
                val ok = mgr.isRequestPinAppWidgetSupported &&
                    mgr.requestPinAppWidget(ComponentName(context, ScheduleWidget::class.java), null, null)
                if (!ok) Toast.makeText(context, tr("Утримуйте палець на вільному місці робочого столу → Віджети → Розклад"), Toast.LENGTH_LONG).show()
            }) { Text(tr("Додати на робочий стіл")) }
        }
        Group(tr("Що показувати")) {
            RadioRow(tr("Само (за розміром)"), w.show, "auto") { v -> upW { it.copy(show = v) } }
            RadioRow(tr("Події"), w.show, "lessons") { v -> upW { it.copy(show = v) } }
            RadioRow(tr("Час і проміжки"), w.show, "bells") { v -> upW { it.copy(show = v) } }
            RadioRow(tr("Події й час"), w.show, "both") { v -> upW { it.copy(show = v) } }
        }
        Group(tr("Вигляд")) {
            ColorSetting(tr("Колір фону"), w.ownColor) { c -> upW { it.copy(ownColor = c) } }
            SliderRow(tr("Непрозорість фону"), w.alpha, 0f..1f, { "%.0f%%".format(it * 100) }) { v -> upW { it.copy(alpha = v) } }
            SliderRow(tr("Розмір тексту"), w.textScale, 0.7f..1.3f, { "%.0f%%".format(it * 100) }) { v -> upW { it.copy(textScale = v) } }
            SliderRow(tr("Заокруглення кутів"), w.radius.toFloat(), 0f..40f, { "${it.toInt()} dp" }) { v -> upW { it.copy(radius = v.toInt()) } }
            SwitchRow(tr("Великий віджет: наступний день у вільному місці"), w.extra == "next") { v -> upW { it.copy(extra = if (v) "next" else "none") } }
            SwitchRow(tr("Подія «зараз» кольором акценту"), w.accentNow) { v -> upW { it.copy(accentNow = v) } }
            SwitchRow(tr("Шпалери застосунку під віджетом"), w.photo, tr("Якщо шпалери вибрано")) { v -> upW { it.copy(photo = v) } }
            Hint(tr("Кольори віджета беруться з теми застосунку (тема, акцент); колір тексту підбирається сам."))
        }
    }
}
