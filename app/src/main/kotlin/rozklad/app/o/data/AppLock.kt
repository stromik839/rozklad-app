package rozklad.app.o.data

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Base64
import androidx.compose.runtime.mutableStateOf
import kotlinx.serialization.Serializable
import rozklad.app.o.RozkladApp
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Захист застосунку PIN-кодом або паролем (і відбитком пальця, якщо він є в телефоні).
 *
 * Самого пароля ніде немає: зберігається лише сіль і повільний відбиток пароля (PBKDF2), окремо від
 * налаштувань, тож він не потрапляє ні в «Поділитися», ні в журнали. Після кількох помилок застосунок
 * змушує почекати — підбирати PIN довго.
 */
object AppLock {
    @Serializable
    data class Conf(
        val salt: String,
        val hash: String,
        val iter: Int = ITER,
        /** true — PIN-код (лише цифри), false — пароль. */
        val pin: Boolean = true,
        /** Відкривати відбитком пальця. */
        val bio: Boolean = false,
        /** Коли блокувати, секунд після виходу: 0 — одразу, -1 — лише при новому запуску. */
        val after: Int = 0,
        val fails: Int = 0,
        /** Коли була остання помилка (мс від 1970). */
        val failAt: Long = 0,
    )

    private const val ITER = 120_000
    private fun file(c: Context = RozkladApp.instance) = File(c.filesDir, "lock.json")

    val conf = mutableStateOf(read())

    /** Застосунок закритий замком. На початку — якщо захист увімкнено. */
    val locked = mutableStateOf(conf.value != null)

    val enabled: Boolean get() = conf.value != null

    /** Скільки разів екран замка з’являвся: щоразу він починає з чистого поля й знову питає відбиток. */
    val shown = mutableStateOf(0)

    private var hiddenAt = 0L
    private var awayUntil = 0L

    private fun read(): Conf? = runCatching {
        val f = file()
        if (f.isFile) appJson.decodeFromString(Conf.serializer(), f.readText()) else null
    }.getOrNull()

    private fun save(c: Conf?) {
        val f = file()
        if (c == null) f.delete()
        else {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(appJson.encodeToString(Conf.serializer(), c))
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
        conf.value = c
    }

    private fun derive(pw: CharArray, salt: ByteArray, iter: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pw, salt, iter, 256)).encoded

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)

    /** Поставити (або змінити) PIN-код чи пароль. Повільно — не з головного потоку. */
    fun setSecret(pw: CharArray, pin: Boolean) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val old = conf.value
        save(Conf(b64(salt), b64(derive(pw, salt, ITER)), ITER, pin, bio = old?.bio ?: false, after = old?.after ?: 0))
        locked.value = false
    }

    /** Скільки секунд ще чекати після помилок (0 — можна вводити). */
    fun waitSec(now: Long = System.currentTimeMillis()): Int {
        val c = conf.value ?: return 0
        if (c.fails < 5) return 0
        val pause = 30_000L shl minOf(c.fails - 5, 5)  // 30 с, 1 хв, 2 хв … до 16 хв
        val left = c.failAt + pause - now
        return if (left > 0) ((left + 999) / 1000).toInt() else 0
    }

    /** Перевірити PIN-код чи пароль. Повільно — не з головного потоку. */
    fun check(pw: CharArray): Boolean {
        val c = conf.value ?: return true
        if (waitSec() > 0) return false
        val ok = runCatching {
            MessageDigest.isEqual(derive(pw, Base64.decode(c.salt, Base64.NO_WRAP), c.iter), Base64.decode(c.hash, Base64.NO_WRAP))
        }.getOrDefault(false)
        save(if (ok) c.copy(fails = 0, failAt = 0) else c.copy(fails = c.fails + 1, failAt = System.currentTimeMillis()))
        return ok
    }

    fun unlock() { locked.value = false }

    /** Вимкнути захист (пароль уже перевірено). */
    fun disable() { save(null); locked.value = false }

    fun update(f: (Conf) -> Conf) { conf.value?.let { save(f(it)) } }

    /**
     * Застосунок сам відкриває інше вікно (камера, вибір файла чи фото, «Надіслати»): повернення
     * протягом кількох хвилин не замикає його.
     */
    fun goingAway() { awayUntil = SystemClock.elapsedRealtime() + 5 * 60_000L }

    /** Вікно відбитка відкрите (на деяких телефонах це окреме вікно: застосунок ніби «виходить» і «повертається»). */
    @Volatile private var prompting = false
    @Volatile private var promptClosedAt = 0L

    fun onHidden() { if (!prompting) hiddenAt = SystemClock.elapsedRealtime() }

    fun onShown() {
        val c = conf.value ?: return
        val now = SystemClock.elapsedRealtime()
        val away = now < awayUntil
        awayUntil = 0
        // повернення з вікна відбитка — не вихід із застосунку: не замикати й не питати відбиток ще раз
        if (prompting || now - promptClosedAt < 2000L) return
        if (!locked.value && hiddenAt != 0L && !away && c.after >= 0 && now - hiddenAt >= c.after * 1000L) locked.value = true
        if (locked.value) shown.value++
    }

    /** У телефоні налаштовано відбиток (чи обличчя) і Android дозволяє ним відкривати застосунки (10+). */
    fun biometricAvailable(context: Context): Boolean = Build.VERSION.SDK_INT >= 29 && runCatching {
        val bm = context.getSystemService(android.hardware.biometrics.BiometricManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= 30)
            bm.canAuthenticate(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS
        else @Suppress("DEPRECATION") (bm.canAuthenticate() == android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS)
    }.getOrDefault(false)

    /** Системне вікно відбитка. [ok] — палець підійшов. */
    fun askBiometric(activity: android.app.Activity, title: String, cancel: String, onCancel: () -> Unit = {}, ok: () -> Unit) {
        if (Build.VERSION.SDK_INT < 29) return
        fun closed() { prompting = false; promptClosedAt = SystemClock.elapsedRealtime() }
        prompting = true
        runCatching {
            val b = android.hardware.biometrics.BiometricPrompt.Builder(activity).setTitle(title)
                .setNegativeButton(cancel, activity.mainExecutor) { _, _ -> closed(); onCancel() }
            if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG)
            b.build().authenticate(android.os.CancellationSignal(), activity.mainExecutor,
                object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) { closed(); ok() }
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) { closed(); onCancel() }
                })
        }.onFailure { closed() }
    }
}
