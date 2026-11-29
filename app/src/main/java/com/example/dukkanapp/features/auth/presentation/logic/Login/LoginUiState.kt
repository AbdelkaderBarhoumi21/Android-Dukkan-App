package com.example.dukkanapp.features.auth.presentation.logic.login

import com.example.dukkanapp.core.common.text.AppUiText

/** Field errors live here (shown under the field). Errors from the server are toasts: see [LoginEffect.ShowToast]. */
data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val emailError: AppUiText? = null,
    val passwordError: AppUiText? = null,
    val rememberMe: Boolean = true,
    val isLoading: Boolean = false,
)
