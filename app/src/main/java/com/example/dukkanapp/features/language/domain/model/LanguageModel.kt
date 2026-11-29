package com.example.dukkanapp.features.language.domain.model

/**
 * Pure data, no Android types.
 * [code] is the BCP-47 tag ("ar" / "fr" / "en"), [displayName] the autonym ("Français"):
 * a language is always shown in its own name, never translated.
 * [isDeviceLanguage] marks the phone's language (Figma 01.2 shows "Phone language" under it).
 */
data class LanguageModel(
    val code: String,
    val displayName: String,
    val isDeviceLanguage: Boolean = false,
)
