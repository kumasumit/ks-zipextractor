package com.ks.zipextractor.settings

/** User language choice following the KS-Suite language rule: System default, English, Hindi. */
enum class LanguageChoice(val saved: String) {
    System("system"),
    English("en"),
    Hindi("hi");

    companion object {
        fun parse(saved: String?): LanguageChoice = entries.firstOrNull { it.saved == saved } ?: System
    }
}

val supportedLanguages = listOf("en", "hi")

fun resolveLanguage(choice: LanguageChoice, preferred: List<String>): String = when (choice) {
    LanguageChoice.English -> "en"
    LanguageChoice.Hindi -> "hi"
    LanguageChoice.System -> preferred
        .map { it.substringBefore('-').substringBefore('_').lowercase() }
        .firstOrNull { it in supportedLanguages }
        ?: "en"
}

private const val LANGUAGE_KEY = "language"

fun SettingsStore.languageChoice(): LanguageChoice = LanguageChoice.parse(getString(LANGUAGE_KEY))
fun SettingsStore.setLanguageChoice(choice: LanguageChoice) = putString(LANGUAGE_KEY, choice.saved)
