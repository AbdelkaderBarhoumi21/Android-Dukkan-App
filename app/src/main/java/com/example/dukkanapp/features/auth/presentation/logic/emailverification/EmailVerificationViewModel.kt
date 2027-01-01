package com.example.dukkanapp.features.auth.presentation.logic.emailverification

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.feedback.AppToastMessage
import com.example.dukkanapp.core.common.components.feedback.AppToastType
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.fold
import com.example.dukkanapp.core.usecase.NoParams
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.usecases.CheckEmailVerificationUseCase
import com.example.dukkanapp.features.auth.domain.usecases.GetCurrentUserUseCase
import com.example.dukkanapp.features.auth.domain.usecases.SendEmailVerificationUseCase
import com.example.dukkanapp.features.auth.domain.usecases.SignOutUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EmailVerificationViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    getCurrentUser: GetCurrentUserUseCase,
    private val checkEmailVerification: CheckEmailVerificationUseCase,
    private val sendEmailVerification: SendEmailVerificationUseCase,
    private val signOut: SignOutUseCase,
) : AppViewModel<EmailVerificationUiState, EmailVerificationIntent, EmailVerificationEffect>(
    initialState = EmailVerificationUiState(
        // Firebase is the source of truth; the route value is only a fallback.
        email = getCurrentUser()?.email ?: savedStateHandle.get<String>(ARG_EMAIL).orEmpty(),
    ),
) {
    /** True when sign-up has just sent the email, i.e. a brand-new account (→ 02.5 All set). */
    private val emailJustSent = savedStateHandle.get<Boolean>(ARG_EMAIL_JUST_SENT) ?: false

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
     * [silent] = automatic check on resume: only navigates, never shows 02.7 or a toast.
     * One check at a time: a resume during a manual check doesn't start a second one.
     */
    private fun checkVerification(silent: Boolean) {
        if (checkJob?.isActive == true || currentState.isSigningOut) return
        if (!silent) setState { copy(isChecking = true) }

        checkJob = viewModelScope.launch {
            checkEmailVerification(NoParams).fold(
                onSuccess = { user -> onUserReloaded(user, silent) },
                onFailure = { failure -> onCheckFailed(failure, silent) },
            )
            setState { copy(isChecking = false) }
        }
    }

    private fun onUserReloaded(user: AuthUser, silent: Boolean) {
        when {
            user.isEmailVerified -> sendEffect(
                if (emailJustSent) EmailVerificationEffect.NavigateToAllSet(user.firstName)
                else EmailVerificationEffect.NavigateToHome,
            )
            // Figma 02.7: the error toast replaces the steps card.
            !silent -> setState { copy(isNotVerified = true) }
        }
    }

    private fun onCheckFailed(failure: AppFailure, silent: Boolean) {
        when {
            // Account deleted/disabled or signed out elsewhere: this screen can't recover.
            failure == AppFailure.Auth.SessionExpired || failure == AppFailure.Auth.UserDisabled -> {
                sendEffect(EmailVerificationEffect.ShowToast(failure.toToastMessage()))
                signOutAndLeave()
            }
            // On resume, a network blip is not worth a red toast: the user didn't ask.
            !silent -> sendEffect(EmailVerificationEffect.ShowToast(failure.toToastMessage()))
        }
    }

    private fun resend() {
        if (!currentState.canResend) return
        // A new link is on its way: back from 02.7 to 02.6.
        setState { copy(isResending = true, isNotVerified = false) }

        viewModelScope.launch {
            sendEmailVerification(NoParams).fold(
                onSuccess = {
                    showToast(R.string.email_verification_resent_success, AppToastType.Success)
                    startResendCooldown()
                },
                onFailure = { failure ->
                    sendEffect(EmailVerificationEffect.ShowToast(failure.toToastMessage()))
                    // Rate limited: still wait, otherwise the next tap fails the same way.
                    if (failure == AppFailure.Network.RateLimited) startResendCooldown()
                },
            )
            setState { copy(isResending = false) }
        }
    }

    /** Back and "Change" leave this screen signed out, so the auth flow starts clean. */
    private fun signOutAndLeave(toSignUp: Boolean = false) {
        if (currentState.isSigningOut) return
        setState { copy(isSigningOut = true) }
        checkJob?.cancel()

        viewModelScope.launch {
            signOut()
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
        sendEffect(
            EmailVerificationEffect.ShowToast(
                AppToastMessage(
                    AppUiText.Res(titleRes),
                    type
                )
            )
        )

    private companion object {
        /**
         * Property names of AppRoute.EmailVerificationScreen. Type-safe navigation stores each
         * argument under its property name: rename both together.
         */
        const val ARG_EMAIL = "email"
        const val ARG_EMAIL_JUST_SENT = "emailJustSent"

        const val RESEND_COOLDOWN_SECONDS = 60
        const val ONE_SECOND_MS = 1_000L
    }
}