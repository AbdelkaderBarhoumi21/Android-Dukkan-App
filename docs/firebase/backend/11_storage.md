# 11: Cloud Storage

Avatars (11.2 "Change photo"), product and catalog images, address voice notes (03.3), packing photos (F02.1), door photos (C02.4), problem-report photos (C03.3). In the team app, photos taken offline wait in the outbox and are uploaded before their callable is replayed (13 § 7b).

---

## Why

- **Files go to Storage, the path goes to Firestore.** Firestore documents are limited to 1 MiB and are re-downloaded by every listener. A photo is stored once in Storage; Firestore keeps only its path (`photoUrl`, `packingPhotoPath`, …).
- **Store paths, not download URLs, for private files.** A download URL with a token works forever for anyone who has it. Private files (voice notes, door photos) are stored by path and read through the SDK, which checks `storage.rules`.
- **Non-private files store the download URL.** Avatars and catalog images are not secret, and Coil can load a URL directly with caching. (The catalog rule asks for sign-in, but a download URL works for anyone who has it: fine for product photos, see § 1.)
- **Compress on the phone.** A 12 MP photo is 4–6 MB. We upload a 1600 px JPEG at 80% quality (≈ 300 KB). This keeps courier uploads fast on mobile data and keeps rules limits realistic.

> **Plan:** since **3 February 2026**, Cloud Storage needs the **Blaze** plan, also for old buckets. On Spark every call fails, often with an error that looks like a rules problem ([services/06 § 3](../services/06_cloud_storage.md#3-plans-and-buckets-today)). Until the upgrade, use the Storage emulator.

---

## In simple words: where photos and files go

Read this first. The sections after it give the full detail.

**In one sentence:** this doc explains where Dukkan keeps big files (photos, voice notes), how the phone shrinks and uploads them, and why Firestore keeps only a small pointer to each file, not the file itself.

**Everyday comparison: a warehouse.**

- **Cloud Storage** is the warehouse. The big boxes (photos, voice notes) go there.
- **Firestore** is the stock list in the office. It doesn't hold the box, only its shelf number (the **path**).
- Before you send a box, you make it smaller (**compress** it), so the truck (mobile data) is fast.
- A guard at the door (**`storage.rules`**) checks who may put a box in or take one out.
- Private boxes are found by shelf number, through the guard. Public boxes (avatars, product photos) get a key that anyone can use (a **download URL**).

**The flow** (Sami's door photo):

```text
Sami (courier) takes the door photo at Amira's door (C02.4)
        ↓
compressToFile(): JPEG, 1600 px, 80% quality (about 300 KB), saved in filesDir/outbox
        ↓
An outbox row is saved: localFilePath + storagePath (orders/{orderId}/door/{timestamp}.jpg)
        ↓
OutboxWorker (when the phone is online): putFile() uploads the file to Cloud Storage
        ↓
completeDelivery is called with the PATH (not a URL) → Firestore: orders/{id}.doorPhotoPath
        ↓
The local file is deleted
        ↓
A manager opens the order: path → ref.downloadUrl (or a signed URL) → Coil shows the photo
```

**The steps:**

1. Sami hands over Amira's order and takes a door photo. It is proof of delivery. The camera's photo is 4–6 MB.
2. `imageCompressor.compressToFile(uri, "$requestId.jpg")` shrinks it to about 300 KB and writes it to `filesDir/outbox`. Not to `cacheDir`: Android can delete cache files when space is low.
3. The app saves an outbox row with `localFilePath` (the file) and `storagePath` (`orders/{orderId}/door/{timestamp}.jpg`). The path is chosen once, here, so a retry writes the same file.
4. If Sami has no network, the row just waits. The file is still there even if the app is killed and opened again.
5. When the phone is online, `OutboxWorker` uploads the file with `putFile(Uri.fromFile(file))`. The `.jpg` name gives the type `image/jpeg`, which the rules need.
6. Then the worker calls `completeDelivery` with the **path**. The door photo is private, so Firestore keeps the path (`orders/{id}.doorPhotoPath`), never a download URL. The local file is deleted.
7. A manager opens the order. The app turns the path into a URL only at view time (`ref.downloadUrl`, or a signed URL valid for 15 minutes from a function), and Coil shows the photo. Amira, as a customer, cannot read `orders/*/door/*`.
8. If something goes wrong, the error becomes an `AppException.CloudStorage` case. Example: the rules refuse → `CloudStorage.NotAuthorized` → "You don't have permission to do this."

The simpler case is Amira's avatar (11.2): compress → `putBytes` → save the download URL in `users/{uid}.photoUrl` → delete the old file.

**Key words:**

| Word | Simple meaning |
|---|---|
| Cloud Storage | Firebase's place for big files (the warehouse) |
| Path | The file's address in the bucket, like `orders/{orderId}/door/{timestamp}.jpg`. Used for private files |
| Download URL | A link that works for anyone who has it. Used only for non-private files (avatars, catalog images) |
| `storage.rules` | The rules that decide who can upload or read each path |
| `putBytes` / `putFile` | Two ways to upload: bytes in memory (avatar), or a file on disk that the outbox can upload later (team photos) |
| Outbox | The team app's waiting list of actions and photos that sync when the network is back |
| `AppException.CloudStorage` | Our error group for Cloud Storage. Not `AppException.Storage`, which is for local DataStore errors |

**What to remember:**

- The file goes to Storage. Firestore keeps only the path (or the URL). A Firestore doc is limited to 1 MiB.
- Private files: save the path. Non-private files: save the download URL.
- Always compress on the phone first (≈ 300 KB instead of 4–6 MB).
- Team photos use `putFile` from `filesDir/outbox`, so they are not lost offline or after a restart.
- Cloud Storage needs the **Blaze** plan. On Spark, errors look like rules problems: use the emulator until the upgrade.

The details are in § 1 (paths), § 2 (upload), § 3 (errors) and § 4 (images in the UI).

---

## 1. Paths

| Path | Who writes | Who reads | Max | Type | Stored in Firestore as |
|---|---|---|---|---|---|
| `users/{uid}/avatar/{timestamp}.jpg` | the user | everyone | 2 MB | jpeg/png/webp | `users/{uid}.photoUrl` (download URL) |
| `users/{uid}/voice/{addressId}.m4a` | the user | the user (+ functions give the picker/courier a short signed URL) | 1 MB (≈ 60 s) | audio/mp4 | `addresses/{id}.voiceNotePath` (path), copied into `orders/{id}.delivery.voiceNotePath` |
| `catalog/products/{productId}/{n}.webp` | admin (Admin SDK) | signed-in users | – | webp | `products/{id}.images[]` (URLs) |
| `catalog/brands/{brandId}/logo.webp`, `cover.webp` | admin | signed-in users | – | webp | `brands/{id}.logoUrl`, `coverUrl` |
| `catalog/categories/{categoryId}.webp` | admin | signed-in users | – | webp | `categories/{id}.imageUrl` |
| `catalog/banners/{bannerId}.webp` | admin | signed-in users | – | webp | `banners/{id}.imageUrl` |
| `orders/{orderId}/packing/{timestamp}.jpg` | picker | pickers, managers, admins | 3 MB | jpeg | `orders/{id}.packingPhotoPath` (path) |
| `orders/{orderId}/door/{timestamp}.jpg` | courier | couriers, managers, admins | 3 MB | jpeg | `orders/{id}.doorPhotoPath` (path) |
| `orders/{orderId}/issues/{issueId}.jpg` | courier / picker | couriers, pickers, managers, admins | 3 MB | jpeg | `orders/{id}/issues/{issueId}.photoPath` (C03.3 "Package damaged") |

"Who reads" is what `storage.rules` allow for SDK reads ([07 § 2](07_security_rules.md#2-firebasestoragerules)). **Catalog images need sign-in**, like the catalog in Firestore (07 § 1: browsing requires an account, there is no guest mode). The stored download URL still works without sign-in ([services/06 § 7.1](../services/06_cloud_storage.md#71-downloadurl)). That's acceptable for product photos. If you ever want a guest catalog, change the rule in 07 first.

**Why a timestamp in avatar file names:** a new file name busts image caches. Overwriting `avatar.jpg` would keep showing the old photo from Coil's cache. The old file is deleted after the new one is saved.

Rules: [07 § 2](07_security_rules.md#2-firebasestoragerules).

---

## 2. Upload code (Android)

`core/storage/ImageCompressor.kt`, shrink before upload:

```kotlin
package com.example.dukkanapp.core.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import dagger.hilt.android.qualifiers.ApplicationContext

class ImageCompressor @Inject constructor(@ApplicationContext private val context: Context) {

    /** Decodes [uri], scales the long edge to [maxSide] px, and encodes JPEG at [quality]. Runs off the main thread. */
    suspend fun compress(uri: Uri, maxSide: Int = 1600, quality: Int = 80): ByteArray = withContext(Dispatchers.IO) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val (w, h) = info.size.width to info.size.height
            val scale = maxSide.toFloat() / maxOf(w, h)
            if (scale < 1f) decoder.setTargetSize((w * scale).toInt(), (h * scale).toInt())
        }
        ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            out.toByteArray()
        }
    }

    /** Team app: compresses [uri] into filesDir/outbox/[fileName], so a later putFile can read it, even after a restart. */
    suspend fun compressToFile(uri: Uri, fileName: String): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "outbox").apply { mkdirs() }
        File(dir, fileName).apply { writeBytes(compress(uri)) }
    }
}
```

> `ImageDecoder` needs API 28. Our `minSdk` is 24: on 24–27 fall back to `BitmapFactory.decodeStream` with `inSampleSize`. This is the one place in the app where we choose a dispatcher: decoding is CPU and disk work, and Firebase calls themselves are already non-blocking.

`features/account/data/datasource/AvatarRemoteDataSource.kt`:

```kotlin
class AvatarRemoteDataSource @Inject constructor(
    private val storage: FirebaseStorage,
) {
    /** Uploads the avatar and returns its public download URL. */
    suspend fun upload(uid: String, jpeg: ByteArray): String = guardException {
        val ref = storage.reference.child("users/$uid/avatar/${System.currentTimeMillis()}.jpg")
        val metadata = storageMetadata { contentType = "image/jpeg" }
        ref.putBytes(jpeg, metadata).await()
        ref.downloadUrl.await().toString()
    }

    /** Best effort: deleting the previous avatar never fails the profile update. */
    suspend fun deleteByUrl(url: String) {
        runCatching { storage.getReferenceFromUrl(url).delete().await() }
    }
}
```

**Edit profile flow (11.2):** compress → upload → `users/{uid}.photoUrl = url` (Firestore) → delete old file. If the Firestore write fails, delete the new file so nothing is orphaned.

**Two upload methods, one rule** ([services/06 § 6](../services/06_cloud_storage.md#6-uploads)): `putBytes` takes a `ByteArray` in memory; `putFile` takes a `Uri` to a file on disk. Only `putFile` can resume an upload after the app is killed.

| Upload | Method | Why |
|---|---|---|
| Customer avatar (11.2) | `putBytes(jpeg, metadata)` with the compressed bytes | Small file, the user waits on the screen. If the app dies, the user taps "Save" again |
| Team photos: packing (F02.1), door (C02.4), issue (C03.3) | `putFile` of a compressed **file** | These must not be lost: they are uploaded later by the outbox, maybe after a restart or offline |

Team photo flow:

1. `imageCompressor.compressToFile(uri, "$requestId.jpg")`. The file goes to `filesDir`, not `cacheDir`: Android can delete cache files when space is low, and a door photo is proof of delivery. Don't keep the picker's `content://` Uri: its permission can be gone after a restart.
2. Save an outbox row with `localFilePath` = that file and `storagePath` = `orders/{orderId}/door/{timestamp}.jpg`. Choose the path **once**, here, so a retry writes the same file.
3. `OutboxWorker` ([13 § 7b](13_android_integration.md#7b-team-app-outbox-offline-callables-s023)) uploads with `putFile(Uri.fromFile(file))`. The `.jpg` extension gives `image/jpeg`, which the rule needs. For a progress ring, read `addOnProgressListener` and call the worker's `setProgress` ([services/06 § 6.3](../services/06_cloud_storage.md#63-uploadtask-progress-pause-resume-cancel)).
4. Then it calls `markPacked` / `completeDelivery` / `reportIssue` with the **path** (not a URL), and deletes the local file.

To continue a half-done upload after the process dies, also save `snapshot.uploadSessionUri` and pass it to `putFile(uri, metadata, sessionUri)` on retry ([services/06 § 6.6](../services/06_cloud_storage.md#66-resumable-sessions-and-process-death)). Without it, the worker simply uploads the whole file again (≈ 300 KB).

---

## 3. Map `StorageException`

This is the mapping proposed in [services/06 § 14.3](../services/06_cloud_storage.md#143-where-the-mapping-would-go-proposal). When each code happens is in [services/06 § 14.1](../services/06_cloud_storage.md#141-the-codes-when-they-happen-and-a-proposed-mapping). Three things to know first:

- `StorageException.errorCode` is an **`Int`** constant (`StorageException.ERROR_NOT_AUTHORIZED` = `-13021`), not a name like Auth's `"ERROR_…"` strings.
- `AppException.Storage` **already exists** and means **local** disk errors (DataStore). Cloud Storage errors get their **own** group, `AppException.CloudStorage`, so the two never mix. We also don't reuse `Firestore.*` cases.
- Today there is no Storage branch: every `StorageException` becomes `Unexpected` → "Something went wrong", reported.

**1. `AppException.kt`**, add inside `AppException`:

```kotlin
    // ── Cloud Storage (files in the bucket). Not `Storage`: that is local DataStore ──
    sealed class CloudStorage(cause: Throwable?) : AppException(cause) {
        class Unknown(cause: Throwable? = null) : CloudStorage(cause)           // ERROR_UNKNOWN
        class ObjectNotFound(cause: Throwable? = null) : CloudStorage(cause)    // ERROR_OBJECT_NOT_FOUND
        class BucketNotFound(cause: Throwable? = null) : CloudStorage(cause)    // ERROR_BUCKET_NOT_FOUND
        class ProjectNotFound(cause: Throwable? = null) : CloudStorage(cause)   // ERROR_PROJECT_NOT_FOUND
        class QuotaExceeded(cause: Throwable? = null) : CloudStorage(cause)     // ERROR_QUOTA_EXCEEDED
        class NotAuthenticated(cause: Throwable? = null) : CloudStorage(cause)  // ERROR_NOT_AUTHENTICATED
        class NotAuthorized(cause: Throwable? = null) : CloudStorage(cause)     // ERROR_NOT_AUTHORIZED
        class InvalidChecksum(cause: Throwable? = null) : CloudStorage(cause)   // ERROR_INVALID_CHECKSUM
    }
```

**2. `AppFirebaseExceptionMapper.kt`**, add a branch in `map()` **before** `else`, and a new function:

```kotlin
        is StorageException -> mapStorage(throwable)
```

```kotlin
    /** errorCode is a plain Int, so the compiler can't check that all codes are covered: keep the `else`. */
    private fun mapStorage(e: StorageException): AppException = when (e.errorCode) {
        StorageException.ERROR_UNKNOWN ->
            if (e.isRecoverableException) AppException.Network.Timeout(e) else AppException.CloudStorage.Unknown(e)
        StorageException.ERROR_OBJECT_NOT_FOUND -> AppException.CloudStorage.ObjectNotFound(e)
        StorageException.ERROR_BUCKET_NOT_FOUND -> AppException.CloudStorage.BucketNotFound(e)
        StorageException.ERROR_PROJECT_NOT_FOUND -> AppException.CloudStorage.ProjectNotFound(e)
        StorageException.ERROR_QUOTA_EXCEEDED -> AppException.CloudStorage.QuotaExceeded(e)
        StorageException.ERROR_NOT_AUTHENTICATED -> AppException.CloudStorage.NotAuthenticated(e)
        StorageException.ERROR_NOT_AUTHORIZED -> AppException.CloudStorage.NotAuthorized(e)
        StorageException.ERROR_RETRY_LIMIT_EXCEEDED -> AppException.Network.NoConnection(e)
        StorageException.ERROR_INVALID_CHECKSUM -> AppException.CloudStorage.InvalidChecksum(e)
        StorageException.ERROR_CANCELED -> AppException.Unexpected(e) // see "ERROR_CANCELED" below
        else -> AppException.Unexpected(e)
    }
```

(import `com.google.firebase.storage.StorageException`)

**3. `DefaultFailureMapper`** (`AppFailureMapper.kt`), one line per new case. No `else` there:

```kotlin
        // Cloud Storage
        is AppException.CloudStorage.ObjectNotFound -> AppFailure.Data.NotFound
        is AppException.CloudStorage.NotAuthorized -> AppFailure.Data.PermissionDenied
        is AppException.CloudStorage.NotAuthenticated -> AppFailure.Auth.SessionExpired
        is AppException.CloudStorage.QuotaExceeded -> AppFailure.Network.RateLimited
        is AppException.CloudStorage.Unknown,
        is AppException.CloudStorage.BucketNotFound,
        is AppException.CloudStorage.ProjectNotFound,
        is AppException.CloudStorage.InvalidChecksum -> AppFailure.Unknown   // reported: config or our bug
```

The result, in one table:

| `StorageException` code (value) | `AppException` | `AppFailure` | Reported? |
|---|---|---|---|
| `ERROR_UNKNOWN` (-13000) | `CloudStorage.Unknown`, or `Network.Timeout` if `isRecoverableException` | `Unknown` / `Network.ServiceUnavailable` | Yes when `Unknown` |
| `ERROR_OBJECT_NOT_FOUND` (-13010) | `CloudStorage.ObjectNotFound` | `Data.NotFound` | No |
| `ERROR_BUCKET_NOT_FOUND` (-13011) | `CloudStorage.BucketNotFound` | `Unknown` | Yes (config bug) |
| `ERROR_PROJECT_NOT_FOUND` (-13012) | `CloudStorage.ProjectNotFound` | `Unknown` | Yes (config bug) |
| `ERROR_QUOTA_EXCEEDED` (-13013) | `CloudStorage.QuotaExceeded` | `Network.RateLimited` | No |
| `ERROR_NOT_AUTHENTICATED` (-13020) | `CloudStorage.NotAuthenticated` | `Auth.SessionExpired` | No |
| `ERROR_NOT_AUTHORIZED` (-13021) | `CloudStorage.NotAuthorized` | `Data.PermissionDenied` | No |
| `ERROR_RETRY_LIMIT_EXCEEDED` (-13030) | `Network.NoConnection` (reused) | `Network.NoConnection` | No |
| `ERROR_INVALID_CHECKSUM` (-13031) | `CloudStorage.InvalidChecksum` | `Unknown` | Yes (usually our bug) |
| `ERROR_CANCELED` (-13040) | `Unexpected` | `Unknown` | Yes (should never happen, see below) |

**`ERROR_CANCELED`: don't rethrow it as `CancellationException`.** If the coroutine is still alive, a `CancellationException` ends it silently, and the ViewModel can stay in "loading" forever with no error shown. Instead, cancel an upload **only** by cancelling its coroutine: wrap the wait in `awaitCancellable()`, which calls `task.cancel()` when the coroutine is cancelled ([services/06 § 6.4](../services/06_cloud_storage.md#64-await-and-cancellation)). The `CancellationException` the caller sees is then the coroutine's own. `ERROR_CANCELED` only appears if something unexpected cancels a task, so `Unexpected` (reported) is right ([services/06 § 14.2](../services/06_cloud_storage.md#142-error_canceled-what-to-do-with-it)).

**Debugging tip:** on a Spark project (no Blaze), calls fail with `ERROR_NOT_AUTHORIZED` or `ERROR_UNKNOWN` (HTTP 402/403), which looks like a rules bug. Log `e.httpResultCode` and the path while developing.

Errors from **local** file work (reading the picker `Uri`, compressing, writing to `filesDir`) are not `StorageException`s. Run that code inside `guardLocalException`, so an `IOException` becomes `AppException.Storage.Io` ("storage unavailable"), not "No internet".

---

## 4. Images in the UI

Load with **Coil 3** (`io.coil-kt.coil3:coil-compose` + `coil-network-okhttp`). For private paths (door photo shown to a manager), resolve `ref.downloadUrl` at view time, or let a function return a signed URL valid for 15 minutes.

Catalog images are produced by the admin pipeline in **WebP**, at widths 400 (cards) and 1080 (details): `…/1_400.webp`, `…/1_1080.webp`. Cards load the small one. This is the biggest data saver in the app.

---

## Check

- [ ] Uploading a 10 MB photo results in < 500 KB in Storage.
- [ ] A customer cannot upload into another user's folder (rules test).
- [ ] A customer cannot read `orders/*/door/*`.
- [ ] Changing the avatar shows the new photo immediately (new file name) and deletes the old one.
- [ ] A signed-out request cannot read `catalog/*` through the SDK (rules test).
- [ ] A door photo taken offline is uploaded by the outbox after the app is killed and reopened (file in `filesDir`, `putFile`).
- [ ] A rules refusal shows "You don't have permission to do this." (`CloudStorage.NotAuthorized`), not "Something went wrong".
- [ ] The project is on Blaze before testing against the real bucket (or the emulator is on).
