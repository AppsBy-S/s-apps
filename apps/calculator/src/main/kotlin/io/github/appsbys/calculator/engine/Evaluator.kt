package io.github.appsbys.calculator.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

enum class AngleUnit { Degrees, Radians }

/**
 * Evaluates calculator expressions with [BigDecimal], so basic arithmetic has no binary
 * floating point errors (0.1 + 0.2 = 0.3).
 *
 * Grammar, lowest precedence first:
 * ```
 * expr    := term (('+' | '−') term)*
 * term    := unary (('×' | '÷') unary | <implicit ×> unary)*
 * unary   := ('−' | '+') unary | power
 * power   := postfix ('^' unary)?          right associative, binds tighter than unary minus
 * postfix := primary ('!' | '%')*
 * primary := number | 'π' | 'e' | '(' expr ')' | function primary | '√' power
 * ```
 * "a + b%" and "a − b%" mean "a ± b percent of a", like most pocket calculators.
 * Trigonometric and logarithmic functions go through [Double] and are rounded to 15
 * significant digits, which is more than the display shows.
 */
class Evaluator(private val angleUnit: AngleUnit = AngleUnit.Radians) {

    fun evaluate(expression: String): BigDecimal {
        val tokens = Tokenizer.tokenize(expression)
        if (tokens.isEmpty()) throw CalcException(CalcError.Syntax)
        return try {
            checkRange(Parser(tokens).parse())
        } catch (_: ArithmeticException) {
            // BigDecimal gives up on results it can't represent at the working precision.
            throw CalcException(CalcError.Overflow)
        }
    }

    private inner class Parser(private val tokens: List<Token>) {
        private var pos = 0

        fun parse(): BigDecimal {
            val value = expr()
            if (pos != tokens.size) throw CalcException(CalcError.Syntax)
            return value
        }

        private fun peek(): Token? = tokens.getOrNull(pos)

        private fun isOp(c: Char): Boolean {
            val t = peek()
            return t is Token.Op && t.symbol == c
        }

        private fun expr(): BigDecimal {
            var (value, _) = term()
            while (true) {
                val plus = isOp(Symbols.PLUS)
                val minus = isOp(Symbols.MINUS)
                if (!plus && !minus) break
                pos++
                val (right, isPercent) = term()
                // a + b% = a + a·b/100
                val operand = if (isPercent) mul(value, right) else right
                value = if (plus) add(value, operand) else sub(value, operand)
            }
            return value
        }

        /** Returns the value and whether the whole term was a single percentage, like "10%". */
        private fun term(): Pair<BigDecimal, Boolean> {
            var (value, isPercent) = unary()
            while (true) {
                val t = peek() ?: break
                value = when {
                    t is Token.Op && t.symbol == Symbols.TIMES -> {
                        pos++; mul(value, unary().first)
                    }
                    t is Token.Op && t.symbol == Symbols.DIVIDE -> {
                        pos++; div(value, unary().first)
                    }
                    t.startsOperand() -> mul(value, unary().first) // implicit, e.g. 2π or 3(4)
                    else -> break
                }
                isPercent = false
            }
            return value to isPercent
        }

        private fun unary(): Pair<BigDecimal, Boolean> {
            if (isOp(Symbols.MINUS)) {
                pos++
                val (v, p) = unary()
                return v.negate() to p
            }
            if (isOp(Symbols.PLUS)) {
                pos++
                return unary()
            }
            return power()
        }

        private fun power(): Pair<BigDecimal, Boolean> {
            val (base, isPercent) = postfix()
            if (isOp(Symbols.POWER)) {
                pos++
                val exponent = unary().first
                return pow(base, exponent) to false
            }
            return base to isPercent
        }

        private fun postfix(): Pair<BigDecimal, Boolean> {
            var value = primary()
            var isPercent = false
            while (true) {
                when {
                    isOp(Symbols.FACTORIAL) -> {
                        pos++; value = factorial(value); isPercent = false
                    }
                    isOp(Symbols.PERCENT) -> {
                        pos++; value = value.divide(HUNDRED, MC); isPercent = true
                    }
                    else -> break
                }
            }
            return value to isPercent
        }

        private fun primary(): BigDecimal {
            val t = peek() ?: throw CalcException(CalcError.Syntax)
            pos++
            return when (t) {
                is Token.Number -> t.value
                is Token.Constant -> if (t.symbol == Symbols.PI) PI else E
                is Token.Open -> {
                    val v = expr()
                    if (peek() !is Token.Close) throw CalcException(CalcError.Syntax)
                    pos++
                    v
                }
                is Token.Function -> applyFunction(t.name, primary())
                is Token.Op -> if (t.symbol == Symbols.SQRT) {
                    sqrt(power().first)
                } else {
                    throw CalcException(CalcError.Syntax)
                }
                is Token.Close -> throw CalcException(CalcError.Syntax)
            }
        }
    }

    private fun applyFunction(name: String, x: BigDecimal): BigDecimal = when (name) {
        "sin" -> trig(x) { sin(it) }
        "cos" -> trig(x) { cos(it) }
        "tan" -> trig(x) { a ->
            val c = cos(a)
            if (c.signum() == 0) throw CalcException(CalcError.Domain)
            div(sin(a), c)
        }
        "asin" -> inverseTrig(x) { kotlin.math.asin(it) }
        "acos" -> inverseTrig(x) { kotlin.math.acos(it) }
        "atan" -> fromRadians(kotlin.math.atan(x.toDouble()))
        "ln" -> {
            if (x.signum() <= 0) throw CalcException(CalcError.Domain)
            fromDouble(logOf(x))
        }
        "log" -> {
            if (x.signum() <= 0) throw CalcException(CalcError.Domain)
            exactPowerOfTen(x)?.let { BigDecimal(it) } ?: fromDouble(logOf(x) / LN10)
        }
        else -> throw CalcException(CalcError.Syntax)
    }

    /** Natural log that also works for numbers outside the Double range. */
    private fun logOf(x: BigDecimal): Double {
        val digits = x.precision() - x.scale() // number of digits before the point
        val mantissa = x.movePointLeft(digits).toDouble() // in [0.1, 1)
        return kotlin.math.ln(mantissa) + digits * LN10
    }

    /** log10 of 10^n is exactly n. */
    private fun exactPowerOfTen(x: BigDecimal): Int? {
        val s = x.stripTrailingZeros()
        return if (s.unscaledValue() == BigInteger.ONE) -s.scale() else null
    }

    private inline fun trig(x: BigDecimal, f: (BigDecimal) -> BigDecimal): BigDecimal {
        // Reduce degrees exactly first so sin(180°), cos(90°)... come out as exact zeros.
        val radians = when (angleUnit) {
            AngleUnit.Degrees -> div(mul(x.remainder(FULL_TURN_DEGREES), PI), HALF_TURN_DEGREES)
            AngleUnit.Radians -> x
        }
        return f(radians)
    }

    private fun sin(radians: BigDecimal): BigDecimal = snap(fromDouble(kotlin.math.sin(reduce(radians))))
    private fun cos(radians: BigDecimal): BigDecimal = snap(fromDouble(kotlin.math.cos(reduce(radians))))

    /** Reduces an angle into [−2π, 2π] with full precision before handing it to Double. */
    private fun reduce(radians: BigDecimal): Double = try {
        radians.remainder(TWO_PI, MC).toDouble()
    } catch (_: ArithmeticException) {
        throw CalcException(CalcError.Domain) // angle too large to reduce meaningfully
    }

    private inline fun inverseTrig(x: BigDecimal, f: (Double) -> Double): BigDecimal {
        if (x.abs() > BigDecimal.ONE) throw CalcException(CalcError.Domain)
        return fromRadians(f(x.toDouble()))
    }

    private fun fromRadians(radians: Double): BigDecimal = fromDouble(
        when (angleUnit) {
            AngleUnit.Degrees -> Math.toDegrees(radians)
            AngleUnit.Radians -> radians
        },
    )

    /** Values this close to zero are floating point noise from sin/cos. */
    private fun snap(v: BigDecimal): BigDecimal = if (v.abs() < SNAP) BigDecimal.ZERO else v

    private fun fromDouble(d: Double): BigDecimal {
        if (d.isNaN()) throw CalcException(CalcError.Domain)
        if (d.isInfinite()) throw CalcException(CalcError.Overflow)
        return BigDecimal(d.toString()).round(TRANSCENDENTAL)
    }

    private fun pow(base: BigDecimal, exponent: BigDecimal): BigDecimal {
        val intExponent = exponent.toIntegerOrNull()
        if (intExponent != null && intExponent.abs() <= MAX_INT_EXPONENT) {
            val n = intExponent.toInt()
            if (base.signum() == 0 && n < 0) throw CalcException(CalcError.DivideByZero)
            if (n == 0) return BigDecimal.ONE
            // Guard against results with absurd exponents before computing them.
            val magnitude = (base.abs().precision() - base.abs().scale()).toLong() * n
            if (base.signum() != 0 && kotlin.math.abs(magnitude) > MAX_EXPONENT * 2) {
                throw CalcException(CalcError.Overflow)
            }
            return checkRange(base.pow(n, MC))
        }
        if (base.signum() < 0) throw CalcException(CalcError.Domain)
        if (base.signum() == 0) {
            if (exponent.signum() < 0) throw CalcException(CalcError.DivideByZero)
            return BigDecimal.ZERO
        }
        // b^y = e^(y·ln b)
        val result = kotlin.math.exp(exponent.toDouble() * logOf(base))
        if (result == 0.0) return BigDecimal.ZERO
        return fromDouble(result)
    }

    private fun factorial(x: BigDecimal): BigDecimal {
        val n = x.toIntegerOrNull() ?: throw CalcException(CalcError.Domain)
        if (n.signum() < 0) throw CalcException(CalcError.Domain)
        if (n > MAX_FACTORIAL) throw CalcException(CalcError.Overflow)
        var result = BigInteger.ONE
        for (i in 2..n.toInt()) result = result.multiply(BigInteger.valueOf(i.toLong()))
        return BigDecimal(result)
    }

    private fun sqrt(x: BigDecimal): BigDecimal {
        if (x.signum() < 0) throw CalcException(CalcError.Domain)
        if (x.signum() == 0) return BigDecimal.ZERO
        // Newton's method from a good initial guess.
        val d = x.toDouble()
        var guess = if (d.isFinite() && d > 0.0) {
            BigDecimal(kotlin.math.sqrt(d))
        } else {
            BigDecimal.ONE.movePointRight((x.precision() - x.scale()) / 2)
        }
        repeat(MAX_ITERATIONS) {
            val next = guess.add(x.divide(guess, MC)).divide(TWO, MC)
            if (next.compareTo(guess) == 0) return next
            guess = next
        }
        return guess
    }

    private fun add(a: BigDecimal, b: BigDecimal) = checkRange(a.add(b, MC))
    private fun sub(a: BigDecimal, b: BigDecimal) = checkRange(a.subtract(b, MC))
    private fun mul(a: BigDecimal, b: BigDecimal) = checkRange(a.multiply(b, MC))
    private fun div(a: BigDecimal, b: BigDecimal): BigDecimal {
        if (b.signum() == 0) throw CalcException(CalcError.DivideByZero)
        return checkRange(a.divide(b, MC))
    }

    private fun checkRange(v: BigDecimal): BigDecimal {
        if (v.signum() == 0) return BigDecimal.ZERO
        val exponent = v.precision().toLong() - v.scale()
        if (exponent > MAX_EXPONENT) throw CalcException(CalcError.Overflow)
        if (exponent < -MAX_EXPONENT) return BigDecimal.ZERO // underflow
        return v
    }

    private fun BigDecimal.toIntegerOrNull(): BigInteger? = try {
        stripTrailingZeros().toBigIntegerExact()
    } catch (_: ArithmeticException) {
        null
    }

    companion object {
        /** Working precision: 34 significant digits (IEEE 754 decimal128). */
        val MC: MathContext = MathContext.DECIMAL128
        private val TRANSCENDENTAL = MathContext(15, RoundingMode.HALF_EVEN)

        val PI = BigDecimal("3.141592653589793238462643383279502884197")
        val E = BigDecimal("2.718281828459045235360287471352662497757")
        private val TWO_PI = PI.multiply(BigDecimal(2))
        private val TWO = BigDecimal(2)
        private val HUNDRED = BigDecimal(100)
        private val FULL_TURN_DEGREES = BigDecimal(360)
        private val HALF_TURN_DEGREES = BigDecimal(180)
        private val SNAP = BigDecimal("1E-14")
        private val LN10 = kotlin.math.ln(10.0)
        private val MAX_INT_EXPONENT = BigInteger.valueOf(100_000)
        private val MAX_FACTORIAL = BigInteger.valueOf(3_000)
        private const val MAX_EXPONENT = 10_000L
        private const val MAX_ITERATIONS = 200
    }
}
