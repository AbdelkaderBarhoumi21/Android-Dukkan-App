package com.example.dukkanapp.features.auth.presentation.logic.forgotpassword

import com.example.dukkanapp.core.common.text.AppUiText

/**
 * Figma 02.4 has two moments: before sending (email + "Send reset link") and after
 * ([isLinkSent]: green "Check your inbox" card, "Open email app", resend countdown).
 */
data class ForgotPasswordUiState(
    val email: String = "",
    val emailError: AppUiText? = null,
    val isSending: Boolean = false,
    val isLinkSent: Boolean = false,
    val resendCooldownSeconds: Int = 0,
) {
    val canResend: Boolean get() = !isSending && resendCooldownSeconds == 0
}
