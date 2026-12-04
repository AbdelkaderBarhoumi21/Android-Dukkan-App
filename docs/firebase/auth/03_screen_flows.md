# 03: Screen Flows (Email, Google, Facebook)

Every auth screen connected to Firebase: what happens on each tap, the ViewModel code, every failure the user can hit, and a manual test. Email first, then Google, then Facebook.

| Part | Topic |
|---|---|
| [A](#part-a-flow-sign-up-figma-023--026) | Flow, Sign Up (Figma 02.3 → 02.6) |
| [B](#part-b-flow-email-verification-figma-026--027--025-all-set) | Flow, Email Verification (Figma 02.6 / 02.7 → 02.5 All set) |
| [C](#part-c-flow-log-in-remember-me-app-start-sign-out) | Flow, Log In, Remember Me, App Start, Sign Out |
| [D](#part-d-flow-forgot-password-figma-024) | Flow, Forgot Password (Figma 02.4) |
| [E](#part-e-google-sign-in-continue-with-google-021-and-022) | Google Sign-In ("Continue with Google", 02.1 and 02.2) |
| [F](#part-f-facebook-login-continue-with-facebook-021-and-022) | Facebook Login ("Continue with Facebook", 02.1 and 02.2) |

---

## In simple words: all the auth screens

**In one sentence:** this doc connects each auth screen to Firebase, one Part per flow, and shows what the user sees when something goes wrong.

**An everyday comparison:** think of the entrance of a shop.

- Welcome (02.1) is the front door. It has several ways in: new customer (sign up), member (log in), Google, Facebook.
- Firebase is the security office behind the door. It keeps the list of accounts and checks every pass.
- The app is the receptionist. It collects the information, asks the security office, then shows the customer where to go.

**The map of the screens:**

```text
                         02.1 Welcome (AuthOptions)
     ┌──────────────────┬─────────┴─────────┬─────────────────────┐
     ▼                  ▼                   ▼                     ▼
02.3 Sign up       02.2 Log in       Continue with Google   Continue with Facebook
 (Part A)           (Part C)          (Part E)               (Part F)
     │                  │                   │                     │
     ▼                  ├─ email not        └──────────┬──────────┘
02.6 Verify email       │  verified → 02.6             ▼
 (Part B)               │                    new user → 02.5 All set
     │                  ├─ "Forgot password?"  existing → Home
     ▼                  │   → 02.4 (Part D) → email → back to 02.2
02.5 All set → Home     ▼
                       Home

App start (Part C): saved session + Remember Me → Home, 02.6 or 02.1
```

**The same pattern in every Part:**

```text
Screen ──Intent──► ViewModel ──► Use case ──► Repository ──► Firebase
Screen ◄──Effect── ViewModel ◄── AppResult (Success or Failure) ◄──┘
```

**The steps, with Amira (`amira@example.com`):**

1. **Part A:** Amira signs up on 02.3. She lands on 02.6 "Verify your email".
2. **Part B:** she taps the link in her email and comes back to the app. She sees 02.5 "You're all set, Amira!".
3. **Part C:** later she logs in on 02.2. With "Keep me logged in" ticked, the next launch goes straight to Home. Unticked, the next fresh launch shows 02.1.
4. **Part D:** she forgets her password. 02.4 sends a reset link. She sets a new password on Firebase's web page, then logs in again.
5. **Part E:** another day she taps "Continue with Google". A new account goes to 02.5, an existing one to Home.
6. **Part F:** "Continue with Facebook" works the same way as Google.

**Key words:**

| Word | Simple meaning |
|---|---|
| Intent | A message from the screen to the ViewModel: "the user did this" (e.g. `SignUpClicked`) |
| Effect | A one-time order from the ViewModel to the screen: "go to 02.6" or "show this toast" |
| Use case | One action of the app in one class (e.g. `SignUpWithEmailUseCase`) |
| `AppResult` | The answer of a use case: `Success` or `Failure` (never an exception) |
| Toast | A short message that appears on the screen for a moment (Figma 4.4) |
| 02.1, 02.2… | Screen numbers in the Figma design |

**What to remember:**

- Each Part mostly changes the ViewModel. The screen and its MVI contract were already built for the Figma design.
- ViewModels talk only to use cases. They never call Firebase directly.
- Every Part ends with a failure table, a manual test and a Check list.
- To type the code in order, with a test after each file, follow [doc 04](04_build_guide_tdd.md). This doc explains the why.

---

## Part A: Flow, Sign Up (Figma 02.3 → 02.6)

> **Coding?** Follow [doc 04](04_build_guide_tdd.md) Part E: same code, in order, with a unit test after each file. This doc explains the why.

**You change:** `presentation/logic/signup/SignUpViewModel.kt`.
**Unchanged:** `SignUpUiState`, `SignUpIntent`, `SignUpEffect`, `SignUpScreen`, `SignUpScreenContent`, navigation. The MVI contract you built for the Figma screen already has everything Firebase needs. Only the ViewModel's `TODO(firebase)` is replaced.

---

### In simple words: sign up

**In one sentence:** this Part connects the "Create account" button (02.3) to Firebase, so a new customer gets a real account and a verification email.

**An everyday comparison:** think of joining a shop's loyalty club.

- You fill in a form at the counter. The clerk first checks that the form is complete (validation).
- The clerk sends the form to head office (Firebase). Head office gives you a member number (the `uid`).
- Head office posts a letter to your address, to prove the address is really yours (the verification email).
- Until you answer that letter, you are a member, but not a trusted one yet (you wait on 02.6).

**What happens when Amira taps "Create account":**

```text
SignUpScreen (02.3)
   │  Amira taps "Create account"
   ▼
SignUpIntent.SignUpClicked
   ▼
SignUpViewModel ── checks the form (AuthFormValidator)
   │                 bad? → red text under the field, stop
   │  isLoading = true (spinner on, a second tap does nothing)
   ▼
SignUpWithEmailUseCase
   ├── Firebase Auth: create the account      (Amira is now signed in)
   ├── Firebase Auth: save her name
   ├── Firebase Auth: send "Verify your Dukkan account"
   ├── Remember Me = true
   └── Firestore: users/{uid} profile         (best effort)
   ▼
Success → NavigateToEmailVerification → 02.6 Verify email
Failure → spinner off + toast ("This email is already registered"…)
```

**The steps, with Amira:**

1. Amira opens 02.3. She types "Amira Ben Salah", `amira@example.com` and a password, and ticks the terms box.
2. She taps **Create account**. `SignUpScreenContent` sends `SignUpIntent.SignUpClicked` to `SignUpViewModel`.
3. The ViewModel checks the form with `AuthFormValidator`. If she had typed "amira@", she would see an error under the email field, and nothing would be sent.
4. The form is fine, so the ViewModel sets `isLoading = true` at once. A fast second tap now does nothing.
5. The ViewModel calls `SignUpWithEmailUseCase`. The use case asks Firebase to create the account. From this moment, Amira is signed in.
6. The use case saves her name, sends the verification email in the app's language, sets Remember Me to true, and tries to write her profile in Firestore.
7. Success: the ViewModel sends `NavigateToEmailVerification`. Amira sees 02.6 with her email and "Resend in 0:60".
8. If the email was already registered, the spinner stops and she sees the toast "This email is already registered". The form keeps her values.

**Key words:**

| Word | Simple meaning |
|---|---|
| Validation | Checking the form on the phone before asking the server |
| `uid` | The unique id Firebase gives each account |
| `isLoading` | "Work in progress": shows the spinner and blocks a second tap |
| Best effort | "Try it, but don't fail the whole sign-up if this part fails" |
| Verification email | The email with a link that proves the address belongs to the user |

**What to remember:**

- Only `SignUpViewModel` changes. The screen, state, intents and effects stay the same.
- Amira is signed in right after the account is created, but she can't reach Home until she verifies (Part B).
- If the verification email or the Firestore profile fails, the sign-up still succeeds.
- `isLoading` is set before the work starts, so a double tap creates only one account.
- Server errors are toasts. Form errors are red text under the field.

---

### 1. What happens when the user taps "Create account"

```
SignUpScreenContent ── SignUpIntent.SignUpClicked ──► SignUpViewModel
  1. validate name / email / password / terms          (AuthFormValidator, already written)
     invalid → field errors in state, stop
  2. setState { isLoading = true }                     (sync, before launch: no double sign-up)
  3. signUpWithEmail(Params(fullName, email, password, marketingOptIn))
        SignUpWithEmailUseCase
          a. languageCode = "fr"                       (LanguageRepository)
          b. createUserWithEmailAndPassword            ── Firebase Auth ── account + session created
          c. updateProfile(displayName = "Amira Ben Salah")     best effort
          d. sendEmailVerification() in "fr"           ── Firebase sends the 02.6 email
          e. Remember Me = true
          f. users/{uid} + devices/{id}                ── Firestore, best effort, ≤ 5 s
  4a. Success(outcome) → NavigateToEmailVerification(email, emailJustSent = outcome.verificationEmailSent)
  4b. Failure(f)       → setState { isLoading = false } + ShowToast(f.toToastMessage())
```

The user is **signed in** right after step b. Until they click the link, `GetSessionStateUseCase` reports `EmailNotVerified`, so even after a restart they land on 02.6, never on Home (doc 03 Part C).

---

### 2. `SignUpViewModel`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.signup

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.error.fold
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.core.utils.constants.AppLinks
import com.example.dukkanapp.features.auth.domain.usecase.SignUpWithEmailUseCase
import com.example.dukkanapp.features.auth.domain.validation.AuthFormValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SignUpViewModel @Inject constructor(
    private val signUpWithEmail: SignUpWithEmailUseCase,
) : AppViewModel<SignUpUiState, SignUpIntent, SignUpEffect>(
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

        // Set synchronously, before launch, so a double tap can't create two accounts.
        setState { copy(isLoading = true) }
        viewModelScope.launch {
            val params = SignUpWithEmailUseCase.Params(
                fullName = fullName,
                email = email,
                password = current.password,
                marketingOptIn = current.marketingOptIn,
            )
            signUpWithEmail(params).fold(
                onSuccess = { outcome ->
                    // isLoading stays true: the screen is leaving, the button must not flash back.
                    sendEffect(
                        SignUpEffect.NavigateToEmailVerification(
                            email = outcome.user.email ?: email,
                            emailJustSent = outcome.verificationEmailSent,
                        ),
                    )
                },
                onFailure = { failure ->
                    setState { copy(isLoading = false) }
                    sendEffect(SignUpEffect.ShowToast(failure.toToastMessage()))
                },
            )
        }
    }
}
```

#### What changed, line by line

| Code | Why |
|---|---|
| `private val signUpWithEmail: SignUpWithEmailUseCase` | The ViewModel depends on **one action**, not on Firebase or a repository (DIP + ISP). Hilt builds the whole chain from doc 02 Part E § 9.7 |
| Named like a verb: `signUpWithEmail(params)` | The use case has `operator fun invoke`, so the call reads like a function |
| `current.password` (not trimmed) | Spaces are valid password characters. Only the email and name are trimmed |
| `.fold(onSuccess, onFailure)` | Forces you to handle both branches in one expression. `fold` is `inline`, so `sendEffect`/`setState` inside it are fine |
| `isLoading` stays `true` on success | Navigation replaces the screen. Turning it off would re-enable the button for a frame, and a fast tap could start a second sign-up |
| `outcome.user.email ?: email` | Firebase normalizes the address (e.g. lowercases the domain). Show what Firebase stored |
| `emailJustSent = outcome.verificationEmailSent` | `true` → 02.6 starts the 60 s resend cooldown. `false` (email failed) → **Resend** is enabled at once |
| `failure.toToastMessage()` | From `AppToastMessage.kt`: `AppFailure` → red toast with the mapped string (Figma 4.4 style) |

---

### 3. Every failure the user can hit here

| Situation | `AppFailure` | Toast (en) | Field error? |
|---|---|---|---|
| Name empty, bad email, password < 8, terms unticked | — (validator) | — | yes, under the field |
| Email already registered (any provider) | `Auth.EmailAlreadyInUse` | "This email is already registered" | no |
| Password rejected by Firebase (< 6) or by the console password policy | `Auth.WeakPassword` | "This password is too weak. Please choose a stronger one." | no |
| Email malformed in a way our regex missed | `Auth.InvalidEmail` | "Enter a valid email" | no |
| Airplane mode | `Network.NoConnection` | "No internet connection…" | no |
| Too many sign-ups from this phone/IP | `Network.RateLimited` | "Too many attempts…" | no |
| Email/Password provider disabled in console | `Unknown` (reported) | "Something went wrong…" | no |
| Verification email failed | none: sign-up succeeds, `emailJustSent = false` | — | — |
| Firestore profile failed | none: best effort (D2), retried at next sign-in | — | — |

> **Should "already registered" be a field error instead of a toast?** The Figma shows server errors as toasts (02.2, 4.4). Keep it a toast. If the designer later wants it under the email field, add `AppFailure.Auth.EmailAlreadyInUse -> setState { copy(emailError = failure.toUiText()) }` in `onFailure`. One branch, no other change.

---

### 4. What you can see in the console afterwards

| Console page | What appears |
|---|---|
| Authentication → Users | A row: the email, provider icon ✉, "Created" today, "Signed in" today, User UID |
| Firestore → Data → `users` → `{uid}` | `email`, `displayName`, `firstName: "Amira"`, `lastName: "Ben Salah"`, `authProviders: ["password"]`, `languageCode`, `marketingNotificationsEnabled`, three timestamps |
| `users/{uid}/devices/{installationId}` | Your phone's model, Android version, app version, time zone |
| Your inbox | "Verify your Dukkan account" (the template from doc 01 Part A § 6), in the app's language |

---

### 5. Manual test

| # | Do | Expect |
|---|---|---|
| 1 | Fill the form, tap Create account | Spinner, then 02.6 with your email and "Resend in 0:60" |
| 2 | Same email again (after reinstalling or signing out) | Toast "This email is already registered", spinner stops, form keeps its values |
| 3 | Airplane mode, tap Create account | Toast "No internet connection…" |
| 4 | Double-tap Create account fast | Only **one** user in the console |
| 5 | Name of 80 characters | Account created. `firstName` in Firestore is cut to 50 characters (rule limit) |

---

### Check

- [ ] `SignUpViewModel` injects only `SignUpWithEmailUseCase`.
- [ ] No `TODO(firebase)` left in the file.
- [ ] `isLoading` is set before `launch` and reset only on failure.
- [ ] The email you navigate with comes from the created user.
- [ ] Tests 1–4 pass on a real device.


---

## Part B: Flow, Email Verification (Figma 02.6 / 02.7 → 02.5 All set)

> **Coding?** Follow [doc 04](04_build_guide_tdd.md) Part F: same code, in order, with a unit test after each file. This doc explains the why. One difference: there, the ViewModel reads its route arguments with `savedStateHandle.get("email")` instead of `toRoute()`, so it can be unit-tested on the JVM.

**You change:** `presentation/logic/emailverification/EmailVerificationViewModel.kt`.
**Unchanged:** state, intents, effects, `EmailVerificationScreen` (it already sends `ScreenResumed` on every `ON_RESUME`), content, navigation.

---

### In simple words: email verification

**In one sentence:** this Part makes 02.6 notice that Amira has clicked the link in her email, and then takes her to 02.5 "You're all set".

**An everyday comparison:** think of a paper copy of your membership card.

- Head office stamps "verified" on its own record when you answer its letter.
- The paper copy in your wallet doesn't change by itself.
- To see the stamp, you must ask head office for a fresh copy. In the app, that is `reload()`.

**What happens when Amira comes back from her mail app:**

```text
02.6 Verify your email   (EmailVerificationScreen)
   │  Amira taps "Open email app", then "Verify my email" in the mail
   │  A Firebase web page marks the account verified ON THE SERVER
   │  (the phone doesn't know yet)
   ▼
Amira switches back to Dukkan → ON_RESUME → ScreenResumed
   ▼
EmailVerificationViewModel → CheckEmailVerificationUseCase → reload()
   ├── verified, came from sign up          → 02.5 "You're all set, Amira!"
   ├── verified, came from Log in/app start → Home
   ├── not verified, automatic check        → stay on 02.6, show nothing
   └── not verified, "I've verified" tapped → 02.7 red "Your email isn't verified yet"
```

**The steps, with Amira:**

1. After sign-up, Amira is on 02.6. Firebase has sent "Verify your Dukkan account" to `amira@example.com`.
2. She taps **I've verified** too early. The ViewModel calls `CheckEmailVerificationUseCase`. The answer is "not verified", so she sees the 02.7 red box.
3. She taps × and is back on 02.6. She opens her mail app and taps the link. A Firebase web page marks her account as verified on the server.
4. She switches back to Dukkan. The screen sends `ScreenResumed`, as on every `ON_RESUME`. The ViewModel checks again, silently.
5. `reload()` brings the fresh copy: `isEmailVerified` is now true. She came from sign-up, so she goes to 02.5 "You're all set, Amira!".
6. If no email had arrived, she could tap **Resend** after the 60-second countdown (`SendEmailVerificationUseCase`).
7. If she taps Back or "Change", the ViewModel calls `SignOutUseCase` first, then leaves 02.6.

**Key words:**

| Word | Simple meaning |
|---|---|
| `isEmailVerified` | "Has this person proven the email?" The phone keeps a saved copy of it |
| `reload()` | Ask the server for a fresh copy of the user |
| `ON_RESUME` / `ScreenResumed` | The screen is visible again: the user came back to the app |
| Silent check | An automatic check. If it fails, the user sees nothing |
| Cooldown | The 60-second wait before Resend works again |

**What to remember:**

- Clicking the link changes the server, not the phone. Only `reload()` brings the news to the phone.
- The app checks on every resume and on "I've verified". It never checks in a loop (battery, quota).
- Automatic checks never show 02.7 or a toast. Only the button does.
- If an admin deleted or disabled the account, the app signs out instead of looping on 02.6.
- Leaving 02.6 (Back or Change) always signs out.

---

### 1. How verification really works

```
Sign up (doc 03 Part A)                 Firebase sends: "Verify your Dukkan account" + link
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

**The key fact (services doc 02):** `FirebaseUser.isEmailVerified` is **cached on the phone**. Clicking the link changes the server, not the phone. Only `reload()` (or a new sign-in) refreshes it. That's why we reload on every resume and on "I've verified", and why we never poll in a loop (battery, quota).

---

### 2. `EmailVerificationViewModel`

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

#### What changed, line by line

| Code | Why |
|---|---|
| `getCurrentUser: GetCurrentUserUseCase` without `private val` | Used only in `initialState`. A plain constructor parameter isn't kept as a field (less state) |
| `getCurrentUser()?.email ?: route.email` | Firebase knows the real address. The route value covers the edge case of a missing email |
| `firstName` field removed | It now comes from the **reloaded** user: `user.firstName` ("Amira Ben Salah" → "Amira"), the name saved by `updateProfile` in doc 02 Part D |
| `currentState.isSigningOut` check | When leaving (Back/Change), a late `ON_RESUME` must not start a reload on a signed-out user |
| `fold(onSuccess = …, onFailure = …)` then `setState { isChecking = false }` | The spinner stops in both cases. Navigation effects are already queued |
| `onCheckFailed`: `SessionExpired` / `UserDisabled` → sign out | `reload()` throws `ERROR_USER_NOT_FOUND`/`ERROR_USER_DISABLED` if an admin deleted or disabled the account. Staying on 02.6 would loop forever |
| `!silent ->` toast | Automatic checks fail quietly; the user didn't ask for them |
| Rate limited → cooldown anyway | `sendEmailVerification` called too often returns `TOO_MANY_REQUESTS`. The countdown tells the user to wait |
| `checkJob?.cancel()` in `signOutAndLeave` | A reload finishing *after* sign-out would try to navigate to Home |
| `signOut()` | `SignOutUseCase`: deletes the device doc, signs out of Firebase, clears Remember Me (doc 02 Part C § 7.3.7) |

---

### 3. All set (02.5)

`AllSetScreen` already receives `firstName` from the route and has no ViewModel. Nothing to change: the name now comes from `user.firstName`.

**Later** (when `onUserCreated` runs on Blaze): the "3 free deliveries" card reads `users/{uid}.freeDeliveriesLeft` and `users/{uid}/coupons/WELCOME15`. That needs a ViewModel and a `UserRepository.observeProfile()`; it belongs to the profile feature, not to auth.

---

### 4. Failure table

| Situation | Silent (resume) | Manual ("I've verified") | Resend |
|---|---|---|---|
| Not clicked yet | stay on 02.6 | 02.7 red box | — |
| Offline | nothing | toast "No internet connection…" | toast "No internet connection…" |
| Account deleted/disabled in console | toast + sign out → 02.1 | same | toast |
| Too many resends | — | — | toast "Too many attempts…" + 60 s cooldown |
| Link expired (user clicks an old email) | Firebase's web page says the link is invalid. App: still unverified → Resend | | |

---

### 5. Manual test

| # | Do | Expect |
|---|---|---|
| 1 | Sign up, don't open the mail, tap "I've verified" | 02.7 red "Your email isn't verified yet" |
| 2 | Tap × on the red box | Back to the 3 steps (02.6) |
| 3 | Open the email on your computer, click the link, come back to the app (switch apps) | 02.5 "You're all set, Amira!" without tapping anything |
| 4 | Kill the app before verifying, reopen | Starts on 02.6 (doc 03 Part C), not Home |
| 5 | Tap Resend before 0:00 | Disabled. After 0:00: green toast, a new email, countdown restarts |
| 6 | Tap "Change" | Signed out, Sign up screen, no user in `currentUser` |
| 7 | Console → Authentication → disable the user, then tap "I've verified" | Toast "This account has been disabled…", back to Welcome |

---

### Check

- [ ] The ViewModel injects 4 use cases and no repository.
- [ ] The email comes from `getCurrentUser()` first.
- [ ] The All set name comes from the reloaded `user.firstName`.
- [ ] Resume checks never show 02.7 or a toast.
- [ ] Deleted/disabled accounts are signed out instead of looping.
- [ ] Tests 1–7 pass.


---

## Part C: Flow, Log In, Remember Me, App Start, Sign Out

> **Coding?** Follow [doc 04](04_build_guide_tdd.md) Part G: same code, in order, with a unit test after each file. This doc explains the why.

**You change:** `LoginEffect.kt`, `LoginViewModel.kt`, `LoginScreen.kt`, `AppNavHost.kt` (Login entry), `ResolveStartDestinationUseCase.kt`, `AppStartViewModel.kt`.
**Social buttons on this screen:** Parts E and F add Google and Facebook to the same ViewModel. Here: email + password only.

---

### In simple words: log in, Remember Me, app start, sign out

**In one sentence:** this Part makes 02.2 Log in work with email and password, and decides at every app start where the user lands, using "Keep me logged in" (Remember Me).

**An everyday comparison:** think of a hotel.

- At reception you show your ID and get a key card (log in).
- "Keep me logged in" ticked: you keep the card. Next visit, you walk straight to your room (Home).
- Unticked: on your next new visit (a fresh launch), reception takes the card back and you check in again (02.1).
- Stepping out to your car for a minute is not a new visit (Android restores the app). You keep your card.
- Sign out: you give the card back at the desk.

**What happens when Amira logs in, and at every app start:**

```text
LOG IN (02.2)
LoginScreen → LoginIntent.LoginClicked → LoginViewModel
   check the form → isLoading = true
   SignInWithEmailUseCase(email, password, rememberMe = the checkbox)
     Firebase Auth checks the password
     Remember Me ← checkbox value
     Firestore users/{uid} (best effort)
   ├── email not verified yet → 02.6
   ├── OK                     → Home
   └── failure                → toast ("Incorrect email or password"…)

APP START (every launch)
AppStartViewModel → ResolveStartDestinationUseCase(isFreshLaunch)
   ├── nobody signed in                         → 02.1 Welcome (AuthOptions)
   ├── signed in, email not verified            → 02.6
   ├── signed in, Remember Me = true            → Home
   ├── Remember Me = false, fresh launch        → sign out → 02.1
   └── Remember Me = false, restored by Android → keep the session
```

**The steps, with Amira:**

1. Amira (already verified) opens 02.2. She types `amira@example.com` and her password, ticks "Keep me logged in" and taps **Log in**.
2. `LoginViewModel` checks the form, turns the spinner on and calls `SignInWithEmailUseCase`.
3. Firebase checks the password. The use case saves Remember Me = true and refreshes her `users/{uid}` profile.
4. Her email is verified, so the effect is `NavigateToHome`. If it weren't, she would go to 02.6 instead.
5. She swipes the app away and opens it again. `AppStartViewModel` sees a fresh launch. `ResolveStartDestinationUseCase` reads the saved session (no network): signed in and Remember Me = true, so Home.
6. Another day she logs in with the box **unticked**, swipes the app away and reopens it. Fresh launch and Remember Me = false: the app signs her out and shows 02.1.
7. But if Android kills the app while she is in her mail app, and she comes back from Recents, that is a restore, not a fresh launch. She stays signed in.
8. With a wrong password she sees "Incorrect email or password". An unknown email shows the same message, on purpose.

**Key words:**

| Word | Simple meaning |
|---|---|
| Remember Me | The "Keep me logged in" box. Its value is saved on the phone |
| Session | Firebase's saved signed-in user on the phone |
| Fresh launch | The app starts from zero, for example after a swipe-away from Recents |
| Restore | Android brings back an app it killed in the background, with its saved state |
| `SavedStateHandle` | Saved state that tells the two apart: empty on a fresh launch, filled after a restore |
| `SignOutUseCase` | Deletes the device doc, signs out of Firebase and clears Remember Me |

**What to remember:**

- An unverified email/password account always goes to 02.6, from log in and from app start.
- Remember Me is checked only on a fresh launch, never on a restore.
- App start reads only the saved session. It works offline and never waits for Firebase.
- Wrong password and unknown email show the same message, so nobody can test which emails have accounts.
- There is no Log out button yet. It comes with the Account screen (11.1).

---

### 1. Log in with email (02.2)

#### 1.1 The flow

```
LoginClicked
  validate (email format, password not empty)          → field errors, stop
  isLoading = true
  SignInWithEmailUseCase(email, password, rememberMe)
     signInWithEmailAndPassword ─ Firebase Auth
     Remember Me ← checkbox value
     sync users/{uid} + devices/{id} (best effort)
  ├─ Success(user), user.needsEmailVerification ─► 02.6 (emailJustSent = false)
  ├─ Success(user)                              ─► Home
  └─ Failure(f)  ─► isLoading = false + toast
```

**Why can a login land on 02.6?** Someone signs up, closes the app without verifying, then later logs in on another phone. The account exists, the password is right, but the address is unproven. Decision D1 says: no Home until verified.

#### 1.2 `LoginEffect`: one new effect

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.login

import com.example.dukkanapp.core.common.components.feedback.AppToastMessage

sealed interface LoginEffect {
    data object NavigateToHome : LoginEffect
    data object NavigateToSignUp : LoginEffect
    data object NavigateToForgotPassword : LoginEffect
    data object NavigateBack : LoginEffect

    /** Email/password account whose address isn't verified yet (decision D1). */
    data class NavigateToEmailVerification(val email: String) : LoginEffect

    /** A failure from the server ("Wrong email or password", "No internet"…), Figma toast 4.4. */
    data class ShowToast(val message: AppToastMessage) : LoginEffect
}
```

#### 1.3 `LoginViewModel` (email part)

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.login

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.error.fold
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.usecase.SignInWithEmailUseCase
import com.example.dukkanapp.features.auth.domain.validation.AuthFormValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val signInWithEmail: SignInWithEmailUseCase,
) : AppViewModel<LoginUiState, LoginIntent, LoginEffect>(
    initialState = LoginUiState(),
) {
    override fun onIntent(intent: LoginIntent) {
        when (intent) {
            // Typing again clears that field's error.
            is LoginIntent.EmailChanged -> setState { copy(email = intent.email, emailError = null) }
            is LoginIntent.PasswordChanged -> setState { copy(password = intent.password, passwordError = null) }
            is LoginIntent.RememberMeChanged -> setState { copy(rememberMe = intent.checked) }
            LoginIntent.LoginClicked -> onLoginClicked()
            LoginIntent.GoogleClicked -> Unit   // doc 03 Part E
            LoginIntent.FacebookClicked -> Unit // doc 03 Part F
            LoginIntent.SignUpClicked -> sendEffect(LoginEffect.NavigateToSignUp)
            LoginIntent.ForgotPasswordClicked -> sendEffect(LoginEffect.NavigateToForgotPassword)
            LoginIntent.BackClicked -> sendEffect(LoginEffect.NavigateBack)
        }
    }

    private fun onLoginClicked() {
        val current = currentState
        if (current.isLoading) return

        val email = current.email.trim()
        val emailError = AuthFormValidator.validateEmail(email)
        val passwordError = AuthFormValidator.validateExistingPassword(current.password)
        if (emailError != null || passwordError != null) {
            setState { copy(emailError = emailError?.toUiText(), passwordError = passwordError?.toUiText()) }
            return
        }

        // Set synchronously, before launch, so a double tap can't start two logins.
        setState { copy(isLoading = true) }
        viewModelScope.launch {
            val params = SignInWithEmailUseCase.Params(
                email = email,
                password = current.password,
                rememberMe = current.rememberMe,
            )
            signInWithEmail(params).fold(
                onSuccess = { user -> sendEffect(destinationFor(user)) },
                onFailure = { failure ->
                    setState { copy(isLoading = false) }
                    sendEffect(LoginEffect.ShowToast(failure.toToastMessage()))
                },
            )
        }
    }

    private fun destinationFor(user: AuthUser): LoginEffect =
        if (user.needsEmailVerification) {
            LoginEffect.NavigateToEmailVerification(user.email.orEmpty())
        } else {
            LoginEffect.NavigateToHome
        }
}
```

| Code | Why |
|---|---|
| `validateExistingPassword` (only "not empty") | Login must accept old passwords that predate the 8-char rule. The server decides |
| `current.rememberMe` → use case | The use case saves it **only on success** (doc 02 Part C § 7.3.3) |
| `destinationFor(user)` | One small pure function = easy to unit-test the routing rule |
| `user.email.orEmpty()` | Email/password users always have an email. `orEmpty()` instead of `!!` keeps the "no crash" rule |

#### 1.4 `LoginScreen`: handle the new effect

Add a parameter and a branch:

```kotlin
@Composable
fun LoginScreen(
    onNavigateToHome: () -> Unit,
    onNavigateToEmailVerification: (email: String) -> Unit,
    onNavigateToForgotPassword: () -> Unit,
    onNavigateToSignUp: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    // … unchanged …
    AppCollectEffect(viewModel.effect) { effect ->
        when (effect) {
            LoginEffect.NavigateToHome -> onNavigateToHome()
            is LoginEffect.NavigateToEmailVerification -> onNavigateToEmailVerification(effect.email)
            LoginEffect.NavigateToForgotPassword -> onNavigateToForgotPassword()
            LoginEffect.NavigateToSignUp -> onNavigateToSignUp()
            LoginEffect.NavigateBack -> onNavigateBack()
            is LoginEffect.ShowToast -> toastState.show(effect.message, context)
        }
    }
    // … unchanged …
}
```

#### 1.5 `AppNavHost`: wire it

In `composable<AppRoute.LoginScreen>`:

```kotlin
                onNavigateToEmailVerification = { email ->
                    navController.navigateAsRoot(AppRoute.EmailVerificationScreen(email, emailJustSent = false))
                },
```

**Why `navigateAsRoot`:** from 02.6, Back means "sign out" (doc 03 Part B). It must not reveal the login form behind it.

#### 1.6 Failures on this screen

| Situation | `AppFailure` | Toast |
|---|---|---|
| Wrong password **or** no account with this email | `Auth.InvalidCredentials` | "Incorrect email or password" |
| Account disabled in console | `Auth.UserDisabled` | "This account has been disabled. Please contact support." |
| Account was created with Google/Facebook only | `Auth.InvalidCredentials` | same. Enumeration protection doesn't say "use Google". The Welcome screen's buttons are right there |
| Many wrong attempts | `Network.RateLimited` | "Too many attempts…" (Firebase temporarily blocks this device) |
| Offline | `Network.NoConnection` | "No internet connection…" |

---

### 2. Remember Me and app start

#### 2.1 The rule (decision D7)

| Situation | Firebase session | Remember Me | Start on |
|---|---|---|---|
| Never signed in | none | — | AuthOptions (02.1) |
| Signed in, email account not verified | yes | any | **02.6** |
| Signed in, "Keep me logged in" ✓ | yes | true | Home |
| Signed in, box unticked, **fresh** launch | yes | false | sign out → AuthOptions |
| Signed in, box unticked, **restored** after process death | yes | false | keep session, Android restores the screen |

**Fresh launch vs restore:** Android kills background apps, e.g. while the user is in the mail app clicking the verification link. When they come back, Android restores the app with its saved state. That isn't a "new session", and signing out there would break verification. `SavedStateHandle` tells the two apart: it's empty on a fresh launch and filled after a restore.

#### 2.2 `ResolveStartDestinationUseCase`

`core/navigation/startup/ResolveStartDestinationUseCase.kt`:

```kotlin
package com.example.dukkanapp.core.navigation.startup

import com.example.dukkanapp.core.navigation.AppRoute
import com.example.dukkanapp.features.auth.domain.model.SessionState
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import com.example.dukkanapp.features.auth.domain.usecase.GetCurrentUserUseCase
import com.example.dukkanapp.features.auth.domain.usecase.GetSessionStateUseCase
import com.example.dukkanapp.features.auth.domain.usecase.SignOutUseCase
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import com.example.dukkanapp.features.onboarding.domain.repository.OnboardingRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

class ResolveStartDestinationUseCase @Inject constructor(
    private val languageRepository: LanguageRepository,
    private val onboardingRepository: OnboardingRepository,
    private val sessionRepository: SessionRepository,
    private val getSessionState: GetSessionStateUseCase,
    private val getCurrentUser: GetCurrentUserUseCase,
    private val signOut: SignOutUseCase,
) {
    /** [isFreshLaunch] = false when Android restores the app after killing it in the background. */
    suspend operator fun invoke(isFreshLaunch: Boolean): AppRoute = coroutineScope {
        // Independent disk reads: run them concurrently during the splash.
        val hasLanguage = async { languageRepository.hasSelectedLanguage() }
        val hasOnboarding = async { onboardingRepository.hasSeenOnboarding() }
        val rememberMe = async { sessionRepository.isRememberMeEnabled() }

        when {
            !hasLanguage.await() -> AppRoute.LanguageSelectionScreen
            !hasOnboarding.await() -> AppRoute.OnboardingScreen
            else -> authDestination(isFreshLaunch, rememberMe.await())
        }
    }

    private suspend fun authDestination(isFreshLaunch: Boolean, rememberMe: Boolean): AppRoute =
        when (getSessionState()) {
            SessionState.SignedOut -> AppRoute.AuthOptionsScreen
            // Unverified accounts always resume verification, whatever Remember Me says.
            SessionState.EmailNotVerified -> AppRoute.EmailVerificationScreen(
                email = getCurrentUser()?.email.orEmpty(),
                emailJustSent = false,
            )
            SessionState.SignedIn ->
                if (isFreshLaunch && !rememberMe) {
                    signOut()
                    AppRoute.AuthOptionsScreen
                } else {
                    AppRoute.HomeScreen
                }
        }
}
```

| Code | Why |
|---|---|
| Depends on `GetSessionStateUseCase`, not `AuthRepository` | The rule "unverified email = not signed in yet" lives in one place (ISP) |
| `async` × 3 | Three DataStore reads in parallel: the splash stays as short as possible |
| `EmailNotVerified` ignores Remember Me | A fresh sign-up sets Remember Me = true anyway. If it were false, signing out would lose the half-finished account flow |
| `signOut()` (the use case) | Also deletes this phone's device doc, so a "not remembered" phone stops getting pushes |
| `getSessionState()` reads the **cache** | No network at start-up: works offline, the splash never waits on Firebase |

#### 2.3 `AppStartViewModel`: detect fresh launch

```kotlin
@HiltViewModel
class AppStartViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val resolveStartDestinationUseCase: ResolveStartDestinationUseCase,
    private val observeThemeModeUseCase: ObserveThemeModeUseCase,
) : ViewModel() {
    private val _startDestination = MutableStateFlow<AppRoute?>(null)
    val startDestination: StateFlow<AppRoute?> = _startDestination.asStateFlow()

    val themeMode: StateFlow<ThemeMode?> =
        observeThemeModeUseCase(NoParams).map { result -> result.getOrNull() ?: ThemeMode.SYSTEM }
            .stateIn(viewModelScope, SharingStarted.Eagerly, initialValue = null)

    init {
        // Empty on a fresh launch; restored by Android after process death.
        val isFreshLaunch = savedStateHandle.get<Boolean>(KEY_STARTED) == null
        savedStateHandle[KEY_STARTED] = true

        viewModelScope.launch {
            _startDestination.value = resolveStartDestinationUseCase(isFreshLaunch)
        }
    }

    private companion object {
        const val KEY_STARTED = "app_started"
    }
}
```

(add `import androidx.lifecycle.SavedStateHandle`)

| Code | Why |
|---|---|
| `SavedStateHandle` in an activity-scoped ViewModel | Hilt fills it from the Activity's saved instance state. It survives process death, not a swipe-away from Recents |
| Read **then** write `KEY_STARTED` | First run: `null` → fresh. After a restore, Android gives the old `true` back → not fresh |
| Rotation / language change | The ViewModel survives, `init` doesn't run again, nothing is re-decided |

**How to test a restore:** Developer options → "Don't keep activities" ON, or `adb shell am kill com.example.dukkanapp` while the app is in the background, then reopen it from Recents.

#### 2.4 Optional: refresh the profile on cold start

A profile write that failed at sign-in (offline) is retried at the **next sign-in**. With Remember Me, that may be weeks away. To heal sooner, run the sync once per fresh launch when signed in:

```kotlin
// ResolveStartDestinationUseCase, in the SignedIn branch, after deciding HomeScreen:
// launch it in an application-scoped coroutine, never block the splash on it.
```

Only add it if you see missing `users/{uid}` documents in practice. It costs one read + one write per app start.

---

### 3. Sign out

There's no Log out button on the auth screens. It arrives with Account (Figma 11.1). Two auth screens already use `SignOutUseCase` (02.6 Back and Change, doc 03 Part B), and app start uses it for Remember Me. When you build Account:

```kotlin
// AccountViewModel
private fun onLogoutClicked() = viewModelScope.launch {
    signOut()
    sendEffect(AccountEffect.NavigateToAuthOptions) // navigateAsRoot
}
```

For Google and Facebook sessions, see doc 03 Part E § 7 and doc 03 Part F § 7 (clear the provider session too, or the account chooser is skipped next time).

**What `signOut` does NOT do:** it doesn't revoke the refresh token on the server. A stolen phone stays signed in until the user changes their password or an admin disables the account. Server-side revocation is a Cloud Functions/Admin SDK feature (`revokeRefreshTokens`), for later.

---

### 4. Manual test

| # | Do | Expect |
|---|---|---|
| 1 | Log in with the right password, box ticked | Home. Swipe the app away, reopen: Home |
| 2 | Log in with the box unticked, swipe away, reopen | Welcome (02.1). Console: the device doc is gone |
| 3 | Box unticked, press Home, `adb shell am kill …`, reopen from Recents | Still signed in |
| 4 | Wrong password | Toast "Incorrect email or password", form keeps the email |
| 5 | Sign up, don't verify, kill the app, reopen | 02.6, not Home |
| 6 | Log in to an unverified account on another device | 02.6 with "Resend" enabled (no cooldown) |
| 7 | 10 wrong passwords in a row | "Too many attempts…" |

---

### Check

- [ ] `LoginViewModel` injects `SignInWithEmailUseCase` (social use cases come in 14/15).
- [ ] Unverified email accounts go to 02.6 from login **and** from app start.
- [ ] Remember Me is enforced only on a fresh launch.
- [ ] Sign out deletes the device doc **before** `auth.signOut()`.
- [ ] Tests 1–7 pass.


---

## Part D: Flow, Forgot Password (Figma 02.4)

> **Coding?** Follow [doc 04](04_build_guide_tdd.md) Part H: same code, in order, with a unit test after each file. This doc explains the why.

**You change:** `presentation/logic/forgotpassword/ForgotPasswordViewModel.kt`.
**Unchanged:** state, intents, effects, screen, content, navigation.

---

### In simple words: forgot password

**In one sentence:** this Part makes 02.4 send a "reset your password" email. The user chooses the new password on a Firebase web page, not in the app.

**An everyday comparison:** think of a forgotten locker code at a gym.

- You give the front desk your email. The desk always says "If you are a member, a letter is on its way", even when you are not. So a stranger can't find out who is a member.
- The letter has a link that works for 1 hour.
- You choose the new code at head office's own counter (Firebase's web page), not at the gym door (the app).
- Once the code changes, the old keys stop working: other phones get signed out.

**What happens when Amira taps "Send reset link":**

```text
02.4 Forgot password   (ForgotPasswordScreen)
   │  Amira types her email, taps "Send reset link"
   ▼
ForgotPasswordIntent.SendLinkClicked → ForgotPasswordViewModel
   ▼
SendPasswordResetEmailUseCase → Firebase: sendPasswordResetEmail (app language)
   ├── success → green "Check your inbox" + toast + "Resend" countdown
   └── failure → toast ("No internet connection…", "Too many attempts…")
   ▼
Mail "Reset your Dukkan password" → link (1 hour) → Firebase web page
   │  Amira types a new password → saved on the server
   ▼
Back in the app → Back → 02.2 Log in with the new password → Home
```

**The steps, with Amira:**

1. Amira forgot her password. On 02.2 she taps "Forgot password?" and lands on 02.4.
2. She types `amira@example.com` and taps **Send reset link**. `ForgotPasswordViewModel` calls `SendPasswordResetEmailUseCase`.
3. Firebase sends "Reset your Dukkan password" in the app's language. The screen shows the green "Check your inbox" card and starts the countdown.
4. She opens the email and taps the link. A Firebase web page opens in the browser. She types her new password there.
5. She comes back to the app, taps Back, and logs in on 02.2 with the new password. She lands on Home.
6. Her old password now gives "Incorrect email or password". Her other phones are signed out on their next token refresh.
7. If she had typed `nobody@example.com`, she would see the same green card, but no email would arrive.

**Key words:**

| Word | Simple meaning |
|---|---|
| Reset link | The link in the email. It opens Firebase's "new password" page and lasts 1 hour by default |
| Enumeration protection | Firebase says "success" even for unknown emails, so attackers can't test which emails exist |
| Cooldown | The 60-second wait before Resend works again |
| Refresh token | The long-lived key that keeps a phone signed in. A reset cancels all of them |

**What to remember:**

- The app has no "set new password" screen. Firebase's web page does that part.
- The screen always says "Check your inbox", even for unknown emails (decision D8).
- Editing the email cancels the countdown, so Send works at once for the new address.
- After a reset, other phones are signed out on their next token refresh.
- For a Google-only account, the link adds a password. After that, both ways work.

---

### 1. How a password reset works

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

#### Email enumeration protection (decision D8)

With protection on (doc 01 Part A § 7), `sendPasswordResetEmail` **succeeds even when no account uses that email**. So the screen always says "Check your inbox", and an attacker can't use it to test which emails belong to customers. The real email still arrives only when an account exists.

| Email typed | Account exists | Firebase result | User sees |
|---|---|---|---|
| `amira@gmail.com` | yes, password | success, email sent | green card + toast |
| `nobody@gmail.com` | no | **success**, no email | same green card + toast |
| `amira@gmail.com` | yes, **Google only** | success, email sent | the link **adds** a password to the account. After that, both Google and email/password work |
| `amira@gmail` | — | our validator stops it | field error "Enter a valid email" |

---

### 2. `ForgotPasswordViewModel`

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

#### What changed, line by line

| Code | Why |
|---|---|
| `sendPasswordResetEmail(email)` | `UseCase<String, Unit>`: the parameter is the trimmed email. The use case adds the app language |
| `onEmailChanged` cancels the cooldown | Before, typing a new address kept the old countdown, so the first send to the new address was blocked for up to 60 s |
| `onSendFailed`: `InvalidEmail` → field error | Firebase's `ERROR_INVALID_EMAIL` / `ERROR_MISSING_EMAIL` are about the field, so they belong under it, like the validator's errors |
| `linkSentToast(email)` | Extracted so `sendLink` reads as steps. Same toast as before (Figma "Reset link sent") |

---

### 3. Failure table

| Situation | Result |
|---|---|
| Unknown email | success (enumeration protection), no email sent |
| Offline | toast "No internet connection…", button enabled again |
| Many sends in a short time | toast "Too many attempts…", 60 s countdown |
| Email/Password provider disabled | toast "Something went wrong…", reported |

---

### 4. Customize the email (console, doc 01 Part A § 6)

- **Subject:** "Reset your Dukkan password".
- The link lifetime is Firebase's (1 hour by default). Figma says "It expires in 1 hour", so they match.
- The template language follows `auth.setLanguageCode(...)`, which `AuthRemoteDataSource` calls before sending.

---

### 5. Manual test

| # | Do | Expect |
|---|---|---|
| 1 | Your real email → Send | Green card, toast, email arrives in the app language, countdown starts |
| 2 | Click the link, set a new password, log in on 02.2 with it | Home |
| 3 | Old password after the reset | "Incorrect email or password" |
| 4 | An email with no account | Same green card, **no** email arrives |
| 5 | Change the email while the countdown runs | Card disappears, countdown resets, Send works at once |
| 6 | Airplane mode → Send | "No internet connection…" |

---

### Check

- [ ] The ViewModel injects only `SendPasswordResetEmailUseCase`.
- [ ] Editing the email cancels the countdown.
- [ ] Firebase's invalid-email error shows under the field.
- [ ] Tests 1–6 pass.


---

## Part E: Google Sign-In ("Continue with Google", 02.1 and 02.2)

> **Coding?** Follow [doc 04](04_build_guide_tdd.md) Part I: same code, in order, with a unit test after each file. This doc explains the why.

**Before:** doc 01 Part A § 2 (SHA-1 + SHA-256 added) and § 4 (Google provider enabled, **new `google-services.json` downloaded**).
**You write:** Gradle deps, `presentation/social/SocialSignInResult.kt`, `presentation/social/GoogleSignInClient.kt`, a new MVI for 02.1 (`logic/authoptions/…`), changes to Login (state, intents, effects, ViewModel, content, screen), navigation, strings.
**Doc 03 Part F (Facebook) reuses everything here** except `GoogleSignInClient`.

---

### In simple words: Google sign-in

**In one sentence:** this Part makes "Continue with Google" work on 02.1 Welcome and 02.2 Log in: Google proves who the user is, and Firebase signs them in.

**An everyday comparison:** think of a hotel that accepts a passport.

- Instead of a hotel membership card, you show a passport from a trusted country (Google).
- Google has stamped it "valid for Dukkan only" (the ID token is made for your project's web client ID).
- The hotel desk (Firebase) checks the stamp. It doesn't need a password.
- First visit: you get a welcome (02.5 All set). Next visits: straight to your room (Home).

**What happens when Amira taps "Continue with Google":**

```text
02.1 Welcome (AuthOptionsScreen)  or  02.2 Log in (LoginScreen)
   │  Amira taps "Continue with Google"
   ▼
ViewModel: spinner on the Google button, effect LaunchGoogleSignIn
   ▼
Screen: GoogleSignInClient.signIn() → Credential Manager → Google sheet
   │  Amira picks her Google account
   │  (she closes the sheet? → Cancelled: spinner off, no toast)
   ▼
Google returns an ID token → Screen sends SocialSignInFinished(Success(...))
   ▼
ViewModel → SignInWithSocialUseCase → Firebase signInWithCredential
   ├── isNewUser = true  → 02.5 All set
   ├── isNewUser = false → Home
   └── failure           → toast
```

**The steps, with Amira:**

1. Before coding, the console is ready: Google provider on, SHA-1 and SHA-256 added, and a new `google-services.json` downloaded.
2. On 02.1, Amira taps **Continue with Google**. `AuthOptionsViewModel` turns on the spinner and sends the effect `LaunchGoogleSignIn`.
3. `AuthOptionsScreen` calls `GoogleSignInClient.signIn()`. Android shows the Google sheet. The ViewModel never touches Google's classes.
4. Amira picks her Google account. Google returns an ID token: a signed note that says "this is Amira, for this app".
5. The screen sends `SocialSignInFinished(Success(...))` to the ViewModel. The ViewModel calls `SignInWithSocialUseCase`.
6. Firebase checks the token and signs her in. It's her first time (`isNewUser = true`), so she sees 02.5 with her Google first name.
7. She never sees 02.6, because Google already proved her email (decision D1).
8. On 02.1, Remember Me is always true (there is no checkbox). On 02.2, the "Keep me logged in" box decides, as in Part C.

**Key words:**

| Word | Simple meaning |
|---|---|
| Credential Manager | Android's one API for sign-in. It shows the Google sheet |
| ID token | A signed note from Google: "this is this person, for this app" |
| Web client ID | Your project's id. Firebase only accepts ID tokens made for it |
| `isNewUser` | `true` the first time this account signs in to Dukkan |
| SHA-1 / SHA-256 | Fingerprints of your app's signing key. Google checks them |

**What to remember:**

- Do the console setup first: Google on, SHA-1 and SHA-256, new `google-services.json`.
- The ViewModel only says "launch" (effect) and receives the result (intent). That's why it is unit-testable.
- Closing the sheet is not an error: spinner off, no toast.
- New user → 02.5 All set. Existing user → Home. Social users never see 02.6.
- `FirebaseAuth.signOut()` doesn't clear Google. Log out must also call `googleSignInClient.signOut()`.

---

### 1. How Google sign-in works on Android today

```
User taps "Continue with Google"
  ViewModel: socialInProgress = GOOGLE, effect LaunchGoogleSignIn
  Screen:    GoogleSignInClient.signIn()
               CredentialManager.getCredential(activity, GetSignInWithGoogleOption(webClientId))
               ┌──────────────────────────────┐
               │ Google bottom sheet:         │  system UI from Google Play services
               │ choose account / consent     │
               └──────────────────────────────┘
             ← GoogleIdTokenCredential.idToken  (a signed JWT: "this is amira@gmail.com, for app X")
  Screen:    onIntent(SocialSignInFinished(Success(SocialCredential.Google(idToken))))
  ViewModel: SignInWithSocialUseCase
               → GoogleAuthProvider.getCredential(idToken, null)
               → FirebaseAuth.signInWithCredential(...)   Firebase verifies the JWT with Google
             ← SignInOutcome(user, isNewUser)
  isNewUser ? 02.5 All set("Amira") : Home
```

| Piece | Library | Role |
|---|---|---|
| **Credential Manager** (`androidx.credentials`) | Jetpack | One Android API for passwords, passkeys and federated sign-in. Shows the system sheet |
| **Google ID helper** (`com.google.android.libraries.identity.googleid`) | Google | Defines `GetSignInWithGoogleOption` and `GoogleIdTokenCredential` |
| `credentials-play-services-auth` | Jetpack | Makes Credential Manager work on Android 13 and lower, through Play services |
| **Web client ID** | `google-services.json` → `R.string.default_web_client_id` | The token's *audience*. Firebase only accepts ID tokens issued for **your project's** web client |

> **Why not the old `GoogleSignInClient` / `GoogleSignInOptions`?** Deprecated by Google in favour of Credential Manager. New code should not use it.
> **Why `GetSignInWithGoogleOption` and not `GetGoogleIdOption`?** The first is made for an explicit **button** ("Sign in with Google"): it always shows the Google sheet. `GetGoogleIdOption` is for the automatic bottom-sheet prompt at app start, which Figma doesn't have.

---

### 2. Gradle

`gradle/libs.versions.toml`:

```toml
[versions]
# Credential Manager + Sign in with Google
# credentials: latest stable on developer.android.com/jetpack/androidx/releases/credentials (1.6.0, April 2026)
# googleId: check Maven (com.google.android.libraries.identity.googleid:googleid) for a newer release
credentials = "1.6.0"
googleId = "1.1.1"

[libraries]
androidx-credentials = { group = "androidx.credentials", name = "credentials", version.ref = "credentials" }
androidx-credentials-play-services-auth = { group = "androidx.credentials", name = "credentials-play-services-auth", version.ref = "credentials" }
googleid = { group = "com.google.android.libraries.identity.googleid", name = "googleid", version.ref = "googleId" }
```

`app/build.gradle.kts`, under `// Firebase`:

```kotlin
    // Sign in with Google (Credential Manager)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
```

**Check the web client ID exists:** build once, then search the generated resources:

```bash
./gradlew :app:processDebugGoogleServices
grep default_web_client_id app/build/generated/res/processDebugGoogleServices/values/values.xml
```

No line? Your `google-services.json` predates enabling Google. Download it again (doc 01 Part A § 4.2).

---

### 3. Shared types for every social provider

#### 3.1 `SocialProvider`

`presentation/social/SocialProvider.kt`:

```kotlin
package com.example.dukkanapp.features.auth.presentation.social

/** Which social button is spinning. UI-only: the domain uses SocialCredential. */
enum class SocialProvider { GOOGLE, FACEBOOK }
```

#### 3.2 `SocialSignInResult`: what the provider sheet returned

`presentation/social/SocialSignInResult.kt`:

```kotlin
package com.example.dukkanapp.features.auth.presentation.social

import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.features.auth.domain.model.SocialCredential

/**
 * Outcome of the provider's own UI (Google sheet, Facebook page), before Firebase is involved.
 * The screen produces it and sends it to the ViewModel as an intent.
 */
sealed interface SocialSignInResult {
    data class Success(val credential: SocialCredential) : SocialSignInResult

    /** The user closed the sheet. Not an error: no toast. */
    data object Cancelled : SocialSignInResult

    data class Failed(val message: AppUiText) : SocialSignInResult
}
```

**Why `AppUiText` and not an exception?** The ViewModel shows it as a toast and must not know about `GetCredentialException` (a Credential Manager class). The screen-side client decides the message.

---

### 4. `GoogleSignInClient`

`presentation/social/GoogleSignInClient.kt`:

```kotlin
package com.example.dukkanapp.features.auth.presentation.social

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

/**
 * Gets a Google ID token through Credential Manager. Needs an Activity context because it
 * shows system UI, which is why it lives in presentation and not in the data layer (decision D5).
 */
class GoogleSignInClient(private val activityContext: Context) {

    private val credentialManager = CredentialManager.create(activityContext)

    suspend fun signIn(): SocialSignInResult {
        val googleOption = GetSignInWithGoogleOption
            .Builder(serverClientId = activityContext.getString(R.string.default_web_client_id))
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        return try {
            val response = credentialManager.getCredential(activityContext, request)
            response.credential.toResult()
        } catch (_: GetCredentialCancellationException) {
            SocialSignInResult.Cancelled
        } catch (_: NoCredentialException) {
            SocialSignInResult.Failed(AppUiText.Res(R.string.error_google_no_account))
        } catch (e: GetCredentialException) {
            Log.w(TAG, "Google sign-in failed: ${e.type}", e)
            failed()
        }
    }

    /** Forget the chosen Google account, so the next sign-in shows the account chooser again. */
    suspend fun signOut() {
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: ClearCredentialException) {
            Log.w(TAG, "Could not clear Google credential state", e)
        }
    }

    private fun Credential.toResult(): SocialSignInResult {
        if (this !is CustomCredential || type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return failed()
        }
        return try {
            val idToken = GoogleIdTokenCredential.createFrom(data).idToken
            SocialSignInResult.Success(SocialCredential.Google(idToken))
        } catch (e: GoogleIdTokenParsingException) {
            Log.w(TAG, "Invalid Google ID token response", e)
            failed()
        }
    }

    private fun failed() = SocialSignInResult.Failed(
        AppUiText.Res(R.string.error_social_sign_in_failed, listOf(GOOGLE_NAME)),
    )

    private companion object {
        const val TAG = "GoogleSignInClient"
        const val GOOGLE_NAME = "Google"
    }
}

/** One client per Activity; survives recompositions. */
@Composable
fun rememberGoogleSignInClient(): GoogleSignInClient {
    val context = LocalContext.current
    return remember(context) { GoogleSignInClient(context) }
}
```

#### Line by line

| Code | What it does | Why |
|---|---|---|
| `CredentialManager.create(activityContext)` | Creates the API entry point | Cheap. One per client |
| `GetSignInWithGoogleOption.Builder(serverClientId = …)` | "I want a Google ID token for **this** audience" | The audience must be the **web** client (type 3), not the Android client. Firebase rejects tokens for any other audience with `ERROR_INVALID_CREDENTIAL` |
| `getString(R.string.default_web_client_id)` | Generated by the google-services plugin | Never hard-code it: it changes with the Firebase project |
| `GetCredentialRequest.Builder().addCredentialOption(...)` | A request can ask for several kinds (password, passkey, Google). We ask for one | |
| `credentialManager.getCredential(activityContext, request)` | `suspend`. Shows the sheet, resumes with the user's choice | Needs an **Activity** context to show UI. An Application context throws |
| `catch (_: GetCredentialCancellationException)` | User swiped the sheet away or pressed Back | Not an error: no toast, just stop the spinner |
| `catch (_: NoCredentialException)` | No Google account on the phone (or none allowed) | A specific message: "add an account in Settings" |
| `catch (e: GetCredentialException)` | Base class: Play services missing or outdated, provider config error… | `e.type` names the case in Logcat. **Developer errors land here**: wrong SHA, wrong client ID |
| Order of `catch` blocks | Specific subclasses first, base class last | Kotlin checks top to bottom. The base class first would swallow everything |
| No `catch (e: CancellationException)` needed | We don't catch `Exception`, only `GetCredentialException` types | Coroutine cancellation passes through untouched |
| `this !is CustomCredential \|\| type != TYPE_GOOGLE_ID_TOKEN_CREDENTIAL` | A Google sign-in comes back as a `CustomCredential` of this type | Defensive: any other type is unexpected |
| `GoogleIdTokenCredential.createFrom(data).idToken` | Parses the bundle into a typed object | Also offers `displayName`, `profilePictureUri`, `id` (the email). Firebase gets them from the token itself, so we only need `idToken` |
| `clearCredentialState(...)` | Credential Manager forgets which account was used | Call it on app sign-out (§ 7) |
| `rememberGoogleSignInClient()` | Composable factory, keyed by `context` | Not Hilt-injected: it needs the Activity, and Hilt singletons must not hold one |

#### Errors you will see while setting up (all → "Couldn't sign in with Google")

| Logcat (`e.type` / message) | Cause | Fix |
|---|---|---|
| `[28433] Cannot find a matching credential` / `NoCredentialException` with accounts present | SHA-1 of the signing key not in Firebase, or wrong package | Add the SHA-1 **and** SHA-256 of the key that signed this build (doc 01 Part A § 2), download the JSON again |
| `[10] Developer console is not set up correctly` | Same as above, or `serverClientId` is the Android client | Use `default_web_client_id` |
| Firebase: `ERROR_INVALID_CREDENTIAL` after the sheet succeeded | Token audience ≠ this project | Wrong `google-services.json` (another project) |
| Firebase: `ERROR_OPERATION_NOT_ALLOWED` | Google provider disabled | Console → Sign-in method → Google → Enable |
| Release build works on debug only | Play App Signing key's SHA missing | Add the SHA-1/256 from Play Console → App integrity |

---

### 5. 02.1 Welcome gets a ViewModel

Today `AuthOptionsScreen` has no ViewModel ("every action is navigation"). Social sign-in adds async work, a loading state and error toasts, so it now needs the MVI trio.

#### 5.1 State, Intent, Effect

`presentation/logic/authoptions/AuthOptionsUiState.kt`:

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.authoptions

import com.example.dukkanapp.features.auth.presentation.social.SocialProvider

/** [socialInProgress] = the button showing a spinner; every button is disabled meanwhile. */
data class AuthOptionsUiState(
    val socialInProgress: SocialProvider? = null,
) {
    val isBusy: Boolean get() = socialInProgress != null
}
```

`presentation/logic/authoptions/AuthOptionsIntent.kt`:

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.authoptions

import com.example.dukkanapp.features.auth.presentation.social.SocialSignInResult

sealed interface AuthOptionsIntent {
    data object GoogleClicked : AuthOptionsIntent
    data object FacebookClicked : AuthOptionsIntent

    /** The provider's UI (Google sheet / Facebook page) has finished. */
    data class SocialSignInFinished(val result: SocialSignInResult) : AuthOptionsIntent
    data object EmailClicked : AuthOptionsIntent
    data object LoginClicked : AuthOptionsIntent
    data object TermsClicked : AuthOptionsIntent
    data object PrivacyClicked : AuthOptionsIntent
}
```

`presentation/logic/authoptions/AuthOptionsEffect.kt`:

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.authoptions

import com.example.dukkanapp.core.common.components.feedback.AppToastMessage

sealed interface AuthOptionsEffect {
    /** Needs an Activity: the screen runs it, then answers with SocialSignInFinished. */
    data object LaunchGoogleSignIn : AuthOptionsEffect
    data object LaunchFacebookLogin : AuthOptionsEffect

    data object NavigateToHome : AuthOptionsEffect
    data class NavigateToAllSet(val firstName: String) : AuthOptionsEffect
    data object NavigateToSignUp : AuthOptionsEffect
    data object NavigateToLogin : AuthOptionsEffect
    data class OpenUrl(val url: String) : AuthOptionsEffect
    data class ShowToast(val message: AppToastMessage) : AuthOptionsEffect
}
```

#### 5.2 `AuthOptionsViewModel`

`presentation/logic/authoptions/AuthOptionsViewModel.kt`:

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.authoptions

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.core.common.components.feedback.AppToastMessage
import com.example.dukkanapp.core.common.components.feedback.AppToastType
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.error.fold
import com.example.dukkanapp.core.utils.constants.AppLinks
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.example.dukkanapp.features.auth.domain.usecase.SignInWithSocialUseCase
import com.example.dukkanapp.features.auth.presentation.social.SocialProvider
import com.example.dukkanapp.features.auth.presentation.social.SocialSignInResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthOptionsViewModel @Inject constructor(
    private val signInWithSocial: SignInWithSocialUseCase,
) : AppViewModel<AuthOptionsUiState, AuthOptionsIntent, AuthOptionsEffect>(
    initialState = AuthOptionsUiState(),
) {
    override fun onIntent(intent: AuthOptionsIntent) {
        when (intent) {
            AuthOptionsIntent.GoogleClicked -> startSocial(SocialProvider.GOOGLE)
            AuthOptionsIntent.FacebookClicked -> startSocial(SocialProvider.FACEBOOK)
            is AuthOptionsIntent.SocialSignInFinished -> onSocialResult(intent.result)
            AuthOptionsIntent.EmailClicked -> sendEffect(AuthOptionsEffect.NavigateToSignUp)
            AuthOptionsIntent.LoginClicked -> sendEffect(AuthOptionsEffect.NavigateToLogin)
            AuthOptionsIntent.TermsClicked -> sendEffect(AuthOptionsEffect.OpenUrl(AppLinks.TERMS))
            AuthOptionsIntent.PrivacyClicked -> sendEffect(AuthOptionsEffect.OpenUrl(AppLinks.PRIVACY))
        }
    }

    private fun startSocial(provider: SocialProvider) {
        if (currentState.isBusy) return
        setState { copy(socialInProgress = provider) }
        sendEffect(
            when (provider) {
                SocialProvider.GOOGLE -> AuthOptionsEffect.LaunchGoogleSignIn
                SocialProvider.FACEBOOK -> AuthOptionsEffect.LaunchFacebookLogin
            },
        )
    }

    private fun onSocialResult(result: SocialSignInResult) {
        when (result) {
            is SocialSignInResult.Success -> exchangeWithFirebase(result.credential)
            SocialSignInResult.Cancelled -> setState { copy(socialInProgress = null) }
            is SocialSignInResult.Failed -> {
                setState { copy(socialInProgress = null) }
                sendEffect(AuthOptionsEffect.ShowToast(AppToastMessage(result.message, AppToastType.Error)))
            }
        }
    }

    private fun exchangeWithFirebase(credential: SocialCredential) {
        viewModelScope.launch {
            signInWithSocial(SignInWithSocialUseCase.Params(credential, rememberMe = true)).fold(
                onSuccess = { outcome ->
                    sendEffect(
                        if (outcome.isNewUser) AuthOptionsEffect.NavigateToAllSet(outcome.user.firstName)
                        else AuthOptionsEffect.NavigateToHome,
                    )
                },
                onFailure = { failure ->
                    setState { copy(socialInProgress = null) }
                    sendEffect(AuthOptionsEffect.ShowToast(failure.toToastMessage()))
                },
            )
        }
    }
}
```

| Code | Why |
|---|---|
| `startSocial` sets state **then** sends the launch effect | The spinner appears immediately. `isBusy` blocks a second tap while the sheet opens |
| The ViewModel never sees `GoogleSignInClient` | It only says "launch" (effect) and receives the result (intent). Unit tests send `SocialSignInFinished(Success(...))` directly |
| `rememberMe = true` | 02.1 has no checkbox. Signing in with Google means "keep me in" |
| `outcome.isNewUser` → All set | Same greeting as email sign-up (02.5). Social accounts skip 02.6 (decision D1) |
| Spinner kept on success | The screen is replaced by navigation |

#### 5.3 `AuthOptionsScreenContent`: new signature

Replace the six lambdas with `state`, `onIntent`, `toastState`, and pass the loading flags to the buttons:

```kotlin
/** Figma 02.1 · Welcome. */
@Composable
fun AuthOptionsScreenContent(
    state: AuthOptionsUiState,
    onIntent: (AuthOptionsIntent) -> Unit,
    toastState: AppToastState,
) {
    AppScaffold(background = AppScreenBackground.AuroraTall, toastState = toastState) { padding ->
        AuthFormColumn(padding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
            // … header and perks unchanged …

            AppSocialButton(
                text = stringResource(R.string.auth_welcome_google),
                logo = painterResource(AppIcons.Google),
                onClick = { onIntent(AuthOptionsIntent.GoogleClicked) },
                enabled = !state.isBusy,
                isLoading = state.socialInProgress == SocialProvider.GOOGLE,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(AppDimens.space12))
            AppSocialButton(
                text = stringResource(R.string.auth_welcome_facebook),
                logo = painterResource(AppIcons.Facebook),
                onClick = { onIntent(AuthOptionsIntent.FacebookClicked) },
                enabled = !state.isBusy,
                isLoading = state.socialInProgress == SocialProvider.FACEBOOK,
                modifier = Modifier.fillMaxWidth(),
            )
            // … divider unchanged …
            AppButton(
                text = stringResource(R.string.auth_welcome_email),
                onClick = { onIntent(AuthOptionsIntent.EmailClicked) },
                enabled = !state.isBusy,
                leadingIcon = painterResource(AppIcons.Mail),
                modifier = Modifier.fillMaxWidth(),
            )
            // … legal text: onTermsClick = { onIntent(AuthOptionsIntent.TermsClicked) },
            //               onPrivacyClick = { onIntent(AuthOptionsIntent.PrivacyClicked) } …
            // … AppPromptLink: onClick = { onIntent(AuthOptionsIntent.LoginClicked) } …
        }
    }
}
```

Update the preview to `AuthOptionsScreenContent(state = AuthOptionsUiState(), onIntent = {}, toastState = rememberAppToastState())`. Both `AppButton` and `AppSocialButton` already take `enabled` and `isLoading`.

#### 5.4 `AuthOptionsScreen`: the glue

```kotlin
package com.example.dukkanapp.features.auth.presentation.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dukkanapp.core.common.components.feedback.rememberAppToastState
import com.example.dukkanapp.core.common.components.feedback.show
import com.example.dukkanapp.core.common.mvi.AppCollectEffect
import com.example.dukkanapp.features.auth.presentation.components.authoptions.AuthOptionsScreenContent
import com.example.dukkanapp.features.auth.presentation.logic.authoptions.AuthOptionsEffect
import com.example.dukkanapp.features.auth.presentation.logic.authoptions.AuthOptionsIntent
import com.example.dukkanapp.features.auth.presentation.logic.authoptions.AuthOptionsViewModel
import com.example.dukkanapp.features.auth.presentation.social.rememberGoogleSignInClient

@Composable
fun AuthOptionsScreen(
    onNavigateToLogin: () -> Unit,
    onNavigateToSignUp: () -> Unit,
    onNavigateToHome: () -> Unit,
    onNavigateToAllSet: (firstName: String) -> Unit,
    viewModel: AuthOptionsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toastState = rememberAppToastState()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val googleSignInClient = rememberGoogleSignInClient()

    AppCollectEffect(viewModel.effect) { effect ->
        when (effect) {
            AuthOptionsEffect.LaunchGoogleSignIn ->
                viewModel.onIntent(AuthOptionsIntent.SocialSignInFinished(googleSignInClient.signIn()))
            AuthOptionsEffect.LaunchFacebookLogin -> Unit // doc 03 Part F
            AuthOptionsEffect.NavigateToHome -> onNavigateToHome()
            is AuthOptionsEffect.NavigateToAllSet -> onNavigateToAllSet(effect.firstName)
            AuthOptionsEffect.NavigateToSignUp -> onNavigateToSignUp()
            AuthOptionsEffect.NavigateToLogin -> onNavigateToLogin()
            is AuthOptionsEffect.OpenUrl -> uriHandler.openUri(effect.url)
            is AuthOptionsEffect.ShowToast -> toastState.show(effect.message, context)
        }
    }

    AuthOptionsScreenContent(state = state, onIntent = viewModel::onIntent, toastState = toastState)
}
```

| Code | Why |
|---|---|
| `googleSignInClient.signIn()` inside the effect handler | `AppCollectEffect`'s `onEffect` is `suspend`, so we can await the sheet right here |
| `viewModel.onIntent(SocialSignInFinished(...))` | The answer goes back as an intent. One-way data flow is kept: Screen → intent → ViewModel |
| While the sheet is open, the collector is suspended | Effects queue in the `Channel.UNLIMITED` and are delivered right after. None are lost |
| Rotation while the sheet is open | The collector restarts and the old `signIn()` is cancelled. The ViewModel still shows the spinner. Tapping the button again is blocked by `isBusy`, so after a rotation the user may need to come back to the screen. Rare; acceptable for v1 |

> **Rotation edge case, the fully robust version:** move the sheet call into `rememberCoroutineScope().launch { }` outside the effect collector, or reset `socialInProgress` on `ON_START`. Only do this if you allow rotation on auth screens.

#### 5.5 `AppNavHost`

```kotlin
        composable<AppRoute.AuthOptionsScreen> {
            AuthOptionsScreen(
                onNavigateToSignUp = { navController.navigate(AppRoute.SignUpScreen) { launchSingleTop = true } },
                onNavigateToLogin = { navController.navigate(AppRoute.LoginScreen) { launchSingleTop = true } },
                onNavigateToHome = { navController.navigateAsRoot(AppRoute.HomeScreen) },
                onNavigateToAllSet = { firstName -> navController.navigateAsRoot(AppRoute.AllSetScreen(firstName)) },
            )
        }
```

---

### 6. Log in (02.2): the same buttons

#### 6.1 State

```kotlin
data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val emailError: AppUiText? = null,
    val passwordError: AppUiText? = null,
    val rememberMe: Boolean = true,
    val isLoading: Boolean = false,
    val socialInProgress: SocialProvider? = null,
) {
    /** Any sign-in running: every input and button is disabled. */
    val isBusy: Boolean get() = isLoading || socialInProgress != null
}
```

#### 6.2 Intent and Effect

```kotlin
// LoginIntent: add
    data class SocialSignInFinished(val result: SocialSignInResult) : LoginIntent

// LoginEffect: add
    data object LaunchGoogleSignIn : LoginEffect
    data object LaunchFacebookLogin : LoginEffect
    data class NavigateToAllSet(val firstName: String) : LoginEffect
```

#### 6.3 `LoginViewModel`: the full version

```kotlin
@HiltViewModel
class LoginViewModel @Inject constructor(
    private val signInWithEmail: SignInWithEmailUseCase,
    private val signInWithSocial: SignInWithSocialUseCase,
) : AppViewModel<LoginUiState, LoginIntent, LoginEffect>(
    initialState = LoginUiState(),
) {
    override fun onIntent(intent: LoginIntent) {
        when (intent) {
            is LoginIntent.EmailChanged -> setState { copy(email = intent.email, emailError = null) }
            is LoginIntent.PasswordChanged -> setState { copy(password = intent.password, passwordError = null) }
            is LoginIntent.RememberMeChanged -> setState { copy(rememberMe = intent.checked) }
            LoginIntent.LoginClicked -> onLoginClicked()
            LoginIntent.GoogleClicked -> startSocial(SocialProvider.GOOGLE)
            LoginIntent.FacebookClicked -> startSocial(SocialProvider.FACEBOOK)
            is LoginIntent.SocialSignInFinished -> onSocialResult(intent.result)
            LoginIntent.SignUpClicked -> sendEffect(LoginEffect.NavigateToSignUp)
            LoginIntent.ForgotPasswordClicked -> sendEffect(LoginEffect.NavigateToForgotPassword)
            LoginIntent.BackClicked -> sendEffect(LoginEffect.NavigateBack)
        }
    }

    private fun onLoginClicked() {
        val current = currentState
        if (current.isBusy) return
        // … rest exactly as in doc 03 Part C § 1.3 …
    }

    private fun startSocial(provider: SocialProvider) {
        if (currentState.isBusy) return
        setState { copy(socialInProgress = provider) }
        sendEffect(
            when (provider) {
                SocialProvider.GOOGLE -> LoginEffect.LaunchGoogleSignIn
                SocialProvider.FACEBOOK -> LoginEffect.LaunchFacebookLogin
            },
        )
    }

    private fun onSocialResult(result: SocialSignInResult) {
        when (result) {
            is SocialSignInResult.Success -> exchangeWithFirebase(result.credential)
            SocialSignInResult.Cancelled -> setState { copy(socialInProgress = null) }
            is SocialSignInResult.Failed -> {
                setState { copy(socialInProgress = null) }
                sendEffect(LoginEffect.ShowToast(AppToastMessage(result.message, AppToastType.Error)))
            }
        }
    }

    private fun exchangeWithFirebase(credential: SocialCredential) {
        viewModelScope.launch {
            val params = SignInWithSocialUseCase.Params(credential, rememberMe = currentState.rememberMe)
            signInWithSocial(params).fold(
                onSuccess = { outcome ->
                    sendEffect(
                        if (outcome.isNewUser) LoginEffect.NavigateToAllSet(outcome.user.firstName)
                        else LoginEffect.NavigateToHome,
                    )
                },
                onFailure = { failure ->
                    setState { copy(socialInProgress = null) }
                    sendEffect(LoginEffect.ShowToast(failure.toToastMessage()))
                },
            )
        }
    }

    // destinationFor(user) from doc 03 Part C unchanged
}
```

| Difference from 02.1 | Why |
|---|---|
| `rememberMe = currentState.rememberMe` | 02.2 has "Keep me logged in". It applies to every way of logging in on that screen |
| `onLoginClicked` now checks `isBusy` | The email button must not start while Google's sheet is open |

> **Duplication between the two ViewModels:** `startSocial`, `onSocialResult` and `exchangeWithFirebase` are ~35 lines in both. Two screens don't justify an abstraction yet. If a third screen needs social sign-in (e.g. "Link account" in settings), extract a `SocialSignInDelegate` class used by composition.

#### 6.4 `LoginScreenContent`

Use `state.isBusy` where it says `!state.isLoading` for `enabled`, and add the spinners:

```kotlin
                AppSocialButton(
                    text = stringResource(R.string.auth_google),
                    logo = painterResource(AppIcons.Google),
                    onClick = { onIntent(LoginIntent.GoogleClicked) },
                    enabled = !state.isBusy,
                    isLoading = state.socialInProgress == SocialProvider.GOOGLE,
                    modifier = Modifier.weight(1f),
                )
```

(Keep your current text resources and modifiers. Only `enabled` and `isLoading` change. Same for Facebook with `SocialProvider.FACEBOOK`.)

#### 6.5 `LoginScreen` and navigation

```kotlin
    val googleSignInClient = rememberGoogleSignInClient()

    AppCollectEffect(viewModel.effect) { effect ->
        when (effect) {
            LoginEffect.LaunchGoogleSignIn ->
                viewModel.onIntent(LoginIntent.SocialSignInFinished(googleSignInClient.signIn()))
            LoginEffect.LaunchFacebookLogin -> Unit // doc 03 Part F
            is LoginEffect.NavigateToAllSet -> onNavigateToAllSet(effect.firstName)
            // … other branches from doc 03 Part C …
        }
    }
```

Add `onNavigateToAllSet: (firstName: String) -> Unit` to `LoginScreen`, and in `AppNavHost`:

```kotlin
                onNavigateToAllSet = { firstName -> navController.navigateAsRoot(AppRoute.AllSetScreen(firstName)) },
```

---

### 7. Signing out of Google

`FirebaseAuth.signOut()` doesn't touch Credential Manager. Without clearing it, Credential Manager may pick the same account again without asking. When you build Log out (Account, 11.1), call both:

```kotlin
// AccountScreen effect handler
AccountEffect.ClearProviderSessions -> googleSignInClient.signOut()
```

It's an Activity-side call, like `signIn`, so it's an effect, not a use-case step.

---

### 8. Strings

`values/strings.xml`:

```xml
    <string name="error_google_no_account">No Google account on this phone. Add one in Settings, or continue with email.</string>
    <string name="error_social_sign_in_failed">Couldn\'t sign in with %1$s. Please try again.</string>
```

`values-fr/strings.xml`:

```xml
    <string name="error_google_no_account">Aucun compte Google sur ce téléphone. Ajoutez-en un dans les Paramètres ou continuez avec l\'e-mail.</string>
    <string name="error_social_sign_in_failed">Connexion avec %1$s impossible. Veuillez réessayer.</string>
```

`values-ar/strings.xml`:

```xml
    <string name="error_google_no_account">لا يوجد حساب Google على هذا الهاتف. أضف حسابًا من الإعدادات أو تابع باستخدام البريد الإلكتروني.</string>
    <string name="error_social_sign_in_failed">تعذّر تسجيل الدخول باستخدام %1$s. يُرجى المحاولة مرة أخرى.</string>
```

---

### 9. Accounts with the same email (one account per email)

The console uses "Link accounts that use the same email" (doc 01 Part A § 7). Firebase treats **Google as the trusted provider for Gmail addresses**:

| Existing account for `amira@gmail.com` | User taps Google | Result |
|---|---|---|
| none | | new account, `isNewUser = true` → All set |
| Google | | same account → Home |
| email/password, **verified** | | Firebase signs in to the **same uid** and adds `google.com` to the providers |
| email/password, **not verified** | | Firebase may replace the unverified password with Google (Google proves the address, the unverified password doesn't). The user then signs in with Google |
| Facebook with the same email | | Google wins for a Gmail address. For a non-Gmail address you get `ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL` → toast "An account already exists with this email. Sign in using your original method." |

The `authProviders` field in `users/{uid}` is refreshed by the next sync, so Firestore always shows the current list.

---

### 10. Manual test

| # | Do | Expect |
|---|---|---|
| 1 | 02.1 → Continue with Google → pick an account (first time) | Spinner on the Google button, then 02.5 with your Google first name. Console: provider icon G |
| 2 | Kill the app, reopen | Home (Remember Me true) |
| 3 | Sign out (temporarily call `SignOutUseCase` from a debug button), Google again | Home, not All set (`isNewUser = false`) |
| 4 | Open the sheet, swipe it away | Spinner stops, no toast |
| 5 | Emulator without a Google account | "No Google account on this phone…" |
| 6 | 02.2 → Google with "Keep me logged in" unticked, swipe away, reopen | Welcome |
| 7 | Airplane mode after picking the account | "No internet connection…" |

---

### Check

- [ ] `default_web_client_id` exists in the generated `values.xml`.
- [ ] SHA-1 and SHA-256 of your debug key are in Firebase.
- [ ] `GoogleSignInClient` catches the specific Credential Manager exceptions before the base class.
- [ ] Neither ViewModel imports `androidx.credentials` or `com.google.android.libraries.identity`.
- [ ] 02.1 now has State/Intent/Effect/ViewModel, and its content takes `(state, onIntent, toastState)`.
- [ ] New users go to All set, existing users to Home, and social users never see 02.6.
- [ ] Tests 1–7 pass.


---

## Part F: Facebook Login ("Continue with Facebook", 02.1 and 02.2)

**Before:** doc 01 Part A § 5 (Meta app created, Android platform + key hash added, Facebook enabled in Firebase with App ID + App Secret, redirect URI pasted in Meta). Doc 03 Part E done (`SocialProvider`, `SocialSignInResult`, the `LaunchFacebookLogin` effects and the ViewModel logic are already there).
**You write:** Gradle, `strings.xml` (ids), `AndroidManifest.xml`, `presentation/social/FacebookLoginLauncher.kt`, two lines in each screen.

---

### In simple words: Facebook login

**In one sentence:** this Part adds "Continue with Facebook" to 02.1 and 02.2. It reuses everything Part E built, with a Facebook launcher in place of the Google client.

**An everyday comparison:** think of a concert ticket.

- Facebook gives Amira a ticket (an access token). The ticket has no stamp that Firebase can check alone.
- So Firebase phones Facebook and asks: "Is this ticket real, for app 123…?"
- To make that call, Firebase uses the App Secret you gave it in the console.
- If Facebook says yes, Amira is in.

**What happens when Amira taps "Continue with Facebook":**

```text
02.1 or 02.2: Amira taps "Continue with Facebook"
   ▼
ViewModel: spinner on, effect LaunchFacebookLogin
   ▼
Screen: FacebookLoginLauncher → Facebook app, or a Custom Tab
   │  "Continue as Amira?"  (permissions: email, public_profile)
   │  (Back / cancel? → spinner off, no toast)
   ▼
Facebook returns an access token → SocialSignInFinished(Success(Facebook(token)))
   ▼
ViewModel → SignInWithSocialUseCase → Firebase signInWithCredential
   │  Firebase asks Facebook's server: "is this token valid?"
   ├── new user → 02.5 All set
   ├── existing → Home
   └── failure  → toast
```

**The steps, with Amira:**

1. The console is ready (Meta app, key hash, Facebook enabled in Firebase with App ID and App Secret). Part E is done.
2. You add the Facebook SDK, the ids in `strings.xml`, the manifest entries and `FacebookLoginLauncher`. Then two lines in each screen.
3. Amira taps **Continue with Facebook**. The ViewModel sends `LaunchFacebookLogin`, the same way it did for Google.
4. If the Facebook app is on her phone, it opens. If not, a Custom Tab opens. She taps "Continue as Amira".
5. Facebook returns an access token. The screen sends it to the ViewModel, and `SignInWithSocialUseCase` gives it to Firebase.
6. Firebase checks the token with Facebook. First time: 02.5. Next times: Home. Never 02.6.
7. If `amira@example.com` already has an email/password account, Firebase refuses. She sees "An account already exists with this email. Sign in using your original method."

**Key words:**

| Word | Simple meaning |
|---|---|
| Access token | Facebook's ticket. Firebase must ask Facebook whether it is valid |
| App ID / client token | Public ids of your Meta app, stored in `strings.xml` |
| App Secret | The private key of your Meta app. Only in the Firebase console, never in the repo |
| Key hash | A fingerprint of your signing key, added in Meta |
| Custom Tab | A browser page shown on top of your app |

**What to remember:**

- Only the launcher is new. `SocialProvider`, `SocialSignInResult`, the effects and the ViewModel logic come from Part E.
- No ViewModel imports `com.facebook.*`.
- A Facebook user may have no email. The app and the rules accept that.
- Facebook isn't a trusted email provider: the same email as an email/password account is refused.
- Log out must also call `LoginManager.getInstance().logOut()`.

---

### 1. How it works

```
User taps "Continue with Facebook"
  ViewModel: socialInProgress = FACEBOOK, effect LaunchFacebookLogin
  Screen:    facebookLogin()  → ActivityResult launcher (Facebook SDK contract)
               ┌───────────────────────────────┐
               │ Facebook app, or a Custom Tab │  "Continue as Amira?"  permissions: email, public_profile
               └───────────────────────────────┘
             ← FacebookCallback.onSuccess(LoginResult)  → accessToken.token
  Screen:    onIntent(SocialSignInFinished(Success(SocialCredential.Facebook(token))))
  ViewModel: SignInWithSocialUseCase
               → FacebookAuthProvider.getCredential(token)
               → FirebaseAuth.signInWithCredential(...)   Firebase checks the token with Facebook,
                                                           using the App Secret from the console
             ← SignInOutcome(user, isNewUser)
```

| Facebook class | Role |
|---|---|
| `LoginManager` | Singleton that starts the login and holds the current Facebook session |
| `CallbackManager` | Routes the Activity result back to your `FacebookCallback` |
| `FacebookCallback<LoginResult>` | `onSuccess`, `onCancel`, `onError` |
| `LoginResult.accessToken` | `AccessToken`: `.token` (the string Firebase needs), `.permissions`, `.declinedPermissions` |
| `FacebookException` | Base error: no network, misconfigured app, key hash mismatch… |

**Facebook has no ID token in this flow.** Google sends a signed JWT that Firebase can check offline. Facebook sends an opaque **access token**, and Firebase asks Facebook's server "is this token valid for app 123…?". That's why Firebase needs the **App Secret** (doc 01 Part A).

---

### 2. Gradle

`gradle/libs.versions.toml`:

```toml
[versions]
# Facebook Login. Meta asks for 18.3.0+ (Aug 2026). Check Maven Central / the SDK CHANGELOG for newer.
facebookLogin = "18.3.0"

[libraries]
facebook-login = { group = "com.facebook.android", name = "facebook-login", version.ref = "facebookLogin" }
```

`app/build.gradle.kts`:

```kotlin
    // Facebook Login
    implementation(libs.facebook.login)
```

**Why only `facebook-login` and not `facebook-android-sdk`:** the full SDK also pulls in Share, Gaming, App Events UI… Login alone is smaller. `facebook-core` comes with it as a dependency.

---

### 3. App ID and client token

`app/src/main/res/values/strings.xml`. Use your values from Meta → App settings → Basic / Advanced:

```xml
    <!-- Facebook Login (not secrets: they ship in every APK). The App Secret NEVER goes here. -->
    <string name="facebook_app_id" translatable="false">YOUR_FACEBOOK_APP_ID</string>
    <string name="facebook_client_token" translatable="false">YOUR_FACEBOOK_CLIENT_TOKEN</string>
    <string name="fb_login_protocol_scheme" translatable="false">fbYOUR_FACEBOOK_APP_ID</string>
```

| String | What it is | Why |
|---|---|---|
| `facebook_app_id` | The public id of the Meta app | The SDK sends it with every call |
| `facebook_client_token` | A second public value that signs SDK requests | Required since SDK 13 |
| `fb_login_protocol_scheme` | `fb` + app id, e.g. `fb1234567890` | The redirect back from the Custom Tab uses this URL scheme |
| `translatable="false"` | Lint won't ask for ar/fr versions | Ids are the same in every language |

> **App Secret = secret.** It goes only into the Firebase console (Facebook provider). Anyone with it can impersonate your Meta app.

---

### 4. `AndroidManifest.xml`

Inside `<application>`:

```xml
        <!-- Facebook Login -->
        <meta-data
            android:name="com.facebook.sdk.ApplicationId"
            android:value="@string/facebook_app_id" />
        <meta-data
            android:name="com.facebook.sdk.ClientToken"
            android:value="@string/facebook_client_token" />

        <activity
            android:name="com.facebook.CustomTabActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.VIEW" />
                <category android:name="android.intent.category.DEFAULT" />
                <category android:name="android.intent.category.BROWSABLE" />
                <data android:scheme="@string/fb_login_protocol_scheme" />
            </intent-filter>
        </activity>
```

Inside `<manifest>` (next to `<application>`, not inside it):

```xml
    <!-- Android 11+: lets the SDK see whether the Facebook app is installed. -->
    <queries>
        <package android:name="com.facebook.katana" />
    </queries>
```

| Element | Why |
|---|---|
| `meta-data ApplicationId` / `ClientToken` | The SDK initializes itself from these when the app starts. Missing → `FacebookSdkNotInitializedException` / "The SDK has not been initialized" |
| `CustomTabActivity` + intent filter | Without the Facebook app, login opens a Chrome Custom Tab. Facebook redirects to `fb123…://authorize`, and this activity receives it and returns to your app |
| `android:exported="true"` | Required for an activity with an intent filter (Android 12+). The browser must be able to open it |
| `<queries>` | Package visibility (Android 11+). Without it, the SDK can't see the Facebook app and always uses the browser |

`FacebookActivity` is added for you by the library's manifest (manifest merger). Don't declare it again.

---

### 5. `FacebookLoginLauncher`

`presentation/social/FacebookLoginLauncher.kt`:

```kotlin
package com.example.dukkanapp.features.auth.presentation.social

import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.facebook.CallbackManager
import com.facebook.FacebookCallback
import com.facebook.FacebookException
import com.facebook.login.LoginManager
import com.facebook.login.LoginResult

private const val TAG = "FacebookLogin"
private const val FACEBOOK_NAME = "Facebook"

/** What Dukkan asks Facebook for. Both are granted without App Review. */
private val FACEBOOK_PERMISSIONS = listOf("email", "public_profile")

/**
 * Returns a function that opens Facebook Login. [onResult] is called once per attempt.
 * Lives in presentation: it needs an ActivityResult launcher (decision D5).
 */
@Composable
fun rememberFacebookLoginLauncher(onResult: (SocialSignInResult) -> Unit): () -> Unit {
    val loginManager = remember { LoginManager.getInstance() }
    val callbackManager = remember { CallbackManager.Factory.create() }
    val currentOnResult by rememberUpdatedState(onResult)

    DisposableEffect(loginManager, callbackManager) {
        loginManager.registerCallback(
            callbackManager,
            object : FacebookCallback<LoginResult> {
                override fun onSuccess(result: LoginResult) {
                    currentOnResult(
                        SocialSignInResult.Success(SocialCredential.Facebook(result.accessToken.token)),
                    )
                }

                override fun onCancel() {
                    currentOnResult(SocialSignInResult.Cancelled)
                }

                override fun onError(error: FacebookException) {
                    Log.w(TAG, "Facebook login failed", error)
                    currentOnResult(
                        SocialSignInResult.Failed(
                            AppUiText.Res(R.string.error_social_sign_in_failed, listOf(FACEBOOK_NAME)),
                        ),
                    )
                }
            },
        )
        onDispose { loginManager.unregisterCallback(callbackManager) }
    }

    val launcher = rememberLauncherForActivityResult(
        contract = loginManager.createLogInActivityResultContract(callbackManager, null),
        onResult = { /* delivered through callbackManager → FacebookCallback */ },
    )

    return remember(launcher) { { launcher.launch(FACEBOOK_PERMISSIONS) } }
}
```

#### Line by line

| Code | What it does | Why |
|---|---|---|
| `LoginManager.getInstance()` | The SDK's login singleton | Holds the current Facebook `AccessToken` |
| `CallbackManager.Factory.create()` in `remember` | One router per composition | A new one on every recomposition would lose the callback registration |
| `rememberUpdatedState(onResult)` | Always calls the **latest** lambda | The callback object is created once, while the screen's lambda may change |
| `registerCallback` in `DisposableEffect` / `unregisterCallback` in `onDispose` | Registers when the screen appears, removes it when it leaves | Otherwise the old callback holds a reference to a dead screen (leak), and results could reach a screen that's gone |
| `createLogInActivityResultContract(callbackManager, null)` | An `ActivityResultContract<Collection<String>, …>` | The modern replacement for `onActivityResult`. The contract passes the result to `callbackManager`, which calls our `FacebookCallback`. The second argument is an optional logger id |
| `rememberLauncherForActivityResult(...)` | Registers with the Activity's result registry | Survives rotation: the result is delivered even if the Activity was recreated while Facebook was open |
| `onResult = { }` empty | The result is already handled by `FacebookCallback` | Handling it twice would send two intents |
| `launcher.launch(listOf("email", "public_profile"))` | Opens Facebook asking for these permissions | `public_profile` = name and picture. `email` = the address, if the user has one and allows it |
| `return remember(launcher) { { … } }` | Returns a stable `() -> Unit` | Callers just call `facebookLogin()` |

#### What `onError` can mean

| Logcat message (from `FacebookException`) | Cause | Fix |
|---|---|---|
| "Invalid key hash. The key hash … does not match any stored key hashes" | Debug/release key hash missing in Meta | Copy the hash from the message into Meta → Android platform → Key hashes |
| "App not active" / "This app is in development mode" | The account isn't an app role/tester while the app is in Development mode | Add the account as a tester, or switch the app to Live (doc 01 Part A § 5) |
| "CONNECTION_FAILURE" | No network | — |
| "Login attempt failed" + `invalid_scopes` | A permission that needs App Review | Use only `email`, `public_profile` |

---

### 6. Wire it into both screens

#### 6.1 `AuthOptionsScreen`

```kotlin
    val facebookLogin = rememberFacebookLoginLauncher { result ->
        viewModel.onIntent(AuthOptionsIntent.SocialSignInFinished(result))
    }

    AppCollectEffect(viewModel.effect) { effect ->
        when (effect) {
            // …
            AuthOptionsEffect.LaunchFacebookLogin -> facebookLogin()
            // …
        }
    }
```

#### 6.2 `LoginScreen`

```kotlin
    val facebookLogin = rememberFacebookLoginLauncher { result ->
        viewModel.onIntent(LoginIntent.SocialSignInFinished(result))
    }
    // effect branch:
            LoginEffect.LaunchFacebookLogin -> facebookLogin()
```

**Difference from Google:** Google's `signIn()` is a `suspend` function that returns the result. Facebook's launcher returns immediately and the result comes later through the callback. Both end the same way: `SocialSignInFinished(result)`. That's why the ViewModels didn't need any Facebook-specific code.

---

### 7. Signing out of Facebook

`FirebaseAuth.signOut()` doesn't end the Facebook session. On the next "Continue with Facebook", the SDK may log in silently with the old token. When you build Log out, also call:

```kotlin
LoginManager.getInstance().logOut()
```

It's local and synchronous, so it can live in the Account screen's effect handler next to `googleSignInClient.signOut()` (doc 03 Part E § 7).

---

### 8. Special cases

#### 8.1 Users without an email

A Facebook account created with a phone number has no email, and a user can decline the `email` permission. Then:

| Where | What happens | Handled by |
|---|---|---|
| `AuthUser.email` | `null` | `email: String?` (doc 02 Part C) |
| `users/{uid}` | No `email` key | `toSyncFields` omits it (doc 02 Part E) |
| Firestore rule `emailMatchesToken()` | Would fail (no `email` in the token) | Updated rule in doc 05 |
| Order emails, password reset | Impossible without an email | Ask for it at checkout (later feature) |

#### 8.2 The email already belongs to another account

With "one account per email": if `amira@yahoo.com` signed up with email/password and now taps Facebook with the same address, Firebase refuses with `ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL` (Facebook isn't a trusted email provider). Our mapper turns it into `AppFailure.Auth.AccountExistsWithDifferentCredential` → toast "An account already exists with this email. Sign in using your original method."

**Later, if you want automatic linking:** catch that failure, keep the `pendingCredential` (`FirebaseAuthUserCollisionException.updatedCredential`), let the user sign in with the original method, then call `currentUser.linkWithCredential(pendingCredential)`. It needs a new `AppException` carrying the credential and a dedicated UI step, so it's out of scope for v1.

#### 8.3 `isEmailVerified` is false

Normal for Facebook. Decision D1: only `providerIds == ["password"]` needs 02.6, so Facebook users go straight to Home or All set.

---

### 9. Manual test

| # | Do | Expect |
|---|---|---|
| 1 | Phone **without** the Facebook app → Continue with Facebook | Custom Tab opens, log in, "Continue as …", back to the app → All set |
| 2 | Phone **with** the Facebook app | The Facebook app opens instead of the browser |
| 3 | Press Back on the Facebook page | Spinner stops, no toast |
| 4 | Same email as an existing email/password account (non-Gmail) | Toast "An account already exists with this email…" |
| 5 | Untick email permission ("Edit access") | Signed in. Firestore `users/{uid}` has no `email` field (after doc 05's rule) |
| 6 | A Facebook account that isn't a tester while the app is in Development | Error toast. Logcat says the app isn't live |
| 7 | Rotate while the Facebook page is open, then finish | Signed in (the result survives recreation) |

---

### Check

- [ ] `facebook_app_id`, `facebook_client_token`, `fb_login_protocol_scheme` in `strings.xml`, and no App Secret anywhere in the repo.
- [ ] Manifest: two `meta-data`, `CustomTabActivity` with the scheme, `<queries>` for `com.facebook.katana`.
- [ ] Debug key hash added in Meta (and the release one before publishing).
- [ ] The callback is unregistered in `onDispose`.
- [ ] No ViewModel imports `com.facebook.*`.
- [ ] Tests 1–7 pass.
