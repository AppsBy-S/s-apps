package io.github.appsbys.calculator.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import io.github.appsbys.calculator.data.CalcPrefs
import io.github.appsbys.calculator.data.HistoryEntry
import io.github.appsbys.calculator.engine.AngleUnit
import io.github.appsbys.calculator.engine.CalcError
import io.github.appsbys.calculator.engine.CalcException
import io.github.appsbys.calculator.engine.Editor
import io.github.appsbys.calculator.engine.Evaluator
import io.github.appsbys.calculator.engine.NumberFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class CalcUiState(
    val expression: String = "",
    /** Live result shown under the expression while typing, or the final result's error. */
    val preview: String? = null,
    val error: CalcError? = null,
    /** True right after "=": the expression holds a result and the next digit starts over. */
    val justEvaluated: Boolean = false,
    val angleUnit: AngleUnit = AngleUnit.Degrees,
    val inverse: Boolean = false,
    val scientificOpen: Boolean = false,
    val history: List<HistoryEntry> = emptyList(),
)

sealed interface Key {
    data class Digit(val digit: Char) : Key
    data object Dot : Key
    data class Operator(val op: Char) : Key
    /** %, ! or ^2: applies to the operand before it. */
    data class Postfix(val text: String) : Key
    /** A function, constant, √ or "(": starts a new operand. */
    data class OperandStart(val text: String) : Key
    data object Parenthesis : Key
    data object Backspace : Key
    data object Clear : Key
    data object Equals : Key
}

class CalculatorViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = CalcPrefs(application)

    private val _state = MutableStateFlow(
        CalcUiState(
            angleUnit = prefs.angleUnit,
            scientificOpen = prefs.scientificOpen,
            history = prefs.loadHistory(),
        ),
    )
    val state: StateFlow<CalcUiState> = _state.asStateFlow()

    fun onKey(key: Key) {
        val s = _state.value
        // After "=", typing a new number starts over; an operator continues from the result.
        val continuesResult = key is Key.Operator || key is Key.Postfix || key is Key.Backspace
        val expr = if (s.justEvaluated && !continuesResult) "" else s.expression

        val newExpr = when (key) {
            is Key.Digit -> Editor.appendDigit(expr, key.digit)
            Key.Dot -> Editor.appendDot(expr)
            is Key.Operator -> Editor.appendOperator(expr, key.op)
            is Key.Postfix -> Editor.appendPostfix(expr, key.text)
            is Key.OperandStart -> Editor.appendOperandStart(expr, key.text)
            Key.Parenthesis -> Editor.appendParenthesis(expr)
            Key.Backspace -> Editor.backspace(expr)
            Key.Clear -> ""
            Key.Equals -> {
                evaluateFinal()
                return
            }
        }
        setExpression(newExpr)
    }

    fun toggleAngleUnit() {
        val unit = if (_state.value.angleUnit == AngleUnit.Degrees) AngleUnit.Radians else AngleUnit.Degrees
        prefs.angleUnit = unit
        _state.update { it.copy(angleUnit = unit) }
        if (!_state.value.justEvaluated) setExpression(_state.value.expression)
    }

    fun toggleInverse() = _state.update { it.copy(inverse = !it.inverse) }

    fun toggleScientific() {
        val open = !_state.value.scientificOpen
        prefs.scientificOpen = open
        _state.update { it.copy(scientificOpen = open) }
    }

    /** Inserts a number or expression from history or the clipboard. */
    fun insert(text: String) {
        val s = _state.value
        val replace = s.justEvaluated || s.expression.isEmpty() || Editor.endsWithOperand(s.expression)
        setExpression(if (replace) text else s.expression + text)
    }

    /** Returns false when the text isn't something the calculator can use. */
    fun paste(text: String): Boolean {
        val clean = Editor.sanitizePaste(text) ?: return false
        insert(clean)
        return true
    }

    /** The text worth copying: the result if there is one, otherwise the expression. */
    fun copyableResult(): String? {
        val s = _state.value
        return when {
            s.error != null -> null
            s.preview != null -> s.preview
            s.expression.isNotEmpty() -> s.expression
            else -> null
        }
    }

    fun clearHistory() {
        prefs.saveHistory(emptyList())
        _state.update { it.copy(history = emptyList()) }
    }

    private fun setExpression(expr: String) {
        _state.update {
            it.copy(
                expression = expr,
                preview = preview(expr, it.angleUnit),
                error = null,
                justEvaluated = false,
            )
        }
    }

    private fun preview(expr: String, unit: AngleUnit): String? {
        if (!Editor.hasOperation(expr)) return null
        return try {
            NumberFormat.format(Evaluator(unit).evaluate(Editor.closeParentheses(expr)))
        } catch (_: CalcException) {
            null // Half-typed expressions are normal while typing; only "=" reports errors.
        }
    }

    private fun evaluateFinal() {
        val s = _state.value
        if (s.expression.isEmpty() || !Editor.hasOperation(s.expression)) return
        val closed = Editor.closeParentheses(s.expression)
        try {
            val result = NumberFormat.format(Evaluator(s.angleUnit).evaluate(closed))
            val history = (listOf(HistoryEntry(closed, result, System.currentTimeMillis())) + s.history)
                .take(CalcPrefs.MAX_HISTORY)
            prefs.saveHistory(history)
            _state.update {
                it.copy(expression = result, preview = null, error = null, justEvaluated = true, history = history)
            }
        } catch (e: CalcException) {
            _state.update { it.copy(preview = null, error = e.error) }
        }
    }
}
