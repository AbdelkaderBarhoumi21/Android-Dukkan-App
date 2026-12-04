# 00: Firebase Services, How Each One Works (Read Me First)

One doc per Firebase product. Each one explains the product **from the inside**, the same way for every product:

1. **Start here: the simple version.** An everyday comparison and a few small tables.
2. **The instance.** How the client object is created, what it holds, why there is only one.
3. **The objects and every method we call.** What runs on the phone, what goes to the server, what it returns.
4. **Errors.** Every exception or error code, when it happens, and how it would reach our error pipeline (`AppException` → `AppFailure` → toast).
5. **How it fits our architecture.** Which layer it lives in, and why the ViewModel never touches it directly.
6. **Testing, pitfalls, and a `Check` list.**

These docs are **theory**: no project code to type. The project's own plans live elsewhere:
- [../auth/](../auth/00_README.md): the auth feature, step by step with tests.
- [../backend/](../backend/00_README.md): the data model and server side of the whole app (collections, rules, functions, push, storage, search).

---

## In simple words: how Firebase fits in the app

Firebase has two halves. One half is **libraries inside our app** (the SDKs). The other half is **services on Google's servers**. Our screens never talk to Google directly. Only the data layer calls a Firebase library, and the library talks to Google.

The products do three different jobs:

- **The app calls them** and waits for an answer: Auth, Firestore, Storage, Functions, Remote Config.
- **One runs on the server:** Cloud Functions is our own code, in Google's cloud. It also sends the pushes (through FCM).
- **Three only watch:** Crashlytics, Analytics and Performance record what happens and send reports later. They never change what the user sees.

```text
 AMIRA'S PHONE: the Dukkan app                          GOOGLE'S SERVERS (project dukkan-app-cc6ef)

 Screen → ViewModel → Use case → Repository → Data source
                                                  │  (the only layer that knows Firebase)
                                                  ▼
 ┌─ Libraries the app CALLS ────────────────┐  HTTPS  ┌─ Services that ANSWER ───────────────┐
 │ 02 Auth           sign in, sign out      │ ──────► │ 02 Auth: accounts, passwords, tokens │
 │ 03 Firestore      read and write data    │ ◄────── │ 03 Firestore: data + rules           │
 │ 06 Storage        upload, download files │         │ 06 Storage: files + rules            │
 │ 07 Functions      call "placeOrder"      │         │ 07 Cloud Functions: OUR server code  │
 │ 11 Remote Config  read feature flags     │         │ 11 Remote Config: published values   │
 └──────────────────────────────────────────┘         └──────────────────┬───────────────────┘
  01 core: starts every library at app start (FirebaseApp)               │ a function sends a push
  04 App Check: adds a "real Dukkan app" token to requests               ▼
  05 FCM: our mailbox ◄──── Google Play services ◄──────── 05 FCM (Google's post office)

 ┌─ Watchers: they only RECORD ─────────────┐ batches ┌─ Firebase console (for the team) ────┐
 │ 08 Crashlytics    errors and crashes     │ ──────► │ crash issues                         │
 │ 09 Analytics      what users do          │  later  │ reports and funnels                  │
 │ 10 Performance    how long things take   │         │ speed dashboards                     │
 └──────────────────────────────────────────┘         └──────────────────────────────────────┘
```

**Amira's day, step by step** (Amira is a customer, Sami is a courier):

1. **She opens the app.** **01 core** starts Firebase by itself, before our code runs. **04 App Check** is installed in `Application.onCreate`. **10 Performance** times the app start. **11 Remote Config** gives its saved values at once and checks for new ones in the background.
2. **She signs in.** **02 Auth** sends her email and password to Google. Google checks them and sends back tokens. **09 Analytics** writes a `login` event.
3. **She browses products.** **03 Firestore** reads the catalog. Google checks the security rules and the App Check token. The product images live in **06 Storage**, and the app loads them by URL.
4. **She places an order.** The app calls the **07 Cloud Function** `placeOrder`. The server, not the phone, computes the price and writes the order. Analytics writes `add_to_cart` and `purchase`. If something unexpected breaks, **08 Crashlytics** gets a report.
5. **She gets a push.** Sami picks up the order and its status changes. A Cloud Function sends a message through **05 FCM**. Her phone shows "your order is on the way". She taps it, and the order screen opens.

---

## The docs

| # | Product | What you learn | Dukkan uses it for | Project plan |
|---|---|---|---|---|
| 01 | [Firebase core](01_firebase_core.md) | `google-services.json`, the Gradle plugin, the BoM, `FirebaseApp`, what an instance is, `Task` and `await()`, threads | Everything: every other product starts here | [auth 01](../auth/01_console_setup.md) |
| 02 | [Authentication](02_authentication.md) | `FirebaseAuth`, `FirebaseUser`, `AuthResult`, credentials, every sign-in method, sessions, tokens, every exception | Email, Google, Facebook sign-in | [auth/](../auth/00_README.md) |
| 03 | [Cloud Firestore](03_cloud_firestore.md) | References, writes, reads, listeners, transactions, offline cache, rules from the client side, every error code, costs | All app data: users, catalog, cart, orders | [backend 02–08](../backend/00_README.md) |
| 04 | [App Check and Play Integrity](04_app_check_play_integrity.md) | Proving requests come from **our** app, providers, tokens, monitor vs enforce, debug tokens, installs outside Google Play | Protect Firestore, Storage, Functions | [backend 01 § 2.3](../backend/01_project_setup.md) |
| 05 | [Cloud Messaging (FCM)](05_cloud_messaging_fcm.md) | The path of a push, the device address (old registration tokens and the new installation-ID mode, 2026), `FirebaseMessagingService`, notification vs data messages, permission, channels | Order status, offers, team alerts | [backend 10](../backend/10_fcm_push_notifications.md) |
| 06 | [Cloud Storage](06_cloud_storage.md) | References, uploads with progress, downloads, metadata, rules, every `StorageException` code | Product images, avatars | [backend 11](../backend/11_storage.md) |
| 07 | [Cloud Functions](07_cloud_functions.md) | Server code, triggers, calling a callable from the app, regions, every `FirebaseFunctionsException` code, idempotency | Place order, prices, stock, sending pushes | [backend 09](../backend/09_cloud_functions.md) |
| 08 | [Crashlytics](08_crashlytics.md) | Crashes, non-fatals, ANRs, custom keys, user id, mapping files, consent | Our `ErrorReporter` (replaces Logcat) | — |
| 09 | [Analytics](09_analytics.md) | Events, parameters, user properties, e-commerce events, screen tracking with Compose, consent, DebugView | Funnel: browse → cart → checkout → order | — |
| 10 | [Performance Monitoring](10_performance_monitoring.md) | App start, slow and frozen frames, network traces, custom traces, the Gradle plugin | App start, catalog load, checkout speed | — |
| 11 | [Remote Config](11_remote_config.md) | Defaults, fetch and activate, real-time updates, conditions, throttling | Feature flags, minimum app version, banners | — |

## Reading order

- **For the auth feature (now):** 01 → 02 → 03. Then go to [../auth/00_README.md](../auth/00_README.md).
- **Before releasing:** 04 (App Check), 08 (Crashlytics).
- **With the shop features:** 05, 06, 07 as each feature needs them; 09 and 10 when the main screens work; 11 when you need a switch you can flip without a release.

## Plans

| Product | Spark (free) | Needs Blaze (pay as you go) |
|---|---|---|
| Auth, Firestore, App Check, FCM (receiving), Crashlytics, Analytics, Performance, Remote Config | ✓ (within free quotas) | |
| Cloud Functions | | ✓ |
| Cloud Storage | | ✓ since 3 February 2026, even the default bucket. The free tier only covers some US regions ([06 § 3](06_cloud_storage.md)) |
