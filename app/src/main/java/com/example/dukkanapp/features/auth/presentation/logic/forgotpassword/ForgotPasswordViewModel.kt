package com.example.dukkanapp.features.auth.presentation.logic.forgotpassword

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.feedback.AppToastMessage
import com.example.dukkanapp.core.common.components.feedback.AppToastType
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.features.auth.domain.validation.AuthFormValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ForgotPasswordViewModel @Inject constructor() :
    AppViewModel<ForgotPasswordUiState, ForgotPasswordIntent, ForgotPasswordEffect>(
        initialState = ForgotPasswordUiState(),
    ) {
    private var cooldownJob: Job? = null

    override fun onIntent(intent: ForgotPasswordIntent) {
        when (intent) {
            // Editing the email after sending starts over: the old link was for the old address.
            is ForgotPasswordIntent.EmailChanged ->
                setState { copy(email = intent.email, emailError = null, isLinkSent = false) }
            ForgotPasswordIntent.SendLinkClicked -> sendLink()
            ForgotPasswordIntent.ResendClicked -> if (currentState.canResend) sendLink()
            ForgotPasswordIntent.OpenEmailAppClicked -> sendEffect(ForgotPasswordEffect.OpenEmailApp)
            ForgotPasswordIntent.EmailAppUnavailable -> sendEffect(
                ForgotPasswordEffect.ShowToast(
                    AppToastMessage(AppUiText.Res(R.string.email_verification_no_email_app), AppToastType.Error),
                ),
            )
            ForgotPasswordIntent.BackClicked -> sendEffect(ForgotPasswordEffect.NavigateBack)
        }
    }

    private fun sendLink() {
        val current = currentState
        if (current.isSending) return

        val email = current.email.trim()
        val emailError = AuthFormValidator.validateEmail(email)
        if (emailError != null) {
            setState { copy(emailError = emailError.toUiText()) }
            return
        }

        setState { copy(isSending = true) }
        viewModelScope.launch {
            // TODO(firebase): sendPasswordResetEmail(email)
            //   .onFailure { failure -> sendEffect(ForgotPasswordEffect.ShowToast(failure.toToastMessage())); return }
            setState { copy(isSending = false, isLinkSent = true) }
            sendEffect(
                ForgotPasswordEffect.ShowToast(
                    AppToastMessage(
                        title = AppUiText.Res(R.string.forgot_toast_title),
                        subtitle = AppUiText.Res(R.string.forgot_sent_body, listOf(email)),
                        type = AppToastType.Success,
                    ),
                ),
            )
            startResendCooldown()
        }
    }

    private fun startResendCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (seconds in RESEND_COOLDOWN_SECONDS downTo 1) {
                setState { copy(resendCooldownSeconds = seconds) }
                delay(ONE_SECOND_MS)
            }
            setState { copy(resendCooldownSeconds = 0) }
        }
    }

    private companion object {
        const val RESEND_COOLDOWN_SECONDS = 60
        const val ONE_SECOND_MS = 1_000L
    }
}
