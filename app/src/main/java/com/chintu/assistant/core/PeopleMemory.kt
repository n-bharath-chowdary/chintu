package com.chintu.assistant.core

import java.io.File
import java.security.MessageDigest

/**
 * One Markdown page per person: what you told Chintu about them, and what was said. Plain files and plain
 * rules, so nothing here is invented by a model.
 */
class PeopleMemory(private val folder: File) {
    data class Page(
        val name: String,
        val notes: List<String> = emptyList(),
        val log: List<String> = emptyList(),
        val language: Language? = null,
        /** You said which language; what they write no longer changes it. */
        val told: Boolean = false,
    ) {
        /** Other known names become [[links]], as Obsidian reads them. */
        fun markdown(links: Collection<String> = emptyList()): String {
            val others = links.filter { it.length > 2 && !it.equals(name, ignoreCase = true) }.sortedByDescending { it.length }
            val pattern = others.takeIf { it.isNotEmpty() }
                ?.let { list -> Regex("(?<![\\p{L}\\[])(${list.joinToString("|") { Regex.escape(it) }})(?![\\p{L}\\]])") }
            fun linked(line: String) = pattern?.replace(line) { "[[${it.value}]]" } ?: line
            return buildString {
                append("# $name\n\n")
                language?.let { append(LANGUAGE).append(it.label).append(if (told) TOLD else "").append("\n\n") }
                append("## Notes\n")
                notes.forEach { append("- ${linked(it)}\n") }
                append("\n## Said\n")
                log.forEach { append("- ${linked(it)}\n") }
            }
        }
    }

    private fun file(name: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(AllowList.key(name).toByteArray())
        return File(folder, digest.take(12).joinToString("") { "%02x".format(it) } + ".md")
    }

    private fun parse(text: String): Page? {
        val lines = text.lines()
        val name = lines.firstOrNull()?.removePrefix("# ")?.takeIf { it.isNotBlank() } ?: return null
        val said = lines.indexOf("## Said").let { if (it < 0) lines.size else it }
        fun items(part: List<String>) = part.filter { it.startsWith("- ") }.map { it.drop(2) }
        val line = lines.take(said).takeWhile { !it.startsWith("## ") }.firstOrNull { it.startsWith(LANGUAGE) }
        val language = line?.let { Language.named(it.removePrefix(LANGUAGE).removeSuffix(TOLD)) }
        return Page(name, items(lines.take(said)), items(lines.drop(said)), language, line?.endsWith(TOLD) == true)
    }

    fun read(name: String): Page? = synchronized(LOCK) { file(name).takeIf { it.exists() }?.let { parse(it.readText()) } }

    fun names(): List<String> = synchronized(LOCK) {
        folder.listFiles().orEmpty().mapNotNull { parse(it.readText())?.name }.sortedBy { it.lowercase() }
    }

    private fun change(name: String, edit: (Page) -> Page) = synchronized(LOCK) {
        folder.mkdirs()
        val page = edit(read(name) ?: Page(name))
        file(name).writeText(page.markdown())
    }

    private fun oneLine(text: String) = text.replace(Regex("\\s+"), " ").trim().take(MAX_LINE)

    fun note(name: String, text: String, date: String) = change(name) { page ->
        val line = oneLine(text)
        // Saying the same thing again moves it to the end, so it is brought up again.
        page.copy(notes = (page.notes.filterNot { it.substringAfter(' ').equals(line, true) } + "$date $line").takeLast(MAX_NOTES))
    }

    fun said(name: String, who: String, text: String, time: String) = change(name) { page ->
        page.copy(log = (page.log + "$time $who: ${oneLine(text)}").takeLast(MAX_LOG))
    }

    /** [told] is your own word for it; otherwise it is what their messages show, which never overrides yours. */
    fun language(name: String, language: Language, told: Boolean) = change(name) { page ->
        if (page.told && !told) page else page.copy(language = language, told = told)
    }

    fun forget(name: String): Boolean = synchronized(LOCK) { file(name).delete() }

    fun clear() = synchronized(LOCK) { folder.listFiles().orEmpty().forEach { it.delete() } }

    companion object {
        private val LOCK = Any()
        private const val LANGUAGE = "Language: "
        private const val TOLD = " (you told me)"
        const val MAX_NOTES = 200
        const val MAX_LOG = 300
        private const val MAX_LINE = 500

        private fun words(text: String) = text.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() }

        private fun title(relation: String) = relation.replaceFirstChar { it.uppercase() }

        /** Who "mom" or "Ravi" means when you ask about them; null when it is nobody Chintu knows of. */
        fun who(spoken: String, names: Collection<String>, aliases: Map<String, String>): String? {
            val key = People.key(spoken)
            aliases[key]?.let { return it }
            (People.match(spoken, names) as? PersonMatch.Found)?.let { return it.name }
            val word = spoken.trim().lowercase().removePrefix("my ")
            return if (People.isRelation(word)) title(key) else null
        }

        /** The person a remembered sentence is about, or null. */
        fun mentioned(text: String, names: Collection<String>, aliases: Map<String, String>): String? {
            val said = words(text)
            val line = " ${said.joinToString(" ")} "
            names.filter { words(it).isNotEmpty() && " ${words(it).joinToString(" ")} " in line }
                .maxByOrNull { it.length }?.let { return it }
            val relation = Regex("\\b(${People.RELATIONS})\\b").find(text.lowercase())?.value
            if (relation != null) {
                aliases[People.key(relation)]?.let { return it }
            }
            val firsts = names.groupBy { words(it).firstOrNull().orEmpty() }
            said.firstOrNull { it.length > 2 && firsts[it]?.size == 1 }?.let { return firsts.getValue(it)[0] }
            // A relation nobody is linked to yet counts only when it is clearly yours.
            return relation?.takeIf { line.startsWith(" $it ") || " my $it " in line }?.let { title(People.key(it)) }
        }
    }
}
