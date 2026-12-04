# 12: Flow, Log In, Remember Me, App Start, Sign Out

> **Coding?** Follow [doc 18](18_build_guide_tdd.md) Part G: same code, in order, with a unit test after each file. This doc explains the why.

**You change:** `LoginEffect.kt`, `LoginViewModel.kt`, `LoginScreen.kt`, `AppNavHost.kt` (Login entry), `ResolveStartDestinationUseCase.kt`, `AppStartViewModel.kt`.
**Social buttons on this screen:** docs 14 and 15 add Google and Facebook to the same ViewModel. Here: email + password only.

---

## 1. Log in with email (02.2)

### 1.1 The flow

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

### 1.2 `LoginEffect`: one new effect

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

### 1.3 `LoginViewModel` (email part)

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
            LoginIntent.GoogleClicked -> Unit   // doc 14
            LoginIntent.FacebookClicked -> Unit // doc 15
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
| `current.rememberMe` → use case | The use case saves it **only on success** (doc 07 § 7.3.3) |
| `destinationFor(user)` | One small pure function = easy to unit-test the routing rule |
| `user.email.orEmpty()` | Email/password users always have an email. `orEmpty()` instead of `!!` keeps the "no crash" rule |

### 1.4 `LoginScreen`: handle the new effect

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

### 1.5 `AppNavHost`: wire it

In `composable<AppRoute.LoginScreen>`:

```kotlin
                onNavigateToEmailVerification = { email ->
                    navController.navigateAsRoot(AppRoute.EmailVerificationScreen(email, emailJustSent = false))
                },
```

**Why `navigateAsRoot`:** from 02.6, Back means "sign out" (doc 11). It must not reveal the login form behind it.

### 1.6 Failures on this screen

| Situation | `AppFailure` | Toast |
|---|---|---|
| Wrong password **or** no account with this email | `Auth.InvalidCredentials` | "Incorrect email or password" |
| Account disabled in console | `Auth.UserDisabled` | "This account has been disabled. Please contact support." |
| Account was created with Google/Facebook only | `Auth.InvalidCredentials` | same. Enumeration protection doesn't say "use Google". The Welcome screen's buttons are right there |
| Many wrong attempts | `Network.RateLimited` | "Too many attempts…" (Firebase temporarily blocks this device) |
| Offline | `Network.NoConnection` | "No internet connection…" |

---

## 2. Remember Me and app start

### 2.1 The rule (decision D7)

| Situation | Firebase session | Remember Me | Start on |
|---|---|---|---|
| Never signed in | none | — | AuthOptions (02.1) |
| Signed in, email account not verified | yes | any | **02.6** |
| Signed in, "Keep me logged in" ✓ | yes | true | Home |
| Signed in, box unticked, **fresh** launch | yes | false | sign out → AuthOptions |
| Signed in, box unticked, **restored** after process death | yes | false | keep session, Android restores the screen |

**Fresh launch vs restore:** Android kills background apps, e.g. while the user is in the mail app clicking the verification link. When they come back, Android restores the app with its saved state. That isn't a "new session", and signing out there would break verification. `SavedStateHandle` tells the two apart: it's empty on a fresh launch and filled after a restore.

### 2.2 `ResolveStartDestinationUseCase`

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

### 2.3 `AppStartViewModel`: detect fresh launch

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

### 2.4 Optional: refresh the profile on cold start

A profile write that failed at sign-in (offline) is retried at the **next sign-in**. With Remember Me, that may be weeks away. To heal sooner, run the sync once per fresh launch when signed in:

```kotlin
// ResolveStartDestinationUseCase, in the SignedIn branch, after deciding HomeScreen:
// launch it in an application-scoped coroutine, never block the splash on it.
```

Only add it if you see missing `users/{uid}` documents in practice. It costs one read + one write per app start.

---

## 3. Sign out

There's no Log out button on the auth screens. It arrives with Account (Figma 11.1). Two auth screens already use `SignOutUseCase` (02.6 Back and Change, doc 11), and app start uses it for Remember Me. When you build Account:

```kotlin
// AccountViewModel
private fun onLogoutClicked() = viewModelScope.launch {
    signOut()
    sendEffect(AccountEffect.NavigateToAuthOptions) // navigateAsRoot
}
```

For Google and Facebook sessions, see doc 14 § 7 and doc 15 § 7 (clear the provider session too, or the account chooser is skipped next time).

**What `signOut` does NOT do:** it doesn't revoke the refresh token on the server. A stolen phone stays signed in until the user changes their password or an admin disables the account. Server-side revocation is a Cloud Functions/Admin SDK feature (`revokeRefreshTokens`), for later.

---

## 4. Manual test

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

## Check

- [ ] `LoginViewModel` injects `SignInWithEmailUseCase` (social use cases come in 14/15).
- [ ] Unverified email accounts go to 02.6 from login **and** from app start.
- [ ] Remember Me is enforced only on a fresh launch.
- [ ] Sign out deletes the device doc **before** `auth.signOut()`.
- [ ] Tests 1–7 pass.
