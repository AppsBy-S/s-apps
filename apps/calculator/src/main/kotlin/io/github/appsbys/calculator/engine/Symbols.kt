package io.github.appsbys.calculator.engine

/** Characters used in the on-screen expression. The expression string is also what gets evaluated. */
object Symbols {
    const val PLUS = '+'
    const val MINUS = '−' // U+2212, the real minus sign
    const val TIMES = '×'
    const val DIVIDE = '÷'
    const val POWER = '^'
    const val PERCENT = '%'
    const val FACTORIAL = '!'
    const val SQRT = '√'
    const val PI = 'π'
    const val E = 'e'
    const val EXPONENT = 'E' // scientific notation inside a number, e.g. 1.5E20
    const val DOT = '.'

    const val BINARY_OPERATORS = "+−×÷^"

    /** Function names. Each is always followed by "(" in the expression. */
    val FUNCTIONS = listOf("asin", "acos", "atan", "sin", "cos", "tan", "ln", "log")
}
