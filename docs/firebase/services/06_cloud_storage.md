# 06: Cloud Storage

**You write no project code in this doc.** You learn what Cloud Storage for Firebase really is (files in a Google Cloud Storage **bucket**), what the plan rules are **today**, how the Android SDK points at files, uploads them with progress, downloads them, lists and deletes them, how **Storage security rules** decide who may do what, what it **costs**, and **every `StorageException` code** with a proposed place in our error pipeline.

What Dukkan stores and where (paths, size limits, the avatar flow, the compressor, Coil) is in [backend 11](../backend/11_storage.md), and the rules file is in [backend 07 § 2](../backend/07_security_rules.md#2-firebasestoragerules). This doc explains the product and links there instead of repeating it.

Snippets use the BoM 34 style (no `-ktx` modules):

```kotlin
import com.google.firebase.Firebase
import com.google.firebase.storage.storage            // Firebase.storage
import com.google.firebase.storage.storageMetadata    // storageMetadata { }
import kotlinx.coroutines.tasks.await
```

Gradle (BoM style, no version):

```kotlin
implementation(platform(libs.firebase.boom))
implementation("com.google.firebase:firebase-storage")   // add it to libs.versions.toml as firebase-storage
```

> **Our versions.** BoM `34.19.0` contains `firebase-storage` **22.0.2**.

---

## Why

- Photos, voice notes and product images don't belong in Firestore (1 MiB per document, re-downloaded by every listener). Storage is made for files. You need to know how the two work **together**.
- Since **February 2026**, Cloud Storage needs the **Blaze** plan. Our project is on Spark. If you don't know this, your first upload fails with an error that looks like a permission problem.
- An upload can take 30 seconds on mobile data, can be paused by the network, and can be killed with the app. You need progress, cancel, and a plan for process death.
- A **download URL** skips the security rules. Store the wrong thing in Firestore and a private photo becomes public forever.

---

## Start here: the simple version

Read this first. The sections after it give the full detail.

### A. The warehouse and the label

> **Real-life picture:** Firestore is the **shop's register book**: small lines of text, fast to search. Storage is the **warehouse** next door: big boxes (photos, audio). You don't glue a box into the register book. You put the box in the warehouse and write **its shelf number** in the book.

```
 Firestore                                   Cloud Storage (bucket)
 users/u123                                  dukkan-app-cc6ef.firebasestorage.app
   name: "Amira"                               users/u123/avatar/1733311000.jpg   (the file, 280 KB)
   photoUrl: "https://firebasestorage…" ─────►
 orders/8Fq2
   doorPhotoPath: "orders/8Fq2/door/17….jpg" ─► orders/8Fq2/door/1733311500.jpg   (private file)
```

### B. Storage vs Firestore

| | **Firestore** | **Cloud Storage** |
|---|---|---|
| Stores | Small structured data (fields) | Files (bytes): images, audio, PDFs |
| Size | 1 MiB per document | Up to 5 TB per file (Cloud Storage limit) |
| Query | Yes (where, orderBy) | **No**. Only "list a folder" |
| Real-time listeners | Yes | **No** |
| Offline cache on the phone | Yes, automatic | **No** (§ 13) |
| Who may access | Firestore rules | **Storage rules** (a separate file) |
| Billed by | Reads, writes, deletes | GB stored, GB downloaded, operations |

**Rule:** the file goes to Storage, its **path** (or download URL) goes to Firestore.

### C. Local or server?

| | **Local (on the phone)** | **Server** |
|---|---|---|
| Examples | `storage.reference`, `ref.child("…")`, `ref.path`, `ref.name`, `ref.parent` | `putFile`, `putBytes`, `downloadUrl`, `getBytes`, `delete`, `listAll`, `metadata` |
| Needs internet | No | **Yes** |
| Can fail | Only for a bad path (`IllegalArgumentException`) | **Yes**: `StorageException` |
| Needs `await()` | No | **Yes** |

### D. The main objects

| Object | Simple meaning |
|---|---|
| `FirebaseStorage` | The **one door** to one bucket. One per app (per bucket) |
| `StorageReference` | A **shelf label**: "this path in this bucket". Making one does nothing on the network |
| `UploadTask` | An upload **in progress**: you can watch it, pause it, cancel it |
| `StorageMetadata` | The **sticker on the box**: content type, size, cache rules, your own key/values |
| `StorageException` | What every failure throws. Has an `errorCode` (an `Int`) |

### E. The plan, in one line

**Today Cloud Storage needs Blaze**, even for the default bucket. Blaze still has free usage, but only for buckets in three US regions (§ 3).

### How it works, step by step: Sami's delivery photo

```text
Sami (courier) takes a photo at Amira's door: 4–6 MB
   ↓
the app shrinks it on the phone: 1600 px, JPEG 80% → about 300 KB (a file in the cache)
   ↓
ref = storage.reference.child("orders/8Fq2/door/1733311500.jpg")     a label only, no network
   ↓
ref.putFile(uri, storageMetadata { contentType = "image/jpeg" })  → UploadTask
   ↓  progress events: 10%… 60%… 100%   (the screen shows a progress ring)
Storage server: Storage rules check the user, the size, the type → file saved
   ↓
Firestore: orders/8Fq2.doorPhotoPath = "orders/8Fq2/door/1733311500.jpg"    the PATH, not a URL
   ↓
Amira opens her order: path → ref.downloadUrl (rules checked now) → Coil AsyncImage shows it
```

1. Sami delivers Amira's order and takes a photo of the door. A phone photo is 4–6 MB.
2. The app makes it smaller **on the phone** (about 300 KB) and saves it as a file. This is CPU work, so it runs off the main thread (§ 11).
3. The app makes a **reference**: a label with the path `orders/8Fq2/door/<time>.jpg`. A new name for each upload. No network yet.
4. `putFile` starts the upload and returns an `UploadTask` at once. The SDK sends the file in chunks, on its own threads, and retries on a bad network.
5. The task sends **progress** events, so Sami sees a progress ring. `await()` waits for the end.
6. On the server, the **Storage rules** check the request: who is uploading, how big the file is, what type it is. Yes: the file is saved in the bucket. No: a `StorageException`.
7. The app writes the file's **path** in the order document in Firestore. A door photo is private, so we save the path, not a download URL (§ 2.1).
8. When Amira opens the order, the app turns the path into a URL with `downloadUrl` (the rules are checked at that moment). **Coil** downloads the image, caches it, and shows it (§ 7.3).

### F. What to remember

1. Files in Storage, paths in Firestore.
2. A reference is just a name. Nothing happens until you upload, download, list or delete.
3. Storage is **not** cached offline like Firestore.
4. A download URL works for **anyone who has it**, rules or not.
5. Storage has its **own** rules file.

---

## 1. What Cloud Storage for Firebase is

Cloud Storage for Firebase is a **Firebase SDK + security rules** on top of **Google Cloud Storage** (GCS). The bucket you see in the Firebase console is a normal GCS bucket; you can also see it in the Google Cloud console.

| Word | Meaning |
|---|---|
| **Bucket** | A big container with a globally unique name, in one location. Ours: `dukkan-app-cc6ef.firebasestorage.app` (from `google-services.json` → `storage_bucket`) |
| **Object** | One file, plus its metadata. Identified by its **full name**, e.g. `users/u123/avatar/1733311000.jpg` |
| **"Folders"** | **Don't exist.** The `/` in the name is just a character. The console and `list()` *show* folders by cutting names at `/` (called **prefixes**). A folder "disappears" when its last file is deleted, and you never "create" one |
| `gs://` URL | `gs://dukkan-app-cc6ef.firebasestorage.app/users/u123/avatar/1.jpg`: bucket + path. Used by the SDK and tools, **not** by browsers |
| Download URL | `https://firebasestorage.googleapis.com/v0/b/<bucket>/o/<encoded path>?alt=media&token=<uuid>`: a browser/Coil-friendly link with a secret token (§ 7.1) |

What the SDK adds over plain GCS:

| Feature | Why it matters on a phone |
|---|---|
| Uses the **Firebase Auth** ID token on every request | Rules can say `request.auth.uid == userId` |
| **Resumable uploads** in chunks, with automatic retries | Survives bad networks |
| Pause / resume / cancel, progress events | Progress ring in the UI |
| Security rules evaluated by Firebase | No server of our own between the app and the bucket |

---

## 2. Storage vs Firestore: what goes where

| Data | Where | Why |
|---|---|---|
| Avatar image | Storage `users/{uid}/avatar/{ts}.jpg` | It's a file |
| Avatar link | Firestore `users/{uid}.photoUrl` (download URL) | Public image; Coil loads URLs directly |
| Door photo | Storage `orders/{id}/door/{ts}.jpg` | It's a file |
| Door photo reference | Firestore `orders/{id}.doorPhotoPath` (**path**, not URL) | Private: must stay behind rules |
| Product title, price, stock | Firestore | Queried, filtered, real-time |
| Product images | Storage `catalog/products/{id}/{n}.webp` + URLs in `products/{id}.images[]` | Public, cached by Coil |
| A user's 50 KB of settings | Firestore (or DataStore) | Small, structured |
| A 2 KB thumbnail as Base64 in a document | **Neither is wrong, but don't**: it's re-downloaded by every listener and counts against the 1 MiB | Storage |

### 2.1 Save the path or the download URL?

| Save | Good | Bad | Use for |
|---|---|---|---|
| **Path** (`orders/8Fq2/door/17….jpg`) | Every read goes through **rules**. Works with the emulator and with another bucket | To display it, you need one more call (`downloadUrl`) or a signed URL from a function | **Private** files |
| **Download URL** | One-step display with Coil, cacheable | Bypasses rules forever (until the token is revoked in the console). Contains the bucket name: breaks if you move buckets | **Public** files |

Backend 11 "Why" makes the same choice for Dukkan.

---

## 3. Plans and buckets today

This changed several times between 2024 and 2026. As of **2026-12-04**, from the Firebase FAQ "Storage changes announced September 2024" and the Android "Get started" page:

| Date | Change |
|---|---|
| **September 2024** | New default buckets are named `PROJECT_ID.firebasestorage.app` (before: `PROJECT_ID.appspot.com`) |
| **30 October 2024** | Creating a **new** default bucket requires **Blaze**. New buckets are no longer tied to App Engine, and creating one no longer fixes the location of other default resources |
| **3 February 2026** | **Blaze is required to use Cloud Storage at all**, including old `appspot.com` default buckets. Spark projects **lose read/write access** to all buckets: API calls return **402 or 403**. The data stays in the bucket, but is unreachable until the project upgrades |

What this means for **dukkan-app-cc6ef** (Spark today):

| Question | Answer |
|---|---|
| Can the app upload or download today? | **No.** Every call fails (expect `ERROR_NOT_AUTHORIZED` or `ERROR_UNKNOWN`; § 14 explains why the code may look like a rules problem) |
| Our `google-services.json` already names a bucket (`dukkan-app-cc6ef.firebasestorage.app`) | The **name** is in the config, so `Firebase.storage` works locally. That doesn't mean the bucket is usable on Spark |
| Can I develop Storage code before Blaze? | **Yes, with the emulator** (§ 16). It runs on your computer and doesn't touch the real bucket |
| What do I need for production? | Blaze (a Cloud Billing account linked, Owner role) + a budget alert (backend 01) |

### 3.1 Location and the free tier

| Bucket | Free usage on Blaze |
|---|---|
| New `*.firebasestorage.app` bucket in **`us-central1`, `us-east1` or `us-west1`** | Google Cloud's free tier: **5 GB-months** of storage, **5,000 Class A** and **50,000 Class B** operations per month, **100 GB** outbound transfer per month from North America (combined across those regions; Google may change it with 30 days' notice) |
| New `*.firebasestorage.app` bucket **anywhere else** (e.g. `europe-west1`) | **No free tier.** Normal Google Cloud Storage prices from the first byte |
| Old `*.appspot.com` default bucket (created before Sept 2024) | Keeps the old Firebase limits on Blaze: 5 GB stored, 1 GB downloaded/day, 20,000 uploads/day, 50,000 downloads/day |

> **Decision to make for Dukkan:** backend 01 puts Storage in `europe-west1` (close to Tunisia, same region as Firestore). That's good for speed, but it means **no free tier** for Storage. Small apps pay very little either way (§ 15), but know it before you click. The Firebase pricing page shows slightly different free numbers depending on the language version I opened; check the English page and the Google Cloud Storage pricing page on the day you decide.

---

## 4. The instance: `FirebaseStorage`

```kotlin
val storage: FirebaseStorage = Firebase.storage
```

| Line part | Meaning |
|---|---|
| `Firebase` | The default `FirebaseApp` ([doc 01](01_firebase_core.md) § 4) |
| `.storage` | Extension in `com.google.firebase.storage`. Returns the instance for the **default bucket** (the `storage_bucket` value from `google-services.json`). Same object every time |

A **specific bucket** (for example a second bucket in another region):

```kotlin
val other: FirebaseStorage = Firebase.storage("gs://dukkan-media-eu")
```

One instance exists per **`FirebaseApp` + bucket**. As usual, only `FirebaseModule` creates it (`@Provides @Singleton`), and only data sources receive it. Backend 13 § 2 shows the provider with the emulator switch.

### 4.1 What the instance holds

| Inside | Effect |
|---|---|
| The bucket name | Every reference made from it points into this bucket |
| A link to `FirebaseAuth` | Adds the user's ID token to every request. Rules see it as `request.auth` |
| A link to App Check (if installed) | Adds the App Check token ([doc 04](04_app_check_play_integrity.md)) |
| Retry time limits | How long the SDK keeps retrying before failing with `ERROR_RETRY_LIMIT_EXCEEDED` |
| Thread pools | Uploads, downloads and callbacks run on the SDK's own threads |

### 4.2 Retry times (settings)

| Setting | Default | Covers |
|---|---|---|
| `maxUploadRetryTimeMillis` | **10 minutes** (600,000 ms) | Uploads |
| `maxDownloadRetryTimeMillis` | **10 minutes** | Downloads |
| `maxOperationRetryTimeMillis` | **2 minutes** (120,000 ms) | Everything else: `downloadUrl`, metadata, delete, list |
| `maxChunkUploadRetry` | **1 minute** (60,000 ms) | One chunk of an upload |

So offline, an upload **doesn't fail at once**: it waits and retries for up to 10 minutes. A screen that shows a spinner for 10 minutes is a bad screen. Either lower the limit in the provider (for example 60 s for uploads from a form) or show a "waiting for network" state.

`useEmulator(host, port)` must be called **before the first operation**, like Firestore.

---

## 5. `StorageReference`: pointing at a file (no network)

```kotlin
val root: StorageReference = storage.reference                       // the bucket root
val avatar = root.child("users/u123/avatar/1733311000.jpg")
```

| Property / method | Returns | Example result | Network? |
|---|---|---|---|
| `storage.reference` | `StorageReference` (root) | path `""` | No |
| `storage.getReference("a/b.jpg")` | Reference to that path | `a/b.jpg` | No |
| `ref.child("x/y.jpg")` | Child reference. Leading/trailing `/` removed, `//` collapsed | `users/u123/avatar/x/y.jpg` | No |
| `ref.parent` | `StorageReference?`. `null` at the root | `users/u123/avatar` | No |
| `ref.root` | The bucket root | `""` | No |
| `ref.path` | Full path, **without** the bucket (the docs show it without a leading `/`) | `users/u123/avatar/1733311000.jpg` | No |
| `ref.name` | Last part | `1733311000.jpg` | No |
| `ref.bucket` | Bucket name | `dukkan-app-cc6ef.firebasestorage.app` | No |
| `ref.toString()` | `gs://bucket/path` | — | No |
| `storage.getReferenceFromUrl(url)` | Reference from a `gs://` **or** download URL | — | No. Throws `IllegalArgumentException` if the URL is for another bucket/app |

Making a reference **never** checks that the file exists. A reference to a missing file only fails when you **use** it (`ERROR_OBJECT_NOT_FOUND`).

Path rules to remember: you **can't upload to the root** (`storage.reference.putBytes(...)` fails); the full path must be **1 to 1024 bytes** (UTF-8); no carriage return or line feed; avoid `#`, `[`, `]`, `*`, `?` ("don't work well with other tools"); keep names ASCII and predictable (we use `uid`, ids and timestamps).

---

## 6. Uploads

### 6.1 The three ways to upload

| Method | Input | Memory | Use when |
|---|---|---|---|
| `putBytes(bytes, metadata)` | `ByteArray` | **Whole file in memory** ("not recommended for large files") | Small data you already have in memory: a compressed JPEG (~300 KB) |
| `putFile(uri, metadata)` | `Uri` (`file://` or `content://`) | Streams from disk | Files on disk: camera output, a cached file. **Only `putFile` supports resuming after process death** (§ 6.6). Infers the MIME type from the file extension |
| `putStream(stream, metadata)` | `InputStream` | Streams | Data produced on the fly. The stream **stays open** after the upload: you close it |

All three return an **`UploadTask`** right away. The upload starts at once, on the SDK's threads.

```kotlin
val ref = storage.reference.child("users/$uid/avatar/${System.currentTimeMillis()}.jpg")
val metadata = storageMetadata { contentType = "image/jpeg" }
val snapshot: UploadTask.TaskSnapshot = ref.putBytes(jpeg, metadata).await()
val url: String = ref.downloadUrl.await().toString()
```

| Line | Why |
|---|---|
| `child("…/${System.currentTimeMillis()}.jpg")` | A **new name** for each upload, so image caches never show the old one (backend 11 § 1) |
| `storageMetadata { contentType = "image/jpeg" }` | Tells Storage (and later browsers/Coil) what the bytes are. **Rules** check it (`request.resource.contentType`). Without it, `putBytes` stores `application/octet-stream` and an `isImage()` rule **refuses** the upload |
| `putBytes(…).await()` | Suspends until the whole file is stored. Returns a `TaskSnapshot` (bytes sent, metadata of the stored object) |
| `ref.downloadUrl.await()` | A **second** server call. Returns a `Uri` with a token. Only call it if you need a URL (public files) |

### 6.2 `StorageMetadata`

| Field | Set by | Meaning |
|---|---|---|
| `contentType` | You | MIME type: `image/jpeg`, `image/webp`, `audio/mp4`. Decides how browsers show it, and what rules see |
| `cacheControl` | You | HTTP cache header for downloads, e.g. `"public, max-age=31536000"` for files that never change (our timestamped names). Helps Coil and CDNs cache |
| `contentDisposition`, `contentEncoding`, `contentLanguage` | You | Standard HTTP headers. Rarely needed |
| `setCustomMetadata("orderId", "8Fq2")` | You | Your own string key/values. Rules can read them (`request.resource.metadata.orderId`). Not searchable |
| `sizeBytes`, `md5Hash`, `generation`, `creationTimeMillis`, `updatedTimeMillis`, `bucket`, `path`, `name` | **Server** | Read-only, returned after upload or by `ref.metadata.await()` |

`ref.updateMetadata(storageMetadata { … }).await()` changes metadata **without** re-uploading (rules see it as an `update`).

### 6.3 `UploadTask`: progress, pause, resume, cancel

```kotlin
val task: UploadTask = ref.putFile(uri, metadata)

task.addOnProgressListener { (bytesTransferred, totalByteCount) ->
    val percent = 100.0 * bytesTransferred / totalByteCount
}
task.pause()      // Boolean: true if it could pause
task.resume()     // Boolean
task.cancel()     // Boolean. The task then FAILS with ERROR_CANCELED
```

| Part | Meaning |
|---|---|
| `addOnProgressListener { (sent, total) -> }` | Called many times during the upload. The `(a, b)` destructuring needs `import com.google.firebase.storage.component1` and `component2`. `totalByteCount` can be `-1` before the size is known |
| Listener thread | **Main thread** by default (like every `Task` listener). Pass an `Executor` to change it |
| `pause()` / `resume()` | Stop sending chunks / continue from where it stopped. Useful for "only on Wi-Fi" |
| `cancel()` | Stops for good. **The task fails** with `StorageException` `ERROR_CANCELED`; it is *not* a "cancelled" task in the coroutine sense (§ 14) |
| `addOnPausedListener`, `addOnSuccessListener`, `addOnFailureListener` | Other events. With coroutines, prefer `await()` or a `Flow` |
| `ref.activeUploadTasks` | Uploads to this reference still running in this process (e.g. after a screen rotation) |

### 6.4 `await()` and cancellation

| Situation | What `await()` does |
|---|---|
| Upload succeeds | Returns the `TaskSnapshot` |
| Upload fails | Throws `StorageException` |
| You called `task.cancel()` | Throws `StorageException(ERROR_CANCELED)` (the task has an exception, so `await()` rethrows it) |
| **Your coroutine** is cancelled (user leaves, ViewModel cleared) | `await()` stops waiting. **The upload keeps running** ([doc 01](01_firebase_core.md) § 6.2) |

So to **really** stop an upload when the user taps "Cancel" or leaves, cancel the task yourself when the coroutine is cancelled:

```kotlin
suspend fun UploadTask.awaitCancellable(): UploadTask.TaskSnapshot =
    try { await() } catch (e: CancellationException) { cancel(); throw e }
```

| Line | Why |
|---|---|
| `try { await() }` | Normal wait |
| `catch (e: CancellationException)` | Our coroutine was cancelled while waiting |
| `cancel()` | Stop the real upload, so no half-wanted file lands in the bucket |
| `throw e` | Cancellation must always continue upward ([doc 01](01_firebase_core.md) § 6.4) |

With this, the **only** way an upload is cancelled is by cancelling the coroutine. That keeps `ERROR_CANCELED` out of the error pipeline (§ 14).

### 6.5 Progress as a Kotlin `Flow`

The SDK has a ready-made one:

```kotlin
import com.google.firebase.storage.taskState

task.taskState.collect { state ->
    when (state) {
        is TaskState.InProgress -> { val (sent, total) = state.snapshot }
        is TaskState.Paused -> { /* show "paused" */ }
    }
}
```

`taskState` (`Flow<TaskState<T>>`) adds progress, paused and complete listeners while collected and removes them when the flow ends. It emits **progress only**; the end of the flow is the end of the task. **Not verified:** exactly how a *failure* ends this flow (the reference doesn't say). Because our `Flow.guardException()` lets `CancellationException` through, a failure that ends the flow as a cancellation would be invisible to the screen. Two safe ways:

1. Collect `taskState` for progress **and** `await()` the same task for the result, or
2. Write your own `callbackFlow` so you control the ending:

```kotlin
sealed interface UploadProgress {
    data class Running(val fraction: Float) : UploadProgress
    data class Done(val path: String) : UploadProgress
}

fun StorageReference.uploadWithProgress(bytes: ByteArray, metadata: StorageMetadata): Flow<UploadProgress> =
    callbackFlow {
        val task = putBytes(bytes, metadata)
        task.addOnProgressListener { s ->
            if (s.totalByteCount > 0) trySend(UploadProgress.Running(s.bytesTransferred.toFloat() / s.totalByteCount))
        }
        task.addOnSuccessListener { trySend(UploadProgress.Done(path)); close() }
        task.addOnFailureListener { e -> close(e) }
        awaitClose { if (task.isInProgress) task.cancel() }
    }
```

| Line | Why |
|---|---|
| `callbackFlow { }` | Turns callbacks into a `Flow` (same pattern as the auth listener in [doc 02](02_authentication.md) § 2.4) |
| `putBytes(…)` inside the block | The upload starts when someone **collects**, not before |
| `trySend(Running(…))` | Never suspends, safe in a callback. Fraction 0–1 for a progress ring |
| `trySend(Done(path)); close()` | Last value, then end normally. We send the **path**; the repository decides if it needs a URL |
| `close(e)` | Ends the flow **with the exception**, so `Flow.guardException()` maps it like any error |
| `awaitClose { … cancel() }` | Collector gone (screen closed) → stop the upload. Without `awaitClose`, `callbackFlow` throws `IllegalStateException` |

### 6.6 Resumable sessions and process death

Every SDK upload is a **resumable upload session**: the file goes in chunks, and the server remembers how much it has. If the network drops, the SDK continues from the last chunk (within the retry time).

If the **process dies** (user swipes the app away mid-upload, Android kills it), the in-memory `UploadTask` is gone. To continue:

| Step | How |
|---|---|
| 1. Save the session | In the progress listener, read `snapshot.uploadSessionUri`. When it's not `null`, save it (with the local file path and storage path) somewhere durable |
| 2. After restart | `ref.putFile(localFileUri, metadata, savedSessionUri)` continues the same session |
| Session life | **One week**. An expired session fails; start again |
| Your responsibility | The local file must not change between the two uploads, or you get `ERROR_INVALID_CHECKSUM` |

Only `putFile` takes a session URI. So for uploads that **must** survive (team app packing and door photos, backend 13 § 7b), the pattern is:

1. Compress and **write the file to the app's own storage** (`context.filesDir` or `cacheDir`). A `content://` Uri from the photo picker is a **temporary** permission and can be unreadable after a restart.
2. Run the upload in a **WorkManager** job (survives process death and reboots, waits for network with constraints).
3. Save `uploadSessionUri` in the job's progress/data, and resume with it on retry.
4. Delete the local file after success.

For a customer avatar (small, user waiting on the screen), a plain `putBytes` + `await()` is enough. If it dies, the user taps "Save" again.

---

## 7. Downloads

### 7.1 `downloadUrl`

```kotlin
val uri: Uri = ref.downloadUrl.await()
```

- **Server call** (needs read permission in the rules **at that moment**). Returns a "long lived download URL with a revokable token".
- The URL contains a **token**. Anyone with the full URL can download the file, **without** signing in and **without** rules. The token stays valid until someone **revokes** it in the console (file details → access token).
- Each call returns the **same** token for the same file (unless revoked). It doesn't create a new secret each time.
- Fails with `ERROR_OBJECT_NOT_FOUND` if the file doesn't exist, `ERROR_NOT_AUTHORIZED` if rules refuse.

### 7.2 Other ways to download

| Method | Returns | Use when | Watch out |
|---|---|---|---|
| `getBytes(maxSize)` | `Task<ByteArray>` | Small files you process in memory (a JSON, a small image you transform) | The whole file is allocated in memory. If the file is **bigger than `maxSize`**, the task fails (cause: `IndexOutOfBoundsException`; the `StorageException` code around it is **not documented**, expect `ERROR_UNKNOWN`). Never pass `Long.MAX_VALUE` for user files |
| `getFile(file)` | `FileDownloadTask` | Keep a copy on disk (offline use, voice note playback) | Progress, pause, cancel like uploads. You manage the file (delete it later) |
| `getStream()` | `StreamDownloadTask` | Process while downloading | Read the stream on a **background** thread |
| `metadata` | `Task<StorageMetadata>` | Size, type, custom metadata without downloading | Counts as an operation |

### 7.3 Images: load the URL with Coil

For showing images, apps don't call `getBytes`. They give the **URL** to an image library:

```kotlin
AsyncImage(model = product.imageUrl, contentDescription = product.title)
```

| Why Coil and a URL | Detail |
|---|---|
| **Caches** in memory and on disk | Storage has no cache of its own (§ 13). Coil gives one, for free |
| Decodes off the main thread, at the size of the view | `getBytes` + `BitmapFactory` by hand easily runs out of memory in a list |
| Cancels when the item scrolls away | Lists stay smooth |
| Works with any HTTPS URL | Download URLs, a CDN later, signed URLs from a function |

Coil 3 needs `coil-compose` **and** a network module (`coil-network-okhttp`) to load `https://` URLs (backend 11 § 4). For **private** files saved as paths, resolve `downloadUrl` (rules checked at that moment) or ask a Cloud Function for a short-lived **signed URL**, then give that to Coil.

---

## 8. Listing files

```kotlin
val all: ListResult = storage.reference.child("users/$uid/avatar").listAll().await()
val page: ListResult = folder.list(100).await()
val next: ListResult = folder.list(100, page.pageToken!!).await()
```

| Part | Meaning |
|---|---|
| `ListResult.items` | `List<StorageReference>`: files directly in this "folder" |
| `ListResult.prefixes` | `List<StorageReference>`: "sub-folders" (shared name prefixes) |
| `ListResult.pageToken` | `String?`: `null` when there is no next page |
| `list(maxResults)` | One page. `maxResults` must be **> 0 and ≤ 1000** |
| `listAll()` | Calls `list()` again and again and keeps **everything in memory**. Can throw `OutOfMemoryError` for huge folders. Not consistent if files change during the call |

Rules: listing needs **`rules_version = '2'`** (version 1 refuses all lists) and a rule that allows `list` (or `read`, which means `get` + `list`). Listing returns **references only**, not sizes or URLs: one more call per file for those.

**Prefer Firestore for lists.** "All photos of order 8Fq2" is better as paths in the order document: one read, sorted, real-time. Listing is for maintenance (cleanup jobs, admin tools).

---

## 9. Deleting

```kotlin
ref.delete().await()
```

- Server call. Deletes **one** file. There is no "delete folder": list it and delete each file (or do it from a Cloud Function with the Admin SDK).
- Deleting a file that doesn't exist fails with `ERROR_OBJECT_NOT_FOUND`. For cleanup code, treat that as success ("it's gone, which is what we wanted").
- Deleting the file **doesn't** update Firestore. If a document still holds its URL/path, the app shows a broken image. Order: write Firestore first (point to the new file), then delete the old file (backend 11 § 2, "Edit profile flow").
- Deleting a file **invalidates its download URL**.

---

## 10. Security rules for Storage

Storage rules are a **separate file** (`firebase/storage.rules`), deployed separately (`firebase deploy --only storage`). Firestore rules **don't apply** to Storage, and Storage rules don't apply to Firestore.

```javascript
rules_version = '2';
service firebase.storage {
  match /b/{bucket}/o {
    match /users/{userId}/avatar/{fileName} {
      allow read: if true;
      allow write: if request.auth != null
                   && request.auth.uid == userId
                   && request.resource.size < 2 * 1024 * 1024
                   && request.resource.contentType.matches('image/(jpeg|png|webp)');
    }
  }
}
```

| Line | Meaning |
|---|---|
| `rules_version = '2'` | Needed for `list`, and for `{x=**}` wildcards anywhere |
| `service firebase.storage` | These rules are for Storage |
| `match /b/{bucket}/o` | "Any bucket of this project, its objects". Always the outer block |
| `match /users/{userId}/avatar/{fileName}` | Matches one path. `{userId}` captures that segment. `{path=**}` would match many segments |
| `allow read: if true` | Anyone (even signed out) may **get** and **list** here |
| `request.auth != null` | Signed in (the Firebase Auth ID token was sent and is valid) |
| `request.auth.uid == userId` | Only into **your own** folder |
| `request.resource.size` | Size in bytes of the **new** file being uploaded |
| `request.resource.contentType` | The `contentType` from your metadata. A phone that "lies" can only lie inside what the rule allows |

| Word | Meaning |
|---|---|
| `read` | = `get` (download, `downloadUrl`, metadata) + `list` |
| `write` | = `create` (new file) + `update` (metadata change of an existing file) + `delete` |
| `request.resource` | The file **after** the request (upload / metadata update) |
| `resource` | The file **as it is now** (null when creating) |
| `request.auth.token.role` | A **custom claim** (Team app roles), read as `request.auth.token.get('role', '')` |
| `firestore.get(/databases/(default)/documents/…)` | Storage rules **can read Firestore** ("cross-service rules"). Each call is billed as a Firestore read and makes the check slower (backend 07 explains why we avoid it for order photos) |

Facts that matter:

- **Default is deny.** If no `allow` matches, the request is refused (`ERROR_NOT_AUTHORIZED`). If **any** matching `allow` is true, it's allowed.
- **Rules are not filters.** A `list` is refused if it *could* include a file the user can't read.
- **Download URLs bypass rules** (§ 7.1). Rules protect `getBytes`, `getFile`, `downloadUrl`, `list`, uploads, deletes; they can't protect a URL already given out.
- **The Admin SDK** (Cloud Functions) **bypasses rules** completely.
- Size and type checks **must** be in rules: the app's checks can be skipped by anyone calling the API directly. The app checks too, but only to show a friendly message before wasting bandwidth.
- App Check, once **enforced** for Storage, refuses requests without a valid App Check token, also as `ERROR_NOT_AUTHORIZED` ([doc 04](04_app_check_play_integrity.md)).

Dukkan's full file is in backend 07 § 2; how to test it with the emulator is in backend 07 § 3.

---

## 11. Make images smaller before uploading

A phone camera photo is 4–6 MB (12 MP). Uploading it raw:

| Cost | Effect |
|---|---|
| **Upload time** on 4G | Several seconds to a minute; more failures and retries |
| **Memory** | A 12 MP bitmap decoded at full size is ~48 MB (4 bytes per pixel). Easy `OutOfMemoryError` on cheap phones |
| **Storage and download bills** | Every customer who views it downloads megabytes |
| **Rules** | A 3 MB limit refuses it anyway |

So the app **decodes at a smaller size** and re-encodes (backend 11 § 2: 1600 px, JPEG 80%, ≈ 300 KB). Two important points:

- **Decode small, don't decode big and then shrink.** `ImageDecoder.setTargetSize` (API 28+) or `BitmapFactory.Options.inSampleSize` (any API) avoid ever holding the full 48 MB bitmap.
- This is CPU and disk work: run it with `Dispatchers.Default`/`IO`. It's one of the few places in the app where we choose a dispatcher (Firebase calls don't need it).

**The "Resize Images" extension (server side, later):** a ready-made Firebase Extension (`storage-resize-images`) that installs a Cloud Function. When a file is uploaded, it creates resized copies (for example `…_200x200`), can convert them to WebP, and can delete the original. It needs **Blaze** (it's a Cloud Function), costs function time, and the resized files appear **a few seconds after** the upload (the app must not expect them immediately). It's useful for catalog images uploaded by admins; for user photos, compressing on the phone is cheaper and immediate.

---

## 12. Threads

| What | Thread |
|---|---|
| Network, chunking, retries | The SDK's own background threads |
| `addOn…Listener` callbacks | **Main thread** by default, or the `Executor` / `Activity` you pass |
| `await()` | Suspends. Safe from `viewModelScope` without `Dispatchers.IO` ([doc 01](01_firebase_core.md) § 6.3) |
| Reading a `getStream()` stream | **Must** be a background thread |
| Image compression before upload | Yours: `Dispatchers.Default` / `IO` |

Listeners added with an `Activity` (`task.addOnSuccessListener(activity) { }`) are removed automatically when the activity stops. In our architecture, uploads are in data sources, so we use `await()`/`Flow` instead and never pass activities.

---

## 13. Offline behavior

Storage is **not** like Firestore:

| | Firestore | Storage |
|---|---|---|
| Local copy of data | Yes, automatic cache | **No** |
| Write while offline | Applied locally, queued, survives restarts | **Not queued.** The upload task waits and retries **in memory** for up to 10 minutes, then fails with `ERROR_RETRY_LIMIT_EXCEEDED`. Lost if the process dies |
| Read while offline | From cache | Fails (`ERROR_RETRY_LIMIT_EXCEEDED` after the retry time, or a network error) |

So:

- **Images** shown offline come from **Coil's disk cache**, not from Storage. Something never loaded online won't show offline.
- **Uploads** that must happen "when the network is back" need **your own queue**: WorkManager with a network constraint (backend 13 § 7b, the team app outbox).
- A Firestore write that references a file can be queued offline, but the file upload can't. Upload **first**, then write the path. Otherwise Firestore points to a file that doesn't exist yet.

---

## 14. Every `StorageException` code

Every Storage failure is a `StorageException` (it extends `FirebaseException`, **not** `IOException`). Its `errorCode` is an **`Int`** constant, not a string like Auth's.

| Property | Type | Meaning |
|---|---|---|
| `errorCode` | `Int` | One of the constants below |
| `httpResultCode` | `Int` | HTTP status from the server, when there was one (e.g. 403, 404, 402) |
| `isRecoverableException` | `Boolean` | "True if this request failed due to a network condition that may be resolved in a future attempt" |
| `cause` | `Throwable?` | The underlying exception (e.g. an `IOException`, `IndexOutOfBoundsException`) |

As I read the SDK source (not in the official docs, so treat it as **not guaranteed**), the code is derived from the HTTP status: 401 → `NOT_AUTHENTICATED`, 403 → `NOT_AUTHORIZED`, 404 → `OBJECT_NOT_FOUND`, 409 → `INVALID_CHECKSUM`, a cancel → `CANCELED`, anything else → `UNKNOWN`. That's why a Spark project after February 2026 (402/403) shows up as `UNKNOWN` or `NOT_AUTHORIZED`, which looks like a rules problem. Check `httpResultCode` when debugging.

### 14.1 The codes, when they happen, and a proposed mapping

Today `AppFirebaseExceptionMapper` has **no Storage branch**: every `StorageException` falls into `else` → `AppException.Unexpected` → `AppFailure.Unknown` → "Something went wrong", **reported**. Below is a **proposal for the doc only** (no code change). Note the name: `AppException.Storage` already exists and means **local** disk (DataStore). The proposal uses a new `AppException.CloudStorage` group so the two never mix.

| Code (value) | When it happens | Proposed `AppException` | `AppFailure` | Retry? | Reported? |
|---|---|---|---|---|---|
| `ERROR_UNKNOWN` (-13000) | Server 5xx, unexpected HTTP status (402 on Spark), local file unreadable, `getBytes` over `maxSize` | `CloudStorage.Unknown`, **but** if `isRecoverableException` → `Network.Timeout` | `Unknown` (or `Network.ServiceUnavailable` if recoverable) | Only if recoverable | Yes when `Unknown` |
| `ERROR_OBJECT_NOT_FOUND` (-13010) | `downloadUrl`, `getBytes`, `getFile`, `metadata`, `delete` on a missing file; a file deleted since we saved its path | `CloudStorage.ObjectNotFound` | `Data.NotFound` ("We couldn't find what you were looking for.") | No | No |
| `ERROR_BUCKET_NOT_FOUND` (-13011) | Bucket name wrong or bucket not created; emulator not running at the configured host | `CloudStorage.BucketNotFound` | `Unknown` | No | **Yes** (config bug) |
| `ERROR_PROJECT_NOT_FOUND` (-13012) | Project not set up for Storage / wrong `google-services.json` | `CloudStorage.ProjectNotFound` | `Unknown` | No | **Yes** (config bug) |
| `ERROR_QUOTA_EXCEEDED` (-13013) | A quota on the bucket/project was hit (old `appspot.com` daily limits, billing limits). The docs' explanation of this row mentions the Blaze plan | `CloudStorage.QuotaExceeded` | `Network.RateLimited` ("Too many attempts…") | No (wait) | No. **Suggestion:** also log it, because it means a billing/plan problem the team must see |
| `ERROR_NOT_AUTHENTICATED` (-13020) | A rule needs `request.auth` and the user is signed out, or the ID token was rejected (account deleted, session revoked) | `CloudStorage.NotAuthenticated` | `Auth.SessionExpired` | No | No |
| `ERROR_NOT_AUTHORIZED` (-13021) | A rule said no: wrong folder, file **too big**, wrong **content type**, missing role claim; App Check enforced without a token; **also possibly the project lost access (Spark after Feb 2026, 403)** | `CloudStorage.NotAuthorized` | `Data.PermissionDenied` ("You don't have permission to do this.") | No | No. But during development, log `httpResultCode` and the path: it's often our bug |
| `ERROR_RETRY_LIMIT_EXCEEDED` (-13030) | The SDK retried for the whole retry time (10 min uploads/downloads, 2 min others) without success: offline, very bad network | `Network.NoConnection` (reuse) | `Network.NoConnection` | **Yes** | No |
| `ERROR_INVALID_CHECKSUM` (-13031) | The bytes the server got don't match the local file: the file changed during the upload (often when resuming a session with a modified file) | `CloudStorage.InvalidChecksum` | `Unknown` | Once, from a fresh upload | **Yes** (usually our bug) |
| `ERROR_CANCELED` (-13040) | `task.cancel()` was called | See § 14.2 | — | — | No |

Non-Storage exceptions you can still hit:

| Exception | Cause | Today's mapping |
|---|---|---|
| `IllegalArgumentException` | Upload to the root; `getReferenceFromUrl` with another bucket's URL; bad path | `Unexpected` → `Unknown`, reported (our bug, correct) |
| `IllegalStateException` | `useEmulator` after first use | `Unexpected`, reported (correct) |
| `IOException` / `FileNotFoundException` / `SecurityException` from **our** code (reading a `content://` Uri, compressing) | Photo picker permission gone, file deleted | `IOException` → **`Network.NoConnection`**: **wrong message** ("No internet"). Run local file work inside `guardLocalException` so it becomes `AppException.Storage.Io` → "storage unavailable" instead |
| `OutOfMemoryError` | Decoding a full-size photo; `listAll()` on a huge folder | Not an `Exception`: **not caught** by `guardException`/`guardFailure`. The app crashes. Prevent it (§ 11, § 8) |

### 14.2 `ERROR_CANCELED`: what to do with it

| Option | Effect |
|---|---|
| Map it to `Unexpected` (today's default) | A user who taps "Cancel" gets "Something went wrong" and a crash report. **Wrong** |
| Rethrow it as `CancellationException` (an older idea, not used) | Correct **only if the coroutine is really being cancelled**. If not, a `CancellationException` silently ends a coroutine that is still alive; the ViewModel may stay in "loading" forever, with no error shown |
| **Proposed:** cancel only through coroutine cancellation (§ 6.4 `awaitCancellable`) | When the user cancels, the ViewModel cancels the upload **job**; the wrapper calls `task.cancel()`; the `CancellationException` that reaches the caller is the coroutine's own. `ERROR_CANCELED` then only appears if something unexpected cancels a task, and mapping it to `Unexpected` (reported) is right |

### 14.3 Where the mapping would go (proposal)

1. `AppException`: a new `sealed class CloudStorage` with the cases above.
2. `AppFirebaseExceptionMapper.map`: a branch `is StorageException -> mapStorage(throwable)`, **before** `else`. A `when (e.errorCode)` on the `StorageException.ERROR_*` constants. It needs an `else` (the codes are plain `Int`s, so the compiler can't check that all are covered).
3. `DefaultFailureMapper`: one line per new case, as in the table. No `else` there (the existing rule).

[Backend 11 § 3](../backend/11_storage.md) uses exactly this proposal for Dukkan: the `AppException.CloudStorage` family, all 10 codes, and `ERROR_CANCELED` → `Unexpected`.

---

## 15. What it costs, in simple words

On Blaze, a Storage bill has three parts:

| Part | What counts | Dukkan example |
|---|---|---|
| **Storage** (GB-month) | How much data sits in the bucket, averaged over the month | 10,000 avatars × 300 KB ≈ 3 GB |
| **Network egress** (GB downloaded) | Every byte that leaves Google to a phone. Usually the **biggest** part for images | A product list with 20 images of 400 px WebP (≈ 30 KB) = 600 KB per screen. 10,000 views ≈ 6 GB |
| **Operations** | Each request. **Class A** (more expensive): uploads, `list`, metadata updates. **Class B** (cheaper): downloads, `getMetadata`, `downloadUrl` | 1 upload = a few Class A ops (chunks); 1 image view = 1 Class B op (if not cached) |

How to keep it small:

| Action | Saves |
|---|---|
| Compress on the phone (§ 11) | Storage, egress, upload time |
| Two sizes for catalog images (400 and 1080 px) and load the small one in lists (backend 11 § 4) | Egress, the biggest cost |
| `cacheControl` with a long `max-age` + timestamped names | Repeat downloads |
| Coil's disk cache | Repeat downloads on the same phone |
| Delete old files (old avatars, failed uploads) | Storage |
| Pick a free-tier region if cost matters more than latency (§ 3.1) | The first GBs |

Exact prices depend on the region and change over time: read the Google Cloud Storage pricing page for your region. Set a **budget alert** on the day you switch to Blaze (backend 01).

---

## 16. The emulator

The **Storage emulator** (part of the Firebase Local Emulator Suite) runs a fake bucket on your computer. It is the way to build and test Storage code **while still on Spark**.

| Fact | Detail |
|---|---|
| Start | `firebase emulators:start` (configured by `firebase init emulators`, backend 01) |
| Port | **9199** by default (in `firebase.json`) |
| Android | `storage.useEmulator("10.0.2.2", 9199)` in the `FirebaseModule` provider, **before** any use. `10.0.2.2` = your computer, seen from the Android emulator. On a real phone, use your computer's LAN IP |
| Rules | Loads `storage.rules` from your project and **enforces** them. Reloads when you save the file |
| Auth | Combine with the Auth emulator so `request.auth` has the emulator's users |
| Data | Lost when the emulator stops, unless you use `--export-on-exit` / `--import` |
| Download URLs | Point to the emulator host. Never save them in production data |
| Emulator UI | `http://localhost:4000` → Storage tab: see files, upload by hand |

Backend 01 § 4 shows the `USE_FIREBASE_EMULATORS` flag; backend 07 § 3 tests the rules with it.

---

## 17. How it fits our architecture

```
Screen (Compose)  ── progress ring, "Retry" button
   │ intents / state
ViewModel (MVI)   ── keeps UploadState in UiState; collects the use case flow
   │
UseCase           ── "change avatar": compress → upload → save URL in Firestore → delete old file
   │
Repository        ── guardFailure { … } → AppResult<String> (path or URL); Flow<AppResult<UploadProgress>>
   │
RemoteDataSource  ── guardException { storage… .await() }, the only class that knows FirebaseStorage
   │
FirebaseStorage   ── injected by FirebaseModule (@Singleton)
```

| Layer | Owns | Never does |
|---|---|---|
| `…RemoteDataSource` | `StorageReference`, `putBytes`/`putFile`, `downloadUrl`, `delete`, inside `guardException` | Know about screens, `Uri`s of the photo picker, toasts |
| Repository | Calls data source(s), returns `AppResult` (via `failureMapper.guardFailure`) or `Flow<AppResult<…>>`. Returns a **path or URL** (`String`), never a `StorageReference` or `UploadTask` | Leak Firebase types into domain |
| Use case | The order of steps (upload first, then Firestore, then delete old; undo on failure). Domain types only | Touch Firebase |
| ViewModel | Shows progress (`fraction`), handles `Cancel` by cancelling the job, shows a toast on `AppResult.Failure` | Call Storage directly |

Why the repository returns a `String` and not a Firebase object: the domain layer stays pure Kotlin (testable without Android), and a test fake can return `"users/u1/avatar/1.jpg"` without a bucket.

The image compressor (`core/storage/ImageCompressor`) is an Android helper, not a data source: it reads a `Uri` and returns bytes. Its errors belong to the **local** pipeline (`guardLocalException`), not to Firebase's.

Dukkan's concrete classes (`AvatarRemoteDataSource`, the edit-profile flow, team photo uploads) are in backend 11 § 2 and backend 13.

---

## 18. Pitfalls

| Pitfall | Effect | Fix |
|---|---|---|
| Trying Storage on Spark (after Feb 2026) | Errors that look like rules problems | Blaze, or the emulator while developing |
| No `contentType` with `putBytes` | Stored as `application/octet-stream`; image rules refuse it | Always set it in `storageMetadata` |
| Saving download URLs for private files | Anyone with the link sees the file, forever | Save the **path**; resolve URLs when needed |
| Overwriting the same file name (`avatar.jpg`) | Coil and CDNs show the old image | New name per upload, delete the old file |
| Writing Firestore before the upload finishes | Document points to a missing file | Upload first, then write the path |
| Deleting the old file before Firestore points to the new one | Broken image if the Firestore write fails | Firestore first, delete old file last |
| Expecting the upload to stop when the screen closes | It keeps running (and costs) | Cancel the task on coroutine cancellation (§ 6.4) |
| `taskState` failure seen as "nothing happened" | Silent failure | Also `await()`, or your own `callbackFlow` (§ 6.5) |
| Uploading a `content://` Uri after a restart | `SecurityException`, upload fails | Copy to app storage first |
| Uploading full-size photos | Slow, expensive, `OutOfMemoryError`, rules refuse | Decode small + compress (§ 11) |
| `getBytes(Long.MAX_VALUE)` | Out of memory on a big file | A real limit, or `getFile` |
| `listAll()` on big folders | Memory, slow, many operations | `list(n)` pages, or keep lists in Firestore |
| A 10-minute spinner offline | Users think the app froze | Lower `maxUploadRetryTimeMillis` or show "waiting for network" |
| Storage rules forgotten because "Firestore rules are done" | Storage open, or everything refused | Separate file, separate deploy, separate tests |
| Bucket outside the free-tier regions without knowing it | Small surprise on the bill | Decide the region knowingly (§ 3.1) |
| `IOException` from local file work shown as "No internet" | Wrong message | `guardLocalException` around local file code |

---

## Check

- [ ] I can explain the difference between Storage and Firestore, and why the path (or URL) goes in Firestore.
- [ ] I know that since 3 February 2026 Storage needs Blaze, and what a Spark project sees (402/403).
- [ ] I know which bucket regions have a free tier and that `europe-west1` doesn't.
- [ ] I know `Firebase.storage` vs `Firebase.storage("gs://…")`, and that `useEmulator` must come first.
- [ ] I know creating a `StorageReference` never touches the network.
- [ ] I can choose between `putBytes`, `putFile` and `putStream`, and I always set `contentType`.
- [ ] I know `UploadTask` progress listeners run on the main thread, and how `pause`, `resume` and `cancel` behave.
- [ ] I know cancelling my coroutine does not cancel the upload, and how to fix that.
- [ ] I can explain upload sessions, the one-week limit, and why survivable uploads use `putFile` + WorkManager + a local copy.
- [ ] I know why a download URL bypasses rules, and when to save a path instead.
- [ ] I know why images are loaded by URL with Coil, and what `getBytes(maxSize)` risks.
- [ ] I know listing needs rules version 2 and that `list()` pages are at most 1000.
- [ ] I can read a Storage rule with `request.auth`, `request.resource.size` and `contentType`, and I know Storage rules are separate from Firestore rules.
- [ ] I know Storage is not cached offline and that uploads aren't queued like Firestore writes.
- [ ] I can name every `StorageException` code, when it happens, and where the proposal maps it.
- [ ] I can explain the three parts of a Storage bill and how Dukkan keeps them small.
