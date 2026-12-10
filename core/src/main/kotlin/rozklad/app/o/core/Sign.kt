package rozklad.app.o.core

import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec

/**
 * Підпис автора: ECDSA P-256 + SHA-256. Підписує застосунок автора ключем, який не покидає його
 * телефон (Android Keystore); у розклад потрапляє лише відкритий ключ (65 байтів) і підпис
 * (64 байти). Підробити підпис без закритого ключа неможливо, а будь-яка зміна розкладу після
 * підпису його ламає.
 */
object Sign {
    private val p256: ECParameterSpec by lazy {
        AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }
            .getParameterSpec(ECParameterSpec::class.java)
    }

    /** Відкритий ключ із 65 байтів (0x04 ‖ x ‖ y). */
    fun publicKey(raw: ByteArray): PublicKey {
        require(raw.size == 65 && raw[0] == 4.toByte()) { tr("не ключ P-256") }
        val x = BigInteger(1, raw.copyOfRange(1, 33))
        val y = BigInteger(1, raw.copyOfRange(33, 65))
        return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(x, y), p256))
    }

    fun rawPublic(key: ECPublicKey): ByteArray =
        byteArrayOf(4) + fixed32(key.w.affineX) + fixed32(key.w.affineY)

    private fun fixed32(v: BigInteger): ByteArray {
        val b = v.toByteArray()
        return when {
            b.size == 32 -> b
            b.size > 32 -> b.copyOfRange(b.size - 32, b.size)
            else -> ByteArray(32 - b.size) + b
        }
    }

    /** Підпис у форматі DER (як його дає Android) → 64 байти r ‖ s. */
    fun derToRaw(der: ByteArray): ByteArray {
        var p = 0
        require(der[p++] == 0x30.toByte()) { tr("не DER") }
        var len = der[p++].toInt() and 0xFF
        if (len and 0x80 != 0) p += len and 0x7F
        fun int(): BigInteger {
            require(der[p++] == 0x02.toByte()) { tr("не DER") }
            len = der[p++].toInt() and 0xFF
            val v = BigInteger(1, der.copyOfRange(p, p + len))
            p += len
            return v
        }
        val r = int()
        val s = int()
        return fixed32(r) + fixed32(s)
    }

    fun rawToDer(raw: ByteArray): ByteArray {
        require(raw.size == 64)
        fun enc(v: ByteArray): ByteArray {
            var b = BigInteger(1, v).toByteArray()   // з нулем попереду, якщо старший біт = 1
            if (b.isEmpty()) b = byteArrayOf(0)
            return byteArrayOf(0x02, b.size.toByte()) + b
        }
        val body = enc(raw.copyOfRange(0, 32)) + enc(raw.copyOfRange(32, 64))
        return byteArrayOf(0x30, body.size.toByte()) + body
    }

    fun verify(data: ByteArray, signatureRaw64: ByteArray, publicKey65: ByteArray): Boolean = try {
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(publicKey(publicKey65))
            update(data)
            verify(rawToDer(signatureRaw64))
        }
    } catch (e: Exception) {
        false
    }

    /** Короткий «відбиток» ключа автора, щоб порівняти очима: «7F3A-91C2-04BD». */
    fun fingerprint(publicKey65: ByteArray): String {
        val h = MessageDigest.getInstance("SHA-256").digest(publicKey65)
        return (0 until 6).joinToString("") { "%02X".format(h[it]) }.chunked(4).joinToString("-")
    }
}
