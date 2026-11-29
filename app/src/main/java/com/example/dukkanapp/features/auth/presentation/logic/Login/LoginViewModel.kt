package com.example.dukkanapp.features.auth.presentation.logic.login

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.features.auth.domain.validation.AuthFormValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor() : AppViewModel<LoginUiState, LoginIntent, LoginEffect>(
    initialState = LoginUiState(),
) {
    override fun onIntent(intent: LoginIntent) {
        when (intent) {
            // Typing again clears that field's error.
            is LoginIntent.EmailChanged -> setState { copy(email = intent.email, emailError = null) }
            is LoginIntent.PasswordChanged -> setState { copy(password = intent.password, passwordError = null) }
            is LoginIntent.RememberMeChanged -> setState { copy(rememberMe = intent.checked) }
            LoginIntent.LoginClicked -> onLoginClicked()
            LoginIntent.GoogleClicked -> Unit // TODO(social-login): Google sign-in (auth guide §15)
            LoginIntent.FacebookClicked -> Unit // TODO(social-login): Facebook sign-in
            LoginIntent.SignUpClicked -> sendEffect(LoginEffect.NavigateToSignUp)
            LoginIntent.ForgotPasswordClicked -> sendEffect(LoginEffect.NavigateToForgotPassword)
            LoginIntent.BackClicked -> sendEffect(LoginEffect.NavigateBack)
        }
    }

    private fun onLoginClicked() {
        val current = currentState
        if (current.isLoading) return

        val emailError = AuthFormValidator.validateEmail(current.email.trim())
        val passwordError = AuthFormValidator.validateExistingPassword(current.password)
        if (emailError != null || passwordError != null) {
            setState { copy(emailError = emailError?.toUiText(), passwordError = passwordError?.toUiText()) }
            return
        }

        // Set synchronously, before launch, so a double tap can't start two logins.
        setState { copy(isLoading = true) }
        viewModelScope.launch {
            // TODO(firebase): signInWithEmail(email, password, rememberMe)
            //   .onSuccess { sendEffect(LoginEffect.NavigateToHome) }
            //   .onFailure { failure -> sendEffect(LoginEffect.ShowToast(failure.toToastMessage())) }
            setState { copy(isLoading = false) }
            sendEffect(LoginEffect.NavigateToHome)
        }
    }
}
