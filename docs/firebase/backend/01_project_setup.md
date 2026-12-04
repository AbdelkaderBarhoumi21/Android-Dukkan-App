# 01: Project Setup (Console, Gradle, CLI, Emulators)

**Changes:** `gradle/libs.versions.toml`, `app/build.gradle.kts`, new root folder `firebase/` (rules, indexes, functions).
**Already done by the auth feature:** Firebase BoM `34.19.0`, `firebase-auth`, `firebase-firestore`, `firebase-installations`, the `google-services` plugin, `google-services.json`.

---

## Why

- **One project, two Android apps.** The customer app and the team app share orders, so they share one Firestore database.
- **One region for everything.** Firestore, Functions and Storage in the same region keep latency low and avoid cross-region egress costs. Tunisia is closest to **`europe-west1` (Belgium)**. A Firestore location **cannot be changed later**, so choose carefully. The cost of this choice for Storage: `europe-west1` has **no free tier** (step 6).
- **Rules, indexes and functions live in git.** You deploy them with the CLI, never by pasting in the console. That keeps them reviewed and reproducible.
- **Emulators first.** You can test rules, functions and triggers on your laptop for free, without touching real data.

---

## In simple words: setting up the project

Read this first. The numbered sections after it give the full detail.

**In one sentence:** this doc is the one-time setup: turn on the Firebase pieces in the console, add the libraries in Gradle, keep the server files in git, and test on your laptop with the emulators.

**An everyday comparison.** Setting up Firebase is like opening a new shop.

- First you rent the building and choose the city: the Firebase project and the region `europe-west1`. You can't move Firestore later.
- Then you sign the contracts: the **Blaze** plan and a budget alert.
- You hire a guard for the door: **App Check**. At first the guard only watches (monitor mode).
- You keep the shop's rule book in a folder (git), not on sticky notes (the console).
- Before opening day, you practise in a copy of the shop: the **emulators**.

**How the pieces connect:**

```text
1. Firebase console          2. Android project          3. Your laptop
   (website, once)              (Gradle)                    (Firebase CLI)
┌───────────────────┐      ┌───────────────────┐      ┌─────────────────────┐
│ SHA keys          │      │ libs.versions.toml│      │ firebase/ folder    │
│ Sign-in methods   │      │ build.gradle.kts  │      │ rules, indexes,     │
│ Firestore + region│ ───► │ App Check factory │ ───► │ functions (in git)  │
│ Storage + Blaze   │      │ (debug / release) │      │ emulators:start     │
│ App Check monitor │      └───────────────────┘      └──────────┬──────────┘
└───────────────────┘                                            │
                                                                 ▼
                                      firebase deploy ──► the real project
```

**The steps, until Amira can sign in on a test build:**

1. In the console, set the public name "Dukkan". Add the SHA-1 and SHA-256 of your debug and release keys (`./gradlew signingReport`). Google sign-in needs them.
2. In Authentication, turn on Email/Password, Google and Facebook.
3. Create Firestore in **production mode**, in `europe-west1`. This choice is forever.
4. Create Storage in the same region. Upgrade to Blaze and set a budget alert (e.g. 10 USD). Storage and Functions don't work without Blaze.
5. Register the app in App Check with Play Integrity, in **monitor mode** only. Don't enforce yet (§ 1.1).
6. In Gradle, add the Storage, Messaging, Functions and App Check libraries. The debug App Check provider goes in `debugImplementation` only.
7. Run `firebase init`, keep the files in `firebase/`, and commit them. Rules, indexes and functions now live in git.
8. Run `firebase emulators:start`. Set `USE_FIREBASE_EMULATORS` to `true` in your debug build, and sign in as Amira against the Auth emulator. No real data is touched.
9. When it works, send the change to the real project with `firebase deploy --only ...` (rules, indexes, functions or storage).

**Key words:**

| Word | Simple meaning |
|---|---|
| Console | The Firebase website, where you click to configure the project |
| Region (`europe-west1`) | The data center location (Belgium). Firestore's region can't be changed later |
| Blaze | The pay-as-you-go plan. Functions and Storage need it |
| SHA-1 / SHA-256 | Fingerprints of the key that signs your APK |
| App Check | The Firebase feature that checks a request comes from your real app (with Play Integrity) |
| Emulators | A fake Firebase on your laptop. Free, for testing |
| Firebase CLI | The terminal tool (`firebase ...`) to set up, test and deploy |

**What to remember:**

- One project and one region (`europe-west1`) for Firestore, Functions and Storage.
- Rules, indexes and functions are files in git. Deploy them with the CLI, never by pasting in the console.
- App Check: monitor first. Don't enforce before you decide about installs from outside Google Play.
- The debug App Check provider must never be in a release build (two source sets, § 2.3).
- Test on the emulators first. The API key is not a secret: rules and App Check protect the data.

The details are in § 1 to § 5 below. A simple explanation of Play Integrity is at the end of this file.

---

## 1. Console steps

| Step | Where | What |
|---|---|---|
| 1 | Project settings → General | Project already exists (the auth feature uses it). Set the **public-facing name** to "Dukkan" (shown in emails) |
| 2 | Project settings → Your apps | Customer app `com.example.dukkanapp` is registered. Add the **SHA-1 and SHA-256** of your debug and release keys (needed for Google sign-in and App Check). Get them with `./gradlew signingReport`. **When you publish on Google Play** with Play App Signing, Google re-signs the APK: also add the **Play App Signing key's** SHA-1 and SHA-256 (Play Console → App integrity → App signing). Play installs carry that key, not yours. See § 1.1 |
| 3 | Same | **Later:** register the team app (e.g. `com.example.dukkanteam`). It gets its own `google-services.json` |
| 4 | Authentication → Sign-in method | Enable **Email/Password** (done), **Google**, **Facebook** (needs a Meta app id + secret; see open question in 00) |
| 5 | Firestore → Create database | **Production mode**, location **`europe-west1`** |
| 6 | Storage → Get started | Same location (`europe-west1`). Since **3 February 2026**, Cloud Storage needs the **Blaze** plan for **every** bucket, including the default one. On Spark, every upload and download fails (402 or 403). **Cost:** the free tier of Cloud Storage exists only in `us-central1`, `us-east1` and `us-west1`. `europe-west1` has none, so we pay from the first byte. We keep `europe-west1` on purpose: photos stay close to Tunisian users and in the same region as Firestore. Small apps pay very little, but know it. Details: [services 06 § 3](../services/06_cloud_storage.md#3-plans-and-buckets-today) |
| 7 | Upgrade to **Blaze** (pay as you go) | Required by Cloud Functions and Storage. Set a **budget alert** (e.g. 10 USD) in Google Cloud Billing |
| 8 | App Check → Apps | Register the Android app with **Play Integrity**. Set the token TTL and link the Play Integrity API (§ 1.1). Start in **monitor mode**. **Do not enforce** until you have decided what happens to installs that don't come from Google Play (§ 1.1) |
| 9 | Cloud Messaging | Nothing to enable. FCM v1 API is on by default for new projects |

### 1.1 App Check and Play Integrity: what a release build needs

**The trap.** The default Play Integrity settings in App Check require `PLAY_RECOGNIZED`: Google Play must recognize the installed APK. So a release build gets an App Check token with the defaults **only when the customer installed it from Google Play**.

| Install | Token with the default settings? |
|---|---|
| From **Google Play** | ✓ |
| **Shared APK** (WhatsApp, link), or a release build you install yourself | ✗ Play doesn't recognize this copy |
| **Samsung Galaxy Store, Xiaomi GetApps, Amazon Appstore**, OPPO, vivo | ✗ Same reason |
| Phones **without Google Play services** (new Huawei, Amazon Fire) | ✗ With **every** Play Integrity setting, not only the defaults |

In monitor mode, ✗ only counts as "Invalid" in the metrics. Once you enforce, ✗ means **blocked**. Dukkan plans a direct APK and several stores ([auth 01 Part B](../auth/01_console_setup.md#part-b-debug-vs-release-keys-sharing-an-apk-other-stores-do-this-later)), so this matters.

**What to set before a release:**

| What | Where | Detail |
|---|---|---|
| SHA-256 of every key that signs an installed APK | Project settings → Your apps | Google Play installs: the **Play App Signing** key's SHA-256 (Play Console → App integrity → App signing → "App signing key certificate"). The upload key alone is **not** enough. Direct APK and other stores: your release key's SHA-256, or the store's key if it re-signs |
| Play Integrity API | **On Google Play:** Play Console → your app → *Protected with Play* (older menus: *Release → App integrity*) → Play Integrity API → **Link Cloud project** → choose `dukkan-app-cc6ef`. You must be an **Owner** of the Cloud project yourself. **Before Play:** Google Cloud console → APIs & Services → enable **Play Integrity API** in the same project | The link is needed for a quota increase |
| Verdict settings | App Check → Apps → your app → Play Integrity settings | Choose by distribution channel (table below) |
| Token TTL | App Check → Apps → your app | Default **1 hour**, from 30 minutes to 7 days. The SDK refreshes at about half the TTL. A few hours is a reasonable start for us (quota) |
| Quota | Google Cloud console → APIs → Play Integrity API | **10,000 requests per day** (standard quota) per Cloud project. Every token refresh is one request. With the 1-hour default, a few thousand daily active phones fill it. Over quota: `TOO_MANY_REQUESTS`, no token. An increase is possible only when the app is on Google Play **and** the Cloud project is linked in the Play Console |

Firebase's recommended verdict settings:

| Your distribution | `PLAY_RECOGNIZED` | `LICENSED` | Minimum device integrity |
|---|---|---|---|
| Only on Google Play | Required | Required | Don't explicitly check |
| Only **outside** Google Play | Not required | Not required | Device integrity |
| On Google Play **and** outside (this is the default) | Required | Not required | Don't explicitly check |

Even the third row blocks installs from other stores and shared APKs.

**Decision first, enforcement later.** The options for non-Play installs (relax the app-integrity check, support Google Play only, another provider for phones without Google Play, or don't enforce some products) are in [services 04 § 11](../services/04_app_check_play_integrity.md#11-installs-outside-google-play-and-phones-without-google-play). **Don't enforce any product until that decision is made** and you have tested one install from each channel. Then follow the rollout plan in [services 04 § 9.4](../services/04_app_check_play_integrity.md#94-a-safe-rollout-plan-for-dukkan). Background: [services 04 § 5](../services/04_app_check_play_integrity.md#5-play-integrity-in-simple-words) (verdicts and quota) and [§ 7](../services/04_app_check_play_integrity.md#7-linking-firebase-google-cloud-and-google-play) (linking, which SHA-256).

---

## 2. Gradle

### 2.1 `gradle/libs.versions.toml`

Add to `[libraries]` under `# Firebase` (the BoM picks the versions):

```toml
firebase-storage = { group = "com.google.firebase", name = "firebase-storage" }
firebase-messaging = { group = "com.google.firebase", name = "firebase-messaging" }
firebase-functions = { group = "com.google.firebase", name = "firebase-functions" }
firebase-appcheck-playintegrity = { group = "com.google.firebase", name = "firebase-appcheck-playintegrity" }
firebase-appcheck-debug = { group = "com.google.firebase", name = "firebase-appcheck-debug" }
```

Optional (add when you need them):

```toml
firebase-crashlytics = { group = "com.google.firebase", name = "firebase-crashlytics" }
firebase-analytics = { group = "com.google.firebase", name = "firebase-analytics" }
firebase-config = { group = "com.google.firebase", name = "firebase-config" }
firebase-perf = { group = "com.google.firebase", name = "firebase-perf" }
```

Crashlytics also needs its Gradle plugin (`com.google.firebase.crashlytics`). Add it only when you enable Crashlytics.

Analytics also needs a **GA4 property linked** in the console ([services 09 § 1.1](../services/09_analytics.md#11-firebase-project-ga4-property-data-stream)). Performance Monitoring needs its Gradle plugin (`com.google.firebase.firebase-perf`, **2.0.2 or later** with AGP 9) only for automatic network traces ([services 10 § 2](../services/10_performance_monitoring.md#2-setup-and-the-agp-9-question)).

### 2.2 `app/build.gradle.kts`

```kotlin
    // Firebase
    implementation(platform(libs.firebase.boom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.installations)
    implementation(libs.firebase.storage)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.functions)
    implementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)
```

**Why `debugImplementation` for the debug provider:** the debug App Check provider prints a token you register in the console, so emulators and your phone can call protected APIs during development. It must never ship in a release build.

### 2.3 App Check install (in `DukkanApplication.onCreate`)

**Don't** write `if (BuildConfig.DEBUG) DebugAppCheckProviderFactory… else …` in `src/main`. The debug factory comes from `firebase-appcheck-debug`, a `debugImplementation` dependency. When Gradle compiles the **release** variant, that class doesn't exist, so the release build **always fails** ("Unresolved reference: DebugAppCheckProviderFactory").

Instead, write one small function with the **same name** in two **source sets**. Gradle compiles only the folder of the variant you build.

```kotlin
// app/src/debug/java/com/example/dukkanapp/core/appcheck/AppCheckFactory.kt
package com.example.dukkanapp.core.appcheck

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

fun appCheckProviderFactory(): AppCheckProviderFactory =
    DebugAppCheckProviderFactory.getInstance()
```

```kotlin
// app/src/release/java/com/example/dukkanapp/core/appcheck/AppCheckFactory.kt
package com.example.dukkanapp.core.appcheck

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

fun appCheckProviderFactory(): AppCheckProviderFactory =
    PlayIntegrityAppCheckProviderFactory.getInstance()
```

```kotlin
// app/src/main/java/com/example/dukkanapp/DukkanApplication.kt
import com.example.dukkanapp.core.appcheck.appCheckProviderFactory
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck

override fun onCreate() {
    super.onCreate()
    Firebase.appCheck.installAppCheckProviderFactory(appCheckProviderFactory())
}
```

| Part | Why |
|---|---|
| `src/debug/` and `src/release/` | The release APK can't contain the debug factory, not even by mistake |
| Same package, same function name | `DukkanApplication` (in `src/main`) calls `appCheckProviderFactory()` and doesn't know which one it gets |
| Returns the interface `AppCheckProviderFactory` | `src/main` depends on the abstraction, not on a concrete provider |
| Right after `super.onCreate()` | The provider must be installed **before the first Firebase request**. Requests sent earlier go without a token |
| No `Firebase.initialize(this)` | The official snippet has it, but `FirebaseInitProvider` already created the default `FirebaseApp` before `onCreate` ([services 01 § 4](../services/01_firebase_core.md#4-how-firebase-starts-firebaseapp)). The line would only return the existing app. Harmless, but not needed |

If you add another build type later (e.g. `staging`), give it its own copy of `AppCheckFactory.kt`, or that variant won't compile.

The debug provider prints a secret in Logcat that you must register in the console: [services 04 § 8](../services/04_app_check_play_integrity.md#8-the-debug-provider). More detail on this install: [services 04 § 4](../services/04_app_check_play_integrity.md#4-installing-the-provider). What the console needs before a release build works: § 1.1.

---

## 3. Firebase CLI and folder layout

Install once: `npm install -g firebase-tools`, then `firebase login`.

From the repo root:

```bash
firebase init firestore functions storage emulators
```

Choices: TypeScript, ESLint yes, install dependencies yes. Emulators: Auth, Functions, Firestore, Storage, Pub/Sub (for scheduled functions).

Resulting layout (commit all of it except `node_modules` and `lib`):

```
Android-Dukkan-App/
├── app/                         # customer Android app
├── firebase/                    # ← move generated files here to keep the root clean
│   ├── firebase.json
│   ├── .firebaserc              # project alias: default → your project id
│   ├── firestore.rules          # 07_security_rules.md
│   ├── firestore.indexes.json   # 08_queries_and_indexes.md
│   ├── storage.rules            # 11_storage.md
│   ├── functions/
│   │   ├── package.json
│   │   ├── tsconfig.json
│   │   └── src/                 # 09_cloud_functions.md
│   └── tests/                   # rules unit tests (07)
└── docs/firebase/               # these docs
```

### `firebase/firebase.json`

```json
{
  "firestore": {
    "rules": "firestore.rules",
    "indexes": "firestore.indexes.json"
  },
  "storage": {
    "rules": "storage.rules"
  },
  "functions": [
    {
      "source": "functions",
      "codebase": "default",
      "predeploy": ["npm --prefix \"$RESOURCE_DIR\" run build"]
    }
  ],
  "emulators": {
    "auth": { "port": 9099 },
    "functions": { "port": 5001 },
    "firestore": { "port": 8080 },
    "storage": { "port": 9199 },
    "pubsub": { "port": 8085 },
    "ui": { "enabled": true, "port": 4000 },
    "singleProjectMode": true
  }
}
```

### Commands you will use

| Command | When |
|---|---|
| `firebase emulators:start --import=./seed --export-on-exit` | Daily development. Keeps your test data between runs |
| `firebase deploy --only firestore:rules` | After editing rules |
| `firebase deploy --only firestore:indexes` | After editing indexes |
| `firebase deploy --only functions` | After editing functions |
| `firebase deploy --only storage` | After editing storage rules |

---

## 4. Point the Android app at the emulators (debug only)

```kotlin
// core/di/FirebaseModule.kt, inside the providers, debug builds only
private const val EMULATOR_HOST = "10.0.2.2" // the host machine as seen from the Android emulator

if (BuildConfig.USE_FIREBASE_EMULATORS) {
    auth.useEmulator(EMULATOR_HOST, 9099)
    firestore.useEmulator(EMULATOR_HOST, 8080)
    functions.useEmulator(EMULATOR_HOST, 5001)
    storage.useEmulator(EMULATOR_HOST, 9199)
}
```

Add the flag in `defaultConfig` / build types:

```kotlin
buildTypes {
    debug { buildConfigField("boolean", "USE_FIREBASE_EMULATORS", "false") } // flip to true when you test locally
    release { buildConfigField("boolean", "USE_FIREBASE_EMULATORS", "false") }
}
```

**Why a flag and not "always in debug":** you will often want to test a debug build against the real project (push notifications do not go through emulators).

`useEmulator` must be called **before the first use** of each instance, so do it inside the `@Provides` function. See [13_android_integration.md](13_android_integration.md).

On a physical phone, use your computer's LAN IP instead of `10.0.2.2`, and allow cleartext traffic for that IP in a **debug-only** network security config.

---

## 5. Notes

- **Firestore offline cache** is enabled by default on Android. Nothing to configure. Figma 12.4 relies on it.
- **Do not** create collections by hand in the console. Seed them with a script (`firebase/seed/` + the Admin SDK) so the emulator and production have the same shape.
- **API key in `google-services.json` is not a secret.** Security comes from rules + App Check, not from hiding the key.

---

## Check

- [ ] SHA-1 and SHA-256 added for debug and release (and for the Play App Signing key once on Google Play).
- [ ] Google and Facebook providers enabled.
- [ ] Firestore and Storage created in `europe-west1` (you know Storage has no free tier there).
- [ ] Blaze plan + budget alert.
- [ ] App Check registered (monitor mode), token TTL set, Play Integrity API linked (Play Console) or enabled (Cloud console).
- [ ] Decision taken for non-Play installs ([services 04 § 11](../services/04_app_check_play_integrity.md#11-installs-outside-google-play-and-phones-without-google-play)) **before** any enforcement.
- [ ] Release build compiles (`./gradlew assembleRelease`): the debug App Check factory is only in `src/debug`.
- [ ] New Gradle dependencies sync.
- [ ] `firebase emulators:start` shows the UI at `http://localhost:4000`.
- [ ] Debug build with `USE_FIREBASE_EMULATORS=true` signs in against the Auth emulator.

# Play Integrity, explained simply

## What it is

Your app talks to Firebase (Firestore, Storage, Functions). Firebase needs to know **who is calling**:

- ✅ your real Dukkan app, installed from the Play Store, or
- ❌ a hacker's script that copied your API key from `google-services.json`

**Play Integrity** is a Google service that answers that question. **App Check** is the Firebase feature that uses it.

### Example: a nightclub door

- **API key** = the club's address. Everyone knows it, so it is not a secret.
- **App Check + Play Integrity** = the guard at the door. Google checks the phone and the app, then gives it a **ticket** (token).
- **Firebase** only lets in requests that carry a valid ticket.



```
Real Dukkan app ──► Google: "Is this the real app on a real phone?"
                    Google: "Yes, here is a ticket 🎫"
Real Dukkan app ──► Firebase + 🎫 ──► ✅ allowed

Hacker script   ──► Firebase (no ticket) ──► ❌ blocked
```

### Why the doc has two providers

| Build                              | Provider           | Why                                                          |
| ---------------------------------- | ------------------ | ------------------------------------------------------------ |
| **Release** (Play Store)           | `PlayIntegrity...` | Real check by Google                                         |
| **Debug** (your laptop / emulator) | `DebugAppCheck...` | Play Integrity fails on emulators. The debug provider prints a token in Logcat. You paste it in the Firebase console, and Firebase trusts your test device |

The debug provider must **never** be in the release app, or anyone could get in. That is why the doc uses `debugImplementation`, and why the two providers live in two source sets (§ 2.3).

### Not every release install gets a ticket

With the **default** settings, the guard only accepts apps that **Google Play** knows. Google Play knows the copy a customer installed from Google Play. It does **not** know:

- a release APK you share by WhatsApp or a link,
- a copy from Samsung Galaxy Store, Xiaomi GetApps, Amazon Appstore, OPPO or vivo.

Those copies get **no ticket**. And a phone **without Google Play services** (new Huawei phones, Amazon Fire tablets) gets no ticket with **any** Play Integrity setting.

Example: Amira installs Dukkan from the Galaxy Store. In monitor mode, everything works, and the console counts her requests as "Invalid". If you enforce, she can't load the catalog.

So before you enforce, you must choose what to do for these customers: [services 04 § 11](../services/04_app_check_play_integrity.md#11-installs-outside-google-play-and-phones-without-google-play). The settings to check (SHA-256 of the Play App Signing key, Play Console link, 10,000 requests/day quota, token TTL, verdict settings) are in § 1.1.

### "Monitor mode" first

At the start, Firebase only **watches** and counts good and bad requests, without blocking anything. When you see that almost all traffic is verified, you switch to **enforce** and Firebase starts blocking. If you enforce on day 1, a small mistake can block your real users.

"Almost all traffic is verified" is not enough for Dukkan. First decide about installs from outside Google Play (above), and test one install from **each** channel. Rollout order: [services 04 § 9.4](../services/04_app_check_play_integrity.md#94-a-safe-rollout-plan-for-dukkan).

------

## Section 3: Firebase CLI and folders

**The CLI** is a terminal tool for managing Firebase from your PC instead of clicking in the website.



```bash
npm install -g firebase-tools   # install once
firebase login                  # connect it to your Google account
firebase init firestore functions storage emulators   # create the config files
```

**The folder `firebase/`** keeps all server-side files in git:

| File                     | What it holds (simple)                                       |
| ------------------------ | ------------------------------------------------------------ |
| `firebase.json`          | The main settings: where the files are and which ports the emulators use |
| `.firebaserc`            | Which Firebase project to use                                |
| `firestore.rules`        | Who can read and write which data (example: "a customer can only read their own orders") |
| `firestore.indexes.json` | Indexes so complex queries work (example: "orders by user, sorted by date") |
| `storage.rules`          | Who can upload and read images                               |
| `functions/`             | Your server code (example: "when an order is created, send a notification to the team") |

**Commands:**

- `firebase emulators:start ...` → runs a **fake Firebase on your laptop** for free testing
- `firebase deploy --only firestore:rules` → sends your rules to the **real** Firebase

Example: you change a rule in `firestore.rules`, test it on the emulator, commit it to git, then run `deploy`. You never edit rules in the website.

------

## Section 4: Point the app at the emulators

The emulators run on your PC. Your Android app has to be told: **"don't talk to the real Firebase, talk to my PC."**



```kotlin
if (BuildConfig.USE_FIREBASE_EMULATORS) {
    auth.useEmulator("10.0.2.2", 9099)
    firestore.useEmulator("10.0.2.2", 8080)
}
```

- **`10.0.2.2`** = a special address. Inside the Android emulator it means "my computer". (`localhost` would mean the emulator itself.)
- **9099, 8080...** = the ports from `firebase.json`. Each service has its own.
- **On a real phone:** use your PC's Wi-Fi IP instead, for example `192.168.1.15`.

**Why a flag (true/false) instead of "always use the emulator in debug"?** Sometimes you want a debug build to use the **real** Firebase, for example to test push notifications, which don't work with emulators. So you flip the flag yourself:

- `true` → fake local Firebase
- `false` → real Firebase

**"Call `useEmulator` before the first use":** you must set the address before the app makes its first Firebase call. Otherwise it is already connected to the real server and the call has no effect.

------

## Section 5: Notes

1. **Offline cache:** Firestore keeps a copy of the data on the phone. Example: the user opens their orders in the metro without internet, and the orders still show. It is on by default.
2. **Don't create data by hand in the console:** write a seed script that adds test products and categories. Then the emulator and production have the same structure, with no typos like `prodcuts` vs `products`.
3. **The API key is not a secret:** everyone who downloads your APK can see it, and that is fine. Real security comes from **rules** (who can do what) plus **App Check** (only your real app can call).

------

## In one sentence

The **CLI** manages Firebase from your PC, the **emulators** are a free local copy for testing, the **flag** lets you choose real or local, and **App Check with Play Integrity** makes sure only your real app can use your Firebase (with the default settings: only copies installed from Google Play, see § 1.1).
