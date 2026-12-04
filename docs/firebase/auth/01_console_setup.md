# 01: Console Setup and Signing Keys (Firebase, Google Cloud, Meta)

Every click outside Android Studio. Part A is needed before you code. Part B is for later, when you share an APK or publish to a store.

| Part | Topic |
|---|---|
| [A](#part-a-console-setup-firebase-google-cloud-meta) | Console Setup (Firebase, Google Cloud, Meta) |
| [B](#part-b-debug-vs-release-keys-sharing-an-apk-other-stores-do-this-later) | Debug vs Release Keys, Sharing an APK, Other Stores (Do This Later) |

---

## In simple words: doc 01 at a glance

This doc is only clicks and terminal commands, no Kotlin. Firebase, Google and Meta must know your app **and the key that signs it** before sign-in can work.

```text
Part A (now, before coding)                 Part B (later, before sharing the app)
───────────────────────────                 ──────────────────────────────────────
Firebase console   ─┐                       create a release key (once)
Google Cloud       ─┼─► docs 02–04 code      │
Meta (Facebook)    ─┘   has something         ▼
                        to talk to          register its SHA (Firebase) + hash (Meta)
   uses the DEBUG key                         │
                                              ▼
                                            share the APK or publish to a store
```

---

## Part A: Console Setup (Firebase, Google Cloud, Meta)

**You write no Kotlin in this doc.** You click through three consoles so that the code in docs 02–04 has something to talk to.

Project: **`dukkan-app-cc6ef`** ("Dukkan App"), Android app **`com.example.dukkanapp`**, plan **Spark**.

State on 2026-11-30 (see [00 § 2](00_README.md#2-what-the-console-looks-like-today-checked-2026-11-30)): Email/Password on, Google and Facebook off, no SHA, Firestore not created, default email templates.

**Done by 2026-12-02 (checked in the console):** Email/Password, Google and Facebook enabled; Firestore `(default)` created with the temporary rules of Step 3.1; Google consent screen app name and support email set; Meta app `Dukkan` created with the Android platform (Google Play tab only). **Still open:** email templates (Step 6), account settings (Step 7), the final Firestore rules (doc 05), and everything marked "later" below.

> **Real screens differ from older notes.** Where this doc says "(seen on our console)", it comes from the real project, not from memory.

> Console labels change from time to time. If a label below doesn't match exactly, look for the closest one in the same area. The goal of each step is written next to it.

---

### In simple words: console setup

**In one sentence:** before the app can sign anyone in, three websites (Firebase, Google Cloud, Meta) must know the app and allow each sign-in method; this part is only clicks.

**An everyday comparison.** You are opening a shop:

- You choose the name on the sign (public name "Dukkan").
- You give the city a copy of your key, so it knows the door is really yours (SHA fingerprints, key hash).
- You build the storeroom and put a lock on it (Firestore + rules).
- You decide which doors are open (Email/Password, Google, Facebook).
- You print the letters you send to customers (email templates).

**The flow:**

```text
Your app com.example.dukkanapp, signed with the DEBUG key
        │
        ▼
Step 2  Firebase learns the key ............ SHA-1 + SHA-256
Step 3  Firestore created .................. europe-west1 + temporary rules
Step 4  Email/Password ✓  Google ✓ ......... download google-services.json again
Step 5  Meta app + key hash ................ Facebook ✓ in Firebase
Step 6  Email templates .................... "Verify your Dukkan account"
Step 7  Settings ........................... one account per email, enumeration protection ON
Step 8  CLI + emulators .................... local tests (doc 05)
```

**The steps, following Amira (`amira@example.com`):**

1. You add the debug SHA-1 and SHA-256 (Step 2). Without them, when Amira taps "Continue with Google", sign-in fails with a developer-configuration error.
2. You create Firestore in `europe-west1` and paste the temporary rules (Step 3). Now, after Amira signs up, the app may write her `users/{uid}` document. The location can never be changed later.
3. You enable Google and type the public name `Dukkan` (Step 4.2), then download `google-services.json` again. Now her emails say "Dukkan", not "project-972927315033".
4. You create the Meta app, add the Android platform with the key hash, and paste the App ID and App Secret into Firebase (Step 5). The secret never goes into the app.
5. You edit the templates (Step 6). Amira receives "Verify your Dukkan account", with her name (`%DISPLAY_NAME%`), in the app's language.
6. You keep "Link accounts that use the same email" (Step 7.1). If Amira signed up with email and password, then tries Facebook with the same email, Firebase refuses and she sees "Sign in using your original method".
7. You keep email enumeration protection ON (Step 7.2). A wrong password and an unknown email both show "Incorrect email or password".

**Key words:**

| Word | Simple meaning |
|---|---|
| Console | A website where you configure a service (Firebase, Google Cloud, Meta) |
| SHA-1 / SHA-256 fingerprint | A short "ID card" of the key that signed your APK. Google checks it |
| Key hash | The same idea for Facebook: the SHA-1 written in base64 |
| Provider | A way to sign in: Email/Password, Google, Facebook |
| `google-services.json` | The file that tells the app which Firebase project to use |
| Security rules | The lock on Firestore: who may read or write which document |
| Emulator | A fake Firebase that runs on your computer, for tests |

**What to remember:**

- No Kotlin here. Only clicks and a few terminal commands.
- Every computer and every key needs its own SHA (Google) and its own key hash (Facebook).
- The Firestore location can never be changed after creation.
- The Meta App Secret goes only into the Firebase console. The App ID and client token are not secrets.
- After enabling Google, download `google-services.json` again and check it contains `"client_type": 3`.

The details are in Steps 1 to 9 below.

---

### Step 1: Public name and support email (nothing to click yet)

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

### Step 2: SHA-1 and SHA-256 fingerprints

**Where:** Project settings → General → **Your apps** → *Dukkan App (com.example.dukkanapp)* → **Add fingerprint**.

#### 2.1 Get the debug fingerprints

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

#### 2.2 Add both

Click **Add fingerprint**, paste the SHA-1, save. Repeat for the SHA-256.

**Why both:** SHA-1 is what Google sign-in matches today. SHA-256 is used by App Check (Play Integrity) and App Links. Adding both now saves a trip later.

**Later (before release):** add the **upload key** SHA and the **Play App Signing** SHA (Play Console → your app → App integrity → App signing). Users install the Play-signed APK, so without that one Google sign-in works in debug but fails in production.

**Not publishing on Google Play?** The same rule applies to whichever key signs the APK people install. Creating a release key, sharing an APK and adding Samsung/Xiaomi/Amazon stores later are in [17_debug_release_and_stores.md](#part-b-debug-vs-release-keys-sharing-an-apk-other-stores-do-this-later).

**Two quirks of the Google form (seen on our console):** it mentions the "SHA-1 release fingerprint", but for development the **debug** one is enough. And each computer you build on has its **own** debug key: add its SHA too.

**If you skip it:** Google sign-in fails with a developer-configuration error (doc 03 Part E § errors). Each new computer you build on needs its own debug SHA added.

---

### Step 3: Create Cloud Firestore

**Where:** Build → **Firestore Database** → **Create database**.

| Choice | Pick | Why |
|---|---|---|
| Edition (if asked) | **Standard** | The normal Firestore. Enterprise/MongoDB-compatible is not what our docs use |
| Database ID | `(default)` | The SDK's `Firebase.firestore` opens `(default)`. A named database needs extra code everywhere |
| Location | **`europe-west1` (Belgium)** | Closest to Tunisia. **It can never be changed** after creation. Functions and Storage will use the same region |
| Rules start mode | **Production mode** (selected by default) | Starts as "deny everything" (`allow read, write: if false;`, shown in the preview). Test mode opens the whole database to the internet for 30 days and then stops working |
| Scheduled backups (optional step 4) | **Skip** | You have no data to protect yet. Add them later |

The wizard has these steps in order: **Select edition → Database ID and location → Configure (rules mode) → Scheduled backups (optional)**. Click the pencil next to *Database ID and location* to double-check `(default)` and `europe-west1` **before** you create, because the location is permanent.

#### 3.1 Paste the rules the auth screens need

**Where:** Firestore → **Rules** tab.

Production mode starts with:

```javascript
match /{document=**} { allow read, write: if false; }
```

That means every read and write from the app fails with `PERMISSION_DENIED`. Replace it with this **temporary** version that opens only what the auth screens use. Doc 05 explains every line and gives the version to keep; the complete project rules are in [../backend/07_security_rules.md](../backend/07_security_rules.md).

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

### Step 4: Authentication → Sign-in method

**Where:** Build → **Authentication** → **Sign-in method**.

#### 4.1 Email/Password (already enabled)

Open it and check:

- **Email/Password: Enabled** ✓
- **Email link (passwordless sign-in): Disabled.** We don't use it. Leaving it off keeps one way to sign in with email.

#### 4.2 Google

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

#### 4.3 OAuth consent screen (Google's branding)

**Where:** Google Cloud console (same project) → APIs & Services → **OAuth consent screen** (newer UI: "Google Auth Platform" → **Branding**).

Direct link: `https://console.cloud.google.com/auth/branding?project=dukkan-app-cc6ef`

**What our project shows (seen on our console):**

| Field | State | What to do |
|---|---|---|
| App name | `Dukkan` (copied from Step 4.2) | Nothing |
| User support email | set (copied from Step 4.2) | Nothing |
| App logo | empty | Leave empty. Uploading one triggers Google's verification |
| Application home page (marked required) | empty | **Wait.** See the warning below |
| Application privacy policy link (marked required) | empty | **Wait** |
| Application Terms of Service link | empty | **Wait** |
| Authorised domain 1 | `dukkan-app-cc6ef.firebaseapp.com` | Leave it |
| Developer contact email (required) | empty | Fill it only when you save the form |

Also: **Audience** page → publishing status is **In production**, user type **External**. Leave both.

> **Don't type `https://dukkan.tn/...` unless you own that domain and the pages exist.** Those URLs in `AppLinks.kt` are placeholders. Google only accepts domains listed under **Authorised domains**, and the branding verification can ask you to prove ownership.

**For development you don't need to save this page.** Google sign-in only asks for the basic scopes (email, profile, openid), which need no review.

**Later, before publishing:** put real home / privacy / terms pages on a domain you own → add the domain under **Authorised domains** (**Add domain**) → fill the three links and the developer contact email → **Save** → **Verify branding**. Then update `AppLinks.kt`.

The page warns that branding "needs to be verified before it can be shown to users", so until then the Google sheet may not show "Dukkan". Sign-in still works.

---

### Step 5: Facebook (Meta for Developers + Firebase)

Facebook sign-in needs an app **on Meta's side** too. Firebase only verifies the Facebook token it receives.

#### 5.1 Create the Meta app

1. Go to **developers.facebook.com** → **My Apps** → **Create app**.
2. Use case: **"Authenticate and request data from users with Facebook Login"**.
3. App name: `Dukkan`. Contact email: yours. Finish.

#### 5.2 Basic settings

**Where:** your Meta app → **App settings → Basic**.

| Field | Value | Note |
|---|---|---|
| **App ID** | copy it | **Not a secret.** Goes in `strings.xml` (doc 03 Part F) |
| **App Secret** | click Show, copy it | **SECRET.** Only pasted into the Firebase console. Never in the app, never in git |
| Privacy Policy URL | `https://dukkan.tn/privacy` | Required to go Live |
| Terms of Service URL | `https://dukkan.tn/terms` | |
| Category | Shopping | |
| App icon | 1024×1024 logo | Required to go Live |

**Where:** **App settings → Advanced** → **Security** → **Client token**: copy it. **Not a secret**, it goes in `strings.xml` next to the App ID.

#### 5.3 Enable Facebook in Firebase

1. Firebase → Authentication → Sign-in method → **Add new provider** → **Facebook** → **Enable**.
2. Paste **App ID** and **App secret**.
3. Copy the **OAuth redirect URI** shown in that dialog. For this project it is:
   `https://dukkan-app-cc6ef.firebaseapp.com/__/auth/handler`
4. **Save.**

#### 5.4 Give the redirect URI to Meta

**Where (two ways):**

- In your Meta app: **Use cases** (left menu) → on *"Authenticate and request data from users with Facebook Login"* click **Customize** → the **Settings** tab.
- Or open this link, replacing `YOUR_APP_ID` with the App ID from App settings → Basic:
  `https://developers.facebook.com/apps/YOUR_APP_ID/fb-login/settings/`

If you can't find "Facebook Login" at all, add the product/use case from **Add product** or **Add use case**.

- **Valid OAuth Redirect URIs:** paste the URI from 5.3.
- Leave "Client OAuth login" and "Web OAuth login" on (defaults).
- Save.

**Why:** Meta only issues tokens for redirect targets you allow. Our Android flow uses the native SDK, but Firebase's handler is what Meta checks for the web-based fallback.

#### 5.5 Add the Android platform

**Where:** App settings → Basic → **Add platform** → **Android**.

**Step 1, the "Select Android Store" box (seen on our console).** It lists many stores. It only describes where the app is distributed; **login depends on the key hash**, not on this list. Tick the stores you might use. We first ticked 7 (Amazon, APKPure, GetApps Xiaomi, Google Play, OPPO, Samsung Galaxy Store, vivo). Simplest choice: **Google Play Store** only, or Google Play + Samsung + Xiaomi + Amazon. APKPure is a third-party mirror, not a store you publish to. You can edit the list later.

**Step 2, one tab per store you ticked.** Each tab has different fields:

| Tab | Fields | What to do |
|---|---|---|
| **Google Play Store** | Package Names, Class name | `com.example.dukkanapp` and `com.example.dukkanapp.MainActivity` |
| **Samsung Galaxy Store** | Package Names, **Content ID** (required) | Content ID is issued by Samsung when you register the app in their seller portal. You don't have one yet |
| Amazon, Xiaomi | store-specific IDs (not checked) | Same: you get them when you register there |

**Recommendation for now:** keep **only the Google Play Store tab**. On the Samsung / Amazon / Xiaomi tabs click **Remove App Store**. Add them back when you really publish there ([17](#part-b-debug-vs-release-keys-sharing-an-apk-other-stores-do-this-later)).

**One shared box above the tabs:** **Key hashes** (see below). It applies to every store.

| Field | Value |
|---|---|
| Package Names (Google Play tab) | `com.example.dukkanapp` |
| Class name (Google Play tab) | `com.example.dukkanapp.MainActivity` |
| Key hashes (shared, top of the section) | see below |
| Single Sign On | On |

Leave the **Log In-App Purchases/Subscriptions** switches, **Install Referrer Decryption Key** and **Provide testing instructions** alone. They're for purchases and Meta's review.

> **Unsaved changes are lost if you reload.** Click **Save Changes** at the very bottom of the page, then reload the page once to check that the Android section is still there.

**"There was a problem verifying this package name" (red box):** Meta looks the package up on Google Play, and Dukkan isn't published yet. It went away on a second try on our project. Retry, and save; it doesn't block development.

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

**Where to get it (macOS):** open **Terminal**, run the command above, and type `android` when asked for the password (nothing shows as you type). The output is one short line ending in `=`. If the keystore doesn't exist, run the app once from Android Studio first. Several computers = several hashes (comma-separated).

**Alternative from the SHA-1 you already have:** `echo "SHA1_HEX_WITHOUT_COLONS" | xxd -r -p | base64`.

**Release key:** repeat this with your release keystore before sharing an APK or publishing ([17](#part-b-debug-vs-release-keys-sharing-an-apk-other-stores-do-this-later)). Keep the debug hash too.

#### 5.6 Permissions and app mode

- Permissions we ask for: **`email`** and **`public_profile`**. Both are standard permissions, available without App Review.
- **Development mode:** only people with a role on the Meta app (admins, developers, testers) can log in. Add test users under **App roles → Roles**.
- **Live mode:** switch **App Mode → Live** before release. Meta requires the privacy URL, the icon and a category first.
- **"Currently ineligible for submission"** (red box at the top of App settings → Basic, seen on our console): it lists the missing **App icon (1024×1024)**, **Privacy policy URL**, **User data deletion** and **Category**. It only blocks going Live. Ignore it during development.
- **App secret:** shown as dots with a **Show** button. Copy it only to paste into Firebase (Step 5.3).

**If you forget Live mode:** every real user sees an error saying the app is not set up / not available.

---

### Step 6: Email templates

**Where:** Authentication → **Templates**.

#### 6.1 Sender (applies to all templates)

Click the pencil on any template:

| Field | Value |
|---|---|
| Sender name | `Dukkan` (today: "not provided") |
| From | keep `noreply@dukkan-app-cc6ef.firebaseapp.com` for now. A custom domain (`noreply@dukkan.tn`) needs DNS records; do it before release |
| Reply-to | your support address, or leave `noreply` |

#### 6.2 Email address verification (Figma 02.6)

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

#### 6.3 Password reset (Figma 02.4)

- **Subject:** `Reset your Dukkan password`
- **Message:** keep `%LINK%`; mention `%EMAIL%` so the user knows which account.

#### 6.4 Placeholders

| Placeholder | Filled with |
|---|---|
| `%APP_NAME%` | Public-facing name (step 1) |
| `%DISPLAY_NAME%` | `FirebaseUser.displayName`. Empty unless we set it. That's why sign-up calls `updateProfile(displayName)` **before** `sendEmailVerification()` (doc 03 Part A) |
| `%EMAIL%` | The user's email |
| `%LINK%` | The action link (verify / reset) |
| `%NEW_EMAIL%` | Only in "Email address change" |

#### 6.5 Link lifetime: what's true

- Figma 02.4 says the reset link "expires in 1 hour". That matches Firebase's default for password reset links.
- Figma 02.6/02.7 say the verify link "works for 24 hours". Firebase action links do expire, but the console doesn't let you set their lifetime. Treat "24 hours" as copy to confirm: test it, and change the Figma text if the real behavior differs.

When a link is used twice or expired, the Firebase-hosted page shows an error. In the app, any `FirebaseAuthActionCodeException` becomes `AppFailure.Auth.CodeInvalidOrExpired` (already in our mapper).

#### 6.6 Languages

At the bottom of the template editor, there is a **template language** selector. Firebase ships translations for the default texts. If you customize the English text, set up the French and Arabic versions too.

Which language is sent is decided **by the app**: before sending, our data source calls `auth.setLanguageCode("fr")` (or `"ar"`, `"en"`) from the selected app language (doc 02 Part D). Without it, Firebase uses the project default language.

#### 6.7 Action URL

"Customize action URL" lets you host the verify/reset page yourself. **Leave the default** (`https://dukkan-app-cc6ef.firebaseapp.com/__/auth/action`). It works without any hosting setup, and our app re-checks verification itself with `reload()` when the user comes back.

---

### Step 7: Authentication → Settings

**Where:** Authentication → **Settings**.

#### 7.1 User account linking

Keep **"Link accounts that use the same email"** (one account per email address). This is the current setting.

| Situation | What happens |
|---|---|
| Email/password account `amira@gmail.com`, then "Continue with Google" with the same Gmail | Google is a **trusted provider** for Gmail addresses, so Firebase signs the user into that same account. If the email/password account was **not verified**, Firebase can remove the password provider (unverified owners can't keep it). Treat this as expected |
| Email/password account, then "Continue with Facebook" with the same email | Facebook is **not trusted** for the email. Firebase refuses with `ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL` → our `AppFailure.Auth.AccountExistsWithDifferentCredential` → toast "An account already exists with this email. Sign in using your original method." (doc 03 Part F) |
| Same email, "Create multiple accounts" chosen instead | Two separate customers with one email: double profiles, double wallets. That's why we don't pick it |

#### 7.2 User actions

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

#### 7.3 Password policy

Figma 02.3 shows "Strong · 8+ characters, a number and a symbol". The app checks 8+ (`AppValidationConstants.MIN_PASSWORD_LENGTH = 8`).

Options:

| Setting | Effect |
|---|---|
| Leave off | Firebase's built-in minimum (6 chars) applies. Our client check (8) is stricter, so nothing changes for users |
| **Require**, mode **Notify** | Sign-in still works for old weak passwords; the SDK tells you they don't meet the policy |
| **Require**, mode **Enforce**: min length 8 (+ numeric, + special character if you want to match Figma) | Firebase **rejects** sign-up with a weak password. The SDK throws a `FirebaseAuthException` with code `ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS` → our `AppException.Auth.PasswordRequirementsNotMet` → `AppFailure.Auth.WeakPassword` (doc 02 Part B adds the code to the mapper) |

**Recommendation:** Enforce, min length 8. Add "requires a number/symbol" only once the client validator checks the same, otherwise the user gets a server error the form didn't warn about.

#### 7.4 Authorised domains

Leave the defaults (`localhost`, `dukkan-app-cc6ef.firebaseapp.com`, `dukkan-app-cc6ef.web.app`). They matter for web sign-in and custom action URLs, not for our native flows.

#### 7.5 Sign-up quota

Limits how many accounts one IP address can create per hour (protection against bots). Keep the default. When testing many sign-ups from one machine, you may hit it: the SDK then fails with `ERROR_TOO_MANY_REQUESTS` → our `AppFailure.Network.RateLimited`.

---

### Step 8: Firebase CLI and emulators (local testing)

You'll use these in doc 05. Set them up once:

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

The folder layout we keep in git (and why) is in [../backend/01_project_setup.md § 3](../backend/01_project_setup.md#3-firebase-cli-and-folder-layout). Doc 02 Part B adds the `USE_FIREBASE_EMULATORS` switch to the app.

> Google and Facebook sign-in **can't** use real accounts against the Auth emulator in the same way; the emulator shows its own fake account picker for web flows only. Test social login against the real project.

---

### Step 9: Before switching to Blaze (not now)

When you build Cloud Functions or Storage, you'll upgrade to **Blaze**. The same day:

1. Google Cloud console → **Billing** → **Budgets & alerts** → create a budget (e.g. 10 USD/month) with email alerts at 50 %, 90 %, 100 %.
2. Remember: a budget **alerts**, it does not stop spending.

---

### Check

- [ ] Public-facing name is "Dukkan" and the support email is set (in the Google form, Step 4.2).
- [ ] Debug SHA-1 **and** SHA-256 are listed under the Android app.
- [ ] Firestore `(default)` exists in `europe-west1`, Production mode, with the temporary users/devices rules published.
- [ ] Email/Password on, Email link off.
- [ ] Google on; new `google-services.json` in `app/` contains `"client_type": 3`.
- [ ] OAuth consent screen shows "Dukkan" with privacy and terms URLs.
- [ ] Meta app created; App ID and Client token noted (not secret); App Secret pasted only into Firebase.
- [ ] Firebase's OAuth redirect URI added in Facebook Login → Settings.
- [ ] Android platform added in Meta with package, `MainActivity` and the debug key hash, **saved** (reload the page to confirm).
- [ ] Meta store tabs: only Google Play kept for now (Samsung/Amazon/Xiaomi need store IDs).
- [ ] You copied the Meta **App ID** and **Client token** for doc 03 Part F (not the App secret).
- [ ] Google consent screen: nothing to save until you own a domain (Step 4.3).
- [ ] Test users added under Meta app roles (app still in Development mode).
- [ ] Templates: sender name "Dukkan", verify subject "Verify your Dukkan account", reset subject set; FR/AR versions checked.
- [ ] "Link accounts that use the same email" kept; enumeration protection ON; create and delete enabled.
- [ ] Password policy decided (recommended: Enforce, min 8).
- [ ] `firebase emulators:start` opens the UI on port 4000.


---

## Part B: Debug vs Release Keys, Sharing an APK, Other Stores (Do This Later)

**When to read this:** when you want to give the app to someone else as an `.apk` file, or publish outside Google Play (Samsung, Xiaomi, Amazon…). Until then, the debug key from [doc 01 Part A](#part-a-console-setup-firebase-google-cloud-meta) is enough.

**Why it matters for Firebase:** Google and Facebook sign-in check **which key signed the APK**. A new key = a new fingerprint that Firebase and Meta don't know yet = sign-in fails, even though the same code works on your own phone.

---

### In simple words: release keys and stores

**In one sentence:** Google and Facebook sign-in check which key signed the APK, so when you build a release APK with a new key, you must register that key too.

**An everyday comparison.** The key is like your shop's official stamp:

- The debug key is a practice stamp. Each computer makes its own.
- The release key is the official stamp. You make it once and keep it safe.
- Firebase and Meta are like a bank that only accepts papers with a stamp it has seen before.
- If you lose the official stamp, you can't sign updates for your old customers (on stores that don't re-sign for you).

**The flow:**

```text
keytool -genkeypair ──► dukkan-release.jks   (outside the project, backed up twice)
        │
        ▼
keystore.properties (not in git) ──► app/build.gradle.kts signingConfigs "release"
        │
        ▼
./gradlew :app:assembleRelease ──► release APK
        │
        ├──► Firebase: add release SHA-1 + SHA-256, download google-services.json again
        └──► Meta: add release key hash NEXT TO the debug one
        │
        ▼
share the APK or publish ──► test Google and Facebook sign-in on the INSTALLED APK
```

**The steps, following one example: you send the app to Amira by WhatsApp.**

1. You create the release keystore once (§ 2) and save its passwords in a password manager.
2. You put the path and the passwords in `keystore.properties`, which git ignores (§ 3). Gradle reads them from there.
3. You build the APK with `./gradlew :app:assembleRelease` (§ 3.3).
4. You add the release SHA-1 and SHA-256 in Firebase, and the release key hash in Meta (§ 4).
5. You send the APK. Amira allows "Install unknown apps" and installs it (§ 5).
6. Amira taps "Continue with Google". It works, because Firebase knows the release key. If it works on one phone but not another, check which key signed the installed APK with `apksigner` (§ 4.3).
7. For every update, you send a new APK signed with the **same** key. A different key can't install over the old app.

**Key words:**

| Word | Simple meaning |
|---|---|
| Keystore (`.jks`) | A file that holds your signing key, protected by passwords |
| Debug key | The key Android Studio creates for you. Different on each computer |
| Release key | The key you create once to sign the APK you give to people |
| Signing config | The Gradle block that says which key signs the release build |
| Re-sign | A store (e.g. Google Play App Signing) signs your APK again with its own key. Register that key too |
| `apksigner` | An Android SDK tool that shows which key signed an APK |

**What to remember:**

- Debug builds keep working with the debug key. You need this part only when you share or publish.
- The release keystore is as important as a password: back it up, never put it in git.
- New key = new SHA (Firebase) + new hash (Meta). Keep the debug ones too.
- Always test sign-in on the APK that people really install.

The details are in § 1 to § 6 below.

---

### 1. Debug key vs release key

| | Debug key | Release key |
|---|---|---|
| Created by | Android Studio, automatically (`~/.android/debug.keystore`) | **You**, once |
| Used by | `assembleDebug`, the Run button | `assembleRelease` |
| Same on every computer? | **No.** Each computer has its own | Same file everywhere you keep it |
| Safe to share the APK? | Not meant for it | Yes |
| If lost | Create another one, add its SHA | **You can never update the app for existing users** (on stores that don't re-sign for you) |

> **The release keystore is as important as a password.** Back it up in two places (not in git). Keep its passwords in a password manager.

---

### 2. Create the release keystore (once)

```bash
keytool -genkeypair -v \
  -keystore ~/dukkan-release.jks \
  -alias dukkan \
  -keyalg RSA -keysize 2048 -validity 10000
```

| Part | Meaning |
|---|---|
| `-keystore ~/dukkan-release.jks` | The file to create. **Outside the project folder**, so it can't be committed by accident |
| `-alias dukkan` | The name of the key inside the file |
| `-keyalg RSA -keysize 2048` | A standard, accepted key type |
| `-validity 10000` | About 27 years. Some stores need a long validity |

It asks for a store password, a key password and some name fields. Write the passwords down in your password manager.

---

### 3. Tell Gradle to use it (without putting passwords in git)

#### 3.1 `keystore.properties` in the project root

```properties
storeFile=/Users/YOUR_NAME/dukkan-release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=dukkan
keyPassword=YOUR_KEY_PASSWORD
```

Add it to `.gitignore`:

```
keystore.properties
*.jks
```

#### 3.2 `app/build.gradle.kts`

At the very top of the file:

```kotlin
import java.util.Properties
```

Before the `android { }` block:

```kotlin
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
```

Inside `android { }`, add the signing config and use it in `release`:

```kotlin
    signingConfigs {
        create("release") {
            if (keystoreProperties.isNotEmpty()) {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            // keep your existing release settings here
        }
    }
```

| Line | Why |
|---|---|
| `if (file.exists())` / `isNotEmpty()` | The project still builds on a computer that has no `keystore.properties` (a teammate, a CI) |
| Passwords read from a file | Never in `build.gradle.kts`, which is in git |

#### 3.3 Build the APK

```bash
./gradlew :app:assembleRelease
```

The file is at `app/build/outputs/apk/release/`. Install it on a phone to test.

---

### 4. Register the release key (so sign-in works on that APK)

#### 4.1 Firebase: SHA-1 and SHA-256

```bash
keytool -list -v -keystore ~/dukkan-release.jks -alias dukkan
```

Copy `SHA1` and `SHA256`, then: Firebase → **Project settings → Your apps → Add fingerprint** (both).

Then **download `google-services.json` again** and replace `app/google-services.json`.

#### 4.2 Meta (Facebook): base64 key hash

```bash
keytool -exportcert -alias dukkan -keystore ~/dukkan-release.jks | openssl sha1 -binary | openssl base64
```

Meta → **App settings → Basic → Android platform → Key hashes**: add it **next to** the debug one (keep both, so debug builds keep working).

#### 4.3 If sign-in fails on one phone and works on another

Check **which key** signed the installed APK:

```bash
# apksigner is in the Android SDK: build-tools/<version>/apksigner
apksigner verify --print-certs app-release.apk
```

Compare its SHA-256 with what's registered. This also finds the case where a store **re-signs** your APK with its own key. Then register that key too.

---

### 5. Share the APK directly (free)

- Send the `.apk` by WhatsApp, Telegram or a download link.
- The user must allow **"Install unknown apps"** for the app they opened it from.
- **Google Play Protect** may show a warning for unknown apps. That's normal for apps outside Play.
- Google is rolling out **developer verification** even for apps installed outside Play. Check the current rules on developer.android.com before you rely on this for real customers.
- You must update by sending a **new APK signed with the same key**. A different key can't install over the old one.

---

### 6. Other stores (fees and rules change: check each site)

| Store | Cost (as of my notes) | Notes for Dukkan |
|---|---|---|
| **Google Play** | $25 one time | The biggest reach. If you enable **Play App Signing**, Google re-signs your APK: add the **Play signing SHA** (Play Console → App integrity) to Firebase and its hash to Meta |
| **Samsung Galaxy Store** | Free seller account | Samsung phones only. Reviewed |
| **Xiaomi GetApps** | Free | Xiaomi phones. Registration can be harder outside China |
| **Amazon Appstore** | Free | Small phone audience |
| **Huawei AppGallery** | Free | New Huawei phones have **no Google services**: Google sign-in and Firebase push won't work there. Needs different code (not planned) |
| **Aptoide** | Free | Open store, light review |
| **Direct APK** | Free | Section 5 |

**For every store you add**, repeat § 4 for the key the **installed** APK ends up with. Test one install from the store itself before you tell customers.

#### In Meta's "Select Android Store" box
It's descriptive information about where the app is available. Tick the stores you plan to use. The **key hashes** are what login depends on. You can edit the list later.

**What we selected (2026-12):** Amazon Appstore, APKPure, GetApps Xiaomi, Google Play Store, OPPO App Market, Samsung Galaxy Store, vivo App Store.

| Note | Why |
|---|---|
| APKPure is a third-party mirror, not a store you publish to | Harmless to keep. You can untick it |
| OPPO and vivo are real stores | Not in the table above. Same free-or-cheap idea, but check each one's rules and fees |
| Every store you really use needs a sign-in test | A store may re-sign the APK. See § 4.3 |

---

### Check

- [ ] `dukkan-release.jks` exists **outside** the project and is backed up in two places.
- [ ] `keystore.properties` and `*.jks` are in `.gitignore`.
- [ ] `assembleRelease` produces a signed APK.
- [ ] Release **SHA-1 + SHA-256** are in Firebase, and `google-services.json` is re-downloaded.
- [ ] Release **base64 hash** is in Meta, next to the debug one.
- [ ] Google and Facebook sign-in work on the **release APK** on a real phone.
- [ ] For each extra store: sign-in tested after installing from that store.
