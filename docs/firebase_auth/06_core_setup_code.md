# 06: Core Setup Code (Gradle, FirebaseModule, Paths, Fixes)

> **Coding?** Follow [doc 18](18_build_guide_tdd.md) Part A (Steps A1–A4) and Step D1: same code, in order, with a unit test after each file. This doc explains the why.

**You write:** `app/build.gradle.kts` (one flag), `core/di/FirebaseModule.kt` (rewrite), `core/firebase/FirestorePaths.kt` (new), small fixes in `core/error/…` and `core/common/mvi/AppCollectEffect.kt`.
**Before:** doc 02 done (Firestore created, providers enabled, new `google-services.json` in `app/`).
**After this doc:** the app builds, nothing behaves differently yet.

---

## Step 6.1: Gradle, the emulator flag

Dependencies for Auth, Firestore and Installations are already in `app/build.gradle.kts` (BoM `34.19.0`). Google and Facebook dependencies come in docs 14 and 15, when you need them.

Add one `BuildConfig` flag. In `app/build.gradle.kts`, inside `android { buildTypes { … } }`:

```kotlin
buildTypes {
    debug {
        // true = talk to the local Firebase Emulator Suite (doc 16). false = the real project.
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

## Step 6.2: `FirebaseModule` (rewrite)

Today the module calls `FirebaseAuth.getInstance()`. That works, but BoM 34 recommends the `Firebase.auth` style (doc 01 § 5), and we need the emulator switch in one place.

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

> The "full" module with Functions, Storage and Messaging is in [../firebase/13_android_integration.md § 2](../firebase/13_android_integration.md#2-firebasemodule-replace-the-auth-guides-version). Add those providers when those features arrive. Don't add unused clients now.

---

## Step 6.3: `FirestorePaths`, collection names in one place

`core/firebase/FirestorePaths.kt`:

```kotlin
package com.example.dukkanapp.core.firebase

/**
 * Firestore collection names. A typo in a path string creates a NEW collection silently,
 * so every path is written exactly once, here. Must match firestore.rules (doc 16).
 */
object FirestorePaths {
    const val USERS = "users"

    /** Subcollection of users/{uid}: one document per app install. */
    const val DEVICES = "devices"
}
```

**Why `core/firebase` and not `features/auth`:** other features (address, cart, orders) will add their collections here, and the rules file is one global file too.

---

## Step 6.4: Error mapper, two missing codes

Open `core/error/mapper/AppFirebaseExceptionMapper.kt`.

### 6.4.1 Add the codes to `AuthErrorCode`

```kotlin
    const val PASSWORD_DOES_NOT_MEET_REQUIREMENTS = "ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS"
    const val MISSING_EMAIL = "ERROR_MISSING_EMAIL"
```

### 6.4.2 Map them in `mapAuth`, inside the `when (e.errorCode)`

```kotlin
            AuthErrorCode.PASSWORD_DOES_NOT_MEET_REQUIREMENTS -> AppException.Auth.PasswordRequirementsNotMet(e)
            AuthErrorCode.MISSING_EMAIL -> AppException.Auth.InvalidEmail(e)
```

| Code | When Firebase sends it | Before this fix | After |
|---|---|---|---|
| `ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS` | You turned on a password policy in **enforce** mode (doc 02 § 7) and the password breaks it | `Unexpected` → "Something went wrong" + a crash report | `PasswordRequirementsNotMet` → `WeakPassword` → "This password is too weak…" |
| `ERROR_MISSING_EMAIL` | `sendPasswordResetEmail("")` | `Unexpected` | `InvalidEmail` → "Enter a valid email" |

`AppException.Auth.PasswordRequirementsNotMet` already exists and `DefaultFailureMapper` already maps it, so nothing else changes. That is Open/Closed at work: one new line per code.

---

## Step 6.5: Fix two bugs in the Flow guards

Open `core/error/guard/guardException.kt`. Two `Flow` helpers have bugs that will matter as soon as you use a listener.

### Bug 1: `Flow.guardException()` swallows cancellation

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

### Bug 2: `Flow.guardLocalException()` uses the Firebase mapper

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

## Step 6.6: `AppCollectEffect` should use `Main.immediate`

`core/common/mvi/AppCollectEffect.kt`. The comment says `Main.immediate` but the code says `Dispatchers.Main`:

```kotlin
            // Main.immediate: an effect is never lost between emission and a recomposition.
            withContext(Dispatchers.Main.immediate) {
                effect.collect { currentOnEffect(it) }
            }
```

**Why it matters for Firebase:** after `signInWithEmail` succeeds, the ViewModel sends `NavigateToHome`. With plain `Main`, delivery is posted to the next frame. If a configuration change (rotation, language switch) happens in between, the collector is cancelled and restarted, and the effect can arrive while the old screen is being torn down. `Main.immediate` handles it right away when you're already on the main thread.

---

## Step 6.7: Build

```bash
./gradlew :app:assembleDebug
```

Expected: success. If `BuildConfig` is red in the IDE, run **Build → Rebuild Project** once (it's a generated class).

---

## Check

- [ ] `BuildConfig.USE_FIREBASE_EMULATORS` exists in both build types.
- [ ] `FirebaseModule` uses `Firebase.auth` / `Firebase.firestore` / `Firebase.installations`, each `@Singleton`.
- [ ] No `getInstance()` call left anywhere else (`grep -rn "getInstance()" app/src/main/java`).
- [ ] `FirestorePaths.USERS` and `FirestorePaths.DEVICES` exist.
- [ ] Two new codes mapped in `AppFirebaseExceptionMapper`.
- [ ] Both Flow guards fixed. `AppCollectEffect` uses `Main.immediate`.
- [ ] The app builds and still runs language → onboarding → auth screens.
