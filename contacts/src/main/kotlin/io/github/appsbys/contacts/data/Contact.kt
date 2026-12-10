package io.github.appsbys.contacts.data

import java.text.Normalizer

/** A value with a ContactsContract type (e.g. Phone.TYPE_MOBILE) and an optional custom label. */
data class Field(val value: String, val type: Int, val label: String? = null)

/** Structured name. Only given and family are editable in the UI; the rest is kept as is. */
data class Name(
    val prefix: String = "",
    val given: String = "",
    val middle: String = "",
    val family: String = "",
    val suffix: String = "",
) {
    val isEmpty: Boolean
        get() = listOf(prefix, given, middle, family, suffix).all { it.isBlank() }

    fun composed(): String =
        listOf(prefix, given, middle, family, suffix).filter { it.isNotBlank() }.joinToString(" ") { it.trim() }
}

/** Everything the app reads, edits, imports and exports about one contact (photo excluded). */
data class ContactData(
    val name: Name = Name(),
    /** Used when [name] has no components (e.g. a vCard with FN only). */
    val displayName: String = "",
    val phones: List<Field> = emptyList(),
    val emails: List<Field> = emptyList(),
    val addresses: List<Field> = emptyList(),
    val company: String = "",
    val title: String = "",
    /** "yyyy-MM-dd", or "--MM-dd" when the year is unknown. */
    val birthday: String = "",
    val websites: List<Field> = emptyList(),
    val note: String = "",
) {
    /** Trimmed, without blank rows: the form that gets saved and compared. */
    fun cleaned(): ContactData {
        fun List<Field>.clean() = map { it.copy(value = it.value.trim()) }.filter { it.value.isNotEmpty() }
        return copy(
            name = Name(name.prefix.trim(), name.given.trim(), name.middle.trim(), name.family.trim(), name.suffix.trim()),
            displayName = displayName.trim(),
            phones = phones.clean(),
            emails = emails.clean(),
            addresses = addresses.clean(),
            company = company.trim(),
            title = title.trim(),
            birthday = birthday.trim(),
            websites = websites.clean(),
            note = note.trim(),
        )
    }

    val isEmpty: Boolean
        get() = cleaned().let {
            it.name.isEmpty && it.displayName.isEmpty() && it.phones.isEmpty() && it.emails.isEmpty() &&
                it.addresses.isEmpty() && it.company.isEmpty() && it.title.isEmpty() &&
                it.birthday.isEmpty() && it.websites.isEmpty() && it.note.isEmpty()
        }
}

/** One row of the contact list. */
data class ContactSummary(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val thumbnailUri: String?,
    val starred: Boolean,
    val phones: List<String>,
    val emails: List<String>,
) {
    /** Lowercase name without accents, for search. */
    val searchName: String = normalizeForSearch(name)

    /** Index letter: first letter without accents (Ñ kept), or # for anything else. */
    val section: String = sectionOf(name)
}

/** A contact as shown on the detail screen (all linked raw contacts merged). */
data class ContactDetail(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val photoUri: String?,
    val starred: Boolean,
    val data: ContactData,
)

/** What the editor needs to change an existing contact. */
data class Editable(
    val contactId: Long,
    val rawContactId: Long,
    val photoUri: String?,
    val data: ContactData,
)

/** A change to the photo made in the editor. */
sealed interface PhotoEdit {
    data object Keep : PhotoEdit
    data object Remove : PhotoEdit
    class Set(val jpeg: ByteArray) : PhotoEdit
}

private val marks = Regex("\\p{Mn}+")

fun normalizeForSearch(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(marks, "")

fun sectionOf(name: String): String {
    val first = name.trim().firstOrNull()?.uppercaseChar() ?: return "#"
    if (first == 'Ñ') return "Ñ"
    val base = Normalizer.normalize(first.toString(), Normalizer.Form.NFD).firstOrNull() ?: return "#"
    return if (base.isLetter()) base.uppercaseChar().toString() else "#"
}
