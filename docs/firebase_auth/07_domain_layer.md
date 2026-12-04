# 07: Domain Layer (Models, Repository Interfaces, Use Cases)

> **Coding?** Follow [doc 18](18_build_guide_tdd.md) Part B: same code, in order, with a unit test after each file. This doc explains the why. One difference: there, `SyncSignedInUserUseCase` and `SignOutUseCase` don't use `DeviceRepository` yet (it comes later, see doc 18 "Later").

**You write:** everything under `features/auth/domain/`.
**Rule for this whole doc:** no `android.*`, no `com.google.firebase.*` import. If the IDE suggests one, stop: something belongs in `data`.
**After this doc:** the project **won't compile** until doc 08/09 implement the new repository methods. That's expected. Write 07 → 08 → 09 in one go.

---

## Step 7.1: Models

### 7.1.1 `AuthProvider`: provider ids as constants

`domain/model/AuthProvider.kt`:

```kotlin
package com.example.dukkanapp.features.auth.domain.model

/**
 * How a user signs in. The values are the provider ids Firebase uses, kept as plain strings
 * so the domain doesn't import Firebase. Also stored in users/{uid}.authProviders.
 */
object AuthProvider {
    const val PASSWORD = "password"
    const val GOOGLE = "google.com"
    const val FACEBOOK = "facebook.com"
}
```

**Why not an `enum`:** Firebase can return ids we don't support yet (`"apple.com"`, `"phone"`). A `String` list keeps them instead of crashing on an unknown enum value.

### 7.1.2 `AuthUser` (change the existing file)

`domain/model/AuthUser.kt`. Three changes: `photUrl` typo → `photoUrl`, `email` becomes nullable, and two derived properties.

```kotlin
package com.example.dukkanapp.features.auth.domain.model

/**
 * The signed-in user as the app sees it. Built from Firebase's user by AuthUserMapper (data layer).
 */
data class AuthUser(
    val uid: String,
    /** Null for some Facebook accounts (phone-number sign-ups never shared an email). */
    val email: String?,
    val displayName: String?,
    val photoUrl: String?,
    /** Cached by Firebase. Only changes after reloadCurrentUser() or a new sign-in. */
    val isEmailVerified: Boolean,
    /** e.g. ["password"], ["google.com"], ["google.com", "password"]. See [AuthProvider]. */
    val providerIds: List<String>,
) {
    /**
     * Decision D1: only email/password-only accounts must click the link.
     * Google already verified the address; Facebook users never typed a password with it.
     */
    val needsEmailVerification: Boolean
        get() = !isEmailVerified && providerIds == listOf(AuthProvider.PASSWORD)

    /** "Amira Ben Salah" → "Amira", for "You're all set, Amira!" (02.5). Empty when unknown. */
    val firstName: String
        get() = displayName?.trim()?.substringBefore(' ').orEmpty()
}
```

| Line | Why |
|---|---|
| `email: String?` | `FirebaseUser.email` **is** nullable. Pretending it isn't means a `!!` and a crash on the first Facebook user without email |
| `needsEmailVerification` as a property of the model | The rule is business logic, so it's in the domain, and the ViewModels, start-up logic and tests all use the same rule |
| `providerIds == listOf(PASSWORD)` | A user who signed up with a password and later linked Google has `["password", "google.com"]`, and Google marks the email verified anyway |
| `firstName` | The same split was planned in `EmailVerificationViewModel` as a TODO. One place now |

After this change, fix the compile errors where `photUrl` was used (only the placeholder repository, which doc 08 replaces).

### 7.1.3 `SocialCredential`: a sealed type (Open/Closed)

`domain/model/SocialCredential.kt`:

```kotlin
package com.example.dukkanapp.features.auth.domain.model

/**
 * A token from Google or Facebook, ready to be exchanged for a Firebase session.
 * The screen obtains it (needs an Activity), the repository exchanges it (doc 08).
 *
 * Not data classes on purpose: data class toString() would print the token into logs.
 */
sealed interface SocialCredential {
    val providerId: String

    class Google(val idToken: String) : SocialCredential {
        override val providerId = AuthProvider.GOOGLE
        override fun toString() = "SocialCredential.Google(idToken=***)"
    }

    class Facebook(val accessToken: String) : SocialCredential {
        override val providerId = AuthProvider.FACEBOOK
        override fun toString() = "SocialCredential.Facebook(accessToken=***)"
    }
}
```

**Adding Apple later:** add `class Apple(val idToken: String, val rawNonce: String)` here, plus one `when` branch in the data source. `SignInWithSocialUseCase`, `AuthRepository` and the ViewModels don't change. Because the interface is `sealed`, the compiler tells you every `when` that needs the new branch.

### 7.1.4 `SignInOutcome` and `SignUpOutcome`

`domain/model/SignInOutcome.kt`:

```kotlin
package com.example.dukkanapp.features.auth.domain.model

/** [isNewUser] = this social sign-in created the account → show 02.5 All set instead of Home. */
data class SignInOutcome(
    val user: AuthUser,
    val isNewUser: Boolean,
)
```

`domain/model/SignUpOutcome.kt`:

```kotlin
package com.example.dukkanapp.features.auth.domain.model

/**
 * The account exists even when the verification email failed to send.
 * [verificationEmailSent] = false → 02.6 opens without the 60 s cooldown so the user can resend at once.
 */
data class SignUpOutcome(
    val user: AuthUser,
    val verificationEmailSent: Boolean,
)
```

**Why not fail sign-up when the email fails?** The account already exists in Firebase. "Sign up failed" would make the user try again, and the retry would answer "This email is already registered". The verification screen has a **Resend** button for this case.

### 7.1.5 `NewUserProfile`: what only sign-up knows

`domain/model/NewUserProfile.kt`:

```kotlin
package com.example.dukkanapp.features.auth.domain.model

/**
 * Fields written once, when users/{uid} is created. Sign-up fills it from the form (02.3);
 * a first Google/Facebook sign-in builds it from the provider's display name.
 */
data class NewUserProfile(
    val firstName: String?,
    val lastName: String?,
    /** "Send me deals by email" (02.3). Opt-in: false unless ticked. */
    val marketingOptIn: Boolean,
) {
    companion object {
        /** "Amira Ben Salah" → ("Amira", "Ben Salah"). "Amira" → ("Amira", null). Blank → (null, null). */
        fun fromFullName(fullName: String?, marketingOptIn: Boolean = false): NewUserProfile {
            val parts = fullName.orEmpty().trim().split(Regex("\\s+"), limit = 2)
            return NewUserProfile(
                firstName = parts.getOrNull(0)?.takeIf { it.isNotEmpty() },
                lastName = parts.getOrNull(1)?.takeIf { it.isNotEmpty() },
                marketingOptIn = marketingOptIn,
            )
        }
    }
}
```

| Line | Why |
|---|---|
| `split(Regex("\\s+"), limit = 2)` | Splits on any run of spaces, at most into 2 parts: Tunisian surnames like "Ben Salah" stay whole |
| `takeIf { it.isNotEmpty() }` | `"".split(...)` returns `[""]`. We want `null`, not an empty first name in Firestore |
| `companion object` factory | A named constructor ("Factory Method") is clearer than putting parsing in the ViewModel |

`SessionState.kt` stays as it is.

---

## Step 7.2: Repository interfaces

### 7.2.1 `AuthRepository` (replace the file)

```kotlin
package com.example.dukkanapp.features.auth.domain.repository

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.SignInOutcome
import com.example.dukkanapp.features.auth.domain.model.SocialCredential

/** Identity only (Firebase Auth). The profile document is UserRepository's job. Never throws. */
interface AuthRepository {
    /** Cached on disk by Firebase: no network call, safe at app start. null = signed out. */
    val currentUser: AuthUser?

    /** Creates the account and sets its display name (best effort). The user is signed in afterwards. */
    suspend fun signUpWithEmail(email: String, password: String, displayName: String): AppResult<AuthUser>

    suspend fun signInWithEmail(email: String, password: String): AppResult<AuthUser>

    /** Exchanges a Google/Facebook token for a Firebase session. Creates the account on first use. */
    suspend fun signInWithSocial(credential: SocialCredential): AppResult<SignInOutcome>

    /** [languageCode] picks the language of Firebase's email template ("ar", "fr", "en"). */
    suspend fun sendEmailVerification(languageCode: String): EmptyResult

    /** Fetches the user from the server: the cached isEmailVerified never changes on its own. */
    suspend fun reloadCurrentUser(): AppResult<AuthUser>

    /** Succeeds for unknown emails too (email enumeration protection, decision D8). */
    suspend fun sendPasswordResetEmail(email: String, languageCode: String): EmptyResult

    /** Local only, instant, can't fail. Does not sign out of Google/Facebook (docs 14, 15). */
    fun signOut()
}
```

### 7.2.2 `UserRepository` (replace the file)

```kotlin
package com.example.dukkanapp.features.auth.domain.repository

import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile

/** The users/{uid} document. */
interface UserRepository {
    /**
     * Missing document → create it (createdAt, names, opt-in from [newProfile], or from the
     * display name when [newProfile] is null). Existing document → refresh only what Auth owns:
     * email, authProviders, languageCode, lastLoginAt, updatedAt. Never displayName / names /
     * photoUrl: the user may have edited them in Edit profile (11.2).
     * Safe to call on every sign-in (decision D3).
     */
    suspend fun createOrSyncProfile(
        user: AuthUser,
        languageCode: String,
        newProfile: NewUserProfile?,
    ): EmptyResult
}
```

### 7.2.3 `DeviceRepository`: unchanged

Keep the existing file (`registerCurrentDevice(uid, languageCode)`, `unregisterCurrentDevice(uid)`).

### 7.2.4 `SessionRepository` (fix the name)

`SetRememberMe` starts with a capital letter, which breaks Kotlin naming conventions (functions are `camelCase`):

```kotlin
package com.example.dukkanapp.features.auth.domain.repository

/**
 * Local session policy (decision D7). Firebase keeps the session on disk; this decides
 * whether WE keep it on the next fresh launch.
 */
interface SessionRepository {
    suspend fun setRememberMe(enabled: Boolean)
    suspend fun isRememberMeEnabled(): Boolean
    suspend fun clear()
}
```

> **Why no `AppResult` here?** DataStore failures (disk full) are rare and there's nothing useful to show. The implementation (doc 08) catches them and falls back to safe defaults. Interface Segregation: callers get a simple API.

---

## Step 7.3: Use cases

All use cases go in `domain/usecase/`. Each has an `@Inject constructor`, so Hilt builds them without a module. Where the shape fits (`suspend`, one parameter, returns `AppResult`), they implement `core.usecase.UseCase<P, R>`.

### 7.3.1 `SyncSignedInUserUseCase`: the shared best-effort step (Facade)

Every successful sign-in or sign-up ends with "make sure `users/{uid}` and this device's document exist". One class, used by four use cases.

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.features.auth.domain.repository.DeviceRepository
import com.example.dukkanapp.features.auth.domain.repository.UserRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Best effort (decision D2): never fails the sign-in that called it and never waits more than
 * [TIMEOUT_MS]. Unexpected failures are already reported by DefaultFailureMapper; network
 * failures heal on the next sign-in, because this runs on every one.
 */
class SyncSignedInUserUseCase @Inject constructor(
    private val userRepository: UserRepository,
    private val deviceRepository: DeviceRepository,
    private val languageRepository: LanguageRepository,
) {
    suspend operator fun invoke(user: AuthUser, newProfile: NewUserProfile? = null) {
        val languageCode = languageRepository.selectedLanguageCode.first()
        withTimeoutOrNull(TIMEOUT_MS) {
            coroutineScope {
                val profile = async { userRepository.createOrSyncProfile(user, languageCode, newProfile) }
                val device = async { deviceRepository.registerCurrentDevice(user.uid, languageCode) }
                profile.await()
                device.await()
            }
        }
        // Results ignored on purpose: see the class comment.
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
```

Line by line:

| Code | What it does | Why |
|---|---|---|
| `languageRepository.selectedLanguageCode.first()` | Reads the current app language once ("ar"/"fr"/"en") | `users/{uid}.languageCode` lets the server send pushes and emails in the right language. Depending on another feature's **domain** interface is fine (DIP) |
| `withTimeoutOrNull(5_000)` | Runs the block, cancels it after 5 s and returns `null` | A Firestore write's `Task` only completes when the **server** confirms. Offline, that's never (doc 04 § 6). The user must not wait on a spinner for a background sync |
| What happens to the write on timeout? | The `await()` is cancelled, **the write isn't**: it stays in Firestore's local queue and is sent when the network returns | The best of both: no waiting, no lost write (except transactions, which need the network: they retry on the next sign-in) |
| `coroutineScope { async … async … }` | Profile and device writes run **in parallel** | Two independent network calls: total time ≈ the slower one, not the sum |
| `coroutineScope` | If one `async` *throws*, the other is cancelled | Repositories never throw (they return `AppResult`), so in practice both always finish |

### 7.3.2 `SignUpWithEmailUseCase` (Facade over 5 steps)

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.map
import com.example.dukkanapp.core.usecase.UseCase
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.features.auth.domain.model.SignUpOutcome
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** 02.3 "Create account": account → name → verification email → Remember Me → profile. */
class SignUpWithEmailUseCase @Inject constructor(
    private val authRepository: AuthRepository,
    private val sessionRepository: SessionRepository,
    private val languageRepository: LanguageRepository,
    private val syncSignedInUser: SyncSignedInUserUseCase,
) : UseCase<SignUpWithEmailUseCase.Params, SignUpOutcome> {

    data class Params(
        val fullName: String,
        val email: String,
        val password: String,
        val marketingOptIn: Boolean,
    ) {
        override fun toString() = "Params(fullName=$fullName, email=$email, password=***)"
    }

    override suspend fun invoke(params: Params): AppResult<SignUpOutcome> {
        val languageCode = languageRepository.selectedLanguageCode.first()

        return authRepository
            .signUpWithEmail(params.email, params.password, displayName = params.fullName)
            .map { user ->
                // The account exists from here on: nothing below may turn this into a failure.
                val emailSent = authRepository.sendEmailVerification(languageCode) is AppResult.Success
                // A new account stays signed in: 02.3 has no "Keep me logged in" box.
                sessionRepository.setRememberMe(true)
                syncSignedInUser(
                    user = user,
                    newProfile = NewUserProfile.fromFullName(params.fullName, params.marketingOptIn),
                )
                SignUpOutcome(user = user, verificationEmailSent = emailSent)
            }
    }
}
```

| Code | Why |
|---|---|
| `override fun toString()` hiding the password | `Params` is a data class. If anyone logs it (`Log.d("signUp", "$params")`), the password would land in Logcat |
| `.map { user -> … }` | Runs only on success. On failure (`EmailAlreadyInUse`, `NoConnection`…), the failure passes through untouched to the ViewModel |
| Calling `suspend` functions inside `map { }` | Allowed: `map` is `inline`, so its lambda is pasted into this `suspend` function |
| `is AppResult.Success` | Turns "did the email go out?" into a `Boolean` for `SignUpOutcome` |
| Order: email **before** sync | The email is what the user waits for on the next screen; the sync can take up to 5 s and isn't visible |

### 7.3.3 `SignInWithEmailUseCase`

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.onSuccess
import com.example.dukkanapp.core.usecase.UseCase
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import javax.inject.Inject

/** 02.2 "Log in". The caller checks [AuthUser.needsEmailVerification] to pick Home or 02.6. */
class SignInWithEmailUseCase @Inject constructor(
    private val authRepository: AuthRepository,
    private val sessionRepository: SessionRepository,
    private val syncSignedInUser: SyncSignedInUserUseCase,
) : UseCase<SignInWithEmailUseCase.Params, AuthUser> {

    data class Params(val email: String, val password: String, val rememberMe: Boolean) {
        override fun toString() = "Params(email=$email, password=***, rememberMe=$rememberMe)"
    }

    override suspend fun invoke(params: Params): AppResult<AuthUser> =
        authRepository.signInWithEmail(params.email, params.password)
            .onSuccess { user ->
                sessionRepository.setRememberMe(params.rememberMe)
                syncSignedInUser(user)
            }
}
```

**Why `rememberMe` is saved only on success:** a failed login must not change the stored preference of the person who *is* signed in on this phone.

### 7.3.4 `SignInWithSocialUseCase` (Google **and** Facebook)

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.onSuccess
import com.example.dukkanapp.core.usecase.UseCase
import com.example.dukkanapp.features.auth.domain.model.SignInOutcome
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import javax.inject.Inject

/** "Continue with Google / Facebook" on 02.1 and 02.2. One use case for every provider (OCP). */
class SignInWithSocialUseCase @Inject constructor(
    private val authRepository: AuthRepository,
    private val sessionRepository: SessionRepository,
    private val syncSignedInUser: SyncSignedInUserUseCase,
) : UseCase<SignInWithSocialUseCase.Params, SignInOutcome> {

    /** [rememberMe]: 02.1 has no checkbox (true); 02.2 passes its "Keep me logged in" value. */
    data class Params(val credential: SocialCredential, val rememberMe: Boolean = true)

    override suspend fun invoke(params: Params): AppResult<SignInOutcome> =
        authRepository.signInWithSocial(params.credential)
            .onSuccess { outcome ->
                sessionRepository.setRememberMe(params.rememberMe)
                // newProfile = null: the repository builds names from the provider's display name.
                syncSignedInUser(outcome.user)
            }
}
```

`Params` can stay a normal data class: `SocialCredential` already hides its token in `toString()`.

### 7.3.5 Email verification use cases

`SendEmailVerificationUseCase.kt`:

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.core.usecase.NoParams
import com.example.dukkanapp.core.usecase.UseCase
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** "Resend link" on 02.6 / 02.7, in the app's current language. */
class SendEmailVerificationUseCase @Inject constructor(
    private val authRepository: AuthRepository,
    private val languageRepository: LanguageRepository,
) : UseCase<NoParams, Unit> {
    override suspend fun invoke(params: NoParams): EmptyResult =
        authRepository.sendEmailVerification(languageRepository.selectedLanguageCode.first())
}
```

`CheckEmailVerificationUseCase.kt`:

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.usecase.NoParams
import com.example.dukkanapp.core.usecase.UseCase
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import javax.inject.Inject

/**
 * "I've verified" and every ON_RESUME of 02.6. Returns the fresh user: the caller reads
 * isEmailVerified (navigate or show 02.7) and firstName (02.5 greeting).
 */
class CheckEmailVerificationUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) : UseCase<NoParams, AuthUser> {
    override suspend fun invoke(params: NoParams): AppResult<AuthUser> = authRepository.reloadCurrentUser()
}
```

> **Why a use case that only forwards one call?** The ViewModel depends on *actions*, not on a whole repository (Interface Segregation), and when a rule is added later (e.g. "after verification, sync the profile again"), it goes here without touching the ViewModel.

### 7.3.6 `SendPasswordResetEmailUseCase`

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.core.usecase.UseCase
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** 02.4 "Send reset link" and "Resend". [params] = the trimmed email. */
class SendPasswordResetEmailUseCase @Inject constructor(
    private val authRepository: AuthRepository,
    private val languageRepository: LanguageRepository,
) : UseCase<String, Unit> {
    override suspend fun invoke(params: String): EmptyResult =
        authRepository.sendPasswordResetEmail(
            email = params,
            languageCode = languageRepository.selectedLanguageCode.first(),
        )
}
```

### 7.3.7 Session use cases

`GetCurrentUserUseCase.kt`:

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import javax.inject.Inject

/** Synchronous, cached by Firebase on disk. null = signed out. */
class GetCurrentUserUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    operator fun invoke(): AuthUser? = authRepository.currentUser
}
```

`GetSessionStateUseCase.kt`:

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.features.auth.domain.model.SessionState
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import javax.inject.Inject

/** Where does this user belong right now? Used by app start (doc 12). */
class GetSessionStateUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    operator fun invoke(): SessionState {
        val user = authRepository.currentUser ?: return SessionState.SignedOut
        return if (user.needsEmailVerification) SessionState.EmailNotVerified else SessionState.SignedIn
    }
}
```

`SignOutUseCase.kt`:

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.DeviceRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Signing out always succeeds for the user. The device document is removed first, because
 * after signOut() the security rules no longer let us delete it.
 */
class SignOutUseCase @Inject constructor(
    private val authRepository: AuthRepository,
    private val deviceRepository: DeviceRepository,
    private val sessionRepository: SessionRepository,
) {
    suspend operator fun invoke() {
        authRepository.currentUser?.let { user ->
            withTimeoutOrNull(DEVICE_TIMEOUT_MS) { deviceRepository.unregisterCurrentDevice(user.uid) }
        }
        authRepository.signOut()
        sessionRepository.clear()
    }

    private companion object {
        const val DEVICE_TIMEOUT_MS = 3_000L
    }
}
```

| Order | Why |
|---|---|
| 1. delete the device doc | Rules say `allow delete: if isOwner(userId)`. After `signOut()`, `request.auth` is `null` → `PERMISSION_DENIED` |
| 2. `signOut()` | Instant and local, it can't fail |
| 3. `clear()` Remember Me | The next person on this phone starts from the default |
| Timeout 3 s | Offline, the delete is queued and sent later (it was issued while signed in, so it carries the old token) |

---

## Step 7.4: Update the contract in doc 00

`SignUpOutcome` was added in this doc. The full list is in [00 § 5](00_README.md#5-the-class-contract-names-used-in-every-doc).

---

## Check

- [ ] No file under `domain/` imports `android.*` or `com.google.firebase.*`.
- [ ] `AuthUser.photoUrl` (typo fixed), `email: String?`, `needsEmailVerification`, `firstName`.
- [ ] `SocialCredential`, `SignInOutcome`, `SignUpOutcome`, `NewUserProfile`, `AuthProvider` exist.
- [ ] `SessionRepository.setRememberMe` is camelCase.
- [ ] 10 use cases in `domain/usecase/`, each with `@Inject constructor`.
- [ ] Every `Params` holding a password overrides `toString()`.
- [ ] You can explain why `withTimeoutOrNull` doesn't lose the Firestore write.
