# 09: Google Analytics for Firebase

**You write no project code in this doc.** You learn how Analytics works inside: what the phone records, when it sends it, what Google does with it, the `FirebaseAnalytics` instance, **every method** we would call, the e-commerce events that fit a shop, screen tracking with Compose, the limits, consent and privacy, and how it fits our architecture. The code below is the code you will write **later**, when the shop screens exist.

Snippets use the BoM 34 style (no `-ktx` modules, see [01 § 3](01_firebase_core.md#3-the-bom-why-our-firebase-lines-have-no-version)):

```kotlin
import com.google.firebase.Firebase
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.analytics      // Firebase.analytics
import com.google.firebase.analytics.logEvent       // logEvent(name) { param(...) }
import com.google.firebase.analytics.setConsent     // setConsent { ... }
```

---

## Why

- Without data you guess. "Do people leave at the cart or at checkout?" is a question Analytics answers in one funnel report.
- Analytics is **easy to break silently**. A wrong event name, a parameter with 101 characters, or a 501st event name never throws an exception. The data is just missing, and you find out weeks later.
- Analytics is also **easy to misuse**. An email in a parameter, or a referral code like `AMIRA10`, sends personal data to Google. That breaks Google's terms and the user's trust.
- In a Compose app with one Activity, **automatic screen tracking sees only one screen**: `MainActivity`. You must track screens yourself (§ 7).

---

## Start here: the simple version

Read this first. The numbered sections after it give the full detail.

### A. Analytics in one picture

Think of a shop with a **notebook at the door**. Every time a customer does something (comes in, looks at a shelf, puts something in the basket, pays), an employee writes one line. Once an hour, the notebook goes to **head office**. Head office counts everything and prints reports the next day.

```
   YOUR PHONE                                   GOOGLE
 ┌──────────────────────┐   about once     ┌───────────────────────────┐
 │ App calls logEvent() │   per hour       │ Google Analytics 4 (GA4)  │
 │        ↓             │ ───────────────► │  processes the events     │
 │ Notebook on the      │   (batch upload) │        ↓                  │
 │ phone (local queue)  │                  │ Reports, funnels,         │
 └──────────────────────┘                  │ audiences, BigQuery       │
                                           └───────────────────────────┘
```

| Shop picture | Analytics word | Example in Dukkan |
|---|---|---|
| One line in the notebook | **Event** | `add_to_cart` |
| Details on that line | **Parameters** | `currency = TND`, `value = 39.9`, `items = [...]` |
| A sticker on the customer's card ("speaks Arabic", "Gold member") | **User property** | `app_language = ar`, `customer_tier = gold` |
| The customer's loyalty card number | **User ID** | the Firebase `uid` (never the email) |
| Head office | **GA4 property** linked to the Firebase project | the property of `dukkan-app-cc6ef` |

### B. What Analytics is NOT

| It is not… | Why | Use instead |
|---|---|---|
| A crash tool | It doesn't collect stack traces | Crashlytics ([08](08_crashlytics.md)) |
| A speed tool | It doesn't measure how long things take | Performance Monitoring ([10](10_performance_monitoring.md)) |
| A database | You can't read events back in the app. No query API on the phone | Firestore ([03](03_cloud_firestore.md)) |
| Real time | Normal reports appear hours later (§ 12) | DebugView while you develop, the Realtime report for the last 30 minutes |
| Exact accounting | Events can be lost (app killed, user denied consent, limits). Numbers are **trends**, not the truth | Orders in Firestore are the truth for money |

### C. The main objects, in one line each

| Object | Simple meaning |
|---|---|
| `FirebaseAnalytics` | The **one notebook** for the whole app. You get it with `Firebase.analytics` |
| `FirebaseAnalytics.Event` | Constants for Google's **recommended event names** (`Event.ADD_TO_CART` = `"add_to_cart"`) |
| `FirebaseAnalytics.Param` | Constants for **recommended parameter names** (`Param.CURRENCY` = `"currency"`) |
| `FirebaseAnalytics.UserProperty` | A few reserved user property names (for example `SIGN_UP_METHOD`) |
| `ParametersBuilder` | The helper behind `logEvent(name) { param(...) }` |
| `ConsentBuilder` | The helper behind `setConsent { ... }` |

### D. Local or server?

| | `logEvent`, `setUserId`, `setUserProperty`, `setConsent` |
|---|---|
| Where it runs | **On the phone only.** It writes into the local queue |
| Network at the moment of the call | **No.** The upload happens later, in the background |
| Returns | `Unit`. No `Task`, so **no `await()`** |
| Can it fail | It never throws for bad input. Bad events are **dropped quietly** (§ 10) |
| Thread | Any thread. The call returns at once; the work runs on the SDK's own thread |

**Simple rule:** logging is "fire and forget". You can't know in the app whether an event reached Google. You check it with DebugView (§ 12).

### How it works, step by step: Amira adds a product to the cart

```text
Amira taps "Add to cart" on a product
   ↓
ProductDetailsViewModel → AddToCartUseCase → AppResult.Success
   ↓  only after success
analytics.track(AnalyticsEvent.AddToCart(item))        our interface: AnalyticsTracker
   ↓
FirebaseAnalyticsTracker: logEvent("add_to_cart") { currency = TND, value, items }
   ↓  returns at once (no Task, no await)
SDK thread: checks names and lengths (bad → dropped quietly), adds session info
   ↓
local queue on the phone (a small database)
   ↓  about once an hour, in a batch   (debug mode: almost at once)
Google Analytics 4 (GA4) processes the batch
   ↓
DebugView: seconds  ·  Realtime: minutes  ·  reports and funnels: hours (24–48 h)
```

1. Amira taps **Add to cart**. The use case adds the product to her cart and returns `AppResult.Success`.
2. The **ViewModel** calls `analytics.track(AnalyticsEvent.AddToCart(item))`. It only knows our interface `AnalyticsTracker`, never Firebase. It logs the event only **after** the success (§ 14.3).
3. `FirebaseAnalyticsTracker` turns our event into a Firebase call: `logEvent("add_to_cart")` with `currency = "TND"`, `value` and the `items` list. Money changes from millimes to TND here (§ 5.4).
4. `logEvent` returns at once. On its own thread, the SDK checks the event. A bad name or a too-long value is **dropped quietly**, with no exception (§ 4.4).
5. The event waits in a **queue on the phone**. Offline is fine: it waits until the network comes back.
6. About once an hour, the SDK sends all waiting events **in one batch**. This saves battery and mobile data.
7. **GA4** processes the events. In debug mode you see `add_to_cart` in **DebugView** after a few seconds. Normal reports and the funnel "view → cart → checkout → purchase" appear hours later.

### E. When can I see my data?

| Where | Delay | Use it for |
|---|---|---|
| Logcat with verbose logging | Instant | "Did my code call `logEvent` with the right parameters?" |
| **DebugView** (debug mode on your phone) | Seconds | Checking events while you develop |
| **Realtime** report | A few minutes, shows the last 30 minutes | "Is the new release sending events?" |
| Normal reports | Hours. Processing can take **24 to 48 hours** | Real analysis |
| BigQuery export | Daily | Your own SQL queries |

### F. What to remember

1. Analytics counts what users **do**. It doesn't measure speed or crashes.
2. Events wait on the phone and go up in batches, about once an hour.
3. Logging never throws. Mistakes are silent, so check with DebugView.
4. Never send personal data: no email, name, phone, address, or personal codes.
5. In our one-Activity Compose app, we log `screen_view` ourselves.

---

## 1. How the data flows

### 1.1 Firebase project, GA4 property, data stream

Firebase doesn't keep Analytics data itself. It **links** your Firebase project to a **Google Analytics 4 property**. Each Firebase app (our Android app `com.example.dukkanapp`) becomes a **data stream** in that property.

```
Firebase project dukkan-app-cc6ef ──linked──► GA4 property "Dukkan"
   ├─ Android app com.example.dukkanapp  ──►    ├─ data stream "Dukkan Android"
   └─ (later) Android app of the team app ──►   └─ data stream "Dukkan Team Android"
```

| Term | Meaning |
|---|---|
| **GA4 property** | The "head office": where events are stored, processed and reported. It has its own settings (data retention, currency, filters) in the Google Analytics website |
| **Data stream** | One source of events. One per app. Reports can be filtered by stream |
| **Link** | Made in the Firebase console: Project settings → **Integrations** → Google Analytics. If you enabled Analytics when you created the project, it is already linked |

**Check this first.** Open the Firebase console for `dukkan-app-cc6ef` → Project settings → Integrations. If Google Analytics says "Enable", the project is not linked yet and no data will appear, whatever the app does. Linking is free on the Spark plan.

> The team app later: if you add it as a second Android app in the same Firebase project, its events go into a **second stream of the same property**. Always filter by stream in reports, or customer and staff behaviour get mixed.

### 1.2 The dependency

Today `app/build.gradle.kts` has no Analytics library. When you add it, it is one line under the BoM:

```toml
# gradle/libs.versions.toml, [libraries]
firebase-analytics = { group = "com.google.firebase", name = "firebase-analytics" }
```

```kotlin
// app/build.gradle.kts
implementation(platform(libs.firebase.boom))
implementation(libs.firebase.analytics)
```

No Gradle plugin is needed (the `google-services` plugin you already have is enough).

### 1.3 What happens from `logEvent` to a report

```
1. Your code      logEvent("add_to_cart") { ... }          (returns at once)
2. SDK thread     checks names and lengths; invalid → dropped, an "error" event is logged instead
3. SDK thread     adds default parameters, screen info, session id; writes to a small local database
4. Later          batches events (about one hour) and uploads them in the background
                  (in debug mode: almost at once)
5. Google         GA4 receives the batch, processes it (minutes for Realtime, hours for reports)
6. You            see it in DebugView / Realtime / reports / BigQuery
```

| Step | Why it is built like this |
|---|---|
| Local queue | The phone may be offline. Events wait on the device and go up when the network returns |
| Batches, not one request per event | Saves battery and mobile data. That is why reports are never instant |
| Processing on Google's side | Sessions, users, funnels and attribution are computed on the server, not on the phone |

---

## 2. What Analytics collects by itself

As soon as the library is in the APK, it starts. You don't call anything. `FirebaseApp` starts the SDK at app start (see [01 § 4](01_firebase_core.md#4-how-firebase-starts-firebaseapp)).

### 2.1 Automatic events (the ones that matter for us)

| Event | When | Notes |
|---|---|---|
| `first_open` | First launch after install or reinstall | Not when the APK is downloaded: only when it is **opened** |
| `session_start` | The user starts engaging with the app | A session ends after 30 minutes without activity (changeable, § 9) |
| `user_engagement` | The app is in the foreground at least 1 second | Gives "engagement time" |
| `screen_view` | The Activity in focus changes | **For us: only `MainActivity`.** See § 7 |
| `app_update` | First launch after an update | Parameter `previous_app_version` |
| `app_remove` | The app is uninstalled (Android only) | |
| `app_clear_data` | The user clears the app's data (Android only) | |
| `os_update` | The phone's Android version changed | |
| `notification_receive`, `notification_open`, `notification_foreground`, `notification_dismiss` | FCM notifications (receive and dismiss are Android only) | Useful once push exists ([05](05_cloud_messaging_fcm.md)) |
| `app_exception` | A crash | Only with Crashlytics |
| `error` | Instead of an **invalid** event you logged | Hidden from reports, visible in DebugView (§ 10) |

These names are **reserved**. You can't log your own event called `first_open` or `session_start`.

### 2.2 Automatic user dimensions

Without any code, every event carries information about the device and the install: app version, country (from the IP address, which Google masks), device brand, model and category, OS version, device language, first open time. Age, gender and interests appear only if you turn on **Google signals** in GA4. We don't.

Note: the **device language** is collected automatically, but **our app language** (chosen on screen 01.2) can be different. That is why we add our own `app_language` user property (§ 6.2).

### 2.3 The four ids, side by side

[01 § 12.3](01_firebase_core.md#123-what-is-firebaseinstallations-for-53) compared the uid and the installation id. Analytics adds two more:

| Id | Who makes it | Identifies | Sent to Analytics? |
|---|---|---|---|
| Firebase `uid` | Firebase Auth | The **person** (account) | Only if **we** call `setUserId(uid)` |
| Installation id (FID) | Firebase Installations | This install, for Firebase services | No |
| **App instance id** | Analytics itself | This install, for Analytics. Called `user_pseudo_id` in BigQuery | Yes, always (unless consent is denied, § 11) |
| Advertising ID (AAID) | Google Play services | The **phone**, for ads, shared between apps | Yes by default. We turn it off (§ 11.4) |

---

## 3. `FirebaseAnalytics`: the instance

```kotlin
val analytics: FirebaseAnalytics = Firebase.analytics
```

| Line part | Meaning |
|---|---|
| `Firebase` | The default `FirebaseApp` (doc 01) |
| `.analytics` | Extension property. Returns `FirebaseAnalytics.getInstance(context)` for the default app. **Same object every time** |

The Java way is `FirebaseAnalytics.getInstance(context)`. It is documented as **thread-safe, callable from any thread**. The library's manifest already adds the permissions it needs (`INTERNET`, `ACCESS_NETWORK_STATE`, `WAKE_LOCK`).

### 3.1 What the instance holds

| Inside `FirebaseAnalytics` | Where it lives | Survives app restart? |
|---|---|---|
| The queue of events not uploaded yet | A small database on the device | Yes |
| The app instance id | Device storage | Yes, until uninstall, clear data or `resetAnalyticsData()` |
| User id and user properties | Device storage, then attached to every event | Yes |
| Collection on/off (`setAnalyticsCollectionEnabled`) | Device storage | **Yes** |
| Consent state (`setConsent`) | Device storage | **Yes** |
| Default event parameters | Device storage | **Yes** |
| Current session and current screen | Memory | No |

**Many settings persist.** If you call `setUserId("abc")` once, every future event carries it, even after a restart, until you call `setUserId(null)`. Forgetting this is how one user's id ends up on the next user's events (§ 6.1).

### 3.2 Provided by Hilt

Like the other Firebase clients, only `FirebaseModule` creates it ([01 § 5.4](01_firebase_core.md#54-why-inject-them-with-hilt-instead-of-calling-firebaseauth-everywhere)):

```kotlin
@Provides
@Singleton
fun provideFirebaseAnalytics(): FirebaseAnalytics = Firebase.analytics
```

There is no emulator for Analytics. Debug builds talk to the real GA4 property (§ 12 explains how to keep test data out of reports).

---

## 4. Logging events: `logEvent`

### 4.1 The builder, line by line

```kotlin
analytics.logEvent(FirebaseAnalytics.Event.ADD_TO_CART) {
    param(FirebaseAnalytics.Param.CURRENCY, "TND")
    param(FirebaseAnalytics.Param.VALUE, 39.9)
    param(FirebaseAnalytics.Param.ITEMS, arrayOf(itemBundle))
}
```

| Line | Meaning |
|---|---|
| `analytics.logEvent(name) { … }` | Kotlin extension from `com.google.firebase.analytics.logEvent`. It builds a `Bundle` with the block, then calls the Java `logEvent(String, Bundle)` |
| `Event.ADD_TO_CART` | A `String` constant: `"add_to_cart"`. Using the constant avoids typos |
| `param(key, String)` | Text value. Max **100 characters** |
| `param(key, Long)` / `param(key, Double)` | Numbers. `Int` is not accepted: write `quantity.toLong()` |
| `param(key, Bundle)` / `param(key, Array<Bundle>)` | Nested values. Only for `items` in practice |
| return | `Unit`. Nothing to wait for |

`ParametersBuilder.param` has exactly these five overloads: `String`, `Long`, `Double`, `Bundle`, `Array<Bundle>`. No `Boolean`: send `"true"`/`"false"` as text, or `1L`/`0L`.

### 4.2 Naming rules

| Rule | Event names | Parameter names | User property names |
|---|---|---|---|
| Length | 1 to 40 | up to 40 | 1 to 24 |
| Characters | letters, digits, `_` | same | same |
| First character | a letter | a letter | a letter |
| Case | **case-sensitive** (`Add_To_Cart` ≠ `add_to_cart`) | same | same |
| Reserved prefixes | `firebase_`, `google_`, `ga_` | same | same |

Our convention: **snake_case, English, lowercase**, always. Never build a name from data (`"view_" + categoryName`): every category would become a new event name and you would hit the 500 limit (§ 8).

### 4.3 Recommended events vs custom events

| | Recommended event | Custom event |
|---|---|---|
| Name | Google's list: `login`, `sign_up`, `search`, `view_item`, `add_to_cart`, `purchase`… | Your own: `join_zone_waitlist` |
| Parameters | Google's list (`method`, `items`, `currency`, `value`…) | Your own |
| Reports | **Special reports work** (e-commerce, revenue, item reports) | Only generic reports, until you register custom dimensions |
| Rule | **Use it when one fits.** Same name, same parameters | Only when nothing in Google's list fits |

Custom **parameters** (on any event) are collected, but they don't show in reports until you **register** them as custom dimensions or metrics: Firebase console → Analytics → Custom definitions. Registration is not retroactive: register before you need the data.

### 4.4 What happens after the call

`logEvent` checks the event on the SDK thread. If something is wrong, it **does not throw**:

| Problem | What the SDK does |
|---|---|
| Name too long, bad characters, reserved name or prefix | Drops the event. Logs an `error` event with a `firebase_error` code |
| More than 25 parameters | Extra parameters dropped |
| A text value over 100 characters | Value cut or dropped (an error code is logged). Don't rely on either: cut it yourself |
| More than 500 distinct event names | New names are dropped |
| Collection disabled or consent denied | Not collected (§ 11) |

So **every analytics mistake is silent in the app**. The only places you see it: Logcat with verbose logging, and DebugView (§ 12).

---

## 5. E-commerce events for a shop

This is the part where Analytics gives the most value for Dukkan: it builds the **funnel** "saw products → added to cart → started checkout → bought" and the revenue reports by itself, **if** you use the recommended names and parameters.

### 5.1 The `items` array

Most e-commerce events carry `items`: an array of `Bundle`s, one per product line.

```kotlin
val item: Bundle = Bundle().apply {
    putString(FirebaseAnalytics.Param.ITEM_ID, "p_air_runner_2")    // productId
    putString(FirebaseAnalytics.Param.ITEM_NAME, "Air Runner 2")
    putString(FirebaseAnalytics.Param.ITEM_BRAND, "Dukkan Sport")
    putString(FirebaseAnalytics.Param.ITEM_CATEGORY, "shoes")
    putString(FirebaseAnalytics.Param.ITEM_VARIANT, "EU 42")
    putDouble(FirebaseAnalytics.Param.PRICE, 279.0)                 // TND, unit price
    putLong(FirebaseAnalytics.Param.QUANTITY, 1L)
    putLong(FirebaseAnalytics.Param.INDEX, 3L)                      // position in a list
}
```

| Item parameter | Our value | Why |
|---|---|---|
| `item_id` | `products/{id}` document id | Stable. Names change, ids don't |
| `item_name` | The product name in **one fixed language** (English if it exists, else French) | If you send the name in the user's language, one product shows up as three rows (ar, fr, en) in reports |
| `item_brand` | Brand name | "Which brands sell?" |
| `item_category` … `item_category5` | The category path, top level first | Up to 5 levels |
| `item_variant` | Size or variant label (`EU 42`, `1 kg`) | Not the variant id: reports are read by humans |
| `price` | **Unit** price in TND as `Double` | See § 5.4 |
| `quantity` | `Long` | |
| `index` | Position in the list (1, 2, 3…) | Shows if people only buy from the top of a list |
| `item_list_id`, `item_list_name` | Which list it came from (`category_shoes`, `flash_deals`) | |
| `discount` | Discount per unit, TND | Optional |

Limits: **200 items** per event (extra items are dropped) and **27 custom item parameters**.

### 5.2 The events that fit Dukkan

| Event (`Event.` constant) | When we log it | Main parameters |
|---|---|---|
| `view_item_list` (`VIEW_ITEM_LIST`) | A product list loaded: category (05.2), collection (07.2), Home rows | `item_list_id`, `item_list_name`, `items` (first page) |
| `select_item` (`SELECT_ITEM`) | The user taps a product in a list | `item_list_id`, `item_list_name`, `items` (1) |
| `view_item` (`VIEW_ITEM`) | Product details opened (06.1) | `currency`, `value`, `items` (1) |
| `add_to_wishlist` (`ADD_TO_WISHLIST`) | Heart on 06.1 | `currency`, `value`, `items` |
| `add_to_cart` (`ADD_TO_CART`) | Cart add succeeded (06.3, 05.2, Reorder) | `currency`, `value`, `items` |
| `remove_from_cart` (`REMOVE_FROM_CART`) | Stepper to 0 or delete line (08.1) | `currency`, `value`, `items` |
| `view_cart` (`VIEW_CART`) | Cart screen opened (08.1) | `currency`, `value`, `items` |
| `begin_checkout` (`BEGIN_CHECKOUT`) | Checkout opened (09.1) | `currency`, `value`, `coupon`, `items` |
| `add_shipping_info` (`ADD_SHIPPING_INFO`) | Address confirmed on 09.1 | `currency`, `value`, `shipping_tier` (`express`), `items` |
| `add_payment_info` (`ADD_PAYMENT_INFO`) | Payment chosen (09.2) | `currency`, `value`, `payment_type` (`cash`, `wallet`, later `card`), `items` |
| `purchase` (`PURCHASE`) | `placeOrder` **returned success** (09.3) | `transaction_id`, `currency`, `value`, `shipping`, `coupon`, `items` |
| `refund` (`REFUND`) | A cancel **succeeded** in the app (10.2, 10.7 "Cancel the order") | `transaction_id`, `currency`, `value`, optional `items` |
| `search` (`SEARCH`) | Search submitted (05b.2) | `search_term` |
| `view_search_results` (`VIEW_SEARCH_RESULTS`) | Results shown | `search_term` |
| `view_promotion` / `select_promotion` | A banner shown / tapped (04.1, 07.1) | `promotion_id`, `promotion_name` |
| `login` (`LOGIN`) | Sign-in succeeded (02.2, social) | `method` |
| `sign_up` (`SIGN_UP`) | Account created (02.3, or social with `isNewUser`) | `method` |
| `share` (`SHARE`) | "Share invite link" (11.8) | `method`, `content_type = referral` (**never the code**) |

**Currency is required** whenever you send `value`. Without it, GA4 can't compute revenue. `TND` (Tunisian Dinar) is in GA4's list of supported currencies. Set the **property's** reporting currency to TND too (GA4 Admin → Property details), or reports convert everything to USD.

### 5.3 `purchase` and `refund`, line by line

```kotlin
analytics.logEvent(FirebaseAnalytics.Event.PURCHASE) {
    param(FirebaseAnalytics.Param.TRANSACTION_ID, orderId)            // 1
    param(FirebaseAnalytics.Param.CURRENCY, "TND")                    // 2
    param(FirebaseAnalytics.Param.VALUE, total.toTnd())               // 3
    param(FirebaseAnalytics.Param.SHIPPING, deliveryFee.toTnd())      // 4
    couponCode?.let { param(FirebaseAnalytics.Param.COUPON, it) }     // 5
    param(FirebaseAnalytics.Param.ITEMS, lines.map { it.toBundle() }.toTypedArray()) // 6
}
```

| Line | Why |
|---|---|
| 1 `transaction_id` | The `orders/{id}` document id returned by `placeOrder`. GA4 uses it to drop **duplicates** (same id twice = counted once) and to match a later `refund` |
| 2 `currency` | Required with `value` |
| 3 `value` | The total the customer pays, **from the server's answer**, not recomputed on the phone (the server decides prices, [backend 00 § 5](../backend/00_README.md#5-the-three-rules-that-shape-everything)) |
| 4 `shipping` | Delivery fee |
| 5 `coupon` | Only **public** promo codes (`FREESHIP`, `DUKKAN50`). See pitfall § 16 for referral codes |
| 6 `items` | The order lines |

```kotlin
analytics.logEvent(FirebaseAnalytics.Event.REFUND) {
    param(FirebaseAnalytics.Param.TRANSACTION_ID, orderId)
    param(FirebaseAnalytics.Param.CURRENCY, "TND")
    param(FirebaseAnalytics.Param.VALUE, refunded.toTnd())
}
```

A refund **with no items** means "the whole order". Add `items` only for a partial refund.

**Cash on delivery, honestly:** we log `purchase` when the order is **placed**, but with cash nobody has paid yet. If the order is cancelled or delivery fails, GA4 revenue is too high unless a `refund` follows. The app can log `refund` only when **the customer** cancels in the app. Cancellations made by the store or by a Cloud Function happen on the server, and the phone may never know. For exact revenue, the source of truth stays the `orders` collection. (GA4 has a *Measurement Protocol* to send events from a server, for example from Cloud Functions. It needs the app instance id from the phone. Not for v1.)

### 5.4 Money: millimes in the app, TND in Analytics

Our rule is "money is a `Long` in millimes, never a `Double`" ([backend 02 § 5.1](../backend/02_data_modeling_rules.md)). Analytics wants a `Double` in TND. Convert **only at the edge**, in the Analytics mapper:

```kotlin
private fun Millimes.toTnd(): Double = value / 1000.0     // 279000 → 279.0
```

The `Double` never comes back into the app. A tiny rounding error in a report doesn't matter; a rounding error in an order total would.

---

## 6. User ID, user properties, default parameters

### 6.1 `setUserId`

```kotlin
analytics.setUserId(uid)     // after sign-in, and at app start if a session exists
analytics.setUserId(null)    // on sign-out
```

| Fact | Detail |
|---|---|
| What | Attaches an id to every future event. GA4 can then join the same person's events from two phones |
| Our value | The Firebase `uid`. It is random and only **we** can link it back to a person (through Auth). Google's rule: the id must not let a third party identify the user. **Never** the email, phone or name |
| Max length | 256 characters (a uid is 28) |
| Persistence | Stored. Every event after it carries it, even after a restart |
| Removing | `setUserId(null)` on **sign-out**. If you forget, the next person who signs in on the same phone gets the previous user's id on their first events |
| Required? | No. Analytics works without it, using the app instance id |

**Where to call it:** in **one** place that follows the auth state (sign-in, sign-up, restored session at app start, sign-out, session expired). An app-scoped collector of the auth state flow ([02 § 2.4](02_authentication.md#24-listening-to-sign-in--sign-out)) covers every path. Calling it from each screen misses some.

### 6.2 User properties

```kotlin
analytics.setUserProperty("app_language", "ar")
analytics.setUserProperty("customer_tier", "gold")
analytics.setUserProperty("customer_tier", null)     // removes it
```

| Fact | Detail |
|---|---|
| What | A label on the **user**, attached to all their events until changed |
| Limits | **25** user property names per property. Name 1–24 characters, value up to **36** characters |
| Reports | Register each one as a **user-scoped custom dimension** (Custom definitions) |
| Good for Dukkan | `app_language` (`ar`/`fr`/`en`, from `LanguageRepository`), `customer_tier` (`member`/`silver`/`gold`, from `users/{uid}.tier`), `theme` (`light`/`dark`/`system`), `push_enabled` (`true`/`false`) |
| Never | Anything personal (name, city of the address, phone), anything with many values (product ids, order ids) |

Answers they give: "Do Arabic users buy less?", "Do Gold members use coupons more?"

### 6.3 Default event parameters

```kotlin
analytics.setDefaultEventParameters(bundleOf("store_id" to "lac2"))
analytics.setDefaultEventParameters(null)     // removes all of them
```

| Fact | Detail |
|---|---|
| What | Parameters added to **every** event after this call, automatic events included |
| Persistence | Stored across app restarts |
| Conflict | A parameter with the same name on the event itself wins |
| Types | `String`, `Long`, `Double` only |
| Good for Dukkan | `store_id`: the dark store that serves the current address. It changes when the address changes, so set it again then. It lets you compare stores |

Like any custom parameter, register it (event-scoped custom dimension) to see it in reports.

---

## 7. Screen tracking with Compose and type-safe navigation

### 7.1 Why the automatic tracking is useless for us

Automatic tracking logs `screen_view` when **the Activity in focus changes**. Dukkan has **one** Activity, `MainActivity`, and every screen is a Compose destination in `AppNavHost`. So automatically, all users spend all their time on "MainActivity". That tells you nothing.

The fix has two parts:

1. **Turn off** automatic screen reporting, so it doesn't add a useless `MainActivity` screen view.
2. **Log `screen_view` yourself** when the navigation destination changes.

```xml
<!-- app/src/main/AndroidManifest.xml, inside <application> -->
<meta-data
    android:name="google_analytics_automatic_screen_reporting_enabled"
    android:value="false" />
```

### 7.2 Listening to the `NavController`

`NavController` can tell you every time the destination changes: `addOnDestinationChangedListener`. The listener runs on the main thread, and runs **once immediately** when you add it (for the current screen).

```kotlin
@Composable
fun AppNavHost(
    startDestination: AppRoute,
    onScreenView: (AnalyticsScreen) -> Unit,                                  // 1
) {
    val navController = rememberNavController()
    val currentOnScreenView by rememberUpdatedState(onScreenView)            // 2
    var lastLoggedEntryId by rememberSaveable { mutableStateOf<String?>(null) } // 3

    DisposableEffect(navController) {                                        // 4
        val listener = NavController.OnDestinationChangedListener { controller, destination, _ ->
            val entryId = controller.currentBackStackEntry?.id                // 5
            if (entryId != null && entryId != lastLoggedEntryId) {
                lastLoggedEntryId = entryId
                destination.analyticsScreen()?.let(currentOnScreenView)       // 6
            }
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose { navController.removeOnDestinationChangedListener(listener) } // 7
    }

    NavHost(navController = navController, startDestination = startDestination) {
        // … the composable<AppRoute.X> { } entries you already have
    }
}
```

| Line | Why |
|---|---|
| 1 `onScreenView` lambda | `AppNavHost` stays free of Firebase. `MainActivity` (an `@AndroidEntryPoint`, so it can `@Inject` the tracker) passes `{ screen -> tracker.track(AnalyticsEvent.ScreenView(screen)) }` |
| 2 `rememberUpdatedState` | The listener lives as long as the `NavController`. This makes it always call the **latest** lambda, without re-registering |
| 3 `rememberSaveable` last entry id | `MainActivity` is **recreated on rotation** (its `configChanges` has no `orientation`). Re-adding the listener fires it again for the same screen. The saved id stops that duplicate. It also survives process death |
| 4 `DisposableEffect(navController)` | Registers once per `NavController`, and gives us `onDispose` to clean up. Never register in the composable body: it would run on every recomposition |
| 5 `currentBackStackEntry?.id` | Each visit to a screen is a new back stack entry with its own id. Going back to Home is a new `screen_view` (correct). A rotation is the same entry (not logged again) |
| 6 `analyticsScreen()` | Maps the destination to a **fixed** name (below). `null` = don't log |
| 7 `removeOnDestinationChangedListener` | No leak when the host leaves the composition |

### 7.3 Mapping a destination to a screen name

```kotlin
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute

data class AnalyticsScreen(val name: String, val screenClass: String)   // lives in core/analytics (§ 14)

fun NavDestination.analyticsScreen(): AnalyticsScreen? = when {
    hasRoute<AppRoute.LanguageSelectionScreen>() -> AnalyticsScreen("language_selection", "LanguageSelectionScreen")
    hasRoute<AppRoute.OnboardingScreen>()        -> AnalyticsScreen("onboarding", "OnboardingScreen")
    hasRoute<AppRoute.AuthOptionsScreen>()       -> AnalyticsScreen("auth_options", "AuthOptionsScreen")
    hasRoute<AppRoute.LoginScreen>()             -> AnalyticsScreen("login", "LoginScreen")
    hasRoute<AppRoute.SignUpScreen>()            -> AnalyticsScreen("sign_up", "SignUpScreen")
    hasRoute<AppRoute.EmailVerificationScreen>() -> AnalyticsScreen("email_verification", "EmailVerificationScreen")
    hasRoute<AppRoute.ForgotPasswordScreen>()    -> AnalyticsScreen("forgot_password", "ForgotPasswordScreen")
    hasRoute<AppRoute.AllSetScreen>()            -> AnalyticsScreen("all_set", "AllSetScreen")
    hasRoute<AppRoute.HomeScreen>()              -> AnalyticsScreen("home", "HomeScreen")
    else -> null
}
```

| Choice | Why |
|---|---|
| `hasRoute<T>()` (Navigation 2.8+, we have 2.8.7) | Type-safe check against our `@Serializable` routes. No string parsing |
| Fixed English names | Reports stay stable when you rename a class or change the UI language |
| **Never the arguments** | `EmailVerificationScreen(email)` and `AllSetScreen(firstName)` carry **personal data** in their arguments. Logging `toRoute()` values or the filled route would send an email address and a first name to Google |
| `else -> null` | A new route is not logged until you add a line here. Add the line in the same commit as the route |

The Firebase side of the screen view:

```kotlin
analytics.logEvent(FirebaseAnalytics.Event.SCREEN_VIEW) {
    param(FirebaseAnalytics.Param.SCREEN_NAME, screen.name)          // "login"
    param(FirebaseAnalytics.Param.SCREEN_CLASS, screen.screenClass)  // "LoginScreen"
}
```

If you don't set `SCREEN_CLASS`, Analytics fills in the Activity (`MainActivity`). Events logged after a screen view are tagged with that screen (`firebase_screen`, `firebase_screen_class`), so "on which screen did people tap Add to cart?" works too.

Bottom sheets and dialogs (08.2 coupons sheet, 05b.3 sort sheet) are not destinations today. If one matters for a funnel, log `screen_view` from its ViewModel when it opens, with its own name.

---

## 8. Limits

Checked against the GA4 help pages (collection and configuration limits) and the `FirebaseAnalytics` reference.

| Limit | Value | What happens above it |
|---|---|---|
| Distinct event names (per app user / install) | **500**. Automatic events don't count | New names dropped |
| Event name length | 40 characters | Event dropped |
| Parameters per event | **25** | Extra parameters dropped |
| Parameter name length | 40 characters | |
| Parameter text value length | **100** characters | Value not kept as sent |
| Items per e-commerce event | **200** | Extra items dropped |
| Custom parameters per item | 27 | |
| User property names | **25** | |
| User property name / value length | 24 / **36** characters | |
| User ID length | 256 characters | |
| Events per user per day (GA help, SDK collection) | 100,000 | |
| Registered custom dimensions (standard property) | 50 event-scoped, 25 user-scoped, 10 item-scoped | Can't register more |
| Registered custom metrics | 50 | |

Character limits can't be raised, even with the paid Analytics 360.

**What this means for us:** plan the event list (§ 15) once, keep it small (about 25 names), and **cut text** before sending (`take(100)`), especially product names and search terms.

---

## 9. Every method we call

| Method | Phone or server | Returns | What it does |
|---|---|---|---|
| `logEvent(name) { … }` / `logEvent(name, bundle)` | Phone (queued, uploaded later) | `Unit` | Records one event. `null` bundle = event without parameters |
| `setUserId(id)` | Phone | `Unit` | Sets or (`null`) removes the user id. Persists |
| `setUserProperty(name, value)` | Phone | `Unit` | Sets or (`null`) removes a user property. Persists |
| `setDefaultEventParameters(bundle)` | Phone | `Unit` | Parameters on every event. `null` clears all. Persists |
| `setAnalyticsCollectionEnabled(enabled)` | Phone | `Unit` | Master switch for this device. Persists (§ 11.2) |
| `setConsent { … }` / `setConsent(map)` | Phone | `Unit` | Consent Mode state. Persists. Only updates the types you pass (§ 11.3) |
| `setSessionTimeoutDuration(ms)` | Phone | `Unit` | Inactivity before a session ends. Default 1,800,000 ms (30 min). We keep the default |
| `resetAnalyticsData()` | Phone | `Unit` | Deletes this app's Analytics data **on the device** and creates a new app instance id. Use it for "Delete my account", not for sign-out |
| `appInstanceId` (`getAppInstanceId()`) | Phone | `Task<String?>` | The app instance id. `null` if `analytics_storage` is denied. Needed only for the Measurement Protocol |
| `sessionId` (`getSessionId()`) | Phone | `Task<Long?>` | Current session id. `null` if consent denied or session expired |
| `setCurrentScreen(...)` | — | — | **Deprecated.** Use `logEvent(SCREEN_VIEW)` |

The two `Task` getters use `await()` like every Firebase `Task` ([01 § 6](01_firebase_core.md#6-taskt-and-await)). We don't need them in v1.

---

## 10. Errors: how Analytics fails

Analytics has **no exceptions to map**. Nothing reaches `AppFirebaseExceptionMapper`, and nothing should: a lost analytics event must never break a screen or show a toast.

| What goes wrong | What you see | How you find it |
|---|---|---|
| Invalid name, reserved name, too many names | Event missing. An `error` event with `firebase_error` instead | DebugView (error events are shown in the stream), verbose Logcat |
| Parameter too long or too many | Parameter missing or changed | DebugView, then the event's parameter list |
| Project not linked to GA4 | Nothing anywhere in the console | Project settings → Integrations |
| Debug mode not on | Events arrive about an hour later, not in DebugView | `adb shell setprop debug.firebase.analytics.app …` (§ 12) |
| Consent denied / collection disabled | Fewer or no events | Logcat line `Setting consent, …` with verbose logging |
| Custom parameter not registered | Event visible, parameter not in reports | Register it in Custom definitions |

Because nothing throws, the **architecture** (§ 14) is what protects you: one mapper, constant names, tests on the events your ViewModels send.

---

## 11. Privacy and consent

### 11.1 In simple words

- **Personal data** = anything that can point to one real person: name, email, phone, exact address, GPS position, a code that contains a name. **Never** put it in events, parameters, user properties or the user id. This is also a rule of the Google Analytics terms.
- **Consent** = the user agrees to something, knowing what it is. The GDPR (the EU law) asks for consent before non-essential tracking for EU users. Tunisia has its own personal-data law (organic law 2004-63, with the national authority INPDP). If Dukkan collects data from people in the EU, the GDPR applies too. *This doc is not legal advice: check your privacy policy and obligations with someone qualified before release.*
- **Be honest in three places:** the privacy policy, the Play Console **Data safety** form, and the in-app setting. They must say the same thing.

### 11.2 The switches

| Switch | Where | Effect | Persists |
|---|---|---|---|
| `firebase_analytics_collection_enabled = false` | Manifest `<meta-data>` | Analytics starts **off** (for example until the user agrees) | — |
| `setAnalyticsCollectionEnabled(true/false)` | Code | Turns collection on/off on this device. Overrides the manifest default | Yes |
| `firebase_analytics_collection_deactivated = true` | Manifest | **Permanently** off in this build. Code can't turn it back on | — |

```xml
<meta-data android:name="firebase_analytics_collection_enabled" android:value="false" />
```

### 11.3 Consent Mode v2

Consent Mode tells Google **what the user allowed**, with four types:

| Consent type | Meaning | Dukkan |
|---|---|---|
| `analytics_storage` | May Analytics store and use ids for measurement | The user's choice |
| `ad_storage` | May ids be used for advertising | **Denied**: we have no ads |
| `ad_user_data` (v2) | May user data be sent to Google for ads | **Denied** |
| `ad_personalization` (v2) | May data be used for personalized ads (remarketing) | **Denied** |

**Defaults in the manifest** (applied before any code runs, so the very first `first_open` respects them):

```xml
<meta-data android:name="google_analytics_default_allow_analytics_storage" android:value="true" />
<meta-data android:name="google_analytics_default_allow_ad_storage" android:value="false" />
<meta-data android:name="google_analytics_default_allow_ad_user_data" android:value="false" />
<meta-data android:name="google_analytics_default_allow_ad_personalization_signals" android:value="false" />
```

For `ad_user_data` and `ad_personalization`, Google also accepts the value `eu_consent_policy`: "denied only in regions covered by the EU user consent policy". We simply deny them everywhere.

**Updating at runtime** (when the user changes the setting):

```kotlin
import com.google.firebase.analytics.FirebaseAnalytics.ConsentStatus

analytics.setConsent {
    analyticsStorage = if (allowed) ConsentStatus.GRANTED else ConsentStatus.DENIED
    adStorage = ConsentStatus.DENIED
    adUserData = ConsentStatus.DENIED
    adPersonalization = ConsentStatus.DENIED
}
```

| Line | Why |
|---|---|
| `setConsent { }` | Kotlin builder (`com.google.firebase.analytics.setConsent`). `ConsentBuilder` has four `ConsentStatus?` properties |
| A property left unset | Not changed. `setConsent` only updates what you pass |
| Persistence | Stored by the SDK, survives restarts, overrides the manifest default |
| Withdrawing | If a user withdraws analytics or ad storage consent, Google Analytics **deletes all user properties**. Set them again if the user later agrees |

> Note: Google's consent guide shows calls like `analyticsStorage(ConsentStatus.GRANTED)`, but the Kotlin API reference documents `var` properties (the form above). If one form doesn't compile with your SDK version, the Java form always works: `analytics.setConsent(mapOf(ConsentType.ANALYTICS_STORAGE to ConsentStatus.GRANTED, …))`.

What exactly the Android SDK still sends while `analytics_storage` is **denied** is not fully described in Google's docs (we know `appInstanceId` and `sessionId` return `null`). If the user wants "nothing at all", also call `setAnalyticsCollectionEnabled(false)`.

### 11.4 The Advertising ID

By default the SDK also reads the phone's **Advertising ID**. We don't show ads, so we don't need it:

```xml
<meta-data android:name="google_analytics_adid_collection_enabled" android:value="false" />
```

The library also brings the `com.google.android.gms.permission.AD_ID` permission into the **merged manifest** (through `play-services-ads-identifier`). For apps targeting Android 13+, Google Play asks you to declare whether you use the Advertising ID. Two consistent choices:

| Choice | Manifest | Play Console declaration |
|---|---|---|
| A (simplest) | Keep the permission | "Yes", purpose "Analytics" |
| B (cleaner for an app without ads) | Flag above **plus** remove the permission: `<uses-permission android:name="com.google.android.gms.permission.AD_ID" tools:node="remove" />` | "No" |

Developers report mixed experiences with choice B and Play's checks. **Verify at release time**: open the merged manifest (Android Studio → Merged Manifest tab) and read the current Play Console question before answering.

### 11.5 Google Play Data safety form

Google's own list for the Analytics SDK (support.google.com/analytics, "Data disclosure requirements for Google Play") says it can collect:

| Data type in the form | From Analytics | Purpose |
|---|---|---|
| Device or other IDs | App instance id; Advertising ID (we turn it off) | Analytics |
| App activity: app interactions | Screen views, sessions, our events | Analytics |
| Approximate location | Derived from the (masked) IP address | Analytics |
| Purchase history | Our `purchase` events with product id, name and price | Analytics |
| User IDs | Only because we call `setUserId` | Analytics |

The data is encrypted in transit (TLS). Add Performance Monitoring's data too ([10 § 10](10_performance_monitoring.md#10-privacy)), and Crashlytics when you add it. You are responsible for the answers.

### 11.6 What we propose for Dukkan (a product decision, not yet taken)

| Option | How | When it fits |
|---|---|---|
| **A. On by default, opt-out** | Manifest: `analytics_storage` granted, ads denied, ADID off. A switch "Share usage statistics" in 11.3 App settings calls `setConsent` + `setAnalyticsCollectionEnabled` | Tunisia-only launch, no ads, clear privacy policy |
| **B. Off until the user agrees** | Manifest: `firebase_analytics_collection_enabled = false` and `analytics_storage` denied. A consent screen during onboarding (01.x) turns it on | You target EU users, or your legal advice asks for opt-in |

Either way: store the user's choice in **DataStore** (the UI's source of truth, like the language), and apply it to the SDK at app start and when it changes.

---

## 12. Debugging

### 12.1 Verbose Logcat

```bash
adb shell setprop log.tag.FA VERBOSE
adb shell setprop log.tag.FA-SVC VERBOSE
adb logcat -v time -s FA FA-SVC
```

You see every event, with its parameters, the moment you log it, and consent lines like `Setting consent, … AD_STORAGE=denied`. This proves the **app** side.

### 12.2 DebugView

Normally events wait about an hour before upload. **Debug mode** uploads them at once and shows them in Firebase console → Analytics → **DebugView**:

```bash
adb shell setprop debug.firebase.analytics.app com.example.dukkanapp   # on
adb shell setprop debug.firebase.analytics.app .none.                  # off
```

| Fact | Detail |
|---|---|
| Persistence | Stays on for this phone until you turn it off (or reboot, since it's a system property) |
| What you see | A **Seconds** stream (last 60 seconds), a **Minutes** stream (last 30 minutes), and the device's current user properties |
| Error events | Shown in the stream. For other events, click them to see a `firebase_error` parameter |
| Several test phones | Pick the device at the top of DebugView |

### 12.3 Keep test data out of the reports

Events sent in debug mode **are counted** in reports and the BigQuery export by default. In GA4 Admin → Data settings → **Data filters**, activate the **Developer traffic** filter so debug-mode events are excluded. Do this before the first real users arrive.

### 12.4 How long until data appears

| Where | Typical delay |
|---|---|
| Logcat | Instant |
| DebugView | Seconds (debug mode on) |
| Realtime report | A few minutes; covers the last 30 minutes |
| Standard reports | Hours; GA says processing can take **24–48 hours**, and numbers can still change during that time |
| BigQuery daily export | Once per day |

Also check GA4 Admin → Data retention: event-level data for explorations is kept **2 months** by default (14 months is the other choice for a standard property). Standard reports are not affected.

---

## 13. Beyond events, briefly

| Feature | What it is | Example for Dukkan |
|---|---|---|
| **Key events** (formerly "conversions") | Events you mark as important in GA4 Admin | Mark `purchase` and `sign_up` (check if `purchase` is already marked) |
| **Funnel exploration** | GA4 Explore → Funnel: steps you choose, drop-off between them | `view_item` → `add_to_cart` → `begin_checkout` → `purchase` |
| **Audiences** | Groups of users built from events and properties. Firebase can use them in Cloud Messaging campaigns and Remote Config conditions | "Added to cart in the last 3 days but no purchase" |
| **BigQuery export** | All raw events in BigQuery tables, for SQL | Spark projects can link to the **BigQuery sandbox** at no cost, with the sandbox's limits. Daily export is limited to 1 million events per day for standard properties |

None of this needs app code. It all works from the events of § 15.

---

## 14. How it fits our architecture

### 14.1 The goal

- **Firebase never leaks into presentation or domain.** No `FirebaseAnalytics`, `Bundle` or `Event.` constant in a ViewModel.
- **Events are typed.** A ViewModel can't send `"add_to_crat"` because it can only send an `AnalyticsEvent`.
- **Tests use a fake** and check "the login success sends `Login(EMAIL)`" without Android.

It is the same idea as `ErrorReporter` (`core/error/reporter/`): an interface the app uses, one implementation that knows the vendor.

### 14.2 The pieces

```
core/analytics/
├── AnalyticsEvent.kt            sealed interface + AnalyticsItem + AuthMethod   (pure Kotlin)
├── AnalyticsTracker.kt          interface                                       (pure Kotlin)
├── FirebaseAnalyticsTracker.kt  implementation: AnalyticsEvent → logEvent        (knows Firebase)
└── di/AnalyticsModule.kt        @Binds AnalyticsTracker → FirebaseAnalyticsTracker
```

Analytics is used by every feature, so it lives in `core/`, like `core/error/`. The two pure-Kotlin files play the "domain" role; the Firebase file plays the "data" role.

```kotlin
// AnalyticsEvent.kt (no Android imports)
sealed interface AnalyticsEvent {
    data class ScreenView(val screen: AnalyticsScreen) : AnalyticsEvent
    data class Login(val method: AuthMethod) : AnalyticsEvent
    data class SignUp(val method: AuthMethod) : AnalyticsEvent
    data class ViewItemList(val listId: String, val listName: String, val items: List<AnalyticsItem>) : AnalyticsEvent
    data class ViewItem(val item: AnalyticsItem) : AnalyticsEvent
    data class AddToCart(val item: AnalyticsItem) : AnalyticsEvent
    data class RemoveFromCart(val item: AnalyticsItem) : AnalyticsEvent
    data class ViewCart(val total: Millimes, val items: List<AnalyticsItem>) : AnalyticsEvent
    data class BeginCheckout(val total: Millimes, val coupon: String?, val items: List<AnalyticsItem>) : AnalyticsEvent
    data class Purchase(
        val orderId: String,
        val total: Millimes,
        val deliveryFee: Millimes,
        val coupon: String?,
        val items: List<AnalyticsItem>,
    ) : AnalyticsEvent
    data class Refund(val orderId: String, val amount: Millimes) : AnalyticsEvent
    data class Search(val term: String) : AnalyticsEvent
    // … one class per row of § 15
}

enum class AuthMethod(val value: String) { EMAIL("email"), GOOGLE("google"), FACEBOOK("facebook") }

data class AnalyticsItem(
    val productId: String,
    val name: String,              // fixed language, see § 5.1
    val brand: String?,
    val category: String?,
    val variant: String?,
    val unitPrice: Millimes,
    val quantity: Int = 1,
    val index: Int? = null,
)
```

```kotlin
// AnalyticsTracker.kt
interface AnalyticsTracker {
    fun track(event: AnalyticsEvent)
    fun setUserId(uid: String?)
    fun setUserProperty(property: UserProperty, value: String?)
    fun setCollectionAllowed(allowed: Boolean)
}

enum class UserProperty(val key: String) {
    APP_LANGUAGE("app_language"),
    CUSTOMER_TIER("customer_tier"),
}
```

| Choice | Why |
|---|---|
| `sealed interface AnalyticsEvent` | The mapper's `when` is **exhaustive**: add an event and forget to map it → compile error, not silent loss |
| Money as `Millimes` | The domain keeps our money rule. Conversion to TND `Double` happens only in the mapper |
| `UserProperty` enum | No free strings, so no 26th property by accident |
| No `Bundle` | `Bundle` is Android. Keeping it out makes the events testable on the JVM |

```kotlin
// FirebaseAnalyticsTracker.kt
class FirebaseAnalyticsTracker @Inject constructor(
    private val analytics: FirebaseAnalytics,
) : AnalyticsTracker {

    override fun track(event: AnalyticsEvent) {
        when (event) {
            is AnalyticsEvent.ScreenView -> analytics.logEvent(Event.SCREEN_VIEW) {
                param(Param.SCREEN_NAME, event.screen.name)
                param(Param.SCREEN_CLASS, event.screen.screenClass)
            }
            is AnalyticsEvent.Login -> analytics.logEvent(Event.LOGIN) {
                param(Param.METHOD, event.method.value)
            }
            is AnalyticsEvent.AddToCart -> analytics.logEvent(Event.ADD_TO_CART) {
                param(Param.CURRENCY, CURRENCY)
                param(Param.VALUE, (event.item.unitPrice * event.item.quantity).toTnd())
                param(Param.ITEMS, arrayOf(event.item.toBundle()))
            }
            is AnalyticsEvent.Search -> analytics.logEvent(Event.SEARCH) {
                param(Param.SEARCH_TERM, event.term.trim().take(MAX_TEXT))
            }
            // … every other event; the compiler forces you to handle all of them
        }
    }

    override fun setUserId(uid: String?) = analytics.setUserId(uid)

    override fun setUserProperty(property: UserProperty, value: String?) =
        analytics.setUserProperty(property.key, value?.take(MAX_USER_PROPERTY_VALUE))

    override fun setCollectionAllowed(allowed: Boolean) {
        analytics.setConsent {
            analyticsStorage = if (allowed) ConsentStatus.GRANTED else ConsentStatus.DENIED
        }
        analytics.setAnalyticsCollectionEnabled(allowed)
    }

    private fun AnalyticsItem.toBundle(): Bundle = Bundle().apply {
        putString(Param.ITEM_ID, productId)
        putString(Param.ITEM_NAME, name.take(MAX_TEXT))
        brand?.let { putString(Param.ITEM_BRAND, it.take(MAX_TEXT)) }
        category?.let { putString(Param.ITEM_CATEGORY, it.take(MAX_TEXT)) }
        variant?.let { putString(Param.ITEM_VARIANT, it.take(MAX_TEXT)) }
        putDouble(Param.PRICE, unitPrice.toTnd())
        putLong(Param.QUANTITY, quantity.toLong())
        index?.let { putLong(Param.INDEX, it.toLong()) }
    }

    private fun Millimes.toTnd(): Double = value / 1000.0

    private companion object {
        const val CURRENCY = "TND"
        const val MAX_TEXT = 100
        const val MAX_USER_PROPERTY_VALUE = 36
    }
}
```

(`Event` and `Param` are `FirebaseAnalytics.Event` and `FirebaseAnalytics.Param`, imported at the top of the file.)

```kotlin
// di/AnalyticsModule.kt
@Module
@InstallIn(SingletonComponent::class)
abstract class AnalyticsModule {
    @Binds
    @Singleton
    abstract fun bindAnalyticsTracker(impl: FirebaseAnalyticsTracker): AnalyticsTracker
}
```

### 14.3 Who calls `track`: ViewModels or use cases?

| | From the **ViewModel** | From the **use case** |
|---|---|---|
| Knows the screen context (which list, position, which button) | **Yes** | No |
| Knows if the action succeeded | Yes (it receives `AppResult`) | Yes |
| Reused in other flows | Each screen logs its own | A use case reused by "Reorder" (add 10 items) would log 10 `add_to_cart` you didn't intend |
| Stays a pure business step | — | Use cases get a side effect that isn't business |
| Testability | Fake tracker in the ViewModel test, like the other fakes | Same |

**Our rule: the ViewModel calls `track`, after the result is known.** Use cases stay pure business steps. Two exceptions, both app-wide, not per screen:

- **User id and user properties** are set by one app-scoped observer of the session and settings (§ 6.1), not by screens.
- **Screen views** come from the navigation listener (§ 7).

Example in `LoginViewModel` (sketch):

```kotlin
when (val result = signInWithEmail(params)) {
    is AppResult.Success -> {
        analytics.track(AnalyticsEvent.Login(AuthMethod.EMAIL))   // only on success
        sendEffect(LoginEffect.NavigateToHome)
    }
    is AppResult.Failure -> setState { copy(isLoading = false) }  // no event for failures
}
```

### 14.4 Tests with a fake

```kotlin
class FakeAnalyticsTracker : AnalyticsTracker {
    val events = mutableListOf<AnalyticsEvent>()
    var userId: String? = null
    override fun track(event: AnalyticsEvent) { events += event }
    override fun setUserId(uid: String?) { userId = uid }
    override fun setUserProperty(property: UserProperty, value: String?) = Unit
    override fun setCollectionAllowed(allowed: Boolean) = Unit
}

@Test
fun `successful login sends one login event with method email`() = runTest {
    val analytics = FakeAnalyticsTracker()
    val viewModel = LoginViewModel(/* fakes… */, analytics = analytics)

    viewModel.onIntent(LoginIntent.LoginClicked)
    advanceUntilIdle()

    assertEquals(listOf(AnalyticsEvent.Login(AuthMethod.EMAIL)), analytics.events)
}
```

Also test the **negative** case: a failed login sends no event. The Firebase mapper itself uses `Bundle`, so testing it needs Robolectric or an instrumented test. DebugView is usually enough for it.

---

## 15. Event plan for Dukkan

Screen numbers are the Figma numbers used in [backend 12](../backend/12_screen_to_firebase_map.md). Logged **from the ViewModel**, **after success**, unless noted.

### Auth and onboarding

| Screen | Event | Parameters | Notes |
|---|---|---|---|
| 01.3 Onboarding start | `tutorial_begin` | — | Recommended event |
| 01.5 Onboarding done or skipped | `tutorial_complete` | `skipped` = `"true"`/`"false"` (custom) | |
| 02.2 Log in, 02.1 Google/Facebook (existing account) | `login` | `method` = `email`/`google`/`facebook` | Social: `isNewUser == false` |
| 02.3 Sign up, 02.1 social (new account) | `sign_up` | `method` | Social: `isNewUser == true` ([02 § 4](02_authentication.md#4-authresult-and-additionaluserinfo)) |
| 02.7 Verified | `email_verified` (custom) | — | Measures how many sign-ups finish verification |

### Location

| Screen | Event | Parameters | Notes |
|---|---|---|---|
| 03.6 Outside zone, "Notify me" | `join_zone_waitlist` (custom) | — | **No** coordinates or address. Counting is enough |

### Catalog and search

| Screen | Event | Parameters | Notes |
|---|---|---|---|
| 04.1 Home banners | `view_promotion`, `select_promotion` | `promotion_id`, `promotion_name` | Once per banner load, not per scroll |
| 04.1 Home rows, 05.2 Category products, 07.2 Collection | `view_item_list` | `item_list_id`, `item_list_name`, `items` (first page) | Once per load, not per recomposition |
| Any list, product tap | `select_item` | `item_list_id`, `item_list_name`, `items` (1, with `index`) | |
| 05b.2 Search submitted | `search` | `search_term` (trimmed, ≤ 100) | Only on submit, never per keystroke |
| 05b.2 Results shown | `view_search_results` | `search_term`, `results_count` (custom, `Long`) | `results_count = 0` = 05b.4 "No results" |
| 06.1 Product details | `view_item` | `currency`, `value`, `items` (1) | |
| 06.1 Heart | `add_to_wishlist` | `currency`, `value`, `items` | |
| 06.2 Sold out, "Notify me" | `stock_alert_request` (custom) | `items` (1) | |

### Cart and checkout

| Screen | Event | Parameters | Notes |
|---|---|---|---|
| 06.3, 05.2, 07.2, 08.3 add | `add_to_cart` | `currency`, `value`, `items` | `value` = unit price × quantity added |
| 08.1 Stepper to 0 / delete | `remove_from_cart` | `currency`, `value`, `items` | |
| 08.1 Cart opened | `view_cart` | `currency`, `value`, `items` | |
| 09.1 Checkout opened | `begin_checkout` | `currency`, `value`, `coupon`, `items` | |
| 09.1 Address confirmed | `add_shipping_info` | `currency`, `value`, `shipping_tier` = `express`, `items` | |
| 09.2 Payment chosen | `add_payment_info` | `currency`, `value`, `payment_type` = `cash`/`wallet` | |
| 09.3 Order placed (`placeOrder` success) | `purchase` | `transaction_id`, `currency`, `value`, `shipping`, `coupon`, `items` | Values from the server's answer |

### Orders and account

| Screen | Event | Parameters | Notes |
|---|---|---|---|
| 10.2 Cancel succeeded, 10.7 "Cancel the order" | `refund` | `transaction_id`, `currency`, `value` | See § 5.3 about server-side cancels |
| 10.1 "Reorder" | `reorder` (custom) | `items_count` (custom, `Long`) | Plus one `add_to_cart` with all lines, not one per line |
| 10.4 Delivery rated | `rate_delivery` (custom) | `rating` (`Long`, 1–5) | |
| 11.8 Share invite link | `share` | `method` = share-sheet, `content_type` = `referral` | **Never** the referral code |
| 12.1/12.2 Notification permission | `notification_permission` (custom) | `result` = `granted`/`denied` | |

About 30 names in total, far under 500. User properties: `app_language`, `customer_tier`, `theme`, `push_enabled`. Default parameter: `store_id`.

Register the custom parameters (`skipped`, `results_count`, `items_count`, `rating`, `result`, `store_id`) in Custom definitions on day one.

---

## 16. Pitfalls

| Pitfall | Example | Fix |
|---|---|---|
| **Personal data in parameters** | `param("email", user.email)`; a search term that is a phone number; the route argument `email` of `EmailVerificationScreen` | Send ids and categories, never contact data. Cut and trim search terms. Map routes to fixed names (§ 7.3) |
| **Personal codes** | `coupon = "AMIRA10"`: referral codes contain the person's name ([backend 04 § 10](../backend/04_customer_collections.md)) | Log only public coupon codes. For referrals, log `content_type = referral` without the code |
| **Too many custom event names** | `"view_category_" + categoryId` | One event `view_item_list` with `item_list_id` as a parameter |
| **Logging on every recomposition** | `logEvent(...)` written directly in a `@Composable` body | Log from the ViewModel (on an intent or a state change), or inside `LaunchedEffect(key)` at most |
| **Logging before success** | `purchase` when the user slides "Place order" | Log after `placeOrder` returns success, with the server's numbers |
| **Same purchase twice** | The effect runs again after rotation | `transaction_id` lets GA4 drop duplicates, and the ViewModel should log once per result |
| **Forgetting `setUserId(null)`** | Second user on a shared phone inherits the first user's id | One session observer handles sign-out and session expiry (§ 6.1) |
| **Translated names in parameters** | `item_name` in Arabic for one user, French for another | Use one fixed language for names in analytics |
| **Money as `Int` or missing currency** | `param(Param.VALUE, 39900)` (millimes) | `Double` in TND + `currency = "TND"` |
| **Expecting reports immediately** | "I logged it and the report is empty" | Use DebugView. Reports take hours |
| **Test traffic in reports** | Your debug phone is the best customer | Developer traffic filter (§ 12.3) |
| **Unregistered custom parameters** | `results_count` never appears in reports | Register custom dimensions/metrics before launch |

---

## Check

- [ ] I can explain the path of an event: `logEvent` → local queue → batch upload (about 1 hour) → GA4 processing → reports.
- [ ] I know Analytics is not real time, not a crash tool and not a database, and where to look instead (DebugView, Crashlytics, Firestore).
- [ ] I know the Firebase project must be **linked** to a GA4 property, and where to check it.
- [ ] I know which events are automatic, and why automatic `screen_view` only sees `MainActivity` in our app.
- [ ] I can write `logEvent(name) { param(...) }` and I know the five `param` types.
- [ ] I know the naming rules and the main limits: 500 event names, 25 parameters, 100-character values, 25 user properties (36-character values), 200 items.
- [ ] I can list the e-commerce events of the shop funnel and their key parameters, with `currency = "TND"` and money converted from millimes only in the mapper.
- [ ] I know why `transaction_id` matters, and the limits of `purchase`/`refund` with cash on delivery.
- [ ] I set the user id to the Firebase `uid` (never personal data) and clear it on sign-out, from one session observer.
- [ ] I can log `screen_view` from a `NavController` listener without duplicates on rotation and without route arguments.
- [ ] I know the switches: manifest collection flag, `setAnalyticsCollectionEnabled`, Consent Mode v2 with its four types, the ADID flag and the `AD_ID` permission.
- [ ] I know which answers Analytics adds to the Play Data safety form.
- [ ] I can turn on DebugView with `adb shell setprop debug.firebase.analytics.app com.example.dukkanapp` and keep developer traffic out of reports.
- [ ] I know why ViewModels call `AnalyticsTracker`, why events are a sealed type, and how a fake tracker tests them.
