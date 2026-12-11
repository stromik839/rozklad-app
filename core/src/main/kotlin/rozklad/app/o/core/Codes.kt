package rozklad.app.o.core

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Коди розкладу для QR і пересилання текстом. Лише цифри й великі латинські літери: код не
 * ламається в месенджерах, не боїться зміни регістру, а в QR займає найменше місця.
 *
 * RZ1 (v9, без підпису): deflate(json) + CRC32(json) → основа 36. Лише читаємо — для переїзду
 * зі старого застосунку.
 * RZ2 (підписаний): deflate(json) | підпис 64 Б (r‖s, ECDSA P-256 над json) | ключ автора 65 Б |
 * CRC32(json) → основа 36.
 */
object Codes {
    const val RZ1 = "RZ1"
    const val RZ2 = "RZ2"
    private const val DIGITS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private val TAIL_CHARS = intArrayOf(0, 2, 4, 5, 7)
    /** Більшого розкладу не буває: захист від «бомби», що розпаковується в мегабайти. */
    const val MAX_JSON_BYTES = 256 * 1024
    private val CODE = Regex("RZ[12][0-9A-Z]{8,}")

    const val NOT_FOUND = "Тут немає коду розкладу. Скопіюйте код повністю."
    const val DAMAGED = "Код неповний або пошкоджений. Скопіюйте код ще раз — повністю."

    class Decoded(val json: String, val signature: ByteArray?, val authorKey: ByteArray?) {
        val signed: Boolean get() = signature != null && authorKey != null
        /** Підпис справжній: розклад склав власник [authorKey] і після нього ніхто нічого не змінив. */
        val verified: Boolean by lazy { signed && Sign.verify(json.toByteArray(Charsets.UTF_8), signature!!, authorKey!!) }
    }

    /**
     * Довгий код — кількома QR-кодами по черзі: один щільний QR великого розкладу камера не
     * розбирає. Частина: «RZP<номер>/<скільки>:<мітка>:<шматок>» — лише символи, які QR пише
     * найщільніше (цифри, великі літери, «/», «:»).
     */
    fun split(code: String, size: Int = PART_SIZE): List<String> {
        if (code.length <= size) return listOf(code)
        val chunks = code.chunked(size)
        val tag = (code.hashCode().toLong() and 0xFFFFFFL).toString(36).uppercase()
        return chunks.mapIndexed { i, c -> "RZP${i + 1}/${chunks.size}:$tag:$c" }
    }

    const val PART_SIZE = 600

    /** Збирає частини, відскановані в будь-якому порядку; повний код — коли є всі. */
    class Joiner {
        private var tag: String? = null
        private val parts = HashMap<Int, String>()
        var total = 0; private set
        val have: Int get() = parts.size

        /** Повний код, коли зібрано все; null — ще ні (або це не частина). */
        fun add(text: String): String? {
            val m = Regex("^RZP(\\d+)/(\\d+):([0-9A-Z]+):(.+)$").find(text.trim()) ?: return null
            val (i, n, t, c) = m.destructured
            if (t != tag) { tag = t; parts.clear(); total = n.toInt() }
            parts[i.toInt()] = c
            return if (parts.size == total && (1..total).all { it in parts }) (1..total).joinToString("") { parts[it]!! } else null
        }
    }

    fun isPart(text: String) = text.trim().startsWith("RZP")

    /** Найдовший код у тексті (повідомлення, вставлений текст), або null. */
    fun extract(text: String?): String? =
        text?.uppercase()?.let { t -> CODE.findAll(t).map { it.value }.maxByOrNull { it.length } }

    fun encodeSigned(json: String, signatureRaw64: ByteArray, publicKey65: ByteArray): String {
        require(signatureRaw64.size == 64 && publicKey65.size == 65)
        val raw = json.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        out.write(deflate(raw))
        out.write(signatureRaw64)
        out.write(publicKey65)
        out.write(crc(raw))
        return RZ2 + toBase36(out.toByteArray())
    }

    /** Старий формат без підпису (для тестів і для зворотної сумісності). */
    fun encodeUnsigned(json: String): String {
        val raw = json.toByteArray(Charsets.UTF_8)
        return RZ1 + toBase36(deflate(raw) + crc(raw))
    }

    /** JSON (і підпис, якщо є) з коду. Помилка — IllegalArgumentException зі зрозумілим текстом. */
    fun decode(text: String?): Decoded {
        val code = extract(text) ?: throw IllegalArgumentException(NOT_FOUND)
        val bytes = fromBase36(code.substring(3)) ?: throw IllegalArgumentException(DAMAGED)
        return if (code.startsWith(RZ2)) {
            if (bytes.size < 64 + 65 + 4 + 2) throw IllegalArgumentException(DAMAGED)
            val n = bytes.size
            val crcAt = n - 4
            val keyAt = crcAt - 65
            val sigAt = keyAt - 64
            val raw = inflate(bytes, sigAt)
            checkCrc(raw, bytes, crcAt)
            Decoded(String(raw, Charsets.UTF_8), bytes.copyOfRange(sigAt, keyAt), bytes.copyOfRange(keyAt, crcAt))
        } else {
            if (bytes.size < 6) throw IllegalArgumentException(DAMAGED)
            // розпакувальник сам зупиняється в кінці стиснутого потоку; CRC — останні 4 байти
            val raw = inflate(bytes, bytes.size)
            checkCrc(raw, bytes, bytes.size - 4)
            Decoded(String(raw, Charsets.UTF_8), null, null)
        }
    }

    private fun deflate(raw: ByteArray): ByteArray {
        val d = Deflater(Deflater.BEST_COMPRESSION, true)
        val out = ByteArrayOutputStream(raw.size / 3 + 16)
        try {
            d.setInput(raw)
            d.finish()
            val buf = ByteArray(4096)
            while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        } finally {
            d.end()
        }
        return out.toByteArray()
    }

    private fun inflate(bytes: ByteArray, len: Int): ByteArray {
        val inf = Inflater(true)
        val out = ByteArrayOutputStream(len * 4)
        try {
            // байт після потоку потрібен zlib у режимі без заголовка — даємо весь масив
            inf.setInput(bytes, 0, bytes.size)
            val buf = ByteArray(8192)
            while (!inf.finished()) {
                val n = inf.inflate(buf)
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) throw IllegalArgumentException(DAMAGED)
                out.write(buf, 0, n)
                if (out.size() > MAX_JSON_BYTES) throw IllegalArgumentException(tr("Код завеликий для розкладу."))
            }
            if (bytes.size - inf.remaining > len + 1) throw IllegalArgumentException(DAMAGED)
        } catch (e: DataFormatException) {
            throw IllegalArgumentException(DAMAGED)
        } finally {
            inf.end()
        }
        return out.toByteArray()
    }

    private fun crc(raw: ByteArray): ByteArray {
        val c = CRC32().apply { update(raw, 0, raw.size) }.value
        return byteArrayOf((c ushr 24).toByte(), (c ushr 16).toByte(), (c ushr 8).toByte(), c.toByte())
    }

    private fun checkCrc(raw: ByteArray, bytes: ByteArray, at: Int) {
        if (!crc(raw).contentEquals(bytes.copyOfRange(at, at + 4))) throw IllegalArgumentException(DAMAGED)
    }

    /* ---------------- основа 36 (як у v9: 5 байтів → 8 символів) ---------------- */

    fun toBase36(b: ByteArray): String {
        val s = StringBuilder(b.size * 8 / 5 + 8)
        val group = CharArray(8)
        var i = 0
        while (i < b.size) {
            val len = minOf(5, b.size - i)
            var v = 0L
            for (k in 0 until len) v = (v shl 8) or (b[i + k].toLong() and 0xFF)
            val chars = if (len == 5) 8 else TAIL_CHARS[len]
            for (k in chars - 1 downTo 0) {
                group[k] = DIGITS[(v % 36).toInt()]
                v /= 36
            }
            s.append(group, 0, chars)
            i += 5
        }
        return s.toString()
    }

    /** null — якщо довжина чи символи не можуть бути кодом. */
    fun fromBase36(s: String): ByteArray? {
        val full = s.length / 8
        val rest = s.length % 8
        val tailBytes = TAIL_CHARS.indexOf(rest)
        if (tailBytes < 0) return null
        val out = ByteArrayOutputStream(full * 5 + tailBytes)
        var p = 0
        fun group(chars: Int, bytes: Int): Boolean {
            var v = 0L
            for (k in 0 until chars) {
                val d = DIGITS.indexOf(s[p + k])
                if (d < 0) return false
                v = v * 36 + d
            }
            if (v ushr (bytes * 8) != 0L) return false
            for (k in bytes - 1 downTo 0) out.write(((v ushr (k * 8)) and 0xFF).toInt())
            p += chars
            return true
        }
        repeat(full) { if (!group(8, 5)) return null }
        if (tailBytes > 0 && !group(rest, tailBytes)) return null
        return out.toByteArray()
    }
}
