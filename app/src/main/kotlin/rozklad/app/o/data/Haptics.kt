package rozklad.app.o.data

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Короткий «тік» при перемиканні дня. Сила — з налаштувань (0 — вимкнено). */
object Haptics {
    fun tick(context: Context, level: Int) {
        if (level <= 0) return
        runCatching {
            val v: Vibrator = if (Build.VERSION.SDK_INT >= 31)
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            else @Suppress("DEPRECATION") (context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
            if (!v.hasVibrator()) return
            // Готові ефекти системи (тік / клік / сильний клік) відчутно різні навіть там, де мотор не вміє
            // змінювати силу; інакше — різна тривалість.
            if (Build.VERSION.SDK_INT >= 29) {
                v.vibrate(VibrationEffect.createPredefined(when (level) {
                    1 -> VibrationEffect.EFFECT_TICK; 2 -> VibrationEffect.EFFECT_CLICK; else -> VibrationEffect.EFFECT_HEAVY_CLICK }))
            } else {
                val (ms, amp) = when (level) { 1 -> 8L to 60; 2 -> 18L to 160; else -> 35L to 255 }
                v.vibrate(VibrationEffect.createOneShot(ms, if (v.hasAmplitudeControl()) amp else VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }
}
