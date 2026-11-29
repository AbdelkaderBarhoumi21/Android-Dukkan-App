package com.example.dukkanapp.features.language.presentation.logic

sealed interface LanguageSelectionIntent {
    /** A row or a hero chip was tapped. */
    data class LanguageSelected(val code: String) : LanguageSelectionIntent
    data object ContinueClicked : LanguageSelectionIntent
}
