# 10: Push Notifications (FCM)

Screens: 12.1 Push pre-prompt, 12.2 System permission, 12.3 Lock screen push, 11.3 notification toggles, 11.4 inbox; team app offers (C01.3) and "order ready" (F02.2).

---

## Why

- **One push address per install**, stored in `users/{uid}/devices/{installationId}.fcmToken` (auth guide § 4.2). We use FCM's **installation ID (FID) mode**, so the address is the installation ID itself (decision in § 1.1). Pushes go to **devices**, not topics, because every push here is personal (order status, quota of 3 deals per week, wishlist price drop, courier offer).
- **Data-only messages, built on the phone.** The server sends `data` (no `notification` block). The app builds the notification itself, so it controls the channel, the deep link, the icon and the style, both in foreground and background.
  - *Exception:* Android may delay data messages for apps in deep Doze with **normal** priority. Order status and courier offers use **high** priority, which wakes the app.
- **Text rendered on the server in the device's language** (`devices.languageCode`). The same string goes to the inbox (04 § 6), so push and inbox always match.
- **Permission is asked in context.** Android 13+ needs `POST_NOTIFICATIONS`. We show our own pre-prompt (12.1) first, at a moment that makes sense (after the first order is placed), because a "Don't allow" on the system dialog is almost final: after two refusals the system stops asking.

---

## In simple words: how a push reaches the phone

Read this first. The sections after it give the full detail.

**In one sentence:** when something happens on the server (for example, an order changes status), this doc shows how a Cloud Function sends a short message (a "push") to the user's phone, and how the app shows it and opens the right screen when the user taps it.

**Everyday comparison: a post office.**

- Every phone has a **mailing address**: its installation ID (FID). We save it in the field `fcmToken`.
- The **address book** is in Firestore: one doc per phone, `users/{uid}/devices/{installationId}`.
- The **sender** is a Cloud Function. It writes the letter in the phone's language.
- **FCM** (Firebase Cloud Messaging) is the post office. It carries the letter to the phone.
- The phone opens the letter and decides how to show it: which channel, which icon, which screen to open.
- If the post office says "this address doesn't exist any more", the sender removes it from the address book.

**The flow** (Amira's order is on the way):

```text
Sami (courier, team app) scans the bags and confirms pickup (C02.2)
        ↓
The order status becomes picked_up
        ↓
A Cloud Function runs on the server and calls pushToUser() for Amira
        ↓
It reads each of her device docs: fcmToken + languageCode
        ↓
FCM (the post office) delivers a data-only message, priority HIGH
        ↓
Amira's phone: DukkanMessagingService.onMessageReceived()
        ↓
The app builds the notification itself, on the channel order_updates
        ↓
Amira taps it → deep link dukkan://orders/{id}/track → 10.3 Live tracking
```

**The steps:**

1. Amira signs in. `registerCurrentDevice()` writes her device doc, `users/{uid}/devices/{installationId}`.
2. The app calls `register()`. In FID mode, the push address **is** the installation ID, so the app saves it in `fcmToken`.
3. Later, FCM may call `onRegistered(installationId)` (at start, on a routine sync, or if the FID changes). The app saves the address again with `updatePushToken`.
4. After her first order (09.3), the app shows our own pre-prompt (12.1). She taps "Turn on notifications", Android shows the system dialog (12.2), and she allows it.
5. Sami picks up her bags. The status changes, and the function prepares the template `order_on_the_way` in her device's language: "{courier} is on the way" becomes "Sami is on the way", "Order #DK-2048 arrives in 12 min." (The examples below call the courier Karim: same message, another name.)
6. The function sends it to the value of `fcmToken` (with `fid:`), with priority HIGH and a TTL of 600 s. There is no `notification` block: only `data`.
7. The phone receives it. `onMessageReceived()` reads `title`, `body`, `channelId` and `deepLink`, and shows the notification. A newer status for the same order replaces the older one.
8. Amira taps it. The deep link opens 10.3 Live tracking, and the inbox entry is marked read.
9. If Amira signs out, the app deletes her device doc, then calls `unregister()`. No device doc means no more pushes on this phone.

**Key words:**

| Word | Simple meaning |
|---|---|
| FCM | Google's "post office" that carries messages from the server to the phone |
| FID (installation ID) | The address of one app install on one phone |
| `fcmToken` | The field in the device doc where we save that address. The server reads it, never the doc id |
| Data-only message | A message with only `data` inside. The app builds the notification itself |
| Channel | A kind of notification (like `order_updates` or `offers`) that the user can mute on its own |
| Deep link | A link like `dukkan://orders/{id}/track` that opens a given screen in the app |
| TTL | How long FCM keeps a message for a phone that is offline |

**What to remember:**

- One device doc per install. The server sends to the address in `fcmToken`.
- The server sends only data. The phone builds the notification, so it controls the channel, the icon and the screen to open.
- The text is made on the server, in the device's language. The same text goes to the inbox.
- Ask for permission at a good moment (after the first order), with our pre-prompt first.
- Sign-out deletes the device doc, so the next person on this phone never gets the old user's pushes.

The details are in § 1 (the address), § 4 (the message), § 7 (the phone), § 8 (permission) and § 9 (deep links).

---

## 1. Token lifecycle

```
Sign-in (every time)        ──► registerCurrentDevice() writes the device doc (auth feature)
                                 └─ then messaging.register(), then fcmToken = installation ID (FID)
FCM registers / syncs /     ──► onRegistered(installationId) ──► if signed in: update devices/{id}.fcmToken
  rotates the FID
Sign out                    ──► delete the device doc (auth feature), then messaging.unregister() (best effort)
Send fails UNREGISTERED     ──► function deletes that device doc (the address is dead)
  (Admin SDK: messaging/registration-token-not-registered)
Send fails INVALID_ARGUMENT ──► function logs it and KEEPS the doc (usually a bug in our payload)
60 days without updatedAt   ──► cleanupDevices deletes it
```

**Why delete the device doc on sign-out:** the next person who signs in on this phone must not receive the previous person's order updates. The server finds addresses by user, so no doc means no push. `unregister()` is only extra safety: the FID stays the same after it ([services/05 § 13.2](../services/05_cloud_messaging_fcm.md#132-sign-out-and-the-shared-phone)), so the next sign-in calls `register()` again.

### 1.1 Decision: FID mode, address saved in `fcmToken`

`firebase-messaging` 25.1.0 (BoM 34.15.0) added the installation-ID mode and **deprecated** `FirebaseMessaging.token`, `deleteToken()`, `onNewToken()` and the HTTP v1 `token` field. Our BoM 34.19.0 has 25.1.x. The details are in [services/05 § 4](../services/05_cloud_messaging_fcm.md#4-the-device-address-registration-token-and-installation-id). We follow the "safe middle way" of [services/05 § 4.5](../services/05_cloud_messaging_fcm.md#45-which-mode-for-dukkan-a-suggestion-not-a-decision):

| Part | Decision |
|---|---|
| Phone | FID mode: manifest flag `firebase_messaging_installation_id_enabled` (§ 5), `register()` / `onRegistered()` / `unregister()`. No `token`, `onNewToken` or `deleteToken` |
| Device doc | The FID is **also** written in the field `fcmToken`, in `onRegistered` and at sign-in |
| Server | Reads the field `fcmToken`, **never the doc id**, and sends with `fid:` (not `token:`) |
| Name of the field | Stays `fcmToken`: the Firestore rules whitelist ([07 § 1](07_security_rules.md#1-firebasefirestorerules)) and the auth docs already use it. Read it as "push address" |
| Name of the method | `DeviceRepository.updatePushToken(uid, token)`, as in the domain TODO. `token` means "push address"; in FID mode it holds the FID. (services/05 § 16 calls the same method `updatePushAddress`) |

**Why the server reads the field, and not the doc id:** today the doc id and the FID are the same value. But the doc id means "which install", and the field means "where to send". If FCM ever rotates the FID, `onRegistered` saves the new address, and the server keeps working without a change: it always sends to what the field says. (What happens to the old doc: the table after `DeviceRepositoryImpl` in § 7.)

**Before deploying:** check that the `firebase-admin` version in `firebase/functions` accepts `fid` in `send()`. The minimum version is **not verified** ([services/05 § 11.1](../services/05_cloud_messaging_fcm.md#111-the-idea-and-the-shape)).

---

## 2. Notification channels

Channels are created once at app start (`DukkanApplication.onCreate`). Users can mute a channel in system settings, so **one channel per kind of message the user may want to mute separately**.

### Customer app

| Channel id | Name (localized) | Importance | Used for |
|---|---|---|---|
| `order_updates` | "Order updates" | HIGH (heads-up) | placed, packing, on the way, 2 min away, courier at the door, delivered, delivery failed, ready for store pickup, cancelled, item swapped |
| `offers` | "Deals and offers" | DEFAULT | flash sales, coupons expiring, price drops on favorites, back in stock |
| `account` | "Account" | LOW | welcome, points, refund issued, referral reward |

### Team app

| Channel id | Name | Importance | Used for |
|---|---|---|---|
| `courier_offers` | "New delivery offers" | HIGH, custom sound, vibration | C01.3 new offer (30 s to accept) |
| `run_updates` | "Run updates" | HIGH | order ready for pickup, order cancelled mid-run |
| `picking` | "Picking queue" | DEFAULT | new express order in queue, customer replied |
| `shift` | "Shift" | LOW | shift reminders |
| `online_status` | "You're online" | LOW | the foreground-service notification while sharing location |

---

## 3. Push catalog

| Type (`type`) | App | Channel | Trigger (09) | Respects | Deep link |
|---|---|---|---|---|---|
| `order_placed` | customer | order_updates | `onOrderStatusChanged` → placed | `pushPrefs.orderUpdates` | `dukkan://orders/{id}` |
| `order_packing` | customer | order_updates | → picking | same | same |
| `order_item_swapped` | customer | order_updates | `resolveMissingItem` | same | same |
| `order_on_the_way` | customer | order_updates | → picked_up ("Karim is on the way") | same | `dukkan://orders/{id}/track` |
| `courier_near` | customer | order_updates | `onCourierLocationWritten` < 600 m ("Karim is 2 min away") | same | `…/track` |
| `order_delivered` | customer | order_updates | → delivered ("Rate your items and earn points") | same | `dukkan://orders/{id}/rate` |
| `order_cancelled` | customer | order_updates | → cancelled | always | `dukkan://orders/{id}` |
| `courier_at_door` | customer | order_updates | `reportIssue(customer_not_answering)` ("Your courier is at the door · call back") **+ a WhatsApp template message** | always (high priority) | `dukkan://orders/{id}/track` |
| `delivery_failed` | customer | order_updates | → failed ("We couldn't reach you · choose what to do") | always | `dukkan://orders/{id}` (opens 10.7) |
| `ready_for_store_pickup` | customer | order_updates | → awaiting_customer_pickup ("Ready at Dukkan Lac 2 until 22:00") | always | `dukkan://orders/{id}` |
| `refund_issued` | customer | account | `cancelOrder` / `resolveFailedDelivery` with a wallet refund ("62.400 TND → Dukkan wallet") or a restored coupon ("FREESHIP is back in My coupons"). Not sent for a cash order with nothing to refund and no coupon | always | `dukkan://wallet` |
| `referral_reward` | customer (inviter) | account | `rewardReferral` ("Youssef ordered · +10 TND") | always | `dukkan://invite` |
| `coupon_expiring` | customer | offers | `expireUserCoupons` 48 h before `endsAt` ("WELCOME15 ends in 2 days") | `pushPrefs.flashDeals` | `dukkan://coupons` |
| `flash_sale` | customer | offers | admin campaign | `pushPrefs.flashDeals` **and** ≤ 3 per week (`private/pushQuota`) | `dukkan://collections/{id}` |
| `price_drop` | customer | offers | `onVariantWritten` | `pushPrefs.priceDrops` | `dukkan://products/{id}` |
| `back_in_stock` | customer | offers | `onInventoryWritten` | an explicit stock alert (opt-in by tapping) | `dukkan://products/{id}` |
| `welcome` | customer | account | `onUserCreated` | inbox only, no push | `dukkan://offers` |
| `courier_offer` | team | courier_offers | `dispatchOffers` created | courier is online | `dukkanteam://offers/{offerId}` |
| `order_ready` | team (courier) | run_updates | → ready_for_pickup / courier_assigned | – | `dukkanteam://runs/{orderId}` |
| `run_cancelled` | team (courier) | run_updates | → cancelled while assigned | – | `dukkanteam://home` |
| `new_express_order` | team (picker) | picking | → placed, store match | picker clocked in | `dukkanteam://picking` |
| `order_returning` | team (picker) | picking | → returning ("#DK-2048 coming back · scan bags in") | store match | `dukkanteam://returns/{orderId}` |
| `orders_released` | team (picker/courier) | shift | `requeueAbandonedOrders` released your order | – | `dukkanteam://home` |
| `cash_due` | team (courier) | shift | 21:00 if `cashInHand > 0` ("Return 765.300 TND at Dukkan Hub · Lac 2 by 22:00") | – | `dukkanteam://payouts` |

**WhatsApp for "courier at the door" (decided, replaces SMS):** FCM can't reach a phone with notifications off. For this one message we also send a **WhatsApp template message** (`courier_at_door`, Utility category, ar/fr/en) through Meta's WhatsApp Business Platform Cloud API, called from `reportIssue` with the E.164 number in `orders/{id}.customer.phone`, only when `users/{uid}.whatsappOptIn` is true. The token is the Functions secret `WHATSAPP_TOKEN`. Success logs a `whatsapp_sent` order event; any failure logs `whatsapp_failed` and the push alone goes out. Setup, consent, pricing and the TypeScript `sendWhatsAppTemplate()` are in [09 § 8c](09_cloud_functions.md#8c-whatsapp-courier-at-your-door-message-c032). Every other push stays FCM-only.

> Designer note: C03.2 still says "We also sent Amira a push and an **SMS**" and the attempts list "SMS sent"; 10.7 says "called twice and sent an **SMS**". The copy should say "WhatsApp message".

"Order updates can be muted" (11.3 toggle) controls **pushes** only. The inbox entry is always written.

---

## 4. Payload shape (FCM HTTP v1, sent from functions)

```json
{
  "message": {
    "fid": "<value of devices/{id}.fcmToken: the installation ID>",
    "android": {
      "priority": "HIGH",
      "ttl": "600s",
      "collapse_key": "order_8Fq2"
    },
    "data": {
      "type": "order_on_the_way",
      "channelId": "order_updates",
      "title": "Karim is on the way",
      "body": "Order #DK-2048 arrives in 12 min.",
      "deepLink": "dukkan://orders/8Fq2/track",
      "orderId": "8Fq2",
      "imageUrl": "",
      "notificationId": "inbox doc id"
    }
  }
}
```

| Key | Why |
|---|---|
| `fid` | The device's address (§ 1.1). Replaces the deprecated `token` field |
| `ttl` | How long FCM keeps the message for a phone that is offline ([services/05 § 9.3](../services/05_cloud_messaging_fcm.md#93-lifetime-ttl)). Set per template, see the table below |
| `collapse_key` / tag = order id | A newer status replaces the older one on the phone instead of stacking 6 notifications |
| All values are strings | FCM `data` only allows string values |
| `notificationId` | Tapping marks that inbox entry read |

**TTL per kind of message.** Each template sets its own `ttl`:

| Messages | `ttl` | Why |
|---|---|---|
| **Courier job offers** (`courier_offer`, team app, C01.3) | `30s` | The offer expires after 30 seconds. Delivered later, the courier can't accept it anyway |
| Order and run updates (customer channel `order_updates`; team channels `run_updates`, `picking`) | `600s` | "Karim is on the way" delivered 2 hours late is noise. The order screen and the inbox always show the current state |
| **Customer deals and promotions** (channel `offers`: `flash_sale`, `coupon_expiring`, `price_drop`, `back_in_stock`) | **Long**: until the deal ends (`endsAt − now`), or no `ttl` at all (FCM keeps it up to 28 days) | A phone that was off for a day should still get a deal that is still valid. Never `30s`: that value is only for courier job offers |
| Everything else (`account`, `shift`) | No `ttl` (up to 28 days) | Not time-critical, and the inbox has them too |

Function helper (`firebase/functions/src/push/send.ts`):

```typescript
import { logger } from "firebase-functions";
import { getFirestore } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { render, TemplateKey } from "./templates";

/**
 * Sends to every device of a user, in each device's language, and removes dead addresses.
 * ttlMs overrides the template's TTL, e.g. a flash sale passes "endsAt - now".
 */
export async function pushToUser(
  uid: string,
  key: TemplateKey,
  vars: Record<string, string>,
  data: Record<string, string>,
  ttlMs?: number,
) {
  const devices = await getFirestore().collection(`users/${uid}/devices`).where("fcmToken", "!=", null).get();

  await Promise.all(devices.docs.map(async (device) => {
    const lang = device.data().languageCode ?? "en";
    const template = render(key, lang, vars);
    try {
      await getMessaging().send({
        fid: device.data().fcmToken, // the FID (§ 1.1). Read from the field, never from device.id
        android: {
          priority: template.priority,
          ttl: ttlMs ?? template.ttlMs, // Admin SDK: milliseconds. undefined = FCM's maximum (28 days)
          collapseKey: data.orderId,
        },
        data: { ...data, type: key, channelId: template.channelId, title: template.title, body: template.body },
      });
    } catch (e: any) {
      if (e.code === "messaging/registration-token-not-registered") {
        // HTTP v1 UNREGISTERED: the address is dead (app uninstalled, unregistered, expired). Safe to delete.
        await device.ref.delete();
      } else {
        // Keep the doc. "messaging/invalid-argument" also means "bad payload": deleting here would let
        // one payload bug wipe every user's devices. Fix the payload instead.
        logger.warn("push failed", { uid, deviceId: device.id, key, code: e.code });
      }
    }
  }));
}
```

**Why delete only on "not registered":** this is the official advice ([services/05 § 11.2](../services/05_cloud_messaging_fcm.md#112-errors-the-server-gets-back)). `UNREGISTERED` (Admin SDK `messaging/registration-token-not-registered`, the same code in FID mode) means the address is definitely dead. `INVALID_ARGUMENT` (`messaging/invalid-argument`) can mean a malformed address **or** a bug in our message. We can't tell which, so we log it and keep the device. A really dead device is removed later anyway by `cleanupDevices` (60 days without `updatedAt`). Retry errors (`messaging/server-unavailable`, `messaging/internal-error`, `messaging/message-rate-exceeded`) are only logged here too.

`templates.ts` holds every message in `ar` / `en` / `fr`, with its channel, priority and TTL, e.g.:

```typescript
export const TEMPLATES = {
  order_on_the_way: {
    channelId: "order_updates",
    priority: "high",
    ttlMs: 600_000, // 600 s
    en: { title: "{courier} is on the way", body: "Order #{number} arrives in {minutes} min." },
    fr: { title: "{courier} est en route", body: "La commande #{number} arrive dans {minutes} min." },
    ar: { title: "{courier} في الطريق", body: "طلبك #{number} يصل خلال {minutes} دقيقة." },
  },
  courier_offer: {
    channelId: "courier_offers",
    priority: "high",
    ttlMs: 30_000, // 30 s: the job offer expires (C01.3)
    en: { title: "New delivery offer", body: "{distance} km · earn {fee} TND · 30 s to accept" },
    fr: { title: "Nouvelle course", body: "{distance} km · gagnez {fee} TND · 30 s pour accepter" },
    ar: { title: "طلب توصيل جديد", body: "{distance} كم · اربح {fee} د.ت · 30 ثانية للقبول" },
  },
  flash_sale: {
    channelId: "offers",
    priority: "normal",
    ttlMs: undefined, // long: the caller passes "endsAt - now"; without it FCM keeps it up to 28 days
    en: { title: "Flash sale: {title}", body: "Up to {percent}% off until {time}." },
    fr: { title: "Vente flash : {title}", body: "Jusqu'à -{percent}% jusqu'à {time}." },
    ar: { title: "تخفيضات سريعة: {title}", body: "خصم حتى {percent}% حتى {time}." },
  },
  // …
} as const;
```

`render(key, lang, vars)` returns `{ title, body, channelId, priority, ttlMs }`: the texts in `lang` with `{…}` replaced by `vars`, plus the template's other fields. Priority is `high` only for messages the user must see now ([services/05 § 9.1](../services/05_cloud_messaging_fcm.md#91-priority-normal-vs-high)); deals use `normal`.

The inbox entry uses the **user's** `languageCode` (one language per inbox).

---

## 5. Android: manifest

```xml
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

<application ...>
    <service
        android:name=".core.push.DukkanMessagingService"
        android:exported="false">
        <intent-filter>
            <action android:name="com.google.firebase.MESSAGING_EVENT" />
        </intent-filter>
    </service>

    <!-- FID mode (§ 1.1): turns on onRegistered / onUnregistered. Without it they are never called. -->
    <meta-data
        android:name="firebase_messaging_installation_id_enabled"
        android:value="true" />

    <meta-data
        android:name="com.google.firebase.messaging.default_notification_channel_id"
        android:value="order_updates" />
    <meta-data
        android:name="com.google.firebase.messaging.default_notification_icon"
        android:resource="@drawable/ic_notification" />
    <meta-data
        android:name="com.google.firebase.messaging.default_notification_color"
        android:resource="@color/brand_primary" />

    <activity android:name=".MainActivity" ...>
        <intent-filter>
            <action android:name="android.intent.action.VIEW" />
            <category android:name="android.intent.category.DEFAULT" />
            <category android:name="android.intent.category.BROWSABLE" />
            <data android:scheme="dukkan" />
        </intent-filter>
    </activity>
</application>
```

`ic_notification` must be a **white, single-colour** vector (the Dukkan awning mark). Android draws it as a silhouette.

The `POST_NOTIFICATIONS` line is optional: the FCM SDK's own manifest already declares it, and declaring it again is harmless. Auto-init stays **on** (the default), so the SDK registers at every start and calls `onRegistered` by itself ([services/05 § 4.4](../services/05_cloud_messaging_fcm.md#44-auto-init-and-isautoinitenabled)).

---

## 6. Android: channels

`core/push/NotificationChannels.kt`:

```kotlin
package com.example.dukkanapp.core.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.example.dukkanapp.R

object NotificationChannels {
    const val ORDER_UPDATES = "order_updates"
    const val OFFERS = "offers"
    const val ACCOUNT = "account"

    /** Safe to call on every start: re-creating an existing channel only updates its name. */
    fun createAll(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(ORDER_UPDATES, context.getString(R.string.channel_order_updates), NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(OFFERS, context.getString(R.string.channel_offers), NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(ACCOUNT, context.getString(R.string.channel_account), NotificationManager.IMPORTANCE_LOW),
            )
        )
    }
}
```

Call `NotificationChannels.createAll(this)` in `DukkanApplication.onCreate()`. Channel names come from `strings.xml`, so they follow the app language at the time of creation (re-called after a language change).

---

## 7. Android: the messaging service

`core/push/DukkanMessagingService.kt`:

```kotlin
package com.example.dukkanapp.core.push

import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import com.example.dukkanapp.MainActivity
import com.example.dukkanapp.R
import com.example.dukkanapp.core.di.ApplicationScope
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.DeviceRepository
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class DukkanMessagingService : FirebaseMessagingService() {

    @Inject lateinit var authRepository: AuthRepository
    @Inject lateinit var deviceRepository: DeviceRepository
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope

    /**
     * FID mode (§ 1.1): FCM gives this install's address. Called after register(), at start,
     * on routine syncs and when the FID changes. Save it every time. Signed out: do nothing,
     * the next sign-in saves it.
     */
    override fun onRegistered(installationId: String) {
        val uid = authRepository.currentUser?.uid ?: return
        appScope.launch { deviceRepository.updatePushToken(uid, token = installationId) }
    }

    /** After unregister() at sign-out. The device doc is already deleted: nothing to do. */
    override fun onUnregistered(installationId: String) = Unit

    override fun onMessageReceived(message: RemoteMessage) {
        // A message already on its way can arrive just after sign-out: drop it (services/05 § 13.2).
        if (authRepository.currentUser == null) return
        val data = message.data
        val title = data["title"] ?: return
        val body = data["body"].orEmpty()
        val channelId = data["channelId"] ?: NotificationChannels.ORDER_UPDATES
        val deepLink = data["deepLink"]
        val tag = data["orderId"] ?: data["type"]

        val intent = Intent(Intent.ACTION_VIEW, deepLink?.toUri(), this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_ID, data["notificationId"])
        }
        val pendingIntent = PendingIntent.getActivity(
            this, tag.hashCode(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(getColor(R.color.brand_primary))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()

        val manager = NotificationManagerCompat.from(this)
        if (manager.areNotificationsEnabled()) {
            @Suppress("MissingPermission") // checked by areNotificationsEnabled()
            manager.notify(tag, NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val EXTRA_NOTIFICATION_ID = "notificationId"
        private const val NOTIFICATION_ID = 1 // with a per-order tag, a new status replaces the old one
    }
}
```

There is **no** `onNewToken` here: it is deprecated, and in FID mode `onRegistered` replaces it ([services/05 § 4.2](../services/05_cloud_messaging_fcm.md#42-fid-mode-new)). The service calls the repository directly to keep it short. [services/05 § 16](../services/05_cloud_messaging_fcm.md#16-how-it-fits-our-architecture) puts a `SyncPushAddressUseCase` between them; add it if more logic appears.

**Why `appScope` and not `GlobalScope`:** `onRegistered` returns immediately; the write must outlive it, but still be cancellable and testable. Add the scope once:

```kotlin
// core/di/CoroutineScopeModule.kt
@Qualifier @Retention(AnnotationRetention.BINARY) annotation class ApplicationScope

@Module @InstallIn(SingletonComponent::class)
object CoroutineScopeModule {
    @Provides @Singleton @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
```

In the auth feature's `DeviceRepository`, replace the `TODO(push)` line with:

```kotlin
/**
 * Saves this install's push address in its device doc (field fcmToken).
 * In FID mode (§ 1.1) [token] is the installation ID given by onRegistered.
 */
suspend fun updatePushToken(uid: String, token: String): EmptyResult
```

In `DeviceRemoteDataSource` (auth doc 02, Step 9.5), add `FirebaseMessaging` to the constructor (provided by `FirebaseModule`, [13 § 2](13_android_integration.md#2-firebasemodule-replace-the-auth-guides-version)) and three methods:

```kotlin
class DeviceRemoteDataSource @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val installations: FirebaseInstallations,
    private val messaging: FirebaseMessaging,
) {
    // … installationId(), upsert(), delete() as before …

    /** Merge: writes only these two keys, so the device info from upsert() stays. */
    suspend fun updatePushToken(uid: String, installationId: String, token: String) {
        guardException {
            deviceDocument(uid, installationId)
                .set(mapOf("fcmToken" to token, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
                .await()
        }
    }

    /** FID mode: registers this install with FCM. The address also arrives in onRegistered. */
    suspend fun registerForPush() {
        guardException { messaging.register().await() }
    }

    /** FID mode: this install stops receiving messages. The FID itself stays the same. */
    suspend fun unregisterFromPush() {
        guardException { messaging.unregister().await() }
    }
}
```

(new imports: `com.google.firebase.messaging.FirebaseMessaging`)

In `DeviceRepositoryImpl` (auth doc 02, Step 9.6):

```kotlin
override suspend fun registerCurrentDevice(uid: String, languageCode: String): EmptyResult =
    failureMapper.guardFailure {
        val installationId = remote.installationId()
        remote.upsert(
            uid = uid,
            installationId = installationId,
            info = deviceInfoProvider.current(),
            languageCode = languageCode,
        )
        try {
            remote.registerForPush()
            // In FID mode, the push address is the installation ID itself.
            remote.updatePushToken(uid, installationId, token = installationId)
        } catch (ignored: AppException) {
            // Best effort: offline, or no Google Play services (Huawei). Sign-in must not fail
            // because of push. The next start registers again and onRegistered saves the address.
        }
    }

override suspend fun unregisterCurrentDevice(uid: String): EmptyResult =
    failureMapper.guardFailure {
        // 1. The real protection: no device doc = no more pushes for this user on this phone.
        remote.delete(uid, remote.installationId())
        // 2. Extra safety, best effort. If it fails (offline), the deleted doc is enough.
        try {
            remote.unregisterFromPush()
        } catch (ignored: AppException) {
        }
    }

override suspend fun updatePushToken(uid: String, token: String): EmptyResult =
    failureMapper.guardFailure {
        remote.updatePushToken(uid, remote.installationId(), token)
    }
```

(new import: `com.example.dukkanapp.core.error.AppException`)

| Code | Why |
|---|---|
| `catch (ignored: AppException)` | `guardException` turns every Firebase error into an `AppException`. We catch only that type, so a `CancellationException` still goes up |
| `register()` at every sign-in | After a sign-out, `unregister()` stopped this install. The next person who signs in on the same phone must be registered again |
| `remote.installationId()` as the doc id in `updatePushToken` | Today it equals `token`. If the FID ever rotates, both give the new value: the address goes to a new doc (it gets the device fields at the next `registerCurrentDevice`). The old doc's address then fails with `UNREGISTERED`, and the server deletes it (or `cleanupDevices` does) |
| `unregisterCurrentDevice` is called **before** `auth.signOut()` | After sign-out, the rules refuse the delete ([services/05 § 13.2](../services/05_cloud_messaging_fcm.md#132-sign-out-and-the-shared-phone)) |

Registration never shows a toast: it runs in the background. A failure is normal on a phone without Play services ([services/05 § 14](../services/05_cloud_messaging_fcm.md#14-phones-without-google-play-services)).

---

## 8. Permission flow (12.1 → 12.2)

**When:** right after the first order is placed (09.3), and from Settings (11.3) if a toggle is turned on while permission is denied. Never at first launch.

**State:** a small `NotificationPermissionViewModel` (MVI) with:

| Intent | Effect |
|---|---|
| `TurnOnClicked` (12.1 "Turn on notifications") | `RequestSystemPermission` → launcher shows 12.2 |
| `NotNowClicked` | save `NOTIF_PROMPT_DISMISSED_AT` in DataStore; don't ask again for 7 days |
| `PermissionResult(granted)` | if denied twice → next time open app settings instead |

Screen side:

```kotlin
val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    onIntent(NotificationPromptIntent.PermissionResult(granted))
}

AppCollectEffect(viewModel.effect) { effect ->
    when (effect) {
        NotificationPromptEffect.RequestSystemPermission ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                onIntent(NotificationPromptIntent.PermissionResult(granted = true)) // no runtime permission before 13
            }
        NotificationPromptEffect.OpenAppSettings -> context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        )
        NotificationPromptEffect.Close -> onClose()
    }
}
```

The pre-prompt copy promises what we really do: "Order status in real time · Price drops on saved items · Flash deals — max 3 a week". The `pushQuota` doc enforces that promise.

---

## 9. Deep links

`MainActivity` passes `intent.data` to the NavHost. When the activity already exists, it also handles `onNewIntent` with `navController.handleDeepLink(intent)` ([services/05 § 12](../services/05_cloud_messaging_fcm.md#12-opening-a-screen-from-a-notification)). With type-safe navigation, add `deepLinks` to destinations:

```kotlin
// navigation/AppRoute.kt
@Serializable
data class OrderTracking(val orderId: String) : AppRoute

// navigation/AppNavHost.kt
composable<AppRoute.OrderTracking>(
    deepLinks = listOf(
        navDeepLink { uriPattern = "dukkan://orders/{orderId}/track" },
    ),
) { backStackEntry ->
    val route: AppRoute.OrderTracking = backStackEntry.toRoute()
    /* … OrderTrackingScreen(orderId = route.orderId) … */
}
```

**Why `uriPattern` and not `navDeepLink<AppRoute.OrderTracking>(basePath = …)`:** the type-safe form adds the route's arguments **after** `basePath` by itself (`…/{orderId}`), so a `basePath` that already contains `{orderId}/track` gives a wrong pattern. With `uriPattern` you write the full pattern; `{orderId}` must have the same name as the route property.

Customer deep links used by the catalog in § 3:

| Link | Screen |
|---|---|
| `dukkan://orders/{id}` | 10.2 (or 10.6 / 10.7 when `status` is cancelled / failed) |
| `dukkan://orders/{id}/track` | 10.3 |
| `dukkan://orders/{id}/rate` | 10.4 |
| `dukkan://products/{id}`, `dukkan://collections/{id}` | 06.1, 07.2 |
| `dukkan://coupons` | 07.3 My coupons |
| `dukkan://wallet` | 11.6 Payment methods (wallet history) |
| `dukkan://invite` | 11.8 Invite friends |
| `dukkan://offers` | 07.1 |

If the user is signed out, the start-destination logic (auth guide § 13) runs first; keep the pending deep link in `AppStartViewModel` and open it after Home.

Tapping also marks the inbox entry read: `EXTRA_NOTIFICATION_ID` → `markRead`.

---

## 10. Topics (only for broadcast)

| Topic | Who subscribes | Use |
|---|---|---|
| `all_customers_{lang}` | every customer install, by app language | app-wide announcements, e.g. service outage. Not for deals (quota can't be enforced per user on topics) |
| `couriers_{zoneId}` | team app couriers, by zone | "Demand ×1.5 near you" nudges |

---

## Check

- [ ] Channels exist on Android 8+ (Settings → Apps → Dukkan → Notifications shows 3 categories).
- [ ] The manifest has `firebase_messaging_installation_id_enabled` = `true`, and `onRegistered` is called (log it in debug builds).
- [ ] `fcmToken` appears on the device doc after sign-in, equals the doc id (the FID), and changes after reinstall.
- [ ] The functions send with `fid:` (no `token:` left), and the code no longer uses `FirebaseMessaging.token`, `onNewToken` or `deleteToken`.
- [ ] Sign out → the device doc is gone and no more pushes arrive. Sign in again → `fcmToken` is back.
- [ ] A send that fails with `messaging/invalid-argument` is logged and does **not** delete the device doc.
- [ ] A courier offer sent to a phone that is offline for more than 30 s never arrives; a flash deal sent while offline arrives when the phone is back.
- [ ] Send a test data message from the emulator / console: notification appears in background **and** foreground.
- [ ] Tapping opens the right screen and marks the inbox entry read.
- [ ] Android 13: pre-prompt → system dialog → "Don't allow" twice → next time opens app settings.
- [ ] A 4th flash-deal push in the same week is not sent.
