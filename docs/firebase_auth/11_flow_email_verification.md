# 11: Flow, Email Verification (Figma 02.6 / 02.7 → 02.5 All set)

> **Coding?** Follow [doc 18](18_build_guide_tdd.md) Part F: same code, in order, with a unit test after each file. This doc explains the why. One difference: there, the ViewModel reads its route arguments with `savedStateHandle.get("email")` instead of `toRoute()`, so it can be unit-tested on the JVM.

**You change:** `presentation/logic/emailverification/EmailVerificationViewModel.kt`.
**Unchanged:** state, intents, effects, `EmailVerificationScreen` (it already sends `ScreenResumed` on every `ON_RESUME`), content, navigation.

---

## 1. How verification really works

```
Sign up (doc 10)                 Firebase sends: "Verify your Dukkan account" + link
   │
   ▼
02.6 Verify your email           user taps "Open email app" (Context → screen effect)
   │                                     │
   │                              Mail app: taps "Verify my email"
   │                                     │  browser opens Firebase's hosted page
   │                                     │  → the SERVER marks the account verified
   │                                     ▼
   │◄──── user switches back ──── ON_RESUME → ScreenResumed
   │
   │  reload()  ── asks the server for the user again
   │  isEmailVerified == true ?
   ├── yes, brand-new account ─► 02.5 "You're all set, Amira!"
   ├── yes, existing account  ─► Home        (came here from Log in or app start)
   └── no:  silent (resume)   ─► stay on 02.6, show nothing
            manual ("I've verified") ─► 02.7: red "Your email isn't verified yet"
```

**The key fact (doc 03):** `FirebaseUser.isEmailVerified` is **cached on the phone**. Clicking the link changes the server, not the phone. Only `reload()` (or a new sign-in) refreshes it. That's why we reload on every resume and on "I've verified", and why we never poll in a loop (battery, quota).

---

## 2. `EmailVerificationViewModel`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.emailverification

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.feedback.AppToastMessage
import com.example.dukkanapp.core.common.components.feedback.AppToastType
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.fold
import com.example.dukkanapp.core.navigation.AppRoute
import com.example.dukkanapp.core.usecase.NoParams
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.usecase.CheckEmailVerificationUseCase
import com.example.dukkanapp.features.auth.domain.usecase.GetCurrentUserUseCase
import com.example.dukkanapp.features.auth.domain.usecase.SendEmailVerificationUseCase
import com.example.dukkanapp.features.auth.domain.usecase.SignOutUseCase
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
        email = getCurrentUser()?.email
            ?: savedStateHandle.toRoute<AppRoute.EmailVerificationScreen>().email,
    ),
) {
    /** True when sign-up has just sent the email, i.e. a brand-new account (→ 02.5 All set). */
    private val emailJustSent =
        savedStateHandle.toRoute<AppRoute.EmailVerificationScreen>().emailJustSent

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
        sendEffect(EmailVerificationEffect.ShowToast(AppToastMessage(AppUiText.Res(titleRes), type)))

    private companion object {
        const val RESEND_COOLDOWN_SECONDS = 60
        const val ONE_SECOND_MS = 1_000L
    }
}
```

### What changed, line by line

| Code | Why |
|---|---|
| `getCurrentUser: GetCurrentUserUseCase` without `private val` | Used only in `initialState`. A plain constructor parameter isn't kept as a field (less state) |
| `getCurrentUser()?.email ?: route.email` | Firebase knows the real address. The route value covers the edge case of a missing email |
| `firstName` field removed | It now comes from the **reloaded** user: `user.firstName` ("Amira Ben Salah" → "Amira"), the name saved by `updateProfile` in doc 08 |
| `currentState.isSigningOut` check | When leaving (Back/Change), a late `ON_RESUME` must not start a reload on a signed-out user |
| `fold(onSuccess = …, onFailure = …)` then `setState { isChecking = false }` | The spinner stops in both cases. Navigation effects are already queued |
| `onCheckFailed`: `SessionExpired` / `UserDisabled` → sign out | `reload()` throws `ERROR_USER_NOT_FOUND`/`ERROR_USER_DISABLED` if an admin deleted or disabled the account. Staying on 02.6 would loop forever |
| `!silent ->` toast | Automatic checks fail quietly; the user didn't ask for them |
| Rate limited → cooldown anyway | `sendEmailVerification` called too often returns `TOO_MANY_REQUESTS`. The countdown tells the user to wait |
| `checkJob?.cancel()` in `signOutAndLeave` | A reload finishing *after* sign-out would try to navigate to Home |
| `signOut()` | `SignOutUseCase`: deletes the device doc, signs out of Firebase, clears Remember Me (doc 07 § 7.3.7) |

---

## 3. All set (02.5)

`AllSetScreen` already receives `firstName` from the route and has no ViewModel. Nothing to change: the name now comes from `user.firstName`.

**Later** (when `onUserCreated` runs on Blaze): the "3 free deliveries" card reads `users/{uid}.freeDeliveriesLeft` and `users/{uid}/coupons/WELCOME15`. That needs a ViewModel and a `UserRepository.observeProfile()`; it belongs to the profile feature, not to auth.

---

## 4. Failure table

| Situation | Silent (resume) | Manual ("I've verified") | Resend |
|---|---|---|---|
| Not clicked yet | stay on 02.6 | 02.7 red box | — |
| Offline | nothing | toast "No internet connection…" | toast "No internet connection…" |
| Account deleted/disabled in console | toast + sign out → 02.1 | same | toast |
| Too many resends | — | — | toast "Too many attempts…" + 60 s cooldown |
| Link expired (user clicks an old email) | Firebase's web page says the link is invalid. App: still unverified → Resend | | |

---

## 5. Manual test

| # | Do | Expect |
|---|---|---|
| 1 | Sign up, don't open the mail, tap "I've verified" | 02.7 red "Your email isn't verified yet" |
| 2 | Tap × on the red box | Back to the 3 steps (02.6) |
| 3 | Open the email on your computer, click the link, come back to the app (switch apps) | 02.5 "You're all set, Amira!" without tapping anything |
| 4 | Kill the app before verifying, reopen | Starts on 02.6 (doc 12), not Home |
| 5 | Tap Resend before 0:00 | Disabled. After 0:00: green toast, a new email, countdown restarts |
| 6 | Tap "Change" | Signed out, Sign up screen, no user in `currentUser` |
| 7 | Console → Authentication → disable the user, then tap "I've verified" | Toast "This account has been disabled…", back to Welcome |

---

## Check

- [ ] The ViewModel injects 4 use cases and no repository.
- [ ] The email comes from `getCurrentUser()` first.
- [ ] The All set name comes from the reloaded `user.firstName`.
- [ ] Resume checks never show 02.7 or a toast.
- [ ] Deleted/disabled accounts are signed out instead of looping.
- [ ] Tests 1–7 pass.
