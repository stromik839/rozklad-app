package rozklad.app.o.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import rozklad.app.o.core.Schedule
import rozklad.app.o.core.Sign
import java.io.File
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.interfaces.ECPublicKey

val appJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

/**
 * Усе, що застосунок зберігає: розклад, налаштування, фото. Лише у власній теці застосунку
 * (інші застосунки її не бачать), запис — через тимчасовий файл, щоб збій посеред запису
 * нічого не зіпсував.
 */
class Store(private val context: Context) {
    private val dir = context.filesDir
    private val scheduleFile = File(dir, "schedule.json")
    private val settingsFile = File(dir, "settings.json")
    val photosDir: File = File(dir, "photos").apply { mkdirs() }

    private val _schedule = MutableStateFlow(readSchedule())
    val schedule: StateFlow<Schedule?> = _schedule.asStateFlow()

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun readSchedule(): Schedule? = runCatching {
        if (scheduleFile.isFile) appJson.decodeFromString(Schedule.serializer(), scheduleFile.readText()) else null
    }.getOrNull()

    private fun readSettings(): AppSettings = runCatching {
        if (settingsFile.isFile) appJson.decodeFromString(AppSettings.serializer(), settingsFile.readText()) else AppSettings()
    }.getOrElse { AppSettings() }

    private fun write(f: File, text: String) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(f)) {
            f.delete()
            tmp.renameTo(f)
        }
    }

    @Synchronized
    fun saveSchedule(s: Schedule?) {
        if (s == null) scheduleFile.delete() else write(scheduleFile, appJson.encodeToString(Schedule.serializer(), s))
        _schedule.value = s
        if (s != null && s.id.isNotEmpty()) { write(libFile(s.id), appJson.encodeToString(Schedule.serializer(), s)); _library.value = readLibrary() }
    }

    // ------------------------------------------------------------ «Мої розклади»

    /** Один збережений розклад у списку: id, назва і коротко, що в ньому. */
    data class Saved(val id: String, val title: String, val groups: Int, val author: String)

    /** Усі розклади, які були в телефоні (отримані чи складені): кожен — окремий файл у теці schedules. */
    private val libDir = File(dir, "schedules").apply { mkdirs() }

    /** Ім’я файла з id (id може прийти від іншої людини — лише безпечні символи). */
    private fun libFile(id: String): File {
        val safe = if (Regex("^[A-Za-z0-9_-]{1,40}$").matches(id)) id else "h" + Integer.toHexString(id.hashCode())
        return File(libDir, "$safe.json")
    }

    private fun readLib(f: File): Schedule? = runCatching { appJson.decodeFromString(Schedule.serializer(), f.readText()) }.getOrNull()

    private fun readLibrary(): List<Saved> = (libDir.listFiles { f -> f.name.endsWith(".json") } ?: emptyArray())
        .sortedBy { it.lastModified() }
        .mapNotNull { f -> readLib(f)?.let { Saved(it.id, it.title, it.classes.size, it.author?.name.orEmpty()) } }

    private val _library = MutableStateFlow(run {
        // розклад, що вже був до появи списку, теж у списку
        _schedule.value?.let { cur -> if (cur.id.isNotEmpty() && !libFile(cur.id).isFile) write(libFile(cur.id), appJson.encodeToString(Schedule.serializer(), cur)) }
        readLibrary()
    })
    val library: StateFlow<List<Saved>> = _library.asStateFlow()

    /**
     * Перемкнутися на інший розклад зі списку (або на жоден — для нового). Поточний лишається у списку;
     * вибрана група запам’ятовується для кожного розкладу окремо.
     */
    @Synchronized
    fun switchSchedule(id: String?) {
        val cur = _schedule.value
        val next = id?.let { readLib(libFile(it)) }
        updateSettings { st ->
            val by = if (cur != null && st.cls != null) st.clsBy + (cur.id to st.cls) else st.clsBy
            st.copy(clsBy = by, cls = next?.let { by[it.id] })
        }
        if (next == null) { scheduleFile.delete(); _schedule.value = null } else saveSchedule(next)
    }

    /** Прибрати розклад зі списку; якщо він зараз вибраний — перейти на інший (або ні на який). */
    @Synchronized
    fun deleteSchedule(id: String) {
        libFile(id).delete()
        _library.value = readLibrary()
        if (_schedule.value?.id == id) {
            scheduleFile.delete(); _schedule.value = null
            _library.value.lastOrNull()?.let { switchSchedule(it.id) }
        }
        updateSettings { it.copy(clsBy = it.clsBy - id) }
    }

    private val saver = java.util.concurrent.Executors.newSingleThreadScheduledExecutor()
    private var pendingSave: java.util.concurrent.ScheduledFuture<*>? = null

    /**
     * Нові налаштування діють одразу; файл пишеться за мить після останньої зміни
     * (повзунок дає десятки змін за секунду — не писати кожну).
     */
    fun updateSettings(f: (AppSettings) -> AppSettings) {
        synchronized(this) {
            val n = f(_settings.value)
            if (n == _settings.value) return
            _settings.value = n
            pendingSave?.cancel(false)
            pendingSave = saver.schedule({ flushSettings() }, 400, java.util.concurrent.TimeUnit.MILLISECONDS)
        }
    }

    /** Записати налаштування зараз (при виході із застосунку). */
    fun flushSettings() {
        val text = synchronized(this) {
            pendingSave?.cancel(false); pendingSave = null
            appJson.encodeToString(AppSettings.serializer(), _settings.value)
        }
        synchronized(settingsFile) { write(settingsFile, text) }
    }

    /** Фото (шпалери, блоки) — копія у теці застосунку. */
    fun newPhotoFile(prefix: String): File = File(photosDir, prefix + "_" + System.currentTimeMillis() + ".jpg")

    /** Фото, на які вже ніщо не посилається, видаляються (шпалери й блоки міняються). */
    fun cleanupPhotos() {
        val s = _settings.value
        val used = buildSet {
            s.wallpaper.file?.let { add(File(it).name) }
            // шпалери збережених стилів теж потрібні
            s.styles.forEach { t -> t.wallpaper.file?.let { add(File(it).name) } }
            s.blocks.forEach { b -> b.photos.forEach { add(File(it.file).name) } }
        }
        photosDir.listFiles()?.forEach { if (it.name !in used) it.delete() }
    }
}

/**
 * Ключ автора: створюється один раз в Android Keystore (захищене сховище телефону) і не може бути
 * скопійований звідти. Підписує розклад, яким ділиться автор; відкритий ключ іде разом із розкладом.
 */
object AuthorKey {
    private const val ALIAS = "rozklad-author"

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun ensure() {
        val ks = keyStore()
        if (ks.containsAlias(ALIAS)) return
        val g = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
        g.initialize(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                .setAlgorithmParameterSpec(java.security.spec.ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build(),
        )
        g.generateKeyPair()
    }

    /** Відкритий ключ автора (65 байтів). */
    fun publicKey(): ByteArray {
        ensure()
        val cert = keyStore().getCertificate(ALIAS)
        return Sign.rawPublic(cert.publicKey as ECPublicKey)
    }

    fun publicKeyB64(): String = Base64.encodeToString(publicKey(), Base64.NO_WRAP)

    /** Підпис тексту розкладу: 64 байти r ‖ s. */
    fun sign(json: String): ByteArray {
        ensure()
        val key = keyStore().getKey(ALIAS, null) as PrivateKey
        val der = Signature.getInstance("SHA256withECDSA").run {
            initSign(key)
            update(json.toByteArray(Charsets.UTF_8))
            sign()
        }
        return Sign.derToRaw(der)
    }

    fun fingerprint(): String = Sign.fingerprint(publicKey())
}

fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
fun unb64(s: String): ByteArray? = runCatching { Base64.decode(s, Base64.NO_WRAP) }.getOrNull()
