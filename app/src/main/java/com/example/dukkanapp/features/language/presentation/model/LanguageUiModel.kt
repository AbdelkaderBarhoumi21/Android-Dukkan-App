package com.example.dukkanapp.features.language.presentation.model

import androidx.annotation.StringRes
import com.example.dukkanapp.R
import com.example.dukkanapp.features.language.domain.model.LanguageModel

/**
 * One language as Figma 01.2 draws it.
 * [title] is the autonym ("Français"), [badge] the short code in the circle ("FR", "ع"),
 * [chipLabel] the shorter name on the hero chips ("عربي"), [subtitleRes] the second line.
 */
data class LanguageUiModel(
    val code: String,
    val title: String,
    val badge: String,
    val chipLabel: String,
    @get:StringRes val subtitleRes: Int,
)

fun LanguageModel.toUiModel(): LanguageUiModel = LanguageUiModel(
    code = code,
    title = displayName,
    badge = when (code) {
        "ar" -> "ع"
        else -> code.uppercase()
    },
    chipLabel = when (code) {
        "ar" -> "عربي"
        else -> displayName
    },
    subtitleRes = when {
        isDeviceLanguage -> R.string.language_phone_language
        code == "ar" -> R.string.language_name_arabic
        code == "fr" -> R.string.language_name_french
        else -> R.string.language_name_english
    },
)
