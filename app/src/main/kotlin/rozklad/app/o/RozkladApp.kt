package rozklad.app.o

import android.app.Application
import rozklad.app.o.data.Store

class RozkladApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        // падіння записуються в журнал помилок (кнопка «Надіслати журнал» у «Про застосунок»)
        rozklad.app.o.data.CrashLog.install(this)
        // Мова — до завантаження будь-чого: назви в enum/списках перекладаються при першому зверненні.
        val saved = runCatching {
            Regex("\"language\"\\s*:\\s*\"(\\w+)\"").find(java.io.File(filesDir, "settings.json").readText())?.groupValues?.get(1)
        }.getOrNull() ?: "uk"
        rozklad.app.o.core.I18n.lang = rozklad.app.o.core.I18n.resolve(saved, java.util.Locale.getDefault().language)
        store = Store(this)
    }

    companion object {
        lateinit var instance: RozkladApp
            private set
        lateinit var store: Store
            private set
    }
}
