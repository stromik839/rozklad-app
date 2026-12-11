package rozklad.app.o.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A long code goes as several QR codes; the scanner gathers them in any order. */
class QrPartsTest {
    private val code = "RZ2" + (1..1700).joinToString("") { "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"[it % 36].toString() }

    @Test
    fun aShortCodeStaysOne() = assertEquals(listOf("RZ2ABC"), Codes.split("RZ2ABC"))

    @Test
    fun partsComeTogetherInAnyOrder() {
        val parts = Codes.split(code)
        assertEquals(3, parts.size)
        val j = Codes.Joiner()
        assertNull(j.add(parts[2]))
        assertNull(j.add(parts[2]))
        assertNull(j.add(parts[0]))
        assertEquals(code, j.add(parts[1]))
    }

    @Test
    fun partsUseOnlyTheDensestQrCharacters() {
        Codes.split(code).forEach { p -> assert(p.all { it in "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ/:" }) }
    }
}
