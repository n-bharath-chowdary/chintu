package com.chintu.assistant.assist

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.MediaStore
import com.chintu.assistant.core.Language
import com.chintu.assistant.core.People
import com.chintu.assistant.core.PersonMatch
import com.chintu.assistant.core.PeopleMemory
import com.chintu.assistant.core.SensitiveFilter
import com.chintu.assistant.data.Settings
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** [PeopleMemory] on this phone: it stays in the app's own storage unless you copy it out. */
class PeopleBook(private val context: Context) {
    private val settings = Settings(context)
    private val memory = PeopleMemory(File(context.filesDir, "people"))

    private fun date() = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
    private fun time() = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))

    fun names() = memory.names()

    /** A line someone said or you sent. Codes, passwords and account numbers are never kept. */
    fun said(name: String, who: String, text: String) {
        if (!settings.rememberPeople || text.isBlank() || SensitiveFilter.isSensitive(text)) return
        memory.said(name, who, text, time())
        // Their page notes which language they write to you in.
        val language = if (who == "them") Language.detect(text) else null
        if (language != null && language != Language.ENGLISH) memory.language(name, language, told = false)
    }

    /** "Ravi speaks Kannada". Returns what to say. */
    fun setLanguage(spoken: String, language: Language): String {
        if (!settings.rememberPeople) return "Turn on Remember people first, on the People screen."
        val several = People.match(spoken, memory.names() + contacts()) as? PersonMatch.Several
        if (several != null && find(spoken) == null) return "Which one: ${several.names.take(4).joinToString(", ")}?"
        val name = find(spoken) ?: spoken.trim().removePrefix("my ").replaceFirstChar { it.uppercase() }
        memory.language(name, language, told = true)
        return "Okay, replies to $name will be in ${language.label}."
    }

    /** The language to draft a reply to this message in; null matches the message. */
    fun replyLanguage(name: String, message: String): Language? {
        val pages = pages(name)
        val told = pages.firstOrNull { it.told }?.language
        val heard = pages.firstNotNullOfOrNull { it.language }
        return Language.forReply(told, message, heard, settings.replyLanguage)
    }

    /** Files a remembered sentence under whoever it is about, and says who that was. */
    fun remember(text: String): String? {
        if (!settings.rememberPeople || SensitiveFilter.isSensitive(text)) return null
        val name = PeopleMemory.mentioned(text, memory.names() + contacts() + settings.aliases.filterKeys(People::isRelation).values, settings.aliases)
            ?: return null
        memory.note(name, text, date())
        return name
    }

    /** "note about mom: ..." names the person outright. */
    fun note(spoken: String, text: String): String? {
        if (!settings.rememberPeople || SensitiveFilter.isSensitive(text)) return null
        val name = find(spoken) ?: spoken.trim().replaceFirstChar { it.uppercase() }
        memory.note(name, text, date())
        return name
    }

    fun find(spoken: String): String? =
        PeopleMemory.who(spoken, memory.names(), settings.aliases)
            ?: PeopleMemory.who(spoken, contacts(), settings.aliases)

    /** A person's pages: their own, and any kept under "Mom" before Chintu knew who that was. */
    private fun pages(name: String): List<PeopleMemory.Page> {
        val others = settings.aliases.filter { it.value.equals(name, ignoreCase = true) }.keys
            .map { it.replaceFirstChar(Char::uppercase) }
        return (listOf(name) + others).mapNotNull(memory::read)
    }

    /** The latest things you noted about them, to bring up. Null when there is nothing. */
    fun brief(name: String, count: Int = 2): String? =
        pages(name).flatMap { it.notes }.sorted().takeLast(count)
            .joinToString(". ") { it.substringAfter(' ').trimEnd('.') }.ifEmpty { null }

    /** What Chintu knows, in words to speak. Null when it knows nothing. */
    fun about(spoken: String): String? {
        val name = find(spoken) ?: return null
        val noted = brief(name, 5)
        val last = pages(name).flatMap { it.log }.maxOrNull()
        if (noted == null && last == null) return null
        return listOfNotNull(
            noted?.let { "About $name: $it." },
            last?.let { "Last, on ${it.take(10)}, ${lastLine(name, it)}" },
        ).joinToString(" ")
    }

    /** The newest thing they said, for when no message is waiting. */
    fun lastHeard(spoken: String): String? {
        val name = find(spoken) ?: return null
        val line = pages(name).flatMap { it.log }.filter { " them: " in it }.maxOrNull() ?: return null
        return "Nothing new. On ${line.take(10)}, $name said: ${line.substringAfter(" them: ")}"
    }

    private fun lastLine(name: String, line: String): String {
        val rest = line.drop(17) // "yyyy-MM-dd HH:mm "
        val who = rest.substringBefore(": ")
        val words = rest.substringAfter(": ")
        // A call transcript holds both voices, so it isn't put in either one's mouth.
        return when (who) {
            "call" -> "on a call: $words"
            "me" -> "you said: $words"
            else -> "$name said: $words"
        }
    }

    fun page(name: String) = pages(name).joinToString("\n") { it.markdown(memory.names()) }

    fun forget(spoken: String): Boolean {
        val name = PeopleMemory.who(spoken, memory.names(), settings.aliases) ?: return false
        return pages(name).map { memory.forget(it.name) }.any { it }
    }

    fun clear() = memory.clear()

    /** Writes a copy of every page to Documents, where Obsidian can open the folder. Returns a sentence to show. */
    fun export(): String {
        val names = memory.names()
        if (names.isEmpty()) return "Nothing to copy yet."
        val collection = MediaStore.Files.getContentUri("external")
        try {
            val used = HashSet<String>()
            for (name in names) {
                val plain = name.filter { it.isLetterOrDigit() || it in " +-_" }.trim().ifEmpty { "person" }
                // Two people whose names differ only by an emoji must not share a file.
                var title = plain
                var next = 2
                while (!used.add(title.lowercase())) title = "$plain ${next++}"
                val target = existing(collection, "$title.md") ?: context.contentResolver.insert(
                    collection,
                    ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, "$title.md")
                        put(MediaStore.MediaColumns.MIME_TYPE, "text/markdown")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER)
                    },
                ) ?: return "The phone wouldn't create the files."
                context.contentResolver.openOutputStream(target, "wt")?.use {
                    it.write(memory.read(name)!!.markdown(names).toByteArray())
                } ?: return "The phone wouldn't write the files."
            }
        } catch (e: IOException) {
            return "Couldn't copy the pages: ${e.message}"
        } catch (e: SecurityException) {
            return "The phone wouldn't let me replace an older copy. Delete $FOLDER and try again."
        }
        return "Copied ${names.size} pages to $FOLDER."
    }

    private fun existing(collection: Uri, file: String): Uri? = context.contentResolver.query(
        collection, arrayOf(MediaStore.MediaColumns._ID),
        "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?",
        arrayOf(file, "$FOLDER/"), null,
    )?.use { if (it.moveToFirst()) ContentUris.withAppendedId(collection, it.getLong(0)) else null }

    private fun contacts(): List<String> {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val names = LinkedHashSet<String>()
        context.contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME), null, null, null)?.use {
            while (it.moveToNext()) it.getString(0)?.let(names::add)
        }
        return names.toList()
    }

    private companion object {
        const val FOLDER = "Documents/Chintu people"
    }
}
