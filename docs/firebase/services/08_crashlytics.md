# 08: Crashlytics

**You write no project code in this doc.** You learn what Crashlytics records (crashes, non-fatal exceptions, ANRs), what its Gradle plugin does at build time, how it starts without any code, **every method** we would call, when reports actually leave the phone, how R8 mapping files make stack traces readable, how consent works, and how Crashlytics would replace `LogCatErrorReporter` in our error pipeline.

Snippets use the BoM 34 style (no `-ktx` modules, see [01 § 3](01_firebase_core.md#3-the-bom-why-our-firebase-lines-have-no-version)):

```kotlin
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics          // Firebase.crashlytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.crashlytics.setCustomKeys        // setCustomKeys { key(...) }
import com.google.firebase.crashlytics.recordException      // recordException(e) { key(...) }
```

---

## Why

- When the app crashes on a user's phone, **you see nothing**. No Logcat, no stack trace, no bug report. Only a 1-star review. Crashlytics sends you the stack trace.
- Our error pipeline already decides which errors are **bugs**: `DefaultFailureMapper` calls `ErrorReporter.report()` for `AppFailure.Unknown` only. Today that goes to Logcat, which nobody reads in production. Crashlytics is where those reports should go.
- Done badly, Crashlytics becomes noise (every wrong password reported), leaks personal data (emails in logs), or shows unreadable stack traces (`a.b.c(Unknown Source)`) once R8 is on.

---

## Start here: the simple version

### A. A plane's black box

Think of the **flight recorder** in a plane.

| Black box | Crashlytics |
|---|---|
| Records the last minutes of the flight all the time | Keeps your last log lines and custom keys in memory/on disk while the app runs |
| After a crash, investigators open it | After a crash, the report is written on the phone. It is **sent at the next app start** |
| Thousands of flights, a few crashes | Thousands of sessions; crashes are grouped into **issues** |
| Investigators see "engine 2, at 10,000 m" | You see the stack trace, the device, the Android version, and your keys (`screen = checkout`) |

### B. What it records

| Kind | Simple meaning | Who records it |
|---|---|---|
| **Fatal crash** | An uncaught exception: the app closed | Crashlytics, automatically |
| **Non-fatal** | An exception you **caught** and chose to report | You: `recordException(e)` (our `ErrorReporter`) |
| **ANR** | "App Not Responding": the main thread was blocked about 5 s, Android showed "close app?" | Crashlytics, automatically (Android 11+ only) |

### C. The main objects, in one line each

| Object / thing | Simple meaning |
|---|---|
| `FirebaseCrashlytics` | The **one** recorder of the app. `Firebase.crashlytics` |
| The Gradle plugin `com.google.firebase.crashlytics` | Works at **build** time: gives each build an ID and uploads the R8 mapping file |
| Issue | A group of similar crashes (same place in the code) |
| Event | One occurrence of an issue, on one phone |
| Custom key | A value attached to the next reports (`screen = cart`) |
| Log | A short line attached to the next report ("placeOrder started") |
| User id | Who it happened to. **The Firebase uid only** |

### D. Which method for what

| You want to | Method |
|---|---|
| Report a caught bug | `recordException(throwable)` |
| Leave a trail of what happened before | `log("…")` |
| Say where/in what state the app was | `setCustomKey("screen", "checkout")` |
| Know which user was hit (for support) | `setUserId(uid)` |
| Turn collection on/off (consent) | `setCrashlyticsCollectionEnabled(true/false)` |
| Handle reports saved while collection was off | `checkForUnsentReports()`, `sendUnsentReports()`, `deleteUnsentReports()` |

### E. Report bugs, not users' mistakes

| Situation | Report? | Why |
|---|---|---|
| Wrong password | **No** | The user typed it. Not a bug |
| No internet | **No** | Normal life on a phone |
| Out of stock | **No** | A business answer |
| Firestore `FAILED_PRECONDITION` (missing index) | **Yes** | Our bug |
| A DTO mapper threw `ClassCastException` | **Yes** | App and server disagree on the data |

Our pipeline already does exactly this: **only `AppFailure.Unknown` is reported**.

### How it works, step by step: one unexpected error

```text
Amira opens "My orders" → the Firestore query needs an index we forgot to create
   ↓
FirebaseFirestoreException(FAILED_PRECONDITION)
   ↓  guardException (data source)
AppException.Firestore.FailedPrecondition
   ↓  guardFailure (repository) → DefaultFailureMapper.map(e)
AppFailure.Unknown  ──►  Amira sees "Something went wrong"
   ↓  Unknown = a bug → reporter.report(e)
ErrorReporter = CrashlyticsErrorReporter (§ 12.2)
   ↓
crashlytics.recordException(e)        + the last log lines and custom keys (screen = …)
   ↓  written on the phone's disk, NOT sent yet
next time the app starts → the report is sent in the background
   ↓
Firebase console → Crashlytics: grouped into an ISSUE with the stack trace, device, app version
```

1. Amira opens "My orders". The query needs a Firestore index that we forgot to create. Firestore throws `FAILED_PRECONDITION`. This is **our** bug, not her mistake.
2. The data source's `guardException` turns it into our own `AppException`. The original Firebase exception stays inside as its `cause`.
3. The repository calls `DefaultFailureMapper`. It decides: this is `AppFailure.Unknown`. Amira sees "Something went wrong".
4. Because it is `Unknown`, the mapper calls `ErrorReporter.report(e)`. Today that writes to Logcat. With the Crashlytics reporter (§ 12.2, a suggestion), it calls `recordException(e)`.
5. Crashlytics saves a **non-fatal** report on the phone, with the stack trace, the last log lines and the custom keys. Nothing is sent yet.
6. The **next time** the app starts, Crashlytics sends the report in the background (§ 6).
7. In the console, similar reports are grouped into one **issue**. You see how many users it hits, on which phones and versions, and the full "Caused by" chain.

A **crash** follows the same road from step 5: Crashlytics catches it by itself, saves it, and sends it at the next start.

### F. What to remember

1. Crashes are sent at the **next start** of the app, not at the moment of the crash.
2. It starts by itself. No init code.
3. The Gradle plugin is **required**. Without it the app crashes at start.
4. Report only `AppFailure.Unknown`.
5. `setUserId` takes the **uid**, never an email or a phone number.
6. Turn collection off in debug builds.

---

## 1. What Crashlytics does

### 1.1 Fatal crashes

When a Kotlin/Java exception is not caught, Android normally kills the app. Crashlytics installs itself as the **default uncaught exception handler** at start. On a crash it:

1. Writes the report (stack traces of all threads, device, OS, memory, your keys and logs) to a file on the phone.
2. Lets the app die as usual (it calls the previous handler).
3. At the **next app start**, sends the file to Firebase.

### 1.2 Non-fatal exceptions

An exception you caught, so the app kept running, but you want to know about it. You call `recordException(e)`. The report is written on a background thread, **batched**, and sent the **next time the app launches**. Only the **8 most recent** recorded exceptions of a session are kept: older ones are dropped. So reporting junk can push out a real bug.

### 1.3 ANRs

An ANR happens when the **main thread** is blocked for more than about 5 seconds (disk work on Main, a lock, a slow binder call). Crashlytics collects ANRs only on **Android 11 and higher** (it reads the system's exit reasons), and reports them **when the app next starts**. § 9 explains how to read them.

> Newer SDK versions also add memory events on API 37+ (out-of-memory "anomaly" triggers in `firebase-crashlytics` 20.1.0, BoM 34.16.0; heap dump uploads in 21.x, BoM 35). Our BoM 34.19.0 contains the first.

### 1.4 Issues, events, alerts

| Concept | Meaning |
|---|---|
| **Issue** | Crashlytics groups events with similar stack traces into one issue ("`NullPointerException` in `CartMapper.toDomain`"). You fix an issue, not an event |
| **Event** | One crash on one phone, with its full report |
| **Crash-free users / sessions** | % of users (sessions) without a fatal crash. The main health number |
| **Regressed issue** | An issue you closed that comes back in a new version |
| **Velocity alert** | An email/notification when one issue suddenly hits more than a threshold of users (set per app in Project settings → Alerts, as a % of users and a minimum number of users) |

---

## 2. Setup: plugin + library

Crashlytics needs **two** things, and both are required:

| Part | Where | What it does |
|---|---|---|
| Library `firebase-crashlytics` | `dependencies { }` | The code inside the APK: handler, reports, upload |
| Gradle plugin `com.google.firebase.crashlytics` | `plugins { }` | Build-time work: build ID, mapping file upload |

Suggested additions (not done yet), in the project's Gradle version catalog:

```toml
# gradle/libs.versions.toml
[versions]
crashlyticsPlugin = "3.0.8"          # the plugin is NOT in the BoM: it has its own version

[libraries]
firebase-crashlytics = { group = "com.google.firebase", name = "firebase-crashlytics" }   # version from the BoM

[plugins]
firebase-crashlytics = { id = "com.google.firebase.crashlytics", version.ref = "crashlyticsPlugin" }
```

```kotlin
// build.gradle.kts (root)
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.firebase.crashlytics) apply false
}

// app/build.gradle.kts
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
}

dependencies {
    implementation(platform(libs.firebase.boom))
    implementation(libs.firebase.crashlytics)
}
```

| Line | Why |
|---|---|
| `crashlyticsPlugin = "3.0.8"` | Gradle **plugins** are not covered by the BoM. 3.0.8 (Aug 2026) is the latest listed in the release notes at the time of writing |
| `apply false` in the root | Declares the plugin version once. Each module applies it |
| Applied **after** `com.android.application` | The plugin hooks into the Android build. It needs the Android plugin present |
| `firebase-crashlytics` without a version | The BoM 34.19.0 gives `firebase-crashlytics` 20.1.1 |

### 2.1 Compatibility with AGP 9

| Requirement (official) | Ours |
|---|---|
| Crashlytics plugin v3 needs Gradle 8.0+, AGP **8.1+**, google-services plugin **4.4.1+** | AGP 9.2.1, google-services 4.4.4 ✓ |

**What we could not confirm:** the Firebase docs and release notes don't state "AGP 9 supported" for the Crashlytics plugin (they do for the Performance and App Distribution plugins). Plugin v3 is built on AGP's new variant API, which AGP 9 keeps. A GitHub issue (firebase-android-sdk #7652) reported plugin 3.0.6 failing with AGP 9, and its author closed it as a classpath mistake on their side. So: use the newest 3.0.x, then **run a release build** to confirm. If Gradle sync fails with an error about `BaseExtension` or the old DSL, check for a newer plugin version first, and only then consider AGP's temporary `android.newDsl=false` opt-out.

### 2.2 What the plugin does at build time

| Task | When | Why it matters |
|---|---|---|
| Injects a **build ID** | Every build | A unique ID written into the app's resources. Each crash report carries it, so Firebase can find the matching mapping file |
| Uploads the **R8 mapping file** | Builds where R8 obfuscates (release, once `optimization` is enabled) | Lets Firebase turn `a.b.c()` back into `CartMapper.toDomain()` (§ 7). The build machine needs internet |
| Native symbols (only with the NDK library) | When enabled | Not for us (§ 11) |

### 2.3 What happens if the plugin is missing

The library checks for the build ID at start. Without the plugin there is none, and the app **crashes at launch** with:

```
java.lang.IllegalStateException: The Crashlytics build ID is missing. This occurs when the Crashlytics
Gradle plugin is missing from your app's build configuration. …
```

So "added the library, forgot the plugin" is found on the first run, not in production.

---

## 3. Initialization: no code

You write **nothing** in `DukkanApplication`. `FirebaseInitProvider` creates the default `FirebaseApp` before `Application.onCreate` ([01 § 10](01_firebase_core.md#10-firebaseinitprovider-simply)), and Crashlytics is registered to start **eagerly** with it: it installs the crash handler, starts a session, and sends any report left from the last run.

| Step | When |
|---|---|
| `FirebaseInitProvider` → `FirebaseApp` → Crashlytics starts | Before `Application.onCreate` |
| Previous run's reports are sent | In the background, right after start (if collection is enabled) |
| `Firebase.crashlytics` | Returns that same instance. Same as `FirebaseCrashlytics.getInstance()` |

To inject it like the other clients ([01 § 5.4](01_firebase_core.md#54-why-inject-them-with-hilt-instead-of-calling-firebaseauth-everywhere)), `FirebaseModule` would get one more provider:

```kotlin
@Provides
@Singleton
fun provideFirebaseCrashlytics(): FirebaseCrashlytics = Firebase.crashlytics
```

**Threads:** every method in § 5 is cheap and safe from the main thread. The heavy work (writing the report, uploading) runs on Crashlytics' own background threads. No method returns a `Task` except `checkForUnsentReports()`.

---

## 4. Collection, consent and privacy

### 4.1 What is collected

From Firebase's privacy page:

| Data | Notes |
|---|---|
| Crashlytics installation UUID, Firebase installation ID | Count how many users an issue affects |
| Stack traces | Includes **exception messages**: be careful what you put in them (§ 13) |
| Device and session info | OS version, model, RAM/disk, root flag, session id, timestamps |
| Your custom keys, logs, user id | What **you** add. Your responsibility |

**Retention:** 90 days, then deletion from live and backup systems starts.

### 4.2 GDPR and consent, in simple words

- **Personal data** = anything that can point to a person. A Firebase uid is "pseudonymous": not a name, but still personal data, because you can link it to the account.
- **You** (Dukkan) are the **controller** (you decide what is collected). Google is the **processor** (it stores it for you).
- Under GDPR (EU users) and similar laws (Tunisia has its own data protection law), you must **tell users** in the privacy policy, and in some cases **ask before** collecting. Whether crash reporting needs explicit consent depends on the law and on what you collect. Ask someone qualified for the final decision.
- Google Play's **Data safety** form must list crash logs / diagnostics if you collect them.

### 4.3 The switches

| Switch | Where | Effect |
|---|---|---|
| `firebase_crashlytics_collection_enabled` | `<meta-data>` in `AndroidManifest.xml` | `false` = no automatic sending from the **first** start. Reports are **kept on the phone** |
| `setCrashlyticsCollectionEnabled(true)` | Code | Turns sending on. **Saved**: stays on at next launches, overrides the manifest |
| `setCrashlyticsCollectionEnabled(false)` | Code | Turns it off from the **next** launch (not immediately) |
| `setCrashlyticsCollectionEnabled(null)` (the `Boolean?` overload) | Code | Removes the saved choice: the manifest value applies again |
| `isCrashlyticsCollectionEnabled()` | Code | Reads the current setting |

```xml
<!-- AndroidManifest.xml, inside <application> -->
<meta-data
    android:name="firebase_crashlytics_collection_enabled"
    android:value="${crashlyticsCollectionEnabled}" />
```

| Line | Why |
|---|---|
| `meta-data` | A key-value the SDK reads from the merged manifest at start ([01 § 11](01_firebase_core.md#11-the-role-of-androidmanifestxml-simply)) |
| `${crashlyticsCollectionEnabled}` | A **manifest placeholder**: Gradle replaces it per build type (§ 8) |

### 4.4 Opt-in flow (if you decide to ask first)

```
Manifest: collection = false
        ↓  first start: crashes are saved on the phone, not sent
Ask the user (onboarding or Settings)
        ├─ Yes → setCrashlyticsCollectionEnabled(true)   (saved for next launches)
        │        sendUnsentReports()                       (send what was saved)
        └─ No  → deleteUnsentReports()
```

| Method | Returns | Only works when |
|---|---|---|
| `checkForUnsentReports()` | `Task<Boolean>` (`await()` it): are there saved reports? | Collection is **disabled**. With automatic collection on, always `false` |
| `sendUnsentReports()` | `Unit` | Collection disabled. Otherwise does nothing |
| `deleteUnsentReports()` | `Unit` | Collection disabled. Otherwise does nothing |

The decision for Dukkan (to make before release):

| Option | Pro | Con |
|---|---|---|
| On by default, explained in the privacy policy, **opt-out** switch in Settings | Complete data, simple | Must be legally acceptable for your users |
| **Opt-in** (ask first) | Strongest privacy | You lose crashes from people who never answer; crash-free numbers become less accurate (Firebase says so) |

---

## 5. The API: every method

### 5.1 `recordException(throwable)`

```kotlin
crashlytics.recordException(throwable)

// with keys for this event only (Kotlin extension)
crashlytics.recordException(throwable) {
    key("layer", "repository")
}
```

| Detail | Value |
|---|---|
| What it does | Records a **non-fatal** event with the throwable's full stack trace and `cause` chain |
| When it's sent | Batched, sent at the **next app launch** |
| Per session | Only the **8 most recent** are kept |
| Per-event keys | Merged with the global keys (§ 5.3). Same name → the event's value wins |
| Grouping | By stack trace. Don't put changing values (ids, timestamps) in the **message**: use a key |
| Returns | `Unit`, never throws |

### 5.2 `log(message)`

```kotlin
crashlytics.log("checkout: placeOrder started")
```

- Adds a line to the **next** report (fatal, non-fatal or ANR), with a timestamp.
- Up to **64 kB** per session. When full, the **oldest** lines are dropped. Newlines are removed.
- Not printed in Logcat. It's only for reports.
- Use it as **breadcrumbs**: short, no personal data ("cart: 3 items" yes, "address: 12 rue …" no).

### 5.3 `setCustomKey` / `setCustomKeys`

```kotlin
crashlytics.setCustomKey("screen", "checkout")
crashlytics.setCustomKey("cart_lines", 3)

crashlytics.setCustomKeys {
    key("app_variant", "customer")
    key("build_type", BuildConfig.BUILD_TYPE)
}
```

| Detail | Value |
|---|---|
| Types | `String`, `Boolean`, `Int`, `Long`, `Float`, `Double` |
| Scope | Attached to **all later** reports of this run, until changed. Calling again with the same key replaces the value |
| Limit | **64** pairs. Extra keys are ignored. Keys and values longer than 1024 characters are cut |
| `setCustomKeys { }` | Sets many at once (less work than many single calls) |
| Persistence | Not kept across launches: set them again at each start |

In the console you can **filter** issues by key ("only `app_variant = team`").

### 5.4 `setUserId(identifier)`

```kotlin
crashlytics.setUserId(firebaseUser.uid)   // after sign-in, and at each start if already signed in
crashlytics.setUserId("")                 // after sign-out: a blank string clears it
```

| Detail | Value |
|---|---|
| What it does | Attaches the id to all later reports. You can search issues by user id in the console |
| Why | A customer writes to support "the app crashes when I pay": search their uid, see their exact crash |
| **What to pass** | The **Firebase uid** only. It means nothing outside our system |
| **Never** | Email, phone number, name. Everyone with console access would see them, and they directly identify the person |
| Clearing | A blank string. Clearing does **not** delete past reports (deleting needs Firebase support) |
| Length | Cut at 1024 characters |

### 5.5 Other methods

| Method | Use |
|---|---|
| `didCrashOnPreviousExecution()` | `true` if the last run crashed. Could show "Sorry about that" once. Not needed |
| `isCrashlyticsCollectionEnabled()` | Show the current state in a Settings switch |

---

## 6. When reports leave the phone

| Event | Written | Sent |
|---|---|---|
| Fatal crash | At the crash, to a file | **Next app start** (background) |
| Non-fatal (`recordException`) | Background thread, on disk | **Next app start** |
| ANR | Read from the system's exit reasons at the next start | **Next app start** |
| Collection disabled | On disk | Only after `setCrashlyticsCollectionEnabled(true)` / `sendUnsentReports()` |

So in testing: crash → **open the app again** → wait a few minutes → refresh the console. A user who crashes and never opens the app again sends nothing.

---

## 7. R8, obfuscation and mapping files

Today `optimization { enable = false }` in `app/build.gradle.kts`: release builds keep real class and method names, so stack traces are readable as they are. When you enable it:

```
Without mapping:                         With mapping (what the console shows):
java.lang.ClassCastException             java.lang.ClassCastException
  at a.b.c.d(SourceFile:3)                 at …checkout.data.mapper.PlaceOrderMapperKt.toPlaceOrderResult(PlaceOrderMapper.kt:42)
  at e.f.a(SourceFile:12)                  at …checkout.data.datasource.CheckoutRemoteDataSource.placeOrder(…)
```

| Fact | Detail |
|---|---|
| What R8 does | Shrinks (removes unused code), optimizes, and **renames** classes/methods to short names (`a`, `b`) |
| The mapping file | `app/build/outputs/mapping/release/mapping.txt`: "`a.b.c` = `PlaceOrderMapperKt`". **Different for every build** |
| Who uploads it | The Crashlytics plugin, automatically, during the release build |
| How a crash finds its mapping | Through the **build ID** (§ 2.2) |
| Line numbers | With R8 (AGP 4.2+) the docs say reports are readable without extra rules. `-keepattributes SourceFile,LineNumberTable` is only needed for ProGuard/DexGuard |
| Optional rule | `-keep public class * extends java.lang.Exception` keeps exception class names unrenamed |
| Turn the upload off | `mappingFileUploadEnabled = false` on a build type. Only useful for obfuscated builds you never ship. Debug builds don't run R8, so there is nothing to upload anyway |
| Custom key values | **Not** deobfuscated. `throwable::class.simpleName` set as a key shows `"a"` in release |

If a release crash shows obfuscated names: the build had no network during the upload, or the plugin was missing. Check the build output of that exact build. You can't fix it later without that build's mapping file.

---

## 8. Debug vs release

| | Debug | Release |
|---|---|---|
| Collection | **Off** | On (or after consent, § 4.4) |
| Why | Your test crashes, half-written code and emulator noise would mix with real users' issues, change the crash-free numbers and trigger alerts | Real data |
| Where you see errors | Logcat | Crashlytics console |

Best way: a manifest placeholder per build type, so it's off **from the first start** (the runtime switch only takes effect at the next launch):

```kotlin
// app/build.gradle.kts
android {
    buildTypes {
        debug {
            manifestPlaceholders["crashlyticsCollectionEnabled"] = false
        }
        release {
            manifestPlaceholders["crashlyticsCollectionEnabled"] = true
            optimization { enable = false }   // unchanged
        }
    }
}
```

| Line | Why |
|---|---|
| `manifestPlaceholders["…"] = false` | Replaces `${crashlyticsCollectionEnabled}` in the manifest (§ 4.3) for this build type |
| Both build types set it | A placeholder used in the manifest **must** have a value in every variant, or the manifest merge fails |

With collection off in debug, reports stay on the phone. That's harmless; `deleteUnsentReports()` removes them if you care.

### 8.1 How to test that it works

1. Build a variant **with collection on** (a release build signed with the debug key, or flip the debug placeholder to `true` for one test).
2. Turn on Crashlytics' own logs:
   ```bash
   adb shell setprop log.tag.FirebaseCrashlytics DEBUG
   adb logcat -s FirebaseCrashlytics
   ```
3. Crash on purpose, from a temporary debug button:
   ```kotlin
   throw RuntimeException("Test Crash")   // never commit this
   ```
4. **Open the app again.** In Logcat look for "Crashlytics report upload complete" (or a `204`).
5. Refresh the Crashlytics dashboard. It can take about 5 minutes. The very first crash also "activates" the dashboard.
6. To test a **non-fatal** through our pipeline: make a call that ends in `AppFailure.Unknown` (for example a callable with a wrong name → `NOT_FOUND`, see [07 § 9.3](07_cloud_functions.md#93-every-code)), then restart the app.
7. Reset: `adb shell setprop log.tag.FirebaseCrashlytics INFO`.

---

## 9. ANRs and how to read them

The report shows **all threads** at the moment of the ANR. Crashlytics adds tags to help:

| Tag | Meaning |
|---|---|
| **Triggered ANR** | The thread that was blocked too long (usually `main`). Not always the cause |
| **Root blocking** | The thread that blocked the triggered one. Start here |
| **IO Root blocking** | A root-blocking thread doing slow disk or network I/O |
| **Deadlocked** | Two threads each waiting for a lock the other holds |
| **Waiting for binder call** | Waiting on a system service (treat it like I/O) |
| **Unknown root cause** | The main thread looked idle: look for work that can keep it busy for 5 s |

Typical causes in an app like ours, and the fix:

| Cause | Fix |
|---|---|
| Reading DataStore/SharedPreferences with `runBlocking` at start | Read in a coroutine, show the splash until ready |
| Big JSON parsing or image decoding on Main | Move it to `Dispatchers.Default` / `IO` |
| A `synchronized` lock shared with a background thread | Avoid long work inside locks |

(Firebase calls themselves don't cause ANRs: they suspend, see [01 § 6.3](01_firebase_core.md#63-threads-no-dispatchersio-needed).)

---

## 10. Breadcrumbs from Analytics (briefly)

If the **Analytics** SDK is in the app ([09](09_analytics.md)), Crashlytics adds Analytics events (automatic `screen_view`, your own events) to the **Logs** tab of each crash, non-fatal and ANR. That gives "what the user did before the crash" for free. Dukkan has no Analytics yet, so until then our own `log()` lines are the breadcrumbs.

---

## 11. The NDK library: not needed

`firebase-crashlytics-ndk` catches crashes in **C/C++** code (signals like `SIGSEGV`) and uploads native symbols. Dukkan has no C/C++ code. Kotlin/Java crashes, including those from Compose and Firebase, are covered by the normal library. Add the NDK library only if you add native code or a native-heavy library that crashes natively.

---

## 12. How it fits our architecture

### 12.1 Today

```
data source   guardException { }        → throws AppException (Unexpected for anything unknown)
repository    failureMapper.guardFailure → DefaultFailureMapper.map(e)
                                              failure == AppFailure.Unknown ? → reporter.report(e)
ErrorModule   ErrorReporter ← LogCatErrorReporter      ("Swap the binding for Crashlytics later")
```

`ErrorReporter` is an interface in `core/error/reporter/`. Nothing outside `ErrorModule` knows which implementation is used. That is why the swap is one class plus one line.

### 12.2 A `CrashlyticsErrorReporter` (suggestion)

```kotlin
package com.example.dukkanapp.core.error.reporter

import android.util.Log
import com.example.dukkanapp.BuildConfig
import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/** Sends unexpected throwables (AppFailure.Unknown only) to Crashlytics as non-fatals. */
class CrashlyticsErrorReporter @Inject constructor(
    private val crashlytics: FirebaseCrashlytics,
) : ErrorReporter {

    override fun report(throwable: Throwable) {
        if (throwable is CancellationException) return          // never a bug
        if (BuildConfig.DEBUG) Log.e(TAG, "Unexpected failure", throwable)
        crashlytics.recordException(throwable)
    }

    private companion object {
        const val TAG = "Dukkan App"
    }
}
```

| Line | Why |
|---|---|
| `@Inject constructor(crashlytics)` | Gets the singleton from `FirebaseModule` (§ 3). Testable: no static call inside |
| `is CancellationException -> return` | `guardFailure` already rethrows it, so this "can't happen". The guard makes the reporter safe even if someone calls it from another place |
| `if (BuildConfig.DEBUG) Log.e(...)` | In debug, collection is off (§ 8), so you would see nothing. Logcat keeps working like today |
| `recordException(throwable)` | The throwable is the `AppException` (e.g. `Unexpected`, `Firestore.FailedPrecondition`) whose **`cause` is the original Firebase exception**. Crashlytics shows the whole "Caused by" chain |
| No custom key with the class name | It would be obfuscated after R8 (§ 7). The stack trace already contains the class |

And the binding in `core/di/ErrorModule.kt`:

```kotlin
@Binds
@Singleton
abstract fun bindErrorReporter(impl: CrashlyticsErrorReporter): ErrorReporter   // was LogCatErrorReporter
```

`DefaultFailureMapper` doesn't change at all. Its unit tests keep using a **fake** `ErrorReporter` that records calls ("wrong password → no report", "`Unexpected` → one report").

### 12.3 Why only `AppFailure.Unknown`

| Failure | Reported | Reason |
|---|---|---|
| `Auth.InvalidCredentials`, `Auth.WeakPassword`, … | No | The user's input. Thousands per day, all identical, nothing to fix |
| `Network.NoConnection`, `RateLimited`, `ServiceUnavailable` | No | Normal on phones. Would hide real issues |
| `Data.PermissionDenied`, `NotFound`, `Conflict` | No | Expected states the UI handles |
| `AppFailure.Feature` (out of stock, coupon expired) | No | Business answers |
| `AppFailure.Unknown` | **Yes** | A configuration error, a missing index, a contract mismatch, a crash in a mapper: something **we** must fix |

Reporting expected failures would bury the real bugs, and with only 8 non-fatals kept per session, real reports could be dropped.

### 12.4 The user id: set it in one place

Don't set it in the login ViewModel: you would miss the app restart with a saved session, the session expiring, and sign-out from another screen. Instead, one app-wide listener on the auth state (the same `AuthStateListener` as [02 § 2.4](02_authentication.md#24-listening-to-sign-in--sign-out)):

```kotlin
// core/crash/CrashlyticsUserSync.kt (suggestion)
@Singleton
class CrashlyticsUserSync @Inject constructor(
    private val auth: FirebaseAuth,
    private val crashlytics: FirebaseCrashlytics,
) {
    private val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        crashlytics.setUserId(firebaseAuth.currentUser?.uid ?: "")
    }

    fun start() = auth.addAuthStateListener(listener)
}
```

| Line | Why |
|---|---|
| `AuthStateListener` | Fires once at registration (covers "already signed in at start"), then on every sign-in and sign-out |
| `currentUser?.uid ?: ""` | Signed out → blank string → the id is cleared |
| `start()` | Called once from `DukkanApplication.onCreate` (inject the class there). It lives as long as the app, so it is never removed |

### 12.5 Custom keys worth having

| Key | Value | Set where |
|---|---|---|
| `app_variant` | `"customer"` or `"team"` | Once at start |
| `build_type` | `BuildConfig.BUILD_TYPE` | Once at start |
| `ui_language` | `"ar"`, `"fr"`, `"en"` (the language picked in the app, can differ from the phone's) | At start and when the user changes it |
| `screen` | The navigation **route pattern** (`"order/{orderId}"`), not the filled route | A `NavController` destination listener |
| `layout_direction` | `"rtl"` / `"ltr"` | At start (Arabic bugs are often RTL bugs) |

Use the route **pattern**: the filled route (`"order/DK-2048"`) is a changing value (bad for filtering) and could contain personal data.

---

## 13. Pitfalls

| Pitfall | What happens | Fix |
|---|---|---|
| Logging personal data (`log("email=$email")`, address in a key) | Everyone with console access sees it, kept 90 days | Log ids and states, never contact data |
| Personal data hidden in **exception messages** | Example: the Functions SDK's `IllegalArgumentException("Object cannot be encoded in JSON: $obj")` prints the object, which could contain an address or a note | Never put user data in your own messages. Watch messages of exceptions that print their input |
| `setUserId(email)` | Directly identifies the person | `setUserId(uid)` |
| Reporting `CancellationException` | Every screen closed during a request becomes an "issue" | Never report it (our guards rethrow it; the reporter ignores it) |
| **Double reporting**: a ViewModel catches and reports, and the mapper reports too | Every bug counted twice, two issues | Report only in `DefaultFailureMapper` |
| **Double reporting**: repository A calls repository B, gets an `AppResult.Failure(Unknown)` (already reported), turns it back into an exception, and A's `guardFailure` reports again | Same | Pass the `AppResult` up; don't rethrow a failure that was already mapped |
| Reporting inside a `Flow` that `retry()`s | One report per retry | Report once, after the last attempt |
| Collection on in debug | Test crashes mixed with users' | Manifest placeholder (§ 8) |
| Forgetting the plugin | App crashes at start (`build ID is missing`) | Add the plugin with the library |
| Enabling R8 and building offline | Mapping not uploaded, unreadable traces for that build | Build releases with network (or on CI) |
| Your own `Thread.setDefaultUncaughtExceptionHandler` | You can replace Crashlytics' handler: fatal crashes stop being reported | Keep the previous handler and call it |
| Testing and expecting the crash at once | Nothing in the console | Restart the app, wait a few minutes |

---

## Check

- [ ] I can explain fatal, non-fatal and ANR, and that all are sent at the **next app start**.
- [ ] I know the plugin and the library are both required, what the plugin does at build time, and the error when it's missing.
- [ ] I know the Crashlytics plugin is not in the BoM, and what is and isn't confirmed about AGP 9.
- [ ] I know Crashlytics starts by itself through `FirebaseInitProvider`.
- [ ] I can use `recordException`, `log`, `setCustomKey(s)`, `setUserId`, and I know their limits (8 non-fatals per session, 64 keys, 64 kB of logs).
- [ ] I know `setUserId` takes the uid, never an email or phone, and a blank string clears it.
- [ ] I know the manifest flag, `setCrashlyticsCollectionEnabled` (saved, takes effect next launch), and the three unsent-reports methods.
- [ ] I know why a mapping file is needed once R8 is enabled, and that it's different for every build.
- [ ] I know how to turn collection off in debug and how to test a crash.
- [ ] I can read an ANR report starting from the "Root blocking" thread.
- [ ] I can write `CrashlyticsErrorReporter` and swap it in `ErrorModule`.
- [ ] I can explain why only `AppFailure.Unknown` is reported, and how double reporting happens.
- [ ] I know where the user id is set and cleared (one auth-state listener).
