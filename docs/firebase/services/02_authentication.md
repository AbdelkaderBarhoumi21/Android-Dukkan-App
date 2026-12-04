# 02: Firebase Authentication

**You write no project code in this doc.** You learn every Firebase Auth class and method the auth screens use: what it does on the server, what it returns, and **every exception it can throw**. You also see where each exception lands in our error pipeline (`AppFirebaseExceptionMapper` → `AppException` → `DefaultFailureMapper` → `AppFailure` → toast).

Snippets use the BoM 34 style (no `-ktx` modules):

```kotlin
import com.google.firebase.Firebase
import com.google.firebase.auth.auth              // Firebase.auth
import kotlinx.coroutines.tasks.await             // Task<T>.await()
```

---

## Why

- Firebase Auth throws **a lot** of different exceptions. If you don't know them, you either crash or show "Something went wrong" for things the user could fix ("This email is already registered").
- Some values are **cached** (`isEmailVerified`, `currentUser`). If you don't know which ones, you will build a verify screen that never updates.
- Some calls are **local only** (`signOut()`, `currentUser`) and some go to Google's servers. That decides whether they can fail and whether you need `await()`.

---

## Start here: the simple version

Read this first. The sections after it give the full detail. If something below is unclear later, come back to this part.

### A. Two places where code runs

```
   YOUR PHONE                              GOOGLE'S SERVER
 ┌───────────────┐      internet       ┌──────────────────┐
 │ App           │ ─────────────────►  │ List of accounts │
 │ Saved copy of │ ◄─────────────────  │ Passwords        │
 │ the user      │                     │ The real data    │
 └───────────────┘                     └──────────────────┘
```

| | **Local call (on the phone)** | **Server call (Google's server)** |
|---|---|---|
| Examples | `auth.currentUser`, `auth.signOut()` | `signInWithEmailAndPassword`, `sendPasswordResetEmail`, `reload()` |
| What it does | Reads or deletes the **saved copy** on the phone | Sends a request over the internet and waits for the answer |
| Speed | Instant | Takes a moment |
| Needs internet | No | **Yes** |
| Can it fail | No | **Yes** (no internet, wrong password, disabled account) |
| Needs `await()` | No | **Yes** |

**Simple rule:** when Firebase talks to the server, handle errors and use `await()`.

`await()` means "pause this function until the server answers, but keep the screen smooth".

### B. The main objects, in one line each

| Object | Simple meaning | Holds |
|---|---|---|
| `FirebaseAuth` | The **one door** to everything about login. One per app | The saved user and tokens (a private file on the phone), and the email language |
| `FirebaseUser` | A **saved copy** of the signed-in account | `uid`, `email`, `displayName`, `isEmailVerified`, `providerData` |
| `AuthResult` | What a sign-in **gives back** | The `user`, and `isNewUser` (was the account just created?) |
| `AuthCredential` | A Google or Facebook token **wrapped for Firebase** | Nothing is sent until you call `signInWithCredential` |

**You never create `FirebaseAuth` yourself.** `FirebaseModule` provides it, and only `AuthRemoteDataSource` uses it.

### C. Four things to remember about `FirebaseUser`

1. **`email` can be `null`** (some Facebook users). So our `AuthUser.email` is `String?`.
2. **`isEmailVerified` is a saved copy.** It changes only after `reload()`. See § E.
3. **`photoUrl` is a `Uri`.** We convert it to text before the domain sees it.
4. **`providerData` starts with `"firebase"`.** We remove it, so a user with email only has `["password"]`.

### D. Which method for which screen

| Screen | Method | What happens |
|---|---|---|
| Sign up | `createUserWithEmailAndPassword` | The server creates the account and signs the user in |
| Sign up | `updateProfile` | Saves the user's name |
| Sign up, Resend | `sendEmailVerification` | Sends the verify link |
| Verify email | `reload()` | Asks the server for the latest copy of the user |
| Log in | `signInWithEmailAndPassword` | The server checks the password |
| Google, Facebook | `signInWithCredential` | The server checks the token. `isNewUser` decides: All set or Home |
| Forgot password | `sendPasswordResetEmail` | Sends a reset link. The app isn't involved after that |

### E. How email verification works

```
App sends the email
        ↓
User taps the link in their mail app
        ↓
A Firebase web page marks the account as verified ON THE SERVER
        ↓
User comes back to the app
        ↓
App calls reload()  →  the phone gets the new "verified" status
```

Nothing tells the phone about the change. That's why the app calls `reload()` when the user returns, and why a verify screen built without it would stay stuck forever.

### F. Errors, in simple words

**Example:** the user signs up with an email that already exists.

```
Firebase throws: FirebaseAuthUserCollisionException (code ERROR_EMAIL_ALREADY_IN_USE)
        ↓  AppFirebaseExceptionMapper → DefaultFailureMapper
Our app shows:   "This email is already registered"
```

If you don't handle errors, you get one of three results:

| What you do | What the user sees |
|---|---|
| Nothing | The app **crashes** |
| Handle it badly | "Something went wrong" (the user can't fix it) |
| Handle it well | A clear message they can act on |

The common cases:

| Situation | Toast |
|---|---|
| Email already registered | "This email is already registered" |
| Wrong password **or** unknown email | "Incorrect email or password" |
| No internet | "No internet connection…" |
| Too many tries | "Too many attempts…" |
| Account disabled | "This account has been disabled…" |
| Setup mistake (e.g. provider off in the console) | "Something went wrong" (we also report it to the team) |

Wrong password and unknown email show the **same** message on purpose. Otherwise an attacker could test which emails have accounts.

### G. Tokens, in simple words

- **ID token:** like a day pass. It lasts 1 hour, and Firebase sends it with every request.
- **Refresh token:** like a membership card. It gets a new pass when the old one expires.

After a password reset, every device's membership card is cancelled, so other phones get logged out.

### H. One account per email

| Situation | Result |
|---|---|
| Email account, then **Google** with the same Gmail | Works. Google is trusted for Gmail |
| Email account, then **Facebook** with the same email | Refused: "Sign in using your original method" |
| Facebook user without an email | No conflict is possible |

### How it works, step by step: Amira logs in with email

**Everyday picture:** a gym. At the desk, you show your ID once. The desk gives you a **day pass** (ID token) and keeps your **membership card** on file (refresh token). After that, you just show the pass at each door.

```text
Amira types her email + password, taps "Log in"
   ↓
LoginViewModel checks the fields, shows the spinner          (phone only)
   ↓
SignInWithEmailUseCase → AuthRepositoryImpl → AuthRemoteDataSource
   ↓
auth.signInWithEmailAndPassword(email, password).await()     (server call)
   ↓  HTTPS
Google's server checks the password
   ├─ correct → ID token (1 hour) + refresh token
   │     ↓
   │   the SDK saves them on the phone → auth.currentUser = Amira
   │     ↓
   │   FirebaseUser → our AuthUser → Home (or Verify email)
   │
   └─ wrong → FirebaseAuthInvalidCredentialsException (ERROR_INVALID_CREDENTIAL)
         ↓  AppFirebaseExceptionMapper → DefaultFailureMapper
       toast: "Incorrect email or password"
```

1. Amira types her email and password and taps **Log in**. The ViewModel checks the fields and shows a spinner. Nothing has gone to Google yet.
2. The request goes down the layers to `AuthRemoteDataSource`. It is the only class that knows Firebase Auth.
3. It calls `signInWithEmailAndPassword`. This is a **server call**, so it uses `await()`: the coroutine waits, and the screen stays smooth.
4. Google's server checks the password. **If it is correct**, two tokens come back (§ G). The SDK saves them in a private file on the phone. From now on, `auth.currentUser` is Amira, even after a restart.
5. The `FirebaseUser` becomes our `AuthUser`. The app opens Home. If `isEmailVerified` is `false`, it opens Verify email instead: Firebase lets an unverified user sign in, and our app decides what to do.
6. **If the password is wrong**, Firebase throws an exception. Our pipeline turns it into "Incorrect email or password" (§ F).
7. After that, Firestore, Storage and Functions send the ID token with every request by themselves. When it expires after 1 hour, the refresh token gets a new one. Amira does nothing.

### I. What to remember

1. `FirebaseAuth` is the door, and there's one of it.
2. `currentUser` and `signOut` are instant and local.
3. Everything that talks to the server can fail, so handle errors.
4. `isEmailVerified` is a saved copy: call `reload()` to refresh it.
5. Every Firebase error becomes a friendly message through our pipeline.

---

## 1. The objects at a glance

| Class | What it is | You get it from |
|---|---|---|
| `FirebaseAuth` | The entry point. One per `FirebaseApp`. Holds the signed-in user and talks to the Auth server | `Firebase.auth` (injected by `FirebaseModule`) |
| `FirebaseUser` | The signed-in account: uid, email, name, providers, verified flag | `auth.currentUser`, `authResult.user` |
| `AuthResult` | What every sign-in / sign-up call returns: the user + extra info (is this a new account?) | `createUserWithEmailAndPassword(...).await()` etc. |
| `AdditionalUserInfo` | `isNewUser`, `providerId`, raw provider `profile` | `authResult.additionalUserInfo` |
| `AuthCredential` | "Proof" from a provider (Google ID token, Facebook access token, email+password) | `GoogleAuthProvider.getCredential(...)` etc. |
| `UserInfo` | One provider linked to the user (`password`, `google.com`, …) | `user.providerData` |
| `FirebaseUserMetadata` | Creation time and last sign-in time | `user.metadata` |
| `FirebaseAuthException` | Base class of every Auth error. Has `errorCode` | thrown by `await()` |

---

## 2. `FirebaseAuth`: the instance

```kotlin
val auth: FirebaseAuth = Firebase.auth
```

| Line part | Meaning |
|---|---|
| `Firebase` | A Kotlin object that stands for "the default `FirebaseApp`" (the one built from `google-services.json`). See doc 01 |
| `.auth` | Extension property. Returns `FirebaseAuth.getInstance(FirebaseApp.getInstance())`. **Same object every time**: the instance is created once per app and then reused |

We never write this in a ViewModel. `FirebaseModule` provides it once as a `@Singleton`, and only `AuthRemoteDataSource` receives it (auth doc 02 Part D).

### 2.1 What the instance holds

| Inside `FirebaseAuth` | Where it lives | Effect |
|---|---|---|
| The current user (uid, email, providers, tokens) | A **private file on the device** (Firebase's own SharedPreferences), written after every sign-in | After a restart, `currentUser` is already non-null. No network needed |
| The **ID token** (1 hour) and **refresh token** (long-lived) | Same file | Firestore and other Firebase SDKs ask Auth for a fresh ID token automatically. You never handle tokens yourself |
| A background token refresher | Memory | Refreshes the ID token before it expires, while the app runs |
| `languageCode` | Memory only | Language of the emails Firebase sends (verify, reset) |

### 2.2 `currentUser`

```kotlin
val user: FirebaseUser? = auth.currentUser
```

- **Synchronous.** No `suspend`, no network. It reads the cached user.
- `null` means **signed out**. Non-null means a session exists on this phone.
- Safe at app start (`ResolveStartDestinationUseCase` already relies on it).
- **It can be stale.** If an admin deleted or disabled the account on the server, `currentUser` is still non-null until something calls the server (`reload()`, a token refresh, a Firestore call that fails with `UNAUTHENTICATED`).

### 2.3 Language of the emails

```kotlin
auth.setLanguageCode("fr")   // emails in French
auth.useAppLanguage()        // emails in the phone's language (device locale)
val code: String? = auth.languageCode
```

| Call | When to use |
|---|---|
| `setLanguageCode(code)` | **Ours.** The user picked a language in 01.2 (it can differ from the phone's). We call it right before `sendEmailVerification` and `sendPasswordResetEmail` with the code from `LanguageRepository` |
| `useAppLanguage()` | Only if you want the phone's language. Not our case |

Firebase has translated templates for `ar`, `fr` and `en`. The **custom text** you type in the console (auth doc 01 Part A) is per language: if you only customize English, French users get Firebase's default French text.

### 2.4 Listening to sign-in / sign-out

Two listener types:

| Listener | Fires when |
|---|---|
| `AuthStateListener` | Registered (once, right away), **signed in**, **signed out** |
| `IdTokenListener` | Same as above, **plus** every time the ID token changes (refresh, custom claims changed) |

Wrapping it in a `Flow` (we don't need it on the auth screens, but you will for Home/Account later):

```kotlin
fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}
```

| Line | Why |
|---|---|
| `callbackFlow { }` | Builds a `Flow` from a callback API. The block runs when someone starts collecting |
| `AuthStateListener { firebaseAuth -> … }` | Firebase calls it on the **main thread** |
| `trySend(firebaseAuth.currentUser)` | Pushes the value into the flow. `trySend` never suspends, which is what a callback needs |
| `addAuthStateListener(listener)` | Registers it. Firebase calls it **once immediately** with the current state, so the collector gets a first value |
| `awaitClose { removeAuthStateListener(listener) }` | Keeps the flow open until the collector stops (screen gone, scope cancelled), then unregisters. **Without `awaitClose`, `callbackFlow` throws `IllegalStateException`**, and without the `remove` you leak the listener |

### 2.5 `signOut()`

```kotlin
auth.signOut()
```

- **Synchronous and local.** It deletes the cached user and tokens on this phone. No network, **never throws**, works offline.
- It does **not** revoke anything on the server. Old ID tokens stay valid until they expire (≤ 1 hour).
- It does **not** sign out of Google or Facebook. Next time, Google may auto-pick the same account. To forget those too: `CredentialManager.clearCredentialState(...)` (auth doc 03 Part E) and `LoginManager.getInstance().logOut()` (auth doc 03 Part F).
- Anything listening to Firestore with rules that need `request.auth` receives **`PERMISSION_DENIED`** right after sign-out (doc 03 § 8). Stop listeners first.

---

## 3. `FirebaseUser`: the account

| Property | Type | Notes |
|---|---|---|
| `uid` | `String` | Unique, permanent id. Our Firestore doc id: `users/{uid}`. Never changes, even if the email changes |
| `email` | `String?` | **Nullable.** Facebook accounts can have no email (signed up to Facebook with a phone number, or the user refused the `email` permission). Our `AuthUser.email` becomes `String?` in auth doc 02 Part C |
| `displayName` | `String?` | Email sign-up: `null` until we call `updateProfile` (auth doc 03 Part A). Google/Facebook: filled from the provider |
| `photoUrl` | `Uri?` | A `android.net.Uri`, not a `String`. The mapper converts with `toString()` |
| `phoneNumber` | `String?` | Only for phone auth. Not used |
| `isEmailVerified` | `Boolean` | **Cached.** Only changes after `reload()` or a new sign-in. Google accounts: `true`. Facebook: often `false` (see decision D1 in 00) |
| `isAnonymous` | `Boolean` | `true` only for `signInAnonymously()`. We don't allow guests (00 § 4) |
| `providerId` | `String` | Always `"firebase"` for the user object itself |
| `providerData` | `List<UserInfo>` | One entry per sign-in method linked to the account. **The first entry is `"firebase"`**, then the real providers |
| `metadata` | `FirebaseUserMetadata?` | `creationTimestamp` and `lastSignInTimestamp`, both `Long` milliseconds |
| `tenantId` | `String?` | Multi-tenancy (Identity Platform). Always `null` for us |

### 3.1 Provider ids

```kotlin
val providers: List<String> = user.providerData
    .map { it.providerId }
    .filter { it != "firebase" }
```

| `providerId` | Meaning | Constant |
|---|---|---|
| `"password"` | Email + password | `EmailAuthProvider.PROVIDER_ID` |
| `"google.com"` | Google | `GoogleAuthProvider.PROVIDER_ID` |
| `"facebook.com"` | Facebook | `FacebookAuthProvider.PROVIDER_ID` |
| `"firebase"` | Not a provider, the user object itself | filter it out |

**Why we filter `"firebase"`:** `users/{uid}.authProviders` must say how the customer signs in. `["firebase", "password"]` would be noise. Decision D1 also needs the clean list: "needs email verification" = `providers == ["password"] && !isEmailVerified`.

### 3.2 `getIdToken(forceRefresh)`

```kotlin
val result: GetTokenResult = user.getIdToken(false).await()
val jwt: String? = result.token
val claims: Map<String, Any> = result.claims
```

- `false` = use the cached token if it has more than ~5 minutes left. `true` = always ask the server (needed after custom claims change).
- We don't call it on the auth screens. Firestore calls it internally. You will use it for the Team app's `role` claim.
- Fails with `FirebaseAuthInvalidUserException` (`ERROR_USER_DISABLED`, `ERROR_USER_NOT_FOUND`, `ERROR_USER_TOKEN_EXPIRED`) when the account is gone or the session was revoked.

---

## 4. `AuthResult` and `AdditionalUserInfo`

Every sign-up and sign-in call returns `Task<AuthResult>`:

```kotlin
val result: AuthResult = auth.signInWithCredential(credential).await()
val user: FirebaseUser? = result.user                    // never null on success in practice
val isNew: Boolean = result.additionalUserInfo?.isNewUser ?: false
val provider: String? = result.additionalUserInfo?.providerId   // "google.com"
val profile: Map<String, Any>? = result.additionalUserInfo?.profile // raw Google/Facebook profile
val credential: AuthCredential? = result.credential      // the provider credential, when available
```

| Field | We use it for |
|---|---|
| `user` | Mapped to `AuthUser`. Declared nullable by the SDK. Our data source treats `null` as `AppException.Auth.NoCurrentUser` |
| `additionalUserInfo.isNewUser` | **Social sign-in only:** `true` → the account was just created → go to 02.5 All set. `false` → Home. (Email sign-up is always new) |
| `additionalUserInfo.profile` | Not used. It is the raw JSON the provider sent (`given_name`, `picture`, …) |

---

## 5. `AuthCredential` and the providers

An `AuthCredential` is "what the provider gave you, in the form Firebase accepts".

```kotlin
val emailCred: AuthCredential = EmailAuthProvider.getCredential(email, password)
val googleCred: AuthCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
val facebookCred: AuthCredential = FacebookAuthProvider.getCredential(facebookAccessToken)
```

| Call | Arguments |
|---|---|
| `EmailAuthProvider.getCredential(email, password)` | Only needed for re-authentication / linking. Normal email sign-in uses `signInWithEmailAndPassword` |
| `GoogleAuthProvider.getCredential(idToken, accessToken)` | `idToken` = the JWT from Credential Manager (`GoogleIdTokenCredential.idToken`, auth doc 03 Part E). `accessToken` = `null` (we don't call Google APIs) |
| `FacebookAuthProvider.getCredential(accessToken)` | `AccessToken.token` from the Facebook SDK (auth doc 03 Part F) |

Creating a credential **does nothing on the network** and never fails. Firebase checks it only in `signInWithCredential`.

---

## 6. Every method we call

How to read each section: **signature → what the server does → return → exceptions (code, class, when) → where it lands in our app.**

### 6.1 `createUserWithEmailAndPassword` (02.3 Sign up)

```kotlin
val result: AuthResult = auth.createUserWithEmailAndPassword(email, password).await()
```

- **Server:** creates the account, signs it in, returns tokens. The new user is **already signed in** when `await()` returns. `isEmailVerified = false`, `displayName = null`.
- **Return:** `AuthResult` (`additionalUserInfo.isNewUser == true`).

| Error code | Class | When | Our `AppException` |
|---|---|---|---|
| `ERROR_EMAIL_ALREADY_IN_USE` | `FirebaseAuthUserCollisionException` | Another account (any provider) has this email | `Auth.EmailAlreadyInUse` |
| `ERROR_WEAK_PASSWORD` | `FirebaseAuthWeakPasswordException` (`.reason` = text from the server) | Under 6 characters (Firebase's own minimum). Our validator requires 8, so you rarely see it | `Auth.WeakPassword` (matched by **class**) |
| `ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS` | `FirebaseAuthInvalidCredentialsException` | The **password policy** in the console (auth doc 01 Part A) is stricter than our validator | ⚠ **gap**: not mapped today → `Unexpected` |
| `ERROR_INVALID_EMAIL` | `FirebaseAuthInvalidCredentialsException` | Malformed address that slipped past our regex | `Auth.InvalidEmail` |
| `ERROR_OPERATION_NOT_ALLOWED` | `FirebaseAuthException` | Email/Password provider disabled in the console | `Auth.OperationNotAllowed` → `Unknown` (a config bug, reported) |
| — | `FirebaseNetworkException` | No internet, timeout | `Network.NoConnection` |
| `ERROR_TOO_MANY_REQUESTS` | `FirebaseTooManyRequestsException` | Many sign-ups from this device/IP, or the console "sign-up quota" was hit | `Network.TooManyRequests` |
| — | `IllegalArgumentException` | `email` or `password` is an **empty string** (checked on the phone before any request) | `Unexpected` → `Unknown`, reported. Our validator makes it impossible |

### 6.2 `signInWithEmailAndPassword` (02.2 Log in)

```kotlin
val result: AuthResult = auth.signInWithEmailAndPassword(email, password).await()
```

- **Server:** checks the password, returns tokens. `isEmailVerified` is fresh from the server at this moment.

What you get depends on **email enumeration protection** (auth doc 01 Part A, ON for us, decision D8):

| Situation | Protection **ON** (ours) | Protection OFF |
|---|---|---|
| Wrong password | `ERROR_INVALID_CREDENTIAL` (`FirebaseAuthInvalidCredentialsException`) | `ERROR_WRONG_PASSWORD` (`FirebaseAuthInvalidCredentialsException`) |
| No account with this email | `ERROR_INVALID_CREDENTIAL` | `ERROR_USER_NOT_FOUND` (`FirebaseAuthInvalidUserException`) |
| Account exists only with Google/Facebook | `ERROR_INVALID_CREDENTIAL` | `ERROR_WRONG_PASSWORD` |

Our mapper maps all four codes (`INVALID_CREDENTIAL`, `WRONG_PASSWORD`, `USER_NOT_FOUND`, `USER_MISMATCH`) to **one** `AppFailure.Auth.InvalidCredentials` → "Incorrect email or password". So the screen is correct whatever the console setting.

Other errors:

| Error code | Class | When | Our `AppException` |
|---|---|---|---|
| `ERROR_USER_DISABLED` | `FirebaseAuthInvalidUserException` | You disabled the account in the console | `Auth.UserDisabled` |
| `ERROR_INVALID_EMAIL` | `FirebaseAuthInvalidCredentialsException` | Malformed email | `Auth.InvalidEmail` |
| `ERROR_TOO_MANY_REQUESTS` | `FirebaseTooManyRequestsException` | Many wrong passwords in a row: Firebase blocks this device for a while | `Network.TooManyRequests` → "Too many attempts…" |
| — | `FirebaseNetworkException` | Offline | `Network.NoConnection` |

> A sign-in with a **correct password but unverified email succeeds**. Firebase does not block it. Our app decides what to do (auth doc 03 Part C: go to 02.6).

### 6.3 `signInWithCredential` (02.1 / 02.2 Google and Facebook)

```kotlin
val result: AuthResult = auth.signInWithCredential(credential).await()
```

- **Server:** verifies the token with Google/Facebook, then finds or creates the Firebase account for that provider identity.

| Error code | Class | When | Our `AppException` |
|---|---|---|---|
| `ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL` | `FirebaseAuthUserCollisionException` (`.email`, `.updatedCredential`) | Facebook account's email already belongs to a Firebase account created with another provider (one account per email, § 10) | `Auth.AccountExistsWithDifferentCredential` |
| `ERROR_CREDENTIAL_ALREADY_IN_USE` | `FirebaseAuthUserCollisionException` | Only during `linkWithCredential` (§ 6.8) | `Auth.CredentialAlreadyInUse` |
| `ERROR_INVALID_CREDENTIAL` | `FirebaseAuthInvalidCredentialsException` | Token expired, malformed, or issued for **another project / client ID** (wrong web client ID in auth doc 03 Part E, wrong Facebook app secret in the console) | `Auth.InvalidCredential` → "Incorrect email or password" (a misleading text for social; auth doc 03 Part E shows a dedicated message is not needed because this is a setup bug you fix once) |
| `ERROR_OPERATION_NOT_ALLOWED` | `FirebaseAuthException` | Google or Facebook provider **not enabled** in the console (today's state, 00 § 2) | `Auth.OperationNotAllowed` → `Unknown`, reported |
| `ERROR_USER_DISABLED` | `FirebaseAuthInvalidUserException` | Disabled account | `Auth.UserDisabled` |
| — | `FirebaseNetworkException` | Offline | `Network.NoConnection` |

`FirebaseAuthUserCollisionException` carries two useful extras:

```kotlin
catch (e: FirebaseAuthUserCollisionException) {
    val email: String? = e.email                          // the conflicting address
    val pending: AuthCredential? = e.updatedCredential    // the Facebook credential, to link later
}
```

We don't use them in v1 (the user gets a toast "sign in with your original method"). They are what you need for the optional linking flow in auth doc 03 Part F.

### 6.4 `FirebaseUser.updateProfile` (02.3, set the name)

```kotlin
import com.google.firebase.auth.userProfileChangeRequest

user.updateProfile(
    userProfileChangeRequest { displayName = "Amira Ben Salah" }
).await()
```

| Line | Why |
|---|---|
| `userProfileChangeRequest { }` | Kotlin builder for `UserProfileChangeRequest`. Only the fields you set are changed |
| `displayName = …` | Stored on the **Auth** account. The verification email uses it (`%DISPLAY_NAME%` in the template) and 02.5 reads it ("You're all set, Amira!") |
| `.await()` | Returns `Unit` (`Task<Void>`) when the server saved it. The local `user.displayName` is updated too |

Errors: `FirebaseNetworkException`, `FirebaseAuthInvalidUserException` (`ERROR_USER_NOT_FOUND`, `ERROR_USER_DISABLED`, `ERROR_USER_TOKEN_EXPIRED`) if the account vanished in between. In auth doc 03 Part A a failure here **does not fail sign-up** (decision D2).

### 6.5 `FirebaseUser.sendEmailVerification` (02.3 automatic, 02.6 "Resend")

```kotlin
auth.setLanguageCode(languageCode)
user.sendEmailVerification().await()
// or with settings:
user.sendEmailVerification(actionCodeSettings).await()
```

- **Server:** emails a one-time link to `user.email` using the "Email address verification" template.
- **Return:** `Unit`.
- **`ActionCodeSettings`** (optional) lets you add a `continueUrl` (where the browser goes after verifying) and open the link inside the app (App Links). We **don't** use it: the default Firebase page is enough, and the app finds out with `reload()` (§ 7).

| Error code | Class | When | Our `AppException` |
|---|---|---|---|
| `ERROR_TOO_MANY_REQUESTS` | `FirebaseTooManyRequestsException` | Resending again within roughly a minute. Our 60 s cooldown (02.6 "Resend in 0:60") avoids it | `Network.TooManyRequests` → "Too many attempts…" |
| — | `FirebaseAuthEmailException` | Firebase could not send the mail | `Auth.EmailSendFailed` → `ServiceUnavailable` |
| `ERROR_USER_NOT_FOUND` / `ERROR_USER_DISABLED` | `FirebaseAuthInvalidUserException` | Account deleted/disabled since sign-up | `InvalidCredentials` / `UserDisabled` |
| `ERROR_USER_TOKEN_EXPIRED` / `ERROR_INVALID_USER_TOKEN` | `FirebaseAuthInvalidUserException` | Session revoked (password changed elsewhere) | `SessionExpired` |
| — | `FirebaseNetworkException` | Offline | `NoConnection` |

### 6.6 `FirebaseUser.reload()` (02.6 resume, 02.7 "I've verified")

```kotlin
auth.currentUser?.reload()?.await()
val fresh: FirebaseUser? = auth.currentUser
val verified: Boolean = fresh?.isEmailVerified == true
```

| Line | Why |
|---|---|
| `reload()` | Downloads the account from the server and **updates the cached user** (`isEmailVerified`, `email`, `displayName`, providers) |
| `.await()` | `Task<Void>`: `Unit` on success |
| `auth.currentUser` again | Read the user **after** reload. The SDK updates the same object in place today, but reading `auth.currentUser` again is the documented, safe pattern: if the account was replaced or removed, you see that instead of an old reference |

Why this is the **only** way to see verification: the user taps the link in their mail app, a Firebase web page flips the flag **on the server**. Nothing pushes that change to the phone.

| Error code | Class | When | Our `AppException` |
|---|---|---|---|
| `ERROR_USER_NOT_FOUND` | `FirebaseAuthInvalidUserException` | Account deleted in the console | `UserNotFound` → `InvalidCredentials` |
| `ERROR_USER_DISABLED` | `FirebaseAuthInvalidUserException` | Disabled | `UserDisabled` |
| `ERROR_USER_TOKEN_EXPIRED` | `FirebaseAuthInvalidUserException` | Password changed on another device, or the refresh token was revoked | `UserTokenExpired` → `SessionExpired` |
| `ERROR_INVALID_USER_TOKEN` | `FirebaseAuthInvalidUserException` | Token unusable (other project, corrupted) | `InvalidUserToken` → `SessionExpired` |
| — | `FirebaseNetworkException` | Offline | `NoConnection` |

On `SessionExpired` the verify screen should sign out and go to 02.1 (auth doc 03 Part B).

### 6.7 `sendPasswordResetEmail` (02.4)

```kotlin
auth.setLanguageCode(languageCode)
auth.sendPasswordResetEmail(email).await()
```

- **Server:** if an email/password account exists, sends the "Password reset" mail. The link opens a Firebase page where the user types the new password. **The app is not involved after this call.**
- **With enumeration protection ON:** the call **succeeds even if no account exists**. That is on purpose (00 D8). The Figma text "Link sent to …" is therefore always correct to show.

| Error code | Class | When | Our `AppException` |
|---|---|---|---|
| `ERROR_INVALID_EMAIL` | `FirebaseAuthInvalidCredentialsException` | Malformed | `Auth.InvalidEmail` |
| `ERROR_MISSING_EMAIL` | `FirebaseAuthException` | Server got no email | ⚠ **gap**: not mapped → `Unexpected` |
| `ERROR_USER_NOT_FOUND` | `FirebaseAuthInvalidUserException` | Unknown email, **only** when protection is OFF | `InvalidCredentials` |
| — | `FirebaseTooManyRequestsException` | Many resets | `TooManyRequests` |
| — | `FirebaseNetworkException` | Offline | `NoConnection` |
| — | `IllegalArgumentException` | Empty string (phone-side check) | `Unexpected` (impossible after our validator) |

The link expires after **1 hour** (Figma 02.4 "It expires in 1 hour"). Once the user sets a new password, **every session on every device is revoked**: other phones get `ERROR_USER_TOKEN_EXPIRED` at their next server call.

### 6.8 `linkWithCredential` (optional, later)

```kotlin
auth.currentUser!!.linkWithCredential(pendingFacebookCredential).await()
```

Adds a second sign-in method to the signed-in account. Used for "sign in with Google, then link the Facebook credential you got from `FirebaseAuthUserCollisionException.updatedCredential`". Errors: `ERROR_CREDENTIAL_ALREADY_IN_USE` (that Facebook account already has its own Firebase user), `ERROR_PROVIDER_ALREADY_LINKED`, `ERROR_REQUIRES_RECENT_LOGIN`. Not in v1.

### 6.9 `ERROR_REQUIRES_RECENT_LOGIN` (later: delete account, change password/email)

Sensitive calls (`user.delete()`, `updatePassword`, `verifyBeforeUpdateEmail`) need a sign-in from the **last few minutes**. Otherwise: `FirebaseAuthRecentLoginRequiredException` (`ERROR_REQUIRES_RECENT_LOGIN`) → `Auth.RequiresRecentLogin` → "For your security, please log in again to continue." The fix is `user.reauthenticate(credential)` then retry. None of the auth screens hit this.

---

## 7. Email action links: the full lifecycle

```
App                         Firebase Auth server             User's mail app / browser
 │ sendEmailVerification() ──► creates oobCode, sends mail ─► "Verify your email for Dukkan"
 │                                                            user taps the link
 │                                                            https://dukkan-app-cc6ef.firebaseapp.com/__/auth/action
 │                                                              ?mode=verifyEmail&oobCode=…
 │                            ◄── hosted page applies code ── page says "Your email has been verified"
 │                                emailVerified = true (server)
 │ (user switches back: ON_RESUME)
 │ reload() ─────────────────► returns the account ─────────►
 │ isEmailVerified == true ✓
```

| Fact | Detail |
|---|---|
| The `oobCode` | One-time. Using it twice shows an error page ("expired or already used") |
| Verification link lifetime | Figma 02.6 says "The link works for 24 hours" (auth doc 01 Part A sets the template text to match) |
| Reset link lifetime | 1 hour (02.4) |
| The handler page | Hosted by Firebase on `<project>.firebaseapp.com`. You can replace it with your own page later (custom action URL in the template settings) |
| Resend | A new link is sent. **Older verification links still work** until they expire |
| `FirebaseAuthActionCodeException` | Only thrown if **the app itself** applies a code (`applyActionCode`, `confirmPasswordReset`). We never do, but the mapper handles it (`InvalidActionCode` → `CodeInvalidOrExpired`) |

---

## 8. Sessions and tokens

| Token | Lifetime | Stored | Used by |
|---|---|---|---|
| ID token (JWT) | **1 hour** | Device file | Sent with every Firestore/Functions/Storage request. Rules read it as `request.auth` |
| Refresh token | Long-lived (until revoked) | Device file | Gets a new ID token. Revoked when: password changed or reset, account disabled or deleted, or an admin revokes tokens |

**"Signed in" offline:** `currentUser != null` works offline. Firestore keeps serving its cache. When the ID token expires offline, nothing breaks until the network comes back. Then the refresh happens; if the refresh token was revoked, the user is effectively signed out and server calls fail with `ERROR_USER_TOKEN_EXPIRED` / Firestore `UNAUTHENTICATED` → our `SessionExpired`.

---

## 9. The exception hierarchy

```
Exception
└── FirebaseException                         (com.google.firebase)
    ├── FirebaseNetworkException              no connection, timeout
    ├── FirebaseTooManyRequestsException      rate limited
    ├── FirebaseApiNotAvailableException      Google Play services missing/old (rare on our targets)
    └── FirebaseAuthException                 errorCode: String, message: String
        ├── FirebaseAuthInvalidCredentialsException   bad email format, bad/expired credential, wrong password
        │   └── FirebaseAuthWeakPasswordException     .reason
        ├── FirebaseAuthInvalidUserException          user not found / disabled / token expired / invalid token
        ├── FirebaseAuthUserCollisionException        email in use, credential in use, exists with different credential (.email, .updatedCredential)
        ├── FirebaseAuthRecentLoginRequiredException  sensitive action needs fresh login
        ├── FirebaseAuthActionCodeException           oobCode expired/invalid (applyActionCode)
        ├── FirebaseAuthEmailException                email could not be sent
        └── FirebaseAuthMultiFactorException          MFA required (not used)
```

### 9.1 Why our mapper checks some **classes** first, then **error codes**

```kotlin
is FirebaseAuthWeakPasswordException -> AppException.Auth.WeakPassword(e)
is FirebaseAuthActionCodeException  -> AppException.Auth.InvalidActionCode(e)
is FirebaseAuthEmailException       -> AppException.Auth.EmailSendFailed(e)
else -> when (e.errorCode) { … }
```

- **Classes are too coarse** for most cases: `FirebaseAuthInvalidCredentialsException` means "invalid email", "wrong password" *or* "bad Google token". Only `errorCode` tells them apart.
- **Three classes are precise**, and their `errorCode` is less predictable (action-code and email errors use several codes). So they are matched by class first.
- `errorCode` values (`"ERROR_INVALID_EMAIL"`, …) are **stable public strings** documented by Firebase. They are safe to compare. We keep them in one private `AuthErrorCode` object so a typo can only happen in one place.
- `FirebaseNetworkException` and `FirebaseTooManyRequestsException` are **not** `FirebaseAuthException`, so `AppFirebaseExceptionMapper.map` catches them before `mapAuth`.
- `FirebaseApiNotAvailableException` falls to `else` → `Unexpected` → `Unknown` and is **reported**. That is right: it means a device problem we want to know about.

### 9.2 Gaps in today's mapper (fixed in auth doc 02 Part B)

| Code | Today | Auth doc 02 Part B adds |
|---|---|---|
| `ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS` | `else` → `Unexpected` → "Something went wrong", reported | `AuthErrorCode.PASSWORD_DOES_NOT_MEET_REQUIREMENTS = "ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS"` → `AppException.Auth.PasswordRequirementsNotMet` (already exists, already mapped to `WeakPassword`) |
| `ERROR_MISSING_EMAIL` | `else` → `Unexpected` | `AuthErrorCode.MISSING_EMAIL = "ERROR_MISSING_EMAIL"` → `AppException.Auth.InvalidEmail` |

### 9.3 The full table: Firebase → toast

From the real code in `AppFirebaseExceptionMapper`, `DefaultFailureMapper` and `AppFailureUiText`:

| Firebase exception / code | `AppException` | `AppFailure` | Toast (`R.string`) | Reported? |
|---|---|---|---|---|
| `FirebaseNetworkException`, `IOException`, `ERROR_NETWORK_REQUEST_FAILED` | `Network.NoConnection` | `Network.NoConnection` | `error_no_connection`: "No internet connection. Please check your network and try again." | no |
| `FirebaseTooManyRequestsException`, `ERROR_TOO_MANY_REQUESTS` | `Network.TooManyRequests` | `Network.RateLimited` | `error_too_many_requests`: "Too many attempts. Please wait a moment and try again." | no |
| `ERROR_QUOTA_EXCEEDED` | `Auth.QuotaExceeded` | `Network.RateLimited` | same | no |
| `ERROR_INVALID_EMAIL` | `Auth.InvalidEmail` | `Auth.InvalidEmail` | `validation_email_invalid` | no |
| `ERROR_WRONG_PASSWORD`, `ERROR_USER_NOT_FOUND`, `ERROR_INVALID_CREDENTIAL`, `ERROR_USER_MISMATCH` | `Auth.WrongPassword` / `UserNotFound` / `InvalidCredential` / `UserMismatch` | `Auth.InvalidCredentials` | `error_invalid_credentials`: "Incorrect email or password" | no |
| `FirebaseAuthWeakPasswordException`, `ERROR_WEAK_PASSWORD` | `Auth.WeakPassword` | `Auth.WeakPassword` | `error_weak_password`: "This password is too weak. Please choose a stronger one." | no |
| `ERROR_EMAIL_ALREADY_IN_USE` | `Auth.EmailAlreadyInUse` | `Auth.EmailAlreadyInUse` | `error_email_already_in_use`: "This email is already registered" | no |
| `ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL`, `ERROR_CREDENTIAL_ALREADY_IN_USE` | `Auth.AccountExistsWithDifferentCredential` / `CredentialAlreadyInUse` | `Auth.AccountExistsWithDifferentCredential` | `error_account_exists_different_credential`: "An account already exists with this email. Sign in using your original method." | no |
| `ERROR_USER_DISABLED` | `Auth.UserDisabled` | `Auth.UserDisabled` | `error_user_disabled`: "This account has been disabled. Please contact support." | no |
| `ERROR_USER_TOKEN_EXPIRED`, `ERROR_INVALID_USER_TOKEN`, our `NoCurrentUser` | `Auth.UserTokenExpired` / `InvalidUserToken` / `NoCurrentUser` | `Auth.SessionExpired` | `error_session_expired`: "Your session has expired. Please log in again." | no |
| `ERROR_REQUIRES_RECENT_LOGIN` | `Auth.RequiresRecentLogin` | `Auth.RequiresRecentLogin` | `error_requires_recent_login`: "For your security, please log in again to continue." | no |
| `FirebaseAuthActionCodeException`, `ERROR_INVALID_VERIFICATION_CODE`, `ERROR_SESSION_EXPIRED` | `Auth.InvalidActionCode` / … | `Auth.CodeInvalidOrExpired` | `error_code_invalid_or_expired`: "This code is invalid or has expired. Please request a new one." | no |
| `FirebaseAuthEmailException` | `Auth.EmailSendFailed` | `Network.ServiceUnavailable` | `error_service_unavailable`: "The service is temporarily unavailable. Please try again later." | no |
| `ERROR_OPERATION_NOT_ALLOWED`, `ERROR_INVALID_VERIFICATION_ID` | `Auth.OperationNotAllowed` / … | `Unknown` | `error_unknown`: "Something went wrong. Please try again." | **yes** |
| any other code / class, `IllegalArgumentException`, `FirebaseApiNotAvailableException` | `Unexpected` | `Unknown` | `error_unknown` | **yes** |

"Reported" = `DefaultFailureMapper` calls `ErrorReporter.report(throwable)` (LogCat today, Crashlytics later). Only `Unknown` is reported. A user typing a wrong password is not a bug.

---

## 10. One account per email, Google and Facebook

The console setting you saw (00 § 2) is **"Link accounts that use the same email"**: one Firebase user per email address.

| Existing account | User now tries | Result |
|---|---|---|
| none | anything | New account, `isNewUser = true` |
| Email/password, **unverified** | Google with the same Gmail | Google is a **trusted** provider for Gmail addresses. Firebase signs the user in with Google and **removes the unverified password** (nobody proved owning the email, so the password could be an attacker's). The user must use Google from now on, or reset the password |
| Email/password, **verified** | Google, same email | Signs in to the **same** uid; Google is added to `providerData` |
| Google | Email sign-up, same email | `ERROR_EMAIL_ALREADY_IN_USE` → "This email is already registered" |
| Google or email | Facebook, same email | Facebook is **not** trusted for the email. `ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL` → "…Sign in using your original method." (optional linking: § 6.8, auth doc 03 Part F) |
| Facebook without an email | anything | No conflict possible: no email to compare |

**Why it matters for our code:** `authProviders` in `users/{uid}` can change between sign-ins. That's why the profile sync rewrites it on **every** sign-in (auth doc 02 Part E).

---

## Check

- [ ] I know which calls are local (`currentUser`, `signOut`, `languageCode`) and which go to the server.
- [ ] I know `isEmailVerified` only changes after `reload()` or a new sign-in.
- [ ] I know `email` is nullable (Facebook) and `photoUrl` is a `Uri`.
- [ ] I know why we filter `"firebase"` out of `providerData`.
- [ ] I can explain why wrong password and unknown user produce the same toast.
- [ ] I can name the exception class and error code for "email already registered", "account exists with different credential" and "too many requests".
- [ ] I know the two mapper gaps that auth doc 02 Part B closes.
- [ ] I know what happens to the session on every device after a password reset.