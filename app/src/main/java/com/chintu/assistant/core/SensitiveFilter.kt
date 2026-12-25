package com.chintu.assistant.core

/** Messages that must never leave the phone: one-time codes, PINs, passwords, card and ID numbers. */
object SensitiveFilter {
    private val words = Regex(
        "\\b(otp|one[- ]time|passcode|password|passwd|cvv|upi pin|mpin|atm pin|verification code|security code|login code|a/c|acct|aadhaar|aadhar)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val codeWithNumber = Regex(
        "\\b(code|pin)\\b\\D{0,20}\\b\\d{3,8}\\b|\\b\\d{3,8}\\b\\D{0,20}\\b(code|pin)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val longNumber = Regex("(?:\\d[ -]?){11,}\\d")
    private val phone = Regex("\\+\\d{1,3}[ -]?\\d{5}[ -]?\\d{5}")

    fun isSensitive(text: String): Boolean =
        words.containsMatchIn(text) ||
            codeWithNumber.containsMatchIn(text) ||
            longNumber.containsMatchIn(text.replace(phone, " "))
}
