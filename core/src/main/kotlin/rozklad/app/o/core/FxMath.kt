package rozklad.app.o.core

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Рахунок конвертера валют. Ціна кожної валюти — у доларах за одиницю. У блоці до [MAX_PAIRS] пар,
 * і кожна рахує в обидва боки: що написано в одному полі, те перераховується в другому.
 */
object FxMath {
    /** Скільки пар валют може бути в одному блоці конвертера. */
    const val MAX_PAIRS = 3

    /** [amount] одиниць валюти з ціною [fromUsd] — у валюті з ціною [toUsd]; null, коли ціни немає. */
    fun convert(amount: Double, fromUsd: Double?, toUsd: Double?): Double? {
        if (fromUsd == null || toUsd == null || fromUsd <= 0.0 || toUsd <= 0.0 || !amount.isFinite()) return null
        return amount * fromUsd / toUsd
    }

    /** Число з поля: кома чи крапка, пробіли між розрядами не заважають; null — порожньо або не число. */
    fun parse(text: String): Double? {
        val t = text.filterNot { it.isWhitespace() || it == ' ' || it == ' ' }.replace(',', '.')
        if (t.isEmpty() || t == ".") return null
        return t.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
    }

    /** Що лишається в полі, поки людина пише: цифри й один роздільник (кома чи крапка), до 14 знаків. */
    fun clean(input: String): String {
        val out = StringBuilder()
        var sep = false
        for (ch in input) {
            if (out.length >= 14) break
            when {
                ch in '0'..'9' -> out.append(ch)
                (ch == ',' || ch == '.') && !sep -> { sep = true; out.append(ch) }
            }
        }
        return out.toString()
    }

    /**
     * Порахована сума для другого поля: без пробілів між розрядами (її можна правити далі), знаків після
     * коми — скільки має сенс для такої величини, нулі в кінці відкинуто: 45,15 · 0,0221 · 0,00002351.
     */
    fun field(v: Double, decimalSep: Char = ','): String {
        if (!v.isFinite() || v < 0.0) return ""
        val scale = when {
            v >= 1.0 -> 2
            v >= 0.01 -> 4
            else -> 8
        }
        val s = BigDecimal(v).setScale(scale, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
        return if (decimalSep == '.') s else s.replace('.', decimalSep)
    }

    /**
     * Нова пара до наявних ([pairs]: «з валюти» → «у валюту»): перша валюта з [all], якої ще немає серед
     * «з валюти», — у ту саму валюту, що й перша пара (USD → UAH, далі EUR → UAH, PLN → UAH…).
     */
    fun nextPair(pairs: List<Pair<String, String>>, all: List<String>): Pair<String, String> {
        val to = pairs.firstOrNull()?.second ?: all.firstOrNull { it == "UAH" } ?: all.last()
        val used = pairs.map { it.first }.toSet()
        val from = all.firstOrNull { it !in used && it != to } ?: all.firstOrNull { it != to } ?: to
        return from to to
    }
}
