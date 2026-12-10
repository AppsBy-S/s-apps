@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package io.github.appsbys.contacts.ui

import android.content.res.Resources
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.appsbys.contacts.R
import io.github.appsbys.contacts.data.ContactDetail
import kotlinx.coroutines.launch

private sealed interface DetailState {
    data object Loading : DetailState
    data object Missing : DetailState
    data class Ready(val detail: ContactDetail) : DetailState
}

@Composable
fun ContactDetailScreen(vm: ContactsViewModel, contactId: Long, snackbar: SnackbarHostState, onFinish: () -> Unit) {
    val state by produceState<DetailState>(DetailState.Loading, contactId, vm.version) {
        value = vm.loadDetail(contactId)?.let { DetailState.Ready(it) } ?: DetailState.Missing
    }
    if (state == DetailState.Missing) {
        LaunchedEffect(Unit) { if (!vm.back()) onFinish() }
        return
    }
    val detail = (state as? DetailState.Ready)?.detail
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = { if (!vm.back()) onFinish() }) {
                        Icon(ContactsIcons.Back, stringResource(R.string.back))
                    }
                },
                actions = {
                    if (detail != null) {
                        IconButton(onClick = { vm.setStarred(detail.id, !detail.starred) }) {
                            Icon(
                                if (detail.starred) ContactsIcons.Starred else ContactsIcons.Star,
                                stringResource(if (detail.starred) R.string.unfavorite else R.string.favorite),
                                tint = if (detail.starred) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                            )
                        }
                        IconButton(onClick = { vm.startEdit(detail.id) }) {
                            Icon(ContactsIcons.Edit, stringResource(R.string.edit))
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(ContactsIcons.More, stringResource(R.string.more_options))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.share)) },
                                    leadingIcon = { Icon(ContactsIcons.Share, null) },
                                    onClick = {
                                        menuOpen = false
                                        scope.launch {
                                            val uri = vm.vCardForSharing(detail)
                                            if (uri != null) context.shareVCard(uri)
                                            else snackbar.showSnackbar(context.getString(R.string.error_generic))
                                        }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.delete)) },
                                    leadingIcon = { Icon(ContactsIcons.Delete, null) },
                                    onClick = {
                                        menuOpen = false
                                        confirmDelete = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (detail == null) return@Scaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DetailContent(detail, onCopied = {
                scope.launch { snackbar.showSnackbar(context.getString(R.string.copied)) }
            })
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete && detail != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_body, detail.name.ifBlank { stringResource(R.string.no_name) })) },
            confirmButton = {
                TextButton({
                    confirmDelete = false
                    vm.delete(detail)
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton({ confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun DetailContent(detail: ContactDetail, onCopied: () -> Unit) {
    val context = LocalContext.current
    val res = context.resources
    val d = detail.data
    val name = detail.name.ifBlank { stringResource(R.string.no_name) }
    val firstPhone = d.phones.firstOrNull()?.value
    val firstEmail = d.emails.firstOrNull()?.value

    Spacer(Modifier.height(8.dp))
    ContactAvatar(name, detail.photoUri, 112.dp)
    Spacer(Modifier.height(16.dp))
    Text(name, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    val work = listOf(d.title, d.company).filter { it.isNotBlank() }.joinToString(" · ")
    if (work.isNotEmpty()) {
        Text(
            work,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }

    Spacer(Modifier.height(20.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        QuickAction(ContactsIcons.Call, stringResource(R.string.call), firstPhone != null) {
            firstPhone?.let { context.call(it) }
        }
        QuickAction(ContactsIcons.Message, stringResource(R.string.message), firstPhone != null) {
            firstPhone?.let { context.sendMessage(it) }
        }
        QuickAction(ContactsIcons.Email, stringResource(R.string.email), firstEmail != null) {
            firstEmail?.let { context.sendEmail(it) }
        }
    }
    Spacer(Modifier.height(20.dp))

    if (d.phones.isNotEmpty()) Section {
        d.phones.forEachIndexed { i, p ->
            InfoRow(
                icon = ContactsIcons.Call.takeIf { i == 0 },
                text = p.value,
                caption = typeLabel(res, Phone.CONTENT_ITEM_TYPE, p.type, p.label),
                onClick = { context.call(p.value) },
                onLongClick = { context.copyToClipboard(p.value); onCopied() },
                trailing = {
                    IconButton(onClick = { context.sendMessage(p.value) }) {
                        Icon(ContactsIcons.Message, stringResource(R.string.message))
                    }
                },
            )
        }
    }
    if (d.emails.isNotEmpty()) Section {
        d.emails.forEachIndexed { i, e ->
            InfoRow(
                icon = ContactsIcons.Email.takeIf { i == 0 },
                text = e.value,
                caption = typeLabel(res, Email.CONTENT_ITEM_TYPE, e.type, e.label),
                onClick = { context.sendEmail(e.value) },
                onLongClick = { context.copyToClipboard(e.value); onCopied() },
            )
        }
    }
    if (d.addresses.isNotEmpty()) Section {
        d.addresses.forEachIndexed { i, a ->
            InfoRow(
                icon = ContactsIcons.Address.takeIf { i == 0 },
                text = a.value,
                caption = typeLabel(res, StructuredPostal.CONTENT_ITEM_TYPE, a.type, a.label),
                onClick = { context.openMap(a.value) },
                onLongClick = { context.copyToClipboard(a.value); onCopied() },
            )
        }
    }
    if (d.birthday.isNotBlank()) Section {
        InfoRow(
            icon = ContactsIcons.Birthday,
            text = formatBirthday(d.birthday),
            caption = stringResource(R.string.birthday),
        )
    }
    if (d.websites.isNotEmpty()) Section {
        d.websites.forEachIndexed { i, w ->
            InfoRow(
                icon = ContactsIcons.Website.takeIf { i == 0 },
                text = w.value,
                caption = null,
                onClick = { context.openWebsite(w.value) },
                onLongClick = { context.copyToClipboard(w.value); onCopied() },
            )
        }
    }
    if (d.note.isNotBlank()) Section {
        InfoRow(
            icon = ContactsIcons.Note,
            text = d.note,
            caption = stringResource(R.string.note),
            onLongClick = { context.copyToClipboard(d.note); onCopied() },
        )
    }

}

@Composable
private fun Section(content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Column(Modifier.padding(vertical = 4.dp)) { content() }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(onClick = onClick, enabled = enabled) {
            Icon(icon, contentDescription = label)
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun InfoRow(
    icon: ImageVector?,
    text: String,
    caption: String?,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    ListItem(
        headlineContent = { Text(text) },
        supportingContent = if (caption != null) {
            { Text(caption) }
        } else {
            null
        },
        leadingContent = {
            Box(Modifier.size(24.dp)) {
                if (icon != null) Icon(icon, contentDescription = null)
            }
        },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = if (onClick != null || onLongClick != null) {
            Modifier.combinedClickable(onClick = { onClick?.invoke() }, onLongClick = onLongClick)
        } else {
            Modifier
        },
    )
}

/** The system's own localized label for a phone/email/address type ("Mobile", "Work"…). */
fun typeLabel(res: Resources, mimeType: String, type: Int, label: String?): String = when (mimeType) {
    Phone.CONTENT_ITEM_TYPE -> Phone.getTypeLabel(res, type, label)
    Email.CONTENT_ITEM_TYPE -> Email.getTypeLabel(res, type, label)
    StructuredPostal.CONTENT_ITEM_TYPE -> StructuredPostal.getTypeLabel(res, type, label)
    else -> label.orEmpty()
}.toString()
