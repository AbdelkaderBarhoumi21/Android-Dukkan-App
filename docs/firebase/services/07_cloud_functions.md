# 07: Cloud Functions (Calling Server Code from the App)

**You write no project code in this doc.** You learn what a Cloud Function is, how the Android SDK calls one, what travels over the network, what the server sees, **every error code** the SDK can throw, and how each one could reach our error pipeline (`AppFirebaseExceptionMapper` → `AppException` → `DefaultFailureMapper` → `AppFailure` → toast).

What Dukkan actually runs on the server (`placeOrder`, `cancelOrder`, the triggers, the scheduled jobs) is in [backend 09](../backend/09_cloud_functions.md). How the shop features call it is in [backend 13 § 6](../backend/13_android_integration.md#6-callables-and-feature-failures). This doc explains **how the product works**, so those two docs make sense.

Snippets use the BoM 34 style (no `-ktx` modules, see [01 § 3](01_firebase_core.md#3-the-bom-why-our-firebase-lines-have-no-version)):

```kotlin
import com.google.firebase.Firebase
import com.google.firebase.functions.functions            // Firebase.functions(...)
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.tasks.await                     // Task<T>.await()
```

---

## Why

- Some rules **must not** run on the phone. Anyone can change an APK. If the app computes the price, someone can make it compute 0 TND. The server must decide prices, stock, payments and roles.
- A callable **looks** like a normal suspend function, but it is an HTTPS request to a server far away. It can be slow (cold start), it can time out **after** the server already did the work, and it fails at once without internet. If you don't know this, you will create double orders.
- The SDK throws **one** exception class, `FirebaseFunctionsException`, with 16 different codes. Some codes mean "no internet", some mean "your code has a bug", some mean "the user must do something". You need to know which is which.

---

## Start here: the simple version

Read this first. The sections after it give the full detail.

### A. A restaurant

Think of a restaurant.

| Restaurant | Firebase |
|---|---|
| The customer at the table | The app on the phone |
| The menu and the order slip | The callable name and the data you send (`"placeOrder"`, `{addressId, …}`) |
| The waiter | The Functions SDK: it carries the slip to the kitchen and brings back the answer |
| The kitchen | The Cloud Function, running on Google's servers |
| The price list in the kitchen | The real prices and stock in Firestore. The customer can't change them |
| "Sorry, no more fish" | A **business error**: `FAILED_PRECONDITION` with `reason: "OUT_OF_STOCK"` |

The customer never walks into the kitchen. The customer can only **ask**. The kitchen **decides**.

### B. Two places where code runs

```
   YOUR PHONE                                  GOOGLE'S SERVERS (europe-west1)
 ┌───────────────────────┐    HTTPS POST     ┌───────────────────────────────┐
 │ App                   │ ────────────────► │ Cloud Function "placeOrder"   │
 │  asks: "place my      │  data + tokens    │  checks the user and the app  │
 │  order"               │                   │  reads prices and stock       │
 │                       │ ◄──────────────── │  writes the order             │
 │  shows the answer     │  result or error  │  returns {orderId, total, …}  │
 └───────────────────────┘                   └───────────────────────────────┘
```

| | **Firestore write from the app** | **Callable function** |
|---|---|---|
| Who decides | Security rules (yes/no only) | Your server code (any logic) |
| Works offline | Yes, queued in the local cache | **No.** Fails at once |
| Can compute a price | No: rules can only check, not compute | Yes |
| Can touch other users' data | Only if rules allow it | Yes, the server has admin rights |
| Cost | Firestore reads/writes | Function invocations + time + the Firestore work it does |

### C. The main objects, in one line each

| Object | Simple meaning |
|---|---|
| `FirebaseFunctions` | The **door** to the functions of one region. One per region |
| `HttpsCallableReference` | A **pointer** to one function by name. Creating it costs nothing |
| `HttpsCallableResult` | The **answer**. `.data` holds what the server returned |
| `FirebaseFunctionsException` | The **only** error class. `.code` says what went wrong, `.details` carries extra data |
| `HttpsCallableOptions` | Extra settings for one function (limited-use App Check tokens) |

### D. One call, step by step

```
1. functions.getHttpsCallable("placeOrder")          no network, instant
2. .call(mapOf("addressId" to "a1", ...))            the SDK:
       a. asks FirebaseAuth for the ID token          (cached, refreshed if needed)
       b. asks App Check for its token                (if App Check is installed)
       c. turns your map into JSON
       d. sends POST https://europe-west1-dukkan-app-cc6ef.cloudfunctions.net/placeOrder
3. .await()                                           your coroutine waits (no thread blocked)
4. Server runs the function, returns JSON
5. You get HttpsCallableResult.data  (Map, List, String, Number, Boolean or null)
   or a FirebaseFunctionsException
```

### E. What the app can call

| Kind of function | Who starts it | Does the app call it? |
|---|---|---|
| **Callable** (`onCall`) | The app, with `call()` | **Yes. The only kind we call** |
| HTTP (`onRequest`) | Any HTTP client (a webhook, a browser) | No (possible, but you lose the automatic tokens and error format) |
| Firestore trigger | A document change | No. The app writes a document, the function runs **after** |
| Auth trigger | An account is created or deleted | No |
| Scheduled | A clock ("every 5 minutes") | No |
| Pub/Sub, Task queue | A message in a queue | No |

### F. Errors, in simple words

**Example:** the user slides "Place order", but one item just sold out.

```
Server:  throw new HttpsError("failed-precondition", "OUT_OF_STOCK", { reason: "OUT_OF_STOCK", variantId: "v_12" })
              ↓  HTTP 400 + JSON
Phone:   FirebaseFunctionsException(code = FAILED_PRECONDITION, details = {reason=OUT_OF_STOCK, variantId=v_12})
              ↓  the checkout data source reads details["reason"]
         AppException.Feature(CheckoutFailure.OutOfStock("v_12"))
              ↓  DefaultFailureMapper
         AppFailure.Feature  →  "Sorry, this item just sold out"
```

| Situation | Code you get | User sees |
|---|---|---|
| No internet | `INTERNAL` (cause: `IOException`) | "No internet connection…" (after the mapping in § 9.4) |
| Server too slow | `DEADLINE_EXCEEDED` | "The service is temporarily unavailable…" |
| Business rule refused | `FAILED_PRECONDITION` + `details.reason` | A clear, specific message |
| Function crashed (bug on the server) | `INTERNAL` | "Something went wrong" (reported) |
| Wrong name or wrong region | `NOT_FOUND` | "Something went wrong" (reported) |

### G. Money, in simple words

Our project `dukkan-app-cc6ef` is on **Spark** (free, no card). **Spark cannot deploy functions.** You must switch to **Blaze** (pay as you go, a card is required). Blaze still has a monthly free amount (2 million calls), so a small app usually pays nothing or very little. The **emulator** runs functions on your laptop for free, so you can learn before upgrading (§ 13, § 14).

### How it works, step by step: Amira taps "Place order"

```text
Amira opens the "place order" step → the app creates requestId = a random UUID, ONCE
   ↓
she slides "Place order"
   ↓
functions.getHttpsCallable("placeOrder").call({ addressId, requestId, … }).await()
   ↓  HTTPS POST + ID token + App Check token
SERVER (europe-west1): placeOrder
   checks the user → in one transaction: requestId already done? → return the saved result
                                          else: real prices, stock, write the order
   ├─ success → { orderId, total, … } → HttpsCallableResult.data → order confirmed screen
   └─ refusal or problem → FirebaseFunctionsException(code, details)
         ↓  business refusal: the checkout data source reads details["reason"]
         ↓  other codes: the shared mapper (proposal, § 9.4)
         ↓  → AppException → DefaultFailureMapper → AppFailure
       message, for example: "Sorry, this item just sold out"
```

1. Amira reaches the "place order" step. The app creates a **`requestId`** (a random id) **once**, and keeps it for this order. It is the idempotency key from § 11: it stops a double order.
2. She slides **Place order**. The data source calls the callable `placeOrder` with the address, the payment type and the `requestId`. `await()` waits; the screen shows "placing…".
3. The SDK adds Amira's **ID token** and the **App Check token** (if App Check is installed), turns the data into JSON, and sends an HTTPS request to the function in `europe-west1`.
4. On the server, `placeOrder` checks who is calling. Then, in **one transaction**, it looks for `requestId`. If this request was already done, it returns the saved result. If not, it reads the **real** prices and stock, writes the order, and saves the result.
5. **Success:** the answer (`orderId`, `total`…) comes back in `HttpsCallableResult.data`. The app shows the confirmation.
6. **Failure:** the SDK throws a `FirebaseFunctionsException` with a **code**. A business refusal arrives as `FAILED_PRECONDITION` with a `reason`, for example `OUT_OF_STOCK`. The checkout data source turns it into a feature failure. Other codes go through the shared mapper (§ 9.4).
7. The ViewModel shows the message: "Sorry, this item just sold out". If the network dropped, Amira can try again: the **same** `requestId` makes sure only one order is created.

### H. What to remember

1. The phone asks, the server decides. Prices, stock, payments and roles live on the server.
2. The app only calls **callables**. Everything else runs by itself.
3. Use the **same region** as the server: `Firebase.functions("europe-west1")`.
4. A callable needs the network. There is no offline queue.
5. A timeout does **not** mean "nothing happened". Use an idempotency key for anything that creates or pays.
6. Business errors come as `FAILED_PRECONDITION` with a `reason` in `details`.

---

## 1. What a function is

A **Cloud Function** is a piece of your code (TypeScript/JavaScript or Python for Firebase) that Google runs on its servers when something happens. You don't rent a server, you don't install anything. You upload the code (`firebase deploy --only functions`), and Google starts copies of it when needed and stops them when idle.

| Word | Meaning |
|---|---|
| **Function** | One exported handler, e.g. `export const placeOrder = onCall(...)` |
| **Instance** | One running copy of your code (a small container). Google starts more when traffic grows |
| **Invocation** | One run of the function (one call, one trigger event) |
| **Cold start** | The first invocation on a **new** instance: Google must start the container and load your code first. Slower (§ 10) |
| **Admin SDK** | The server library (`firebase-admin`). It **ignores security rules**: the function can read and write anything. That is why the function must check `request.auth` itself |

### 1.1 Why some logic must not live in the app

| Logic | Why not in the app | Where in Dukkan |
|---|---|---|
| Prices, discounts, totals | A modified APK can send any number. Rules can check a value but cannot recompute a cart | `placeOrder`, `previewCheckout` |
| Stock | Two customers buy the last item at the same time. Only a server transaction can decide who wins | `placeOrder` |
| Payments | Payment provider secrets must never ship in an APK (anyone can extract them) | `addPaymentMethod`, card capture |
| Sending pushes | Sending FCM messages needs server credentials | `onOrderStatusChanged` |
| Admin work | Setting custom claims (`role: "courier"`), creating staff accounts, deleting an account and its data | `onStaffWritten`, `upsertStaff`, `deleteAccount` |
| Counters, aggregates | Many clients updating `ratingAvg` at once would conflict, and anyone could write a fake average | `onReviewWritten` |
| Time-based work | The phone is not always on | `expireOffers`, `nightlyTiers` |

### 1.2 The kinds of triggers

Names are for the **2nd gen** Node.js SDK (`firebase-functions/v2/...`), which [backend 09](../backend/09_cloud_functions.md) uses.

| Trigger | Server code | Starts when | Who waits for it | Dukkan example |
|---|---|---|---|---|
| **Callable** | `onCall` (`v2/https`) | The app calls it with the Firebase SDK | The user (the app awaits the answer) | `placeOrder`, `cancelOrder` |
| **HTTP** | `onRequest` (`v2/https`) | Any HTTP request to its URL | The HTTP caller | A payment provider webhook (later) |
| **Firestore** | `onDocumentCreated` / `Updated` / `Deleted` / `Written` (`v2/firestore`) | A document changes | Nobody: it runs after the write | `onUserCreated` (on `users/{uid}`), `onOrderStatusChanged` |
| **Auth** | Blocking: `beforeUserCreated`, `beforeUserSignedIn` (`v2/identity`). Events: `onUserCreated`, `onUserDeleted` (2nd gen, **Preview** in the docs at the time of writing; the 1st gen `auth.user().onCreate` also exists) | An account is created / signs in / is deleted | Blocking ones: the sign-in waits. Event ones: nobody | Not used. We react to the **Firestore** `users/{uid}` document instead |
| **Scheduled** | `onSchedule` (`v2/scheduler`) | A clock (cron, "every 5 minutes") | Nobody | `expireOffers`, `nightlyTiers` |
| **Pub/Sub** | `onMessagePublished` (`v2/pubsub`) | A message in a Pub/Sub topic | Nobody | Not used |
| **Task queue** | `onTaskDispatched` (`v2/tasks`) | A task you enqueued from another function | Nobody | Not used (an option for delayed work) |

> Blocking Auth functions require upgrading to **Firebase Authentication with Identity Platform**. We don't need them.

**The Android app calls only callables.** Triggers and schedules are the **consequences** of what the app did (it wrote a document, time passed). The app never calls them and never waits for them.

### 1.3 1st gen vs 2nd gen

| | 1st gen | 2nd gen (what we use) |
|---|---|---|
| Runs on | The original Cloud Functions platform | **Cloud Run** (each function is a Cloud Run service) |
| Requests per instance | 1 at a time | Up to **1000** at a time (`concurrency`) → fewer instances, fewer cold starts |
| Max timeout | 9 min | **60 min** for HTTP/callable, 9 min for event triggers |
| Max size | 8 GB RAM, 2 vCPU | 16 GiB RAM, 4 vCPU |
| Import | `firebase-functions/v1` | `firebase-functions/v2/...` |

Google recommends 2nd gen for new functions. You may see "Cloud Run functions" in the Google Cloud console: that is the same thing. **For the Android client, nothing changes**: the SDK calls a callable the same way for both generations.

---

## 2. Regions

Every function runs in one **region** (a Google data center area). Ours: `europe-west1` (Belgium), the same region as our Firestore database, set once on the server:

```typescript
setGlobalOptions({ region: "europe-west1", maxInstances: 10 });   // backend 09 § 2
```

The function's address contains the region:

```
https://europe-west1-dukkan-app-cc6ef.cloudfunctions.net/placeOrder
        └─ region ─┘ └── project ──┘                    └─ name ─┘
```

The client builds this URL from **its own** region setting. It does not ask the server where the function is.

| Client code | URL it calls | Result |
|---|---|---|
| `Firebase.functions` (no region) | `https://us-central1-…/placeOrder` | **`NOT_FOUND`**: nothing is deployed there |
| `Firebase.functions("europe-west1")` | `https://europe-west1-…/placeOrder` | ✓ |

**Why the same region as Firestore:** the function talks to Firestore many times per call. Same region = short distance = faster, and no cross-region network cost. **Why close to the users:** Tunisia → Belgium is a short trip compared with the US.

---

## 3. The `FirebaseFunctions` instance

```kotlin
val functions: FirebaseFunctions = Firebase.functions("europe-west1")
```

| Line part | Meaning |
|---|---|
| `Firebase` | The default `FirebaseApp` (built from `google-services.json`). See [01 § 4](01_firebase_core.md#4-how-firebase-starts-firebaseapp) |
| `.functions("europe-west1")` | Extension function. Same as `FirebaseFunctions.getInstance(FirebaseApp.getInstance(), "europe-west1")`. Returns **the same object every time for the same region**. A different region gives a different instance |
| `Firebase.functions` (property, no region) | Same as `getInstance()` → region **`us-central1`**. Never use it in Dukkan |

The argument is called `regionOrCustomDomain`: you can also pass a full URL like `"https://api.dukkan.tn"` if you put the functions behind your own domain with Firebase Hosting. Not our case.

We never write this line in a ViewModel or a data source. `FirebaseModule` provides it once as a `@Singleton`, with the region and the emulator switch ([backend 13 § 2](../backend/13_android_integration.md#2-firebasemodule-replace-the-auth-guides-version)). Data sources receive `FirebaseFunctions` by constructor injection.

Dependency (BoM, no version), already listed in [backend 01 § 2](../backend/01_project_setup.md):

```toml
firebase-functions = { group = "com.google.firebase", name = "firebase-functions" }
```

### 3.1 What the instance holds

| Inside `FirebaseFunctions` | Effect |
|---|---|
| The region (or custom domain) | Used to build every URL |
| One HTTP client (OkHttp) | Shared by all calls. Connections are reused |
| A link to Auth and App Check (found automatically through Firebase's component system) | Tokens are added to every request without your code (§ 7) |
| Emulator settings, if you called `useEmulator` | URLs point to your laptop (§ 13) |

It holds **no data** and **no cache**. Nothing is saved on the device. That is the big difference with Firestore.

---

## 4. Calling a callable: every method

### 4.1 `getHttpsCallable(name)`: a pointer

```kotlin
val placeOrder: HttpsCallableReference = functions.getHttpsCallable("placeOrder")
```

- **Local.** No network, never fails, even if the function doesn't exist. A wrong name only shows up at `call()` as `NOT_FOUND`.
- The name is the **exported name** in the server code (`export const placeOrder = onCall(...)`). Case-sensitive.
- Cheap: you can create it on every call. No need to keep it in a field.

With options (Kotlin builder extension, import `com.google.firebase.functions.getHttpsCallable`):

```kotlin
val ref = functions.getHttpsCallable("placeOrder") {
    limitedUseAppCheckTokens = true        // § 7.2
}
```

There is also `getHttpsCallableFromUrl(url)` for a function addressed by its full URL. We don't need it.

### 4.2 `call(data)`: the request

```kotlin
val result: HttpsCallableResult = functions
    .getHttpsCallable("placeOrder")
    .call(mapOf("addressId" to "a1", "paymentMethod" to "cash", "expectedTotal" to 765300L))
    .await()
```

| Line | What happens |
|---|---|
| `.call(data)` | Returns `Task<HttpsCallableResult>` at once. In the background the SDK gets the tokens, encodes `data` to JSON and sends one HTTPS `POST`. `call()` with no argument sends `null` |
| `.await()` | Suspends until the server answers. **Returns** the result, or **throws** (§ 9). See [01 § 6.2](01_firebase_core.md#62-the-coroutine-way-await) |

What `await()` does **not** do:

| Situation | Result |
|---|---|
| Your coroutine is cancelled (user left the screen) | `await()` stops waiting. **The HTTP request is not cancelled**, and the server finishes the work anyway. The order may be placed even though the screen is gone |
| The request fails | **No automatic retry by the Functions SDK.** Retrying is your decision (§ 11) |

### 4.3 `HttpsCallableResult.data`: the answer

```kotlin
val data: Any? = result.data            // also result.getData()
@Suppress("UNCHECKED_CAST")
val map = data as? Map<String, Any?> ?: error("placeOrder: unexpected response $data")
```

| Server returned (JavaScript) | `result.data` on Android |
|---|---|
| `{ orderId: "o1", total: 765300 }` | `Map<String, Any?>` (a `HashMap`) |
| `[1, 2, 3]` | `List<Any?>` |
| `"ok"` | `String` |
| `42` | `Integer` (small), `Long` (big) or `Double` (decimal). See § 5.3 |
| `true` | `Boolean` |
| `null` or nothing (`return;`) | `null` |

`data` is typed `Any?`: the SDK cannot know your shape. **You** convert it to a DTO (§ 5.3), in the data layer.

### 4.4 Threads

| Step | Thread |
|---|---|
| `getHttpsCallable`, `call()` | The thread you call from (Main in `viewModelScope`). Returns at once |
| Getting tokens, encoding JSON, HTTP | Firebase's and OkHttp's **own background threads** |
| After `await()` | Your coroutine resumes on **its** dispatcher (Main) |

So no `withContext(Dispatchers.IO)` is needed, same as Auth and Firestore ([01 § 6.3](01_firebase_core.md#63-threads-no-dispatchersio-needed)).

---

## 5. Data in and out (serialization)

The SDK sends `{"data": <your value as JSON>}` and reads back `{"result": …}` or `{"error": …}`.

### 5.1 What you may send

| Allowed | Notes |
|---|---|
| `null`, `String`, `Boolean` | As is |
| `Int`, `Double`, `Float` | JSON numbers |
| `Long` | Sent as a **wrapped** value `{"@type": "type.googleapis.com/google.protobuf.Int64Value", "value": "765300"}`, because JavaScript numbers lose precision above 2^53. The server SDK unwraps it into a normal number |
| `Map<String, *>` | Keys **must** be `String`. Values must be allowed types (checked recursively) |
| `List<*>` | Elements must be allowed types |
| `JSONObject`, `JSONArray`, `JSONObject.NULL` | Accepted as is |

| **Not** allowed | What happens |
|---|---|
| A Kotlin `data class`, an `enum`, `Uri`, `Date`, `Instant`, `Timestamp`, `GeoPoint`, `Array<T>` | `IllegalArgumentException("Object cannot be encoded in JSON: …")`. **Not** a `FirebaseFunctionsException`. Thrown by `await()` before any network call |
| A `Map` with non-`String` keys | `IllegalArgumentException("Object keys must be strings.")` |
| `NaN`, `Infinity` | Not valid JSON |

So you convert your DTO to a map yourself. Dates go as **epoch milliseconds** (`Long`) or ISO strings, enums as their `name`, money as **millimes** (`Long`, never `Double`).

### 5.2 Kotlin → request

```kotlin
data class PlaceOrderRequestDto(
    val requestId: String,
    val addressId: String,
    val paymentMethod: String,      // "cash" | "card" | "wallet"
    val expectedTotalMillimes: Long,
    val customerNote: String?,
)

fun PlaceOrderRequestDto.toMap(): Map<String, Any?> = mapOf(
    "requestId" to requestId,
    "addressId" to addressId,
    "paymentMethod" to paymentMethod,
    "expectedTotal" to expectedTotalMillimes,
    "customerNote" to customerNote,
)
```

| Line | Why |
|---|---|
| `data class …Dto` | Lives in `data/model`. The domain never sees it |
| `"expectedTotal" to …` | The key is the **server's** field name. Keep the names in one place (this function) |
| `customerNote` may be `null` | A `null` value is sent as JSON `null`. The server sees `null`, not "missing". If the server treats them differently, leave the key out instead |

### 5.3 Response → Kotlin (the number trap)

The response is decoded with Android's `org.json`. A JSON number becomes **`Integer`** if it fits, else **`Long`**, else **`Double`**. So `765300` arrives as an `Integer`, not a `Long`:

```kotlin
val total = map["total"] as Long          // ✗ ClassCastException: Integer cannot be cast to Long
val total = (map["total"] as Number).toLong()   // ✓ works for Integer, Long and Double
```

A safe mapper:

```kotlin
@Suppress("UNCHECKED_CAST")
fun Any?.toPlaceOrderResult(): PlaceOrderResultDto {
    val map = this as? Map<String, Any?> ?: throw IllegalStateException("placeOrder: not a map")
    return PlaceOrderResultDto(
        orderId = map["orderId"] as String,
        number = map["number"] as String,
        totalMillimes = (map["totals"] as Map<String, Any?>)["total"].let { (it as Number).toLong() },
        etaFromMillis = (map["etaFrom"] as? Number)?.toLong(),
    )
}
```

If the server changes its shape, this throws `ClassCastException`/`IllegalStateException`. `guardException` turns it into `AppException.Unexpected` → `AppFailure.Unknown` → **reported**. That is correct: it is a contract bug between app and server, and we want to know.

> **Server-side `Timestamp`:** if a function returns a Firestore `Timestamp`, it arrives as a map like `{_seconds: …, _nanoseconds: …}` (its JSON form), not as a Kotlin type. Return epoch milliseconds from the server instead.

---

## 6. Timeouts

Two timeouts exist, one on each side:

| Timeout | Default | Set with | When it fires |
|---|---|---|---|
| **Client** (the phone stops waiting) | **70 s** (the SDK code and the callable guide say 70 s; the API reference text says 60 s) | `ref.setTimeout(30, TimeUnit.SECONDS)` or `ref.withTimeout(…)` (returns a new reference) | `DEADLINE_EXCEEDED`, cause `InterruptedIOException` |
| **Server** (Google stops the function) | 60 s | `onCall({ timeoutSeconds: 120 }, …)`, max 3600 s (60 min) for 2nd gen callables | The function is killed. The client gets an error (usually `DEADLINE_EXCEEDED` or `INTERNAL`) |

```kotlin
val ref = functions.getHttpsCallable("placeOrder").withTimeout(30, TimeUnit.SECONDS)
```

| Choice | Why |
|---|---|
| Client timeout **shorter** than the server's | The user gets an answer before the server gives up. But the server may still finish the work after the phone stopped waiting. That is the idempotency problem (§ 11) |
| Client timeout **longer** than the server's | Only useful for long jobs. If you raise one, raise both |

A user staring at a spinner for 70 s is a bad experience. For `placeOrder` a client timeout around 20–30 s is reasonable, **only** with an idempotency key.

---

## 7. Tokens sent automatically

You never add tokens yourself. Before each call, the SDK collects them and adds HTTP headers:

| Header | Comes from | If missing |
|---|---|---|
| `Authorization: Bearer <ID token>` | `FirebaseAuth` (the 1-hour ID token, refreshed if needed, see [02 § 8](02_authentication.md#8-sessions-and-tokens)) | Nobody signed in → no header → the server sees `request.auth == undefined` |
| `X-Firebase-AppCheck: <token>` | App Check, **if** the App Check library is installed ([04](04_app_check_play_integrity.md)) | No App Check → no header → a function with `enforceAppCheck: true` refuses the call |
| `Firebase-Instance-ID-Token` | The legacy FCM token, if Messaging is installed | Rarely used by the server |

**What can go wrong before the request even leaves the phone:** getting the Auth token. If the session was revoked (password changed on another phone) the Auth SDK fails, and `await()` throws the **Auth** exception (`FirebaseAuthInvalidUserException`, `ERROR_USER_TOKEN_EXPIRED`), not a `FirebaseFunctionsException`. Our mapper already handles Auth exceptions → `SessionExpired`. A failed App Check token does **not** stop the call: the SDK sends a placeholder, and the server decides.

### 7.1 What the server sees

A minimal 2nd gen callable (server side, TypeScript), only to see the fields. Our real ones are in [backend 09](../backend/09_cloud_functions.md):

```typescript
import { onCall, HttpsError } from "firebase-functions/v2/https";

export const hello = onCall({ enforceAppCheck: true }, async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Sign in first");
  const uid = request.auth.uid;
  const role = request.auth.token.role;      // custom claim, if set
  const appId = request.app?.appId;           // set when the App Check token is valid
  const name = request.data.name;             // what the app sent
  return { greeting: `Hello ${name}` };       // becomes HttpsCallableResult.data
});
```

| Line | Meaning |
|---|---|
| `onCall({ enforceAppCheck: true }, …)` | Options first, then the handler. With `enforceAppCheck`, a missing or invalid App Check token is refused **before** your handler runs |
| `request.auth` | `undefined` if no valid ID token was sent. If the header carried an **invalid** token, the framework refuses the call with `unauthenticated` before your code runs |
| `request.auth.uid` | The verified user id. **Trust this**, never a `uid` sent in `data` |
| `request.auth.token` | The decoded ID token: `email`, `email_verified`, custom claims (`role`, `storeId`, see [backend 09 § 7](../backend/09_cloud_functions.md#7-staff-claims)) |
| `request.app` | App Check data (`appId`). `undefined` when no valid token was sent and enforcement is off |
| `request.data` | Your `call(data)` value, already decoded (`Long` wrappers unwrapped) |
| `return { … }` | Must be JSON-encodable. Sent back as `{"result": …}` |
| `throw new HttpsError(code, message, details)` | Sent back as `{"error": {status, message, details}}` (§ 9) |
| Any **other** thrown error | Sent back as `INTERNAL` with message `"INTERNAL"`. The real error is **hidden** from the client and only appears in the function logs. That is on purpose: stack traces can leak secrets |

> **Debug hint from the server SDK source:** when the Auth or App Check token is rejected, the framework writes a warning in the function logs: "Callable request verification failed: AppCheck token was rejected." / "Auth token was rejected." Both reach the phone as the same `UNAUTHENTICATED` code. The logs tell you which one.

### 7.2 Limited-use App Check tokens (replay protection)

A normal App Check token can be reused for its whole lifetime. If an attacker copies one from a real request, they can replay it. For very sensitive callables you can ask for a **limited-use** token, valid for **one** call:

```kotlin
// Android
val ref = functions.getHttpsCallable("placeOrder") { limitedUseAppCheckTokens = true }
```

```typescript
// Server
export const placeOrder = onCall({ enforceAppCheck: true, consumeAppCheckToken: true }, …);
```

| Cost | Detail |
|---|---|
| Latency | Each call fetches a fresh token from Play Integrity, and the server makes an extra round trip to mark it as used |
| Quota | Play Integrity has a daily request quota |
| Setup | The function's service account needs the "Firebase App Check Token Verifier" role. At the time of writing the docs call replay protection **beta**, Node.js only |

For Dukkan, normal tokens are enough at first. Consider limited-use tokens for `placeOrder` and `addPaymentMethod` later.

---

## 8. Streaming callables

Since Functions Android SDK 21.2.0 (March 2025) a callable can send **partial results** while it works (for example, text from an AI model word by word). The server checks `request.acceptsStreaming` and calls `response.sendChunk(...)`. On Android, `stream(data)` returns a Reactive Streams `Publisher<StreamResponse>`; with `kotlinx-coroutines-reactive` you turn it into a `Flow`:

```kotlin
functions.getHttpsCallable("getForecast")
    .stream(mapOf("locations" to listOf("Tunis")))
    .asFlow()                                       // kotlinx-coroutines-reactive
    .collect { response ->
        when (response) {
            is StreamResponse.Message -> showPartial(response.message.data)   // a chunk
            is StreamResponse.Result -> showFinal(response.result.data)       // the end
        }
    }
```

Dukkan has no use for it today: our callables return one small answer. It is here so you recognize it.

---

## 9. Errors: `FirebaseFunctionsException`

### 9.1 What the exception carries

```kotlin
catch (e: FirebaseFunctionsException) {
    val code: FirebaseFunctionsException.Code = e.code   // INTERNAL, NOT_FOUND, …
    val message: String? = e.message                      // server's text, or the code name
    val details: Any? = e.details                         // server's extra data, decoded like result.data
    val cause: Throwable? = e.cause                       // IOException for network failures
}
```

| Property | Meaning | Use it for |
|---|---|---|
| `code` | One of the 17 values of `FirebaseFunctionsException.Code` (gRPC status codes) | The main decision |
| `message` | The `message` of `HttpsError`, or the code's name (`"INTERNAL"`) | **Logs only.** It's English developer text, never show it to users |
| `details` | The third argument of `HttpsError`, decoded to `Map` / `List` / primitives. `null` if none | **Business errors** (§ 9.5) |
| `cause` | The low-level reason when the error happened on the phone (`UnknownHostException`, `SocketTimeoutException`, `JSONException`) | Telling "offline" apart from "server bug" (§ 9.3) |

On the wire, an error looks like this (HTTP status from the code, here 400):

```json
{ "error": { "status": "FAILED_PRECONDITION", "message": "OUT_OF_STOCK",
             "details": { "reason": "OUT_OF_STOCK", "variantId": "v_12", "available": 0 } } }
```

### 9.2 Exceptions that are **not** `FirebaseFunctionsException`

| Exception | When | Lands in our pipeline as |
|---|---|---|
| `IllegalArgumentException` | Your `data` contains a type the serializer refuses (§ 5.1) | `Unexpected` → `Unknown`, reported (a bug) |
| `FirebaseAuthInvalidUserException` etc. | Getting the ID token failed (session revoked, account disabled) | Already mapped: `SessionExpired`, `UserDisabled` |
| `FirebaseNetworkException` | Auth needed to refresh the ID token while offline | `Network.NoConnection` |
| `ClassCastException`, `IllegalStateException` | **Your** DTO mapper didn't match the response | `Unexpected` → `Unknown`, reported |
| `CancellationException` | Your coroutine was cancelled | Rethrown by `guardException`, never mapped ([01 § 6.4](01_firebase_core.md#64-cancellationexception-must-escape)) |

### 9.3 Every code

How the code is chosen, from the SDK source:

1. **The request never got an answer** (OkHttp `IOException`): a timeout (`InterruptedIOException`, includes `SocketTimeoutException`) → `DEADLINE_EXCEEDED`. **Anything else, including "no internet" (`UnknownHostException`, `ConnectException`) → `INTERNAL`**, with the `IOException` as `cause`.
2. **An answer came:** the HTTP status gives a first code (400 → `INVALID_ARGUMENT`, 401 → `UNAUTHENTICATED`, 403 → `PERMISSION_DENIED`, 404 → `NOT_FOUND`, 409 → `ABORTED`, 429 → `RESOURCE_EXHAUSTED`, 499 → `CANCELLED`, 500 → `INTERNAL`, 501 → `UNIMPLEMENTED`, 503 → `UNAVAILABLE`, 504 → `DEADLINE_EXCEEDED`, anything else → `UNKNOWN`). Then, if the body has `error.status`, **that** status wins.
3. **The answer is broken** (not JSON, no `result` field) → `INTERNAL`.

Point 1 is the surprise: **offline is `INTERNAL`, not `UNAVAILABLE`.** If you map `INTERNAL` straight to "server bug", every offline user sees "Something went wrong" and you get a crash report for each.

| Code | Typical cause | Who causes it | Proposed `AppException` | `AppFailure` | Reported? |
|---|---|---|---|---|---|
| `OK` | Never thrown | — | `Unexpected` | `Unknown` | yes |
| `CANCELLED` | Server threw `cancelled`, or a proxy returned 499 | Server | `Functions.Cancelled` | `Unknown` | yes |
| `UNKNOWN` | Server threw `unknown`, or an unexpected HTTP status (502, a captive Wi-Fi portal page) | Server / network | `Functions.Unknown` | `Unknown` | yes |
| `INVALID_ARGUMENT` | Our function rejected malformed input (`HttpsError("invalid-argument")`), or the request was malformed (400) | Our app (bug) | `Functions.InvalidArgument` | `Unknown` | yes |
| `DEADLINE_EXCEEDED` | Client timeout (§ 6), or 504. **The server may have finished the work** | Network / slow server | `Network.Timeout` (exists) | `Network.ServiceUnavailable` | no |
| `NOT_FOUND` | No function with this name **in this region** (wrong name, wrong region, not deployed). Also if the server throws `not-found` | Our setup (bug) | `Functions.NotFound` | `Unknown` | yes |
| `ALREADY_EXISTS` | Server threw `already-exists` | Server decision | `Functions.AlreadyExists` | `Data.AlreadyExists` | no |
| `PERMISSION_DENIED` | Server threw `permission-denied` (e.g. a customer calling a staff function) | User / server decision | `Functions.PermissionDenied` | `Data.PermissionDenied` | no |
| `RESOURCE_EXHAUSTED` | Server threw `resource-exhausted` (our own rate limit), or 429 (too many requests at once, e.g. `maxInstances` reached) | Load | `Functions.ResourceExhausted` | `Network.RateLimited` | no |
| `FAILED_PRECONDITION` | **Our business refusals** (`fail(reason)` in backend 09 § 2). Should be caught by the feature data source (§ 9.5). Reaching the shared mapper means a feature forgot to translate it | Business rule | `Functions.FailedPrecondition` | `Unknown` (if untranslated) | yes (a forgotten mapping is a bug) |
| `ABORTED` | Server threw `aborted` (e.g. a transaction kept losing a race), or 409 | Contention | `Functions.Aborted` | `Data.Conflict` (retryable) | no |
| `OUT_OF_RANGE` | Server threw `out-of-range` | Server | `Functions.OutOfRange` | `Unknown` | yes |
| `UNIMPLEMENTED` | Server threw `unimplemented`, or 501 | Server | `Functions.Unimplemented` | `Unknown` | yes |
| `INTERNAL` | **(a) Offline / connection failed** (cause is an `IOException`). **(b)** The function threw a non-`HttpsError` (a crash on the server). **(c)** Broken response | (a) network, (b)(c) bug | (a) `Network.NoConnection`, (b)(c) `Functions.Internal` | (a) `Network.NoConnection`, (b)(c) `Unknown` | (a) no, (b)(c) yes |
| `UNAVAILABLE` | Server threw `unavailable`, or 503 (service temporarily down, overloaded) | Server / Google | `Functions.Unavailable` | `Network.ServiceUnavailable` | no |
| `DATA_LOSS` | Server threw `data-loss` | Server | `Functions.DataLoss` | `Unknown` | yes |
| `UNAUTHENTICATED` | (a) Our `requireAuth` (nobody signed in). (b) The ID token was rejected. (c) **App Check token missing/invalid with `enforceAppCheck`** | Session / App Check | `Functions.Unauthenticated` | `Auth.SessionExpired` | no |

> **`UNAUTHENTICATED` has three causes, and one of them isn't about the session.** On a rooted phone or a sideloaded APK, App Check fails, the user sees "Your session has expired", signs in again, and fails again. While you roll out App Check enforcement ([04](04_app_check_play_integrity.md)), watch the function logs for "AppCheck token was rejected".

> **Rule for our server contract:** business refusals use **only** `failed-precondition` with a `reason`. Never use `not-found` for "order not found": use `fail("ORDER_NOT_FOUND")`. Then `NOT_FOUND` on the phone always means "function missing / wrong region", which is a bug we want reported.

### 9.4 Proposed mapping (a suggestion, not a change to make now)

This follows the pattern the project already uses for Firestore: **one `AppException` case per code**, and a `when` with **no `else`**, so a new code doesn't compile until someone decides.

```kotlin
// AppException.kt: new family, next to Firestore
sealed class Functions(cause: Throwable?) : AppException(cause) {
    class Cancelled(cause: Throwable? = null) : Functions(cause)
    class Unknown(cause: Throwable? = null) : Functions(cause)
    class InvalidArgument(cause: Throwable? = null) : Functions(cause)
    class NotFound(cause: Throwable? = null) : Functions(cause)          // wrong name/region
    class AlreadyExists(cause: Throwable? = null) : Functions(cause)
    class PermissionDenied(cause: Throwable? = null) : Functions(cause)
    class ResourceExhausted(cause: Throwable? = null) : Functions(cause)
    class FailedPrecondition(cause: Throwable? = null) : Functions(cause) // untranslated business reason
    class Aborted(cause: Throwable? = null) : Functions(cause)
    class OutOfRange(cause: Throwable? = null) : Functions(cause)
    class Unimplemented(cause: Throwable? = null) : Functions(cause)
    class Internal(cause: Throwable? = null) : Functions(cause)          // the function crashed
    class Unavailable(cause: Throwable? = null) : Functions(cause)
    class DataLoss(cause: Throwable? = null) : Functions(cause)
    class Unauthenticated(cause: Throwable? = null) : Functions(cause)
}
```

```kotlin
// AppFirebaseExceptionMapper.kt
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.FirebaseFunctionsException.Code as FnCode

fun map(throwable: Throwable): AppException = when (throwable) {
    is AppException -> throwable
    is FirebaseNetworkException, is IOException -> AppException.Network.NoConnection(throwable)
    is FirebaseTooManyRequestsException -> AppException.Network.TooManyRequests(throwable)
    is FirebaseAuthException -> mapAuth(throwable)
    is FirebaseFirestoreException -> mapFirestore(throwable)
    is FirebaseFunctionsException -> mapFunctions(throwable)          // new
    else -> AppException.Unexpected(throwable)
}

/** No `else`, like mapFirestore. */
private fun mapFunctions(e: FirebaseFunctionsException): AppException = when (e.code) {
    FnCode.INTERNAL ->
        if (e.cause is IOException) AppException.Network.NoConnection(e)  // the SDK reports "offline" as INTERNAL
        else AppException.Functions.Internal(e)
    FnCode.DEADLINE_EXCEEDED -> AppException.Network.Timeout(e)
    FnCode.CANCELLED -> AppException.Functions.Cancelled(e)
    FnCode.UNKNOWN -> AppException.Functions.Unknown(e)
    FnCode.INVALID_ARGUMENT -> AppException.Functions.InvalidArgument(e)
    FnCode.NOT_FOUND -> AppException.Functions.NotFound(e)
    FnCode.ALREADY_EXISTS -> AppException.Functions.AlreadyExists(e)
    FnCode.PERMISSION_DENIED -> AppException.Functions.PermissionDenied(e)
    FnCode.RESOURCE_EXHAUSTED -> AppException.Functions.ResourceExhausted(e)
    FnCode.FAILED_PRECONDITION -> AppException.Functions.FailedPrecondition(e)
    FnCode.ABORTED -> AppException.Functions.Aborted(e)
    FnCode.OUT_OF_RANGE -> AppException.Functions.OutOfRange(e)
    FnCode.UNIMPLEMENTED -> AppException.Functions.Unimplemented(e)
    FnCode.UNAVAILABLE -> AppException.Functions.Unavailable(e)
    FnCode.DATA_LOSS -> AppException.Functions.DataLoss(e)
    FnCode.UNAUTHENTICATED -> AppException.Functions.Unauthenticated(e)
    FnCode.OK -> AppException.Unexpected(e)                            // never thrown in practice
}
```

| Line | Why |
|---|---|
| `Code as FnCode` | The file already imports Firestore's `Code`. Both enums have the same names, so an alias avoids a clash |
| `is FirebaseFunctionsException` before `else` | It extends `FirebaseException`, not `FirebaseNetworkException`, so without this line every function error would become `Unexpected` |
| `e.cause is IOException` | The only way to tell "phone offline" from "function crashed": both are `INTERNAL` |
| `DEADLINE_EXCEEDED -> Network.Timeout` | Reuses the case that already exists (and is already mapped to `ServiceUnavailable`) |

And in `DefaultFailureMapper.toFailure()`:

```kotlin
// Functions
is AppException.Functions.Unauthenticated -> AppFailure.Auth.SessionExpired
is AppException.Functions.PermissionDenied -> AppFailure.Data.PermissionDenied
is AppException.Functions.AlreadyExists -> AppFailure.Data.AlreadyExists
is AppException.Functions.Aborted -> AppFailure.Data.Conflict
is AppException.Functions.ResourceExhausted -> AppFailure.Network.RateLimited
is AppException.Functions.Unavailable -> AppFailure.Network.ServiceUnavailable

// …and in the "developer / configuration bugs" group (→ Unknown, reported):
is AppException.Functions.Cancelled,
is AppException.Functions.Unknown,
is AppException.Functions.InvalidArgument,
is AppException.Functions.NotFound,
is AppException.Functions.FailedPrecondition,
is AppException.Functions.OutOfRange,
is AppException.Functions.Unimplemented,
is AppException.Functions.Internal,
is AppException.Functions.DataLoss -> AppFailure.Unknown
```

[Backend 09 § 9.2](../backend/09_cloud_functions.md#92-the-shared-mapper-firebasefunctionsexception) uses exactly this proposal for Dukkan (the `AppException.Functions` family, offline → `NoConnection`, `NOT_FOUND` reported).

### 9.5 Business errors: from `details` to `AppFailure.Feature`

`AppFailure.Feature` is an **open** interface: each feature declares its own sealed failures (`CheckoutFailure : AppFailure.Feature`). `AppException.Feature(failure, cause)` carries one through the data layer, and `DefaultFailureMapper` returns it unchanged (`is AppException.Feature -> failure`). It is **not** `Unknown`, so it is **not** reported: a sold-out item is not a bug.

The path, end to end:

```
SERVER (backend 09 § 2)                      fail("OUT_OF_STOCK", { variantId })
  └─ throw new HttpsError("failed-precondition", "OUT_OF_STOCK", { reason: "OUT_OF_STOCK", variantId })
WIRE                                         400 {"error":{"status":"FAILED_PRECONDITION","message":"OUT_OF_STOCK","details":{…}}}
PHONE, SDK                                   FirebaseFunctionsException(FAILED_PRECONDITION, details = Map)
PHONE, CheckoutRemoteDataSource              catch FAILED_PRECONDITION → read details["reason"]
                                             throw AppException.Feature(CheckoutFailure.OutOfStock("v_12"), e)
PHONE, guardException                        AppException passes through unchanged
PHONE, repository guardFailure               DefaultFailureMapper → AppResult.Failure(CheckoutFailure.OutOfStock)
PHONE, ViewModel                             CheckoutFailure.toUiText() → "Sorry, this item just sold out"
```

| Design rule | Why |
|---|---|
| The **feature** data source translates `FAILED_PRECONDITION`, not the shared mapper | The shared mapper must not know about checkout. Each feature owns its reasons ([backend 13 § 6](../backend/13_android_integration.md#6-callables-and-feature-failures), option 1) |
| The reason is a **stable code** (`"OUT_OF_STOCK"`), never a sentence | Sentences change and are English. Codes are a contract. The app turns them into translated text (ar, fr, en) |
| `reason` lives in `details`, not only in `message` | `details` is structured: it can also carry `variantId`, `available`, `newTotal` |
| Read numbers in `details` with `as? Number` | Same number trap as § 5.3 |
| An unknown reason never crashes | An old app meets a new server reason → a fallback failure. Decide if that fallback should be `AppFailure.Unknown` (reported, so you notice old apps) or a feature `Unknown` (not reported) |

A business refusal that must **still save something** (e.g. counting a wrong delivery code) cannot be thrown from inside a transaction: the throw rolls back the write. Backend 09 § 5 returns `{ok: false, attemptsLeft}` instead. On the phone that is a **success** with a "no" inside, not an exception.

---

## 10. Cold starts and latency

| Phase | Typical time | Notes |
|---|---|---|
| Phone → Google → phone (network) | Tens to hundreds of ms | Depends on the user's connection |
| **Cold start** (new instance) | Often 1–several seconds | Google starts a container and loads your code (Node.js modules, `initializeApp`). Happens after deploys, after idle periods, and when traffic grows |
| Your code (Firestore reads/writes, a transaction) | Tens of ms to seconds | `placeOrder` reads many documents |

How to reduce it:

| Option | Effect | Cost |
|---|---|---|
| 2nd gen **concurrency** (default > 1) | One instance serves many calls → fewer cold starts | None |
| `minInstances: 1` on `placeOrder` | One instance always warm | **Billed while idle**, all the time |
| Keep imports small and lazy | Faster start | Code discipline |
| Same region as Firestore and close to users (`europe-west1`) | Less network time | None |

On the phone: always show progress (the slider stays in "placing…" state), and never block the UI thread. A cold start is normal, not an error.

---

## 11. Idempotency and retries

**Idempotent** = doing it twice gives the same result as doing it once.

The dangerous case:

```
Phone                         Server
 │ placeOrder ──────────────► │ order #DK-2048 created, stock reserved, cart cleared
 │                            │ answer sent…
 │   (tunnel, Wi-Fi drops)    │      …lost
 │ DEADLINE_EXCEEDED          │
 │ "Try again"? ─────────────►│ ??? a second order?
```

`DEADLINE_EXCEEDED` and `INTERNAL`-offline **don't tell you whether the server did the work**. Retries come from three places: the user taps again, your code retries, and the HTTP library underneath (OkHttp can silently retry a request when a connection fails, in some cases after the body was sent). The Functions SDK has no retry option of its own.

The fix is an **idempotency key**:

| Step | Who | What |
|---|---|---|
| 1 | App | When the user **starts** the action (enters the "place order" step), create `requestId = UUID.randomUUID().toString()` **once**. Keep it in the screen state (survives recomposition; use `SavedStateHandle` to survive process death) |
| 2 | App | Send the **same** `requestId` on every attempt for this action |
| 3 | Server | Inside the transaction, first read a marker doc for `requestId`. If it exists, return the saved result. Else do the work and save the result in the marker, in the **same** transaction ([backend 09 § 2 `once`](../backend/09_cloud_functions.md#2-project-skeleton)) |
| 4 | App | After a **success**, throw the key away. A new order needs a new key |

| Mistake | Result |
|---|---|
| New UUID on each attempt | No protection at all |
| Marker written **outside** the transaction | A crash between the two writes breaks the guarantee |
| Same key reused for a **new** order | The server returns the **old** order |

In Dukkan, `placeOrder` clears the cart in the same transaction, so a replay fails with `CART_EMPTY` instead of creating a second order. That avoids the double order, but the user who actually succeeded sees an error. A `requestId` turns the replay into the original success.

**Triggers retry too.** Firestore triggers are delivered **at least once**: the same event can run twice. Every trigger must be safe to repeat (backend 09 "Why").

---

## 12. Offline

| | Firestore write | Callable |
|---|---|---|
| Offline | Saved locally, sent later, listeners update at once | **Fails at once**: `INTERNAL` with an `IOException` cause (`UnknownHostException`) |
| Queue | Built in | **None** |
| Survives app kill | Yes (local cache) | No |

**Customer app:** placing an order offline must fail **visibly** (a clear "No internet" message, slider blocked). Never queue a payment silently.

**Team app:** couriers work in basements and lifts. Their actions (scan a bag, mark delivered) must not be lost. They go through an **outbox**: a Room table + a WorkManager worker that replays the callables when the network returns, each with its `requestId`. See [backend 13 § 7b](../backend/13_android_integration.md#7b-team-app-outbox-offline-callables-s023).

---

## 13. The emulator

The Firebase Emulator Suite runs your functions **on your laptop**, for free, on Spark.

```bash
firebase emulators:start     # functions on port 5001, firestore 8080, auth 9099
```

```kotlin
// FirebaseModule (debug only, see backend 13 § 2)
Firebase.functions("europe-west1").apply {
    if (BuildConfig.USE_FIREBASE_EMULATORS) useEmulator("10.0.2.2", 5001)
}
```

| Line | Why |
|---|---|
| `useEmulator(host, port)` | All calls go to `http://host:port/<project>/<region>/<name>` instead of Google. Must run **before the first call**. `@Singleton` guarantees it runs once |
| `10.0.2.2` | The Android **emulator**'s name for your laptop. On a real phone, use your laptop's LAN IP |
| `http://` | The emulator has no HTTPS. Android blocks cleartext HTTP by default: you need a **debug-only** network security config ([auth 04](../auth/04_build_guide_tdd.md)) |
| Region still matters | The emulator URL contains the region. A wrong region → `NOT_FOUND`, same as production |

What changes in the emulator:

| | Emulator | Production |
|---|---|---|
| Auth tokens | Accepted from the Auth emulator | Real tokens |
| App Check | Not enforced the same way: test enforcement on a real project with a debug token | Enforced |
| Cold starts, limits, cost | Not realistic | Real |
| `functions:shell` | Call functions from a terminal | — |
| Logs | In the emulator terminal and UI (`localhost:4000`) | Google Cloud Logging / Firebase console |

---

## 14. Costs and the Blaze requirement

**Spark (free) cannot deploy functions.** Since 2020, deploying any function needs the **Blaze** plan, because functions are built and stored with paid Google Cloud services (Cloud Build, Artifact Registry). Blaze needs a billing account (a card). Blaze **keeps the free amounts**; you pay only above them.

Blaze free amounts for Cloud Functions (from the pricing page; check it again before you rely on it):

| Resource | Free per month | After that |
|---|---|---|
| Invocations | 2,000,000 | $0.40 per million |
| Compute time | 400,000 GB-seconds, 200,000 CPU-seconds | Google Cloud prices |
| Outbound network | 5 GB | $0.12/GB |
| Cloud Build (deploys) | 120 build-minutes per **day** | $0.003/min |
| Artifact Registry (stored function images) | 500 MB | Per GB stored |

In simple words: a call costs a tiny amount of money, a **slow** call costs more than a fast one (you pay for time), and a function that **reads 50 documents** also pays for 50 Firestore reads. `minInstances` costs money even when nobody uses the app. Old function images pile up in Artifact Registry; when the Firebase CLI offers to set a cleanup policy for them, accept it.

**Budget alert, the same day you switch to Blaze** (Google Cloud console → Billing → Budgets & alerts, see [auth 01](../auth/01_console_setup.md)): e.g. 10 USD/month with email alerts at 50 %, 90 %, 100 %. **A budget only sends emails. It does not stop spending.** `maxInstances` (we use 10) is the real safety limit against a runaway loop or an attack.

---

## 15. How it fits our architecture

```
presentation   CheckoutViewModel ── intent PlaceOrder ──► PlaceOrderUseCase
domain         PlaceOrderUseCase ──► CheckoutRepository (interface) → AppResult<PlacedOrder>
data           CheckoutRepositoryImpl ── failureMapper.guardFailure { } ──►
               CheckoutRemoteDataSource ── guardException { } ── FirebaseFunctions.getHttpsCallable("placeOrder")
```

| Layer | Knows about Functions? | Job |
|---|---|---|
| `CheckoutRemoteDataSource` (data) | **Yes, the only one** | Builds the map from the DTO, calls the callable, converts `result.data` to a response DTO, translates `FAILED_PRECONDITION` reasons into `AppException.Feature`. Everything inside `guardException { }` |
| `CheckoutRepositoryImpl` (data) | No (only DTOs) | Maps DTO ↔ domain model (`Millimes`), wraps in `failureMapper.guardFailure { }` → `AppResult` |
| Use case (domain) | No | Business orchestration, pure Kotlin |
| ViewModel (presentation) | **No** | Turns `AppResult` into state and effects. Creates and keeps the `requestId` for the current attempt (it's UI intent state) |

Why never call a callable from a ViewModel:
- The ViewModel would import `com.google.firebase.functions` (backend 13's check forbids `com.google.firebase` in `presentation/` and `domain/`).
- It couldn't be unit-tested without Firebase.
- The error translation and the DTO parsing would be copied into every screen.

The data source shape is in [backend 13 § 6](../backend/13_android_integration.md#6-callables-and-feature-failures) (option 1).

---

## 16. Testing

| What | How |
|---|---|
| `CheckoutFailure.fromReason(reason, details)` | Plain JUnit: it's a pure function. One test per reason, plus "unknown reason → fallback" and "`details` numbers as `Integer`" |
| DTO ↔ map converters | Plain JUnit: feed a `Map` with `Integer` numbers (what the SDK really returns) |
| The code → `AppException` mapping | `FirebaseFunctionsException`'s constructors are **internal**: you cannot create one in a test. Keep the decision in a small function that takes `(code, cause)` and test that, or use a mocking library |
| Repository | JUnit with a **fake data source** (an interface or open class you control) that returns DTOs or throws `AppException`s |
| ViewModel | Fake repository, as for the auth screens |
| The real callable + rules + Firestore | Instrumented test against the **emulator** (`USE_FIREBASE_EMULATORS = true`), seed data, call, check the documents |
| The server function itself | `firebase-functions-test` + the emulator, in the `functions/` folder (server-side tests, not in the Android project) |

---

## 17. Pitfalls

| Pitfall | What happens | Fix |
|---|---|---|
| `Firebase.functions` without a region | `NOT_FOUND` on every call | `Firebase.functions("europe-west1")`, once, in `FirebaseModule` |
| Treating `INTERNAL` as "server bug" | Offline users see "Something went wrong" and flood crash reports | Check `e.cause is IOException` first (§ 9.4) |
| Trusting a `uid` or a price from `data` | Anyone can send any value | Server uses `request.auth.uid` and recomputes prices |
| Showing `e.message` to the user | English developer text, may reveal internals | Map `code` / `details.reason` to your own strings |
| Sending a `data class` or a `Date` | `IllegalArgumentException` before any network call | Convert to a `Map` of allowed types (§ 5.1) |
| `map["total"] as Long` | `ClassCastException` (it's an `Integer`) | `(map["total"] as Number).toLong()` |
| Retrying `placeOrder` without a key | Possible double order / confusing `CART_EMPTY` | `requestId` created once per user action (§ 11) |
| Expecting cancellation to stop the server | The order is placed even though the screen closed | Design for it: on the next screen, read the orders list |
| Calling a callable for every keystroke (coupon field) | Cost and cold starts | Call on "Apply", debounce |
| Using a callable for something rules could protect | Pays per call, needs network, slower | Plain Firestore writes + rules when no secret logic is needed (cart items, favorites) |
| Business refusal thrown inside a transaction that must save something | The write is rolled back | Return `{ok: false, …}` (backend 09 § 5) |
| Hanging call (SDK bug) | At the time of writing, the SDK changelog lists an **unreleased** fix: "a callable function call never completed if the connection failed or timed out while the response was being read" | Keep a client timeout; after a BoM upgrade, check the Functions changelog |

---

## Check

- [ ] I can explain why prices, stock and payments run in a function, not in the app.
- [ ] I know the trigger kinds and that the Android app calls **only callables**.
- [ ] I know why the client must use `Firebase.functions("europe-west1")`, and what happens without it.
- [ ] I know `getHttpsCallable` is local and `call().await()` goes to the server.
- [ ] I know which types `call(data)` accepts, and why numbers come back as `Integer`.
- [ ] I know the client timeout (70 s by default) and the server timeout (60 s default, up to 60 min) are separate.
- [ ] I know the ID token and the App Check token are added automatically, and what `request.auth` / `request.app` contain.
- [ ] I can name the code for: offline (`INTERNAL` + `IOException`), timeout (`DEADLINE_EXCEEDED`), wrong region (`NOT_FOUND`), business refusal (`FAILED_PRECONDITION`), App Check refused (`UNAUTHENTICATED`).
- [ ] I can trace "out of stock" from `HttpsError` to `AppFailure.Feature` to a toast.
- [ ] I can explain why `placeOrder` needs a `requestId` created once per user action.
- [ ] I know callables don't work offline and where the team app's outbox is described.
- [ ] I know Spark can't deploy functions, what Blaze's free amounts are, and that a budget only alerts.
- [ ] I know only the remote data source touches `FirebaseFunctions`.
