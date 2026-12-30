package com.chintu.assistant.core

/** Whether Android lets Chintu finish the job by itself. */
enum class Tap(val label: String) { NONE("No tap"), ONE("One tap"), MIXED("Mostly no tap") }

/** What Chintu can do, with something to say for each in every language. Every example is tested to work. */
enum class Ability(val title: String, val note: String, val tap: Tap, private vararg val said: String) {
    // English, Kannada, Telugu, Hindi, Tamil; several examples are separated by "|".
    ALARMS(
        "Alarms and timers", "Handed to your clock app without opening it.", Tap.NONE,
        "Wake me at six tomorrow|Set a timer for 10 minutes|Show my alarms", "Naale beligge 6 gantege alarm idu|10 nimisha timer idu",
        "Repu udayam 6 gantalaku alarm pettu|10 nimishala timer pettu", "Kal subah 6 baje alarm lagao|10 minute ka timer lagao",
        "Naalaikku kaalai 6 manikku alarm vai|10 nimisham timer vai",
    ),
    REMINDERS(
        "Reminders", "Chintu keeps these and rings on time. It asks before deleting any.", Tap.NONE,
        "Remind me to call the bank tomorrow at 11|Show my reminders", "Naale 11 gantege bank ge call maadodu nenapisu|Reminder torisu",
        "Repu 11 gantalaku bank ki call cheyadam gurtu cheyi|Reminder chupinchu", "Kal 11 baje bank ko call karna yaad dilana|Reminder dikhao",
        "Naalaikku 11 manikku bank ku call panna nyabagapaduthu|Reminder kaattu",
    ),
    LIGHT(
        "Torch, screen and rotation", "Brightness and rotation need one permission, once.", Tap.NONE,
        "Torch on|It's too bright|Turn off auto rotate", "Torch haaku|Brightness kadime maadu", "Torch on cheyi|Brightness tagginchu", "Torch jalao|Brightness kam karo", "Torch podu|Brightness kurai",
    ),
    SOUND(
        "Volume, silent and do not disturb", "Silent and Do not disturb need one permission, once.", Tap.NONE,
        "It's too loud|Put my phone on vibrate|Turn on do not disturb", "Sound kammi maadu|Phone silent maadu", "Volume tagginchu|Phone silent lo pettu", "Awaaz kam karo|Phone silent karo", "Sattham kurai|Phone silent pannu",
    ),
    MUSIC(
        "Music", "Works with the player that is open.", Tap.NONE,
        "Play some music|Next song|Pause", "Haadu haaku|Mundina haadu", "Paata pettu|Tarvata paata", "Gaana chalao|Agla gaana", "Paattu podu|Adutha paattu",
    ),
    OPEN(
        "Apps, settings and websites", "Opens any app you have and nearly any settings page.", Tap.NONE,
        "Open WhatsApp|Open battery settings|Open wikipedia.org", "WhatsApp open maadu", "WhatsApp open cheyi", "WhatsApp kholo", "WhatsApp open pannu",
    ),
    SWITCHES(
        "Wi-Fi, Bluetooth, mobile data, hotspot, location",
        "Android lets no ordinary app flip these. Chintu opens the switch, you tap it. As your digital assistant it can flip airplane mode and battery saver by itself.", Tap.ONE,
        "Switch off Wi-Fi|Turn on Bluetooth|Turn on hotspot", "Wifi off maadu|Bluetooth on maadu", "Wifi off cheyi|Bluetooth on cheyi", "Wifi band karo|Bluetooth chalu karo", "Wifi off pannu|Bluetooth on pannu",
    ),
    CAMERA(
        "Camera", "Opens ready to shoot. You press the shutter.", Tap.ONE,
        "Take a photo|Take a selfie|Record a video", "Photo tegi|Selfie tegi", "Photo teeyi|Selfie teeyi", "Photo kheecho|Selfie lo", "Photo edu|Selfie edu",
    ),
    PLACES(
        "Directions and search", "Opens your maps app or browser.", Tap.NONE,
        "Directions to the railway station|Search kannada songs on YouTube|Petrol pump near me", "Majestic ge daari torisu|Cricket score search maadu", "Charminar ki daari chupinchu|Cricket score search cheyi",
        "Station ka raasta dikhao|Cricket score search karo", "Marina beach ku vazhi kaattu|Cricket score search pannu",
    ),
    FACTS(
        "Battery, time, date and storage", "Answered on the phone.", Tap.NONE,
        "How much battery is left|What's the date|How much storage is left", "Battery eshtide|Time eshtu", "Battery entha undi|Time entha", "Battery kitni hai|Time kya hua", "Battery evlo irukku|Time enna",
    ),
    CALENDAR(
        "Calendar", "Reads your day. A new event goes straight in once you allow it.", Tap.MIXED,
        "What's on today|What's my next meeting", "Ivattu meeting yenu|Mundina meeting yaavaga", "Ee roju meeting enti", "Aaj ki meeting kya hai|Agli meeting kab hai", "Innaikku meeting enna",
    ),
    MESSAGES(
        "Messages and mail", "Reads them out and writes the reply. Nothing is sent until you say send or tap.", Tap.ONE,
        "Read my messages|Check my mail", "", "", "", "",
    ),
    PEOPLE(
        "Calls and chats", "A call needs the phone permission, or one tap.", Tap.MIXED,
        "Call mom|Open mom's chat", "Amma ge call maadu", "Amma ki call cheyi", "Mummy ko call karo", "Amma ku call pannu",
    ),
    MEMORY(
        "Notes and memory", "Kept on this phone.", Tap.NONE,
        "Remember that my locker is 12|What do you remember", "", "", "", "",
    ),
    ;

    /** What to say, in [language] where there is one, else in English. */
    fun examples(language: Language?): List<String> {
        val own = said.getOrNull(language?.let { ORDER.indexOf(it) } ?: 0).orEmpty()
        return own.ifEmpty { said[0] }.split('|')
    }

    companion object {
        private val ORDER = listOf(Language.ENGLISH, Language.KANNADA, Language.TELUGU, Language.HINDI, Language.TAMIL)

        /** Said plainly on the same screen. */
        const val CANNOT = "What no ordinary app may do: answer or record calls, lock the screen, take a screenshot, switch the phone off or " +
            "restart it, press buttons inside other apps, or delete your photos and files."
    }
}
