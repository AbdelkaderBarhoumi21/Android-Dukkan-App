package com.example.dukkanapp.features.auth.presentation.logic.login

import com.example.dukkanapp.core.common.components.feedback.AppToastMessage

sealed interface LoginEffect {
    data object NavigateToHome : LoginEffect
    data object NavigateToSignUp : LoginEffect
    data object NavigateToForgotPassword : LoginEffect
    data object NavigateBack : LoginEffect

    /** A failure from the server ("Wrong email or password", "No internet"…), Figma toast 4.4. */
    data class ShowToast(val message: AppToastMessage) : LoginEffect
}
