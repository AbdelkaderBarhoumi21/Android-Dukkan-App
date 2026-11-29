package com.example.dukkanapp.features.auth.presentation.logic.forgotpassword

import com.example.dukkanapp.core.common.components.feedback.AppToastMessage

sealed interface ForgotPasswordEffect {
    data object NavigateBack : ForgotPasswordEffect

    /** Needs a Context, so the screen does it, not the ViewModel. */
    data object OpenEmailApp : ForgotPasswordEffect
    data class ShowToast(val message: AppToastMessage) : ForgotPasswordEffect
}
