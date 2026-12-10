package io.github.appsbys.calculator.engine

enum class CalcError { Syntax, DivideByZero, Domain, Overflow }

class CalcException(val error: CalcError) : Exception(error.name)
