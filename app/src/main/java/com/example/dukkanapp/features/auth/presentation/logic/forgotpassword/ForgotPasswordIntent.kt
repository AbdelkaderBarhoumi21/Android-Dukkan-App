package com.example.dukkanapp.features.auth.presentation.logic.forgotpassword

sealed interface ForgotPasswordIntent {
    data class EmailChanged(val email: String) : ForgotPasswordIntent
    data object SendLinkClicked : ForgotPasswordIntent
    data object ResendClicked : ForgotPasswordIntent
    data object OpenEmailAppClicked : ForgotPasswordIntent

    /** The screen tried to open a mail app and the device has none. */
    data object EmailAppUnavailable : ForgotPasswordIntent
    data object BackClicked : ForgotPasswordIntent
}
