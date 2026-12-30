package com.chintu.assistant.core

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

/** What can be switched on and off. [label] is how Chintu names it. */
enum class Gadget(val label: String) {
    TORCH("Torch"), WIFI("Wi-Fi"), BLUETOOTH("Bluetooth"), MOBILE_DATA("Mobile data"), HOTSPOT("Hotspot"),
    AIRPLANE("Airplane mode"), LOCATION("Location"), DND("Do not disturb"), ROTATE("Auto-rotate"),
    BATTERY_SAVER("Battery saver"), NFC("NFC"), AUTO_BRIGHTNESS("Auto brightness"),
}

enum class VolumeOf { MEDIA, RING, ALARM }
enum class Ringer { NORMAL, VIBRATE, SILENT }
enum class Move { UP, DOWN, MAX, MIN, SET }

/** [percent] is only used with [Move.SET]. */
data class Level(val move: Move, val percent: Int = 0)

enum class Shot { PHOTO, SELFIE, VIDEO }
enum class PhoneFact { BATTERY, TIME, DATE, STORAGE, NEXT_ALARM }
enum class SearchIn { WEB, YOUTUBE, PLAY_STORE, MAPS }

/** Settings pages Android lets any app open. [said] are the words for it, longest first where one holds another. */
enum class SettingsPage(val label: String, val action: String, val said: String) {
    WIFI("Wi-Fi", "android.settings.WIFI_SETTINGS", "wi ?fi|network"),
    BLUETOOTH("Bluetooth", "android.settings.BLUETOOTH_SETTINGS", "bluetooth"),
    NETWORK("network", "android.settings.WIRELESS_SETTINGS", "mobile network|sim(?: card)?|internet|connections?"),
    DATA("data usage", "android.settings.DATA_USAGE_SETTINGS", "(?:mobile )?data(?: usage)?|data saver"),
    HOTSPOT("hotspot", "android.settings.TETHER_SETTINGS", "hotspot|tethering"),
    AIRPLANE("airplane mode", "android.settings.AIRPLANE_MODE_SETTINGS", "(?:aero|air)plane(?: mode)?|flight mode"),
    LOCATION("location", "android.settings.LOCATION_SOURCE_SETTINGS", "location|gps"),
    NFC("NFC", "android.settings.NFC_SETTINGS", "nfc"),
    CAST("cast", "android.settings.CAST_SETTINGS", "cast|screen cast|wireless display"),
    VPN("VPN", "android.settings.VPN_SETTINGS", "vpn"),
    DISPLAY("display", "android.settings.DISPLAY_SETTINGS", "display|screen|brightness|dark mode|dark theme|light mode|light theme|wallpaper|font size"),
    NIGHT_LIGHT("night light", "android.settings.NIGHT_DISPLAY_SETTINGS", "night light|eye comfort|eye care|blue light"),
    SOUND("sound", "android.settings.SOUND_SETTINGS", "sound|volume|ringtone|vibration"),
    DND("Do not disturb", "android.settings.ZEN_MODE_SETTINGS", "do not disturb|dnd"),
    NOTIFICATIONS("notification", "android.settings.ALL_APPS_NOTIFICATION_SETTINGS", "notifications?"),
    BATTERY("battery", "android.intent.action.POWER_USAGE_SUMMARY", "battery|power"),
    BATTERY_SAVER("battery saver", "android.settings.BATTERY_SAVER_SETTINGS", "battery saver|power saver|power saving"),
    STORAGE("storage", "android.settings.INTERNAL_STORAGE_SETTINGS", "storage|memory"),
    APPS("apps", "android.settings.MANAGE_ALL_APPLICATIONS_SETTINGS", "apps?|applications?"),
    DEFAULT_APPS("default apps", "android.settings.MANAGE_DEFAULT_APPS_SETTINGS", "default apps?"),
    SECURITY("security", "android.settings.SECURITY_SETTINGS", "security|screen lock|lock screen|fingerprint|password|face unlock"),
    PRIVACY("privacy", "android.settings.PRIVACY_SETTINGS", "privacy|permissions?"),
    ACCOUNTS("accounts", "android.settings.SYNC_SETTINGS", "accounts?|sync"),
    LANGUAGE("language", "android.settings.LOCALE_SETTINGS", "languages?"),
    KEYBOARD("keyboard", "android.settings.INPUT_METHOD_SETTINGS", "keyboard"),
    DATE("date and time", "android.settings.DATE_SETTINGS", "date(?: and time)?|time(?: zone)?|clock"),
    ACCESSIBILITY("accessibility", "android.settings.ACCESSIBILITY_SETTINGS", "accessibility"),
    PRINT("printing", "android.settings.ACTION_PRINT_SETTINGS", "print(?:er|ing)?"),
    ABOUT("about phone", "android.settings.DEVICE_INFO_SETTINGS", "about(?: (?:the |my )?(?:phone|device))?|device info|phone info"),
    UPDATE("system update", "android.settings.SYSTEM_UPDATE_SETTINGS", "(?:system |software |phone )?updates?"),
    ALL("phone", "android.settings.SETTINGS", "phone|system|android|main|all"),
    ;

    companion object {
        fun named(said: String): SettingsPage? {
            val words = said.trim().lowercase()
            return entries.firstOrNull { Regex(it.said).matches(words) }
        }
    }
}

/** Things the phone itself does. None of these needs a model. */
sealed interface PhoneCommand : Command {
    /** [at] is the first ring, null to ask for the time. [days] makes it repeat. */
    data class SetAlarm(val at: LocalDateTime?, val days: Set<DayOfWeek> = emptySet(), val label: String? = null) : PhoneCommand
    data object ShowAlarms : PhoneCommand
    /** [at] null means the next one, or the one ringing. */
    data class DismissAlarm(val at: LocalTime? = null) : PhoneCommand
    data object SnoozeAlarm : PhoneCommand
    /** [seconds] null to ask how long. */
    data class SetTimer(val seconds: Long?) : PhoneCommand
    data object ShowTimers : PhoneCommand
    data class Remind(val text: String?, val at: LocalDateTime?, val days: Set<DayOfWeek> = emptySet()) : PhoneCommand
    data object ShowReminders : PhoneCommand
    /** Asks before deleting. [about] null means all of them. */
    data class DropReminder(val about: String?) : PhoneCommand
    /** [on] null shows the control without saying which way. */
    data class Switch(val what: Gadget, val on: Boolean?) : PhoneCommand
    data class IsOn(val what: Gadget) : PhoneCommand
    data class Volume(val level: Level, val sound: VolumeOf = VolumeOf.MEDIA) : PhoneCommand
    data class Mute(val on: Boolean) : PhoneCommand
    data class Ring(val mode: Ringer) : PhoneCommand
    data class Brightness(val level: Level) : PhoneCommand
    data class OpenSettings(val page: SettingsPage) : PhoneCommand
    /** The page Android has for one app: permissions, force stop, uninstall. */
    data class AppInfo(val app: String) : PhoneCommand
    data class OpenSite(val url: String) : PhoneCommand
    data class Search(val query: String, val where: SearchIn = SearchIn.WEB) : PhoneCommand
    data class Camera(val shot: Shot) : PhoneCommand
    data class Directions(val to: String) : PhoneCommand
    data class Tell(val fact: PhoneFact) : PhoneCommand
    data object Home : PhoneCommand
    data object Abilities : PhoneCommand
}
