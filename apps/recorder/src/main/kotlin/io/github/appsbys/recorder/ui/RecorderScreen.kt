package io.github.appsbys.recorder.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.appsbys.core.design.SNumericStyles
import io.github.appsbys.recorder.R
import io.github.appsbys.recorder.data.Recording
import io.github.appsbys.recorder.data.RecordingsStore
import io.github.appsbys.recorder.recording.RecorderService
import io.github.appsbys.recorder.recording.RecorderState
import io.github.appsbys.recorder.recording.RecorderStatus
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecorderScreen(vm: RecorderViewModel = viewModel()) {
    val context = LocalContext.current
    val state by RecorderService.state.collectAsStateWithLifecycle()
    val level by RecorderService.level.collectAsStateWithLifecycle()
    val recordings by vm.recordings.collectAsStateWithLifecycle()
    val playback by vm.playback.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var renaming by remember { mutableStateOf<Recording?>(null) }
    var deleting by remember { mutableStateOf<Recording?>(null) }
    var permissionDenied by remember { mutableStateOf(false) }

    val requestPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true) {
            vm.stopPlayback()
            RecorderService.send(context, RecorderService.ACTION_START)
        } else {
            permissionDenied = true
        }
    }

    fun startRecording() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            vm.stopPlayback()
            RecorderService.send(context, RecorderService.ACTION_START)
        } else {
            requestPermissions.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    // Messages from the view model.
    LaunchedEffect(vm) {
        vm.messages.collect { snackbar.showSnackbar(context.getString(it)) }
    }
    // Permission denied: offer a shortcut to the app settings.
    val permissionMessage = stringResource(R.string.mic_permission_needed)
    val settingsLabel = stringResource(R.string.action_settings)
    LaunchedEffect(permissionDenied) {
        if (permissionDenied) {
            val result = snackbar.showSnackbar(permissionMessage, actionLabel = settingsLabel)
            if (result == SnackbarResult.ActionPerformed) openAppSettings(context)
            permissionDenied = false
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            RecorderPanel(
                state = state,
                level = level,
                onRecord = { startRecording() },
                onPause = { RecorderService.send(context, RecorderService.ACTION_PAUSE) },
                onResume = { RecorderService.send(context, RecorderService.ACTION_RESUME) },
                onStop = { RecorderService.send(context, RecorderService.ACTION_STOP) },
            )
            Text(
                text = stringResource(R.string.recordings_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            )
            if (recordings.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.recordings_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    items(recordings, key = { it.id }) { recording ->
                        val current = playback?.takeIf { it.id == recording.id }
                        RecordingRow(
                            recording = recording,
                            playback = current,
                            onTogglePlay = { vm.togglePlay(recording) },
                            onSeek = vm::seekTo,
                            onRename = { renaming = recording },
                            onShare = { share(context, recording) },
                            onDelete = { deleting = recording },
                        )
                    }
                }
            }
        }
    }

    renaming?.let { recording ->
        RenameDialog(
            initial = recording.name,
            onConfirm = { name ->
                vm.rename(recording, name)
                renaming = null
            },
            onDismiss = { renaming = null },
        )
    }
    deleting?.let { recording ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_message, recording.name)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(recording)
                    deleting = null
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.dialog_cancel)) }
            },
        )
    }
}

@Composable
private fun RecorderPanel(
    state: RecorderState,
    level: Float,
    onRecord: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
) {
    // Tick the elapsed time while recording; the state itself only changes on pause/resume.
    val now by produceState(SystemClock.elapsedRealtime(), state) {
        value = SystemClock.elapsedRealtime()
        while (state.status == RecorderStatus.RECORDING) {
            delay(100)
            value = SystemClock.elapsedRealtime()
        }
    }
    val shownLevel by animateFloatAsState(level, label = "level")

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 24.dp, horizontal = 16.dp),
        ) {
            Text(
                text = when (state.status) {
                    RecorderStatus.IDLE -> stringResource(R.string.status_ready)
                    RecorderStatus.RECORDING -> stringResource(R.string.status_recording)
                    RecorderStatus.PAUSED -> stringResource(R.string.status_paused)
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (state.status == RecorderStatus.RECORDING) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Text(
                text = formatDuration(state.elapsedMs(now)),
                style = SNumericStyles.Huge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { if (state.status == RecorderStatus.RECORDING) shownLevel else 0f },
                modifier = Modifier.fillMaxWidth(0.7f).height(6.dp),
                drawStopIndicator = {},
            )
            Spacer(Modifier.height(24.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                when (state.status) {
                    RecorderStatus.IDLE -> {
                        FilledIconButton(
                            onClick = onRecord,
                            modifier = Modifier.size(80.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                        ) {
                            Icon(RecorderIcons.Mic, stringResource(R.string.action_record), Modifier.size(36.dp))
                        }
                    }
                    RecorderStatus.RECORDING, RecorderStatus.PAUSED -> {
                        val recording = state.status == RecorderStatus.RECORDING
                        FilledTonalIconButton(
                            onClick = if (recording) onPause else onResume,
                            modifier = Modifier.size(64.dp),
                        ) {
                            Icon(
                                imageVector = if (recording) RecorderIcons.Pause else RecorderIcons.Mic,
                                contentDescription = stringResource(if (recording) R.string.action_pause else R.string.action_resume),
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        FilledIconButton(
                            onClick = onStop,
                            modifier = Modifier.size(80.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                        ) {
                            Icon(RecorderIcons.Stop, stringResource(R.string.action_stop), Modifier.size(36.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingRow(
    recording: Recording,
    playback: Playback?,
    onTogglePlay: () -> Unit,
    onSeek: (Int) -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    val playing = playback?.playing == true

    Column {
        ListItem(
            modifier = Modifier.clickable(onClick = onTogglePlay),
            leadingContent = {
                FilledTonalIconButton(onClick = onTogglePlay) {
                    Icon(
                        imageVector = if (playing) RecorderIcons.Pause else RecorderIcons.Play,
                        contentDescription = stringResource(if (playing) R.string.action_pause else R.string.action_play),
                    )
                }
            },
            headlineContent = { Text(recording.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = {
                Text("${formatDate(context, recording.dateMs)} · ${formatDuration(recording.durationMs)}")
            },
            trailingContent = {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(RecorderIcons.More, stringResource(R.string.action_more))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_rename)) },
                            leadingIcon = { Icon(RecorderIcons.Rename, null) },
                            onClick = { menuOpen = false; onRename() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_share)) },
                            leadingIcon = { Icon(RecorderIcons.Share, null) },
                            onClick = { menuOpen = false; onShare() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete)) },
                            leadingIcon = { Icon(RecorderIcons.Delete, null) },
                            onClick = { menuOpen = false; onDelete() },
                        )
                    }
                }
            },
        )
        AnimatedVisibility(visible = playback != null) {
            if (playback != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
                ) {
                    Text(formatDuration(playback.positionMs.toLong()), style = SNumericStyles.Medium.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize))
                    Spacer(Modifier.width(12.dp))
                    Slider(
                        value = playback.positionMs.toFloat(),
                        onValueChange = { onSeek(it.toInt()) },
                        valueRange = 0f..playback.durationMs.coerceAtLeast(1).toFloat(),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(formatDuration(playback.durationMs.toLong()), style = SNumericStyles.Medium.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize))
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
private fun RenameDialog(initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_title)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(stringResource(R.string.rename_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(value.text) },
                enabled = value.text.isNotBlank(),
            ) { Text(stringResource(R.string.dialog_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

private fun share(context: Context, recording: Recording) {
    val intent = Intent(Intent.ACTION_SEND)
        .setType(RecordingsStore.MIME_TYPE)
        .putExtra(Intent.EXTRA_STREAM, recording.uri)
        .putExtra(Intent.EXTRA_TITLE, recording.name)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, recording.name))
}

private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}
