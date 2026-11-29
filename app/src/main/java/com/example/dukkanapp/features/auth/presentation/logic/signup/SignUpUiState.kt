package com.example.dukkanapp.features.auth.presentation.logic.signup

import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.utils.extension.isValidEmail

/** Field errors live here. Errors from the server are toasts: see [SignUpEffect.ShowToast]. */
data class SignUpUiState(
    val fullName: String = "",
    val email: String = "",
    val password: String = "",
    val acceptedTerms: Boolean = false,
    val marketingOptIn: Boolean = false,
    val fullNameError: AppUiText? = null,
    val emailError: AppUiText? = null,
    val passwordError: AppUiText? = null,
    val termsError: AppUiText? = null,
    val isLoading: Boolean = false,
) {
    /** Green "Looks good" under the email (Figma 02.3): no error and a well-formed address. */
    val isValidEmail: Boolean get() = emailError == null && email.trim().isValidEmail()
}
