# 10: Performance Monitoring

**You write no project code in this doc.** You learn how Firebase Performance Monitoring works inside: the runtime SDK and the Gradle plugin, the `FirebasePerformance` instance, the automatic traces (app start, foreground/background, screen rendering), custom code traces, network traces and `HttpMetric`, what our Firestore and Auth calls look like (or don't), how to turn it off, privacy, debugging, and how it fits our architecture. The code below is the code you will write **later**, when the main screens exist.

Snippets use the BoM 34 style (no `-ktx` modules, see [01 § 3](01_firebase_core.md#3-the-bom-why-our-firebase-lines-have-no-version)):

```kotlin
import com.google.firebase.Firebase
import com.google.firebase.perf.FirebasePerformance
import com.google.firebase.perf.performance          // Firebase.performance
import com.google.firebase.perf.trace                // trace { } helpers
import com.google.firebase.perf.metrics.Trace
import com.google.firebase.perf.metrics.HttpMetric
```

---

## Why

- Users don't report "slow". They just leave. On a cheap phone with a weak 4G connection, a catalog that takes 4 seconds to appear loses sales, and you never hear about it.
- Your phone is not your users' phone. Performance Monitoring measures speed **on real devices, in the field**, and splits it by country, device, OS version and app version.
- Its most famous feature (automatic network traces) needs a **Gradle plugin** that rewrites bytecode. That plugin broke with AGP 9 and was fixed later. You need to know what works with and without it (§ 2).
- Our app is a **single Activity with Compose**, and most of our network traffic is **Firestore over gRPC**. Both change what the automatic data means (§ 4.3, § 6.3).

---

## Start here: the simple version

Read this first. The numbered sections after it give the full detail.

### A. Performance Monitoring in one picture

Analytics ([09](09_analytics.md)) is the shop's **visitor notebook**: what customers do. Performance Monitoring is a **stopwatch** that an employee carries everywhere: how long the door takes to open, how long a customer waits at the counter, whether the shelves "jerk" when they are pushed.

```
   YOUR PHONE                                      GOOGLE
 ┌─────────────────────────────────┐  every ~30 s  ┌────────────────────────────┐
 │ Automatic stopwatches:          │  or when the  │ Performance dashboard      │
 │  app start, foreground,         │  app comes    │  app start (percentiles),  │
 │  screen frames, HTTP requests   │  back         │  screens, network,         │
 │ Your stopwatches (custom traces)│ ────────────► │  custom traces, alerts     │
 └─────────────────────────────────┘   (batches)   └────────────────────────────┘
```

| Picture | Performance word | Example in Dukkan |
|---|---|---|
| One stopwatch run | **Trace** | `_app_start`, `place_order` |
| A number written on the stopwatch card | **Metric** | `duration` (always), `docs = 24` (ours) |
| A label on the card | **Attribute** | `from_cache = true`, plus automatic ones: country, device, app version |
| A stopwatch for one web request | **Network request trace** (`HttpMetric`) | `POST …/searchProducts`: response time, sizes, success rate |

### B. What it measures, and what it doesn't

| Measures | Doesn't measure |
|---|---|
| App start time | Crashes, ANR stack traces → Crashlytics ([08](08_crashlytics.md)) |
| Time in foreground / background | What users do, funnels → Analytics ([09](09_analytics.md)) |
| Slow and frozen frames per **Activity/Fragment** | Per-Composable jank (we have one Activity, § 4.3) |
| HTTP/S requests made with supported libraries (with the plugin) | **gRPC** traffic, so **not Firestore** (§ 6.3) |
| Your own custom traces | Server-side time inside Cloud Functions (that's Cloud Logging / Cloud Trace) |
| CPU and memory for sampled sessions | Exact per-user timings (data is aggregated, percentiles) |

### C. The main objects, in one line each

| Object | Simple meaning |
|---|---|
| `FirebasePerformance` | The **one stopwatch box** for the app. `Firebase.performance` |
| `Trace` | One stopwatch for **code**: `start()`, add metrics and attributes, `stop()` |
| `HttpMetric` | One stopwatch for **one network request**, filled by hand |
| `@AddTrace` | An annotation that wraps a whole method in a trace. **Needs the Gradle plugin** |

### D. Automatic or yours?

| | Automatic | Custom (yours) |
|---|---|---|
| App start, foreground, background | ✓ SDK only | — |
| Screen rendering (slow/frozen frames) | ✓ SDK only, per Activity/Fragment | — |
| HTTP/S network requests | ✓ **needs the Gradle plugin** | `HttpMetric` by hand |
| Code timings ("load catalog") | — | `Trace` |

### E. Local or server?

| | `newTrace`, `start`, `putMetric`, `putAttribute`, `stop`, `HttpMetric.*` |
|---|---|
| Where it runs | **On the phone only.** `stop()` puts the result in a local queue |
| Network at the moment of the call | No. Batches go up about every 30 seconds, or when the app comes back to the foreground |
| Returns | `Unit` (or the `Trace` / `HttpMetric` object). No `Task`, no `await()` |
| Can it fail | Wrong usage is **logged and ignored**, never thrown (§ 8) |

### How it works, step by step: app start and the catalog load

Two stopwatches run when Amira opens Dukkan and goes to a category: one automatic, one ours. In our plan (§ 15) the catalog trace is called `category_products_load`.

```text
Amira taps the Dukkan icon
   ↓
FirebasePerfProvider starts (before Application.onCreate) → _app_start STARTS   automatic
   ↓
MainActivity.onResume() → _app_start STOPS          (the splash is still on screen, § 4.1)
   ↓
Amira opens a category
   ↓
data source: newTrace("category_products_load") → start()                     ours
   ↓  Firestore loads the first page of products
putAttribute("from_cache", …) · putMetric("docs", 24)
   ↓
stop()   in finally: always, even after an error
   ↓
both results wait in a local queue on the phone
   ↓  about every 30 s, or when the app comes back to the front, in a batch
Google processes them → Firebase console → Performance: percentiles by device, country, version
```

1. Amira taps the icon. Before our code runs, the SDK starts the automatic **`_app_start`** trace. We write no code for it.
2. When `MainActivity.onResume()` runs, `_app_start` stops. The splash may still be visible, so this is not "until the first real screen" (§ 4.1).
3. Amira opens a category. Our data source creates a **custom trace** and calls `start()`. The clock runs.
4. Firestore loads the first page of products. The data source adds an **attribute** (`from_cache = true` or `false`) and a **metric** (`docs` = how many products).
5. It calls `stop()` inside `finally`, so the trace stops even if the load fails. A trace that never stops is never sent.
6. `stop()` only puts the result in a **local queue**. No network at that moment, no `await()`.
7. About every 30 seconds, or when the app comes back to the foreground, the SDK sends the queue in **one batch**.
8. In the console you see the times as **percentiles** (for example "90% of loads take less than 1.2 s"), split by device, country and app version. You never see one user's exact time.

### F. What to remember

1. The **SDK alone** gives app start, foreground/background, screen frames and your custom traces.
2. Automatic **network** traces need the **Gradle plugin** (`com.google.firebase.firebase-perf`, version **2.0.2** or later for AGP 9).
3. In our app, the automatic screen trace is **one trace for the whole app** (`MainActivity`), and **Firestore isn't in the network tab**. Custom traces fill the gaps.
4. Every trace you start must be **stopped**, or it is lost.
5. No personal data in trace names, attributes or URLs.

---

## 1. How it works

Performance Monitoring has **two parts**, working at two different times:

```
BUILD TIME (your computer)                         RUN TIME (the phone)
┌───────────────────────────────────────┐          ┌────────────────────────────────────────┐
│ Gradle plugin com.google.firebase.    │          │ SDK firebase-perf                      │
│ firebase-perf (optional)              │          │  - starts with the app (content        │
│  - rewrites bytecode: calls to OkHttp3,│  APK    │    provider), times app start          │
│    URLConnection, Apache HttpClient   │ ───────► │  - watches Activities/Fragments,       │
│    are wrapped with timing code       │          │    counts slow and frozen frames       │
│  - processes @AddTrace                │          │  - records custom traces, HttpMetrics  │
└───────────────────────────────────────┘          │  - queues, batches, uploads            │
                                                   └────────────────────────────────────────┘
```

| Part | What it does | If you don't have it |
|---|---|---|
| **SDK** (`firebase-perf` library) | All the measuring at run time, and the upload | Nothing is collected |
| **Gradle plugin** | **Bytecode instrumentation**: during the build, it changes the compiled code so each HTTP call through a supported library is timed automatically. Also makes `@AddTrace` work | App start, screens, custom traces and `HttpMetric` still work. No automatic network traces, no `@AddTrace` |

"Bytecode instrumentation" in simple words: your code says `client.newCall(request).execute()`. After the plugin, the APK contains "start a timer, `execute()`, stop the timer, record the URL, size and status". You never see this code; it only exists in the build output. The plugin also rewrites code **inside libraries** you depend on, not only yours. That is why it adds build time.

### 1.1 From a measurement to the console

```
1. A trace stops (or a request finishes)   → the SDK builds a small record
2. The SDK queues it on the device          → batches it with others
3. About every 30 seconds, or when the app returns to the foreground → upload
4. Google processes it                      → "near real time" in the console
```

The SDK also uses **Firebase Installations** (to identify the install), **Remote Config** (Google uses it to control how many events the SDK sends, by sampling and rate limits) and the **Sessions** SDK (for the session view in the console). They come in automatically as dependencies.

### 1.2 Limits of the platform

- Only the **main process** of the app is monitored. Dukkan has one process, so fine.
- Slow and frozen frame numbers assume a **60 Hz** screen. A 90/120 Hz phone can show fewer slow frames than the user really feels, a cheap low-refresh one more. Google calls this a current limitation.

---

## 2. Setup and the AGP 9 question

### 2.1 What the project has today

Nothing yet: no `firebase-perf` library and no plugin in `app/build.gradle.kts`. We use AGP **9.2.1**, Gradle's configuration cache is on (`gradle.properties`), and the `pluginManagement` Google repository already allows `com.google.*` groups.

### 2.2 The AGP 9 story (verified)

| Date | What happened |
|---|---|
| Aug 2025 | Plugin 2.0.1 fails on AGP 9 alphas: *"Could not create plugin of type 'FirebasePerfPlugin'"*, caused by a missing `com/android/build/api/transform/Transform` class. AGP 9 removed the old Transform API the plugin used (GitHub issue firebase-android-sdk #7293) |
| Oct 30, 2025 | **Perf plugin 2.0.2** released: "Fixed compatibility with AGP 9.0.0". The issue was closed on Nov 3, 2025 |
| Today (Dec 2026) | The official get-started page still lists **2.0.2** as the plugin version. One user report (Dec 2026, Embrace SDK issue #5141) describes a release-build failure with AGP 9.5.2 + plugin 2.0.2 when the plugin instruments one very large class of **another** SDK (an ASM "Too many operations" limit). It doesn't involve any library we use |

**So:** with AGP 9.2.1, use plugin **2.0.2 or later**. Versions before 2.0.2 don't even configure on AGP 9. I couldn't find an official statement about the plugin and Gradle's **configuration cache**; if the build complains, that's the first thing to check.

### 2.3 The lines you will add

```toml
# gradle/libs.versions.toml
[versions]
firebasePerfPlugin = "2.0.2"

[libraries]
firebase-perf = { group = "com.google.firebase", name = "firebase-perf" }      # version from the BoM

[plugins]
firebase-perf = { id = "com.google.firebase.firebase-perf", version.ref = "firebasePerfPlugin" }
```

```kotlin
// build.gradle.kts (root)
plugins {
    // … existing lines
    alias(libs.plugins.firebase.perf) apply false
}

// app/build.gradle.kts
plugins {
    // … existing lines
    alias(libs.plugins.firebase.perf)
}

dependencies {
    implementation(platform(libs.firebase.boom))
    implementation(libs.firebase.perf)
}
```

| Line | Why |
|---|---|
| `firebase-perf` without version | The BoM chooses it, like Auth and Firestore |
| Plugin with a version | Gradle plugins are **not** in the BoM. Keep it in `[versions]` |
| `apply false` in the root | Declares the plugin version once for all modules |
| `alias(...)` in `app` | Applies it to the app module, so the app's build is instrumented |

### 2.4 If the plugin ever breaks your build

Remove only the plugin line (keep the library). You lose automatic network traces and `@AddTrace`. Everything else in this doc keeps working. For Dukkan that loss is **small** (§ 6.3): we don't have our own HTTP client, and our most important calls can be measured with custom traces.

---

## 3. `FirebasePerformance`: the instance

```kotlin
val performance: FirebasePerformance = Firebase.performance
```

| Line part | Meaning |
|---|---|
| `Firebase` | The default `FirebaseApp` (doc 01) |
| `.performance` | Extension property. Same object as `FirebasePerformance.getInstance()`. The class is a singleton, **started automatically by `FirebaseApp`** |

The SDK starts before your code (like Firebase itself, [01 § 4](01_firebase_core.md#4-how-firebase-starts-firebaseapp)): it has its own content provider, `FirebasePerfProvider`. That is how it can time the app start before `Application.onCreate()`.

### 3.1 What the instance holds

| Inside | Notes |
|---|---|
| Collection enabled flag | Read from the manifest, overridable at run time, **persisted** (§ 9) |
| The queue of records not uploaded yet | Uploaded in batches |
| App state monitor | Knows when the app goes to foreground/background, which Activity is visible |
| Running automatic traces | `_app_start`, `_app_in_foreground`, screen traces |

### 3.2 Provided by Hilt

```kotlin
@Provides
@Singleton
fun provideFirebasePerformance(): FirebasePerformance = Firebase.performance
```

There is no emulator for Performance Monitoring. Only `FirebaseModule` writes `Firebase.performance` (project rule, [01 § 5.4](01_firebase_core.md#54-why-inject-them-with-hilt-instead-of-calling-firebaseauth-everywhere)).

---

## 4. Automatic traces in detail

You get these with the library only, no code.

### 4.1 App start: `_app_start`

| | |
|---|---|
| **Starts** | When the SDK's `FirebasePerfProvider` content provider finishes its `onCreate` (very early in the process, before `Application.onCreate`) |
| **Stops** | When the **first Activity's `onResume()`** is called |
| **Metric** | `duration` |
| **Not recorded** | If the process was started by something other than an Activity (a service, a broadcast receiver, an FCM message in the background) |

**What it means for Dukkan:** `MainActivity.onResume()` happens while the **splash is still on screen**. We keep the splash until `AppStartViewModel` knows the start destination and the theme. So `_app_start` measures "process to first Activity resumed", **not** "until the user sees a real screen". The time the splash stays, and the time Home needs to show products, are **not** in it. A custom trace covers that (§ 14.4).

Console alert by default: every app is opted in to an **app start time alert at 5 seconds (90th percentile)** (§ 12).

### 4.2 `_app_in_foreground` and `_app_in_background`

| Trace | Starts | Stops |
|---|---|---|
| `_app_in_foreground` | The first Activity to reach the foreground has `onResume()` | The last Activity to leave has `onStop()` |
| `_app_in_background` | The last Activity leaves (`onStop()`) | The first Activity comes back (`onResume()`) |

Metric: `duration`. Useful mainly as **context**: other data (CPU, memory, network) is grouped by these periods in the session view.

### 4.3 Screen rendering traces

| | |
|---|---|
| **One trace per** | Activity class and Fragment class |
| **Starts** | Activity: `onActivityStarted()`. Fragment: `onFragmentResumed()` |
| **Stops** | Activity: `onActivityStopped()`. Fragment: `onFragmentPaused()` |
| **Slow rendering** | % of screen instances where **more than 50%** of frames took **longer than 16 ms** |
| **Frozen frames** | % of screen instances where **more than 0.1%** of frames took **longer than 700 ms** |
| Custom metrics/attributes | **Not allowed** on these traces |
| Name in the console | The class name (internally the trace is prefixed `_st_`, e.g. `_st_MainActivity`) |

**What it means for a single-Activity Compose app:** Perf sees **one** screen: `MainActivity`. Login, Home, the product grid, Checkout: all their frames are mixed into one number, from `onStart` to `onStop` of the Activity. Compose destinations are not Fragments, so they get no traces of their own.

So the screen tab can tell you "the app as a whole janks more on Android 9 devices" or "version 1.4 got worse", but **not which screen**. For per-screen jank, use the tools of § 13.

---

## 5. Custom code traces

A custom trace times **any piece of code you choose**: from `start()` to `stop()`.

### 5.1 `newTrace`, `start`, `stop`

```kotlin
val trace: Trace = performance.newTrace("category_products_load")   // 1
trace.start()                                                       // 2
try {
    val products = loadFirstPage()                                  // 3
    trace.putMetric("docs", products.size.toLong())                 // 4
    trace.putAttribute("from_cache", fromCache.toString())          // 5
} finally {
    trace.stop()                                                    // 6
}
```

| Line | Why |
|---|---|
| 1 `newTrace(name)` | Creates the stopwatch. **Not started yet.** One `Trace` object = one measurement. Make a new one each time |
| 2 `start()` | Starts the clock |
| 3 the work | Can be `suspend` code: the trace doesn't care about threads, it only records the two times |
| 4 `putMetric` | A custom number on this run |
| 5 `putAttribute` | A label to filter and compare in the console |
| 6 `stop()` in `finally` | **Always** stopped, even if line 3 throws or the coroutine is cancelled. A trace never stopped is **never sent** |

`FirebasePerformance.startTrace(name)` (static) is `newTrace(name)` + `start()` in one call.

### 5.2 The Kotlin `trace { }` helpers

```kotlin
// 1. On a Trace you created:
val products = performance.newTrace("category_products_load").trace {
    loadFirstPage().also { putMetric("docs", it.size.toLong()) }
}

// 2. Top-level, by name:
val products = trace("category_products_load") {
    loadFirstPage()
}
```

| Helper | Signature (from the API reference) | Notes |
|---|---|---|
| `Trace.trace { }` | `inline fun <T> Trace.trace(block: Trace.() -> T): T` | Starts the trace, runs the block with the trace as `this`, stops it, returns the block's result |
| `trace(name) { }` | `inline fun <T> trace(name: String, block: Trace.() -> T): T` | Same, but creates the trace itself through the global instance, **not** our injected one. We don't use it, so tests stay in control |
| `HttpMetric.trace { }` | `inline fun HttpMetric.trace(block: HttpMetric.() -> Unit)` | Same idea for `HttpMetric` |

They are `inline`, so `suspend` calls inside the block are allowed. In our own wrapper (§ 14) we still write the `try/finally` ourselves, so the "always stop" rule is visible in our code.

### 5.3 Metrics

```kotlin
trace.putMetric("docs", 24)              // set the value
trace.incrementMetric("retries", 1)      // add to it (creates it at 0 if missing)
val n: Long = trace.getLongMetric("docs") // read (0 if missing; doesn't create it)
```

| Fact | Detail |
|---|---|
| Type | `Long` only |
| When | Only **between `start()` and `stop()`**. Before or after, the call is ignored |
| Thread | `putMetric`, `incrementMetric` and `getLongMetric` are atomic: safe from several threads |
| Console | Shown next to `duration`, with the same percentiles |

### 5.4 Attributes

```kotlin
trace.putAttribute("from_cache", "true")
trace.removeAttribute("from_cache")
val all: Map<String, String> = trace.attributes
```

| Fact | Detail |
|---|---|
| What | A text label. The console can **filter and split** a trace by attribute value |
| When | Any time between `start()` and `stop()`. After `stop()`, ignored |
| Automatic attributes | Added for you: app version, country, device, OS level, radio/carrier type |
| Good attributes | Few possible values: `true`/`false`, `cash`/`wallet`, `ok`/`error`/`cancelled` |
| Bad attributes | Ids, search terms, emails, anything with thousands of values or personal data |

### 5.5 Names and limits

| Item | Rule (from the Android `Trace` / `FirebasePerformance` reference) |
|---|---|
| Trace name | No leading/trailing spaces, **no leading `_`** (reserved for automatic traces), max **100** characters |
| Metric name | Same rules, max 100 characters |
| Metrics per trace | Up to **32**, counting `duration` |
| Attributes per trace / per `HttpMetric` | Up to **5** |
| Attribute name | Max **40** characters (`MAX_ATTRIBUTE_KEY_LENGTH`). The general guide is stricter: no spaces, only `A-Z a-z _`, max 32. Follow the stricter one: `snake_case`, letters and `_`, short |
| Attribute value | Max **100** characters (`MAX_ATTRIBUTE_VALUE_LENGTH`) |

Also: **avoid creating custom traces at a high frequency** (Google's advice). One per user action or screen load is fine; one per list item is not.

### 5.6 `@AddTrace` (needs the plugin)

```kotlin
@AddTrace(name = "build_cart_summary", enabled = true)
fun buildCartSummary(lines: List<CartLine>): CartSummary { … }
```

The plugin wraps the method body in a trace. You **can't** add metrics or attributes, and it doesn't fit `suspend` code well (it times until the function **returns**, which for a suspend function can be the first suspension). We don't use it.

---

## 6. Network request traces

### 6.1 Automatic network traces (with the plugin)

The plugin times requests made through these libraries (official list):

| Library | Notes |
|---|---|
| **OkHttp3**, "HTTP client v3.x.x" | OkHttp 4 and 5 keep the `okhttp3` package; Google's page only lists 3.x, so treat newer versions as "probably, check Logcat" |
| Java `URLConnection` (`HttpURLConnection`, `HttpsURLConnection`) | |
| Apache HttpClient | Removed from Android; don't use it |

For each request: **response time**, **request and response payload size** (from the `Content-Length` header, which may be missing or wrong), and **success rate** (responses with codes 100–399 count as success). Only **completed** requests are reported: a connection left open may never appear. Requests with an invalid `Content-Type` header are not reported.

### 6.2 URL patterns

The console doesn't show 10,000 separate URLs. It groups requests under **URL patterns**:

| Pattern part | Matches |
|---|---|
| plain text | exactly that segment |
| `*` | one path segment (`/products/*` matches `/products/abc`) |
| `**` | any path suffix |
| `*` as first segment of the domain | any subdomain |

Firebase creates **automatic** patterns from your traffic. You can add **custom** patterns in the console; a request matches only **one** pattern, custom first. New patterns don't regroup old data. Very broad automatic patterns show as **"Uncategorized"**.

### 6.3 What Dukkan's traffic looks like

Dukkan has **no HTTP client of its own** (`app/build.gradle.kts`: no Retrofit, no OkHttp, no Ktor). All traffic comes from Firebase SDKs:

| Traffic | Transport | Automatic network trace? |
|---|---|---|
| **Firestore** (catalog, cart, orders, listeners) | **gRPC** over long-lived HTTP/2 streams | **No.** gRPC isn't in the supported list, and listeners never "complete". This is most of our traffic |
| Firebase Auth (sign-in, `reload()`, password reset) | HTTPS REST calls | **Unknown.** Not documented. Because the plugin also rewrites library code, they *may* appear if Auth uses a supported client internally |
| Cloud Functions callables (`placeOrder`, `searchProducts`, `previewCheckout`) — later | HTTPS (the Functions SDK uses OkHttp internally) | **Possibly**, with the plugin. Not documented by Google |
| Cloud Storage uploads (avatars) — later | HTTPS | Unknown |
| Algolia search | Through the `searchProducts` callable in v1 ([backend 14](../backend/14_search_algolia.md)) | Same as callables |

The honest summary: **don't count on the Network tab** to tell you how fast Dukkan feels. After you add the plugin, look at Logcat (§ 11) for `Logging network request trace:` lines to see what is really captured. The things that matter (first catalog page, place order, search) get **custom traces** (§ 14), which work with or without the plugin.

### 6.4 `HttpMetric`: a network trace by hand

Use it for a request the plugin can't see: a library on an unsupported engine, or a later direct Algolia client on the phone ([backend 14](../backend/14_search_algolia.md) mentions this option if search through the callable feels slow).

```kotlin
val metric: HttpMetric = performance.newHttpMetric(
    "https://$ALGOLIA_APP_ID-dsn.algolia.net/1/indexes/products/query",   // 1
    FirebasePerformance.HttpMethod.POST,                                 // 2
)
metric.start()                                                           // 3
try {
    val response = sendSearchRequest(body)                               // 4 any HTTP client
    metric.setHttpResponseCode(response.code)                            // 5
    metric.setRequestPayloadSize(body.size.toLong())                     // 6
    response.contentLength?.let { metric.setResponsePayloadSize(it) }    // 7
    metric.setResponseContentType(response.contentType)                  // 8
    metric.putAttribute("index", "products")                             // 9
} finally {
    metric.stop()                                                        // 10
}
```

| Line | Why |
|---|---|
| 1 URL | **Without a query string and without user data.** The search text goes in the body, never in the URL we report. The URL is grouped into a pattern, but don't rely on that to hide anything |
| 2 `HttpMethod.POST` | A `String` constant: `GET`, `PUT`, `POST`, `DELETE`, `HEAD`, `PATCH`, `OPTIONS`, `TRACE`, `CONNECT` |
| 3 `start()` | "The request starts now" |
| 5 `setHttpResponseCode` | Must be > 0. Decides success rate |
| 6, 7 payload sizes | ≥ 0. Optional but useful (big responses on 3G are slow) |
| 8 `setResponseContentType` | A valid MIME type (`application/json`) |
| 9 attribute | Up to 5, same rules as traces. Custom **metrics** are not supported on network traces |
| 10 `stop()` in `finally` | Ends the timing and queues the record. **One `HttpMetric` per request**; the class is **not thread-safe** |

If the request throws before a response, there is no response code: the record still goes up with its duration (and no code). Decide if you want that: some teams skip `stop()` on network errors to keep "no response" out of the response-time numbers.

---

## 7. Every method we call

| Method | Phone or server | Returns | What it does |
|---|---|---|---|
| `Firebase.performance` / `FirebasePerformance.getInstance()` | Phone | `FirebasePerformance` | The singleton |
| `newTrace(name)` | Phone | `Trace` | New, not started |
| `FirebasePerformance.startTrace(name)` | Phone | `Trace` | New and started |
| `Trace.start()` / `stop()` | Phone (stop queues the record) | `Unit` | Timing |
| `Trace.putMetric` / `incrementMetric` / `getLongMetric` | Phone | `Unit` / `Long` | Custom numbers |
| `Trace.putAttribute` / `removeAttribute` / `getAttribute` / `attributes` | Phone | `Unit` / `String?` / `Map` | Labels |
| `newHttpMetric(url, method)` | Phone | `HttpMetric` | Also accepts a `java.net.URL` |
| `HttpMetric.setHttpResponseCode`, `setRequestPayloadSize`, `setResponsePayloadSize`, `setResponseContentType` | Phone | `Unit` | Request details |
| `HttpMetric.start()` / `stop()` / `putAttribute` | Phone | `Unit` | Same as traces |
| `isPerformanceCollectionEnabled` (get/set) | Phone | `Boolean` | Runtime switch, **persisted** (§ 9) |

Nothing here talks to the network directly, nothing returns a `Task`, nothing needs `await()`. Calling these from the main thread is fine: they only record times and values.

---

## 8. Errors: how Performance Monitoring fails

Like Analytics, Performance Monitoring **doesn't throw** in normal use, so nothing reaches `AppFirebaseExceptionMapper`. Wrong usage is ignored, sometimes with a Logcat warning.

| Mistake | Result |
|---|---|
| Trace never stopped | **Not sent.** No error |
| `stop()` before `start()` | Not sent |
| `putMetric` / `incrementMetric` before `start()` or after `stop()` | Ignored |
| `putAttribute` after `stop()` | Ignored |
| 6th attribute, name too long, value over 100 characters | Attribute not added (invalid usage is logged) |
| Name with a leading `_` or spaces | Invalid; the trace or metric is not recorded as you expect |
| `setHttpResponseCode(0)`, negative payload size, bad MIME type | Value ignored, logged |
| Plugin missing | No network traces, `@AddTrace` does nothing. No error |
| Collection disabled | Nothing collected. No error |

Because none of this is visible in the app, the protection is the same as for Analytics: **one wrapper** (§ 14) with fixed trace names and `try/finally`, and a **test fake** that checks every started trace is stopped.

---

## 9. Turning it off

There are two separate things to turn off: the **plugin** (build time) and the **library** (run time).

### 9.1 The plugin, at build time

Why: the plugin's bytecode instrumentation makes builds slower. During development you may not want it.

**For one build type** (official Kotlin DSL snippet):

```kotlin
import com.google.firebase.perf.plugin.FirebasePerfExtension

android {
    buildTypes {
        getByName("debug") {
            configure<FirebasePerfExtension> {
                // false = no @AddTrace processing and no automatic HTTP/S monitoring in this build type
                setInstrumentationEnabled(false)
            }
        }
    }
}
```

**For all builds** (`gradle.properties`):

```properties
firebasePerformanceInstrumentationEnabled=false
```

The project property wins over the per-build-type flag. To re-enable for a release build on CI: `./gradlew bundleRelease -PfirebasePerformanceInstrumentationEnabled=true`.

> I copied the build-type snippet from Firebase's page; I could not test it against AGP 9's new DSL. If `configure<FirebasePerfExtension>` doesn't resolve on a build type, use the `gradle.properties` flag.

### 9.2 The library, at run time

| Switch | Where | Effect |
|---|---|---|
| `firebase_performance_collection_enabled = false` | Manifest `<meta-data>` | Off by default. **Code can turn it back on** |
| `firebase_performance_collection_deactivated = true` | Manifest | Off, and **code can't** turn it on. Overrides the flag above. Remove it to re-enable |
| `performance.isPerformanceCollectionEnabled = false/true` | Code | Changes the state. **Persisted** and used on the next launches. Overrides `…_enabled`, not `…_deactivated` |
| Remote Config parameter (Google's example: `perf_disable`) | Code + console | Turn it off for already-installed apps without a release ([11](11_remote_config.md)) |

If you disable the library but keep the plugin, the plugin still rewrites the code, but its data isn't processed. To disable **completely**, disable both.

### 9.3 What we propose: off in debug, on in release

Debug runs on your phone pollute the real numbers (debug builds of Compose are much slower than release). Use a manifest placeholder so the build type decides:

```kotlin
// app/build.gradle.kts
android {
    buildTypes {
        debug { manifestPlaceholders["perfCollectionEnabled"] = "false" }
        release { manifestPlaceholders["perfCollectionEnabled"] = "true" }
    }
}
```

```xml
<!-- app/src/main/AndroidManifest.xml, inside <application> -->
<meta-data
    android:name="firebase_performance_collection_enabled"
    android:value="${perfCollectionEnabled}" />
```

When you want to test traces on your phone, flip the debug value to `"true"` for a while, and turn on Logcat output (§ 11).

---

## 10. Privacy

| Fact | Detail |
|---|---|
| What the SDK collects by itself | Performance metrics (app start, network latency…), CPU/memory usage, device metadata, **IP address** (used to find the country) |
| What depends on you | Custom traces, custom metrics, **custom attributes**, and the **URLs** of network requests |
| Personal data | Performance Monitoring doesn't collect names, emails or phone numbers **by itself**. Google asks you to make sure custom attributes don't identify a person (their example of what **not** to do: an attribute with the user's email) |
| Transport | Encrypted (HTTPS) |
| Play Data safety | Add it to the same form as Analytics: app performance data and diagnostics, device ids (installation id), approximate location (from IP). Check Firebase's "Prepare for Google Play's data safety section" page at release time |

Rules for Dukkan:

1. **Trace names are fixed constants** (§ 14). Never `"load_product_" + productId`.
2. **Attributes have few values**, never ids, search terms, phone numbers, addresses, coupon codes.
3. **URLs we report by hand have no query string** and no user data in the path.

---

## 11. Debugging, and when data appears

### 11.1 Logcat

Add this **only for debug builds** (in `app/src/debug/AndroidManifest.xml`, which Gradle merges into debug builds only):

```xml
<application>
    <meta-data
        android:name="firebase_performance_logcat_enabled"
        android:value="true" />
</application>
```

```bash
adb logcat -s FirebasePerformance
```

Look for:

| Log line | Means |
|---|---|
| `Logging trace metric: …` | A trace was stopped and queued (name, duration, metrics) |
| `Logging network request trace: …` | A network request was captured (automatic or `HttpMetric`) |

Remember § 9.3: if collection is off in debug, you see nothing. Turn it on while you test.

### 11.2 How long until data appears

| Step | Typical delay |
|---|---|
| Logcat | Instant |
| Upload from the phone | About every 30 seconds, or when the app comes back to the foreground |
| "SDK detected" in the console (first time) | Usually within **10 minutes** of starting the app |
| First processed data | Usually within **30 minutes**; the dashboard updates in near real time after that |
| Nothing after 24 hours | Check the Firebase status dashboard, then support |
| BigQuery export | 12–24 hours after the end of each day (Pacific time) |

---

## 12. The console: dashboard, thresholds, alerts

| Place | What you find |
|---|---|
| **Metrics board** (top of the dashboard) | Cards you choose (for example app start, `place_order`), with week-over-week change |
| **Traces table**, tabs: *Custom traces*, *Network requests*, *Screen rendering* | Each trace with its percentiles; filter by app version, country, device, OS, and your attributes |
| **Sessions** | A timeline of one sampled session: traces, CPU, memory |
| **Alerts** | Email (and integrations) when a metric crosses a threshold |

Alert rules:

| Alert type | Triggers when |
|---|---|
| App start time | `_app_start` exceeds the threshold. **Every app is opted in by default: 5 s at the 90th percentile** |
| Custom code trace | The trace's duration exceeds the threshold you set |
| Network request | Response time or success rate of a URL pattern crosses the threshold |
| Screen rendering | Slow or frozen frames % crosses the threshold |

Alerts are **project-wide**: by default every project member with the right permission gets the email.

BigQuery export works on Spark through the **BigQuery sandbox** (free, with sandbox limits), like Analytics.

---

## 13. Compose notes: what to use next to Performance Monitoring

Performance Monitoring is a **field** tool (real users). For **per-screen** jank and for start-up in the lab, Android has better tools. Briefly:

| Tool | What it gives | When |
|---|---|---|
| **JankStats** (`androidx.metrics:metrics-performance`) | Frame-by-frame jank reports **inside the app**, with "state" labels you set (for example `screen = home`). The fix for "one Activity = one screen trace" | If field data shows jank and you need to know **which screen**. You could aggregate its counts and put them as metrics on a per-screen custom trace (our idea, not a Firebase feature) |
| **Macrobenchmark** (`androidx.benchmark:benchmark-macro-junit4`) | Repeatable lab measurements on a real device: `StartupTimingMetric` (time to initial display, time to full display), `FrameTimingMetric` during a scroll | Before a release, to compare builds |
| **Baseline Profiles** | Pre-compiles the hot code paths: faster start and smoother first scrolls, especially for Compose | Once the main flows exist |
| **`ReportDrawnWhen { }`** (`androidx.activity.compose`) | Tells Android when the screen is "fully drawn" (real content, not the skeleton) | Makes Macrobenchmark's *time to full display* meaningful. Our custom startup trace stops at the same moment |

Two rules when measuring Compose: measure **release** builds (debug Compose is much slower), and measure on a **cheap** phone, not your own.

---

## 14. How it fits our architecture

### 14.1 The goal

- No `FirebasePerformance`, `Trace` or `HttpMetric` in ViewModels or domain code.
- **Fixed trace names** in one enum: no typo, no unbounded names.
- Every trace **always stopped**, in one place (`try/finally`).
- Tests use a **no-op** or a **recording fake**.

### 14.2 The pieces

```
core/performance/
├── PerformanceTracer.kt            interface + TraceName + RunningTrace + trace{} helper  (pure Kotlin)
├── FirebasePerformanceTracer.kt    implementation with Firebase                           (knows Firebase)
├── NoOpPerformanceTracer.kt        does nothing (for tests and previews)
└── di/PerformanceModule.kt         @Binds PerformanceTracer → FirebasePerformanceTracer
```

```kotlin
// PerformanceTracer.kt
enum class TraceName(val value: String) {
    STARTUP_TO_FIRST_SCREEN("startup_to_first_screen"),
    HOME_FIRST_CONTENT("home_first_content"),
    CATEGORY_PRODUCTS_LOAD("category_products_load"),
    PRODUCT_DETAILS_LOAD("product_details_load"),
    SEARCH_PRODUCTS("search_products"),
    PREVIEW_CHECKOUT("preview_checkout"),
    PLACE_ORDER("place_order"),
    AVATAR_UPLOAD("avatar_upload"),
}

interface RunningTrace {
    fun putAttribute(key: String, value: String)
    fun putMetric(name: String, value: Long)
    fun incrementMetric(name: String, by: Long = 1)
    fun stop()
}

interface PerformanceTracer {
    fun start(name: TraceName): RunningTrace
}

inline fun <T> PerformanceTracer.trace(name: TraceName, block: (RunningTrace) -> T): T {
    val running = start(name)
    var outcome = "error"
    try {
        return block(running).also { outcome = "ok" }
    } catch (e: CancellationException) {
        outcome = "cancelled"
        throw e
    } finally {
        running.putAttribute("outcome", outcome)
        running.stop()
    }
}
```

| Line | Why |
|---|---|
| `enum class TraceName` | The **complete** list of custom traces. A new trace = a new line, reviewed. Unbounded names are impossible |
| `RunningTrace` | Our own small view of a started `Trace`: only what we use |
| `inline fun … trace` | `inline` so the block may call `suspend` functions |
| `outcome` attribute | `ok` / `error` / `cancelled`. In the console you filter to `outcome = ok`, so cancelled screens (user left) and failures don't distort the timing |
| `catch (e: CancellationException) … throw e` | Cancellation must escape, as everywhere ([01 § 6.4](01_firebase_core.md#64-cancellationexception-must-escape)). We only note it |
| `finally { … stop() }` | The "always stop" rule, written once |

```kotlin
// FirebasePerformanceTracer.kt
class FirebasePerformanceTracer @Inject constructor(
    private val performance: FirebasePerformance,
) : PerformanceTracer {

    override fun start(name: TraceName): RunningTrace {
        val trace = performance.newTrace(name.value)
        trace.start()
        return FirebaseRunningTrace(trace)
    }

    private class FirebaseRunningTrace(private val trace: Trace) : RunningTrace {
        override fun putAttribute(key: String, value: String) = trace.putAttribute(key, value.take(100))
        override fun putMetric(name: String, value: Long) = trace.putMetric(name, value)
        override fun incrementMetric(name: String, by: Long) = trace.incrementMetric(name, by)
        override fun stop() = trace.stop()
    }
}

// NoOpPerformanceTracer.kt
object NoOpPerformanceTracer : PerformanceTracer {
    override fun start(name: TraceName): RunningTrace = NoOpRunningTrace

    private object NoOpRunningTrace : RunningTrace {
        override fun putAttribute(key: String, value: String) = Unit
        override fun putMetric(name: String, value: Long) = Unit
        override fun incrementMetric(name: String, by: Long) = Unit
        override fun stop() = Unit
    }
}
```

```kotlin
// di/PerformanceModule.kt
@Module
@InstallIn(SingletonComponent::class)
abstract class PerformanceModule {
    @Binds
    @Singleton
    abstract fun bindPerformanceTracer(impl: FirebasePerformanceTracer): PerformanceTracer
}
```

### 14.3 Where traces go

| Kind of trace | Where | Why |
|---|---|---|
| **An operation** (load a Firestore page, call a callable, upload a file) | The **data source** (or repository) | That is where the Firebase call and its exceptions live (`guardException`), so `outcome` is right. It also has the details for attributes (`from_cache`) |
| **A user-perceived moment** (app start until first screen, Home until products show) | An app-level helper started early, stopped by the ViewModel when its state has real content | Only the ViewModel knows when the screen has content |
| Never | A `@Composable` body | It would start a trace on every recomposition |

**Example: a Firestore page, with the cache question.** Firestore can answer from the **offline cache** ([03 § 6](03_cloud_firestore.md#6-offline-why-await-can-hang)). A cached answer is fast; a server answer depends on the network. Without an attribute, the two are mixed:

```kotlin
suspend fun getCategoryProducts(categoryId: String): List<ProductDto> =
    tracer.trace(TraceName.CATEGORY_PRODUCTS_LOAD) { t ->
        guardException {
            val snapshot = categoryProductsQuery(categoryId).get().await()   // the query from backend 08
            t.putAttribute("from_cache", snapshot.metadata.isFromCache.toString())
            t.putMetric("docs", snapshot.size().toLong())
            snapshot.documents.mapNotNull { it.toProductDto() }
        }
    }
```

**Example: a callable.** The duration includes the network **and** the function's run time, including a **cold start** of Cloud Functions (the first call after a quiet period can take seconds). That is exactly what the customer waits for:

```kotlin
suspend fun placeOrder(request: PlaceOrderRequest): PlaceOrderResponseDto =
    tracer.trace(TraceName.PLACE_ORDER) { t ->
        t.putAttribute("payment_type", request.paymentType)                  // "cash" | "wallet"
        guardException {
            functions.getHttpsCallable("placeOrder").call(request.toMap()).await().toResponseDto()
        }
    }
```

### 14.4 App start until the first real screen

`_app_start` stops while the splash is still visible (§ 4.1). Our own trace measures what the user really waits for:

```kotlin
@Singleton
class StartupTrace @Inject constructor(private val tracer: PerformanceTracer) {
    private var running: RunningTrace? = null
    private val finished = AtomicBoolean(false)

    fun begin() {                                   // DukkanApplication.onCreate()
        if (running == null) running = tracer.start(TraceName.STARTUP_TO_FIRST_SCREEN)
    }

    fun end(firstScreen: String) {                  // when the splash goes away
        if (finished.compareAndSet(false, true)) {
            running?.apply {
                putAttribute("first_screen", firstScreen)   // "home", "login", "onboarding", "language"
                stop()
            }
        }
    }
}
```

| Part | Why |
|---|---|
| `@Singleton` | The trace starts in `Application` and ends much later, somewhere else. One shared object holds it |
| `begin()` in `DukkanApplication.onCreate()` | Hilt injects `@Inject lateinit var startupTrace: StartupTrace` into the `@HiltAndroidApp` class during `super.onCreate()` |
| `end()` when `AppStartViewModel` has the destination and theme | That is when the splash leaves (`setKeepOnScreenCondition` in `MainActivity`) |
| `AtomicBoolean` | `end()` can be called again (rotation, a second emission): only the first one counts |
| `first_screen` attribute | A signed-in user going to Home and a new user going to Language are different journeys. Compare them separately |

Then `HOME_FIRST_CONTENT` (from `HomeViewModel` start to the first state with real products, `from_cache` as attribute) measures the second half of the wait.

### 14.5 Tests

```kotlin
class RecordingPerformanceTracer : PerformanceTracer {
    val started = mutableListOf<TraceName>()
    val stopped = mutableListOf<TraceName>()
    val attributes = mutableMapOf<TraceName, MutableMap<String, String>>()

    override fun start(name: TraceName): RunningTrace {
        started += name
        return object : RunningTrace {
            override fun putAttribute(key: String, value: String) {
                attributes.getOrPut(name) { mutableMapOf() }[key] = value
            }
            override fun putMetric(name: String, value: Long) = Unit
            override fun incrementMetric(name: String, by: Long) = Unit
            override fun stop() { stopped += name }
        }
    }
}
```

Useful assertions: "every started trace was stopped" (`started == stopped`), and "a failing data source call marks `outcome = error`". Everywhere else, inject `NoOpPerformanceTracer`.

---

## 15. Custom traces plan for Dukkan

| Trace (`TraceName`) | Starts | Stops | Attributes (≤ 5) | Metrics |
|---|---|---|---|---|
| `startup_to_first_screen` | `DukkanApplication.onCreate()` | Splash leaves | `first_screen`, `outcome` | — |
| `home_first_content` | `HomeViewModel` starts loading (04.1) | First state with products | `from_cache`, `outcome` | `sections` |
| `category_products_load` | 05.2 first page request | Page received | `from_cache`, `outcome` | `docs` |
| `product_details_load` | 06.1 product + variants request | Received | `from_cache`, `outcome` | — |
| `search_products` | `searchProducts` callable called (05b.2) | Answer received | `outcome`, `has_results` (`true`/`false`) | `hits` |
| `preview_checkout` | `previewCheckout` callable (08.1, 09.1) | Answer received | `outcome` | — |
| `place_order` | "Slide to place order" → `placeOrder` callable (09.1) | Answer received | `payment_type`, `outcome` | `lines` |
| `avatar_upload` (later) | Storage upload starts (11.2) | Upload done | `outcome` | `bytes` |

All names are snake_case, fixed, without ids, far under every limit. Good custom alert candidates: `place_order` (for example 90th percentile above 5 s) and `startup_to_first_screen`.

---

## 16. Pitfalls

| Pitfall | Example | Fix |
|---|---|---|
| **Trace never stopped** | `start()`, then an exception or a cancelled coroutine skips `stop()` | `try/finally` in one wrapper (§ 14.2) |
| **Too many unique trace names** | `newTrace("load_product_$productId")` | Fixed names in `TraceName`. The varying part becomes a metric or a low-cardinality attribute, never an id |
| **Attributes with user data** | `putAttribute("email", user.email)`, `putAttribute("query", searchText)` | Only small fixed value sets. No ids, no text typed by the user |
| **Query strings in reported URLs** | `newHttpMetric("…/query?q=$text", GET)` | Report the URL without query string. Put user text in the body |
| **Trusting debug numbers** | "Startup takes 3 s on my phone in debug" | Collection off in debug (§ 9.3). Judge release builds, on cheap phones |
| **Reading the screen tab as per-screen** | "`MainActivity` has 20% slow frames, which screen?" | It's the whole app. Use JankStats / Macrobenchmark (§ 13) |
| **Expecting Firestore in the Network tab** | "Where are my catalog requests?" | gRPC isn't captured. Use custom traces with `from_cache` |
| **Thinking `_app_start` is what users wait for** | It stops at `onResume`, under the splash | `startup_to_first_screen` (§ 14.4) |
| **Plugin version older than 2.0.2** | Build fails on AGP 9 at configuration | Use 2.0.2+ (§ 2.2) |
| **Tracing in a `@Composable`** | A new trace on each recomposition | Data source or ViewModel only |
| **Reusing a `Trace` or `HttpMetric`** | One object started twice | One object per measurement |

---

## Check

- [ ] I can explain the two parts: the runtime SDK and the build-time Gradle plugin (bytecode instrumentation), and what works without the plugin.
- [ ] I know plugin **2.0.2** fixed AGP 9 compatibility and older versions don't configure on AGP 9.
- [ ] I know when `_app_start` starts and stops, and why in Dukkan it ends under the splash screen.
- [ ] I know `_app_in_foreground` / `_app_in_background` and the slow (> 16 ms) and frozen (> 700 ms) frame definitions.
- [ ] I know why a single-Activity Compose app gets only one screen rendering trace.
- [ ] I can write a custom trace with `newTrace` + `start` + `try/finally` + `stop`, and use `putMetric` and `putAttribute` correctly.
- [ ] I know the limits: names ≤ 100 characters without leading `_`, 32 metrics, 5 attributes, attribute values ≤ 100 characters.
- [ ] I know which libraries get automatic network traces, and that Firestore (gRPC) does not.
- [ ] I can write an `HttpMetric` by hand, with a URL that has no user data.
- [ ] I know the switches: plugin per build type / `gradle.properties`, manifest `…_enabled` vs `…_deactivated`, the persisted runtime flag, and our debug-off setup.
- [ ] I can turn on `firebase_performance_logcat_enabled` in the debug manifest and read the `Logging trace metric` lines.
- [ ] I know the default app start alert (5 s, 90th percentile) and where to add my own alerts.
- [ ] I know why traces live in data sources (operations) or start in an app-level helper (user-perceived), behind a `PerformanceTracer` interface with fixed `TraceName`s.
