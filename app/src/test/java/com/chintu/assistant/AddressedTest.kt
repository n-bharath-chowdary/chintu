package com.chintu.assistant

import com.chintu.assistant.core.Addressed
import com.chintu.assistant.core.Addressed.Person
import com.chintu.assistant.core.Addressed.Several
import com.chintu.assistant.core.Addressed.To
import com.chintu.assistant.core.Sound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AddressedTest {
    private val people = listOf(Person("Meghana"), Person("Ravi Kumar"), Person("Lakshmi"), Person("Lakshmi", "mom"))

    private fun check(said: String, name: String?, text: String?, replyingTo: String? = null) =
        assertEquals(said, To(name, text), Addressed.read(said, people, replyingTo))

    /** Heard the same whether or not Chintu was already asking about them. */
    private fun both(said: String, text: String?) {
        check(said, "Meghana", text)
        check(said, "Meghana", text, "Meghana")
    }

    @Test fun onlyTheMessageIsLeft() {
        both("send Meghana okay, good. Let's talk about it later", "okay, good. Let's talk about it later")
        both("Send Meghana, okay good", "okay good")
        both("okay, please send Meghana a lot of thanks", "a lot of thanks")
        both("send a message to Meghana saying I'm late", "I'm late")
        both("tell Meghana that I'm late", "I'm late")
        both("text Meghana see you at 5?", "see you at 5?")
        both("reply to Meghana that it's fine", "it's fine")
        both("send okay good to Meghana", "okay good")
        both("send Meghana that file is ready", "that file is ready")
        both("send Meghana", null)
        check("tell mom I ate", "Lakshmi", "I ate")
        check("send my mom good night", "Lakshmi", "good night")
        check("send her on my way", null, "on my way", "Meghana")
    }

    @Test fun theNameMayBeSpelledDifferently() {
        for (heard in listOf("Megana", "Meghna", "Meghanaa", "meghana", "Meg hana", "ಮೇಘನಾ", "మేఘన", "मेघना", "மேகனா")) {
            both("send $heard okay good", "okay good")
        }
        // A changed consonant could be someone else, so it counts only while answering that person.
        assertNull(Addressed.read("send Meghala okay", people))
        check("send Meghala okay", "Meghana", "okay", "Meghana")
    }

    @Test fun inTheOtherLanguages() {
        both("ಮೇಘನಾಗೆ ಸರಿ ಆಮೇಲೆ ಮಾತಾಡೋಣ ಅಂತ ಕಳಿಸು", "ಸರಿ ಆಮೇಲೆ ಮಾತಾಡೋಣ")
        both("ಮೇಘನಾಗೆ ಹೇಳು ನಾಳೆ ಸಿಗೋಣ", "ನಾಳೆ ಸಿಗೋಣ")
        both("Meghana ge naale siguva anta message maadu", "naale siguva")
        both("ಸೆಂಡ್ ಮೇಘನಾ ಓಕೆ ಗುಡ್", "ಓಕೆ ಗುಡ್")
        both("మేఘనకి సరే తర్వాత మాట్లాడదాం అని పంపు", "సరే తర్వాత మాట్లాడదాం")
        both("Meghana ki repu kaluddam ani cheppu", "repu kaluddam")
        both("मेघना को बोलो कि मैं आ रहा हूँ", "मैं आ रहा हूँ")
        both("मेघना को ठीक है भेज दो", "ठीक है")
        both("main aa raha hoon Meghana ko bhejo", "main aa raha hoon")
        both("மேகனாவுக்கு சரி அப்புறம் பேசலாம்னு அனுப்பு", "சரி அப்புறம் பேசலாம்")
        both("Meghana ku naalaikku varen nu sollu", "naalaikku varen")
        both("ಮೇಘನಾಗೆ ರಿಪ್ಲೈ ಮಾಡು", null)
        check("ರವಿಗೆ ಕಾಲ್ ಮಾಡು ಅಂತ ಹೇಳು", "Ravi Kumar", "ಕಾಲ್ ಮಾಡು")
    }

    @Test fun ordinaryWordsStayAsTheyAre() {
        for (message in listOf(
            "send me the file", "okay good", "tell me when you reach", "send Meghana's photo", "send it tomorrow",
            "call Ravi", "open WhatsApp", "ನಾಳೆ ಸಿಗೋಣ", "मैं आ रहा हूँ", "sending it now", "text me later",
            "send Suresh okay", "sender Meghana",
        )) {
            assertNull(message, Addressed.read(message, people))
            assertNull(message, Addressed.read(message, people, "Meghana"))
        }
        // While answering Ravi, telling someone else something is part of the message; sending is not.
        assertNull(Addressed.read("tell Meghana I said hi", people, "Ravi Kumar"))
        assertNull(Addressed.read("मेघना को बोलो मैं आऊँगा", people, "Ravi Kumar"))
        check("send Meghana okay", "Meghana", "okay", "Ravi Kumar")
    }

    @Test fun neverGuessesBetweenTwoPeople() {
        val two = listOf(Person("Ravi Kumar"), Person("Ravi Teja"), Person("Rani"))
        assertEquals(Several(listOf("Ravi Kumar", "Ravi Teja")), Addressed.read("send Ravi okay", two))
        assertEquals(To("Ravi Teja", "okay"), Addressed.read("send Ravi Teja okay", two))
        assertEquals(To("Ravi Teja", "okay"), Addressed.read("send Ravi okay", two, "Ravi Teja"))
        assertEquals(To("Rani", "okay"), Addressed.read("send Rani okay", two, "Ravi Teja"))
        assertEquals(To("Ravi Teja", "on my way"), Addressed.person("ravee teja on my way", two))
    }

    @Test fun soundsAreComparedAcrossScripts() {
        for ((name, others) in mapOf(
            "Rahul" to listOf("राहुल", "ರಾಹುಲ್", "రాహుల్", "ராஹுல்"),
            "Deepa" to listOf("Dipa", "दीपा", "ದೀಪಾ", "தீபா"),
            "Priya" to listOf("Preeya", "प्रिया", "ಪ್ರಿಯಾ", "ప్రియ"),
        )) for (other in others) assertEquals(other, Sound.key(name), Sound.key(other))
    }
}
