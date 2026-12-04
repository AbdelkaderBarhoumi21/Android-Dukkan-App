# 02: Architecture and Code Layers (Core, Domain, Data)

The explanation of every class below the screens: how a tap travels through the layers, then each layer's code with the reason for each line. To type the code in order with its tests, follow doc 04.

| Part | Topic |
|---|---|
| [A](#part-a-architecture-solid-and-the-error-flow) | Architecture, SOLID and the Error Flow |
| [B](#part-b-core-setup-code-gradle-firebasemodule-paths-fixes) | Core Setup Code (Gradle, FirebaseModule, Paths, Fixes) |
| [C](#part-c-domain-layer-models-repository-interfaces-use-cases) | Domain Layer (Models, Repository Interfaces, Use Cases) |
| [D](#part-d-data-layer-firebase-auth-data-source-mappers-repositories) | Data Layer, Firebase Auth (Data Source, Mappers, Repositories) |
| [E](#part-e-data-layer-firestore-usersuid-devices-and-di) | Data Layer, Firestore (`users/{uid}`, `devices`) and DI |

---

## In simple words: doc 02 at a glance

This doc explains every class **below** the screens. One tap goes down the layers to Firebase, and the answer comes back up as an `AppResult`.

```text
Screen → ViewModel → UseCase → Repository → DataSource → Firebase
  ▲                                                          │
  └──────────── AppResult (Success or Failure) ◄─────────────┘

Part A  the map: layers, what each may know, how errors travel (no code)
Part B  core: emulator flag, FirebaseModule, FirestorePaths, small fixes
Part C  domain: models, repository interfaces, use cases (pure Kotlin)
Part D  data: AuthRemoteDataSource → FirebaseAuth, mappers, Remember Me
Part E  data: users/{uid}, devices, and AuthModule (Hilt wiring)
```

---

## Part A: Architecture, SOLID and the Error Flow

No code to type in this doc. It is the map you keep open while you write the code (Parts B–E below, doc 03 and doc 04). After reading it you should be able to answer, for any class: *which layer is it in, what may it import, what does it return, and what does it throw?*

---

### In simple words: layers and the error flow

**In one sentence:** the code is split into three layers (presentation, domain, data), each one is allowed to know only some things, and a Firebase error is translated twice before the user sees a friendly message.

**An everyday comparison.** A restaurant:

- The waiter (presentation: Screen + ViewModel) takes the order. He never enters the kitchen.
- The head chef (domain: use cases) knows the recipe steps. He doesn't care which supplier brings the tomatoes.
- The kitchen staff (data: repositories, data sources) talk to the suppliers (Firebase).
- If the supplier says "truck broken, code 503", the kitchen tells the waiter "this dish is not available today". The customer gets a clear message, not the technical one.

**The flow (Log in):**

```text
LoginScreenContent        Amira taps "Log in"
   │ LoginIntent.LoginClicked
   ▼
LoginViewModel            checks the fields, isLoading = true
   ▼
SignInWithEmailUseCase    signs in, then Remember Me + profile sync
   ▼
AuthRepositoryImpl        failureMapper.guardFailure { }   → always AppResult, never throws
   ▼
AuthRemoteDataSource      guardException { }               → value, or AppException
   ▼
FirebaseAuth              signInWithEmailAndPassword (network)

Back up, wrong password:
FirebaseAuthInvalidCredentialsException
   → AppException.Auth.InvalidCredential     (guardException: "what happened?")
   → AppFailure.Auth.InvalidCredentials      (guardFailure: "what must the user know?")
   → toast "Incorrect email or password"
```

**The steps, following Amira (`amira@example.com`):**

1. Amira types her email and password and taps "Log in". `LoginScreenContent` sends `LoginIntent.LoginClicked`.
2. `LoginViewModel` checks the fields with `AuthFormValidator`, sets `isLoading = true`, and calls `SignInWithEmailUseCase`.
3. The use case asks `AuthRepository` to sign in. On success, it saves Remember Me and syncs her profile (best effort).
4. `AuthRepositoryImpl` calls `AuthRemoteDataSource` inside `failureMapper.guardFailure { }`.
5. `AuthRemoteDataSource` calls `signInWithEmailAndPassword(...).await()` inside `guardException { }`.
6. Right password: `Success(user)` goes up and the ViewModel sends `NavigateToHome` (or goes to 02.6 if `needsEmailVerification`).
7. Wrong password: the two guards turn the Firebase exception into `AppFailure.Auth.InvalidCredentials`. The ViewModel shows the toast and sets `isLoading = false`.

**Key words:**

| Word | Simple meaning |
|---|---|
| Layer | A group of classes with one job and clear import rules |
| Domain | The pure Kotlin layer: models, repository interfaces, use cases. No Firebase, no Android |
| `AppException` | A technical error, thrown by data sources only |
| `AppFailure` | The same error as a value the user can understand, inside `AppResult.Failure` |
| Guard | A small `try/catch` helper: `guardException` (data source) or `guardFailure` (repository) |
| Cancellation | The coroutine stops because the user left the screen. It must never be caught |

**What to remember:**

- If a domain file imports `com.google.firebase`, the design is broken.
- A data source returns a value or throws `AppException`. A repository never throws: it returns `AppResult`.
- Two translations: first "what exactly happened?", then "what does the user need to know?".
- The Google or Facebook token is fetched in the Screen (it needs an Activity). Only the token `String` goes down.

The details are in § 1 to § 8 below.

---

### 1. The layers and what each one may know

```
┌──────────────────────────── presentation ─────────────────────────────┐
│ XxxScreen (glue)  ─ collects state + effects, owns Activity-only work │
│ XxxScreenContent  ─ stateless UI: (state, onIntent)                   │
│ XxxViewModel      ─ reduces intents → state / effects                 │
│ social/GoogleSignInClient, social/FacebookLoginLauncher               │
└───────────────┬───────────────────────────────────────────────────────┘
                │ calls use cases, gets AppResult
┌───────────────▼──────────────── domain (pure Kotlin) ─────────────────┐
│ model/      AuthUser, SocialCredential, SignInOutcome, NewUserProfile │
│ repository/ AuthRepository, UserRepository, DeviceRepository,         │
│             SessionRepository              (interfaces only)          │
│ usecase/    SignUpWithEmailUseCase, SyncSignedInUserUseCase, …        │
└───────────────▲───────────────────────────────────────────────────────┘
                │ implements the interfaces
┌───────────────┴──────────────────── data ─────────────────────────────┐
│ repository/  *RepositoryImpl         → AppResult (never throws)       │
│ datasource/  AuthRemoteDataSource, UserRemoteDataSource,              │
│              DeviceRemoteDataSource, SessionLocalDataSource           │
│                                      → value or AppException          │
│ mapper/      FirebaseUser.toAuthUser(), user → Firestore map          │
│ device/      DeviceInfoProvider (Adapter over android.os.Build …)     │
└───────────────┬───────────────────────────────────────────────────────┘
                ▼
       FirebaseAuth · FirebaseFirestore · FirebaseInstallations · DataStore
```

| Layer | May import | Must never import |
|---|---|---|
| **domain** | Kotlin, coroutines, `core.error.*` (`AppResult`, `AppFailure`), `core.usecase.*`, other features' **domain** (e.g. `LanguageRepository`) | `android.*`, `com.google.firebase.*`, `com.facebook.*`, `androidx.credentials.*`, anything in `data` or `presentation` |
| **data** | domain, Firebase, DataStore, Android | presentation |
| **presentation** | domain (use cases, models), `core.common.*`, Compose, Android, Credential Manager, Facebook SDK (in `social/` only) | data, Firebase |

**How to check yourself:** open any domain file. If you see `import com.google.firebase`, the design is broken.

> **Why Google/Facebook SDK classes live in presentation (decision D5):** Getting the token shows a system sheet (Google account chooser, Facebook login page). That needs an `Activity` and an activity-result launcher. Both belong to the UI. The **token** that comes back is just a `String`, and a `String` can cross into the domain safely, wrapped in `SocialCredential`.

---

### 2. One tap, end to end (Log in)

```
LoginScreenContent         user taps "Log in"
  │ onIntent(LoginIntent.LoginClicked)
  ▼
LoginViewModel.onIntent    validates fields (AuthFormValidator)  → field errors in state
  │ setState { isLoading = true }
  │ viewModelScope.launch { signInWithEmail(SignInWithEmailUseCase.Params(…)) }
  ▼
SignInWithEmailUseCase     authRepository.signInWithEmail(email, password)          → AppResult<AuthUser>
  │                        .onSuccess { sessionRepository.setRememberMe(rememberMe) }
  │                        .onSuccess { syncSignedInUser(user) }  (best effort, never fails the login)
  ▼
AuthRepositoryImpl         failureMapper.guardFailure { remote.signInWithEmail(…).toAuthUser() }
  ▼
AuthRemoteDataSource       guardException { auth.signInWithEmailAndPassword(e, p).await().user!! }
  ▼
FirebaseAuth               network call on Firebase's own thread
```

And back up:

| Result | ViewModel does | User sees |
|---|---|---|
| `Success(user)` and `user.needsEmailVerification` | `sendEffect(NavigateToEmailVerification(user.email))` | 02.6 |
| `Success(user)` | `sendEffect(NavigateToHome)` | Home |
| `Failure(AppFailure.Auth.InvalidCredentials)` | `sendEffect(ShowToast(failure.toToastMessage()))` | toast "Incorrect email or password" |
| `Failure(AppFailure.Network.NoConnection)` | same | toast "No internet connection…" |
| any failure | `setState { isLoading = false }` | button enabled again |

---

### 3. The two guards: who catches what

You already have both in `core/error/guard/`. This is the contract every doc follows.

#### 3.1 `guardException { }`: data source boundary

```kotlin
inline fun <T> guardException(block: () -> T): T = try {
    block()
} catch (e: CancellationException) {
    throw e                                   // (1)
} catch (e: Exception) {
    throw AppFirebaseExceptionMapper.map(e)   // (2)
}
```

1. **Cancellation must escape.** When the user leaves the screen, `viewModelScope` is cancelled and `await()` throws `CancellationException`. If we caught it, the coroutine would keep running after the screen is gone.
2. Every other exception becomes an `AppException`: Firebase ones by class or code, anything else as `AppException.Unexpected`.

**Contract of a data source method:** returns the value **or throws `AppException`**. Nothing else.

#### 3.2 `failureMapper.guardFailure { }`: repository boundary

```kotlin
inline fun <T> AppFailureMapper.guardFailure(block: () -> T): AppResult<T> = try {
    AppResult.Success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    AppResult.Failure(map(e))     // DefaultFailureMapper: AppException → AppFailure, reports Unknown
}
```

**Contract of a repository method:** **never throws** (except cancellation). Always `AppResult`.

#### 3.3 Why two steps and not one

| Step | Question it answers | Lives in |
|---|---|---|
| `AppFirebaseExceptionMapper` | *What exactly happened?* (technical, one case per Firebase code) | data / core |
| `DefaultFailureMapper` | *What does the user need to know?* (several technical cases → one message; "wrong password" = "no user", D8) | core |

When you replace Firebase with something else, only step 1 changes. The ViewModels and strings don't move.

---

### 4. SOLID: where each principle shows up

| Principle | Concretely, in this feature | What breaks if you ignore it |
|---|---|---|
| **S**ingle Responsibility | `AuthRepository` = identity (Firebase Auth). `UserRepository` = the profile doc. `DeviceRepository` = the device doc. `SessionRepository` = Remember Me. Each use case = one user action | A 600-line "AuthManager" that every screen depends on |
| **O**pen/Closed | `SocialCredential` is sealed. Adding Apple = one new case + one `when` branch in the data source. `SignInWithSocialUseCase` and the ViewModels don't change | A new `signInWithApple` method on every layer |
| **L**iskov | Any `AuthRepository` (Firebase, fake for tests) keeps the contract: never throws, `currentUser == null` means signed out | Tests with fakes that behave differently from production |
| **I**nterface Segregation | `SignOutUseCase` sees `DeviceRepository.unregisterCurrentDevice` but not profile methods. `ResolveStartDestinationUseCase` only needs `GetSessionStateUseCase` | Classes forced to depend on methods they never call |
| **D**ependency Inversion | Domain declares `interface AuthRepository`. Data implements it. `AuthModule` binds them with `@Binds`. The ViewModel depends on a use case, never on `FirebaseAuth` | You can't unit-test a ViewModel without Firebase |

---

### 5. Design patterns: name, place, reason

| Pattern | Where | Why here |
|---|---|---|
| **Repository** | `*RepositoryImpl` | Hides *where* data comes from (Firebase, DataStore) behind a domain interface |
| **Data Source** | `AuthRemoteDataSource`, `UserRemoteDataSource`… | Thin 1:1 wrapper over one SDK. The only place with `await()` and `guardException` |
| **Use Case / Interactor** | `SignUpWithEmailUseCase`… | One business action, reusable by several ViewModels (Google sign-in is used by Welcome **and** Log in) |
| **Facade** | `SignUpWithEmailUseCase` | One call hides 5 steps: create account → set name → send email → Remember Me → sync profile |
| **Mapper** | `FirebaseUser.toAuthUser()`, `UserFirestoreMapper` | The SDK type never leaves the data layer |
| **Adapter** | `AndroidDeviceInfoProvider : DeviceInfoProvider` | Turns `Build.*`, `Settings.Global` into a plain interface the data layer can fake |
| **Sealed result (Either)** | `AppResult`, `AppFailure` | Expected failures are values, so the compiler forces every `when` to handle them |
| **Strategy** | `SocialCredential` → `toFirebaseCredential()` | Each provider knows how to become a Firebase `AuthCredential` |
| **Dependency Injection** | Hilt modules | One instance of each Firebase client, swappable in tests |
| **MVI (State / Intent / Effect)** | Every screen | One-way data flow. State is a value, effects are one-shot (navigation, toast) |
| **Template Method** | `AppViewModel<S, I, E>` | Every screen gets `state`, `effect`, `setState`, `sendEffect` the same way |

---

### 6. Rules for clean code in this feature

1. **One Firebase call per data-source method.** Composition happens in use cases, not data sources.
2. **No `!!` on Firebase results without a reason in a comment.** Where a value "can't be null" (e.g. `AuthResult.user` after a successful sign-in), throw `AppException.Auth.NoCurrentUser()` instead of `!!`, so a surprise turns into a clean failure, not a crash.
3. **Strings for the user never come from Firebase.** `exception.message` is English, technical, and can change. We map codes to our `R.string.error_*`.
4. **Trim emails, never passwords.** The ViewModels already do this. Data sources receive clean values.
5. **No `Dispatchers.IO`.** Firebase and DataStore are main-safe (services doc 01 § 7). Adding `withContext(IO)` only adds a thread hop.
6. **`isLoading` guards are set synchronously, before `launch`.** A double tap can't start two sign-ups (your ViewModels already do this, keep it).
7. **Best-effort work never blocks or fails the main action.** Profile/device sync uses a timeout and swallows its failure after reporting it.
8. **Constants for magic values.** Collection names in `FirestorePaths`, field names in the mapper, provider ids in `AuthProvider`.

---

### 7. Threading in one table

| Work | Runs on | Why it's fine |
|---|---|---|
| `viewModelScope.launch { }` | Main | Default for `viewModelScope` |
| `auth.signInWithEmailAndPassword(...).await()` | network on Firebase threads, resume on Main | `await()` suspends, it doesn't block |
| `firestore.runTransaction { }.await()` | the transaction body runs on a Firestore background thread | Keep the body free of UI and side effects |
| `dataStore.edit { }` | DataStore's IO dispatcher | Main-safe by design |
| `credentialManager.getCredential(activity, request)` | system UI, resumes on Main | Suspend API |

---

### 8. How to test each layer (preview of doc 05)

| Layer | Test with | Fake what |
|---|---|---|
| Use case | plain JUnit + `runTest` | `FakeAuthRepository`, `FakeUserRepository` returning `AppResult` |
| ViewModel | JUnit + `runTest` + `Dispatchers.setMain` | the use cases (or fake repositories behind real use cases) |
| Data source / rules | Firebase Emulator Suite | nothing, it's the real SDK against a local server |

---

### Check

- [ ] You can say which layer each file in [00 § 5](00_README.md#5-the-class-contract-names-used-in-every-doc) belongs to.
- [ ] You know why the Google token is fetched in the Screen, not in the ViewModel.
- [ ] You know what a data source may throw (`AppException` only) and what a repository may throw (nothing).
- [ ] You can name the pattern behind `SignUpWithEmailUseCase` (Facade) and `SocialCredential` (sealed type + Strategy, Open/Closed).


---

## Part B: Core Setup Code (Gradle, FirebaseModule, Paths, Fixes)

> **Coding?** Follow [doc 04](04_build_guide_tdd.md) Part A (Steps A1–A4) and Step D1: same code, in order, with a unit test after each file. This doc explains the why.

**You write:** `app/build.gradle.kts` (one flag), `core/di/FirebaseModule.kt` (rewrite), `core/firebase/FirestorePaths.kt` (new), small fixes in `core/error/…` and `core/common/mvi/AppCollectEffect.kt`.
**Before:** doc 01 Part A done (Firestore created, providers enabled, new `google-services.json` in `app/`).
**After this doc:** the app builds, nothing behaves differently yet.

---

### In simple words: core setup

**In one sentence:** this part prepares small shared pieces that every feature uses (an emulator switch, one place that creates the Firebase clients, one place for collection names) and fixes a few bugs; after it, the app builds and nothing changes for the user yet.

**An everyday comparison.** Before the shop opens its counters:

- You install one main power board for the whole building (`FirebaseModule`).
- You add a switch that sends the power to a test generator instead of the city network (the emulator flag).
- You put labels on the storeroom doors, written once (`FirestorePaths`).
- You fix two leaking pipes you found (the Flow guards).

**The flow:**

```text
app/build.gradle.kts
   BuildConfig.USE_FIREBASE_EMULATORS = false (release: always false)
        │
        ▼
FirebaseModule  (Hilt, @Singleton: created once)
   Firebase.auth        ─┐  if the flag is true:
   Firebase.firestore   ─┘  useEmulator("10.0.2.2", 9099 / 8080)
   Firebase.installations
        │ injected into
        ▼
AuthRemoteDataSource, UserRemoteDataSource, DeviceRemoteDataSource
   paths written with FirestorePaths.USERS / FirestorePaths.DEVICES
```

**The steps, following one example: you test Amira's sign-up on the local emulator.**

1. You set `USE_FIREBASE_EMULATORS` to `true` in the debug build (§ 6.1) and run `firebase emulators:start`.
2. The first time a class needs `FirebaseAuth`, Hilt calls `provideFirebaseAuth()` once. The flag is on, so it calls `useEmulator`: every request goes to your computer, not to the real project (§ 6.2).
3. Amira's account is created in the emulator. Her profile path is built from `FirestorePaths.USERS`, written in one place only (§ 6.3).
4. Suppose a password policy is in enforce mode and her password breaks it. Firebase sends `ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS`. With the two new codes (§ 6.4), she sees "This password is too weak…" instead of "Something went wrong".
5. After she logs in, the ViewModel sends `NavigateToHome`. With `Main.immediate` (§ 6.6), the effect is handled right away and isn't lost if the phone rotates.
6. You set the flag back to `false` to test real Google sign-in and real emails.

**Key words:**

| Word | Simple meaning |
|---|---|
| `BuildConfig` flag | A constant Gradle writes into the app at build time |
| Emulator | A fake Firebase on your computer. `10.0.2.2` is your computer as seen from the Android emulator |
| Hilt module, `@Provides` | A recipe that tells Hilt how to build an object it can't build alone |
| `@Singleton` | Build it once, then reuse the same object everywhere |
| Flow guard | The `guardException` helper for streams (`Flow`) |
| `Main.immediate` | Run on the main thread now, without waiting for the next frame |

**What to remember:**

- Never call `getInstance()` outside `FirebaseModule`.
- `useEmulator` must run once, before any other call. That's why each client is `@Singleton`.
- A typo in a collection name silently creates a new collection. Write names only in `FirestorePaths`.
- A release build must never use the emulator.

The details are in Steps 6.1 to 6.7 below.

---

### Step 6.1: Gradle, the emulator flag

Dependencies for Auth, Firestore and Installations are already in `app/build.gradle.kts` (BoM `34.19.0`). Google and Facebook dependencies come in doc 03 Parts E and F, when you need them.

Add one `BuildConfig` flag. In `app/build.gradle.kts`, inside `android { buildTypes { … } }`:

```kotlin
buildTypes {
    debug {
        // true = talk to the local Firebase Emulator Suite (doc 05). false = the real project.
        buildConfigField("boolean", "USE_FIREBASE_EMULATORS", "false")
    }
    release {
        buildConfigField("boolean", "USE_FIREBASE_EMULATORS", "false")
        optimization {
            enable = false
        }
    }
}
```

Line by line:

| Line | Meaning |
|---|---|
| `buildConfigField("boolean", "USE_FIREBASE_EMULATORS", "false")` | Generates `BuildConfig.USE_FIREBASE_EMULATORS: Boolean = false`. The third argument is **Java source text**, which is why `false` is in quotes |
| In **both** build types | `BuildConfig` is generated per variant. If release lacked the field, release code wouldn't compile |
| `release` always `false` | A release build must never point at `10.0.2.2` |

`buildFeatures { buildConfig = true }` is already on, so nothing else to do.

**Why a flag instead of "always use the emulator in debug":** you often want a debug build against the real project (real Google sign-in, real emails). Flip it only when you test rules or want a clean database.

---

### Step 6.2: `FirebaseModule` (rewrite)

Today the module calls `FirebaseAuth.getInstance()`. That works, but BoM 34 recommends the `Firebase.auth` style (services doc 01 § 5), and we need the emulator switch in one place.

`core/di/FirebaseModule.kt`:

```kotlin
package com.example.dukkanapp.core.di

import com.example.dukkanapp.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.installations.installations
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * The only place that creates Firebase clients. Everything else gets them injected,
 * so tests can replace them and the emulator switch lives in one spot.
 */
@Module
@InstallIn(SingletonComponent::class)
object FirebaseModule {

    /** The development machine, as seen from the Android emulator. A real phone needs your LAN IP. */
    private const val EMULATOR_HOST = "10.0.2.2"
    private const val AUTH_EMULATOR_PORT = 9099
    private const val FIRESTORE_EMULATOR_PORT = 8080

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = Firebase.auth.apply {
        if (BuildConfig.USE_FIREBASE_EMULATORS) useEmulator(EMULATOR_HOST, AUTH_EMULATOR_PORT)
    }

    @Provides
    @Singleton
    fun provideFirebaseFirestore(): FirebaseFirestore = Firebase.firestore.apply {
        if (BuildConfig.USE_FIREBASE_EMULATORS) useEmulator(EMULATOR_HOST, FIRESTORE_EMULATOR_PORT)
    }

    @Provides
    @Singleton
    fun provideFirebaseInstallations(): FirebaseInstallations = Firebase.installations
}
```

Line by line:

| Code | What it does | Why |
|---|---|---|
| `@Module` | Tells Hilt this class contains recipes ("how to build X") | Hilt can't call a constructor on `FirebaseAuth`: it's a library class with no `@Inject` |
| `@InstallIn(SingletonComponent::class)` | These recipes live in the application-wide component | One `FirebaseAuth` for the whole process |
| `object` | No instance needed, Hilt calls the functions statically | Cheaper than an `abstract class` with a companion |
| `@Provides` | "Call this function when someone needs a `FirebaseAuth`" | The return type is the key Hilt uses |
| `@Singleton` | Call it **once** and cache the result | `useEmulator` must run exactly once, before any other call. A second call after first use throws `IllegalStateException` |
| `Firebase.auth` | Extension property, same object as `FirebaseAuth.getInstance()` for the default app | The BoM 34 style, no `-ktx` artifact needed |
| `.apply { … }` | Runs the block on the instance and returns the instance | Configure-then-return in one expression |
| `useEmulator(host, port)` | All calls from this client go to the local emulator | Only when the flag is on |

**What can go wrong here**

| Symptom | Cause | Fix |
|---|---|---|
| `IllegalStateException: Cannot call useEmulator() after instance has already been initialized` | Someone called `FirebaseFirestore.getInstance()` directly and used it **before** Hilt's provider ran | Never call `getInstance()` outside this module. Search the project for `getInstance()` |
| `IllegalStateException: Default FirebaseApp is not initialized` | `google-services.json` missing or the plugin isn't applied | Check `alias(libs.plugins.google.services)` in `app/build.gradle.kts` and the file in `app/` |
| Sign-in works but every call hits `10.0.2.2` and times out | Flag left on and the emulator isn't running | Flip the flag or run `firebase emulators:start` |

> The "full" module with Functions, Storage and Messaging is in [../backend/13_android_integration.md § 2](../backend/13_android_integration.md#2-firebasemodule-replace-the-auth-guides-version). Add those providers when those features arrive. Don't add unused clients now.

---

### Step 6.3: `FirestorePaths`, collection names in one place

`core/firebase/FirestorePaths.kt`:

```kotlin
package com.example.dukkanapp.core.firebase

/**
 * Firestore collection names. A typo in a path string creates a NEW collection silently,
 * so every path is written exactly once, here. Must match firestore.rules (doc 05).
 */
object FirestorePaths {
    const val USERS = "users"

    /** Subcollection of users/{uid}: one document per app install. */
    const val DEVICES = "devices"
}
```

**Why `core/firebase` and not `features/auth`:** other features (address, cart, orders) will add their collections here, and the rules file is one global file too.

---

### Step 6.4: Error mapper, two missing codes

Open `core/error/mapper/AppFirebaseExceptionMapper.kt`.

#### 6.4.1 Add the codes to `AuthErrorCode`

```kotlin
    const val PASSWORD_DOES_NOT_MEET_REQUIREMENTS = "ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS"
    const val MISSING_EMAIL = "ERROR_MISSING_EMAIL"
```

#### 6.4.2 Map them in `mapAuth`, inside the `when (e.errorCode)`

```kotlin
            AuthErrorCode.PASSWORD_DOES_NOT_MEET_REQUIREMENTS -> AppException.Auth.PasswordRequirementsNotMet(e)
            AuthErrorCode.MISSING_EMAIL -> AppException.Auth.InvalidEmail(e)
```

| Code | When Firebase sends it | Before this fix | After |
|---|---|---|---|
| `ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS` | You turned on a password policy in **enforce** mode (doc 01 Part A § 7) and the password breaks it | `Unexpected` → "Something went wrong" + a crash report | `PasswordRequirementsNotMet` → `WeakPassword` → "This password is too weak…" |
| `ERROR_MISSING_EMAIL` | `sendPasswordResetEmail("")` | `Unexpected` | `InvalidEmail` → "Enter a valid email" |

`AppException.Auth.PasswordRequirementsNotMet` already exists and `DefaultFailureMapper` already maps it, so nothing else changes. That is Open/Closed at work: one new line per code.

---

### Step 6.5: Fix two bugs in the Flow guards

Open `core/error/guard/guardException.kt`. Two `Flow` helpers have bugs that will matter as soon as you use a listener.

#### Bug 1: `Flow.guardException()` swallows cancellation

```kotlin
// today
fun <T> Flow<T>.guardException(): Flow<T> =
    catch { e -> if (e is CancellationException) e else throw AppFirebaseExceptionMapper.map(e) }
```

When `e` is a `CancellationException`, the lambda just **returns** `e`. A returned value inside `catch { }` is ignored, so the exception is swallowed and the flow completes as if nothing happened. Rethrow it:

```kotlin
/** Same contract for real-time listeners (`snapshots()`). */
fun <T> Flow<T>.guardException(): Flow<T> =
    catch { e -> throw if (e is CancellationException) e else AppFirebaseExceptionMapper.map(e) }
```

#### Bug 2: `Flow.guardLocalException()` uses the Firebase mapper

```kotlin
// today
fun <T> Flow<T>.guardLocalException(): Flow<T> =
    catch { e -> throw e as? CancellationException ?: AppFirebaseExceptionMapper.map(e) }
```

A DataStore `IOException` goes through the **Firebase** mapper and becomes `Network.NoConnection` ("No internet connection") instead of `Storage.Io`. Fix:

```kotlin
fun <T> Flow<T>.guardLocalException(): Flow<T> =
    catch { e -> throw e as? CancellationException ?: AppLocalExceptionMapper.map(e) }
```

---

### Step 6.6: `AppCollectEffect` should use `Main.immediate`

`core/common/mvi/AppCollectEffect.kt`. The comment says `Main.immediate` but the code says `Dispatchers.Main`:

```kotlin
            // Main.immediate: an effect is never lost between emission and a recomposition.
            withContext(Dispatchers.Main.immediate) {
                effect.collect { currentOnEffect(it) }
            }
```

**Why it matters for Firebase:** after `signInWithEmail` succeeds, the ViewModel sends `NavigateToHome`. With plain `Main`, delivery is posted to the next frame. If a configuration change (rotation, language switch) happens in between, the collector is cancelled and restarted, and the effect can arrive while the old screen is being torn down. `Main.immediate` handles it right away when you're already on the main thread.

---

### Step 6.7: Build

```bash
./gradlew :app:assembleDebug
```

Expected: success. If `BuildConfig` is red in the IDE, run **Build → Rebuild Project** once (it's a generated class).

---

### Check

- [ ] `BuildConfig.USE_FIREBASE_EMULATORS` exists in both build types.
- [ ] `FirebaseModule` uses `Firebase.auth` / `Firebase.firestore` / `Firebase.installations`, each `@Singleton`.
- [ ] No `getInstance()` call left anywhere else (`grep -rn "getInstance()" app/src/main/java`).
- [ ] `FirestorePaths.USERS` and `FirestorePaths.DEVICES` exist.
- [ ] Two new codes mapped in `AppFirebaseExceptionMapper`.
- [ ] Both Flow guards fixed. `AppCollectEffect` uses `Main.immediate`.
- [ ] The app builds and still runs language → onboarding → auth screens.


---

## Part C: Domain Layer (Models, Repository Interfaces, Use Cases)

> **Coding?** Follow [doc 04](04_build_guide_tdd.md) Part B: same code, in order, with a unit test after each file. This doc explains the why. One difference: there, `SyncSignedInUserUseCase` and `SignOutUseCase` don't use `DeviceRepository` yet (it comes later, see doc 04 "Later").

**You write:** everything under `features/auth/domain/`.
**Rule for this whole doc:** no `android.*`, no `com.google.firebase.*` import. If the IDE suggests one, stop: something belongs in `data`.
**After this doc:** the project **won't compile** until doc 02 Part D/09 implement the new repository methods. That's expected. Write 07 → 08 → 09 in one go.

---

### In simple words: the domain layer

**In one sentence:** the domain is the pure Kotlin heart of the feature: the models (what a user is), the repository interfaces (what we need, not how), and the use cases (one user action each).

**An everyday comparison.** A restaurant kitchen:

- The menu (repository interfaces) lists what the kitchen can do, not how it is done.
- Each recipe (use case) is one dish. "Sign up" is a recipe with 5 steps.
- The ingredient list (models) says what goes in: `AuthUser`, `NewUserProfile`…
- The chef follows the recipe without knowing which supplier (Firebase) delivers.

**The flow (`SignUpWithEmailUseCase`, a Facade over 5 steps):**

```text
SignUpWithEmailUseCase(Params(fullName, email, password, marketingOptIn))
   │
   ├─1─► authRepository.signUpWithEmail(...)   create account + set name
   │        Failure (e.g. EmailAlreadyInUse) → returned as is, stop here
   │        Success → the account exists: nothing below may fail sign-up
   ├─2─► sendEmailVerification(languageCode)    → emailSent = true / false
   ├─3─► sessionRepository.setRememberMe(true)
   ├─4─► syncSignedInUser(user, NewUserProfile.fromFullName(...))   best effort, max 5 s
   ▼
AppResult.Success(SignUpOutcome(user, verificationEmailSent))
```

**The steps, following Amira (`amira@example.com`):**

1. Amira fills 02.3: "Amira Ben Salah", her email, a password, and ticks "Send me deals". `SignUpViewModel` builds `SignUpWithEmailUseCase.Params`. Its `toString()` hides the password.
2. The use case reads the app language (for example `"fr"`), for the email template.
3. It calls `AuthRepository.signUpWithEmail`. If the email is already registered, the failure goes straight back to the ViewModel.
4. On success, it sends the verification email. If only the email fails, sign-up still succeeds: `verificationEmailSent = false`, so 02.6 lets her resend at once.
5. It saves Remember Me = `true` (02.3 has no checkbox).
6. It calls `SyncSignedInUserUseCase` with `NewUserProfile.fromFullName("Amira Ben Salah", true)`: first name "Amira", last name "Ben Salah". This never fails the sign-up and waits at most 5 s.
7. Her `AuthUser` has `providerIds = ["password"]` and `isEmailVerified = false`, so `needsEmailVerification` is `true`: the app opens 02.6.

**Key words:**

| Word | Simple meaning |
|---|---|
| Model | A plain Kotlin class that holds data, e.g. `AuthUser` |
| Repository interface | A list of what the domain needs. The data layer writes the real code |
| Use case | One class for one user action, called like a function |
| Sealed type | A closed list of cases, e.g. `SocialCredential` = `Google` or `Facebook`. The compiler checks every case |
| Best effort | Try it, but never block or fail the main action if it doesn't work |
| Outcome | A result with extra info, e.g. `SignInOutcome.isNewUser` |

**What to remember:**

- No `android.*` or `com.google.firebase.*` import in the domain.
- One use case = one user action. A use case that only forwards one call is still useful.
- Once the account exists, nothing may turn sign-up into a failure.
- Adding Apple later = one new `SocialCredential` case, not a new method on every layer.
- After this part the project won't compile until Parts D and E exist. That's expected.

The details are in Steps 7.1 to 7.4 below.

---

### Step 7.1: Models

#### 7.1.1 `AuthProvider`: provider ids as constants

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

#### 7.1.2 `AuthUser` (change the existing file)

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

After this change, fix the compile errors where `photUrl` was used (only the placeholder repository, which doc 02 Part D replaces).

#### 7.1.3 `SocialCredential`: a sealed type (Open/Closed)

`domain/model/SocialCredential.kt`:

```kotlin
package com.example.dukkanapp.features.auth.domain.model

/**
 * A token from Google or Facebook, ready to be exchanged for a Firebase session.
 * The screen obtains it (needs an Activity), the repository exchanges it (doc 02 Part D).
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

#### 7.1.4 `SignInOutcome` and `SignUpOutcome`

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

#### 7.1.5 `NewUserProfile`: what only sign-up knows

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

### Step 7.2: Repository interfaces

#### 7.2.1 `AuthRepository` (replace the file)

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

    /** Local only, instant, can't fail. Does not sign out of Google/Facebook (doc 03 Parts E, F). */
    fun signOut()
}
```

#### 7.2.2 `UserRepository` (replace the file)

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

#### 7.2.3 `DeviceRepository`: unchanged

Keep the existing file (`registerCurrentDevice(uid, languageCode)`, `unregisterCurrentDevice(uid)`).

#### 7.2.4 `SessionRepository` (fix the name)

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

> **Why no `AppResult` here?** DataStore failures (disk full) are rare and there's nothing useful to show. The implementation (doc 02 Part D) catches them and falls back to safe defaults. Interface Segregation: callers get a simple API.

---

### Step 7.3: Use cases

All use cases go in `domain/usecase/`. Each has an `@Inject constructor`, so Hilt builds them without a module. Where the shape fits (`suspend`, one parameter, returns `AppResult`), they implement `core.usecase.UseCase<P, R>`.

#### 7.3.1 `SyncSignedInUserUseCase`: the shared best-effort step (Facade)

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
| `withTimeoutOrNull(5_000)` | Runs the block, cancels it after 5 s and returns `null` | A Firestore write's `Task` only completes when the **server** confirms. Offline, that's never (services doc 03 § 6). The user must not wait on a spinner for a background sync |
| What happens to the write on timeout? | The `await()` is cancelled, **the write isn't**: it stays in Firestore's local queue and is sent when the network returns | The best of both: no waiting, no lost write (except transactions, which need the network: they retry on the next sign-in) |
| `coroutineScope { async … async … }` | Profile and device writes run **in parallel** | Two independent network calls: total time ≈ the slower one, not the sum |
| `coroutineScope` | If one `async` *throws*, the other is cancelled | Repositories never throw (they return `AppResult`), so in practice both always finish |

#### 7.3.2 `SignUpWithEmailUseCase` (Facade over 5 steps)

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

#### 7.3.3 `SignInWithEmailUseCase`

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

#### 7.3.4 `SignInWithSocialUseCase` (Google **and** Facebook)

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

#### 7.3.5 Email verification use cases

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

#### 7.3.6 `SendPasswordResetEmailUseCase`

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

#### 7.3.7 Session use cases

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

/** Where does this user belong right now? Used by app start (doc 03 Part C). */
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

### Step 7.4: Update the contract in doc 00

`SignUpOutcome` was added in this doc. The full list is in [00 § 5](00_README.md#5-the-class-contract-names-used-in-every-doc).

---

### Check

- [ ] No file under `domain/` imports `android.*` or `com.google.firebase.*`.
- [ ] `AuthUser.photoUrl` (typo fixed), `email: String?`, `needsEmailVerification`, `firstName`.
- [ ] `SocialCredential`, `SignInOutcome`, `SignUpOutcome`, `NewUserProfile`, `AuthProvider` exist.
- [ ] `SessionRepository.setRememberMe` is camelCase.
- [ ] 10 use cases in `domain/usecase/`, each with `@Inject constructor`.
- [ ] Every `Params` holding a password overrides `toString()`.
- [ ] You can explain why `withTimeoutOrNull` doesn't lose the Firestore write.


---

## Part D: Data Layer, Firebase Auth (Data Source, Mappers, Repositories)

> **Coding?** Follow [doc 04](04_build_guide_tdd.md) Part C: same code, in order, with a unit test after each file. This doc explains the why.

**You write:** `data/datasource/remote/AuthRemoteDataSource.kt`, `data/mapper/AuthUserMapper.kt`, `data/mapper/SocialCredentialMapper.kt`, `data/repository/AuthRepositoryImpl.kt` (replace the placeholder), `data/datasource/local/SessionLocalDataSource.kt`, `data/repository/SessionRepositoryImpl.kt`.
**Read first:** services doc 02 (what each `FirebaseAuth` call does and throws), doc 02 Part A § 3 (the two guards).

```
AuthRepositoryImpl ──uses──► AuthRemoteDataSource ──uses──► FirebaseAuth
       │ guardFailure            │ guardException
       │ → AppResult             │ → value or AppException
       └── AuthUserMapper / SocialCredentialMapper (FirebaseUser → AuthUser, SocialCredential → AuthCredential)
```

---

### In simple words: the Firebase Auth data layer

**In one sentence:** these classes do the real talking with Firebase Auth (and DataStore for Remember Me), then translate the answers into the domain's language: `AuthUser` and `AppResult`.

**An everyday comparison.** A post office:

- `AuthRemoteDataSource` is the only clerk allowed to call the head office (`FirebaseAuth`).
- The mappers are translators: they copy the head office's form into our simpler form.
- `AuthRepositoryImpl` is the counter manager: whatever happens, the customer gets a clear receipt (`AppResult`), never a thrown problem.
- Remember Me is a small note kept in a drawer (DataStore).

**The flow (Continue with Google):**

```text
AuthRepositoryImpl.signInWithSocial(SocialCredential.Google(idToken))
   │  failureMapper.guardFailure { }
   ├─► credential.toFirebaseCredential()      SocialCredentialMapper, no network
   ├─► remote.signInWithCredential(...)       AuthRemoteDataSource, guardException { await() }
   │        └─► FirebaseAuth.signInWithCredential   (network)
   ├─► result.user.toAuthUser()               AuthUserMapper: FirebaseUser → AuthUser
   ▼
AppResult<SignInOutcome(user, isNewUser)>

Remember Me:  SessionRepositoryImpl ─► SessionLocalDataSource ─► DataStore (REMEMBER_ME)
```

**The steps, following Amira:**

1. The screen gets a Google ID token (doc 03 Part E). The use case calls `AuthRepositoryImpl.signInWithSocial(SocialCredential.Google(idToken))`.
2. `toFirebaseCredential()` turns it into `GoogleAuthProvider.getCredential(idToken, null)`. No network yet.
3. `AuthRemoteDataSource.signInWithCredential` calls Firebase and waits with `await()`. Any exception becomes an `AppException` inside `guardException`.
4. `toAuthUser()` builds her `AuthUser`. It removes the `"firebase"` entry, so `providerIds = ["google.com"]`, and turns the photo `Uri` into a `String`.
5. If this sign-in created her account, `isNewUser` is `true` and the app shows All set (02.5). Otherwise, Home.
6. The use case saves Remember Me through `SessionRepositoryImpl` → `SessionLocalDataSource` → DataStore. If the flag can't be read later, the answer is `false` (the safe choice).
7. If her token was expired, Firebase throws, and she gets an `AppResult.Failure` and a toast, never a crash.

**Key words:**

| Word | Simple meaning |
|---|---|
| Data source | A thin class over one SDK: one Firebase call per method |
| `await()` | Pause until Firebase answers, without blocking the screen. Throws if Firebase failed |
| Mapper | A function that turns one type into another, e.g. `FirebaseUser.toAuthUser()` |
| `AuthCredential` | A Google or Facebook token wrapped for Firebase |
| DataStore | Android's small key-value storage on the phone |
| `isNewUser` | `true` when this sign-in just created the account |

**What to remember:**

- `AuthRemoteDataSource` is the only class that touches `FirebaseAuth`.
- Call `setLanguageCode` right before each email send.
- Every `AuthRepositoryImpl` method is one `guardFailure { }` and never throws.
- `signOut()` is local and instant. It can't fail.
- When in doubt, Remember Me answers `false`: one extra login is better than a session left open on a shared phone.

The details are in Steps 8.1 to 8.7 below.

---

### Step 8.1: `AuthRemoteDataSource`, the only class that touches `FirebaseAuth`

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

#### Line by line

| Code | What it does | Why written this way |
|---|---|---|
| `@Inject constructor(private val auth: FirebaseAuth)` | Hilt passes the singleton from `FirebaseModule` | DIP: this class never calls `getInstance()`, so the emulator switch and tests work |
| `val currentUser get() = auth.currentUser` | A **getter**, evaluated on every read | A stored `val` would capture the user once and never see sign-in/sign-out |
| `guardException { … }` | Runs the block; any exception → `AppException` | The single `try/catch` of the data layer (doc 02 Part A § 3.1) |
| `.await()` | Suspends until the Firebase `Task` completes, returns its result or **throws its exception** | That thrown exception is what `guardException` maps |
| `.user ?: throw AppException.Auth.NoCurrentUser()` | `AuthResult.user` is declared nullable | After a successful sign-in it's never null in practice. If it ever is, we get a clean "session expired" failure instead of a `!!` crash (doc 02 Part A § 6 rule 2) |
| `userProfileChangeRequest { this.displayName = displayName }` | Builder DSL from `firebase-auth` | `this.` is needed because the parameter has the same name as the builder property |
| `suspend fun updateDisplayName(...) { guardException { … } }` | Block body, returns `Unit` | `Task<Void>.await()` returns `Void?`. A block body hides that Java type from callers |
| `auth.setLanguageCode(languageCode)` **before** sending | Firebase uses this language for the template ("ar", "fr", "en") | Must be set before **each** send: another call may have changed it, and it isn't saved between launches |
| `requireUser().reload().await(); requireUser()` | Reloads on the server, then reads `currentUser` **again** | The fresh data is in `auth.currentUser`. Reading it again also catches the case where reload discovered the user was deleted (then `reload()` throws first) |
| `fun signOut() = auth.signOut()` | Not `suspend`, no guard | Local only: clears the disk cache, fires auth-state listeners. Can't fail |
| `private fun requireUser()` | Throws `NoCurrentUser` when signed out | Mapped to `AppFailure.Auth.SessionExpired` → "Your session has expired. Please log in again." |

#### What each method can throw (after `guardException`)

| Method | `AppException` you can get | Typical cause |
|---|---|---|
| `createUser` | `Auth.EmailAlreadyInUse`, `Auth.WeakPassword`, `Auth.PasswordRequirementsNotMet`, `Auth.InvalidEmail`, `Auth.OperationNotAllowed`, `Network.NoConnection`, `Network.TooManyRequests` | Email taken; < 6 chars (Firebase's own minimum); policy; provider disabled in console |
| `updateDisplayName` | `Network.*`, `Auth.InvalidUserToken`, `Auth.UserTokenExpired` | Rare right after sign-up |
| `signInWithEmail` | `Auth.InvalidCredential` (wrong password **or** unknown email, D8), `Auth.InvalidEmail`, `Auth.UserDisabled`, `Network.TooManyRequests` (many wrong attempts), `Network.NoConnection` | |
| `signInWithCredential` | `Auth.AccountExistsWithDifferentCredential` (Facebook, email used by another method), `Auth.InvalidCredential` (expired/forged token), `Auth.UserDisabled`, `Auth.OperationNotAllowed` (provider off), `Network.*` | Doc 03 Parts E, F |
| `sendEmailVerification` | `Auth.NoCurrentUser`, `Network.TooManyRequests` (resend too fast), `Auth.UserDisabled`, `Auth.UserNotFound` | The 60 s cooldown on 02.6 prevents most rate limits |
| `reloadCurrentUser` | `Auth.NoCurrentUser`, `Auth.UserNotFound` / `Auth.UserDisabled` (account deleted or disabled in the console), `Auth.UserTokenExpired`, `Network.NoConnection` | |
| `sendPasswordResetEmail` | `Auth.InvalidEmail`, `Network.*`. **Not** `UserNotFound` while enumeration protection is on | |

---

### Step 8.2: `AuthUserMapper`, `FirebaseUser` → `AuthUser`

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

### Step 8.3: `SocialCredentialMapper`: domain token → Firebase credential (Strategy)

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

### Step 8.4: `AuthRepositoryImpl` (replace the placeholder)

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

#### Line by line

| Code | Why |
|---|---|
| `failureMapper: AppFailureMapper` injected | Bound to `DefaultFailureMapper` in `ErrorModule`. In tests you pass a lambda (`AppFailureMapper { AppFailure.Unknown }`), since it's a `fun interface` |
| `failureMapper.guardFailure { … }` | `guardFailure` is an **extension on `AppFailureMapper`**, so it's called on the instance |
| One `guardFailure` per method | The repository contract: never throws (doc 02 Part A § 3.2) |
| Inner `guardFailure` for `updateDisplayName` | Turns a failure into an ignored `AppResult.Failure` instead of an exception that would fail the whole sign-up. It still goes through `DefaultFailureMapper`, so an *unexpected* failure is reported |
| `user.toAuthUser()` **after** `updateDisplayName` | `updateProfile` updates the same `FirebaseUser` object in memory, so the mapped user already has the name |
| `result.additionalUserInfo?.isNewUser == true` | `additionalUserInfo` is nullable. `== true` turns "unknown" into `false`: worst case, an existing user doesn't see All set again |
| `override fun signOut() = remote.signOut()` | No `AppResult`: nothing can fail |

> **Why is `toAuthUser()` called inside `guardFailure`?** Mapping is code too. If a future mapper change throws (say, a `require`), the error becomes `AppFailure.Unknown` + a crash report, not a crash.

---

### Step 8.5: Remember Me storage, `SessionLocalDataSource`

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

### Step 8.6: `SessionRepositoryImpl`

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

### Step 8.7: Compile check

Don't bind anything yet: `AuthModule` gets all four bindings in doc 02 Part E (Step 9.7). `AuthRepositoryImpl` is already bound there today, so the project compiles once doc 02 Part E's `UserRepositoryImpl` exists. If you want to build now, temporarily comment out the use cases that need `UserRepository`.

---

### Check

- [ ] `AuthRemoteDataSource` is the only file importing `com.google.firebase.auth.FirebaseAuth` (besides `FirebaseModule`).
- [ ] Every data-source method wraps its Firebase call in `guardException`. No `!!`.
- [ ] `setLanguageCode` is called right before each email send.
- [ ] `toAuthUser()` filters the `"firebase"` provider and falls back to the provider email.
- [ ] Every `AuthRepositoryImpl` method is a single `failureMapper.guardFailure { }`.
- [ ] The placeholder `notImplemented()` is gone.
- [ ] `SessionRepositoryImpl.isRememberMeEnabled()` returns `false` on error.


---

## Part E: Data Layer, Firestore (`users/{uid}`, `devices`) and DI

> **Coding?** Follow [doc 04](04_build_guide_tdd.md) Part D: same code, in order, with a unit test after each file. This doc explains the why. One difference: there, only `users/{uid}` is built; the device document comes later (doc 04 "Later").

**You write:** `data/mapper/UserFirestoreMapper.kt`, `data/datasource/remote/UserRemoteDataSource.kt`, `data/repository/UserRepositoryImpl.kt`, `data/device/DeviceInfoProvider.kt`, `data/datasource/remote/DeviceRemoteDataSource.kt`, `data/repository/DeviceRepositoryImpl.kt`, `di/AuthModule.kt` (complete).
**Read first:** services doc 03 (writes, transactions, offline), and the schema in [../backend/04_customer_collections.md § 1](../backend/04_customer_collections.md#1-usersuid-extended) and the auth guide's devices table (repeated in § 9.4 below).

What the auth screens write:

```
users/{uid}                                   created on first sign-in, synced on every later one
   email, displayName, firstName, lastName, photoUrl, authProviders, languageCode,
   marketingNotificationsEnabled, createdAt, updatedAt, lastLoginAt
users/{uid}/devices/{installationId}          one per app install, deleted on sign-out
   platform, deviceName, manufacturer, model, osVersion, sdkInt,
   appVersionName, appVersionCode, languageCode, timeZone, updatedAt   (fcmToken: later, push feature)
```

Server-only fields (`tier`, `referralCode`, `freeDeliveriesLeft`…) are **not** written by the app. The Cloud Function `onUserCreated` adds them later (Blaze plan). Until then they are simply missing, and code that reads them must use defaults.

---

### In simple words: the Firestore data layer and DI

**In one sentence:** after every sign-in, the app saves the customer's profile in `users/{uid}` and this phone in `users/{uid}/devices/{installationId}`; then `AuthModule` tells Hilt which real class goes with each interface.

**An everyday comparison.** The shop's customer file cabinet:

- On the first visit, you write a full card: name, opt-in, the date of creation.
- On every next visit, you only update "last visit", language and email. You never overwrite the name: she may have changed it herself.
- One small extra card per phone she uses. You throw it away when she signs out.
- Hilt is the manager who knows which employee does which job (`AuthRepository` → `AuthRepositoryImpl`).

**The flow:**

```text
SyncSignedInUserUseCase (after every sign-in)
   ├─► UserRepositoryImpl.createOrSyncProfile(user, languageCode, newProfile)
   │      builds 2 maps: toNewUserDocument(...) and toSyncFields(...)
   │      └─► UserRemoteDataSource.createOrUpdate     (a transaction)
   │             document exists?  no  → set(newDocument)   createdAt = server time
   │                               yes → update(syncFields) names and photo untouched
   └─► DeviceRepositoryImpl.registerCurrentDevice     (later: doc 04 "Later")
          └─► DeviceRemoteDataSource.upsert → set(..., SetOptions.merge())

AuthModule (@Binds):  AuthRepository    → AuthRepositoryImpl
                      UserRepository    → UserRepositoryImpl
                      DeviceRepository  → DeviceRepositoryImpl
                      SessionRepository → SessionRepositoryImpl
```

**The steps, following Amira:**

1. Amira finishes sign-up. `SyncSignedInUserUseCase` calls `UserRepositoryImpl.createOrSyncProfile`.
2. The repository builds both maps, because only the server knows if her document already exists.
3. `UserRemoteDataSource` runs a transaction. It reads `users/{uid}`: missing, so it writes the full document (first name "Amira", last name "Ben Salah", `marketingNotificationsEnabled = true`, `createdAt` = server time).
4. Next week she logs in again. The document exists, so only `email`, `authProviders`, `languageCode`, `updatedAt` and `lastLoginAt` change. A name she edited in Edit profile stays.
5. Device (later): `DeviceRemoteDataSource` gets this install's id and writes her device document with merge, which keeps `fcmToken`. On sign-out, the document is deleted.
6. Offline: the transaction fails (it needs the network). The error is ignored and the next sign-in tries again.
7. When `LoginViewModel` is created, Hilt reads `AuthModule` to know which `Impl` to give for each repository. Data sources and use cases need no binding: they have `@Inject constructor`.

**Key words:**

| Word | Simple meaning |
|---|---|
| Document | One record in Firestore, e.g. `users/{uid}` |
| Transaction | Read then write as one block. If the data changed meanwhile, Firestore runs it again |
| `serverTimestamp()` | "Use the server's clock", not the phone's |
| Merge (`SetOptions.merge()`) | Write these keys only, keep the others |
| Installation id | A stable id for this app install, from `FirebaseInstallations` |
| `@Binds` | Tells Hilt: "when someone asks for this interface, give this class" |

**What to remember:**

- Maps to write, data classes to read.
- Field names in `UserFields` must match the rules' whitelist. An unknown key means `PERMISSION_DENIED`.
- The profile is created once, then only the fields Auth owns are synced.
- `createdAt` comes only from `FieldValue.serverTimestamp()`.
- A missing `@Binds` line gives `[Dagger/MissingBinding]` at build time.

The details are in Steps 9.1 to 9.8 below.

---

### Step 9.1: `UserFirestoreMapper`: field names and maps

`features/auth/data/mapper/UserFirestoreMapper.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.mapper

import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.google.firebase.firestore.FieldValue

/** Field names of users/{uid}. Must match the whitelist in firestore.rules (doc 05). */
object UserFields {
    const val EMAIL = "email"
    const val DISPLAY_NAME = "displayName"
    const val FIRST_NAME = "firstName"
    const val LAST_NAME = "lastName"
    const val PHOTO_URL = "photoUrl"
    const val AUTH_PROVIDERS = "authProviders"
    const val LANGUAGE_CODE = "languageCode"
    const val MARKETING_NOTIFICATIONS_ENABLED = "marketingNotificationsEnabled"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
    const val LAST_LOGIN_AT = "lastLoginAt"
}

/** Rule limits (validUser in firestore.rules). Longer values would make the whole write fail. */
private const val MAX_NAME_LENGTH = 50
private const val MAX_DISPLAY_NAME_LENGTH = 101

/** The full document, written once when users/{uid} doesn't exist yet. */
fun AuthUser.toNewUserDocument(languageCode: String, profile: NewUserProfile): Map<String, Any?> =
    buildMap {
        putAll(toSyncFields(languageCode))
        put(UserFields.DISPLAY_NAME, displayName?.take(MAX_DISPLAY_NAME_LENGTH))
        put(UserFields.FIRST_NAME, profile.firstName?.take(MAX_NAME_LENGTH))
        put(UserFields.LAST_NAME, profile.lastName?.take(MAX_NAME_LENGTH))
        put(UserFields.PHOTO_URL, photoUrl)
        put(UserFields.MARKETING_NOTIFICATIONS_ENABLED, profile.marketingOptIn)
        put(UserFields.CREATED_AT, FieldValue.serverTimestamp())
    }

/** What Auth owns and may change between sign-ins. Never names or photo (Edit profile owns them). */
fun AuthUser.toSyncFields(languageCode: String): Map<String, Any?> = buildMap {
    // Omitted, not null, when unknown: the rule compares it with the token's email.
    email?.let { put(UserFields.EMAIL, it) }
    put(UserFields.AUTH_PROVIDERS, providerIds)
    put(UserFields.LANGUAGE_CODE, languageCode)
    put(UserFields.UPDATED_AT, FieldValue.serverTimestamp())
    put(UserFields.LAST_LOGIN_AT, FieldValue.serverTimestamp())
}
```

#### Why maps and not a `data class UserDto`?

| Need | `Map<String, Any?>` | data class |
|---|---|---|
| Write only **some** fields (sync) | ✓ just the keys you put | ✗ writes every property (would erase `firstName` with `null`) |
| `FieldValue.serverTimestamp()` | ✓ any value | needs `@ServerTimestamp` + `Date?` field, null on create only |
| Match the rules' `hasOnly([...])` whitelist exactly | ✓ you see every key | ✗ a new property silently adds a key → `PERMISSION_DENIED` |
| Reading a document | clumsy | ✓ `toObject<UserDto>()` |

So: **maps to write, data classes to read**. Profile reading (Home greeting, Account) comes with those features.

#### Line by line

| Code | Why |
|---|---|
| `object UserFields` | One spelling per field. A typo would create a new field the rules reject |
| `buildMap { }` | Standard-library builder: a read-only `Map` built with `put` calls |
| `putAll(toSyncFields(...))` | The new document is "sync fields + creation-only fields". No duplicated keys |
| `.take(50)` | `"Amira Ben Salah …"` longer than the rule's limit would make the **whole** create fail with `PERMISSION_DENIED`. Truncating a name is better than having no profile |
| `FieldValue.serverTimestamp()` | A placeholder the **server** replaces with its own time. The rule `createdAt == request.time` only passes with this, never with a phone clock |
| `email?.let { put(...) }` | Facebook users may have no email. Writing `"email": null` fails the rule's email check. Leaving the key out lets the fixed rule in doc 05 accept it |

---

### Step 9.2: `UserRemoteDataSource`, the transaction

`features/auth/data/datasource/remote/UserRemoteDataSource.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.datasource.remote

import com.example.dukkanapp.core.error.guard.guardException
import com.example.dukkanapp.core.firebase.FirestorePaths
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/** The only class that reads or writes users/{uid}. */
class UserRemoteDataSource @Inject constructor(
    private val firestore: FirebaseFirestore,
) {
    /**
     * Creates the document when it's missing, otherwise updates [syncFields] only.
     * In a transaction, so two devices signing in at once can't both "create".
     */
    suspend fun createOrUpdate(
        uid: String,
        newDocument: Map<String, Any?>,
        syncFields: Map<String, Any?>,
    ) {
        guardException {
            val ref = userDocument(uid)
            firestore.runTransaction { transaction ->
                val exists = transaction.get(ref).exists()
                if (exists) transaction.update(ref, syncFields) else transaction.set(ref, newDocument)
                null
            }.await()
        }
    }

    private fun userDocument(uid: String): DocumentReference =
        firestore.collection(FirestorePaths.USERS).document(uid)
}
```

#### Line by line

| Code | What it does | Why |
|---|---|---|
| `firestore.collection("users").document(uid)` | Builds a **reference** (a path). No network | The doc id is the Auth `uid`, so the rule `isOwner(userId)` is just `request.auth.uid == userId` |
| `firestore.runTransaction { transaction -> … }` | Runs the block on a background thread, **on the server's latest data**. If the document changed meanwhile, Firestore re-runs the block (up to 5 times) | Read-then-write must be atomic |
| `transaction.get(ref)` | Reads inside the transaction. **All reads must come before any write** | Firestore's transaction rule, otherwise `IllegalStateException` |
| `.exists()` | `false` when the document was never created | First sign-in, **or** a previous create that never reached the server: it heals itself (D3) |
| `transaction.update(ref, syncFields)` | Changes only these keys, keeps the rest | `update` on an existing doc can't touch `createdAt` (rule: `createdAt` may never change) |
| `transaction.set(ref, newDocument)` | Writes the full new document | The rule's `create` branch: `hasOnly`, `emailMatchesToken`, `createdAt == request.time` |
| `null` at the end | The block's return value becomes the `Task` result | We need no result. `null` avoids returning the `Transaction` object |
| `.await()` | Suspends until the server commits | A transaction needs the network. Offline it fails (`UNAVAILABLE`), and `SyncSignedInUserUseCase` ignores that and retries next sign-in |

#### What it can throw (after `guardException`)

| `AppException` | When |
|---|---|
| `Firestore.PermissionDenied` | Rules reject the write: a key not in the whitelist, a name over 50 chars, email ≠ token email, rules not deployed, or signed out |
| `Firestore.Unavailable` | Offline, or Firestore was never **created** in the console (doc 01 Part A § 3) |
| `Firestore.Aborted` | Lost 5 races in a row (practically never for one user doc) |
| `Firestore.Unauthenticated` | The token is invalid (e.g. account deleted) |
| `Unexpected` | `IllegalArgumentException` from an empty `uid` path (a bug, reported) |

---

### Step 9.3: `UserRepositoryImpl`

`features/auth/data/repository/UserRepositoryImpl.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.core.error.guard.guardFailure
import com.example.dukkanapp.core.error.mapper.AppFailureMapper
import com.example.dukkanapp.features.auth.data.datasource.remote.UserRemoteDataSource
import com.example.dukkanapp.features.auth.data.mapper.toNewUserDocument
import com.example.dukkanapp.features.auth.data.mapper.toSyncFields
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.features.auth.domain.repository.UserRepository
import javax.inject.Inject

class UserRepositoryImpl @Inject constructor(
    private val remote: UserRemoteDataSource,
    private val failureMapper: AppFailureMapper,
) : UserRepository {

    override suspend fun createOrSyncProfile(
        user: AuthUser,
        languageCode: String,
        newProfile: NewUserProfile?,
    ): EmptyResult = failureMapper.guardFailure {
        // A first Google/Facebook sign-in has no form: names come from the provider.
        val profile = newProfile ?: NewUserProfile.fromFullName(user.displayName)
        remote.createOrUpdate(
            uid = user.uid,
            newDocument = user.toNewUserDocument(languageCode, profile),
            syncFields = user.toSyncFields(languageCode),
        )
    }
}
```

**Why build both maps every time?** The repository can't know which branch the transaction will take (only the server knows if the doc exists). Building a small map is free. A second round trip to ask first would not be.

---

### Step 9.4: `DeviceInfoProvider`: an Adapter over Android APIs

`features/auth/data/device/DeviceInfoProvider.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.device

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.example.dukkanapp.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.TimeZone
import javax.inject.Inject

/** What we store about this install in users/{uid}/devices/{installationId}. */
data class DeviceInfo(
    val platform: String,
    val deviceName: String,
    val manufacturer: String,
    val model: String,
    val osVersion: String,
    val sdkInt: Int,
    val appVersionName: String,
    val appVersionCode: Int,
    val timeZone: String,
)

/** Interface so the data source can be tested with a fixed DeviceInfo. */
interface DeviceInfoProvider {
    fun current(): DeviceInfo
}

class AndroidDeviceInfoProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : DeviceInfoProvider {

    override fun current(): DeviceInfo = DeviceInfo(
        platform = PLATFORM,
        deviceName = userDeviceName() ?: "${Build.MANUFACTURER} ${Build.MODEL}",
        manufacturer = Build.MANUFACTURER,
        model = Build.MODEL,
        osVersion = Build.VERSION.RELEASE,
        sdkInt = Build.VERSION.SDK_INT,
        appVersionName = BuildConfig.VERSION_NAME,
        appVersionCode = BuildConfig.VERSION_CODE,
        timeZone = TimeZone.getDefault().id,
    )

    /** The name set in Settings → About phone (Android 7.1+). May be personal: owner-only data. */
    private fun userDeviceName(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
                ?.takeIf { it.isNotBlank() }
        } else {
            null
        }

    private companion object {
        const val PLATFORM = "android"
    }
}
```

| Code | Why |
|---|---|
| Interface + Android implementation | **Adapter** pattern + DIP: the data source depends on `DeviceInfoProvider`, not on `android.os.Build` (which you can't set in a unit test) |
| `@ApplicationContext` | Hilt's qualifier for the `Application` context. Never inject an Activity context into a singleton (memory leak) |
| `SDK_INT >= N_MR1` | `Settings.Global.DEVICE_NAME` exists from API 25. Our `minSdk` is 24 |
| `BuildConfig.VERSION_NAME / VERSION_CODE` | From `defaultConfig` in Gradle. Lets the server avoid pushes to app versions that can't open a screen |
| `TimeZone.getDefault().id` | `"Africa/Tunis"`: send pushes at a sensible local hour |

---

### Step 9.5: `DeviceRemoteDataSource`

`features/auth/data/datasource/remote/DeviceRemoteDataSource.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.datasource.remote

import com.example.dukkanapp.core.error.guard.guardException
import com.example.dukkanapp.core.firebase.FirestorePaths
import com.example.dukkanapp.features.auth.data.device.DeviceInfo
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.installations.FirebaseInstallations
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/** users/{uid}/devices/{installationId}: one document per app install. */
class DeviceRemoteDataSource @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val installations: FirebaseInstallations,
) {
    /** Stable for the life of this install; a reinstall or "clear data" gives a new one. */
    suspend fun installationId(): String = guardException { installations.id.await() }

    /** merge: keeps fcmToken, which the push feature writes separately. */
    suspend fun upsert(uid: String, installationId: String, info: DeviceInfo, languageCode: String) {
        guardException {
            deviceDocument(uid, installationId)
                .set(info.toFirestoreFields(languageCode), SetOptions.merge())
                .await()
        }
    }

    suspend fun delete(uid: String, installationId: String) {
        guardException { deviceDocument(uid, installationId).delete().await() }
    }

    private fun deviceDocument(uid: String, installationId: String): DocumentReference =
        firestore.collection(FirestorePaths.USERS).document(uid)
            .collection(FirestorePaths.DEVICES).document(installationId)

    private fun DeviceInfo.toFirestoreFields(languageCode: String): Map<String, Any> = mapOf(
        "platform" to platform,
        "deviceName" to deviceName,
        "manufacturer" to manufacturer,
        "model" to model,
        "osVersion" to osVersion,
        "sdkInt" to sdkInt,
        "appVersionName" to appVersionName,
        "appVersionCode" to appVersionCode,
        "languageCode" to languageCode,
        "timeZone" to timeZone,
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}
```

| Code | Why |
|---|---|
| `installations.id.await()` | `FirebaseInstallations.getId()` returns a `Task<String>`. Unlike `ANDROID_ID`, it isn't shared across apps and isn't copied to a new phone by backup |
| `set(..., SetOptions.merge())` | Creates the doc if missing, otherwise overwrites **only these keys**. A plain `set` would erase `fcmToken` |
| No transaction here | Nothing to check first: "write these values" is the same whether the doc exists or not. A merge-set also **works offline** (queued), unlike a transaction |
| Device mapper is private here | Only this class needs it, so it doesn't need its own file |
| `delete()` | Sign-out: this phone stops receiving this customer's pushes |

#### Optional: map `FirebaseInstallationsException`

`installations.id` throws `FirebaseInstallationsException`, which our mapper doesn't know, so it becomes `Unexpected` (reported). Only the device sync is affected (best effort), so this is optional. To classify it, in `AppFirebaseExceptionMapper.map` add before `else`:

```kotlin
        is FirebaseInstallationsException -> when (throwable.status) {
            FirebaseInstallationsException.Status.UNAVAILABLE -> AppException.Network.NoConnection(throwable)
            FirebaseInstallationsException.Status.TOO_MANY_REQUESTS -> AppException.Network.TooManyRequests(throwable)
            else -> AppException.Unexpected(throwable) // BAD_CONFIG: wrong google-services.json
        }
```

(import `com.google.firebase.installations.FirebaseInstallationsException`)

---

### Step 9.6: `DeviceRepositoryImpl`

`features/auth/data/repository/DeviceRepositoryImpl.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.core.error.guard.guardFailure
import com.example.dukkanapp.core.error.mapper.AppFailureMapper
import com.example.dukkanapp.features.auth.data.datasource.remote.DeviceRemoteDataSource
import com.example.dukkanapp.features.auth.data.device.DeviceInfoProvider
import com.example.dukkanapp.features.auth.domain.repository.DeviceRepository
import javax.inject.Inject

class DeviceRepositoryImpl @Inject constructor(
    private val remote: DeviceRemoteDataSource,
    private val deviceInfoProvider: DeviceInfoProvider,
    private val failureMapper: AppFailureMapper,
) : DeviceRepository {

    override suspend fun registerCurrentDevice(uid: String, languageCode: String): EmptyResult =
        failureMapper.guardFailure {
            remote.upsert(
                uid = uid,
                installationId = remote.installationId(),
                info = deviceInfoProvider.current(),
                languageCode = languageCode,
            )
        }

    override suspend fun unregisterCurrentDevice(uid: String): EmptyResult =
        failureMapper.guardFailure { remote.delete(uid, remote.installationId()) }
}
```

---

### Step 9.7: `AuthModule`, all bindings

`features/auth/di/AuthModule.kt`:

```kotlin
package com.example.dukkanapp.features.auth.di

import com.example.dukkanapp.features.auth.data.device.AndroidDeviceInfoProvider
import com.example.dukkanapp.features.auth.data.device.DeviceInfoProvider
import com.example.dukkanapp.features.auth.data.repository.AuthRepositoryImpl
import com.example.dukkanapp.features.auth.data.repository.DeviceRepositoryImpl
import com.example.dukkanapp.features.auth.data.repository.SessionRepositoryImpl
import com.example.dukkanapp.features.auth.data.repository.UserRepositoryImpl
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.DeviceRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import com.example.dukkanapp.features.auth.domain.repository.UserRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AuthModule {

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindUserRepository(impl: UserRepositoryImpl): UserRepository

    @Binds
    @Singleton
    abstract fun bindDeviceRepository(impl: DeviceRepositoryImpl): DeviceRepository

    @Binds
    @Singleton
    abstract fun bindSessionRepository(impl: SessionRepositoryImpl): SessionRepository

    @Binds
    abstract fun bindDeviceInfoProvider(impl: AndroidDeviceInfoProvider): DeviceInfoProvider
}
```

| Code | Why |
|---|---|
| `@Binds` in an `abstract class` | "When someone asks for `AuthRepository`, give them `AuthRepositoryImpl`." No body: Hilt generates the code. Cheaper than `@Provides` |
| `@Singleton` on repositories | One instance for the app. They're stateless, but this avoids rebuilding the data-source chain for every ViewModel (same choice as `LanguageModule`) |
| No `@Singleton` on `DeviceInfoProvider` | Tiny and stateless. Its only user is already a singleton |
| Data sources and use cases need **no** binding | They are concrete classes with `@Inject constructor`. Hilt builds them directly |

#### The graph Hilt builds for `LoginViewModel` (after doc 03 Part C)

```
LoginViewModel
 ├─ SignInWithEmailUseCase
 │   ├─ AuthRepository ──► AuthRepositoryImpl ─► AuthRemoteDataSource ─► FirebaseAuth (FirebaseModule)
 │   │                                          └► AppFailureMapper ─► DefaultFailureMapper ─► ErrorReporter
 │   ├─ SessionRepository ─► SessionRepositoryImpl ─► SessionLocalDataSource ─► DataStore (DataStoreModule)
 │   └─ SyncSignedInUserUseCase
 │       ├─ UserRepository ─► UserRepositoryImpl ─► UserRemoteDataSource ─► FirebaseFirestore
 │       ├─ DeviceRepository ─► DeviceRepositoryImpl ─► DeviceRemoteDataSource ─► Firestore + Installations
 │       │                                            └► DeviceInfoProvider ─► AndroidDeviceInfoProvider
 │       └─ LanguageRepository (LanguageModule)
 └─ SignInWithSocialUseCase (same branches)
```

---

### Step 9.8: Build

```bash
./gradlew :app:assembleDebug
```

Common Hilt errors:

| Error | Fix |
|---|---|
| `[Dagger/MissingBinding] UserRepository cannot be provided` | The `@Binds` line is missing in `AuthModule` |
| `[Dagger/DuplicateBindings] AuthRepository is bound multiple times` | An old module still binds it. Keep one |
| `cannot find symbol AuthRepositoryImpl_Factory` | Run a full build: KSP generates factories |

---

### Check

- [ ] `UserFields` matches the whitelist in doc 05 exactly.
- [ ] New document = sync fields + names + photo + opt-in + `createdAt`. Sync = email, providers, language, `updatedAt`, `lastLoginAt` only.
- [ ] Names truncated to the rule limits. `email` omitted when null.
- [ ] Transaction reads before it writes and returns `null`.
- [ ] Device doc written with `SetOptions.merge()`.
- [ ] `AuthModule` binds 4 repositories + `DeviceInfoProvider`.
- [ ] The app builds.
