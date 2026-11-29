package com.example.dukkanapp.core.navigation

import kotlinx.serialization.Serializable

sealed interface AppRoute {
    @Serializable
    data object LanguageSelectionScreen : AppRoute

    @Serializable
    data object OnboardingScreen : AppRoute

    @Serializable
    data object AuthOptionsScreen : AppRoute

    @Serializable
    data object HomeScreen : AppRoute

    @Serializable
    data object LoginScreen : AppRoute

    @Serializable
    data object SignUpScreen : AppRoute

    /** [email] is shown on the "Sent to" card; [emailJustSent] = a brand-new account (starts the resend timer). */
    @Serializable
    data class EmailVerificationScreen(val email: String = "", val emailJustSent: Boolean = false) : AppRoute

    @Serializable
    data object ForgotPasswordScreen : AppRoute

    @Serializable
    data class AllSetScreen(val firstName: String) : AppRoute
}
