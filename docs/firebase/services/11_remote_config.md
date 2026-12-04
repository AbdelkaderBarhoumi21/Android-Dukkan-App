# 11: Remote Config

**You write no project code in this doc.** You learn how Remote Config works inside: the **instance**, the three sets of values it keeps (**defaults**, **fetched**, **active**), what `fetch()`, `activate()` and `fetchAndActivate()` really do, **real-time updates** and how to wrap them in a `Flow`, **throttling**, **every exception**, and where Remote Config sits in our Clean Architecture.

[Backend 00 § 2](../backend/00_README.md#2-firebase-products-we-use-and-why) lists Remote Config as optional for Dukkan (feature flags, minimum app version, display-only text). The free-delivery threshold is **not** in Remote Config: it lives only in Firestore (`zones/{zoneId}.freeDeliveryThreshold`), so the cart screen and the server can never disagree. This doc explains the product, so you can build that part when you decide to.

Snippets use the BoM 34 style (no `-ktx` modules):

```kotlin
import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.remoteConfig            // Firebase.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings     // builder DSL
import kotlinx.coroutines.tasks.await
```

Gradle (version from the BoM): `implementation("com.google.firebase:firebase-config")`. Add a `firebase-config` alias next to the others in `libs.versions.toml` ([backend 01 § 2.1](../backend/01_project_setup.md) already lists it as optional).

> Checked against firebase.google.com/docs/remote-config on 2026-12-04. Limits and console screens change: when this doc says "check the docs", do it.

---

## Why

- Some values change more often than you release: "card payments are coming soon", the home banner text, "this version is too old, please update". Without Remote Config, each change is a new APK, a new review, and weeks until everyone updates.
- Remote Config values are **public and not trusted**. Anyone can read them, and a modified app can ignore them. If you don't know this, you'll use it for something that must be secure.
- Fetching is **throttled** and can be **slow** (the default timeout is one minute). If you wait for it at app start, the splash screen hangs on a bad network.

---

## Start here: the simple version

### A. The everyday picture: the shop's notice board

| Shop | Remote Config |
|---|---|
| The **printed signs** that came with the shop | **In-app defaults** (in the APK) |
| The manager writes a **new notice** at head office | You **publish** a template in the console |
| An employee **brings the new notices** to the shop | **`fetch()`**: downloads values to the phone (not shown yet) |
| The employee **pins them on the board** | **`activate()`**: the new values become the ones your code reads |
| If the head office is closed, the old notices stay up | Offline: the last active values (or the defaults) stay |
| A customer can **read** every notice | Every value is **visible** to anyone who has the app |
| A notice saying "prices are 10 TND" doesn't change the till | Remote Config **can't enforce** anything. The server must |

### B. Three sets of values on the phone

```
            APK                      Firebase server
     ┌───────────────┐            ┌────────────────────┐
     │ defaults      │            │ template you        │
     │ (your code)   │            │ published           │
     └──────┬────────┘            └─────────┬──────────┘
            │                    fetch()    │
            │                 ┌─────────────▼─────────┐
            │                 │ FETCHED (on disk,     │
            │                 │ waiting, not used)    │
            │                 └─────────────┬─────────┘
            │                    activate() │
            │                 ┌─────────────▼─────────┐
            └───── fallback ──│ ACTIVE (on disk,      │◄── getBoolean("…")
                              │ what getters return)  │    getLong("…")
                              └───────────────────────┘
```

| Set | Where it comes from | When your getters see it |
|---|---|---|
| **Defaults** | `setDefaultsAsync(...)` in your code | When the key has no active remote value |
| **Fetched** | `fetch()` | **Never directly.** Only after `activate()` |
| **Active** | `activate()` copies fetched → active | Immediately, and after app restarts (it's saved on disk) |

### C. Local or server?

| Call | Where it runs | Can fail? | Needs `await()`? |
|---|---|---|---|
| `Firebase.remoteConfig` | Phone | No | No |
| `getBoolean`, `getLong`, `getString`, `getDouble`, `getValue` | Phone (memory) | No (returns a fallback) | No |
| `setDefaultsAsync`, `setConfigSettingsAsync`, `activate`, `ensureInitialized`, `reset` | Phone (writes/reads disk on a background thread) | Rarely | Yes (`Task`) |
| `fetch()`, `fetchAndActivate()` | **Server** (unless the minimum interval hasn't passed, then it's local) | **Yes** | **Yes** |
| `addOnConfigUpdateListener` | Opens a **long-lived connection** to the server | Errors come to a callback | No |

### D. Good and bad uses for a shop app

| ✓ Good | ✗ Bad |
|---|---|
| Feature flags: `cardPaymentsEnabled` (Konnect "Soon" → live) | Secrets: API keys, Konnect secrets, admin passwords |
| Minimum supported app version (force update) | Prices, discounts, coupon values that the **server must trust** |
| Banner text, "Free delivery over 30 TND" **as display text** | Who is allowed to do what (that's rules and custom claims) |
| UI thresholds: "Only N left" (`lowStockThreshold`) | Anything that changes every minute (that's Firestore) |
| Turning off a broken feature quickly (kill switch) | Per-user data (that's Firestore) |

**Rule:** if a modified app reading a fake value could **cost money or leak data**, it doesn't belong in Remote Config. Remote Config may **show** "free delivery over 30 TND". The `placeOrder` function decides the real delivery fee from server data.

### How it works, step by step: the admin turns on card payments

```text
IN THE APK      defaults: cardPaymentsEnabled = false
                   ↓
APP START       data source setup: settings + defaults + ensureInitialized()
                   ↓
                repository reads the ACTIVE values (or the defaults) → AppConfig
                   ↓  instant, no network
                payment screen: "Card: Soon"

CONSOLE         the admin sets cardPaymentsEnabled = true and publishes

IN BACKGROUND   refresh() → fetchAndActivate()
                   ↓  server: new values → FETCHED → activate() → ACTIVE
                (or a real-time update: the SDK fetches by itself, we call activate())
                   ↓
                repository emits a new AppConfig(cardPaymentsEnabled = true)
                   ↓
                payment screen: the card option is shown
```

1. The APK contains **defaults**. Here `cardPaymentsEnabled = false`, so a new install with no network still works.
2. At app start, the data source sets the settings and the defaults once. The repository reads the **active** values. On the very first start there are none, so it uses the defaults. This is instant: the screen never waits for the network.
3. Amira opens the payment step. The ViewModel gets an `AppConfig` from the repository, never from Remote Config. The card option shows "Soon".
4. An **admin** changes `cardPaymentsEnabled` to `true` in the console and publishes.
5. In the background, the app calls `refresh()`, which calls `fetchAndActivate()`. The **fetch** downloads the new values. The **activate** makes them the ones our getters return. If the fetch fails (no network, throttled), the old active values simply stay.
6. With **real-time updates** (§ 7), the server tells the app at once. The SDK fetches by itself, and our data source calls `activate()`.
7. The repository emits a new `AppConfig`, and the payment screen shows the card option. Without real-time, Amira sees it the next time a screen reads the config, or at the next start.

### E. What to remember

1. Getters are instant and never fail: they fall back to defaults.
2. `fetch()` downloads, `activate()` applies. `fetchAndActivate()` does both.
3. Never block app start waiting for the network. Use what's active, refresh in the background.
4. Short fetch intervals in release get you **throttled**.
5. The ViewModel never touches Remote Config: a repository gives it typed domain values.

---

## 1. The objects at a glance

| Class | What it is | You get it from |
|---|---|---|
| `FirebaseRemoteConfig` | The entry point. One per `FirebaseApp`. Holds defaults, fetched and active values, settings | `Firebase.remoteConfig` |
| `FirebaseRemoteConfigSettings` | Fetch interval and fetch timeout | `remoteConfigSettings { … }` |
| `FirebaseRemoteConfigValue` | One value + where it came from (`source`) | `remoteConfig.getValue("key")` or `remoteConfig["key"]` |
| `FirebaseRemoteConfigInfo` | Status: last fetch time, last fetch status, settings | `remoteConfig.info` |
| `ConfigUpdateListener` | Callback for real-time updates: `onUpdate`, `onError` | You implement it |
| `ConfigUpdate` | What changed: `updatedKeys: Set<String>` | Passed to `onUpdate` |
| `ConfigUpdateListenerRegistration` | Handle to stop listening: `remove()` | Returned by `addOnConfigUpdateListener` |
| `CustomSignals` | Your own key/values for targeting (e.g. the in-app language) | `customSignals { put(…) }` |
| `FirebaseRemoteConfigException` (+ 3 subclasses) | Errors (§ 8) | Thrown by `await()` or passed to `onError` |

---

## 2. The instance: `FirebaseRemoteConfig`

```kotlin
val remoteConfig: FirebaseRemoteConfig = Firebase.remoteConfig
```

| Line part | Meaning |
|---|---|
| `Firebase` | The default `FirebaseApp` ([services 01 § 4](01_firebase_core.md#4-how-firebase-starts-firebaseapp)) |
| `.remoteConfig` | Extension property in `com.google.firebase.remoteconfig`. Same as `FirebaseRemoteConfig.getInstance()`. **One instance per `FirebaseApp`**, created on first access, then reused. Throws `IllegalStateException` only if no `FirebaseApp` exists (never in our app) |

### 2.1 What the instance holds

| Inside | Where | Survives a restart? |
|---|---|---|
| Defaults | Disk + memory | Yes, but you set them again on every start anyway |
| Fetched values (not active yet) | Disk | Yes |
| Active values | Disk + memory | **Yes.** So the second launch already has last session's values, offline |
| Settings (interval, timeout) | Disk | Yes |
| Last fetch time and status | Disk | Yes. That's how the minimum interval works across restarts |

### 2.2 `ensureInitialized()`

```kotlin
val info: FirebaseRemoteConfigInfo = remoteConfig.ensureInitialized().await()
```

On creation, the instance loads its saved values from disk **in the background**. `ensureInitialized()` returns a `Task` that finishes when that load is done. Getters called before that may have to wait for the disk (or return defaults). Calling `ensureInitialized().await()` once before the first read keeps that wait **off the main thread**.

### 2.3 Threads

| What | Thread |
|---|---|
| Getters | The caller's. They read memory, so the main thread is fine once initialized |
| `fetch`, `activate`, `setDefaultsAsync`, disk work | Firebase's background executors |
| `ConfigUpdateListener.onUpdate` / `onError` | A **background** thread. Don't touch UI there; send the value into a `Flow` (§ 7) |
| `await()` | Suspends, never blocks ([services 01 § 6.3](01_firebase_core.md#63-threads-no-dispatchersio-needed)) |

---

## 3. Defaults

Defaults are the values your app uses when it has **never** fetched (first launch, offline), and for keys the server doesn't send. **Every key you read must have a default.**

### 3.1 From a map

```kotlin
remoteConfig.setDefaultsAsync(
    mapOf(
        "cardPaymentsEnabled" to false,
        "minSupportedVersionCode" to 1L,
        "lowStockThreshold" to 3L,
        "homeBannerJson" to "",
    )
).await()
```

| Line | Why |
|---|---|
| `mapOf(...)` | Key → default. The reference says values must be `Boolean`, `Long`, `Double`, `String` or `ByteArray` |
| `1L`, `3L` | **`Long`, not `Int`**. `3` alone is an `Int`, which is not in that list |
| `.await()` | Defaults are written to disk in the background. Wait before reading, or the first read may miss them |

### 3.2 From an XML file

`app/src/main/res/xml/remote_config_defaults.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<defaultsMap>
    <entry>
        <key>cardPaymentsEnabled</key>
        <value>false</value>
    </entry>
    <entry>
        <key>lowStockThreshold</key>
        <value>3</value>
    </entry>
</defaultsMap>
```

```kotlin
remoteConfig.setDefaultsAsync(R.xml.remote_config_defaults).await()
```

You can download this file from the console (Remote Config → menu → download defaults, ".xml for Android") or from the REST API with `?format=XML`.

### 3.3 Map or XML?

| | Map in Kotlin | XML |
|---|---|---|
| Keys | Constants in one Kotlin object, used by both the defaults and the getters: a typo can't hide | Strings typed twice (XML + Kotlin) |
| Types | Checked by the compiler | Everything is text |
| Unit tests (JVM) | Can read the defaults directly | Need Android resources |
| Sync with console | By hand | Downloadable |

**For Dukkan: the map**, built from a `RemoteConfigKeys` / defaults object in the data layer (§ 9). The keys and their defaults live next to each other, and tests can check every key has a default.

---

## 4. Settings

```kotlin
remoteConfig.setConfigSettingsAsync(
    remoteConfigSettings {
        minimumFetchIntervalInSeconds = if (BuildConfig.DEBUG) 60 else 12 * 60 * 60
        fetchTimeoutInSeconds = 10
    }
).await()
```

| Setting | Default | Meaning |
|---|---|---|
| `minimumFetchIntervalInSeconds` | **12 hours** (43,200 s) | A `fetch()` sooner than this after the last **successful** fetch doesn't call the server: it reuses the last fetched values and succeeds |
| `fetchTimeoutInSeconds` | **60 seconds** ("Remote Config's one-minute timeout") | Connection and read timeout of one fetch |

| Build | Suggested interval | Why |
|---|---|---|
| Debug | 0–60 s | You want to see console changes quickly. If you restart a lot you may still get throttled (§ 6) |
| Release | Hours (the default 12 h is fine) | Each fetch is a server call per phone. With real-time updates (§ 7) you get urgent changes anyway |

**`fetchTimeoutInSeconds = 10`:** a fetch at app start should give up quickly on a bad network. The values you already have are good enough.

---

## 5. Fetch and activate

### 5.1 `fetch()`

```kotlin
remoteConfig.fetch().await()                  // uses the settings' minimum interval
remoteConfig.fetch(0).await()                 // ignores it for this call (debug tools only)
```

- **Server:** returns the template values **for this app instance** (after applying conditions, § 10). Values go to the **fetched** set. Your getters don't change.
- **Return:** `Unit` (`Task<Void>`).
- **Inside the interval:** no network, success, nothing new.

### 5.2 `activate()`

```kotlin
val changed: Boolean = remoteConfig.activate().await()
```

- **Phone only.** Copies the fetched set into the active set.
- `true`: this call activated new values. `false`: the fetched values were already active.
- From now on, getters return the new values, **even in code that already read the old ones**: nothing is pushed to the UI by itself. That's why the repository re-reads and emits (§ 9).

### 5.3 `fetchAndActivate()`

```kotlin
val changed: Boolean = remoteConfig.fetchAndActivate().await()
```

`fetch()`, then `activate()` if the fetch succeeded.

| Result | Meaning |
|---|---|
| `true` | New values fetched **and** activated |
| `false` | Nothing new: the fetched values were already active (often: inside the minimum interval) |
| Throws | The **fetch** failed (§ 8). **Nothing is activated**, the old active values stay |

### 5.4 Three loading strategies (from the Firebase "loading" guide)

| Strategy | How | Good for | Risk |
|---|---|---|---|
| **Fetch and activate on load** | `fetchAndActivate()` at start, UI reads values when it returns | Values that don't change the screen dramatically | The screen may change a moment after it appeared |
| **Activate behind a loading screen** | Show a loader, `fetchAndActivate()` **with a short timeout**, then continue | A/B tests that must not switch mid-session | Slow start on bad networks. Needs a timeout |
| **Load for next startup** | At start, use what's active; `fetch()` in the background; `activate()` on the **next** start | The fastest start | A change reaches users one launch later |

**For Dukkan:** start with what's **active** (instant), `fetchAndActivate()` in the background, and use **real-time updates** (§ 7) for changes that matter now (force update, kill switch). Never put a network fetch on the splash path.

The best-practices page also says: don't fetch on every screen, tab or resume. Fetch at start (the interval protects you), and on meaningful events like sign-in.

---

## 6. Throttling

If the app fetches too often, the server refuses and the SDK throws **`FirebaseRemoteConfigFetchThrottledException`**.

```kotlin
catch (e: FirebaseRemoteConfigFetchThrottledException) {
    val retryAfter: Long = e.throttleEndTimeMillis   // epoch millis: don't fetch before this
}
```

| Fact | Detail |
|---|---|
| The exact limit | **Not published** in the current docs we checked. Before SDK 17.0.0 it was 5 fetches per 60 minutes. The docs say throttling is unlikely in production, mostly hit during development |
| What causes it | Interval 0 in a build used a lot; fetching in a loop or on every screen |
| Effect | That fetch fails; active values stay. `info.lastFetchStatus == LAST_FETCH_STATUS_THROTTLED` |
| Real-time updates | Their automatic fetch **bypasses** the minimum interval (SDK 21.3.0+, which our BoM includes) |

---

## 7. Real-time updates

### 7.1 How it works

- `addOnConfigUpdateListener(...)` opens **one HTTP connection** to the Remote Config backend. The server keeps it open until you publish a new template.
- When you publish, the server sends an "invalidation" message. The SDK then **fetches automatically**, ignoring the minimum interval and the cache.
- If the new values change anything **for this app instance**, `onUpdate` is called with `updatedKeys`. If nothing visible changed, nothing is called.
- **It does not activate.** You call `activate()` (or wait for the next start).
- The connection is kept **only while the app is in the foreground**. It stops in the background and restarts on return. Removing the last listener closes it.
- Limit: 20 million concurrent connections **per project**. Above that, the SDK falls back to normal fetches. Not a concern for Dukkan.
- Needs the "Firebase Remote Config Realtime API" enabled in the Cloud project (normally on for Firebase projects; check it if updates never arrive).

### 7.2 The listener

```kotlin
val registration: ConfigUpdateListenerRegistration =
    remoteConfig.addOnConfigUpdateListener(object : ConfigUpdateListener {
        override fun onUpdate(configUpdate: ConfigUpdate) {
            val keys: Set<String> = configUpdate.updatedKeys
            remoteConfig.activate()
        }
        override fun onError(error: FirebaseRemoteConfigException) {
            // error.code: CONFIG_UPDATE_STREAM_ERROR, …
        }
    })
// later
registration.remove()
```

`updatedKeys` includes added, removed and changed keys, and also metadata/source changes (e.g. personalization info).

### 7.3 Wrapping it in a `Flow` with `callbackFlow`

Same pattern as the Auth state flow in [services 02 § 2.4](02_authentication.md#24-listening-to-sign-in--sign-out):

```kotlin
fun FirebaseRemoteConfig.configUpdateFlow(): Flow<ConfigUpdate> = callbackFlow {   // 1
    val registration = addOnConfigUpdateListener(object : ConfigUpdateListener {   // 2
        override fun onUpdate(configUpdate: ConfigUpdate) {
            trySend(configUpdate)                                                  // 3
        }
        override fun onError(error: FirebaseRemoteConfigException) {
            close(error)                                                           // 4
        }
    })
    awaitClose { registration.remove() }                                           // 5
}
```

| Line | Why |
|---|---|
| 1 `callbackFlow { }` | Turns a callback API into a cold `Flow`. The block runs when someone collects |
| 2 `object : ConfigUpdateListener` | The interface has **two** methods, so it can't be a lambda |
| 3 `trySend(configUpdate)` | Called on a background thread; `trySend` is thread-safe and never suspends. `callbackFlow` has a buffer, so a burst of updates isn't lost |
| 4 `close(error)` | Ends the flow **with the real exception**. The collector (our `guardException()` / repository) decides what to do |
| 5 `awaitClose { registration.remove() }` | Keeps the flow alive until the collector stops, then removes the listener. Without `awaitClose`, `callbackFlow` throws `IllegalStateException`; without `remove()` you leak the listener and keep the connection open |

**The SDK already has one:** `val FirebaseRemoteConfig.configUpdates: Flow<ConfigUpdate>`. In its source, `onError` calls `cancel(message, cause = error)`, so the flow ends with a **`CancellationException`**. Our `Flow.guardException()` treats `CancellationException` as normal cancellation, so the error would **disappear silently**. Writing your own (above) with `close(error)` gives a real exception that the pipeline can see. Either way: when the flow ends, the app keeps its active values; real-time updates resume at the next collection.

---

## 8. Every exception

Hierarchy:

```
FirebaseException
└── FirebaseRemoteConfigException              code: FirebaseRemoteConfigException.Code
    ├── FirebaseRemoteConfigClientException      problem on the phone side (no network, timeout, bad response)
    ├── FirebaseRemoteConfigServerException      the server answered with an error (httpStatusCode)
    └── FirebaseRemoteConfigFetchThrottledException   too many fetches (throttleEndTimeMillis)
```

| Exception | From | When | What the app should do |
|---|---|---|---|
| `FirebaseRemoteConfigFetchThrottledException` | `fetch`, `fetchAndActivate` | Too many fetches (§ 6) | Nothing visible. Keep values, don't retry before `throttleEndTimeMillis` |
| `FirebaseRemoteConfigClientException` | `fetch`, `fetchAndActivate` | Offline, timeout, unreadable response. The network cause is usually inside `cause` (e.g. an `IOException`) | Nothing visible. Keep values |
| `FirebaseRemoteConfigServerException` | `fetch`, `fetchAndActivate` | Server error (`httpStatusCode`, e.g. 5xx) | Nothing visible. Keep values |
| `FirebaseRemoteConfigException`, `code = CONFIG_UPDATE_STREAM_ERROR` | `onError` | Can't connect to the real-time backend | Keep values; real-time resumes later |
| `… code = CONFIG_UPDATE_MESSAGE_INVALID` | `onError` | Unreadable real-time message | Same |
| `… code = CONFIG_UPDATE_NOT_FETCHED` | `onError` | An update was announced, but the automatic fetch failed | Same |
| `… code = CONFIG_UPDATE_UNAVAILABLE` | `onError` | Real-time backend unavailable | Same |
| `… code = UNKNOWN` | `onError` | Anything else | Same |
| `IllegalArgumentException` | `FirebaseRemoteConfigValue.asBoolean()` / `asLong()` / `asDouble()` | The text can't be converted (e.g. `"yes please"` as a Long) | A bug in the published template. Use the typed getters (below) or catch it in the mapper |
| `IllegalStateException` | `getInstance()` | No `FirebaseApp` | Never in our app |

**Getters never throw.** `remoteConfig.getLong("lowStockThreshold")` with a non-number active value falls back to the **default**, then to the **static** value (`0`). Only the `as…()` methods on a `FirebaseRemoteConfigValue` throw.

**Offline:**

| Situation | Result |
|---|---|
| First launch, offline | Getters return your **defaults**. `fetch` throws `ClientException` |
| Later launch, offline | Getters return the **last active** values (saved on disk) |
| Offline but inside the minimum interval | `fetch()` **succeeds** without network (reuses the last fetch) |
| Real-time, offline | `onError` or simply no updates; nothing breaks |

### 8.1 Where it lands in our error pipeline (a proposal, not code yet)

Today `AppFirebaseExceptionMapper` doesn't know Remote Config. All its exceptions fall to `else` → `AppException.Unexpected` → `AppFailure.Unknown` → **reported** and a "Something went wrong" toast. That would be wrong: a failed config fetch is **normal** (offline, throttled), and the user can't do anything about it.

Suggested mapping:

| Exception | `AppException` | `AppFailure` | Toast? | Reported? |
|---|---|---|---|---|
| `FirebaseRemoteConfigFetchThrottledException` | `Network.TooManyRequests` | `Network.RateLimited` | **No** (background work) | No |
| `FirebaseRemoteConfigClientException` | `Network.NoConnection` (look at `cause`) | `Network.NoConnection` | No | No |
| `FirebaseRemoteConfigServerException` | `Network.Timeout` / a service-unavailable case | `Network.ServiceUnavailable` | No | No |
| Real-time `onError` codes | not mapped: the repository stops listening and keeps values | — | No | Optional: log once |
| `IllegalArgumentException` from parsing | caught **in the mapper** (§ 9.3), value replaced by the default | — | No | Yes, once: someone published a bad value |

The important rule is not in the mapper but in the **repository**: a config refresh **never** turns into a toast. It returns `AppResult` only so the caller can log it.

---

## 9. How it fits our architecture

Remote Config is a **data source** like Firestore: it reads remote data. So it follows the same layers as everything else ([backend 13](../backend/13_android_integration.md)).

```
presentation   HomeViewModel ──► observes AppConfig (domain model) through a use case
                    ▲
domain         AppConfigRepository (interface) · AppConfig · ObserveForcedUpdateUseCase
                    ▲
data           AppConfigRepositoryImpl ──► RemoteConfigDataSource ──► FirebaseRemoteConfig
                                               (keys, defaults, raw values)
core/di        FirebaseModule: @Provides @Singleton FirebaseRemoteConfig = Firebase.remoteConfig
```

### 9.1 Why the ViewModel never reads Remote Config

| If the ViewModel called `remoteConfig.getBoolean("cardPaymentsEnabled")` | With a repository |
|---|---|
| String keys spread over many screens: a typo silently returns `false` | Keys live in **one** data-layer object |
| Raw `Long` millimes, raw JSON strings in the UI | Typed domain values (`AppConfig`, money as millimes from [backend 02](../backend/02_data_modeling_rules.md)) |
| ViewModel tests need Firebase | Tests use a fake `AppConfigRepository` |
| No updates: the screen keeps the value it read once | The repository emits a new `AppConfig` after each activation |
| Switching provider (e.g. to a Firestore `config` doc) touches every screen | Only the data layer changes |

### 9.2 The data source (sketch)

```kotlin
class RemoteConfigDataSource @Inject constructor(
    private val remoteConfig: FirebaseRemoteConfig,
) {
    private val setupMutex = Mutex()
    private var isSetUp = false

    private suspend fun ensureSetUp() = setupMutex.withLock {                 // 1
        if (isSetUp) return@withLock
        remoteConfig.setConfigSettingsAsync(RemoteConfigDefaults.settings).await()
        remoteConfig.setDefaultsAsync(RemoteConfigDefaults.values).await()
        remoteConfig.ensureInitialized().await()
        isSetUp = true
    }

    suspend fun activeValues(): AppConfigDto = guardException {              // 2
        ensureSetUp()
        AppConfigDto(
            minSupportedVersionCode = remoteConfig.getLong(RemoteConfigKeys.MIN_SUPPORTED_VERSION_CODE),
            cardPaymentsEnabled = remoteConfig.getBoolean(RemoteConfigKeys.CARD_PAYMENTS_ENABLED),
            lowStockThreshold = remoteConfig.getLong(RemoteConfigKeys.LOW_STOCK_THRESHOLD),
            homeBannerJson = remoteConfig.getString(RemoteConfigKeys.HOME_BANNER_JSON),
        )
    }

    suspend fun fetchAndActivate(): Boolean = guardException {               // 3
        ensureSetUp()
        remoteConfig.fetchAndActivate().await()
    }

    fun updates(): Flow<Unit> = remoteConfig.configUpdateFlow()              // 4
        .map { remoteConfig.activate().await() }
        .map { }
        .guardException()
}
```

| Part | Why |
|---|---|
| 1 `ensureSetUp()` with a `Mutex` | Settings and defaults are async (`Task`s). They must be finished **before** the first fetch or read. The mutex makes sure two callers don't run it twice. It runs once per process |
| 2 `activeValues()` | Reads the **active** set only. Instant after setup. Returns a DTO with raw types: the data layer doesn't decide meaning |
| 3 `fetchAndActivate()` | The only server call. Wrapped in `guardException` like every Firebase call ([services 01 § 6.4](01_firebase_core.md#64-cancellationexception-must-escape)) |
| 4 `updates()` | Real-time: activate on each update, then tell the repository "re-read". The `Flow.guardException()` turns `onError` into an `AppException` |
| No `Context`, no `BuildConfig` reading here except through `RemoteConfigDefaults` | Keeps the class small: one job |

### 9.3 The repository (sketch)

```kotlin
interface AppConfigRepository {
    fun observeConfig(): Flow<AppConfig>        // never fails: defaults at worst
    suspend fun refresh(): AppResult<Boolean>   // for logging only, never a toast
}

class AppConfigRepositoryImpl @Inject constructor(
    private val dataSource: RemoteConfigDataSource,
    private val failureMapper: AppFailureMapper,
) : AppConfigRepository {

    override fun observeConfig(): Flow<AppConfig> = flow {
        emit(currentConfig())                                         // a
        dataSource.updates()
            .catch { /* real-time stopped: keep the last values */ }  // b
            .collect { emit(currentConfig()) }                        // c
    }.distinctUntilChanged()                                          // d

    override suspend fun refresh(): AppResult<Boolean> =
        failureMapper.guardFailure { dataSource.fetchAndActivate() }

    private suspend fun currentConfig(): AppConfig =                  // e
        failureMapper.guardFailure { dataSource.activeValues() }
            .getOrNull()?.toDomain()
            ?: AppConfig.DEFAULT
}
```

| Part | Why |
|---|---|
| a | The first value is **immediate** (active or default). The screen never waits for the network |
| b | If real-time fails, the inner flow just ends. We **don't** emit defaults here: that would undo good values the user already sees. (`catch` doesn't catch the collector's own cancellation, so structured concurrency still works) |
| c | Each real-time activation emits a fresh `AppConfig` |
| d | `refresh()` and real-time can produce the same values; don't redraw for nothing |
| e `currentConfig()` | Reading can only fail in setup (very rare). Then: safe defaults. Config must **never** break a screen. `AppConfig.DEFAULT` is built from the same defaults object as the data source |
| `refresh()` returns `AppResult` | Follows the project rule (repositories don't throw). The caller logs a failure, never shows it |

`toDomain()` is where meaning and **validation** live: parse `homeBannerJson` (`{"ar": "…", "fr": "…", "en": "…"}`), reject a negative `lowStockThreshold`, fall back to the default on bad data. It's a pure function, so it gets plain JVM unit tests.

### 9.4 Example: the forced update

```kotlin
class ObserveForcedUpdateUseCase @Inject constructor(
    private val repository: AppConfigRepository,
    private val appVersion: AppVersionProvider,          // wraps BuildConfig.VERSION_CODE
) {
    operator fun invoke(): Flow<Boolean> = repository.observeConfig()
        .map { it.minSupportedVersionCode > appVersion.versionCode }
        .distinctUntilChanged()
}
```

- The start ViewModel collects it **in parallel** with the normal start logic. `true` → a blocking "Please update Dukkan" screen with a button to the store.
- **Which store?** Dukkan will ship on several stores ([auth 01 Part B](../auth/01_console_setup.md#part-b-debug-vs-release-keys-sharing-an-apk-other-stores-do-this-later)). The update link must match where the user installed from (Play, Galaxy Store, a download page for a shared APK). Keep the links in the app (per channel or by checking the installer), not one Remote Config URL.
- **It's not security.** A modified APK can skip the screen. It's for honest users on old versions. It also helps App Check: forcing old versions out removes "outdated client" traffic before you enforce ([services 04 § 9.4](04_app_check_play_integrity.md#94-a-safe-rollout-plan-for-dukkan)).

### 9.5 When to call `refresh()`

| Moment | Why |
|---|---|
| App start, in an app-wide coroutine (not on the splash path) | The minimum interval makes this cheap: usually no network |
| After sign-in | A good "meaningful event" (best-practices guide), and custom signals may have changed |
| Never on every screen / resume | Throttling, battery |

---

## 10. Conditions, percentiles, personalization (briefly)

In the console, each parameter has a **default value** and optional **conditional values**. The server picks the value per app instance when it answers a fetch.

| Condition type (client) | Example for Dukkan |
|---|---|
| App version | `minSupportedVersionCode` different for old builds; a value only for debug builds (if you add a `-debug` version-name suffix) |
| Platform | Android only (the team app is a separate Firebase app) |
| Country/region, device language | Careful: see below |
| User in random percentile | Turn `cardPaymentsEnabled` on for 10 % first. Stable per install |
| Custom signals | `app_language = "ar"` from our own language setting |
| Analytics audiences / user properties, first open | Need Google Analytics in the app (we don't have it yet) |

- **Precedence:** the first matching condition in the console's priority order wins; otherwise the parameter's default value; if the parameter is set to "use in-app default" (or doesn't exist), your **in-app default**; if you have none, the **static** value (`false`, `0`, `0.0`, `""`).
- **Language pitfall:** the "device language" condition uses the **phone's** language. Dukkan lets the user pick ar/fr/en in the app, which can differ. Either put all languages in one value (`homeBannerJson` with `ar`/`fr`/`en`) and pick in `toDomain()`, or send the app language as a **custom signal**: `remoteConfig.setCustomSignals(customSignals { put("app_language", "fr") }).await()`, then fetch.
- **Personalization** (an ML model picks the best value per user for a goal) and **A/B Testing** both need Google Analytics. **Rollouts** release a change to a growing percentage. Not for v1.

**Value source** tells you which of the three sets a value came from, handy in a debug screen:

```kotlin
val value: FirebaseRemoteConfigValue = remoteConfig["cardPaymentsEnabled"]
when (value.source) {
    FirebaseRemoteConfig.VALUE_SOURCE_REMOTE -> "server"     // 2
    FirebaseRemoteConfig.VALUE_SOURCE_DEFAULT -> "in-app"    // 1
    FirebaseRemoteConfig.VALUE_SOURCE_STATIC -> "none"       // 0: no default! a bug
    else -> "?"
}
```

**Limits** (parameters page): up to 3,000 parameters, 2,000 conditions, keys up to 256 characters (start with a letter or `_`), and 1,000,000 characters for all values together. Remote Config has no usage fee today (check the pricing page). It works on the Spark plan.

---

## 11. Other methods you may meet

| Method | What it does | Dukkan |
|---|---|---|
| `getAll(): Map<String, FirebaseRemoteConfigValue>` | All keys (active over defaults) | Debug screen |
| `getKeysByPrefix(prefix)` | Keys starting with a prefix | Grouped flags (`feature_…`) |
| `info.lastFetchStatus` | `LAST_FETCH_STATUS_SUCCESS` (-1), `NO_FETCH_YET` (0), `FAILURE` (1), `THROTTLED` (2) | Debug screen |
| `info.fetchTimeMillis` | Time of the last successful fetch | Debug screen |
| `reset()` | Deletes active, fetched, defaults **and settings** | Tests only |
| `fetch(0)` | Fetch ignoring the interval | A debug "refresh now" button only |

---

## 12. Testing

| What | How |
|---|---|
| ViewModels | A `FakeAppConfigRepository` with a `MutableStateFlow<AppConfig>`. Push a new config, assert the state (e.g. forced update screen appears) |
| `toDomain()` mapper | Plain JVM tests: valid JSON, broken JSON, negative numbers, missing language → default |
| "Every key has a default" | A JVM test that `RemoteConfigDefaults.values.keys` contains every `RemoteConfigKeys` constant |
| Use cases (`ObserveForcedUpdateUseCase`) | Fake repository + fake `AppVersionProvider` |
| Data source | Instrumented test against the real project, or mock `FirebaseRemoteConfig` (MockK). The Firebase Local Emulator Suite has no Remote Config emulator for Android apps (check the emulator docs if that changes) |
| Manually | Debug build (interval 60 s), change a value in the console, publish, reopen the screen: real-time should update it within seconds while the app is in the foreground |

---

## 13. Pitfalls

| Pitfall | Symptom | Fix |
|---|---|---|
| Waiting for `fetchAndActivate()` on the splash screen | Up to 60 s blank start on a bad network | Use active values; refresh in the background (§ 5.4) |
| Interval 0 (or very low) in **release** | Throttling, wasted battery and data | Hours in release; real-time for urgent changes |
| Reading a key with **no default** | First launch: `false` / `0` / `""` (source `STATIC`), e.g. "minimum version 0" | Default for every key, and a test for it |
| `Int` in the defaults map | Value ignored or wrong type | Use `Long` (`3L`) |
| Expecting `fetch()` to change values | Nothing changes | `activate()` (or `fetchAndActivate()`) |
| Activating while the user is mid-checkout | Prices/labels jump under their finger | Activate at safe moments, or only for flags that are safe to flip live |
| Secrets or trusted prices in Remote Config | Anyone can read them; a modified app can fake them | Secrets in Functions secrets; prices and fees decided by the server |
| Two sources of truth (e.g. free-delivery threshold in Remote Config for the UI, and in Firestore/Functions for the real fee) | UI says "free delivery" but the order is charged | Change both together, or let the UI read the same server value the function uses |
| Device-language conditions with an in-app language picker | Arabic users with a French phone get French text | JSON per language or a custom signal (§ 10) |
| Using the SDK's `configUpdates` with our `Flow.guardException()` | Real-time errors vanish silently | Own `callbackFlow` with `close(error)` (§ 7.3) |
| Config fetch errors going through the normal toast path | "Something went wrong" for being offline | Never show config errors (§ 8.1) |
| Reading `Firebase.remoteConfig` outside `FirebaseModule` | Hidden global, untestable | Inject it; only the data source uses it |

---

## Check

- [ ] I can explain the three sets of values (defaults, fetched, active) and which one the getters read.
- [ ] I know `fetch()` downloads, `activate()` applies, and what `fetchAndActivate()` returns.
- [ ] I know the default fetch interval (12 h) and timeout (60 s), and which values I'd use in debug and release.
- [ ] I can set defaults from a map (with `Long`, not `Int`) or from `res/xml`.
- [ ] I know getters never throw and what they return when there's no value, and that `asLong()` etc. can throw.
- [ ] I can name the four Remote Config exception classes and the real-time error codes.
- [ ] I know what happens offline, on first launch and on later launches.
- [ ] I can write a `callbackFlow` around `addOnConfigUpdateListener` and explain each line, and why I don't rely on the SDK's `configUpdates` with our `guardException()`.
- [ ] I know real-time updates only run in the foreground and don't activate by themselves.
- [ ] I can say what belongs in Remote Config for a shop app and what never does.
- [ ] I can explain why the ViewModel gets an `AppConfig` from a repository and never reads Remote Config.
- [ ] I know why a forced-update screen is not a security feature, and why its store link depends on the install channel.
