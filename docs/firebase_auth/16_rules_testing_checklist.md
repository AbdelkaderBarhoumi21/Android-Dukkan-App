# 16: Security Rules, Testing and the Final Checklist

**You write:** the real rules for `users` and `devices` (replacing the temporary ones from doc 02 § 3), a few unit tests, then you run the full manual test matrix.

---

## 1. Rules for the auth screens

The full project rules live in [../firebase/07_security_rules.md](../firebase/07_security_rules.md). Until the other collections exist, publish **only** this part. It's the same `users`/`devices` block, so nothing changes when you later paste the full file.

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {

    function signedIn() { return request.auth != null; }
    function isOwner(userId) { return signedIn() && request.auth.uid == userId; }

    // Both absent (Facebook account without email) also matches: null == null.
    function emailMatchesToken() {
      return request.resource.data.get('email', null) == request.auth.token.get('email', null);
    }

    function changed() { return request.resource.data.diff(resource.data).affectedKeys(); }
    function isServerTime(field) { return request.resource.data[field] == request.time; }

    function optString(data, field, max) {
      return !(field in data) || data[field] == null
        || (data[field] is string && data[field].size() <= max);
    }

    match /users/{userId} {
      function clientUserFields() {
        return ['email', 'displayName', 'firstName', 'lastName', 'photoUrl', 'phoneNumber',
                'dateOfBirth', 'authProviders', 'languageCode', 'marketingNotificationsEnabled',
                'pushPrefs', 'whatsappOptIn', 'defaultAddressId', 'defaultPaymentMethod',
                'createdAt', 'updatedAt', 'lastLoginAt'];
      }
      function validUser(d) {
        return optString(d, 'firstName', 50) && optString(d, 'lastName', 50)
          && optString(d, 'displayName', 101)
          && (!('languageCode' in d) || d.languageCode in ['ar', 'en', 'fr'])
          && (!('authProviders' in d) || d.authProviders is list)
          && (!('marketingNotificationsEnabled' in d) || d.marketingNotificationsEnabled is bool);
      }

      allow read: if isOwner(userId);

      allow create: if isOwner(userId)
        && emailMatchesToken()
        && request.resource.data.keys().hasOnly(clientUserFields())
        && validUser(request.resource.data)
        && isServerTime('createdAt');

      allow update: if isOwner(userId)
        && emailMatchesToken()
        && changed().hasOnly(clientUserFields().removeAll(['createdAt']))
        && validUser(request.resource.data);

      allow delete: if false; // later: a deleteAccount Cloud Function

      match /devices/{installationId} {
        allow read, delete: if isOwner(userId);
        allow create, update: if isOwner(userId)
          && request.resource.data.keys().hasOnly([
               'platform', 'deviceName', 'manufacturer', 'model', 'osVersion', 'sdkInt',
               'appVersionName', 'appVersionCode', 'languageCode', 'timeZone',
               'fcmToken', 'updatedAt']);
      }
    }
  }
}
```

### What each rule protects

| Rule | Attack it stops | Client code that must match |
|---|---|---|
| `isOwner(userId)` | Reading or writing someone else's profile | Doc id = `uid` (doc 09) |
| `emailMatchesToken()` | Storing a fake email in your own profile (e.g. to receive someone else's order emails) | `toSyncFields` copies `AuthUser.email`, or omits it when `null` |
| `.get('email', null)` on both sides | — | A Facebook user without email: `null == null` → allowed. With the old `data.email == token.email`, reading a missing key **errors**, and an error in a rule means **deny** |
| `keys().hasOnly([...])` on create | Adding `tier: "gold"` or `walletBalance` | `UserFields` (doc 09) must be a subset of this list |
| `changed().hasOnly([...] − createdAt)` on update | Rewriting `createdAt`, adding server fields later | The transaction's `update` only sends sync fields |
| `isServerTime('createdAt')` | Backdating an account | `FieldValue.serverTimestamp()` |
| `optString(…, 50)` | Huge documents, abuse | `.take(50)` in the mapper |
| `allow delete: if false` | A hacked app wiping profiles | — |
| Device `hasOnly` | Junk fields on device docs | `toFirestoreFields` in `DeviceRemoteDataSource` |

### Deploy

Either paste into **Console → Firestore → Rules → Publish**, or (better: versioned in git) put it in `firebase/firestore.rules` and run:

```bash
firebase deploy --only firestore:rules
```

> **Update the full rules file too.** `emailMatchesToken()` in [../firebase/07_security_rules.md](../firebase/07_security_rules.md) already uses the `.get('email', null)` version.

### Debug a `PERMISSION_DENIED`

1. Logcat: our `ErrorReporter` doesn't report it (it's a mapped `Data.PermissionDenied`), so add a temporary `Log.d` in `UserRemoteDataSource` or use the emulator (below).
2. Console → Firestore → Rules → **Rules Playground**: simulate a `create` on `/users/{uid}` with authentication, paste your document as JSON. It highlights the line that failed.
3. Most common causes: a new field not in `clientUserFields()`, a name over 50 characters, the token email differing in case from the stored one.

---

## 2. Run against the Firebase Emulator Suite

The emulators run Auth and Firestore on your laptop: free, resettable, and the UI shows every rule evaluation.

```bash
# once
npm install -g firebase-tools
firebase login
firebase init emulators          # pick Auth (9099) and Firestore (8080), UI on

# every time
firebase emulators:start --import=./seed --export-on-exit
```

1. Set `USE_FIREBASE_EMULATORS` to `true` in the **debug** build type (doc 06).
2. Run the app on the Android **emulator** (`10.0.2.2` = your laptop). On a real phone, use your laptop's LAN IP in `FirebaseModule` and allow cleartext traffic for it in a debug-only network security config.
3. Open `http://localhost:4000`:
   - **Authentication** tab: users you create, and a link per verification/reset email (the emulator doesn't send real emails; click the link in the emulator log to "verify").
   - **Firestore** tab: the `users` documents. Rule denials appear in the **Requests** tab with the failing line.

**What the emulator can't do:** real Google/Facebook sign-in (the emulator accepts fake tokens, but Credential Manager still returns a real Google token that the emulator can't verify the same way). Test social sign-in against the real project.

---

## 3. Unit tests (JVM, no Firebase)

Because the domain depends on interfaces, use cases and ViewModels are testable with small fakes. Add to `gradle/libs.versions.toml` under `[libraries]`:

```toml
kotlinx-coroutines-test = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-test", version.ref = "coroutines" }
```

and to `app/build.gradle.kts`:

```kotlin
    testImplementation(libs.kotlinx.coroutines.test)
```

### 3.1 A fake repository

`app/src/test/java/com/example/dukkanapp/features/auth/fakes/FakeAuthRepository.kt`:

```kotlin
class FakeAuthRepository(
    var signInResult: AppResult<AuthUser> = AppResult.Success(testUser()),
) : AuthRepository {
    override var currentUser: AuthUser? = null
    var signInCalls = 0

    override suspend fun signInWithEmail(email: String, password: String): AppResult<AuthUser> {
        signInCalls++
        return signInResult.also { result -> if (result is AppResult.Success) currentUser = result.data }
    }

    override suspend fun signUpWithEmail(email: String, password: String, displayName: String) = signInResult
    override suspend fun signInWithSocial(credential: SocialCredential) =
        AppResult.Success(SignInOutcome(testUser(), isNewUser = false))
    override suspend fun sendEmailVerification(languageCode: String): EmptyResult = AppResult.Success(Unit)
    override suspend fun reloadCurrentUser(): AppResult<AuthUser> = signInResult
    override suspend fun sendPasswordResetEmail(email: String, languageCode: String): EmptyResult = AppResult.Success(Unit)
    override fun signOut() { currentUser = null }
}

fun testUser(
    providerIds: List<String> = listOf(AuthProvider.PASSWORD),
    isEmailVerified: Boolean = true,
) = AuthUser(
    uid = "uid-1",
    email = "amira@example.com",
    displayName = "Amira Ben Salah",
    photoUrl = null,
    isEmailVerified = isEmailVerified,
    providerIds = providerIds,
)
```

### 3.2 Tests worth writing first

| Test | Proves |
|---|---|
| `AuthUser.needsEmailVerification` is `true` only for `["password"]` + unverified | Decision D1 (Facebook users never blocked) |
| `NewUserProfile.fromFullName("  Amira   Ben Salah ")` → `("Amira", "Ben Salah")`, `fromFullName("")` → `(null, null)` | Name parsing |
| `SignInWithEmailUseCase`: on failure, `SessionRepository.setRememberMe` is **not** called | Failed login doesn't change the stored preference |
| `SignUpWithEmailUseCase`: email send fails → still `Success` with `verificationEmailSent = false` | Decision D2 |
| `GetSessionStateUseCase`: unverified password user → `EmailNotVerified` | App start routing |
| `LoginViewModel`: `LoginClicked` twice quickly → `signInCalls == 1` | Double-tap guard |
| `LoginViewModel`: `SocialSignInFinished(Cancelled)` → `socialInProgress == null`, no effect | Cancel isn't an error |

Example:

```kotlin
class AuthUserTest {
    @Test
    fun `facebook user with unverified email does not need verification`() {
        val user = testUser(providerIds = listOf(AuthProvider.FACEBOOK), isEmailVerified = false)
        assertFalse(user.needsEmailVerification)
    }

    @Test
    fun `password-only unverified user needs verification`() {
        val user = testUser(providerIds = listOf(AuthProvider.PASSWORD), isEmailVerified = false)
        assertTrue(user.needsEmailVerification)
    }
}
```

ViewModel tests need `Dispatchers.setMain(StandardTestDispatcher())` in `@Before` and `Dispatchers.resetMain()` in `@After`, because `viewModelScope` uses `Dispatchers.Main`.

---

## 4. Full manual test matrix (real project, real device)

Run in this order. Each row assumes the previous ones passed.

| # | Screen | Action | Expected app | Expected console |
|---|---|---|---|---|
| 1 | 02.3 | Sign up with a new email | 02.6, countdown 0:60 | Auth user ✉, `users/{uid}` with names, `devices/{id}` |
| 2 | 02.6 | "I've verified" without clicking | 02.7 red box | — |
| 3 | mail | Click the link, return to app | 02.5 "You're all set, Amira!" | Auth user: email verified |
| 4 | — | Kill + reopen | Home | — |
| 5 | — | Sign out (debug button) | Welcome | `devices/{id}` deleted |
| 6 | 02.2 | Wrong password | "Incorrect email or password" | — |
| 7 | 02.2 | Right password, box unticked, kill + reopen | Welcome | device doc deleted on start |
| 8 | 02.4 | Reset → set new password in browser → log in | Home | — |
| 9 | 02.1 | Google, new account | 02.5 with Google first name | Auth user G, `users/{uid}` `authProviders: ["google.com"]` |
| 10 | 02.1 | Google, same account again | Home | `lastLoginAt` updated |
| 11 | 02.1 | Facebook, new account | 02.5 | Auth user f |
| 12 | 02.1 | Facebook with an email used by an email/password account | toast "An account already exists…" | no new user |
| 13 | any | Airplane mode on each action | "No internet connection…" | — |
| 14 | 02.6 | Disable the user in console, tap "I've verified" | toast + Welcome | — |
| 15 | all | Switch the app to Arabic, sign up | Verification email in Arabic, RTL screens | `languageCode: "ar"` |

---

## 5. Final checklist (whole folder)

**Console (doc 02)**
- [ ] Firestore created in `europe-west1`. Rules from § 1 published.
- [ ] SHA-1 + SHA-256 (debug now, release + Play signing before publishing).
- [ ] Email/Password, Google, Facebook enabled. `google-services.json` re-downloaded after Google.
- [ ] Templates: sender "Dukkan", subjects, languages.
- [ ] Meta app: Android platform, key hashes, redirect URI, Live before release.

**Code**
- [ ] Docs 06–09: core, domain, data, DI. The app builds.
- [ ] Docs 10–13: no `TODO(firebase)` left (`grep -rn "TODO(firebase)" app/src`).
- [ ] Docs 14–15: no `TODO(social-login)` left.
- [ ] No ViewModel imports `com.google.firebase`, `androidx.credentials` or `com.facebook`.
- [ ] No domain file imports `android.*`.
- [ ] No secret (App Secret, service account) in the repo.

**Behaviour**
- [ ] Matrix § 4 rows 1–15 pass.
- [ ] Unit tests § 3.2 pass (`./gradlew :app:testDebugUnitTest`).

**Before release**
- [ ] `USE_FIREBASE_EMULATORS` is `false` in release.
- [ ] Release SHA keys in Firebase, release key hash in Meta.
- [ ] Privacy policy URL and Terms URL (`AppLinks`) are real pages: Google's consent screen and Meta's Live mode require them.
- [ ] (Later) App Check with Play Integrity ([../firebase/01_project_setup.md § 2.3](../firebase/01_project_setup.md#23-app-check-install-in-dukkanapplicationoncreate)).

---

## 6. What comes after auth

| Next | Needs | Doc |
|---|---|---|
| `onUserCreated` (welcome gift, `freeDeliveriesLeft`, `WELCOME15`) for 02.5 | Blaze plan + Cloud Functions | [../firebase/09_cloud_functions.md](../firebase/09_cloud_functions.md) |
| Push tokens (`fcmToken` in the device doc) | `firebase-messaging` | [../firebase/10_fcm_push_notifications.md](../firebase/10_fcm_push_notifications.md) |
| Account → Log out (Google/Facebook session clearing) | Account feature | docs 12 § 3, 14 § 7, 15 § 7 |
| Account linking (Facebook + existing email) | `linkWithCredential` | doc 15 § 8.2 |
