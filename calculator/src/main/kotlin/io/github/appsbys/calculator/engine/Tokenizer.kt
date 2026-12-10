package io.github.appsbys.calculator.engine

import java.math.BigDecimal

sealed interface Token {
    data class Number(val value: BigDecimal) : Token
    data class Constant(val symbol: Char) : Token
    data class Function(val name: String) : Token
    data class Op(val symbol: Char) : Token
    data object Open : Token
    data object Close : Token

    /** Whether this token can begin an operand, which allows implicit multiplication (2π, 3(4)). */
    fun startsOperand(): Boolean =
        this is Number || this is Constant || this is Function || this is Open ||
            (this is Op && symbol == Symbols.SQRT)
}

object Tokenizer {

    fun tokenize(input: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == Symbols.DOT -> {
                    val end = numberEnd(input, i)
                    val text = input.substring(i, end).replace(Symbols.MINUS, '-')
                    val value = text.toBigDecimalOrNull() ?: throw CalcException(CalcError.Syntax)
                    tokens += Token.Number(value)
                    i = end
                }
                c == Symbols.PI || c == Symbols.E -> {
                    tokens += Token.Constant(c); i++
                }
                c == '(' -> {
                    tokens += Token.Open; i++
                }
                c == ')' -> {
                    tokens += Token.Close; i++
                }
                c.isLetter() -> {
                    val name = Symbols.FUNCTIONS.firstOrNull { input.startsWith(it, i) }
                        ?: throw CalcException(CalcError.Syntax)
                    tokens += Token.Function(name)
                    i += name.length
                }
                else -> {
                    val symbol = when (c) {
                        '-' -> Symbols.MINUS
                        '*' -> Symbols.TIMES
                        '/' -> Symbols.DIVIDE
                        else -> c
                    }
                    if (symbol !in "+−×÷^%!√") throw CalcException(CalcError.Syntax)
                    tokens += Token.Op(symbol); i++
                }
            }
        }
        return tokens
    }

    /** Index just past a number literal starting at [start]: digits, one dot, optional E exponent. */
    fun numberEnd(input: String, start: Int): Int {
        var i = start
        var dots = 0
        while (i < input.length && (input[i].isDigit() || input[i] == Symbols.DOT)) {
            if (input[i] == Symbols.DOT) dots++
            i++
        }
        if (dots > 1) throw CalcException(CalcError.Syntax)
        if (i < input.length && input[i] == Symbols.EXPONENT) {
            var j = i + 1
            if (j < input.length && (input[j] == Symbols.MINUS || input[j] == '-' || input[j] == '+')) j++
            if (j < input.length && input[j].isDigit()) {
                while (j < input.length && input[j].isDigit()) j++
                i = j
            }
        }
        return i
    }
}
