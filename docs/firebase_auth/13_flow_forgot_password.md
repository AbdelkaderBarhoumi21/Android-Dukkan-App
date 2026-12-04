# 13: Flow, Forgot Password (Figma 02.4)

> **Coding?** Follow [doc 18](18_build_guide_tdd.md) Part H: same code, in order, with a unit test after each file. This doc explains the why.

**You change:** `presentation/logic/forgotpassword/ForgotPasswordViewModel.kt`.
**Unchanged:** state, intents, effects, screen, content, navigation.

---

## 1. How a password reset works

```
02.4 "Send reset link"
   sendPasswordResetEmail(email) in the app language
   │      Firebase: "Reset your Dukkan password" + link (valid 1 hour by default)
   ▼
02.4 after sending: green "Check your inbox", "Open email app", "Resend in 0:42"
   │
   │  user opens the mail, taps the link
   ▼
Firebase's hosted page (browser)  ── user types a new password ── saved on the server
   │                                  all refresh tokens of this account are revoked:
   │                                  other phones get signed out on their next token refresh
   ▼
User comes back to the app → Back → 02.2 Log in with the new password
```

**Nothing happens inside the app after the link.** The new password is typed on Firebase's web page, so the app needs no "set new password" screen. That's why 02.4 has no next step.

### Email enumeration protection (decision D8)

With protection on (doc 02 § 7), `sendPasswordResetEmail` **succeeds even when no account uses that email**. So the screen always says "Check your inbox", and an attacker can't use it to test which emails belong to customers. The real email still arrives only when an account exists.

| Email typed | Account exists | Firebase result | User sees |
|---|---|---|---|
| `amira@gmail.com` | yes, password | success, email sent | green card + toast |
| `nobody@gmail.com` | no | **success**, no email | same green card + toast |
| `amira@gmail.com` | yes, **Google only** | success, email sent | the link **adds** a password to the account. After that, both Google and email/password work |
| `amira@gmail` | — | our validator stops it | field error "Enter a valid email" |

---

## 2. `ForgotPasswordViewModel`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.forgotpassword

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.feedback.AppToastMessage
import com.example.dukkanapp.core.common.components.feedback.AppToastType
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.fold
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.features.auth.domain.usecase.SendPasswordResetEmailUseCase
import com.example.dukkanapp.features.auth.domain.validation.AuthFormValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ForgotPasswordViewModel @Inject constructor(
    private val sendPasswordResetEmail: SendPasswordResetEmailUseCase,
) : AppViewModel<ForgotPasswordUiState, ForgotPasswordIntent, ForgotPasswordEffect>(
    initialState = ForgotPasswordUiState(),
) {
    private var cooldownJob: Job? = null

    override fun onIntent(intent: ForgotPasswordIntent) {
        when (intent) {
            // Editing the email after sending starts over: the old link was for the old address.
            is ForgotPasswordIntent.EmailChanged -> onEmailChanged(intent.email)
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

    private fun onEmailChanged(email: String) {
        // A new address deserves its own first send: drop the old countdown too.
        cooldownJob?.cancel()
        setState { copy(email = email, emailError = null, isLinkSent = false, resendCooldownSeconds = 0) }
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
            sendPasswordResetEmail(email).fold(
                onSuccess = {
                    setState { copy(isSending = false, isLinkSent = true) }
                    sendEffect(ForgotPasswordEffect.ShowToast(linkSentToast(email)))
                    startResendCooldown()
                },
                onFailure = { failure -> onSendFailed(failure) },
            )
        }
    }

    private fun onSendFailed(failure: AppFailure) {
        setState { copy(isSending = false) }
        when (failure) {
            // Show it under the field, where the user can fix it.
            AppFailure.Auth.InvalidEmail -> setState { copy(emailError = failure.toUiText()) }
            else -> sendEffect(ForgotPasswordEffect.ShowToast(failure.toToastMessage()))
        }
        // Rate limited: make the user wait before the next try.
        if (failure == AppFailure.Network.RateLimited) startResendCooldown()
    }

    private fun linkSentToast(email: String) = AppToastMessage(
        title = AppUiText.Res(R.string.forgot_toast_title),
        subtitle = AppUiText.Res(R.string.forgot_sent_body, listOf(email)),
        type = AppToastType.Success,
    )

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
```

### What changed, line by line

| Code | Why |
|---|---|
| `sendPasswordResetEmail(email)` | `UseCase<String, Unit>`: the parameter is the trimmed email. The use case adds the app language |
| `onEmailChanged` cancels the cooldown | Before, typing a new address kept the old countdown, so the first send to the new address was blocked for up to 60 s |
| `onSendFailed`: `InvalidEmail` → field error | Firebase's `ERROR_INVALID_EMAIL` / `ERROR_MISSING_EMAIL` are about the field, so they belong under it, like the validator's errors |
| `linkSentToast(email)` | Extracted so `sendLink` reads as steps. Same toast as before (Figma "Reset link sent") |

---

## 3. Failure table

| Situation | Result |
|---|---|
| Unknown email | success (enumeration protection), no email sent |
| Offline | toast "No internet connection…", button enabled again |
| Many sends in a short time | toast "Too many attempts…", 60 s countdown |
| Email/Password provider disabled | toast "Something went wrong…", reported |

---

## 4. Customize the email (console, doc 02 § 6)

- **Subject:** "Reset your Dukkan password".
- The link lifetime is Firebase's (1 hour by default). Figma says "It expires in 1 hour", so they match.
- The template language follows `auth.setLanguageCode(...)`, which `AuthRemoteDataSource` calls before sending.

---

## 5. Manual test

| # | Do | Expect |
|---|---|---|
| 1 | Your real email → Send | Green card, toast, email arrives in the app language, countdown starts |
| 2 | Click the link, set a new password, log in on 02.2 with it | Home |
| 3 | Old password after the reset | "Incorrect email or password" |
| 4 | An email with no account | Same green card, **no** email arrives |
| 5 | Change the email while the countdown runs | Card disappears, countdown resets, Send works at once |
| 6 | Airplane mode → Send | "No internet connection…" |

---

## Check

- [ ] The ViewModel injects only `SendPasswordResetEmailUseCase`.
- [ ] Editing the email cancels the countdown.
- [ ] Firebase's invalid-email error shows under the field.
- [ ] Tests 1–6 pass.
