package rozklad.app.o.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/**
 * «Уявний час» для перевірки: застосунок поводиться так, ніби зараз інший день і час
 * (напр. вівторок 9:39 — видно подію, відлік, підсвітку). Час далі йде як звичайно.
 * Не зберігається: після перезапуску застосунку — знову справжній час. Віджет теж іде за уявним.
 */
object TestClock {
    var shift by mutableStateOf<Duration?>(null)
        private set
    var day by mutableStateOf(2)        // 1 = пн … 7 = нд
        private set
    var time by mutableStateOf(LocalTime.of(9, 39))
        private set

    val on: Boolean get() = shift != null

    fun now(): LocalDateTime = shift?.let { LocalDateTime.now().plus(it) } ?: LocalDateTime.now()

    /** Увімкнути на найближчий такий день цього тижня (або сьогодні) о заданій годині. */
    fun set(day: Int, time: LocalTime) {
        this.day = day; this.time = time
        val real = LocalDateTime.now()
        val target = real.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.of(day))).atTime(time)
        shift = Duration.between(real, target)
        refreshWidget()
    }

    fun off() { shift = null; refreshWidget() }

    // віджет оновлюється за пів секунди після останньої зміни (повзунки години/хвилин дають багато змін)
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val refresh = Runnable {
        runCatching { rozklad.app.o.widget.WidgetUpdater.update(rozklad.app.o.RozkladApp.instance) }
    }
    private fun refreshWidget() { handler.removeCallbacks(refresh); handler.postDelayed(refresh, 500) }
}
