# 04: App Check and Play Integrity

**You write no project code in this doc.** You learn how App Check works inside: what the **instance** is, how a **token** is made and refreshed, what **Play Integrity** checks on the phone, what the server does with the token, **every error** you can meet, and what happens to customers who don't install Dukkan from Google Play.

What Dukkan does with it (console clicks, Gradle lines, the install code) is in [backend 01 § 1 step 8 and § 2.3](../backend/01_project_setup.md). This doc explains **why** those lines look the way they do.

Snippets use the BoM 34 style (no `-ktx` modules):

```kotlin
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck                 // Firebase.appCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import kotlinx.coroutines.tasks.await                        // Task<T>.await()
```

> Checked against firebase.google.com/docs/app-check and developer.android.com/google/play/integrity on 2026-12-04. Console menus and limits change: when this doc says "check the console", do it.

---

## Why

- The API key in `google-services.json` is **public** ([services 01 § 1](01_firebase_core.md#the-api-key-is-not-a-secret)). Anyone can copy it and call Firestore, Storage or your Cloud Functions from a script. Security rules check **who the user is**. They can't check **which program** sends the request.
- App Check adds that missing check: "this request comes from **our** signed APK, on a **real** phone".
- It is easy to turn on and **easy to break your own users with**. The usual mistakes: enforcing too early, forgetting the debug token, or forgetting that customers who install from Samsung Galaxy Store, Xiaomi GetApps or a shared APK **are not Google Play installs**.

---

## Start here: the simple version

Read this first. The sections after it give the full detail.

### A. The everyday picture: a stadium ticket

| Stadium | App Check |
|---|---|
| The stadium's address is printed everywhere | The API key is in every APK |
| A **ticket office** checks your ID before selling you a ticket | **Play Integrity** checks the app and the phone |
| The **ticket** has a date and expires | The **App Check token** lasts 1 hour by default |
| The **gate** scans the ticket | **Firestore, Storage, Functions** check the token |
| The gate only scans when the club says "start checking today" | **Enforcement** is a switch you turn on per product |
| A fan with a season ticket still needs a seat number | A valid token does **not** replace security rules or sign-in |

### B. Three questions, three different tools

| Question | Tool | Example |
|---|---|---|
| **Who** is the user? | Firebase Auth | `uid = "aB3x…"` |
| **What** may this user do? | Security rules (and Cloud Functions) | "A customer reads only their own orders" |
| **Which app** sent this request? | **App Check** | "The real Dukkan APK, on a real phone" |

You need all three. App Check alone lets any real Dukkan user do anything the rules allow. Rules alone let any script do anything a signed-in user can do.

### C. The path of one request

```
   YOUR PHONE                                   GOOGLE
 ┌──────────────────────┐   1. "is this real?"  ┌─────────────────────┐
 │ Dukkan app           │ ────────────────────► │ Play Integrity      │
 │  App Check SDK       │ ◄──────────────────── │ (Google Play on the │
 │                      │   2. signed verdict   │  phone + servers)   │
 │                      │                       └─────────────────────┘
 │                      │   3. verdict          ┌─────────────────────┐
 │                      │ ────────────────────► │ App Check server    │
 │  token (1 h) saved   │ ◄──────────────────── │ checks the verdict  │
 │                      │   4. App Check token  └─────────────────────┘
 │                      │
 │  Firestore SDK       │   5. request + token  ┌─────────────────────┐
 │                      │ ────────────────────► │ Firestore           │
 └──────────────────────┘                       │ token OK? rules OK? │
                                                └─────────────────────┘
```

Steps 1–4 happen **about once per hour per phone**, in the background. Step 5 happens on every request. You don't write any code for steps 1–5: the SDKs do it.

### D. Local or server?

| Call | Where it runs | Can fail? | Needs `await()`? |
|---|---|---|---|
| `Firebase.appCheck` | Phone (returns the instance) | No | No |
| `installAppCheckProviderFactory(...)` | Phone (stores the factory) | No (no network) | No |
| `setTokenAutoRefreshEnabled(...)` | Phone | No | No |
| `getAppCheckToken(false)` | Phone first (saved token), **server** if expired | **Yes** | **Yes** |
| `getAppCheckToken(true)` | **Server** (Play Integrity + App Check) | **Yes** | **Yes** |
| `getLimitedUseAppCheckToken()` | **Server**, every time | **Yes** | **Yes** |

In Dukkan you only call the first two. Firestore, Storage, Functions (and Auth, see § 3) get tokens by themselves.

### E. The two switches you must understand

| Mode | What the server does with a bad or missing token | When |
|---|---|---|
| **Monitor** (default after you register) | Accepts the request and **counts** it in the metrics | From the first release with the SDK |
| **Enforce** | **Rejects** the request | Only when the metrics show almost all real traffic is verified |

Enforcement is per product (Firestore, Storage, Auth…) in the console. For callable Cloud Functions it is a line in the function code (`enforceAppCheck: true`), see § 9.3.

### How it works, step by step: Amira's first catalog read

```text
Amira opens Dukkan
   ↓
DukkanApplication.onCreate(): installAppCheckProviderFactory(Play Integrity)   phone only, no network
   ↓                           (debug builds install the debug provider instead)
Firestore wants to read the catalog → asks App Check for a token
   ↓  a saved token is still valid? → use it and jump to "Firestore read"
Play Integrity checks the app and the phone (Google Play on the phone + Google's servers)
   ↓  signed verdict
App Check server checks the verdict
   ↓  App Check token (1 hour by default), saved on the phone
Firestore read sent with: App Check token + Amira's ID token
   ↓
Firestore server:
   MONITOR mode → accepts the request and counts it in the metrics (verified, invalid…)
   ENFORCE mode → good token: the security rules run as usual
                  bad or missing token: rejected → PERMISSION_DENIED on the phone
```

1. Amira opens the app. In `Application.onCreate`, our code installs the **provider factory**: "get tokens with Play Integrity". It only stores a setting. There is no network call.
2. The catalog screen needs data, so Firestore asks App Check for a token. We write no code for this: the SDK does it.
3. If the phone already has a valid token, App Check uses it. Otherwise, **Play Integrity** asks Google Play: "Is this the real Dukkan from Google Play, on a real phone?" Google answers with a **signed verdict**. The phone can't read or change it.
4. App Check sends the verdict to the **App Check server**. If the verdict meets our console settings, the server gives back an **App Check token**. It lasts 1 hour by default. The SDK saves it and refreshes it in the background.
5. Firestore sends the read with **two** tokens: the App Check token ("which app") and Amira's ID token ("which user").
6. In **monitor** mode, the server accepts every request and only counts it. In **enforce** mode, a request without a good token is rejected, and the phone gets `PERMISSION_DENIED`. A good token is not enough alone: the security rules still run.

| Word | Simple meaning |
|---|---|
| Provider factory | The setting "which service proves the app is real": Play Integrity in release, debug in debug builds |
| Verdict | Google Play's signed answer about the app and the phone |
| App Check token | A signed pass from the App Check server. Attached to requests automatically |

### F. What to remember

1. App Check proves **which app**, not **which user**. Keep rules and Auth.
2. Install the provider **once**, in `Application.onCreate`, before any Firebase call.
3. Release builds use **Play Integrity**. Debug builds and emulators use the **debug provider**. The debug provider never ships.
4. Start in **monitor** mode. Enforce later, product by product.
5. Installs from outside Google Play and phones without Google Play **fail the default checks**. Decide what to do about them **before** enforcing (§ 11).

---

## 1. The objects at a glance

| Class | What it is | You get it from |
|---|---|---|
| `FirebaseAppCheck` | The entry point. One per `FirebaseApp`. Holds the installed provider and the current token | `Firebase.appCheck` |
| `AppCheckProviderFactory` | Interface: "how to build a provider for this `FirebaseApp`" | `PlayIntegrityAppCheckProviderFactory.getInstance()`, `DebugAppCheckProviderFactory.getInstance()`, or your own |
| `AppCheckProvider` | The object that really talks to an attestation service and returns a token | Built by the factory. You never touch it unless you write a custom provider |
| `AppCheckToken` | The token: `token` (a JWT string) and `expireTimeMillis` | `getAppCheckToken(...).await()` |
| `FirebaseAppCheck.AppCheckListener` | Callback "the token changed" | `addAppCheckListener(...)` |
| `IntegrityServiceException` | Error from the Play Integrity library on the phone (has `errorCode`) | Seen in Logcat / in a failed `getAppCheckToken` |

**Gradle artifacts** (versions come from the BoM):

| Artifact | Contains | Configuration |
|---|---|---|
| `com.google.firebase:firebase-appcheck-playintegrity` | `PlayIntegrityAppCheckProviderFactory` + the core App Check SDK + the Play Integrity library | `implementation` |
| `com.google.firebase:firebase-appcheck-debug` | `DebugAppCheckProviderFactory` | `debugImplementation` **only** |
| `com.google.firebase:firebase-appcheck-debug-testing` | `DebugAppCheckTestHelper` for instrumented tests on CI | `androidTestImplementation` |
| `com.google.firebase:firebase-appcheck-recaptcha` | `RecaptchaAppCheckProviderFactory` (Android provider in **Preview**, § 11.4) | only if you choose it |
| `com.google.firebase:firebase-appcheck` | Core only (for a custom provider) | only if you write one |

---

## 2. What App Check protects, and what it doesn't

### 2.1 Products that check the token

From the App Check overview (checked 2026-12-04):

| Product | Enforcement switch | Dukkan uses it |
|---|---|---|
| Cloud Firestore | Console → Security → App Check → APIs | ✓ all app data |
| Cloud Storage for Firebase | Console, same place | ✓ photos (Blaze) |
| Cloud Functions for Firebase | **In code**, per function: `enforceAppCheck: true`. **Callable functions only** | ✓ `placeOrder`, `cancelOrder`… |
| Firebase Authentication | Console. Marked **Preview** | ✓ sign-in |
| Realtime Database | Console | ✗ |
| Firebase AI Logic, SQL Connect | Console | ✗ |
| Some Google Maps Platform APIs (Maps JavaScript, Places (New), Navigation SDK) | Their own setup | Maybe later (Places) |
| Your own backend | You verify the token yourself (§ 6.4) | ✗ |

**Not protected by App Check:** FCM (push), Remote Config, Analytics, Crashlytics, Firebase Installations, and Cloud Functions that are **not** callables (HTTP `onRequest` functions must verify the token themselves; Firestore triggers don't come from the app at all).

### 2.2 Authentication: what "Preview" means for us

The App Check docs list **Firebase Authentication (Preview)** as a product you can monitor and enforce. Preview means: it works, but it has no SLA, and the details can change. The docs we checked don't list which sign-in methods are covered.

For Dukkan:

- Keep Auth in **monitor** mode much longer than Firestore. If Auth is enforced and App Check fails on a phone, the customer **can't even log in**, so they never reach a screen that could explain the problem.
- Check the console's App Check → APIs tab for Authentication metrics before you decide.
- The error a client gets when Auth rejects a request for App Check is not documented in the pages we checked. Our mapper sends unknown Auth codes to `Unexpected` → `Unknown` (reported), so you would see it in the reports.

### 2.3 What App Check does **not** stop

| Attack | Stopped? | Why |
|---|---|---|
| A script using the copied API key | ✓ (after enforcement) | No valid token |
| A modified Dukkan APK (re-signed by someone else) | ✓ if you require `PLAY_RECOGNIZED` (§ 5) | Different certificate |
| A real customer using the real app to read what rules allow | ✗ | They are a real app on a real phone. **Rules** limit them |
| A real customer sending a crafted callable payload through the real app (rooted phone, hooking tools) | Partly | Play Integrity detects many rooted phones, not all. **Functions** must still validate every input |
| A token stolen from a real phone and replayed | Partly | Tokens expire (1 h default). Limited-use tokens + replay protection stop it for chosen callables (§ 6.3) |

The App Check overview says it clearly: App Check "prevents some, but not all, abuse vectors". It is one layer.

---

## 3. The instance: `FirebaseAppCheck`

```kotlin
val appCheck: FirebaseAppCheck = Firebase.appCheck
```

| Line part | Meaning |
|---|---|
| `Firebase` | The default `FirebaseApp`, created by `FirebaseInitProvider` before `Application.onCreate` ([services 01 § 4](01_firebase_core.md#4-how-firebase-starts-firebaseapp)) |
| `.appCheck` | Extension property from `com.google.firebase.appcheck`. Same as `FirebaseAppCheck.getInstance()`. **One instance per `FirebaseApp`**, created on first access and then reused |

### 3.1 What the instance holds

| Inside `FirebaseAppCheck` | Where it lives | Effect |
|---|---|---|
| The installed **provider factory** | Memory | Lost when the process dies. That's why you install it again on every app start |
| The current **token** and its expiry | Memory **and** a private file on the phone | After a restart, a still-valid token is reused without asking Google again |
| A **refresh timer** | Memory | Gets a new token before the old one expires (about half-way through its life) |
| **Listeners** | Memory | Kept when you install a new factory |

### 3.2 How other SDKs find it

You never pass App Check to Firestore. Inside Firebase, products discover each other through `FirebaseApp`'s component registry. When `FirebaseFirestore` needs to send a request, it asks the App Check component "give me a token". If App Check is not in the APK, there is nothing to ask, and the request goes without a token.

```
Firestore request ──► "App Check, a token please?" ──► FirebaseAppCheck
                                                         │ token valid? → return it
                                                         │ expired?     → provider.getToken() (network)
                                                         ▼
Firestore request + header "X-Firebase-AppCheck: eyJ…" ──► Firestore server
```

**Consequence:** the **first** Firestore call after a fresh install waits for the first attestation. Play Integrity's classic requests take "a few seconds on average" (developer.android.com). Later calls reuse the saved token.

---

## 4. Installing the provider

```kotlin
class DukkanApplication : Application() {
    override fun onCreate() {
        super.onCreate()                                         // 1
        Firebase.appCheck.installAppCheckProviderFactory(        // 2
            PlayIntegrityAppCheckProviderFactory.getInstance(),  // 3
        )
    }
}
```

| Line | Why |
|---|---|
| 1 `super.onCreate()` | With `@HiltAndroidApp`, Hilt injects the Application's own `@Inject` fields here. Nothing Firebase-related should run before line 2 |
| 2 `installAppCheckProviderFactory(...)` | Stores the factory in the instance. **Synchronous, no network, never throws in normal use.** It **replaces** any factory installed before |
| 3 `PlayIntegrityAppCheckProviderFactory.getInstance()` | A singleton factory. It builds a provider that uses Play Integrity |

The official snippet calls `Firebase.initialize(context = this)` first. In our app `FirebaseInitProvider` already created the default `FirebaseApp`, so that line only returns the existing app. It is harmless, and harmless to leave out.

### 4.1 Why `Application.onCreate`, and why before everything else

| Rule | What breaks if you ignore it |
|---|---|
| **Before the first Firebase request** | Requests sent before the install go **without a token**. In monitor mode they count as "Outdated client". In enforce mode they are **rejected**, so the very first screen fails at random, depending on timing |
| **Once per process** | `Application.onCreate` runs once per process ([services 01 § 12.2](01_firebase_core.md#122-applicationoncreate-vs-mainactivityoncreate-4)). An Activity can be created many times (rotation, language change) |
| **Not in a Hilt `@Provides`** | Hilt providers are **lazy**: they run when someone first asks for the type. Nobody "asks" for App Check, because Firestore finds it by itself. So a provider would run late, or never |
| **Not in a ViewModel or a data source** | App Check is **process setup**, like logging. It has no data and no business meaning |

### 4.2 Choosing the factory per build type

| Build | Factory | Why |
|---|---|---|
| `release` | `PlayIntegrityAppCheckProviderFactory` | Real attestation by Google Play |
| `debug` | `DebugAppCheckProviderFactory` | Emulators fail Play Integrity, and your debug-signed APK is not recognized by Play (§ 8) |

The debug factory is in `firebase-appcheck-debug`, which is a `debugImplementation` dependency. So the class **does not exist** when the release variant compiles. A single `if (BuildConfig.DEBUG) DebugAppCheckProviderFactory… else …` in `src/main` **does not compile** in release.

The clean way is one small function with the same name in two **source sets**:

```
app/src/debug/java/com/example/dukkanapp/core/appcheck/AppCheckFactory.kt
    fun appCheckProviderFactory(): AppCheckProviderFactory = DebugAppCheckProviderFactory.getInstance()

app/src/release/java/com/example/dukkanapp/core/appcheck/AppCheckFactory.kt
    fun appCheckProviderFactory(): AppCheckProviderFactory = PlayIntegrityAppCheckProviderFactory.getInstance()
```

| Part | Why |
|---|---|
| `src/debug/` and `src/release/` | Gradle compiles only the folder of the variant you build. The release APK physically can't contain the debug factory |
| Same package, same function name | `DukkanApplication` (in `src/main`) calls `appCheckProviderFactory()` and doesn't know which one it gets |
| Returns the interface `AppCheckProviderFactory` | `src/main` depends on the abstraction, not on a concrete provider (Dependency Inversion) |

Where to put it in the project is backend 01's job ([§ 2.3](../backend/01_project_setup.md)).

### 4.3 Threads

| What | Thread |
|---|---|
| `installAppCheckProviderFactory` | The caller's (main). It's instant |
| Getting a Play Integrity verdict, talking to the App Check server | Firebase's own background executors |
| `Task` callbacks (`addOnSuccessListener`) | Main thread by default |
| `await()` | Suspends, never blocks. Fine from `viewModelScope` ([services 01 § 6.3](01_firebase_core.md#63-threads-no-dispatchersio-needed)) |

---

## 5. Play Integrity, in simple words

Play Integrity is a **Google Play** service, not a Firebase one. On the phone, the request goes to the **Google Play Store app / Google Play services**. They collect signals (often hardware-backed) and Google's servers return a **signed, encrypted verdict**. The phone can't read or change it.

### 5.1 The three verdicts

| Verdict | Simple question | Values you'll see |
|---|---|---|
| **App integrity** (`appRecognitionVerdict`) | "Is this exactly an APK that **Google Play** distributes, with the right certificate?" | `PLAY_RECOGNIZED` ✓ · `UNRECOGNIZED_VERSION` (certificate or package not in Play's records: sideloaded, other store, modified) · `UNEVALUATED` |
| **Device integrity** (`deviceRecognitionVerdict`) | "Is this a **real, certified** Android phone, not rooted or emulated?" | `MEETS_DEVICE_INTEGRITY` (default label) · empty (rooted, hooked, most emulators) · optional opt-in labels `MEETS_BASIC_INTEGRITY` (weaker) and `MEETS_STRONG_INTEGRITY` (Android 13+: also a security patch from the last year) |
| **Account details** (`appLicensingVerdict`) | "Did this user **install or update the app from Google Play**?" | `LICENSED` · `UNLICENSED` (sideloaded, other store) · `UNEVALUATED` |

On Android 13 and higher, `MEETS_DEVICE_INTEGRITY` needs hardware-backed proof that the bootloader is locked and the OS is a certified image. Since 2025, Google uses stronger hardware signals here, so **rooted phones and custom ROMs fail more often** than in old tutorials.

### 5.2 What App Check requires (the console settings)

Firebase console → **Security → App Check → Apps** → your Android app → Play Integrity settings. Firebase's recommended settings:

| Your distribution | `PLAY_RECOGNIZED` | `LICENSED` | Minimum device integrity |
|---|---|---|---|
| Only on Google Play | Required | Required | Don't explicitly check |
| Only **outside** Google Play | Not required | Not required | Device integrity |
| On Google Play **and** outside | Required | Not required | Don't explicitly check |

**Defaults:** `PLAY_RECOGNIZED` required, `LICENSED` not required, device integrity not explicitly checked. Read the third row slowly: Firebase still recommends `PLAY_RECOGNIZED` when you distribute on both. That means **copies from other stores fail** unless Play recognizes them. § 11 is about that.

### 5.3 Classic requests, and what that costs

| Fact | Value |
|---|---|
| Request type the Firebase provider uses | **Classic** (it asks the App Check server for a one-time challenge, uses it as the `nonce`, then exchanges the verdict for a token). Seen in the provider's source code |
| Latency of a classic request | "A few seconds on average" |
| Default quota | **10,000 requests per day** per Cloud project, shared by classic and standard requests. Token **decryptions** on Google's servers have their own 10,000/day |
| Quota increase | Only if the app is **also on Google Play** and the Cloud project is **linked in the Play Console**. Can take up to a week |
| Over quota | Play Integrity returns `TOO_MANY_REQUESTS` (-8). No verdict → no App Check token |

**What 10,000/day means for Dukkan:** every token refresh is one Play Integrity request. With the default 1-hour TTL, the SDK refreshes about every 30 minutes while the app is running. A customer who uses the app a few times a day costs a few requests. Roughly a few thousand daily active phones fill the quota. Before launch: raise the TTL (§ 6.1), watch usage in Google Cloud console → APIs → Play Integrity API, and ask for an increase once you're on Play.

---

## 6. The App Check token

### 6.1 What it is

An App Check token is a **JWT** (a signed text in 3 parts, like the Auth ID token), signed by the App Check service.

| Inside the token (claims) | Meaning |
|---|---|
| `iss` | `https://firebaseappcheck.googleapis.com/<project number>`: who signed it |
| `sub` | Your **Firebase App ID** (`1:…:android:…`): which app it was issued to |
| `aud` | Your project number and project id: which project may accept it |
| `exp`, `iat` | Expiry and issue time |
| `jti` | A unique id (used by replay protection) |

**Not inside:** the user, the phone model, or the Play Integrity verdict details. The verdict was checked **once**, when the token was issued.

| Token fact | Value |
|---|---|
| TTL (lifetime) | **1 hour by default**, configurable from **30 minutes to 7 days** per app (App Check → Apps → your app) |
| Refresh | Automatic, at about **half the TTL**, while the process runs |
| Saved on the phone | Yes, reused after a restart if still valid |
| Header name on requests | `X-Firebase-AppCheck` |

**TTL trade-off:**

| Short TTL (30 min) | Long TTL (hours to days) |
|---|---|
| A stolen token works for a short time | A stolen token works longer |
| More Play Integrity requests (quota, battery, latency) | Fewer requests |
| A newly rooted phone is caught sooner | Caught later |

For a shop app on the free 10,000/day quota, a few hours is a reasonable start. Check current advice in the docs when you set it.

### 6.2 Auto-refresh

```kotlin
Firebase.appCheck.setTokenAutoRefreshEnabled(true)
// or at install time:
Firebase.appCheck.installAppCheckProviderFactory(factory, /* isTokenAutoRefreshEnabled = */ true)
```

| Form | Auto-refresh happens when… |
|---|---|
| `installAppCheckProviderFactory(factory)` (one argument) | the **global** `isDataCollectionDefaultEnabled` flag of the `FirebaseApp` is `true` (it is, unless you turned data collection off) |
| `installAppCheckProviderFactory(factory, true/false)` | the boolean says so |
| `setTokenAutoRefreshEnabled(b)` | from now on, `b` |

With auto-refresh **off**, a token is fetched **only when a request needs one**, so the first request after expiry waits for Play Integrity. Keep it on.

### 6.3 Getting a token yourself

The `FirebaseAppCheck` reference says it plainly: `getAppCheckToken` and `getLimitedUseAppCheckToken` are for **your own (non-Firebase) backends**. Firebase backends get the token automatically.

```kotlin
val token: AppCheckToken = Firebase.appCheck.getAppCheckToken(false).await()
val jwt: String = token.token
val expiresAt: Long = token.expireTimeMillis
```

| `forceRefresh` | Behaviour |
|---|---|
| `false` | Returns the saved token if it is still valid. Otherwise asks the provider (network) |
| `true` | Always asks the provider: a new Play Integrity request. Uses quota. Rarely needed |

```kotlin
val oneShot: AppCheckToken = Firebase.appCheck.getLimitedUseAppCheckToken().await()
```

- **Limited-use token:** a separate, short-lived token meant to be used **once**. Getting one always costs a full attestation (a Play Integrity request).
- It does **not** replace or change the normal token.
- Lifetime: the AI Logic docs say **5 minutes**. We didn't find the number for other uses: check the docs if it matters.

### 6.4 Replay protection with callable functions

Normal tokens can be used many times until they expire. **Replay protection** (Beta) makes the server "consume" a token, so it works only once.

```kotlin
// Android (Kotlin). Ask Functions to send a limited-use token with this callable.
val placeOrder = Firebase.functions("europe-west1")
    .getHttpsCallable("placeOrder") { limitedUseAppCheckTokens = true }
```

```ts
// Server (Node.js, firebase-functions ≥ 4.0.0)
export const placeOrder = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => { /* request.app.alreadyConsumed */ },
);
```

| Part | Meaning |
|---|---|
| `limitedUseAppCheckTokens = true` | For **this callable only**, the Functions SDK calls `getLimitedUseAppCheckToken()` before each call |
| `consumeAppCheckToken: true` | The function marks the token as used after verifying it. Needs the **Firebase App Check Token Verifier** role on the function's service account |
| `request.app.alreadyConsumed` | `true` if someone used this token before. In the `firebase-functions` source we read, the SDK **does not reject** it for you: your code decides (reject, or ask for more proof) |

**Cost:** one extra Play Integrity request and one extra network round trip **per call**. Use it only for rare, high-value actions. For Dukkan: maybe `placeOrder`, never for listing products. Also counts against the 10,000/day quota.

### 6.5 Listening to token changes

```kotlin
val listener = FirebaseAppCheck.AppCheckListener { token -> /* token.token */ }
Firebase.appCheck.addAppCheckListener(listener)
Firebase.appCheck.removeAppCheckListener(listener)
```

Same use case as § 6.3: only for a custom backend. Dukkan doesn't need it.

---

## 7. Linking Firebase, Google Cloud and Google Play

Play Integrity needs a **Google Cloud project** to bill quota against. Your Firebase project `dukkan-app-cc6ef` **is** a Google Cloud project.

| Step | Where | Why |
|---|---|---|
| 1 | Firebase → Project settings → Your apps → add the **SHA-256** of every key that signs an APK people install | App Check compares the APK's certificate in the verdict with this list |
| 2 | Firebase → Security → App Check → Apps → register the Android app with **Play Integrity** | Turns on token issuing for this app. Starts in monitor mode |
| 3a | **On Google Play:** Play Console → your app → *Protected with Play* (older menus: *Release → App integrity*) → Play Integrity API → **Link Cloud project** → choose the **same** Firebase project | Needed for quota increases, optional verdict labels and reports. You must be an **Owner** of the Cloud project yourself (a group with Owner is not enough) |
| 3b | **Not on Google Play yet:** Google Cloud console → APIs & Services → enable **Play Integrity API** in the same project | Lets the API work. No quota increase, no extra settings |

**Which SHA-256?**

| Install source | Certificate on the installed APK | Register |
|---|---|---|
| Android Studio Run | Your debug key | Not needed for Play Integrity (debug builds use the debug provider) |
| Google Play with **Play App Signing** | **Google's app signing key**, not your upload key | Play Console → App integrity → App signing → "App signing key certificate" SHA-256 |
| Direct APK, Samsung, Xiaomi, Amazon… | Your **release key** (or the store's key if it re-signs) | That key's SHA-256. Check with `apksigner verify --print-certs` ([auth 01 Part B § 4.3](../auth/01_console_setup.md#43-if-sign-in-fails-on-one-phone-and-works-on-another)) |

---

## 8. The debug provider

### 8.1 How it works

```kotlin
Firebase.appCheck.installAppCheckProviderFactory(
    DebugAppCheckProviderFactory.getInstance(),
)
```

1. On first run, the debug provider **creates a random secret** (a UUID) and saves it in the app's private storage.
2. It prints it in Logcat, tag **`DebugAppCheckProvider`**, in a line like: `Enter this debug secret into the allow list in the Firebase Console for your project: 123a4567-b89c-12d3-e456-789012345678`.
3. You register it: Firebase → Security → App Check → Apps → your app → ⋮ menu → **Manage debug tokens** → add.
4. From then on, the provider sends the secret to the App Check server, which issues a **real** App Check token, without any Play Integrity check.

| Event | Effect on the secret |
|---|---|
| App restart, rebuild, reinstall **with** "keep data" | Same secret |
| Uninstall, clear app data, new emulator, new phone | **New secret**: register it again |
| Secret unregistered or never registered | Token request fails, Logcat shows a 403 ("App attestation failed"). With enforcement on, your debug app is blocked |

### 8.2 CI

1. In the console, **create** a debug token (Manage debug tokens → generate).
2. Store it in the CI's secret store (e.g. GitHub Actions secrets), e.g. as `APP_CHECK_DEBUG_TOKEN_FROM_CI`.
3. Pass it to the instrumentation runner:

```kotlin
// app/build.gradle.kts, inside the CI build variant
testInstrumentationRunnerArguments["firebaseAppCheckDebugSecret"] =
    System.getenv("APP_CHECK_DEBUG_TOKEN_FROM_CI") ?: ""
```

4. In the test, wrap the code that needs a token:

```kotlin
DebugAppCheckTestHelper.fromInstrumentationArgs().withDebugProvider {
    // calls to Firestore / Functions here get a token from the CI secret
}
```

`DebugAppCheckTestHelper` comes from `firebase-appcheck-debug-testing` (`androidTestImplementation`).

### 8.3 The rules

| Rule | Why |
|---|---|
| `debugImplementation` only, never `implementation` | A registered debug secret = a free pass. The release APK must not even contain the class |
| Never commit a debug secret to git | Anyone with it can call your backend as a "verified app" |
| Delete secrets you don't use (old emulators, a teammate who left) | Same reason |
| A release build with the debug provider by mistake is **broken**, not just unsafe | Each customer's phone creates its own **unregistered** secret → no valid token → blocked once you enforce |

### 8.4 Debug provider and the Local Emulator Suite

When you point Firestore/Functions at the local emulators ([backend 01 § 4](../backend/01_project_setup.md)), there's no real App Check server in the loop. App Check matters only when the debug build talks to the **real** project. Check the emulator docs for how callables treat `enforceAppCheck` locally before relying on it in tests.

---

## 9. Monitor, enforce, and a safe rollout

### 9.1 The metrics (Console → Security → App Check → APIs)

| Category | Meaning (from the docs) | Typical cause |
|---|---|---|
| **Verified** | Valid App Check token | Your app, working |
| **Outdated client** | **No** token, but looks like a Firebase SDK | Old app versions without App Check, or requests sent **before** the provider was installed |
| **Unknown origin** | No token, and **doesn't** look like a Firebase SDK | Scripts with your API key, scrapers |
| **Invalid** | A token that failed checks | Emulators, rooted phones, modified APKs, **and installs Play doesn't recognize** (§ 11) |
| Reused token | A consumed token sent again | Only shown for AI Logic today |

### 9.2 What enforcement does

- From the docs: enforcement "will reject all unverified requests" to that product.
- It can take **up to 15 minutes** to take effect, and the same to turn off.
- It only affects the product you enforce. Firestore enforced + Storage not enforced = Storage still open.

### 9.3 Callable functions are different

For callables, enforcement is **in code**: `onCall({ enforceAppCheck: true }, …)`. There's no console switch and **no monitor mode**: the rule applies as soon as you deploy. To "monitor" a callable, deploy it first with `enforceAppCheck: false` and log whether `request.app` is set; switch to `true` later.

What the client sees when a callable rejects App Check (from the `firebase-functions` source): `HttpsError("unauthenticated", "Unauthenticated")` for a **missing** or **invalid** token. On Android that's `FirebaseFunctionsException` with `code == UNAUTHENTICATED`, the **same** code as "not signed in". See § 10.2.

### 9.4 A safe rollout plan for Dukkan

| Step | Do | Go to the next step when |
|---|---|---|
| 1 | Register the app (Play Integrity), add SHA-256s, link or enable the Play Integrity API (§ 7). Set the TTL | The app shows as registered |
| 2 | Ship a version with the SDK installed in `Application.onCreate`. Register debug secrets for every dev device and emulator | Builds run and tokens appear |
| 3 | **Monitor** for days or weeks. Look at Firestore, Storage, Auth metrics. Split by install source (§ 11): test one install from **each** store and from a shared APK | Verified ≈ all real traffic; "Invalid" is only emulators/attackers; outdated clients are gone (a forced update through [Remote Config](11_remote_config.md) helps here) |
| 4 | Enforce **Storage** | No rise in upload/download failures |
| 5 | Enforce **Firestore** | No rise in `PERMISSION_DENIED` in reports |
| 6 | Turn on `enforceAppCheck: true` per callable, the most sensitive first (`placeOrder`, `claimCoupon`) | No rise in `UNAUTHENTICATED` from signed-in users |
| 7 | **Authentication** (Preview) last, or never | You've confirmed what blocked users see |

**Rollback:** un-enforce in the console (up to 15 minutes), or redeploy the callable with `enforceAppCheck: false`. Write this down before step 4.

The docs also say: if your app **hasn't launched yet**, you can enforce right away (no outdated clients exist). That's true for Dukkan **only after** you've decided what happens to non-Play installs (§ 11).

---

## 10. Errors: what fails and what the user sees

### 10.1 On the phone, while getting a token

You don't call `getAppCheckToken` in Dukkan, so these errors usually show up **only in Logcat**. The Firestore/Storage/Functions request is then sent **without a valid token**, and the server decides (§ 10.2).

| Where it fails | Error | When |
|---|---|---|
| Play Integrity library | `IntegrityServiceException`, `errorCode = API_NOT_AVAILABLE` (-1) | Old Play Store, or the Play Integrity API is not enabled for the Cloud project |
| | `PLAY_STORE_NOT_FOUND` (-2) | No official Play Store app (Huawei, Amazon Fire, many non-Google phones) |
| | `NETWORK_ERROR` (-3) | No connection to Google Play. **Retryable** |
| | `PLAY_STORE_ACCOUNT_NOT_FOUND` (-4) | Classic only, old Play Store versions |
| | `PLAY_SERVICES_NOT_FOUND` (-6) | Google Play services missing or disabled |
| | `TOO_MANY_REQUESTS` (-8) | Phone throttled, or the project's **daily quota** is used up. **Retryable** with backoff |
| | `CANNOT_BIND_TO_SERVICE` (-9) | Old Play Store |
| | `GOOGLE_SERVER_UNAVAILABLE` (-12) | Google side. **Retryable** |
| | `PLAY_STORE_VERSION_OUTDATED` (-14), `PLAY_SERVICES_VERSION_OUTDATED` (-15) | User must update |
| | `CLOUD_PROJECT_NUMBER_IS_INVALID` (-16) | Setup bug: wrong project |
| | `CLIENT_TRANSIENT_ERROR` (-17 for classic), `INTERNAL_ERROR` (-100) | Temporary. **Retryable** |
| | `APP_NOT_INSTALLED` (-5), `APP_UID_MISMATCH` (-7) | Something is very wrong (possibly an attack) |
| App Check server | `FirebaseException`, message like `Error returned from API. code: 403 body: App attestation failed.` | The verdict didn't meet your requirements (§ 5.2), SHA-256 not registered, or debug secret not registered |
| App Check SDK | `FirebaseException` with a "Too many attempts" message | The SDK backs off after repeated failures, so it doesn't hammer the server |

The SDK retries by itself with backoff. The Play Integrity docs suggest: after about three failed retries, treat the phone as "failed all checks".

### 10.2 On the server, when enforcement rejects the request

This is what our error pipeline actually receives:

| Product | What the SDK throws | Our mapper today | Toast today |
|---|---|---|---|
| Firestore | `FirebaseFirestoreException`, `code = PERMISSION_DENIED` ("Missing or insufficient permissions") | `Firestore.PermissionDenied` → `Data.PermissionDenied` | "You don't have permission to do this." |
| Callable function | `FirebaseFunctionsException`, `code = UNAUTHENTICATED` | [Backend 09 § 9.3](../backend/09_cloud_functions.md#93-unauthenticated-three-causes) maps it to its own `Functions.Unauthenticated` case, shown as `SessionExpired` while enforcement is off | Before enforcing, add the "signed in but `UNAUTHENTICATED`" check (§ 10.3) so App Check failures don't send users back to login |
| Storage | `StorageException`, most likely `ERROR_NOT_AUTHORIZED` (HTTP 401/403). Not confirmed in the docs we checked: test it once | [Backend 11 § 3](../backend/11_storage.md#3-map-storageexception) maps `ERROR_NOT_AUTHORIZED` to `CloudStorage.NotAuthorized` → `Data.PermissionDenied` | "You don't have permission to do this." |
| Auth (Preview) | Not documented in the pages we checked | `Unexpected` → `Unknown` (reported) | "Something went wrong." |

**The problem:** App Check failures look like **rule** failures (Firestore, Storage) or like **"not signed in"** (Functions). The phone can't tell them apart from the error alone.

### 10.3 Suggested mapping (a proposal for the docs, not code yet)

1. **Functions `UNAUTHENTICATED`:** decide in the data source, with what the phone *does* know:
   - `auth.currentUser == null` → really signed out → `Auth.NoCurrentUser` → `SessionExpired` (as backend 09 says).
   - `auth.currentUser != null` → the ID token was fine, so it's almost certainly App Check → a new `AppException.AppCheck.Rejected` → a new `AppFailure.Security.UntrustedApp`.
2. **`AppFailure.Security.UntrustedApp`** text, something like: "This copy of Dukkan can't be verified. Please install or update Dukkan from your app store." **Not retryable.** **Don't report it as a bug** (it's expected on emulators, rooted phones, and modified APKs), but count it (Analytics event) so a wrong console setting shows up fast.
3. **Firestore/Storage permission errors:** keep `Data.PermissionDenied`. When the "Invalid" metric jumps in the console at the same time as permission reports, it's App Check, not your rules.
4. **Never auto-retry** these failures. A new token from the same phone gets the same verdict.

`DefaultFailureMapper` has no `else`, so adding `AppException.AppCheck.*` forces you to make each decision explicitly. That's the point.

---

## 11. Installs outside Google Play, and phones without Google Play

This matters a lot for Dukkan: you plan a direct APK first, then Google Play **and** Samsung Galaxy Store, Xiaomi GetApps, Amazon, OPPO, vivo ([auth 01 Part B](../auth/01_console_setup.md#part-b-debug-vs-release-keys-sharing-an-apk-other-stores-do-this-later)).

### 11.1 What each customer gets with the **default** settings (`PLAY_RECOGNIZED` required)

| Customer | Play Store + Play services on the phone? | App integrity | Token? | Once enforced |
|---|---|---|---|---|
| Installed from **Google Play** | Yes | `PLAY_RECOGNIZED` | ✓ | Works |
| **Shared APK** (WhatsApp, link), signed with your release key | Yes | `UNRECOGNIZED_VERSION` (Play doesn't know this certificate/version), unless Play distributes the exact same signed build | ✗ | **Blocked** |
| **Samsung / Xiaomi / OPPO / vivo store** on a normal Android phone | Yes | Same as the shared APK | ✗ | **Blocked** |
| **Amazon Appstore** on a normal Android phone | Yes | Same | ✗ | **Blocked** |
| **Amazon Fire** tablet, new **Huawei** phones, phones without Google | **No** | No verdict at all (`PLAY_STORE_NOT_FOUND` / `PLAY_SERVICES_NOT_FOUND`) | ✗ | **Blocked**, whatever the settings |
| Emulator, rooted phone | Maybe | Often fails device integrity | ✗ | Blocked (that's the goal) |

**Licensing (`LICENSED`)** is never possible outside Play: only users who installed or updated from Google Play can get it. That's why it's "not required" by default.

Also from the Firebase docs: on **Android 13+**, users who didn't install or update from Google Play **can't get** the optional `MEETS_BASIC_INTEGRITY` / `MEETS_STRONG_INTEGRITY` labels. So don't require those if you distribute elsewhere.

### 11.2 Option A: relax the app-integrity check

Use the "Only outside Google Play" row of § 5.2: `PLAY_RECOGNIZED` **not required**, device integrity **required**.

| Gain | Loss |
|---|---|
| Every install on a real, certified phone with Google Play services gets a token: Play, Samsung store, Xiaomi store, shared APK | App Check no longer proves the APK is **yours**. A modified APK on a real phone passes too. Only the **SHA-256 list** (§ 7) still limits which certificates App Check accepts |
| Simple, free, same code | Phones **without** Google Play services are still blocked |

This is the realistic setting while Dukkan is a shared APK. Revisit it when Google Play becomes the main channel.

### 11.3 Option B: keep `PLAY_RECOGNIZED`, accept that other stores fail

Only makes sense if Google Play is the **only** supported channel. Then other stores must not exist, or they must ship a build that talks to a **different** setup (complex).

### 11.4 Option C: another provider for phones without Google Play

You install **one** factory per `FirebaseApp`, but you can **choose it at run time**:

| Provider | Needs Google Play? | Status / cost | Notes |
|---|---|---|---|
| Play Integrity | Yes | Free within quota | Default |
| **reCAPTCHA Enterprise** (`firebase-appcheck-recaptcha`, `RecaptchaAppCheckProviderFactory.getInstance(siteKey)`) | The Firebase page doesn't say; the Play Integrity overview says reCAPTCHA Enterprise "can also provide protection for Android apps where Play Integrity API is not available" | **Preview** on Android. Billed per assessment above a free monthly quota, and **every token refresh is one assessment** | Score-based, invisible to the user. Needs an Android reCAPTCHA key with the exact package name. Test on a phone without Google before trusting it |
| **Custom provider** | Your choice | You build and run it | Your own attestation (or another vendor's) on your server, which mints App Check tokens with the Admin SDK. Real work, only if a big share of customers has no Google |

A run-time choice could look like "Play Store present → Play Integrity, else → reCAPTCHA". If you do that, both are registered for the same app in the console.

### 11.5 Option D: don't enforce some products

You can enforce Functions (money, orders) and keep Firestore in monitor mode, so phones without Google can still browse. A half-measure, but honest about the trade-off.

### 11.6 What to decide before enforcing

- [ ] Which channels are supported at launch (Play? shared APK? which stores?).
- [ ] Which § 5.2 row matches that, set in the console.
- [ ] Every installed certificate's SHA-256 is registered (each store may re-sign).
- [ ] One test install **from each channel**, with metrics showing "Verified".
- [ ] What a blocked customer sees (§ 10.3), and where they can get a working copy.

---

## 12. How it fits our architecture

| Question | Answer |
|---|---|
| Layer? | **None of domain / data / presentation.** It's process setup, like a logger. It lives in `DukkanApplication` (plus the two source-set files of § 4.2) |
| Data source? | **No.** There's no data to read or write. Firestore, Storage and Functions use it under the hood |
| In `FirebaseModule`? | Not for installing (Hilt providers are lazy, § 4.1). Only add `@Provides fun provideFirebaseAppCheck(): FirebaseAppCheck = Firebase.appCheck` if a data source one day calls a **non-Firebase** backend and needs `getAppCheckToken` |
| Error pipeline? | App Check failures arrive as **Firestore / Storage / Functions** exceptions (§ 10.2). The mapping change belongs in `AppFirebaseExceptionMapper` and the callable data sources (§ 10.3) |
| ViewModels? | Never know App Check exists. They only see an `AppFailure` |

**Testing the install line:** keep it a one-liner in `Application`, so there's nothing to unit-test. Inject nothing into it. Unit tests (JVM) never start `DukkanApplication`, so App Check never runs in them.

---

## 13. Testing

| Test | How | Expect |
|---|---|---|
| Debug build, real project, **not** registered | Fresh emulator, enforcement on for Firestore | Logcat 403 from App Check; Firestore `PERMISSION_DENIED` |
| Debug build, secret registered | Copy the Logcat secret into the console | Requests succeed; console shows "Verified" |
| Release build from Android Studio, sideloaded | `assembleRelease`, install the APK | With `PLAY_RECOGNIZED` required: **Invalid**. With Option A: Verified on a certified phone |
| Play internal testing track | Install through the Play link | Verified |
| Each other store | Install from the store itself | Check which § 11.1 row you're in |
| Phone without Google (if you support it) | Fire tablet / Huawei | Blocked unless Option C |
| CI instrumented tests | § 8.2 | Tests that call the real project pass |
| Callable rejection | Call a function with `enforceAppCheck: true` from an unregistered emulator | `FirebaseFunctionsException` `UNAUTHENTICATED` while `auth.currentUser != null` → your § 10.3 failure, not "session expired" |

Unit tests don't need App Check: ViewModels use fake repositories, data sources use fakes or the emulator.

---

## 14. Pitfalls

| Pitfall | Symptom | Fix |
|---|---|---|
| Debug factory referenced from `src/main` | Release build: "Unresolved reference: DebugAppCheckProviderFactory" | Source sets (§ 4.2) |
| Debug factory shipped in release | Everyone blocked after enforcing | Source sets; check the release APK |
| Provider installed late (in an Activity, a ViewModel, a lazy Hilt provider) | "Outdated client" metrics; random first-screen failures when enforced | `Application.onCreate`, right after `super.onCreate()` |
| Only the **upload key** SHA-256 registered | Play installs fail App Check | Register the **Play App Signing** key's SHA-256 |
| Enforcing on day one | Real users blocked, especially non-Play installs | Monitor first (§ 9.4) |
| Forgetting the quota | Fine in testing, everyone blocked on a busy day (`TOO_MANY_REQUESTS`) | Longer TTL, watch usage, quota increase via Play Console |
| `getAppCheckToken(true)` in a loop or per request | Quota gone, slow app | Let the SDK manage tokens |
| Mapping Functions `UNAUTHENTICATED` to "session expired" | Signed-in users sent to login, which doesn't help: loop | § 10.3 |
| Thinking App Check replaces rules | Data open to any real user | Rules + Functions validation stay |
| Debug secret in git / screenshots | Anyone can pass App Check | Delete it in the console, create a new one |
| Clearing emulator data and forgetting | Debug build suddenly "Invalid" | Register the new secret |

---

## Check

- [ ] I can explain the difference between Auth (who), rules (what) and App Check (which app).
- [ ] I can list the products App Check protects, and say why Functions enforcement is in code and Auth is Preview.
- [ ] I know `installAppCheckProviderFactory` is local and instant, and why it goes in `Application.onCreate` before any Firebase call.
- [ ] I can explain why a single `if (BuildConfig.DEBUG)` with the debug factory doesn't compile in release, and the source-set fix.
- [ ] I know the default token TTL (1 h), the allowed range (30 min to 7 days), and when the SDK refreshes.
- [ ] I know `getAppCheckToken` / `getLimitedUseAppCheckToken` are for non-Firebase backends, and what replay protection costs.
- [ ] I can name the three Play Integrity verdicts and which one fails for a shared APK.
- [ ] I know the 10,000/day Play Integrity quota and what happens when it runs out.
- [ ] I know which SHA-256 to register for Play installs and for other stores.
- [ ] I can find and register a debug secret, and run CI with one.
- [ ] I can read the four metric categories and follow the rollout plan.
- [ ] I know what Firestore, Storage and Functions throw when App Check rejects a request, and why Functions' `UNAUTHENTICATED` needs special handling.
- [ ] I can explain what happens for Samsung/Xiaomi/Amazon/shared-APK installs and for phones without Google Play, and the options (A–D).
