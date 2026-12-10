@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.appsbys.contacts.ui

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.appsbys.contacts.R
import io.github.appsbys.contacts.data.Field
import io.github.appsbys.contacts.data.PhotoEdit
import java.time.Instant
import java.time.ZoneOffset

private val phoneTypes = listOf(Phone.TYPE_MOBILE, Phone.TYPE_HOME, Phone.TYPE_WORK, Phone.TYPE_OTHER)
private val emailTypes = listOf(Email.TYPE_HOME, Email.TYPE_WORK, Email.TYPE_OTHER)
private val addressTypes = listOf(StructuredPostal.TYPE_HOME, StructuredPostal.TYPE_WORK, StructuredPostal.TYPE_OTHER)

private val IconColumn = 48.dp

@Composable
fun ContactEditScreen(vm: ContactsViewModel, snackbar: SnackbarHostState, onFinish: () -> Unit) {
    val editor = vm.editor
    var confirmDiscard by remember { mutableStateOf(false) }
    fun close() {
        if (!vm.back()) onFinish()
    }
    BackHandler {
        if (editor?.dirty == true) confirmDiscard = true else close()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.pickPhoto(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (editor?.contactId == null) R.string.new_contact else R.string.edit_contact))
                },
                navigationIcon = {
                    IconButton(onClick = { if (editor?.dirty == true) confirmDiscard = true else close() }) {
                        Icon(ContactsIcons.Close, stringResource(R.string.cancel))
                    }
                },
                actions = {
                    TextButton(onClick = { vm.save() }, enabled = editor != null && !vm.busy) {
                        Text(stringResource(R.string.save))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (editor == null) return@Scaffold
        val d = editor.draft
        val res = LocalContext.current.resources
        Box(
            Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 8.dp, end = 16.dp, bottom = 24.dp),
            ) {
                PhotoPicker(
                    name = d.name.composed().ifEmpty { d.displayName },
                    photoUri = editor.photoUri.takeIf { editor.photo == PhotoEdit.Keep },
                    preview = editor.photoPreview,
                    hasPhoto = editor.photoPreview != null ||
                        (editor.photo == PhotoEdit.Keep && editor.photoUri != null),
                    onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onRemove = { vm.removePhoto() },
                )

                FieldRow(ContactsIcons.Person) {
                    TextInput(d.name.given, stringResource(R.string.first_name), KeyboardType.Text, words = true) {
                        vm.updateDraft { c -> c.copy(name = c.name.copy(given = it)) }
                    }
                }
                FieldRow(null) {
                    TextInput(d.name.family, stringResource(R.string.last_name), KeyboardType.Text, words = true) {
                        vm.updateDraft { c -> c.copy(name = c.name.copy(family = it)) }
                    }
                }
                FieldRow(ContactsIcons.Company) {
                    TextInput(d.company, stringResource(R.string.company), KeyboardType.Text, words = true) {
                        vm.updateDraft { c -> c.copy(company = it) }
                    }
                }
                FieldRow(null) {
                    TextInput(d.title, stringResource(R.string.job_title), KeyboardType.Text, words = true) {
                        vm.updateDraft { c -> c.copy(title = it) }
                    }
                }

                MultiField(
                    icon = ContactsIcons.Call,
                    label = stringResource(R.string.phone),
                    addLabel = stringResource(R.string.add_phone),
                    fields = d.phones,
                    blank = Field("", Phone.TYPE_MOBILE),
                    types = phoneTypes,
                    typeLabel = { t, l -> typeLabel(res, Phone.CONTENT_ITEM_TYPE, t, l) },
                    keyboard = KeyboardType.Phone,
                    onChange = { list -> vm.updateDraft { it.copy(phones = list) } },
                )
                MultiField(
                    icon = ContactsIcons.Email,
                    label = stringResource(R.string.email),
                    addLabel = stringResource(R.string.add_email),
                    fields = d.emails,
                    blank = Field("", Email.TYPE_HOME),
                    types = emailTypes,
                    typeLabel = { t, l -> typeLabel(res, Email.CONTENT_ITEM_TYPE, t, l) },
                    keyboard = KeyboardType.Email,
                    onChange = { list -> vm.updateDraft { it.copy(emails = list) } },
                )
                MultiField(
                    icon = ContactsIcons.Address,
                    label = stringResource(R.string.address),
                    addLabel = stringResource(R.string.add_address),
                    fields = d.addresses,
                    blank = Field("", StructuredPostal.TYPE_HOME),
                    types = addressTypes,
                    typeLabel = { t, l -> typeLabel(res, StructuredPostal.CONTENT_ITEM_TYPE, t, l) },
                    keyboard = KeyboardType.Text,
                    singleLine = false,
                    onChange = { list -> vm.updateDraft { it.copy(addresses = list) } },
                )

                BirthdayRow(d.birthday) { value -> vm.updateDraft { it.copy(birthday = value) } }

                MultiField(
                    icon = ContactsIcons.Website,
                    label = stringResource(R.string.website),
                    addLabel = stringResource(R.string.add_website),
                    fields = d.websites,
                    blank = Field("", Website.TYPE_OTHER),
                    types = emptyList(),
                    typeLabel = { _, _ -> "" },
                    keyboard = KeyboardType.Uri,
                    onChange = { list -> vm.updateDraft { it.copy(websites = list) } },
                )
                FieldRow(ContactsIcons.Note) {
                    TextInput(d.note, stringResource(R.string.note), KeyboardType.Text, singleLine = false) {
                        vm.updateDraft { c -> c.copy(note = it) }
                    }
                }
            }
            if (vm.busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.discard_title)) },
            confirmButton = {
                TextButton({
                    confirmDiscard = false
                    close()
                }) { Text(stringResource(R.string.discard)) }
            },
            dismissButton = {
                TextButton({ confirmDiscard = false }) { Text(stringResource(R.string.keep_editing)) }
            },
        )
    }
}

@Composable
private fun PhotoPicker(
    name: String,
    photoUri: String?,
    preview: androidx.compose.ui.graphics.ImageBitmap?,
    hasPhoto: Boolean,
    onPick: () -> Unit,
    onRemove: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            ContactAvatar(
                name = name,
                photoUri = photoUri,
                size = 96.dp,
                preview = preview,
                modifier = Modifier.clickable { if (hasPhoto) menu = true else onPick() },
            )
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.change_photo)) },
                    onClick = {
                        menu = false
                        onPick()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.remove_photo)) },
                    onClick = {
                        menu = false
                        onRemove()
                    },
                )
            }
        }
        TextButton(onClick = { if (hasPhoto) menu = true else onPick() }) {
            Text(stringResource(if (hasPhoto) R.string.change_photo else R.string.add_photo))
        }
    }
}

/** An icon column on the left (or empty space) and the field next to it. */
@Composable
private fun FieldRow(icon: ImageVector?, content: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(IconColumn), contentAlignment = Alignment.Center) {
            if (icon != null) Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun TextInput(
    value: String,
    label: String,
    keyboard: KeyboardType,
    modifier: Modifier = Modifier,
    words: Boolean = false,
    singleLine: Boolean = true,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboard,
            capitalization = when {
                words -> KeyboardCapitalization.Words
                keyboard == KeyboardType.Text -> KeyboardCapitalization.Sentences
                else -> KeyboardCapitalization.None
            },
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/** A list of values (phones, emails…), each with a type menu and a remove button. */
@Composable
private fun MultiField(
    icon: ImageVector,
    label: String,
    addLabel: String,
    fields: List<Field>,
    blank: Field,
    types: List<Int>,
    typeLabel: (Int, String?) -> String,
    keyboard: KeyboardType,
    onChange: (List<Field>) -> Unit,
    singleLine: Boolean = true,
) {
    Spacer(Modifier.height(8.dp))
    fields.forEachIndexed { index, field ->
        FieldRow(icon.takeIf { index == 0 }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextInput(
                    value = field.value,
                    label = label,
                    keyboard = keyboard,
                    singleLine = singleLine,
                    modifier = Modifier.weight(1f),
                ) { v -> onChange(fields.mapIndexed { i, f -> if (i == index) f.copy(value = v) else f }) }
                if (types.isNotEmpty()) {
                    TypeMenu(
                        current = typeLabel(field.type, field.label),
                        options = types.map { it to typeLabel(it, null) },
                        onSelect = { t ->
                            onChange(fields.mapIndexed { i, f -> if (i == index) f.copy(type = t, label = null) else f })
                        },
                    )
                }
                IconButton(onClick = {
                    val rest = fields.filterIndexed { i, _ -> i != index }
                    onChange(rest.ifEmpty { listOf(blank) })
                }) {
                    Icon(ContactsIcons.Remove, stringResource(R.string.remove))
                }
            }
        }
    }
    Row {
        Spacer(Modifier.width(IconColumn))
        TextButton(onClick = { onChange(fields + blank) }) { Text(addLabel) }
    }
}

@Composable
private fun TypeMenu(current: String, options: List<Pair<Int, String>>, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, modifier = Modifier.padding(start = 4.dp)) {
            Text(current, maxLines = 1)
            Icon(ContactsIcons.Dropdown, contentDescription = null, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (type, text) ->
                DropdownMenuItem(text = { Text(text) }, onClick = {
                    open = false
                    onSelect(type)
                })
            }
        }
    }
}

@Composable
private fun BirthdayRow(value: String, onChange: (String) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Spacer(Modifier.height(8.dp))
    FieldRow(ContactsIcons.Birthday) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.weight(1f)) {
                Text(if (value.isBlank()) stringResource(R.string.add_birthday) else formatBirthday(value))
            }
            if (value.isNotBlank()) {
                IconButton(onClick = { onChange("") }) {
                    Icon(ContactsIcons.Remove, stringResource(R.string.remove))
                }
            }
        }
    }
    if (picking) {
        val initial = parseBirthday(value)?.atStartOfDay()?.toInstant(ZoneOffset.UTC)?.toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        onChange(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString())
                    }
                    picking = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel)) }
            },
        ) {
            DatePicker(state = state)
        }
    }
}
