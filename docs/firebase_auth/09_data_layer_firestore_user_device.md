# 09: Data Layer, Firestore (`users/{uid}`, `devices`) and DI

> **Coding?** Follow [doc 18](18_build_guide_tdd.md) Part D: same code, in order, with a unit test after each file. This doc explains the why. One difference: there, only `users/{uid}` is built; the device document comes later (doc 18 "Later").

**You write:** `data/mapper/UserFirestoreMapper.kt`, `data/datasource/remote/UserRemoteDataSource.kt`, `data/repository/UserRepositoryImpl.kt`, `data/device/DeviceInfoProvider.kt`, `data/datasource/remote/DeviceRemoteDataSource.kt`, `data/repository/DeviceRepositoryImpl.kt`, `di/AuthModule.kt` (complete).
**Read first:** doc 04 (writes, transactions, offline), and the schema in [../firebase/04_customer_collections.md § 1](../firebase/04_customer_collections.md#1-usersuid-extended) and the auth guide's devices table (repeated in § 9.4 below).

What the auth screens write:

```
users/{uid}                                   created on first sign-in, synced on every later one
   email, displayName, firstName, lastName, photoUrl, authProviders, languageCode,
   marketingNotificationsEnabled, createdAt, updatedAt, lastLoginAt
users/{uid}/devices/{installationId}          one per app install, deleted on sign-out
   platform, deviceName, manufacturer, model, osVersion, sdkInt,
   appVersionName, appVersionCode, languageCode, timeZone, updatedAt   (fcmToken: later, push feature)
```

Server-only fields (`tier`, `referralCode`, `freeDeliveriesLeft`…) are **not** written by the app. The Cloud Function `onUserCreated` adds them later (Blaze plan). Until then they are simply missing, and code that reads them must use defaults.

---

## Step 9.1: `UserFirestoreMapper`: field names and maps

`features/auth/data/mapper/UserFirestoreMapper.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.mapper

import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.google.firebase.firestore.FieldValue

/** Field names of users/{uid}. Must match the whitelist in firestore.rules (doc 16). */
object UserFields {
    const val EMAIL = "email"
    const val DISPLAY_NAME = "displayName"
    const val FIRST_NAME = "firstName"
    const val LAST_NAME = "lastName"
    const val PHOTO_URL = "photoUrl"
    const val AUTH_PROVIDERS = "authProviders"
    const val LANGUAGE_CODE = "languageCode"
    const val MARKETING_NOTIFICATIONS_ENABLED = "marketingNotificationsEnabled"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
    const val LAST_LOGIN_AT = "lastLoginAt"
}

/** Rule limits (validUser in firestore.rules). Longer values would make the whole write fail. */
private const val MAX_NAME_LENGTH = 50
private const val MAX_DISPLAY_NAME_LENGTH = 101

/** The full document, written once when users/{uid} doesn't exist yet. */
fun AuthUser.toNewUserDocument(languageCode: String, profile: NewUserProfile): Map<String, Any?> =
    buildMap {
        putAll(toSyncFields(languageCode))
        put(UserFields.DISPLAY_NAME, displayName?.take(MAX_DISPLAY_NAME_LENGTH))
        put(UserFields.FIRST_NAME, profile.firstName?.take(MAX_NAME_LENGTH))
        put(UserFields.LAST_NAME, profile.lastName?.take(MAX_NAME_LENGTH))
        put(UserFields.PHOTO_URL, photoUrl)
        put(UserFields.MARKETING_NOTIFICATIONS_ENABLED, profile.marketingOptIn)
        put(UserFields.CREATED_AT, FieldValue.serverTimestamp())
    }

/** What Auth owns and may change between sign-ins. Never names or photo (Edit profile owns them). */
fun AuthUser.toSyncFields(languageCode: String): Map<String, Any?> = buildMap {
    // Omitted, not null, when unknown: the rule compares it with the token's email.
    email?.let { put(UserFields.EMAIL, it) }
    put(UserFields.AUTH_PROVIDERS, providerIds)
    put(UserFields.LANGUAGE_CODE, languageCode)
    put(UserFields.UPDATED_AT, FieldValue.serverTimestamp())
    put(UserFields.LAST_LOGIN_AT, FieldValue.serverTimestamp())
}
```

### Why maps and not a `data class UserDto`?

| Need | `Map<String, Any?>` | data class |
|---|---|---|
| Write only **some** fields (sync) | ✓ just the keys you put | ✗ writes every property (would erase `firstName` with `null`) |
| `FieldValue.serverTimestamp()` | ✓ any value | needs `@ServerTimestamp` + `Date?` field, null on create only |
| Match the rules' `hasOnly([...])` whitelist exactly | ✓ you see every key | ✗ a new property silently adds a key → `PERMISSION_DENIED` |
| Reading a document | clumsy | ✓ `toObject<UserDto>()` |

So: **maps to write, data classes to read**. Profile reading (Home greeting, Account) comes with those features.

### Line by line

| Code | Why |
|---|---|
| `object UserFields` | One spelling per field. A typo would create a new field the rules reject |
| `buildMap { }` | Standard-library builder: a read-only `Map` built with `put` calls |
| `putAll(toSyncFields(...))` | The new document is "sync fields + creation-only fields". No duplicated keys |
| `.take(50)` | `"Amira Ben Salah …"` longer than the rule's limit would make the **whole** create fail with `PERMISSION_DENIED`. Truncating a name is better than having no profile |
| `FieldValue.serverTimestamp()` | A placeholder the **server** replaces with its own time. The rule `createdAt == request.time` only passes with this, never with a phone clock |
| `email?.let { put(...) }` | Facebook users may have no email. Writing `"email": null` fails the rule's email check. Leaving the key out lets the fixed rule in doc 16 accept it |

---

## Step 9.2: `UserRemoteDataSource`, the transaction

`features/auth/data/datasource/remote/UserRemoteDataSource.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.datasource.remote

import com.example.dukkanapp.core.error.guard.guardException
import com.example.dukkanapp.core.firebase.FirestorePaths
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/** The only class that reads or writes users/{uid}. */
class UserRemoteDataSource @Inject constructor(
    private val firestore: FirebaseFirestore,
) {
    /**
     * Creates the document when it's missing, otherwise updates [syncFields] only.
     * In a transaction, so two devices signing in at once can't both "create".
     */
    suspend fun createOrUpdate(
        uid: String,
        newDocument: Map<String, Any?>,
        syncFields: Map<String, Any?>,
    ) {
        guardException {
            val ref = userDocument(uid)
            firestore.runTransaction { transaction ->
                val exists = transaction.get(ref).exists()
                if (exists) transaction.update(ref, syncFields) else transaction.set(ref, newDocument)
                null
            }.await()
        }
    }

    private fun userDocument(uid: String): DocumentReference =
        firestore.collection(FirestorePaths.USERS).document(uid)
}
```

### Line by line

| Code | What it does | Why |
|---|---|---|
| `firestore.collection("users").document(uid)` | Builds a **reference** (a path). No network | The doc id is the Auth `uid`, so the rule `isOwner(userId)` is just `request.auth.uid == userId` |
| `firestore.runTransaction { transaction -> … }` | Runs the block on a background thread, **on the server's latest data**. If the document changed meanwhile, Firestore re-runs the block (up to 5 times) | Read-then-write must be atomic |
| `transaction.get(ref)` | Reads inside the transaction. **All reads must come before any write** | Firestore's transaction rule, otherwise `IllegalStateException` |
| `.exists()` | `false` when the document was never created | First sign-in, **or** a previous create that never reached the server: it heals itself (D3) |
| `transaction.update(ref, syncFields)` | Changes only these keys, keeps the rest | `update` on an existing doc can't touch `createdAt` (rule: `createdAt` may never change) |
| `transaction.set(ref, newDocument)` | Writes the full new document | The rule's `create` branch: `hasOnly`, `emailMatchesToken`, `createdAt == request.time` |
| `null` at the end | The block's return value becomes the `Task` result | We need no result. `null` avoids returning the `Transaction` object |
| `.await()` | Suspends until the server commits | A transaction needs the network. Offline it fails (`UNAVAILABLE`), and `SyncSignedInUserUseCase` ignores that and retries next sign-in |

### What it can throw (after `guardException`)

| `AppException` | When |
|---|---|
| `Firestore.PermissionDenied` | Rules reject the write: a key not in the whitelist, a name over 50 chars, email ≠ token email, rules not deployed, or signed out |
| `Firestore.Unavailable` | Offline, or Firestore was never **created** in the console (doc 02 § 3) |
| `Firestore.Aborted` | Lost 5 races in a row (practically never for one user doc) |
| `Firestore.Unauthenticated` | The token is invalid (e.g. account deleted) |
| `Unexpected` | `IllegalArgumentException` from an empty `uid` path (a bug, reported) |

---

## Step 9.3: `UserRepositoryImpl`

`features/auth/data/repository/UserRepositoryImpl.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.core.error.guard.guardFailure
import com.example.dukkanapp.core.error.mapper.AppFailureMapper
import com.example.dukkanapp.features.auth.data.datasource.remote.UserRemoteDataSource
import com.example.dukkanapp.features.auth.data.mapper.toNewUserDocument
import com.example.dukkanapp.features.auth.data.mapper.toSyncFields
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.features.auth.domain.repository.UserRepository
import javax.inject.Inject

class UserRepositoryImpl @Inject constructor(
    private val remote: UserRemoteDataSource,
    private val failureMapper: AppFailureMapper,
) : UserRepository {

    override suspend fun createOrSyncProfile(
        user: AuthUser,
        languageCode: String,
        newProfile: NewUserProfile?,
    ): EmptyResult = failureMapper.guardFailure {
        // A first Google/Facebook sign-in has no form: names come from the provider.
        val profile = newProfile ?: NewUserProfile.fromFullName(user.displayName)
        remote.createOrUpdate(
            uid = user.uid,
            newDocument = user.toNewUserDocument(languageCode, profile),
            syncFields = user.toSyncFields(languageCode),
        )
    }
}
```

**Why build both maps every time?** The repository can't know which branch the transaction will take (only the server knows if the doc exists). Building a small map is free. A second round trip to ask first would not be.

---

## Step 9.4: `DeviceInfoProvider`: an Adapter over Android APIs

`features/auth/data/device/DeviceInfoProvider.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.device

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.example.dukkanapp.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.TimeZone
import javax.inject.Inject

/** What we store about this install in users/{uid}/devices/{installationId}. */
data class DeviceInfo(
    val platform: String,
    val deviceName: String,
    val manufacturer: String,
    val model: String,
    val osVersion: String,
    val sdkInt: Int,
    val appVersionName: String,
    val appVersionCode: Int,
    val timeZone: String,
)

/** Interface so the data source can be tested with a fixed DeviceInfo. */
interface DeviceInfoProvider {
    fun current(): DeviceInfo
}

class AndroidDeviceInfoProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : DeviceInfoProvider {

    override fun current(): DeviceInfo = DeviceInfo(
        platform = PLATFORM,
        deviceName = userDeviceName() ?: "${Build.MANUFACTURER} ${Build.MODEL}",
        manufacturer = Build.MANUFACTURER,
        model = Build.MODEL,
        osVersion = Build.VERSION.RELEASE,
        sdkInt = Build.VERSION.SDK_INT,
        appVersionName = BuildConfig.VERSION_NAME,
        appVersionCode = BuildConfig.VERSION_CODE,
        timeZone = TimeZone.getDefault().id,
    )

    /** The name set in Settings → About phone (Android 7.1+). May be personal: owner-only data. */
    private fun userDeviceName(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
                ?.takeIf { it.isNotBlank() }
        } else {
            null
        }

    private companion object {
        const val PLATFORM = "android"
    }
}
```

| Code | Why |
|---|---|
| Interface + Android implementation | **Adapter** pattern + DIP: the data source depends on `DeviceInfoProvider`, not on `android.os.Build` (which you can't set in a unit test) |
| `@ApplicationContext` | Hilt's qualifier for the `Application` context. Never inject an Activity context into a singleton (memory leak) |
| `SDK_INT >= N_MR1` | `Settings.Global.DEVICE_NAME` exists from API 25. Our `minSdk` is 24 |
| `BuildConfig.VERSION_NAME / VERSION_CODE` | From `defaultConfig` in Gradle. Lets the server avoid pushes to app versions that can't open a screen |
| `TimeZone.getDefault().id` | `"Africa/Tunis"`: send pushes at a sensible local hour |

---

## Step 9.5: `DeviceRemoteDataSource`

`features/auth/data/datasource/remote/DeviceRemoteDataSource.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.datasource.remote

import com.example.dukkanapp.core.error.guard.guardException
import com.example.dukkanapp.core.firebase.FirestorePaths
import com.example.dukkanapp.features.auth.data.device.DeviceInfo
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.installations.FirebaseInstallations
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/** users/{uid}/devices/{installationId}: one document per app install. */
class DeviceRemoteDataSource @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val installations: FirebaseInstallations,
) {
    /** Stable for the life of this install; a reinstall or "clear data" gives a new one. */
    suspend fun installationId(): String = guardException { installations.id.await() }

    /** merge: keeps fcmToken, which the push feature writes separately. */
    suspend fun upsert(uid: String, installationId: String, info: DeviceInfo, languageCode: String) {
        guardException {
            deviceDocument(uid, installationId)
                .set(info.toFirestoreFields(languageCode), SetOptions.merge())
                .await()
        }
    }

    suspend fun delete(uid: String, installationId: String) {
        guardException { deviceDocument(uid, installationId).delete().await() }
    }

    private fun deviceDocument(uid: String, installationId: String): DocumentReference =
        firestore.collection(FirestorePaths.USERS).document(uid)
            .collection(FirestorePaths.DEVICES).document(installationId)

    private fun DeviceInfo.toFirestoreFields(languageCode: String): Map<String, Any> = mapOf(
        "platform" to platform,
        "deviceName" to deviceName,
        "manufacturer" to manufacturer,
        "model" to model,
        "osVersion" to osVersion,
        "sdkInt" to sdkInt,
        "appVersionName" to appVersionName,
        "appVersionCode" to appVersionCode,
        "languageCode" to languageCode,
        "timeZone" to timeZone,
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}
```

| Code | Why |
|---|---|
| `installations.id.await()` | `FirebaseInstallations.getId()` returns a `Task<String>`. Unlike `ANDROID_ID`, it isn't shared across apps and isn't copied to a new phone by backup |
| `set(..., SetOptions.merge())` | Creates the doc if missing, otherwise overwrites **only these keys**. A plain `set` would erase `fcmToken` |
| No transaction here | Nothing to check first: "write these values" is the same whether the doc exists or not. A merge-set also **works offline** (queued), unlike a transaction |
| Device mapper is private here | Only this class needs it, so it doesn't need its own file |
| `delete()` | Sign-out: this phone stops receiving this customer's pushes |

### Optional: map `FirebaseInstallationsException`

`installations.id` throws `FirebaseInstallationsException`, which our mapper doesn't know, so it becomes `Unexpected` (reported). Only the device sync is affected (best effort), so this is optional. To classify it, in `AppFirebaseExceptionMapper.map` add before `else`:

```kotlin
        is FirebaseInstallationsException -> when (throwable.status) {
            FirebaseInstallationsException.Status.UNAVAILABLE -> AppException.Network.NoConnection(throwable)
            FirebaseInstallationsException.Status.TOO_MANY_REQUESTS -> AppException.Network.TooManyRequests(throwable)
            else -> AppException.Unexpected(throwable) // BAD_CONFIG: wrong google-services.json
        }
```

(import `com.google.firebase.installations.FirebaseInstallationsException`)

---

## Step 9.6: `DeviceRepositoryImpl`

`features/auth/data/repository/DeviceRepositoryImpl.kt`:

```kotlin
package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.core.error.guard.guardFailure
import com.example.dukkanapp.core.error.mapper.AppFailureMapper
import com.example.dukkanapp.features.auth.data.datasource.remote.DeviceRemoteDataSource
import com.example.dukkanapp.features.auth.data.device.DeviceInfoProvider
import com.example.dukkanapp.features.auth.domain.repository.DeviceRepository
import javax.inject.Inject

class DeviceRepositoryImpl @Inject constructor(
    private val remote: DeviceRemoteDataSource,
    private val deviceInfoProvider: DeviceInfoProvider,
    private val failureMapper: AppFailureMapper,
) : DeviceRepository {

    override suspend fun registerCurrentDevice(uid: String, languageCode: String): EmptyResult =
        failureMapper.guardFailure {
            remote.upsert(
                uid = uid,
                installationId = remote.installationId(),
                info = deviceInfoProvider.current(),
                languageCode = languageCode,
            )
        }

    override suspend fun unregisterCurrentDevice(uid: String): EmptyResult =
        failureMapper.guardFailure { remote.delete(uid, remote.installationId()) }
}
```

---

## Step 9.7: `AuthModule`, all bindings

`features/auth/di/AuthModule.kt`:

```kotlin
package com.example.dukkanapp.features.auth.di

import com.example.dukkanapp.features.auth.data.device.AndroidDeviceInfoProvider
import com.example.dukkanapp.features.auth.data.device.DeviceInfoProvider
import com.example.dukkanapp.features.auth.data.repository.AuthRepositoryImpl
import com.example.dukkanapp.features.auth.data.repository.DeviceRepositoryImpl
import com.example.dukkanapp.features.auth.data.repository.SessionRepositoryImpl
import com.example.dukkanapp.features.auth.data.repository.UserRepositoryImpl
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.DeviceRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import com.example.dukkanapp.features.auth.domain.repository.UserRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AuthModule {

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindUserRepository(impl: UserRepositoryImpl): UserRepository

    @Binds
    @Singleton
    abstract fun bindDeviceRepository(impl: DeviceRepositoryImpl): DeviceRepository

    @Binds
    @Singleton
    abstract fun bindSessionRepository(impl: SessionRepositoryImpl): SessionRepository

    @Binds
    abstract fun bindDeviceInfoProvider(impl: AndroidDeviceInfoProvider): DeviceInfoProvider
}
```

| Code | Why |
|---|---|
| `@Binds` in an `abstract class` | "When someone asks for `AuthRepository`, give them `AuthRepositoryImpl`." No body: Hilt generates the code. Cheaper than `@Provides` |
| `@Singleton` on repositories | One instance for the app. They're stateless, but this avoids rebuilding the data-source chain for every ViewModel (same choice as `LanguageModule`) |
| No `@Singleton` on `DeviceInfoProvider` | Tiny and stateless. Its only user is already a singleton |
| Data sources and use cases need **no** binding | They are concrete classes with `@Inject constructor`. Hilt builds them directly |

### The graph Hilt builds for `LoginViewModel` (after doc 12)

```
LoginViewModel
 ├─ SignInWithEmailUseCase
 │   ├─ AuthRepository ──► AuthRepositoryImpl ─► AuthRemoteDataSource ─► FirebaseAuth (FirebaseModule)
 │   │                                          └► AppFailureMapper ─► DefaultFailureMapper ─► ErrorReporter
 │   ├─ SessionRepository ─► SessionRepositoryImpl ─► SessionLocalDataSource ─► DataStore (DataStoreModule)
 │   └─ SyncSignedInUserUseCase
 │       ├─ UserRepository ─► UserRepositoryImpl ─► UserRemoteDataSource ─► FirebaseFirestore
 │       ├─ DeviceRepository ─► DeviceRepositoryImpl ─► DeviceRemoteDataSource ─► Firestore + Installations
 │       │                                            └► DeviceInfoProvider ─► AndroidDeviceInfoProvider
 │       └─ LanguageRepository (LanguageModule)
 └─ SignInWithSocialUseCase (same branches)
```

---

## Step 9.8: Build

```bash
./gradlew :app:assembleDebug
```

Common Hilt errors:

| Error | Fix |
|---|---|
| `[Dagger/MissingBinding] UserRepository cannot be provided` | The `@Binds` line is missing in `AuthModule` |
| `[Dagger/DuplicateBindings] AuthRepository is bound multiple times` | An old module still binds it. Keep one |
| `cannot find symbol AuthRepositoryImpl_Factory` | Run a full build: KSP generates factories |

---

## Check

- [ ] `UserFields` matches the whitelist in doc 16 exactly.
- [ ] New document = sync fields + names + photo + opt-in + `createdAt`. Sync = email, providers, language, `updatedAt`, `lastLoginAt` only.
- [ ] Names truncated to the rule limits. `email` omitted when null.
- [ ] Transaction reads before it writes and returns `null`.
- [ ] Device doc written with `SetOptions.merge()`.
- [ ] `AuthModule` binds 4 repositories + `DeviceInfoProvider`.
- [ ] The app builds.
