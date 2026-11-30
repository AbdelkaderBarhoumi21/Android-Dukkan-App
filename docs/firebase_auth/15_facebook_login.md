# 15: Facebook Login ("Continue with Facebook", 02.1 and 02.2)

**Before:** doc 02 § 5 (Meta app created, Android platform + key hash added, Facebook enabled in Firebase with App ID + App Secret, redirect URI pasted in Meta). Doc 14 done (`SocialProvider`, `SocialSignInResult`, the `LaunchFacebookLogin` effects and the ViewModel logic are already there).
**You write:** Gradle, `strings.xml` (ids), `AndroidManifest.xml`, `presentation/social/FacebookLoginLauncher.kt`, two lines in each screen.

---

## 1. How it works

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

**Facebook has no ID token in this flow.** Google sends a signed JWT that Firebase can check offline. Facebook sends an opaque **access token**, and Firebase asks Facebook's server "is this token valid for app 123…?". That's why Firebase needs the **App Secret** (doc 02).

---

## 2. Gradle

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

## 3. App ID and client token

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

## 4. `AndroidManifest.xml`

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

## 5. `FacebookLoginLauncher`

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

### Line by line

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

### What `onError` can mean

| Logcat message (from `FacebookException`) | Cause | Fix |
|---|---|---|
| "Invalid key hash. The key hash … does not match any stored key hashes" | Debug/release key hash missing in Meta | Copy the hash from the message into Meta → Android platform → Key hashes |
| "App not active" / "This app is in development mode" | The account isn't an app role/tester while the app is in Development mode | Add the account as a tester, or switch the app to Live (doc 02 § 5) |
| "CONNECTION_FAILURE" | No network | — |
| "Login attempt failed" + `invalid_scopes` | A permission that needs App Review | Use only `email`, `public_profile` |

---

## 6. Wire it into both screens

### 6.1 `AuthOptionsScreen`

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

### 6.2 `LoginScreen`

```kotlin
    val facebookLogin = rememberFacebookLoginLauncher { result ->
        viewModel.onIntent(LoginIntent.SocialSignInFinished(result))
    }
    // effect branch:
            LoginEffect.LaunchFacebookLogin -> facebookLogin()
```

**Difference from Google:** Google's `signIn()` is a `suspend` function that returns the result. Facebook's launcher returns immediately and the result comes later through the callback. Both end the same way: `SocialSignInFinished(result)`. That's why the ViewModels didn't need any Facebook-specific code.

---

## 7. Signing out of Facebook

`FirebaseAuth.signOut()` doesn't end the Facebook session. On the next "Continue with Facebook", the SDK may log in silently with the old token. When you build Log out, also call:

```kotlin
LoginManager.getInstance().logOut()
```

It's local and synchronous, so it can live in the Account screen's effect handler next to `googleSignInClient.signOut()` (doc 14 § 7).

---

## 8. Special cases

### 8.1 Users without an email

A Facebook account created with a phone number has no email, and a user can decline the `email` permission. Then:

| Where | What happens | Handled by |
|---|---|---|
| `AuthUser.email` | `null` | `email: String?` (doc 07) |
| `users/{uid}` | No `email` key | `toSyncFields` omits it (doc 09) |
| Firestore rule `emailMatchesToken()` | Would fail (no `email` in the token) | Updated rule in doc 16 |
| Order emails, password reset | Impossible without an email | Ask for it at checkout (later feature) |

### 8.2 The email already belongs to another account

With "one account per email": if `amira@yahoo.com` signed up with email/password and now taps Facebook with the same address, Firebase refuses with `ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL` (Facebook isn't a trusted email provider). Our mapper turns it into `AppFailure.Auth.AccountExistsWithDifferentCredential` → toast "An account already exists with this email. Sign in using your original method."

**Later, if you want automatic linking:** catch that failure, keep the `pendingCredential` (`FirebaseAuthUserCollisionException.updatedCredential`), let the user sign in with the original method, then call `currentUser.linkWithCredential(pendingCredential)`. It needs a new `AppException` carrying the credential and a dedicated UI step, so it's out of scope for v1.

### 8.3 `isEmailVerified` is false

Normal for Facebook. Decision D1: only `providerIds == ["password"]` needs 02.6, so Facebook users go straight to Home or All set.

---

## 9. Manual test

| # | Do | Expect |
|---|---|---|
| 1 | Phone **without** the Facebook app → Continue with Facebook | Custom Tab opens, log in, "Continue as …", back to the app → All set |
| 2 | Phone **with** the Facebook app | The Facebook app opens instead of the browser |
| 3 | Press Back on the Facebook page | Spinner stops, no toast |
| 4 | Same email as an existing email/password account (non-Gmail) | Toast "An account already exists with this email…" |
| 5 | Untick email permission ("Edit access") | Signed in. Firestore `users/{uid}` has no `email` field (after doc 16's rule) |
| 6 | A Facebook account that isn't a tester while the app is in Development | Error toast. Logcat says the app isn't live |
| 7 | Rotate while the Facebook page is open, then finish | Signed in (the result survives recreation) |

---

## Check

- [ ] `facebook_app_id`, `facebook_client_token`, `fb_login_protocol_scheme` in `strings.xml`, and no App Secret anywhere in the repo.
- [ ] Manifest: two `meta-data`, `CustomTabActivity` with the scheme, `<queries>` for `com.facebook.katana`.
- [ ] Debug key hash added in Meta (and the release one before publishing).
- [ ] The callback is unregistered in `onDispose`.
- [ ] No ViewModel imports `com.facebook.*`.
- [ ] Tests 1–7 pass.
