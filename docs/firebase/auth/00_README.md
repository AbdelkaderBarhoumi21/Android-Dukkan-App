# 00: Firebase Auth for the Auth Screens (Read Me First)

This folder takes the auth screens you already built (Figma **02** and **02b**) and connects them to Firebase: email, Google and Facebook. You write every line by hand. The docs explain **what** to type, **why** it is written that way, and **what can go wrong** (which exception, which code, and how our error pipeline turns it into a toast).

> **Three Firebase folders, three jobs:**
> - **[`docs/firebase/services/`](../services/00_README.md)**: how each Firebase product works inside (core, Auth, Firestore, App Check, FCM, Storage, Functions, Crashlytics, Analytics, Performance, Remote Config). Theory, no project code.
> - **`docs/firebase/auth/`** (this folder): the auth feature of Dukkan, from console setup to tested code.
> - **[`docs/firebase/backend/`](../backend/00_README.md)**: the data model of the **whole app** (catalog, orders, team, rules, Cloud Functions, push, storage, search). The auth screens only use two parts of it: the `users/{uid}` schema ([backend 04](../backend/04_customer_collections.md)) and the full rules file ([backend 07](../backend/07_security_rules.md)).
>
> This folder also replaces the older [../../auth/auth_feature_implementation_guide.md](../../auth/auth_feature_implementation_guide.md) and [../../auth/auth_packages_and_flow_guide.md](../../auth/auth_packages_and_flow_guide.md), written before the Figma redesign.

---

## In simple words: how the auth docs work together

Read this first. The sections after it give the full detail.

**In one sentence:** this folder connects the auth screens you already built to Firebase, so that a real customer like Amira can sign up, verify her email and log in.

**An everyday comparison.** Think of opening a real shop:

- Doc 01 is the paperwork: you register the shop and get the keys (Firebase, Google and Meta consoles).
- Doc 02 is the building plan: which floor does what (the code layers).
- Doc 03 is what happens at each counter (each screen).
- Doc 04 is the building work, brick by brick, checking each brick (code + tests).
- Doc 05 is the safety inspection before opening day (rules + final checks).

**The flow:**

```text
services/ docs (theory: how Firebase works)
        │
        ▼
00 this file ── the map: decisions, class names, error pipeline
        │
        ▼
01 clicks in the consoles (Firebase, Google Cloud, Meta)
        │
        ▼
04 type the code in order + run each test ◄──► 02 why, per layer
        │                                  ◄──► 03 why, per screen
        ▼
05 security rules, emulator, final checklist
```

**The steps, with one example: Amira (`amira@example.com`) creates an account.**

1. Before any code, you enable Email/Password, Google and Facebook and create Firestore (doc 01 Part A). Without this, the code has nothing to talk to.
2. Amira fills the sign-up screen (Figma 02.3, `SignUpScreen`) and taps "Create account". Doc 03 Part A explains this screen.
3. The tap travels down the layers: `SignUpViewModel` → `SignUpWithEmailUseCase` → `AuthRepositoryImpl` → `AuthRemoteDataSource` → `FirebaseAuth`. Doc 02 explains each class.
4. Firebase creates her account and sends the verification email. The app also writes her profile in `users/{uid}` (best effort, decision D2).
5. If something goes wrong (for example, the email is already registered), the error pipeline in § 6 turns the Firebase error into a clear toast.
6. You type all of this in doc 04, one file at a time, with a test after each file.
7. Doc 05 checks the security rules and the full manual test list.

**Key words:**

| Word | Simple meaning |
|---|---|
| Console | The website where you configure Firebase, Google Cloud or Meta |
| Provider | A way to sign in: Email/Password, Google or Facebook |
| Use case | One class for one user action, e.g. "sign up with email" |
| Repository | The class the use cases ask for data. It hides where the data comes from |
| Data source | The only class that calls one SDK, e.g. `FirebaseAuth` |
| Decision (D1–D9) | A choice made once for all docs, with its reason (§ 4) |

**What to remember:**

- Start coding in doc 04. Docs 02 and 03 explain the same code.
- The class names in § 5 are the same in every doc.
- The screens never see a Firebase class or a Firebase error. They see `AppResult` and a friendly message.
- When you wonder "why is it done this way?", look at the decisions in § 4.

The details are in § 1 to § 6 below.

---

## 1. Reading order

**Before this folder**, read the theory in `services/`: [01 Firebase core](../services/01_firebase_core.md), [02 Authentication](../services/02_authentication.md) and [03 Cloud Firestore](../services/03_cloud_firestore.md).

| # | File | What's inside | When |
|---|---|---|---|
| 00 | this file | Big picture, console state, decisions D1–D9, the class contract, the error pipeline | First |
| 01 | [01_console_setup.md](01_console_setup.md) | **Clicks.** Part A: Firebase, Google Cloud and Meta consoles (done). Part B: release keystore, sharing an APK, other stores | A: before coding. B: later |
| 02 | [02_architecture_and_code.md](02_architecture_and_code.md) | **The why, below the screens.** Part A: how a tap travels through MVI → use case → repository → Firebase, SOLID, patterns. Parts B–E: core setup, domain, data (Auth), data (Firestore) and DI, line by line | Open next to doc 04 |
| 03 | [03_screen_flows.md](03_screen_flows.md) | **The why, per screen.** A: sign up. B: verify email. C: log in, Remember Me, app start. D: forgot password. E: Google. F: Facebook. Each with its failure table and manual test | Open next to doc 04 |
| 04 | [04_build_guide_tdd.md](04_build_guide_tdd.md) | **Start coding here.** Every file in the order you type it, its unit test right after, the command and the expected result (147 tests), plus an emulator integration test | While coding |
| 05 | [05_rules_testing_checklist.md](05_rules_testing_checklist.md) | Security rules for `users` / `devices`, the emulator, the full manual test matrix, the final checklist | After coding |
| 06 | [06_questions_and_explanations.md](06_questions_and_explanations.md) | **Questions and answers.** 42 questions asked while building, explained in simple words with flows and examples | When something in doc 04 isn't clear |

**How docs 02, 03 and 04 fit together:** doc 04 is the order and the tests; docs 02 and 03 hold the long explanation of the same code. Every step of doc 04 links to the matching part.

**References in the text** look like "doc 02 Part C § 7.1.3": doc 02, Part C (Domain layer), section 7.1.3 inside that part. "services doc 02" means [services/02_authentication.md](../services/02_authentication.md). Section numbers were kept from the original docs, so they stay stable.

---

## 2. What the console looks like today (checked 2026-11-30)

I opened project **`dukkan-app-cc6ef`** ("Dukkan App") in the console. This is the starting point for doc 01 Part A:

| Area | Today | Needed for the auth screens |
|---|---|---|
| Plan | **Spark** (free) | Spark is enough for Auth (email, Google, Facebook) and Firestore. Blaze only later, for Cloud Functions (`onUserCreated`) and Storage |
| Android app | `com.example.dukkanapp` registered, `google-services.json` in `app/` | ✓ |
| SHA certificate fingerprints | **none** | SHA-1 **and** SHA-256 of the debug key (and the release key later). Google sign-in fails without them |
| Sign-in providers | **Email/Password: enabled**. Google: off. Facebook: off | Enable Google and Facebook (doc 01 Part A) |
| Cloud Firestore | **not created** ("Create database" button) | Create in production mode, location `europe-west1` |
| Email templates | Firebase defaults, **sender name "not provided"**, from `noreply@dukkan-app-cc6ef.firebaseapp.com` | Sender name "Dukkan", project public name "Dukkan", subject text from Figma |
| User account linking | "Link accounts that use the same email" (one account per email) | Keep it (doc 01 Part A § 7 explains the effect on Google/Facebook) |

> After you enable Google, **download `google-services.json` again**. The new file contains the *web client ID* that Google sign-in needs (doc 03 Part E).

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

This is the full list of what you will create or change. Docs 02, 03 and 04 use these exact names. The column on the right says where each file is explained: `02C` = doc 02 Part C. Doc 04 builds them in order. (✱ = already exists, you change it. Everything else is new.)

```
core/
├── di/FirebaseModule.kt ✱                         02B · Firebase instances (+ emulator switch)
├── firebase/FirestorePaths.kt                     02B · collection names in one place
└── error/mapper/AppFirebaseExceptionMapper.kt ✱   02B · small additions

features/auth/
├── domain/
│   ├── model/
│   │   ├── AuthUser.kt ✱                          02C · fix photUrl → photoUrl, email nullable, needsEmailVerification
│   │   ├── AuthProvider.kt                        02C · "password" / "google.com" / "facebook.com"
│   │   ├── SocialCredential.kt                    02C · sealed: Google(idToken), Facebook(accessToken)
│   │   ├── SignInOutcome.kt                       02C · user + isNewUser
│   │   ├── SignUpOutcome.kt                       02C · user + verificationEmailSent
│   │   ├── NewUserProfile.kt                      02C · firstName, lastName, marketing opt-in
│   │   └── SessionState.kt ✱                      02C · unchanged
│   ├── repository/
│   │   ├── AuthRepository.kt ✱                    02C · full API
│   │   ├── UserRepository.kt ✱                    02C · createOrSyncProfile
│   │   ├── DeviceRepository.kt ✱                  02C · unchanged
│   │   └── SessionRepository.kt ✱                 02C · fix SetRememberMe → setRememberMe
│   ├── usecase/
│   │   ├── SyncSignedInUserUseCase.kt             02C · profile (+ device later), best effort (shared)
│   │   ├── SignUpWithEmailUseCase.kt              02C/03A
│   │   ├── SignInWithEmailUseCase.kt              02C/03C
│   │   ├── SignInWithSocialUseCase.kt             02C/03E/03F
│   │   ├── SendEmailVerificationUseCase.kt        02C/03B
│   │   ├── CheckEmailVerificationUseCase.kt       02C/03B
│   │   ├── SendPasswordResetEmailUseCase.kt       02C/03D
│   │   ├── GetCurrentUserUseCase.kt               02C/03B
│   │   ├── GetSessionStateUseCase.kt              02C/03C
│   │   └── SignOutUseCase.kt                      02C/03C
│   └── validation/AuthFormValidator.kt ✱          unchanged
├── data/
│   ├── datasource/
│   │   ├── remote/AuthRemoteDataSource.kt         02D · the only class that touches FirebaseAuth
│   │   ├── remote/UserRemoteDataSource.kt         02E · the only class that touches users/{uid}
│   │   ├── remote/DeviceRemoteDataSource.kt       02E · later (doc 04 "Later") · users/{uid}/devices/{id} + Installations
│   │   └── local/SessionLocalDataSource.kt        02D · Remember Me in DataStore
│   ├── device/DeviceInfoProvider.kt               02E · later (doc 04 "Later") · interface + AndroidDeviceInfoProvider (Adapter)
│   ├── mapper/AuthUserMapper.kt                   02D · FirebaseUser → AuthUser
│   ├── mapper/UserFirestoreMapper.kt              02E · domain → Firestore maps
│   └── repository/
│       ├── AuthRepositoryImpl.kt ✱                02D · replaces the placeholder
│       ├── SessionRepositoryImpl.kt               02D
│       ├── UserRepositoryImpl.kt                  02E
│       └── DeviceRepositoryImpl.kt                02E · later (doc 04 "Later")
├── di/AuthModule.kt ✱                             02E · binds all four repositories
└── presentation/
    ├── social/GoogleSignInClient.kt               03E · Credential Manager wrapper (needs Activity)
    ├── social/FacebookLoginLauncher.kt            03F · Compose launcher for the Facebook SDK
    ├── logic/authoptions/…                        03E · new MVI for 02.1 (State/Intent/Effect/ViewModel)
    ├── logic/login/… ✱                            03C, 03E, 03F
    ├── logic/signup/… ✱                           03A
    ├── logic/emailverification/… ✱                03B
    └── logic/forgotpassword/… ✱                   03D

core/navigation/startup/ResolveStartDestinationUseCase.kt ✱   03C · uses GetSessionStateUseCase + Remember Me
core/navigation/startup/AppStartViewModel.kt ✱                 03C · fresh launch vs restore
```

### The repository API in one look (details in doc 02 Part C)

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
