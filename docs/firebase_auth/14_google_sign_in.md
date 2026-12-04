# 14: Google Sign-In ("Continue with Google", 02.1 and 02.2)

> **Coding?** Follow [doc 18](18_build_guide_tdd.md) Part I: same code, in order, with a unit test after each file. This doc explains the why.

**Before:** doc 02 § 2 (SHA-1 + SHA-256 added) and § 4 (Google provider enabled, **new `google-services.json` downloaded**).
**You write:** Gradle deps, `presentation/social/SocialSignInResult.kt`, `presentation/social/GoogleSignInClient.kt`, a new MVI for 02.1 (`logic/authoptions/…`), changes to Login (state, intents, effects, ViewModel, content, screen), navigation, strings.
**Doc 15 (Facebook) reuses everything here** except `GoogleSignInClient`.

---

## 1. How Google sign-in works on Android today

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

## 2. Gradle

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

No line? Your `google-services.json` predates enabling Google. Download it again (doc 02 § 4.2).

---

## 3. Shared types for every social provider

### 3.1 `SocialProvider`

`presentation/social/SocialProvider.kt`:

```kotlin
package com.example.dukkanapp.features.auth.presentation.social

/** Which social button is spinning. UI-only: the domain uses SocialCredential. */
enum class SocialProvider { GOOGLE, FACEBOOK }
```

### 3.2 `SocialSignInResult`: what the provider sheet returned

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

## 4. `GoogleSignInClient`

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

### Line by line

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

### Errors you will see while setting up (all → "Couldn't sign in with Google")

| Logcat (`e.type` / message) | Cause | Fix |
|---|---|---|
| `[28433] Cannot find a matching credential` / `NoCredentialException` with accounts present | SHA-1 of the signing key not in Firebase, or wrong package | Add the SHA-1 **and** SHA-256 of the key that signed this build (doc 02 § 2), download the JSON again |
| `[10] Developer console is not set up correctly` | Same as above, or `serverClientId` is the Android client | Use `default_web_client_id` |
| Firebase: `ERROR_INVALID_CREDENTIAL` after the sheet succeeded | Token audience ≠ this project | Wrong `google-services.json` (another project) |
| Firebase: `ERROR_OPERATION_NOT_ALLOWED` | Google provider disabled | Console → Sign-in method → Google → Enable |
| Release build works on debug only | Play App Signing key's SHA missing | Add the SHA-1/256 from Play Console → App integrity |

---

## 5. 02.1 Welcome gets a ViewModel

Today `AuthOptionsScreen` has no ViewModel ("every action is navigation"). Social sign-in adds async work, a loading state and error toasts, so it now needs the MVI trio.

### 5.1 State, Intent, Effect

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

### 5.2 `AuthOptionsViewModel`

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

### 5.3 `AuthOptionsScreenContent`: new signature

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

### 5.4 `AuthOptionsScreen`: the glue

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
            AuthOptionsEffect.LaunchFacebookLogin -> Unit // doc 15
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

### 5.5 `AppNavHost`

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

## 6. Log in (02.2): the same buttons

### 6.1 State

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

### 6.2 Intent and Effect

```kotlin
// LoginIntent: add
    data class SocialSignInFinished(val result: SocialSignInResult) : LoginIntent

// LoginEffect: add
    data object LaunchGoogleSignIn : LoginEffect
    data object LaunchFacebookLogin : LoginEffect
    data class NavigateToAllSet(val firstName: String) : LoginEffect
```

### 6.3 `LoginViewModel`: the full version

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
        // … rest exactly as in doc 12 § 1.3 …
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

    // destinationFor(user) from doc 12 unchanged
}
```

| Difference from 02.1 | Why |
|---|---|
| `rememberMe = currentState.rememberMe` | 02.2 has "Keep me logged in". It applies to every way of logging in on that screen |
| `onLoginClicked` now checks `isBusy` | The email button must not start while Google's sheet is open |

> **Duplication between the two ViewModels:** `startSocial`, `onSocialResult` and `exchangeWithFirebase` are ~35 lines in both. Two screens don't justify an abstraction yet. If a third screen needs social sign-in (e.g. "Link account" in settings), extract a `SocialSignInDelegate` class used by composition.

### 6.4 `LoginScreenContent`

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

### 6.5 `LoginScreen` and navigation

```kotlin
    val googleSignInClient = rememberGoogleSignInClient()

    AppCollectEffect(viewModel.effect) { effect ->
        when (effect) {
            LoginEffect.LaunchGoogleSignIn ->
                viewModel.onIntent(LoginIntent.SocialSignInFinished(googleSignInClient.signIn()))
            LoginEffect.LaunchFacebookLogin -> Unit // doc 15
            is LoginEffect.NavigateToAllSet -> onNavigateToAllSet(effect.firstName)
            // … other branches from doc 12 …
        }
    }
```

Add `onNavigateToAllSet: (firstName: String) -> Unit` to `LoginScreen`, and in `AppNavHost`:

```kotlin
                onNavigateToAllSet = { firstName -> navController.navigateAsRoot(AppRoute.AllSetScreen(firstName)) },
```

---

## 7. Signing out of Google

`FirebaseAuth.signOut()` doesn't touch Credential Manager. Without clearing it, Credential Manager may pick the same account again without asking. When you build Log out (Account, 11.1), call both:

```kotlin
// AccountScreen effect handler
AccountEffect.ClearProviderSessions -> googleSignInClient.signOut()
```

It's an Activity-side call, like `signIn`, so it's an effect, not a use-case step.

---

## 8. Strings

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

## 9. Accounts with the same email (one account per email)

The console uses "Link accounts that use the same email" (doc 02 § 7). Firebase treats **Google as the trusted provider for Gmail addresses**:

| Existing account for `amira@gmail.com` | User taps Google | Result |
|---|---|---|
| none | | new account, `isNewUser = true` → All set |
| Google | | same account → Home |
| email/password, **verified** | | Firebase signs in to the **same uid** and adds `google.com` to the providers |
| email/password, **not verified** | | Firebase may replace the unverified password with Google (Google proves the address, the unverified password doesn't). The user then signs in with Google |
| Facebook with the same email | | Google wins for a Gmail address. For a non-Gmail address you get `ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL` → toast "An account already exists with this email. Sign in using your original method." |

The `authProviders` field in `users/{uid}` is refreshed by the next sync, so Firestore always shows the current list.

---

## 10. Manual test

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

## Check

- [ ] `default_web_client_id` exists in the generated `values.xml`.
- [ ] SHA-1 and SHA-256 of your debug key are in Firebase.
- [ ] `GoogleSignInClient` catches the specific Credential Manager exceptions before the base class.
- [ ] Neither ViewModel imports `androidx.credentials` or `com.google.android.libraries.identity`.
- [ ] 02.1 now has State/Intent/Effect/ViewModel, and its content takes `(state, onIntent, toastState)`.
- [ ] New users go to All set, existing users to Home, and social users never see 02.6.
- [ ] Tests 1–7 pass.
