package com.example.dukkanapp.features.auth.presentation.logic.emailverification

/**
 * [isNotVerified] switches Figma 02.6 (three steps) to 02.7 (error toast in place + "Can't find it?").
 * Messages that come and go (resent, no mail app) are toasts: see [EmailVerificationEffect.ShowToast].
 */
data class EmailVerificationUiState(
    val email: String = "",
    val isChecking: Boolean = false,
    val isResending: Boolean = false,
    val isSigningOut: Boolean = false,
    val resendCooldownSeconds: Int = 0,
    val isNotVerified: Boolean = false,
) {
    val canResend: Boolean get() = !isResending && resendCooldownSeconds == 0
}
