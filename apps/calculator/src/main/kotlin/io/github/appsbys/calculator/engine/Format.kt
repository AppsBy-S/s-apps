package io.github.appsbys.calculator.engine

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

object NumberFormat {

    /** Significant digits shown for results. Fewer than the working precision hides rounding noise. */
    const val DISPLAY_DIGITS = 15

    /**
     * Formats a result as an expression the calculator can read back: plain notation for
     * ordinary sizes, otherwise scientific like "1.5E20" or "2E−9". Uses "−" for negatives.
     */
    fun format(value: BigDecimal, digits: Int = DISPLAY_DIGITS): String {
        if (value.signum() == 0) return "0"
        val rounded = value.round(MathContext(digits, RoundingMode.HALF_EVEN)).stripTrailingZeros()
        if (rounded.signum() == 0) return "0"
        val exponent = rounded.precision() - rounded.scale() - 1
        val text = if (exponent in -6 until digits) {
            rounded.toPlainString()
        } else {
            val mantissa = rounded.movePointLeft(exponent).stripTrailingZeros().toPlainString()
            mantissa + Symbols.EXPONENT + exponent
        }
        return text.replace('-', Symbols.MINUS)
    }

    /** Adds thousands separators to the integer part of every number in an expression, for display. */
    fun group(expression: String, separator: Char = ','): String {
        val out = StringBuilder(expression.length + 8)
        var i = 0
        while (i < expression.length) {
            val c = expression[i]
            if (!c.isDigit()) {
                out.append(c); i++; continue
            }
            var j = i
            while (j < expression.length && expression[j].isDigit()) j++
            val run = expression.substring(i, j)
            val prev = expression.getOrNull(i - 1)
            val inFractionOrExponent = prev == Symbols.DOT || prev == Symbols.EXPONENT ||
                (prev == Symbols.MINUS && expression.getOrNull(i - 2) == Symbols.EXPONENT)
            if (inFractionOrExponent || run.length <= 3) {
                out.append(run)
            } else {
                val first = run.length % 3
                if (first > 0) out.append(run, 0, first)
                var k = first
                while (k < run.length) {
                    if (k > 0) out.append(separator)
                    out.append(run, k, k + 3)
                    k += 3
                }
            }
            i = j
        }
        return out.toString()
    }
}
