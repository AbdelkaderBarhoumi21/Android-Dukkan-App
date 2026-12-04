# 10: Flow, Sign Up (Figma 02.3 → 02.6)

> **Coding?** Follow [doc 18](18_build_guide_tdd.md) Part E: same code, in order, with a unit test after each file. This doc explains the why.

**You change:** `presentation/logic/signup/SignUpViewModel.kt`.
**Unchanged:** `SignUpUiState`, `SignUpIntent`, `SignUpEffect`, `SignUpScreen`, `SignUpScreenContent`, navigation. The MVI contract you built for the Figma screen already has everything Firebase needs. Only the ViewModel's `TODO(firebase)` is replaced.

---

## 1. What happens when the user taps "Create account"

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

The user is **signed in** right after step b. Until they click the link, `GetSessionStateUseCase` reports `EmailNotVerified`, so even after a restart they land on 02.6, never on Home (doc 12).

---

## 2. `SignUpViewModel`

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

### What changed, line by line

| Code | Why |
|---|---|
| `private val signUpWithEmail: SignUpWithEmailUseCase` | The ViewModel depends on **one action**, not on Firebase or a repository (DIP + ISP). Hilt builds the whole chain from doc 09 § 9.7 |
| Named like a verb: `signUpWithEmail(params)` | The use case has `operator fun invoke`, so the call reads like a function |
| `current.password` (not trimmed) | Spaces are valid password characters. Only the email and name are trimmed |
| `.fold(onSuccess, onFailure)` | Forces you to handle both branches in one expression. `fold` is `inline`, so `sendEffect`/`setState` inside it are fine |
| `isLoading` stays `true` on success | Navigation replaces the screen. Turning it off would re-enable the button for a frame, and a fast tap could start a second sign-up |
| `outcome.user.email ?: email` | Firebase normalizes the address (e.g. lowercases the domain). Show what Firebase stored |
| `emailJustSent = outcome.verificationEmailSent` | `true` → 02.6 starts the 60 s resend cooldown. `false` (email failed) → **Resend** is enabled at once |
| `failure.toToastMessage()` | From `AppToastMessage.kt`: `AppFailure` → red toast with the mapped string (Figma 4.4 style) |

---

## 3. Every failure the user can hit here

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

## 4. What you can see in the console afterwards

| Console page | What appears |
|---|---|
| Authentication → Users | A row: the email, provider icon ✉, "Created" today, "Signed in" today, User UID |
| Firestore → Data → `users` → `{uid}` | `email`, `displayName`, `firstName: "Amira"`, `lastName: "Ben Salah"`, `authProviders: ["password"]`, `languageCode`, `marketingNotificationsEnabled`, three timestamps |
| `users/{uid}/devices/{installationId}` | Your phone's model, Android version, app version, time zone |
| Your inbox | "Verify your Dukkan account" (the template from doc 02 § 6), in the app's language |

---

## 5. Manual test

| # | Do | Expect |
|---|---|---|
| 1 | Fill the form, tap Create account | Spinner, then 02.6 with your email and "Resend in 0:60" |
| 2 | Same email again (after reinstalling or signing out) | Toast "This email is already registered", spinner stops, form keeps its values |
| 3 | Airplane mode, tap Create account | Toast "No internet connection…" |
| 4 | Double-tap Create account fast | Only **one** user in the console |
| 5 | Name of 80 characters | Account created. `firstName` in Firestore is cut to 50 characters (rule limit) |

---

## Check

- [ ] `SignUpViewModel` injects only `SignUpWithEmailUseCase`.
- [ ] No `TODO(firebase)` left in the file.
- [ ] `isLoading` is set before `launch` and reset only on failure.
- [ ] The email you navigate with comes from the created user.
- [ ] Tests 1–4 pass on a real device.
