package com.example.dukkanapp.features.onboarding.presentation.logic

sealed interface OnboardingIntent {
    /** The user swiped to [page]. */
    data class PageChanged(val page: Int) : OnboardingIntent

    /** "Next" on slides 1–2, "Get started" on the last slide. */
    data object PrimaryActionClicked : OnboardingIntent
    data object SkipClicked : OnboardingIntent
    data object LoginClicked : OnboardingIntent
}
