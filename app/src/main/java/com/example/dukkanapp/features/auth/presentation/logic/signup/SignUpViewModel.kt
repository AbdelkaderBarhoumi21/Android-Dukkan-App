package com.example.dukkanapp.features.auth.presentation.logic.signup

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.core.utils.constants.AppLinks
import com.example.dukkanapp.features.auth.domain.validation.AuthFormValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SignUpViewModel @Inject constructor() : AppViewModel<SignUpUiState, SignUpIntent, SignUpEffect>(
    initialState = SignUpUiState(),
) {
    override fun onIntent(intent: SignUpIntent) {
        when (intent) {
            // Typing again clears that field's error.
            is SignUpIntent.FullNameChanged -> setState { copy(fullName = intent.fullName, fullNameError = null) }
            is SignUpIntent.EmailChanged -> setState { copy(email = intent.email, emailError = null) }
            is SignUpIntent.PasswordChanged -> setState { copy(password = intent.password, passwordError = null) }
            is SignUpIntent.AcceptTermsChanged -> setState { copy(acceptedTerms = intent.checked, termsError = null) }
            is SignUpIntent.MarketingOptInChanged -> setState { copy(marketingOptIn = intent.checked) }
            SignUpIntent.TermsClicked -> sendEffect(SignUpEffect.OpenUrl(AppLinks.TERMS))
            SignUpIntent.PrivacyClicked -> sendEffect(SignUpEffect.OpenUrl(AppLinks.PRIVACY))
            SignUpIntent.SignUpClicked -> onSignUpClicked()
            SignUpIntent.LoginClicked -> sendEffect(SignUpEffect.NavigateToLogin)
            SignUpIntent.BackClicked -> sendEffect(SignUpEffect.NavigateBack)
        }
    }

    private fun onSignUpClicked() {
        val current = currentState
        if (current.isLoading) return

        val fullName = current.fullName.trim()
        val email = current.email.trim()
        val fullNameError = AuthFormValidator.validateFullName(fullName)
        val emailError = AuthFormValidator.validateEmail(email)
        val passwordError = AuthFormValidator.validateNewPassword(current.password)
        val termsError = AuthFormValidator.validateTermsAccepted(current.acceptedTerms)

        if (listOf(fullNameError, emailError, passwordError, termsError).any { it != null }) {
            setState {
                copy(
                    fullNameError = fullNameError?.toUiText(),
                    emailError = emailError?.toUiText(),
                    passwordError = passwordError?.toUiText(),
                    termsError = termsError?.toUiText(),
                )
            }
            return
        }

        setState { copy(isLoading = true) }
        viewModelScope.launch {
            // TODO(firebase): signUpWithEmail(email, password, fullName, marketingOptIn, rememberMe = true)
            //   .onSuccess { sendEffect(SignUpEffect.NavigateToEmailVerification(email, emailJustSent = true)) }
            //   .onFailure { failure -> sendEffect(SignUpEffect.ShowToast(failure.toToastMessage())) }
            setState { copy(isLoading = false) }
            sendEffect(SignUpEffect.NavigateToEmailVerification(email = email, emailJustSent = true))
        }
    }
}
