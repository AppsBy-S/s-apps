package io.github.appsbys.calculator.engine

/**
 * Pure editing rules for the expression line, kept free of Android so they are easy to reason about.
 * Every function takes the current expression and returns the new one.
 */
object Editor {

    private const val OPERAND_END = "0123456789.)%!πe"

    fun endsWithOperand(expr: String): Boolean = expr.isNotEmpty() && expr.last() in OPERAND_END

    fun appendDigit(expr: String, digit: Char): String {
        val number = trailingNumber(expr)
        // Replace a lone leading zero: "0" → "7", "3+0" → "3+7".
        if (number == "0") return expr.dropLast(1) + digit
        return expr + digit
    }

    fun appendDot(expr: String): String {
        val number = trailingNumber(expr)
        if (Symbols.DOT in number || Symbols.EXPONENT in expr.takeLast(number.length + 2)) return expr
        return if (number.isEmpty()) expr + "0." else expr + Symbols.DOT
    }

    fun appendOperator(expr: String, op: Char): String {
        if (expr.isEmpty()) return if (op == Symbols.MINUS) expr + op else expr
        val last = expr.last()
        if (last == '(' || last == Symbols.SQRT || expr.endsWithFunction()) {
            return if (op == Symbols.MINUS) expr + op else expr
        }
        if (last in Symbols.BINARY_OPERATORS) {
            // "5×" + "−" → "5×−" (negative operand); otherwise the new operator replaces the old ones.
            if (op == Symbols.MINUS && last != Symbols.MINUS && last != Symbols.PLUS) return expr + op
            var trimmed = expr
            while (trimmed.isNotEmpty() && trimmed.last() in Symbols.BINARY_OPERATORS) trimmed = trimmed.dropLast(1)
            if (trimmed.isEmpty() || trimmed.last() == '(') {
                return if (op == Symbols.MINUS) trimmed + op else trimmed
            }
            return trimmed + op
        }
        if (last == Symbols.DOT) return expr + "0" + op
        return expr + op
    }

    /** %, ! and ^2 only make sense right after an operand. */
    fun appendPostfix(expr: String, postfix: String): String = when {
        !endsWithOperand(expr) -> expr
        postfix == ")" && openParentheses(expr) <= 0 -> expr
        expr.endsWith(Symbols.DOT) -> expr + "0" + postfix
        else -> expr + postfix
    }

    /** Functions, √, π, e and "(" — anything that starts a new operand. Implicit × handles "2π". */
    fun appendOperandStart(expr: String, text: String): String {
        if (expr.isEmpty()) return text
        val base = if (expr.endsWith(Symbols.DOT)) expr + "0" else expr
        // "2" then "10^(" must not merge into "210^(".
        val needsTimes = text.first().isDigit() && base.last().isDigit()
        return if (needsTimes) base + Symbols.TIMES + text else base + text
    }

    /** One key for both parentheses: closes when there is an open one and an operand to close. */
    fun appendParenthesis(expr: String): String =
        if (openParentheses(expr) > 0 && endsWithOperand(expr)) expr + ")" else appendOperandStart(expr, "(")

    fun backspace(expr: String): String {
        if (expr.isEmpty()) return expr
        for (name in Symbols.FUNCTIONS) {
            if (expr.endsWith("$name(")) return expr.dropLast(name.length + 1)
        }
        return expr.dropLast(1)
    }

    fun openParentheses(expr: String): Int = expr.count { it == '(' } - expr.count { it == ')' }

    /** Closes any open parentheses so a half-typed "sin(30" can already be previewed. */
    fun closeParentheses(expr: String): String {
        val open = openParentheses(expr)
        return if (open > 0) expr + ")".repeat(open) else expr
    }

    /** Whether the expression contains anything to compute, as opposed to a bare number. */
    fun hasOperation(expr: String): Boolean {
        val body = expr.removePrefix(Symbols.MINUS.toString())
        return body.any { !it.isDigit() && it != Symbols.DOT && it != Symbols.EXPONENT } ||
            (expr.startsWith(Symbols.MINUS) && body.isEmpty())
    }

    /**
     * Converts pasted text into calculator syntax, or returns null when it isn't a number or
     * expression. Accepts ASCII operators, "pi", "sqrt", and drops spaces and thousands separators.
     */
    fun sanitizePaste(text: String): String? {
        var s = text.trim()
        if (s.isEmpty() || s.length > 1000) return null
        s = s.replace(Regex("[\\s,_'  ]"), "")
            .replace("pi", "π", ignoreCase = true)
            .replace("sqrt", "√", ignoreCase = true)
            .replace('-', Symbols.MINUS)
            .replace('–', Symbols.MINUS)
            .replace('*', Symbols.TIMES)
            .replace('·', Symbols.TIMES)
            .replace('/', Symbols.DIVIDE)
            .replace('e', Symbols.EXPONENT) // "1e5" → "1E5"; restored to the constant below if alone
        // A lone "E" that isn't part of a number is Euler's constant.
        s = buildString {
            for (i in s.indices) {
                val c = s[i]
                val isExponent = c == Symbols.EXPONENT && i > 0 && (s[i - 1].isDigit() || s[i - 1] == Symbols.DOT) &&
                    i + 1 < s.length && (s[i + 1].isDigit() || s[i + 1] == Symbols.MINUS || s[i + 1] == '+')
                append(if (c == Symbols.EXPONENT && !isExponent) Symbols.E else c)
            }
        }
        return try {
            Tokenizer.tokenize(s)
            s
        } catch (_: CalcException) {
            null
        }
    }

    private fun String.endsWithFunction(): Boolean = Symbols.FUNCTIONS.any { endsWith("$it(") }

    /** The number literal being typed at the end of the expression, e.g. "12.5" in "3+12.5". */
    private fun trailingNumber(expr: String): String {
        var i = expr.length
        while (i > 0 && (expr[i - 1].isDigit() || expr[i - 1] == Symbols.DOT)) i--
        return expr.substring(i)
    }
}
