package rozklad.app.o.ui.home

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import rozklad.app.o.RozkladApp
import rozklad.app.o.core.DAY_SHORT
import rozklad.app.o.data.Haptics

/**
 * Перемикач днів-«повзунок» (як меню в Malachite):
 *  - натиснути на день — підсвітка плавно їде до нього, один легкий «тік»;
 *  - вести пальцем убік — підсвітка одразу йде за пальцем, «тік» на кожному новому дні;
 *  - рух угору-вниз віддається списку.
 *
 * [position] — поточне положення ззовні (у режимі сторінок — разом із гортанням сторінок).
 */
@Composable
fun DaySlider(days: List<Int>, selected: Int, today: Int?, position: Float? = null, onPick: (Int) -> Unit) =
    SegmentSlider(days.map { DAY_SHORT[it] }, selected, today?.let { days.indexOf(it) }?.takeIf { it >= 0 }, position, onPick = onPick)

/** Той самий повзунок для будь-яких підписів (дні, блоки на сторінках). [marked] — крапка під пунктом (сьогодні). */
@Composable
fun SegmentSlider(labels: List<String>, selected: Int, marked: Int? = null, position: Float? = null, small: Boolean = false, onPick: (Int) -> Unit) {
    if (labels.isEmpty()) return
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val haptic = RozkladApp.store.settings.value.haptic
    val glass = LocalGlass.current != null
    val pick by rememberUpdatedState(onPick)
    val sel by rememberUpdatedState(selected)
    val slop = LocalViewConfiguration.current.touchSlop
    // Підсвітка завжди стоїть по центру дня і плавно переїжджає від дня до дня — і при натисканні,
    // і коли ведеш пальцем (не «прилипає» до пальця, тож не смикається ні при затисканні, ні при відпусканні).
    val anim = remember { androidx.compose.animation.core.Animatable(selected.toFloat()) }
    androidx.compose.runtime.LaunchedEffect(selected) {
        anim.animateTo(selected.toFloat(), spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium))
    }
    val pos = position ?: anim.value
    val shape = MaterialTheme.shapes.medium

    // підсвітка «вкладена» в повзунок: її кути = кути повзунка мінус відступ, тож у крайніх положеннях вони збігаються
    val inset = 4.dp
    val pill = androidx.compose.foundation.shape.RoundedCornerShape((rozklad.app.o.ui.theme.LocalLook.current.radius.dp - inset).coerceAtLeast(0.dp))
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(if (small) 40.dp else 48.dp).clip(shape)
            .background(cs.surfaceContainerHigh.copy(alpha = if (glass) 0.88f else 1f))
            .border(1.dp, cs.onSurface.copy(alpha = 0.14f), shape),
    ) {
        val n = labels.size
        val segW = maxWidth / n
        val segPx = with(LocalDensity.current) { segW.toPx() }
        // Довгі назви при великому шрифті: усі назви однаково трохи менші (до 70 %), а не обрізані по краю
        val baseStyle = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyLarge
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val sidePx = with(LocalDensity.current) { (inset * 2 + 4.dp).toPx() }
        val labelStyle = remember(labels, segPx, baseStyle) {
            val widest = labels.maxOf { measurer.measure(it, baseStyle.copy(fontWeight = FontWeight.Bold), softWrap = false, maxLines = 1).size.width }
            val k = if (widest <= 0) 1f else ((segPx - sidePx) / widest).coerceIn(0.7f, 1f)
            if (k >= 1f) baseStyle else baseStyle.copy(fontSize = baseStyle.fontSize * k)
        }
        fun indexAt(x: Float) = (x / segPx).toInt().coerceIn(0, n - 1)

        // підсвітка вибраного дня
        Box(
            Modifier.width(segW).fillMaxHeight().padding(inset)
                .graphicsLayer { translationX = pos * segPx }
                .clip(pill).background(cs.primaryContainer),
        )
        Row(
            Modifier.fillMaxWidth().fillMaxHeight().pointerInput(n, segPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Без затримки: відпустили на місці — натиск; повели вбік — повзунок одразу йде за пальцем;
                    // повели вгору-вниз — це гортання списку, повзунок не заважає.
                    var last = sel
                    var dragging = false
                    while (true) {
                        val e = awaitPointerEvent()
                        val c = e.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) {
                            if (!dragging) {
                                val i = indexAt(down.position.x)
                                if (i != sel) { Haptics.tick(ctx, haptic); pick(i) }
                                c.consume()
                            }
                            break
                        }
                        val d = c.position - down.position
                        if (!dragging) {
                            if (kotlin.math.abs(d.y) > slop && kotlin.math.abs(d.y) > kotlin.math.abs(d.x)) break   // вертикально — список
                            if (kotlin.math.abs(d.x) > slop / 2) dragging = true else continue
                        }
                        c.consume()
                        val i = indexAt(c.position.x)
                        if (i != last) {
                            // «тік» на кожному дні, через який пройшов палець
                            val step = if (i > last) 1 else -1
                            var k = last
                            while (k != i) { k += step; Haptics.tick(ctx, haptic) }
                            last = i; pick(i)
                        }
                    }
                }
            },
        ) {
            labels.forEachIndexed { i, label ->
                val near = 1f - kotlin.math.abs(pos - i).coerceAtMost(1f)
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                    Text(label, Modifier.padding(horizontal = 2.dp), maxLines = 1, style = labelStyle,
                        softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, fontWeight = if (near > 0.5f) FontWeight.Bold else FontWeight.Medium,
                        color = androidx.compose.ui.graphics.lerp(cs.onSurfaceVariant, cs.onPrimaryContainer, near))
                    // сьогодні — крапка під днем (як у старому «Розкладі»)
                    if (!small) Box(Modifier.padding(top = 2.dp).size(4.dp).clip(CircleShape)
                        .background(if (i == marked) cs.primary else androidx.compose.ui.graphics.Color.Transparent))
                }
            }
        }
    }
}
