# 03: Cloud Firestore

**You write no project code in this doc.** You learn how Firestore stores data, how the Android SDK reads and writes it, what the **offline cache** does to your `await()` calls, how **transactions** work, how **security rules** look from the client, and **every error code** with where it lands in our pipeline.

For the auth screens we only touch two documents:

```
users/{uid}                          the customer's profile         (auth doc 02 Part E)
users/{uid}/devices/{installationId} this phone's install           (auth doc 02 Part E)
```

Snippets use the BoM 34 style:

```kotlin
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore     // Firebase.firestore
import kotlinx.coroutines.tasks.await
```

---

## Why

- Firestore writes **look** like they succeed instantly (local cache), but the `Task` waits for the **server**. If you don't know this, a sign-up on a bad network hangs forever.
- A rule that says "no" gives you `PERMISSION_DENIED` and nothing else. You need to know how to find which rule.
- The `users/{uid}` rule allows `createdAt` only on create. A naive `set(merge)` breaks it. The transaction pattern in § 7 is the reason.

---

## Start here: the simple version

Read this first. The numbered sections after it give the full detail.

### A. The everyday picture: the shop's register book

| Shop | Firestore |
|---|---|
| The register book, kept at head office | The database on Google's servers (`(default)`, europe-west1) |
| A section of the book: "Customers" | A **collection**: `users` |
| One page per customer | A **document**: `users/{uid}`, max 1 MiB |
| The lines on the page: name, email | **Fields** |
| A photocopy of your pages, kept in the shop | The **local cache** on the phone |
| A guard at head office who checks every change | **Security rules** |
| "Read the page and change it, and nobody touches it in between" | A **transaction** |

### B. How it works, step by step: Amira's profile after sign-in

```text
 AMIRA'S PHONE                                        GOOGLE (Firestore, europe-west1)
 Amira is signed in (Auth gave an ID token)
   ↓
 firestore.collection("users").document(uid)          a pointer only: no network
   ↓
 runTransaction { read users/{uid} → create it or update it }
   ↓  request + Amira's ID token ─────────────────────► rules: her own document?
                                                         only allowed fields?
                                                         createdAt = server time?
   ↓  ◄───────────────────────────────────────────────  yes → saved / no → PERMISSION_DENIED
 .await() returns, or throws FirebaseFirestoreException
   ↓
 later, Home: userRef.snapshots() ── cache first, then server ──► "Hello, Amira"
   ↓
 the document changes → the listener sends the new version → the screen updates
```

1. Amira has just signed in ([doc 02](02_authentication.md)). Firestore takes her ID token from `FirebaseAuth` by itself. We never send the uid "for security": the rules read it from the token.
2. The data source makes a **reference** to `users/{uid}`. A reference is only an address. No network, no cost.
3. It runs a **transaction**. It reads the document first. If the document doesn't exist, it creates it with `createdAt` set to the server's time. If it exists, it updates only the fields that can change (for example `lastLoginAt`).
4. On the server, the **rules** check the request: is it her own document, with only allowed fields? Yes: the change is saved. No: `PERMISSION_DENIED`.
5. `await()` returns. The sync is best effort: if it fails (for example offline, `UNAVAILABLE`), the sign-in still counts, and the next sign-in syncs again (§ 6, § 7).
6. Later, Home will **listen** to `users/{uid}` with `snapshots()`. The first answer comes from the cache (fast), then from the server.
7. Each change to the document sends a new version, and the screen updates. Before sign-out, stop the listeners, or they get `PERMISSION_DENIED` (§ 8).

### C. Key words

| Word | Simple meaning |
|---|---|
| `FirebaseFirestore` | The **one door** to the database. One per app |
| `DocumentReference` | The **address** of one document. Making one does nothing on the network |
| `DocumentSnapshot` | A **copy** of a document at one moment. `exists()` says if it was there |
| `set` / `update` / `delete` | Write a whole document / change some fields / remove it (§ 4) |
| `runTransaction` | Read, then write, as one safe step (§ 7) |
| `snapshots()` | A `Flow` that sends the document again every time it changes |
| `FirebaseFirestoreException` | Every Firestore failure. Its `code` says what went wrong (§ 9) |

### D. What to remember

1. Collections hold documents. Documents hold fields, max 1 MiB.
2. A reference is just an address. Nothing happens until you read or write.
3. Every request carries the user's ID token. The rules on the server say yes, or `PERMISSION_DENIED`.
4. A write goes to the cache at once, but `await()` waits for the **server**. Offline, it can wait forever (§ 6).
5. A transaction reads first, may run several times, and needs the network.
6. Numbers come back as `Long`, even if you wrote an `Int`.

---

## 1. The data model

```
Database "(default)"                 europe-west1 (auth doc 01 Part A)
└── collection  users
    └── document  aB3xY…  (= Firebase Auth uid)
        ├── field  email: "amira.bensalah@gmail.com"
        ├── field  createdAt: Timestamp
        └── subcollection  devices
            └── document  fXk9…  (= Installation id)
                └── field  platform: "android"
```

| Concept | Rules |
|---|---|
| **Collection** | A folder of documents. Exists as soon as it holds one document. You never "create" a collection |
| **Document** | A map of fields, max **1 MiB**. Has an id (max 1,500 bytes, no `/`) |
| **Path** | Alternates collection/document: `users/{uid}/devices/{id}`. A document path has an **even** number of segments |
| **Subcollection** | A collection under a document. Deleting the parent document does **not** delete its subcollections |
| **Id** | We use meaningful ids (`uid`, `installationId`) so a write is idempotent: writing twice touches the same document |

### 1.1 Types and what Kotlin gets back

| Firestore type | You write (Kotlin) | You read back (`snapshot.get(...)`) |
|---|---|---|
| string | `String` | `String` |
| integer | `Int`, `Long` | **`Long`** (always, even if you wrote an `Int`) |
| double | `Double`, `Float` | `Double` |
| boolean | `Boolean` | `Boolean` |
| null | `null` | `null` (field exists, value null) |
| map | `Map<String, Any?>` | `Map<String, Any?>` |
| array | `List<Any?>` | `List<Any?>` (no nested arrays) |
| timestamp | `com.google.firebase.Timestamp`, `java.util.Date`, `FieldValue.serverTimestamp()` | `Timestamp` |
| geopoint | `GeoPoint(lat, lng)` | `GeoPoint` |
| reference | `DocumentReference` | `DocumentReference` |
| bytes | `Blob` | `Blob` |

**Missing field vs `null`:** `getString("x")` returns `null` in both cases. `snapshot.contains("x")` tells them apart. Rules care: `'x' in data` is `true` for a `null` field.

---

## 2. The `FirebaseFirestore` instance

```kotlin
val firestore: FirebaseFirestore = Firebase.firestore
```

- Same pattern as Auth: one instance per `FirebaseApp`, created the first time you ask, then reused. `FirebaseModule` provides it as a `@Singleton` (auth doc 02 Part B).
- It holds: the connection to the backend, the **local cache** (a SQLite database on the phone), the queue of **pending writes**, and the active listeners.
- It gets the user's ID token from `FirebaseAuth` automatically. You never pass the uid for security: rules read it from the token (`request.auth.uid`).

### 2.1 Settings

```kotlin
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings

firestore.firestoreSettings = firestoreSettings {
    setLocalCacheSettings(persistentCacheSettings { setSizeBytes(100L * 1024 * 1024) })
}
```

- **The persistent cache is ON by default** (100 MB). We don't change anything. This snippet only shows where you would.
- `memoryCacheSettings {}` = no disk cache (data lost when the app dies). Not for us: Figma 12.4 relies on the offline cache.

### 2.2 The ordering rule

Settings and `useEmulator(host, port)` must be applied **before the first read, write or listener**. Afterwards the SDK throws `IllegalStateException` ("FirebaseFirestore has already been started and its settings can no longer be changed"). That's why both live inside the `@Singleton @Provides` function in `FirebaseModule`: Hilt runs it exactly once, before anybody can use the instance.

---

## 3. References: pointing at data (no network)

```kotlin
val users: CollectionReference = firestore.collection("users")
val userRef: DocumentReference = users.document(uid)
val deviceRef: DocumentReference = userRef.collection("devices").document(installationId)
```

| Line | Meaning |
|---|---|
| `collection("users")` | A pointer to the collection. **No network, no read, free** |
| `.document(uid)` | A pointer to one document. It may not exist yet. Still no network |
| `.collection("devices").document(id)` | A pointer into a subcollection |
| `users.document()` (no argument) | Generates a random id on the phone. We don't need it here |

Mistakes caught **on the phone, immediately**, as `IllegalArgumentException`:

| Mistake | Example |
|---|---|
| Empty segment | `document("")` because `uid` was empty |
| Odd segment count for a document | `firestore.document("users")` |
| `/` inside an id passed to `document(id)` | creates nested segments, often an odd count |

Our guard maps these to `AppException.Unexpected` → `AppFailure.Unknown` and **reports** them, which is right: they are bugs.

Path strings live in one place: `core/firebase/FirestorePaths.kt` (auth doc 02 Part B).

---

## 4. Writes

All writes return `Task<Void>`; `await()` returns `Unit`.

### 4.1 `set(data)`: create or **replace**

```kotlin
userRef.set(mapOf("email" to email, "languageCode" to "fr")).await()
```

- If the document exists, **every field not in the map is deleted**. Dangerous for a profile that a Cloud Function also writes (`tier`, `referralCode`).

### 4.2 `set(data, SetOptions.merge())`: create or **merge**

```kotlin
deviceRef.set(deviceFields, SetOptions.merge()).await()
```

| Part | Meaning |
|---|---|
| `SetOptions.merge()` | Only the fields in the map are written. Other fields stay. Creates the document if missing |
| `SetOptions.mergeFields("a", "b")` | Merge only these fields from the map, ignore the rest |

**Used for `devices/{id}`** (auth doc 02 Part E): the push feature writes `fcmToken` later; a merge from sign-in must not erase it.

### 4.3 `update(map)`: change fields of an **existing** document

```kotlin
userRef.update(mapOf("lastLoginAt" to FieldValue.serverTimestamp(), "pushPrefs.flashDeals" to false)).await()
```

- Fails with **`NOT_FOUND`** if the document does not exist (checked by the server).
- Keys with dots are **field paths**: `"pushPrefs.flashDeals"` changes one key inside the map. In `set(merge)` a dot is a literal character, not a path. This is a classic bug.

### 4.4 `delete()`

```kotlin
deviceRef.delete().await()
```

- Succeeds even if the document does not exist. Does not delete subcollections. Used on sign-out (auth doc 03 Part C).

### 4.5 Special values (`FieldValue`)

| Value | Effect | Used for |
|---|---|---|
| `FieldValue.serverTimestamp()` | The server writes **its own** time when the write arrives | `createdAt`, `updatedAt`, `lastLoginAt`. The phone's clock can be wrong. Rules check `== request.time` |
| `FieldValue.delete()` | Removes the field (with `update` or `set(merge)`) | Clearing `fcmToken` |
| `FieldValue.arrayUnion(x)` / `arrayRemove(x)` | Add/remove without reading first | not here |
| `FieldValue.increment(n)` | Atomic counter | not here (counters are server-side in our design) |

Until the server answers, the local cache shows a `serverTimestamp()` field as `null` (default) or an estimate (`ServerTimestampBehavior.ESTIMATE`).

### 4.6 Why we write **maps**, not data classes

| Reason | Detail |
|---|---|
| Partial writes | A sign-in sync writes 5 fields, not the whole profile. A data class writes every property, including `tier = null` |
| Server timestamps | `FieldValue.serverTimestamp()` doesn't fit a `Timestamp` property (you'd need `@ServerTimestamp` + `null` tricks) |
| Rules whitelist | `users/{uid}` uses `keys().hasOnly([...])`. A map shows exactly which keys you send |
| Explicit names | Field names are constants in the mapper (auth doc 02 Part E), so a Kotlin rename can't silently rename a Firestore field |

For **reads** (later screens), data classes are fine:

```kotlin
data class UserDto(
    @DocumentId val uid: String = "",
    val email: String? = null,
    val firstName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)
val dto: UserDto? = snapshot.toObject<UserDto>()
```

| Detail | Why |
|---|---|
| Default value on **every** property | The SDK needs a **no-arg constructor**. Without it: `RuntimeException` ("does not define a no-argument constructor") at runtime |
| `@DocumentId` | Fills the property with the document id |
| `@ServerTimestamp` | On write, `null` means "server time". On read, the timestamp |
| Unknown fields in the doc | Ignored, with a LogCat warning. Adding server fields never crashes old apps |

---

## 5. Reads

### 5.1 One-shot `get()`

```kotlin
val snapshot: DocumentSnapshot = userRef.get().await()
if (snapshot.exists()) {
    val firstName: String? = snapshot.getString("firstName")
    val marketing: Boolean? = snapshot.getBoolean("marketingNotificationsEnabled")
    val created: Timestamp? = snapshot.getTimestamp("createdAt")
}
```

| Call | Meaning |
|---|---|
| `get()` | `Source.DEFAULT`: ask the server; if offline, fall back to the cache |
| `get(Source.SERVER)` | Server only. Offline → `UNAVAILABLE` |
| `get(Source.CACHE)` | Cache only, no network, never billed. Not cached → `UNAVAILABLE` |
| `snapshot.exists()` | A missing document is **not** an error: you get a snapshot with `exists() == false` |
| `getString / getBoolean / getLong / getTimestamp` | Typed getters. Return `null` if missing; throw `RuntimeException` if the field has another type |

Offline **and** nothing in the cache → `FirebaseFirestoreException` with `UNAVAILABLE` → our `ServiceUnavailable`.

### 5.2 Real-time: `snapshots()` as a `Flow`

```kotlin
import com.google.firebase.firestore.snapshots

val profile: Flow<DocumentSnapshot> = userRef.snapshots()
```

- `snapshots()` is the coroutine wrapper of `addSnapshotListener`, in the main `firebase-firestore` artifact since BoM 34. It removes the listener when the collector stops.
- First emission: cache (if any), then server. Every change emits again, **including your own local writes** before the server confirms them.
- `snapshot.metadata.hasPendingWrites()` = "this includes a local write the server hasn't confirmed". `snapshot.metadata.isFromCache()` = "may be stale".
- Errors end the flow. Our `Flow.guardException()` maps them, and the repository's `Flow.guardFailure(mapper)` turns them into `AppResult.Failure`.

Not needed on the auth screens. Home (greeting) and Account will use it.

---

## 6. Offline: why `await()` can hang

This is the most important section of this doc.

```
your code                 local cache (SQLite)            server
 set(...)  ───────────────► written immediately ──(queue)──► only when online
 .await()  ◄── completes only when ───────────────────────── server acknowledges
```

1. A write is applied to the **local cache at once**. Listeners on that document fire right away.
2. The write is queued and sent when the network is available. The queue **survives app restarts**.
3. The `Task` completes **only when the server accepts or rejects it**.

So **offline, `set(...).await()` suspends until the phone is back online**, which could be never during this screen. A sign-up that awaits the profile write would spin forever.

Our answer (decision D2 in 00, code in auth doc 02 Part C):

```kotlin
withTimeoutOrNull(5_000) { userRepository.createOrSyncProfile(...) }
```

| Line part | Effect |
|---|---|
| `withTimeoutOrNull(5_000)` | After 5 s, cancel the **wait** and return `null` |
| What is **not** cancelled | The write itself. It stays in the queue and is delivered later. Cancelling `await()` only stops *us* waiting for the answer |
| Why that's safe | Auth already succeeded; the next sign-in syncs again anyway |

Two more offline facts:

- If the server later **rejects** a queued write (rule says no), the SDK rolls it back from the cache. If nobody is awaiting, you only see a LogCat warning. Test your rules (auth doc 05) so this doesn't happen silently.
- **Transactions do not work offline** (§ 7). This matters: our profile sync uses one. Offline, it fails fast with `UNAVAILABLE` instead of hanging, which the best-effort sync simply ignores.

---

## 7. Transactions

```kotlin
firestore.runTransaction { tx ->
    val snapshot = tx.get(ref)          // 1. read
    if (!snapshot.exists()) tx.set(ref, newData) else tx.update(ref, changes)   // 2. write
    null                                 // 3. the value runTransaction returns
}.await()
```

| Rule | Why |
|---|---|
| **All reads before any write** | Firestore locks what you read. Reading after writing throws `IllegalStateException` |
| The lambda may **run several times** | If another client changes a read document before commit, Firestore retries (up to **5** attempts by default). After that: `ABORTED` → our `Data.Conflict` (retryable) |
| **No side effects inside** | Don't send emails, update state or show toasts inside: they could run 5 times |
| **Needs the network** | Reads go to the server. Offline → `UNAVAILABLE` (no hang) |
| Cost | Each `tx.get` = 1 read, each write = 1 write |

### 7.1 The exact pattern for `users/{uid}` (auth doc 02 Part E implements it)

```kotlin
firestore.runTransaction { tx ->
    val snapshot = tx.get(userRef)
    if (!snapshot.exists()) {
        tx.set(userRef, newUserFields + ("createdAt" to FieldValue.serverTimestamp()))
    } else {
        tx.update(userRef, syncFields)
    }
    null
}.await()
```

| Line | Why |
|---|---|
| `tx.get(userRef)` | Does the profile exist? Decided by the **server**, not by `isNewUser` (which can lie if an earlier write failed) |
| `!exists() → tx.set(… createdAt = serverTimestamp())` | First time: the full document. The rule says `create` requires `createdAt == request.time` |
| `exists() → tx.update(syncFields)` | Later: only fields that can change (`email`, `authProviders`, `languageCode`, `lastLoginAt`, `updatedAt`). The rule forbids changing `createdAt` on update, and `update` never touches it |
| Whole thing repeatable | Running it twice gives the same result. **Self-healing:** if the create failed at sign-up, the next sign-in creates it |

Why not `set(merge)` with `createdAt` only "when new"? Because "new" is a guess on the phone. If the guess is wrong, the rule rejects the write (`PERMISSION_DENIED`) or `createdAt` is never written.

### 7.2 `WriteBatch` (for comparison)

```kotlin
firestore.runBatch { batch ->
    batch.set(a, dataA)
    batch.delete(b)
}.await()
```

Several writes, all-or-nothing, **no reads**, **works offline** (queued). Use it when you don't need to read first.

---

## 8. Security rules, seen from the client

Rules run on the server **for every request**. The client never sees them, only "yes" or `PERMISSION_DENIED`. Full file: [../backend/07_security_rules.md](../backend/07_security_rules.md); the parts we need are in auth doc 05.

| In a rule | Means |
|---|---|
| `request.auth` | The verified ID token. `null` = not signed in. `request.auth.uid`, `request.auth.token.email` |
| `request.resource.data` | The document **as it would be after** the write (existing fields + your changes) |
| `resource.data` | The document **before** the write |
| `request.time` | Server time of the request. A `FieldValue.serverTimestamp()` field equals it exactly |
| `keys().hasOnly([...])` | The document may contain only these fields. Sending `tier` from the app → denied |
| `diff(...).affectedKeys().hasOnly([...])` | On update, only these fields may change |

Our `users/{userId}` rule, in short:

```javascript
allow create: if isOwner(userId) && emailMatchesToken()
  && request.resource.data.keys().hasOnly(clientUserFields())
  && validUser(request.resource.data) && isServerTime('createdAt');
allow update: if isOwner(userId) && emailMatchesToken()
  && changed().hasOnly(clientUserFields().removeAll(['createdAt']))
  && validUser(request.resource.data);
```

- `isOwner(userId)`: you can only write **your** document (`uid() == userId`).
- `emailMatchesToken()`: the `email` field must equal the email in the token. A Facebook user **without** an email breaks this check; auth doc 05 adjusts it.
- `isServerTime('createdAt')`: you must send `FieldValue.serverTimestamp()`, not a phone date.

**Rules are not filters.** A query must ask only for allowed documents. `collection("users").get()` is denied as a whole even though your own document is in it.

**After sign-out**, any open listener on `users/{uid}` gets `PERMISSION_DENIED` (no `request.auth` anymore). Cancel listeners before signing out.

### 8.1 Debugging `PERMISSION_DENIED`

1. **Rules Playground** (console → Firestore → Rules → "Rules Playground"): choose `create`/`update`, the path `/users/<uid>`, "Authenticated" with that uid and email, paste the JSON. It highlights the line that fails.
2. **Emulator** (auth doc 05): the Emulator UI → Firestore → "Requests" lists every request with the rule evaluation.
3. Common causes for us: an extra field not in `hasOnly`, `createdAt` as a phone date, `email` different from the token's (letter case!), `languageCode` not in `['ar','en','fr']`.

---

## 9. Every error code

Every Firestore failure is a `FirebaseFirestoreException` with a `.code` (`FirebaseFirestoreException.Code`). Our `AppFirebaseExceptionMapper.mapFirestore` has **no `else`**: a new code in a future SDK stops compilation until you decide.

| Code | When it happens in practice | `AppException.Firestore.*` | `AppFailure` | Retry? | Toast |
|---|---|---|---|---|---|
| `OK` | Never thrown | `Unexpected` | `Unknown` (reported) | — | "Something went wrong. Please try again." |
| `CANCELLED` | Operation cancelled (usually by the SDK during shutdown) | `Cancelled` | `Unknown` (reported) | no | same |
| `UNKNOWN` | Server error without detail | `Unknown` | `Unknown` (reported) | no | same |
| `INVALID_ARGUMENT` | Bad value: nested arrays, doc > 1 MiB, invalid field name | `InvalidArgument` | `Unknown` (reported) | no | same |
| `DEADLINE_EXCEEDED` | Server too slow, long transaction | `DeadlineExceeded` | `Network.ServiceUnavailable` | **yes** | "The service is temporarily unavailable. Please try again later." |
| `NOT_FOUND` | `update()` on a missing doc; database not created (today's console state!) | `NotFound` | `Data.NotFound` | no | "We couldn't find what you were looking for." |
| `ALREADY_EXISTS` | Create of an existing doc (only with explicit "create" semantics) | `AlreadyExists` | `Data.AlreadyExists` | no | "This item already exists." |
| `PERMISSION_DENIED` | A rule said no; listener after sign-out; App Check enforced without a token | `PermissionDenied` | `Data.PermissionDenied` | no | "You don't have permission to do this." |
| `RESOURCE_EXHAUSTED` | Quota exceeded (Spark daily limit), too many writes to one doc | `ResourceExhausted` | `Network.RateLimited` | no (wait) | "Too many attempts. Please wait a moment and try again." |
| `FAILED_PRECONDITION` | Query needs a **composite index** (the message contains a link to create it), or transaction preconditions | `FailedPrecondition` | `Unknown` (reported) | no | "Something went wrong…" |
| `ABORTED` | Transaction lost a race 5 times | `Aborted` | `Data.Conflict` | **yes** | "This was changed elsewhere. Please refresh and try again." |
| `OUT_OF_RANGE` | Query cursor out of range | `OutOfRange` | `Unknown` (reported) | no | "Something went wrong…" |
| `UNIMPLEMENTED` | Feature not supported by this backend/emulator | `Unimplemented` | `Unknown` (reported) | no | same |
| `INTERNAL` | Server bug | `Internal` | `Unknown` (reported) | no | same |
| `UNAVAILABLE` | Offline with no cache; transaction offline; server down | `Unavailable` | `Network.ServiceUnavailable` | **yes** | "The service is temporarily unavailable…" |
| `DATA_LOSS` | Unrecoverable data corruption | `DataLoss` | `Unknown` (reported) | no | "Something went wrong…" |
| `UNAUTHENTICATED` | The ID token was rejected (account deleted, session revoked) | `Unauthenticated` | `Auth.SessionExpired` | no | "Your session has expired. Please log in again." |

"Retry?" is `AppFailure.isRetryable` from `AppFailure.kt` (`NoConnection`, `ServiceUnavailable`, `Conflict`).

### 9.1 Non-Firestore exceptions you can still hit

| Exception | Cause | Our mapping |
|---|---|---|
| `IllegalArgumentException` | Invalid path (empty uid, odd segments), unsupported value type in a map (e.g. a `Uri`) | `Unexpected` → `Unknown`, reported |
| `IllegalStateException` | Settings or `useEmulator` after first use; read after write in a transaction | `Unexpected` → `Unknown`, reported |
| `RuntimeException` from `toObject` | Missing no-arg constructor, field type mismatch | `Unexpected` → `Unknown`, reported |
| `CancellationException` | Coroutine cancelled (screen closed, `withTimeoutOrNull`) | **Re-thrown** by `guardException` / `guardFailure`. Never turned into a failure |

> **Today's console state:** Firestore is **not created** (00 § 2). Every Firestore call would fail (`NOT_FOUND` / `FAILED_PRECONDITION` depending on the call). Create the database in auth doc 01 Part A before running auth doc 02 Part E's code.

---

## 10. What it costs

| Operation | Billed as |
|---|---|
| `get()` of one document (server) | 1 read (also when it doesn't exist) |
| `get(Source.CACHE)` | 0 (served from the phone) |
| Listener | 1 read per document on start, then 1 per change. Re-billed if it reconnects after > 30 min offline |
| `set` / `update` / `delete` | 1 write (or delete) per document |
| Transaction | its reads + its writes |
| Our sign-in sync | 1 read + 1 write (user) + 1 write (device) |

**Spark plan, daily free quota:** 50,000 reads, 20,000 writes, 20,000 deletes, plus 1 GiB stored. When exceeded on Spark, requests fail with `RESOURCE_EXHAUSTED` until the next day (Pacific time). The auth screens use a tiny fraction of this.

---

## Check

- [ ] I can draw the path `users/{uid}/devices/{installationId}` and say which parts are collections and which are documents.
- [ ] I know integers come back as `Long`.
- [ ] I know why settings and `useEmulator` must be applied inside the `@Singleton` provider.
- [ ] I can explain the difference between `set`, `set(merge)` and `update`, and when `update` fails.
- [ ] I can explain why `set(...).await()` hangs offline and why `withTimeoutOrNull` does not lose the write.
- [ ] I can explain the users transaction: why it reads first, why it may run more than once, why it's safe to repeat.
- [ ] I know three causes of `PERMISSION_DENIED` and how to find the failing rule.
- [ ] I know which error codes are retryable in our app and which are reported as bugs.
- [ ] I know Firestore must be created in the console before any of this runs.