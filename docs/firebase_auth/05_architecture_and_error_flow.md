# 05: Architecture, SOLID and the Error Flow

No code to type in this doc. It is the map you keep open while you write docs 06–15. After reading it you should be able to answer, for any class: *which layer is it in, what may it import, what does it return, and what does it throw?*

---

## 1. The layers and what each one may know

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

## 2. One tap, end to end (Log in)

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

## 3. The two guards: who catches what

You already have both in `core/error/guard/`. This is the contract every doc follows.

### 3.1 `guardException { }`: data source boundary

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

### 3.2 `failureMapper.guardFailure { }`: repository boundary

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

### 3.3 Why two steps and not one

| Step | Question it answers | Lives in |
|---|---|---|
| `AppFirebaseExceptionMapper` | *What exactly happened?* (technical, one case per Firebase code) | data / core |
| `DefaultFailureMapper` | *What does the user need to know?* (several technical cases → one message; "wrong password" = "no user", D8) | core |

When you replace Firebase with something else, only step 1 changes. The ViewModels and strings don't move.

---

## 4. SOLID: where each principle shows up

| Principle | Concretely, in this feature | What breaks if you ignore it |
|---|---|---|
| **S**ingle Responsibility | `AuthRepository` = identity (Firebase Auth). `UserRepository` = the profile doc. `DeviceRepository` = the device doc. `SessionRepository` = Remember Me. Each use case = one user action | A 600-line "AuthManager" that every screen depends on |
| **O**pen/Closed | `SocialCredential` is sealed. Adding Apple = one new case + one `when` branch in the data source. `SignInWithSocialUseCase` and the ViewModels don't change | A new `signInWithApple` method on every layer |
| **L**iskov | Any `AuthRepository` (Firebase, fake for tests) keeps the contract: never throws, `currentUser == null` means signed out | Tests with fakes that behave differently from production |
| **I**nterface Segregation | `SignOutUseCase` sees `DeviceRepository.unregisterCurrentDevice` but not profile methods. `ResolveStartDestinationUseCase` only needs `GetSessionStateUseCase` | Classes forced to depend on methods they never call |
| **D**ependency Inversion | Domain declares `interface AuthRepository`. Data implements it. `AuthModule` binds them with `@Binds`. The ViewModel depends on a use case, never on `FirebaseAuth` | You can't unit-test a ViewModel without Firebase |

---

## 5. Design patterns: name, place, reason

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

## 6. Rules for clean code in this feature

1. **One Firebase call per data-source method.** Composition happens in use cases, not data sources.
2. **No `!!` on Firebase results without a reason in a comment.** Where a value "can't be null" (e.g. `AuthResult.user` after a successful sign-in), throw `AppException.Auth.NoCurrentUser()` instead of `!!`, so a surprise turns into a clean failure, not a crash.
3. **Strings for the user never come from Firebase.** `exception.message` is English, technical, and can change. We map codes to our `R.string.error_*`.
4. **Trim emails, never passwords.** The ViewModels already do this. Data sources receive clean values.
5. **No `Dispatchers.IO`.** Firebase and DataStore are main-safe (doc 01 § 7). Adding `withContext(IO)` only adds a thread hop.
6. **`isLoading` guards are set synchronously, before `launch`.** A double tap can't start two sign-ups (your ViewModels already do this, keep it).
7. **Best-effort work never blocks or fails the main action.** Profile/device sync uses a timeout and swallows its failure after reporting it.
8. **Constants for magic values.** Collection names in `FirestorePaths`, field names in the mapper, provider ids in `AuthProvider`.

---

## 7. Threading in one table

| Work | Runs on | Why it's fine |
|---|---|---|
| `viewModelScope.launch { }` | Main | Default for `viewModelScope` |
| `auth.signInWithEmailAndPassword(...).await()` | network on Firebase threads, resume on Main | `await()` suspends, it doesn't block |
| `firestore.runTransaction { }.await()` | the transaction body runs on a Firestore background thread | Keep the body free of UI and side effects |
| `dataStore.edit { }` | DataStore's IO dispatcher | Main-safe by design |
| `credentialManager.getCredential(activity, request)` | system UI, resumes on Main | Suspend API |

---

## 8. How to test each layer (preview of doc 16)

| Layer | Test with | Fake what |
|---|---|---|
| Use case | plain JUnit + `runTest` | `FakeAuthRepository`, `FakeUserRepository` returning `AppResult` |
| ViewModel | JUnit + `runTest` + `Dispatchers.setMain` | the use cases (or fake repositories behind real use cases) |
| Data source / rules | Firebase Emulator Suite | nothing, it's the real SDK against a local server |

---

## Check

- [ ] You can say which layer each file in [00 § 5](00_README.md#5-the-class-contract-names-used-in-every-doc) belongs to.
- [ ] You know why the Google token is fetched in the Screen, not in the ViewModel.
- [ ] You know what a data source may throw (`AppException` only) and what a repository may throw (nothing).
- [ ] You can name the pattern behind `SignUpWithEmailUseCase` (Facade) and `SocialCredential` (sealed type + Strategy, Open/Closed).
