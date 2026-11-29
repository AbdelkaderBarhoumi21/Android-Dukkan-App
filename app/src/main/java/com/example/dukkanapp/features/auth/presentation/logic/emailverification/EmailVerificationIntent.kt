package com.example.dukkanapp.features.auth.presentation.logic.emailverification

sealed interface EmailVerificationIntent {
    /** Sent on every ON_RESUME, e.g. when the user comes back from their mail app. */
    data object ScreenResumed : EmailVerificationIntent

    /** "I've verified". */
    data object CheckClicked : EmailVerificationIntent
    data object ResendClicked : EmailVerificationIntent
    data object OpenEmailAppClicked : EmailVerificationIntent

    /** The screen tried to open a mail app and the device has none. */
    data object EmailAppUnavailable : EmailVerificationIntent

    /** × on the 02.7 "isn't verified yet" toast: back to the steps of 02.6. */
    data object NotVerifiedDismissed : EmailVerificationIntent

    /** "Change" on the Sent-to card: the only way to fix a typo is to sign up again. */
    data object ChangeEmailClicked : EmailVerificationIntent
    data object BackClicked : EmailVerificationIntent
}
