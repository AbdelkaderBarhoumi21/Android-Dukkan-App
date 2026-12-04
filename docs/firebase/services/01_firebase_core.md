# 01: Firebase Core on Android (FirebaseApp, google-services.json, Instances, Tasks)

**You write no code in this doc.** You learn what happens between "I added a Gradle line" and "`Firebase.auth.currentUser` returns a user". Every later doc assumes you know this.

---

## Start here: the simple version

Read this first. The numbered sections after it give the full detail. § 9 tells the same story with more technical words.

### A. The everyday picture: a shopping centre

Google runs a big shopping centre with many counters: Auth, Firestore, Storage, and the others. Our app is a customer with a **card** that says which shop it belongs to.

| Shopping centre | Firebase |
|---|---|
| The card with our shop's number | `google-services.json`: project id, app id, API key |
| The card is read the moment you walk in | `FirebaseInitProvider` creates `FirebaseApp` when the app starts |
| One assistant per counter, always the same person | One **instance** per product: `FirebaseAuth`, `FirebaseFirestore`… |
| You ask a question and do other things while you wait | A `Task`, and `await()` |
| The card number opens no door. The guards decide | The API key is not a secret. Security rules and Auth decide (§ 1) |

### B. How it works, step by step: from app start to Amira's sign-in

```text
BUILD (your computer)
 google-services.json ──► google-services Gradle plugin ──► string resources in the APK

APP START (Amira's phone)
 Amira taps the Dukkan icon ──► Android starts the process
   ↓
 FirebaseInitProvider.onCreate() ──reads the strings──► FirebaseApp "[DEFAULT]"   (no network)
   ↓
 DukkanApplication.onCreate()      Hilt is ready, no Firebase instance yet

FIRST USE
 a class needs FirebaseAuth ──► FirebaseModule ──► Firebase.auth   (created once, loads the saved user)

SIGN IN
 "Log in" ──► ViewModel ──► use case ──► repository ──► data source
   ↓
 auth.signInWithEmailAndPassword(email, password)  returns a Task
   ↓ .await()                       the coroutine pauses, the screen stays smooth
 Google's server checks the password ──► tokens come back ──► Home
```

1. **Build.** The Gradle plugin reads `google-services.json` and turns it into Android strings (`google_app_id`, `google_api_key`, `project_id`). The app never opens the JSON file at run time.
2. **Amira taps the icon.** Android starts the app's process. Nothing from Firebase exists yet.
3. **Firebase starts itself.** Android runs `FirebaseInitProvider` before `Application.onCreate`. It reads the strings from step 1 and creates one `FirebaseApp`. That object answers "which Firebase project am I talking to?". There is no network call.
4. **Our app starts.** `DukkanApplication.onCreate` runs and Hilt is ready. Hilt knows *how* to build `FirebaseAuth`, but it hasn't built it yet.
5. **First use.** A class asks for `FirebaseAuth`. Hilt calls `FirebaseModule`, which returns `Firebase.auth`. The instance is created **once** and reads the saved user from the phone.
6. **Amira taps "Log in".** The request goes down the layers to the data source. It calls `signInWithEmailAndPassword(...)`. That returns a `Task`: an answer that arrives later. `await()` waits for it without freezing the screen.
7. **The server answers.** Google checks the password and sends back tokens. The SDK saves them on the phone, so `auth.currentUser` is now Amira. The app opens Home. Next time, steps 2–5 repeat and Amira is still signed in, with no network needed.

Today steps 1–5 already work in the project. Steps 6–7 come with the auth docs (§ 9, "Where your code is today").

### C. Key words

| Word | Simple meaning |
|---|---|
| SDK | The Firebase library inside our APK. It talks to Google's servers |
| `google-services.json` | The file that says which Firebase project the app belongs to |
| `FirebaseApp` | The project's settings, loaded in memory. Every instance hangs off it |
| `FirebaseInitProvider` | A small class in the Firebase library that creates `FirebaseApp` for us at start |
| Instance | The object you call methods on (`FirebaseAuth`). One per app |
| BoM | A list that picks matching versions for all Firebase libraries (§ 3) |
| `Task<T>` | A result that arrives later |
| `await()` | "Pause this coroutine until the `Task` is done, without blocking the screen" |

### D. What to remember

1. You never write an init call. `FirebaseInitProvider` starts Firebase before your code runs.
2. Each instance is created once, the first time someone asks for it. Hilt gives the same one to everybody.
3. Server calls return a `Task`. Use `await()` and handle errors.
4. The API key in `google-services.json` is public. Security comes from rules, Auth and App Check.
5. If you change `google-services.json`, rebuild the app.

---

## 1. What Firebase is (from the phone's point of view)

Firebase is a set of **Google-hosted backends** plus a **client SDK** for each one. The SDK is a library inside your APK. It talks over HTTPS/gRPC to Google's servers for *your* project (`dukkan-app-cc6ef`).

```
┌──────────────── your APK ────────────────┐            ┌──── Google (project dukkan-app-cc6ef) ────┐
│  LoginViewModel → … → AuthRemoteDataSource│            │                                            │
│                         │                 │   HTTPS    │  Identity Toolkit (Firebase Auth)          │
│                 FirebaseAuth (SDK) ───────┼───────────►│   users, passwords (hashed), providers     │
│                 FirebaseFirestore (SDK) ──┼───────────►│  Cloud Firestore (europe-west1)            │
│                 local disk cache          │   gRPC     │   documents + security rules               │
└───────────────────────────────────────────┘            └────────────────────────────────────────────┘
```

| Thing | Where it lives | Who decides |
|---|---|---|
| Accounts, password hashes, sessions (tokens) | Firebase Auth servers | Firebase |
| The signed-in session on the phone | Firebase's own private files on the device | Firebase (survives app restarts) |
| Documents (`users/{uid}`) | Firestore servers + a local cache on the phone | Your **security rules** decide who may read/write |

### The API key is not a secret

`google-services.json` contains an `api_key`. It ships inside every APK, so anyone can extract it. That is fine and expected. The key only **identifies** your project; it grants nothing.

Security comes from:

1. **Security rules** (Firestore, Storage): run on Google's servers for every request. A hacked APK can send any request; the rules decide. See auth doc 05.
2. **Firebase Auth** itself: you can't get a valid ID token without a real password / Google / Facebook sign-in.
3. **App Check** (later): proves the request comes from your signed APK.

> Never put a real *secret* in the app: the Facebook **App Secret**, a service-account JSON, an Admin SDK key. Those belong in the console or in Cloud Functions only.

---

## 2. `google-services.json`, line by line

The file sits at `app/google-services.json`. You download it from Project settings → Your apps. A trimmed example (values fake):

```json
{
  "project_info": {
    "project_number": "972927315033",
    "project_id": "dukkan-app-cc6ef",
    "storage_bucket": "dukkan-app-cc6ef.firebasestorage.app"
  },
  "client": [
    {
      "client_info": {
        "mobilesdk_app_id": "1:972927315033:android:a6df…",
        "android_client_info": { "package_name": "com.example.dukkanapp" }
      },
      "oauth_client": [
        { "client_id": "9729…-abc.apps.googleusercontent.com", "client_type": 1,
          "android_info": { "package_name": "com.example.dukkanapp", "certificate_hash": "a1b2…" } },
        { "client_id": "9729…-xyz.apps.googleusercontent.com", "client_type": 3 }
      ],
      "api_key": [ { "current_key": "AIza…" } ],
      "services": { "appinvite_service": { "other_platform_oauth_client": [ … ] } }
    }
  ],
  "configuration_version": "1"
}
```

| Field | Meaning | Used by |
|---|---|---|
| `project_info.project_number` | Numeric project id. Also the FCM sender id | Messaging |
| `project_info.project_id` | `dukkan-app-cc6ef`. Names the Firestore database host and `…firebaseapp.com` | Firestore, Auth |
| `project_info.storage_bucket` | Default Storage bucket | Storage (later) |
| `client[]` | One entry per **Android app** registered in this project. The plugin picks the entry whose `package_name` equals your `applicationId` | — |
| `client_info.mobilesdk_app_id` | The **Firebase App ID** (`1:…:android:…`) | Every SDK |
| `oauth_client` `client_type: 1` | **Android** OAuth client. Created by Google for each SHA-1 you add. Proves "this signed APK is allowed to ask Google for tokens" | Google sign-in (checked by Google Play services) |
| `oauth_client` `client_type: 3` | **Web** OAuth client. Google sign-in on Android must ask for an ID token **for this client**, because Firebase's server verifies the token against it | Google sign-in (auth doc 03 Part E) |
| `api_key.current_key` | Identifies the project for API calls | Every SDK |

**Today** your file has **no `oauth_client` entries**, because Google sign-in is off and no SHA is registered. After auth doc 01 Part A (SHA + Google enabled) you download the file again and these entries appear.

### What the `google-services` Gradle plugin does with it

You applied `alias(libs.plugins.google.services)` (version 4.4.4) in `app/build.gradle.kts`. At build time it:

1. Reads `google-services.json`.
2. Picks the `client` matching `applicationId` (fails the build with *"No matching client found for package name"* if none).
3. Generates `app/build/generated/res/processDebugGoogleServices/values/values.xml` with string resources:

| Generated resource | From |
|---|---|
| `google_app_id` | `mobilesdk_app_id` |
| `gcm_defaultSenderId` | `project_number` |
| `google_api_key`, `google_crash_reporting_api_key` | `api_key.current_key` |
| `project_id` | `project_id` |
| `google_storage_bucket` | `storage_bucket` |
| `default_web_client_id` | the `oauth_client` with **`client_type: 3`** (only exists once Google is enabled) |

That is why, in auth doc 03 Part E, we read the web client id as `context.getString(R.string.default_web_client_id)`. If it says *"Unresolved reference: default_web_client_id"*, your JSON is the old one.

---

## 3. The BoM: why our Firebase lines have no version

```toml
# gradle/libs.versions.toml
firebaseBoom = "34.19.0"
firebase-boom = { group = "com.google.firebase", name = "firebase-bom", version.ref = "firebaseBoom" }
firebase-auth = { group = "com.google.firebase", name = "firebase-auth" }        # no version
firebase-firestore = { group = "com.google.firebase", name = "firebase-firestore" }
```

```kotlin
implementation(platform(libs.firebase.boom))   // 1
implementation(libs.firebase.auth)             // 2
implementation(libs.firebase.firestore)
```

1. `platform(...)` imports a **Bill of Materials**: a list of "auth = x.y.z, firestore = a.b.c…" that Google tested together. It adds no code itself.
2. Each Firebase library then takes its version from the BoM.

**Why:** Firebase libraries share internal modules (`firebase-common`, `firebase-components`). Mixing an Auth from one release with a Firestore from another can crash at runtime with `NoSuchMethodError`. One BoM version = one consistent set. To upgrade, change only `firebaseBoom`.

### BoM 34 removed the `-ktx` artifacts

Older tutorials use `firebase-auth-ktx` and `import com.google.firebase.auth.ktx.auth`. Since BoM 34 those modules are gone. The Kotlin extensions now live in the main artifacts:

| Old (≤ BoM 33) | Now (BoM 34, what we use) |
|---|---|
| `com.google.firebase:firebase-auth-ktx` | `com.google.firebase:firebase-auth` |
| `import com.google.firebase.ktx.Firebase` | `import com.google.firebase.Firebase` |
| `import com.google.firebase.auth.ktx.auth` | `import com.google.firebase.auth.auth` |
| `import com.google.firebase.firestore.ktx.firestore` | `import com.google.firebase.firestore.firestore` |

If you paste old code and see "Unresolved reference: ktx", fix the imports as above.

---

## 4. How Firebase starts: `FirebaseApp`

`FirebaseApp` is the **configuration object**: app id, api key, project id. Every SDK instance hangs off one `FirebaseApp`.

### It starts before your code runs

You never call `FirebaseApp.initializeApp(...)`. The `firebase-common` library merges a `ContentProvider` called **`FirebaseInitProvider`** into your manifest. Android creates content providers **before** `Application.onCreate()`. Its `onCreate()` reads the generated resources (`google_app_id`, `google_api_key`, …) and creates the **default app**, named `"[DEFAULT]"`.

```
Process starts
  │
  ├─ 1. Android creates ContentProviders
  │      └─ FirebaseInitProvider.onCreate()  → FirebaseApp "[DEFAULT]" created from values.xml
  │
  ├─ 2. DukkanApplication.onCreate()  (@HiltAndroidApp → Hilt builds the SingletonComponent)
  │      nothing Firebase-related created yet: Hilt providers are lazy
  │
  ├─ 3. MainActivity.onCreate() → AppStartViewModel injected
  │      └─ needs ResolveStartDestinationUseCase → AuthRepository → AuthRemoteDataSource → FirebaseAuth
  │           └─ FirebaseModule.provideFirebaseAuth() runs NOW (first request)
  │                └─ Firebase.auth  → FirebaseAuth for "[DEFAULT]" created, reads the saved session from disk
  │
  └─ 4. Every later injection of FirebaseAuth gets the same object (@Singleton)
```

| Question | Answer |
|---|---|
| When do I need `Firebase.initialize(context)`? | Only if auto-init is disabled (you removed the provider) or you create a second, named `FirebaseApp`. Not our case |
| What if `google-services.json` is missing? | The build fails (plugin). If you skip the plugin, you get `IllegalStateException: Default FirebaseApp is not initialized in this process` at the first `getInstance()` |
| Can I have two projects in one app? | Yes, with named apps (`FirebaseApp.initializeApp(ctx, options, "other")`). We don't |

---

## 5. What an "instance" is

An **instance** is the object you call methods on: `FirebaseAuth`, `FirebaseFirestore`, `FirebaseInstallations`. Each one is created **once per `FirebaseApp`** and cached inside it. So it behaves like a process-wide singleton.

### 5.1 `FirebaseAuth`

```kotlin
val a = FirebaseAuth.getInstance()   // Java style
val b = Firebase.auth                 // Kotlin extension, same thing
check(a === b)                        // true: same object
```

- One per `FirebaseApp` → one in our app.
- **Thread-safe.** You can call it from any thread.
- Holds the current session in memory **and on disk** (encrypted shared prefs owned by Firebase). That is why `currentUser` is non-null right after a restart, without any network call.
- Creating it is cheap, but it reads the disk once on first creation.

### 5.2 `FirebaseFirestore`

```kotlin
val db = Firebase.firestore            // the "(default)" database of the default app
```

- One per **`FirebaseApp` + database id**. We only use `(default)`.
- Has **settings** (cache size, persistence). They can be changed only **before the first use**. Calling `firestoreSettings = …` after the first `collection()/document()` call throws `IllegalStateException: FirebaseFirestore has already been started and its settings can no longer be changed`.
- `useEmulator(host, port)` has the same rule: call it before anything else, or you get `IllegalStateException` ("Cannot call useEmulator() after instance has already been initialized").
- Offline cache is **on by default** on Android. Doc 03 explains what that means for writes.

### 5.3 `FirebaseInstallations`

```kotlin
val installations = Firebase.installations
val id: String = installations.id.await()   // e.g. "fA3dQ…"
```

- Gives a stable id **per app install**. We use it as the document id of `users/{uid}/devices/{installationId}` (auth doc 02 Part E).
- Changes when the user reinstalls or clears app data. Not copied by Android backup to a new phone.

### 5.4 Why inject them with Hilt instead of calling `Firebase.auth` everywhere

Your current `core/di/FirebaseModule.kt`:

```kotlin
@Module                                          // 1
@InstallIn(SingletonComponent::class)            // 2
object FirebaseModule {                          // 3
    @Provides                                    // 4
    @Singleton                                   // 5
    fun providesFirebaseAuth(): FirebaseAuth =   // 6
        FirebaseAuth.getInstance()               // 7
}
```

| Line | Meaning |
|---|---|
| 1 `@Module` | "This class tells Hilt how to build things it can't build alone." `FirebaseAuth` has no `@Inject` constructor, so Hilt needs this recipe |
| 2 `@InstallIn(SingletonComponent::class)` | The recipe lives in the app-wide container, which lives as long as the process |
| 3 `object` | No state, so a Kotlin `object` (Hilt calls the functions statically) |
| 4 `@Provides` | "When someone asks for the return type, call this function" |
| 5 `@Singleton` | Call it **once** and reuse the result. Firebase already returns the same object, but this also guarantees that the setup code inside (emulator, settings) runs exactly once |
| 6 return type `FirebaseAuth` | The *type* Hilt will match on constructor parameters |
| 7 body | How to get it. In auth doc 02 Part B we switch to `Firebase.auth.apply { … useEmulator … }` |

**Why bother:**

- **Dependency Inversion / testability:** `AuthRemoteDataSource(private val auth: FirebaseAuth)` receives its dependency. A test can pass a fake or an emulator-connected instance.
- **One place** decides emulator vs production, region, Firestore settings. Nobody else calls `getInstance()`.
- **No hidden globals** in business code: reading a constructor tells you exactly what a class talks to.

> Rule for the whole project: `Firebase.auth` / `Firebase.firestore` / `FirebaseAuth.getInstance()` appear **only** in `FirebaseModule`.

---

## 6. `Task<T>` and `await()`

Most Firebase methods don't return the result. They return a **`Task<T>`**: a promise that finishes later.

```kotlin
val task: Task<AuthResult> = auth.signInWithEmailAndPassword(email, password)
```

### 6.1 The callback way (don't use in our code)

```kotlin
task
    .addOnSuccessListener { result -> /* result: AuthResult */ }
    .addOnFailureListener { e -> /* e: Exception, e.g. FirebaseAuthInvalidCredentialsException */ }
    .addOnCompleteListener { t -> /* t.isSuccessful, t.result, t.exception */ }
```

- Listeners run on the **main thread** by default.
- Listeners registered this way are never removed. If the screen is gone, the callback still runs. That is one reason we use coroutines.

### 6.2 The coroutine way: `await()`

Dependency `kotlinx-coroutines-play-services` (already in the project) adds:

```kotlin
import kotlinx.coroutines.tasks.await

suspend fun signIn(email: String, password: String): AuthResult =
    auth.signInWithEmailAndPassword(email, password).await()
```

| Situation | What `await()` does |
|---|---|
| Task succeeds | Resumes the coroutine and **returns** `T` |
| Task fails | **Throws** the task's exception (`FirebaseAuthException`, `FirebaseFirestoreException`, `FirebaseNetworkException`…) |
| Task cancelled | Throws `CancellationException` |
| The **coroutine** is cancelled (ViewModel cleared) | The coroutine stops waiting. **The Firebase task is NOT cancelled**: the sign-in or write still finishes in the background |

That last row matters: if the user leaves the sign-up screen mid-request, the account may still be created. Our design accepts this. On next launch `currentUser` is set, and the start logic sends them to the right screen (auth doc 03 Part C).

### 6.3 Threads: no `Dispatchers.IO` needed

Firebase does network and disk work on **its own background threads**. `await()` **suspends**; it never blocks the main thread. So calling Firebase from `viewModelScope` (Main) is safe. Wrapping it in `withContext(Dispatchers.IO)` only adds a thread switch.

The few non-suspending calls we use (`auth.currentUser`, `user.email`) read memory and are instant.

### 6.4 `CancellationException` must escape

Coroutines use `CancellationException` to stop. If you catch it and turn it into an error, a cancelled screen would show "Something went wrong", and structured concurrency breaks. Our `guardException` already does it right:

```kotlin
inline fun <T> guardException(block: () -> T): T = try {
    block()
} catch (e: CancellationException) {
    throw e                                        // always let it through
} catch (e: Exception) {
    throw AppFirebaseExceptionMapper.map(e)        // Firebase exception → AppException
}
```

So every Firebase call in a data source looks like:

```kotlin
suspend fun signIn(email: String, password: String): FirebaseUser = guardException {
    auth.signInWithEmailAndPassword(email, password).await().user
        ?: throw AppException.Auth.NoCurrentUser()
}
```

---

## 7. Spark vs Blaze

Your project is on **Spark** (free, no card).

| Feature | Spark | Blaze (pay as you go) |
|---|---|---|
| Auth: email, Google, Facebook | ✓ | ✓ |
| Firestore | ✓ with a free daily quota | ✓ same free quota, then billed |
| Cloud Functions (e.g. `onUserCreated`) | ✗ | ✓ |
| Cloud Storage (any bucket, since February 2026: see [06](06_cloud_storage.md)) | ✗ | ✓ |

Everything in this folder works on Spark. Switch to Blaze when you build the Cloud Functions in [../backend/09_cloud_functions.md](../backend/09_cloud_functions.md), and set a budget alert the same day (auth doc 01 Part A § 9).

---

## 8. Debug vs release keys (SHA fingerprints)

Every APK is **signed** with a certificate. Its fingerprint (SHA-1 / SHA-256) identifies "who built it".

| Key | Where it is | Signs |
|---|---|---|
| **Debug** | `~/.android/debug.keystore`, created by Android Studio, password `android` | Every `Run` from Android Studio. **Different on each computer** |
| **Upload / release** | Your own keystore (`.jks`) | The bundle you upload to Play |
| **Play App Signing** | Kept by Google | The APK users actually install from Play |

Google sign-in (and Facebook, by key hash) checks that the calling APK's fingerprint is registered. So you register:

- the debug SHA of **every machine** you build on,
- later the upload key SHA **and** the Play App Signing SHA (Play Console → Test and release → App integrity).

If the installed APK's SHA is missing, Google sign-in fails with a developer error (Credential Manager returns `GetCredentialException`, often with "[28444] Developer console is not set up correctly"). Auth doc 03 Part E lists it.

---

## 9. The whole flow in one picture

```
BUILD TIME (on your computer)
 1. google-services.json ──► Gradle plugin ──► Android string resources

APP START (on the phone)
 2. Process starts
 3. FirebaseInitProvider ──► creates FirebaseApp "[DEFAULT]"
 4. Application.onCreate (Hilt is ready)

FIRST USE
 5. Someone needs FirebaseAuth ──► Hilt calls FirebaseModule ──► Firebase.auth

LOGIN
 6. Tap "Log in" ──► ViewModel ──► UseCase ──► Repository ──► DataSource
 7. FirebaseAuth ──► Google server ──► tokens come back
 8. Result goes back up ──► Home screen
```

### Step by step

#### 1. Build: the JSON becomes resources

**What happens:** the `google-services` Gradle plugin reads `app/google-services.json` and generates strings such as `google_app_id`, `google_api_key` and `project_id`.

**Why:** Android code reads resources easily. Your app never opens the JSON file while running. If you replace the file, you must rebuild.

#### 2. The process starts

**What happens:** the user taps the icon and Android creates your app's process.

**Why it matters:** nothing from Firebase exists yet.

#### 3. Firebase initializes itself

**What happens:** the Firebase library adds a `FirebaseInitProvider` to your manifest. Android runs it automatically, **before** `Application.onCreate`. It reads the strings from step 1 and creates one `FirebaseApp`.

**Why:** `FirebaseApp` answers "which Firebase project am I talking to?". This is why you never write an init call.

> No network call happens here. It only loads configuration.

#### 4. `DukkanApplication.onCreate`

**What happens:** your app and Hilt are ready.

**Why:** Hilt now knows *how* to build things, but it hasn't built `FirebaseAuth` yet.

#### 5. First use: the `FirebaseAuth` instance is created

**What happens:** a class asks for `FirebaseAuth` in its constructor. Hilt calls your provider in `FirebaseModule`:

```kotlin
@Provides @Singleton
fun provideFirebaseAuth(): FirebaseAuth = Firebase.auth
```

`Firebase.auth` takes the `FirebaseApp` from step 3 and returns its Auth client. The client also loads any saved user from the phone's storage.

- **Why `@Singleton`:** one client for the whole app, so every screen sees the same signed-in user.
- **Why Hilt and not `getInstance()` everywhere:** one place to configure it, and tests can replace it.

#### 6. Login: from the screen down to Firebase

| Layer | What it does | Why it exists |
|---|---|---|
| `LoginScreenContent` | Sends `LoginClicked` | The UI only draws and reports taps |
| `LoginViewModel` | Validates the fields, shows the spinner | Screen logic and state |
| `SignInWithEmailUseCase` | Signs in, saves Remember Me, syncs the profile | The business steps of "log in" |
| `AuthRepositoryImpl` | Returns `Success` or `Failure` | The rest of the app never sees exceptions |
| `AuthRemoteDataSource` | Calls Firebase | The only place that knows Firebase Auth |

The actual Firebase call is one line:

```kotlin
auth.signInWithEmailAndPassword(email, password).await()
```

It returns a `Task` (a result that arrives later). `await()` pauses the coroutine without freezing the screen.

#### 7. What happens on the server

**What happens:** the SDK sends the email and password over HTTPS, with your API key to identify the project. Google checks the password.

If it's correct, two tokens come back:

| Token | Role |
|---|---|
| **ID token** | Proves who you are. Lasts about 1 hour. Firestore rules read it as `request.auth` |
| **Refresh token** | Gets a new ID token automatically |

The SDK saves the session on the phone, so `auth.currentUser` is no longer `null`.

**Why tokens:** your app doesn't need to keep or resend the password.

#### 8. The result comes back

- **Success:** `FirebaseUser` is mapped to your `AuthUser`. The use case syncs `users/{uid}` in Firestore, and the ViewModel navigates to Home (or to Verify email if needed).
- **Failure:** the exception is converted and shown as a toast:

```
FirebaseAuthException → AppException → AppFailure → "Incorrect email or password"
```

### Next time the app opens

Steps 2–5 repeat, then `auth.currentUser` is read from the phone, with no network and no password. That's why the user stays logged in.

### Where your code is today

Steps 1–4 already work in your project. Steps 6–8 don't yet: `AuthRepositoryImpl.kt` is still a placeholder and the login ViewModel has a TODO. You'll write them with auth doc 04 (explained in auth docs 02 and 03). For more detail on steps 1–5, see §4 and §5 above.

---

## 10. `FirebaseInitProvider`, simply

**In one sentence:** `FirebaseInitProvider` is a small class inside the Firebase library that starts Firebase for you, so you don't write any init code.

### 10.1 Your manifest is built from several manifests

Each library has its own `AndroidManifest.xml`. At build time, Gradle merges them all into the one that goes into your APK.

```
your AndroidManifest.xml
 + Firebase library's AndroidManifest.xml
 = the final manifest in the APK
```

That's why you don't see it in your own file. The Firebase library declares roughly this:

```xml
<provider
    android:name="com.google.firebase.provider.FirebaseInitProvider"
    android:authorities="com.example.dukkanapp.firebaseinitprovider"
    android:exported="false" />
```

### 10.2 It's a `ContentProvider`

A `ContentProvider` is normally used to share data between apps. Firebase doesn't use it for data. It uses one Android rule: **providers are created automatically when your app starts, before `Application.onCreate()`**.

```
App process starts
   ↓
FirebaseInitProvider.onCreate()   ← Android calls it, not you
   ↓
DukkanApplication.onCreate()
   ↓
MainActivity.onCreate()
```

### 10.3 What it does inside

Basically one line:

```kotlin
FirebaseApp.initializeApp(context)
```

It reads the strings generated from `google-services.json` (project id, app id, API key) and creates the `FirebaseApp`. There's no internet call.

### Why Firebase does this

- You can't forget to initialize it.
- Firebase is ready before any of your code runs, so `Firebase.auth` works anywhere.

### See it yourself

In Android Studio, open `app/src/main/AndroidManifest.xml` and click the **Merged Manifest** tab at the bottom. Search for `FirebaseInitProvider`.

> **Real-life picture:** it's like a shop's electricity switching on automatically when the door opens. You walk in (`Application.onCreate`) and the lights (`FirebaseApp`) are already on.

---

## 11. The role of `AndroidManifest.xml`, simply

**In one sentence:** `AndroidManifest.xml` is your app's ID card. It tells Android what your app contains and what it needs, before running any of your code.

### Why Android needs it

Android can't read your Kotlin files to guess what your app does. It reads the manifest to know:

- which class to start,
- which screen opens when the user taps the icon,
- which permissions the app wants.

If something isn't declared there, Android acts as if it doesn't exist.

### Your manifest, explained

```xml
<application
    android:name=".DukkanApplication"      <!-- the first of your classes to start -->
    android:icon="@mipmap/ic_launcher"     <!-- icon on the phone -->
    android:label="@string/app_name"       <!-- app name -->
    android:supportsRtl="true"             <!-- Arabic, right to left -->
    android:theme="@style/Theme.DukkanApp">

    <activity
        android:name=".MainActivity"       <!-- your screen host -->
        android:exported="true">           <!-- the system (launcher) may open it -->

        <intent-filter>
            <action android:name="android.intent.action.MAIN" />
            <category android:name="android.intent.category.LAUNCHER" />
        </intent-filter>
    </activity>
</application>
```

The `intent-filter` means: "show this app in the launcher, and open `MainActivity` when it's tapped."

### The 4 kinds of components you declare

| Component | What it is | Example |
|---|---|---|
| `activity` | A screen | `MainActivity` |
| `service` | Work with no screen | Receiving push notifications |
| `receiver` | Reacts to system events | "The phone finished restarting" |
| `provider` | Shares data, and starts early | `FirebaseInitProvider` |

### It also declares permissions

```xml
<uses-permission android:name="android.permission.INTERNET" />
```

You didn't write this one, but Firebase needs internet. Its library manifest declares it, and the merge adds it to yours.

### What you'll add later

- **Facebook login (auth doc 03 Part F):** your Facebook app ID and an activity that receives the user coming back from the browser.
- **Push notifications:** a service and the notification permission.

> **Real-life picture:** it's like the directory board at a building entrance. It lists which offices exist, where the main entrance is, and what access is needed. Android reads the board before going inside.

---

## 12. Questions and answers, simply

Short answers to questions that came up while reading this doc.

### 12.1 What is App Check and Play Integrity? (§1)

**In one sentence:** App Check makes sure requests to Firebase come from **your real app**, not from a script that copied your API key. On Android it uses **Play Integrity**, a Google service that checks the phone and the app.

> **Real-life picture:** a nightclub. The API key is the club's **address**, and everyone knows it. App Check is the **guard** at the door. Google checks the app and gives it a **ticket** (token). Firebase lets in only requests that carry a ticket.

```
Real Dukkan app ──► Google: "Real app on a real phone?" ──► "Yes, here is a ticket 🎫"
Real Dukkan app ──► Firebase + 🎫  ──► ✅ allowed
Hacker script   ──► Firebase (no ticket) ──► ❌ blocked
```

| Build | Provider | Why |
|---|---|---|
| Release (Play Store) | Play Integrity | Real check by Google |
| Debug (emulator, your phone) | Debug provider | Play Integrity fails on emulators. The debug provider prints a token in Logcat, and you register it in the console. **Never ship it in release** |

**Careful: a release build is not enough.** With the **default** settings, Play Integrity gives a ticket only to copies **installed from Google Play**. A shared APK, or a copy from Samsung Galaxy Store, Xiaomi GetApps or Amazon, gets no ticket. A phone without Google Play services gets no ticket with **any** setting. For Play installs, register the **Play App Signing** key's SHA-256, not only your upload key's.

Start in **monitor mode** (Firebase only counts good and bad requests). Switch to **enforce** (block bad requests) only after two things: almost all traffic is verified, **and** you decided what happens to installs from outside Google Play ([04 § 11](04_app_check_play_integrity.md#11-installs-outside-google-play-and-phones-without-google-play)). Setup is in [backend 01 § 1.1 and § 2.3](../backend/01_project_setup.md#11-app-check-and-play-integrity-what-a-release-build-needs). The full story: [04](04_app_check_play_integrity.md).

### 12.2 `Application.onCreate` vs `MainActivity.onCreate` (§4)

**In one sentence:** `Application.onCreate` runs **once per process**, for the whole app. `MainActivity.onCreate` runs each time the **screen** is created.

> **Real-life picture:** the Application is the **shop building**, opened once in the morning. The Activity is a **room** that can be set up again many times a day.

| | `Application.onCreate` | `MainActivity.onCreate` |
|---|---|---|
| How many times | Once per process | Many times |
| Has a UI? | No | Yes (`setContent { … }`) |
| Use it for | App-wide setup: Hilt, App Check, logging, notification channels | Building the screen: `setContent`, edge-to-edge, splash |
| In Dukkan | `DukkanApplication` (`@HiltAndroidApp`) | `MainActivity` (`@AndroidEntryPoint`) hosts all Compose screens |

| Situation | `Application.onCreate` | `MainActivity.onCreate` |
|---|---|---|
| First launch | ✅ | ✅ |
| Rotation, dark mode, language change | ❌ | ✅ (activity rebuilt) |
| Android kills the process in the background, user comes back | ✅ | ✅ |

**Rule:** code that must run **once** (e.g. installing App Check) goes in `Application`. Code that **builds the screen** goes in the Activity. Keep `Application.onCreate` fast: the user sees nothing until it finishes.

### 12.3 What is `FirebaseInstallations` for? (§5.3)

**In one sentence:** it gives an **ID for this app install on this phone**, stable until uninstall or clear data.

> **Real-life picture:** a hotel. The **user (`uid`)** is the guest. The **installation ID** is a room key card. One guest can have several cards (phone, tablet).

```
User Ahmed (uid = "u123")
 ├── Samsung phone → installation "fA3dQ…"
 └── Tablet        → installation "kP9zL…"
```

**Why Dukkan needs it:** push notifications. Each device is saved as `users/{uid}/devices/{installationId}` with its FCM token.

- **No duplicates:** the same phone overwrites its own document.
- **Clean logout:** delete only this device's document. Other devices keep receiving notifications.

| Situation | Same ID? |
|---|---|
| Restart, update, logout and login again | ✅ same |
| Uninstall + reinstall, clear data, new phone | ❌ new |

| ID | Identifies | Changes when |
|---|---|---|
| `uid` | The **person** | Never |
| Installation ID | This **install on this phone** | Reinstall or clear data |
| FCM token | The **address** for push notifications | Can refresh any time, so we store it **inside** the installation document |

It needs no permission and holds no personal data.

### 12.4 What is `viewModelScope`, and does it run on the main thread? (§6.3)

**`viewModelScope`** is a place to launch coroutines that belongs to a ViewModel. When the ViewModel is destroyed, all its coroutines are **cancelled automatically**.

**Yes, it runs on the main thread** (`Dispatchers.Main.immediate`). Firebase still doesn't freeze the screen, because `await()` **suspends**, it doesn't **block**:

| Word | Meaning | Real-life picture |
|---|---|---|
| **Block** | The thread waits and does nothing else. Screen freezes ❌ | You stand at the oven for 20 minutes. No one serves customers |
| **Suspend** | The coroutine pauses, the thread is free ✅ | You set a timer and serve customers. You come back when it rings |

```kotlin
viewModelScope.launch {          // main thread
    showSpinner()                // 1. main: show loading
    val user = auth
        .signInWithEmailAndPassword(e, p)
        .await()                 // 2. pause ⏸ main thread is FREE, Firebase works on its own thread
    goToHome(user)               // 3. back on main ▶ when the result arrives
}
```

```
Main thread:     [show spinner] ─ free (draws UI, taps…) ─ [go to Home]
Firebase thread:                [network call ...........]
```

**Why not `Dispatchers.IO`?** IO is for **blocking** code (big file reads, old Java libraries). Firebase already works on its own threads, so moving to IO just means waiting on another thread, which adds nothing.

### 12.5 What are a certificate, SHA-1 and SHA-256? (§8)

| Term | Simple meaning | Secret? |
|---|---|---|
| **Certificate (keystore)** | Your **stamp**. Every APK must be stamped (signed) before Android installs it | 🔒 Yes: the file and its password |
| **SHA-1 / SHA-256** | The **fingerprint** of the stamp: a short code that identifies it without revealing it. SHA-256 is longer and newer; Firebase wants both | ✅ No, public |

> **Real-life picture:** your **hand** is the certificate, and you keep it. Your **fingerprint** is the SHA. You can give the fingerprint to the police (Firebase) so they recognize you, but nobody can rebuild your hand from it.

**Why signing exists:** it proves who made the APK, and an update must have the same stamp. So nobody can publish a fake "Dukkan" update over yours.

**Why Firebase needs the SHA:** before Google sign-in, Google compares the APK's fingerprint with the list in Firebase:

```
APK SHA = 5E:8F:…  in the list? ✅ → Google sign-in works
APK SHA = 9A:11:…  in the list? ❌ → error [28444] "Developer console is not set up correctly"
```

| Forgot to add… | What breaks |
|---|---|
| Debug SHA of your PC | Google login when you run from Android Studio |
| Upload SHA | Google login in builds you sign yourself |
| Play App Signing SHA | Google login **for real users** from the Play Store |

**Get your debug SHA:** run `./gradlew signingReport` from the project root, copy `SHA1` and `SHA-256` under `Variant: debug`, add them in Project settings → Your apps → **Add fingerprint**, then download `google-services.json` again.

---

## Check

- [ ] I can explain why the API key in `google-services.json` is not a secret.
- [ ] I know which `oauth_client` type becomes `R.string.default_web_client_id`, and why my current JSON doesn't have it yet.
- [ ] I know why our Firebase dependencies have no version, and that `-ktx` imports are gone in BoM 34.
- [ ] I can draw the start-up order: `FirebaseInitProvider` → `Application` → first injection creates `FirebaseAuth`.
- [ ] I know `Firebase.auth === FirebaseAuth.getInstance()` and that settings / `useEmulator` must run before first use.
- [ ] I know `await()` throws the Firebase exception, and that cancelling my coroutine does not cancel the Firebase task.
- [ ] I know why `CancellationException` is rethrown in `guardException`.
- [ ] I know which SHA fingerprints I must register and why.
- [ ] I can explain what `FirebaseInitProvider` does and why I never call `initializeApp`.
- [ ] I can explain what the manifest declares and how library manifests get merged into mine.
- [ ] I can explain what App Check with Play Integrity protects, and why the debug provider never ships.
- [ ] I know what belongs in `Application.onCreate` vs `MainActivity.onCreate`.
- [ ] I know what the installation ID is and why it is the document id in `devices/`.
- [ ] I can explain why `await()` in `viewModelScope` doesn't freeze the UI.