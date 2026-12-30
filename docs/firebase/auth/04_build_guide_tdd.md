 # 04: Build It Step by Step, With a Test After Every File

**Start coding here.** This guide gives you every file of the Firebase auth feature **in the order you type it**, and right after each file that has logic, its **unit test**. You run that one test, see it pass, and only then go on. Nothing is left for "write all the tests at the end".

**What you build:** sign up with email (02.3), verify email (02.6 / 02.7 → 02.5), log in with email (02.2), Remember Me and app start, forgot password (02.4), and "Continue with Google" (02.1 and 02.2).

**Not in this guide (later):** Facebook ([doc 03 Part F](03_screen_flows.md#part-f-facebook-login-continue-with-facebook-021-and-022)), the `devices` document ([doc 02 Part E § 9.4–9.6](02_architecture_and_code.md#part-e-data-layer-firestore-usersuid-devices-and-di)), release keys ([doc 01 Part B](01_console_setup.md#part-b-debug-vs-release-keys-sharing-an-apk-other-stores-do-this-later)).

**What you will have at the end:** 147 unit tests (JVM, no phone needed) and 3 integration tests against the Firebase Auth Emulator.

> ⚠️ **Honest note:** the code and tests here follow docs 02 and 03 and your current code exactly. I wrote them carefully, but I did **not** run them on your machine. If a test fails in a way the guide doesn't explain, stop at that step and ask: fixing it there is easy, fixing it ten steps later is not.

---

## In simple words: the whole build as a flow

**In one sentence:** this guide builds the auth feature from the inside out, one small file at a time, and you prove each file works with a test before you move on.

**An everyday comparison:** building this feature is like building a house.

- First you get your tools (Part 0). Then you lay the foundation (core) and draw the plan of the rooms (domain).
- Then you connect the pipes to the city water (data: Firebase).
- Only then do you build the rooms people use (the screens), and add a side door (Google).
- At the end, an inspector checks the real water (the emulator test).
- After every brick, you check it with a spirit level (the unit test). A crooked brick is easy to fix now, and hard to fix ten bricks later.

**The order of the Parts (inside out):**

```text
Part 0    Test tools        JUnit, MockK, Turbine, coroutines-test
   ▼
Part A    Core              Firebase error → AppException → AppFailure → toast
   ▼
Part B    Domain            models, repository interfaces, use cases (pure Kotlin)
   ▼
Part C    Data: Auth        AuthRepositoryImpl → AuthRemoteDataSource → FirebaseAuth
   ▼
Part D    Data: Firestore   users/{uid}, then AuthModule (Hilt)
   ▼
Parts E–H Screens           Sign up, Verify email, Log in + app start, Forgot password
   ▼
Part I    Google            "Continue with Google" on 02.1 and 02.2
   ▼
Part J    Emulator test     3 tests against a real Auth server on your computer
```

**The loop inside every step:**

```text
write the file ──► write its test ──► run only that test
                                            │
                    ┌───────────────────────┴──────────────┐
                    ▼                                      ▼
              green: next step                 red: fix it now, run again
```

**The steps, following Amira's sign-up through the layers:**

1. **Part 0:** you add the test tools. Nothing about Amira yet.
2. **Part A:** if `amira@example.com` is already registered, Firebase throws an exception. The core turns it into the toast "This email is already registered".
3. **Part B:** you write `SignUpWithEmailUseCase`: account → name → verification email → Remember Me → profile. It only knows interfaces, so its test uses mocks.
4. **Part C:** `AuthRemoteDataSource` really calls `createUserWithEmailAndPassword`. `SessionLocalDataSource` saves Remember Me on disk.
5. **Part D:** `UserRemoteDataSource` writes Amira's `users/{uid}`. `AuthModule` tells Hilt which class to use for each interface.
6. **Part E:** `SignUpViewModel` calls the use case when Amira taps "Create account". Now the button really works.
7. **Parts F–I:** the same pieces serve verify email, log in, forgot password and Google.
8. **Part J:** on the Auth Emulator, a real test signs up an account and signs in with it, checks a wrong password, and checks the same email twice.

**Key words:**

| Word | Simple meaning |
|---|---|
| Layer | One floor of the app: core, domain, data, presentation (screens) |
| TDD | Test-driven development: every piece of code gets its test right away |
| Unit test | Tests one class on your computer, with fakes. 147 of them at the end |
| Mock | A fake object whose answers you choose (MockK) |
| Red / green | The test failed / the test passed |
| Auth Emulator | A copy of Firebase Auth running on your computer, used in Part J |

**What to remember:**

- Inside out: each layer only uses layers built before it, so every new file can be tested at once.
- Run only the one test of the step. Don't go on while it is red.
- Files without logic (interfaces, data classes, DI, Compose UI) have no test of their own.
- Two steps in Part A are red on purpose: you see the bug, then you fix it.
- Facebook and the `devices` document are not in this guide. They come later.

---

## Contents

0. [How this guide relates to the other docs](#0-how-this-guide-relates-to-the-other-docs)
1. [The TDD rhythm](#1-the-tdd-rhythm)
2. [Final folder structure](#2-final-folder-structure)
3. [Part 0: Test setup](#part-0--test-setup)
4. [Part A: Core (error mapping, guards, Firebase module)](#part-a--core)
5. [Part B: Domain (models, interfaces, use cases)](#part-b--domain)
6. [Part C: Data, Firebase Auth](#part-c--data-firebase-auth)
7. [Part D: Data, Firestore `users/{uid}` and DI](#part-d--data-firestore-usersuid-and-di)
8. [Part E: Sign up (02.3)](#part-e--sign-up-023)
9. [Part F: Verify email (02.6 / 02.7)](#part-f--verify-email-026--027)
10. [Part G: Log in, Remember Me, app start (02.2)](#part-g--log-in-remember-me-app-start-022)
11. [Part H: Forgot password (02.4)](#part-h--forgot-password-024)
12. [Part I: Continue with Google (02.1 and 02.2)](#part-i--continue-with-google-021-and-022)
13. [Part J: Integration test against the Auth Emulator](#part-j--integration-test-against-the-auth-emulator)
14. [Final check](#final-check)

---

## 0. How this guide relates to the other docs

| Doc | Role now |
|---|---|
| [services 01–03](../services/00_README.md) | **Theory.** How Firebase, Auth and Firestore work. Read before coding. You already did |
| [01](01_console_setup.md) | **Console.** Part A is done. For Part I you need: Google provider on, SHA-1 + SHA-256 added, `google-services.json` downloaded **again** after enabling Google. Part B (release keys) is for later |
| [02](02_architecture_and_code.md), [03](03_screen_flows.md) | **The "why".** Every file here comes from one of them. When you want the long explanation of a line, each step links to it |
| **04 (this)** | **The "how" and "when".** The order to type the files, and the test for each |
| [05](05_rules_testing_checklist.md) | After coding: security rules, full manual test matrix, final checklist |

Two small differences from docs 02 and 03, both to keep this first version simple and testable:

| Difference | Why |
|---|---|
| No `devices` document yet. `SyncSignedInUserUseCase` writes only `users/{uid}`, and `SignOutUseCase` has no device step | The device doc is for push notifications, which come later. Adding it later is two small changes (see [Later](#later-what-to-add-after-this-guide)) |
| `EmailVerificationViewModel` reads its route arguments with `savedStateHandle.get("email")` instead of `toRoute()` | `toRoute()` needs Android's `Bundle`, which doesn't exist in a plain JVM unit test. `get(...)` reads the same values (type-safe navigation stores each argument under its property name) and runs anywhere |

---

## 1. The TDD rhythm

Every step follows the same loop:

1. 📄 **Write the file** (production code).
2. 🧪 **Write its test** right away, if the file has logic.
3. ▶️ **Run only that test** with the command given.
4. ✅ **Check the expected result.** Then go to the next step.

Files with no logic (interfaces, plain data classes, constants, DI modules, Compose UI) have no test of their own. Each one says why, and which later test covers it.

> 💡 **Want strict TDD?** Type the test first, run it, watch it fail (red), then type the production file and run again (green). Part A shows this for real: two steps start red on purpose.

### Words used in this guide

| Word | Meaning |
|---|---|
| **Arrange / Act / Assert** | Prepare the fakes → call the code → check the result. Every test has these three parts |
| **Mock** (MockK) | A fake object whose answers you choose: `every { x.foo() } returns 1`, or `coEvery { }` for a `suspend` function. You check calls with `verify { }` / `coVerify { }` |
| **`runTest { }`** | Runs a test that calls `suspend` functions. Time is **virtual**: `delay(60_000)` takes 0 real seconds |
| **`MainDispatcherRule`** | ViewModels launch on `Dispatchers.Main`, which doesn't exist on the JVM. The rule replaces it with a test dispatcher |
| **Turbine** (`effect.test { }`) | Reads the items of a `Flow` one by one: `awaitItem()`, `expectNoEvents()`. We use it for ViewModel effects |
| **Unit test** | Tests one class with its dependencies faked. Fast, runs on your computer (`app/src/test`) |
| **Integration test** | Runs on a device or emulator against a real server (`app/src/androidTest`, Part J) |

### How to run one test class

From the project root:

```bash
./gradlew :app:testDebugUnitTest --tests "*.AppFirebaseExceptionMapperTest"
```

`*.` means "in any package". After Part 0, Gradle prints one line per test, for example:

```text
AppFirebaseExceptionMapperTest > no internet becomes NoConnection and keeps the original as cause() PASSED
```

**In Android Studio:** click the green ▶ next to `class XxxTest` (whole class) or next to one `@Test` (only that test).

---

## 2. Final folder structure

What you'll have at the end. Only new or changed files are listed. The `test/` tree mirrors `main/`.

```text
app/src/
├── main/java/com/example/dukkanapp/
│   ├── core/
│   │   ├── common/mvi/AppCollectEffect.kt                    (A4: Main.immediate)
│   │   ├── di/FirebaseModule.kt                              (A4: rewrite)
│   │   ├── error/guard/guardException.kt                     (A3: two fixes)
│   │   ├── error/mapper/AppFirebaseExceptionMapper.kt        (A1: two codes)
│   │   ├── firebase/FirestorePaths.kt                        (D1)
│   │   └── navigation/
│   │       ├── AppNavHost.kt                                 (G2, I5, I7)
│   │       └── startup/AppStartViewModel.kt                  (G4)
│   │           startup/ResolveStartDestinationUseCase.kt     (G3)
│   └── features/auth/
│       ├── data/
│       │   ├── datasource/local/SessionLocalDataSource.kt    (C5)
│       │   ├── datasource/remote/AuthRemoteDataSource.kt     (C3)
│       │   ├── datasource/remote/UserRemoteDataSource.kt     (D3)
│       │   ├── mapper/AuthUserMapper.kt                      (C1)
│       │   ├── mapper/SocialCredentialMapper.kt              (C2)
│       │   ├── mapper/UserFirestoreMapper.kt                 (D2)
│       │   ├── repository/AuthRepositoryImpl.kt              (B6 placeholder → C4)
│       │   ├── repository/SessionRepositoryImpl.kt           (C6)
│       │   └── repository/UserRepositoryImpl.kt              (D4)
│       ├── di/AuthModule.kt                                  (D5)
│       ├── domain/
│       │   ├── model/AuthProvider.kt                         (B1)
│       │   ├── model/AuthUser.kt                             (B2)
│       │   ├── model/NewUserProfile.kt                       (B5)
│       │   ├── model/SignInOutcome.kt, SignUpOutcome.kt      (B4)
│       │   ├── model/SocialCredential.kt                     (B3)
│       │   ├── repository/AuthRepository.kt                  (B6)
│       │   ├── repository/SessionRepository.kt               (B6)
│       │   ├── repository/UserRepository.kt                  (B6)
│       │   └── usecase/ (10 files)                           (B7–B14)
│       └── presentation/
│           ├── logic/authoptions/ (4 files, new)             (I4)
│           ├── logic/emailverification/EmailVerificationViewModel.kt   (F1)
│           ├── logic/forgotpassword/ForgotPasswordViewModel.kt         (H1)
│           ├── logic/Login/ (state, intent, effect, ViewModel)         (G1, I6)
│           ├── logic/signup/SignUpViewModel.kt                         (E1)
│           ├── components/authoptions/AuthOptionsScreenContent.kt      (I5)
│           ├── components/login/LoginScreenContent.kt                  (I7)
│           ├── screens/AuthOptionsScreen.kt, LoginScreen.kt            (G2, I5, I7)
│           └── social/GoogleSignInClient.kt, SocialProvider.kt,
│                      SocialSignInResult.kt                            (I2, I3)
├── test/java/com/example/dukkanapp/        ← 33 test files, same packages as main
│   ├── testutil/MainDispatcherRule.kt, FakeErrorReporter.kt,
│   │            TestAuthUsers.kt, FirebaseFakes.kt
│   ├── core/error/…Test.kt, core/navigation/startup/…Test.kt
│   └── features/auth/{domain,data,presentation}/…Test.kt
├── androidTest/java/com/example/dukkanapp/features/auth/data/AuthEmulatorTest.kt   (J)
└── debug/AndroidManifest.xml, debug/res/xml/network_security_config.xml           (J)
```

---

## Part 0 — Test setup

> **In simple words**
>
> - **You build:** the test tools, before any app code: the libraries, `MainDispatcherRule` and `FakeErrorReporter`.
> - **Flow:** add the libraries → delete the example test → `MainDispatcherRule` → `FakeErrorReporter` → run → `BUILD SUCCESSFUL`.
> - **Why first:** every later step ends with "run this test". Without these tools, no test can run.

### Step 0.1 — Test libraries

| Library | Role |
|---|---|
| `junit` (already there) | `@Test`, `assertEquals` |
| `kotlinx-coroutines-test` | `runTest`, virtual time, `Dispatchers.setMain` |
| `mockk` | Mocks for Kotlin, including `suspend` functions and final classes (Firebase classes are final) |
| `turbine` | Reads `Flow` items in tests |

📄 **Edit:** `gradle/libs.versions.toml`

```toml
[versions]
# … keep everything you have …
# Tests (check Maven Central for newer versions)
mockk = "1.14.5"
turbine = "1.2.1"

[libraries]
# … keep everything you have …
# Tests
kotlinx-coroutines-test = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-test", version.ref = "coroutines" }
mockk = { group = "io.mockk", name = "mockk", version.ref = "mockk" }
turbine = { group = "app.cash.turbine", name = "turbine", version.ref = "turbine" }
```

> If you already added `kotlinx-coroutines-test` from doc 05, don't add it twice. `version.ref = "coroutines"` keeps it on the same version as `kotlinx-coroutines-core` (1.9.0). Mixing versions causes strange test errors.

📄 **Edit:** `app/build.gradle.kts`

Inside `android { }`, after `buildFeatures { }`:

```kotlin
    testOptions {
        // Android classes (TextUtils, Log…) return 0/false/null in JVM tests instead of throwing.
        // Firebase's exception constructors call TextUtils, so the tests need this.
        unitTests.isReturnDefaultValues = true
    }
```

In `dependencies { }`, next to `testImplementation(libs.junit)`:

```kotlin
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
```

At the very end of the file (outside `android { }` and `dependencies { }`):

```kotlin
// Print one line per test (PASSED / FAILED) in the terminal.
tasks.withType<Test>().configureEach {
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
```

| Line                           | Why                                                                                                                                                                                                            |
| ------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `isReturnDefaultValues = true` | Unit tests use a fake `android.jar` where every method throws "not mocked". With this flag they return a default value instead. Our code never relies on those values. Firebase's constructors just touch them |
| `testLogging { events(...) }`  | Without it, Gradle prints only `BUILD SUCCESSFUL`, and you can't see how many tests ran                                                                                                                        |
| `exceptionFormat = FULL`       | When a test fails, you see the real assertion message in the terminal                                                                                                                                          |

Sync Gradle (the elephant icon, or **File → Sync Project with Gradle Files**).

### Step 0.2 — Delete the example test

```bash
rm app/src/test/java/com/example/dukkanapp/ExampleUnitTest.kt
```

It tests `2 + 2 = 4` and would add one to every count below.

### Step 0.3 — `MainDispatcherRule`

`viewModelScope` runs on `Dispatchers.Main`. On the JVM there's no main thread, so a ViewModel test crashes with `Module with the Main dispatcher is missing`. This rule swaps `Main` for a test dispatcher before each test and restores it after.

📄 **Create the test helper:** `app/src/test/java/com/example/dukkanapp/testutil/MainDispatcherRule.kt`

```kotlin
package com.example.dukkanapp.testutil

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * Replaces Dispatchers.Main with a test dispatcher. runTest { } then shares its virtual clock,
 * so delay() inside a ViewModel is skipped instantly and advanceUntilIdle() controls it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val testDispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(testDispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}
```

| Code                       | Why                                                                                                                                            |
| -------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- |
| `TestWatcher`              | A JUnit rule: `starting` runs before each test, `finished` after it                                                                            |
| `UnconfinedTestDispatcher` | A `launch { }` starts **immediately**, up to its first real suspension. So right after `viewModel.onIntent(...)`, the state is already updated |
| `resetMain()`              | Without it, the next test class would still use the old dispatcher                                                                             |

### Step 0.4 — `FakeErrorReporter`

`DefaultFailureMapper` needs an `ErrorReporter`. The real one calls `android.util.Log`. This fake just remembers what was reported, so a test can check it.

📄 **Create the test helper:** `app/src/test/java/com/example/dukkanapp/testutil/FakeErrorReporter.kt`

```kotlin
package com.example.dukkanapp.testutil

import com.example.dukkanapp.core.error.reporter.ErrorReporter

/** Remembers every reported throwable instead of logging it. */
class FakeErrorReporter : ErrorReporter {
    val reported = mutableListOf<Throwable>()

    override fun report(throwable: Throwable) {
        reported += throwable
    }
}
```

> 🧪 **No test for these helpers:** they are test code. Every later test uses them.

▶️ **Check the setup compiles:**

```bash
./gradlew :app:testDebugUnitTest
```

✅ **Expected:** `BUILD SUCCESSFUL` and no test lines (there are no tests yet).

---

## Part A — Core

> **In simple words**
>
> - **You build:** the error pipeline that turns any Firebase error into a message the user can read, plus `FirebaseModule` with the emulator flag.
> - **Flow:** `FirebaseAuthUserCollisionException` → `AppFirebaseExceptionMapper` → `AppException` → `DefaultFailureMapper` → `AppFailure` → toast "This email is already registered".
> - **Why now:** every other layer uses these pieces. Two steps start red on purpose, so you see a real bug before you fix it.

The error pipeline already exists. Here you add tests for it, and fix the three small problems doc 02 Part B found. Two steps start **red** on purpose: you'll see the bug, then fix it.

### Step A1 — `AppFirebaseExceptionMapper`: test first, then two missing codes

Why: [doc 02 Part B § 6.4](02_architecture_and_code.md#step-64-error-mapper-two-missing-codes), [services doc 02 § 9](../services/02_authentication.md#9-the-exception-hierarchy).

📄 **Create the test first:** `app/src/test/java/com/example/dukkanapp/core/error/mapper/AppFirebaseExceptionMapperTest.kt`

```kotlin
package com.example.dukkanapp.core.error.mapper

import com.example.dukkanapp.core.error.AppException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AppFirebaseExceptionMapperTest {

    @Test
    fun `no internet becomes NoConnection and keeps the original as cause`() {
        // arrange
        val original = FirebaseNetworkException("offline")
        // act
        val result = AppFirebaseExceptionMapper.map(original)
        // assert
        assertTrue(result is AppException.Network.NoConnection)
        assertSame(original, result.cause)
    }

    @Test
    fun `too many requests becomes TooManyRequests`() {
        val result = AppFirebaseExceptionMapper.map(FirebaseTooManyRequestsException("slow down"))

        assertTrue(result is AppException.Network.TooManyRequests)
    }

    @Test
    fun `email already in use is matched by its error code`() {
        val error = FirebaseAuthUserCollisionException("ERROR_EMAIL_ALREADY_IN_USE", "taken")

        assertTrue(AppFirebaseExceptionMapper.map(error) is AppException.Auth.EmailAlreadyInUse)
    }

    @Test
    fun `invalid credential is matched by its error code`() {
        val error = FirebaseAuthInvalidCredentialsException("ERROR_INVALID_CREDENTIAL", "bad")

        assertTrue(AppFirebaseExceptionMapper.map(error) is AppException.Auth.InvalidCredential)
    }

    @Test
    fun `weak password is matched by its class`() {
        val error = FirebaseAuthWeakPasswordException("ERROR_WEAK_PASSWORD", "weak", "too short")

        assertTrue(AppFirebaseExceptionMapper.map(error) is AppException.Auth.WeakPassword)
    }

    @Test
    fun `password policy error becomes PasswordRequirementsNotMet`() {
        val error = FirebaseAuthInvalidCredentialsException(
            "ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS",
            "policy",
        )

        assertTrue(AppFirebaseExceptionMapper.map(error) is AppException.Auth.PasswordRequirementsNotMet)
    }

    @Test
    fun `missing email becomes InvalidEmail`() {
        val error = FirebaseAuthException("ERROR_MISSING_EMAIL", "no email")

        assertTrue(AppFirebaseExceptionMapper.map(error) is AppException.Auth.InvalidEmail)
    }

    @Test
    fun `an unknown auth code becomes Unexpected`() {
        val error = FirebaseAuthException("ERROR_SOMETHING_NEW", "new code")

        assertTrue(AppFirebaseExceptionMapper.map(error) is AppException.Unexpected)
    }

    @Test
    fun `an AppException passes through unchanged`() {
        val error = AppException.Auth.NoCurrentUser()

        assertSame(error, AppFirebaseExceptionMapper.map(error))
    }

    @Test
    fun `any other exception becomes Unexpected`() {
        val result = AppFirebaseExceptionMapper.map(IllegalStateException("bug"))

        assertTrue(result is AppException.Unexpected)
    }
}
```

| Code | Why |
|---|---|
| `object` under test, no setup | `AppFirebaseExceptionMapper` has no dependencies. We call it directly |
| Real Firebase exceptions (`FirebaseNetworkException("offline")`) | Their constructors are public. A real one tests what the app will really receive. This is why Step 0.1 needs `isReturnDefaultValues` |
| `assertSame(original, result.cause)` | Checks the original error is kept: crash reports need it |
| `assertSame(error, …)` for `AppException` | The mapper must not wrap an already-mapped error a second time |

▶️ **Run it (red first):**

```bash
./gradlew :app:testDebugUnitTest --tests "*.AppFirebaseExceptionMapperTest"
```

✅ **Expected:** 8 `PASSED`, **2 `FAILED`**: `password policy error…` and `missing email…`. That's the gap services doc 02 § 9.2 described. Now fix it.

📄 **Edit:** `core/error/mapper/AppFirebaseExceptionMapper.kt`

In the private `AuthErrorCode` object, add:

```kotlin
    const val PASSWORD_DOES_NOT_MEET_REQUIREMENTS = "ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS"
    const val MISSING_EMAIL = "ERROR_MISSING_EMAIL"
```

In `mapAuth`, inside `when (e.errorCode) { … }`, before `else ->`:

```kotlin
            AuthErrorCode.PASSWORD_DOES_NOT_MEET_REQUIREMENTS -> AppException.Auth.PasswordRequirementsNotMet(e)
            AuthErrorCode.MISSING_EMAIL -> AppException.Auth.InvalidEmail(e)
```

▶️ **Run it again:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.AppFirebaseExceptionMapperTest"
```

✅ **Expected:** `10 PASSED` — green? Go to the next step.

### Step A2 — `DefaultFailureMapper`: test the existing code

No production change. This test pins down two rules the whole app relies on: wrong password and unknown email look the same, and only `Unknown` is reported.

📄 **Create the test:** `app/src/test/java/com/example/dukkanapp/core/error/mapper/DefaultFailureMapperTest.kt`

```kotlin
package com.example.dukkanapp.core.error.mapper

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.testutil.FakeErrorReporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultFailureMapperTest {

    private val reporter = FakeErrorReporter()
    private val mapper = DefaultFailureMapper(reporter)

    @Test
    fun `no connection is mapped and not reported`() {
        val failure = mapper.map(AppException.Network.NoConnection())

        assertEquals(AppFailure.Network.NoConnection, failure)
        assertTrue(reporter.reported.isEmpty())
    }

    @Test
    fun `wrong password, unknown user and invalid credential look the same`() {
        assertEquals(AppFailure.Auth.InvalidCredentials, mapper.map(AppException.Auth.WrongPassword()))
        assertEquals(AppFailure.Auth.InvalidCredentials, mapper.map(AppException.Auth.UserNotFound()))
        assertEquals(AppFailure.Auth.InvalidCredentials, mapper.map(AppException.Auth.InvalidCredential()))
    }

    @Test
    fun `no current user becomes SessionExpired`() {
        assertEquals(AppFailure.Auth.SessionExpired, mapper.map(AppException.Auth.NoCurrentUser()))
    }

    @Test
    fun `an unexpected exception becomes Unknown and is reported`() {
        val error = AppException.Unexpected(IllegalStateException("bug"))

        assertEquals(AppFailure.Unknown, mapper.map(error))
        assertEquals(listOf<Throwable>(error), reporter.reported)
    }

    @Test
    fun `a non-AppException becomes Unknown and is reported`() {
        val error = IllegalArgumentException("mapping bug")

        assertEquals(AppFailure.Unknown, mapper.map(error))
        assertEquals(listOf<Throwable>(error), reporter.reported)
    }
}
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.DefaultFailureMapperTest"
```

✅ **Expected:** `5 PASSED` — green? Go to the next step.

### Step A3 — The guards: test first, then fix the two Flow bugs

Why: [doc 02 Part B § 6.5](02_architecture_and_code.md#step-65-fix-two-bugs-in-the-flow-guards), [doc 02 Part A § 3](02_architecture_and_code.md#part-a-architecture-solid-and-the-error-flow).

📄 **Create the test first:** `app/src/test/java/com/example/dukkanapp/core/error/guard/GuardExceptionTest.kt`

```kotlin
package com.example.dukkanapp.core.error.guard

import com.example.dukkanapp.core.error.AppException
import com.google.firebase.FirebaseNetworkException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class GuardExceptionTest {

    @Test
    fun `guardException maps a Firebase exception to an AppException`() {
        val thrown = runCatching {
            guardException { throw FirebaseNetworkException("offline") }
        }.exceptionOrNull()

        assertTrue(thrown is AppException.Network.NoConnection)
    }

    @Test
    fun `guardException lets cancellation through untouched`() {
        val cancellation = CancellationException("stop")

        val thrown = runCatching { guardException { throw cancellation } }.exceptionOrNull()

        assertSame(cancellation, thrown)
    }

    @Test
    fun `Flow guardException rethrows cancellation instead of swallowing it`() = runTest {
        val thrown = runCatching {
            flow<Int> { throw CancellationException("stop") }.guardException().toList()
        }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
        assertEquals("stop", thrown?.message)
    }

    @Test
    fun `Flow guardLocalException maps a disk error to Storage Io`() = runTest {
        val thrown = runCatching {
            flow<Int> { throw IOException("disk full") }.guardLocalException().toList()
        }.exceptionOrNull()

        assertTrue(thrown is AppException.Storage.Io)
    }
}
```

| Code | Why |
|---|---|
| `runCatching { … }.exceptionOrNull()` | Runs the code and gives back what it threw (or `null`). Simpler than `try/catch` in a test |
| `flow<Int> { throw … }` | A Flow that fails at once, like a Firestore listener that loses permission |
| `.toList()` | Collects the Flow. That's what makes it run |
| `is CancellationException` + message, not `assertSame` | Coroutines may copy an exception when it crosses a suspension (to give a better stack trace). The type and message stay the same |

#### `runCatching`, in simple words (read once)

`runCatching { … }` runs the code in the braces and **catches any exception**, so the test itself doesn't crash. It puts the outcome in a box called `Result`.

Real-life example: a safety net under a trapeze artist. If they fall (an exception), the net catches them and you can look at what happened.

```kotlin
val thrown = runCatching {
    guardException { throw FirebaseNetworkException("offline") }
}.exceptionOrNull()
```

```text
1. guardException runs the block
2. The block throws FirebaseNetworkException("offline")
3. guardException converts it and throws AppException.Network.NoConnection
4. runCatching catches that exception (the net)
5. exceptionOrNull() takes it out of the box → thrown
6. assertTrue(thrown is AppException.Network.NoConnection)
```

| Code inside `runCatching` | `getOrNull()` | `exceptionOrNull()` |
|---|---|---|
| Works and returns `5` | `5` | `null` |
| Throws an `IOException` | `null` | the `IOException` |

- **Where it comes from:** the Kotlin standard library (`kotlin.Result`), not Android and not your project. No import is needed, and it works in plain JVM unit tests.
- **Why we use it in tests:** `guardException` is *supposed* to throw. `runCatching` lets the test **look at** the thrown exception instead of crashing.
- **If nothing is thrown:** `exceptionOrNull()` is `null`, so `assertTrue(thrown is …)` fails. That is correct: "it should have thrown but didn't".
- **Alternative:** JUnit's `assertThrows(SomeException::class.java) { … }` does the same with less code. It fails if nothing is thrown or the type is different.
- **Production warning:** inside a `suspend` function, `runCatching` also catches `CancellationException`, which can break coroutine cancellation. In **tests** this is fine. In **app code**, use `try/catch` and rethrow cancellation (this is what `guardException` does).

▶️ **Run it (red first):**

```bash
./gradlew :app:testDebugUnitTest --tests "*.GuardExceptionTest"
```

✅ **Expected:** 2 `PASSED`, **2 `FAILED`**:
- `Flow guardException rethrows cancellation…`: `thrown` is `null`, because the old code swallows it.
- `Flow guardLocalException maps a disk error…`: you get `Network.NoConnection` ("No internet") for a disk error, because it uses the Firebase mapper.

📄 **Edit:** `core/error/guard/guardException.kt`. Replace the two Flow functions:

```kotlin
/** Same contract for real-time listeners (`snapshots()`). */
fun <T> Flow<T>.guardException(): Flow<T> =
    catch { e -> throw if (e is CancellationException) e else AppFirebaseExceptionMapper.map(e) }
```

```kotlin
fun <T> Flow<T>.guardLocalException(): Flow<T> =
    catch { e -> throw e as? CancellationException ?: AppLocalExceptionMapper.map(e) }
```

▶️ **Run it again:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.GuardExceptionTest"
```

✅ **Expected:** `4 PASSED`.

📄 **Create the test:** `app/src/test/java/com/example/dukkanapp/core/error/guard/GuardFailureTest.kt`

The repository-side guard. No change needed, but every repository depends on it.

```kotlin
package com.example.dukkanapp.core.error.guard

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.mapper.DefaultFailureMapper
import com.example.dukkanapp.testutil.FakeErrorReporter
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardFailureTest {

    private val mapper = DefaultFailureMapper(FakeErrorReporter())

    @Test
    fun `returns Success with the value of the block`() {
        assertEquals(AppResult.Success(42), mapper.guardFailure { 42 })
    }

    @Test
    fun `turns a thrown AppException into Failure`() {
        val result = mapper.guardFailure { throw AppException.Network.NoConnection() }

        assertEquals(AppResult.Failure(AppFailure.Network.NoConnection), result)
    }

    @Test
    fun `lets cancellation through`() {
        val thrown = runCatching {
            mapper.guardFailure { throw CancellationException("stop") }
        }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
    }
}
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.GuardFailureTest"
```

✅ **Expected:** `3 PASSED` — green? Go to the next step.

### Step A4 — Emulator flag, `FirebaseModule`, `AppCollectEffect`

No logic to unit-test here: these are configuration. Part J exercises `FirebaseAuth` against the emulator.

📄 **Edit:** `app/build.gradle.kts`, inside `android { buildTypes { … } }`. Replace the block with:

```kotlin
    buildTypes {
        debug {
            // true = talk to the local Firebase Emulator Suite (Part J). false = the real project.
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

#### `USE_FIREBASE_EMULATORS`, in simple words (read once)

**`buildTypes`** builds the same code in different flavors, each with its own settings: `debug` is what you run while developing, `release` is the app you publish.

**`buildConfigField(type, name, value)`** makes Gradle **generate a constant** in a class called `BuildConfig`. You never write that class:

```kotlin
// generated for you
object BuildConfig {
    const val USE_FIREBASE_EMULATORS = false
}
```

Your code reads it like a **light switch**: the build file sets it, the code checks it. The value is written as text (`"false"`) because Gradle pastes it into the generated code. For the constant to exist, `buildFeatures { buildConfig = true }` must be on in `android { }`. It already is in this project.

**What an emulator is here:** the Firebase Emulator Suite is a copy of Firebase (Auth, Firestore…) that runs on **your own computer**.

| | Real Firebase | Emulator |
|---|---|---|
| Where it runs | Google's servers | Your computer |
| Data | Real users and accounts | Fake data, gone when you stop it |
| Risk | You can create real data by mistake | Safe to break things |
| Quota | Counts against the Spark plan | Free, no limits |

**Why both values are `false`:**

| Build | Value | Why |
|---|---|---|
| `debug` | `false` | By default the app uses the real Firebase project. Set it to `true` only while you run the emulators (Part J), then rebuild |
| `release` | `false`, **always** | A published app must never try to reach `10.0.2.2` (your computer). On a user's phone that address doesn't exist and sign-in would fail |

```text
Normal development:     debug   = false → real Firebase
Using the emulator:     debug   = true  → FirebaseModule calls useEmulator("10.0.2.2", 9099)
Published app:          release = false → real Firebase
```

- The value is **generated at build time**, so after changing it you must **rebuild**.
- `FirebaseModule` (next file) is the only place that reads the flag.
- `optimization { enable = false }` in `release` is a **different** setting, unrelated to the emulator. It turns code shrinking (R8) off, which makes release builds easier to debug while you develop. Turn it on before you publish, to make the app smaller.

📄 **Replace:** `core/di/FirebaseModule.kt`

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

Line-by-line explanation: [doc 02 Part B § 6.2](02_architecture_and_code.md#step-62-firebasemodule-rewrite).

📄 **Edit:** `core/common/mvi/AppCollectEffect.kt`. Change `Dispatchers.Main` to `Dispatchers.Main.immediate`:

```kotlin
            // Main.immediate: an effect is never lost between emission and a recomposition.
            withContext(Dispatchers.Main.immediate) {
                effect.collect { currentOnEffect(it) }
            }
```

> 🧪 **No test for these files:** Gradle config, a Hilt module and a Compose helper. The build checks them. `FirebaseModule` is used for real in Part J and when you run the app.

▶️ **Build:**

```bash
./gradlew :app:assembleDebug
```

✅ **Expected:** `BUILD SUCCESSFUL`. If `BuildConfig` is red in the editor, run **Build → Rebuild Project** once.

▶️ **All tests so far:**

```bash
./gradlew :app:testDebugUnitTest
```

✅ **Expected:** `22 PASSED` (10 + 5 + 4 + 3).

---

## Part B — Domain

> **In simple words**
>
> - **You build:** the rules of the app in pure Kotlin: models (`AuthUser`…), repository interfaces (promises, no Firebase) and use cases (one action each, like `SignUpWithEmailUseCase`).
> - **Flow:** ViewModel → use case → repository interface (no Firebase here).
> - **Why now:** the domain depends only on core. Its tests mock the interfaces, so they need no Firebase. Data and screens are both built on top of it.

Pure Kotlin business rules. **No `android.*` and no `com.google.firebase.*` import under `domain/`.** If the IDE suggests one, stop: it belongs in `data`.

All files go in `features/auth/domain/…`, tests in `app/src/test/java/com/example/dukkanapp/features/auth/domain/…`.

### Step B1 — `AuthProvider`

📄 **Create:** `domain/model/AuthProvider.kt`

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

> 🧪 **No test for this file:** constants only. Every test that builds an `AuthUser` uses them.

### Step B2 — `AuthUser` (change the existing file)

Three changes: `photUrl` typo → `photoUrl`, `email` becomes nullable, and two derived properties. Why: [doc 02 Part C § 7.1.2](02_architecture_and_code.md#712-authuser-change-the-existing-file).

📄 **Replace:** `domain/model/AuthUser.kt`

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

Most tests need an `AuthUser`. Instead of writing six arguments every time, one helper gives sensible defaults and you override only what the test is about.

📄 **Create the test helper:** `app/src/test/java/com/example/dukkanapp/testutil/TestAuthUsers.kt`

```kotlin
package com.example.dukkanapp.testutil

import com.example.dukkanapp.features.auth.domain.model.AuthProvider
import com.example.dukkanapp.features.auth.domain.model.AuthUser

/** Defaults = a fresh email/password account that hasn't clicked the link yet. */
fun testAuthUser(
    uid: String = "uid-1",
    email: String? = "amira@example.com",
    displayName: String? = "Amira Ben Salah",
    photoUrl: String? = null,
    isEmailVerified: Boolean = false,
    providerIds: List<String> = listOf(AuthProvider.PASSWORD),
) = AuthUser(
    uid = uid,
    email = email,
    displayName = displayName,
    photoUrl = photoUrl,
    isEmailVerified = isEmailVerified,
    providerIds = providerIds,
)
```

📄 **Create the test:** `…/features/auth/domain/model/AuthUserTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.model

import com.example.dukkanapp.testutil.testAuthUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthUserTest {

    @Test
    fun `an unverified email account needs verification`() {
        val user = testAuthUser(isEmailVerified = false, providerIds = listOf(AuthProvider.PASSWORD))

        assertTrue(user.needsEmailVerification)
    }

    @Test
    fun `a verified email account does not need verification`() {
        val user = testAuthUser(isEmailVerified = true, providerIds = listOf(AuthProvider.PASSWORD))

        assertFalse(user.needsEmailVerification)
    }

    @Test
    fun `a Google account never needs verification`() {
        val user = testAuthUser(isEmailVerified = false, providerIds = listOf(AuthProvider.GOOGLE))

        assertFalse(user.needsEmailVerification)
    }

    @Test
    fun `an email account linked to Google does not need verification`() {
        val user = testAuthUser(
            isEmailVerified = false,
            providerIds = listOf(AuthProvider.PASSWORD, AuthProvider.GOOGLE),
        )

        assertFalse(user.needsEmailVerification)
    }

    @Test
    fun `firstName is the first word of the display name`() {
        assertEquals("Amira", testAuthUser(displayName = "Amira Ben Salah").firstName)
    }

    @Test
    fun `firstName is empty without a display name`() {
        assertEquals("", testAuthUser(displayName = null).firstName)
    }

    @Test
    fun `firstName ignores surrounding spaces`() {
        assertEquals("Amira", testAuthUser(displayName = "  Amira  ").firstName)
    }
}
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.AuthUserTest"
```

✅ **Expected:** `7 PASSED` — green? Go to the next step.

### Step B3 — `SocialCredential`

📄 **Create:** `domain/model/SocialCredential.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.model

/**
 * A token from Google or Facebook, ready to be exchanged for a Firebase session.
 * The screen obtains it (needs an Activity), the repository exchanges it.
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

Why sealed, and why Facebook is already here: [doc 02 Part C § 7.1.3](02_architecture_and_code.md#713-socialcredential-a-sealed-type-openclosed). Facebook's screen side comes in doc 03 Part F. Declaring the type now means doc 03 Part F won't touch the domain.

📄 **Create the test:** `…/features/auth/domain/model/SocialCredentialTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SocialCredentialTest {

    @Test
    fun `a Google credential hides its token in logs`() {
        val credential = SocialCredential.Google(idToken = "secret-google-token")

        assertFalse(credential.toString().contains("secret-google-token"))
        assertEquals(AuthProvider.GOOGLE, credential.providerId)
    }

    @Test
    fun `a Facebook credential hides its token in logs`() {
        val credential = SocialCredential.Facebook(accessToken = "secret-facebook-token")

        assertFalse(credential.toString().contains("secret-facebook-token"))
        assertEquals(AuthProvider.FACEBOOK, credential.providerId)
    }
}
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.SocialCredentialTest"
```

✅ **Expected:** `2 PASSED` — green? Go to the next step.

### Step B4 — `SignInOutcome` and `SignUpOutcome`

📄 **Create:** `domain/model/SignInOutcome.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.model

/** [isNewUser] = this social sign-in created the account → show 02.5 All set instead of Home. */
data class SignInOutcome(
    val user: AuthUser,
    val isNewUser: Boolean,
)
```

📄 **Create:** `domain/model/SignUpOutcome.kt`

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

> 🧪 **No test for these files:** plain data classes. The use case tests (B8, B10) check them with `assertEquals`.

### Step B5 — `NewUserProfile`

📄 **Create:** `domain/model/NewUserProfile.kt`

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

📄 **Create the test:** `…/features/auth/domain/model/NewUserProfileTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class NewUserProfileTest {

    @Test
    fun `splits the first word from the rest`() {
        val profile = NewUserProfile.fromFullName("Amira Ben Salah")

        assertEquals("Amira", profile.firstName)
        assertEquals("Ben Salah", profile.lastName)
    }

    @Test
    fun `a single name has no last name`() {
        val profile = NewUserProfile.fromFullName("Amira")

        assertEquals("Amira", profile.firstName)
        assertEquals(null, profile.lastName)
    }

    @Test
    fun `a missing or blank name gives no names`() {
        assertEquals(NewUserProfile(null, null, false), NewUserProfile.fromFullName(null))
        assertEquals(NewUserProfile(null, null, false), NewUserProfile.fromFullName("   "))
    }

    @Test
    fun `extra spaces are ignored and the opt-in is kept`() {
        val profile = NewUserProfile.fromFullName("  Amira   Ben Salah  ", marketingOptIn = true)

        assertEquals(NewUserProfile("Amira", "Ben Salah", marketingOptIn = true), profile)
    }
}
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.NewUserProfileTest"
```

✅ **Expected:** `4 PASSED` — green? Go to the next step.

### Step B6 — Repository interfaces (and keep the placeholder compiling)

The domain **declares** what it needs; the data layer implements it in Parts C and D.

📄 **Replace:** `domain/repository/AuthRepository.kt`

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

    /** Local only, instant, can't fail. Does not sign out of Google (Part I). */
    fun signOut()
}
```

📄 **Replace:** `domain/repository/UserRepository.kt`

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
     * email, authProviders, languageCode, lastLoginAt, updatedAt.
     * Safe to call on every sign-in (decision D3).
     */
    suspend fun createOrSyncProfile(
        user: AuthUser,
        languageCode: String,
        newProfile: NewUserProfile?,
    ): EmptyResult
}
```

📄 **Replace:** `domain/repository/SessionRepository.kt` (only the name `SetRememberMe` → `setRememberMe` changes: functions are camelCase)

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

`DeviceRepository.kt`: leave it as it is. Nothing uses it yet.

**Keep the project compiling.** The placeholder `AuthRepositoryImpl` no longer matches the interface, and **no test can run while `main` doesn't compile**. Update the placeholder now. Part C replaces it with the real one.

📄 **Replace (temporarily):** `data/repository/AuthRepositoryImpl.kt`

```kotlin
package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.SignInOutcome
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import javax.inject.Inject

/** Placeholder until Step C4. Everyone is signed out and every call fails with Unknown. */
class AuthRepositoryImpl @Inject constructor() : AuthRepository {

    override val currentUser: AuthUser? = null

    override suspend fun signUpWithEmail(email: String, password: String, displayName: String): AppResult<AuthUser> =
        notImplemented()

    override suspend fun signInWithEmail(email: String, password: String): AppResult<AuthUser> = notImplemented()

    override suspend fun signInWithSocial(credential: SocialCredential): AppResult<SignInOutcome> = notImplemented()

    override suspend fun sendEmailVerification(languageCode: String): EmptyResult = notImplemented()

    override suspend fun reloadCurrentUser(): AppResult<AuthUser> = notImplemented()

    override suspend fun sendPasswordResetEmail(email: String, languageCode: String): EmptyResult = notImplemented()

    override fun signOut() = Unit

    private fun notImplemented(): AppResult.Failure = AppResult.Failure(AppFailure.Unknown)
}
```

> 🧪 **No test for these files:** interfaces have no code. Every use case test below mocks them.

▶️ **Check it still compiles and all tests still pass:**

```bash
./gradlew :app:testDebugUnitTest
```

✅ **Expected:** `35 PASSED` (22 + 7 + 2 + 4).

### Step B7 — `SyncSignedInUserUseCase`: the best-effort profile write

Every successful sign-in ends with "make sure `users/{uid}` exists and is fresh". It must **never** fail the sign-in and never make the user wait more than 5 s. Why: [doc 02 Part C § 7.3.1](02_architecture_and_code.md#731-syncsignedinuserusecase-the-shared-best-effort-step-facade).

Use cases go in `domain/usecase/`.

📄 **Create:** `domain/usecase/SyncSignedInUserUseCase.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.features.auth.domain.repository.UserRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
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
    private val languageRepository: LanguageRepository,
) {
    suspend operator fun invoke(user: AuthUser, newProfile: NewUserProfile? = null) {
        val languageCode = languageRepository.selectedLanguageCode.first()
        withTimeoutOrNull(TIMEOUT_MS) {
            userRepository.createOrSyncProfile(user, languageCode, newProfile)
        }
        // Result ignored on purpose: see the class comment.
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
```

| Code | Why |
|---|---|
| `selectedLanguageCode.first()` | Reads the app language once ("ar"/"fr"/"en"). Stored in `users/{uid}` so the server can write to the user in their language |
| `withTimeoutOrNull(5_000)` | Cancels the wait after 5 s. A Firestore write only "finishes" when the server confirms, which never happens offline |
| No `return` value | The caller can't make a decision on it, so it doesn't get one |

📄 **Create the test:** `…/features/auth/domain/usecase/SyncSignedInUserUseCaseTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.features.auth.domain.repository.UserRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncSignedInUserUseCaseTest {

    private val userRepository = mockk<UserRepository>()
    private val languageRepository = mockk<LanguageRepository>()
    private val useCase = SyncSignedInUserUseCase(userRepository, languageRepository)

    private val user = testAuthUser()

    @Before
    fun setUp() {
        every { languageRepository.selectedLanguageCode } returns flowOf("fr")
    }

    @Test
    fun `writes the profile in the app language`() = runTest {
        // arrange
        val profile = NewUserProfile("Amira", "Ben Salah", marketingOptIn = true)
        coEvery { userRepository.createOrSyncProfile(any(), any(), any()) } returns AppResult.Success(Unit)
        // act
        useCase(user, profile)
        // assert
        coVerify(exactly = 1) { userRepository.createOrSyncProfile(user, "fr", profile) }
    }

    @Test
    fun `never fails when the profile write fails`() = runTest {
        coEvery { userRepository.createOrSyncProfile(any(), any(), any()) } returns
            AppResult.Failure(AppFailure.Data.PermissionDenied)

        useCase(user) // the test passes if nothing is thrown
    }

    @Test
    fun `gives up waiting after 5 seconds`() = runTest {
        // A write that never finishes, like Firestore offline.
        coEvery { userRepository.createOrSyncProfile(any(), any(), any()) } coAnswers { awaitCancellation() }

        useCase(user)

        assertEquals(5_000L, currentTime)
    }
}
```

| Code | Why |
|---|---|
| `mockk<UserRepository>()` | A strict mock: calling anything you didn't stub throws. That catches unexpected calls |
| `every { … } returns flowOf("fr")` | `selectedLanguageCode` is a property returning a `Flow`, not a `suspend` function, so `every`, not `coEvery` |
| `coAnswers { awaitCancellation() }` | The fake write suspends forever, until it is cancelled |
| `currentTime` | The virtual clock. `5_000` proves the timeout fired at 5 s, and the test took 0 real seconds |

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.SyncSignedInUserUseCaseTest"
```

✅ **Expected:** `3 PASSED` — green? Go to the next step.

### Step B8 — `SignUpWithEmailUseCase`

02.3 "Create account": account → name → verification email → Remember Me → profile. Why each step: [doc 02 Part C § 7.3.2](02_architecture_and_code.md#732-signupwithemailusecase-facade-over-5-steps).

📄 **Create:** `domain/usecase/SignUpWithEmailUseCase.kt`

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

📄 **Create the test:** `…/features/auth/domain/usecase/SignUpWithEmailUseCaseTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.features.auth.domain.model.SignUpOutcome
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

class SignUpWithEmailUseCaseTest {

    private val authRepository = mockk<AuthRepository>()
    private val sessionRepository = mockk<SessionRepository>()
    private val languageRepository = mockk<LanguageRepository>()
    private val syncSignedInUser = mockk<SyncSignedInUserUseCase>()
    private val useCase = SignUpWithEmailUseCase(
        authRepository,
        sessionRepository,
        languageRepository,
        syncSignedInUser,
    )

    private val user = testAuthUser()
    private val params = SignUpWithEmailUseCase.Params(
        fullName = "Amira Ben Salah",
        email = "amira@example.com",
        password = "secret123",
        marketingOptIn = true,
    )

    @Before
    fun setUp() {
        // The happy path. Each test changes only what it is about.
        every { languageRepository.selectedLanguageCode } returns flowOf("fr")
        coEvery { authRepository.signUpWithEmail(any(), any(), any()) } returns AppResult.Success(user)
        coEvery { authRepository.sendEmailVerification(any()) } returns AppResult.Success(Unit)
        coEvery { sessionRepository.setRememberMe(any()) } just Runs
        coEvery { syncSignedInUser(any(), any()) } just Runs
    }

    @Test
    fun `creates the account, sends the email, remembers the user and writes the profile`() = runTest {
        val result = useCase(params)

        assertEquals(AppResult.Success(SignUpOutcome(user, verificationEmailSent = true)), result)
        coVerify { authRepository.signUpWithEmail("amira@example.com", "secret123", "Amira Ben Salah") }
        coVerify { authRepository.sendEmailVerification("fr") }
        coVerify { sessionRepository.setRememberMe(true) }
        coVerify { syncSignedInUser(user, NewUserProfile("Amira", "Ben Salah", marketingOptIn = true)) }
    }

    @Test
    fun `still succeeds when the verification email fails`() = runTest {
        coEvery { authRepository.sendEmailVerification(any()) } returns
            AppResult.Failure(AppFailure.Network.NoConnection)

        val result = useCase(params)

        assertEquals(AppResult.Success(SignUpOutcome(user, verificationEmailSent = false)), result)
    }

    @Test
    fun `stops at the first step when the account cannot be created`() = runTest {
        coEvery { authRepository.signUpWithEmail(any(), any(), any()) } returns
            AppResult.Failure(AppFailure.Auth.EmailAlreadyInUse)

        val result = useCase(params)

        assertEquals(AppResult.Failure(AppFailure.Auth.EmailAlreadyInUse), result)
        coVerify(exactly = 0) { authRepository.sendEmailVerification(any()) }
        coVerify(exactly = 0) { sessionRepository.setRememberMe(any()) }
        coVerify(exactly = 0) { syncSignedInUser(any(), any()) }
    }

    @Test
    fun `Params never prints the password`() {
        assertFalse(params.toString().contains("secret123"))
    }
}
```

| Code | Why |
|---|---|
| `mockk<SyncSignedInUserUseCase>()` | A concrete class, not an interface. MockK can mock final classes, so we don't need an interface just for tests |
| `coEvery { syncSignedInUser(any(), any()) } just Runs` | Stubs the `suspend operator fun invoke`. `just Runs` = "returns `Unit`, does nothing" |
| Stubs in `@Before`, overrides in tests | A later `coEvery` for the same call replaces the earlier one. Each test shows only what it changes |
| `coVerify(exactly = 0)` | Proves a step did **not** happen. Here: no email for an account that doesn't exist |

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.SignUpWithEmailUseCaseTest"
```

✅ **Expected:** `4 PASSED` — green? Go to the next step.

### Step B9 — `SignInWithEmailUseCase`

📄 **Create:** `domain/usecase/SignInWithEmailUseCase.kt`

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

**Why Remember Me is saved only on success:** a failed login must not change the preference of the person who *is* signed in on this phone.

📄 **Create the test:** `…/features/auth/domain/usecase/SignInWithEmailUseCaseTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

class SignInWithEmailUseCaseTest {

    private val authRepository = mockk<AuthRepository>()
    private val sessionRepository = mockk<SessionRepository>()
    private val syncSignedInUser = mockk<SyncSignedInUserUseCase>()
    private val useCase = SignInWithEmailUseCase(authRepository, sessionRepository, syncSignedInUser)

    private val user = testAuthUser(isEmailVerified = true)
    private val params = SignInWithEmailUseCase.Params("amira@example.com", "secret123", rememberMe = false)

    @Before
    fun setUp() {
        coEvery { sessionRepository.setRememberMe(any()) } just Runs
        coEvery { syncSignedInUser(any(), any()) } just Runs
    }

    @Test
    fun `on success saves Keep me logged in and syncs the profile`() = runTest {
        coEvery { authRepository.signInWithEmail(any(), any()) } returns AppResult.Success(user)

        val result = useCase(params)

        assertEquals(AppResult.Success(user), result)
        coVerify { sessionRepository.setRememberMe(false) }
        coVerify { syncSignedInUser(user, null) }
    }

    @Test
    fun `on failure changes nothing`() = runTest {
        coEvery { authRepository.signInWithEmail(any(), any()) } returns
            AppResult.Failure(AppFailure.Auth.InvalidCredentials)

        val result = useCase(params)

        assertEquals(AppResult.Failure(AppFailure.Auth.InvalidCredentials), result)
        coVerify(exactly = 0) { sessionRepository.setRememberMe(any()) }
        coVerify(exactly = 0) { syncSignedInUser(any(), any()) }
    }

    @Test
    fun `Params never prints the password`() {
        assertFalse(params.toString().contains("secret123"))
    }
}
```

> `syncSignedInUser(user)` in the use case uses the default `newProfile = null`, so the test verifies `syncSignedInUser(user, null)`.

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.SignInWithEmailUseCaseTest"
```

✅ **Expected:** `3 PASSED` — green? Go to the next step.

### Step B10 — `SignInWithSocialUseCase` (Google now, Facebook later)

📄 **Create:** `domain/usecase/SignInWithSocialUseCase.kt`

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

📄 **Create the test:** `…/features/auth/domain/usecase/SignInWithSocialUseCaseTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.features.auth.domain.model.AuthProvider
import com.example.dukkanapp.features.auth.domain.model.SignInOutcome
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class SignInWithSocialUseCaseTest {

    private val authRepository = mockk<AuthRepository>()
    private val sessionRepository = mockk<SessionRepository>()
    private val syncSignedInUser = mockk<SyncSignedInUserUseCase>()
    private val useCase = SignInWithSocialUseCase(authRepository, sessionRepository, syncSignedInUser)

    private val credential = SocialCredential.Google("id-token")
    private val googleUser = testAuthUser(isEmailVerified = true, providerIds = listOf(AuthProvider.GOOGLE))

    @Before
    fun setUp() {
        coEvery { sessionRepository.setRememberMe(any()) } just Runs
        coEvery { syncSignedInUser(any(), any()) } just Runs
    }

    @Test
    fun `on success saves Keep me logged in and syncs the profile`() = runTest {
        val outcome = SignInOutcome(googleUser, isNewUser = true)
        coEvery { authRepository.signInWithSocial(credential) } returns AppResult.Success(outcome)

        val result = useCase(SignInWithSocialUseCase.Params(credential, rememberMe = false))

        assertEquals(AppResult.Success(outcome), result)
        coVerify { sessionRepository.setRememberMe(false) }
        coVerify { syncSignedInUser(googleUser, null) }
    }

    @Test
    fun `on failure changes nothing`() = runTest {
        coEvery { authRepository.signInWithSocial(any()) } returns
            AppResult.Failure(AppFailure.Auth.AccountExistsWithDifferentCredential)

        val result = useCase(SignInWithSocialUseCase.Params(credential))

        assertEquals(AppResult.Failure(AppFailure.Auth.AccountExistsWithDifferentCredential), result)
        coVerify(exactly = 0) { sessionRepository.setRememberMe(any()) }
        coVerify(exactly = 0) { syncSignedInUser(any(), any()) }
    }
}
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.SignInWithSocialUseCaseTest"
```

✅ **Expected:** `2 PASSED` — green? Go to the next step.

### Step B11 — Email verification use cases

📄 **Create:** `domain/usecase/SendEmailVerificationUseCase.kt`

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

📄 **Create:** `domain/usecase/CheckEmailVerificationUseCase.kt`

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

📄 **Create the test:** `…/features/auth/domain/usecase/SendEmailVerificationUseCaseTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.usecase.NoParams
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SendEmailVerificationUseCaseTest {

    private val authRepository = mockk<AuthRepository>()
    private val languageRepository = mockk<LanguageRepository>()
    private val useCase = SendEmailVerificationUseCase(authRepository, languageRepository)

    @Test
    fun `sends the email in the app language`() = runTest {
        every { languageRepository.selectedLanguageCode } returns flowOf("ar")
        coEvery { authRepository.sendEmailVerification(any()) } returns AppResult.Success(Unit)

        val result = useCase(NoParams)

        assertEquals(AppResult.Success(Unit), result)
        coVerify { authRepository.sendEmailVerification("ar") }
    }
}
```

📄 **Create the test:** `…/features/auth/domain/usecase/CheckEmailVerificationUseCaseTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.usecase.NoParams
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class CheckEmailVerificationUseCaseTest {

    private val authRepository = mockk<AuthRepository>()
    private val useCase = CheckEmailVerificationUseCase(authRepository)

    @Test
    fun `returns the user fresh from the server`() = runTest {
        val freshUser = testAuthUser(isEmailVerified = true)
        coEvery { authRepository.reloadCurrentUser() } returns AppResult.Success(freshUser)

        assertEquals(AppResult.Success(freshUser), useCase(NoParams))
    }
}
```

> **Why a use case that only forwards one call?** The ViewModel depends on an *action*, not a whole repository, and the day a rule is added ("after verification, sync again") it goes here without touching the ViewModel. [Doc 02 Part C § 7.3.5](02_architecture_and_code.md#735-email-verification-use-cases).

▶️ **Run them:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.SendEmailVerificationUseCaseTest" --tests "*.CheckEmailVerificationUseCaseTest"
```

✅ **Expected:** `2 PASSED` — green? Go to the next step.

### Step B12 — `SendPasswordResetEmailUseCase`

📄 **Create:** `domain/usecase/SendPasswordResetEmailUseCase.kt`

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

📄 **Create the test:** `…/features/auth/domain/usecase/SendPasswordResetEmailUseCaseTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SendPasswordResetEmailUseCaseTest {

    private val authRepository = mockk<AuthRepository>()
    private val languageRepository = mockk<LanguageRepository>()
    private val useCase = SendPasswordResetEmailUseCase(authRepository, languageRepository)

    @Test
    fun `sends the reset email in the app language`() = runTest {
        every { languageRepository.selectedLanguageCode } returns flowOf("fr")
        coEvery { authRepository.sendPasswordResetEmail(any(), any()) } returns AppResult.Success(Unit)

        val result = useCase("amira@example.com")

        assertEquals(AppResult.Success(Unit), result)
        coVerify { authRepository.sendPasswordResetEmail("amira@example.com", "fr") }
    }
}
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.SendPasswordResetEmailUseCaseTest"
```

✅ **Expected:** `1 PASSED` — green? Go to the next step.

### Step B13 — Session use cases: current user and session state

📄 **Create:** `domain/usecase/GetCurrentUserUseCase.kt`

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

📄 **Create:** `domain/usecase/GetSessionStateUseCase.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.features.auth.domain.model.SessionState
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import javax.inject.Inject

/** Where does this user belong right now? Used by app start (Part G). */
class GetSessionStateUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    operator fun invoke(): SessionState {
        val user = authRepository.currentUser ?: return SessionState.SignedOut
        return if (user.needsEmailVerification) SessionState.EmailNotVerified else SessionState.SignedIn
    }
}
```

📄 **Create the test:** `…/features/auth/domain/usecase/GetSessionStateUseCaseTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.features.auth.domain.model.SessionState
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class GetSessionStateUseCaseTest {

    private val authRepository = mockk<AuthRepository>()
    private val useCase = GetSessionStateUseCase(authRepository)

    @Test
    fun `no cached user means signed out`() {
        every { authRepository.currentUser } returns null

        assertEquals(SessionState.SignedOut, useCase())
    }

    @Test
    fun `an unverified email account is not signed in yet`() {
        every { authRepository.currentUser } returns testAuthUser(isEmailVerified = false)

        assertEquals(SessionState.EmailNotVerified, useCase())
    }

    @Test
    fun `a verified account is signed in`() {
        every { authRepository.currentUser } returns testAuthUser(isEmailVerified = true)

        assertEquals(SessionState.SignedIn, useCase())
    }
}
```

> 🧪 **No separate test for `GetCurrentUserUseCase`:** one line that returns `currentUser`. The ViewModel test in Part F and the start-up test in Part G use it for real.

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.GetSessionStateUseCaseTest"
```

✅ **Expected:** `3 PASSED` — green? Go to the next step.

### Step B14 — `SignOutUseCase`

📄 **Create:** `domain/usecase/SignOutUseCase.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import javax.inject.Inject

/**
 * Signing out always succeeds for the user: Firebase's signOut() is local and can't fail.
 * Later, the device document is deleted here first (see "Later" at the end of doc 04).
 */
class SignOutUseCase @Inject constructor(
    private val authRepository: AuthRepository,
    private val sessionRepository: SessionRepository,
) {
    suspend operator fun invoke() {
        authRepository.signOut()
        // The next person on this phone starts from the default.
        sessionRepository.clear()
    }
}
```

📄 **Create the test:** `…/features/auth/domain/usecase/SignOutUseCaseTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.domain.usecase

import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class SignOutUseCaseTest {

    private val authRepository = mockk<AuthRepository>()
    private val sessionRepository = mockk<SessionRepository>()
    private val useCase = SignOutUseCase(authRepository, sessionRepository)

    @Test
    fun `signs out of Firebase then forgets Remember Me`() = runTest {
        every { authRepository.signOut() } just Runs
        coEvery { sessionRepository.clear() } just Runs

        useCase()

        coVerifyOrder {
            authRepository.signOut()
            sessionRepository.clear()
        }
    }
}
```

| Code | Why |
|---|---|
| `every` for `signOut()`, `coEvery` for `clear()` | `signOut()` is a normal function, `clear()` is `suspend` |
| `coVerifyOrder { }` | Checks both calls happened **in this order**. Works for normal and `suspend` calls |

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.SignOutUseCaseTest"
```

✅ **Expected:** `1 PASSED`.

▶️ **All domain tests at once:**

```bash
./gradlew :app:testDebugUnitTest --tests "com.example.dukkanapp.features.auth.domain.*"
```

✅ **Expected:** `32 PASSED`. **Whole project:** `./gradlew :app:testDebugUnitTest` → `54 PASSED`.

---

## Part C — Data, Firebase Auth

> **In simple words**
>
> - **You build:** the real classes behind the domain interfaces: the ones that talk to Firebase Auth, and the one that saves Remember Me on disk.
> - **Flow:** `AuthRepositoryImpl` → `AuthRemoteDataSource` → `FirebaseAuth`, and `SessionRepositoryImpl` → `SessionLocalDataSource`.
> - **Why now:** the interfaces from Part B exist, so you can fill them in. Tests mock `FirebaseAuth` with ready-made `Task`s, so no network is needed.

The data layer is the only place that talks to Firebase. Two rules, one per layer:

```text
AuthRepositoryImpl   failureMapper.guardFailure { }  → never throws, returns AppResult
      │
AuthRemoteDataSource guardException { }              → throws only AppException
      │
FirebaseAuth         throws FirebaseAuthException, FirebaseNetworkException…
```

**How we test Firebase on the JVM:** we mock `FirebaseAuth` and `FirebaseUser` with MockK, and make their `Task`s with Google's `Tasks.forResult(value)` (a task that already succeeded) or `Tasks.forException(error)` (a task that already failed). `await()` returns or throws at once, with no network.

### Step C1 — `AuthUserMapper`: `FirebaseUser` → `AuthUser`

Why each line: [doc 02 Part D § 8.2](02_architecture_and_code.md#step-82-authusermapper-firebaseuser--authuser).

📄 **Create:** `features/auth/data/mapper/AuthUserMapper.kt`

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

A `FirebaseUser` is needed in many data tests. This helper builds a mock that looks like what Firebase returns.

📄 **Create the test helper:** `app/src/test/java/com/example/dukkanapp/testutil/FirebaseFakes.kt`

```kotlin
package com.example.dukkanapp.testutil

import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserInfo
import io.mockk.every
import io.mockk.mockk

/** One entry of FirebaseUser.providerData. */
fun fakeUserInfo(providerId: String, email: String? = null): UserInfo {
    val info = mockk<UserInfo>()
    every { info.providerId } returns providerId
    every { info.email } returns email
    return info
}

/** A FirebaseUser as Firebase returns it: providerData starts with the "firebase" entry. */
fun fakeFirebaseUser(
    uid: String = "uid-1",
    email: String? = "amira@example.com",
    displayName: String? = "Amira Ben Salah",
    isEmailVerified: Boolean = false,
    providerData: List<UserInfo> = listOf(fakeUserInfo("firebase"), fakeUserInfo("password", email)),
): FirebaseUser {
    val user = mockk<FirebaseUser>()
    every { user.uid } returns uid
    every { user.email } returns email
    every { user.displayName } returns displayName
    every { user.photoUrl } returns null
    every { user.isEmailVerified } returns isEmailVerified
    every { user.providerData } returns providerData
    return user
}
```

| Code | Why |
|---|---|
| `val info = mockk<UserInfo>()` then `every { info.email }` | Writing `info.` explicitly avoids a trap: inside a lambda, a parameter named `email` would hide the mock's own `email` |
| `photoUrl` returns `null` | `photoUrl` is an `android.net.Uri`, which can't be built on the JVM. The mapper's `?.toString()` is one line; the emulator test (Part J) runs it for real |

📄 **Create the test:** `…/features/auth/data/mapper/AuthUserMapperTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.data.mapper

import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.testutil.fakeFirebaseUser
import com.example.dukkanapp.testutil.fakeUserInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthUserMapperTest {

    @Test
    fun `copies the fields and drops the firebase provider entry`() {
        val firebaseUser = fakeFirebaseUser()

        val result = firebaseUser.toAuthUser()

        val expected = AuthUser(
            uid = "uid-1",
            email = "amira@example.com",
            displayName = "Amira Ben Salah",
            photoUrl = null,
            isEmailVerified = false,
            providerIds = listOf("password"),
        )
        assertEquals(expected, result)
    }

    @Test
    fun `falls back to the provider email when the top-level email is missing`() {
        val firebaseUser = fakeFirebaseUser(
            email = null,
            providerData = listOf(fakeUserInfo("firebase"), fakeUserInfo("facebook.com", "amira@fb.com")),
        )

        assertEquals("amira@fb.com", firebaseUser.toAuthUser().email)
    }

    @Test
    fun `a blank display name becomes null`() {
        assertNull(fakeFirebaseUser(displayName = "   ").toAuthUser().displayName)
    }

    @Test
    fun `a provider listed twice appears once`() {
        val firebaseUser = fakeFirebaseUser(
            providerData = listOf(
                fakeUserInfo("firebase"),
                fakeUserInfo("google.com"),
                fakeUserInfo("google.com"),
            ),
        )

        assertEquals(listOf("google.com"), firebaseUser.toAuthUser().providerIds)
    }
}
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.AuthUserMapperTest"
```

✅ **Expected:** `4 PASSED` — green? Go to the next step.

### Step C2 — `SocialCredentialMapper`: domain token → Firebase credential

📄 **Create:** `features/auth/data/mapper/SocialCredentialMapper.kt`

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

📄 **Create the test:** `…/features/auth/data/mapper/SocialCredentialMapperTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.data.mapper

import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.google.firebase.auth.FacebookAuthProvider
import com.google.firebase.auth.GoogleAuthProvider
import org.junit.Assert.assertEquals
import org.junit.Test

class SocialCredentialMapperTest {

    @Test
    fun `a Google token becomes a Google credential`() {
        val credential = SocialCredential.Google("id-token").toFirebaseCredential()

        assertEquals(GoogleAuthProvider.PROVIDER_ID, credential.provider)
    }

    @Test
    fun `a Facebook token becomes a Facebook credential`() {
        val credential = SocialCredential.Facebook("access-token").toFirebaseCredential()

        assertEquals(FacebookAuthProvider.PROVIDER_ID, credential.provider)
    }
}
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.SocialCredentialMapperTest"
```

✅ **Expected:** `2 PASSED` — green? Go to the next step.

> If this one fails with `Method … not mocked`, check Step 0.1's `isReturnDefaultValues = true`: the credential constructors check their arguments with Android's `TextUtils`.

### Step C3 — `AuthRemoteDataSource`: the only class that touches `FirebaseAuth`

Why each line and what each method throws: [doc 02 Part D § 8.1](02_architecture_and_code.md#step-81-authremotedatasource-the-only-class-that-touches-firebaseauth).

📄 **Create:** `features/auth/data/datasource/remote/AuthRemoteDataSource.kt`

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

📄 **Create the test:** `…/features/auth/data/datasource/remote/AuthRemoteDataSourceTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.data.datasource.remote

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.testutil.fakeFirebaseUser
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthRemoteDataSourceTest {

    private val auth = mockk<FirebaseAuth>()
    private val user = fakeFirebaseUser()
    private val dataSource = AuthRemoteDataSource(auth)

    private fun authResultWith(user: FirebaseUser?): AuthResult {
        val result = mockk<AuthResult>()
        every { result.user } returns user
        return result
    }

    @Test
    fun `createUser returns the new Firebase user`() = runTest {
        every { auth.createUserWithEmailAndPassword("amira@example.com", "secret123") } returns
            Tasks.forResult(authResultWith(user))

        val result = dataSource.createUser("amira@example.com", "secret123")

        assertSame(user, result)
    }

    @Test
    fun `createUser turns email already in use into an AppException`() = runTest {
        every { auth.createUserWithEmailAndPassword(any(), any()) } returns
            Tasks.forException<AuthResult>(FirebaseAuthUserCollisionException("ERROR_EMAIL_ALREADY_IN_USE", "taken"))

        val thrown = runCatching { dataSource.createUser("amira@example.com", "secret123") }.exceptionOrNull()

        assertTrue(thrown is AppException.Auth.EmailAlreadyInUse)
    }

    @Test
    fun `createUser fails cleanly when Firebase returns no user`() = runTest {
        every { auth.createUserWithEmailAndPassword(any(), any()) } returns Tasks.forResult(authResultWith(null))

        val thrown = runCatching { dataSource.createUser("amira@example.com", "secret123") }.exceptionOrNull()

        assertTrue(thrown is AppException.Auth.NoCurrentUser)
    }

    @Test
    fun `signInWithEmail turns a wrong password into an AppException`() = runTest {
        every { auth.signInWithEmailAndPassword(any(), any()) } returns
            Tasks.forException<AuthResult>(FirebaseAuthInvalidCredentialsException("ERROR_INVALID_CREDENTIAL", "bad"))

        val thrown = runCatching { dataSource.signInWithEmail("amira@example.com", "wrong") }.exceptionOrNull()

        assertTrue(thrown is AppException.Auth.InvalidCredential)
    }

    @Test
    fun `updateDisplayName sends the new name`() = runTest {
        val request = slot<UserProfileChangeRequest>()
        every { user.updateProfile(capture(request)) } returns Tasks.forResult<Void>(null)

        dataSource.updateDisplayName(user, "Amira Ben Salah")

        assertEquals("Amira Ben Salah", request.captured.displayName)
    }

    @Test
    fun `sendEmailVerification sets the email language before sending`() = runTest {
        every { auth.currentUser } returns user
        every { auth.setLanguageCode(any()) } just Runs
        every { user.sendEmailVerification() } returns Tasks.forResult<Void>(null)

        dataSource.sendEmailVerification("fr")

        verifyOrder {
            auth.setLanguageCode("fr")
            user.sendEmailVerification()
        }
    }

    @Test
    fun `sendEmailVerification fails with NoCurrentUser when signed out`() = runTest {
        every { auth.currentUser } returns null

        val thrown = runCatching { dataSource.sendEmailVerification("fr") }.exceptionOrNull()

        assertTrue(thrown is AppException.Auth.NoCurrentUser)
    }

    @Test
    fun `reloadCurrentUser asks the server then returns the fresh user`() = runTest {
        every { auth.currentUser } returns user
        every { user.reload() } returns Tasks.forResult<Void>(null)

        val result = dataSource.reloadCurrentUser()

        verify(exactly = 1) { user.reload() }
        assertSame(user, result)
    }

    @Test
    fun `sendPasswordResetEmail sets the language then sends`() = runTest {
        every { auth.setLanguageCode(any()) } just Runs
        every { auth.sendPasswordResetEmail("amira@example.com") } returns Tasks.forResult<Void>(null)

        dataSource.sendPasswordResetEmail("amira@example.com", "ar")

        verifyOrder {
            auth.setLanguageCode("ar")
            auth.sendPasswordResetEmail("amira@example.com")
        }
    }

    @Test
    fun `signOut is local and delegates to FirebaseAuth`() {
        every { auth.signOut() } just Runs

        dataSource.signOut()

        verify(exactly = 1) { auth.signOut() }
    }
}
```

| Code | Why |
|---|---|
| `Tasks.forResult(value)` | A `Task` that has already succeeded. `await()` returns `value` at once |
| `Tasks.forException<AuthResult>(error)` | A `Task` that has already failed. `await()` throws `error`, then `guardException` maps it. The `<AuthResult>` tells Kotlin the task type |
| `Tasks.forResult<Void>(null)` | Firebase's "no result" calls (`reload`, `updateProfile`, `sendEmailVerification`) return `Task<Void>` |
| `slot<…>()` + `capture(request)` | Records the argument the code passed, so the test can look inside it |
| `verifyOrder { }` | The language must be set **before** the email is sent, otherwise the email arrives in the previous language |
| No stub for `setLanguageCode` in the "signed out" test | MockK mocks are strict: if the code called it, the test would fail. So this also proves we check the user **first** |

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.AuthRemoteDataSourceTest"
```

✅ **Expected:** `10 PASSED` — green? Go to the next step.

### Step C4 — `AuthRepositoryImpl` (replace the placeholder)

Why each line: [doc 02 Part D § 8.4](02_architecture_and_code.md#step-84-authrepositoryimpl-replace-the-placeholder).

📄 **Replace:** `features/auth/data/repository/AuthRepositoryImpl.kt`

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

📄 **Create the test:** `…/features/auth/data/repository/AuthRepositoryImplTest.kt`

We use the **real** `DefaultFailureMapper` (with the fake reporter), so the test also proves the full mapping: data-source error → `AppFailure` the screen shows.

```kotlin
package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.getOrNull
import com.example.dukkanapp.core.error.mapper.DefaultFailureMapper
import com.example.dukkanapp.features.auth.data.datasource.remote.AuthRemoteDataSource
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.example.dukkanapp.testutil.FakeErrorReporter
import com.example.dukkanapp.testutil.fakeFirebaseUser
import com.google.firebase.auth.AdditionalUserInfo
import com.google.firebase.auth.AuthResult
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthRepositoryImplTest {

    private val remote = mockk<AuthRemoteDataSource>()
    private val reporter = FakeErrorReporter()
    private val repository = AuthRepositoryImpl(remote, DefaultFailureMapper(reporter))

    private val firebaseUser = fakeFirebaseUser()

    private fun socialResult(isNewUser: Boolean?): AuthResult {
        val result = mockk<AuthResult>()
        every { result.user } returns firebaseUser
        if (isNewUser == null) {
            every { result.additionalUserInfo } returns null
        } else {
            val info = mockk<AdditionalUserInfo>()
            every { info.isNewUser } returns isNewUser
            every { result.additionalUserInfo } returns info
        }
        return result
    }

    @Test
    fun `currentUser is null when signed out`() {
        every { remote.currentUser } returns null

        assertNull(repository.currentUser)
    }

    @Test
    fun `currentUser maps the cached Firebase user`() {
        every { remote.currentUser } returns firebaseUser

        assertEquals("uid-1", repository.currentUser?.uid)
    }

    @Test
    fun `signUpWithEmail creates the account and saves the name`() = runTest {
        coEvery { remote.createUser(any(), any()) } returns firebaseUser
        coEvery { remote.updateDisplayName(any(), any()) } just Runs

        val result = repository.signUpWithEmail("amira@example.com", "secret123", "Amira Ben Salah")

        assertEquals("uid-1", result.getOrNull()?.uid)
        coVerify { remote.updateDisplayName(firebaseUser, "Amira Ben Salah") }
    }

    @Test
    fun `signUpWithEmail succeeds even when the name could not be saved`() = runTest {
        coEvery { remote.createUser(any(), any()) } returns firebaseUser
        coEvery { remote.updateDisplayName(any(), any()) } throws AppException.Network.NoConnection()

        val result = repository.signUpWithEmail("amira@example.com", "secret123", "Amira Ben Salah")

        assertTrue(result is AppResult.Success)
    }

    @Test
    fun `signUpWithEmail returns EmailAlreadyInUse`() = runTest {
        coEvery { remote.createUser(any(), any()) } throws AppException.Auth.EmailAlreadyInUse()

        val result = repository.signUpWithEmail("amira@example.com", "secret123", "Amira Ben Salah")

        assertEquals(AppResult.Failure(AppFailure.Auth.EmailAlreadyInUse), result)
    }

    @Test
    fun `signInWithEmail hides whether the email exists`() = runTest {
        coEvery { remote.signInWithEmail(any(), any()) } throws AppException.Auth.UserNotFound()

        val result = repository.signInWithEmail("nobody@example.com", "secret123")

        assertEquals(AppResult.Failure(AppFailure.Auth.InvalidCredentials), result)
    }

    @Test
    fun `signInWithSocial tells when the account is new`() = runTest {
        coEvery { remote.signInWithCredential(any()) } returns socialResult(isNewUser = true)

        val result = repository.signInWithSocial(SocialCredential.Google("id-token"))

        assertEquals(true, result.getOrNull()?.isNewUser)
        assertEquals("uid-1", result.getOrNull()?.user?.uid)
    }

    @Test
    fun `signInWithSocial treats missing info as an existing account`() = runTest {
        coEvery { remote.signInWithCredential(any()) } returns socialResult(isNewUser = null)

        val result = repository.signInWithSocial(SocialCredential.Google("id-token"))

        assertEquals(false, result.getOrNull()?.isNewUser)
    }

    @Test
    fun `sendEmailVerification offline returns NoConnection`() = runTest {
        coEvery { remote.sendEmailVerification(any()) } throws AppException.Network.NoConnection()

        val result = repository.sendEmailVerification("fr")

        assertEquals(AppResult.Failure(AppFailure.Network.NoConnection), result)
    }

    @Test
    fun `reloadCurrentUser returns the fresh user`() = runTest {
        coEvery { remote.reloadCurrentUser() } returns fakeFirebaseUser(isEmailVerified = true)

        val result = repository.reloadCurrentUser()

        assertEquals(true, result.getOrNull()?.isEmailVerified)
    }

    @Test
    fun `sendPasswordResetEmail succeeds`() = runTest {
        coEvery { remote.sendPasswordResetEmail(any(), any()) } just Runs

        assertEquals(AppResult.Success(Unit), repository.sendPasswordResetEmail("amira@example.com", "fr"))
    }

    @Test
    fun `an unexpected bug becomes Unknown and is reported`() = runTest {
        val bug = IllegalStateException("bug")
        coEvery { remote.signInWithEmail(any(), any()) } throws bug

        val result = repository.signInWithEmail("amira@example.com", "secret123")

        assertEquals(AppResult.Failure(AppFailure.Unknown), result)
        assertEquals(listOf<Throwable>(bug), reporter.reported)
    }

    @Test
    fun `signOut delegates to the data source`() {
        every { remote.signOut() } just Runs

        repository.signOut()

        verify(exactly = 1) { remote.signOut() }
    }
}
```

| Code | Why |
|---|---|
| `mockk<AuthRemoteDataSource>()` | We test the **repository** alone. Whether the data source talks to Firebase correctly was Step C3's job |
| `coEvery { … } throws AppException…` | Simulates what `guardException` produces. The repository only ever sees `AppException` |
| `signInWithSocial(SocialCredential.Google(…))` | Runs the real `toFirebaseCredential()` from C2. The mock accepts `any()` credential |
| `an unexpected bug…` | Proves the "never crash" promise: even a programming error comes back as `AppResult.Failure(Unknown)`, and the team gets the report |

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.AuthRepositoryImplTest"
```

✅ **Expected:** `13 PASSED` — green? Go to the next step.

### Step C5 — `SessionLocalDataSource`: Remember Me on disk

📄 **Create:** `features/auth/data/datasource/local/SessionLocalDataSource.kt`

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

📄 **Create the test:** `…/features/auth/data/datasource/local/SessionLocalDataSourceTest.kt`

No mock here: a **real** DataStore, written to a temporary file that JUnit deletes after each test. The test then checks what is really stored.

```kotlin
package com.example.dukkanapp.features.auth.data.datasource.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SessionLocalDataSourceTest {

    @get:Rule
    val tmpFolder = TemporaryFolder()

    private val testScope = TestScope(UnconfinedTestDispatcher() + Job())

    // A real DataStore in a temporary file. Created lazily, when the rule's folder exists.
    private val dataSource by lazy {
        SessionLocalDataSource(
            PreferenceDataStoreFactory.create(
                scope = testScope,
                produceFile = { tmpFolder.newFile("session_test.preferences_pb") },
            ),
        )
    }

    @Test
    fun `Remember Me is off when nothing is stored`() = testScope.runTest {
        assertFalse(dataSource.isRememberMeEnabled())
    }

    @Test
    fun `stores Remember Me`() = testScope.runTest {
        dataSource.setRememberMe(true)

        assertTrue(dataSource.isRememberMeEnabled())
    }

    @Test
    fun `clear goes back to the default`() = testScope.runTest {
        dataSource.setRememberMe(true)

        dataSource.clear()

        assertFalse(dataSource.isRememberMeEnabled())
    }
}
```

| Code | Why |
|---|---|
| `TemporaryFolder` rule | A fresh empty folder per test, deleted afterwards. Tests never see each other's data |
| `.preferences_pb` | DataStore Preferences requires this file extension |
| `by lazy` | The rule creates the folder just before the test runs, after the fields are built. `lazy` waits until the first use |
| `testScope.runTest` | DataStore and the test share one scope, so writes are finished before the next line reads |

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.SessionLocalDataSourceTest"
```

✅ **Expected:** `3 PASSED` — green? Go to the next step.

### Step C6 — `SessionRepositoryImpl`

📄 **Create:** `features/auth/data/repository/SessionRepositoryImpl.kt`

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

📄 **Create the test:** `…/features/auth/data/repository/SessionRepositoryImplTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.error.mapper.DefaultFailureMapper
import com.example.dukkanapp.features.auth.data.datasource.local.SessionLocalDataSource
import com.example.dukkanapp.testutil.FakeErrorReporter
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRepositoryImplTest {

    private val local = mockk<SessionLocalDataSource>()
    private val repository = SessionRepositoryImpl(local, DefaultFailureMapper(FakeErrorReporter()))

    @Test
    fun `returns the stored value`() = runTest {
        coEvery { local.isRememberMeEnabled() } returns true

        assertTrue(repository.isRememberMeEnabled())
    }

    @Test
    fun `a disk error means not remembered`() = runTest {
        coEvery { local.isRememberMeEnabled() } throws AppException.Storage.Io()

        assertFalse(repository.isRememberMeEnabled())
    }

    @Test
    fun `a failed write does not crash`() = runTest {
        coEvery { local.setRememberMe(any()) } throws AppException.Storage.Io()

        repository.setRememberMe(true) // the test passes if nothing is thrown
    }
}
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.SessionRepositoryImplTest"
```

✅ **Expected:** `3 PASSED`.

▶️ **Whole project so far:**

```bash
./gradlew :app:testDebugUnitTest
```

✅ **Expected:** `89 PASSED` (54 + 4 + 2 + 10 + 13 + 3 + 3).

---

## Part D — Data, Firestore `users/{uid}` and DI

> **In simple words**
>
> - **You build:** the code that writes the user's profile `users/{uid}` in Firestore, then `AuthModule`, which tells Hilt which class to use for each interface.
> - **Flow:** `UserRepositoryImpl` → `UserRemoteDataSource` → Firestore `users/{uid}` (a transaction).
> - **Why now:** it's the last piece of the data layer. After D5, Hilt can build every use case, so the screens can use them.

### Step D1 — `FirestorePaths`

📄 **Create:** `core/firebase/FirestorePaths.kt`

```kotlin
package com.example.dukkanapp.core.firebase

/**
 * Firestore collection names. A typo in a path string creates a NEW collection silently,
 * so every path is written exactly once, here. Must match firestore.rules (doc 05).
 */
object FirestorePaths {
    const val USERS = "users"

    /** Subcollection of users/{uid}: one document per app install (later, see "Later"). */
    const val DEVICES = "devices"
}
```

> 🧪 **No test for this file:** constants only. Step D3's test checks the data source uses `FirestorePaths.USERS`.

### Step D2 — `UserFirestoreMapper`: field names and maps

Why maps and not a data class: [doc 02 Part E § 9.1](02_architecture_and_code.md#step-91-userfirestoremapper-field-names-and-maps).

📄 **Create:** `features/auth/data/mapper/UserFirestoreMapper.kt`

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

📄 **Create the test:** `…/features/auth/data/mapper/UserFirestoreMapperTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.data.mapper

import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.testutil.testAuthUser
import com.google.firebase.firestore.FieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserFirestoreMapperTest {

    private val user = testAuthUser()

    @Test
    fun `sync fields hold only what Auth owns`() {
        val fields = user.toSyncFields("fr")

        assertEquals(
            setOf(
                UserFields.EMAIL,
                UserFields.AUTH_PROVIDERS,
                UserFields.LANGUAGE_CODE,
                UserFields.UPDATED_AT,
                UserFields.LAST_LOGIN_AT,
            ),
            fields.keys,
        )
        assertEquals("amira@example.com", fields[UserFields.EMAIL])
        assertEquals(listOf("password"), fields[UserFields.AUTH_PROVIDERS])
        assertEquals("fr", fields[UserFields.LANGUAGE_CODE])
        assertTrue(fields[UserFields.UPDATED_AT] is FieldValue)
    }

    @Test
    fun `sync fields leave out a missing email`() {
        val fields = testAuthUser(email = null).toSyncFields("fr")

        assertFalse(fields.containsKey(UserFields.EMAIL))
    }

    @Test
    fun `the new document adds names, photo, opt-in and createdAt`() {
        val document = user.toNewUserDocument("fr", NewUserProfile("Amira", "Ben Salah", marketingOptIn = true))

        assertEquals("Amira Ben Salah", document[UserFields.DISPLAY_NAME])
        assertEquals("Amira", document[UserFields.FIRST_NAME])
        assertEquals("Ben Salah", document[UserFields.LAST_NAME])
        assertEquals(true, document[UserFields.MARKETING_NOTIFICATIONS_ENABLED])
        assertTrue(document[UserFields.CREATED_AT] is FieldValue)
        assertEquals("amira@example.com", document[UserFields.EMAIL]) // the sync fields are included
    }

    @Test
    fun `names longer than the rules allow are cut to 50 characters`() {
        val longName = "A".repeat(80)

        val document = user.toNewUserDocument("fr", NewUserProfile(longName, null, marketingOptIn = false))

        assertEquals(50, (document[UserFields.FIRST_NAME] as String).length)
    }
}
```

| Code | Why |
|---|---|
| `assertEquals(setOf(…), fields.keys)` | Checks the **exact** key list. One extra key and the security rules' `hasOnly([...])` would reject the write with `PERMISSION_DENIED` |
| `is FieldValue` | `serverTimestamp()` is a placeholder object that the server replaces with its own time. We check its type |

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.UserFirestoreMapperTest"
```

✅ **Expected:** `4 PASSED` — green? Go to the next step.

### Step D3 — `UserRemoteDataSource`: the transaction

Why a transaction, and what it can throw: [doc 02 Part E § 9.2](02_architecture_and_code.md#step-92-userremotedatasource-the-transaction).

📄 **Create:** `features/auth/data/datasource/remote/UserRemoteDataSource.kt`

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

📄 **Create the test:** `…/features/auth/data/datasource/remote/UserRemoteDataSourceTest.kt`

The trick: when the code calls `runTransaction { … }`, our mock **runs the block right away** with a fake `Transaction`, like the server would on its first try.

```kotlin
package com.example.dukkanapp.features.auth.data.datasource.remote

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.firebase.FirestorePaths
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Transaction
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UserRemoteDataSourceTest {

    private val firestore = mockk<FirebaseFirestore>()
    private val collection = mockk<CollectionReference>()
    private val ref = mockk<DocumentReference>()
    private val transaction = mockk<Transaction>()
    private val snapshot = mockk<DocumentSnapshot>()
    private val dataSource = UserRemoteDataSource(firestore)

    private val newDocument = mapOf<String, Any?>("email" to "amira@example.com", "firstName" to "Amira")
    private val syncFields = mapOf<String, Any?>("email" to "amira@example.com")

    @Before
    fun setUp() {
        every { firestore.collection(FirestorePaths.USERS) } returns collection
        every { collection.document("uid-1") } returns ref
        every { transaction.get(ref) } returns snapshot
        every { transaction.set(ref, any()) } returns transaction
        every { transaction.update(ref, any<Map<String, Any>>()) } returns transaction
        // Run the transaction body at once with our fake Transaction, like the server's first try.
        every { firestore.runTransaction(any<Transaction.Function<Any?>>()) } answers {
            Tasks.forResult(firstArg<Transaction.Function<Any?>>().apply(transaction))
        }
    }

    @Test
    fun `creates the document when it does not exist`() = runTest {
        every { snapshot.exists() } returns false

        dataSource.createOrUpdate("uid-1", newDocument, syncFields)

        verify(exactly = 1) { transaction.set(ref, newDocument) }
        verify(exactly = 0) { transaction.update(ref, any<Map<String, Any>>()) }
    }

    @Test
    fun `updates only the sync fields when it exists`() = runTest {
        every { snapshot.exists() } returns true

        dataSource.createOrUpdate("uid-1", newDocument, syncFields)

        verify(exactly = 1) { transaction.update(ref, syncFields) }
        verify(exactly = 0) { transaction.set(ref, any()) }
    }

    @Test
    fun `turns a rules rejection into PermissionDenied`() = runTest {
        every { firestore.runTransaction(any<Transaction.Function<Any?>>()) } returns
            Tasks.forException(
                FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED),
            )

        val thrown = runCatching { dataSource.createOrUpdate("uid-1", newDocument, syncFields) }.exceptionOrNull()

        assertTrue(thrown is AppException.Firestore.PermissionDenied)
    }
}
```

| Code | Why |
|---|---|
| `answers { … firstArg<…>().apply(transaction) }` | `answers` runs code when the mock is called. `firstArg` is the lambda the production code passed. `apply(transaction)` runs it with our fake |
| `any<Map<String, Any>>()` on `update` | `Transaction.update` has several versions (by map, by field name…). The type tells MockK which one |
| `verify(exactly = 0) { transaction.set(…) }` | The most important check: an existing profile is **never** overwritten (that would erase names the user edited) |

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.UserRemoteDataSourceTest"
```

✅ **Expected:** `3 PASSED` — green? Go to the next step.

### Step D4 — `UserRepositoryImpl`

📄 **Create:** `features/auth/data/repository/UserRepositoryImpl.kt`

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

📄 **Create the test:** `…/features/auth/data/repository/UserRepositoryImplTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.mapper.DefaultFailureMapper
import com.example.dukkanapp.features.auth.data.datasource.remote.UserRemoteDataSource
import com.example.dukkanapp.features.auth.data.mapper.UserFields
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.testutil.FakeErrorReporter
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class UserRepositoryImplTest {

    private val remote = mockk<UserRemoteDataSource>()
    private val repository = UserRepositoryImpl(remote, DefaultFailureMapper(FakeErrorReporter()))

    @Test
    fun `builds the new document from the sign-up form`() = runTest {
        val newDocument = slot<Map<String, Any?>>()
        coEvery { remote.createOrUpdate("uid-1", capture(newDocument), any()) } just Runs

        val result = repository.createOrSyncProfile(
            user = testAuthUser(),
            languageCode = "fr",
            newProfile = NewUserProfile("Amira", "Ben Salah", marketingOptIn = true),
        )

        assertEquals(AppResult.Success(Unit), result)
        assertEquals("Amira", newDocument.captured[UserFields.FIRST_NAME])
        assertEquals(true, newDocument.captured[UserFields.MARKETING_NOTIFICATIONS_ENABLED])
    }

    @Test
    fun `takes the names from the display name when there is no form`() = runTest {
        val newDocument = slot<Map<String, Any?>>()
        coEvery { remote.createOrUpdate(any(), capture(newDocument), any()) } just Runs

        repository.createOrSyncProfile(testAuthUser(displayName = "Sami Trabelsi"), "fr", newProfile = null)

        assertEquals("Sami", newDocument.captured[UserFields.FIRST_NAME])
        assertEquals("Trabelsi", newDocument.captured[UserFields.LAST_NAME])
        assertEquals(false, newDocument.captured[UserFields.MARKETING_NOTIFICATIONS_ENABLED])
    }

    @Test
    fun `returns PermissionDenied when the rules refuse the write`() = runTest {
        coEvery { remote.createOrUpdate(any(), any(), any()) } throws AppException.Firestore.PermissionDenied()

        val result = repository.createOrSyncProfile(testAuthUser(), "fr", newProfile = null)

        assertEquals(AppResult.Failure(AppFailure.Data.PermissionDenied), result)
    }
}
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.UserRepositoryImplTest"
```

✅ **Expected:** `3 PASSED` — green? Go to the next step.

### Step D5 — `AuthModule`: bind the repositories

📄 **Replace:** `features/auth/di/AuthModule.kt`

```kotlin
package com.example.dukkanapp.features.auth.di

import com.example.dukkanapp.features.auth.data.repository.AuthRepositoryImpl
import com.example.dukkanapp.features.auth.data.repository.SessionRepositoryImpl
import com.example.dukkanapp.features.auth.data.repository.UserRepositoryImpl
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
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
    abstract fun bindSessionRepository(impl: SessionRepositoryImpl): SessionRepository
}
```

Why `@Binds`, why `@Singleton`, and why data sources and use cases need no binding: [doc 02 Part E § 9.7](02_architecture_and_code.md#step-97-authmodule-all-bindings).

> 🧪 **No test for this file:** Hilt checks it at **build time**. A missing binding is a compile error, not a test failure.

▶️ **Build and run everything:**

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

✅ **Expected:** `BUILD SUCCESSFUL`, then `99 PASSED` (89 + 4 + 3 + 3).

| Hilt error | Fix |
|---|---|
| `[Dagger/MissingBinding] UserRepository cannot be provided` | A `@Binds` line is missing above |
| `[Dagger/DuplicateBindings] AuthRepository is bound multiple times` | Another module still binds it. Keep one |

The data layer is done. From here on, each part connects one screen.

---

## Part E — Sign up (02.3)

> **In simple words**
>
> - **You build:** the real "Create account" button: only `SignUpViewModel` changes.
> - **Flow:** `SignUpClicked` → `SignUpViewModel` → `SignUpWithEmailUseCase` → 02.6 Verify email, or a toast.
> - **Why now:** everything below the screen is ready. This is the first screen in Amira's journey, and it's where you learn how to test a ViewModel.

The screen, state, intents and effects stay as they are. Only the ViewModel's `TODO(firebase)` is replaced. The flow and every failure the user can hit: [doc 03 Part A](03_screen_flows.md#part-a-flow-sign-up-figma-023--026).

### How to test a ViewModel (read once)

```kotlin
class XxxViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()   // 1. Dispatchers.Main → test dispatcher

    private val someUseCase = mockk<SomeUseCase>()   // 2. fake the use cases

    @Test
    fun `…`() = runTest {
        coEvery { someUseCase(any()) } returns AppResult.Success(…)   // arrange
        viewModel.onIntent(XxxIntent.SomethingClicked)               // act: like the screen does
        assertEquals(…, viewModel.state.value)                       // assert the state…
        viewModel.effect.test { assertEquals(…, awaitItem()) }       // …and the effects (Turbine)
    }
}
```

- **State** is a `StateFlow`: read `viewModel.state.value` directly.
- **Effects** go through a `Channel` that keeps them until someone collects. So you can act first and read the effects afterwards with `effect.test { awaitItem() }`.

### Step E1 — `SignUpViewModel`

📄 **Replace:** `features/auth/presentation/logic/signup/SignUpViewModel.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.signup

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.error.fold
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.core.utils.constants.AppLinks
import com.example.dukkanapp.features.auth.domain.usecase.SignUpWithEmailUseCase
import com.example.dukkanapp.features.auth.domain.validation.AuthFormValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SignUpViewModel @Inject constructor(
    private val signUpWithEmail: SignUpWithEmailUseCase,
) : AppViewModel<SignUpUiState, SignUpIntent, SignUpEffect>(
    initialState = SignUpUiState(),
) {
    override fun onIntent(intent: SignUpIntent) {
        when (intent) {
            // Typing again clears that field's error.
            is SignUpIntent.FullNameChanged -> setState { copy(fullName = intent.fullName, fullNameError = null) }
            is SignUpIntent.EmailChanged -> setState { copy(email = intent.email, emailError = null) }
            is SignUpIntent.PasswordChanged -> setState { copy(password = intent.password, passwordError = null) }
            is SignUpIntent.AcceptTermsChanged -> setState { copy(acceptedTerms = intent.checked, termsError = null) }
            is SignUpIntent.MarketingOptInChanged -> setState { copy(marketingOptIn = intent.checked) }
            SignUpIntent.TermsClicked -> sendEffect(SignUpEffect.OpenUrl(AppLinks.TERMS))
            SignUpIntent.PrivacyClicked -> sendEffect(SignUpEffect.OpenUrl(AppLinks.PRIVACY))
            SignUpIntent.SignUpClicked -> onSignUpClicked()
            SignUpIntent.LoginClicked -> sendEffect(SignUpEffect.NavigateToLogin)
            SignUpIntent.BackClicked -> sendEffect(SignUpEffect.NavigateBack)
        }
    }

    private fun onSignUpClicked() {
        val current = currentState
        if (current.isLoading) return

        val fullName = current.fullName.trim()
        val email = current.email.trim()
        val fullNameError = AuthFormValidator.validateFullName(fullName)
        val emailError = AuthFormValidator.validateEmail(email)
        val passwordError = AuthFormValidator.validateNewPassword(current.password)
        val termsError = AuthFormValidator.validateTermsAccepted(current.acceptedTerms)

        if (listOf(fullNameError, emailError, passwordError, termsError).any { it != null }) {
            setState {
                copy(
                    fullNameError = fullNameError?.toUiText(),
                    emailError = emailError?.toUiText(),
                    passwordError = passwordError?.toUiText(),
                    termsError = termsError?.toUiText(),
                )
            }
            return
        }

        // Set synchronously, before launch, so a double tap can't create two accounts.
        setState { copy(isLoading = true) }
        viewModelScope.launch {
            val params = SignUpWithEmailUseCase.Params(
                fullName = fullName,
                email = email,
                password = current.password,
                marketingOptIn = current.marketingOptIn,
            )
            signUpWithEmail(params).fold(
                onSuccess = { outcome ->
                    // isLoading stays true: the screen is leaving, the button must not flash back.
                    sendEffect(
                        SignUpEffect.NavigateToEmailVerification(
                            email = outcome.user.email ?: email,
                            emailJustSent = outcome.verificationEmailSent,
                        ),
                    )
                },
                onFailure = { failure ->
                    setState { copy(isLoading = false) }
                    sendEffect(SignUpEffect.ShowToast(failure.toToastMessage()))
                },
            )
        }
    }
}
```

What changed and why, line by line: [doc 03 Part A § 2](03_screen_flows.md#2-signupviewmodel).

📄 **Create the test:** `…/features/auth/presentation/logic/signup/SignUpViewModelTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.signup

import app.cash.turbine.test
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.core.error.validation.ValidationError
import com.example.dukkanapp.features.auth.domain.model.SignUpOutcome
import com.example.dukkanapp.features.auth.domain.usecase.SignUpWithEmailUseCase
import com.example.dukkanapp.testutil.MainDispatcherRule
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class SignUpViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val signUpWithEmail = mockk<SignUpWithEmailUseCase>()
    private lateinit var viewModel: SignUpViewModel

    @Before
    fun setUp() {
        viewModel = SignUpViewModel(signUpWithEmail)
    }

    /** Types a valid form, with spaces around the name and email like a real user might. */
    private fun fillValidForm() {
        viewModel.onIntent(SignUpIntent.FullNameChanged("  Amira Ben Salah "))
        viewModel.onIntent(SignUpIntent.EmailChanged(" amira@example.com "))
        viewModel.onIntent(SignUpIntent.PasswordChanged("secret123"))
        viewModel.onIntent(SignUpIntent.AcceptTermsChanged(true))
    }

    @Test
    fun `an empty form shows field errors and does not call Firebase`() = runTest {
        viewModel.onIntent(SignUpIntent.SignUpClicked)

        val state = viewModel.state.value
        assertEquals(ValidationError.FullNameEmpty.toUiText(), state.fullNameError)
        assertEquals(ValidationError.EmailEmpty.toUiText(), state.emailError)
        assertEquals(ValidationError.PasswordEmpty.toUiText(), state.passwordError)
        assertEquals(ValidationError.TermsNotAccepted.toUiText(), state.termsError)
        coVerify(exactly = 0) { signUpWithEmail(any()) }
    }

    @Test
    fun `trims the name and email but not the password`() = runTest {
        val params = slot<SignUpWithEmailUseCase.Params>()
        coEvery { signUpWithEmail(capture(params)) } returns
            AppResult.Success(SignUpOutcome(testAuthUser(), verificationEmailSent = true))
        fillValidForm()

        viewModel.onIntent(SignUpIntent.SignUpClicked)

        assertEquals("Amira Ben Salah", params.captured.fullName)
        assertEquals("amira@example.com", params.captured.email)
        assertEquals("secret123", params.captured.password)
    }

    @Test
    fun `success opens Verify email with the resend cooldown`() = runTest {
        coEvery { signUpWithEmail(any()) } returns
            AppResult.Success(SignUpOutcome(testAuthUser(), verificationEmailSent = true))
        fillValidForm()

        viewModel.onIntent(SignUpIntent.SignUpClicked)

        viewModel.effect.test {
            assertEquals(SignUpEffect.NavigateToEmailVerification("amira@example.com", emailJustSent = true), awaitItem())
        }
        // The spinner stays on while the screen leaves.
        assertTrue(viewModel.state.value.isLoading)
    }

    @Test
    fun `when the email failed, Verify email opens without the cooldown`() = runTest {
        coEvery { signUpWithEmail(any()) } returns
            AppResult.Success(SignUpOutcome(testAuthUser(), verificationEmailSent = false))
        fillValidForm()

        viewModel.onIntent(SignUpIntent.SignUpClicked)

        viewModel.effect.test {
            assertEquals(SignUpEffect.NavigateToEmailVerification("amira@example.com", emailJustSent = false), awaitItem())
        }
    }

    @Test
    fun `a failure stops the spinner and shows a toast`() = runTest {
        coEvery { signUpWithEmail(any()) } returns AppResult.Failure(AppFailure.Auth.EmailAlreadyInUse)
        fillValidForm()

        viewModel.onIntent(SignUpIntent.SignUpClicked)

        assertFalse(viewModel.state.value.isLoading)
        viewModel.effect.test {
            assertEquals(SignUpEffect.ShowToast(AppFailure.Auth.EmailAlreadyInUse.toToastMessage()), awaitItem())
        }
    }

    @Test
    fun `a double tap creates only one account`() = runTest {
        // The first sign-up stays "in progress" until we complete it.
        val pending = CompletableDeferred<AppResult<SignUpOutcome>>()
        coEvery { signUpWithEmail(any()) } coAnswers { pending.await() }
        fillValidForm()

        viewModel.onIntent(SignUpIntent.SignUpClicked)
        viewModel.onIntent(SignUpIntent.SignUpClicked)

        coVerify(exactly = 1) { signUpWithEmail(any()) }
        pending.complete(AppResult.Success(SignUpOutcome(testAuthUser(), verificationEmailSent = true)))
    }
}
```

| Code | Why |
|---|---|
| `ValidationError.EmailEmpty.toUiText()` in the assertion | Compares with what the screen will show, without hard-coding a string id |
| `effect.test { awaitItem() }` | Turbine reads the next effect. If none comes within 3 s (real time), the test fails with a clear message |
| `CompletableDeferred` | A value you complete by hand. The first sign-up is "still running", so the second tap must be ignored. Without the `isLoading` check, `exactly = 1` fails |
| `pending.complete(…)` at the end | Lets the launched coroutine finish cleanly |

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.SignUpViewModelTest"
```

✅ **Expected:** `6 PASSED` — green? Then try it for real.

▶️ **Manual check:** run the app, sign up with a real email → spinner → 02.6 with your email. In the Firebase console: Authentication → Users shows the account, Firestore → `users/{uid}` shows the profile. More manual tests: [doc 03 Part A § 5](03_screen_flows.md#5-manual-test).

> The verification screen still uses its placeholder logic until Part F, so "I've verified" doesn't work yet. That's expected.

---

## Part F — Verify email (02.6 / 02.7)

> **In simple words**
>
> - **You build:** `EmailVerificationViewModel`, which notices that Amira clicked the link in her email.
> - **Flow:** `ScreenResumed` or "I've verified" → `CheckEmailVerificationUseCase` (`reload()`) → 02.5 All set, Home, stay on 02.6, or the 02.7 red box.
> - **Why now:** it's the next screen after sign up. Until the email is verified, an email account can't reach Home.

How verification really works and why we call `reload()` on every resume: [doc 03 Part B § 1](03_screen_flows.md#1-how-verification-really-works).

### Step F1 — `EmailVerificationViewModel`

Same as [doc 03 Part B § 2](03_screen_flows.md#2-emailverificationviewmodel), with **one difference**: the route arguments are read with `savedStateHandle.get(...)` instead of `toRoute()`.

| | `toRoute<AppRoute.EmailVerificationScreen>()` | `savedStateHandle.get<String>("email")` |
|---|---|---|
| In the app | ✓ | ✓ same value: type-safe navigation stores each argument under its **property name** |
| In a JVM unit test | ✗ needs Android's `Bundle` | ✓ `SavedStateHandle(mapOf("email" to …))` |
| Risk | — | Renaming the property in `AppRoute` without renaming the key. The constants below sit next to a comment that says so |

📄 **Replace:** `features/auth/presentation/logic/emailverification/EmailVerificationViewModel.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.emailverification

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.feedback.AppToastMessage
import com.example.dukkanapp.core.common.components.feedback.AppToastType
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.fold
import com.example.dukkanapp.core.usecase.NoParams
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.usecase.CheckEmailVerificationUseCase
import com.example.dukkanapp.features.auth.domain.usecase.GetCurrentUserUseCase
import com.example.dukkanapp.features.auth.domain.usecase.SendEmailVerificationUseCase
import com.example.dukkanapp.features.auth.domain.usecase.SignOutUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EmailVerificationViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    getCurrentUser: GetCurrentUserUseCase,
    private val checkEmailVerification: CheckEmailVerificationUseCase,
    private val sendEmailVerification: SendEmailVerificationUseCase,
    private val signOut: SignOutUseCase,
) : AppViewModel<EmailVerificationUiState, EmailVerificationIntent, EmailVerificationEffect>(
    initialState = EmailVerificationUiState(
        // Firebase is the source of truth; the route value is only a fallback.
        email = getCurrentUser()?.email ?: savedStateHandle.get<String>(ARG_EMAIL).orEmpty(),
    ),
) {
    /** True when sign-up has just sent the email, i.e. a brand-new account (→ 02.5 All set). */
    private val emailJustSent = savedStateHandle.get<Boolean>(ARG_EMAIL_JUST_SENT) ?: false

    private var checkJob: Job? = null
    private var cooldownJob: Job? = null

    init {
        // Sign-up has just sent the email: resending right away would hit Firebase's rate limit.
        if (emailJustSent) startResendCooldown()
    }

    override fun onIntent(intent: EmailVerificationIntent) {
        when (intent) {
            EmailVerificationIntent.ScreenResumed -> checkVerification(silent = true)
            EmailVerificationIntent.CheckClicked -> checkVerification(silent = false)
            EmailVerificationIntent.ResendClicked -> resend()
            EmailVerificationIntent.OpenEmailAppClicked -> sendEffect(EmailVerificationEffect.OpenEmailApp)
            EmailVerificationIntent.EmailAppUnavailable ->
                showToast(R.string.email_verification_no_email_app, AppToastType.Error)
            EmailVerificationIntent.NotVerifiedDismissed -> setState { copy(isNotVerified = false) }
            EmailVerificationIntent.ChangeEmailClicked -> signOutAndLeave(toSignUp = true)
            EmailVerificationIntent.BackClicked -> signOutAndLeave()
        }
    }

    /**
     * [silent] = automatic check on resume: only navigates, never shows 02.7 or a toast.
     * One check at a time: a resume during a manual check doesn't start a second one.
     */
    private fun checkVerification(silent: Boolean) {
        if (checkJob?.isActive == true || currentState.isSigningOut) return
        if (!silent) setState { copy(isChecking = true) }

        checkJob = viewModelScope.launch {
            checkEmailVerification(NoParams).fold(
                onSuccess = { user -> onUserReloaded(user, silent) },
                onFailure = { failure -> onCheckFailed(failure, silent) },
            )
            setState { copy(isChecking = false) }
        }
    }

    private fun onUserReloaded(user: AuthUser, silent: Boolean) {
        when {
            user.isEmailVerified -> sendEffect(
                if (emailJustSent) EmailVerificationEffect.NavigateToAllSet(user.firstName)
                else EmailVerificationEffect.NavigateToHome,
            )
            // Figma 02.7: the error toast replaces the steps card.
            !silent -> setState { copy(isNotVerified = true) }
        }
    }

    private fun onCheckFailed(failure: AppFailure, silent: Boolean) {
        when {
            // Account deleted/disabled or signed out elsewhere: this screen can't recover.
            failure == AppFailure.Auth.SessionExpired || failure == AppFailure.Auth.UserDisabled -> {
                sendEffect(EmailVerificationEffect.ShowToast(failure.toToastMessage()))
                signOutAndLeave()
            }
            // On resume, a network blip is not worth a red toast: the user didn't ask.
            !silent -> sendEffect(EmailVerificationEffect.ShowToast(failure.toToastMessage()))
        }
    }

    private fun resend() {
        if (!currentState.canResend) return
        // A new link is on its way: back from 02.7 to 02.6.
        setState { copy(isResending = true, isNotVerified = false) }

        viewModelScope.launch {
            sendEmailVerification(NoParams).fold(
                onSuccess = {
                    showToast(R.string.email_verification_resent_success, AppToastType.Success)
                    startResendCooldown()
                },
                onFailure = { failure ->
                    sendEffect(EmailVerificationEffect.ShowToast(failure.toToastMessage()))
                    // Rate limited: still wait, otherwise the next tap fails the same way.
                    if (failure == AppFailure.Network.RateLimited) startResendCooldown()
                },
            )
            setState { copy(isResending = false) }
        }
    }

    /** Back and "Change" leave this screen signed out, so the auth flow starts clean. */
    private fun signOutAndLeave(toSignUp: Boolean = false) {
        if (currentState.isSigningOut) return
        setState { copy(isSigningOut = true) }
        checkJob?.cancel()

        viewModelScope.launch {
            signOut()
            sendEffect(
                if (toSignUp) EmailVerificationEffect.NavigateToSignUp
                else EmailVerificationEffect.NavigateToAuthOptions,
            )
        }
    }

    private fun startResendCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (seconds in RESEND_COOLDOWN_SECONDS downTo 1) {
                setState { copy(resendCooldownSeconds = seconds) }
                delay(ONE_SECOND_MS)
            }
            setState { copy(resendCooldownSeconds = 0) }
        }
    }

    private fun showToast(@StringRes titleRes: Int, type: AppToastType) =
        sendEffect(EmailVerificationEffect.ShowToast(AppToastMessage(AppUiText.Res(titleRes), type)))

    private companion object {
        /**
         * Property names of AppRoute.EmailVerificationScreen. Type-safe navigation stores each
         * argument under its property name: rename both together.
         */
        const val ARG_EMAIL = "email"
        const val ARG_EMAIL_JUST_SENT = "emailJustSent"

        const val RESEND_COOLDOWN_SECONDS = 60
        const val ONE_SECOND_MS = 1_000L
    }
}
```
What the test needs

@get:Rule val mainDispatcherRule = MainDispatcherRule()   // 1. fake the main thread
private val signUpWithEmail = mockk<SignUpWithEmailUseCase>()   // 2. fake use case (no Firebase)
private lateinit var viewModel: SignUpViewModel                  // 3. the REAL ViewModel
The idea is that you test the real ViewModel, and fake everything below it. You tell the fake use case what to answer, then check what the ViewModel does with the answer.

The order JUnit runs things

Rule starts        → Dispatchers.Main = test dispatcher       (MainDispatcherRule.starting)
@Before setUp()    → viewModel = SignUpViewModel(fake use case)   (new ViewModel for every test)
@Test runs         → your test
Rule finishes      → Dispatchers.Main reset                    (MainDispatcherRule.finished)
The rule goes first, so Dispatchers.Main is already fake when the ViewModel is created. Each test also gets a fresh ViewModel, so no test leaks into another.

The dispatcher is UnconfinedTestDispatcher, so viewModelScope.launch { } runs immediately. When onIntent(SignUpClicked) returns, the ViewModel has already called the use case and handled the answer. That's why the test can check the result on the very next line.

Two ways the ViewModel talks to the screen
Your AppViewModel has two outputs, and they are read differently in tests:

State	Effect
What it is	What the screen shows now (text, errors, spinner)	A one-time event (navigate, toast)
Type	StateFlow	Channel (as a Flow)
Always has a value?	Yes, the latest one	No, only when something happened
In a test	viewModel.state.value (just read it)	viewModel.effect.test { awaitItem() }
Why effects use a channel: a navigation event must happen once. If it were state, rotating the phone would navigate again. A channel hands each effect to one collector, then it's gone. It's UNLIMITED, so effects wait in line until someone collects them.

effect.test { } (Turbine)
Turbine is a small library for testing flows one item at a time.


viewModel.onIntent(SignUpIntent.SignUpClicked)      // 1. act: the effect is sent and waits in the channel

viewModel.effect.test {                              // 2. start collecting
    assertEquals(NavigateToEmailVerification(...), awaitItem())   // 3. take the next item
}

Channel (waiting line)
  [ NavigateToEmailVerification ]  ← sent during step 1
         │
         ▼  step 2: test { } begins collecting
   awaitItem()  → hands over that item → assertEquals checks it
awaitItem() waits for the next effect. If none comes within about 3 seconds (real time), the test fails with a clear message.
At the end of test { }, Turbine fails the test if there are unconsumed effects left. So if the ViewModel sent a toast and a navigation but you only check one, the test fails. That keeps your tests honest.
expectNoEvents() checks that nothing was sent (used in the guide's other tests).
You can act first and read effects afterwards only because the channel keeps them. The order is "act, then collect".

CompletableDeferred: a promise you finish by hand
It's used in the double-tap test. The problem: the fake use case normally answers instantly, so the ViewModel finishes before the second tap. To test "second tap while the first is still running", the first call must stay unfinished.


val pending = CompletableDeferred<AppResult<SignUpOutCome>>()   // an empty box
coEvery { signUpWithEmail(any()) } coAnswers { pending.await() } // "when called, wait until the box is filled"
Think of an order ticket for a pizza that isn't ready: whoever calls await() stands waiting until you decide the pizza is done.

The test, step by step:


fillValidForm()

onIntent(SignUpClicked)  #1
   → validation passes
   → isLoading = true
   → calls the use case → pending.await() → STUCK, waiting (a sign-up "in progress")

onIntent(SignUpClicked)  #2
   → current.isLoading is true  →  return   ← ignored!

coVerify(exactly = 1) { signUpWithEmail(any()) }   → only ONE call happened ✅

pending.complete(Success(...))    → fills the box, so call #1 finally finishes (clean-up)
pending.complete(value) is you saying "the pizza is ready", so the stuck await() returns that value.
If you removed the if (current.isLoading) return line, the second tap would call the use case again, and exactly = 1 would fail. That's the bug this test protects against.
The last complete(...) isn't a check. It lets the waiting coroutine end, so nothing is left hanging when the test finishes.
What each test proves
Test	Arrange	Check
Empty form	nothing typed	Each field has its own error; the use case was never called (exactly = 0)
Trims name and email	form with spaces around the name and email	slot captures the params: name and email are trimmed, the password is not
Success	use case returns Success(verificationEmailSent = true)	Effect NavigateToEmailVerification(email, emailJustSent = true)
Email failed	use case returns Success(verificationEmailSent = false)	Same navigation, but emailJustSent = false
Failure	use case returns Failure(EmailAlreadyInUse)	isLoading is false, and effect ShowToast(...)
Double tap	use case never finishes (CompletableDeferred)	Only one use case call
A correction to what I said earlier
I said the spinner not stopping on success looked like a bug. Your success test says it's deliberate:


// The spinner stays on while the screen leaves.
assertTrue(viewModel.state.value.isLoading)
That's a reasonable choice: it avoids flashing the normal button for a moment before the screen changes. The trade-off is still the Back case, where the user returns to a form that shows a spinner. You can keep it as designed. If you want to handle Back, reset isLoading when the screen comes back.

The pattern to reuse for any ViewModel

1. @get:Rule MainDispatcherRule()       → fake the main thread
2. mockk the use cases                  → no Firebase
3. coEvery { useCase(any()) } returns … → pick the scenario (or CompletableDeferred to freeze it)
4. viewModel.onIntent(...)              → act, like the screen
5. viewModel.state.value                → check what the screen would show
6. viewModel.effect.test { awaitItem() }→ check one-time events

📄 **Create the test:** `…/features/auth/presentation/logic/emailverification/EmailVerificationViewModelTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.emailverification

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.feedback.AppToastMessage
import com.example.dukkanapp.core.common.components.feedback.AppToastType
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.usecase.NoParams
import com.example.dukkanapp.features.auth.domain.usecase.CheckEmailVerificationUseCase
import com.example.dukkanapp.features.auth.domain.usecase.GetCurrentUserUseCase
import com.example.dukkanapp.features.auth.domain.usecase.SendEmailVerificationUseCase
import com.example.dukkanapp.features.auth.domain.usecase.SignOutUseCase
import com.example.dukkanapp.testutil.MainDispatcherRule
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EmailVerificationViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val getCurrentUser = mockk<GetCurrentUserUseCase>()
    private val checkEmailVerification = mockk<CheckEmailVerificationUseCase>()
    private val sendEmailVerification = mockk<SendEmailVerificationUseCase>()
    private val signOut = mockk<SignOutUseCase>()

    private val verifiedUser = testAuthUser(isEmailVerified = true)
    private val unverifiedUser = testAuthUser(isEmailVerified = false)

    @Before
    fun setUp() {
        every { getCurrentUser() } returns unverifiedUser
        coEvery { signOut() } just Runs
    }

    /** Builds the ViewModel like navigation would, with the route's two arguments. */
    private fun createViewModel(emailJustSent: Boolean = false) = EmailVerificationViewModel(
        savedStateHandle = SavedStateHandle(
            mapOf("email" to "route@example.com", "emailJustSent" to emailJustSent),
        ),
        getCurrentUser = getCurrentUser,
        checkEmailVerification = checkEmailVerification,
        sendEmailVerification = sendEmailVerification,
        signOut = signOut,
    )

    // ── Start ────────────────────────────────────────────────────────────────

    @Test
    fun `shows the email of the signed-in user`() = runTest {
        assertEquals("amira@example.com", createViewModel().state.value.email)
    }

    @Test
    fun `falls back to the route email when there is no user`() = runTest {
        every { getCurrentUser() } returns null

        assertEquals("route@example.com", createViewModel().state.value.email)
    }

    @Test
    fun `a fresh sign-up starts the 60 second resend cooldown`() = runTest {
        val viewModel = createViewModel(emailJustSent = true)

        assertEquals(60, viewModel.state.value.resendCooldownSeconds)
        assertFalse(viewModel.state.value.canResend)
    }

    @Test
    fun `the cooldown reaches zero after 60 seconds`() = runTest {
        val viewModel = createViewModel(emailJustSent = true)

        advanceUntilIdle() // runs the 60 virtual seconds instantly

        assertEquals(0, viewModel.state.value.resendCooldownSeconds)
        assertTrue(viewModel.state.value.canResend)
    }

    // ── Checking ─────────────────────────────────────────────────────────────

    @Test
    fun `coming back verified after sign-up opens All set`() = runTest {
        coEvery { checkEmailVerification(NoParams) } returns AppResult.Success(verifiedUser)
        val viewModel = createViewModel(emailJustSent = true)

        viewModel.onIntent(EmailVerificationIntent.ScreenResumed)

        viewModel.effect.test {
            assertEquals(EmailVerificationEffect.NavigateToAllSet("Amira"), awaitItem())
        }
    }

    @Test
    fun `coming back verified from login opens Home`() = runTest {
        coEvery { checkEmailVerification(NoParams) } returns AppResult.Success(verifiedUser)
        val viewModel = createViewModel(emailJustSent = false)

        viewModel.onIntent(EmailVerificationIntent.ScreenResumed)

        viewModel.effect.test {
            assertEquals(EmailVerificationEffect.NavigateToHome, awaitItem())
        }
    }

    @Test
    fun `coming back not verified stays quiet`() = runTest {
        coEvery { checkEmailVerification(NoParams) } returns AppResult.Success(unverifiedUser)
        val viewModel = createViewModel()

        viewModel.onIntent(EmailVerificationIntent.ScreenResumed)

        assertFalse(viewModel.state.value.isNotVerified)
        viewModel.effect.test { expectNoEvents() }
    }

    @Test
    fun `tapping check while not verified shows the red box`() = runTest {
        coEvery { checkEmailVerification(NoParams) } returns AppResult.Success(unverifiedUser)
        val viewModel = createViewModel()

        viewModel.onIntent(EmailVerificationIntent.CheckClicked)

        assertTrue(viewModel.state.value.isNotVerified)
        assertFalse(viewModel.state.value.isChecking)
    }

    @Test
    fun `tapping check offline shows a toast`() = runTest {
        coEvery { checkEmailVerification(NoParams) } returns AppResult.Failure(AppFailure.Network.NoConnection)
        val viewModel = createViewModel()

        viewModel.onIntent(EmailVerificationIntent.CheckClicked)

        viewModel.effect.test {
            assertEquals(
                EmailVerificationEffect.ShowToast(AppFailure.Network.NoConnection.toToastMessage()),
                awaitItem(),
            )
        }
    }

    @Test
    fun `a deleted or disabled account is signed out`() = runTest {
        coEvery { checkEmailVerification(NoParams) } returns AppResult.Failure(AppFailure.Auth.SessionExpired)
        val viewModel = createViewModel()

        viewModel.onIntent(EmailVerificationIntent.CheckClicked)

        viewModel.effect.test {
            assertEquals(
                EmailVerificationEffect.ShowToast(AppFailure.Auth.SessionExpired.toToastMessage()),
                awaitItem(),
            )
            assertEquals(EmailVerificationEffect.NavigateToAuthOptions, awaitItem())
        }
        coVerify(exactly = 1) { signOut() }
    }

    // ── Resend and leave ─────────────────────────────────────────────────────

    @Test
    fun `resend shows a success toast and starts the cooldown`() = runTest {
        coEvery { sendEmailVerification(NoParams) } returns AppResult.Success(Unit)
        val viewModel = createViewModel(emailJustSent = false)

        viewModel.onIntent(EmailVerificationIntent.ResendClicked)

        viewModel.effect.test {
            val expected = AppToastMessage(
                AppUiText.Res(R.string.email_verification_resent_success),
                AppToastType.Success,
            )
            assertEquals(EmailVerificationEffect.ShowToast(expected), awaitItem())
        }
        assertEquals(60, viewModel.state.value.resendCooldownSeconds)
    }

    @Test
    fun `a rate-limited resend still starts the cooldown`() = runTest {
        coEvery { sendEmailVerification(NoParams) } returns AppResult.Failure(AppFailure.Network.RateLimited)
        val viewModel = createViewModel(emailJustSent = false)

        viewModel.onIntent(EmailVerificationIntent.ResendClicked)

        viewModel.effect.test {
            assertEquals(
                EmailVerificationEffect.ShowToast(AppFailure.Network.RateLimited.toToastMessage()),
                awaitItem(),
            )
        }
        assertEquals(60, viewModel.state.value.resendCooldownSeconds)
    }

    @Test
    fun `Change signs out and opens Sign up`() = runTest {
        val viewModel = createViewModel()

        viewModel.onIntent(EmailVerificationIntent.ChangeEmailClicked)

        viewModel.effect.test {
            assertEquals(EmailVerificationEffect.NavigateToSignUp, awaitItem())
        }
        coVerify(exactly = 1) { signOut() }
    }
}
```

| Code | Why |
|---|---|
| `SavedStateHandle(mapOf(...))` | What navigation gives the ViewModel, built by hand |
| `every { getCurrentUser() }` | `GetCurrentUserUseCase` is not `suspend`, so `every`, not `coEvery` |
| `advanceUntilIdle()` | Runs every pending virtual `delay`: 60 seconds of countdown in 0 real seconds |
| `expectNoEvents()` | Proves the silent check shows **nothing**, not even a toast |
| Two `awaitItem()` in a row | The deleted-account case sends two effects, in this order |

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.EmailVerificationViewModelTest"
```

✅ **Expected:** `13 PASSED` — green? Go to the manual check.

> 🧪 **No change to `EmailVerificationScreen`:** it already sends `ScreenResumed` on every `ON_RESUME` and handles every effect.

▶️ **Manual check:** sign up, tap "I've verified" → red box (02.7). Open the email on your computer, click the link, switch back to the app → 02.5 "You're all set, Amira!" without tapping anything. Full list: [doc 03 Part B § 5](03_screen_flows.md#5-manual-test-1).

▶️ **Whole project so far:** `./gradlew :app:testDebugUnitTest` → `118 PASSED` (99 + 6 + 13).

---

## Part G — Log in, Remember Me, app start (02.2)

> **In simple words**
>
> - **You build:** email log in on 02.2, and the decision at every app start: Home, 02.6 or 02.1.
> - **Flow:** `LoginClicked` → `SignInWithEmailUseCase` → Home or 02.6. At start: `AppStartViewModel` → `ResolveStartDestinationUseCase` → Home / 02.6 / 02.1.
> - **Why now:** Amira now has a verified account to log in with. App start uses the Remember Me value that log in saves.

### Step G1 — `LoginEffect` and `LoginViewModel` (email part)

Why a login can land on 02.6: [doc 03 Part C § 1.1](03_screen_flows.md#11-the-flow).

📄 **Replace:** `features/auth/presentation/logic/Login/LoginEffect.kt` (one new effect)

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.login

import com.example.dukkanapp.core.common.components.feedback.AppToastMessage

sealed interface LoginEffect {
    data object NavigateToHome : LoginEffect
    data object NavigateToSignUp : LoginEffect
    data object NavigateToForgotPassword : LoginEffect
    data object NavigateBack : LoginEffect

    /** Email/password account whose address isn't verified yet (decision D1). */
    data class NavigateToEmailVerification(val email: String) : LoginEffect

    /** A failure from the server ("Wrong email or password", "No internet"…), Figma toast 4.4. */
    data class ShowToast(val message: AppToastMessage) : LoginEffect
}
```

📄 **Replace:** `features/auth/presentation/logic/Login/LoginViewModel.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.login

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.error.fold
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.usecase.SignInWithEmailUseCase
import com.example.dukkanapp.features.auth.domain.validation.AuthFormValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val signInWithEmail: SignInWithEmailUseCase,
) : AppViewModel<LoginUiState, LoginIntent, LoginEffect>(
    initialState = LoginUiState(),
) {
    override fun onIntent(intent: LoginIntent) {
        when (intent) {
            // Typing again clears that field's error.
            is LoginIntent.EmailChanged -> setState { copy(email = intent.email, emailError = null) }
            is LoginIntent.PasswordChanged -> setState { copy(password = intent.password, passwordError = null) }
            is LoginIntent.RememberMeChanged -> setState { copy(rememberMe = intent.checked) }
            LoginIntent.LoginClicked -> onLoginClicked()
            LoginIntent.GoogleClicked -> Unit   // Part I
            LoginIntent.FacebookClicked -> Unit // doc 03 Part F
            LoginIntent.SignUpClicked -> sendEffect(LoginEffect.NavigateToSignUp)
            LoginIntent.ForgotPasswordClicked -> sendEffect(LoginEffect.NavigateToForgotPassword)
            LoginIntent.BackClicked -> sendEffect(LoginEffect.NavigateBack)
        }
    }

    private fun onLoginClicked() {
        val current = currentState
        if (current.isLoading) return

        val email = current.email.trim()
        val emailError = AuthFormValidator.validateEmail(email)
        val passwordError = AuthFormValidator.validateExistingPassword(current.password)
        if (emailError != null || passwordError != null) {
            setState { copy(emailError = emailError?.toUiText(), passwordError = passwordError?.toUiText()) }
            return
        }

        // Set synchronously, before launch, so a double tap can't start two logins.
        setState { copy(isLoading = true) }
        viewModelScope.launch {
            val params = SignInWithEmailUseCase.Params(
                email = email,
                password = current.password,
                rememberMe = current.rememberMe,
            )
            signInWithEmail(params).fold(
                onSuccess = { user -> sendEffect(destinationFor(user)) },
                onFailure = { failure ->
                    setState { copy(isLoading = false) }
                    sendEffect(LoginEffect.ShowToast(failure.toToastMessage()))
                },
            )
        }
    }

    private fun destinationFor(user: AuthUser): LoginEffect =
        if (user.needsEmailVerification) {
            LoginEffect.NavigateToEmailVerification(user.email.orEmpty())
        } else {
            LoginEffect.NavigateToHome
        }
}
```

📄 **Create the test:** `…/features/auth/presentation/logic/Login/LoginViewModelTest.kt`

> The `Login` folder starts with a capital letter, but the **package** inside is `…logic.login`. Put the test in the same package (`login`); the folder name in `test/` can be `Login` or `login`, Kotlin doesn't care.

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.login

import app.cash.turbine.test
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.core.error.validation.ValidationError
import com.example.dukkanapp.features.auth.domain.usecase.SignInWithEmailUseCase
import com.example.dukkanapp.testutil.MainDispatcherRule
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class LoginViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val signInWithEmail = mockk<SignInWithEmailUseCase>()
    private lateinit var viewModel: LoginViewModel

    @Before
    fun setUp() {
        viewModel = LoginViewModel(signInWithEmail)
    }

    private fun fillForm() {
        viewModel.onIntent(LoginIntent.EmailChanged(" amira@example.com "))
        viewModel.onIntent(LoginIntent.PasswordChanged("secret123"))
    }

    @Test
    fun `an empty form shows field errors and does not call Firebase`() = runTest {
        viewModel.onIntent(LoginIntent.LoginClicked)

        assertEquals(ValidationError.EmailEmpty.toUiText(), viewModel.state.value.emailError)
        assertEquals(ValidationError.PasswordEmpty.toUiText(), viewModel.state.value.passwordError)
        coVerify(exactly = 0) { signInWithEmail(any()) }
    }

    @Test
    fun `a verified account goes to Home`() = runTest {
        coEvery { signInWithEmail(any()) } returns AppResult.Success(testAuthUser(isEmailVerified = true))
        fillForm()

        viewModel.onIntent(LoginIntent.LoginClicked)

        viewModel.effect.test { assertEquals(LoginEffect.NavigateToHome, awaitItem()) }
    }

    @Test
    fun `an unverified email account goes to Verify email`() = runTest {
        coEvery { signInWithEmail(any()) } returns AppResult.Success(testAuthUser(isEmailVerified = false))
        fillForm()

        viewModel.onIntent(LoginIntent.LoginClicked)

        viewModel.effect.test {
            assertEquals(LoginEffect.NavigateToEmailVerification("amira@example.com"), awaitItem())
        }
    }

    @Test
    fun `passes the Keep me logged in value`() = runTest {
        val params = slot<SignInWithEmailUseCase.Params>()
        coEvery { signInWithEmail(capture(params)) } returns AppResult.Success(testAuthUser(isEmailVerified = true))
        fillForm()
        viewModel.onIntent(LoginIntent.RememberMeChanged(false))

        viewModel.onIntent(LoginIntent.LoginClicked)

        assertEquals(SignInWithEmailUseCase.Params("amira@example.com", "secret123", rememberMe = false), params.captured)
    }

    @Test
    fun `a wrong password stops the spinner and shows a toast`() = runTest {
        coEvery { signInWithEmail(any()) } returns AppResult.Failure(AppFailure.Auth.InvalidCredentials)
        fillForm()

        viewModel.onIntent(LoginIntent.LoginClicked)

        assertFalse(viewModel.state.value.isLoading)
        viewModel.effect.test {
            assertEquals(LoginEffect.ShowToast(AppFailure.Auth.InvalidCredentials.toToastMessage()), awaitItem())
        }
    }
}
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.LoginViewModelTest"
```

✅ **Expected:** `5 PASSED` — green? Go to the next step.

### Step G2 — `LoginScreen` and `AppNavHost`: handle the new effect

📄 **Replace:** `features/auth/presentation/screens/LoginScreen.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dukkanapp.core.common.components.feedback.rememberAppToastState
import com.example.dukkanapp.core.common.components.feedback.show
import com.example.dukkanapp.core.common.mvi.AppCollectEffect
import com.example.dukkanapp.features.auth.presentation.components.login.LoginScreenContent
import com.example.dukkanapp.features.auth.presentation.logic.login.LoginEffect
import com.example.dukkanapp.features.auth.presentation.logic.login.LoginViewModel

@Composable
fun LoginScreen(
    onNavigateToHome: () -> Unit,
    onNavigateToEmailVerification: (email: String) -> Unit,
    onNavigateToForgotPassword: () -> Unit,
    onNavigateToSignUp: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toastState = rememberAppToastState()
    val context = LocalContext.current

    AppCollectEffect(viewModel.effect) { effect ->
        when (effect) {
            LoginEffect.NavigateToHome -> onNavigateToHome()
            is LoginEffect.NavigateToEmailVerification -> onNavigateToEmailVerification(effect.email)
            LoginEffect.NavigateToForgotPassword -> onNavigateToForgotPassword()
            LoginEffect.NavigateToSignUp -> onNavigateToSignUp()
            LoginEffect.NavigateBack -> onNavigateBack()
            is LoginEffect.ShowToast -> toastState.show(effect.message, context)
        }
    }

    LoginScreenContent(state = state, onIntent = viewModel::onIntent, toastState = toastState)
}
```

📄 **Edit:** `core/navigation/AppNavHost.kt`, inside `composable<AppRoute.LoginScreen> { LoginScreen( … ) }`, add:

```kotlin
                onNavigateToEmailVerification = { email ->
                    navController.navigateAsRoot(AppRoute.EmailVerificationScreen(email, emailJustSent = false))
                },
```

**Why `navigateAsRoot`:** from 02.6, Back means "sign out". It must not reveal the login form behind it.

> 🧪 **No test for these files:** Compose glue. The ViewModel test already proves the right effect is sent; the build proves every branch of the `when` is handled.

### Step G3 — `ResolveStartDestinationUseCase`: Remember Me at app start

The rule table (fresh launch vs restore after process death): [doc 03 Part C § 2.1](03_screen_flows.md#21-the-rule-decision-d7).

📄 **Replace:** `core/navigation/startup/ResolveStartDestinationUseCase.kt`

```kotlin
package com.example.dukkanapp.core.navigation.startup

import com.example.dukkanapp.core.navigation.AppRoute
import com.example.dukkanapp.features.auth.domain.model.SessionState
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import com.example.dukkanapp.features.auth.domain.usecase.GetCurrentUserUseCase
import com.example.dukkanapp.features.auth.domain.usecase.GetSessionStateUseCase
import com.example.dukkanapp.features.auth.domain.usecase.SignOutUseCase
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import com.example.dukkanapp.features.onboarding.domain.repository.OnboardingRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

class ResolveStartDestinationUseCase @Inject constructor(
    private val languageRepository: LanguageRepository,
    private val onboardingRepository: OnboardingRepository,
    private val sessionRepository: SessionRepository,
    private val getSessionState: GetSessionStateUseCase,
    private val getCurrentUser: GetCurrentUserUseCase,
    private val signOut: SignOutUseCase,
) {
    /** [isFreshLaunch] = false when Android restores the app after killing it in the background. */
    suspend operator fun invoke(isFreshLaunch: Boolean): AppRoute = coroutineScope {
        // Independent disk reads: run them concurrently during the splash.
        val hasLanguage = async { languageRepository.hasSelectedLanguage() }
        val hasOnboarding = async { onboardingRepository.hasSeenOnboarding() }
        val rememberMe = async { sessionRepository.isRememberMeEnabled() }

        when {
            !hasLanguage.await() -> AppRoute.LanguageSelectionScreen
            !hasOnboarding.await() -> AppRoute.OnboardingScreen
            else -> authDestination(isFreshLaunch, rememberMe.await())
        }
    }

    private suspend fun authDestination(isFreshLaunch: Boolean, rememberMe: Boolean): AppRoute =
        when (getSessionState()) {
            SessionState.SignedOut -> AppRoute.AuthOptionsScreen
            // Unverified accounts always resume verification, whatever Remember Me says.
            SessionState.EmailNotVerified -> AppRoute.EmailVerificationScreen(
                email = getCurrentUser()?.email.orEmpty(),
                emailJustSent = false,
            )
            SessionState.SignedIn ->
                if (isFreshLaunch && !rememberMe) {
                    signOut()
                    AppRoute.AuthOptionsScreen
                } else {
                    AppRoute.HomeScreen
                }
        }
}
```

📄 **Create the test:** `app/src/test/java/com/example/dukkanapp/core/navigation/startup/ResolveStartDestinationUseCaseTest.kt`

Here we use the **real** `GetSessionStateUseCase` and `GetCurrentUserUseCase` on a mocked `AuthRepository`: fewer mocks, and the test covers the real "needs verification" rule too.

```kotlin
package com.example.dukkanapp.core.navigation.startup

import com.example.dukkanapp.core.navigation.AppRoute
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import com.example.dukkanapp.features.auth.domain.usecase.GetCurrentUserUseCase
import com.example.dukkanapp.features.auth.domain.usecase.GetSessionStateUseCase
import com.example.dukkanapp.features.auth.domain.usecase.SignOutUseCase
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import com.example.dukkanapp.features.onboarding.domain.repository.OnboardingRepository
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ResolveStartDestinationUseCaseTest {

    private val languageRepository = mockk<LanguageRepository>()
    private val onboardingRepository = mockk<OnboardingRepository>()
    private val sessionRepository = mockk<SessionRepository>()
    private val authRepository = mockk<AuthRepository>()
    private val signOut = mockk<SignOutUseCase>()

    private val useCase = ResolveStartDestinationUseCase(
        languageRepository = languageRepository,
        onboardingRepository = onboardingRepository,
        sessionRepository = sessionRepository,
        getSessionState = GetSessionStateUseCase(authRepository),
        getCurrentUser = GetCurrentUserUseCase(authRepository),
        signOut = signOut,
    )

    @Before
    fun setUp() {
        // A returning user who has done everything. Each test changes one thing.
        coEvery { languageRepository.hasSelectedLanguage() } returns true
        coEvery { onboardingRepository.hasSeenOnboarding() } returns true
        coEvery { sessionRepository.isRememberMeEnabled() } returns true
        every { authRepository.currentUser } returns testAuthUser(isEmailVerified = true)
        coEvery { signOut() } just Runs
    }

    @Test
    fun `no language yet opens Language`() = runTest {
        coEvery { languageRepository.hasSelectedLanguage() } returns false

        assertEquals(AppRoute.LanguageSelectionScreen, useCase(isFreshLaunch = true))
    }

    @Test
    fun `onboarding not seen opens Onboarding`() = runTest {
        coEvery { onboardingRepository.hasSeenOnboarding() } returns false

        assertEquals(AppRoute.OnboardingScreen, useCase(isFreshLaunch = true))
    }

    @Test
    fun `signed out opens Welcome`() = runTest {
        every { authRepository.currentUser } returns null

        assertEquals(AppRoute.AuthOptionsScreen, useCase(isFreshLaunch = true))
    }

    @Test
    fun `an unverified email account resumes verification`() = runTest {
        every { authRepository.currentUser } returns testAuthUser(isEmailVerified = false)

        assertEquals(
            AppRoute.EmailVerificationScreen(email = "amira@example.com", emailJustSent = false),
            useCase(isFreshLaunch = true),
        )
    }

    @Test
    fun `a remembered user opens Home`() = runTest {
        assertEquals(AppRoute.HomeScreen, useCase(isFreshLaunch = true))
    }

    @Test
    fun `a fresh launch without Remember Me signs out`() = runTest {
        coEvery { sessionRepository.isRememberMeEnabled() } returns false

        assertEquals(AppRoute.AuthOptionsScreen, useCase(isFreshLaunch = true))
        coVerify(exactly = 1) { signOut() }
    }

    @Test
    fun `a restore after process death keeps the session`() = runTest {
        coEvery { sessionRepository.isRememberMeEnabled() } returns false

        assertEquals(AppRoute.HomeScreen, useCase(isFreshLaunch = false))
        coVerify(exactly = 0) { signOut() }
    }
}
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.ResolveStartDestinationUseCaseTest"
```

✅ **Expected:** `7 PASSED` — green? Go to the next step.

### Step G4 — `AppStartViewModel`: tell a fresh launch from a restore

📄 **Replace:** `core/navigation/startup/AppStartViewModel.kt`

```kotlin
package com.example.dukkanapp.core.navigation.startup

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.core.error.getOrNull
import com.example.dukkanapp.core.navigation.AppRoute
import com.example.dukkanapp.core.usecase.NoParams
import com.example.dukkanapp.features.settings.domain.model.ThemeMode
import com.example.dukkanapp.features.settings.domain.usecase.ObserveThemeModeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppStartViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val resolveStartDestinationUseCase: ResolveStartDestinationUseCase,
    private val observeThemeModeUseCase: ObserveThemeModeUseCase,
) : ViewModel() {
    private val _startDestination = MutableStateFlow<AppRoute?>(null)
    val startDestination: StateFlow<AppRoute?> = _startDestination.asStateFlow()

    val themeMode: StateFlow<ThemeMode?> =
        observeThemeModeUseCase(NoParams).map { result -> result.getOrNull() ?: ThemeMode.SYSTEM }
            .stateIn(viewModelScope, SharingStarted.Eagerly, initialValue = null)

    init {
        // Empty on a fresh launch; restored by Android after process death.
        val isFreshLaunch = savedStateHandle.get<Boolean>(KEY_STARTED) == null
        savedStateHandle[KEY_STARTED] = true

        viewModelScope.launch {
            _startDestination.value = resolveStartDestinationUseCase(isFreshLaunch)
        }
    }

    private companion object {
        const val KEY_STARTED = "app_started"
    }
}
```

📄 **Create the test:** `app/src/test/java/com/example/dukkanapp/core/navigation/startup/AppStartViewModelTest.kt`

```kotlin
package com.example.dukkanapp.core.navigation.startup

import androidx.lifecycle.SavedStateHandle
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.navigation.AppRoute
import com.example.dukkanapp.core.usecase.NoParams
import com.example.dukkanapp.features.settings.domain.model.ThemeMode
import com.example.dukkanapp.features.settings.domain.usecase.ObserveThemeModeUseCase
import com.example.dukkanapp.testutil.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AppStartViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val resolveStartDestination = mockk<ResolveStartDestinationUseCase>()
    private val observeThemeMode = mockk<ObserveThemeModeUseCase>()

    @Before
    fun setUp() {
        coEvery { resolveStartDestination(any()) } returns AppRoute.HomeScreen
        every { observeThemeMode(NoParams) } returns flowOf(AppResult.Success(ThemeMode.SYSTEM))
    }

    @Test
    fun `a fresh launch is reported as fresh`() = runTest {
        val viewModel = AppStartViewModel(SavedStateHandle(), resolveStartDestination, observeThemeMode)

        assertEquals(AppRoute.HomeScreen, viewModel.startDestination.value)
        coVerify { resolveStartDestination(true) }
    }

    @Test
    fun `a restore after process death is not fresh`() = runTest {
        AppStartViewModel(SavedStateHandle(mapOf("app_started" to true)), resolveStartDestination, observeThemeMode)

        coVerify { resolveStartDestination(false) }
    }
}
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.AppStartViewModelTest"
```

✅ **Expected:** `2 PASSED`.

▶️ **Manual check:** log in with "Keep me logged in" ticked, swipe the app away, reopen → Home. Untick it, log in, swipe away, reopen → Welcome. Full matrix including process death: [doc 03 Part C § 4](03_screen_flows.md#4-manual-test).

▶️ **Whole project so far:** `./gradlew :app:testDebugUnitTest` → `132 PASSED` (118 + 5 + 7 + 2).

---

## Part H — Forgot password (02.4)

> **In simple words**
>
> - **You build:** `ForgotPasswordViewModel`, which sends the reset email. The new password is typed on Firebase's web page, not in the app.
> - **Flow:** `SendLinkClicked` → `SendPasswordResetEmailUseCase` → green "Check your inbox" + 60 s countdown, or a toast.
> - **Why now:** it's small and uses the same pieces as before. After the reset, Amira logs in on the 02.2 screen from Part G.

Email enumeration protection and why the screen always says "Check your inbox": [doc 03 Part D § 1](03_screen_flows.md#1-how-a-password-reset-works).

### Step H1 — `ForgotPasswordViewModel`

📄 **Replace:** `features/auth/presentation/logic/forgotpassword/ForgotPasswordViewModel.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.forgotpassword

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.feedback.AppToastMessage
import com.example.dukkanapp.core.common.components.feedback.AppToastType
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.fold
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.features.auth.domain.usecase.SendPasswordResetEmailUseCase
import com.example.dukkanapp.features.auth.domain.validation.AuthFormValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ForgotPasswordViewModel @Inject constructor(
    private val sendPasswordResetEmail: SendPasswordResetEmailUseCase,
) : AppViewModel<ForgotPasswordUiState, ForgotPasswordIntent, ForgotPasswordEffect>(
    initialState = ForgotPasswordUiState(),
) {
    private var cooldownJob: Job? = null

    override fun onIntent(intent: ForgotPasswordIntent) {
        when (intent) {
            // Editing the email after sending starts over: the old link was for the old address.
            is ForgotPasswordIntent.EmailChanged -> onEmailChanged(intent.email)
            ForgotPasswordIntent.SendLinkClicked -> sendLink()
            ForgotPasswordIntent.ResendClicked -> if (currentState.canResend) sendLink()
            ForgotPasswordIntent.OpenEmailAppClicked -> sendEffect(ForgotPasswordEffect.OpenEmailApp)
            ForgotPasswordIntent.EmailAppUnavailable -> sendEffect(
                ForgotPasswordEffect.ShowToast(
                    AppToastMessage(AppUiText.Res(R.string.email_verification_no_email_app), AppToastType.Error),
                ),
            )
            ForgotPasswordIntent.BackClicked -> sendEffect(ForgotPasswordEffect.NavigateBack)
        }
    }

    private fun onEmailChanged(email: String) {
        // A new address deserves its own first send: drop the old countdown too.
        cooldownJob?.cancel()
        setState { copy(email = email, emailError = null, isLinkSent = false, resendCooldownSeconds = 0) }
    }

    private fun sendLink() {
        val current = currentState
        if (current.isSending) return

        val email = current.email.trim()
        val emailError = AuthFormValidator.validateEmail(email)
        if (emailError != null) {
            setState { copy(emailError = emailError.toUiText()) }
            return
        }

        setState { copy(isSending = true) }
        viewModelScope.launch {
            sendPasswordResetEmail(email).fold(
                onSuccess = {
                    setState { copy(isSending = false, isLinkSent = true) }
                    sendEffect(ForgotPasswordEffect.ShowToast(linkSentToast(email)))
                    startResendCooldown()
                },
                onFailure = { failure -> onSendFailed(failure) },
            )
        }
    }

    private fun onSendFailed(failure: AppFailure) {
        setState { copy(isSending = false) }
        when (failure) {
            // Show it under the field, where the user can fix it.
            AppFailure.Auth.InvalidEmail -> setState { copy(emailError = failure.toUiText()) }
            else -> sendEffect(ForgotPasswordEffect.ShowToast(failure.toToastMessage()))
        }
        // Rate limited: make the user wait before the next try.
        if (failure == AppFailure.Network.RateLimited) startResendCooldown()
    }

    private fun linkSentToast(email: String) = AppToastMessage(
        title = AppUiText.Res(R.string.forgot_toast_title),
        subtitle = AppUiText.Res(R.string.forgot_sent_body, listOf(email)),
        type = AppToastType.Success,
    )

    private fun startResendCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (seconds in RESEND_COOLDOWN_SECONDS downTo 1) {
                setState { copy(resendCooldownSeconds = seconds) }
                delay(ONE_SECOND_MS)
            }
            setState { copy(resendCooldownSeconds = 0) }
        }
    }

    private companion object {
        const val RESEND_COOLDOWN_SECONDS = 60
        const val ONE_SECOND_MS = 1_000L
    }
}
```

📄 **Create the test:** `…/features/auth/presentation/logic/forgotpassword/ForgotPasswordViewModelTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.forgotpassword

import app.cash.turbine.test
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.feedback.AppToastMessage
import com.example.dukkanapp.core.common.components.feedback.AppToastType
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.core.error.validation.ValidationError
import com.example.dukkanapp.features.auth.domain.usecase.SendPasswordResetEmailUseCase
import com.example.dukkanapp.testutil.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ForgotPasswordViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val sendPasswordResetEmail = mockk<SendPasswordResetEmailUseCase>()
    private lateinit var viewModel: ForgotPasswordViewModel

    @Before
    fun setUp() {
        viewModel = ForgotPasswordViewModel(sendPasswordResetEmail)
    }

    @Test
    fun `an invalid email shows a field error and sends nothing`() = runTest {
        viewModel.onIntent(ForgotPasswordIntent.EmailChanged("amira@"))

        viewModel.onIntent(ForgotPasswordIntent.SendLinkClicked)

        assertEquals(ValidationError.EmailInvalid.toUiText(), viewModel.state.value.emailError)
        coVerify(exactly = 0) { sendPasswordResetEmail(any()) }
    }

    @Test
    fun `success shows the card, the toast and the cooldown`() = runTest {
        coEvery { sendPasswordResetEmail(any()) } returns AppResult.Success(Unit)
        viewModel.onIntent(ForgotPasswordIntent.EmailChanged(" amira@example.com "))

        viewModel.onIntent(ForgotPasswordIntent.SendLinkClicked)

        coVerify { sendPasswordResetEmail("amira@example.com") }
        assertTrue(viewModel.state.value.isLinkSent)
        assertEquals(60, viewModel.state.value.resendCooldownSeconds)
        viewModel.effect.test {
            val expected = AppToastMessage(
                title = AppUiText.Res(R.string.forgot_toast_title),
                subtitle = AppUiText.Res(R.string.forgot_sent_body, listOf("amira@example.com")),
                type = AppToastType.Success,
            )
            assertEquals(ForgotPasswordEffect.ShowToast(expected), awaitItem())
        }
    }

    @Test
    fun `offline stops the spinner and shows a toast`() = runTest {
        coEvery { sendPasswordResetEmail(any()) } returns AppResult.Failure(AppFailure.Network.NoConnection)
        viewModel.onIntent(ForgotPasswordIntent.EmailChanged("amira@example.com"))

        viewModel.onIntent(ForgotPasswordIntent.SendLinkClicked)

        assertFalse(viewModel.state.value.isSending)
        assertFalse(viewModel.state.value.isLinkSent)
        viewModel.effect.test {
            assertEquals(
                ForgotPasswordEffect.ShowToast(AppFailure.Network.NoConnection.toToastMessage()),
                awaitItem(),
            )
        }
    }

    @Test
    fun `editing the email after sending resets the card and the cooldown`() = runTest {
        coEvery { sendPasswordResetEmail(any()) } returns AppResult.Success(Unit)
        viewModel.onIntent(ForgotPasswordIntent.EmailChanged("amira@example.com"))
        viewModel.onIntent(ForgotPasswordIntent.SendLinkClicked)

        viewModel.onIntent(ForgotPasswordIntent.EmailChanged("sami@example.com"))

        assertFalse(viewModel.state.value.isLinkSent)
        assertEquals(0, viewModel.state.value.resendCooldownSeconds)
    }
}
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.ForgotPasswordViewModelTest"
```

✅ **Expected:** `4 PASSED`.

▶️ **Manual check:** [doc 03 Part D § 5](03_screen_flows.md#5-manual-test-2). **Whole project so far:** `136 PASSED`.

The email part of the app is complete: sign up, verify, log in, Remember Me, reset password.

---

## Part I — Continue with Google (02.1 and 02.2)

> **In simple words**
>
> - **You build:** the "Continue with Google" button on 02.1 Welcome (which gets its own ViewModel) and on 02.2 Log in.
> - **Flow:** `GoogleClicked` → effect `LaunchGoogleSignIn` → `GoogleSignInClient` (Google sheet) → `SocialSignInFinished` → `SignInWithSocialUseCase` → All set or Home.
> - **Why now:** it needs extra console setup (SHA keys, a new `google-services.json`), and it changes the Login screen you built in Part G.

**Before:** in the console (doc 01 Part A): Google provider **enabled**, SHA-1 **and** SHA-256 of your debug key added, and `google-services.json` **downloaded again** and copied into `app/`.

How the pieces fit (Credential Manager → ID token → Firebase): [doc 03 Part E § 1](03_screen_flows.md#1-how-google-sign-in-works-on-android-today).

```text
Tap "Continue with Google"
  ViewModel  : spinner on, effect LaunchGoogleSignIn            ← unit-tested
  Screen     : GoogleSignInClient.signIn() → Google sheet        ← needs an Activity: manual test
  Screen     : onIntent(SocialSignInFinished(result))
  ViewModel  : SignInWithSocialUseCase → Firebase                ← unit-tested (B10, C4)
             : new user → All set, existing → Home
```

The ViewModel never touches Google's classes. It says "launch" (effect) and receives the result (intent). That's why all its logic is testable on the JVM.

### Step I1 — Gradle and strings

📄 **Edit:** `gradle/libs.versions.toml`

```toml
[versions]
# Credential Manager + Sign in with Google (check developer.android.com for newer versions)
credentials = "1.6.0"
googleId = "1.1.1"

[libraries]
androidx-credentials = { group = "androidx.credentials", name = "credentials", version.ref = "credentials" }
androidx-credentials-play-services-auth = { group = "androidx.credentials", name = "credentials-play-services-auth", version.ref = "credentials" }
googleid = { group = "com.google.android.libraries.identity.googleid", name = "googleid", version.ref = "googleId" }
```

📄 **Edit:** `app/build.gradle.kts`, under `// Firebase`:

```kotlin
    // Sign in with Google (Credential Manager)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
```

▶️ **Check the web client ID exists** (it comes from the new `google-services.json`):

```bash
./gradlew :app:processDebugGoogleServices
grep default_web_client_id app/build/generated/res/processDebugGoogleServices/values/values.xml
```

✅ **Expected:** one line with `default_web_client_id`. No line? Download `google-services.json` again (doc 01 Part A § 4.2).

📄 **Edit strings.** `values/strings.xml`:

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

> 🧪 **No test:** configuration and text.

### Step I2 — `SocialProvider` and `SocialSignInResult`

📄 **Create:** `features/auth/presentation/social/SocialProvider.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.social

/** Which social button is spinning. UI-only: the domain uses SocialCredential. */
enum class SocialProvider { GOOGLE, FACEBOOK }
```

📄 **Create:** `features/auth/presentation/social/SocialSignInResult.kt`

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

> 🧪 **No test for these files:** an enum and a sealed data type. The ViewModel tests (I4, I6) send every case of `SocialSignInResult`.

### Step I3 — `GoogleSignInClient`

📄 **Create:** `features/auth/presentation/social/GoogleSignInClient.kt`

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

Line by line, and the setup errors you may see (`[28433]`, `[10] Developer console is not set up correctly`…): [doc 03 Part E § 4](03_screen_flows.md#4-googlesigninclient).

> 🧪 **No unit test for this file, on purpose:** it only calls Google's system sheet, which needs a real Activity and Google Play services. Mocking all of that would test the mocks, not the sign-in. It's kept thin (no business rules) and checked by the manual test in I7. Everything **after** it (the ViewModels, the use case, the repository) is unit-tested.

### Step I4 — 02.1 Welcome gets a ViewModel

Today `AuthOptionsScreen` has no ViewModel. Social sign-in brings async work, a loading state and error toasts, so it now needs the MVI trio. Create the folder `presentation/logic/authoptions/`.

📄 **Create:** `logic/authoptions/AuthOptionsUiState.kt`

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

📄 **Create:** `logic/authoptions/AuthOptionsIntent.kt`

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

📄 **Create:** `logic/authoptions/AuthOptionsEffect.kt`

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

📄 **Create:** `logic/authoptions/AuthOptionsViewModel.kt`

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

Why each choice (spinner before the effect, `rememberMe = true`, spinner kept on success): [doc 03 Part E § 5.2](03_screen_flows.md#52-authoptionsviewmodel).

📄 **Create the test:** `…/features/auth/presentation/logic/authoptions/AuthOptionsViewModelTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.authoptions

import app.cash.turbine.test
import com.example.dukkanapp.core.common.components.feedback.AppToastMessage
import com.example.dukkanapp.core.common.components.feedback.AppToastType
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.features.auth.domain.model.AuthProvider
import com.example.dukkanapp.features.auth.domain.model.SignInOutcome
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.example.dukkanapp.features.auth.domain.usecase.SignInWithSocialUseCase
import com.example.dukkanapp.features.auth.presentation.social.SocialProvider
import com.example.dukkanapp.features.auth.presentation.social.SocialSignInResult
import com.example.dukkanapp.testutil.MainDispatcherRule
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AuthOptionsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val signInWithSocial = mockk<SignInWithSocialUseCase>()
    private lateinit var viewModel: AuthOptionsViewModel

    private val googleCredential = SocialCredential.Google("id-token")
    private val googleUser = testAuthUser(isEmailVerified = true, providerIds = listOf(AuthProvider.GOOGLE))

    @Before
    fun setUp() {
        viewModel = AuthOptionsViewModel(signInWithSocial)
    }

    /** What the screen does: tap Google, the sheet answers. */
    private fun signInWithGoogle(result: SocialSignInResult) {
        viewModel.onIntent(AuthOptionsIntent.GoogleClicked)
        viewModel.onIntent(AuthOptionsIntent.SocialSignInFinished(result))
    }

    @Test
    fun `Google shows a spinner and opens the Google sheet`() = runTest {
        viewModel.onIntent(AuthOptionsIntent.GoogleClicked)

        assertEquals(SocialProvider.GOOGLE, viewModel.state.value.socialInProgress)
        viewModel.effect.test { assertEquals(AuthOptionsEffect.LaunchGoogleSignIn, awaitItem()) }
    }

    @Test
    fun `a second tap while busy is ignored`() = runTest {
        viewModel.onIntent(AuthOptionsIntent.GoogleClicked)
        viewModel.onIntent(AuthOptionsIntent.GoogleClicked)

        viewModel.effect.test {
            assertEquals(AuthOptionsEffect.LaunchGoogleSignIn, awaitItem())
            expectNoEvents()
        }
    }

    @Test
    fun `closing the sheet stops the spinner without a toast`() = runTest {
        signInWithGoogle(SocialSignInResult.Cancelled)

        assertNull(viewModel.state.value.socialInProgress)
        viewModel.effect.test {
            assertEquals(AuthOptionsEffect.LaunchGoogleSignIn, awaitItem())
            expectNoEvents()
        }
    }

    @Test
    fun `a sheet error stops the spinner and shows its message`() = runTest {
        val message = AppUiText.Raw("No Google account")

        signInWithGoogle(SocialSignInResult.Failed(message))

        assertNull(viewModel.state.value.socialInProgress)
        viewModel.effect.test {
            assertEquals(AuthOptionsEffect.LaunchGoogleSignIn, awaitItem())
            assertEquals(AuthOptionsEffect.ShowToast(AppToastMessage(message, AppToastType.Error)), awaitItem())
        }
    }

    @Test
    fun `a new Google user goes to All set and is remembered`() = runTest {
        coEvery { signInWithSocial(any()) } returns AppResult.Success(SignInOutcome(googleUser, isNewUser = true))

        signInWithGoogle(SocialSignInResult.Success(googleCredential))

        coVerify { signInWithSocial(SignInWithSocialUseCase.Params(googleCredential, rememberMe = true)) }
        viewModel.effect.test {
            assertEquals(AuthOptionsEffect.LaunchGoogleSignIn, awaitItem())
            assertEquals(AuthOptionsEffect.NavigateToAllSet("Amira"), awaitItem())
        }
    }

    @Test
    fun `an existing Google user goes to Home`() = runTest {
        coEvery { signInWithSocial(any()) } returns AppResult.Success(SignInOutcome(googleUser, isNewUser = false))

        signInWithGoogle(SocialSignInResult.Success(googleCredential))

        viewModel.effect.test {
            assertEquals(AuthOptionsEffect.LaunchGoogleSignIn, awaitItem())
            assertEquals(AuthOptionsEffect.NavigateToHome, awaitItem())
        }
    }

    @Test
    fun `a Firebase failure stops the spinner and shows a toast`() = runTest {
        val failure = AppFailure.Auth.AccountExistsWithDifferentCredential
        coEvery { signInWithSocial(any()) } returns AppResult.Failure(failure)

        signInWithGoogle(SocialSignInResult.Success(googleCredential))

        assertNull(viewModel.state.value.socialInProgress)
        viewModel.effect.test {
            assertEquals(AuthOptionsEffect.LaunchGoogleSignIn, awaitItem())
            assertEquals(AuthOptionsEffect.ShowToast(failure.toToastMessage()), awaitItem())
        }
    }

    @Test
    fun `Continue with email opens Sign up`() = runTest {
        viewModel.onIntent(AuthOptionsIntent.EmailClicked)

        viewModel.effect.test { assertEquals(AuthOptionsEffect.NavigateToSignUp, awaitItem()) }
    }
}
```

| Code | Why |
|---|---|
| `signInWithGoogle(result)` helper | Reproduces exactly what the screen does: one intent for the tap, one for the sheet's answer. No Google code involved |
| `AppUiText.Raw("…")` | Any message works for the test. `Raw` avoids depending on a string resource |
| `Params(googleCredential, rememberMe = true)` in `coVerify` | `SocialCredential.Google` isn't a data class, but it's the **same object** we passed, so equality holds |

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.AuthOptionsViewModelTest"
```

✅ **Expected:** `8 PASSED` — green? Go to the next step.

### Step I5 — Welcome screen: content, screen, navigation

These are Compose files: no unit tests. The build checks them, and the manual test in I7 runs them.

📄 **Edit:** `components/authoptions/AuthOptionsScreenContent.kt`. Replace the six lambdas with `state`, `onIntent`, `toastState`, and pass the loading flags to the buttons. Keep your header, perks and divider code as they are:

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

Keep the text resources, icons and modifiers your file already uses; only the parameters, `onClick`, `enabled` and `isLoading` change. Update the preview to:

```kotlin
AuthOptionsScreenContent(state = AuthOptionsUiState(), onIntent = {}, toastState = rememberAppToastState())
```

📄 **Replace:** `screens/AuthOptionsScreen.kt`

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
            AuthOptionsEffect.LaunchFacebookLogin -> Unit // doc 03 Part F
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

> **Facebook button until doc 03 Part F:** tapping it shows a spinner that never stops, because `LaunchFacebookLogin -> Unit` never answers. If you want it inert until then, send `viewModel.onIntent(AuthOptionsIntent.SocialSignInFinished(SocialSignInResult.Cancelled))` in that branch.

📄 **Edit:** `core/navigation/AppNavHost.kt`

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

▶️ **Build:** `./gradlew :app:assembleDebug` → `BUILD SUCCESSFUL`.

### Step I6 — Log in (02.2): the same Google button

📄 **Replace:** `logic/Login/LoginUiState.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.login

import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.features.auth.presentation.social.SocialProvider

/** Field errors live here (shown under the field). Errors from the server are toasts: see [LoginEffect.ShowToast]. */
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

📄 **Edit:** `logic/Login/LoginIntent.kt`. Add (with `import …presentation.social.SocialSignInResult`):

```kotlin
    /** The Google sheet (or Facebook page) has finished. */
    data class SocialSignInFinished(val result: SocialSignInResult) : LoginIntent
```

📄 **Edit:** `logic/Login/LoginEffect.kt`. Add:

```kotlin
    /** Needs an Activity: the screen runs it, then answers with SocialSignInFinished. */
    data object LaunchGoogleSignIn : LoginEffect
    data object LaunchFacebookLogin : LoginEffect

    /** A social sign-in created a new account: 02.5 All set. */
    data class NavigateToAllSet(val firstName: String) : LoginEffect
```

📄 **Replace:** `logic/Login/LoginViewModel.kt` (the full version)

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.login

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.core.common.components.feedback.AppToastMessage
import com.example.dukkanapp.core.common.components.feedback.AppToastType
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.error.fold
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.example.dukkanapp.features.auth.domain.usecase.SignInWithEmailUseCase
import com.example.dukkanapp.features.auth.domain.usecase.SignInWithSocialUseCase
import com.example.dukkanapp.features.auth.domain.validation.AuthFormValidator
import com.example.dukkanapp.features.auth.presentation.social.SocialProvider
import com.example.dukkanapp.features.auth.presentation.social.SocialSignInResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val signInWithEmail: SignInWithEmailUseCase,
    private val signInWithSocial: SignInWithSocialUseCase,
) : AppViewModel<LoginUiState, LoginIntent, LoginEffect>(
    initialState = LoginUiState(),
) {
    override fun onIntent(intent: LoginIntent) {
        when (intent) {
            // Typing again clears that field's error.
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

    // ── Email ────────────────────────────────────────────────────────────────

    private fun onLoginClicked() {
        val current = currentState
        // isBusy, not isLoading: the email button must not start while Google's sheet is open.
        if (current.isBusy) return

        val email = current.email.trim()
        val emailError = AuthFormValidator.validateEmail(email)
        val passwordError = AuthFormValidator.validateExistingPassword(current.password)
        if (emailError != null || passwordError != null) {
            setState { copy(emailError = emailError?.toUiText(), passwordError = passwordError?.toUiText()) }
            return
        }

        // Set synchronously, before launch, so a double tap can't start two logins.
        setState { copy(isLoading = true) }
        viewModelScope.launch {
            val params = SignInWithEmailUseCase.Params(
                email = email,
                password = current.password,
                rememberMe = current.rememberMe,
            )
            signInWithEmail(params).fold(
                onSuccess = { user -> sendEffect(destinationFor(user)) },
                onFailure = { failure ->
                    setState { copy(isLoading = false) }
                    sendEffect(LoginEffect.ShowToast(failure.toToastMessage()))
                },
            )
        }
    }

    private fun destinationFor(user: AuthUser): LoginEffect =
        if (user.needsEmailVerification) {
            LoginEffect.NavigateToEmailVerification(user.email.orEmpty())
        } else {
            LoginEffect.NavigateToHome
        }

    // ── Google / Facebook ────────────────────────────────────────────────────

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
            // 02.2 has "Keep me logged in": it applies to every way of logging in on this screen.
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
}
```

> **Duplication with `AuthOptionsViewModel`:** `startSocial`, `onSocialResult` and `exchangeWithFirebase` appear in both (~35 lines). Two screens don't justify an abstraction yet. If a third screen needs social sign-in, extract a `SocialSignInDelegate` used by composition ([doc 03 Part E § 6.3](03_screen_flows.md#63-loginviewmodel-the-full-version)).

📄 **Edit the test:** `LoginViewModelTest.kt`. The ViewModel now takes two use cases. Update the top of the class, then add three tests at the end.

Replace the fields and `setUp`:

```kotlin
    private val signInWithEmail = mockk<SignInWithEmailUseCase>()
    private val signInWithSocial = mockk<SignInWithSocialUseCase>()
    private lateinit var viewModel: LoginViewModel

    @Before
    fun setUp() {
        viewModel = LoginViewModel(signInWithEmail, signInWithSocial)
    }
```

Add these imports:

```kotlin
import com.example.dukkanapp.features.auth.domain.model.AuthProvider
import com.example.dukkanapp.features.auth.domain.model.SignInOutcome
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.example.dukkanapp.features.auth.domain.usecase.SignInWithSocialUseCase
import com.example.dukkanapp.features.auth.presentation.social.SocialProvider
import com.example.dukkanapp.features.auth.presentation.social.SocialSignInResult
```

Add the three tests at the end of the class:

```kotlin
    // ── Google ───────────────────────────────────────────────────────────────

    @Test
    fun `Google shows a spinner and opens the Google sheet`() = runTest {
        viewModel.onIntent(LoginIntent.GoogleClicked)

        assertEquals(SocialProvider.GOOGLE, viewModel.state.value.socialInProgress)
        viewModel.effect.test { assertEquals(LoginEffect.LaunchGoogleSignIn, awaitItem()) }
    }

    @Test
    fun `Google uses the Keep me logged in value`() = runTest {
        val credential = SocialCredential.Google("id-token")
        val googleUser = testAuthUser(isEmailVerified = true, providerIds = listOf(AuthProvider.GOOGLE))
        coEvery { signInWithSocial(any()) } returns AppResult.Success(SignInOutcome(googleUser, isNewUser = true))
        viewModel.onIntent(LoginIntent.RememberMeChanged(false))

        viewModel.onIntent(LoginIntent.GoogleClicked)
        viewModel.onIntent(LoginIntent.SocialSignInFinished(SocialSignInResult.Success(credential)))

        coVerify { signInWithSocial(SignInWithSocialUseCase.Params(credential, rememberMe = false)) }
        viewModel.effect.test {
            assertEquals(LoginEffect.LaunchGoogleSignIn, awaitItem())
            assertEquals(LoginEffect.NavigateToAllSet("Amira"), awaitItem())
        }
    }

    @Test
    fun `Log in is ignored while Google is running`() = runTest {
        fillForm()
        viewModel.onIntent(LoginIntent.GoogleClicked)

        viewModel.onIntent(LoginIntent.LoginClicked)

        coVerify(exactly = 0) { signInWithEmail(any()) }
    }
```

▶️ **Run it:**

```bash
./gradlew :app:testDebugUnitTest --tests "*.LoginViewModelTest"
```

✅ **Expected:** `8 PASSED` (the 5 from Part G + 3 new).

### Step I7 — Log in screen: buttons, effects, navigation

📄 **Edit:** `components/login/LoginScreenContent.kt`

1. Replace **every** `enabled = !state.isLoading` with `enabled = !state.isBusy` (fields, checkbox, links, buttons): nothing should be usable while any sign-in runs.
2. Add `isLoading` to the two social buttons (keep your texts and modifiers):

```kotlin
                AppSocialButton(
                    text = stringResource(R.string.auth_google),
                    logo = painterResource(AppIcons.Google),
                    onClick = { onIntent(LoginIntent.GoogleClicked) },
                    enabled = !state.isBusy,
                    isLoading = state.socialInProgress == SocialProvider.GOOGLE,
                    modifier = Modifier.weight(1f),
                )
                AppSocialButton(
                    text = stringResource(R.string.auth_facebook),
                    logo = painterResource(AppIcons.Facebook),
                    onClick = { onIntent(LoginIntent.FacebookClicked) },
                    enabled = !state.isBusy,
                    isLoading = state.socialInProgress == SocialProvider.FACEBOOK,
                    modifier = Modifier.weight(1f),
                )
```

(add `import com.example.dukkanapp.features.auth.presentation.social.SocialProvider`)

📄 **Edit:** `screens/LoginScreen.kt`. Add a parameter, the Google client, and three branches:

```kotlin
@Composable
fun LoginScreen(
    onNavigateToHome: () -> Unit,
    onNavigateToEmailVerification: (email: String) -> Unit,
    onNavigateToAllSet: (firstName: String) -> Unit,
    onNavigateToForgotPassword: () -> Unit,
    onNavigateToSignUp: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toastState = rememberAppToastState()
    val context = LocalContext.current
    val googleSignInClient = rememberGoogleSignInClient()

    AppCollectEffect(viewModel.effect) { effect ->
        when (effect) {
            LoginEffect.LaunchGoogleSignIn ->
                viewModel.onIntent(LoginIntent.SocialSignInFinished(googleSignInClient.signIn()))
            LoginEffect.LaunchFacebookLogin -> Unit // doc 03 Part F
            LoginEffect.NavigateToHome -> onNavigateToHome()
            is LoginEffect.NavigateToEmailVerification -> onNavigateToEmailVerification(effect.email)
            is LoginEffect.NavigateToAllSet -> onNavigateToAllSet(effect.firstName)
            LoginEffect.NavigateToForgotPassword -> onNavigateToForgotPassword()
            LoginEffect.NavigateToSignUp -> onNavigateToSignUp()
            LoginEffect.NavigateBack -> onNavigateBack()
            is LoginEffect.ShowToast -> toastState.show(effect.message, context)
        }
    }

    LoginScreenContent(state = state, onIntent = viewModel::onIntent, toastState = toastState)
}
```

(add imports `…presentation.logic.login.LoginIntent` and `…presentation.social.rememberGoogleSignInClient`)

📄 **Edit:** `AppNavHost.kt`, in `composable<AppRoute.LoginScreen>`:

```kotlin
                onNavigateToAllSet = { firstName -> navController.navigateAsRoot(AppRoute.AllSetScreen(firstName)) },
```

> 🧪 **No unit test for these files:** Compose glue. The ViewModel tests prove the logic.

▶️ **Build and run all unit tests:**

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

✅ **Expected:** `BUILD SUCCESSFUL`, then **`147 PASSED`**.

▶️ **Manual check on a real phone or an emulator with a Google account:**

| # | Do | Expect |
|---|---|---|
| 1 | 02.1 → Continue with Google → pick an account (first time) | Spinner on the Google button, then 02.5 with your Google first name. Console: provider icon **G** |
| 2 | Kill the app, reopen | Home |
| 3 | Open the sheet, swipe it away | Spinner stops, no toast |
| 4 | 02.2 → Google with "Keep me logged in" unticked, swipe the app away, reopen | Welcome |
| 5 | Emulator without a Google account | "No Google account on this phone…" |

Errors while setting up (wrong SHA, wrong client ID…): [doc 03 Part E § 4](03_screen_flows.md#errors-you-will-see-while-setting-up-all--couldnt-sign-in-with-google).

---

## Part J — Integration test against the Auth Emulator

> **In simple words**
>
> - **You build:** one test class, `AuthEmulatorTest`, that talks to a real Auth server running on your computer.
> - **Flow:** `firebase emulators:start --only auth` → run the test on an Android emulator → it reaches your computer at `10.0.2.2:9099` → 3 tests pass.
> - **Why last:** unit tests replace Firebase with mocks. This test checks the real calls once, after everything exists.

Unit tests mock Firebase. This one talks to a **real** Auth server, the local emulator, from a phone or Android emulator. It catches what mocks can't: a wrong call order, a real error code you didn't expect, a `FirebaseUser` field you mapped wrong.

**Before:** the Firebase CLI and `firebase init emulators` done once ([doc 05 § 2](05_rules_testing_checklist.md#2-run-against-the-firebase-emulator-suite)).

### Step J1 — Allow plain http to your computer (debug only)

The emulator speaks `http://`, not `https://`. Android blocks plain http by default, so the test would fail with "Cleartext HTTP traffic to 10.0.2.2 not permitted".

📄 **Create:** `app/src/debug/res/xml/network_security_config.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
    <!-- Debug builds only: the Firebase emulators run over plain http on your computer. -->
    <domain-config cleartextTrafficPermitted="true">
        <domain includeSubdomains="false">10.0.2.2</domain>
        <domain includeSubdomains="false">localhost</domain>
    </domain-config>
</network-security-config>
```

📄 **Create:** `app/src/debug/AndroidManifest.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <!-- Merged into the main manifest for debug builds only. Release keeps the default (https only). -->
    <application android:networkSecurityConfig="@xml/network_security_config" />
</manifest>
```

| Why `src/debug/` | Files there exist only in debug builds. Release never allows plain http |
|---|---|

📄 **Edit:** `app/build.gradle.kts`, in `dependencies { }`:

```kotlin
    androidTestImplementation(libs.kotlinx.coroutines.test)
```

### Step J2 — The test

📄 **Create the test:** `app/src/androidTest/java/com/example/dukkanapp/features/auth/data/AuthEmulatorTest.kt`

```kotlin
package com.example.dukkanapp.features.auth.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.getOrNull
import com.example.dukkanapp.core.error.mapper.DefaultFailureMapper
import com.example.dukkanapp.core.error.reporter.LogCatErrorReporter
import com.example.dukkanapp.features.auth.data.datasource.remote.AuthRemoteDataSource
import com.example.dukkanapp.features.auth.data.repository.AuthRepositoryImpl
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the real data layer against the local Auth Emulator.
 * Start it first: firebase emulators:start --only auth
 */
@RunWith(AndroidJUnit4::class)
class AuthEmulatorTest {

    companion object {
        private lateinit var auth: FirebaseAuth

        /** Once per class: useEmulator() must run before the first Auth call, and only once. */
        @BeforeClass
        @JvmStatic
        fun connectToEmulator() {
            auth = Firebase.auth
            auth.useEmulator("10.0.2.2", 9099)
        }
    }

    private val repository by lazy {
        AuthRepositoryImpl(AuthRemoteDataSource(auth), DefaultFailureMapper(LogCatErrorReporter()))
    }

    /** A new address every run: the emulator keeps accounts until you restart it. */
    private fun newEmail() = "test-${System.nanoTime()}@example.com"

    @After
    fun signOut() {
        auth.signOut()
    }

    @Test
    fun signUpThenSignInReturnsTheSameAccount() = runBlocking<Unit> {
        val email = newEmail()
        val created = requireNotNull(repository.signUpWithEmail(email, "secret123", "Amira Ben Salah").getOrNull())
        auth.signOut()

        val signedIn = requireNotNull(repository.signInWithEmail(email, "secret123").getOrNull())

        assertEquals(created.uid, signedIn.uid)
        assertEquals("Amira Ben Salah", signedIn.displayName)
        assertTrue(signedIn.needsEmailVerification)
    }

    @Test
    fun wrongPasswordLooksLikeUnknownEmail() = runBlocking<Unit> {
        val email = newEmail()
        repository.signUpWithEmail(email, "secret123", "Amira")
        auth.signOut()

        val result = repository.signInWithEmail(email, "wrong-password")

        assertEquals(AppResult.Failure(AppFailure.Auth.InvalidCredentials), result)
    }

    @Test
    fun sameEmailTwiceIsRefused() = runBlocking<Unit> {
        val email = newEmail()
        repository.signUpWithEmail(email, "secret123", "Amira")
        auth.signOut()

        val result = repository.signUpWithEmail(email, "secret123", "Amira")

        assertEquals(AppResult.Failure(AppFailure.Auth.EmailAlreadyInUse), result)
    }
}
```

| Code | Why |
|---|---|
| camelCase test names, no backticks | Instrumented tests run on Android, where older versions reject spaces in method names |
| `@BeforeClass` + `useEmulator` once | Calling `useEmulator` after Auth was used, or twice, throws `IllegalStateException` |
| No Hilt | We build the real classes by hand, exactly as Hilt would. Simpler, and nothing else in the app starts |
| `runBlocking`, not `runTest` | A real network call takes real time. `runTest`'s virtual clock has nothing to skip here |
| `newEmail()` with `nanoTime()` | The emulator keeps accounts between runs. A fresh address keeps every test independent |

▶️ **Run it.** Terminal 1, from the folder that has `firebase.json`:

```bash
firebase emulators:start --only auth
```

Terminal 2, with an Android **emulator** running (`10.0.2.2` is your computer only from the Android emulator):

```bash
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.example.dukkanapp.features.auth.data.AuthEmulatorTest
```

✅ **Expected:** `Finished 3 tests on <your emulator>` and `BUILD SUCCESSFUL`. Open the emulator UI (`http://localhost:4000` → Authentication): the test accounts are listed.

| Problem | Fix |
|---|---|
| `Cleartext HTTP traffic to 10.0.2.2 not permitted` | Step J1 is missing, or the files aren't under `src/debug/` |
| Tests hang, then time out | The emulator isn't running, or you're on a real phone (use your computer's LAN IP instead of `10.0.2.2`, and add it to the network config) |
| `Cannot call useEmulator() after instance has already been initialized` | Something used `Firebase.auth` before the test. Run this class alone, as in the command above |

---

## Final check

```bash
./gradlew :app:assembleDebug        # BUILD SUCCESSFUL
./gradlew :app:testDebugUnitTest    # 147 PASSED
# with the Auth emulator running:
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.example.dukkanapp.features.auth.data.AuthEmulatorTest   # 3 tests
```

### Test count per part

| Part | Tests | Running total |
|---|---|---|
| A Core | 22 | 22 |
| B Domain | 32 | 54 |
| C Data, Auth | 35 | 89 |
| D Data, Firestore | 10 | 99 |
| E Sign up | 6 | 105 |
| F Verify email | 13 | 118 |
| G Log in, app start | 14 | 132 |
| H Forgot password | 4 | 136 |
| I Google | 11 | 147 |
| J Emulator (instrumented) | 3 | — |

### Checklist

- [ ] Every step's test was green before you moved on.
- [ ] No file under `features/auth/domain/` imports `android.*` or `com.google.firebase.*`.
- [ ] `AuthRemoteDataSource` and `UserRemoteDataSource` are the only feature classes that import `FirebaseAuth` / `FirebaseFirestore`.
- [ ] No `TODO(firebase)` left in the auth ViewModels.
- [ ] Every `Params` holding a password overrides `toString()`.
- [ ] Neither ViewModel imports `androidx.credentials` or `com.google.android.libraries.identity`.
- [ ] The manual checks in Parts E, F, G, H and I pass on a real device.

### Common problems

| Problem | Fix |
|---|---|
| `Module with the Main dispatcher is missing` | The ViewModel test lacks `@get:Rule val mainDispatcherRule = MainDispatcherRule()` |
| `Method isEmpty in android.text.TextUtils not mocked` | `unitTests.isReturnDefaultValues = true` is missing (Step 0.1) |
| `io.mockk.MockKException: no answer found for …` | The code called something you didn't stub. Add `every { … }` / `coEvery { … }`, or ask yourself whether the code should call it at all |
| `No value produced in 3s` (Turbine) | The effect was never sent. Check the ViewModel branch, and that you stubbed the use case's answer |
| A test passes alone but fails with the others | Shared state between tests. Create mocks and the ViewModel in fields or `@Before`, never in a `companion object` |
| Gradle prints nothing for a test class | The `--tests` filter matched nothing: check the class name, and that the file is under `app/src/test/java/…` |
| Everything compiles in the IDE but Gradle says `Unresolved reference` in a test | Gradle sync after editing `libs.versions.toml` (Step 0.1) |

---

## Later: what to add after this guide

| Feature | What changes | Where it's explained |
|---|---|---|
| **Facebook** | Gradle + manifest, `rememberFacebookLoginLauncher`, the `LaunchFacebookLogin` branches in the two screens. The domain, data and ViewModels already handle `SocialCredential.Facebook` | [doc 03 Part F](03_screen_flows.md#part-f-facebook-login-continue-with-facebook-021-and-022) |
| **Device document** (for push) | Create `DeviceInfoProvider`, `DeviceRemoteDataSource`, `DeviceRepositoryImpl`, bind them. Add `DeviceRepository` to `SyncSignedInUserUseCase` (run profile and device writes in parallel with `async`) and to `SignOutUseCase` (delete the device doc **before** `signOut()`). Update those two tests first | [doc 02 Part E § 9.4–9.7](02_architecture_and_code.md#step-94-deviceinfoprovider-an-adapter-over-android-apis), [doc 02 Part C § 7.3.1, § 7.3.7](02_architecture_and_code.md#part-c-domain-layer-models-repository-interfaces-use-cases) |
| **Security rules** | Deploy the rules for `users/{uid}` and test them in the emulator | [doc 05 § 1](05_rules_testing_checklist.md#1-rules-for-the-auth-screens) |
| **Sign out button** (Account 11.1) | Call `SignOutUseCase`, then `googleSignInClient.signOut()` from the screen | [doc 03 Part C § 3](03_screen_flows.md#3-sign-out), [doc 03 Part E § 7](03_screen_flows.md#7-signing-out-of-google) |
| **Release build** | Release keystore, its SHA in Firebase | [doc 01 Part B](01_console_setup.md#part-b-debug-vs-release-keys-sharing-an-apk-other-stores-do-this-later) |
