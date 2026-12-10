package rozklad.app.o.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FxMathTest {
    // ціни в доларах за одиницю, як їх зберігає застосунок (вигадані, але правдоподібні)
    private val usd = 1.0
    private val uah = 1.0 / 45.15
    private val btc = 95_000.0

    @Test
    fun `both directions give back the same amount`() {
        val dollars = FxMath.convert(1000.0, uah, usd)!!
        assertEquals("22,15", FxMath.field(dollars))
        assertEquals(1000.0, FxMath.convert(dollars, usd, uah)!!, 1e-9)
        assertEquals("45,15", FxMath.field(FxMath.convert(1.0, usd, uah)!!))
    }

    @Test
    fun `no price means nothing is counted`() {
        assertNull(FxMath.convert(1.0, null, uah))
        assertNull(FxMath.convert(1.0, usd, 0.0))
        assertNull(FxMath.convert(Double.NaN, usd, uah))
    }

    @Test
    fun `typed numbers are read with a comma, a dot or spaces between digits`() {
        assertEquals(1234.5, FxMath.parse("1 234,5"))
        assertEquals(1234.5, FxMath.parse("1234.5"))
        assertEquals(95000.0, FxMath.parse("95 000"))
        assertEquals(0.5, FxMath.parse(",5"))
        assertEquals(12.0, FxMath.parse("12,"))
        assertNull(FxMath.parse(""))
        assertNull(FxMath.parse(","))
        assertNull(FxMath.parse("1,2,3"))
    }

    @Test
    fun `a field keeps only digits and one separator`() {
        // друга кома не пишеться, цифри після неї — пишуться
        assertEquals("12,57", FxMath.clean("12,5,7"))
        assertEquals("100", FxMath.clean("1 0-0"))
        assertEquals("0.251", FxMath.clean("0.25.1"))
        assertEquals(14, FxMath.clean("1".repeat(30)).length)
    }

    @Test
    fun `counted amounts have as many decimals as make sense`() {
        assertEquals("4515", FxMath.field(4515.0))
        assertEquals("45,1", FxMath.field(45.1))
        assertEquals("0,0221", FxMath.field(0.02214))
        assertEquals("0,00002351", FxMath.field(0.000023512))
        assertEquals("0", FxMath.field(0.0))
        assertEquals("1.5", FxMath.field(1.5, '.'))
        assertEquals("", FxMath.field(-1.0))
        // гривні в біткоїн: дуже мала сума не стає нулем
        assertEquals("0,00010526", FxMath.field(FxMath.convert(451.5, uah, btc)!!))
    }

    @Test
    fun `a new pair takes a currency not used yet into the first pair's one`() {
        val all = listOf("USD", "EUR", "UAH", "PLN", "BTC")
        assertEquals("EUR" to "UAH", FxMath.nextPair(listOf("USD" to "UAH"), all))
        assertEquals("PLN" to "UAH", FxMath.nextPair(listOf("USD" to "UAH", "EUR" to "UAH"), all))
        assertEquals("USD" to "UAH", FxMath.nextPair(emptyList(), all))
        assertEquals("EUR" to "USD", FxMath.nextPair(listOf("UAH" to "USD"), all))
    }
}
