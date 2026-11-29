package com.example.dukkanapp.features.auth.presentation.logic.emailverification

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.feedback.AppToastMessage
import com.example.dukkanapp.core.common.components.feedback.AppToastType
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.navigation.AppRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EmailVerificationViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
) : AppViewModel<EmailVerificationUiState, EmailVerificationIntent, EmailVerificationEffect>(
    initialState = EmailVerificationUiState(
        // TODO(firebase): read it from GetCurrentUserUseCase()?.email instead of the route.
        email = savedStateHandle.toRoute<AppRoute.EmailVerificationScreen>().email,
    ),
) {
    /** True when sign-up has just sent the email, i.e. a brand-new account. */
    private val emailJustSent = savedStateHandle.toRoute<AppRoute.EmailVerificationScreen>().emailJustSent

    /** "Amira Ben Salah" → "Amira", for the All set greeting. TODO(firebase): currentUser.displayName. */
    private val firstName = ""

    private var checkJob: Job? = null
    private var cooldownJob: Job? = null

    init {
        // Sign-up has just sent the email: resending right away would hit Firebase's rate limit.
        if (emailJustSent) startResendCooldown()
    }

    override fun onIntent(intent: EmailVerificationIntent) {
        when (intent) {
            EmailVerificationIntent.ScreenResumed -> checkVerification(silent = true)
            EmailVerificationIntent.CheckClicked -> checkVerification(silent = false)
            EmailVerificationIntent.ResendClicked -> resend()
            EmailVerificationIntent.OpenEmailAppClicked -> sendEffect(EmailVerificationEffect.OpenEmailApp)
            EmailVerificationIntent.EmailAppUnavailable ->
                showToast(R.string.email_verification_no_email_app, AppToastType.Error)
            EmailVerificationIntent.NotVerifiedDismissed -> setState { copy(isNotVerified = false) }
            EmailVerificationIntent.ChangeEmailClicked -> signOutAndLeave(toSignUp = true)
            EmailVerificationIntent.BackClicked -> signOutAndLeave()
        }
    }

    /**
     * [silent] = automatic check on resume: only navigates, never shows 02.7.
     * One check at a time: a resume during a manual check doesn't start a second one.
     */
    private fun checkVerification(silent: Boolean) {
        if (checkJob?.isActive == true) return
        if (!silent) setState { copy(isChecking = true) }

        checkJob = viewModelScope.launch {
            // TODO(firebase): checkEmailVerification()
            //   .onSuccess { isVerified -> … same `when` as below … }
            //   .onFailure { failure -> handleFailure(failure, silent) }
            val isVerified = false
            when {
                isVerified -> sendEffect(
                    if (emailJustSent) EmailVerificationEffect.NavigateToAllSet(firstName)
                    else EmailVerificationEffect.NavigateToHome,
                )
                // Figma 02.7: the error toast replaces the steps card.
                !silent -> setState { copy(isNotVerified = true) }
            }
            setState { copy(isChecking = false) }
        }
    }

    private fun resend() {
        if (!currentState.canResend) return
        // A new link is on its way: back from 02.7 to 02.6.
        setState { copy(isResending = true, isNotVerified = false) }

        viewModelScope.launch {
            // TODO(firebase): sendEmailVerification().onFailure { failure -> … ShowToast(failure.toToastMessage()) }
            showToast(R.string.email_verification_resent_success, AppToastType.Success)
            startResendCooldown()
            setState { copy(isResending = false) }
        }
    }

    /** Back and "Change" leave this screen signed out, so the auth flow starts clean. */
    private fun signOutAndLeave(toSignUp: Boolean = false) {
        if (currentState.isSigningOut) return
        setState { copy(isSigningOut = true) }

        viewModelScope.launch {
            // TODO(firebase): signOut()
            sendEffect(
                if (toSignUp) EmailVerificationEffect.NavigateToSignUp
                else EmailVerificationEffect.NavigateToAuthOptions,
            )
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

    private fun showToast(@StringRes titleRes: Int, type: AppToastType) =
        sendEffect(EmailVerificationEffect.ShowToast(AppToastMessage(AppUiText.Res(titleRes), type)))

    private companion object {
        const val RESEND_COOLDOWN_SECONDS = 60
        const val ONE_SECOND_MS = 1_000L
    }
}
