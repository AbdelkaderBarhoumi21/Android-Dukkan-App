# 08: Data Layer, Firebase Auth (Data Source, Mappers, Repositories)

> **Coding?** Follow [doc 18](18_build_guide_tdd.md) Part C: same code, in order, with a unit test after each file. This doc explains the why.

**You write:** `data/datasource/remote/AuthRemoteDataSource.kt`, `data/mapper/AuthUserMapper.kt`, `data/mapper/SocialCredentialMapper.kt`, `data/repository/AuthRepositoryImpl.kt` (replace the placeholder), `data/datasource/local/SessionLocalDataSource.kt`, `data/repository/SessionRepositoryImpl.kt`.
**Read first:** doc 03 (what each `FirebaseAuth` call does and throws), doc 05 § 3 (the two guards).

```
AuthRepositoryImpl ──uses──► AuthRemoteDataSource ──uses──► FirebaseAuth
       │ guardFailure            │ guardException
       │ → AppResult             │ → value or AppException
       └── AuthUserMapper / SocialCredentialMapper (FirebaseUser → AuthUser, SocialCredential → AuthCredential)
```

---

## Step 8.1: `AuthRemoteDataSource`, the only class that touches `FirebaseAuth`

`features/auth/data/datasource/remote/AuthRemoteDataSource.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.datasource.remote

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.error.guard.guardException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/**
 * Thin wrapper over FirebaseAuth: one Firebase call per method, no business rules.
 * Every method returns a value or throws [AppException] (never a Firebase exception).
 */
class AuthRemoteDataSource @Inject constructor(
    private val auth: FirebaseAuth,
) {
    /** Read from Firebase's disk cache. No network, never throws. */
    val currentUser: FirebaseUser?
        get() = auth.currentUser

    suspend fun createUser(email: String, password: String): FirebaseUser = guardException {
        auth.createUserWithEmailAndPassword(email, password).await().user
            ?: throw AppException.Auth.NoCurrentUser()
    }

    suspend fun updateDisplayName(user: FirebaseUser, displayName: String) {
        guardException {
            user.updateProfile(userProfileChangeRequest { this.displayName = displayName }).await()
        }
    }

    suspend fun signInWithEmail(email: String, password: String): FirebaseUser = guardException {
        auth.signInWithEmailAndPassword(email, password).await().user
            ?: throw AppException.Auth.NoCurrentUser()
    }

    /** Google, Facebook (and any future provider). Returns the full result for isNewUser. */
    suspend fun signInWithCredential(credential: AuthCredential): AuthResult = guardException {
        auth.signInWithCredential(credential).await()
    }

    suspend fun sendEmailVerification(languageCode: String) {
        guardException {
            val user = requireUser()
            auth.setLanguageCode(languageCode)
            user.sendEmailVerification().await()
        }
    }

    /** Asks the server for the latest user (isEmailVerified, disabled, deleted…). */
    suspend fun reloadCurrentUser(): FirebaseUser = guardException {
        requireUser().reload().await()
        requireUser()
    }

    suspend fun sendPasswordResetEmail(email: String, languageCode: String) {
        guardException {
            auth.setLanguageCode(languageCode)
            auth.sendPasswordResetEmail(email).await()
        }
    }

    fun signOut() = auth.signOut()

    private fun requireUser(): FirebaseUser = auth.currentUser ?: throw AppException.Auth.NoCurrentUser()
}
```

### Line by line

| Code | What it does | Why written this way |
|---|---|---|
| `@Inject constructor(private val auth: FirebaseAuth)` | Hilt passes the singleton from `FirebaseModule` | DIP: this class never calls `getInstance()`, so the emulator switch and tests work |
| `val currentUser get() = auth.currentUser` | A **getter**, evaluated on every read | A stored `val` would capture the user once and never see sign-in/sign-out |
| `guardException { … }` | Runs the block; any exception → `AppException` | The single `try/catch` of the data layer (doc 05 § 3.1) |
| `.await()` | Suspends until the Firebase `Task` completes, returns its result or **throws its exception** | That thrown exception is what `guardException` maps |
| `.user ?: throw AppException.Auth.NoCurrentUser()` | `AuthResult.user` is declared nullable | After a successful sign-in it's never null in practice. If it ever is, we get a clean "session expired" failure instead of a `!!` crash (doc 05 § 6 rule 2) |
| `userProfileChangeRequest { this.displayName = displayName }` | Builder DSL from `firebase-auth` | `this.` is needed because the parameter has the same name as the builder property |
| `suspend fun updateDisplayName(...) { guardException { … } }` | Block body, returns `Unit` | `Task<Void>.await()` returns `Void?`. A block body hides that Java type from callers |
| `auth.setLanguageCode(languageCode)` **before** sending | Firebase uses this language for the template ("ar", "fr", "en") | Must be set before **each** send: another call may have changed it, and it isn't saved between launches |
| `requireUser().reload().await(); requireUser()` | Reloads on the server, then reads `currentUser` **again** | The fresh data is in `auth.currentUser`. Reading it again also catches the case where reload discovered the user was deleted (then `reload()` throws first) |
| `fun signOut() = auth.signOut()` | Not `suspend`, no guard | Local only: clears the disk cache, fires auth-state listeners. Can't fail |
| `private fun requireUser()` | Throws `NoCurrentUser` when signed out | Mapped to `AppFailure.Auth.SessionExpired` → "Your session has expired. Please log in again." |

### What each method can throw (after `guardException`)

| Method | `AppException` you can get | Typical cause |
|---|---|---|
| `createUser` | `Auth.EmailAlreadyInUse`, `Auth.WeakPassword`, `Auth.PasswordRequirementsNotMet`, `Auth.InvalidEmail`, `Auth.OperationNotAllowed`, `Network.NoConnection`, `Network.TooManyRequests` | Email taken; < 6 chars (Firebase's own minimum); policy; provider disabled in console |
| `updateDisplayName` | `Network.*`, `Auth.InvalidUserToken`, `Auth.UserTokenExpired` | Rare right after sign-up |
| `signInWithEmail` | `Auth.InvalidCredential` (wrong password **or** unknown email, D8), `Auth.InvalidEmail`, `Auth.UserDisabled`, `Network.TooManyRequests` (many wrong attempts), `Network.NoConnection` | |
| `signInWithCredential` | `Auth.AccountExistsWithDifferentCredential` (Facebook, email used by another method), `Auth.InvalidCredential` (expired/forged token), `Auth.UserDisabled`, `Auth.OperationNotAllowed` (provider off), `Network.*` | Docs 14, 15 |
| `sendEmailVerification` | `Auth.NoCurrentUser`, `Network.TooManyRequests` (resend too fast), `Auth.UserDisabled`, `Auth.UserNotFound` | The 60 s cooldown on 02.6 prevents most rate limits |
| `reloadCurrentUser` | `Auth.NoCurrentUser`, `Auth.UserNotFound` / `Auth.UserDisabled` (account deleted or disabled in the console), `Auth.UserTokenExpired`, `Network.NoConnection` | |
| `sendPasswordResetEmail` | `Auth.InvalidEmail`, `Network.*`. **Not** `UserNotFound` while enumeration protection is on | |

---

## Step 8.2: `AuthUserMapper`, `FirebaseUser` → `AuthUser`

`features/auth/data/mapper/AuthUserMapper.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.mapper

import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.google.firebase.auth.FirebaseUser

/** providerData always starts with Firebase's own entry: it is not a way to sign in. */
private const val FIREBASE_PROVIDER_ID = "firebase"

fun FirebaseUser.toAuthUser(): AuthUser = AuthUser(
    uid = uid,
    // Some Facebook users have no top-level email but their provider entry does.
    email = email ?: providerData.firstNotNullOfOrNull { it.email },
    displayName = displayName?.takeIf { it.isNotBlank() },
    photoUrl = photoUrl?.toString(),
    isEmailVerified = isEmailVerified,
    providerIds = providerData
        .map { it.providerId }
        .filter { it != FIREBASE_PROVIDER_ID }
        .distinct(),
)
```

| Line | Why |
|---|---|
| Extension function, not a class | No state, no dependencies. `firebaseUser.toAuthUser()` reads like English |
| `email ?: providerData.firstNotNullOfOrNull { it.email }` | `FirebaseUser.email` can be null for Facebook while the `facebook.com` `UserInfo` has one |
| `displayName?.takeIf { it.isNotBlank() }` | Some providers return `""`. The domain treats "no name" as `null` only |
| `photoUrl?.toString()` | `photoUrl` is an `android.net.Uri`. The domain must not see Android types |
| `filter { it != "firebase" }` | `providerData[0]` is always the `"firebase"` entry. Without the filter, `needsEmailVerification` (`== listOf("password")`) would never be true |
| `.distinct()` | Defensive: one provider must appear once in `users/{uid}.authProviders` |

---

## Step 8.3: `SocialCredentialMapper`: domain token → Firebase credential (Strategy)

`features/auth/data/mapper/SocialCredentialMapper.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.mapper

import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FacebookAuthProvider
import com.google.firebase.auth.GoogleAuthProvider

/** Each provider knows how to become a Firebase credential. Adding Apple = one branch here. */
fun SocialCredential.toFirebaseCredential(): AuthCredential = when (this) {
    is SocialCredential.Google -> GoogleAuthProvider.getCredential(idToken, null)
    is SocialCredential.Facebook -> FacebookAuthProvider.getCredential(accessToken)
}
```

| Line | Why |
|---|---|
| `when (this)` with **no `else`** | `SocialCredential` is sealed: a new provider won't compile until it has a branch |
| `GoogleAuthProvider.getCredential(idToken, null)` | The second argument is a Google **access** token. Firebase only needs the **ID** token (it proves who the user is) |
| `FacebookAuthProvider.getCredential(accessToken)` | Facebook has no ID token in this flow. Firebase checks the access token with Facebook's server, using the App Secret you pasted in the console |
| Builds an object, **no network** | Nothing to guard. A bad token fails later, in `signInWithCredential` |

---

## Step 8.4: `AuthRepositoryImpl` (replace the placeholder)

`features/auth/data/repository/AuthRepositoryImpl.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.core.error.guard.guardFailure
import com.example.dukkanapp.core.error.mapper.AppFailureMapper
import com.example.dukkanapp.features.auth.data.datasource.remote.AuthRemoteDataSource
import com.example.dukkanapp.features.auth.data.mapper.toAuthUser
import com.example.dukkanapp.features.auth.data.mapper.toFirebaseCredential
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.SignInOutcome
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import javax.inject.Inject

class AuthRepositoryImpl @Inject constructor(
    private val remote: AuthRemoteDataSource,
    private val failureMapper: AppFailureMapper,
) : AuthRepository {

    override val currentUser: AuthUser?
        get() = remote.currentUser?.toAuthUser()

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
        displayName: String,
    ): AppResult<AuthUser> = failureMapper.guardFailure {
        val user = remote.createUser(email, password)
        // Decision D2: the account exists now. A missing name must not fail sign-up;
        // the result is ignored on purpose (unexpected errors are still reported by the mapper).
        failureMapper.guardFailure { remote.updateDisplayName(user, displayName) }
        user.toAuthUser()
    }

    override suspend fun signInWithEmail(email: String, password: String): AppResult<AuthUser> =
        failureMapper.guardFailure { remote.signInWithEmail(email, password).toAuthUser() }

    override suspend fun signInWithSocial(credential: SocialCredential): AppResult<SignInOutcome> =
        failureMapper.guardFailure {
            val result = remote.signInWithCredential(credential.toFirebaseCredential())
            val user = result.user ?: throw AppException.Auth.NoCurrentUser()
            SignInOutcome(
                user = user.toAuthUser(),
                isNewUser = result.additionalUserInfo?.isNewUser == true,
            )
        }

    override suspend fun sendEmailVerification(languageCode: String): EmptyResult =
        failureMapper.guardFailure { remote.sendEmailVerification(languageCode) }

    override suspend fun reloadCurrentUser(): AppResult<AuthUser> =
        failureMapper.guardFailure { remote.reloadCurrentUser().toAuthUser() }

    override suspend fun sendPasswordResetEmail(email: String, languageCode: String): EmptyResult =
        failureMapper.guardFailure { remote.sendPasswordResetEmail(email, languageCode) }

    override fun signOut() = remote.signOut()
}
```

### Line by line

| Code | Why |
|---|---|
| `failureMapper: AppFailureMapper` injected | Bound to `DefaultFailureMapper` in `ErrorModule`. In tests you pass a lambda (`AppFailureMapper { AppFailure.Unknown }`), since it's a `fun interface` |
| `failureMapper.guardFailure { … }` | `guardFailure` is an **extension on `AppFailureMapper`**, so it's called on the instance |
| One `guardFailure` per method | The repository contract: never throws (doc 05 § 3.2) |
| Inner `guardFailure` for `updateDisplayName` | Turns a failure into an ignored `AppResult.Failure` instead of an exception that would fail the whole sign-up. It still goes through `DefaultFailureMapper`, so an *unexpected* failure is reported |
| `user.toAuthUser()` **after** `updateDisplayName` | `updateProfile` updates the same `FirebaseUser` object in memory, so the mapped user already has the name |
| `result.additionalUserInfo?.isNewUser == true` | `additionalUserInfo` is nullable. `== true` turns "unknown" into `false`: worst case, an existing user doesn't see All set again |
| `override fun signOut() = remote.signOut()` | No `AppResult`: nothing can fail |

> **Why is `toAuthUser()` called inside `guardFailure`?** Mapping is code too. If a future mapper change throws (say, a `require`), the error becomes `AppFailure.Unknown` + a crash report, not a crash.

---

## Step 8.5: Remember Me storage, `SessionLocalDataSource`

`features/auth/data/datasource/local/SessionLocalDataSource.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.datasource.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.example.dukkanapp.core.error.guard.guardLocalException
import com.example.dukkanapp.core.utils.constants.AppPreferencesKeys
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** The "Keep me logged in" flag. Missing key = false: the safe default (decision D7). */
class SessionLocalDataSource @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    suspend fun isRememberMeEnabled(): Boolean = guardLocalException {
        dataStore.data.map { prefs -> prefs[AppPreferencesKeys.REMEMBER_ME] ?: false }.first()
    }

    suspend fun setRememberMe(enabled: Boolean) {
        guardLocalException {
            dataStore.edit { prefs -> prefs[AppPreferencesKeys.REMEMBER_ME] = enabled }
        }
    }

    suspend fun clear() {
        guardLocalException {
            dataStore.edit { prefs -> prefs.remove(AppPreferencesKeys.REMEMBER_ME) }
        }
    }
}
```

| Code | Why |
|---|---|
| `AppPreferencesKeys.REMEMBER_ME` | Already declared in `core/utils/constants/AppPreferencesKeys.kt`. Same DataStore file as language and onboarding |
| `guardLocalException` | Same contract as `guardException`, but uses `AppLocalExceptionMapper` (`IOException` → `Storage.Io`, `CorruptionException` → `Storage.Corrupted`) |
| `.first()` | We need the value once at start-up, not a stream |
| `prefs.remove(...)` | "Clear" means "back to default", not "store false". Same effect today, clearer intent |

---

## Step 8.6: `SessionRepositoryImpl`

`features/auth/data/repository/SessionRepositoryImpl.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.getOrNull
import com.example.dukkanapp.core.error.guard.guardFailure
import com.example.dukkanapp.core.error.mapper.AppFailureMapper
import com.example.dukkanapp.features.auth.data.datasource.local.SessionLocalDataSource
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import javax.inject.Inject

/**
 * Disk errors are rare and there's nothing useful to show the user, so they fall back to
 * the safe default (not remembered). DefaultFailureMapper still reports unexpected ones.
 */
class SessionRepositoryImpl @Inject constructor(
    private val local: SessionLocalDataSource,
    private val failureMapper: AppFailureMapper,
) : SessionRepository {

    override suspend fun setRememberMe(enabled: Boolean) {
        failureMapper.guardFailure { local.setRememberMe(enabled) }
    }

    override suspend fun isRememberMeEnabled(): Boolean =
        failureMapper.guardFailure { local.isRememberMeEnabled() }.getOrNull() ?: false

    override suspend fun clear() {
        failureMapper.guardFailure { local.clear() }
    }
}
```

**Why `?: false` and not `true` on error:** if we can't read the flag, signing the user out costs them one login. Wrongly keeping a session on a shared phone costs privacy. Choose the safe failure.

---

## Step 8.7: Compile check

Don't bind anything yet: `AuthModule` gets all four bindings in doc 09 (Step 9.7). `AuthRepositoryImpl` is already bound there today, so the project compiles once doc 09's `UserRepositoryImpl` exists. If you want to build now, temporarily comment out the use cases that need `UserRepository`.

---

## Check

- [ ] `AuthRemoteDataSource` is the only file importing `com.google.firebase.auth.FirebaseAuth` (besides `FirebaseModule`).
- [ ] Every data-source method wraps its Firebase call in `guardException`. No `!!`.
- [ ] `setLanguageCode` is called right before each email send.
- [ ] `toAuthUser()` filters the `"firebase"` provider and falls back to the provider email.
- [ ] Every `AuthRepositoryImpl` method is a single `failureMapper.guardFailure { }`.
- [ ] The placeholder `notImplemented()` is gone.
- [ ] `SessionRepositoryImpl.isRememberMeEnabled()` returns `false` on error.
