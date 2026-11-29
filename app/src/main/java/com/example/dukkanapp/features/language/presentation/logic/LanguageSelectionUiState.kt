package com.example.dukkanapp.features.language.presentation.logic

import com.example.dukkanapp.features.language.presentation.model.LanguageUiModel

data class LanguageSelectionUiState(
    val languages: List<LanguageUiModel> = emptyList(),
    val selectedCode: String = "",
    val isSaving: Boolean = false,
)
