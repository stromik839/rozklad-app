package rozklad.app.o.ui.home

import rozklad.app.o.core.tr
import rozklad.app.o.core.DAY_LOW

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import rozklad.app.o.RozkladApp
import rozklad.app.o.core.DAY_NAMES
import rozklad.app.o.core.DAY_SHORT
import rozklad.app.o.core.DAY_WHEN
import rozklad.app.o.core.Now
import rozklad.app.o.core.Schedule
import rozklad.app.o.core.autoDay
import rozklad.app.o.core.classKey
import rozklad.app.o.core.dayInfo
import rozklad.app.o.core.ddmm
import rozklad.app.o.core.fmtIn
import rozklad.app.o.core.fmtLeft
import rozklad.app.o.core.lessonsOf
import rozklad.app.o.core.nextActiveDay
import rozklad.app.o.core.stateAt
import rozklad.app.o.data.AppSettings
import rozklad.app.o.data.BlockKind
import rozklad.app.o.data.HomeBlock
import rozklad.app.o.ui.LocalNav
import rozklad.app.o.ui.Screen
import rozklad.app.o.ui.theme.LocalLook
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val UK by lazy { Locale(rozklad.app.o.core.I18n.lang) }
private val DATE by lazy { DateTimeFormatter.ofPattern("EEEE, d MMMM", UK) }

/** Щохвилини (на початку хвилини): час — цілі хвилини, тож підсвітці таблиць цього досить. */
@Composable
fun rememberMinuteClock(): LocalDateTime {
    val shift = rozklad.app.o.data.TestClock.shift
    var now by remember(shift) { mutableStateOf(rozklad.app.o.data.TestClock.now().withSecond(0).withNano(0)) }
    LaunchedEffect(shift) {
        while (true) {
            now = rozklad.app.o.data.TestClock.now().withSecond(0).withNano(0)
            delay(60_000L - System.currentTimeMillis() % 60_000L + 20)
        }
    }
    return now
}

/** Щосекунди — лише там, де тікає відлік (статус, канікули), щоб не перемальовувати весь екран. */
@Composable
fun rememberClock(): LocalDateTime {
    val shift = rozklad.app.o.data.TestClock.shift
    var now by remember(shift) { mutableStateOf(rozklad.app.o.data.TestClock.now()) }
    // на невидимій сторінці годинник не тікає; щойно сторінка зʼявляється — одразу правильний час
    val on = LocalPageVisible.current?.value ?: true
    LaunchedEffect(on) {
        if (!on) return@LaunchedEffect
        while (true) {
            now = rozklad.app.o.data.TestClock.now()
            delay(1000L - System.currentTimeMillis() % 1000L)
        }
    }
    return now
}

/**
 * Шпалери і «скло» під блоками (як у v9): фото чітке, а під кожною карткою — той самий шматок фото,
 * розмитий. Розмита копія робиться один раз (зменшити й плавно збільшити — працює на будь-якому Android).
 */
class Glass(val sharp: ImageBitmap, w0: rozklad.app.o.data.WallpaperSettings) {
    /** Один на фото: налаштування й розмита копія змінюються «на льоту», коробка шпалер лишається та сама. */
    var w by mutableStateOf(w0)
    var blurred by mutableStateOf<ImageBitmap?>(null)
    /** Коробка, на якій намальовані шпалери; положення карток рахується відносно неї. */
    var coords: androidx.compose.ui.layout.LayoutCoordinates? = null
    var size by mutableStateOf(androidx.compose.ui.geometry.Size.Zero)
    /** Картки над шпалерами: під кожною — розмите фото, вирізане за її контуром на екрані. */
    val cards = LinkedHashMap<Any, GlassCard>()
    /** Лічильник «щось зрушило» — щоб шар скла перемалювався. */
    var frame by androidx.compose.runtime.mutableIntStateOf(0)

    /** Де лежить усе фото на екрані: «обрізати по екрану», зсув за cx/cy, масштаб навколо центру. */
    fun rect(): androidx.compose.ui.geometry.Rect {
        val W = size.width; val H = size.height
        val s = maxOf(W / sharp.width, H / sharp.height)
        val iw = sharp.width * s; val ih = sharp.height * s
        val x0 = (W - iw) * w.cx.toFloat(); val y0 = (H - ih) * w.cy.toFloat()
        val z = w.zoom.toFloat()
        val cx = W / 2; val cy = H / 2
        return androidx.compose.ui.geometry.Rect(cx + (x0 - cx) * z, cy + (y0 - cy) * z, cx + (x0 + iw - cx) * z, cy + (y0 + ih - cy) * z)
    }
}

val LocalGlass = androidx.compose.runtime.compositionLocalOf<Glass?> { null }

/** Прозорість сторінки, на якій лежить картка (ефекти перегортання); поза сторінками — 1. */
val LocalPageAlpha = androidx.compose.runtime.compositionLocalOf<() -> Float> { { 1f } }

class GlassCard(val shape: androidx.compose.ui.graphics.Shape, val page: GlassPage? = null) {
    var coords: androidx.compose.ui.layout.LayoutCoordinates? = null
}

/**
 * Сторінка з ефектом (поворот, куб…): скло під карткою рахується так, ніби сторінка пласка
 * (outer — сторінка до ефекту, inner — вміст уже всередині ефекту), а потім повертається разом зі сторінкою.
 * Без цього на повернутій сторінці розмитий шматок фото брався не з того місця.
 */
class GlassPage(val viewport: () -> androidx.compose.ui.layout.LayoutCoordinates? = { null }, val fx: () -> PageFx = { PageFx() }) {
    var outer: androidx.compose.ui.layout.LayoutCoordinates? = null
    var inner: androidx.compose.ui.layout.LayoutCoordinates? = null
    /** Картки на цій сторінці (де вони зараз) — щоб передня сторінка в «Стосі» знала, де під нею нижні. */
    val cards = HashMap<Any, androidx.compose.ui.layout.LayoutCoordinates>()
    /** Чи видно цю сторінку зараз (хоч піксель). Невидимі не перераховують скло й не тікають годинником. */
    var visible: androidx.compose.runtime.State<Boolean> = androidx.compose.runtime.mutableStateOf(true)
    /** Сторінка, що зараз лежить під цією (у «Стосі»), або null. */
    var below: () -> GlassPage? = { null }
    /** Наскільки видно нижню крізь скло цієї (0..1) — плавно, без перемикання від найменшого зсуву. */
    var belowAmount: () -> Float = { 0f }
}
val LocalGlassPage = androidx.compose.runtime.compositionLocalOf<GlassPage?> { null }
/** Видимість сторінки, на якій лежить вміст (поза сторінками — завжди видно). */
val LocalPageVisible = androidx.compose.runtime.compositionLocalOf<androidx.compose.runtime.State<Boolean>?> { null }
val LocalTableLines = androidx.compose.runtime.compositionLocalOf { true }
/** Непрозорість карток без шпалер (1 — суцільні). */
val LocalPlainAlpha = androidx.compose.runtime.compositionLocalOf { 1f }

/** Затемнення шпалер «запечене» в саме малювання фото (фільтр кольору), а не окремим шаром поверх — на шар менше щокадру. */
private val dimFilters = HashMap<Int, androidx.compose.ui.graphics.ColorFilter>()
private fun dimFilter(dim: Int): androidx.compose.ui.graphics.ColorFilter? = if (dim <= 0) null else dimFilters.getOrPut(dim) {
    val k = 1f - dim / 100f
    androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToScale(k, k, k, 1f) })
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPhoto(img: ImageBitmap, r: androidx.compose.ui.geometry.Rect, dim: Int = 0) =
    drawImage(img, srcOffset = androidx.compose.ui.unit.IntOffset.Zero, srcSize = androidx.compose.ui.unit.IntSize(img.width, img.height),
        dstOffset = androidx.compose.ui.unit.IntOffset(r.left.toInt(), r.top.toInt()),
        dstSize = androidx.compose.ui.unit.IntSize(r.width.toInt(), r.height.toInt()),
        colorFilter = dimFilter(dim), filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)

@Composable
private fun rememberGlass(st: AppSettings): Glass? {
    val w = st.wallpaper
    val f = w.file?.let { File(it) }?.takeIf { it.isFile } ?: return null
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Фото і його розмиті копії живуть у кеші застосунку: повернувся з налаштувань — усе вже готове, без «мигання»
    val sharp = remember(f.path) { GlassCache.sharp(ctx, f.path) } ?: return null
    val img = remember(sharp) { sharp.asImageBitmap() }
    val glass = remember(img) { Glass(img, w).also { it.blurred = GlassCache.blurred(f.path, w.blur) } }
    androidx.compose.runtime.SideEffect { glass.w = w }
    // справжнє розмиття (гаусоподібне), рахується у фоні. Поки тягнеш повзунок — перераховується
    // знову і знову (кожен раз для останнього значення), тож приклад змінюється наживо.
    LaunchedEffect(glass) {
        androidx.compose.runtime.snapshotFlow { glass.w.blur }
            .conflate()
            .collect { b ->
                GlassCache.blurred(f.path, b)?.let { glass.blurred = it; return@collect }
                glass.blurred = if (b <= 0) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    runCatching { blurBitmap(sharp, b).asImageBitmap() }.getOrNull()
                }?.also { GlassCache.put(f.path, b, it) }
            }
    }
    return glass
}

/** Кеш шпалер: одне фото й кілька останніх розмитих копій (різна сила розмиття). */
private object GlassCache {
    private var path: String? = null
    private var bitmap: android.graphics.Bitmap? = null
    private val blur = object : LinkedHashMap<Int, ImageBitmap>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ImageBitmap>?) = size > 3
    }

    @Synchronized fun sharp(ctx: android.content.Context, p: String): android.graphics.Bitmap? {
        if (dir == null) dir = File(ctx.cacheDir, "glass").apply { mkdirs() }
        if (p == path && bitmap != null) return bitmap
        val b = runCatching {
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(p, o)
            // Рівно під екран («обрізати по екрану»): інакше відеокарта щокадру стискає велике фото
            // (і для фону, і для скла під кожною карткою) — це й було головне гальмування при гортанні.
            val wm = ctx.getSystemService(android.view.WindowManager::class.java)
            val sw: Int; val sh: Int
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                val b = wm.maximumWindowMetrics.bounds; sw = b.width(); sh = b.height()
            } else {
                val dm = ctx.resources.displayMetrics; sw = dm.widthPixels; sh = dm.heightPixels
            }
            var sample = 1
            while (o.outWidth / (sample * 2) >= sw && o.outHeight / (sample * 2) >= sh) sample *= 2
            val raw = android.graphics.BitmapFactory.decodeFile(p, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return null
            val k = maxOf(sw.toFloat() / raw.width, sh.toFloat() / raw.height)
            if (k < 0.95f) android.graphics.Bitmap.createScaledBitmap(raw, (raw.width * k).toInt().coerceAtLeast(1), (raw.height * k).toInt().coerceAtLeast(1), true)
                .also { if (it !== raw) raw.recycle() }
            else raw
        }.getOrNull() ?: return null
        path = p; bitmap = b; blur.clear()
        return b
    }

    /** Тека для розмитих копій на диску: при запуску скло одразу розмите, без миті з чітким фото. */
    private var dir: File? = null

    private fun diskFile(p: String, level: Int): File? {
        val d = dir ?: return null
        val f = File(p)
        return File(d, "blur_" + Integer.toHexString((p + ":" + f.lastModified() + ":" + f.length()).hashCode()) + "_" + level + ".png")
    }

    @Synchronized fun blurred(p: String, level: Int): ImageBitmap? {
        if (p != path || level <= 0) return null
        blur[level]?.let { return it }
        val f = diskFile(p, level)?.takeIf { it.isFile } ?: return null
        return runCatching { android.graphics.BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull()?.also { blur[level] = it }
    }

    @Synchronized fun put(p: String, level: Int, img: ImageBitmap) {
        if (p != path) return
        blur[level] = img
        val f = diskFile(p, level) ?: return
        val bmp = img.asAndroidBitmap()
        saver.execute {
            runCatching {
                // лишаються лише копії цього фото (старі шпалери й інші рівні — геть, щоб кеш не ріс)
                f.parentFile?.listFiles { x -> x.name.startsWith("blur_") && x != f }?.sortedBy { it.lastModified() }?.dropLast(2)?.forEach { it.delete() }
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                tmp.renameTo(f)
            }
        }
    }

    private val saver = java.util.concurrent.Executors.newSingleThreadExecutor()
}

/**
 * Розмиття без «квадратів»: фото зменшується в 4 рази (з фільтрацією), потім тричі розмивається
 * коробковим фільтром (разом ≈ Гаусс) і при малюванні плавно збільшується.
 */
internal fun blurBitmap(src: android.graphics.Bitmap, percent: Int): android.graphics.Bitmap {
    val sw = maxOf(8, src.width / 4); val sh = maxOf(8, src.height / 4)
    val small = android.graphics.Bitmap.createScaledBitmap(src, sw, sh, true)
    val r = maxOf(1, (percent / 100f * minOf(sw, sh) / 9f).toInt())
    val px = IntArray(sw * sh); small.getPixels(px, 0, sw, 0, 0, sw, sh)
    val tmp = IntArray(px.size)
    repeat(3) { boxPass(px, tmp, sw, sh, r, true); boxPass(tmp, px, sw, sh, r, false) }
    val out = android.graphics.Bitmap.createBitmap(sw, sh, android.graphics.Bitmap.Config.ARGB_8888)
    out.setPixels(px, 0, sw, 0, 0, sw, sh)
    return out
}

/** Один прохід коробкового розмиття по рядках (horizontal) або стовпцях; краї — повтором крайнього пікселя. */
private fun boxPass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
    val n = if (horizontal) w else h
    val lines = if (horizontal) h else w
    val div = 2 * r + 1
    for (line in 0 until lines) {
        fun at(i: Int): Int { val c = i.coerceIn(0, n - 1); return if (horizontal) src[line * w + c] else src[c * w + line] }
        var sa = 0; var sr = 0; var sg = 0; var sb = 0
        for (i in -r..r) { val p = at(i); sa += p ushr 24; sr += (p shr 16) and 255; sg += (p shr 8) and 255; sb += p and 255 }
        for (i in 0 until n) {
            val o = if (horizontal) line * w + i else i * w + line
            dst[o] = ((sa / div) shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
            val add = at(i + r + 1); val rem = at(i - r)
            sa += (add ushr 24) - (rem ushr 24)
            sr += ((add shr 16) and 255) - ((rem shr 16) and 255)
            sg += ((add shr 8) and 255) - ((rem shr 8) and 255)
            sb += (add and 255) - (rem and 255)
        }
    }
}

@Composable
fun HomeScreen(onScan: () -> Unit, onPaste: () -> Unit, onOpenFile: () -> Unit) {
    val store = RozkladApp.store
    val s by store.schedule.collectAsState()
    val st by store.settings.collectAsState()
    val nav = LocalNav.current
    val glass = rememberGlass(st)
    // Над шпалерами розтягується вся сторінка разом із фото (а не лише список над нерухомим фоном)
    val stretch = rememberPageStretch()
    // у режимі сторінок сторінка вгору-вниз не розтягується
    Box(Modifier.fillMaxSize().then(if (glass != null && st.layout != "pages") stretch.modifier else Modifier)) {
        GlassBox(glass, Modifier.fillMaxSize()) {
            androidx.compose.runtime.CompositionLocalProvider(LocalTableLines provides st.tableLines, LocalCompactRows provides (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480), LocalDayBar provides st.dayBar, LocalPlainAlpha provides (1f - st.plainClear / 100f).coerceIn(0.05f, 1f)) {
                // Без розкладу головний екран теж працює: нотатки, чек-листи, відліки, фото, свої таблиці.
                var adding by remember { mutableStateOf(false) }
                // широке вікно (планшет, компʼютер, телефон боком): вміст — колонкою розумної ширини по центру
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    val wideWin = st.layout == "pages" && isWide(androidx.compose.ui.platform.LocalConfiguration.current)
                    Box(Modifier.widthIn(max = if (wideWin) 1280.dp else 640.dp).fillMaxSize()) { Today(s ?: BLANK, st) { adding = true } }
                }
                if (adding) AddDialog(s, onScan, onPaste, onOpenFile) { adding = false }
            }
        }
    }
}

/** Шпалери з «склом» під картками всередині. Без фото — просто вміст. */
@Composable
fun GlassBox(glass: Glass?, modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.then(if (glass != null) Modifier
            .onGloballyPositioned { glass.coords = it; glass.size = it.size.toSize() }
            .drawBehind {
                drawPhoto(glass.sharp, glass.rect(), glass.w.dim)
            } else Modifier),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(LocalGlass provides glass, content = content)
    }
}

/**
 * «Скло» в екранних координатах: під кожною карткою — розмите фото, вирізане точно за контуром картки
 * так, як вона зараз видна на екрані (з поворотами, перспективою, масштабом сторінки). Малюється одним
 * шаром під усім вмістом, тож за карткою завжди саме той шматок фото, що за нею, — при будь-якому ефекті.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlassUnderCards(glass: Glass) {
    glass.frame  // перемалювати, коли картки зрушили
    val b = glass.blurred ?: return
    val g = glass.coords ?: return
    if (!g.isAttached) return
    val r = glass.rect()
    for (card in glass.cards.values) {
        val c = card.coords ?: continue
        if (!c.isAttached) continue
        val pg = card.page
        val fx = pg?.fx?.invoke()
        val a = (fx?.alpha ?: 1f).coerceIn(0f, 1f)
        if (a <= 0.01f) continue   // сторінка зараз невидима (напр. зворот у «перевороті») — і скла під нею немає
        val w = c.size.width.toFloat(); val h = c.size.height.toFloat()
        if (w < 2f || h < 2f) continue
        val local = listOf(
            androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(w, 0f),
            androidx.compose.ui.geometry.Offset(w, h), androidx.compose.ui.geometry.Offset(0f, h),
        )
        val po = pg?.outer; val pi = pg?.inner
        val dst = FloatArray(8)
        if (fx != null && po != null && pi != null && po.isAttached && pi.isAttached && android.os.Build.VERSION.SDK_INT >= 29) {
            // Кути картки на «пласкій» сторінці, перетворені так само, як Android малює шар сторінки:
            // масштаб і поворот навколо опори, 3D-поворот з перспективою (камера на відстані cameraDistance дюймів,
            // 72 точки на дюйм — як у Skia), потім зсув. Контур скла збігається з повернутою карткою.
            // Та сама матриця, що її будує Android для шару (RenderProperties): масштаб і поворот Z навколо опори,
            // потім Camera (Skia Sk3DView) з тим самим розташуванням камери, потім зсув. Скло збігається з карткою точно.
            val pw = po.size.width.toFloat(); val ph = po.size.height.toFloat()
            val px = fx.pivX * pw; val py = fx.pivY * ph
            val m = android.graphics.Matrix()
            m.setScale(fx.scale, fx.scale, px, py)
            if (fx.rotZ != 0f) m.postRotate(fx.rotZ, px, py)
            if (fx.rotY != 0f) {
                val camera = android.graphics.Camera()
                camera.setLocation(0f, 0f, -pageCamera(density))   // RenderNode.setCameraDistance(d) → камера на -d дюймів
                camera.rotateY(fx.rotY)
                val m3 = android.graphics.Matrix(); camera.getMatrix(m3)
                m3.preTranslate(-px, -py); m3.postTranslate(px, py)
                m.postConcat(m3)
            }
            m.postTranslate(fx.tx, 0f)
            local.forEachIndexed { i, o -> val q = pi.localPositionOf(c, o); dst[i * 2] = q.x; dst[i * 2 + 1] = q.y }
            m.mapPoints(dst)
            val base = g.localPositionOf(po, androidx.compose.ui.geometry.Offset.Zero)
            for (i in 0 until 4) { dst[i * 2] += base.x; dst[i * 2 + 1] += base.y }
        } else {
            local.forEachIndexed { i, o -> val q = g.localPositionOf(c, o); dst[i * 2] = q.x; dst[i * 2 + 1] = q.y }
        }
        val m = android.graphics.Matrix()
        if (!m.setPolyToPoly(floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, dst, 0, 4)) continue
        val outline = card.shape.createOutline(androidx.compose.ui.geometry.Size(w, h), layoutDirection, this)
        val path = androidx.compose.ui.graphics.Path().apply { addOutline(outline) }.asAndroidPath()
        path.transform(m)
        // не виходити за межі того, що видно (список, сторінки обрізають картки)
        // На сторінці з ефектом — межі самої сторінки (до її повороту; рамка картки з перспективою рахується неточно),
        // інакше — видима частина картки (список обрізає її при гортанні).
        val box = runCatching {
            val vp = pg?.viewport?.invoke()
            if (vp != null && vp.isAttached && fx != null) g.localBoundingBoxOf(vp, true) else g.localBoundingBoxOf(c, true)
        }.getOrNull() ?: continue
        if (box.width <= 0f || box.height <= 0f) continue
        drawIntoCanvas { cv ->
            val nc = cv.nativeCanvas
            if (a < 0.99f) nc.saveLayerAlpha(box.left, box.top, box.right, box.bottom, (a * 255).toInt()) else nc.save()
            nc.clipRect(box.left, box.top, box.right, box.bottom)
            nc.clipPath(path)
            drawPhoto(b, r, glass.w.dim)
            nc.restore()
        }
    }
}

/**
 * Своє «розтягування» на краю списку, як у Android 12+, але для всієї сторінки:
 * фото, картки й розмите скло під ними тягнуться разом.
 */
class PageStretch(val modifier: Modifier)

@Composable
fun rememberPageStretch(): PageStretch {
    var pull by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var height by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    val conn = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                val p = pull
                if (p == 0f || available.y == 0f || (p > 0) == (available.y > 0)) return androidx.compose.ui.geometry.Offset.Zero
                // палець іде назад — спершу знімаємо розтяг
                val np = if (p > 0) maxOf(0f, p + available.y) else minOf(0f, p + available.y)
                pull = np
                return androidx.compose.ui.geometry.Offset(0f, np - p)
            }
            override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput || available.y == 0f) return androidx.compose.ui.geometry.Offset.Zero
                pull += available.y
                return androidx.compose.ui.geometry.Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                if (pull == 0f) return androidx.compose.ui.unit.Velocity.Zero
                androidx.compose.animation.core.animate(pull, 0f, animationSpec = androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow)) { v, _ -> pull = v }
                return available
            }
            override suspend fun onPostFling(consumed: androidx.compose.ui.unit.Velocity, available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                // швидко догорнули до краю — легкий відскок
                if (kotlin.math.abs(available.y) > 50f && pull == 0f) {
                    val to = (available.y / 25f).coerceIn(-180f, 180f)
                    androidx.compose.animation.core.animate(0f, to, animationSpec = androidx.compose.animation.core.tween(110)) { v, _ -> pull = v }
                    androidx.compose.animation.core.animate(pull, 0f, animationSpec = androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow)) { v, _ -> pull = v }
                }
                return available
            }
        }
    }
    val m = Modifier
        .onGloballyPositioned { height = maxOf(1f, it.size.height.toFloat()) }
        .nestedScroll(conn)
        .graphicsLayer {
            val a = kotlin.math.abs(pull) / height
            val k = 0.12f * (1f - kotlin.math.exp(-a * 3f))   // до ~12 %, м’яко затухає
            scaleY = 1f + k
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, if (pull >= 0f) 0f else 1f)
        }
    return PageStretch(m)
}

/**
 * Картка над шпалерами: напівпрозорий фон («Прозорість таблиць») і під ним розмитий шматок фото
 * («Розмиття під таблицями»). Без шпалер — звичайна картка.
 */
@Composable
fun GlassSurface(modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape, color: Color, contentColor: Color,
                 ownAlpha: Float = 1f, content: @Composable () -> Unit) {
    val glass = LocalGlass.current
    if (glass == null) {
        // без шпалер — своя «Прозорість таблиць» (Вигляд → Форма і текст)
        Surface(modifier, shape = shape, color = color.copy(alpha = color.alpha * ownAlpha * LocalPlainAlpha.current), contentColor = contentColor,
            border = androidx.compose.foundation.BorderStroke(1.dp, contentColor.copy(alpha = 0.14f)), content = content)
        return
    }
    // Скло малюється всередині самої картки (тож завжди точно в її формі, навіть повернутої в 3D),
    // а фото в ньому зсунуте зворотним перетворенням сторінки — тому на екрані воно стоїть на місці.
    // Швидкість: одна обрізка за формою (дві вкладені під 3D-поворотом дуже дорогі для відеокарти),
    // а розмите фото, затемнення й напівпрозорий колір картки — одним проходом (фільтр кольору).
    val page = LocalGlassPage.current
    val holder = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val alpha = (1f - glass.w.clear / 100f).coerceIn(0.05f, 1f) * ownAlpha
    val tint = color.copy(alpha = (color.alpha * alpha).coerceIn(0f, 1f))
    val cardShape = MaterialTheme.shapes.large
    // картка відмічається на своїй сторінці (для «Стосу»: передня знає, де під нею нижні картки)
    if (page != null) androidx.compose.runtime.DisposableEffect(page, holder) { onDispose { page.cards.remove(holder) } }
    Box(
        modifier.onGloballyPositioned { holder[0] = it; page?.cards?.put(holder, it); glass.frame++ }
            .border(1.dp, contentColor.copy(alpha = 0.14f), shape).clip(shape).drawBehind {
            // невидима сторінка — скло не рахується (і не перемальовується щокадру); зʼявилась — одразу рахується
            if (page != null && !page.visible.value) return@drawBehind
            glass.frame   // перемалювати, коли щось зрушило
            val b = glass.blurred
            val g = glass.coords
            val c = holder[0]
            val m = if (b != null && g != null && c != null && g.isAttached && c.isAttached) cardToGlass(g, c, page, density) else null
            val inv = android.graphics.Matrix()
            if (b == null || m == null || !m.invert(inv)) { drawRect(tint); return@drawBehind }
            // «Стос»: попередня сторінка лежить під цією — над її картками скло стає напівпрозорим (мʼякі краї),
            // і крізь нього видно саму нижню таблицю, розмиту
            // вікно до нижньої сторінки — лише там, де є розмиття «Стосу» (Android 12+); на старших версіях без мʼяких країв воно виглядало б різко
            val low = if (page != null && android.os.Build.VERSION.SDK_INT >= 31) page.below() else null
            fun photo(filter: androidx.compose.ui.graphics.ColorFilter?) = drawIntoCanvas { cv ->
                val nc = cv.nativeCanvas
                nc.save(); nc.concat(inv)
                drawImage(b, srcOffset = androidx.compose.ui.unit.IntOffset.Zero, srcSize = androidx.compose.ui.unit.IntSize(b.width, b.height),
                    dstOffset = glass.rect().let { androidx.compose.ui.unit.IntOffset(it.left.toInt(), it.top.toInt()) },
                    dstSize = glass.rect().let { androidx.compose.ui.unit.IntSize(it.width.toInt(), it.height.toInt()) },
                    colorFilter = filter, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)
                nc.restore()
            }
            if (low == null || low.cards.isEmpty()) photo(glassFilter(glass.w.dim, tint))
            else drawIntoCanvas { cv ->
                val nc = cv.nativeCanvas
                val save = nc.saveLayer(0f, 0f, size.width, size.height, null)
                photo(glassFilter(glass.w.dim, tint))
                val erase = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
                    setColor(android.graphics.Color.argb((195 * page!!.belowAmount()).toInt().coerceIn(0, 255), 0, 0, 0))
                    maskFilter = android.graphics.BlurMaskFilter(36f * density, android.graphics.BlurMaskFilter.Blur.NORMAL)   // дуже мʼякі краї: без видимої межі
                }
                for (lc in low.cards.values) {
                    if (!lc.isAttached) continue
                    val r = c!!.localBoundingBoxOf(lc, clipBounds = true)   // лише видима частина (довга картка обрізана прокруткою)
                    val k = r.width / lc.size.width.coerceAtLeast(1)
                    val rr = cardShape.topStart.toPx(androidx.compose.ui.geometry.Size(lc.size.width.toFloat(), lc.size.height.toFloat()), this) * k
                    // мʼякий край вікна — всередині нижньої картки (інакше за її межами крізь скло проступали різкі шпалери)
                    val ins = minOf(30f * density, r.width / 4, r.height / 4)
                    nc.drawRoundRect(r.left + ins, r.top + ins, r.right - ins, r.bottom - ins, rr, rr, erase)
                }
                nc.restoreToCount(save)
            }
        },
    ) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides contentColor, content = content)
    }
}

/** Фото під карткою: затемнення шпалер і колір картки поверх (з її прозорістю) — в одному фільтрі. */
private val glassFilters = HashMap<Pair<Int, Color>, androidx.compose.ui.graphics.ColorFilter>()
private fun glassFilter(dim: Int, tint: Color): androidx.compose.ui.graphics.ColorFilter {
    return glassFilters.getOrPut(dim to tint) {
        if (glassFilters.size > 64) glassFilters.clear()
        val a = tint.alpha
        val k = (1f - dim / 100f) * (1f - a)
        androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(
            k, 0f, 0f, 0f, tint.red * a * 255f,
            0f, k, 0f, 0f, tint.green * a * 255f,
            0f, 0f, k, 0f, tint.blue * a * 255f,
            0f, 0f, 0f, 1f, 0f,
        )))
    }
}

/**
 * Матриця «координати картки → координати шпалер». На сторінці з ефектом — та сама, що її будує Android
 * для шару сторінки (масштаб, поворот, Camera, зсув), інакше — простий зсув.
 */
private fun cardToGlass(
    g: androidx.compose.ui.layout.LayoutCoordinates, c: androidx.compose.ui.layout.LayoutCoordinates,
    page: GlassPage?, density: Float,
): android.graphics.Matrix? {
    val zero = androidx.compose.ui.geometry.Offset.Zero
    val m = android.graphics.Matrix()
    val fx = page?.fx?.invoke()
    val po = page?.outer; val pi = page?.inner
    if (fx == null || po == null || pi == null || !po.isAttached || !pi.isAttached) {
        val o = g.localPositionOf(c, zero); m.setTranslate(o.x, o.y); return m
    }
    val q = pi.localPositionOf(c, zero)
    m.setTranslate(q.x, q.y)
    val pw = po.size.width.toFloat(); val ph = po.size.height.toFloat()
    val px = fx.pivX * pw; val py = fx.pivY * ph
    m.postScale(fx.scale, fx.scale, px, py)
    if (fx.rotZ != 0f) m.postRotate(fx.rotZ, px, py)
    if (fx.rotY != 0f) {
        val camera = android.graphics.Camera()
        camera.setLocation(0f, 0f, -pageCamera(density))
        camera.rotateY(fx.rotY)
        val m3 = android.graphics.Matrix(); camera.getMatrix(m3)
        m3.preTranslate(-px, -py); m3.postTranslate(px, py)
        m.postConcat(m3)
    }
    m.postTranslate(fx.tx, 0f)
    val base = g.localPositionOf(po, zero)
    m.postTranslate(base.x, base.y)
    return m
}

@Composable
private fun Empty(onScan: () -> Unit, onPaste: () -> Unit, onOpenFile: () -> Unit, onCreate: () -> Unit) {
    val nav = LocalNav.current
    Column(
        Modifier.fillMaxSize().padding(24.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(tr("Розклад"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            tr("Розкладу ще немає. Отримайте чийсь розклад QR-кодом, кодом чи файлом — ") +
                tr("або складіть свій: час, події, свої таблиці."),
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onScan, Modifier.fillMaxWidth().height(56.dp)) {
                Icon(Icons.Filled.QrCodeScanner, null); Spacer(Modifier.width(10.dp)); Text(tr("Сканувати QR-код"))
            }
            OutlinedButton(onPaste, Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Filled.ContentPaste, null); Spacer(Modifier.width(10.dp)); Text(tr("Вставити код"))
            }
            OutlinedButton(onOpenFile, Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Filled.FileOpen, null); Spacer(Modifier.width(10.dp)); Text(tr("Відкрити файл розкладу"))
            }
            OutlinedButton(onCreate, Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Filled.EditCalendar, null); Spacer(Modifier.width(10.dp)); Text(tr("Скласти свій розклад"))
            }
        }
        Spacer(Modifier.height(16.dp))
        IconButton({ nav.push(Screen.Settings) }) { Icon(Icons.Filled.Settings, tr("Налаштування")) }
    }
}

/** Порожній розклад: головний екран без розкладу (лише свої блоки). */
private val BLANK = Schedule(id = "", labels = rozklad.app.o.core.Labels.NEUTRAL)

/** Головний екран, на якому ще нічого немає. */
@Composable
private fun EmptyHint(onAdd: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(tr("Тут поки порожньо"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(tr("Додайте розклад, таблицю, нотатку, чек-лист чи відлік — кожне стане окремим блоком на цьому екрані."),
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        Button(onAdd, Modifier.height(52.dp)) { Icon(Icons.Filled.Add, null); Spacer(Modifier.width(8.dp)); Text(tr("Додати")) }
    }
}

/** «Додати»: що можна покласти на головний екран. */
@Composable
private fun AddDialog(s: Schedule?, onScan: () -> Unit, onPaste: () -> Unit, onOpenFile: () -> Unit, onClose: () -> Unit) {
    val nav = LocalNav.current
    var schedule by remember { mutableStateOf(false) }
    fun block(kind: BlockKind, prefix: String, checks: List<rozklad.app.o.data.CheckItem> = emptyList()) {
        val id = prefix + "_" + System.currentTimeMillis()
        RozkladApp.store.updateSettings { it.copy(blocks = it.blocks + HomeBlock(id, kind.name, checks = checks)) }
        onClose(); nav.push(Screen.BlockEdit(id))
    }
    @Composable
    fun Item(title: String, sub: String, onClick: () -> Unit) {
        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (schedule) tr("Розклад") else tr("Додати")) },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                if (!schedule) {
                    val hasTime = s != null && (s.bells.isNotEmpty() || s.bellsByDay.isNotEmpty())
                    Item(tr("Розклад"), if (hasTime) tr("Змінити час, події, календар") else tr("Отримати QR-кодом, кодом чи файлом або скласти свій")) {
                        if (hasTime) { onClose(); nav.push(Screen.Editor()) } else schedule = true
                    }
                    Item(tr("Таблиця"), tr("Будь-які стовпці й рядки: покупки, тренування, контакти…")) { onClose(); nav.push(Screen.Editor(newTable = true)) }
                    Item(tr("Нотатка"), tr("Текст на головному екрані")) { block(BlockKind.TEXT, "text") }
                    Item(tr("Чек-лист"), tr("Пункти з галочками")) { block(BlockKind.CHECK, "check", listOf(rozklad.app.o.data.CheckItem(""))) }
                    Item(tr("Відлік"), tr("Скільки лишилося до дати й часу")) { block(BlockKind.COUNTDOWN, "count") }
                    Item(tr("Фото"), tr("Сітка з ваших фото")) { block(BlockKind.PHOTOS, "photos") }
                    Item(tr("Конвертер валют"), tr("Валюти й криптовалюти, рахує в обидва боки")) { block(BlockKind.FX, "fx") }
                } else {
                    Item(tr("Сканувати QR-код"), tr("Розклад з екрана іншого телефона")) { onClose(); onScan() }
                    Item(tr("Вставити код"), tr("Код, скопійований з повідомлення")) { onClose(); onPaste() }
                    Item(tr("Відкрити файл розкладу"), tr("Файл, надісланий у Telegram чи іншим способом")) { onClose(); onOpenFile() }
                    Item(tr("Скласти свій"), tr("Дні, час, події — з нуля")) { onClose(); nav.push(Screen.Editor()) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { androidx.compose.material3.TextButton(if (schedule) ({ schedule = false }) else onClose) { Text(if (schedule) tr("Назад") else tr("Скасувати")) } },
    )
}

/** Свої назви розкладу (подія, група, час…) — для всіх підписів головного екрана. */
val LocalNames = androidx.compose.runtime.staticCompositionLocalOf { rozklad.app.o.core.Labels.SCHOOL.shown() }

/** Форма блоку: свої кути (кожен окремо) або як у темі. */
@Composable
fun blockShape(b: HomeBlock?): androidx.compose.ui.graphics.Shape {
    val c = b?.style?.corners?.takeIf { it.size == 4 } ?: return MaterialTheme.shapes.large
    return RoundedCornerShape(c[0].dp, c[1].dp, c[2].dp, c[3].dp)
}

/** Вигляд блоку: розмір тексту, свої кольори, непрозорість, кути. */
@Composable
fun BlockCard(b: HomeBlock, title: String?, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg = b.style.bg?.let { Color(it.toInt()) } ?: cs.surfaceContainer
    val fg = b.style.fg?.let { Color(it.toInt()) } ?: cs.onSurface
    GlassSurface(Modifier.fillMaxWidth(), blockShape(b), bg, fg, ownAlpha = b.style.alpha / 100f) {
        // Без проміжків між елементами: рядки таблиці стикуються, лінії суцільні. Текстам — свої відступи (Gap).
        Column(Modifier.padding(14.dp)) {
            if (!title.isNullOrEmpty()) Text(title, Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.titleSmall, color = cs.primary, fontWeight = FontWeight.SemiBold)
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                    androidx.compose.ui.platform.LocalDensity.current.density,
                    androidx.compose.ui.platform.LocalDensity.current.fontScale * b.style.scale / 100f,
                ),
            ) { content() }
        }
    }
}

@Composable
private fun Today(s: Schedule, st: AppSettings, onAdd: () -> Unit) {
    val nav = LocalNav.current
    val clock = rememberMinuteClock()
    val today = clock.toLocalDate()
    val cls = st.cls?.takeIf { c -> s.classes.any { it.name == c } }
    val info = s.dayInfo(today, cls)
    val days = s.daysOf(cls).sorted().ifEmpty { listOf(today.dayOfWeek.value) }
    var day by remember(today, cls) { mutableIntStateOf(s.autoDay(today, cls)) }
    val todayDay = today.dayOfWeek.value.takeIf { info.active }
    val needClass = s.classes.size > 1 && cls == null
    val hasTime = s.bells.isNotEmpty() || s.bellsByDay.isNotEmpty()
    // повзунок днів — лише коли є що показувати по днях (час, події, таблиці з рядками на кожен день)
    val showDays = (hasTime && (s.classes.isNotEmpty() || s.days.size > 1)) || s.tables.any { it.byDay.isNotEmpty() }
    // Сторінки — лише коли вікно достатньо високе; у низькому (вікно 2×1, телефон боком, мала висота) —
    // список, де все гортається (інакше таблицям не лишалось місця між шапкою й повзунками)
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    // широке низьке вікно (довільне вікно, телефон боком, планшет): сторінки ліворуч, шапка й «Зараз» праворуч
    val twoPane = st.layout == "pages" && isWide(conf)
    val pages = st.layout == "pages" && (conf.screenHeightDp >= 560 || twoPane)

    // Над шпалерами — своє розтягування всієї сторінки (HomeScreen), вбудоване вимкнено
    val overscroll = if (LocalGlass.current != null) null else androidx.compose.foundation.LocalOverscrollConfiguration.current
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.LocalOverscrollConfiguration provides overscroll) {
        val ctx = DayCtx(s, cls, info, today, day, info.active && day == today.dayOfWeek.value, clock)
        val blocks = homeBlocks(s, st, cls)
        val rows = blockRows(blocks)
        if (rows.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp)) {
                Header(s, cls, today, onAdd) { nav.push(Screen.Settings) }
                EmptyHint(onAdd)
            }
        } else if (!pages) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item { Header(s, cls, today, onAdd) { nav.push(Screen.Settings) } }
                if (rozklad.app.o.data.TestClock.on) item { TestBanner(clock) }
                if (needClass) item { ClassPicker(s) }
                // перемикач днів — одразу після картки «Зараз» (або на початку, якщо її немає)
                val statusRow = rows.indexOfFirst { r -> r.any { it.blockKind == BlockKind.STATUS } }
                rows.forEachIndexed { i, r ->
                    item(r.joinToString("+") { it.id }) { BlockRow(r, ctx) }
                    if (showDays && i == statusRow) item("days") { DaySlider(days, days.indexOf(day).coerceAtLeast(0), todayDay) { k -> day = days[k] } }
                }
                if (showDays && statusRow < 0) item("days") { DaySlider(days, days.indexOf(day).coerceAtLeast(0), todayDay) { k -> day = days[k] } }
            }
        } else {
            // Режим сторінок: кожен ряд блоків — своя сторінка, гортати вбік. Якщо першим іде лише «Зараз» —
            // картка стоїть над сторінками. Унизу — повзунок сторінок і під ним повзунок днів.
            val fixedStatus = rows.firstOrNull()?.let { r -> r.size == 1 && r[0].blockKind == BlockKind.STATUS } == true
            val pageRows = if (fixedStatus) rows.drop(1) else rows
            val pager = androidx.compose.foundation.pager.rememberPagerState { pageRows.size }
            val pageAnchors = remember { HashMap<Int, GlassPage>() }
            // перехід повзунком: поки триває — «Стос» без розмиття (легко для відеокарти)
            val jumping = remember { androidx.compose.runtime.mutableStateOf(false) }
            val bounce = rememberSettleBounce(pager, st.pageEffect == "classic")
            // видима область гортача сторінок — по ній обрізається скло (межі окремої сторінки при ефектах зсунуті)
            val pagerCoords = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
            // поки сторінки рухаються (повороти не змінюють розміщення карток) — перемальовувати скло щокадру
            val glassNow = LocalGlass.current
            if (glassNow != null) LaunchedEffect(pager, glassNow) {
                while (true) {
                    androidx.compose.runtime.withFrameNanos { }
                    if (pager.isScrollInProgress || bounce.isRunning) glassNow.frame++
                }
            }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            // перший кадр — лише поточна сторінка (сусідні складаються одразу після нього): відкривається швидше
            var warm by remember { androidx.compose.runtime.mutableStateOf(false) }
            LaunchedEffect(Unit) { androidx.compose.runtime.withFrameNanos { }; androidx.compose.runtime.withFrameNanos { }; warm = true }
            // шапка, «Зараз» — над сторінками, а в широкому низькому вікні — праворуч від них
            val side: @Composable () -> Unit = {
                    Header(s, cls, today, onAdd) { nav.push(Screen.Settings) }
                    if (rozklad.app.o.data.TestClock.on) TestBanner(clock)
                    if (needClass) ClassPicker(s)
                    if (fixedStatus) BlockRow(rows[0], ctx)
            }
            val main: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
                androidx.compose.foundation.pager.HorizontalPager(
                    pager, Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { pagerCoords[0] = it }
                        .graphicsLayer { translationX = bounce.value }, beyondViewportPageCount = if (!warm) 0 else if (st.pageEffect == "stack") 2 else 1,
                    flingBehavior = pageFling(pager, st.pageEffect), key = { pageRows[it].joinToString("+") { b -> b.id } },
                ) { page ->
                    // до ефекту — «пласка» сторінка (outer), після — вміст усередині ефекту (inner)
                    val anchor = remember(st.pageEffect) {
                        GlassPage(viewport = { pagerCoords[0] }) {
                            val o = ((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(-1f, if (st.pageEffect == "stack") 2f else 1f)
                            pageFx(st.pageEffect, o, pager.layoutInfo.pageSize.toFloat())
                        }.also { a ->
                            // видно: поточна, та, що заходить (з першого ж пікселя), і в «Стосі» — нижня під поточною
                            val deep = if (st.pageEffect == "stack") 1.7f else 0.999f
                            a.visible = androidx.compose.runtime.derivedStateOf {
                                val o = (pager.currentPage - page) + pager.currentPageOffsetFraction
                                o > -0.999f && o < deep
                            }
                        }
                    }
                    // «Стос»: кожна сторінка записується в шар, щоб передня могла показати під склом розмиту нижню
                    val stack = st.pageEffect == "stack"
                    if (stack) {
                        val pages = pageAnchors
                        pages[page] = anchor
                        anchor.below = {
                            val lo = (pager.currentPage - (page - 1)) + pager.currentPageOffsetFraction
                            val me = (pager.currentPage - page) + pager.currentPageOffsetFraction
                            if (lo > 0.001f && lo < 1.6f && me < 0.6f) pages[page - 1] else null
                        }
                        // плавно: повністю — поки ця сторінка на місці чи заходить; згасає, коли вона сама відходить назад
                        anchor.belowAmount = {
                            val me = (pager.currentPage - page) + pager.currentPageOffsetFraction
                            val lo = me + 1f
                            val a = if (me <= 0f) 1f else (1f - me / 0.5f).coerceIn(0f, 1f)
                            val b = if (lo <= 0.05f) lo / 0.05f else 1f
                            (a * b).coerceIn(0f, 1f)
                        }
                    }
                    Box(Modifier.fillMaxSize().pageEffect(st.pageEffect, pager, page, anchor)) {
                        androidx.compose.runtime.CompositionLocalProvider(LocalGlassPage provides anchor, LocalPageVisible provides anchor.visible) {
                            // Довга таблиця гортається у вікні з такими ж заокругленими кутами, як у картки:
                            // край, за який вона заходить, лишається мʼяким, а не прямим. Обрізка — лише коли є що гортати
                            // (зайва обрізка під 3D-ефектами дорога для відеокарти).
                            val list = androidx.compose.foundation.lazy.rememberLazyListState()
                            val scrolls = list.canScrollForward || list.canScrollBackward
                            val row = pageRows[page]
                            val viewport = if (row.size == 1) blockShape(row[0]) else MaterialTheme.shapes.large
                            val borderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                            LazyColumn(
                                Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                                    // спершу рамка (поза обрізкою), всередині — обрізаний вміст
                                    .then(if (scrolls) Modifier.drawWithContent {
                                        drawContent()
                                        // Довга картка обрізана вікном прокрутки, вужчим на 1 dp: її власні краї (рамка)
                                        // сховані, а рамку вікна малюємо цілою, одним контуром. Раніше рамка складалася
                                        // з двох (картки й домальованих кутів) — на стику в кутах лишались «точки».
                                        val w = 1.dp.toPx()
                                        val outline = viewport.createOutline(androidx.compose.ui.geometry.Size(size.width - w, size.height - w), layoutDirection, this)
                                        translate(w / 2, w / 2) {
                                            drawOutline(outline, borderColor, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                                        }
                                    }.clip(insetShape(viewport, 1.dp)) else Modifier),
                                state = list,
                                // «посередині»: коротка сторінка стоїть по центру, довга гортається як завжди
                                verticalArrangement = if (st.pageAlign == "center") Arrangement.Center else Arrangement.Top,
                            ) {
                                item(page) { BlockRow(row, ctx) }
                            }
                        }
                    }
                }
            }
            val sliders: @Composable () -> Unit = {
                Column(Modifier.navigationBarsPadding().padding(start = if (twoPane) 0.dp else 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pageRows.size > 1) SegmentSlider(pageRows.map { r -> shortTitle(r[0], s) }, pager.currentPage, null,
                        position = pager.currentPage + pager.currentPageOffsetFraction, small = true) { i ->
                        scope.launch {
                            // далекий стрибок: проміжні сторінки не гортаються (це й гальмувало), анімується лише останній крок
                            jumping.value = true
                            try {
                                if (kotlin.math.abs(i - pager.currentPage) > 1) pager.scrollToPage(if (i > pager.currentPage) i - 1 else i + 1)
                                pager.animateScrollToPage(i)
                            } finally { jumping.value = false }
                        }
                    }
                    if (showDays) DaySlider(days, days.indexOf(day).coerceAtLeast(0), todayDay) { i -> day = days[i] }
                }
            }
            // широке низьке вікно: ліворуч — лише сторінки на всю висоту; праворуч — шапка, «Зараз» і повзунки
            if (twoPane) Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1.6f).fillMaxHeight().padding(top = 8.dp).navigationBarsPadding()) { main() }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(end = 12.dp, top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalNarrowHeader provides true) { side() }
                    sliders()
                }
            } else Column(Modifier.fillMaxSize()) {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { side() }
                main()
                sliders()
            }
        }
    }
}

/** Вікно помітно ширше, ніж вище (і не зовсім вузьке): дві колонки замість однієї. */
private fun isWide(c: android.content.res.Configuration) = c.screenWidthDp >= 360 && c.screenWidthDp > c.screenHeightDp * 1.25f

/** Усе, що треба блокам, щоб показати вибраний день. */
class DayCtx(
    val s: Schedule, val cls: String?, val info: rozklad.app.o.core.DayInfo, val today: LocalDate,
    val day: Int, val isToday: Boolean, val clock: LocalDateTime,
)

/** Ряд блоків: вужчі блоки (½, ¼…) стоять поруч, ширина — пропорційно до їхньої частки. */
@Composable
private fun BlockRow(r: List<HomeBlock>, ctx: DayCtx) {
    val used = r.sumOf { it.span.coerceIn(1, 4) }
    if (r.size == 1 && used >= 4) { BlockView(r[0], ctx); return }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        r.forEach { b -> Box(Modifier.weight(b.span.coerceIn(1, 4).toFloat())) { BlockView(b, ctx) } }
        // неповний ряд (напр. один блок ½) — решта місця лишається порожньою, блок не розтягується
        if (used < 4) androidx.compose.foundation.layout.Spacer(Modifier.weight((4 - used).toFloat()))
    }
}

/** Назва розкладу, дата, кнопка групи (як «9» у старому «Розкладі») і налаштування. */
@Composable
private fun Header(s: Schedule, cls: String?, today: LocalDate, onAdd: () -> Unit, onSettings: () -> Unit) {
    val library by rozklad.app.o.RozkladApp.store.library.collectAsState()
    var pick by remember { androidx.compose.runtime.mutableStateOf(false) }
    val narrow = LocalNarrowHeader.current
    // назва й дата; кілька розкладів — торкнутися назви, щоб перемкнутися
    val titleBlock: @Composable (Modifier) -> Unit = { m ->
        Column(m.padding(start = 4.dp).then(if (library.size > 1) Modifier.clickable { pick = true } else Modifier)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.title.ifEmpty { tr("Розклад") }, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    maxLines = if (narrow) 2 else 1, overflow = TextOverflow.Ellipsis)
                if (library.size > 1) Icon(Icons.Filled.ArrowDropDown, tr("Інший розклад"))
                androidx.compose.material3.DropdownMenu(pick, { pick = false }) {
                    library.forEach { r ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(r.title.ifEmpty { tr("Без назви") }, fontWeight = if (r.id == s.id) FontWeight.SemiBold else FontWeight.Normal) },
                            leadingIcon = { if (r.id == s.id) Icon(Icons.Filled.Check, null) },
                            onClick = { pick = false; if (r.id != s.id) rozklad.app.o.RozkladApp.store.switchSchedule(r.id) },
                        )
                    }
                }
            }
            Text(today.format(DATE).replace("ʼ", "’").replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val buttons: @Composable () -> Unit = {
        if (s.classes.size > 1) ClassButton(s, cls)
        IconButton(onAdd) { Icon(Icons.Filled.Add, tr("Додати")) }
        IconButton(onSettings) { Icon(Icons.Filled.Settings, tr("Налаштування")) }
    }
    if (narrow) {
        // вузька колонка: кнопки окремим рядком, назва й дата — на всю ширину (не ламаються посеред слова)
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) { buttons() }
            titleBlock(Modifier.fillMaxWidth())
        }
    } else Row(verticalAlignment = Alignment.CenterVertically) {
        titleBlock(Modifier.weight(1f))
        buttons()
    }
}

/** Кнопка з номером групи: натиснути — вибрати іншу групу. */
@Composable
private fun ClassButton(s: Schedule, cls: String?) {
    var open by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    Box {
        Surface(
            onClick = { open = true }, shape = MaterialTheme.shapes.medium,
            color = cs.surfaceContainerHigh.copy(alpha = if (LocalGlass.current != null) 0.88f else 1f),
            border = androidx.compose.foundation.BorderStroke(1.dp, cs.onSurface.copy(alpha = 0.14f)),
        ) {
            Text(cls ?: s.names.group, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), fontWeight = FontWeight.Bold)
        }
        androidx.compose.material3.DropdownMenu(open, { open = false }) {
            s.classes.forEach { c ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(c.name, fontWeight = if (c.name == cls) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { open = false; RozkladApp.store.updateSettings { it.copy(cls = c.name) } },
                    trailingIcon = if (c.name == cls) ({ Icon(Icons.Filled.Check, null) }) else null,
                )
            }
        }
    }
}

@Composable
private fun TestBanner(clock: LocalDateTime) {
    // щоб не сплутати з справжнім часом
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.medium) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Перевірка: уявний час · ") + DAY_SHORT[clock.dayOfWeek.value] + " " + clock.toLocalTime().toString().take(5),
                Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            androidx.compose.material3.TextButton({ rozklad.app.o.data.TestClock.off() }) { Text(tr("Вимкнути")) }
        }
    }
}

/**
 * Блоки головного екрана в порядку з налаштувань: картка «Зараз» (якщо її ще немає в списку — на початку),
 * блоки своїх таблиць (нові таблиці додаються в кінець). Лише ті, яким є що показати.
 */
private fun homeBlocks(s: Schedule, st: AppSettings, cls: String?): List<HomeBlock> {
    var list = st.blocks
    if (list.none { it.blockKind == BlockKind.STATUS }) list = listOf(HomeBlock("status", BlockKind.STATUS.name)) + list
    val shown = list.filter { it.blockKind == BlockKind.TABLE }.map { it.tableId }.toSet()
    list = list + s.tables.filter { it.id !in shown }.map { HomeBlock("t_" + it.id, BlockKind.TABLE.name, tableId = it.id) }
    return visibleBlocks(s, list, cls)
}

/** Розкласти блоки по рядах: поки сума часток ≤ 4, блоки стають поруч. */
private fun blockRows(blocks: List<HomeBlock>): List<List<HomeBlock>> {
    val rows = mutableListOf<MutableList<HomeBlock>>()
    var used = 4
    for (b in blocks) {
        val w = b.span.coerceIn(1, 4)
        if (used + w > 4) { rows += mutableListOf(b); used = w } else { rows.last() += b; used += w }
    }
    return rows
}

/** Блоки, які зараз є що показати. */
private fun visibleBlocks(s: Schedule, blocks: List<HomeBlock>, cls: String?): List<HomeBlock> = blocks.filter { b ->
    !b.hidden && when (b.blockKind) {
        BlockKind.TABLE -> s.tables.any { it.id == b.tableId }
        BlockKind.STATUS -> s.bells.isNotEmpty() || s.bellsByDay.isNotEmpty()
        BlockKind.BELLS -> s.bells.isNotEmpty() || s.bellsByDay.isNotEmpty()
        BlockKind.LESSONS -> s.classes.isNotEmpty() && cls != null
        BlockKind.YEAR -> s.terms.isNotEmpty() || s.holidays.isNotEmpty()
        BlockKind.MEALS -> s.meals.isNotEmpty()
        BlockKind.EVACUATION -> s.evacuation.isNotEmpty()
        BlockKind.DUTY -> s.duty.isNotEmpty()
        else -> true
    }
}

/** Коротка назва блоку для повзунка сторінок. */
private fun shortTitle(b: HomeBlock, s: Schedule): String = b.title.ifEmpty {
    when (b.blockKind) {
        BlockKind.STATUS -> s.names.now; BlockKind.BELLS -> s.names.times; BlockKind.LESSONS -> s.names.slots
        BlockKind.YEAR -> tr("Рік"); BlockKind.MEALS -> tr("Їжа"); BlockKind.EVACUATION -> tr("Евак."); BlockKind.DUTY -> tr("Черг.")
        BlockKind.PHOTOS -> tr("Фото"); BlockKind.FX -> tr("Валюти"); BlockKind.TEXT -> tr("Нотатка"); BlockKind.CHECK -> tr("Чек-лист"); BlockKind.COUNTDOWN -> tr("Відлік")
        BlockKind.TABLE -> s.tables.firstOrNull { it.id == b.tableId }?.title?.ifEmpty { null } ?: tr("Таблиця")
    }
}.take(9)

/** Один блок головного екрана для вибраного дня. */
@Composable
private fun BlockView(b: HomeBlock, ctx: DayCtx) {
    val s = ctx.s; val day = ctx.day; val cls = ctx.cls
    val bells = s.bellsFor(day)
    val lessons = s.lessonsOf(cls, day)
    val now: Now? = if (ctx.isToday) stateAt(ctx.clock.toLocalTime().toSecondOfDay(), bells, lessons) else null
    val n = s.names
    fun t(def: String?): String? = if (b.hideTitle) null else b.title.ifEmpty { def }
    androidx.compose.runtime.CompositionLocalProvider(LocalNames provides n) {
        when (b.blockKind) {
            BlockKind.STATUS -> StatusCard(s, cls, ctx.info, ctx.info.active, s.lessonsOf(cls, ctx.today.dayOfWeek.value),
                s.bellsFor(ctx.today.dayOfWeek.value), ctx.today, b)
            BlockKind.BELLS -> BlockCard(b, t(n.times + " · " + DAY_LOW[day])) { BellsTable(bells, lessons, now) }
            BlockKind.LESSONS -> BlockCard(b, t(n.slots + " · " + DAY_LOW[day])) { LessonsTable(bells, lessons, now) }
            BlockKind.YEAR -> BlockCard(b, t(tr("Календар"))) { YearBlock(s) }
            BlockKind.MEALS -> BlockCard(b, t(tr("Харчування"))) { MealsBlock(s, cls) }
            BlockKind.EVACUATION -> BlockCard(b, t(tr("Евакуація"))) { EvacuationBlock(s, cls) }
            BlockKind.DUTY -> BlockCard(b, t(tr("Чергування"))) { DutyBlock(s, cls) }
            BlockKind.PHOTOS -> BlockCard(b, t(null)) { PhotoGrid(b) }
            BlockKind.FX -> BlockCard(b, t(null)) { FxBlock(b) }
            BlockKind.TEXT -> BlockCard(b, t(null)) { Text(b.text.ifEmpty { tr("Порожня нотатка — напишіть її в налаштуваннях блоку.") }) }
            BlockKind.CHECK -> BlockCard(b, t(tr("Чек-лист"))) { CheckList(b) }
            BlockKind.COUNTDOWN -> BlockCard(b, t(tr("Відлік"))) { Countdown(b) }
            BlockKind.TABLE -> {
                val table = s.tables.firstOrNull { it.id == b.tableId } ?: return@CompositionLocalProvider
                BlockCard(b, t(table.title.ifEmpty { null })) { CustomTableView(table, day) }
            }
        }
    }
}

/** Своя таблиця: заголовки стовпців і рядки вибраного дня (або спільні). */
@Composable
private fun CustomTableView(t: rozklad.app.o.core.CustomTable, day: Int) {
    val rows = t.rowsFor(day)
    val cols = maxOf(t.columns.size, rows.maxOfOrNull { it.size } ?: 0)
    if (cols == 0 || (rows.isEmpty() && t.columns.isEmpty())) { Text(tr("Таблиця порожня")); return }
    val w = List(cols) { 1f }
    if (t.columns.any { it.isNotEmpty() }) TRow(List(cols) { t.columns.getOrElse(it) { "" } }, w, header = true)
    rows.forEachIndexed { i, r -> TRow(List(cols) { r.getOrElse(it) { "" } }, w, lastRow = i == rows.lastIndex) }
    if (rows.isEmpty()) Text(tr("Цього дня рядків немає"), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Чек-лист: пункти з галочками, відмічаються просто на головному екрані. */
@Composable
private fun CheckList(b: HomeBlock) {
    if (b.checks.isEmpty()) { Text(tr("Пунктів ще немає — додайте їх у налаштуваннях блоку."), color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val haptic = RozkladApp.store.settings.value.haptic
    b.checks.forEachIndexed { i, c ->
        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable {
                rozklad.app.o.data.Haptics.tick(ctx, haptic)
                RozkladApp.store.updateSettings { st ->
                    st.copy(blocks = st.blocks.map { x -> if (x.id != b.id) x else x.copy(checks = x.checks.mapIndexed { j, it -> if (j == i) it.copy(done = !it.done) else it }) })
                }
            }.padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Checkbox(c.done, null)
            Text(c.text, Modifier.weight(1f),
                color = if (c.done) MaterialTheme.colorScheme.onSurfaceVariant else androidx.compose.ui.graphics.Color.Unspecified,
                textDecoration = if (c.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
        }
    }
}

/** Відлік до вибраної миті: дні, години, хвилини, секунди. Коли настала — скільки минуло. */
@Composable
private fun Countdown(b: HomeBlock) {
    val target = runCatching { LocalDateTime.parse(b.target) }.getOrNull()
    if (target == null) { Text(tr("Виберіть дату й час у налаштуваннях блоку."), color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    val now = rememberClock()
    var left = java.time.Duration.between(now, target).seconds
    val past = left < 0
    if (past) left = -left
    Text((if (past) tr("Минуло з ") else tr("До ")) + target.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")),
        Modifier.padding(bottom = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    val d = left / 86400; left -= d * 86400
    val h = left / 3600; left -= h * 3600
    val m = left / 60
    val sec = left - m * 60
    Row {
        listOf(
            "$d" to plural(d, tr("день"), tr("дні"), tr("днів")), pad2s(h) to plural(h, tr("година"), tr("години"), tr("годин")),
            pad2s(m) to plural(m, tr("хвилина"), tr("хвилини"), tr("хвилин")), pad2s(sec) to plural(sec, tr("секунда"), tr("секунди"), tr("секунд")),
        ).forEach { (n, u) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(n, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(u, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ClassPicker(s: Schedule) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (s.labels == null) tr("Виберіть: %1", s.names.group.lowercase()) else tr("Оберіть: ") + s.names.group.lowercase(), fontWeight = FontWeight.SemiBold)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                s.classes.forEach { c ->
                    FilterChip(false, { RozkladApp.store.updateSettings { it.copy(cls = c.name) } }, label = { Text(c.name) })
                }
            }
        }
    }
}



/** Українські форми: 1 день, 2 дні, 5 днів. */
fun plural(n: Long, one: String, few: String, many: String): String {
    val a = n % 100
    val b = n % 10
    return if (a in 11..14) many else when (b) { 1L -> one; 2L, 3L, 4L -> few; else -> many }
}

@Composable
private fun Cell(label: String, value: String, modifier: Modifier, big: Boolean = true) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (value.isNotEmpty()) Text(value, style = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold)
    }
}

/** Що зараз — як у v9: дві клітинки, ліворуч живий відлік. */
@Composable
private fun StatusCard(s: Schedule, cls: String?, info: rozklad.app.o.core.DayInfo, isToday: Boolean, lessons: List<String>, bells: List<rozklad.app.o.core.Bell>, today: LocalDate, block: HomeBlock? = null) {
    val names = s.names
    val slot = names.slot.lowercase()
    val look = LocalLook.current
    val cs = MaterialTheme.colorScheme
    val tick = rememberClock()
    val now: Now? = if (isToday) stateAt(tick.toLocalTime().toSecondOfDay(), bells, lessons) else null
    fun name(i: Int) = lessons.getOrNull(i)?.takeIf { it.isNotEmpty() } ?: "${names.slot} ${i + 1}"
    val active = now is Now.Lesson
    // Як інші блоки: заголовок кольором акценту, клітинки розділені лініями, «далі» — окремим рядком під лінією
    data class St(val title: String, val big: String?, val cells: List<Pair<String, String>>, val next: String?, val bigCells: Boolean = true)
    val st = when {
        !info.active -> {
            val n = s.nextActiveDay(today, cls)
            St(tr("Сьогодні"), info.text, emptyList(), n?.let { tr("Далі: ") + DAY_LOW[it.dayOfWeek.value] + ", " + ddmm(it) } ?: tr("Розклад на цей рік завершено"))
        }
        now is Now.Lesson -> St("${names.now} · $slot ${now.cur + 1}", name(now.cur),
            listOf((if (now.last) tr("До кінця") else tr("До перерви")) to fmtLeft(now.leftSec),
                if (now.last) tr("Це") to tr("останній") else tr("Перерва") to tr("%1 хв", now.breakMin)),
            if (now.last) null else tr("Далі: ") + name(now.next))
        now is Now.Break -> St(tr("%1 · перерва", names.now), null,
            listOf(tr("До: %1 %2", slot, now.next + 1) to fmtLeft(now.leftSec), tr("Перерва") to tr("%1 хв", now.breakMin)),
            tr("Далі: ") + name(now.next) + tr(" о ") + bells[now.next].start)
        now is Now.Before -> St(tr("Сьогодні"), null,
            listOf(tr("До початку") to fmtLeft(now.leftSec), tr("Перше") to bells[now.next].start), tr("Перший: ") + name(now.next))
        now is Now.After -> St(tr("Сьогодні"), tr("На сьогодні все"), emptyList(),
            s.nextActiveDay(today, cls)?.let { tr("Далі ") + DAY_WHEN[it.dayOfWeek.value] })
        else -> St(tr("Сьогодні"), tr("Нічого немає"), emptyList(), null)
    }
    val lines = LocalTableLines.current
    val line = tableLineColor()
    GlassSurface(Modifier.fillMaxWidth(), blockShape(block),
        if (active) androidx.compose.ui.graphics.lerp(cs.surfaceContainer, look.now, 0.18f) else cs.surfaceContainer, cs.onSurface) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(st.title, Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.titleSmall, color = cs.primary, fontWeight = FontWeight.SemiBold)
            if (st.big != null) Text(st.big, Modifier.padding(start = 8.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (st.cells.isNotEmpty()) {
                if (lines) androidx.compose.material3.HorizontalDivider(color = line)
                Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                    st.cells.forEachIndexed { i, (label, value) ->
                        if (i > 0 && lines) androidx.compose.material3.VerticalDivider(color = line)
                        Cell(label, value, Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 10.dp), big = i == 0 || value.length <= 6)
                    }
                }
            }
            if (st.next != null) {
                if (lines) androidx.compose.material3.HorizontalDivider(color = line)
                Text(st.next, Modifier.padding(start = 8.dp, top = 10.dp, bottom = 2.dp), color = cs.onSurfaceVariant)
            }
            if (now != null && now !is Now.None && LocalDayBar.current) DayBar(bells, lessons, tick.toLocalTime().toSecondOfDay())
        }
    }
}

/** Та сама форма, але менша з усіх боків на [inset] (кути — на стільки ж менші). */
fun insetShape(base: androidx.compose.ui.graphics.Shape, inset: androidx.compose.ui.unit.Dp): androidx.compose.ui.graphics.Shape =
    object : androidx.compose.ui.graphics.Shape {
        override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                                   density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
            val i = with(density) { inset.toPx() }
            val o = base.createOutline(androidx.compose.ui.geometry.Size(size.width - 2 * i, size.height - 2 * i), layoutDirection, density)
            // скруглений прямокутник лишається скругленим прямокутником: таку обрізку відеокарта робить у рази
            // швидше, ніж за довільним контуром (на Mali це й гальмувало гортання довгих таблиць)
            return when (o) {
                is androidx.compose.ui.graphics.Outline.Rounded -> o.roundRect.let { r ->
                    androidx.compose.ui.graphics.Outline.Rounded(androidx.compose.ui.geometry.RoundRect(r.left + i, r.top + i, r.right + i, r.bottom + i,
                        r.topLeftCornerRadius, r.topRightCornerRadius, r.bottomRightCornerRadius, r.bottomLeftCornerRadius))
                }
                is androidx.compose.ui.graphics.Outline.Rectangle -> androidx.compose.ui.graphics.Outline.Rectangle(o.rect.translate(i, i))
                else -> androidx.compose.ui.graphics.Outline.Generic(androidx.compose.ui.graphics.Path().apply { addOutline(o); translate(androidx.compose.ui.geometry.Offset(i, i)) })
            }
        }
    }

/** Шапка у вузькій правій колонці: назва може переноситися на два рядки. */
val LocalNarrowHeader = androidx.compose.runtime.compositionLocalOf { false }
/** Низьке вікно: рядки таблиць щільніші (менше відступів зверху й знизу), щоб уміщалося більше. */
val LocalCompactRows = androidx.compose.runtime.compositionLocalOf { false }

/** Показувати смугу дня (налаштування; у прикладі в налаштуваннях — як вибрано). */
val LocalDayBar = androidx.compose.runtime.compositionLocalOf { true }

/**
 * Смуга дня: кожна подія — відрізок за своїм часом (перерви — проміжки), минулі — приглушеним акцентом,
 * теперішній заповнюється, наступний — тонкою рамкою акценту; тонка риска — «зараз». Під смугою — початок,
 * середина й кінець дня.
 */
@Composable
private fun DayBar(bells: List<rozklad.app.o.core.Bell>, lessons: List<String>, sec: Int) {
    val (first, last) = rozklad.app.o.core.span(lessons, bells.size)
    if (first < 0) return
    val look = LocalLook.current
    val cs = MaterialTheme.colorScheme
    val a = bells[first].startMin * 60f
    val z = bells[last].endMin * 60f
    if (z <= a) return
    val idle = cs.onSurface.copy(alpha = if (look.light) 0.12f else 0.16f)
    val done = cs.primary.copy(alpha = 0.45f)
    val acc = cs.primary
    val mark = cs.onSurface
    val mid = ((a + z) / 2f / 60f).toInt()
    fun hm(m: Int) = "%02d:%02d".format(m / 60, m % 60)
    val midLabel = hm((mid + 15) / 30 * 30)
    Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 2.dp)) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(10.dp)) {
            val w = size.width
            val h = 6.dp.toPx()
            val y = (size.height - h) / 2
            val gap = 1.5f.dp.toPx()
            val r = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
            fun x(t: Float) = (t - a) / (z - a) * w
            var nextShown = false
            for (i in first..last) {
                if (lessons.getOrNull(i).isNullOrEmpty()) continue
                val s0 = bells[i].startMin * 60f; val e0 = bells[i].endMin * 60f
                val x0 = x(s0); val x1 = maxOf(x0 + 2f, x(e0) - gap)
                val tl = androidx.compose.ui.geometry.Offset(x0, y)
                val sz = androidx.compose.ui.geometry.Size(x1 - x0, h)
                when {
                    sec >= e0 -> drawRoundRect(done, tl, sz, r)
                    sec >= s0 -> {
                        drawRoundRect(idle, tl, sz, r)
                        val f = ((sec - s0) / (e0 - s0)).coerceIn(0f, 1f)
                        drawRoundRect(acc, tl, androidx.compose.ui.geometry.Size(maxOf(2f, (x1 - x0) * f), h), r)
                    }
                    else -> {
                        drawRoundRect(idle, tl, sz, r)
                        if (!nextShown) {
                            nextShown = true
                            drawRoundRect(acc, tl, sz, r, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                        }
                    }
                }
            }
            if (sec > a && sec < z) {
                val xm = x(sec.toFloat())
                drawLine(mark, androidx.compose.ui.geometry.Offset(xm, 0f), androidx.compose.ui.geometry.Offset(xm, size.height), strokeWidth = 1.5f.dp.toPx())
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            val ts = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
            Text(bells[first].start, style = ts, color = cs.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(midLabel, style = ts, color = cs.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(bells[last].end, style = ts, color = cs.onSurfaceVariant)
        }
    }
}

/**
 * Рядок таблиці: клітинки з вагами, тонкі лінії між стовпцями й під рядком (налаштовується),
 * підсвітка «зараз» / «далі», заголовок — дрібніше й приглушено.
 */
@Composable
fun TRow(cells: List<String>, weights: List<Float>, nowRow: Boolean = false, nextRow: Boolean = false,
         header: Boolean = false, dim: Boolean = false, lastRow: Boolean = false) {
    val look = LocalLook.current
    val lines = LocalTableLines.current
    val line = tableLineColor()
    val bg = when {
        nowRow -> look.now.copy(alpha = 0.30f)
        nextRow -> look.next.copy(alpha = 0.22f)
        else -> Color.Transparent
    }
    val rad = (look.radius / 3).dp
    Column {
        Row(
            Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)
                .then(if (bg != Color.Transparent) Modifier.drawBehind {
                    // підсвітка на всю клітинку — від лінії до лінії, без порожніх проміжків
                    val inset = 0f
                    val r = androidx.compose.ui.geometry.CornerRadius(rad.toPx())
                    val tl = androidx.compose.ui.geometry.Offset(0f, inset)
                    val sz = androidx.compose.ui.geometry.Size(size.width, size.height - inset * 2)
                    drawRoundRect(bg, tl, sz, r)
                    if (nowRow) {
                        val sw = 1.5.dp.toPx()
                        drawRoundRect(look.now, tl + androidx.compose.ui.geometry.Offset(sw / 2, sw / 2),
                            androidx.compose.ui.geometry.Size(sz.width - sw, sz.height - sw), r,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
                    }
                } else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            cells.forEachIndexed { i, t0 ->
                if (i > 0 && lines) androidx.compose.material3.VerticalDivider(color = line)
                // «08:30–09:15» при великому шрифті переноситься лише після тире, а не посеред часу
                val t = if (TIME_RANGE.containsMatchIn(t0)) t0.replace(":", ":\u2060").replace("–", "–\u200B") else t0
                // вузький стовпець (номер) — менші відступи, щоб «№» не ставав «…»
                val narrow = weights.getOrElse(i) { 1f } < 0.5f
                Text(
                    t, Modifier.weight(weights.getOrElse(i) { 1f }).padding(horizontal = if (narrow) 4.dp else 8.dp, vertical = if (header) (if (LocalCompactRows.current) 4.dp else 6.dp) else if (LocalCompactRows.current) 6.dp else 10.dp),
                    style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyLarge,
                    fontWeight = when { header -> FontWeight.SemiBold; nowRow -> FontWeight.Bold; else -> FontWeight.Normal },
                    color = when {
                        header || dim -> MaterialTheme.colorScheme.onSurfaceVariant
                        i == 0 && cells.size > 2 -> MaterialTheme.colorScheme.primary
                        else -> androidx.compose.material3.LocalContentColor.current
                    },
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                    // номер — посередині вузького стовпця: однаково далеко від країв і ліній
                    textAlign = if (narrow) androidx.compose.ui.text.style.TextAlign.Center else null,
                )
            }
        }
        if (lines && !lastRow) androidx.compose.material3.HorizontalDivider(color = line)
    }
}

val W3 = listOf(0.35f, 1.45f, 1.8f)
private val TIME_RANGE = Regex("\\d{1,2}:\\d{2}–\\d{1,2}:\\d{2}")

@Composable
private fun BellsTable(bells: List<rozklad.app.o.core.Bell>, lessons: List<String>, now: Now?) {
    if (bells.isEmpty()) { Text(tr("Цього дня часу не задано")); return }
    TRow(listOf("№", tr("Час"), tr("Перерва")), W3, header = true)
    bells.forEachIndexed { i, b ->
        val brk = bells.getOrNull(i + 1)?.let { tr("%1 хв", it.startMin - b.endMin) } ?: "—"
        TRow(listOf("${i + 1}", "${b.start}–${b.end}", brk), W3, now?.isNow(i) == true, now?.isNext(i) == true, lastRow = i == bells.lastIndex)
    }
}

@Composable
private fun LessonsTable(bells: List<rozklad.app.o.core.Bell>, lessons: List<String>, now: Now?) {
    if (lessons.none { it.isNotEmpty() }) { Text(tr("Цього дня нічого немає")); return }
    val last = lessons.indexOfLast { it.isNotEmpty() }
    TRow(listOf("№", tr("Час"), LocalNames.current.slot), W3, header = true)
    for (i in 0..last) {
        val b = bells.getOrNull(i)
        TRow(listOf("${i + 1}", b?.let { "${it.start}–${it.end}" } ?: tr("без часу"), lessons[i].ifEmpty { tr("вікно") }),
            W3, now?.isNow(i) == true, now?.isNext(i) == true, dim = lessons[i].isEmpty(), lastRow = i == last)
    }
}

/** Канікули (і літні) з відліком — як yearEvents у v9. */
private data class Ev(val name: String, val from: LocalDate, val to: LocalDate?)

@Composable
private fun YearBlock(s: Schedule) {
    val clock = rememberClock()
    val today = clock.toLocalDate()
    val k = today.toString()
    val zone = java.time.ZoneId.systemDefault()
    val nowMs = clock.atZone(zone).toInstant().toEpochMilli()
    val events = buildList {
        s.holidays.forEach { add(Ev(it.name, LocalDate.parse(it.from), LocalDate.parse(it.to))) }
        // старий розклад: після останнього семестру — літо
        if (s.labels == null) s.terms.lastOrNull()?.let { add(Ev(tr("Літні канікули"), LocalDate.parse(it.to).plusDays(1), null)) }
    }.sortedBy { it.from }
    fun startMs(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
    data class Live(val ev: Ev, val now: Boolean, val target: Long)
    val live = events.mapNotNull { e ->
        val start = startMs(e.from)
        val end = e.to?.let { startMs(it.plusDays(1)) } ?: Long.MAX_VALUE
        when {
            nowMs < start -> Live(e, false, start)
            nowMs < end -> Live(e, true, if (end == Long.MAX_VALUE) 0 else end)
            else -> null
        }
    }
    if (s.year.isNotEmpty()) Text(s.year, Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    val first = live.firstOrNull()
    if (first == null) {
        Text(tr("Розклад на цей рік завершено"), Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    } else {
        val look = LocalLook.current
        val cs = MaterialTheme.colorScheme
        // відтінок акценту, щоб плашка не зливалася з карткою (на світлій темі обидві майже білі)
        val base = androidx.compose.ui.graphics.lerp(cs.surfaceContainerHighest, cs.primary, if (look.light) 0.10f else 0.08f)
        val glassAlpha = LocalGlass.current?.let { (1f - it.w.clear / 100f).coerceIn(0.05f, 1f) } ?: LocalPlainAlpha.current
        Surface(Modifier.padding(bottom = 6.dp), color = (if (first.now) androidx.compose.ui.graphics.lerp(base, look.now, 0.22f) else base).copy(alpha = maxOf(glassAlpha, 0.55f)),
            shape = MaterialTheme.shapes.medium, border = androidx.compose.foundation.BorderStroke(1.dp, cs.primary.copy(alpha = 0.25f))) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (first.now) first.ev.name + (if (first.target > 0) tr(" тривають. До кінця:") else tr(" тривають!"))
                    else first.ev.name + tr(", з ") + ddmm(first.ev.from) +
                        (first.ev.to?.let { " · " + days(java.time.temporal.ChronoUnit.DAYS.between(first.ev.from, it) + 1) } ?: ""),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                )
                if (first.target > 0) {
                    var left = (first.target - nowMs) / 1000
                    val d = left / 86400; left -= d * 86400
                    val h = left / 3600; left -= h * 3600
                    val m = left / 60
                    val sec = left - m * 60
                    Row {
                        listOf(
                            "$d" to plural(d, tr("день"), tr("дні"), tr("днів")), pad2s(h) to plural(h, tr("година"), tr("години"), tr("годин")),
                            pad2s(m) to plural(m, tr("хвилина"), tr("хвилини"), tr("хвилин")), pad2s(sec) to plural(sec, tr("секунда"), tr("секунди"), tr("секунд")),
                        ).forEach { (n, u) ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(n, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                                Text(u, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        val rest = live.drop(1)
        if (rest.isNotEmpty()) {
            val w = listOf(1.6f, 1.4f)
            rest.forEachIndexed { i, l ->
                var left = (l.target - nowMs) / 1000
                val d = left / 86400; left -= d * 86400
                val h = left / 3600; left -= h * 3600
                val m = left / 60
                TRow(listOf(l.ev.name.replace(tr(" канікули"), "") + tr("\nз ") + ddmm(l.ev.from) +
                    (l.ev.to?.let { ", " + days(java.time.temporal.ChronoUnit.DAYS.between(l.ev.from, it) + 1) } ?: ""), tr("%1 дн. %2:%3:%4", d, pad2s(h), pad2s(m), pad2s(left - m * 60))), w,
                    lastRow = i == rest.lastIndex)   // під останнім рядком — без лінії: далі йде роздільник
            }
        }
    }
    // таблиця періодів
    val nextHol = s.holidays.firstOrNull { it.from > k }
    val w2 = listOf(1.6f, 1.4f)
    // окремий розділ: відліки вище, таблиця періодів нижче
    Spacer(Modifier.height(10.dp))
    androidx.compose.material3.HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
    Spacer(Modifier.height(8.dp))
    TRow(listOf(tr("Період"), tr("Дати")), w2, header = true)
    s.terms.forEach { p -> TRow(listOf(p.name, datesWithLength(p.from, p.to, today)), w2, nowRow = k >= p.from && k <= p.to, dim = k > p.to) }
    if (s.holidays.isNotEmpty()) TRow(listOf(tr("Вихідні"), ""), w2, header = true)
    s.holidays.forEachIndexed { i, p ->
        TRow(listOf(p.name.replace(tr(" канікули"), ""), datesWithLength(p.from, p.to, today)), w2,
            nowRow = k >= p.from && k <= p.to, nextRow = nextHol == p, dim = k > p.to, lastRow = i == s.holidays.lastIndex)
    }
}

/**
 * Колір «решітки» таблиць: не колір теми (тёмно-червоний на темному фоні зливався), а колір тексту
 * з прозорістю — завжди контрастний і до фону, і до розмитих шпалер.
 */
@Composable
fun tableLineColor(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (LocalLook.current.light) 0.16f else 0.22f)

/** Скільки днів триває період (обидва краї включно). */
private fun lenDays(from: String, to: String): Long =
    java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(from), LocalDate.parse(to)) + 1

private fun days(n: Long) = "$n " + plural(n, tr("день"), tr("дні"), tr("днів"))

/** «01.09 – 25.12» і під ним скільки триває; для поточного — скільки ще лишилось. */
private fun datesWithLength(from: String, to: String, today: LocalDate): String {
    val total = lenDays(from, to)
    val k = today.toString()
    val tail = if (k >= from && k <= to) {
        val left = java.time.temporal.ChronoUnit.DAYS.between(today, LocalDate.parse(to)) + 1
        tr("ще %1 з %2", days(left), total)
    } else days(total)
    return ddmm(from) + " – " + ddmm(to) + "\n" + tail
}

private fun pad2s(v: Long) = if (v < 10) "0$v" else "$v"

private fun mine(list: List<String>, who: String, cls: String?): Boolean {
    if (cls == null) return false
    val key = classKey(cls)
    if (list.any { classKey(it) == key }) return true
    // «7-А, 7-Б» або «10–11»: групи в рядку
    val num = Regex("^\\d+").find(cls)?.value?.toIntOrNull()
    who.split(',').map { it.trim() }.forEach { part ->
        if (classKey(part) == key) return true
        val r = Regex("^(\\d+)\\s*[–-]\\s*(\\d+)").find(part)
        if (r != null && num != null && num in r.groupValues[1].toInt()..r.groupValues[2].toInt()) return true
    }
    return false
}


@Composable
private fun MealsBlock(s: Schedule, cls: String?) {
    val own = s.meals.firstOrNull { mine(it.cls, it.who, cls) }
    if (own != null) Text(tr("Для вас: о %1", own.time), Modifier.padding(bottom = 6.dp), fontWeight = FontWeight.SemiBold)
    val w = listOf(0.35f, 0.9f, 2f)
    TRow(listOf("№", tr("Час"), LocalNames.current.groups), w, header = true)
    s.meals.forEachIndexed { i, m -> TRow(listOf("${i + 1}", m.time, m.who), w, mine(m.cls, m.who, cls), lastRow = i == s.meals.lastIndex) }
}

@Composable
private fun EvacuationBlock(s: Schedule, cls: String?) {
    val w = listOf(1f, 1.8f)
    s.evacuation.forEach { f ->
        if (f.floor.isNotEmpty()) Text(f.floor, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        TRow(listOf(LocalNames.current.groups, tr("Маршрут")), w, header = true)
        f.rows.forEachIndexed { i, r -> TRow(listOf(r.who, r.route), w, mine(r.cls, r.who, cls), lastRow = i == f.rows.lastIndex) }
    }
}

@Composable
private fun DutyBlock(s: Schedule, cls: String?) {
    val ownDays = s.duty.filter { d -> d.items.any { cls != null && classKey(it.cls) == classKey(cls) } }.map { it.day }
    if (ownDays.isNotEmpty()) Text(tr("Ви чергуєте ") + ownDays.joinToString(", ") { DAY_WHEN[it] }, Modifier.padding(bottom = 6.dp), fontWeight = FontWeight.SemiBold)
    val w = listOf(1f, 1.8f)
    TRow(listOf(tr("День"), LocalNames.current.group + tr(" · де")), w, header = true)
    s.duty.forEachIndexed { di, d ->
        d.items.forEachIndexed { i, it0 ->
            TRow(listOf(if (i == 0) DAY_NAMES[d.day] else "", it0.cls + (if (it0.where.isNotEmpty()) " · " + it0.where else "")), w,
                cls != null && classKey(it0.cls) == classKey(cls), lastRow = di == s.duty.lastIndex && i == d.items.lastIndex)
        }
    }
}

/**
 * Живий приклад у налаштуваннях (як у v9): зменшена копія верху головного екрана з поточними
 * темою, шпалерами, прозорістю, розмиттям, лініями й підсвіткою. [block] — показати стиль цього блоку.
 */
@Composable
fun HomePreview(st: AppSettings, block: HomeBlock? = null, modifier: Modifier = Modifier) {
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val sw = conf.screenWidthDp.dp
    val sh = conf.screenHeightDp.dp
    val k = 0.42f                 // у скільки разів зменшено
    val shownPart = 0.52f         // яку частину висоти екрана видно
    val glass = rememberGlass(st)
    val cs = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .clip(RoundedCornerShape(15.dp))
                .layout { m, _ ->
                    val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(sw.roundToPx(), sh.roundToPx()))
                    layout((p.width * k).toInt(), (p.height * k * shownPart).toInt()) {
                        p.placeWithLayer(0, 0) { scaleX = k; scaleY = k; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f) }
                    }
                }
                .clip(RoundedCornerShape(36.dp))
                .background(cs.background)
                .border(6.dp, cs.outlineVariant, RoundedCornerShape(36.dp)),
        ) {
            GlassBox(glass, Modifier.fillMaxSize()) {
                androidx.compose.runtime.CompositionLocalProvider(LocalTableLines provides st.tableLines, LocalDayBar provides st.dayBar, LocalPlainAlpha provides (1f - st.plainClear / 100f).coerceIn(0.05f, 1f),
                    androidx.compose.material3.LocalContentColor provides cs.onBackground) {
                    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(tr("Приклад"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                        GlassSurface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large,
                            androidx.compose.ui.graphics.lerp(cs.surfaceContainerHigh, LocalLook.current.now, 0.22f), cs.onSurface) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(tr("Зараз: Зустріч"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Row {
                                    Cell(tr("До перерви"), "12:34", Modifier.weight(1f))
                                    Cell(tr("Далі"), tr("Обід"), Modifier.weight(1f), big = false)
                                }
                            }
                        }
                        BlockCard(block ?: HomeBlock("preview", BlockKind.BELLS.name), tr("Час")) {
                            val w = W3
                            TRow(listOf("№", tr("Час"), tr("Подія")), w, header = true)
                            TRow(listOf("1", "08:30–09:15", tr("Пошта")), w, dim = true)
                            TRow(listOf("2", "09:20–10:05", tr("Зустріч")), w, nowRow = true)
                            TRow(listOf("3", "10:20–11:05", tr("Обід")), w, nextRow = true)
                            TRow(listOf("4", "11:20–12:05", tr("Спорт")), w, lastRow = true)
                        }
                    }
                }
            }
        }
    }
}
