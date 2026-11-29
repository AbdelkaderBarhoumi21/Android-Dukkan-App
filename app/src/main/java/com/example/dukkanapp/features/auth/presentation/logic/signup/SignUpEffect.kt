package com.example.dukkanapp.features.auth.presentation.logic.signup

import com.example.dukkanapp.core.common.components.feedback.AppToastMessage

sealed interface SignUpEffect {
    data class NavigateToEmailVerification(val email: String, val emailJustSent: Boolean) : SignUpEffect
    data object NavigateToLogin : SignUpEffect
    data object NavigateBack : SignUpEffect
    data class OpenUrl(val url: String) : SignUpEffect

    /** A failure from the server ("Email already in use", "No internet"…). */
    data class ShowToast(val message: AppToastMessage) : SignUpEffect
}
