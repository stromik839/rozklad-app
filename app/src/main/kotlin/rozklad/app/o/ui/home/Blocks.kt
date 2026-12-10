package rozklad.app.o.ui.home

import rozklad.app.o.core.tr
import rozklad.app.o.core.FxMath

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import rozklad.app.o.RozkladApp
import rozklad.app.o.data.HomeBlock
import rozklad.app.o.data.FxPair
import rozklad.app.o.data.PhotoItem
import rozklad.app.o.data.appJson
import rozklad.app.o.ui.theme.LocalLook
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Розміщення фото в сітці: кожне займає w×h клітинок, ставиться в перше вільне місце. */
data class Placed(val item: PhotoItem, val col: Int, val row: Int, val w: Int, val h: Int)

fun placePhotos(photos: List<PhotoItem>, columns: Int): Pair<List<Placed>, Int> {
    val cols = columns.coerceIn(1, 4)
    val taken = mutableListOf<BooleanArray>()
    fun free(r: Int, c: Int, w: Int, h: Int): Boolean {
        for (y in r until r + h) {
            while (taken.size <= y) taken.add(BooleanArray(cols))
            for (x in c until c + w) if (taken[y][x]) return false
        }
        return true
    }
    val out = mutableListOf<Placed>()
    for (p in photos) {
        val w = p.w.coerceIn(1, cols)
        val h = p.h.coerceIn(1, 4)
        var r = 0
        search@ while (true) {
            for (c in 0..cols - w) if (free(r, c, w, h)) {
                for (y in r until r + h) for (x in c until c + w) taken[y][x] = true
                out += Placed(p, c, r, w, h)
                break@search
            }
            r++
        }
    }
    return out to taken.size
}

@Composable
fun PhotoGrid(b: HomeBlock) {
    if (b.photos.isEmpty()) {
        Text(tr("Додайте фото: «Налаштування» → «Головний екран» → цей блок"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val look = LocalLook.current
    val (placed, rows) = remember(b.photos, b.columns) { placePhotos(b.photos, b.columns) }
    var widthPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    val gap = b.gap.dp
    val cellH = b.cellHeight.dp
    val cols = b.columns.coerceIn(1, 4)
    Box(
        Modifier.fillMaxWidth(b.width.coerceIn(30, 100) / 100f)
            .height(cellH * rows + gap * (rows - 1).coerceAtLeast(0))
            .onSizeChanged { widthPx = it.width },
    ) {
        if (widthPx == 0) return@Box
        val totalW = with(density) { widthPx.toDp() }
        val cellW = (totalW - gap * (cols - 1)) / cols
        placed.forEach { p ->
            val shape = androidx.compose.foundation.shape.RoundedCornerShape((look.radius / 2).dp)
            Box(
                Modifier.offset(x = (cellW + gap) * p.col, y = (cellH + gap) * p.row)
                    .size(cellW * p.w + gap * (p.w - 1), cellH * p.h + gap * (p.h - 1))
                    .clip(shape)
                    .then(if (b.frame) Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape) else Modifier),
            ) { Photo(p.item) }
        }
    }
}

@Composable
private fun Photo(p: PhotoItem) {
    val bmp = remember(p.file) {
        runCatching {
            val o = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
            android.graphics.BitmapFactory.decodeFile(p.file, o)?.asImageBitmap()
        }.getOrNull()
    } ?: return
    val filter = when {
        p.mono && p.tint != null -> {
            // «відтінок»: яскравість фото × вибраний колір
            val c = Color(p.tint.toInt())
            ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
                c.red * 0.33f, c.red * 0.33f, c.red * 0.33f, 0f, 0f,
                c.green * 0.33f, c.green * 0.33f, c.green * 0.33f, 0f, 0f,
                c.blue * 0.33f, c.blue * 0.33f, c.blue * 0.33f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )))
        }
        p.invert -> ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
            -1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f,
        )))
        else -> null
    }
    Box(Modifier.fillMaxSize()) {
        Image(
            bmp, null,
            Modifier.fillMaxSize().alpha(p.alpha / 100f).then(if (p.blur > 0) Modifier.blur((p.blur / 4).dp) else Modifier),
            contentScale = ContentScale.Crop, colorFilter = filter,
        )
        if (p.tint != null && !p.mono) {
            Box(Modifier.fillMaxSize().background(Color(p.tint.toInt()).copy(alpha = p.tintStrength / 100f)))
        }
    }
}

// ---------------- конвертер валют ----------------

/** Валюти: звичайні (ExchangeRate-API) і крипта (CoinGecko). Gram — колишній Toncoin. */
val FIAT = listOf("USD", "EUR", "UAH", "PLN", "GBP", "CZK", "CHF", "TRY", "JPY", "CNY", "CAD")
val CRYPTO = linkedMapOf("BTC" to "bitcoin", "ETH" to "ethereum", "GRAM" to "the-open-network", "USDT" to "tether", "SOL" to "solana")
val CURRENCIES = FIAT + CRYPTO.keys

@Serializable
data class FxRates(val time: Long = 0, val usd: Map<String, Double> = emptyMap())

object Fx {
    private val file get() = File(RozkladApp.instance.filesDir, "fx.json")

    fun cached(): FxRates = runCatching { appJson.decodeFromString(FxRates.serializer(), file.readText()) }.getOrElse { FxRates() }

    /** Ціна однієї одиниці валюти в доларах. */
    fun usdPrice(r: FxRates, c: String): Double? = r.usd[c]

    /** Оновлює курси, якщо вони старші за годину. Лише ці два сайти, лише https. */
    suspend fun refresh(): FxRates = withContext(Dispatchers.IO) {
        val old = cached()
        if (System.currentTimeMillis() - old.time < 3600_000L && old.usd.isNotEmpty()) return@withContext old
        val map = old.usd.toMutableMap()
        get("https://open.er-api.com/v6/latest/USD")?.let { body ->
            runCatching {
                val rates = (appJson.parseToJsonElement(body) as kotlinx.serialization.json.JsonObject)["rates"] as kotlinx.serialization.json.JsonObject
                FIAT.forEach { c -> (rates[c] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.let { map[c] = 1.0 / it } }
            }
        }
        get("https://api.coingecko.com/api/v3/simple/price?ids=" + CRYPTO.values.joinToString(",") + "&vs_currencies=usd")?.let { body ->
            runCatching {
                val o = appJson.parseToJsonElement(body) as kotlinx.serialization.json.JsonObject
                CRYPTO.forEach { (c, id) ->
                    ((o[id] as? kotlinx.serialization.json.JsonObject)?.get("usd") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.let { map[c] = it }
                }
            }
        }
        val n = FxRates(if (map.isNotEmpty()) System.currentTimeMillis() else old.time, map)
        runCatching { file.writeText(appJson.encodeToString(FxRates.serializer(), n)) }
        n
    }

    private val ALLOWED = setOf("open.er-api.com", "api.coingecko.com")

    private fun get(url: String): String? {
        val u = URL(url)
        if (u.protocol != "https" || u.host !in ALLOWED) return null
        var c: HttpURLConnection? = null
        return try {
            c = u.openConnection() as HttpURLConnection
            c.connectTimeout = 10000
            c.readTimeout = 15000
            c.setRequestProperty("Accept", "application/json")
            if (c.responseCode != 200) null else c.inputStream.use { s ->
                val b = s.readBytes()
                if (b.size > 1024 * 1024) null else String(b, Charsets.UTF_8)
            }
        } catch (e: Exception) {
            null
        } finally {
            c?.disconnect()
        }
    }
}

fun fmtNum(v: Double): String = when {
    v >= 1000 -> "%,.0f".format(v).replace(',', ' ')
    v >= 1 -> "%.2f".format(v)
    v >= 0.01 -> "%.4f".format(v)
    else -> "%.8f".format(v)
}

@Composable
fun FxBlock(b: HomeBlock) {
    var rates by remember { mutableStateOf(Fx.cached()) }
    val pairs = b.pairs
    LaunchedEffect(pairs) { rates = Fx.refresh() }
    // роздільник дробу, як у решті чисел на телефоні (45,15 чи 45.15)
    val sep = remember { java.text.DecimalFormatSymbols.getInstance().decimalSeparator }
    Column {
        pairs.forEachIndexed { i, p ->
            if (i > 0) androidx.compose.material3.HorizontalDivider(
                Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant,
            )
            FxPairView(p, rates, sep)
        }
        if (rates.time > 0) Text(
            tr("Курс від ") + java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale(rozklad.app.o.core.I18n.lang)).format(java.util.Date(rates.time)),
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Одна пара: курс і два поля. Що пишуть в одне поле, те перераховується в друге — гривні в долари
 * й долари в гривні, хоч би з якого боку почати.
 */
@Composable
private fun FxPairView(p: FxPair, rates: FxRates, sep: Char) {
    // яке поле правили останнім (0 — ліве, 1 — праве) і що в ньому написано; друге — пораховане
    var side by rememberSaveable(p.from, p.to) { mutableStateOf(0) }
    var typed by rememberSaveable(p.from, p.to) { mutableStateOf("1") }
    val from = Fx.usdPrice(rates, p.from)
    val to = Fx.usdPrice(rates, p.to)
    if (from == null || to == null) {
        Text(tr("Курс %1 → %2 ще не завантажено (потрібен інтернет).", p.from, p.to), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val counted = FxMath.parse(typed)
        ?.let { v -> if (side == 0) FxMath.convert(v, from, to) else FxMath.convert(v, to, from) }
        ?.let { FxMath.field(it, sep) } ?: ""
    val left = if (side == 0) typed else counted
    val right = if (side == 1) typed else counted
    Text("1 ${p.from} ≈ ${fmtNum(from / to)} ${p.to}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(6.dp))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 260.dp) {
            // вузький блок (чверть чи половина ширини): поля одне під одним
            Column {
                AmountField(left, p.from, Modifier.fillMaxWidth()) { typed = FxMath.clean(it); side = 0 }
                Text("=", Modifier.fillMaxWidth().padding(vertical = 2.dp), textAlign = TextAlign.Center)
                AmountField(right, p.to, Modifier.fillMaxWidth()) { typed = FxMath.clean(it); side = 1 }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AmountField(left, p.from, Modifier.weight(1f)) { typed = FxMath.clean(it); side = 0 }
                Text("=", Modifier.padding(horizontal = 8.dp))
                AmountField(right, p.to, Modifier.weight(1f)) { typed = FxMath.clean(it); side = 1 }
            }
        }
    }
}

/** Поле суми з кодом валюти в кінці. */
@Composable
private fun AmountField(text: String, code: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        text, onChange, modifier, singleLine = true, suffix = { Text(code) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}
