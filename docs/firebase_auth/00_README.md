# 00: Firebase Auth + Firestore for the Auth Screens (Read Me First)

This folder takes the auth screens you already built (Figma **02** and **02b**) and connects them to Firebase, one step at a time. You write every line by hand. Each doc explains **what** to type, **why** it is written that way, and **what can go wrong** (which exception, which code, and how our error pipeline turns it into a toast).

> **This folder replaces** [../auth/auth_feature_implementation_guide.md](../auth/auth_feature_implementation_guide.md) and [../auth/auth_packages_and_flow_guide.md](../auth/auth_packages_and_flow_guide.md). Those were written before the Figma redesign (no Facebook, no All set, old screen names).
> The **data model** is still owned by [../firebase/04_customer_collections.md](../firebase/04_customer_collections.md) (`users/{uid}`, `devices`), and the **full rules file** by [../firebase/07_security_rules.md](../firebase/07_security_rules.md). This folder uses only the parts the auth screens touch.

---

## 1. Reading order

Docs 01–05 teach the concepts. You write no code in them, but you will need them to understand every later line.

> **To write the code, follow [doc 18](18_build_guide_tdd.md).** It gives every file in the order you type it, with its unit test right after, the command to run it, and the expected result. Docs 06–14 stay as the **explanation** of each step (the "why"); doc 18 links to them.

| # | File | You learn / you write |
|---|---|---|
| 00 | this file | Big picture, current console state, decisions, the class contract |
| 01 | [01_firebase_fundamentals.md](01_firebase_fundamentals.md) | What Firebase is on Android: `FirebaseApp`, `google-services.json`, the Gradle plugin, the BoM, how an **instance** is created, `Task` and `await()`, threads |
| 02 | [02_console_setup.md](02_console_setup.md) | Every click in the Firebase console, Google Cloud and Meta: Firestore, SHA keys, Google, Facebook, email templates, security settings |
| 03 | [03_firebase_auth_deep_dive.md](03_firebase_auth_deep_dive.md) | `FirebaseAuth`, `FirebaseUser`, `AuthResult`, `AuthCredential`: every method we call, what it returns, **every exception it throws** |
| 04 | [04_firestore_deep_dive.md](04_firestore_deep_dive.md) | `FirebaseFirestore`, references, snapshots, `set` / `merge` / `update` / transactions, server timestamps, the offline cache, **every error code** |
| 05 | [05_architecture_and_error_flow.md](05_architecture_and_error_flow.md) | How one tap travels through MVI → use case → repository → data source → Firebase and back. SOLID and design patterns, with the file each one lives in |
| 06 | [06_core_setup_code.md](06_core_setup_code.md) | **Code:** Gradle, `FirebaseModule`, Firestore paths, small fixes to existing code |
| 07 | [07_domain_layer.md](07_domain_layer.md) | **Code:** models, repository interfaces, every use case |
| 08 | [08_data_layer_auth.md](08_data_layer_auth.md) | **Code:** `AuthRemoteDataSource`, mapper, `AuthRepositoryImpl`, Remember Me (`SessionRepositoryImpl`) |
| 09 | [09_data_layer_firestore_user_device.md](09_data_layer_firestore_user_device.md) | **Code:** `users/{uid}` and `users/{uid}/devices/{installationId}` data sources and repositories, DI |
| 10 | [10_flow_sign_up.md](10_flow_sign_up.md) | **Code:** 02.3 Sign up end to end |
| 11 | [11_flow_email_verification.md](11_flow_email_verification.md) | **Code:** 02.6 / 02.7 Verify email → 02.5 All set |
| 12 | [12_flow_login_and_app_start.md](12_flow_login_and_app_start.md) | **Code:** 02.2 Log in, Remember Me, app start, sign out |
| 13 | [13_flow_forgot_password.md](13_flow_forgot_password.md) | **Code:** 02.4 Reset your password |
| 14 | [14_google_sign_in.md](14_google_sign_in.md) | **Code:** "Continue with Google" (Credential Manager → Firebase) |
| 15 | [15_facebook_login.md](15_facebook_login.md) | **Code:** "Continue with Facebook" (Facebook SDK → Firebase) |
| 16 | [16_rules_testing_checklist.md](16_rules_testing_checklist.md) | Rules for `users` / `devices`, emulator, manual test matrix, final checklist |
| 17 | [17_debug_release_and_stores.md](17_debug_release_and_stores.md) | **Later:** release keystore, sharing an APK, adding release keys to Firebase and Meta, other stores (Samsung, Xiaomi, Amazon…) |
| **18** | [18_build_guide_tdd.md](18_build_guide_tdd.md) | **Start coding here.** Every file of email sign up, verify email, log in, Remember Me, forgot password and Google, in order, each followed by its unit test (147 tests), plus an emulator integration test |

---

## 2. What the console looks like today (checked 2026-11-30)

I opened project **`dukkan-app-cc6ef`** ("Dukkan App") in the console. This is the starting point for doc 02:

| Area | Today | Needed for the auth screens |
|---|---|---|
| Plan | **Spark** (free) | Spark is enough for Auth (email, Google, Facebook) and Firestore. Blaze only later, for Cloud Functions (`onUserCreated`) and Storage |
| Android app | `com.example.dukkanapp` registered, `google-services.json` in `app/` | ✓ |
| SHA certificate fingerprints | **none** | SHA-1 **and** SHA-256 of the debug key (and the release key later). Google sign-in fails without them |
| Sign-in providers | **Email/Password: enabled**. Google: off. Facebook: off | Enable Google and Facebook (doc 02) |
| Cloud Firestore | **not created** ("Create database" button) | Create in production mode, location `europe-west1` |
| Email templates | Firebase defaults, **sender name "not provided"**, from `noreply@dukkan-app-cc6ef.firebaseapp.com` | Sender name "Dukkan", project public name "Dukkan", subject text from Figma |
| User account linking | "Link accounts that use the same email" (one account per email) | Keep it (doc 02 § 7 explains the effect on Google/Facebook) |

> After you enable Google, **download `google-services.json` again**. The new file contains the *web client ID* that Google sign-in needs (doc 14).

---

## 3. What each Figma screen needs from Firebase

| Figma | Screen in code | Firebase calls | Firestore |
|---|---|---|---|
| 02.1 Welcome | `AuthOptionsScreen` | Google: Credential Manager → `signInWithCredential(GoogleAuthProvider…)`. Facebook: Facebook SDK → `signInWithCredential(FacebookAuthProvider…)` | `users/{uid}` create or sync, `devices/{id}` |
| 02.2 Log in | `LoginScreen` | `signInWithEmailAndPassword`, plus Google / Facebook (same as 02.1) | sync `users/{uid}`, `devices/{id}` |
| 02.3 Sign up (1/2) | `SignUpScreen` | `createUserWithEmailAndPassword`, `updateProfile(displayName)`, `sendEmailVerification` | create `users/{uid}` (`firstName`, `lastName`, `marketingNotificationsEnabled`) |
| 02.4 Reset password | `ForgotPasswordScreen` | `sendPasswordResetEmail` | — |
| 02.6 Verify email (2/2) | `EmailVerificationScreen` | `currentUser.email`, `sendEmailVerification` (resend) | — |
| 02.7 Not verified yet | same | `currentUser.reload()` → `isEmailVerified` | — |
| 02.5 All set | `AllSetScreen` | `currentUser.displayName` → "Amira" | (later: `freeDeliveriesLeft`, written by a Cloud Function) |

---

## 4. Decisions (and why)

| # | Decision | Why |
|---|---|---|
| D1 | **Email verification is required only for email/password accounts.** Google and Facebook users go straight to Home (or All set on their first sign-in) | Google has already verified the address. Facebook users often show `isEmailVerified = false`, but they never typed a password with that email, so sending them a link makes no sense |
| D2 | **Auth success = sign-in success.** The Firestore profile sync is *best effort* (5 s timeout, errors reported, never shown) | If the profile write fails after the account was created, a retry of sign-up would answer "email already in use". Every later sign-in repeats the sync, so a missed write heals itself |
| D3 | The profile is written in a **transaction**: create the full document if missing, otherwise update only the sync fields | Safe to repeat, and it matches the rule that `createdAt` is set once by the server |
| D4 | **Google:** Credential Manager with `GetSignInWithGoogleOption` (the button flow). **Facebook:** Facebook Login SDK, permissions `email` + `public_profile` | Both are the current official ways on Android. The old `GoogleSignInClient` is deprecated |
| D5 | **Getting a Google/Facebook token is UI work, signing in to Firebase is data work.** The screen gets the token (it needs an Activity). The ViewModel receives it as an intent and calls a use case | The ViewModel never holds a `Context`. The domain never imports Google or Facebook classes |
| D6 | **One `signInWithSocial(SocialCredential)`** in the repository, where `SocialCredential` is a sealed type (`Google`, `Facebook`) | Open/Closed: adding Apple later = one new case, no new repository method |
| D7 | **Remember Me** is a DataStore flag. On a *fresh* launch with the flag off, we sign out | Firebase always keeps the session on disk. "Don't keep me logged in" has to be done by us |
| D8 | **Email enumeration protection stays ON** | Attackers can't use the login or reset screens to find out which emails have accounts. Our mapper already treats "wrong password" and "no user" the same way |
| D9 | We stay on the **Spark** plan for now | Nothing on the auth screens needs Functions or Storage |

---

## 5. The class contract (names used in every doc)

This is the full list of what you will create or change. Every doc from 06 on refers to these exact names. (✱ = already exists, you change it. Everything else is new.)

```
core/
├── di/FirebaseModule.kt ✱                         06 · Firebase instances (+ emulator switch)
├── firebase/FirestorePaths.kt                     06 · collection names in one place
└── error/mapper/AppFirebaseExceptionMapper.kt ✱   06 · small additions

features/auth/
├── domain/
│   ├── model/
│   │   ├── AuthUser.kt ✱                          07 · fix photUrl → photoUrl, email nullable, needsEmailVerification
│   │   ├── AuthProvider.kt                        07 · "password" / "google.com" / "facebook.com"
│   │   ├── SocialCredential.kt                    07 · sealed: Google(idToken), Facebook(accessToken)
│   │   ├── SignInOutcome.kt                       07 · user + isNewUser
│   │   ├── SignUpOutcome.kt                       07 · user + verificationEmailSent
│   │   ├── NewUserProfile.kt                      07 · firstName, lastName, marketing opt-in
│   │   └── SessionState.kt ✱                      07 · unchanged
│   ├── repository/
│   │   ├── AuthRepository.kt ✱                    07 · full API
│   │   ├── UserRepository.kt ✱                    07 · createOrSyncProfile
│   │   ├── DeviceRepository.kt ✱                  07 · unchanged
│   │   └── SessionRepository.kt ✱                 07 · fix SetRememberMe → setRememberMe
│   ├── usecase/
│   │   ├── SyncSignedInUserUseCase.kt             07 · profile + device, best effort (shared)
│   │   ├── SignUpWithEmailUseCase.kt              07/10
│   │   ├── SignInWithEmailUseCase.kt              07/12
│   │   ├── SignInWithSocialUseCase.kt             07/14/15
│   │   ├── SendEmailVerificationUseCase.kt        07/11
│   │   ├── CheckEmailVerificationUseCase.kt       07/11
│   │   ├── SendPasswordResetEmailUseCase.kt       07/13
│   │   ├── GetCurrentUserUseCase.kt               07/11
│   │   ├── GetSessionStateUseCase.kt              07/12
│   │   └── SignOutUseCase.kt                      07/12
│   └── validation/AuthFormValidator.kt ✱          unchanged
├── data/
│   ├── datasource/
│   │   ├── remote/AuthRemoteDataSource.kt         08 · the only class that touches FirebaseAuth
│   │   ├── remote/UserRemoteDataSource.kt         09 · the only class that touches users/{uid}
│   │   ├── remote/DeviceRemoteDataSource.kt       09 · users/{uid}/devices/{id} + Installations
│   │   └── local/SessionLocalDataSource.kt        08 · Remember Me in DataStore
│   ├── device/DeviceInfoProvider.kt               09 · interface + AndroidDeviceInfoProvider (Adapter)
│   ├── mapper/AuthUserMapper.kt                   08 · FirebaseUser → AuthUser
│   ├── mapper/UserFirestoreMapper.kt              09 · domain → Firestore maps
│   └── repository/
│       ├── AuthRepositoryImpl.kt ✱                08 · replaces the placeholder
│       ├── SessionRepositoryImpl.kt               08
│       ├── UserRepositoryImpl.kt                  09
│       └── DeviceRepositoryImpl.kt                09
├── di/AuthModule.kt ✱                             09 · binds all four repositories
└── presentation/
    ├── social/GoogleSignInClient.kt               14 · Credential Manager wrapper (needs Activity)
    ├── social/FacebookLoginLauncher.kt            15 · Compose launcher for the Facebook SDK
    ├── logic/authoptions/…                        14 · new MVI for 02.1 (State/Intent/Effect/ViewModel)
    ├── logic/login/… ✱                            12, 14, 15
    ├── logic/signup/… ✱                           10
    ├── logic/emailverification/… ✱                11
    └── logic/forgotpassword/… ✱                   13

core/navigation/startup/ResolveStartDestinationUseCase.kt ✱   12 · uses GetSessionStateUseCase + Remember Me
core/navigation/startup/AppStartViewModel.kt ✱                 12 · fresh launch vs restore
```

### The repository API in one look (details in 07)

```kotlin
interface AuthRepository {
    val currentUser: AuthUser?
    suspend fun signUpWithEmail(email: String, password: String, displayName: String): AppResult<AuthUser>
    suspend fun signInWithEmail(email: String, password: String): AppResult<AuthUser>
    suspend fun signInWithSocial(credential: SocialCredential): AppResult<SignInOutcome>
    suspend fun sendEmailVerification(languageCode: String): EmptyResult
    suspend fun reloadCurrentUser(): AppResult<AuthUser>
    suspend fun sendPasswordResetEmail(email: String, languageCode: String): EmptyResult
    fun signOut()
}

interface UserRepository {
    suspend fun createOrSyncProfile(user: AuthUser, languageCode: String, newProfile: NewUserProfile?): EmptyResult
}
```

---

## 6. The error pipeline you already have (keep it in mind for every doc)

```
Firebase throws                      e.g. FirebaseAuthInvalidCredentialsException(ERROR_INVALID_CREDENTIAL)
   │ guardException { }              data source: AppFirebaseExceptionMapper.map(e)
   ▼
AppException                         AppException.Auth.InvalidCredential
   │ failureMapper.guardFailure { }  repository: DefaultFailureMapper.map(e) (+ ErrorReporter if Unknown)
   ▼
AppResult.Failure(AppFailure)        AppFailure.Auth.InvalidCredentials
   │ use case passes it through
   ▼
ViewModel                            sendEffect(ShowToast(failure.toToastMessage()))
   ▼
Screen                               toast "Incorrect email or password"
```

Rule of thumb you will see in every code doc:

- **Data source**: one `guardException { }` per Firebase call. Throws only `AppException`.
- **Repository**: one `failureMapper.guardFailure { }` per method. Never throws. Returns `AppResult`.
- **Use case**: combines repositories. Works on `AppResult` (`flatMap`, `onSuccess`).
- **ViewModel**: `fold` / `onSuccess` / `onFailure` → state or effect. Never sees a Firebase class.
