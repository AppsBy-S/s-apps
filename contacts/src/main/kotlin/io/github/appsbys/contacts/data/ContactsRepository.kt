package io.github.appsbys.contacts.data

import android.content.ContentProviderOperation
import android.content.ContentProviderResult
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import android.telephony.PhoneNumberUtils

/**
 * Reads and writes the system contacts database (ContactsContract).
 *
 * New contacts go to the device-local account (account name and type null), which is
 * what a profile without a Google account uses. All calls block: run them off the main thread.
 */
class ContactsRepository(context: Context) {

    private val resolver: ContentResolver = context.contentResolver

    fun loadSummaries(): List<ContactSummary> {
        val phones = HashMap<Long, MutableList<String>>()
        resolver.query(Phone.CONTENT_URI, arrayOf(Phone.CONTACT_ID, Phone.NUMBER), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val number = c.getString(1) ?: continue
                phones.getOrPut(c.getLong(0)) { mutableListOf() } += number
            }
        }
        val emails = HashMap<Long, MutableList<String>>()
        resolver.query(Email.CONTENT_URI, arrayOf(Email.CONTACT_ID, Email.ADDRESS), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val address = c.getString(1) ?: continue
                emails.getOrPut(c.getLong(0)) { mutableListOf() } += address
            }
        }
        val result = ArrayList<ContactSummary>()
        val projection = arrayOf(
            Contacts._ID,
            Contacts.LOOKUP_KEY,
            Contacts.DISPLAY_NAME_PRIMARY,
            Contacts.PHOTO_THUMBNAIL_URI,
            Contacts.STARRED,
        )
        resolver.query(Contacts.CONTENT_URI, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                result += ContactSummary(
                    id = id,
                    lookupKey = c.getString(1).orEmpty(),
                    name = c.getString(2).orEmpty(),
                    thumbnailUri = c.getString(3),
                    starred = c.getInt(4) != 0,
                    phones = phones[id].orEmpty().distinctBy { PhoneNumberUtils.normalizeNumber(it) },
                    emails = emails[id].orEmpty().distinct(),
                )
            }
        }
        return result
    }

    fun loadDetail(contactId: Long): ContactDetail? {
        val projection = arrayOf(
            Contacts.LOOKUP_KEY,
            Contacts.DISPLAY_NAME_PRIMARY,
            Contacts.PHOTO_URI,
            Contacts.STARRED,
        )
        val uri = ContentUris.withAppendedId(Contacts.CONTENT_URI, contactId)
        val base = resolver.query(uri, projection, null, null, null)?.use { c ->
            if (!c.moveToFirst()) return null
            ContactDetail(
                id = contactId,
                lookupKey = c.getString(0).orEmpty(),
                name = c.getString(1).orEmpty(),
                photoUri = c.getString(2),
                starred = c.getInt(3) != 0,
                data = ContactData(),
            )
        } ?: return null
        val data = queryData("${Data.CONTACT_ID}=?", arrayOf(contactId.toString()), Data.CONTACT_ID)[contactId]
        return base.copy(data = data?.deduplicated() ?: ContactData())
    }

    /** The raw contact that holds the name is the one the editor changes. */
    fun loadEditable(contactId: Long): Editable? {
        val uri = ContentUris.withAppendedId(Contacts.CONTENT_URI, contactId)
        val (rawId, photoUri) = resolver.query(
            uri, arrayOf(Contacts.NAME_RAW_CONTACT_ID, Contacts.PHOTO_URI), null, null, null,
        )?.use { c ->
            if (!c.moveToFirst()) return null
            c.getLong(0) to c.getString(1)
        } ?: return null
        val data = queryData("${Data.RAW_CONTACT_ID}=?", arrayOf(rawId.toString()), Data.RAW_CONTACT_ID)[rawId]
        return Editable(contactId, rawId, photoUri, data ?: ContactData())
    }

    /** Every contact with its data and full-size photo, sorted by name, for vCard export. */
    fun loadForExport(ids: List<Long>? = null): List<VCardEntry> {
        val summaries = loadSummaries().let { all -> if (ids == null) all else all.filter { it.id in ids } }
        val data = if (ids != null && ids.size == 1) {
            queryData("${Data.CONTACT_ID}=?", arrayOf(ids[0].toString()), Data.CONTACT_ID)
        } else {
            queryData(null, null, Data.CONTACT_ID)
        }
        return summaries.sortedBy { it.name.lowercase() }.map { s ->
            val d = (data[s.id] ?: ContactData()).deduplicated()
            VCardEntry(d.copy(displayName = s.name), readPhoto(s.id))
        }
    }

    private fun readPhoto(contactId: Long): ByteArray? = runCatching {
        val uri = ContentUris.withAppendedId(Contacts.CONTENT_URI, contactId)
        Contacts.openContactPhotoInputStream(resolver, uri, true)?.use { it.readBytes() }
    }.getOrNull()

    /**
     * Creates a contact ([rawContactId] null) or updates one. Only the kinds of data that
     * differ between [before] and [after] are rewritten, so anything the editor doesn't show
     * is left alone. Returns the contact id.
     */
    fun save(rawContactId: Long?, before: ContactData?, after: ContactData, photo: PhotoEdit): Long {
        val new = rawContactId == null
        val old = before?.cleaned()
        val now = after.cleaned()
        val ops = ArrayList<ContentProviderOperation>()

        if (new) {
            ops += ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_TYPE, null)
                .withValue(RawContacts.ACCOUNT_NAME, null)
                .build()
        }

        fun insert(mimeType: String): ContentProviderOperation.Builder {
            val b = ContentProviderOperation.newInsert(Data.CONTENT_URI)
            if (new) b.withValueBackReference(Data.RAW_CONTACT_ID, 0) else b.withValue(Data.RAW_CONTACT_ID, rawContactId)
            return b.withValue(Data.MIMETYPE, mimeType)
        }

        fun deleteAll(mimeType: String, extra: String = "", vararg extraArgs: String) {
            if (new) return
            ops += ContentProviderOperation.newDelete(Data.CONTENT_URI)
                .withSelection(
                    "${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE}=?$extra",
                    arrayOf(rawContactId.toString(), mimeType, *extraArgs),
                )
                .build()
        }

        fun changed(part: (ContactData) -> Any): Boolean = old == null || part(old) != part(now)

        if (changed { listOf(it.name, it.displayName) }) {
            deleteAll(StructuredName.CONTENT_ITEM_TYPE)
            if (!now.name.isEmpty || now.displayName.isNotEmpty()) {
                val b = insert(StructuredName.CONTENT_ITEM_TYPE)
                if (now.name.isEmpty) {
                    // The provider splits a bare display name into its parts.
                    b.withValue(StructuredName.DISPLAY_NAME, now.displayName)
                } else {
                    b.withValue(StructuredName.DISPLAY_NAME, now.name.composed())
                        .withValue(StructuredName.PREFIX, now.name.prefix.ifEmpty { null })
                        .withValue(StructuredName.GIVEN_NAME, now.name.given.ifEmpty { null })
                        .withValue(StructuredName.MIDDLE_NAME, now.name.middle.ifEmpty { null })
                        .withValue(StructuredName.FAMILY_NAME, now.name.family.ifEmpty { null })
                        .withValue(StructuredName.SUFFIX, now.name.suffix.ifEmpty { null })
                }
                ops += b.build()
            }
        }

        fun fields(part: (ContactData) -> List<Field>, mimeType: String, valueColumn: String) {
            if (!changed(part)) return
            deleteAll(mimeType)
            for (f in part(now)) {
                ops += insert(mimeType)
                    .withValue(valueColumn, f.value)
                    .withValue(Data.DATA2, f.type)
                    .withValue(Data.DATA3, f.label)
                    .build()
            }
        }
        fields({ it.phones }, Phone.CONTENT_ITEM_TYPE, Phone.NUMBER)
        fields({ it.emails }, Email.CONTENT_ITEM_TYPE, Email.ADDRESS)
        fields({ it.addresses }, StructuredPostal.CONTENT_ITEM_TYPE, StructuredPostal.FORMATTED_ADDRESS)
        fields({ it.websites }, Website.CONTENT_ITEM_TYPE, Website.URL)

        if (changed { listOf(it.company, it.title) }) {
            deleteAll(Organization.CONTENT_ITEM_TYPE)
            if (now.company.isNotEmpty() || now.title.isNotEmpty()) {
                ops += insert(Organization.CONTENT_ITEM_TYPE)
                    .withValue(Organization.COMPANY, now.company.ifEmpty { null })
                    .withValue(Organization.TITLE, now.title.ifEmpty { null })
                    .withValue(Organization.TYPE, Organization.TYPE_WORK)
                    .build()
            }
        }

        if (changed { it.birthday }) {
            deleteAll(Event.CONTENT_ITEM_TYPE, " AND ${Event.TYPE}=?", Event.TYPE_BIRTHDAY.toString())
            if (now.birthday.isNotEmpty()) {
                ops += insert(Event.CONTENT_ITEM_TYPE)
                    .withValue(Event.START_DATE, now.birthday)
                    .withValue(Event.TYPE, Event.TYPE_BIRTHDAY)
                    .build()
            }
        }

        if (changed { it.note }) {
            deleteAll(Note.CONTENT_ITEM_TYPE)
            if (now.note.isNotEmpty()) {
                ops += insert(Note.CONTENT_ITEM_TYPE).withValue(Note.NOTE, now.note).build()
            }
        }

        val results = if (ops.isEmpty()) emptyArray<ContentProviderResult>() else resolver.applyBatch(ContactsContract.AUTHORITY, ops)
        val rawId = rawContactId ?: ContentUris.parseId(requireNotNull(results[0].uri))

        when (photo) {
            PhotoEdit.Keep -> Unit
            PhotoEdit.Remove -> resolver.delete(
                Data.CONTENT_URI,
                "${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE}=?",
                arrayOf(rawId.toString(), Photo.CONTENT_ITEM_TYPE),
            )
            is PhotoEdit.Set -> writePhoto(rawId, photo.jpeg)
        }
        return contactIdOf(rawId)
    }

    private fun writePhoto(rawContactId: Long, jpeg: ByteArray) {
        val uri = Uri.withAppendedPath(
            ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawContactId),
            RawContacts.DisplayPhoto.CONTENT_DIRECTORY,
        )
        resolver.openAssetFileDescriptor(uri, "rw")?.use { fd ->
            fd.createOutputStream().use { it.write(jpeg) }
        }
    }

    private fun contactIdOf(rawContactId: Long): Long =
        resolver.query(
            ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawContactId),
            arrayOf(RawContacts.CONTACT_ID), null, null, null,
        )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null } ?: -1L

    fun setStarred(contactId: Long, starred: Boolean) {
        val values = ContentValues().apply { put(Contacts.STARRED, if (starred) 1 else 0) }
        resolver.update(ContentUris.withAppendedId(Contacts.CONTENT_URI, contactId), values, null, null)
    }

    fun delete(contactId: Long, lookupKey: String) {
        resolver.delete(Contacts.getLookupUri(contactId, lookupKey), null, null)
    }

    /** Resolves a contact URI sent by another app (contacts/…, lookup/…, raw_contacts/…) to a contact id. */
    fun resolveContactId(uri: Uri): Long? {
        val column = if (uri.pathSegments.firstOrNull() == "raw_contacts") RawContacts.CONTACT_ID else Contacts._ID
        return runCatching {
            resolver.query(uri, arrayOf(column), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getLong(0) else null
            }
        }.getOrNull()
    }

    /** Reads Data rows into one [ContactData] per value of [groupColumn] (contact or raw contact id). */
    private fun queryData(selection: String?, args: Array<String>?, groupColumn: String): Map<Long, ContactData> {
        val projection = arrayOf(
            groupColumn, Data.MIMETYPE,
            Data.DATA1, Data.DATA2, Data.DATA3, Data.DATA4, Data.DATA5, Data.DATA6,
        )
        val order = "${Data.IS_SUPER_PRIMARY} DESC, ${Data.IS_PRIMARY} DESC, ${Data._ID} ASC"
        val builders = LinkedHashMap<Long, DataBuilder>()
        resolver.query(Data.CONTENT_URI, projection, selection, args, order)?.use { c ->
            while (c.moveToNext()) {
                val b = builders.getOrPut(c.getLong(0)) { DataBuilder() }
                fun s(i: Int) = c.getString(i + 1).orEmpty()
                fun t(i: Int) = if (c.isNull(i + 1)) 0 else c.getInt(i + 1)
                fun field() = Field(s(1), t(2), s(3).ifEmpty { null })
                when (c.getString(1)) {
                    StructuredName.CONTENT_ITEM_TYPE -> if (b.name.isEmpty && b.displayName.isEmpty()) {
                        b.displayName = s(1)
                        b.name = Name(prefix = s(4), given = s(2), middle = s(5), family = s(3), suffix = s(6))
                    }
                    Phone.CONTENT_ITEM_TYPE -> if (s(1).isNotBlank()) b.phones += field()
                    Email.CONTENT_ITEM_TYPE -> if (s(1).isNotBlank()) b.emails += field()
                    StructuredPostal.CONTENT_ITEM_TYPE -> if (s(1).isNotBlank()) b.addresses += field()
                    Website.CONTENT_ITEM_TYPE -> if (s(1).isNotBlank()) b.websites += field()
                    Organization.CONTENT_ITEM_TYPE -> if (b.company.isEmpty() && b.title.isEmpty()) {
                        b.company = s(1)
                        b.title = s(4)
                    }
                    Event.CONTENT_ITEM_TYPE -> if (t(2) == Event.TYPE_BIRTHDAY && b.birthday.isEmpty()) b.birthday = s(1)
                    Note.CONTENT_ITEM_TYPE -> if (b.note.isEmpty()) b.note = s(1)
                }
            }
        }
        return builders.mapValues { it.value.build() }
    }

    private class DataBuilder {
        var name = Name()
        var displayName = ""
        val phones = mutableListOf<Field>()
        val emails = mutableListOf<Field>()
        val addresses = mutableListOf<Field>()
        val websites = mutableListOf<Field>()
        var company = ""
        var title = ""
        var birthday = ""
        var note = ""

        fun build() = ContactData(
            name = name, displayName = displayName,
            phones = phones.toList(), emails = emails.toList(), addresses = addresses.toList(),
            company = company, title = title, birthday = birthday,
            websites = websites.toList(), note = note,
        )
    }
}

/** Linked raw contacts often repeat the same number or address; show each once. */
private fun ContactData.deduplicated() = copy(
    phones = phones.distinctBy { PhoneNumberUtils.normalizeNumber(it.value).ifEmpty { it.value } },
    emails = emails.distinctBy { it.value.lowercase() },
    addresses = addresses.distinctBy { it.value.trim() },
    websites = websites.distinctBy { it.value.trim() },
)
