# 02: Console Setup (Firebase, Google Cloud, Meta)

**You write no Kotlin in this doc.** You click through three consoles so that the code in docs 06–15 has something to talk to.

Project: **`dukkan-app-cc6ef`** ("Dukkan App"), Android app **`com.example.dukkanapp`**, plan **Spark**.

State on 2026-11-30 (see [00 § 2](00_README.md#2-what-the-console-looks-like-today-checked-2026-11-30)): Email/Password on, Google and Facebook off, no SHA, Firestore not created, default email templates.

> Console labels change from time to time. If a label below doesn't match exactly, look for the closest one in the same area. The goal of each step is written next to it.

---

## Step 1: Public name and support email (nothing to click yet)

On this project, **Project settings → General** has **no** "Public-facing name" or "Support email" field (checked 2026-12-01). It only shows Project name, Project ID, Project number and Environment.

Firebase asks for both in the **form that enables Google sign-in**. So the order is:

1. **Step 2:** add the SHA fingerprints.
2. **Step 4.2:** enable Google, and type the name and email there.

| Value | Set it to | Why |
|---|---|---|
| Public-facing name | `Dukkan` (today: `project-972927315033`) | It's `%APP_NAME%` in every email Firebase sends (verify, reset) |
| Support email | your account (or a team address later) | Users can see it on Google's sign-in screen. **Required** to enable Google |

**If you skip it:** emails say "Verify your email for project-972927315033".

> "Project name" (`Dukkan App`) is a different thing: it's the name **you** see in the console, not the one users see.

---

## Step 2: SHA-1 and SHA-256 fingerprints

**Where:** Project settings → General → **Your apps** → *Dukkan App (com.example.dukkanapp)* → **Add fingerprint**.

### 2.1 Get the debug fingerprints

From the repo root:

```bash
./gradlew signingReport
```

Look for `Variant: debug` → `SHA1:` and `SHA-256:`.

Or directly from the keystore:

```bash
keytool -list -v \
  -keystore ~/.android/debug.keystore \
  -alias androiddebugkey \
  -storepass android -keypass android
```

| Flag | Meaning |
|---|---|
| `-list -v` | Print the certificate, verbose (shows the fingerprints) |
| `-keystore` | The debug keystore Android Studio created |
| `-alias androiddebugkey` | The key inside it |
| `-storepass` / `-keypass android` | The default debug passwords (public, not secrets) |

### 2.2 Add both

Click **Add fingerprint**, paste the SHA-1, save. Repeat for the SHA-256.

**Why both:** SHA-1 is what Google sign-in matches today. SHA-256 is used by App Check (Play Integrity) and App Links. Adding both now saves a trip later.

**Later (before release):** add the **upload key** SHA and the **Play App Signing** SHA (Play Console → your app → App integrity → App signing). Users install the Play-signed APK, so without that one Google sign-in works in debug but fails in production.

**If you skip it:** Google sign-in fails with a developer-configuration error (doc 14 § errors). Each new computer you build on needs its own debug SHA added.

---

## Step 3: Create Cloud Firestore

**Where:** Build → **Firestore Database** → **Create database**.

| Choice | Pick | Why |
|---|---|---|
| Edition (if asked) | **Standard** | The normal Firestore. Enterprise/MongoDB-compatible is not what our docs use |
| Database ID | `(default)` | The SDK's `Firebase.firestore` opens `(default)`. A named database needs extra code everywhere |
| Location | **`europe-west1` (Belgium)** | Closest to Tunisia. **It can never be changed** after creation. Functions and Storage will use the same region |
| Rules start mode | **Production mode** | Starts as "deny everything". Test mode opens the whole database to the internet for 30 days |

### 3.1 Paste the rules the auth screens need

**Where:** Firestore → **Rules** tab.

Production mode starts with:

```javascript
match /{document=**} { allow read, write: if false; }
```

That means every read and write from the app fails with `PERMISSION_DENIED`. Replace it with this **temporary** version that opens only what the auth screens use. Doc 16 explains every line and gives the version to keep; the complete project rules are in [../firebase/07_security_rules.md](../firebase/07_security_rules.md).

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {

    function isOwner(userId) { return request.auth != null && request.auth.uid == userId; }

    match /users/{userId} {
      allow read: if isOwner(userId);
      allow create: if isOwner(userId)
        && request.resource.data.createdAt == request.time;
      allow update: if isOwner(userId)
        && request.resource.data.createdAt == resource.data.createdAt;
      allow delete: if false;

      match /devices/{installationId} {
        allow read, write: if isOwner(userId);
      }
    }
  }
}
```

Click **Publish**. Rules take effect within about a minute.

**If you skip it:** the profile sync after sign-up logs `PERMISSION_DENIED`. Sign-up itself still works (decision D2), so you'd only see it in Logcat.

---

## Step 4: Authentication → Sign-in method

**Where:** Build → **Authentication** → **Sign-in method**.

### 4.1 Email/Password (already enabled)

Open it and check:

- **Email/Password: Enabled** ✓
- **Email link (passwordless sign-in): Disabled.** We don't use it. Leaving it off keeps one way to sign in with email.

### 4.2 Google

**Before you start:** Step 2 is done (SHA-1 and SHA-256 added).

1. Click **Add new provider**.
2. Choose **Google** (under *Additional providers*).
3. Turn on the **Enable** switch. The two fields below only appear after this.
4. **Public-facing name for project:** replace `project-972927315033` with `Dukkan`.
5. **Support email for project:** it says "Not configured"; choose your account from the list.
6. **Save.**

The form also says you must provide the **SHA-1 release fingerprint**. For development, the debug SHA from Step 2 is enough. Add the release ones before publishing (Step 2.2).

After saving, the public name and support email should also be editable in **Project settings → General**.

What Firebase does behind the scenes:

| Created | Where you can see it | Used for |
|---|---|---|
| A **Web** OAuth client "Web client (auto created by Google Service)" | Google Cloud console → APIs & Services → **Credentials** | The `serverClientId` our app asks tokens for. Becomes `client_type: 3` → `R.string.default_web_client_id` |
| An **Android** OAuth client per SHA-1 | Same page | Lets Google Play services hand tokens to an APK signed with that SHA |

5. **Download `google-services.json` again** (Project settings → General → your app → `google-services.json`) and **replace** `app/google-services.json`.

Open the new file and check it contains `"client_type": 3` under `oauth_client`. If not, the SHA or the Google provider step didn't save; redo them and download again.

### 4.3 OAuth consent screen (Google's branding)

**Where:** Google Cloud console (same project) → APIs & Services → **OAuth consent screen** (newer UI: "Google Auth Platform" → **Branding**).

| Field | Value |
|---|---|
| App name | `Dukkan` |
| User support email | your account |
| App logo | optional (adding one may require Google verification) |
| App home page | `https://dukkan.tn` |
| Privacy policy | `https://dukkan.tn/privacy` (same as `AppLinks.PRIVACY`) |
| Terms of service | `https://dukkan.tn/terms` (same as `AppLinks.TERMS`) |
| Developer contact | your email |

**Why:** this is what users see in the Google account sheet ("Sign in to Dukkan"). Basic scopes (email, profile, openid) don't need Google's review.

**If you skip it:** the sheet shows the project id instead of "Dukkan".

---

## Step 5: Facebook (Meta for Developers + Firebase)

Facebook sign-in needs an app **on Meta's side** too. Firebase only verifies the Facebook token it receives.

### 5.1 Create the Meta app

1. Go to **developers.facebook.com** → **My Apps** → **Create app**.
2. Use case: **"Authenticate and request data from users with Facebook Login"**.
3. App name: `Dukkan`. Contact email: yours. Finish.

### 5.2 Basic settings

**Where:** your Meta app → **App settings → Basic**.

| Field | Value | Note |
|---|---|---|
| **App ID** | copy it | **Not a secret.** Goes in `strings.xml` (doc 15) |
| **App Secret** | click Show, copy it | **SECRET.** Only pasted into the Firebase console. Never in the app, never in git |
| Privacy Policy URL | `https://dukkan.tn/privacy` | Required to go Live |
| Terms of Service URL | `https://dukkan.tn/terms` | |
| Category | Shopping | |
| App icon | 1024×1024 logo | Required to go Live |

**Where:** **App settings → Advanced** → **Security** → **Client token**: copy it. **Not a secret**, it goes in `strings.xml` next to the App ID.

### 5.3 Enable Facebook in Firebase

1. Firebase → Authentication → Sign-in method → **Add new provider** → **Facebook** → **Enable**.
2. Paste **App ID** and **App secret**.
3. Copy the **OAuth redirect URI** shown in that dialog. For this project it is:
   `https://dukkan-app-cc6ef.firebaseapp.com/__/auth/handler`
4. **Save.**

### 5.4 Give the redirect URI to Meta

**Where:** Meta app → **Facebook Login** (under your use case) → **Settings**.

- **Valid OAuth Redirect URIs:** paste the URI from 5.3.
- Leave "Client OAuth login" and "Web OAuth login" on (defaults).
- Save.

**Why:** Meta only issues tokens for redirect targets you allow. Our Android flow uses the native SDK, but Firebase's handler is what Meta checks for the web-based fallback.

### 5.5 Add the Android platform

**Where:** App settings → Basic → **Add platform** → **Android**.

| Field | Value |
|---|---|
| Google Play Package Name | `com.example.dukkanapp` |
| Class Name | `com.example.dukkanapp.MainActivity` |
| Key Hashes | see below |
| Single Sign On | On |

Facebook wants the **base64 SHA-1** key hash, not the hex SHA from step 2:

```bash
keytool -exportcert -alias androiddebugkey -keystore ~/.android/debug.keystore \
  | openssl sha1 -binary | openssl base64
```

| Part | Meaning |
|---|---|
| `keytool -exportcert` | Write the certificate's bytes to stdout (password: `android`) |
| `openssl sha1 -binary` | SHA-1 of those bytes, raw |
| `openssl base64` | Encode as base64 → a 28-character string ending in `=` |

Paste it into **Key Hashes**. Add the release / Play signing hashes before release, same as for Google.

**If the hash is wrong:** the Facebook SDK returns an error like "Invalid key hash. The key hash … does not match any stored key hashes". The message includes the hash the app actually used; you can paste that one.

### 5.6 Permissions and app mode

- Permissions we ask for: **`email`** and **`public_profile`**. Both are standard permissions, available without App Review.
- **Development mode:** only people with a role on the Meta app (admins, developers, testers) can log in. Add test users under **App roles → Roles**.
- **Live mode:** switch **App Mode → Live** before release. Meta requires the privacy URL, the icon and a category first.

**If you forget Live mode:** every real user sees an error saying the app is not set up / not available.

---

## Step 6: Email templates

**Where:** Authentication → **Templates**.

### 6.1 Sender (applies to all templates)

Click the pencil on any template:

| Field | Value |
|---|---|
| Sender name | `Dukkan` (today: "not provided") |
| From | keep `noreply@dukkan-app-cc6ef.firebaseapp.com` for now. A custom domain (`noreply@dukkan.tn`) needs DNS records; do it before release |
| Reply-to | your support address, or leave `noreply` |

### 6.2 Email address verification (Figma 02.6)

Figma 02.6, step 1 says: *Open the email from Dukkan, Subject: "Verify your Dukkan account"*. Make the email match:

- **Subject:** `Verify your Dukkan account`
- **Message:** keep `%LINK%`. Suggested text:

```
Hello %DISPLAY_NAME%,

Tap the link below to verify your email for %APP_NAME%:

%LINK%

If you didn't create a Dukkan account, you can ignore this email.

The Dukkan team
```

### 6.3 Password reset (Figma 02.4)

- **Subject:** `Reset your Dukkan password`
- **Message:** keep `%LINK%`; mention `%EMAIL%` so the user knows which account.

### 6.4 Placeholders

| Placeholder | Filled with |
|---|---|
| `%APP_NAME%` | Public-facing name (step 1) |
| `%DISPLAY_NAME%` | `FirebaseUser.displayName`. Empty unless we set it. That's why sign-up calls `updateProfile(displayName)` **before** `sendEmailVerification()` (doc 10) |
| `%EMAIL%` | The user's email |
| `%LINK%` | The action link (verify / reset) |
| `%NEW_EMAIL%` | Only in "Email address change" |

### 6.5 Link lifetime: what's true

- Figma 02.4 says the reset link "expires in 1 hour". That matches Firebase's default for password reset links.
- Figma 02.6/02.7 say the verify link "works for 24 hours". Firebase action links do expire, but the console doesn't let you set their lifetime. Treat "24 hours" as copy to confirm: test it, and change the Figma text if the real behavior differs.

When a link is used twice or expired, the Firebase-hosted page shows an error. In the app, any `FirebaseAuthActionCodeException` becomes `AppFailure.Auth.CodeInvalidOrExpired` (already in our mapper).

### 6.6 Languages

At the bottom of the template editor, there is a **template language** selector. Firebase ships translations for the default texts. If you customize the English text, set up the French and Arabic versions too.

Which language is sent is decided **by the app**: before sending, our data source calls `auth.setLanguageCode("fr")` (or `"ar"`, `"en"`) from the selected app language (doc 08). Without it, Firebase uses the project default language.

### 6.7 Action URL

"Customize action URL" lets you host the verify/reset page yourself. **Leave the default** (`https://dukkan-app-cc6ef.firebaseapp.com/__/auth/action`). It works without any hosting setup, and our app re-checks verification itself with `reload()` when the user comes back.

---

## Step 7: Authentication → Settings

**Where:** Authentication → **Settings**.

### 7.1 User account linking

Keep **"Link accounts that use the same email"** (one account per email address). This is the current setting.

| Situation | What happens |
|---|---|
| Email/password account `amira@gmail.com`, then "Continue with Google" with the same Gmail | Google is a **trusted provider** for Gmail addresses, so Firebase signs the user into that same account. If the email/password account was **not verified**, Firebase can remove the password provider (unverified owners can't keep it). Treat this as expected |
| Email/password account, then "Continue with Facebook" with the same email | Facebook is **not trusted** for the email. Firebase refuses with `ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL` → our `AppFailure.Auth.AccountExistsWithDifferentCredential` → toast "An account already exists with this email. Sign in using your original method." (doc 15) |
| Same email, "Create multiple accounts" chosen instead | Two separate customers with one email: double profiles, double wallets. That's why we don't pick it |

### 7.2 User actions

- **Enable create (sign-up):** ON. Off would block `createUserWithEmailAndPassword` with `ERROR_OPERATION_NOT_ALLOWED` (→ `AppFailure.Unknown`, reported).
- **Enable delete:** ON. Account deletion (Figma 11b) will need it.
- **Email enumeration protection:** **ON** (decision D8). It's on by default for projects created since September 2023; check it.

What enumeration protection changes:

| Call | Without protection | With protection (our case) |
|---|---|---|
| `signInWithEmailAndPassword` wrong password | `ERROR_WRONG_PASSWORD` | `ERROR_INVALID_CREDENTIAL` |
| `signInWithEmailAndPassword` unknown email | `ERROR_USER_NOT_FOUND` | `ERROR_INVALID_CREDENTIAL` |
| `sendPasswordResetEmail` unknown email | fails with `ERROR_USER_NOT_FOUND` | **succeeds**, no email is sent |
| `fetchSignInMethodsForEmail` | lists providers | returns an empty list (deprecated, we don't use it) |

Our `DefaultFailureMapper` already maps all three sign-in codes to `AppFailure.Auth.InvalidCredentials`. And the reset screen shows "Reset link sent" whatever happens. Both are correct with protection on.

### 7.3 Password policy

Figma 02.3 shows "Strong · 8+ characters, a number and a symbol". The app checks 8+ (`AppValidationConstants.MIN_PASSWORD_LENGTH = 8`).

Options:

| Setting | Effect |
|---|---|
| Leave off | Firebase's built-in minimum (6 chars) applies. Our client check (8) is stricter, so nothing changes for users |
| **Require**, mode **Notify** | Sign-in still works for old weak passwords; the SDK tells you they don't meet the policy |
| **Require**, mode **Enforce**: min length 8 (+ numeric, + special character if you want to match Figma) | Firebase **rejects** sign-up with a weak password. The SDK throws a `FirebaseAuthException` with code `ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS` → our `AppException.Auth.PasswordRequirementsNotMet` → `AppFailure.Auth.WeakPassword` (doc 06 adds the code to the mapper) |

**Recommendation:** Enforce, min length 8. Add "requires a number/symbol" only once the client validator checks the same, otherwise the user gets a server error the form didn't warn about.

### 7.4 Authorised domains

Leave the defaults (`localhost`, `dukkan-app-cc6ef.firebaseapp.com`, `dukkan-app-cc6ef.web.app`). They matter for web sign-in and custom action URLs, not for our native flows.

### 7.5 Sign-up quota

Limits how many accounts one IP address can create per hour (protection against bots). Keep the default. When testing many sign-ups from one machine, you may hit it: the SDK then fails with `ERROR_TOO_MANY_REQUESTS` → our `AppFailure.Network.RateLimited`.

---

## Step 8: Firebase CLI and emulators (local testing)

You'll use these in doc 16. Set them up once:

```bash
npm install -g firebase-tools     # the CLI
firebase login                    # opens the browser, sign in with the project owner account
firebase init firestore emulators # from the repo root (or the firebase/ folder)
```

During `init`:

- Project: **Use an existing project** → `dukkan-app-cc6ef`.
- Firestore rules file `firestore.rules`, indexes `firestore.indexes.json`.
- Emulators: **Authentication** and **Firestore** (more later).
- Ports: **9099** Auth, **8080** Firestore, **4000** Emulator UI.

```bash
firebase emulators:start          # UI at http://localhost:4000
firebase deploy --only firestore:rules
```

The folder layout we keep in git (and why) is in [../firebase/01_project_setup.md § 3](../firebase/01_project_setup.md#3-firebase-cli-and-folder-layout). Doc 06 adds the `USE_FIREBASE_EMULATORS` switch to the app.

> Google and Facebook sign-in **can't** use real accounts against the Auth emulator in the same way; the emulator shows its own fake account picker for web flows only. Test social login against the real project.

---

## Step 9: Before switching to Blaze (not now)

When you build Cloud Functions or Storage, you'll upgrade to **Blaze**. The same day:

1. Google Cloud console → **Billing** → **Budgets & alerts** → create a budget (e.g. 10 USD/month) with email alerts at 50 %, 90 %, 100 %.
2. Remember: a budget **alerts**, it does not stop spending.

---

## Check

- [ ] Public-facing name is "Dukkan" and the support email is set (in the Google form, Step 4.2).
- [ ] Debug SHA-1 **and** SHA-256 are listed under the Android app.
- [ ] Firestore `(default)` exists in `europe-west1`, Production mode, with the temporary users/devices rules published.
- [ ] Email/Password on, Email link off.
- [ ] Google on; new `google-services.json` in `app/` contains `"client_type": 3`.
- [ ] OAuth consent screen shows "Dukkan" with privacy and terms URLs.
- [ ] Meta app created; App ID and Client token noted (not secret); App Secret pasted only into Firebase.
- [ ] Firebase's OAuth redirect URI added in Facebook Login → Settings.
- [ ] Android platform added in Meta with package, `MainActivity` and the debug key hash.
- [ ] Test users added under Meta app roles (app still in Development mode).
- [ ] Templates: sender name "Dukkan", verify subject "Verify your Dukkan account", reset subject set; FR/AR versions checked.
- [ ] "Link accounts that use the same email" kept; enumeration protection ON; create and delete enabled.
- [ ] Password policy decided (recommended: Enforce, min 8).
- [ ] `firebase emulators:start` opens the UI on port 4000.
