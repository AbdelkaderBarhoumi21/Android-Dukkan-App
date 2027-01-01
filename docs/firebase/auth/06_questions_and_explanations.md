# 06: Questions and Explanations, in Simple Words

This doc keeps every question asked while building the auth feature, with a simple answer: what the code does, why it's written that way, and the flow.

- **To write code:** follow [doc 04, the build guide](04_build_guide_tdd.md).
- **To understand something:** find the question here. Each one links back to its step in the guide.

The examples use the same people as the other docs: **Amira** signs up with email, **Karim** uses Facebook or Google.

---

## Contents

**[Part 1: Kotlin and coroutines](#part-1-kotlin-and-coroutines)**

- [1.1 `val` or no `val` in a constructor?](#11-val-or-no-val-in-a-constructor)
- [1.2 Does a ViewModel use the main thread? And a `suspend` use case?](#12-does-a-viewmodel-use-the-main-thread-and-a-suspend-use-case)
- [1.3 What is a `Job`? Why `checkJob` and `cooldownJob`?](#13-what-is-a-job-why-checkjob-and-cooldownjob)
- [1.4 What is `runCatching` for?](#14-what-is-runcatching-for)
- [1.5 What is `.exceptionOrNull()` for?](#15-what-is-exceptionornull-for)

**[Part 2: Use cases and session](#part-2-use-cases-and-session)**

- [2.1 What if a use case doesn't return `AppResult`?](#21-what-if-a-use-case-doesnt-return-appresult)
- [2.2 What is the session? What does `GetSessionStateUseCase` do?](#22-what-is-the-session-what-does-getsessionstateusecase-do)
- [2.3 What does `SignOutUseCase` do?](#23-what-does-signoutusecase-do)
- [2.4 Can `SignOutUseCase` implement `UseCase`?](#24-can-signoutusecase-implement-usecase)

**[Part 3: Firebase Auth](#part-3-firebase-auth)**

- [3.1 What is a provider?](#31-what-is-a-provider)
- [3.2 Are the Firebase Auth functions `suspend`?](#32-are-the-firebase-auth-functions-suspend)
- [3.3 What does "happens in the background" mean?](#33-what-does-happens-in-the-background-mean)
- [3.4 `requireUser`, `sendPasswordResetEmail`, `updateDisplayName`](#34-requireuser-sendpasswordresetemail-updatedisplayname)
- [3.5 What is `AuthResult`?](#35-what-is-authresult)
- [3.6 What is `SocialCredential`? What does its mapper do?](#36-what-is-socialcredential-what-does-its-mapper-do)
- [3.7 What is `USE_FIREBASE_EMULATORS`?](#37-what-is-use_firebase_emulators)

**[Part 4: The `AuthUser` mapper](#part-4-the-authuser-mapper)**

- [4.1 What is `AuthUserMapper` for?](#41-what-is-authusermapper-for)
- [4.2 Why do we remove `"firebase"` from `providerIds`?](#42-why-do-we-remove-firebase-from-providerids)
- [4.3 What is the top-level email?](#43-what-is-the-top-level-email)

**[Part 5: Firestore](#part-5-firestore)**

- [5.1 What do I need to know about Firestore?](#51-what-do-i-need-to-know-about-firestore)
- [5.2 How does Firestore behave? (offline, rules, price, limits, errors)](#52-how-does-firestore-behave-offline-rules-price-limits-errors)
- [5.3 How do we create or update `users/{uid}`?](#53-how-do-we-create-or-update-usersuid)
- [5.4 Why `putAll`? Does `update` change all the fields?](#54-why-putall-does-update-change-all-the-fields)
- [5.5 Why can `newProfile` be `null`?](#55-why-can-newprofile-be-null)

**[Part 6: The full sign-up flow](#part-6-the-full-sign-up-flow)**

- [6.1 What happens from the tap on "Sign up" to Firebase, and back?](#61-what-happens-from-the-tap-on-sign-up-to-firebase-and-back)

**[Part 7: Testing](#part-7-testing)**

- [7.1 How do we test Firebase without a phone?](#71-how-do-we-test-firebase-without-a-phone)
- [7.2 Why must a fake return a `Task`?](#72-why-must-a-fake-return-a-task)
- [7.3 Why did `any()` inside `Params(...)` fail?](#73-why-did-any-inside-params-fail)
- [7.4 Why did we add `fakeFirebaseUser`?](#74-why-did-we-add-fakefirebaseuser)
- [7.5 Why the warning "condition is always false"?](#75-why-the-warning-condition-is-always-false)
- [7.6 What are `slot` and `capture`?](#76-what-are-slot-and-capture)
- [7.7 Why so many mocks in `UserRemoteDataSourceTest`?](#77-why-so-many-mocks-in-userremotedatasourcetest)
- [7.8 What are `@get:Rule` and `MainDispatcherRule`?](#78-what-are-getrule-and-maindispatcherrule)
- [7.9 How does `SignUpViewModelTest` work?](#79-how-does-signupviewmodeltest-work)

**[Part 8: The verify email screen](#part-8-the-verify-email-screen)**

- [8.1 What happens in `EmailVerificationViewModel`?](#81-what-happens-in-emailverificationviewmodel)
- [8.2 The same flow as a story, and its 13 tests](#82-the-same-flow-as-a-story-and-its-13-tests)
- [8.3 What is `emailJustSent` for?](#83-what-is-emailjustsent-for)
- [8.4 Why `!silent` in `onUserReloaded`?](#84-why-silent-in-onuserreloaded)
- [8.5 What does "signed out elsewhere" mean?](#85-what-does-signed-out-elsewhere-mean)
- [8.6 Why set `resendCooldownSeconds = 0` after the loop?](#86-why-set-resendcooldownseconds--0-after-the-loop)

**[Part 9: Navigation arguments](#part-9-navigation-arguments)**

- [9.1 How do I pass a value to another screen? What is `SavedStateHandle`?](#91-how-do-i-pass-a-value-to-another-screen-what-is-savedstatehandle)
- [9.2 How do I pass and read the params in our project?](#92-how-do-i-pass-and-read-the-params-in-our-project)

---

## Part 1: Kotlin and coroutines

### 1.1 `val` or no `val` in a constructor?

> **Question:** In the `EmailVerificationViewModel` constructor, some parameters have `private val` and some don't. What is the difference?
>
> **In the guide:** [Step F1](04_build_guide_tdd.md#step-f1--emailverificationviewmodel)

Think of a **chef** who receives a box of things when starting a shift.

- Some things are used **only while setting up**, at the start, and then thrown away.
- Some things are **kept in the kitchen** because the chef needs them all day.

#### Without `val`: use it at the start only

```kotlin
class Chef(apron: String) {
    init { println("Putting on $apron") }   // ✅ the setup moment: works

    fun cook() {
        println(apron)                       // ❌ ERROR: the apron is gone
    }
}
```

`apron` is used once, when the chef starts, and then it's **gone**. Nobody can use it later inside `cook()`.

#### With `private val`: keep it for later

```kotlin
class Chef(private val knife: String) {
    fun cook() {
        println("Cutting with $knife")       // ✅ the knife is kept, any function can use it
    }
}
```

`private val` means "**keep this** inside the class, so my functions can use it whenever they want."

#### The same thing in your ViewModel

```kotlin
class EmailVerificationViewModel(
    savedStateHandle: SavedStateHandle,                       // used once at the start → no val
    getCurrentUser: GetCurrentUserUseCase,                    // used once at the start → no val
    private val checkEmailVerification: CheckEmailVerificationUseCase,   // used later in a function → private val
    private val sendEmailVerification: SendEmailVerificationUseCase,     // used later in a function → private val
    private val signOut: SignOutUseCase,                                 // used later in a function → private val
)
```

| Parameter | Used when? | So |
|---|---|---|
| `savedStateHandle` | Only at the start, to read the email and the flag | no `val` |
| `getCurrentUser` | Only at the start, to get the first email | no `val` |
| `checkEmailVerification` | Later, when the user taps "I've verified" | `private val` |
| `sendEmailVerification` | Later, when the user taps "Resend" | `private val` |
| `signOut` | Later, when the user taps "Back" | `private val` |

#### The one question to ask

> **Do I need this later, inside a function, after the class is created?**

- **Yes** → write `private val`.
- **No**, only to set things up at the start → write nothing, just the plain parameter.

#### If you get it wrong

- You forget `private val` on something a function uses → the compiler shows **red**: "Unresolved reference". Add `private val`.
- You add `private val` to something you only use at the start → it still works, it just keeps a useless reference.

So when in doubt, the compiler tells you, and both mistakes are harmless.

#### More detail

It's a Kotlin rule about whether a constructor parameter **stays alive** after the object is built.

##### The three forms

```kotlin
class A(x: String)              // 1. plain parameter
class A(private val x: String)  // 2. private property
class A(val x: String)          // 3. public property
```

| | Usable in `init { }` and property initializers | Usable inside functions | Visible from outside |
|---|---|---|---|
| `x: String` | ✅ | ❌ | ❌ |
| `private val x` | ✅ | ✅ | ❌ |
| `val x` | ✅ | ✅ | ✅ |

**A plain parameter lives only while the object is being built.** Once the constructor finishes, it's gone. `private val` also **stores it as a field** in the object, so functions can use it later.

##### In your ViewModel

```kotlin
class EmailVerificationViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,                       // plain
    getCurrentUser: GetCurrentUserUseCase,                    // plain
    private val checkEmailVerification: CheckEmailVerificationUseCase,   // property
    private val sendEmailVerification: SendEmailVerificationUseCase,     // property
    private val signOut: SignOutUseCase,                                 // property
)
```

The rule is simple: **does any function of the class use it later?**

| Parameter | Where it's used | Form needed |
|---|---|---|
| `savedStateHandle` | Only at construction: `initialState = ...` and `private val emailJustSent = savedStateHandle.get(...)` | Plain ✅ |
| `getCurrentUser` | Only once, to build the initial `email` in `initialState` | Plain ✅ |
| `checkEmailVerification` | Inside `checkVerification()` | `private val` |
| `sendEmailVerification` | Inside `resend()` | `private val` |
| `signOut` | Inside `signOutAndLeave()` | `private val` |

##### What happens if you get it wrong

If you use a plain parameter inside a function:

```kotlin
class EmailVerificationViewModel(getCurrentUser: GetCurrentUserUseCase) {
    fun refresh() {
        getCurrentUser()        // ❌ Unresolved reference: getCurrentUser
    }
}
```

The compiler refuses, because the parameter doesn't exist anymore when `refresh()` runs. The fix is to add `private val`.

##### Why not put `private val` on everything?

It would compile, but it has small costs:

1. **It says more than it means.** A plain parameter tells the reader "this is only for setting things up". `private val` says "this is used later".
2. **It keeps an unused object reference** in every ViewModel instance.
3. **It invites misuse.** With `private val getCurrentUser`, someone could later call `getCurrentUser()` inside a function and read a user that has changed. With a plain parameter, that mistake can't compile.

##### Why `private` and not just `val`

`val` alone makes it **public**, so other code could write `viewModel.signOut()` and call your use case directly:

```kotlin
val signOut: SignOutUseCase        // anyone can use viewModel.signOut
private val signOut: SignOutUseCase // only this class can
```

The ViewModel should expose its state, its effects and `onIntent`, and keep its tools private.

##### The one case where `val` matters more

In a `data class`, **every** constructor parameter must be `val` or `var`:

```kotlin
data class SignUpUiState(val email: String = "", ...)     // required: these are the data
```

That's because a data class's purpose is to hold its values. In a service-style class like a ViewModel, use case or repository, it's the opposite: use `private val` for tools you need later, and a plain parameter for values you only need to build the object.

### 1.2 Does a ViewModel use the main thread? And a `suspend` use case?

> **Question:** Does the ViewModel run on the main thread? And on which thread does a `suspend` use case run?

Yes, the ViewModel starts on the main thread. A suspend use case doesn't pick a thread by itself: it runs on **whatever thread the caller is on**.

#### 1. The ViewModel starts on the main thread

```kotlin
viewModelScope.launch {          // viewModelScope uses Dispatchers.Main
    val result = signInUseCase(params)
    setState { ... }             // updating the UI state must happen on the main thread
}
```

`viewModelScope` is built on `Dispatchers.Main`, because the ViewModel updates things the screen reads, and the screen only works on the main thread.

#### 2. A suspend function has no thread of its own

`suspend` doesn't mean "runs in the background". It means **"can pause without blocking the thread"**.

```text
ViewModel (main thread)
   └─ calls signInUseCase(...)         ← starts on the MAIN thread too
         └─ calls repository...
               └─ calls .await()       ← PAUSES here, the main thread is released
                                         (the UI stays smooth, taps still work)
         ← network finishes, the coroutine RESUMES, and carries on
```

While `.await()` waits for Firebase, the main thread is **free** to draw the screen. Nothing is blocked, so the use case doesn't need its own thread.

#### 3. Who does the heavy work?

| Work | Where it really happens |
|---|---|
| Firebase Auth / Firestore calls | Firebase runs them **on its own background threads**. Your code only waits with `.await()`. |
| DataStore (`SessionRepository`) | Handles its own threading, so it's safe to call from main. |
| Heavy work that you write (parsing a big file, an image) | You move it yourself: `withContext(Dispatchers.IO) { ... }` or `Dispatchers.Default`. |

Your auth use cases only call Firebase and DataStore, which already take care of their own threads, so they need no `withContext` at all.

#### 4. Why the tests differ

| Test | Needs `MainDispatcherRule`? | Why |
|---|---|---|
| **ViewModel test** | ✅ Yes | The ViewModel uses `viewModelScope`, which needs `Dispatchers.Main`, and a JVM has none. |
| **Use case test** | ❌ No | It's just `suspend fun`. `runTest { }` supplies a test dispatcher and runs it, and the code never touches `Dispatchers.Main`. |
| **Data source / repository test** | ❌ No | Same reason: `runTest` is enough. |

The only place `Dispatchers.Main` appears is `viewModelScope`, which is why only ViewModel tests need the rule.

#### Remember

> The **ViewModel chooses the thread** (main). **Suspend functions inherit it** and pause without blocking. Only when you do real heavy work yourself do you switch with `withContext(Dispatchers.IO)`.

### 1.3 What is a `Job`? Why `checkJob` and `cooldownJob`?

> **Question:** What is a `Job`, and what are `checkJob` and `cooldownJob` used for?
>
> **In the guide:** [Step F1](04_build_guide_tdd.md#step-f1--emailverificationviewmodel)

#### What a `Job` is

Each time you call `viewModelScope.launch { ... }`, you start a coroutine, which is a piece of work running in the background. `launch` **returns a `Job`**, a **remote control** for that work.

```kotlin
val job: Job = viewModelScope.launch { ... }
```

With that remote control you can ask questions and give orders:

| You write | Meaning |
|---|---|
| `job.isActive` | "Is it still running?" |
| `job.cancel()` | "Stop it now" |
| `job.join()` | "Wait until it finishes" |

If you don't keep the `Job`, you lose the remote control. The work runs, but you can no longer ask about it or stop it.

#### Why the type is `Job?` and starts as `null`

```kotlin
private var checkJob: Job? = null
```

It's a `var` because it's replaced each time you start new work. It's nullable because **at the start nothing has run yet**, so there's no job to hold.

#### 1. `checkJob`: "don't start a second check while one is running"

```kotlin
private fun checkVerification(silent: Boolean) {
    if (checkJob?.isActive == true || currentState.isSigningOut) return   // ← asks the remote control
    ...
    checkJob = viewModelScope.launch {                                     // ← keeps the remote control
        checkEmailVerification(NoParams).fold(...)
        setState { copy(isChecking = false) }
    }
}
```

Think of a **ticket machine with one clerk**: if the clerk is already serving someone, new people are told "wait", not given a second clerk.

```text
Check #1 starts          checkJob = job1  (active)
Screen resumes → check   checkJob?.isActive == true  → return   ✋ ignored
Check #1 finishes        job1 is no longer active
Next check               isActive is false → allowed
```

Without it, a resume during a manual check would send two `reload()` calls to Firebase at once, and both could navigate.

`checkJob?.isActive == true` reads as "if there is a job **and** it's active". When `checkJob` is `null` the whole expression is `null`, which is not `true`, so the check is allowed.

It's also used to **stop** the check when leaving:

```kotlin
private fun signOutAndLeave(...) {
    ...
    checkJob?.cancel()      // stop any running check so it can't navigate after we sign out
```

#### 2. `cooldownJob`: "restart the 60 s countdown cleanly"

```kotlin
private fun startResendCooldown() {
    cooldownJob?.cancel()                       // 1. stop the old countdown, if there is one
    cooldownJob = viewModelScope.launch {       // 2. start a new one and keep its remote control
        for (seconds in 60 downTo 1) {
            setState { copy(resendCooldownSeconds = seconds) }
            delay(1_000)
        }
        setState { copy(resendCooldownSeconds = 0) }
    }
}
```

Imagine the countdown is a **kitchen timer** at 30 seconds, and a new reason to start it again arrives (for example the user resends). If you just started a second timer, **two timers would run at the same time**, both writing `resendCooldownSeconds` (the display would jump between 30, 59, 29, 58...).

```text
Without cancel:  timer A: 30, 29, 28...   timer B: 60, 59, 58...   → the number flickers
With cancel:     timer A is cancelled → timer B alone: 60, 59, 58... → clean
```

`cooldownJob?.cancel()` first kills the old one. The `?.` is there because the first time, `cooldownJob` is `null`.

#### Side by side

| | `checkJob` | `cooldownJob` |
|---|---|---|
| Work it controls | One `reload()` check | The 60-second countdown |
| What the code does with it | `isActive` (block a second one) and `cancel()` (when leaving) | `cancel()` (replace the old one) |
| If a second one starts | **Ignored**: the new one never starts | **Replaces**: the old one is stopped |

Two different policies: *"if busy, ignore the new request"* (check) and *"if running, cancel and restart"* (cooldown).

#### Why a Boolean wouldn't do the same

You could write `private var isChecking = false`, and your state already has `isChecking`. The difference is that `isChecking` is only set for **manual** checks (silent checks don't show a spinner). `checkJob.isActive` is **always true while any check runs**, silent or manual, so it's the reliable guard. Also, a Boolean can't `cancel()` the work, and a `Job` can.

#### One detail: cancel is polite

`cancel()` doesn't kill the coroutine instantly. It marks it as cancelled, and the coroutine stops at its next **suspension point** (like `delay(...)` or `.await()`). That's why cancelling the cooldown inside `delay(1_000)` works right away, and why `guardException` in your data layer rethrows `CancellationException`: swallowing it would break this mechanism.

### 1.4 What is `runCatching` for?

> **Question:** What does `runCatching` do, and why do the tests use it?
>
> **In the guide:** [Step A3](04_build_guide_tdd.md#step-a3--the-guards-test-first-then-fix-the-two-flow-bugs)

`runCatching` is a shorter way to write `try/catch`. It runs a block of code and **wraps the outcome in a `Result`**, so an exception doesn't crash your code.

#### The problem it solves

Some code can throw an exception:

```kotlin
val number = "abc".toInt()      // 💥 throws NumberFormatException, the app crashes
```

The normal fix is `try/catch`:

```kotlin
val number = try {
    "abc".toInt()
} catch (e: Exception) {
    null
}
```

#### With `runCatching`

```kotlin
val result = runCatching { "abc".toInt() }
```

`result` is a `Result<Int>` that holds **either** the value **or** the exception:

```text
runCatching { ... }
     │
     ├── block worked    → Result.success(value)
     └── block threw     → Result.failure(exception)
```

Then you decide what to do with it:

```kotlin
result.getOrNull()                  // the value, or null if it failed
result.getOrDefault(0)              // the value, or 0 if it failed
result.isSuccess / result.isFailure // true or false
result.exceptionOrNull()            // the exception, or null if it worked

result
    .onSuccess { println("Got $it") }
    .onFailure { println("Failed: ${it.message}") }
```

#### Comparison

| | `try/catch` | `runCatching` |
|---|---|---|
| Style | Statement blocks | One expression, chainable |
| Result | You build it yourself | A ready `Result<T>` |
| Good for | Handling the error right there | Passing "success or failure" along, or quick one-liners |

#### A warning for coroutines

`runCatching` catches **everything**, including `CancellationException`. That's the exception coroutines use to say "stop, you were cancelled". If you swallow it, a cancelled coroutine keeps running when it shouldn't.

This is why your `guardException` has this line:

```kotlin
} catch (e: CancellationException) {
    throw e          // always let cancellation pass
}
```

So **don't use `runCatching` around `suspend` calls in your data layer**. Your `guardException` is the safe version of it.

#### Your project already has its own version

Your `AppResult` (`Success` / `Failure`) does the same job as `Result`, with your own error types, so use that in your app code. `runCatching` is fine for small things that aren't coroutine calls, such as parsing a string or reading a number.

#### `runCatching` in our tests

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

### 1.5 What is `.exceptionOrNull()` for?

> **Question:** What does `.exceptionOrNull()` give me?
>
> **In the guide:** [Step A3](04_build_guide_tdd.md#step-a3--the-guards-test-first-then-fix-the-two-flow-bugs)

`.exceptionOrNull()` **takes the exception out of the `Result` box** that `runCatching` gives you.

#### The box has two possible contents

```text
runCatching { dataSource.createUser(...) }
        │
        ├── code worked  →  Result holding the VALUE      (a FirebaseUser)
        └── code threw   →  Result holding the EXCEPTION  (an AppException)
```

You can open it in two ways:

| Function | When it worked | When it threw |
|---|---|---|
| `.getOrNull()` | the value | `null` |
| `.exceptionOrNull()` | `null` | the exception |

They are mirror images. `getOrNull()` is for when you want the value, and `exceptionOrNull()` is for when you want the error.

#### In your test

```kotlin
val thrown = runCatching { dataSource.createUser("ab@gmail.com", "secret123") }
    .exceptionOrNull()
```

The test **expects the call to fail**, so you want the exception:

```text
createUser threw EmailAlreadyInUse
   → runCatching puts it in the box
   → exceptionOrNull() takes it out
   → thrown = EmailAlreadyInUse
```

Now `thrown is AppException.Auth.EmailAlreadyInUse` can be `true`, because `thrown` is the exception itself and not the box.

#### Why the name says "OrNull"

If the code did **not** throw, there is no exception to give back, so you get `null`:

```kotlin
val thrown = runCatching { 1 + 1 }.exceptionOrNull()   // null, nothing was thrown
```

That's useful in your test. If `createUser` wrongly succeeded, `thrown` would be `null`, and `assertTrue(thrown is EmailAlreadyInUse)` would fail, which is what you want. The test catches the bug where the call should have failed but didn't.

---

## Part 2: Use cases and session

### 2.1 What if a use case doesn't return `AppResult`?

> **Question:** `GetCurrentUserUseCase` can't implement `UseCase`, because `UseCase` returns `AppResult<R>`. What is the recommended way?
>
> **In the guide:** [Step B13](04_build_guide_tdd.md#step-b13--session-use-cases-current-user-and-session-state)

The recommended way is to **not implement `UseCase` here**. Make `GetCurrentUserUseCase` a plain class whose `invoke` returns `AuthUser?` directly:

```kotlin
package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import javax.inject.Inject

/** The signed-in user from Firebase's disk cache, or null if signed out. Instant, can't fail. */
class GetCurrentUserUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    operator fun invoke(): AuthUser? = authRepository.currentUser
}
```

#### Why not force it into `UseCase`

Your `UseCase<P, R>` interface means "a suspend operation that can fail", which is why it returns `AppResult<R>`. Reading `currentUser` isn't that kind of operation:

- **It can't fail.** Your own `AuthRepository` comment says it's cached on disk, with no network call. Wrapping it as `AppResult.Success(user)` every time would make every caller handle a `Failure` branch that can never happen. That's misleading code.
- **It isn't `suspend`.** It's a plain property read, so making it `suspend` would force callers into a coroutine for no reason.
- **"Signed out" isn't an error.** `null` already carries that meaning, and Kotlin's null-safety handles it well: `getCurrentUser() ?: return goToLogin()`.

#### The general rule for your use cases

| What the use case does | What to use |
|---|---|
| Suspend operation that can fail (network, Firestore) | `UseCase<P, R>`, returns `AppResult<R>` |
| Observes data over time | `FlowUseCase<P, R>`, returns `Flow<R>` |
| Synchronous read that can't fail | Plain class with `operator fun invoke(): R`, no interface |

I wouldn't add a third interface like `SyncUseCase<P, R>` just to have one. Your ViewModels inject the concrete class through Hilt, not the interface, so the interface adds nothing here. The `operator fun invoke` naming already keeps the calling style the same: `getCurrentUser()`.

**One case to watch for:** if a screen later needs to *react* when the user signs in or out, add `val authState: Flow<AuthUser?>` to `AuthRepository`. Then make a separate `ObserveCurrentUserUseCase : FlowUseCase<NoParams, AuthUser?>` rather than changing this one.

### 2.2 What is the session? What does `GetSessionStateUseCase` do?

> **Question:** Is the session what the splash screen checks to decide which screen opens first?
>
> **In the guide:** [Step B13](04_build_guide_tdd.md#step-b13--session-use-cases-current-user-and-session-state)

This use case answers one question on the splash screen: **"The user opened the app. Which screen should they see first?"**

#### What "session" means here

A **session** is Firebase remembering who is logged in. When a user signs in, Firebase saves their account **on the phone's disk**. If they close the app and open it again tomorrow, that saved account is still there, so they don't have to type their password again.

So "session state" just means: **is someone saved on this phone, and are they ready to use the app?**

#### The 3 possible answers

```kotlin
val user = authRepository.currentUser ?: return SessionState.SignedOut
```

**Step 1:** Ask Firebase, "Is anyone saved?" If the answer is `null` (nobody), return **`SignedOut`**, and the user goes to the **Welcome** screen (`AuthOptionsScreen`), where they can log in.

```kotlin
return if (user.needsEmailVerification) SessionState.EmailNotVerified else SessionState.SignedIn
```

**Step 2:** Someone is saved. Have they finished signing up?

- They signed up with **email + password** and **haven't clicked the link** in the verification email yet: return **`EmailNotVerified`**, and they go to the **"Check your email"** screen.
- Everyone else (verified email, or signed in with Google/Facebook, which don't need the link): return **`SignedIn`**, and they go to **Home**.

#### The flow on the splash screen

```text
App opens → Splash screen → GetSessionStateUseCase()
                                   │
          ┌────────────────────────┼─────────────────────────┐
          ▼                        ▼                         ▼
     SignedOut              EmailNotVerified              SignedIn
   → Welcome screen    → "Verify your email" screen    → Home screen
```

#### Why it doesn't return `AppResult`

It's the same reason as `GetCurrentUserUseCase`. It only reads what's **already saved on the phone**, with no internet call, so it's instant and can't fail. Every answer, even "signed out", is a normal answer, not an error.

#### What about "Remember me"?

This use case doesn't look at it. The check happens one level higher, at app start, in [Step G3](04_build_guide_tdd.md#step-g3--resolvestartdestinationusecase-remember-me-at-app-start) (`ResolveStartDestinationUseCase`):

```text
SignedIn + fresh launch + rememberMe == false  →  signOut() → Welcome screen
SignedIn otherwise                             →  Home
```

Until Step G3 is done, the checkbox is saved but nothing reads it, so a user who unticks it still lands on Home.

### 2.3 What does `SignOutUseCase` do?

> **Question:** What is the flow of `SignOutUseCase`, and what does `SessionRepository` do in it?
>
> **In the guide:** [Step B14](04_build_guide_tdd.md#step-b14--signoutusecase)

This use case does two jobs when the user taps **Log out**. They are two different kinds of "session", so each one has its own repository.

#### Two separate things are saved on the phone

| What | Who saves it | What it is |
|---|---|---|
| **The login itself** (who you are) | Firebase, through `AuthRepository` | The saved account on disk |
| **The "Remember me" choice** | Your app, through `SessionRepository` | A small setting (true or false) in DataStore |

Your `SessionRepository` comment says it well: *"Firebase keeps the session, this decides whether we keep it."*

#### The flow

```text
User taps "Log out"
        │
        ▼
1. authRepository.signOut()
   → Firebase deletes the saved account from the phone.
   → Local only, instant, can't fail.
        │
        ▼
2. sessionRepository.clear()
   → Your app erases the saved "Remember me" setting.
        │
        ▼
Navigate to the Welcome screen
```

#### Why step 2 is needed

Say Ahmed logs in with **Remember me = false** and then logs out. Then his sister opens the app on the same phone. Without `clear()`, his old setting would still be saved on the phone.

`clear()` resets everything to the defaults, so **the next person starts fresh**. That's what the comment "The next person on this phone starts from the default" means.

#### Why it looks so simple

- `signOut()` can't fail, because it's local only (your `AuthRepository` comment says so). So there's no `AppResult` and no error handling.
- It returns nothing. The ViewModel just calls it and navigates away.
- It's `suspend` only because `sessionRepository.clear()` is `suspend` (writing to DataStore).

The "Later" comment means that once you add push notifications or device tracking, you'd delete this device's record from Firestore **before** `signOut()`. That has to come first because it needs the user to still be signed in.

### 2.4 Can `SignOutUseCase` implement `UseCase`?

> **Question:** Could `SignOutUseCase` implement our `UseCase` interface?
>
> **In the guide:** [Step B14](04_build_guide_tdd.md#step-b14--signoutusecase)

Yes, it could, but I'd recommend leaving it as a plain class.

#### What implementing it would look like

```kotlin
class SignOutUseCase @Inject constructor(
    private val authRepository: AuthRepository,
    private val sessionRepository: SessionRepository,
) : UseCase<NoParams, Unit> {
    override suspend fun invoke(params: NoParams): AppResult<Unit> {
        authRepository.signOut()
        sessionRepository.clear()
        return AppResult.Success(Unit)
    }
}
```

The ViewModel would then call `signOut(NoParams)` and have to handle a `Failure` branch.

#### Why I'd still keep it plain

- **It can't fail.** The comment on the use case says so: "Signing out always succeeds for the user." A forced `AppResult.Success(Unit)` creates a `Failure` branch that never happens, which is the same problem as with `GetCurrentUserUseCase`.
- **It has no parameters.** You'd pass `NoParams` for nothing.
- **Nothing is gained.** ViewModels inject the concrete class through Hilt, so the interface isn't used for anything here.

So keep it like this:

```kotlin
suspend operator fun invoke() { ... }
```

It's `suspend` because `sessionRepository.clear()` is `suspend`. This matches the rule from before: use `UseCase<P, R>` only when the operation can fail and returns `AppResult`.

#### The one exception

When you add the "Later" step (deleting the device document in Firestore), that call **can** fail, for example with no internet. Even then, I'd keep the plain signature. Sign-out must always work for the user, so you'd ignore that failure and carry on:

```kotlin
suspend operator fun invoke() {
    deviceRepository.deleteCurrentDevice()   // best effort, ignore the result
    authRepository.signOut()
    sessionRepository.clear()
}
```

The error is handled inside the use case and never reaches the ViewModel, so there's still nothing for the ViewModel to handle.

---

## Part 3: Firebase Auth

### 3.1 What is a provider?

> **Question:** What does "provider" mean?
>
> **In the guide:** [Step B1](04_build_guide_tdd.md#step-b1--authprovider)

A **provider** is a **company or method that proves who the user is** when they sign in.

#### Everyday comparison

To enter a building you can show different IDs: a passport, a driver's license or a company badge. Each is issued by a different organization, and the guard accepts all of them.

In your app:

| Provider | Who proves the user's identity | Provider id in your code |
|---|---|---|
| **Email + password** | Firebase itself checks the password | `"password"` |
| **Google** | Google says "yes, this is Amira" | `"google.com"` |
| **Facebook** | Facebook says "yes, this is Amira" | `"facebook.com"` |
| Apple (later) | Apple says "yes, this is Amira" | `"apple.com"` |

#### Where you've already seen it

- **`providerId`** in `SocialCredential` is the name of the provider that issued this token: `"google.com"` or `"facebook.com"`.
- **`providerIds`** in `AuthUser` is the **list** of providers this account can sign in with: `["password"]`, `["google.com"]` or `["google.com", "password"]`.
- **`providerData`** in `FirebaseUser` is Firebase's list with one entry per provider, and each entry holds what that provider knows about the user (email, name, photo).

#### Why one account can have several providers

If Amira signs up with email and password, and later taps "Continue with Google" using the same email, Firebase can link both to **one account**. Her `providerIds` becomes `["google.com", "password"]`, and she can then sign in either way.

#### Why your app cares

Your rule for email verification depends on the provider:

- **Password:** anyone can type any email, so the user must prove it's theirs by clicking the link.
- **Google:** Google already verified the email, so no link is needed.

That's what `needsEmailVerification` checks: `providerIds == listOf("password")`.

### 3.2 Are the Firebase Auth functions `suspend`?

> **Question:** `createUserWithEmailAndPassword` is a simple function, not a `suspend` function, right?
>
> **In the guide:** [Step C3](04_build_guide_tdd.md#step-c3--authremotedatasource-the-only-class-that-touches-firebaseauth)

Yes. `createUserWithEmailAndPassword` is a **normal function, not `suspend`**. That's why the test uses `every { ... }` for it and not `coEvery { ... }`.

#### What it really is

```java
public Task<AuthResult> createUserWithEmailAndPassword(String email, String password)
```

It's a Java method that returns immediately with a `Task` (the box from before). The network work happens in the background, and the function never waits for it. A `suspend` function is a Kotlin feature, and the Firebase SDK is written in Java, so none of its functions are `suspend`.

#### Where the `suspend` comes from

Your **own** wrapper is the `suspend` one, and it becomes `suspend` because of `.await()`:

```kotlin
suspend fun createUser(email: String, password: String): FirebaseUser = guardException {
    auth.createUserWithEmailAndPassword(email, password)   // normal function → returns Task
        .await()                                           // suspend function → waits for the Task
        .user ?: throw ...
}
```

| Piece | Suspend? | Why |
|---|---|---|
| `auth.createUserWithEmailAndPassword(...)` | No | Java, returns a `Task` right away. |
| `.await()` | Yes | From `kotlinx-coroutines-play-services`. It pauses the coroutine until the `Task` is filled. |
| `AuthRemoteDataSource.createUser` | Yes | It calls `.await()`, so it has to be `suspend`. |

#### What this means for your test

- **Mocking Firebase** uses `every { auth.createUserWithEmailAndPassword(...) }`, with no `co`, because it's a normal function.
- **Calling your data source** needs `runTest { ... }`, because `dataSource.createUser(...)` is `suspend`.

Your test does both correctly:

```kotlin
every { auth.createUserWithEmailAndPassword("ab@gmail.com", "secret123") } returns Tasks.forResult(...)   // every
val result = dataSource.createUser("ab@gmail.com", "secret123")                                          // inside runTest
```

#### Rule of thumb

- Mocking a **Firebase** function: `every`.
- Mocking **your own** `suspend` function (like `authRepository.signInWithSocial`): `coEvery`.

### 3.3 What does "happens in the background" mean?

> **Question:** Firebase returns a `Task` immediately and the network work happens in the background. What does that mean?

"Happens in the background" means: Firebase starts the work, but **your code doesn't stand still waiting for it**.

#### The problem it solves

Signing up needs the internet, so it can take a few seconds. Your app has one **main thread** that draws the screen and handles taps. If the main thread waited for the network, the whole app would freeze for those seconds: no scrolling, no button response, maybe an "App not responding" dialog.

#### What Firebase does instead

When you call the function, Firebase does two things:

1. It **hands the work to another thread** (the background) that talks to the server.
2. It **immediately returns a `Task`** to you, which is an empty box that will be filled later.

```text
Your code (main thread)                    Background thread
────────────────────────                   ─────────────────
createUserWithEmailAndPassword(...)  ───►  starts talking to the server...
        │                                          │
        ▼  returns the Task at once                │  (takes 2 seconds)
   keeps running, screen still smooth              │
                                                   ▼
                                           server answers → Task is filled
```

The function call itself takes almost no time, because it only **starts** the work.

#### Restaurant comparison

You order a pizza and the waiter hands you a **ticket** at once. You don't stand at the kitchen door for 20 minutes. The kitchen (the background) cooks while you sit and chat. When the pizza is ready, the ticket becomes valid.

- The **ticket** is the `Task`.
- The **kitchen** is the background thread doing the network call.
- **You staying free to chat** is the main thread staying smooth.

#### Where `.await()` fits

`.await()` means "I want the pizza now, I'll wait for it." But it's a `suspend` function, so it waits **without freezing the thread**. The coroutine pauses, the main thread keeps working, and your code continues when the result arrives.

```kotlin
val task = auth.createUserWithEmailAndPassword(e, p)   // returns instantly, work starts in background
val result = task.await()                              // coroutine pauses here until the box is filled
```

#### Why this explains the tests

In a test there is no real network and no background work. `Tasks.forResult(x)` is a ticket that is **already valid**, with no kitchen involved. So `.await()` returns immediately, and the test runs instantly.

### 3.4 `requireUser`, `sendPasswordResetEmail`, `updateDisplayName`

> **Question:** What do these functions do? Does `updateDisplayName` create a Firestore document?
>
> **In the guide:** [Step C3](04_build_guide_tdd.md#step-c3--authremotedatasource-the-only-class-that-touches-firebaseauth)

#### The one helper they all share: `guardException`

All three functions wrap their Firebase call in `guardException { ... }`. It's a safety net:

```kotlin
try {
    block()                                   // run the Firebase call
} catch (e: CancellationException) {
    throw e                                   // coroutine cancelled: let it pass
} catch (e: Exception) {
    throw AppFirebaseExceptionMapper.map(e)   // any Firebase error → your own AppException
}
```

Firebase throws its own exception types (`FirebaseAuthInvalidUserException` and so on). This converts them into **your** `AppException`, so the layers above never see Firebase errors. The repository then turns those into `AppFailure`.

#### 1. `requireUser()`

```kotlin
private fun requireUser(): FirebaseUser =
    auth.currentUser ?: throw AppException.Auth.NoCurrentUser()
```

`auth.currentUser` is `null` when nobody is signed in. Functions like `updateProfile` and `sendEmailVerification` need a real signed-in user.

- Someone is signed in: return the `FirebaseUser`.
- Nobody is signed in: throw `NoCurrentUser`.

This replaces `auth.currentUser!!`, which would crash the app, with a clear error your code can handle.

#### 2. `sendPasswordResetEmail`

```kotlin
auth.setLanguageCode(languageCode)       // "ar", "fr" or "en"
auth.sendPasswordResetEmail(email).await()
```

For the "Forgot password" screen. Firebase sends the user an email with a reset link. `setLanguageCode` picks the **language of that email**, which is why the repository takes a `languageCode`. It doesn't need a signed-in user, since the user is logged out when they forget their password.

#### 3. `updateDisplayName`: does it create a Firestore document?

**No.** It doesn't touch Firestore. There are two different places that store user information:

| | Firebase Auth | Firestore |
|---|---|---|
| What it is | The login account | A database |
| What it stores | uid, email, password, **display name**, photo | Whatever you decide: first name, last name, language, marketing opt-in, and so on |
| Created by | `createUserWithEmailAndPassword` | `UserRepository.createOrSyncProfile(...)` |

`updateDisplayName` changes **one field of the Firebase Auth account**, the `displayName`:

```kotlin
user.updateProfile(userProfileChangeRequest { this.displayName = displayName }).await()
```

It updates the existing account. It doesn't create anything.

#### Why it's needed

When you sign up by email, Firebase's `createUserWithEmailAndPassword(email, password)` accepts **only email and password**. There's no name parameter. So the name is saved in a second step:

```text
1. signUp: create the account (email + password)     → displayName = null
2. updateDisplayName: set the name, "Amira Ben Salah" → displayName = "Amira Ben Salah"
3. SyncSignedInUser: create the Firestore document   → separate step, in UserRepository
```

That matches your `AuthRepository` comment: "Creates the account and sets its display name (best effort)".

After step 2, `AuthUser.displayName` and `firstName` have a value, so the "You're all set, Amira!" screen can greet her by name. Without step 2, the name would be empty.

Your Firestore document is created by step 3, `createOrSyncProfile`, which is a different function and a different class.

### 3.5 What is `AuthResult`?

> **Question:** `signInWithCredential` returns an `AuthResult`. What is inside?
>
> **In the guide:** [Step C3](04_build_guide_tdd.md#step-c3--authremotedatasource-the-only-class-that-touches-firebaseauth)

`AuthResult` is **the receipt Firebase hands you after a successful sign-in**. It's a Firebase class, in the same family as `FirebaseUser` and `AuthCredential`.

#### What's inside

```text
AuthResult
 ├── user                    → the FirebaseUser (who just signed in)
 ├── additionalUserInfo      → extra details about this sign-in
 │     ├── isNewUser         → true if this sign-in just CREATED the account
 │     ├── providerId        → "google.com", "facebook.com", ...
 │     └── profile           → raw data from the provider (name, picture, ...)
 └── credential              → the credential that was used
```

#### The function

```kotlin
suspend fun signInWithCredential(credential: AuthCredential): AuthResult = guardException {
    auth.signInWithCredential(credential).await()
}
```

Step by step:

1. `auth.signInWithCredential(credential)` takes the Google or Facebook credential (from `toFirebaseCredential()`) and asks Firebase to sign the user in. It returns a `Task<AuthResult>`, the "box" that gets filled later.
2. `.await()` opens the box and gives you the `AuthResult`.
3. `guardException { }` turns any Firebase error into your `AppException`.

The function returns **only the raw Firebase result**. It doesn't convert it to your own types, because the repository does that next.

#### Why it returns the whole `AuthResult` and not just the user

The comment says: "Returns the full result for isNewUser".

With email sign-in you only need the user, so `signInWithEmail` could return just the `FirebaseUser`. With Google and Facebook, **sign in and sign up are the same button**. Firebase creates the account the first time and logs in on later times. Your app has to know which one happened:

| `isNewUser` | What the app does |
|---|---|
| `true` | First time: show "You're all set, Amira!" (02.5). |
| `false` | Returning user: go straight to Home. |

The `FirebaseUser` alone can't tell you this, but `AuthResult.additionalUserInfo.isNewUser` can. That's why the data source returns the whole `AuthResult`.

#### Where it ends up

The repository turns `AuthResult` into your own `SignInOutcome`, which you used in `SignInWithSocialUseCaseTest`:

```kotlin
val result = dataSource.signInWithCredential(credential.toFirebaseCredential())

SignInOutcome(
    user = result.user!!.toAuthUser(),                       // FirebaseUser → AuthUser (the mapper)
    isNewUser = result.additionalUserInfo?.isNewUser == true
)
```

```text
AuthResult ──► SignInOutcome(user: AuthUser, isNewUser: Boolean)
(Firebase)     (your domain model)
```

As with the other mappers, `AuthResult` and `FirebaseUser` stay in the data layer. The use cases and screens only see `SignInOutcome`.

### 3.6 What is `SocialCredential`? What does its mapper do?

> **Question:** What is a social credential, what is inside it, and what does `SocialCredentialMapper` do?
>
> **In the guide:** [Step C2](04_build_guide_tdd.md#step-c2--socialcredentialmapper-domain-token--firebase-credential)

#### What `SocialCredential` is

When a user taps "Continue with Google", **Google** (not your app, not Firebase) checks who they are and gives your app a **token**. A token is a long secret string that means "Google confirms this person is Amira".

`SocialCredential` is your app's small container for that token. It holds only the token and which provider it came from:

```kotlin
sealed interface SocialCredential {
    val providerId: String                      // "google.com" or "facebook.com"

    class Google(val idToken: String)           // Google's token is called "idToken"
    class Facebook(val accessToken: String)     // Facebook's token is called "accessToken"
}
```

The two providers name their tokens differently, so each has its own class. `sealed` means these are the **only** two kinds, so a `when` over them knows every case.

Two details from the comments:

- **Not `data class` on purpose:** a data class prints all its fields in `toString()`, so the secret token could end up in your logs. Your classes override `toString()` to print `***` instead.
- **The screen obtains it, the repository exchanges it:** the Google and Facebook login popups need an `Activity`, which only the screen has. The repository then trades the token for a Firebase login.

#### What the mapper does

Firebase can't use a raw Google token directly. It wants its own type, `AuthCredential`. This file converts yours into Firebase's:

```kotlin
fun SocialCredential.toFirebaseCredential(): AuthCredential = when (this) {
    is SocialCredential.Google   -> GoogleAuthProvider.getCredential(idToken, null)
    is SocialCredential.Facebook -> FacebookAuthProvider.getCredential(accessToken)
}
```

- If it's a **Google** one, it uses Google's helper, passing `idToken` (the `null` is an optional second token you don't need).
- If it's a **Facebook** one, it uses Facebook's helper, passing `accessToken`.

#### The whole flow

```text
User taps "Continue with Google"
        │
        ▼
Screen opens the Google popup ──► Google returns a token
        │
        ▼
SocialCredential.Google("eyJhbGc...")        ← your container
        │
        ▼
SignInWithSocialUseCase → AuthRepository.signInWithSocial(credential)
        │
        ▼
credential.toFirebaseCredential()            ← this file: translate to Firebase's type
        │
        ▼
firebaseAuth.signInWithCredential(...)       ← Firebase checks it, signs the user in
        │
        ▼
AuthUser
```

#### Why have your own class

It's the same reason as `AuthUser`. Your domain and presentation layers only know `SocialCredential`, which has no Firebase types. Only the data layer, through this mapper, knows `AuthCredential`.

The comment "Adding Apple = one branch here" means that for Apple sign-in you would:

1. Add `class Apple(...)` to `SocialCredential`.
2. Add one line to this `when`.

Because `SocialCredential` is `sealed`, the compiler will point out this `when` as an error until you add the Apple branch, so you can't forget it.

### 3.7 What is `USE_FIREBASE_EMULATORS`?

> **Question:** What are `buildConfigField` and the Firebase emulator, and why are both values `false`?
>
> **In the guide:** [Step A4](04_build_guide_tdd.md#step-a4--emulator-flag-firebasemodule-appcollecteffect)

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
- `FirebaseModule` is the only place that reads the flag.
- `optimization { enable = false }` in `release` is a **different** setting, unrelated to the emulator. It turns code shrinking (R8) off, which makes release builds easier to debug while you develop. Turn it on before you publish, to make the app smaller.

---

## Part 4: The `AuthUser` mapper

### 4.1 What is `AuthUserMapper` for?

> **Question:** What is this file used for?
>
> **In the guide:** [Step C1](04_build_guide_tdd.md#step-c1--authusermapper-firebaseuser--authuser)

This file is a **translator** between Firebase's user object and your app's own user object.

#### Why it exists

Firebase gives you a `FirebaseUser`, which is a big class from Google's library. If your ViewModels and screens used it directly, your whole app would depend on Firebase. Testing would also be harder, because you'd have to mock `FirebaseUser` everywhere.

So you define your own small class, `AuthUser`, which has only what the app needs. This mapper converts one into the other, and it lives in the **data layer**, the only layer that is allowed to know about Firebase.

```text
FirebaseUser  ──── .toAuthUser() ────►  AuthUser
(Google's class)    (this file)         (your class)
```

#### Where it's used

In `AuthRepositoryImpl`, right after Firebase answers (simplified: the real code uses `guardFailure`, not `try/catch`):

```kotlin
override suspend fun signInWithEmail(email: String, password: String): AppResult<AuthUser> =
    try {
        val result = firebaseAuth.signInWithEmailAndPassword(email, password).await()
        AppResult.Success(result.user!!.toAuthUser())      // ← here
    } catch (e: Exception) { ... }

override val currentUser: AuthUser?
    get() = firebaseAuth.currentUser?.toAuthUser()          // ← and here
```

Everything above the repository (use cases, ViewModels, screens) only ever sees `AuthUser`.

#### What each line does

| Line | What it does |
|---|---|
| `uid = uid` | Copies the unique ID as it is. |
| `email = email ?: providerData.firstNotNullOfOrNull { it.email }` | Uses the main email. If it's `null` (some Facebook accounts), looks for an email inside the provider entries. |
| `displayName?.takeIf { it.isNotBlank() }` | Turns an empty `""` name into `null`, so the app has one way to say "no name". |
| `photoUrl?.toString()` | Firebase gives a `Uri` object, and your model wants a plain `String`. |
| `isEmailVerified` | Copied as it is. |
| `providerIds` | The list of ways this account can sign in: `["password"]`, `["google.com"]`, and so on. |

#### The `providerIds` part

```kotlin
providerData
    .map { it.providerId }                      // take the id of each provider
    .filter { it != FIREBASE_PROVIDER_ID }      // remove Firebase's own "firebase" entry
    .distinct()                                 // remove duplicates
```

Firebase always adds a fake entry called `"firebase"` at the start of `providerData`. It's not a real way to sign in, so the mapper removes it.

This matters because `AuthUser.needsEmailVerification` compares this list with `listOf(AuthProvider.PASSWORD)`. If `"firebase"` stayed in the list, the comparison would never match and the verification screen would never show.

#### How to test it

You mock the Firebase user, call `toAuthUser()`, and check the result:

```kotlin
every { firebaseUser.uid } returns "123"
every { firebaseUser.email } returns null
every { firebaseUser.providerData } returns listOf(firebaseInfo, facebookInfo)
// ...
assertEquals(listOf("facebook.com"), firebaseUser.toAuthUser().providerIds)
```

Good cases to cover: a missing email that falls back to the provider's email, a blank name, and the `"firebase"` entry being removed.

### 4.2 Why do we remove `"firebase"` from `providerIds`?

> **Question:** What does the `providerIds` part of the mapper do?
>
> **In the guide:** [Step C1](04_build_guide_tdd.md#step-c1--authusermapper-firebaseuser--authuser)

Here is the idea with a concrete example.

#### What `providerData` is

It's the list of **ways this account can sign in**. Each way is called a "provider".

Take Amira, who signed up with an email and password. Firebase gives you this list:

```text
providerData = [ "firebase",  "password" ]
                    ↑              ↑
              Firebase's own    her real way
              internal entry    to sign in
```

The `"firebase"` entry isn't a real way to sign in. Firebase adds it for its own bookkeeping, and the comment in your mapper says it's always there.

#### What the 3 lines do

```kotlin
providerData
    .map { it.providerId }                  // 1
    .filter { it != "firebase" }            // 2
    .distinct()                             // 3
```

| Step | Amira's list after the step |
|---|---|
| Start | `[firebaseEntry, passwordEntry]` (objects, not strings) |
| 1. `map`: keep only the name of each | `["firebase", "password"]` |
| 2. `filter`: throw away `"firebase"` | `["password"]` |
| 3. `distinct`: remove repeated names | `["password"]` |

The result is `["password"]`, the clean list your app wants.

#### Why `"firebase"` would cause a bug

Your `AuthUser` has this rule:

```kotlin
val needsEmailVerification: Boolean
    get() = !isEmailVerified && providerIds == listOf("password")
```

It asks: "Is this a password-only account that hasn't verified its email?"

- **With the filter:** `["password"] == ["password"]` is true, so Amira is sent to the "Check your email" screen.
- **Without the filter:** `["firebase", "password"] == ["password"]` is false, so Amira would skip verification and go straight to Home.

A single extra word in the list is enough to break the rule, because `==` on lists needs the **exact same content**.

#### Why `distinct()` is there

It's a safety net. If the same provider ever appeared twice, the list would become `["password", "password"]`, and that also wouldn't equal `["password"]`.

#### Examples for all three kinds of account

| Account | Firebase's list | After the mapper |
|---|---|---|
| Email + password | `[firebase, password]` | `["password"]` |
| Google | `[firebase, google.com]` | `["google.com"]` |
| Google + password linked | `[firebase, google.com, password]` | `["google.com", "password"]` |

The last row doesn't equal `["password"]`, so that user never needs email verification. That is exactly your decision D1.

### 4.3 What is the top-level email?

> **Question:** What does the comment "Some Facebook users have no top-level email but their provider entry does" mean?
>
> **In the guide:** [Step C1](04_build_guide_tdd.md#step-c1--authusermapper-firebaseuser--authuser)

Here are two accounts, one where the top-level email has a value and one where it doesn't.

#### Case 1: Normal user (top-level email has a value)

Amira signs up with **email and password** using `amira@gmail.com`.

```text
FirebaseUser
 ├── email = "amira@gmail.com"        ← top-level: has a value
 └── providerData
      ├── firebase   → email = null
      └── password   → email = "amira@gmail.com"   ← same address, copied here too
```

```kotlin
firebaseUser.email                      // "amira@gmail.com"  ✅ found
```

The mapper line:

```kotlin
email = email ?: providerData.firstNotNullOfOrNull { it.email }
//      ^^^^^
//      "amira@gmail.com" is not null → use it and stop. The right side is never run.
```

Google sign-in works the same way. Firebase gets the email from Google and fills the top-level `email`.

#### Case 2: Some Facebook users (top-level email is empty)

Karim signs up on Facebook with a phone number, and Facebook shares his email with your app only in the provider's entry:

```text
FirebaseUser
 ├── email = null                     ← top-level: empty
 └── providerData
      ├── firebase      → email = null
      └── facebook.com  → email = "karim@fb.com"
```

```kotlin
firebaseUser.email                      // null  ❌ nothing here
```

Now `?:` moves to the right side and looks inside `providerData`, finding `"karim@fb.com"`.

#### Side by side

| User | `firebaseUser.email` (top-level) | Where the mapper gets the email |
|---|---|---|
| Amira, email + password | `"amira@gmail.com"` | Left side. It stops there. |
| Sara, Google | `"sara@gmail.com"` | Left side. It stops there. |
| Karim, Facebook, email only in provider entry | `null` | Right side, from `providerData`. |
| Facebook, no email anywhere | `null` | Right side finds nothing, so the result is `null`. |

Most users are in the first two rows, so for them the top-level email works. The fallback line is only for the rare Facebook case, which is why the test sets `email = null` on purpose, to force that rare path.

#### The line, step by step

This line handles the case where Firebase has no email for the user in the usual place, but has one somewhere else.

##### The line

```kotlin
email = email ?: providerData.firstNotNullOfOrNull { it.email }
```

`?:` means "use the left side, and if it's `null`, use the right side".

##### Two places an email can live

A `FirebaseUser` can hold an email in two places:

```text
FirebaseUser
 ├── email                    ← top-level email (the main one)
 └── providerData
      ├── firebase entry      → email: null
      └── facebook.com entry  → email: "amira@gmail.com"   ← the provider's own copy
```

For most accounts both places hold the same address. For some Facebook users the **top-level one is `null`** while the Facebook entry still has the address. The comment says exactly that.

##### Why it happens

Facebook doesn't always hand over an email. For example, someone who signed up to Facebook with a phone number may never have given one, or may have given one that wasn't shared with your app. Firebase then leaves the top-level `email` as `null`, but it can still save the address in the provider's entry.

##### What the line does, step by step

```kotlin
providerData.firstNotNullOfOrNull { it.email }
```

Go through the provider entries in order and return the **first email that isn't null**. If none has one, return `null`.

| Case | Top-level `email` | Provider entries | Result |
|---|---|---|---|
| Normal account | `"a@b.com"` | anything | `"a@b.com"` (the `?:` never reaches the right side) |
| Facebook, top-level missing | `null` | `[firebase: null, facebook: "a@b.com"]` | `"a@b.com"` (found in the provider entry) |
| Facebook with no email anywhere | `null` | `[firebase: null, facebook: null]` | `null` |

##### Why it matters

Your `AuthUser` comment says `email` is **nullable**, "Null for some Facebook accounts". This line makes sure the email is `null` only when it is **really nowhere**, so the app doesn't treat a user as having no email when one exists.

Screens must still handle `email == null` (for example, hide the "we sent a link to ..." text), because the last row of the table can still happen.

#### The test for this case

"Top level" means the email that sits directly on the `FirebaseUser` object, as opposed to one that is nested inside a provider entry.

```text
FirebaseUser
 ├── email  = null              ← TOP-LEVEL email (a property of the user itself)
 └── providerData
      ├── firebase      → email = null
      └── facebook.com  → email = "amira@fb.com"   ← NESTED email (inside a provider entry)
```

In code:

```kotlin
firebaseUser.email                           // top-level: read straight from the user
firebaseUser.providerData[1].email           // nested: read from one provider's entry
```

##### What the test sets up

```kotlin
fakeFirebaseUser(
    email = null,                            // top-level email is missing
    providerData = listOf(
        fakeUserInfo("firebase"),                        // no email
        fakeUserInfo("facebook.com", "amira@fb.com"),    // has an email
    ),
)
```

So the test builds the awkward case: the top-level email is empty, but the Facebook entry has one.

##### What it checks

```kotlin
assertEquals("amira@fb.com", firebaseUser.toAuthUser().email)
```

The mapper should notice the top-level email is `null`, look inside `providerData`, and use `"amira@fb.com"` for the `AuthUser`.

##### Two more cases worth testing

- **The top-level email exists:** it should be used, even if a provider entry has a different one.
- **The email is `null` everywhere:** the result should be `null`.

---

## Part 5: Firestore

### 5.1 What do I need to know about Firestore?

> **Question:** How does Firestore work, which SDK functions do I need, and what is the flow in our `UserRepositoryImpl`?
>
> **In the guide:** [Part D](04_build_guide_tdd.md#part-d--data-firestore-usersuid-and-di)

#### 1. What Firestore is

Firestore is a **cloud database that stores documents, not tables**. There are 3 building blocks:

```text
Collection  →  a folder of documents                 "users"
Document    →  one record, with a unique id          "users/uid-123"
Field       →  a key and value inside a document     email = "amira@example.com"
```

```text
users (collection)
 ├── uid-123 (document)
 │     ├── email: "amira@example.com"
 │     ├── firstName: "Amira"
 │     ├── authProviders: ["password"]
 │     ├── createdAt: <timestamp>
 │     └── devices (subcollection)        ← a collection can live inside a document
 │           └── device-1 (document)
 └── uid-456 (document)
```

- **Paths alternate:** collection / document / collection / document. `users/uid-123` is a document, and `users` is a collection.
- **No fixed schema:** two documents in the same collection can have different fields. Nothing stops you from writing `"emial"` by mistake. That's why the guide has `FirestorePaths` and `UserFields`, so every name is typed once.
- **A typo in a path creates a new collection silently**, with no error.

#### 2. The objects you meet in the SDK

| Object | What it is | Everyday comparison |
|---|---|---|
| `FirebaseFirestore` | The entry point (injected by Hilt) | The whole database |
| `CollectionReference` | The **address** of a collection | A folder path |
| `DocumentReference` | The **address** of one document | A file path |
| `DocumentSnapshot` | The **content** of one document at one moment | A photo of the file |
| `QuerySnapshot` | A list of `DocumentSnapshot`s (a query result) | A photo of several files |
| `Query` | A filtered or sorted collection | A search |

**A reference is only an address.** This costs nothing and makes no network call:

```kotlin
val ref = firestore.collection("users").document(uid)   // only builds the address
```

The network is used only when you **read or write** through it. This is the same as the `Task` idea: building the call is free, and the work starts when you run it.

#### 3. The functions, in groups

##### Reading

| Function | What it does |
|---|---|
| `ref.get()` | Read one document **once** → `Task<DocumentSnapshot>` |
| `query.get()` | Read several documents **once** → `Task<QuerySnapshot>` |
| `ref.snapshots()` | **Live listener**: gives you a new value every time the document changes (a Kotlin `Flow`) |

Reading a snapshot:

```kotlin
snapshot.exists()                      // does the document exist?
snapshot.getString("email")            // one field
snapshot.toObject<UserDto>()           // convert into a data class
```

##### Writing

| Function | Behavior | Document missing | Document exists |
|---|---|---|---|
| `ref.set(map)` | **Replace the whole document** | Creates it | **Erases it and writes your map** |
| `ref.set(map, SetOptions.merge())` | Merge your fields in | Creates it | Changes only your fields |
| `ref.update(map)` | Change only your fields | ❌ **Fails** | Changes only your fields |
| `collection.add(map)` | Create with an auto-generated id | Creates it | n/a |
| `ref.delete()` | Delete the document | (nothing) | Deletes it |

The difference between `set` and `update` matters in your case. It decides whether the user's edited names survive (see section 6).

##### Special values: `FieldValue`

These are placeholders that the **server** fills in:

| Value | Result |
|---|---|
| `FieldValue.serverTimestamp()` | The server's time (not the phone's, which can be wrong) |
| `FieldValue.increment(1)` | Adds 1 safely, even if two devices do it at once |
| `FieldValue.arrayUnion(x)` / `arrayRemove(x)` | Adds or removes an item in a list |
| `FieldValue.delete()` | Removes one field |

In your test, `fields[UPDATED_AT] is FieldValue` checks exactly this: the placeholder object, not a real date.

##### Queries (for lists, later in your app)

```kotlin
firestore.collection("products")
    .whereEqualTo("category", "shoes")
    .orderBy("price")
    .limit(20)
    .get().await()
```

Other building blocks are `whereGreaterThan`, `whereIn`, `startAfter(...)` (paging). Some combinations need an **index**, which you create in the console. The error says `FAILED_PRECONDITION`, and your `AppException` has a comment on it: "usually a missing index".

##### Batch and transaction

| | What it is | Reads allowed? |
|---|---|---|
| `batch()` | Several writes that **all succeed or all fail** | No, writes only |
| `runTransaction { }` | **Read, then decide, then write**, safely | Yes |

#### 4. How Firestore behaves (the part people miss)

**Local cache and offline.** The SDK keeps a copy of your data on the phone.

- Reads can come from the cache when offline.
- Your own writes show up **instantly** in your local listeners, before the server confirms ("latency compensation").

**The write `Task` completes only when the SERVER confirms.** Offline, the write is queued on the phone, but its `Task` stays pending until the phone reconnects. If you `.await()` it, you may wait **forever**. That's why your guide's `SyncSignedInUserUseCase` uses `withTimeoutOrNull(5_000)`: the user must not be stuck on a spinner.

**Security rules decide who may read or write**, and they run on the server. A refused call throws `PERMISSION_DENIED`, which your catalog maps to `AppException.Firestore.PermissionDenied`.

**You pay per document read and written**, not per call. A query returning 100 documents counts as 100 reads. Live listeners count every document that changes.

**Limits:** about 1 MiB per document, and roughly one sustained write per second to the same document.

**Errors** are `FirebaseFirestoreException` with a `Code` (`NOT_FOUND`, `UNAVAILABLE`, `PERMISSION_DENIED`, ...). Your `AppException.Firestore` has one case for each code.

#### 5. Transactions, step by step

```kotlin
firestore.runTransaction { transaction ->
    val exists = transaction.get(ref).exists()          // 1. read
    if (exists) transaction.update(ref, syncFields)     // 2. decide
    else transaction.set(ref, newDocument)              //    and write
    null
}.await()
```

Rules to remember:

- **All reads come before all writes.** Reading after a write throws an error.
- **Firestore may re-run your block** (up to 5 times) if another device changed the same document in the meantime. So the block must have **no side effects** other than the transaction calls. No logging a "created!" message, no network calls.
- A transaction needs the **server**, so unlike a plain write it can't be queued offline. It fails with `UNAVAILABLE`.

#### 6. Your case, step by step

**The goal:** after any sign-in, make sure `users/{uid}` exists and is up to date.

```text
SyncSignedInUserUseCase                       ← gets the language, adds the 5 s timeout
        │
        ▼
UserRepositoryImpl.createOrSyncProfile        ← builds the two maps, wraps errors in AppResult
        │
        ▼
UserRemoteDataSource.createOrUpdate           ← the ONLY class touching Firestore
        │
        ▼
Firestore transaction on users/{uid}
```

**Why two maps?** The repository builds both:

| Map | Contents | Used when |
|---|---|---|
| `newDocument` (`toNewUserDocument`) | Everything: email, names, photo, marketing opt-in, `createdAt`, plus the sync fields | The document **doesn't exist yet** → `set` |
| `syncFields` (`toSyncFields`) | Only what Auth owns: email, providers, language, `updatedAt`, `lastLoginAt` | The document **already exists** → `update` |

This protects the user's data. Say Amira edited her name to "Amy" in Edit profile. On her next login, the app only `update`s the sync fields, so "Amy" stays. If it used `set` with the full map, her name would silently go back to "Amira". The guide's test says it clearly: `verify(exactly = 0) { transaction.set(...) }` when the document exists.

**Why a transaction and not just "check, then write"?** Without one, two devices signing in at the same moment could both see "doesn't exist" and both `set`. The second one would erase the first. The transaction makes Firestore check this.

**Small details in the mapper:**

- `email?.let { put(EMAIL, it) }`: the email is **left out** when it's unknown, not stored as `null`, because the security rule compares it with the token's email.
- `take(50)`: the security rules limit name length, and one over-long value would make the **whole write fail**.
- `buildMap { }`: just builds a `Map<String, Any?>`, which is what Firestore accepts. The guide uses maps, not a data class, so that a missing field stays missing and `FieldValue` placeholders fit in.

#### 7. How the tests work (D3)

The data source is a chain of calls, so the test mocks each link:

```kotlin
firestore.collection("users")  → collection     // mock 1
collection.document("uid-1")   → ref            // mock 2
transaction.get(ref)           → snapshot       // mock 3
snapshot.exists()              → true or false  // you choose per test
```

The tricky line is the transaction:

```kotlin
every { firestore.runTransaction(any<Transaction.Function<Any?>>()) } answers {
    Tasks.forResult(firstArg<Transaction.Function<Any?>>().apply(transaction))
}
```

`runTransaction` receives **a block of code**. The real Firestore would call that block with a real `Transaction`. Here `answers { }` takes the block (`firstArg`), calls it **immediately** with your fake `transaction`, and wraps the result in a finished `Task`. Then you verify which of `set` or `update` was called. This is the same `Tasks.forResult` idea, plus `slot`/`capture` in the repository test.

#### 8. Auth vs Firestore, side by side

| | Firebase Auth | Firestore |
|---|---|---|
| Stores | The login account (uid, email, password, provider) | Your own data, any shape |
| Your class | `AuthRemoteDataSource` | `UserRemoteDataSource` |
| Returns | `Task<AuthResult>` | `Task<DocumentSnapshot>`, `Task<Void>`... |
| Test mocks | `FirebaseAuth`, `FirebaseUser` | `FirebaseFirestore`, `DocumentReference`, `Transaction`, `DocumentSnapshot` |

The `uid` ties them together: `users/{uid}` is the Firestore profile of the Auth account with that `uid`.

#### 9. The pattern for any future project

1. **Choose the paths once**, in a constants object (`FirestorePaths`).
2. **One data source per area** is the only class that touches `FirebaseFirestore`, with `guardException` around every call.
3. **A mapper** turns your domain model into a `Map` (and a snapshot back into your model).
4. **The repository** calls the data source and returns `AppResult`.
5. **Pick the right tool:** one-time read → `get()`, live screen → `snapshots()`, read-then-write → transaction, several independent writes → batch, increment a counter → `FieldValue.increment`.
6. **Never trust a pending write.** Put a timeout around any write you `await()`.
7. **Write security rules together with the code**, since the server enforces them.

### 5.2 How does Firestore behave? (offline, rules, price, limits, errors)

> **Question:** What do these five behaviors mean, with examples?

#### 1. The write only finishes when the server confirms

Think of sending a letter and waiting for the **delivery receipt**.

```kotlin
ref.set(data).await()     // await() waits for the RECEIPT, not just for "I sent it"
```

When you write to Firestore, two things happen:

```text
1. The phone saves your write locally and shows it on screen at once   ← instant, works offline
2. The phone sends it to the server, which sends a receipt back        ← needs internet
```

The `Task` becomes "done" only at step 2.

**Offline example:** Amira is on a train with no signal. `set(data).await()` is waiting for a receipt that can't arrive, so the code after it never runs, and the user sees a spinner forever. The data isn't lost. The phone sends it when the signal returns, but your `await()` keeps waiting.

**The fix in your guide:** `withTimeoutOrNull(5_000)` means "wait at most 5 seconds, then give up waiting". The app moves on, and Firestore delivers the write later on its own.

One accuracy note: your `createOrUpdate` uses a **transaction**, and a transaction needs the server, so when fully offline it tends to **fail** and doesn't queue. The 5-second limit still protects the user in both cases: a failure and a very slow connection.

#### 2. Security rules run on the server

Your app is public. Anyone can extract your Firebase config and send requests, so the app can't be trusted to decide who may read or write. **Rules are written on the server and checked there.**

Example rule:

```text
match /users/{uid} {
  allow read, write: if request.auth.uid == uid;
}
```

In words: "you may touch `users/abc` only if you're signed in as `abc`."

| Request | Result |
|---|---|
| Amira (uid `abc`) writes `users/abc` | ✅ Allowed |
| Amira writes `users/xyz` (someone else) | ❌ `PERMISSION_DENIED` |
| Nobody signed in writes anything | ❌ `PERMISSION_DENIED` |

The SDK throws `FirebaseFirestoreException(PERMISSION_DENIED)`, and `guardException` turns it into `AppException.Firestore.PermissionDenied`. That's the third test in D3.

**Your rules also check the fields**, which is why the guide says an extra field makes the write fail: the rule says "only these 11 fields are allowed".

#### 3. You pay per document, not per call

Firestore billing counts **documents touched**.

| What you do | Reads charged |
|---|---|
| `get()` on 1 document | 1 |
| A query that returns 100 products | **100** (one call, but 100 reads) |
| A query that returns 0 results | 1 (a minimum for the query) |
| A live listener on a collection of 100 products | 100 when it starts, then **1 more for each document that changes** |

**Example:** a list screen loads 100 products and each user opens it 5 times a day. That's 500 reads per user per day. With 1,000 users, that's 500,000 reads a day.

The habit this creates: use `limit(20)` and paging, don't load whole collections, and don't put a live listener where a single `get()` is enough.

#### 4. The limits

| Limit | Meaning | Example |
|---|---|---|
| **1 MiB per document** | One document can't be bigger than about 1 MB of data | Don't store a chat's whole message history in one document. Use a subcollection with one document per message. |
| **~1 write per second per document** | A single document can't be updated much faster than that over time | A "likes" counter that 1,000 people hit at once on a single document will fail. Split it into several counters. |

For your `users/{uid}` profile, neither limit is a concern. These matter when you build feeds, chats and counters.

#### 5. Errors have a `Code`

Every Firestore error is a `FirebaseFirestoreException`, and it carries a **code** that says what went wrong:

```kotlin
FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
//                          └ message                            └ the code that matters
```

The most common ones:

| Code | Plain meaning | Typical cause |
|---|---|---|
| `PERMISSION_DENIED` | The rules said no | Wrong user, or an extra field |
| `NOT_FOUND` | The document doesn't exist | `update()` on a missing document |
| `UNAVAILABLE` | Can't reach the server | Offline, or a bad connection |
| `ALREADY_EXISTS` | The document is already there | Creating one with an existing id |
| `FAILED_PRECONDITION` | Something required is missing | Usually a missing query index |
| `DEADLINE_EXCEEDED` | Took too long | Slow network |

**Your project has one `AppException.Firestore` case per code.** The mapper (`AppFirebaseExceptionMapper`) reads the code and returns the matching case:

```text
FirebaseFirestoreException(code = PERMISSION_DENIED)
        │  mapper
        ▼
AppException.Firestore.PermissionDenied
        │  repository (guardFailure)
        ▼
AppFailure.Data.PermissionDenied       ← what your use cases and screens see
```

Your screens never see Firebase classes, only `AppFailure`, which can then be shown as a friendly message.

### 5.3 How do we create or update `users/{uid}`?

> **Question:** What happens to the profile document after each sign-in, step by step?
>
> **In the guide:** [Step D3](04_build_guide_tdd.md#step-d3--userremotedatasource-the-transaction)

The goal is to make sure that after **every** sign-in, the user has a profile document in Firestore, and that it is up to date. Here is one story that covers everything.

#### The story: Amira signs up, then logs in later

##### Day 1: Amira signs up

```text
1. Firebase Auth creates her account                    ← login account
2. SyncSignedInUserUseCase runs                         ← "now make her profile"
3. Her document users/uid-123 doesn't exist yet
4. The app WRITES a full new document:
      email, firstName "Amira", lastName "Ben Salah",
      photo, marketing opt-in, createdAt, lastLoginAt...
```

##### Day 2: Amira changes her name to "Amy" in Edit profile

```text
users/uid-123 → firstName: "Amy"
```

##### Day 3: Amira logs in again

```text
1. Firebase Auth signs her in
2. SyncSignedInUserUseCase runs again (it runs after EVERY sign-in)
3. Her document already exists now
4. The app updates ONLY: lastLoginAt, updatedAt, language, providers
5. firstName stays "Amy" ✅
```

The same code runs on both days. It has to **decide** between creating and updating, and that's the whole purpose of this step.

#### Why two maps

The code prepares **two versions** of the data, then picks one:

| | `newDocument` | `syncFields` |
|---|---|---|
| Think of it as | A **full form** | A **small sticky note** |
| Contains | Everything | Only things that change at every login |
| Used on | Day 1 (no document yet) | Day 3 (document exists) |
| Firestore call | `set` (write the whole document) | `update` (change only these fields) |

Why not always use the full form? On Day 3 it would put `firstName: "Amira"` back and wipe out the "Amy" she chose. The sticky note touches only the login-related fields.

#### The 4 layers, in plain words

```text
SyncSignedInUserUseCase     →  "Get the language, and don't wait more than 5 seconds"
        ↓
UserRepositoryImpl          →  "Prepare the full form and the sticky note"
        ↓
UserRemoteDataSource        →  "Talk to Firestore, decide create or update"
        ↓
Firestore (users/uid-123)   →  stores it
```

Each layer has **one job**. Only the data source knows Firestore exists. The repository and use case don't.

#### Why a transaction

Say Amira is logged in on her phone and her tablet, and both open the app at the **same second** on a brand-new account:

**Without a transaction** (check, then write):

```text
Phone:   "does the document exist?"  → no
Tablet:  "does the document exist?"  → no
Phone:   writes the full document
Tablet:  writes the full document    ← overwrites the phone's, because both thought it was new
```

**With a transaction:**

```text
Phone:   starts, reads → doesn't exist, writes the full document
Tablet:  starts, reads → Firestore notices the document changed in the meantime
         → re-runs the tablet's block → now it exists → only updates the sync fields ✅
```

The transaction means "read and write as **one unit**, and if somebody changes it between my read and my write, start over."

#### The three small details in the mapper

**1. The email is omitted when unknown, not saved as `null`**

```kotlin
email?.let { put(EMAIL, it) }
```

If Amira has no email (some Facebook accounts), the field is **not in the map at all**. A rule like "the email must match the one on the login token" would treat a `null` as a mismatch and refuse the write.

**2. `take(50)` cuts long names**

```kotlin
profile.firstName?.take(50)
```

The security rules say "names are at most 50 characters". If someone types 80 characters, the whole write would be **refused**, and the profile would never be created. Cutting it to 50 is safer.

**3. `buildMap { }` just makes a `Map`**

```kotlin
buildMap { put("email", "amira@example.com"); put("firstName", "Amira") }
// = mapOf("email" to "...", "firstName" to "...")
```

Firestore accepts a `Map<String, Any?>`. A map also lets you **leave a field out** (a data class always has every field) and hold special values like `FieldValue.serverTimestamp()`.

#### One sentence to remember

> After each login: **if the profile doesn't exist, create it in full. If it exists, only refresh the login fields**, and do it inside a transaction so two devices can't clash.

### 5.4 Why `putAll`? Does `update` change all the fields?

> **Question:** Why does `toNewUserDocument` use `putAll(toSyncFields(...))`? If the document already exists, how does the app know it, and does it update all the fields or only the changed ones?
>
> **In the guide:** [Step D2](04_build_guide_tdd.md#step-d2--userfirestoremapper-field-names-and-maps)

#### Question 1: why `putAll(toSyncFields(...))`?

A **new** document needs every field. Some are shared with the update case and some belong only to a new document:

```text
toSyncFields(...)    → email, authProviders, languageCode, updatedAt, lastLoginAt   ← needed in BOTH cases
only for a new doc   → displayName, firstName, lastName, photoUrl, marketingOptIn, createdAt
```

`putAll` copies the first group into the new map, so you don't write those 5 lines twice:

```kotlin
buildMap {
    putAll(toSyncFields(languageCode))      // 1. start with the 5 shared fields
    put(DISPLAY_NAME, ...)                  // 2. add the new-document-only fields
    put(FIRST_NAME, ...)
    ...
}
```

Without `putAll`, the new document would be missing `email`, `lastLoginAt` and the others, and you'd have to repeat them. There's a second benefit: if you later add a sync field (say `appVersion`), you add it in **one** place and both paths get it.

If you write only the `putAll` line and forget the other `put` lines, a new profile is created with **no names, no photo, no `createdAt`**. The test `the new document adds names, photo, opt-in and createdAt` catches this mistake.

#### Question 2: how does it know if the document exists?

It **asks Firestore**, inside the transaction:

```kotlin
val exists = transaction.get(ref).exists()
```

- `ref` is the address `users/uid-123`.
- `transaction.get(ref)` reads the document from the server and returns a `DocumentSnapshot`.
- `.exists()` is `true` if that document is there, `false` if not.

Then the code picks:

```kotlin
if (exists) transaction.update(ref, syncFields)    // there → change a few fields
else        transaction.set(ref, newDocument)      // not there → create the full one
```

#### Question 3: does `update` change only the changed fields, or all of them?

Neither exactly. **`update` changes exactly the fields that are in the map you give it, and no others.** It does **not** compare old and new values.

Say the document is:

```text
users/uid-123
  email: "amira@example.com"
  firstName: "Amy"                  ← she edited this
  languageCode: "fr"
  lastLoginAt: yesterday
  createdAt: Day 1
```

And `syncFields` is:

```text
email, authProviders, languageCode, updatedAt, lastLoginAt
```

After `update(ref, syncFields)`:

| Field | In `syncFields`? | What happens |
|---|---|---|
| `email` | Yes | Written again, even if the value is the same |
| `authProviders` | Yes | Written again |
| `languageCode` | Yes | Written again, even if still `"fr"` |
| `updatedAt` | Yes | New server time |
| `lastLoginAt` | Yes | New server time |
| `firstName` | **No** | **Untouched**: stays "Amy" ✅ |
| `createdAt` | **No** | **Untouched** ✅ |

So the **map decides** which fields are touched. Firestore doesn't look at which ones really changed. `updatedAt` and `lastLoginAt` change on every login anyway, because of `serverTimestamp()`.

This is also why the design uses **two maps**: the small map (`syncFields`) is the list of fields that are safe to overwrite on every login. Names and photo are deliberately left out, so `update` never touches them.

#### `set` vs `update`, one more time

| | `set(ref, newDocument)` | `update(ref, syncFields)` |
|---|---|---|
| Fields not in your map | **Deleted** (the whole document is replaced) | **Kept** |
| Document missing | Creates it | ❌ Fails with `NOT_FOUND` |

Both rows are why the code checks `exists()` first. `update` on a missing document would fail, and `set` on an existing one would erase `firstName: "Amy"`.

### 5.5 Why can `newProfile` be `null`?

> **Question:** What does "A first Google/Facebook sign-in has no form: names come from the provider" mean?
>
> **In the guide:** [Step D4](04_build_guide_tdd.md#step-d4--userrepositoryimpl)

The comment is about **where the first name and last name come from**, and that depends on how the user signed up.

#### Two ways to create an account

| Sign-up method | Is there a form? | Where do the names come from? |
|---|---|---|
| **Email + password** | Yes, the sign-up screen has "First name", "Last name" and the marketing checkbox | The form → passed in as `newProfile` |
| **Google / Facebook** | **No form.** The user just taps "Continue with Google" | Google or Facebook gives a single full name (`displayName`) |

#### What `newProfile` is

`NewUserProfile` holds the 3 things that are written **once**, when the document is created: first name, last name, marketing opt-in.

- **Email sign-up:** the screen collected them, so the use case passes a real `newProfile`.
- **Google/Facebook:** nobody typed anything, so the use case passes `newProfile = null`. The comment in `SignInWithSocialUseCase` says it: *"newProfile = null: the repository builds names from the provider's display name."*

#### The line

```kotlin
val profile = newProfile ?: NewUserProfile.fromFullName(user.displayName)
```

`?:` means "use the left side, and if it's `null`, use the right side":

```text
newProfile has a value (email sign-up)  →  use it, the form data
newProfile is null (Google/Facebook)    →  build one from the provider's full name
```

#### What `fromFullName` does

Google gives **one string**, for example `"Amira Ben Salah"`. Your document wants **two fields**, so it splits at the first space:

| Provider's `displayName` | `firstName` | `lastName` |
|---|---|---|
| `"Amira Ben Salah"` | `"Amira"` | `"Ben Salah"` |
| `"Amira"` | `"Amira"` | `null` |
| `null` or empty | `null` | `null` |

Everything after the first word stays together as the last name, so `"Ben Salah"` isn't cut in half.

`marketingOptIn` is `false` for Google/Facebook users, because they never saw the checkbox. Opt-in must be `false` unless the user ticked it.

#### Example

Karim taps "Continue with Google". Google says his name is `"Karim Trabelsi"`.

```text
newProfile = null                              (no form was shown)
        ↓
fromFullName("Karim Trabelsi")
        ↓
NewUserProfile(firstName = "Karim", lastName = "Trabelsi", marketingOptIn = false)
        ↓
saved in users/{uid} when the document is created
```

#### Why it only matters on the first sign-in

The names are used only in `toNewUserDocument`, which runs only when the document **doesn't exist**. On later logins the data source calls `update` with `syncFields`, which has no names. So `newProfile` is ignored then, and your doc comment says so: *"Never rewritten on later sign-ins, so the user's own profile edits are kept."*

---

## Part 6: The full sign-up flow

### 6.1 What happens from the tap on "Sign up" to Firebase, and back?

> **Question:** What happens in each layer: what is passed, what is returned, which cases are handled, and how does an exception become a failure and then a message?
>
> **In the guide:** [Part E](04_build_guide_tdd.md#part-e--sign-up-023)

This is the full sign-up flow, from the screen down to Firebase and back.

#### The big picture

```text
SignUpScreen ──► SignUpViewModel ──► SignUpWithEmailUseCase ──► AuthRepositoryImpl ──► AuthRemoteDataSource ──► FirebaseAuth
 (UI)            (validates,         (orchestrates the         (converts errors         (one Firebase          (the server)
                  shows result)       whole sign-up)            to AppFailure)           call each)
```

The **request** goes down with plain data. The **result** comes back up wrapped in `AppResult`.

#### Step 0: The user fills the form (Screen → ViewModel)

Each action becomes an **Intent** sent to the ViewModel:

| User does | Intent sent | ViewModel does |
|---|---|---|
| Types "Amira Ben Salah" | `FullNameChanged("Amira Ben Salah")` | `copy(fullName = ..., fullNameError = null)`: saves the text and **clears that field's old error** |
| Types the email | `EmailChanged(...)` | Same for the email |
| Types the password | `PasswordChanged(...)` | Same for the password |
| Ticks Terms | `AcceptTermsChanged(true)` | `copy(acceptedTerms = true, termsError = null)` |
| Ticks "send me deals" | `MarketingOptInChanged(true)` | `copy(marketingOptIn = true)` |
| Taps **Sign up** | `SignUpClicked` | `onSignUpClicked()` ⬇️ |

The text lives in `SignUpUiState`, and the screen re-draws from it.

#### Step 1: Checks in the ViewModel (no network yet)

```kotlin
if (current.isLoading) return          // ignore a second tap while already working
val fullName = current.fullName.trim()
val email    = current.email.trim()     // the password is NOT trimmed: spaces may be intentional
```

The 4 validators run:

| Validator | Returns an error when |
|---|---|
| `validateFullName` | blank → `FullNameEmpty` |
| `validateEmail` | blank → `EmailEmpty`, bad format → `EmailInvalid` |
| `validateNewPassword` | empty → `PasswordEmpty`, too short → `PasswordTooShort(min)` |
| `validateTermsAccepted` | unchecked → `TermsNotAccepted` |

They return `ValidationError?` (`null` means OK).

**If any is not null:**

```kotlin
setState { copy(fullNameError = fullNameError?.toUiText(), ...) }
return                                  // STOP. Nothing is sent. No Firebase call.
```

The red messages show under each field. A `ValidationError` becomes text through `toUiText()` (that's `ValidationErrorUiText`).

**If all are null:**

```kotlin
setState { copy(isLoading = true) }     // button shows a spinner
viewModelScope.launch { ... }           // runs on the main thread, but suspends without blocking
```

#### Step 2: ViewModel → Use case

```kotlin
val params = SignUpWithEmailUseCaseParams(
    fullName = fullName, email = email,
    password = current.password, marketingOptIn = current.marketingOptIn
)
signUpWithEmailUseCase(params)          // returns AppResult<SignUpOutCome>
```

- **Passed:** one `Params` object with 4 values.
- **Returned:** `AppResult<SignUpOutCome>`, either `Success(SignUpOutCome(user, verificationEmailSent))` or `Failure(AppFailure)`.
- The `toString()` of the params hides the password (`password=****`), so it never reaches the logs.

#### Step 3: The use case does the whole business flow

```kotlin
val languageCode = languageRepository.selectedLanguageCode.first()     // (a) "ar" / "fr" / "en"
authRepository.signUpWithEmail(email, password, displayName = fullName) // (b) the Firebase part
    .map { user ->                                                      //     runs ONLY if (b) succeeded
        val emailSend = authRepository.sendEmailVerification(languageCode) is Success   // (c)
        sessionRepository.setRememberMe(true)                                          // (d)
        syncSignedInUser(SyncSignedInUserUseCaseParams(user, NewUserProfile.fromFullName(fullName, marketingOptIn)))  // (e)
        SignUpOutCome(user, verificationEmailSent = emailSend)
    }
```

| | What | If it fails |
|---|---|---|
| (a) | Read the app language (for the email's language) | n/a |
| (b) | **Create the account** | **The whole sign-up fails** → `Failure` goes straight back up. `.map` doesn't run. |
| (c) | Send the verification email | **Ignored**: becomes `verificationEmailSent = false`. The account exists, so sign-up still succeeds. |
| (d) | Remember Me = true (a new account stays signed in) | n/a |
| (e) | Create the Firestore profile `users/{uid}` | **Ignored** ("best effort"). The result isn't even checked. |

`.map` on an `AppResult` runs the block only for `Success`. A `Failure` passes through untouched.

#### Step 4: Use case → Repository

```kotlin
authRepository.signUpWithEmail(email, password, displayName)   // returns AppResult<AuthUser>
```

Inside `AuthRepositoryImpl`:

```kotlin
failureMapper.guardFailure {                       // try/catch: never lets an exception escape
    val user = remote.createUser(email, password)  // (1) create the account
    failureMapper.guardFailure { remote.updateDisplayName(user, displayName) }  // (2) set the name; result IGNORED
    user.toAuthUser()                              // (3) convert FirebaseUser → your AuthUser
}
```

- If (1) throws, the exception is caught by `guardFailure`, becomes an `AppFailure`, and you get `AppResult.Failure(...)`.
- If (2) throws, the **inner** `guardFailure` swallows it (decision D2: a missing name must not fail sign-up).
- If everything works: `AppResult.Success(AuthUser)`.

#### Step 5: Repository → Data source → Firebase

```kotlin
remote.createUser(email, password)         // returns FirebaseUser, or THROWS AppException
```

Inside `AuthRemoteDataSource`:

```kotlin
guardException {
    auth.createUserWithEmailAndPassword(email, password)  // Firebase returns Task<AuthResult> at once
        .await()                                           // pause until the server answers
        .user ?: throw AppException.Auth.NoCurrentUser()   // user missing → our own error
}
```

- `guardException` catches whatever Firebase throws and converts it with `AppFirebaseExceptionMapper` to an **`AppException`**.
- On success it returns the `FirebaseUser`.

Then `updateDisplayName(user, name)` sets the name on that same Auth account (it doesn't create a Firestore document).

#### The result comes back up: each step's return type

```text
FirebaseAuth        →  Task<AuthResult>
DataSource          →  FirebaseUser            (or throws AppException)
Repository          →  AppResult<AuthUser>     (never throws)
UseCase             →  AppResult<SignUpOutCome>
ViewModel           →  an Effect to the screen
Screen              →  navigates, or shows a toast
```

#### Step 6: The ViewModel handles the result

```kotlin
signUpWithEmailUseCase(params).fold(
    onSuccess = { outcome -> sendEffect(NavigateToEmailVerification(email = outcome.user.email ?: email, emailJustSent = outcome.verificationEmailSent)) },
    onFailure = { failure -> setState { copy(isLoading = false) }; sendEffect(ShowToast(failure.toToastMessage())) }
)
```

| Result | What happens |
|---|---|
| **Success** | Effect `NavigateToEmailVerification(email, emailJustSent)` → the screen calls `onNavigateToEmailVerification(...)` → "Check your email" screen. The flag lets that screen say either "we just sent it" or "tap resend". |
| **Failure** | The spinner stops, and a toast shows the message for that failure. |

#### How an error travels up: "email already in use"

Two mappers convert the error in **two steps**, so each layer only knows its own types:

```text
1. Firebase server says no
   FirebaseAuthUserCollisionException (code "ERROR_EMAIL_ALREADY_IN_USE")
        │  guardException in the DATA SOURCE → AppFirebaseExceptionMapper
        ▼
2. AppException.Auth.EmailAlreadyInUse                  ← an exception, "what Firebase said"
        │  guardFailure in the REPOSITORY → DefaultFailureMapper
        ▼
3. AppResult.Failure(AppFailure.Auth.EmailAlreadyInUse) ← a value, "what the app understands"
        │  use case: .map skips it, passes it up unchanged
        ▼
4. ViewModel: onFailure → failure.toToastMessage() → R.string.error_email_already_in_use
        ▼
5. Effect ShowToast → screen shows "This email is already registered"
```

Why two steps? `AppException` still looks like a Firebase error list (one case per Firebase code). `AppFailure` is a **short list of things the app reacts to**, and several exceptions can map to one failure. For example, `WrongPassword`, `UserNotFound` and `InvalidCredential` all become `InvalidCredentials`, so an attacker can't find out which emails exist.

#### All the cases handled in sign-up

| Situation | Caught where | Becomes | User sees |
|---|---|---|---|
| Empty name, bad email, short password, terms unchecked | ViewModel validators | `ValidationError` | Red message **under the field**, no network call |
| Email already registered | Firebase | `EmailAlreadyInUse` | Toast |
| Server rejects the password | Firebase | `WeakPassword` | Toast |
| Server says email is invalid | Firebase | `InvalidEmail` | Toast |
| No internet | `FirebaseNetworkException` | `Network.NoConnection` | Toast "no connection" |
| Too many attempts | Firebase | `Network.RateLimited` | Toast |
| Email/password sign-in disabled in console | Firebase | `Unknown` (**and reported** to crash tracking) | Generic toast |
| Account created but `.user` is null | Data source | `NoCurrentUser` → `SessionExpired` | Toast |
| Setting the display name fails | Repository | **ignored** | Nothing: account is fine |
| Verification email fails | Use case | `verificationEmailSent = false` | Goes on; the verify screen offers "resend" |
| Firestore profile fails or times out | Use case | **ignored** | Nothing: sign-up counts as success |

The first group is checked before anything is sent. Only the "ignored" ones keep the user moving when something secondary fails.

#### Two things to know

1. **The spinner stays on after a success. This is on purpose:** it avoids showing the normal button for a moment while the screen changes. The limit: if the user comes back to this screen, the button may still show the spinner.
2. **The Firestore step can delay sign-up:** step (e) runs before the use case returns, and it can take up to 5 seconds (the `withTimeoutOrNull` in `SyncSignedInUserUseCase`). On a slow connection, the user waits on the spinner even though the account is already created.

---

## Part 7: Testing

### 7.1 How do we test Firebase without a phone?

> **Question:** What do `mockk<FirebaseAuth>()`, `Tasks.forResult` and `Tasks.forException` do?
>
> **In the guide:** [Part C](04_build_guide_tdd.md#part-c--data-firebase-auth)

The problem is that Firebase talks to Google's servers, and unit tests run on your laptop's JVM, with no phone, no internet and no real Firebase. So we replace the real Firebase with fakes and tell the fakes what to answer.

#### The 3 pieces

##### 1. Mock `FirebaseAuth` and `FirebaseUser` (MockK)

```kotlin
val firebaseAuth = mockk<FirebaseAuth>()
val firebaseUser = mockk<FirebaseUser>()
```

These are empty fake objects. They do nothing until you say what each function returns. They replace the real Firebase classes, so no real Firebase is involved.

##### 2. Firebase functions return a `Task`

The real call `firebaseAuth.signInWithEmailAndPassword(email, pass)` doesn't return a user. It returns a `Task<AuthResult>`, which is Google's version of "a result that will arrive later" (like a `Future`). In production you wait for it with `.await()`.

So a fake has to return a `Task`. You can't return a user directly, because the type is wrong.

##### 3. Build a Task that is already finished

Google gives you two helpers:

```kotlin
Tasks.forResult(value)      // a Task that already succeeded with `value`
Tasks.forException(error)   // a Task that already failed with `error`
```

Both are instant. No network, no waiting.

#### The full flow in one test

**Test code: arrange**

```kotlin
every { firebaseAuth.signInWithEmailAndPassword("a@b.com", "123") } returns
    Tasks.forResult(authResult)          // pretend Firebase said "success"
```

**What happens when the test runs: act**

```text
repository.signInWithEmail("a@b.com", "123")
   → calls firebaseAuth.signInWithEmailAndPassword(...)   (the fake)
   → gets back the finished Task
   → calls .await()
   → returns authResult immediately
   → repository maps it to AppResult.Success(AuthUser)
```

**Test code: assert**

```kotlin
assertEquals(AppResult.Success(expectedUser), result)
```

#### The failure case

```kotlin
every { firebaseAuth.signInWithEmailAndPassword(any(), any()) } returns
    Tasks.forException(FirebaseAuthInvalidCredentialsException("x", "y"))
```

`await()` throws that exception right away, just as it would if the server rejected the password. Your guards (`guardException`, then `guardFailure`) turn it into `AppResult.Failure(AppFailure.Auth.InvalidCredentials)`. This is how you test every error without breaking a real account.

#### Why this is useful

| Real Firebase | Fake with `Tasks.forResult/forException` |
|---|---|
| Needs internet | No network |
| Slow (hundreds of ms) | Instant |
| Hard to trigger "wrong password", "no connection" | One line to simulate any error |
| Needs a real test account | Needs nothing |

What you're really testing is **your code around Firebase**: does the repository map Firebase's answers and errors to the right `AppResult` and `AppFailure`? You're not testing Firebase itself, because Google already did that.

#### Where `await()` comes from

From the library `kotlinx-coroutines-play-services`. It connects Google's `Task` to Kotlin coroutines.

### 7.2 Why must a fake return a `Task`?

> **Question:** "A fake has to return a `Task`. You can't return a user directly, because the type is wrong." What does that mean?

Your fake replaces a real function, and that real function has a fixed **return type**. Kotlin checks the type, so your fake must return exactly that type.

#### The real function's signature

Firebase declares it like this:

```java
public Task<AuthResult> signInWithEmailAndPassword(String email, String password)
```

Read the return type: `Task<AuthResult>`. It is not `AuthResult` and not `FirebaseUser`. It is a **box (Task) that will contain an `AuthResult` later**.

#### Why the box exists

Signing in needs the internet, which takes time. Firebase can't freeze your app while it waits, so it returns the box immediately:

```text
Real Firebase:
  call signIn(...)  →  returns an EMPTY box right away (Task)
                       ...network happens in the background...
                       box gets filled with the result (success or error)
```

You then open the box with `.await()`, which waits until the box is filled:

```kotlin
val authResult: AuthResult = firebaseAuth.signInWithEmailAndPassword(e, p).await()
//                           └────────── Task<AuthResult> ──────────────┘ └─ opens the box
```

#### What goes wrong if you return the user directly

```kotlin
every { firebaseAuth.signInWithEmailAndPassword(any(), any()) } returns firebaseUser
//                                                                      ^^^^^^^^^^^^
//  expected: Task<AuthResult>     found: FirebaseUser   → type mismatch
```

This **doesn't compile**. Even if it did, your repository calls `.await()` on the result, and a `FirebaseUser` has no `.await()`.

#### What you do instead

Hand your fake a **box that is already full**:

```kotlin
returns Tasks.forResult(authResult)    // Task<AuthResult>, already filled
```

Now the type matches. When your repository calls `.await()`, the box is already full, so it opens instantly and gives back `authResult`.

#### The full chain

The value goes through several wrappers:

```text
Task<AuthResult>  ──await()──►  AuthResult  ──.user──►  FirebaseUser  ──mapper──►  AuthUser
 (the box)                      (the content)           (Firebase's user)          (your model)
```

So in the test you build it from the inside out:

```kotlin
every { authResult.user } returns firebaseUser                           // content holds the user
every { firebaseAuth.signInWithEmailAndPassword(any(), any()) } returns
    Tasks.forResult(authResult)                                          // put the content in a ready box
```

#### Everyday comparison

The real function is a **pizza order**: you get a ticket now (the Task) and the pizza later (the result).

- `Tasks.forResult(pizza)` is a ticket that is **already exchangeable** for the pizza.
- `Tasks.forException(error)` is a ticket that, when you try to exchange it, says **"we burned it"**.

Your fake can't hand over a pizza when the function promises a ticket. It has to be a ticket, even if that ticket is ready instantly.

### 7.3 Why did `any()` inside `Params(...)` fail?

> **Question:** Why did `SignInWithSocialUseCaseTest` fail, and how do I fix it?
>
> **In the guide:** [Step B10](04_build_guide_tdd.md#step-b10--signinwithsocialusecase-google-now-facebook-later)

Both tests of `SignInWithSocialUseCaseTest` failed at the same spot, in `setUp()`, before the test code even ran:

```text
MockKException: Failed matching mocking signature for
  SyncSignedInUserUseCase.invoke(SyncSignedInUserUseCaseParams(...))
left matchers: [any(), any()]
```

#### Why it fails

MockK matchers like `any()`, `eq()` and `match {}` only work when they're passed **directly as arguments to the mocked function**. MockK records each matcher and then tries to line them up with the arguments of the call it intercepts.

You wrote:

```kotlin
syncSignedInUser(SyncSignedInUserUseCaseParams(any(), any()))
```

The mocked function `invoke` takes only **one** argument, a `SyncSignedInUserUseCaseParams`. The two `any()` calls end up inside the constructor of a plain data class that MockK doesn't control. So MockK records 2 matchers but sees only 1 argument and can't pair them up ("left matchers: [any(), any()]"). Inside a data class constructor, `any()` just produces dummy values (that's the `AuthUser(uid=null, …)` you see in the log). It doesn't act as a matcher.

#### How to fix it

**1. In `setUp()`:** put the matcher directly on the argument of `invoke`, the same way you did in `SignInWithEmailUseCaseTest`:

```kotlin
coEvery { syncSignedInUser(any()) } returns AppResult.Success(Unit)
```

**2. In the failure test,** `coVerify(exactly = 0)` had the same bug:

```kotlin
coVerify(exactly = 0) { syncSignedInUser(any()) }
```

**3. In the success test, nothing to change:** `SyncSignedInUserUseCaseParams(googleUser, null)` uses real values, not matchers. MockK compares it with `equals()`, which works because it's a data class.

After these two edits, both tests pass.

> **Rule to remember:** `any()` goes directly in the call you mock: `useCase(any())`, never `useCase(Params(any(), any()))`.

### 7.4 Why did we add `fakeFirebaseUser`?

> **Question:** Why do we need `fakeFirebaseUser`, and what are the steps of an `AuthRemoteDataSource` test?
>
> **In the guide:** [Step C3](04_build_guide_tdd.md#step-c3--authremotedatasource-the-only-class-that-touches-firebaseauth)

`AuthRemoteDataSourceTest` starts by creating three things:

```kotlin
private val auth = mockk<FirebaseAuth>()          // fake Firebase
private val user = fakeFirebaseUser()             // fake signed-in user
private val dataSource = AuthRemoteDataSource(auth)   // the real class under test
```

#### Why `fakeFirebaseUser` exists

You can't create a real `FirebaseUser` in a test, because it comes from Firebase's servers. So you use a MockK fake. A bare `mockk<FirebaseUser>()` has a catch: **any property you read without setting it up crashes the test**, so `user.email` would throw "no answer specified".

`fakeFirebaseUser()` sets all the properties up once:

```kotlin
every { user.uid } returns "uid-1"
every { user.email } returns "amira@example.com"
every { user.displayName } returns "Amira Ben Salah"
every { user.isEmailVerified } returns false
every { user.providerData } returns [firebase entry, password entry]
```

Without it, every test would repeat those 6 lines. With it, each test needs one line, and you only override what matters: `fakeFirebaseUser(email = null)`.

`AuthRemoteDataSource` returns the `FirebaseUser` untouched and never calls `toAuthUser()`. So for **this** test, the fake user is only a stand-in object that you check comes back unchanged. The full set of properties matters more in the mapper and repository tests. It's shared in `testutil` so all of them can use it.

#### The steps of each test

Every test has the same 3 steps:

```text
1. Prepare the answer   → tell the fake auth what to return
2. Call the method      → call the data source
3. Check the result     → did it return or throw the right thing?
```

**Success test**

```kotlin
@Test
fun `signInWithEmail returns the user`() = runTest {
    // 1. prepare: Firebase answers with a finished Task holding an AuthResult that holds our user
    val authResult = mockk<AuthResult>()
    every { authResult.user } returns user
    every { auth.signInWithEmailAndPassword("a@b.com", "123") } returns Tasks.forResult(authResult)

    // 2. call
    val result = dataSource.signInWithEmail("a@b.com", "123")

    // 3. check: the same user came out
    assertSame(user, result)
}
```

**Failure test**

```kotlin
@Test
fun `signInWithEmail throws AppException on wrong password`() = runTest {
    // 1. prepare: Firebase answers with a Task that already failed
    every { auth.signInWithEmailAndPassword(any(), any()) } returns
        Tasks.forException(FirebaseAuthInvalidCredentialsException("ERROR_WRONG_PASSWORD", "bad"))

    // 2 + 3. call and check that YOUR exception comes out, not Firebase's
    assertThrows(AppException::class.java) {
        runBlocking { dataSource.signInWithEmail("a@b.com", "wrong") }
    }
}
```

This second test is the important one. It proves `guardException` does its job: **a Firebase exception goes in, an `AppException` comes out**.

#### The cases worth testing

| Method | Case |
|---|---|
| `signInWithEmail` / `createUser` | Returns the user. |
| Same | `AuthResult.user` is `null`, so it throws `NoCurrentUser`. |
| Same | Firebase fails, so it throws `AppException`. |
| `sendEmailVerification` / `reloadCurrentUser` | `auth.currentUser` is `null`, so it throws `NoCurrentUser`. |
| `sendEmailVerification` / `sendPasswordResetEmail` | Calls `setLanguageCode("fr")` first. Check with `verify { auth.setLanguageCode("fr") }`. |
| `signInWithCredential` | Returns the whole `AuthResult`. |

The two tests above are simplified to show the idea. The real ones are in `AuthRemoteDataSourceTest` ([Step C3](04_build_guide_tdd.md#step-c3--authremotedatasource-the-only-class-that-touches-firebaseauth)).

### 7.5 Why the warning "condition is always false"?

> **Question:** Why does the IDE show "Condition `thrown is AppException.Auth.InvalidCredential` is always false" in my test?
>
> **In the guide:** [Step C3](04_build_guide_tdd.md#step-c3--authremotedatasource-the-only-class-that-touches-firebaseauth)

The warning is **real**, and this first version of the test had two mistakes:

```kotlin
val thrown = runCatching { dataSource.createUser("ab@gmail.com", "secret123") }
assertTrue(thrown is AppException.Auth.InvalidCredential)
```

The warning says **"Condition `thrown is AppException.Auth.InvalidCredential` is always false"**.

#### Mistake 1: `thrown` is not the exception

`runCatching` doesn't give you the exception. It gives you a **`Result` box** that *holds* either a value or an exception.

```text
thrown = Result<FirebaseUser>      ← the box
          └── contains the AppException inside
```

So the line asks "Is this box an `InvalidCredential`?". A `Result` can never be an `AppException`, so the answer is always `false`. IntelliJ sees that the types are unrelated and warns you. The warning also says this **will become a compile error in Kotlin 2.4**.

You have to open the box with `.exceptionOrNull()`:

```kotlin
val thrown = runCatching { dataSource.createUser("ab@gmail.com", "secret123") }
    .exceptionOrNull()          // the exception inside, or null if nothing was thrown
```

#### Mistake 2: wrong expected type

Your test is named "email already in use", but it checks for `InvalidCredential`. Look at the catalog in your `AppException.kt`:

```kotlin
class InvalidCredential(...)   // ERROR_INVALID_CREDENTIAL
class EmailAlreadyInUse(...)   // ERROR_EMAIL_ALREADY_IN_USE   ← this is the one
```

Firebase's `ERROR_EMAIL_ALREADY_IN_USE` should become `EmailAlreadyInUse`.

#### The fixed test

```kotlin
@Test
fun `createUser turns email already in use into an AppException`() = runTest {
    every {
        auth.createUserWithEmailAndPassword("ab@gmail.com", "secret123")
    } returns Tasks.forException<AuthResult>(
        FirebaseAuthUserCollisionException("ERROR_EMAIL_ALREADY_IN_USE", "taken")
    )

    val thrown = runCatching { dataSource.createUser("ab@gmail.com", "secret123") }
        .exceptionOrNull()

    assertTrue(thrown is AppException.Auth.EmailAlreadyInUse)
}
```

### 7.6 What are `slot` and `capture`?

> **Question:** In the `updateDisplayName` test, what do `slot` and `capture` mean?
>
> **In the guide:** [Step C3](04_build_guide_tdd.md#step-c3--authremotedatasource-the-only-class-that-touches-firebaseauth)

`slot` and `capture` let a test **catch the value you passed into a mocked function, so you can inspect it afterwards**.

#### The problem

Look at what your data source does:

```kotlin
user.updateProfile(userProfileChangeRequest { this.displayName = displayName }).await()
```

The data source **builds the `UserProfileChangeRequest` object itself**, inside the function. Your test never creates it, so you can't write `every { user.updateProfile(theRequest) }`, because you don't have `theRequest`.

But you still want to check that the name inside it is `"Amira Ben Salah"`. How do you look at an object that was created inside the code under test?

#### The solution: catch it as it goes by

Think of a **tray** and a **camera**:

- `slot<UserProfileChangeRequest>()` is an **empty tray**. It has room for exactly one value of that type.
- `capture(request)` is the **camera** placed on the function's argument. When the function is called, it puts whatever was passed in into the tray.

```kotlin
val request = slot<UserProfileChangeRequest>()                                  // 1. empty tray
every { user.updateProfile(capture(request)) } returns Tasks.forResult<Void>(null)  // 2. camera on the argument
```

#### The flow of the test

```text
1. slot = empty tray

2. every { user.updateProfile(capture(request)) }
   → "when updateProfile is called with ANYTHING, drop that argument in the tray,
      then return a finished Task"

3. dataSource.updateDisplayName(user, "Amira Ben Salah")
   → builds a UserProfileChangeRequest with the name
   → calls user.updateProfile(thatRequest)
   → the fake puts thatRequest in the tray

4. request.captured
   → open the tray: it's the request the data source built
```

```kotlin
assertEquals("Amira Ben Salah", request.captured.displayName)
```

This asks: **"was the request that was sent really carrying this name?"**

#### Compared with `any()`

| | What it does |
|---|---|
| `any()` | Accepts any argument and **throws it away**. You can't look at it later. |
| `capture(slot)` | Accepts any argument and **keeps it** in the slot, so you can check it. |

#### Two things to know

- `request.captured` **crashes** if the function was never called, because the tray is empty. That works in your favor: if `updateDisplayName` forgets to call `updateProfile`, the test fails.
- A `slot` holds **one** value, the last one captured. To collect every call, use `mutableListOf<...>()` instead of `slot`, with `capture(list)`.

#### Why it's useful

`updateDisplayName` returns nothing (`Unit`), so there's no result to check. The only thing worth testing is **what it sent to Firebase**, and `slot` and `capture` are how you get that.

### 7.7 Why so many mocks in `UserRemoteDataSourceTest`?

> **Question:** Why do we mock the collection, the document reference, the transaction and the snapshot?
>
> **In the guide:** [Step D3](04_build_guide_tdd.md#step-d3--userremotedatasource-the-transaction)

#### Why so many mocks?

Look at what `createOrUpdate` does. It's a **chain of calls**, and each call returns another object:

```kotlin
firestore.collection("users")        // returns a CollectionReference
    .document(uid)                   // returns a DocumentReference
...
firestore.runTransaction { transaction ->
    transaction.get(ref)             // returns a DocumentSnapshot
        .exists()                    // returns true or false
    transaction.set(ref, ...)  or  transaction.update(ref, ...)
}
```

Your mocks are **strict**: any call you didn't set up throws an error. So when the code calls `firestore.collection(...)`, the fake `firestore` must return *something*, and that something must be a fake too, because it gets called next.

**One mock per link in the chain:**

| Mock in the test | Stands for | Needed because the code calls |
|---|---|---|
| `firestore` | The database | `.collection("users")` and `.runTransaction { }` |
| `collection` | The folder `users` | `.document(uid)` on it |
| `ref` | The address `users/uid-1` | It's passed to `transaction.get/set/update` |
| `transaction` | The transaction object | `.get`, `.set`, `.update` |
| `snapshot` | A photo of the document | `.exists()` on it |

No real network is involved, just a set of stand-ins that hand each other along.

#### The setup, line by line

```kotlin
every { firestore.collection(FirestorePaths.USERS) } returns collection
```

"When the code asks the database for the `users` collection, give back my fake collection."

```kotlin
every { collection.document("uid-1") } returns ref
```

"When it asks that collection for document `uid-1`, give back my fake address."

```kotlin
every { transaction.get(ref) } returns snapshot
```

"When the transaction reads that address, give back my fake snapshot."

```kotlin
every { transaction.set(ref, any()) } returns transaction
every { transaction.update(ref, any<Map<String, Any>>()) } returns transaction
```

"Allow `set` and `update` calls on that address." Without these lines, the strict mock would throw when the code tries to write. They return `transaction` because the real methods return the transaction itself, to allow chaining.

The `<Map<String, Any>>` is there because `update` has several versions (map, field name and value, and so on). The type tells MockK which one you mean.

#### The tricky part: `runTransaction`

```kotlin
every { firestore.runTransaction(any<Transaction.Function<Any?>>()) } answers {
    Tasks.forResult(firstArg<Transaction.Function<Any?>>().apply(transaction))
}
```

The data source calls `runTransaction { transaction -> ... }`. Look at what it passes: **a block of code**, a function.

- The **real** Firestore takes that block, connects to the server and runs it with a real `Transaction`.
- The **fake** has no server, so it must run the block itself, or your `set`/`update` code would **never run** and there would be nothing to check.

Step by step:

```text
firstArg<...>()       → the block of code the data source passed in
.apply(transaction)   → run that block, giving it our fake transaction
Tasks.forResult(...)  → wrap what the block returned in a finished Task
```

Think of a **practice exam**: the real server would give the transaction block a real exam sheet. Here, the test gives it a fake sheet and runs it on the spot.

#### Each test, simply

**Test 1: document missing → create**

```kotlin
every { snapshot.exists() } returns false          // 1. the photo shows "no document"
dataSource.createOrUpdate(...)                     // 2. run the real code
verify(exactly = 1) { transaction.set(ref, newDocument) }        // 3. it created the full document
verify(exactly = 0) { transaction.update(ref, any<...>()) }      //    and did NOT call update
```

**Test 2: document exists → update only sync fields**

```kotlin
every { snapshot.exists() } returns true           // 1. the photo shows "document is there"
dataSource.createOrUpdate(...)
verify(exactly = 1) { transaction.update(ref, syncFields) }   // 3. only the small map was sent
verify(exactly = 0) { transaction.set(ref, any()) }           //    and it NEVER overwrote the document
```

This test matters most. It proves the "Amy" name can't be wiped out.

**Test 3: rules refuse → PermissionDenied**

```kotlin
every { firestore.runTransaction(...) } returns Tasks.forException(PERMISSION_DENIED)   // overrides the setUp answer
val thrown = runCatching { ... }.exceptionOrNull()
assertTrue(thrown is AppException.Firestore.PermissionDenied)
```

Here the transaction fails, so the block is not run. The test checks that your `guardException` turned Firestore's error into your own `AppException`.

#### Why `verify` and not `assertEquals`?

`createOrUpdate` returns nothing. Its only effect is **which Firestore calls it made**. So the tests check calls (`verify`) and not a returned value.

#### The cost of this style

This test is tied to **how** the code is written: the exact chain `collection → document → transaction.get`. If you later write `firestore.document("users/$uid")` as a shortcut, the test breaks even though the behavior is the same. That's the price of mocking Firestore without the emulator. A test against the Firestore emulator would check the real behavior. Part J of the guide does this for **Auth only**, not for Firestore.

### 7.8 What are `@get:Rule` and `MainDispatcherRule`?

> **Question:** What do these two lines do at the top of a ViewModel test?
>
> **In the guide:** [Step 0.3](04_build_guide_tdd.md#step-03--maindispatcherrule)

#### The problem it solves

A ViewModel starts its work like this:

```kotlin
viewModelScope.launch { ... }
```

`viewModelScope` runs on **`Dispatchers.Main`**, which is Android's **main thread** (the UI thread). Your unit tests run on your laptop's JVM, where **there is no main thread**. So the test crashes with:

```text
Module with the Main dispatcher had failed to initialize
```

#### The fix: `MainDispatcherRule`

It **swaps** `Dispatchers.Main` for a fake one for the duration of each test, then puts things back:

```kotlin
override fun starting(description: Description) = Dispatchers.setMain(testDispatcher)   // before the test
override fun finished(description: Description) = Dispatchers.resetMain()               // after the test
```

```text
Before each test:  Main = a test dispatcher we control
Test runs:         viewModelScope.launch { } works, with no Android needed
After each test:   Main is reset (so tests don't affect each other)
```

Think of a **practice stage**: the ViewModel thinks it's on the real stage (the main thread), but you've put it on a practice stage that you control.

#### Which dispatcher it uses

```kotlin
UnconfinedTestDispatcher()
```

"Unconfined" means coroutines start running **immediately**, right where they're launched. So after `viewModel.onIntent(...)`, the ViewModel's work has already happened by the next line, and you can check `viewModel.state.value` straight away.

The doc comment also mentions that `delay()` inside a ViewModel (a 2-second spinner, say) is **skipped instantly**, because the test uses a fake clock and not the real one.

#### What `@get:Rule` means

A JUnit **rule** is a helper that JUnit runs **around every test**: before it starts and after it ends. To use one, you mark the property with `@get:Rule`:

```kotlin
@get:Rule
val mainDispatcherRule = MainDispatcherRule()
```

JUnit scans the class for rules, and for each test it does:

```text
mainDispatcherRule.starting()   ← Dispatchers.setMain(...)
  ... your @Test runs ...
mainDispatcherRule.finished()   ← Dispatchers.resetMain()
```

You write it once, and it applies to **every test in the class**. You don't call it yourself.

#### Why `@get:` and not just `@Rule`

JUnit looks for rules on a **public field or getter method**. In Kotlin, `val x` is a private field with a generated getter. A plain `@Rule` would put the annotation on the **private field**, and JUnit would fail with *"The @Rule must be public"*.

`@get:Rule` says "put the annotation on the **getter**" (which is public). So it's required in Kotlin: always write `@get:Rule`, not `@Rule`.

#### The 3 lines to remember

```kotlin
@get:Rule
val mainDispatcherRule = MainDispatcherRule()
```

Put these at the top of **every ViewModel test class**. If you forget, you'll see the *"Main dispatcher failed to initialize"* error. That error means "add the rule".

#### When you don't need it

Your use case and repository tests (`SignInWithSocialUseCaseTest` and the others) have no `@get:Rule`. They use `runTest { }` only, because use cases don't touch `Dispatchers.Main`. Only ViewModels need it.

### 7.9 How does `SignUpViewModelTest` work?

> **Question:** What are `effect.test`, `CompletableDeferred` and `pending.complete`, and what is the flow of the test?
>
> **In the guide:** [Step E1](04_build_guide_tdd.md#step-e1--signupviewmodel)

The file is `SignUpViewModelTest.kt`.

#### What the test needs

```kotlin
@get:Rule val mainDispatcherRule = MainDispatcherRule()   // 1. fake the main thread
private val signUpWithEmail = mockk<SignUpWithEmailUseCase>()   // 2. fake use case (no Firebase)
private lateinit var viewModel: SignUpViewModel                  // 3. the REAL ViewModel
```

The idea is that you test the **real ViewModel**, and fake everything below it. You tell the fake use case what to answer, then check what the ViewModel does with the answer.

#### The order JUnit runs things

```text
Rule starts        → Dispatchers.Main = test dispatcher       (MainDispatcherRule.starting)
@Before setUp()    → viewModel = SignUpViewModel(fake use case)   (new ViewModel for every test)
@Test runs         → your test
Rule finishes      → Dispatchers.Main reset                    (MainDispatcherRule.finished)
```

The rule goes first, so `Dispatchers.Main` is already fake when the ViewModel is created. Each test also gets a fresh ViewModel, so no test leaks into another.

The dispatcher is `UnconfinedTestDispatcher`, so `viewModelScope.launch { }` runs **immediately**. When `onIntent(SignUpClicked)` returns, the ViewModel has already called the use case and handled the answer. That's why the test can check the result on the very next line.

#### Two ways the ViewModel talks to the screen

Your `AppViewModel` has two outputs, and they are read differently in tests:

| | **State** | **Effect** |
|---|---|---|
| What it is | What the screen **shows now** (text, errors, spinner) | A **one-time event** (navigate, toast) |
| Type | `StateFlow` | `Channel` (as a `Flow`) |
| Always has a value? | Yes, the latest one | No, only when something happened |
| In a test | `viewModel.state.value` (just read it) | `viewModel.effect.test { awaitItem() }` |

**Why effects use a channel:** a navigation event must happen **once**. If it were state, rotating the phone would navigate again. A channel hands each effect to one collector, then it's gone. It's `UNLIMITED`, so effects wait in line until someone collects them.

#### `effect.test { }` (Turbine)

Turbine is a small library for testing flows one item at a time.

```kotlin
viewModel.onIntent(SignUpIntent.SignUpClicked)      // 1. act: the effect is sent and waits in the channel

viewModel.effect.test {                              // 2. start collecting
    assertEquals(NavigateToEmailVerification(...), awaitItem())   // 3. take the next item
}
```

```text
Channel (waiting line)
  [ NavigateToEmailVerification ]  ← sent during step 1
         │
         ▼  step 2: test { } begins collecting
   awaitItem()  → hands over that item → assertEquals checks it
```

- **`awaitItem()`** waits for the next effect. If none comes within about 3 seconds (real time), the test fails with a clear message.
- **At the end of `test { }`**, Turbine fails the test if there are **unconsumed** effects left. So if the ViewModel sent a toast **and** a navigation but you only check one, the test fails. That keeps your tests honest.
- **`expectNoEvents()`** checks that **nothing** was sent (used in the guide's other tests).

You can act first and read effects afterwards only because the channel keeps them. The order is "act, then collect".

#### `CompletableDeferred`: a promise you finish by hand

It's used in the double-tap test. The problem: the fake use case normally answers **instantly**, so the ViewModel finishes before the second tap. To test "second tap while the first is still running", the first call must **stay unfinished**.

```kotlin
val pending = CompletableDeferred<AppResult<SignUpOutCome>>()   // an empty box
coEvery { signUpWithEmail(any()) } coAnswers { pending.await() } // "when called, wait until the box is filled"
```

Think of an **order ticket for a pizza that isn't ready**: whoever calls `await()` stands waiting until you decide the pizza is done.

The test, step by step:

```text
fillValidForm()

onIntent(SignUpClicked)  #1
   → validation passes
   → isLoading = true
   → calls the use case → pending.await() → STUCK, waiting (a sign-up "in progress")

onIntent(SignUpClicked)  #2
   → current.isLoading is true  →  return   ← ignored!

coVerify(exactly = 1) { signUpWithEmail(any()) }   → only ONE call happened ✅

pending.complete(Success(...))    → fills the box, so call #1 finally finishes (clean-up)
```

- **`pending.complete(value)`** is you saying "the pizza is ready", so the stuck `await()` returns that value.
- If you removed the `if (current.isLoading) return` line, the second tap would call the use case again, and `exactly = 1` would fail. That's the bug this test protects against.
- The last `complete(...)` isn't a check. It lets the waiting coroutine end, so nothing is left hanging when the test finishes.

#### What each test proves

| Test | Arrange | Check |
|---|---|---|
| Empty form | nothing typed | Each field has its own error; the use case was **never called** (`exactly = 0`) |
| Trims name and email | form with spaces around the name and email | `slot` captures the params: name and email are **trimmed**, the password is not |
| Success | use case returns `Success(verificationEmailSent = true)` | Effect `NavigateToEmailVerification(email, emailJustSent = true)` |
| Email failed | use case returns `Success(verificationEmailSent = false)` | Same navigation, but `emailJustSent = false` |
| Failure | use case returns `Failure(EmailAlreadyInUse)` | `isLoading` is false, and effect `ShowToast(...)` |
| Double tap | use case never finishes (`CompletableDeferred`) | Only **one** use case call |

#### Why the spinner stays on after a success

It's deliberate, and the success test checks it:

```kotlin
// The spinner stays on while the screen leaves.
assertTrue(viewModel.state.value.isLoading)
```

That's a reasonable choice: it avoids flashing the normal button for a moment before the screen changes. The limit is the Back case, where the user returns to a form that shows a spinner. You can keep it as designed. If you want to handle Back, reset `isLoading` when the screen comes back.

#### The pattern to reuse for any ViewModel

```text
1. @get:Rule MainDispatcherRule()       → fake the main thread
2. mockk the use cases                  → no Firebase
3. coEvery { useCase(any()) } returns … → pick the scenario (or CompletableDeferred to freeze it)
4. viewModel.onIntent(...)              → act, like the screen
5. viewModel.state.value                → check what the screen would show
6. viewModel.effect.test { awaitItem() }→ check one-time events
```

---

## Part 8: The verify email screen

### 8.1 What happens in `EmailVerificationViewModel`?

> **Question:** What is the flow, with all the cases and all the effects?
>
> **In the guide:** [Step F1](04_build_guide_tdd.md#step-f1--emailverificationviewmodel)

#### The idea behind this screen

After email sign-up, the user must click the link in the verification email. But **Firebase never tells your app "she clicked it"**. The saved user says `isEmailVerified = false` until you ask the server for a fresh copy (`reload()`). So the app has to **ask again**:

- every time the user **comes back to the app** (probably from the mail app), automatically and quietly, or
- when the user taps **"I've verified"**.

#### What the ViewModel receives and holds

```text
Route arguments        email         → shown on the "Sent to" card
                       emailJustSent → true if sign-up sent the email a second ago (a NEW account)

State (what the screen shows)
  email, isChecking, isResending, isSigningOut,
  resendCooldownSeconds (60 → 0), isNotVerified (the 02.7 red box)
  canResend = !isResending && resendCooldownSeconds == 0
```

`emailJustSent` decides **where to go after success**:

| Case | After verifying |
|---|---|
| `true`: brand-new account | **All set screen** ("You're all set, Amira!") |
| `false`: an existing unverified account that just logged in | **Home** |

#### A. The screen opens

```text
init { if (emailJustSent) startResendCooldown() }
```

If sign-up **just** sent the email, the "Resend" button is locked for 60 seconds, because sending again right away would hit Firebase's rate limit. The button shows a countdown: 60, 59, 58... down to 0.

Right after, the screen's `ON_RESUME` fires `ScreenResumed`, so a first silent check runs (see B).

#### B. Checking: the main flow

Two entry points, one function:

| Trigger | Intent | `silent` | Shows a spinner? |
|---|---|---|---|
| User returns to the app | `ScreenResumed` | `true` | No |
| Taps "I've verified" | `CheckClicked` | `false` | Yes (`isChecking`) |

```text
checkVerification(silent)
   │
   ├─ already checking, or signing out?  → return   (one check at a time)
   ├─ if not silent: isChecking = true
   │
   ▼
CheckEmailVerificationUseCase(NoParams)
   → authRepository.reloadCurrentUser()
   → asks the server for the fresh user      returns AppResult<AuthUser>
   │
   ├── SUCCESS (fresh user)
   │      ├── isEmailVerified = true
   │      │      ├── emailJustSent → effect NavigateToAllSet(user.firstName)
   │      │      └── otherwise     → effect NavigateToHome
   │      └── still false
   │             ├── silent      → do nothing (the user didn't ask)
   │             └── manual      → isNotVerified = true  → the 02.7 red box
   │
   └── FAILURE
          ├── SessionExpired or UserDisabled (account deleted, disabled, or signed out elsewhere)
          │      → ShowToast + sign out and leave (this screen can't recover)
          └── anything else (no internet, ...)
                 ├── silent → do nothing (a network blip isn't worth a red toast)
                 └── manual → ShowToast(the failure's message)
   │
   ▼
isChecking = false
```

Why **silent**? `ON_RESUME` fires often (switching apps, locking the phone). The user didn't press anything, so errors and the 02.7 box would be annoying. Silent checks only act when the email is **verified**, or when the account is **deleted or disabled**.

#### C. Resend the email

```text
ResendClicked
   ├─ !canResend (cooling down, or already sending)  → return
   ├─ isResending = true, isNotVerified = false      (back from 02.7 to 02.6: a new link is coming)
   ▼
SendEmailVerificationUseCase(NoParams)
   → reads the app language, then authRepository.sendEmailVerification(language)
   ├── SUCCESS → success toast ("resent") + start 60 s cooldown
   └── FAILURE → ShowToast(message)
                 └── if RateLimited → still start the cooldown (or the next tap fails the same way)
   ▼
isResending = false
```

The **cooldown** is a loop in a coroutine: it sets `resendCooldownSeconds = 60`, waits 1 second, sets 59, and so on to 0. Starting a new one cancels the old one.

#### D. Back or "Change" (leave the screen)

```text
BackClicked / ChangeEmailClicked
   ├─ already signing out → return
   ├─ isSigningOut = true, cancel any running check
   ▼
SignOutUseCase()    (Firebase signOut + clear the Remember Me setting)
   ▼
effect NavigateToAuthOptions   (Back)
effect NavigateToSignUp        ("Change": the only way to fix a typo in the email is to sign up again)
```

**Why sign out?** The user is technically signed in with an unverified account. If they just went back and stayed signed in, the next app start would read that saved session and drop them on this verify screen again.

#### E. Open the email app

```text
OpenEmailAppClicked → effect OpenEmailApp
   Screen: context.openEmailApp()
       ├── worked → the mail app opens
       └── returns false (no mail app) → Screen sends intent EmailAppUnavailable
                                          → ViewModel shows an error toast
```

It goes through the screen because opening another app needs a `Context`, and a ViewModel shouldn't hold one.

#### All 6 effects: who does what

| Effect | Meaning | The screen does |
|---|---|---|
| `NavigateToHome` | Verified (existing account) | `onNavigateToHome()` |
| `NavigateToAllSet(firstName)` | Verified (new account) | `onNavigateToAllSet(firstName)` |
| `NavigateToAuthOptions` | Left with Back | `onNavigateToAuthOptions()` |
| `NavigateToSignUp` | "Change" tapped | `onNavigateToSignUp()` |
| `OpenEmailApp` | Open the mail app | `context.openEmailApp()` |
| `ShowToast(message)` | Show a message | `toastState.show(...)` |

#### All the situations

| Situation | Result |
|---|---|
| User clicks the link, returns to the app | Silent check on resume finds it verified → navigates automatically |
| Taps "I've verified" but didn't click the link | 02.7 red box ("isn't verified yet") |
| Taps "I've verified", no internet | Toast with the failure message |
| Returns to the app with no internet | Nothing visible (silent) |
| Account deleted or disabled | Toast, then signed out, then back to Auth options |
| Resend during the 60 s cooldown | Ignored (`canResend` is false) |
| Resend, Firebase rate limits | Toast, and the cooldown starts anyway |
| Resend works | Success toast, 60 s cooldown |
| No mail app installed | Error toast |
| Back tapped twice | Second tap ignored (`isSigningOut`) |
| Check clicked while one is running | Ignored (`checkJob.isActive`) |

### 8.2 The same flow as a story, and its 13 tests

> **Question:** Can you explain the version in the build guide, with its tests?
>
> **In the guide:** [Step F1](04_build_guide_tdd.md#step-f1--emailverificationviewmodel)

#### The story of Amira

```text
1. Amira signs up
   → navigation opens this screen with: email = "amira@…", emailJustSent = true

2. The ViewModel starts (init)
   → email shown = getCurrentUser()?.email, or the route's email as a fallback
   → emailJustSent is true → start the 60 s cooldown on "Resend"
   → the screen is resumed → ScreenResumed → SILENT check → not verified yet → nothing happens

3. She taps "Open email app"
   → effect OpenEmailApp → the screen opens her mail app

4. She clicks the link in the email, then switches back to Dukkan
   → the screen resumes → ScreenResumed → silent check
   → CheckEmailVerificationUseCase → reload() asks the server for the fresh user
   → isEmailVerified = true
   → emailJustSent is true → effect NavigateToAllSet("Amira")    ✅ no tap needed
```

If she had tapped **"I've verified"** before clicking the link, step 4 would be a manual check. She'd get the red box (02.7) because she isn't verified yet.

#### The 2 kinds of check

| | Silent check | Manual check |
|---|---|---|
| Triggered by | `ScreenResumed` (every return to the app) | `CheckClicked` ("I've verified") |
| Spinner | No | Yes (`isChecking`) |
| Verified | Navigates | Navigates |
| Not verified | **Nothing** | Red box (`isNotVerified = true`) |
| Failure | **Nothing** (a network blip isn't worth a toast) | Toast |
| Account deleted or disabled | Toast, then sign out and leave | Same |

Navigation goes to **All set** if `emailJustSent` is true (new account) and to **Home** if it's false (an old account that logged in).

#### All the cases: the 13 tests

**Start (4 tests)**

| Test | What it proves |
|---|---|
| Shows the email of the signed-in user | `email` comes from `getCurrentUser()` first |
| Falls back to the route email | No user means it uses the route's `"route@example.com"` |
| Fresh sign-up starts the 60 s cooldown | `resendCooldownSeconds = 60` and `canResend = false` |
| Cooldown reaches zero | After 60 s, it's `0` and `canResend = true` |

**Checking (6 tests)**

| Test | Scenario | Result |
|---|---|---|
| Verified after sign-up | `ScreenResumed`, `emailJustSent = true` | Effect `NavigateToAllSet("Amira")` |
| Verified from login | `ScreenResumed`, `emailJustSent = false` | Effect `NavigateToHome` |
| Not verified, silent | `ScreenResumed` | `isNotVerified` stays false, `expectNoEvents()` |
| Not verified, manual | `CheckClicked` | `isNotVerified = true`, `isChecking = false` |
| Offline, manual | Failure `NoConnection` | Effect `ShowToast(...)` |
| Account deleted or disabled | Failure `SessionExpired` | Toast, then `NavigateToAuthOptions`, and `signOut()` called once |

**Resend and leave (3 tests)**

| Test | Scenario | Result |
|---|---|---|
| Resend works | `Success` | Success toast, and `resendCooldownSeconds = 60` |
| Rate-limited resend | Failure `RateLimited` | Error toast, and **the cooldown starts anyway** |
| "Change" | `ChangeEmailClicked` | `signOut()` once, then effect `NavigateToSignUp` |

#### The guards, and why each exists

| Guard | Prevents |
|---|---|
| `checkJob?.isActive == true` | Two checks at once (a resume during a manual check) |
| `currentState.isSigningOut` | A check starting while the user is leaving |
| `canResend` (`!isResending && cooldown == 0`) | Spamming the resend button and hitting Firebase's limit |
| `isSigningOut` in `signOutAndLeave` | Back tapped twice |

#### The test tricks, in simple words

| Trick | Why |
|---|---|
| `SavedStateHandle(mapOf("email" to …, "emailJustSent" to …))` | Builds by hand what navigation would give the ViewModel. It also explains why the guide uses `get(...)` instead of `toRoute()`, which needs Android's `Bundle` |
| `every { getCurrentUser() }` (not `coEvery`) | `GetCurrentUserUseCase` is a normal function, not `suspend` |
| `coEvery { signOut() } just Runs` | `signOut` returns nothing, so it just "runs" |
| `advanceUntilIdle()` | The cooldown uses `delay(1000)` 60 times. The test uses a **virtual clock**, so it runs 60 seconds in zero real time. This works because `MainDispatcherRule` and `runTest` share the same clock |
| Two `awaitItem()` in a row | The deleted-account case sends **two** effects, always in this order: toast, then navigation |
| `expectNoEvents()` | Proves the silent check shows nothing at all |

#### What the 13 tests don't cover

`BackClicked`, `OpenEmailAppClicked`, `EmailAppUnavailable`, `NotVerifiedDismissed`, the `UserDisabled` failure (only `SessionExpired` is tested), and a failed resend that isn't `RateLimited`. The tests cover the main paths, not every branch.

### 8.3 What is `emailJustSent` for?

> **Question:** What is `emailJustSent` used for?
>
> **In the guide:** [Step F1](04_build_guide_tdd.md#step-f1--emailverificationviewmodel)

`emailJustSent` answers one question: **"Did the app just send the verification email a second ago, or is this a returning user?"** It's a `Boolean` passed from the previous screen through navigation.

#### Where it comes from

| User arrives from | Value | Why |
|---|---|---|
| **Sign-up** (a brand-new account) | `true` (or `false`, see below) | The use case just sent the email |
| **Login** with an account that never verified | `false` | Nothing was sent just now |

From sign-up, it's `SignUpOutCome.verificationEmailSent`. If sending the email **failed** during sign-up, it's `false` even for a new account.

#### What it controls: 2 things

##### 1. The "Resend" cooldown

```kotlin
init { if (emailJustSent) startResendCooldown() }
```

| Value | Resend button |
|---|---|
| `true` | **Locked for 60 s** (60, 59, 58...). The email left a second ago, and sending again right away hits Firebase's rate limit. |
| `false` | **Free at once.** Nothing was sent, so the user may need to resend straight away. |

The second row matters most when the email **failed** during sign-up: the user must be able to tap "Resend" immediately.

##### 2. Where to go after verifying

```kotlin
if (emailJustSent) NavigateToAllSet(user.firstName)   // "You're all set, Amira!"
else               NavigateToHome
```

| Value | After verifying | Why |
|---|---|---|
| `true` | **All set screen** (welcome greeting) | It's a new account, so welcome her |
| `false` | **Home** | She's a returning user, so no welcome |

#### Two examples

**Amira signs up and the email is sent:**

```text
emailJustSent = true
→ Resend locked for 60 s
→ she clicks the link → "You're all set, Amira!" → then Home
```

**Karim signed up last week, never verified, and logs in today:**

```text
emailJustSent = false
→ Resend available now
→ he verifies → straight to Home (no welcome again)
```

#### One limit to know

`false` doesn't strictly mean "old account". It also covers a new account whose email failed to send. In that case the user gets Home and not All set after verifying, because the flag only says "was an email just sent", and not "is the account new". The guide's comment ("i.e. a brand-new account") treats the two as the same, which is true in almost every case.

### 8.4 Why `!silent` in `onUserReloaded`?

> **Question:** The `when` checks if the user is verified or not. Why do we also need `!silent`?
>
> **In the guide:** [Step F1](04_build_guide_tdd.md#step-f1--emailverificationviewmodel)

Think of a **mailbox**.

- **You go and check the mailbox yourself** (you tap a button). If it's empty, you expect to be told: "Nothing yet."
- **A little robot checks the mailbox for you in the background.** If it's empty, the robot should stay quiet. It shouldn't shout at you every time.

`silent` is that difference.

#### What `silent` means

| `silent` | Who started the check | If the email is NOT verified yet |
|---|---|---|
| `false` | The **user** tapped "I've verified" | Show the error: "Not verified yet" |
| `true` | The **app** checked by itself (`ScreenResumed`: the user comes back to the app) | Show **nothing** |

#### Reading the `when`

```kotlin
when {
    user.isEmailVerified -> ...go to the next screen
    !silent -> setState { copy(isNotVerified = true) }
}
```

- **Branch 1:** verified → always leave the screen. `silent` doesn't matter.
- **Branch 2:** not verified **and** `!silent` (= "the user asked for this check") → show the error.
- **Not verified and silent** → no branch matches, so **nothing happens**. That's on purpose.

(A `when` without `else` is fine here because it's used as a statement, so doing nothing is allowed.)

#### Why not always show the error?

Example:

```text
User opens the email app → taps the link → comes back to your app
        │
        ▼
App silently checks: "Is it verified now?"
        │
        ├─ yes → go to the next screen ✅
        └─ no  → stay quiet (the user never asked a question, so don't show "Not verified!")
```

If the app showed an error on every silent check, the user would see a red "Not verified" message they never asked for, for example right after opening the screen.

#### One sentence

`!silent` means "show the error only when the **user** pressed the button", and stay quiet when the **app** checked on its own.

> **One exception:** if the account was deleted or disabled, even a silent check shows a toast and leaves the screen (see `onCheckFailed`).

### 8.5 What does "signed out elsewhere" mean?

> **Question:** What does the comment "Account deleted/disabled or signed out elsewhere: this screen can't recover" mean?
>
> **In the guide:** [Step F1](04_build_guide_tdd.md#step-f1--emailverificationviewmodel)

Think of your account like a **house key** that Firebase gave your phone.

#### What "signed out elsewhere" means

The app on your phone holds a **login ticket** for your account. Firebase can cancel that ticket from the outside, without your phone doing anything.

Examples:

| What happened | Where |
|---|---|
| You deleted the account | In the Firebase console, or on another device |
| Someone (an admin) **disabled** the account | Firebase console |
| You changed your password, or signed out from all devices | Another phone or the website |

Your phone doesn't know yet. It still thinks "I'm logged in."

#### The flow on the verification screen

```text
User is on the "Check your email" screen
        │
        │  (meanwhile, account was deleted or disabled elsewhere)
        ▼
User taps "I've verified"
        │
        ▼
App asks Firebase: "reload this user"
        │
        ▼
Firebase answers: "That user doesn't exist / is disabled / ticket cancelled"
        │
        ▼
Use case returns a failure: UserDisabled / not signed in
```

#### Why "this screen can't recover"

This screen exists to check **one specific user**. If that user is gone:

- Tapping "Resend" again will fail.
- Tapping "I've verified" again will fail.
- Waiting will not fix it.

So retrying is useless. The only good thing to do is **leave the screen**: sign out and go back to the Welcome screen.

#### Compare with a normal error

| Error | Can the user retry on this screen? |
|---|---|
| No internet | ✅ Yes, try again later |
| Email not verified yet | ✅ Yes, verify then tap again |
| Too many requests (rate limit) | ✅ Yes, wait, then retry |
| **Account deleted / disabled / signed out elsewhere** | ❌ No, leave the screen |

#### One sentence

"Signed out elsewhere" means your login ticket was **cancelled from outside** (another device or the console), so this screen has no user left to verify and must send the person back to the Welcome screen.

### 8.6 Why set `resendCooldownSeconds = 0` after the loop?

> **Question:** In `startResendCooldown()`, why do we add `resendCooldownSeconds = 0` at the end?
>
> **In the guide:** [Step F1](04_build_guide_tdd.md#step-f1--emailverificationviewmodel)

Think of a **kitchen timer** that counts down from 60 to 1.

#### What the loop shows

```kotlin
for (seconds in 60 downTo 1) {
    setState { copy(resendCooldownSeconds = seconds) }   // show the number
    delay(1000)                                           // wait 1 second
}
```

The loop only shows the numbers **60, 59, 58 ... 2, 1**. It **never** shows 0, because `60 downTo 1` stops at 1.

#### What happens at the end without the last line

```text
seconds = 2  → screen shows "Resend in 2s"
seconds = 1  → screen shows "Resend in 1s"   → wait 1 second
loop finished ...
state still says resendCooldownSeconds = 1    ❌
```

The screen would be stuck on **"Resend in 1s"** forever, and the Resend button would stay locked.

#### With the last line

```kotlin
setState { copy(resendCooldownSeconds = 0) }
```

```text
seconds = 1  → "Resend in 1s" → wait 1 second
loop finished
resendCooldownSeconds = 0    ✅ → the button unlocks
```

#### Why 0 is the magic number

The state has this rule: `canResend = !isResending && resendCooldownSeconds == 0`. So:

| `resendCooldownSeconds` | What the user sees |
|---|---|
| `> 0` | Button **locked**, text "Resend in 12s" |
| `0` | Button **unlocked**, text "Resend email" |

So `0` means "the waiting is over, you can resend now."

#### One sentence

The loop counts **60 to 1** and stops. The extra `= 0` is the **"time's up" signal** that unlocks the Resend button.

---

## Part 9: Navigation arguments

### 9.1 How do I pass a value to another screen? What is `SavedStateHandle`?

> **Question:** How are arguments passed between screens, and what is `SavedStateHandle`?
>
> **In the guide:** [Step F1](04_build_guide_tdd.md#step-f1--emailverificationviewmodel)

#### The idea: a sticky note on the door

When you go from screen A to screen B, screen B sometimes needs a piece of information from A. A puts the information on a **sticky note**, and B reads the note when it opens.

```text
Screen A  ──(writes a note: email = "amira@…")──►  Screen B reads the note
```

#### Step 1: Define what the note contains

In `AppRoute.kt`, the route is a class, and its properties are the note's fields:

```kotlin
@Serializable
data class EmailVerificationScreen(val email: String = "", val emailJustSent: Boolean = false)
```

This says: "to open this screen, you can bring an `email` and an `emailJustSent`."

#### Step 2: Write the note when navigating

```kotlin
navController.navigate(AppRoute.EmailVerificationScreen("amira@example.com", true))
```

You create the route object **with the values inside**. Navigation now holds the note.

#### Step 3: Where does the note go?

Navigation puts it in a small bag that belongs to the new screen. That bag is the **`SavedStateHandle`**:

```text
SavedStateHandle  (a little bag for THIS screen)
  ├── email          = "amira@example.com"
  └── emailJustSent  = true
```

#### Step 4: Read the note in the ViewModel

Hilt gives the ViewModel its own bag automatically. You just ask for it in the constructor:

```kotlin
class EmailVerificationViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,          // ← the bag, given for free
) {
    val emailJustSent = savedStateHandle.get<Boolean>("emailJustSent")   // read one value
    // or, the type-safe way:
    // savedStateHandle.toRoute<AppRoute.EmailVerificationScreen>().emailJustSent
}
```

The ViewModel opens the bag and takes out what it needs.

#### The whole journey

```text
SignUp screen
   navigate(EmailVerificationScreen("amira@…", true))      ← write the note
        │
        ▼
   Navigation saves it in the new screen's SavedStateHandle
        │
        ▼
EmailVerification ViewModel
   savedStateHandle → email, emailJustSent                 ← read the note
```

#### Why a "saved state" bag and not a normal variable?

Android can **kill your app while it's in the background** to free memory, and then recreate it when the user returns. A normal variable is lost. The `SavedStateHandle` is **saved by Android and given back**, so the screen still knows its email.

| Event | Normal variable | `SavedStateHandle` |
|---|---|---|
| Screen rotates | Kept (the ViewModel survives) | Kept |
| Android kills the app in the background, then the user returns | **Lost** | **Restored** ✅ |

It's also why arguments should be **small** (an email, a flag, a name): Android has to save them each time.

#### You can also use the bag yourself

Besides the arguments from navigation, you can put your own values in it so they survive the same way:

```kotlin
savedStateHandle["searchText"] = "shoes"        // save
val text = savedStateHandle.get<String>("searchText")   // read later
```

Use it for small things the user typed that would be annoying to lose. Your sign-up form doesn't do this now: if Android kills the app while the user is filling the form, the fields are lost.

#### The two ways to read

| | Where | Example |
|---|---|---|
| **In the NavHost** | `entry.toRoute<AppRoute.AllSetScreen>()` then pass `firstName` to the screen as a normal parameter | `AllSetScreen` |
| **In the ViewModel** | `savedStateHandle` | `EmailVerificationViewModel` |

If the **screen just shows** the value, read it in the NavHost. If the **ViewModel needs** it to decide things, read it from the `SavedStateHandle`.

#### Rules to remember

1. The **route class** decides which values can be passed.
2. `navigate(Route(values))` **writes** them.
3. `SavedStateHandle` **holds** them, and survives the app being killed.
4. The ViewModel **reads** them.
5. Only pass **small, non-secret** values (never passwords or tokens).

### 9.2 How do I pass and read the params in our project?

> **Question:** Where are the params written when we navigate, and how does the next screen read them?

The project uses **type-safe navigation**: the route is a Kotlin class, and its properties are the parameters.

#### The idea

A route is a class, and its **properties are the arguments**:

```kotlin
@Serializable
data class EmailVerificationScreen(val email: String = "", val emailJustSent: Boolean = false) : AppRoute

@Serializable
data class AllSetScreen(val firstName: String) : AppRoute
```

Compare with a route that carries nothing (`data object LoginScreen`). A `data class` is used when there is data to pass. `@Serializable` is needed because Navigation converts the object to a small piece of data to carry it, and rebuilds the object on the other side.

#### Step 1: Pass the params (the sender)

You build the route object and give it to `navigate`. The screen doesn't know the NavHost exists. It only calls a lambda:

```kotlin
// SignUpScreen: just calls the callback
SignUpEffect.NavigateToEmailVerification -> onNavigateToEmailVerification(effect.email, effect.emailJustSent)
```

The NavHost turns that lambda into a real navigation, and this is where the params are put in:

```kotlin
// AppNavHost
onNavigateToEmailVerification = { email, emailJustSent ->
    navController.navigateAsRoot(AppRoute.EmailVerificationScreen(email, emailJustSent))
    //                                                            ^^^^^^^^^^^^^^^^^^^^^
    //                                    the params are the constructor arguments
}
```

```text
SignUpViewModel ──effect──► SignUpScreen ──lambda──► AppNavHost ──► navigate(EmailVerificationScreen("amira@…", true))
```

If the compiler lets you write `EmailVerificationScreen(email, emailJustSent)`, the types are right. You can't pass a number where a string is expected, and you can't forget a required value. That's the benefit over the older `"verify/$email/$flag"` strings.

#### Step 2: Receive the params (two ways)

The same arguments can be read in two places.

##### Way A: in the NavHost, then pass them down

This is what `AllSetScreen` does:

```kotlin
composable<AppRoute.AllSetScreen> { entry ->
    val route = entry.toRoute<AppRoute.AllSetScreen>()   // rebuild the object from the back stack entry
    AllSetScreen(
        firstName = route.firstName,                      // hand it to the screen as a normal parameter
        ...
    )
}
```

- `entry` is the back stack entry, the "record" of this screen.
- `toRoute<...>()` turns it back into an `AllSetScreen(firstName = "Amira")` object.
- The screen receives `firstName` as a plain function parameter, which is the simplest way for a screen that has **no ViewModel logic** for it.

##### Way B: in the ViewModel, through `SavedStateHandle`

This is what `EmailVerificationViewModel` does:

```kotlin
@HiltViewModel
class EmailVerificationViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,     // Hilt gives it the arguments of THIS screen
) ... {
    private val emailJustSent = savedStateHandle.get<Boolean>("emailJustSent") ?: false
}
```

Notice that the NavHost block for this screen has **no argument code at all**:

```kotlin
composable<AppRoute.EmailVerificationScreen> {
    EmailVerificationScreen(onNavigateToHome = ..., ...)   // nothing about email or emailJustSent
}
```

Navigation stores the arguments in the `SavedStateHandle`, and Hilt injects it into the ViewModel. So the ViewModel reads them itself, and the screen never carries them.

#### The full journey, in one picture

```text
SignUpViewModel
   effect NavigateToEmailVerification(email = "amira@…", emailJustSent = true)
        ▼
SignUpScreen         onNavigateToEmailVerification(email, emailJustSent)     (lambda)
        ▼
AppNavHost           navigate(AppRoute.EmailVerificationScreen("amira@…", true))
        │             Navigation saves email + emailJustSent in the back stack entry
        ▼
EmailVerificationViewModel
        savedStateHandle ──► get("email"), get("emailJustSent")
```

#### Which way to use

| | Way A (NavHost, then parameter) | Way B (`SavedStateHandle` in the ViewModel) |
|---|---|---|
| Used for | `AllSetScreen` (shows a greeting only) | `EmailVerificationViewModel` (logic depends on the values) |
| Pros | Simple, the screen is easy to preview and test | The ViewModel has the values from its first line, and it survives process death |
| Use when | The screen just **displays** the value | The ViewModel **needs** the value to decide things |

#### Things to know

- **Defaults:** `EmailVerificationScreen(val email: String = "", val emailJustSent: Boolean = false)` gives defaults, so you can write `EmailVerificationScreen()` with nothing. `AllSetScreen(val firstName: String)` has no default, so the value is **required**.
- **Keep params small:** pass ids and short values (a name, an email, a flag), not big objects. Read the rest from a repository on the other side. These values are written into navigation state, so they have size limits.
- **Don't pass secrets:** the values can end up in logs or saved state. Never put passwords or tokens in a route.
- **The testing catch** (explained in [Step F1](04_build_guide_tdd.md#step-f1--emailverificationviewmodel)): `toRoute()` needs Android's `Bundle`, which doesn't exist in a plain JVM unit test. That's why the ViewModel reads `savedStateHandle.get<Boolean>("emailJustSent")` instead. It's the same value, stored under the property's name. The price is that renaming the property in `AppRoute` without renaming the string key would break it silently, which is why the guide keeps both names next to a warning comment.
