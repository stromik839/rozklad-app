package rozklad.app.o.ui.home

import rozklad.app.o.core.tr

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithCache
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onGloballyPositioned
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collectLatest

/**
 * Ефекти перегортання сторінок — як «Transition effects» робочого столу HyperOS
 * (за схемами з самого лаунчера: assets/images/transition/transition_effect_*.svg):
 * класичний (з відскоком і без), куб, згасання, падіння, «ліва сторінка», обертання, стос.
 *
 * offset: 0 — сторінка на місці; > 0 — вона ліворуч (іде геть); < 0 — праворуч (заходить).
 */
/** Параметри одного шару ефекту — ті самі і для малювання сторінки, і для розрахунку скла під її картками. */
class PageFx(
    val tx: Float = 0f, val rotY: Float = 0f, val rotZ: Float = 0f, val scale: Float = 1f,
    val pivX: Float = 0.5f, val pivY: Float = 0.5f, val alpha: Float = 1f,
)

/** Ефект для зсуву сторінки o (-1..1) при ширині сторінки w. */
fun pageFx(effect: String, o: Float, w: Float): PageFx = when (effect) {
    // зовнішній куб: сторінка повертається навколо краю, що стикається з сусідньою
    "cube" -> PageFx(rotY = -o * 90f, pivX = if (o > 0) 1f else 0f)
    // сторінки їдуть як звичайно, але бічні меншають і блякнуть
    "fade" -> PageFx(scale = 1f - abs(o) * 0.15f, alpha = pageAlpha(effect, o))
    // як колесо: сторінки розгойдуються навколо точки далеко під екраном
    "fall" -> PageFx(rotZ = -o * 14f, pivY = 2.2f)
    // «внутрішній» куб: краї, де сторінки стикаються, йдуть углиб
    "left_page" -> PageFx(rotY = o * 55f, scale = 1f - abs(o) * 0.1f, pivX = if (o > 0) 1f else 0f)
    // переворот, як картка: сторінка стоїть на місці; видно лише одну сторону, тексти не накладаються
    "rotate" -> PageFx(tx = o * w, rotY = -o * 180f, scale = 1f - abs(o) * 0.16f, alpha = pageAlpha(effect, o))
    // стос: та, що йде, відступає назад (трохи вбік, меншає, ледь блякне й розмивається), нова наїжджає зверху
    // колода: кожна глибша сторінка відходить ще далі назад (менша, лівіша, блідіша)
    "stack" -> if (o > 0f) PageFx(tx = o * w * 0.75f, scale = 1f - o * 0.2f, alpha = pageAlpha(effect, o)) else PageFx()
    else -> PageFx() // classic, classic_no_overshoot — звичайний зсув
}

/** Відстань «камери» для 3D-поворотів (однакова для шару і для розрахунку скла). */
fun pageCamera(density: Float) = 12f * density

/** [light] — зараз іде швидкий програмний перехід (повзунок): у «Стосі» без розмиття, лише затемнення (у рази легше). */
fun Modifier.pageEffect(effect: String, state: PagerState, page: Int, anchor: GlassPage? = null, light: () -> Boolean = { false }): Modifier {
    fun off() = ((state.currentPage - page) + state.currentPageOffsetFraction).coerceIn(-1f, if (effect == "stack") 2f else 1f)
    return this
        .zIndex(
            when (effect) {
                "stack" -> page.toFloat()                         // нова наїжджає зверху
                else -> -abs((state.currentPage - page) + state.currentPageOffsetFraction)
            },
        )
        // до ефекту — «пласка» сторінка (для скла), після — вміст усередині ефекту
        .then(if (anchor != null) Modifier.onGloballyPositioned { anchor.outer = it } else Modifier)
        .graphicsLayer {
            val f = pageFx(effect, off(), size.width)
            cameraDistance = pageCamera(density)
            translationX = f.tx
            rotationY = f.rotY
            rotationZ = f.rotZ
            scaleX = f.scale; scaleY = f.scale
            transformOrigin = TransformOrigin(f.pivX, f.pivY)
            alpha = f.alpha
            // «Стос»: та, що відступає назад під передню, ще й розмивається (Android 12+)
            val o = off()
            // помірне розмиття, що плавно росте разом зі зсувом (без стрибка на початку)
            // «Стос»: нижня сторінка не прозора (інакше крізь неї проступають різкі шпалери), а затемнена й розмита.
            // Decal: за краями сторінки порожньо — розмиття не «розтягує» крайні пікселі.
            // Швидкість: ефект ступінчастий (8 кроків) і з кешу — не створюється заново щокадру, і відеокарта
            // не перераховує розмиття всієї сторінки на кожному кадрі гортання.
            renderEffect = null   // «Стос»: розмиття — нижче, у шарі половинної роздільності
        }
        // «Стос», швидко й без зміни вигляду: нижня сторінка малюється у власний шар у половинній роздільності,
        // розмивається там удвічі меншим радіусом і розтягується назад (як inputScale у бібліотеці Haze).
        // Розмиття й так прибирає дрібні деталі, тож на око те саме, а відеокарті — вчетверо менше пікселів.
        .then(if (effect == "stack" && android.os.Build.VERSION.SDK_INT >= 31) Modifier.drawWithCache {
            val layer = obtainGraphicsLayer()
            onDrawWithContent {
                val o = off()
                if (o <= 0.001f) { drawContent(); return@onDrawWithContent }
                val s = STACK_SCALE
                val lw = kotlin.math.ceil(size.width * s).toInt().coerceAtLeast(1)
                val lh = kotlin.math.ceil(size.height * s).toInt().coerceAtLeast(1)
                layer.record(androidx.compose.ui.unit.IntSize(lw, lh)) {
                    drawContext.transform.scale(s, s, androidx.compose.ui.geometry.Offset.Zero)
                    this@onDrawWithContent.drawContent()
                }
                if (android.os.Build.VERSION.SDK_INT >= 31) layer.renderEffect = stackEffect(o, density * s, false)
                drawContext.canvas.save()
                drawContext.transform.scale(1f / s, 1f / s, androidx.compose.ui.geometry.Offset.Zero)
                drawLayer(layer)
                drawContext.canvas.restore()
            }
        } else Modifier)
        .then(if (anchor != null) Modifier.onGloballyPositioned { anchor.inner = it } else Modifier)
}

private const val STACK_SCALE = 0.5f
private val stackFx = HashMap<Int, androidx.compose.ui.graphics.RenderEffect>()

/** Затемнення й розмиття нижньої сторінки «Стосу» для зсуву o (0..2), з кешу: пропорційно до зсуву, 16 дрібних кроків. */
@androidx.annotation.RequiresApi(31)
private fun stackEffect(o: Float, density: Float, light: Boolean): androidx.compose.ui.graphics.RenderEffect {
    val step = kotlin.math.round(minOf(o, 1f) * 16f).toInt().coerceIn(1, 16)
    return stackFx.getOrPut(step * 1000 + (density * 10).toInt() + (if (light) 100000 else 0)) {
        val q = step / 16f
        val r = q * 9f * density
        val k = 1f - q * 0.15f
        val dark = android.graphics.RenderEffect.createColorFilterEffect(android.graphics.ColorMatrixColorFilter(floatArrayOf(
            k, 0f, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
        if (light) dark.asComposeRenderEffect()
        else android.graphics.RenderEffect.createChainEffect(dark,
            android.graphics.RenderEffect.createBlurEffect(r, r, android.graphics.Shader.TileMode.DECAL)).asComposeRenderEffect()
    }
}

/** Прозорість сторінки в ефекті (та сама і для шару скла під її картками). o — зсув сторінки, -1..1. */
fun pageAlpha(effect: String, o: Float): Float = when (effect) {
    "fade" -> 1f - abs(o) * 0.75f
    "rotate" -> if (abs(o) < 0.5f) 1f else 0f
    "stack" -> if (o >= 1.7f) 0f else 1f   // зовсім закрита іншими — не малювати
    else -> 1f
}

/** Прилипання сторінки (без власного відскоку — відскок «класичного» робить [rememberSettleBounce]). */
@Composable
fun pageFling(state: PagerState, effect: String) = PagerDefaults.flingBehavior(
    state, snapAnimationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
)

/**
 * Відскок «класичного» ефекту: сторінка доїжджає, трохи проскакує далі й повертається — однаково
 * і при гортанні пальцем (там Android сам гасить пружину), і в прикладі в налаштуваннях.
 * Значення — зсув у пікселях для graphicsLayer.translationX усього гортача.
 */
@Composable
fun rememberSettleBounce(state: PagerState, enabled: Boolean): androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D> {
    val bounce = remember { androidx.compose.animation.core.Animatable(0f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val dragged = state.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(state, enabled) {
        if (!enabled) return@LaunchedEffect
        var settled = state.currentPage
        // Відскок запускається в мить, коли сторінка підʼїжджає до місця (а не після повної зупинки —
        // тоді він виглядав як окремий запізнілий поштовх).
        androidx.compose.runtime.snapshotFlow { state.targetPage }.collectLatest { target ->
            if (target == settled) return@collectLatest
            val dir = if (target > settled) 1 else -1
            androidx.compose.runtime.snapshotFlow { !dragged.value && (target - (state.currentPage + state.currentPageOffsetFraction)) * dir < 0.05f }
                .first { it }
            settled = target
            val v = with(density) { 700.dp.toPx() } * -dir
            bounce.snapTo(0f)
            bounce.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), initialVelocity = v)
        }
    }
    return bounce
}

/**
 * Маленький приклад ефекту в налаштуваннях: три сторінки гортаються туди-назад.
 * Змінив ефект — приклад одразу показує новий (з першої сторінки, без чекання).
 * Можна гортати й самому: поки тягнеш (і ще трохи після), сам приклад не гортає.
 */
@Composable
fun PageEffectDemo(effect: String, modifier: Modifier = Modifier) {
    val state = rememberPagerState { 3 }
    val bounce = rememberSettleBounce(state, effect == "classic")
    val dragged by state.interactionSource.collectIsDraggedAsState()
    var lastTouch by remember { mutableLongStateOf(0L) }
    LaunchedEffect(dragged) { if (dragged) lastTouch = System.currentTimeMillis() }
    LaunchedEffect(effect) {
        state.scrollToPage(0)
        var forward = true
        while (true) {
            if (System.currentTimeMillis() - lastTouch < 2500 || state.isScrollInProgress) { kotlinx.coroutines.delay(200); continue }
            val next = if (forward) state.currentPage + 1 else state.currentPage - 1
            state.animateScrollToPage(next, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
            if (state.currentPage == 2) forward = false
            if (state.currentPage == 0) forward = true
            kotlinx.coroutines.delay(900)
        }
    }
    val cs = MaterialTheme.colorScheme
    HorizontalPager(state, modifier.fillMaxWidth().height(150.dp).clip(MaterialTheme.shapes.large).background(cs.surfaceContainerLow)
        .graphicsLayer { translationX = bounce.value },
        beyondViewportPageCount = 1, flingBehavior = pageFling(state, effect)) { page ->
        Box(Modifier.fillMaxSize().pageEffect(effect, state, page).padding(10.dp)) {
            Column(
                Modifier.fillMaxSize().clip(MaterialTheme.shapes.medium)
                    .background(androidx.compose.ui.graphics.lerp(cs.primaryContainer, cs.tertiaryContainer, page / 2f)).padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                Text(listOf(tr("Час"), tr("Події"), tr("Календар"))[page], style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(tr("Сторінка %1 · можна гортати пальцем", page + 1), color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}


/**
 * «Стос» без важкого розмиття щокадру: поки сторінка спокійно лежить, у фоні один раз робиться її маленька
 * розмита копія. Коли сторінка відходить назад, живе зображення плавно змінюється цією копією (наскільки
 * зсунута — настільки розмита). Відеокарті лишається намалювати маленьку картинку замість розмиття всієї сторінки.
 */
@Composable
fun Modifier.stackSnapshot(state: PagerState, page: Int, enabled: Boolean): Modifier {
    if (!enabled) return this
    val layer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val snap = remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    val meta = remember { longArrayOf(0L, 0L) }   // [0] — коли зроблено копію, [1] — 1, поки робиться
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    return this.drawWithContent {
        val o = (state.currentPage - page) + state.currentPageOffsetFraction
        val q = o.coerceIn(0f, 1f)
        layer.record { this@drawWithContent.drawContent() }
        val now = System.currentTimeMillis()
        // лише коли сторінка спокійно стоїть на місці: інакше скло в ній намальоване тільки для видимої частини,
        // і на копії решта картки була б прозора (крізь неї проступали різкі шпалери)
        if (meta[1] == 0L && kotlin.math.abs(o) < 0.0005f && !state.isScrollInProgress && (snap.value == null || now - meta[0] > 4000L) && size.width > 0f) {
            meta[1] = 1L
            scope.launch {
                runCatching {
                    val img = layer.toImageBitmap().asAndroidBitmap()
                    val soft = if (img.config == android.graphics.Bitmap.Config.HARDWARE) img.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else img
                    val b = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { blurBitmap(soft, 22) }
                    snap.value = b.asImageBitmap()
                    meta[0] = System.currentTimeMillis()
                }
                meta[1] = 0L
            }
        }
        val b = snap.value
        // затемнення нижньої — прямо при малюванні (фільтр кольору), а не окремим шаром
        val dark = if (o > 0.001f) darkFilter(1f - minOf(o, 1.5f) * 0.15f) else null
        if (q <= 0.001f || b == null) {
            layer.alpha = 1f
            // копії ще немає (на цій сторінці ще не зупинялись): справжнє розмиття, як раніше — дорожче, але лише цей раз
            if (b == null && q > 0.001f && android.os.Build.VERSION.SDK_INT >= 31) { layer.colorFilter = null; layer.renderEffect = stackEffect(o, density, false) }
            else { layer.renderEffect = null; layer.colorFilter = dark }
            drawLayer(layer); return@drawWithContent
        }
        layer.renderEffect = null
        if (q < 0.999f) { layer.alpha = 1f - q; layer.colorFilter = dark; drawLayer(layer) }
        drawImage(b, srcOffset = androidx.compose.ui.unit.IntOffset.Zero, srcSize = androidx.compose.ui.unit.IntSize(b.width, b.height),
            dstOffset = androidx.compose.ui.unit.IntOffset.Zero, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
            alpha = q, colorFilter = dark, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)
    }
}

private val darkFilters = HashMap<Int, androidx.compose.ui.graphics.ColorFilter>()
private fun darkFilter(k: Float): androidx.compose.ui.graphics.ColorFilter {
    val step = (k * 40).toInt()
    return darkFilters.getOrPut(step) {
        val v = step / 40f
        androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToScale(v, v, v, 1f) })
    }
}
