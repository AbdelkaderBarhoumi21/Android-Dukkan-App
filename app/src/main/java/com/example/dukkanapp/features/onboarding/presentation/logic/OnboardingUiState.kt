package com.example.dukkanapp.features.onboarding.presentation.logic

import com.example.dukkanapp.R
import com.example.dukkanapp.features.onboarding.presentation.model.OnboardingPageUiModel

data class OnboardingUiState(
    val pages: List<OnboardingPageUiModel> = emptyList(),
    val currentPage: Int = 0,
    val isFinishing: Boolean = false,
) {
    val isLastPage: Boolean get() = pages.isNotEmpty() && currentPage >= pages.lastIndex

    /** "Next" on slides 1–2, "Get started" on the last one (Figma 01.5). */
    val primaryActionRes: Int get() = if (isLastPage) R.string.action_get_started else R.string.action_next
}
