package io.github.appsbys.contacts.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.appsbys.contacts.R

private val contactsPermissions = arrayOf(
    Manifest.permission.READ_CONTACTS,
    Manifest.permission.WRITE_CONTACTS,
)

/** Asks for the contacts permission, then shows the screen on top of the navigation stack. */
@Composable
fun ContactsApp(vm: ContactsViewModel, onFinish: () -> Unit) {
    val context = LocalContext.current
    fun hasPermission() = contactsPermissions.all {
        context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }
    var granted by remember { mutableStateOf(hasPermission()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = hasPermission() }

    if (!granted) {
        PermissionScreen(onGranted = { granted = hasPermission() })
        return
    }
    LaunchedEffect(Unit) { vm.start() }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }

    BackHandler(enabled = vm.stack.size > 1 && vm.stack.last() !is Screen.Edit) { vm.back() }

    when (val screen = vm.stack.last()) {
        Screen.List -> ContactListScreen(vm, snackbar)
        is Screen.Detail -> ContactDetailScreen(vm, screen.contactId, snackbar, onFinish)
        is Screen.Edit -> ContactEditScreen(vm, snackbar, onFinish)
    }

    vm.pendingImport?.let {
        AlertDialog(
            onDismissRequest = { vm.confirmImport(false) },
            title = { Text(stringResource(R.string.import_title)) },
            text = { Text(stringResource(R.string.import_body)) },
            confirmButton = { TextButton({ vm.confirmImport(true) }) { Text(stringResource(R.string.import_action)) } },
            dismissButton = { TextButton({ vm.confirmImport(false) }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun PermissionScreen(onGranted: () -> Unit) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onGranted()
    }
    // Ask right away the first time; the button is there if the user said no.
    LaunchedEffect(Unit) {
        launcher.launch(contactsPermissions + Manifest.permission.CALL_PHONE)
    }
    Surface(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                ContactsIcons.Contacts,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                stringResource(R.string.permission_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.permission_body),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = { launcher.launch(contactsPermissions + Manifest.permission.CALL_PHONE) }) {
                Text(stringResource(R.string.permission_grant))
            }
            TextButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            }) {
                Text(stringResource(R.string.permission_settings))
            }
        }
    }
}
