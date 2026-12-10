@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.appsbys.contacts.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.appsbys.contacts.R
import io.github.appsbys.contacts.data.ContactSummary
import io.github.appsbys.contacts.data.normalizeForSearch
import kotlinx.coroutines.launch
import java.text.Collator

private const val FAVORITES = "★"

private sealed interface Row {
    val key: String

    data class Header(val title: String, val isFavorites: Boolean = false) : Row {
        override val key = "h-$title"
    }

    data class Item(val contact: ContactSummary, val inFavorites: Boolean) : Row {
        override val key = (if (inFavorites) "f-" else "c-") + contact.id
    }
}

/** Rows of the list plus where each index letter starts. */
private class ListModel(val rows: List<Row>, val sectionStarts: Map<String, Int>)

private fun buildModel(contacts: List<ContactSummary>, query: String): ListModel {
    val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
    val sorted = contacts.sortedWith { a, b -> collator.compare(a.name, b.name) }
    val rows = ArrayList<Row>()
    val starts = LinkedHashMap<String, Int>()

    if (query.isNotBlank()) {
        val q = normalizeForSearch(query.trim())
        val digits = query.filter { it.isDigit() }
        sorted.filter { c ->
            c.searchName.contains(q) ||
                (digits.isNotEmpty() && c.phones.any { it.filter(Char::isDigit).contains(digits) }) ||
                c.emails.any { it.lowercase().contains(q) }
        }.forEach { rows += Row.Item(it, false) }
        return ListModel(rows, starts)
    }

    val favorites = sorted.filter { it.starred }
    if (favorites.isNotEmpty()) {
        starts[FAVORITES] = rows.size
        rows += Row.Header(FAVORITES, isFavorites = true)
        favorites.forEach { rows += Row.Item(it, true) }
    }
    // Letters in alphabetical order, "#" (numbers, symbols) at the end.
    val sections = sorted.groupBy { it.section }
    val letters = sections.keys.filter { it != "#" }.sortedWith(collator) + listOfNotNull("#".takeIf { it in sections })
    for (letter in letters) {
        starts[letter] = rows.size
        rows += Row.Header(letter)
        sections.getValue(letter).forEach { rows += Row.Item(it, false) }
    }
    return ListModel(rows, starts)
}

@Composable
fun ContactListScreen(vm: ContactsViewModel, snackbar: SnackbarHostState) {
    var searching by rememberSaveable { mutableStateOf(vm.query.isNotEmpty()) }
    var menuOpen by remember { mutableStateOf(false) }
    val model = remember(vm.contacts, vm.query) { buildModel(vm.contacts, vm.query) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.import(it) }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-vcard")) { uri ->
        uri?.let { vm.export(it) }
    }

    BackHandler(enabled = searching) {
        searching = false
        vm.query = ""
    }
    LaunchedEffect(vm.query) {
        if (vm.query.isNotEmpty()) listState.scrollToItem(0)
    }

    Scaffold(
        topBar = {
            if (searching) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = {
                            searching = false
                            vm.query = ""
                        }) { Icon(ContactsIcons.Back, stringResource(R.string.back)) }
                    },
                    title = {
                        TextField(
                            value = vm.query,
                            onValueChange = { vm.query = it },
                            placeholder = { Text(stringResource(R.string.search_hint)) },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focus),
                        )
                    },
                    actions = {
                        if (vm.query.isNotEmpty()) {
                            IconButton(onClick = { vm.query = "" }) {
                                Icon(ContactsIcons.Close, stringResource(R.string.clear))
                            }
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(R.string.app_name)) },
                    actions = {
                        IconButton(onClick = { searching = true }) {
                            Icon(ContactsIcons.Search, stringResource(R.string.search))
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(ContactsIcons.More, stringResource(R.string.more_options))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.import_vcard)) },
                                    onClick = {
                                        menuOpen = false
                                        importer.launch(arrayOf("text/*", "application/octet-stream"))
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.export_vcard)) },
                                    enabled = vm.contacts.isNotEmpty(),
                                    onClick = {
                                        menuOpen = false
                                        exporter.launch("contacts.vcf")
                                    },
                                )
                            }
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (!searching) {
                FloatingActionButton(onClick = { vm.startCreate() }) {
                    Icon(ContactsIcons.Add, stringResource(R.string.new_contact))
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
        ) {
            when {
                !vm.loaded -> Unit
                vm.contacts.isEmpty() -> EmptyState(
                    title = stringResource(R.string.empty_title),
                    body = stringResource(R.string.empty_body),
                )
                model.rows.isEmpty() -> EmptyState(title = stringResource(R.string.no_results), body = null)
                else -> {
                    val showIndex = !searching && model.sectionStarts.size > 1
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            bottom = padding.calculateBottomPadding() + 88.dp,
                            end = if (showIndex) 24.dp else 0.dp,
                        ),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(model.rows, key = { it.key }) { row ->
                            when (row) {
                                is Row.Header -> SectionHeader(
                                    if (row.isFavorites) stringResource(R.string.favorites) else row.title,
                                )
                                is Row.Item -> ContactRow(
                                    contact = row.contact,
                                    showNumber = searching,
                                    onClick = { vm.openDetail(row.contact.id) },
                                )
                            }
                        }
                    }
                    if (showIndex) {
                        AlphabetIndex(
                            letters = model.sectionStarts.keys.toList(),
                            onSelect = { letter ->
                                model.sectionStarts[letter]?.let { scope.launch { listState.scrollToItem(it) } }
                            },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .padding(bottom = padding.calculateBottomPadding() + 8.dp, top = 8.dp),
                        )
                    }
                }
            }
            if (vm.busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun ContactRow(contact: ContactSummary, showNumber: Boolean, onClick: () -> Unit) {
    val name = contact.name.ifBlank { stringResource(R.string.no_name) }
    val number = contact.phones.firstOrNull()?.takeIf { showNumber }
    ListItem(
        headlineContent = { Text(name, maxLines = 1) },
        supportingContent = if (number != null) {
            { Text(number) }
        } else {
            null
        },
        leadingContent = { ContactAvatar(name, contact.thumbnailUri, 40.dp) },
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(start = 8.dp),
    )
}

/**
 * The A–Z strip on the right edge. Tap or drag over it to jump to a letter; while dragging,
 * the current letter is shown in a bubble.
 */
@Composable
private fun AlphabetIndex(letters: List<String>, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    var active by remember { mutableStateOf<String?>(null) }
    val select by rememberUpdatedState(onSelect)
    val haptics = LocalHapticFeedback.current
    Box(modifier) {
        Column(
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxHeight()
                .width(24.dp)
                .align(Alignment.CenterEnd)
                .pointerInput(letters) {
                    fun pick(y: Float) {
                        val index = (y / size.height * letters.size).toInt().coerceIn(0, letters.lastIndex)
                        val letter = letters[index]
                        if (letter != active) {
                            active = letter
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            select(letter)
                        }
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        pick(down.position.y)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            pick(change.position.y)
                        }
                        active = null
                    }
                },
        ) {
            letters.forEach { letter ->
                Text(
                    letter,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (letter == active) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        active?.let { letter ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(end = 56.dp)
                    .size(64.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            ) {
                Text(
                    letter,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun EmptyState(title: String, body: String?) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            ContactsIcons.Contacts,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        body?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
