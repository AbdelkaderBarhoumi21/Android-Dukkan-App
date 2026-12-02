# 17: Debug vs Release Keys, Sharing an APK, Other Stores (Do This Later)

**When to read this:** when you want to give the app to someone else as an `.apk` file, or publish outside Google Play (Samsung, Xiaomi, Amazon…). Until then, the debug key from [doc 02](02_console_setup.md) is enough.

**Why it matters for Firebase:** Google and Facebook sign-in check **which key signed the APK**. A new key = a new fingerprint that Firebase and Meta don't know yet = sign-in fails, even though the same code works on your own phone.

---

## 1. Debug key vs release key

| | Debug key | Release key |
|---|---|---|
| Created by | Android Studio, automatically (`~/.android/debug.keystore`) | **You**, once |
| Used by | `assembleDebug`, the Run button | `assembleRelease` |
| Same on every computer? | **No.** Each computer has its own | Same file everywhere you keep it |
| Safe to share the APK? | Not meant for it | Yes |
| If lost | Create another one, add its SHA | **You can never update the app for existing users** (on stores that don't re-sign for you) |

> **The release keystore is as important as a password.** Back it up in two places (not in git). Keep its passwords in a password manager.

---

## 2. Create the release keystore (once)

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

## 3. Tell Gradle to use it (without putting passwords in git)

### 3.1 `keystore.properties` in the project root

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

### 3.2 `app/build.gradle.kts`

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

### 3.3 Build the APK

```bash
./gradlew :app:assembleRelease
```

The file is at `app/build/outputs/apk/release/`. Install it on a phone to test.

---

## 4. Register the release key (so sign-in works on that APK)

### 4.1 Firebase: SHA-1 and SHA-256

```bash
keytool -list -v -keystore ~/dukkan-release.jks -alias dukkan
```

Copy `SHA1` and `SHA256`, then: Firebase → **Project settings → Your apps → Add fingerprint** (both).

Then **download `google-services.json` again** and replace `app/google-services.json`.

### 4.2 Meta (Facebook): base64 key hash

```bash
keytool -exportcert -alias dukkan -keystore ~/dukkan-release.jks | openssl sha1 -binary | openssl base64
```

Meta → **App settings → Basic → Android platform → Key hashes**: add it **next to** the debug one (keep both, so debug builds keep working).

### 4.3 If sign-in fails on one phone and works on another

Check **which key** signed the installed APK:

```bash
# apksigner is in the Android SDK: build-tools/<version>/apksigner
apksigner verify --print-certs app-release.apk
```

Compare its SHA-256 with what's registered. This also finds the case where a store **re-signs** your APK with its own key. Then register that key too.

---

## 5. Share the APK directly (free)

- Send the `.apk` by WhatsApp, Telegram or a download link.
- The user must allow **"Install unknown apps"** for the app they opened it from.
- **Google Play Protect** may show a warning for unknown apps. That's normal for apps outside Play.
- Google is rolling out **developer verification** even for apps installed outside Play. Check the current rules on developer.android.com before you rely on this for real customers.
- You must update by sending a **new APK signed with the same key**. A different key can't install over the old one.

---

## 6. Other stores (fees and rules change: check each site)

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

### In Meta's "Select Android Store" box
It's descriptive information about where the app is available. Tick the stores you plan to use. The **key hashes** are what login depends on. You can edit the list later.

**What we selected (2026-12):** Amazon Appstore, APKPure, GetApps Xiaomi, Google Play Store, OPPO App Market, Samsung Galaxy Store, vivo App Store.

| Note | Why |
|---|---|
| APKPure is a third-party mirror, not a store you publish to | Harmless to keep. You can untick it |
| OPPO and vivo are real stores | Not in the table above. Same free-or-cheap idea, but check each one's rules and fees |
| Every store you really use needs a sign-in test | A store may re-sign the APK. See § 4.3 |

---

## Check

- [ ] `dukkan-release.jks` exists **outside** the project and is backed up in two places.
- [ ] `keystore.properties` and `*.jks` are in `.gitignore`.
- [ ] `assembleRelease` produces a signed APK.
- [ ] Release **SHA-1 + SHA-256** are in Firebase, and `google-services.json` is re-downloaded.
- [ ] Release **base64 hash** is in Meta, next to the debug one.
- [ ] Google and Facebook sign-in work on the **release APK** on a real phone.
- [ ] For each extra store: sign-in tested after installing from that store.
