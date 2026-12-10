package rozklad.app.o.data

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Журнал помилок: якщо застосунок упаде, причина (лише технічна — де саме в коді) записується
 * у файл усередині застосунку. Людина може надіслати журнал автору кнопкою в «Про застосунок».
 * Розкладу, нотаток чи інших даних у журналі немає.
 */
object CrashLog {
    private const val MAX = 64 * 1024
    private fun file(c: Context) = File(c.filesDir, "crash.log")

    /** Перехопити падіння: записати причину й далі віддати системі, як завжди. */
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching { write(app, "Падіння в потоці ${thread.name}", e) }
            previous?.uncaughtException(thread, e)
        }
    }

    /** Записати помилку, яку застосунок пережив, але її варто знати (не падіння). */
    fun note(context: Context, what: String, e: Throwable? = null) = runCatching { write(context.applicationContext, what, e) }

    @Synchronized
    private fun write(c: Context, what: String, e: Throwable?) {
        val f = file(c)
        val sw = StringWriter()
        e?.printStackTrace(PrintWriter(sw))
        val entry = "=== " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date()) + " · " + version(c) + "\n" +
            what + "\n" + sw.toString().take(16 * 1024) + "\n"
        val old = if (f.isFile) f.readText() else ""
        // лише останні записи: файл не росте без кінця
        f.writeText((old + entry).takeLast(MAX))
    }

    private fun version(c: Context) = runCatching {
        val p = c.packageManager.getPackageInfo(c.packageName, 0)
        @Suppress("DEPRECATION") "${p.versionName} (${if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()})"
    }.getOrDefault("?")

    fun hasErrors(c: Context): Boolean = file(c).let { it.isFile && it.length() > 0 }

    fun clear(c: Context) { file(c).delete() }

    /**
     * Текст для автора: телефон, Android, версія, екран, мова, падіння й останні рядки журналу
     * самого застосунку (Android дає застосунку читати лише власні записи).
     */
    fun report(c: Context): String {
        val dm = c.resources.displayMetrics
        val conf = c.resources.configuration
        val head = buildString {
            appendLine("Розклад " + version(c) + " · " + c.packageName)
            appendLine("Телефон: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.DISPLAY}")
            appendLine("Екран: ${dm.widthPixels}×${dm.heightPixels}, щільність ${dm.densityDpi} dpi, шрифт ×${conf.fontScale}, мова ${Locale.getDefault()}")
            appendLine("Час: " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(Date()))
        }
        val crashes = file(c).takeIf { it.isFile }?.readText()?.ifBlank { null } ?: "(падінь не записано)\n"
        val log = runCatching {
            val p = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "400", "-v", "time"))
            p.inputStream.bufferedReader().readText().also { p.destroy() }
        }.getOrDefault("").ifBlank { "(порожньо)" }
        return head + "\n--- Падіння ---\n" + crashes + "\n--- Останні записи журналу застосунку ---\n" + log.takeLast(48 * 1024)
    }

    /** Файл журналу для «Надіслати» (у теці, яку можна віддати іншому застосунку на читання). */
    fun reportFile(c: Context): File {
        val dir = File(c.cacheDir, "share").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date())
        return File(dir, "rozklad-log-$stamp.txt").apply { writeText(report(c)) }
    }
}
