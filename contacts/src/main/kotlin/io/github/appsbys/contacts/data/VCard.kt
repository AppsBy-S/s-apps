package io.github.appsbys.contacts.data

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/** One contact in a vCard file. */
class VCardEntry(val data: ContactData, val photo: ByteArray?)

/**
 * Minimal vCard reader and writer. Writes vCard 3.0; reads 2.1 (quoted-printable, as exported
 * by older phones), 3.0 and 4.0. Unknown properties are ignored.
 */
object VCard {

    // ---- Writing ----

    fun write(entries: List<VCardEntry>, out: Appendable) {
        for (e in entries) {
            val d = e.data.cleaned()
            val n = d.name
            out.line("BEGIN:VCARD")
            out.line("VERSION:3.0")
            out.line("N:" + listOf(n.family, n.given, n.middle, n.prefix, n.suffix).joinToString(";") { escape(it) })
            out.line("FN:" + escape(d.displayName.ifEmpty { n.composed() }))
            if (d.company.isNotEmpty()) out.line("ORG:" + escape(d.company))
            if (d.title.isNotEmpty()) out.line("TITLE:" + escape(d.title))
            for (p in d.phones) out.line("TEL;TYPE=${telType(p.type)}:" + escape(p.value))
            for (m in d.emails) out.line("EMAIL;TYPE=INTERNET${emailType(m.type)}:" + escape(m.value))
            for (a in d.addresses) out.line("ADR;TYPE=${adrType(a.type)}:;;" + escape(a.value) + ";;;;")
            if (d.birthday.isNotEmpty()) out.line("BDAY:" + d.birthday)
            for (w in d.websites) out.line("URL:" + w.value)
            if (d.note.isNotEmpty()) out.line("NOTE:" + escape(d.note))
            e.photo?.let { out.line("PHOTO;ENCODING=b;TYPE=JPEG:" + Base64.encodeToString(it, Base64.NO_WRAP)) }
            out.line("END:VCARD")
        }
    }

    /** Writes a line, folded at 75 characters as the spec asks. */
    private fun Appendable.line(s: String) {
        if (s.length <= 75) {
            append(s).append("\r\n")
            return
        }
        append(s, 0, 75).append("\r\n")
        var i = 75
        while (i < s.length) {
            val end = minOf(i + 74, s.length)
            append(' ').append(s, i, end).append("\r\n")
            i = end
        }
    }

    private fun escape(s: String) = s
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\r\n", "\n")
        .replace("\n", "\\n")

    private fun telType(type: Int) = when (type) {
        Phone.TYPE_MOBILE -> "CELL"
        Phone.TYPE_HOME -> "HOME"
        Phone.TYPE_WORK -> "WORK"
        Phone.TYPE_FAX_WORK -> "WORK,FAX"
        Phone.TYPE_FAX_HOME -> "HOME,FAX"
        Phone.TYPE_PAGER -> "PAGER"
        else -> "VOICE"
    }

    private fun emailType(type: Int) = when (type) {
        Email.TYPE_HOME -> ",HOME"
        Email.TYPE_WORK -> ",WORK"
        else -> ""
    }

    private fun adrType(type: Int) = when (type) {
        StructuredPostal.TYPE_HOME -> "HOME"
        StructuredPostal.TYPE_WORK -> "WORK"
        else -> "POSTAL"
    }

    // ---- Reading ----

    fun parse(text: String): List<VCardEntry> {
        val lines = unfold(text)
        val result = ArrayList<VCardEntry>()
        var current: EntryBuilder? = null
        for (line in lines) {
            when {
                line.equals("BEGIN:VCARD", ignoreCase = true) -> current = EntryBuilder()
                line.equals("END:VCARD", ignoreCase = true) -> {
                    current?.build()?.let { if (!it.data.isEmpty || it.photo != null) result += it }
                    current = null
                }
                current != null && line.isNotBlank() -> current.property(line)
            }
        }
        return result
    }

    private fun unfold(text: String): List<String> {
        val out = ArrayList<String>()
        for (raw in text.split(Regex("\r\n|\n|\r"))) {
            val last = out.lastOrNull()
            when {
                // Quoted-printable soft line break: "=" at the end continues on the next line.
                last != null && last.endsWith("=") && isQuotedPrintable(last) ->
                    out[out.lastIndex] = last.dropLast(1) + raw
                last != null && (raw.startsWith(" ") || raw.startsWith("\t")) ->
                    out[out.lastIndex] = last + raw.substring(1)
                else -> out += raw
            }
        }
        return out
    }

    private fun isQuotedPrintable(line: String): Boolean {
        val colon = line.indexOf(':')
        return colon > 0 && line.substring(0, colon).contains("QUOTED-PRINTABLE", ignoreCase = true)
    }

    private class EntryBuilder {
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
        var photo: ByteArray? = null

        fun property(line: String) {
            val colon = unquotedColon(line)
            if (colon < 0) return
            val head = line.substring(0, colon)
            var value = line.substring(colon + 1)
            val parts = head.split(';')
            val prop = parts[0].substringAfterLast('.').uppercase()
            val types = HashSet<String>()
            var encoding = ""
            var charset = "UTF-8"
            var valueType = ""
            for (p in parts.drop(1)) {
                val eq = p.indexOf('=')
                if (eq < 0) {
                    val bare = p.uppercase()
                    if (bare == "QUOTED-PRINTABLE" || bare == "BASE64" || bare == "B") encoding = bare else types += bare
                    continue
                }
                val key = p.substring(0, eq).uppercase()
                val v = p.substring(eq + 1).trim('"')
                when (key) {
                    "TYPE" -> v.uppercase().split(',').forEach { types += it.trim() }
                    "ENCODING" -> encoding = v.uppercase()
                    "CHARSET" -> charset = v
                    "VALUE" -> valueType = v.uppercase()
                }
            }
            if (encoding == "QUOTED-PRINTABLE") value = decodeQuotedPrintable(value, charset)

            when (prop) {
                "FN" -> displayName = unescape(value).trim()
                "N" -> {
                    val c = splitCompound(value).map { unescape(it).trim() }
                    name = Name(
                        family = c.getOrElse(0) { "" },
                        given = c.getOrElse(1) { "" },
                        middle = c.getOrElse(2) { "" },
                        prefix = c.getOrElse(3) { "" },
                        suffix = c.getOrElse(4) { "" },
                    )
                }
                "TEL" -> unescape(value).removePrefix("tel:").trim().takeIf { it.isNotEmpty() }
                    ?.let { phones += Field(it, phoneType(types)) }
                "EMAIL" -> unescape(value).removePrefix("mailto:").trim().takeIf { it.isNotEmpty() }
                    ?.let { emails += Field(it, emailType(types)) }
                "ADR" -> {
                    // PO box; extended; street; city; region; postal code; country
                    val c = splitCompound(value).map { unescape(it).trim() }
                    fun at(i: Int) = c.getOrElse(i) { "" }
                    val street = listOf(at(0), at(1), at(2)).filter { it.isNotEmpty() }.joinToString("\n")
                    val city = listOf(at(5), at(3)).filter { it.isNotEmpty() }.joinToString(" ")
                    val formatted = listOf(street, city, at(4), at(6)).filter { it.isNotEmpty() }.joinToString("\n")
                    if (formatted.isNotEmpty()) addresses += Field(formatted, addressType(types))
                }
                "ORG" -> company = splitCompound(value).map { unescape(it).trim() }.filter { it.isNotEmpty() }.joinToString(", ")
                "TITLE" -> title = unescape(value).trim()
                "BDAY" -> birthday = normalizeBirthday(value)
                "URL" -> unescape(value).trim().takeIf { it.isNotEmpty() }
                    ?.let { websites += Field(it, Website.TYPE_OTHER) }
                "NOTE" -> note = unescape(value).replace("\r\n", "\n").trim()
                "PHOTO" -> photo = decodePhoto(value, encoding, valueType) ?: photo
            }
        }

        fun build() = VCardEntry(
            ContactData(
                name = name, displayName = displayName,
                phones = phones.toList(), emails = emails.toList(), addresses = addresses.toList(),
                company = company, title = title, birthday = birthday,
                websites = websites.toList(), note = note,
            ),
            photo,
        )
    }

    private fun unquotedColon(line: String): Int {
        var quoted = false
        for ((i, ch) in line.withIndex()) {
            if (ch == '"') quoted = !quoted
            if (ch == ':' && !quoted) return i
        }
        return -1
    }

    /** Splits on ";" that isn't escaped with a backslash. Escapes are kept for [unescape]. */
    private fun splitCompound(value: String): List<String> {
        val parts = ArrayList<String>()
        val sb = StringBuilder()
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                sb.append(ch).append(value[i + 1])
                i += 2
                continue
            }
            if (ch == ';') {
                parts += sb.toString()
                sb.clear()
            } else {
                sb.append(ch)
            }
            i++
        }
        parts += sb.toString()
        return parts
    }

    private fun unescape(value: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                val next = value[i + 1]
                sb.append(if (next == 'n' || next == 'N') '\n' else next)
                i += 2
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }

    private fun decodeQuotedPrintable(value: String, charset: String): String {
        val bytes = ByteArrayOutputStream()
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '=' && i + 2 < value.length) {
                val hex = value.substring(i + 1, i + 3).toIntOrNull(16)
                if (hex != null) {
                    bytes.write(hex)
                    i += 3
                    continue
                }
            }
            bytes.write(ch.toString().toByteArray(Charsets.UTF_8))
            i++
        }
        val cs = runCatching { Charset.forName(charset) }.getOrDefault(Charsets.UTF_8)
        return String(bytes.toByteArray(), cs)
    }

    private fun decodePhoto(value: String, encoding: String, valueType: String): ByteArray? {
        val v = value.trim()
        val base64 = when {
            v.startsWith("data:", ignoreCase = true) -> v.substringAfter(",", "")
            encoding == "B" || encoding == "BASE64" -> v
            else -> return null // a link to a photo somewhere else: not downloaded
        }
        if (valueType == "URI" && !v.startsWith("data:", ignoreCase = true)) return null
        return runCatching { Base64.decode(base64.filterNot { it.isWhitespace() }, Base64.DEFAULT) }
            .getOrNull()?.takeIf { it.isNotEmpty() }
    }

    private fun normalizeBirthday(raw: String): String {
        val v = raw.trim().substringBefore('T')
        return when {
            Regex("\\d{8}").matches(v) -> "${v.substring(0, 4)}-${v.substring(4, 6)}-${v.substring(6, 8)}"
            Regex("--\\d{4}").matches(v) -> "--${v.substring(2, 4)}-${v.substring(4, 6)}"
            else -> v
        }
    }

    private fun phoneType(types: Set<String>) = when {
        "CELL" in types -> Phone.TYPE_MOBILE
        "FAX" in types && "WORK" in types -> Phone.TYPE_FAX_WORK
        "FAX" in types -> Phone.TYPE_FAX_HOME
        "PAGER" in types -> Phone.TYPE_PAGER
        "WORK" in types -> Phone.TYPE_WORK
        "HOME" in types -> Phone.TYPE_HOME
        else -> Phone.TYPE_OTHER
    }

    private fun emailType(types: Set<String>) = when {
        "WORK" in types -> Email.TYPE_WORK
        "HOME" in types -> Email.TYPE_HOME
        "CELL" in types -> Email.TYPE_MOBILE
        else -> Email.TYPE_OTHER
    }

    private fun addressType(types: Set<String>) = when {
        "WORK" in types -> StructuredPostal.TYPE_WORK
        "HOME" in types -> StructuredPostal.TYPE_HOME
        else -> StructuredPostal.TYPE_OTHER
    }
}
