# 01: Project Setup (Console, Gradle, CLI, Emulators)

**Changes:** `gradle/libs.versions.toml`, `app/build.gradle.kts`, new root folder `firebase/` (rules, indexes, functions).
**Already done by the auth feature:** Firebase BoM `34.19.0`, `firebase-auth`, `firebase-firestore`, `firebase-installations`, the `google-services` plugin, `google-services.json`.

---

## Why

- **One project, two Android apps.** The customer app and the team app share orders, so they share one Firestore database.
- **One region for everything.** Firestore, Functions and Storage in the same region keep latency low and avoid cross-region egress costs. Tunisia is closest to **`europe-west1` (Belgium)**. A Firestore location **cannot be changed later**, so choose carefully.
- **Rules, indexes and functions live in git.** You deploy them with the CLI, never by pasting in the console. That keeps them reviewed and reproducible.
- **Emulators first.** You can test rules, functions and triggers on your laptop for free, without touching real data.

---

## 1. Console steps

| Step | Where | What |
|---|---|---|
| 1 | Project settings → General | Project already exists (the auth feature uses it). Set the **public-facing name** to "Dukkan" (shown in emails) |
| 2 | Project settings → Your apps | Customer app `com.example.dukkanapp` is registered. Add the **SHA-1 and SHA-256** of your debug and release keys (needed for Google sign-in and Play Integrity). Get them with `./gradlew signingReport` |
| 3 | Same | **Later:** register the team app (e.g. `com.example.dukkanteam`). It gets its own `google-services.json` |
| 4 | Authentication → Sign-in method | Enable **Email/Password** (done), **Google**, **Facebook** (needs a Meta app id + secret; see open question in 00) |
| 5 | Firestore → Create database | **Production mode**, location **`europe-west1`** |
| 6 | Storage → Get started | Same location. Requires the **Blaze** plan for new buckets |
| 7 | Upgrade to **Blaze** (pay as you go) | Required by Cloud Functions and Storage. Set a **budget alert** (e.g. 10 USD) in Google Cloud Billing |
| 8 | App Check → Apps | Register the Android app with **Play Integrity**. Start in **monitor mode**, enforce once your metrics show real traffic is verified |
| 9 | Cloud Messaging | Nothing to enable. FCM v1 API is on by default for new projects |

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
```

Crashlytics also needs its Gradle plugin (`com.google.firebase.crashlytics`). Add it only when you enable Crashlytics.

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

```kotlin
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.initialize

override fun onCreate() {
    super.onCreate()
    Firebase.initialize(this)
    Firebase.appCheck.installAppCheckProviderFactory(
        if (BuildConfig.DEBUG) {
            com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory.getInstance()
        } else {
            PlayIntegrityAppCheckProviderFactory.getInstance()
        }
    )
}
```

> The `debug` class only exists in debug builds. If the release build fails to compile, move this `if` into two source sets (`src/debug/.../AppCheckInstaller.kt` and `src/release/.../AppCheckInstaller.kt`) that expose the same function. That is the clean fix, so do it as soon as you add a release build.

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

- [ ] SHA-1 and SHA-256 added for debug and release.
- [ ] Google and Facebook providers enabled.
- [ ] Firestore and Storage created in `europe-west1`.
- [ ] Blaze plan + budget alert.
- [ ] App Check registered (monitor mode).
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

The debug provider must **never** be in the release app, or anyone could get in. That is why the doc uses `debugImplementation`.

### "Monitor mode" first

At the start, Firebase only **watches** and counts good and bad requests, without blocking anything. When you see that almost all traffic is verified, you switch to **enforce** and Firebase starts blocking. If you enforce on day 1, a small mistake can block your real users.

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

The **CLI** manages Firebase from your PC, the **emulators** are a free local copy for testing, the **flag** lets you choose real or local, and **App Check with Play Integrity** makes sure only your real app can use your Firebase.
