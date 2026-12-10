package io.github.appsbys.contacts.ui

import android.app.Application
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.appsbys.contacts.R
import io.github.appsbys.contacts.data.ContactData
import io.github.appsbys.contacts.data.ContactDetail
import io.github.appsbys.contacts.data.ContactSummary
import io.github.appsbys.contacts.data.ContactsRepository
import io.github.appsbys.contacts.data.Field
import io.github.appsbys.contacts.data.Name
import io.github.appsbys.contacts.data.PhotoEdit
import io.github.appsbys.contacts.data.VCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

sealed interface Screen {
    data object List : Screen
    data class Detail(val contactId: Long) : Screen
    data class Edit(val contactId: Long?) : Screen
}

/** The editor's working copy. [initial] is what the form started with, to detect changes. */
data class Editor(
    val contactId: Long?,
    val rawContactId: Long?,
    val original: ContactData?,
    val initial: ContactData,
    val draft: ContactData,
    val photoUri: String?,
    val photo: PhotoEdit = PhotoEdit.Keep,
    val photoPreview: ImageBitmap? = null,
) {
    val dirty: Boolean get() = draft.cleaned() != initial.cleaned() || photo != PhotoEdit.Keep
}

class ContactsViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = ContactsRepository(app)
    private val resolver = app.contentResolver

    var stack by mutableStateOf<kotlin.collections.List<Screen>>(listOf(Screen.List))
        private set
    var contacts by mutableStateOf<kotlin.collections.List<ContactSummary>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
    /** Bumped after every change in the contacts database, so open screens reload. */
    var version by mutableIntStateOf(0)
        private set
    var editor by mutableStateOf<Editor?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    /** A vCard opened from another app, waiting for the user to confirm the import. */
    var pendingImport by mutableStateOf<Uri?>(null)
        private set

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private var started = false
    private var pendingIntent: Intent? = null
    private var refreshJob: Job? = null

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    /** Called once the contacts permission is granted. */
    fun start() {
        if (started) return
        started = true
        resolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
        refresh()
        pendingIntent?.let { handle(it) }
        pendingIntent = null
    }

    override fun onCleared() {
        if (started) resolver.unregisterContentObserver(observer)
    }

    private fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            if (loaded) delay(200) // changes come in bursts
            contacts = withContext(Dispatchers.IO) { runCatching { repo.loadSummaries() }.getOrDefault(contacts) }
            loaded = true
            version++
        }
    }

    // ---- Intents from other apps ----

    fun handleIntent(intent: Intent) {
        if (started) handle(intent) else pendingIntent = intent
    }

    private fun handle(intent: Intent) {
        val type = intent.type ?: intent.data?.let { resolver.getType(it) }
        when (intent.action) {
            Intent.ACTION_INSERT, Intent.ACTION_INSERT_OR_EDIT -> startCreate(prefillFrom(intent), external = true)
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return
                if (type != null && (type.contains("vcard", true) || type == "text/directory")) {
                    pendingImport = uri
                } else {
                    viewModelScope.launch {
                        val id = withContext(Dispatchers.IO) { repo.resolveContactId(uri) }
                        if (id != null) stack = listOf(Screen.Detail(id))
                        else _messages.send(getApplication<Application>().getString(R.string.contact_not_found))
                    }
                }
            }
        }
    }

    private fun prefillFrom(intent: Intent): ContactData {
        fun extra(key: String) = intent.getStringExtra(key)?.trim().orEmpty()
        val name = extra(ContactsContract.Intents.Insert.NAME)
        return ContactData(
            displayName = name,
            name = splitName(name),
            phones = extra(ContactsContract.Intents.Insert.PHONE).takeIf { it.isNotEmpty() }
                ?.let { listOf(Field(it, Phone.TYPE_MOBILE)) }.orEmpty(),
            emails = extra(ContactsContract.Intents.Insert.EMAIL).takeIf { it.isNotEmpty() }
                ?.let { listOf(Field(it, Email.TYPE_HOME)) }.orEmpty(),
            addresses = extra(ContactsContract.Intents.Insert.POSTAL).takeIf { it.isNotEmpty() }
                ?.let { listOf(Field(it, StructuredPostal.TYPE_HOME)) }.orEmpty(),
            company = extra(ContactsContract.Intents.Insert.COMPANY),
            title = extra(ContactsContract.Intents.Insert.JOB_TITLE),
            note = extra(ContactsContract.Intents.Insert.NOTES),
        )
    }

    /** "Ana María López" -> given "Ana María", family "López". Good enough for a prefill. */
    private fun splitName(full: String): Name {
        val words = full.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when (words.size) {
            0 -> Name()
            1 -> Name(given = words[0])
            else -> Name(given = words.dropLast(1).joinToString(" "), family = words.last())
        }
    }

    // ---- Navigation ----

    fun openDetail(id: Long) {
        stack = stack + Screen.Detail(id)
    }

    /** Returns false when there's nothing left to go back to (the activity should finish). */
    fun back(): Boolean {
        val top = stack.last()
        if (top is Screen.Edit) editor = null
        if (stack.size <= 1) return false
        stack = stack.dropLast(1)
        return true
    }

    // ---- Detail ----

    suspend fun loadDetail(id: Long): ContactDetail? =
        withContext(Dispatchers.IO) { runCatching { repo.loadDetail(id) }.getOrNull() }

    fun setStarred(id: Long, starred: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { runCatching { repo.setStarred(id, starred) } }
    }

    fun delete(detail: ContactDetail) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { repo.delete(detail.id, detail.lookupKey) }.isSuccess }
            if (ok) {
                stack = stack.filterNot { it == Screen.Detail(detail.id) }.ifEmpty { listOf(Screen.List) }
                message(R.string.contact_deleted)
            } else {
                message(R.string.error_generic)
            }
        }
    }

    /** Writes the contact to a .vcf in the cache and returns a shareable URI. */
    suspend fun vCardForSharing(detail: ContactDetail): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val app = getApplication<Application>()
            val dir = File(app.cacheDir, "shared").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val safeName = detail.name.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").trim().ifEmpty { "contact" }
            val file = File(dir, "$safeName.vcf")
            file.bufferedWriter().use { VCard.write(repo.loadForExport(listOf(detail.id)), it) }
            FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        }.getOrNull()
    }

    // ---- Editor ----

    fun startCreate(prefill: ContactData = ContactData(), external: Boolean = false) {
        val initial = prefill.withEmptyRows()
        editor = Editor(null, null, null, initial, initial, null)
        stack = if (external) listOf(Screen.Edit(null)) else stack + Screen.Edit(null)
    }

    fun startEdit(id: Long) {
        viewModelScope.launch {
            val e = withContext(Dispatchers.IO) { runCatching { repo.loadEditable(id) }.getOrNull() }
            if (e == null) {
                message(R.string.error_generic)
                return@launch
            }
            val initial = e.data.withEmptyRows()
            editor = Editor(id, e.rawContactId, e.data, initial, initial, e.photoUri)
            stack = stack + Screen.Edit(id)
        }
    }

    fun updateDraft(change: (ContactData) -> ContactData) {
        editor = editor?.let { it.copy(draft = change(it.draft)) }
    }

    fun removePhoto() {
        editor = editor?.copy(photo = PhotoEdit.Remove, photoPreview = null)
    }

    fun pickPhoto(uri: Uri) {
        viewModelScope.launch {
            val jpeg = withContext(Dispatchers.IO) { runCatching { squareJpeg(uri) }.getOrNull() }
            if (jpeg == null) {
                message(R.string.error_photo)
                return@launch
            }
            val preview = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)?.asImageBitmap()
            editor = editor?.copy(photo = PhotoEdit.Set(jpeg), photoPreview = preview)
        }
    }

    /** Center-cropped, at most 720×720, JPEG: what the contacts provider stores as display photo. */
    private fun squareJpeg(uri: Uri): ByteArray {
        val source = ImageDecoder.createSource(resolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val scale = PHOTO_SIZE.toFloat() / min(w, h)
            if (scale < 1f) decoder.setTargetSize((w * scale).roundToInt(), (h * scale).roundToInt())
        }
        val side = min(bitmap.width, bitmap.height)
        val square = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
        return ByteArrayOutputStream().use { out ->
            square.compress(Bitmap.CompressFormat.JPEG, 90, out)
            out.toByteArray()
        }
    }

    fun save() {
        val e = editor ?: return
        if (busy) return
        if (e.draft.isEmpty && e.contactId == null) {
            message(R.string.nothing_to_save)
            return
        }
        busy = true
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) {
                runCatching { repo.save(e.rawContactId, e.original, e.draft, e.photo) }.getOrNull()
            }
            busy = false
            if (id == null || id < 0) {
                message(R.string.error_generic)
                return@launch
            }
            if (e.photo != PhotoEdit.Keep) PhotoCache.clear()
            editor = null
            val rest = stack.dropLast(1)
            stack = if (rest.lastOrNull() == Screen.Detail(id)) rest else rest + Screen.Detail(id)
            refresh()
        }
    }

    // ---- Import / export ----

    fun confirmImport(accept: Boolean) {
        val uri = pendingImport ?: return
        pendingImport = null
        if (accept) import(uri)
    }

    fun import(uri: Uri) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                runCatching {
                    val text = resolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) }.orEmpty()
                    var n = 0
                    for (entry in VCard.parse(text)) {
                        val photo = entry.photo?.let { PhotoEdit.Set(it) } ?: PhotoEdit.Keep
                        runCatching { repo.save(null, null, entry.data, photo) }.onSuccess { n++ }
                    }
                    n
                }.getOrNull()
            }
            busy = false
            val app = getApplication<Application>()
            _messages.send(
                when {
                    count == null -> app.getString(R.string.error_import)
                    count == 0 -> app.getString(R.string.import_none)
                    else -> app.resources.getQuantityString(R.plurals.imported, count, count)
                },
            )
            refresh()
        }
    }

    fun export(uri: Uri) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                runCatching {
                    val entries = repo.loadForExport()
                    resolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use { VCard.write(entries, it) }
                        ?: error("Can't open $uri")
                    entries.size
                }.getOrNull()
            }
            busy = false
            val app = getApplication<Application>()
            _messages.send(
                if (count == null) app.getString(R.string.error_export)
                else app.resources.getQuantityString(R.plurals.exported, count, count),
            )
        }
    }

    private fun message(res: Int) {
        _messages.trySend(getApplication<Application>().getString(res))
    }

    private companion object {
        const val PHOTO_SIZE = 720
    }
}

/** The editor always shows at least one (empty) phone, email and address row. */
private fun ContactData.withEmptyRows() = copy(
    phones = phones.ifEmpty { listOf(Field("", Phone.TYPE_MOBILE)) },
    emails = emails.ifEmpty { listOf(Field("", Email.TYPE_HOME)) },
    addresses = addresses.ifEmpty { listOf(Field("", StructuredPostal.TYPE_HOME)) },
    websites = websites.ifEmpty { listOf(Field("", Website.TYPE_OTHER)) },
)
