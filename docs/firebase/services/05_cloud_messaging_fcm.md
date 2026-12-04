# 05: Cloud Messaging (FCM, Push Notifications)

**You write no project code in this doc.** You learn how a push really travels from our server to the phone, what the **device address** is (registration token, and since 2026 the **installation ID**), what `FirebaseMessagingService` does and on which thread, what happens to each kind of message when the app is in the foreground, in the background or killed, and **every way it can fail**.

What Dukkan does with it (channels, the push catalog, payloads, the permission screens, deep links) is in [backend 10](../backend/10_fcm_push_notifications.md). This doc explains the product, and links there instead of repeating it.

Snippets use the BoM 34 style (no `-ktx` modules):

```kotlin
import com.google.firebase.Firebase
import com.google.firebase.messaging.messaging        // Firebase.messaging
import kotlinx.coroutines.tasks.await                 // Task<T>.await()
```

Gradle (BoM style, no version):

```kotlin
implementation(platform(libs.firebase.boom))
implementation("com.google.firebase:firebase-messaging")   // add it to libs.versions.toml as firebase-messaging
```

> **Our versions.** BoM `34.19.0` contains `firebase-messaging` **25.1.3** (Firebase Android release notes, 9 September 2026). That version matters: see § 4, the way a phone is addressed changed in June 2026.

---

## Why

- A push is the only way to tell a phone "something changed" when the app is closed. Order status, courier offers and "your courier is at the door" all depend on it.
- FCM has **three kinds of messages**, and each one behaves differently in the foreground, in the background, and when the app is killed. If you don't know the table in § 6, you will build a notification that works on your desk and never shows on a customer's phone.
- The **device address** changes (reinstall, clear data, and sometimes for no visible reason). If you don't follow the address, pushes silently stop.
- On a **shared phone**, the next person must not receive the previous person's order updates. That is a data problem (who owns this address?), not a UI problem.

---

## Start here: the simple version

Read this first. The numbered sections after it give the full detail.

### A. The post office picture

```
 OUR SERVER                 FCM (Google)                   THE PHONE
(Cloud Function)          "the post office"
┌─────────────┐   HTTPS   ┌──────────────┐   one open    ┌───────────────────────┐
│ "Send this  │ ────────► │ Finds the    │   connection  │ Google Play services  │
│  to address │           │ address,     │ ────────────► │ (always running)      │
│  fA3dQ…"    │           │ stores the   │               │        │ wakes up     │
└─────────────┘           │ message if   │               │        ▼              │
                          │ phone is off │               │ Dukkan app            │
                          └──────────────┘               │ FirebaseMessagingSvc  │
                                                         └───────────────────────┘
```

> **Real-life picture:** our server is a shop that sends a letter. It never drives to the customer's house. It gives the letter to the **post office** (FCM) with an **address**. The post office has one delivery van per house (the connection that Google Play services keeps open). If nobody is home, the post office keeps the letter for a while, then throws it away.

| Question | Simple answer |
|---|---|
| Does our server talk to the phone? | **No.** Phones have no public address, change networks all the time, and sleep. Only Google keeps a connection to them |
| Who keeps the connection open? | **Google Play services**, one connection for *all* apps on the phone. That saves battery |
| What is the "address"? | An id for **this app install on this phone**: the registration token (old way) or the installation ID (new way, § 4) |
| What if the phone is off? | FCM keeps the message (up to 4 weeks, or less if we say so) and delivers it later |
| Is it free? | Yes. FCM itself costs nothing on any plan. Our *sender* (Cloud Functions) needs Blaze |

### B. The main objects, in one line each

| Object | Simple meaning | Lives where |
|---|---|---|
| `FirebaseMessaging` | The **one door** to FCM on the phone: get or delete the address, topics, auto-init | Phone. One per app |
| `FirebaseMessagingService` | **Your mailbox.** Android starts it when a message or a new address arrives | Phone. You subclass it and declare it in the manifest |
| `RemoteMessage` | **One letter**: `data` (a map of strings), maybe a `notification` part, priority, sent time | Phone. Given to `onMessageReceived` |
| Device address (token or installation ID) | Where to send. One per **app install** | Created by FCM, stored by us in `users/{uid}/devices/{installationId}` |
| HTTP v1 API | How the **server** sends: one JSON message per device (or per topic) | Google's servers. Called by our Cloud Functions |

### C. Three kinds of messages

| Kind | What the server sends | Who shows it |
|---|---|---|
| **Notification message** | A `notification` block (title, body) | App in background: **Firebase shows it for you**. App in foreground: **you** must show it |
| **Data message** | Only a `data` map | **Always you**, in `onMessageReceived` |
| **Both** | `notification` + `data` | Background: Firebase shows it, the data waits in the tap intent. Foreground: you |

Dukkan sends **data messages only** (backend 10, "Why"), so our code always decides the channel, the icon and the deep link.

### D. Things that stop a push, in simple words

| Situation | What happens |
|---|---|
| User refused the notification permission (Android 13+) | Nothing is shown. Data still reaches your code |
| User muted a channel | Notifications on that channel are hidden |
| User **force-stopped** the app in Settings | **Nothing arrives** until the user opens the app again |
| Phone has no Google Play services (new Huawei phones) | FCM doesn't work at all |
| Phone off for weeks | Old messages are dropped. The app gets `onDeletedMessages()` |
| We stored an old address | Server gets `UNREGISTERED`. We must delete that device doc |

### How it works, step by step: "Your order is on the way"

```text
Sami picks up Amira's order → the order status changes in Firestore
   ↓
Cloud Function onOrderStatusChanged runs (on Google's servers)
   ↓  reads users/{uid}/devices/* → one address (the installation ID, fid) per phone
FCM HTTP v1: send { fid: "fA3dQ…", data: {…} }
   ↓
FCM (the post office) finds the phone's open connection
   ↓  phone offline? FCM keeps the message and delivers it later
Google Play services on Amira's phone receives it, starts Dukkan if needed
   ↓
DukkanMessagingService.onMessageReceived(message)      background thread, must be fast
   ↓
our code builds the notification (channel, text, deep link) and posts it
   ↓
Amira taps it → PendingIntent → MainActivity → the order screen
```

1. Sami picks up Amira's order. The order's **status** changes in Firestore.
2. A **Cloud Function** (`onOrderStatusChanged`) starts by itself on Google's servers. It reads Amira's device documents (`users/{uid}/devices/*`). Each one holds the **address** of one phone: in Dukkan, the installation ID (`fid`).
3. The function sends one message per address to **FCM** with the HTTP v1 API. Dukkan sends a **data message**: a small map of strings, with no `notification` part.
4. FCM finds the connection that **Google Play services** keeps open on Amira's phone. If the phone is off, FCM keeps the message and delivers it later (until the message's time to live ends, § 9).
5. Google Play services receives the message and wakes Dukkan, even if the app was closed.
6. The SDK calls our `FirebaseMessagingService`, in `onMessageReceived`. It runs on a background thread and must finish quickly (§ 5.3).
7. Our code builds the notification: which channel, which text, which screen to open. Then it shows it. If Amira refused the notification permission, nothing appears (§ 7).
8. Amira taps the notification. A `PendingIntent` opens `MainActivity` with a `dukkan://` link, and navigation opens her order screen (§ 12).

### E. What to remember

1. Our server talks to **FCM**, FCM talks to **Google Play services**, Google Play services wakes **our app**.
2. The address belongs to **one install**, not to a user. A user with two phones has two addresses.
3. Data messages always come to `onMessageReceived`. Notification messages only do when the app is in front.
4. `onMessageReceived` runs on a **background thread** and must finish fast.
5. On sign-out, the server must forget this phone (delete the device doc).

---

## 1. The full path of a push

```
1  Order status changes in Firestore
2  Cloud Function onOrderStatusChanged runs (Blaze)
3  It reads users/{uid}/devices/*  → one address per install
4  For each address: POST https://fcm.googleapis.com/v1/projects/dukkan-app-cc6ef/messages:send
        (authenticated with the function's service account, OAuth 2)
5  FCM backend accepts it → returns a message id (projects/…/messages/…)
        or an error (UNREGISTERED, INVALID_ARGUMENT, …) → § 11.2
6  FCM finds the phone's open connection (kept by Google Play services)
        phone offline? → stored until it connects, or until TTL ends (§ 9)
        phone in Doze?  → normal priority waits, high priority goes now (§ 9)
7  Google Play services receives it and starts our process if needed
8  Firebase SDK in our app: FirebaseMessagingService
        notification message + app in background → SDK posts it to the tray
        otherwise → onMessageReceived(message) on a background thread
9  Our code builds the notification (channel, deep link) and posts it
10 User taps → PendingIntent → MainActivity → Compose navigation (§ 12)
```

| Step | Who | Can fail because |
|---|---|---|
| 3 | Our function | No device docs (user never signed in on a phone, or signed out everywhere) |
| 4 | FCM HTTP v1 | Wrong address, bad payload, quota, bad credentials (§ 11.2) |
| 6 | FCM | Phone offline longer than the TTL; more than 100 waiting messages (§ 9) |
| 7 | Android | App force-stopped; no Google Play services; aggressive battery saver |
| 9 | Our code | Notification permission refused; channel muted; work too long (§ 5.3) |

**Why the server never talks to the phone directly:** a phone has no fixed public IP address, is usually behind the mobile operator's NAT, changes between Wi-Fi and 4G, and sleeps. Keeping one connection per app per phone would empty the battery. Google Play services keeps **one** shared connection for every app, and FCM is the only server that can use it.

---

## 2. The objects at a glance

| Class | What it is | You get it from |
|---|---|---|
| `FirebaseMessaging` | The entry point. One per app. Registration, auto-init, topics | `Firebase.messaging` (injected by `FirebaseModule`) |
| `FirebaseMessagingService` | An Android `Service` you extend. FCM calls its methods | Declared in the manifest. Android creates it, never you |
| `RemoteMessage` | One received message | Parameter of `onMessageReceived` |
| `RemoteMessage.Notification` | The `notification` part (title, body, channel id, image, click action) | `message.notification` (null for data messages) |
| `FirebaseInstallations` | The installation ID (FID) of this install. FCM's new address (§ 4) | `Firebase.installations` (already in our `FirebaseModule`) |
| `NotificationManagerCompat`, `NotificationCompat.Builder`, `NotificationChannel` | **Android** classes, not Firebase. They show the notification | AndroidX core / Android framework |

---

## 3. `FirebaseMessaging`: the instance

```kotlin
val messaging: FirebaseMessaging = Firebase.messaging
```

| Line part | Meaning |
|---|---|
| `Firebase` | The default `FirebaseApp`, built from `google-services.json` ([doc 01](01_firebase_core.md) § 4) |
| `.messaging` | Extension property in `com.google.firebase.messaging`. Same object as `FirebaseMessaging.getInstance()`. Created once, then reused |

As with Auth, we never write this outside `FirebaseModule`. The provider would be:

```kotlin
@Provides @Singleton
fun provideFirebaseMessaging(): FirebaseMessaging = Firebase.messaging
```

There is **no emulator** for FCM in the Firebase Local Emulator Suite. Push tests always go through the real project (backend 01 § 4 says the same).

### 3.1 What the instance holds

| Inside | Where | Effect |
|---|---|---|
| The current address (token or FID registration) | A private file of the Firebase SDK on the phone | Survives restarts. Lost on uninstall or "Clear data" |
| The **sender id** (`gcm_defaultSenderId` = project number) | Generated resource from `google-services.json` | Tells FCM which project may send to this install |
| Auto-init flag | Manifest meta-data, then a saved value | Decides if registration happens by itself at start (§ 4.4) |
| A queue of topic subscribe/unsubscribe operations | Private file | Retried in the background until they succeed |

### 3.2 Local or server?

| Call | Local or server | Returns | Can fail |
|---|---|---|---|
| `isAutoInitEnabled` (get/set) | Local | `Boolean` | No |
| `register()` / `token` | **Server** (FCM + Firebase Installations) | `Task<Void>` / `Task<String>` | **Yes** |
| `unregister()` / `deleteToken()` | **Server** | `Task<Void>` | **Yes** |
| `subscribeToTopic` / `unsubscribeFromTopic` | **Server**, retried in the background | `Task<Void>` | Yes, but retried |

Same rule as doc 02: if it talks to a server, use `await()` and handle errors.

---

## 4. The device address: registration token and installation ID

### 4.0 What changed in 2026

Until mid-2026 the address was the **FCM registration token**, a long string (about 150+ characters) made by FCM. In **`firebase-messaging` 25.1.0 (BoM 34.15.0, June 2026)** Firebase added registration by **Firebase Installation ID (FID)** and **deprecated** `getToken`, `deleteToken` and `onNewToken`. Our BoM 34.19.0 has 25.1.3, so both ways exist in our project:

| | Legacy token mode (default today) | FID mode (new, opt-in) |
|---|---|---|
| Turn it on | Nothing to do | Manifest meta-data `firebase_messaging_installation_id_enabled` = `true` |
| The address | Registration token (`String`) | The **installation ID** (FID), the same id `Firebase.installations.id` gives |
| Get it | `messaging.token.await()` (**deprecated**) | `messaging.register().await()`, then the FID arrives in `onRegistered(installationId)` |
| Told about a change | `onNewToken(token)` (**deprecated**) | `onRegistered(installationId)` |
| Remove it | `messaging.deleteToken().await()` (**deprecated**) | `messaging.unregister().await()`, confirmed by `onUnregistered(installationId)` |
| Server field (HTTP v1) | `"token": "…"` (**deprecated**, "will be removed") | `"fid": "…"` |

What the official docs say about the transition (checked on 2026-12-04):

- The HTTP v1 `token` field is deprecated. During the transition it **also accepts FIDs**.
- `onRegistered` and `onUnregistered` work **only** with the manifest flag.
- No date for the removal of token sending was given on the pages I read. **Not verified:** when token mode stops working. Watch the release notes.
- Separate older thing: the very old **Instance ID** library (`FirebaseInstanceId`) "will shut down as early as September 29, 2027". We don't use it.

> **Why this matters for Dukkan:** our device document id **is already the FID** (`users/{uid}/devices/{installationId}`, [doc 01](01_firebase_core.md) § 5.3). In FID mode the push address and the document id are the same value. Both modes are explained below; § 4.5 says which to pick. [Backend 10 § 1.1](../backend/10_fcm_push_notifications.md) follows that choice: FID mode, with the FID also stored in the `fcmToken` field.

### 4.1 Legacy token mode (what most tutorials show)

```kotlin
val token: String = messaging.token.await()
```

| Line part | Meaning |
|---|---|
| `messaging.token` | Kotlin property for `getToken()`. Returns `Task<String>`. **Deprecated** in 25.1.0 ("use `register()`") |
| What it does | If a token is saved on the phone and still valid, returns it (no network). Otherwise asks Firebase Installations for an FID and auth token, then asks FCM for a registration token (network) |
| `.await()` | Suspends until the token is ready. Throws on failure (§ 15) |

```kotlin
override fun onNewToken(token: String) { /* save it on this device's doc */ }
```

- Called on a **background thread** (`@WorkerThread`) when a token is created **and** when it changes. **Deprecated** ("use `onRegistered`").
- It is also called on first start if auto-init is on, so you get the first token without asking.

```kotlin
messaging.deleteToken().await()
```

- Deletes the token on the FCM server. Sends to the old token now fail with `UNREGISTERED`. **Deprecated** ("use `unregister()`").
- **Not verified for 25.x:** whether a new token is created automatically right after, or at the next start or next `token` call. Don't rely on either. If you need a token, call `token` again.

### 4.2 FID mode (new)

```xml
<!-- AndroidManifest.xml, inside <application> -->
<meta-data
    android:name="firebase_messaging_installation_id_enabled"
    android:value="true" />
```

```kotlin
// FirebaseMessagingService
override fun onRegistered(installationId: String) {
    // send installationId to our server (the device doc)
}

override fun onUnregistered(installationId: String) {
    // this FID will no longer receive messages
}
```

```kotlin
messaging.register().await()     // Task<Void>: "Registers the current Firebase app instance with FCM"
messaging.unregister().await()   // Task<Void>: "Unregisters the current app instance with FCM"
```

| Method | What it does | Returns | When it's called |
|---|---|---|---|
| `register()` | Registers this install with FCM, linked to its FID | `Task<Void>`. The FID itself arrives in `onRegistered` | Only needed if auto-init is **off**. With auto-init on, the SDK registers at start and on routine syncs |
| `onRegistered(installationId)` | Gives you the FID to send to your server | — | After `register()`, when the FID changes, and at start / routine sync with auto-init on. The docs say: send it to your server **every time** it's called |
| `unregister()` | This install stops receiving messages | `Task<Void>` | When the user signs out (optional, § 13) |
| `onUnregistered(installationId)` | Confirms the FID no longer receives messages | — | After a successful `unregister()` |

The docs advise retrying a failed `register()` with **exponential backoff** (wait 1 s, 2 s, 4 s…).

### 4.3 When the address changes

| Event | Token mode | FID mode |
|---|---|---|
| App restart, app update, sign-out + sign-in | Same token | Same FID |
| Uninstall + reinstall | **New** token | **New** FID |
| "Clear data" in Settings | **New** token | **New** FID |
| Restore to a new phone from backup | **New** (tokens are not restored) | **New** |
| `deleteToken()` / `unregister()` | Token deleted. A new one comes later | FID stays the same; it is only unregistered |
| FCM decides to rotate it | Possible at any time → `onNewToken` | "Can rotate after the initial startup" → `onRegistered` |
| App unused for 270 days (Android) | FCM treats it as **expired**. Sends fail | Same |

So: **never assume the address is permanent.** Always save it again when the callback runs.

### 4.4 Auto-init and `isAutoInitEnabled`

**Auto-init** = the SDK registers the install with FCM **by itself** at app start. On by default.

```kotlin
val on: Boolean = messaging.isAutoInitEnabled   // local read
messaging.isAutoInitEnabled = true              // local write, saved across restarts
```

To start with it off (for example, until the user accepts a privacy screen):

```xml
<meta-data android:name="firebase_messaging_auto_init_enabled" android:value="false" />
<meta-data android:name="firebase_analytics_collection_enabled" android:value="false" />
```

| With auto-init | Effect |
|---|---|
| **On** (default, ours) | Registration at every start. `onNewToken` / `onRegistered` run without your code asking |
| **Off** | Nothing is registered until you call `register()` (or `token`), or set it back to `true`. The FID docs "strongly" recommend turning it back on once the notification permission is granted |

The docs say you must disable **both** values above to stop automatic registration, because Analytics can also trigger it. Dukkan has no reason to turn it off.

### 4.5 Which mode for Dukkan (a suggestion, not a decision)

| Option | Good | Bad |
|---|---|---|
| Stay in token mode (the old approach) | Every tutorial works. Server uses `token:` | Uses deprecated APIs. A future SDK or server change forces a migration |
| Switch to FID mode | No deprecated APIs. The push address **is** the device doc id, so the `fcmToken` field could disappear | Newer, fewer examples. The server must send with `fid:` (check that the Admin SDK version in Cloud Functions supports it; **not verified** which minimum version). If the FID ever rotates, the device doc id no longer matches: `onRegistered` must detect it and register the device again under the new id |

The safe middle way: switch to FID mode **and** keep a field on the device doc (for example `fid`, or keep the name `fcmToken` and store the FID in it), written in `onRegistered`. The server reads that field, never the document id, so a rotation is handled the same way as a token change. **This is what Dukkan does** ([backend 10 § 1.1](../backend/10_fcm_push_notifications.md)).

---

## 5. `FirebaseMessagingService`: your mailbox

### 5.1 The manifest declaration

```xml
<service
    android:name=".core.push.DukkanMessagingService"
    android:exported="false">
    <intent-filter>
        <action android:name="com.google.firebase.MESSAGING_EVENT" />
    </intent-filter>
</service>
```

| Part | Why |
|---|---|
| `android:name` | Our subclass. Without it, the SDK still shows background notification messages, but `onMessageReceived` never runs, so foreground messages and data messages are lost |
| `exported="false"` | No other app may start it. Messages reach it through the Firebase SDK's own receiver inside our app (official sample uses `false`) |
| `MESSAGING_EVENT` | The action the SDK uses to hand a message to our service |

Optional defaults (used when a **notification message** doesn't say otherwise):

| Meta-data | Effect |
|---|---|
| `com.google.firebase.messaging.default_notification_icon` | Small icon. Must be a white, transparent silhouette. If missing, Android shows the app icon in white |
| `com.google.firebase.messaging.default_notification_color` | Accent color of the icon |
| `com.google.firebase.messaging.default_notification_channel_id` | Channel for notification messages that name no channel (Android 8+). If missing, Firebase creates a fallback channel (shown to the user as "Miscellaneous") |

These only affect messages that **Firebase** shows. With data messages, our code chooses everything.

The `POST_NOTIFICATIONS` permission is already declared by the FCM SDK's own manifest (23.0.6+) and merged into ours. Declaring it again is harmless. Asking for it at run time is still our job (§ 7).

### 5.2 Every callback

| Method | Called when | Thread | Status |
|---|---|---|---|
| `onMessageReceived(message: RemoteMessage)` | A **data** message arrives (any app state), or a **notification** message arrives while the app is in the **foreground** | Background (`@WorkerThread`) | Active |
| `onRegistered(installationId: String)` | FID registered / changed / synced (FID mode only) | Background | Active (new) |
| `onUnregistered(installationId: String)` | After a successful `unregister()` (FID mode only) | Background | Active (new) |
| `onNewToken(token: String)` | Token created or changed (token mode) | Background | **Deprecated** |
| `onDeletedMessages()` | FCM **dropped** messages for this phone: more than 100 were waiting when it connected, or it hadn't connected for over a month | Background | Active |
| `onMessageSent`, `onSendError` | Upstream (phone → server) messages | — | **Deprecated, decommissioned**. Never used |
| `onDestroy()` | Android destroys the service | Main | Call `super` (`@CallSuper`) |

`onDeletedMessages()` means "you missed something". The right reaction is a **full sync** with the server. For Dukkan that is cheap: the inbox and order screens read Firestore anyway, so we can do nothing there and let the next screen open refresh. It is **not** called if nothing was sent to that phone in the last 4 weeks.

### 5.3 Threads and the time limit

- All callbacks run on a **background thread**, already. Don't add `Dispatchers.IO` for short work.
- They can run while **no Activity exists** (app in background or process just started for this message). There is no ViewModel, no screen, no `viewModelScope`.
- **Time limit:** the API reference says `onMessageReceived` "should complete within **20 seconds**". The guide's sample is stricter: handle the message "within 10 seconds", and anything that may take more than a few seconds goes to **WorkManager**. The window can be shorter if the phone is slow or our app takes long to start. High priority messages get a little more time than normal ones.
- When the method **returns**, Android may kill the process at any time. Work launched in a coroutine and not finished is lost. Short Firestore writes in an app-wide scope usually finish (backend 10 § 7 uses `@ApplicationScope`); anything longer or that must not be lost (download an image for a big-picture notification, sync data) should be a **WorkManager** job.

| Work inside the callback | Where to do it |
|---|---|
| Build and post a notification from `data` | Directly, synchronously. Fast |
| Save a new token/FID (one Firestore write) | App scope coroutine is acceptable. WorkManager is safer |
| Download an image for the notification | WorkManager (expedited job), then post |
| Network calls in a loop, big sync | WorkManager |

### 5.4 `RemoteMessage`: what you receive

| Property | Type | Meaning |
|---|---|---|
| `data` | `Map<String, String>` | The data payload. **Only strings** (numbers arrive as text) |
| `notification` | `RemoteMessage.Notification?` | `null` for data messages. Has `title`, `body`, `channelId`, `imageUrl`, `clickAction`, `tag`… |
| `messageId` | `String?` | FCM's id for this message |
| `from` | `String?` | Sender id, or `/topics/<name>` for topic messages |
| `sentTime` | `Long` | When the server sent it (ms) |
| `ttl` | `Int` | Time to live in seconds |
| `priority` / `originalPriority` | `Int` | `PRIORITY_HIGH` / `PRIORITY_NORMAL`. `originalPriority` = what the server asked; `priority` = what FCM delivered (it may be **lowered**, § 9.2) |
| `collapseKey` | `String?` | The collapse key, if any |

---

## 6. Notification vs data vs both: what happens, by app state

**"Foreground"** = one of our activities is visible. **"Background"** = the process may be alive but no activity is visible. **"Killed"** = no process (swiped away from recents, killed by the system for memory). **"Force-stopped"** = the user pressed *Force stop* in Settings (or a phone maker's battery saver did the same).

| Message kind | Foreground | Background | Killed (swiped / system) | Force-stopped |
|---|---|---|---|---|
| **Notification** | `onMessageReceived` is called. **Nothing is shown** unless you post it yourself | The **SDK posts it** to the tray. `onMessageReceived` is **not** called. Tap → opens the launcher activity (or the `click_action` activity) | Same as background: process starts briefly, SDK posts it | **Not delivered** until the user opens the app |
| **Data** | `onMessageReceived` | `onMessageReceived` (process started if needed) | `onMessageReceived` (process started) | **Not delivered** |
| **Both** | `onMessageReceived` with `notification` **and** `data`. You show it | SDK posts the notification. The `data` is **only** available as extras of the activity intent **when the user taps**. If the user swipes it away, your code never sees the data | Same as background | **Not delivered** |

Consequences:

- A notification message in the **foreground shows nothing** by default. Many apps "lose" pushes this way during testing.
- With **both**, you can't run code at arrival time in the background. That's why Dukkan uses data only: one code path for every state.
- **Killed is not force-stopped.** Swiping the app away from recents does not stop pushes on a standard Android phone. Force stop does. **Some phone makers** (Xiaomi, Oppo, Vivo, Huawei with GMS, some Samsung battery modes) treat "swipe away" or "battery optimization" like a force stop. Users then report "I only get notifications when the app is open". The only fixes are on the phone side (allow background activity / autostart for the app).
- On Android 10+ (Q), Google Play services may **show notification messages itself** ("proxying", on by default with recent Play services). This doesn't change anything for data messages.

> **Not covered here:** the new `android_v2` server config (`AndroidConfigV2`) with `remote_notification` and `background_sync` message types appeared in the HTTP v1 reference in 2026. It changes the vocabulary on the **server** side (a "remote notification" is shown by the system unless silenced; a "background sync" may be delayed or batched). The Android SDK side (`onNotificationReceived`) is mentioned in the receive guide, but I could not confirm its API in the reference for our SDK version. Stay with the classic `android` config until the docs settle.

---

## 7. Android 13+: the `POST_NOTIFICATIONS` permission

From Android 13 (API 33), showing **any** notification needs the runtime permission `android.permission.POST_NOTIFICATIONS`. Our `targetSdk` is 37 and `minSdk` 24, so:

| Phone | What happens |
|---|---|
| Android 7–12 (API 24–32) | No runtime permission. Notifications are on by default. (On 12L and below, if the first channel is created while the app is in the background, the first notifications can be lost: create channels early, in `Application.onCreate`) |
| Android 13+ (API 33+) | **Off until the user says yes.** Without it, `notify()` does nothing (no crash, no error) |

```kotlin
val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
```

| Line part | Why |
|---|---|
| `SDK_INT < TIRAMISU` | Before 13 there is nothing to ask. Treat it as granted |
| `checkSelfPermission(…)` | Local check, instant |
| `NotificationManagerCompat.from(ctx).areNotificationsEnabled()` | Better for "will a notification show?": it is also `false` when the user turned off all notifications in Settings, on any Android version |

What the permission does **not** do:

- It doesn't stop **delivery**. Data messages still reach `onMessageReceived`. You just can't show anything.
- It doesn't affect registration. The phone still has a token / FID, and the server still sends.
- If notifications stay off, FCM sees high-priority messages that never produce a notification and starts **lowering their priority** (§ 9.2).

**The system dialog is almost final.** If the user taps "Don't allow" twice, Android stops showing the dialog; `launch(...)` returns "denied" immediately. Then the only way is the app's notification settings screen (`Settings.ACTION_APP_NOTIFICATION_SETTINGS`). That's why Dukkan shows its own pre-prompt first, at a good moment (backend 10 § 8).

---

## 8. Notification channels and importance

Since Android 8 (API 26), every notification belongs to a **channel**. The user controls each channel in Settings (sound, pop-up, on/off). Our `minSdk` 24 means 24–25 have no channels; the AndroidX `NotificationCompat` API ignores the channel id there.

| Importance | What the user sees and hears |
|---|---|
| `IMPORTANCE_HIGH` | Sound **and** a heads-up pop-up over the current app |
| `IMPORTANCE_DEFAULT` | Sound, no pop-up |
| `IMPORTANCE_LOW` | No sound, shown in the tray |
| `IMPORTANCE_MIN` | No sound, folded at the bottom of the tray |
| `IMPORTANCE_NONE` | Blocked |

Rules that surprise people:

| Rule | Consequence |
|---|---|
| After a channel is created, **the app can't change its importance, sound or vibration**. Only its name and description | Pick importance carefully. To "change" it, you must create a **new** channel id (and delete the old one) |
| Creating a channel that exists already does nothing except update the name/description | Safe to call `createNotificationChannels` at every start (backend 10 § 6 does this) |
| Posting to a channel id that doesn't exist | Nothing is shown (Android logs a warning) |
| The user can turn a channel off | Your code can check `manager.getNotificationChannel(id).importance == IMPORTANCE_NONE` |

Notification **priority** (`NotificationCompat.PRIORITY_HIGH`, …) only matters on Android 7.x. On 8+ the channel importance decides. Don't confuse it with the **message priority** of § 9, which is about delivery speed.

Dukkan's channel list is in backend 10 § 2.

---

## 9. Delivery: priority, Doze, lifetime, collapse keys, limits

### 9.1 Priority: normal vs high

| | `NORMAL` (default) | `HIGH` |
|---|---|---|
| Screen on / app in use | Delivered at once | Delivered at once |
| Phone in **Doze** (screen off, still, unplugged for a while) | **Waits** until a maintenance window or the phone wakes | Delivered at once, wakes the app for a short time |
| Use for | Offers, price drops, background sync | Time-sensitive things the user sees: order status, "courier at the door", courier offers |

> **Doze** = Android's deep sleep mode. It delays network, jobs and alarms to save battery. **App Standby buckets** also limit apps the user rarely opens. High priority is the way through both.

### 9.2 FCM can lower high priority

FCM watches **7 days** of each install's behavior. If high-priority messages don't lead to a visible notification, FCM may **deliver later ones as normal priority**. This happens when:

- you send high priority for silent data syncs, or
- the user has turned notifications off (nothing can be shown).

Check `message.originalPriority` vs `message.priority` in `onMessageReceived` to see it. Rule: **high priority only when you will show a notification.**

### 9.3 Lifetime (TTL)

| Setting | Effect |
|---|---|
| No `ttl` | FCM keeps the message up to **4 weeks** (the maximum, 2,419,200 s) if the phone is offline |
| `ttl: "600s"` | Dropped if not delivered within 10 minutes |
| `ttl: "0s"` | "Now or never": delivered only if the phone is reachable right now. Never stored |
| Phone hasn't connected for over **a month** | FCM accepts the message and drops it. If the phone comes back within 4 weeks of the last data message, the app gets `onDeletedMessages()` |

Short TTLs are right for messages that are useless later ("Karim is 2 min away"). Backend 10 § 4 sets them.

### 9.4 Collapse keys

| Kind | Meaning |
|---|---|
| **Non-collapsible** (default) | Every message is delivered. Android keeps **at most 100** waiting per phone; above that, **all** stored messages are dropped and the app gets `onDeletedMessages()` |
| **Collapsible** (`collapse_key`) | If the phone is offline, a newer message with the same key **replaces** the older waiting one. Only the last one is delivered |

Limits: at most **4 different collapse keys** stored per phone at once (FCM keeps 4, with no rule for which). Collapsible messages are throttled: a burst of **20 per app per device**, then 1 every 3 minutes.

Two different "collapse" ideas, often mixed up:

| | Collapse key (server) | Notification tag + id (phone) |
|---|---|---|
| Acts on | Messages **waiting in FCM** for an offline phone | Notifications **already in the tray** |
| Set by | `android.collapse_key` in the payload | `notify(tag, id, …)` in our code |
| Dukkan uses | The order id | The order id (backend 10 § 7) |

### 9.5 Other limits

| Limit | Value |
|---|---|
| Payload size | **4096 bytes** (the console editor: 1000 characters) |
| `data` values | Strings only. Some keys are reserved (`from`, `notification`, `message_type`, anything starting with `google.` or `gcm.`) |
| Messages to one Android device | Up to **240 per minute** and **5,000 per hour** |
| Project quota (HTTP v1) | 600,000 messages per minute by default |
| Topics per app install | 2,000 |
| Multicast (Admin SDK) | Up to 500 addresses per call |

Numbers from the FCM "Throttling and quotas", "Lifespan" and "Collapsible messages" pages; Google says they may change.

---

## 10. Topics

A **topic** is a named group. Phones join it, the server sends **one** message to the topic, and FCM delivers it to every member ("fan-out").

```kotlin
messaging.subscribeToTopic("all_customers_fr").await()
messaging.unsubscribeFromTopic("all_customers_fr").await()
```

| Fact | Detail |
|---|---|
| Name | Letters, digits and `-_.~%` only. The server uses the name without `/topics/` |
| Where the membership lives | On FCM's servers, per **install** (not per user) |
| Offline | The SDK queues the operation and **retries in the background until it succeeds** |
| Changing address | Re-subscribe when the token/FID changes. When an install is stale, unsubscribe it from the server side |
| Delivery speed | A topic message is fanned out; it can take longer than a direct send. Google recommends **one** fan-out at a time per project |
| Privacy | Anyone with the app could subscribe to any topic name. **Never send private data to a topic** |

When **not** to use topics:

| Need | Why topics are wrong |
|---|---|
| "Your order is on the way" | Personal. Must go to the user's own devices |
| "Max 3 deals per week per user" | The server can't count per user on a topic |
| "Only users with a price alert on this product" | Use a Firestore query on the server, then send to those devices |
| Sign-out on a shared phone | Topic memberships belong to the install. They **stay** after sign-out unless you unsubscribe |

Dukkan uses topics only for broadcasts (backend 10 § 10).

---

## 11. Sending from the server (HTTP v1)

Sending needs a **trusted server**, because it needs the project's service account. On Firebase that means **Cloud Functions, which needs the Blaze plan** (doc [07](07_cloud_functions.md), backend 09). The app **never** sends pushes: the old "upstream" and legacy server-key APIs are shut down.

### 11.1 The idea and the shape

```
POST https://fcm.googleapis.com/v1/projects/dukkan-app-cc6ef/messages:send
Authorization: Bearer <OAuth 2 access token of a service account>
```

```json
{
  "message": {
    "fid": "fA3dQ…",
    "android": {
      "priority": "HIGH",
      "ttl": "600s",
      "collapse_key": "order_8Fq2"
    },
    "data": {
      "type": "order_on_the_way",
      "title": "Karim is on the way",
      "deepLink": "dukkan://orders/8Fq2/track"
    }
  }
}
```

| Key | Meaning |
|---|---|
| `fid` / `token` / `topic` / `condition` | **Exactly one** target. `token` is deprecated (accepts FIDs during the transition); `fid` is the new one |
| `android.priority` | `NORMAL` or `HIGH` (§ 9.1) |
| `android.ttl` | Duration string, max `"2419200s"` |
| `android.collapse_key` | § 9.4 |
| `data` | Map of **strings** |
| `notification` / `android.notification` | Only for notification messages. Dukkan leaves them out |

In Cloud Functions you don't write the HTTP call. The **Admin SDK** does it, with the function's own credentials:

```typescript
await getMessaging().send({ fid, android: { priority: "high", ttl: 600_000 }, data });
```

(In the Admin SDK, `ttl` is in **milliseconds** and `priority` is lower case. The Firebase docs show `fid:` for "send to a specific device" and say to prefer it once clients register with FIDs. The minimum `firebase-admin` version that accepts `fid` was **not stated** on the page I read.) Dukkan's helper and the full payload are in backend 10 § 4.

### 11.2 Errors the server gets back

| HTTP v1 code | HTTP | Meaning | What the server should do |
|---|---|---|---|
| `UNREGISTERED` | 404 | The address is no longer valid (app uninstalled, token deleted, expired after 270 days) | **Delete that device doc** |
| `INVALID_ARGUMENT` | 400 | Bad payload **or** malformed address | Delete the device doc **only if you are sure the payload is valid** (official advice). Otherwise fix the payload |
| `SENDER_ID_MISMATCH` | 403 | Address belongs to another Firebase project | Configuration bug |
| `QUOTA_EXCEEDED` | 429 | Too many messages (project, device or topic) | Retry later with backoff |
| `UNAVAILABLE` | 503 | FCM overloaded | Retry with backoff (respect `Retry-After`) |
| `INTERNAL` | 500 | FCM server error | Retry with backoff |
| `THIRD_PARTY_AUTH_ERROR` | 401 | Apple/Web push credentials problem | Not relevant for Android |
| `UNSPECIFIED_ERROR` | — | No detail | Log it |

The Admin SDK names them `messaging/registration-token-not-registered`, `messaging/invalid-argument`, `messaging/mismatched-credential`, `messaging/message-rate-exceeded`, `messaging/server-unavailable`, `messaging/internal-error`, …

**A successful send doesn't mean the user saw it.** It only means FCM accepted it. Delivery, display and taps are separate (FCM delivery reports in the console need Google Analytics).

---

## 12. Opening a screen from a notification

When **we** build the notification (data messages), the tap is a `PendingIntent`:

```kotlin
val intent = Intent(Intent.ACTION_VIEW, deepLink.toUri(), context, MainActivity::class.java)
val pending = PendingIntent.getActivity(
    context, requestCode, intent,
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)
```

| Part | Why |
|---|---|
| `ACTION_VIEW` + a `dukkan://…` URI | Navigation Compose can match the URI to a destination (deep link) |
| `MainActivity::class.java` | Explicit target: only our activity, even if another app claims the scheme |
| `PendingIntent` | A "permission slip": lets the system start our activity later, as if we did it |
| `requestCode` | Two pending intents that differ **only by extras** are treated as the same. A different request code (or a different URI) keeps them separate |
| `FLAG_IMMUTABLE` | Required to choose mutability since Android 12 (targetSdk 31+). Immutable unless a system feature must fill it in |
| `FLAG_UPDATE_CURRENT` | If the same pending intent exists, replace its extras |

What happens at the tap:

| App state | Result |
|---|---|
| Not running | `MainActivity.onCreate` with that intent. The NavHost reads `intent.data` and opens the deep link destination |
| Running, `MainActivity` exists | Depends on launch mode and flags. With a single-activity Compose app, handle `onNewIntent` and pass it to `navController.handleDeepLink(intent)` |

With **notification messages** shown by Firebase (we don't use them), the tap opens the launcher activity, with the `data` keys as **intent extras**, or the activity whose intent filter matches `click_action`.

Our routes, the `dukkan://` scheme, the manifest intent filter and the "signed out → open later" rule are in backend 10 § 5 and § 9.

---

## 13. Many devices per user, shared phones, sign-out

### 13.1 One address per device

```
users/u123
 └── devices
      ├── fA3dQ…   (Samsung)  fcmToken/fid, languageCode "fr", updatedAt
      └── kP9zL…   (tablet)   fcmToken/fid, languageCode "ar", updatedAt
```

| Why one doc per install | Instead of… |
|---|---|
| A user can have several phones; each must get the push | One `fcmToken` field on `users/{uid}`: the second phone overwrites the first |
| Each install has its own language (`languageCode`) | One language per user |
| The doc id is the install id, so writing twice is safe (idempotent) | `add()` with random ids: duplicates on every sign-in |
| Removing one phone doesn't touch the others | Arrays of tokens: hard to update safely |

Keep `updatedAt` fresh. The docs recommend refreshing about **once a month** (more often than weekly adds nothing) and treating an install as **stale** after a month without contact (choose your own window; backend 10 uses 60 days). FCM itself expires Android registrations after **270 days** inactive.

### 13.2 Sign-out and the shared phone

```
Amira signs in on the family phone  → devices/fA3dQ… under users/amira
Amira signs out                      → delete users/amira/devices/fA3dQ…
Youssef signs in on the same phone   → devices/fA3dQ… under users/youssef
```

| Step | Why |
|---|---|
| Delete the device doc on sign-out | The server finds addresses by user. No doc = no more pushes for Amira on this phone. **This is the real protection** |
| Also `deleteToken()` (token mode) | The old token becomes invalid, so even a stale copy somewhere can't reach this phone. A **new** token is made for Youssef |
| Also `unregister()` (FID mode) | Stops delivery to this install. Note: the **FID stays the same** after unregister, so Youssef gets the same address. That's fine only because Amira's doc is gone |
| Unsubscribe from personal topics | Topic membership belongs to the install, not the user |
| Cancel shown notifications | `NotificationManagerCompat.from(ctx).cancelAll()` removes Amira's order notifications from the tray |

Edge cases:

- **Sign-out while offline.** The Firestore delete is queued. Firestore keeps pending writes **per user**, so it may only be sent the next time *Amira* signs in on this phone. Meanwhile the server still sees her device doc. Mitigations: do the cleanup before `auth.signOut()` and wait for it with a timeout; server-side, check that a device doc was updated recently; the token-mode `deleteToken()` (when it reaches the server) makes the old address fail with `UNREGISTERED`.
- **Order matters.** Delete the device doc **before** `auth.signOut()`: after sign-out, the rules refuse the delete (`PERMISSION_DENIED`, [doc 03](03_cloud_firestore.md) § 8).
- **A message already in flight** can arrive just after sign-out. In `onMessageReceived`, if nobody is signed in (`auth.currentUser == null`), drop personal messages.

---

## 14. Phones without Google Play services

FCM needs **Google Play services** and a Google Play Store-certified Android build. The docs list: Android 7.0+ with the Play Store app, or an emulator image **with Google APIs**.

| Phone | What happens |
|---|---|
| Normal Android phone with Play Store | Works |
| Huawei phones sold since 2019 (HarmonyOS / AppGallery, no GMS) | **No FCM.** Registration fails (typically an `IOException` such as `SERVICE_NOT_AVAILABLE`, or a Firebase Installations error). No push ever arrives. Huawei has its own push service (HMS Push Kit), which would need a second integration |
| Emulator image **without** Google APIs ("AOSP") | Same: fails |
| Play services disabled or very old | Fails until updated |

How to detect it:

```kotlin
val status = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
val hasPlay = status == ConnectionResult.SUCCESS
```

The FCM guide recommends this check in the main activity's `onCreate()` and `onResume()`, and `makeGooglePlayServicesAvailable(activity)` to let the user fix it. For Dukkan, a missing Play services must **not** block the app: skip push registration, keep the rest working, and maybe show "Notifications unavailable on this device" in settings. Tunisia has a noticeable share of Huawei phones, so this is a real case, not a theory.

---

## 15. Errors on the phone, and how they reach our pipeline

Today `AppFirebaseExceptionMapper` knows Auth and Firestore. FCM calls can fail in these ways:

| Call | Failure | Exception you see | Today's mapping | What it should mean |
|---|---|---|---|---|
| `token.await()` / `register().await()` | No network, Play services unreachable, FCM down | `IOException` with a message like `SERVICE_NOT_AVAILABLE` | `IOException` → `Network.NoConnection` → "No internet connection…" | Retry later, silently. Not a user error |
| same | No Google Play services | `IOException` (`SERVICE_NOT_AVAILABLE`, sometimes `MISSING_INSTANCEID_SERVICE`) | `Network.NoConnection` | **Wrong message**: the user has internet. Check Play services first (§ 14) |
| same | Too many registrations on this device (reused emulator, cloned images) | `IOException("TOO_MANY_REGISTRATIONS")` | `Network.NoConnection` | Device problem. Log it |
| same | Firebase Installations refused (bad API key restrictions, wrong project, `FID_ALREADY_USED` was fixed in 25.1.2) | `FirebaseInstallationsException` (a `FirebaseException`) | `Unexpected` → `Unknown`, reported | Configuration bug, correctly reported |
| `deleteToken()` / `unregister()` | Offline | `IOException` | `Network.NoConnection` | Best effort: ignore, the device doc delete is the real cleanup |
| `subscribeToTopic(name)` | Invalid name | `IllegalArgumentException` (thrown at call time, phone-side check) | `Unexpected`, reported | Our bug |
| `subscribeToTopic` | Offline | Retried in the background; the `Task` may stay pending a long time | — | Don't `await()` it on a screen without a timeout |
| `onMessageReceived` | Bad `data` (missing key) | Our own `NullPointerException` if we use `!!` | Crashes the process (it's not inside `guardException`) | Use safe reads (`data["title"] ?: return`) as backend 10 § 7 does |
| `notify()` | Permission missing | **Nothing thrown.** The notification just doesn't show | — | Check `areNotificationsEnabled()` |

The exact `IOException` message strings come from the Play services layer. They are **not documented** as a public contract (community reports only), so don't build logic on comparing them. The useful split is: **"we couldn't register, try later"** versus **"this phone can't do push"** (Play services check).

**Suggestion (doc only):** push registration should never show a toast. It runs in the background (sign-in, `onRegistered`, app start). The repository returns `AppResult.Failure`, the caller logs it and moves on. A `NoConnection` there is normal; the next start registers again.

---

## 16. How it fits our architecture

`FirebaseMessagingService` is an **Android entry point**, like an Activity. It must stay thin: it translates "a message arrived" into a call to our code, nothing more.

```
FCM ──► DukkanMessagingService (core/push, @AndroidEntryPoint)
            │  onRegistered / onNewToken
            │      └─► SyncPushAddressUseCase ──► DeviceRepository.updatePushAddress(...)
            │                                        └─► DeviceRemoteDataSource (Firestore, guardException)
            │  onMessageReceived
            │      └─► PushMessageParser (data map → PushMessage, pure Kotlin, unit-tested)
            │      └─► PushNotifier (builds NotificationCompat, PendingIntent, posts it)
            ▼
        Android notification tray ──tap──► MainActivity ──► NavHost deep link ──► Screen + ViewModel
```

```kotlin
@AndroidEntryPoint
class DukkanMessagingService : FirebaseMessagingService() {

    @Inject lateinit var syncPushAddress: SyncPushAddressUseCase
    @Inject lateinit var notifier: PushNotifier
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope

    override fun onRegistered(installationId: String) {
        appScope.launch { syncPushAddress(installationId) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val push = PushMessage.from(message.data) ?: return
        notifier.show(push)
    }
}
```

| Line | Why |
|---|---|
| `@AndroidEntryPoint` | Hilt supports `Service`. It injects the `@Inject` fields in `onCreate()`, before any callback runs |
| `@Inject lateinit var` | Android creates services with an empty constructor, so Hilt can only use **field** injection here (same as activities) |
| `SyncPushAddressUseCase` | A domain use case: "save this push address for the signed-in user; do nothing if signed out". The service doesn't know Firestore |
| `appScope.launch` | `onRegistered` must return quickly. The write outlives the call. `@ApplicationScope` is defined in backend 10 § 7. For a guaranteed write, a WorkManager job is the stronger choice |
| `PushMessage.from(data) ?: return` | A pure parser: easy to unit-test, and a bad payload is ignored instead of crashing |
| `notifier.show(push)` | Android notification code lives in one injectable class (fake in tests) |

Layers:

| Layer | FCM-related pieces |
|---|---|
| Presentation | The permission pre-prompt screen + ViewModel (backend 10 § 8). Screens opened by deep links |
| Domain | `DeviceRepository` (interface; today it has `// TODO(push): updatePushToken`), `SyncPushAddressUseCase`, `PushMessage` model |
| Data | `DeviceRemoteDataSource` (Firestore write + `messaging.register()/token` inside `guardException`) |
| Core / Android | `DukkanMessagingService`, `PushNotifier`, `NotificationChannels` |

Where the address is saved:

1. **At sign-in:** `registerCurrentDevice` writes the device doc (auth doc 02 Part E). It also saves the current address (token mode: `token.await()`; FID mode: the installation id it already has, after `register()`).
2. **When it changes:** `onRegistered` / `onNewToken` → use case → repository. If nobody is signed in, do nothing: the next sign-in will save it.
3. **On sign-out:** delete the device doc, then `deleteToken()` / `unregister()` (§ 13).

---

## 17. Testing

| Test | How |
|---|---|
| Get this phone's address | Log it in debug builds only: `onRegistered` (FID) or `token.await()` (token). In FID mode you can also read `Firebase.installations.id.await()` |
| Console test message | Firebase console → **Messaging** → New campaign → *Notifications* → write a title → **Send test message** → paste the FID or token → *Test*. This is a **notification** message: put the app in the **background** to see it in the tray (in the foreground it goes to `onMessageReceived` and shows nothing unless you post it) |
| Data messages | The console's test sends notification messages. To test **data-only**, send from a small Admin SDK script or a Cloud Function (Blaze), or with `curl` + a service-account OAuth token to the HTTP v1 URL (§ 11.1) |
| Doze | `adb shell dumpsys battery unplug` then `adb shell dumpsys deviceidle force-idle`. Send normal and high priority and compare. Undo: `adb shell dumpsys deviceidle unforce` and `adb shell dumpsys battery reset` |
| App standby bucket | `adb shell am set-standby-bucket com.example.dukkanapp rare` |
| Force-stopped app | `adb shell am force-stop com.example.dukkanapp`, send a message: it must **not** arrive. Open the app, send again: it arrives |
| Permission | `adb shell pm revoke com.example.dukkanapp android.permission.POST_NOTIFICATIONS` / `pm grant …` |
| Deep link without a push | `adb shell am start -W -a android.intent.action.VIEW -d "dukkan://orders/8Fq2/track" com.example.dukkanapp` |
| Channels | Settings → Apps → Dukkan → Notifications: each channel listed with its name |
| Unit tests | `PushMessage.from(map)` (pure Kotlin) and the use case with a fake `DeviceRepository`. No FCM needed |

You **can't inject** a real FCM message with `adb`: delivery is protected by Google Play services' permission. Use the console or the API.

Use a **real phone or an emulator image with Google Play** for FCM tests.

---

## 18. Pitfalls

| Pitfall | Effect | Fix |
|---|---|---|
| Sending notification messages and expecting `onMessageReceived` in the background | Code never runs; data lost if the user swipes the notification away | Data-only messages (our choice) |
| Testing only in the foreground | Background behavior never tested | Test all four states of § 6 |
| Saving the address only once | Pushes stop after reinstall or rotation | Save it in `onRegistered`/`onNewToken` **and** at each sign-in |
| One `fcmToken` on `users/{uid}` | Only the last phone gets pushes | One doc per install (§ 13) |
| Not deleting on `UNREGISTERED` | Dead addresses pile up; every send wastes time | Server deletes the device doc |
| Deleting on every `INVALID_ARGUMENT` | A payload bug wipes every user's devices | Delete only when the payload is known to be valid |
| High priority for silent syncs | FCM lowers your priority; order pushes arrive late | High only when a notification is shown |
| Long work in `onMessageReceived` | Killed mid-way; notification never shown | WorkManager for anything slow |
| Posting to a channel that doesn't exist | Nothing shown, no error | Create channels in `Application.onCreate` |
| Changing a channel's importance in code | Ignored on existing installs | New channel id |
| Asking for the permission at first launch | User says no; it's nearly final | Ask in context (backend 10 § 8) |
| Showing "No internet" when registration fails | Wrong, confusing message | Registration never toasts (§ 15) |
| Huawei users assumed to have push | Silent: no pushes ever | Play services check (§ 14) |
| Private data in a topic message | Anyone can subscribe to the topic | Topics for broadcasts only |
| Using deprecated token APIs without knowing it | Future migration surprise | Read § 4; plan the FID switch |
| `PendingIntent` without `FLAG_IMMUTABLE`/`MUTABLE` | Crash on Android 12+ | Always choose one |
| Same request code + same URI for all pending intents | Every notification opens the same order | Different request code or URI per notification |

---

## Check

- [ ] I can draw the path server → FCM → Google Play services → app, and explain why our server can't reach the phone directly.
- [ ] I know the address belongs to an **install**, and I can name four events that change it.
- [ ] I know that `getToken`, `deleteToken` and `onNewToken` are deprecated in our SDK version, and what `register`, `onRegistered` and `unregister` replace them with.
- [ ] I know what auto-init does and that Dukkan leaves it on.
- [ ] I can fill the table "notification / data / both × foreground / background / killed / force-stopped" from memory.
- [ ] I know `onMessageReceived` runs on a background thread, and the time limit (20 s in the reference, 10 s in the guide sample).
- [ ] I know the `POST_NOTIFICATIONS` permission stops **display**, not **delivery**.
- [ ] I know an app can't change a channel's importance after creating it.
- [ ] I can explain normal vs high priority, Doze, TTL, collapse keys, and when FCM lowers priority.
- [ ] I know when topics are wrong (personal messages, per-user limits, shared phones).
- [ ] I know which server errors mean "delete this device doc" and why `INVALID_ARGUMENT` needs care.
- [ ] I can explain what sign-out must do on a shared phone, and why deleting the device doc comes before `signOut()`.
- [ ] I know what happens on a Huawei phone without Google Play services.
- [ ] I can explain why the messaging service only delegates to a use case and a notifier.
- [ ] I can send a test message from the console and test Doze and force-stop with `adb`.
