package com.chintu.assistant.assist

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.chintu.assistant.core.People
import com.chintu.assistant.core.PersonMatch
import com.chintu.assistant.core.ReplyText
import com.chintu.assistant.data.Settings

data class Person(val name: String, val number: String)

/** What to do once we know who is meant. */
enum class Then { CALL, WHATSAPP, SMS, NOTHING }

/** A question waiting for your next words or a picked contact. */
data class Question(val alias: String?, val then: Then, val among: List<String> = emptyList(), val asked: Long = System.currentTimeMillis())

/** Calls and chats by name, asking once when it doesn't know who you mean. */
class Contacts(private val context: Context) {
    private val settings = Settings(context)

    fun reach(who: String, then: Then): String {
        question = null
        People.number(who)?.let { return act(Person(who, it), then) }
        val key = People.key(who)
        settings.numbers[key]?.let { return act(Person(settings.aliases[key] ?: who, it), then) }
        if (!allowed(Manifest.permission.READ_CONTACTS)) return "Allow contacts in Chintu's Setup so I can find people."
        val wanted = settings.aliases[key] ?: who
        val people = all()
        return when (val match = People.match(wanted, people.keys)) {
            is PersonMatch.Found -> act(Person(match.name, people.getValue(match.name)), then)
            is PersonMatch.Several -> ask(Question(null, then, match.names), "Which one: ${match.names.take(4).joinToString(", ")}?")
            // "my mom" or "boss" that isn't a contact name: learn who it is.
            PersonMatch.None -> ask(Question(key, then), "Who do you mean by $who? Say the contact's name, or pick it.")
        }
    }

    /** "Lakshmi is my mom". */
    fun learn(alias: String, target: String): String {
        val key = People.key(alias)
        settings.aliases = settings.aliases + (key to target)
        settings.numbers = settings.numbers - key
        People.number(target)?.let {
            settings.numbers = settings.numbers + (key to it)
            return "Okay, that number is your $alias."
        }
        // Only a person needs a contact; "Goa is my favourite place" is just remembered.
        if (!People.isRelation(alias) || !allowed(Manifest.permission.READ_CONTACTS)) return "Okay, $alias means $target."
        val people = all()
        val match = People.match(target, people.keys)
        if (match !is PersonMatch.Found) {
            return ask(Question(key, Then.NOTHING), "I couldn't tell which contact $target is. Pick it, so I call the right one.")
        }
        settings.aliases = settings.aliases + (key to match.name)
        settings.numbers = settings.numbers + (key to people.getValue(match.name))
        return "Okay, ${match.name} is your $alias."
    }

    fun askWhoIs(relation: String): String =
        ask(Question(People.key(relation), Then.NOTHING), "Pick your $relation's contact, or say the name.")

    /** Your reply to the last question. Null if nothing was being asked. */
    fun answer(said: String): String? {
        val asked = pending() ?: return null
        val words = People.answer(said)
        if (ReplyText.isNo(said) || words.lowercase() in setOf("cancel", "never mind", "nevermind", "leave it", "no")) {
            question = null
            return "Okay."
        }
        People.number(words)?.let { return chosen(Person(words, it)) }
        val people = all()
        val names = asked.among.ifEmpty { people.keys }
        val position = listOf("first", "second", "third", "fourth").indexOfFirst { words.lowercase().removePrefix("the ").startsWith(it) }
        val match = asked.among.getOrNull(position)?.let { PersonMatch.Found(it) } ?: People.match(words, names)
        return when (match) {
            is PersonMatch.Found -> chosen(Person(match.name, people.getValue(match.name)))
            is PersonMatch.Several -> ask(asked.copy(among = match.names), "Which one: ${match.names.take(4).joinToString(", ")}?")
            PersonMatch.None -> ask(asked, "I couldn't find $words. Pick the contact, or say cancel.")
        }
    }

    /** A contact picked on screen. */
    fun chosen(person: Person): String {
        val asked = pending() ?: return "Say what to do, then the name."
        question = null
        asked.alias?.let {
            settings.aliases = settings.aliases + (it to person.name)
            settings.numbers = settings.numbers + (it to person.number)
        }
        val learnt = asked.alias?.let { "Okay, ${person.name} is your $it. " }.orEmpty()
        return if (asked.then == Then.NOTHING) learnt.trim() else learnt + act(person, asked.then)
    }

    private fun ask(next: Question, text: String): String {
        question = next.copy(asked = System.currentTimeMillis())
        return text
    }

    private fun act(person: Person, then: Then): String {
        val digits = person.number.filter(Char::isDigit)
        // A ten-digit number without a country code is taken as Indian.
        val international = if (digits.length == 10) "91$digits" else digits
        return when (then) {
            Then.NOTHING -> ""
            Then.CALL -> call(person)
            Then.SMS -> open(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${person.number}")), opening(person))
            Then.WHATSAPP -> open(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$international")).setPackage("com.whatsapp"),
                opening(person),
            )
        }
    }

    private fun opening(person: Person) =
        "Opening ${person.name}'s chat" + PeopleBook(context).brief(person.name)?.let { ". You noted: $it" }.orEmpty()

    private fun call(person: Person): String {
        val uri = Uri.fromParts("tel", person.number, null)
        return if (allowed(Manifest.permission.CALL_PHONE)) {
            open(Intent(Intent.ACTION_CALL, uri), "Calling ${person.name}")
        } else {
            open(Intent(Intent.ACTION_DIAL, uri), "Tap call. Allow dialing in Setup and I'll call for you.")
        }
    }

    private fun open(intent: Intent, done: String): String = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        done
    } catch (e: ActivityNotFoundException) {
        "No app on this phone can do that."
    }

    /** Name to number, taking the number marked as default when a contact has several. */
    private fun all(): Map<String, String> {
        val people = LinkedHashMap<String, String>()
        if (!allowed(Manifest.permission.READ_CONTACTS)) return people
        context.contentResolver.query(
            Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null,
            "${Phone.IS_SUPER_PRIMARY} DESC, ${Phone.IS_PRIMARY} DESC",
        )?.use {
            while (it.moveToNext()) {
                val name = it.getString(0) ?: continue
                val number = it.getString(1) ?: continue
                people.putIfAbsent(name, number)
            }
        }
        return people
    }

    private fun allowed(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val PATIENCE_MS = 120_000L
        private var question: Question? = null

        /** Something else has taken over, so the question is no longer on screen. */
        fun drop() {
            question = null
        }

        /** The question still worth answering, if any. */
        fun pending(): Question? = question?.takeIf { System.currentTimeMillis() - it.asked < PATIENCE_MS }
    }
}
