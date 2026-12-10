package io.github.appsbys.calculator.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.appsbys.calculator.R

@Composable
fun CalculatorApp(vm: CalculatorViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showHistory by rememberSaveable { mutableStateOf(false) }

    val paste = {
        val text = readClipboard(context)
        if (text == null || !vm.paste(text)) {
            Toast.makeText(context, R.string.paste_invalid, Toast.LENGTH_SHORT).show()
        }
    }
    val copy = {
        vm.copyableResult()?.let { copyToClipboard(context, it) }
        Unit
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val landscape = maxWidth > maxHeight
            Column(Modifier.fillMaxSize()) {
                TopActions(
                    showScientificToggle = !landscape,
                    scientificOpen = state.scientificOpen,
                    onToggleScientific = vm::toggleScientific,
                    onHistory = { showHistory = true },
                    onCopy = copy,
                    onPaste = paste,
                )
                if (landscape) {
                    CalcDisplay(
                        state = state,
                        maxFontSize = 44.sp,
                        showAngleUnit = true,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                    Row(Modifier.fillMaxWidth().weight(2.2f).padding(horizontal = 8.dp, vertical = 4.dp)) {
                        ScientificPad(
                            angleUnit = state.angleUnit,
                            inverse = state.inverse,
                            onKey = vm::onKey,
                            onToggleInverse = vm::toggleInverse,
                            onToggleAngleUnit = vm::toggleAngleUnit,
                            textSize = 16.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        BasicPad(onKey = vm::onKey, textSize = 22.sp, modifier = Modifier.weight(1f))
                    }
                } else {
                    CalcDisplay(
                        state = state,
                        maxFontSize = 64.sp,
                        showAngleUnit = state.scientificOpen,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(if (state.scientificOpen) 2.3f else 1.7f)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        AnimatedVisibility(visible = state.scientificOpen) {
                            ScientificPad(
                                angleUnit = state.angleUnit,
                                inverse = state.inverse,
                                onKey = vm::onKey,
                                onToggleInverse = vm::toggleInverse,
                                onToggleAngleUnit = vm::toggleAngleUnit,
                                textSize = 16.sp,
                                modifier = Modifier.fillMaxWidth().height(168.dp),
                            )
                        }
                        BasicPad(onKey = vm::onKey, textSize = 28.sp, modifier = Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
        }
    }

    if (showHistory) {
        HistorySheet(
            history = state.history,
            onPick = {
                vm.insert(it.result)
                showHistory = false
            },
            onClear = vm::clearHistory,
            onDismiss = { showHistory = false },
        )
    }
}

@Composable
private fun TopActions(
    showScientificToggle: Boolean,
    scientificOpen: Boolean,
    onToggleScientific: () -> Unit,
    onHistory: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        if (showScientificToggle) {
            IconToggleButton(checked = scientificOpen, onCheckedChange = { onToggleScientific() }) {
                Icon(CalcIcons.Scientific, contentDescription = stringResource(R.string.scientific))
            }
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onHistory) {
            Icon(CalcIcons.History, contentDescription = stringResource(R.string.history))
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(CalcIcons.More, contentDescription = stringResource(R.string.more_options))
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.copy_result)) },
                    leadingIcon = { Icon(CalcIcons.Copy, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        onCopy()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.paste)) },
                    leadingIcon = { Icon(CalcIcons.Paste, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        onPaste()
                    },
                )
            }
        }
    }
}
