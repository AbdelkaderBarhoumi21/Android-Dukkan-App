# 14: Auth screens (Figma 02 · Sign in & sign up, 02b · Email verification)

This doc rebuilds the **presentation layer** of the auth flow exactly as Figma draws it:

```
02.1 Welcome ──► 02.2 Log in ──► 02.4 Forgot password
      │                │
      └──► 02.3 Sign up (1/2) ──► 02.6 / 02.7 Verify email (2/2) ──► 02.5 All set ──► Home
```

Every file here is complete and compiles: the code blocks are copied from the project. **Firebase is not wired yet**: each ViewModel has a `// TODO(firebase): …` line where the auth guide's use case goes ([auth_feature_implementation_guide.md](../../auth/auth_feature_implementation_guide.md)). Until then the screens behave as if every call succeeded, so you can run and click through the whole flow.

**Before you start:** docs 02–13, 16 and 17 §3 (shared components) are typed.

---

## Contents

- [0. Decisions](#0-decisions)
- [1. Order](#1-order)
- [2. Shared pieces](#2-shared-pieces)
- [3. Welcome (02.1)](#3-welcome-021)
- [4. Log in (02.2)](#4-log-in-022)
- [5. Sign up (02.3)](#5-sign-up-023)
- [6. Forgot password (02.4)](#6-forgot-password-024)
- [7. Verify email (02.6 / 02.7)](#7-verify-email-026--027)
- [8. All set (02.5)](#8-all-set-025)
- [9. Navigation](#9-navigation)
- [10. Auth data placeholder](#10-auth-data-placeholder)
- [11. Strings](#11-strings)
- [12. Delete the old code](#12-delete-the-old-code)
- [Check](#check)

---

## 0. Decisions

| # | Figma / design system | Old code | Now |
|---|---|---|---|
| 1 | Welcome offers **Google + Facebook** + email | Google + Apple | Google + Facebook (both `TODO(social-login)`) |
| 2 | Sign up has no "Confirm password", it has an eye toggle + strength meter | `confirmPassword` | Removed |
| 3 | "Keep me logged in" only on Log in | also on Sign up | Sign up always remembers the new account |
| 4 | Sign up adds **Full name**, **Terms (required)**, **"Send me deals by email"** | missing | Added (validators already in `AuthFormValidator`) |
| 5 | Sign up is step **1/2**, verification **2/2**, then **All set** once | — | `AppStepIndicator`, All set route |
| 6 | **Feedback is a toast** (02.4 "Reset link sent"); a state that stays is an **inline alert** (02.7 "Your email isn't verified yet", DS 4.4 `Inline alert`) | `AppMessageBanner` under the form | Server errors and confirmations are **toasts** (doc 12.11). Field errors stay **under the field**. 02.7 uses `AppInlineAlert(Error)` (doc 12.12b). The "Check your inbox" / "Can't find it?" cards are `AppNoticeCard`. `AppMessageBanner` is deleted. |
| 7 | No "Reset password" screen: Firebase's reset link opens Firebase's own page | `ResetPasswordScreen` | Deleted. Forgot password ends at "Open email app". |
| 8 | Verify email shows the address on a "Sent to" card | read from `GetCurrentUserUseCase` (not written yet) | Passed in the route from Sign up (`TODO(firebase)` to read it from the user later) |

**Where does feedback go?** One rule for the whole app:

| Kind | Example | Shows as |
|---|---|---|
| A field is wrong | "Enter a valid email" | helper text under that field (`AppTextField(status = Error)`) |
| Something happened / failed on the server | "Reset link sent", "Wrong password", "No internet" | **toast** (`AppToastHost`, sent by the ViewModel as `ShowToast(AppToastMessage)`) |
| A problem with the screen's state, that stays until closed | "Your email isn't verified yet" | **inline alert** (`AppInlineAlert`) |
| Information about the screen, that stays | "Check your inbox", "Can't find it?" | **notice card** (`AppNoticeCard`) |

---

## 1. Order

1. Icons: `mail-check` and `mail-open` (doc 09, they're not on the Figma sheet). Everything else is already there.
2. Shared pieces (§2). Build.
3. Strings (§11). Build.
4. Screens in flow order: Welcome, Log in, Sign up, Verify email, All set, Forgot password. Build after each.
5. Navigation (§9) and the auth data placeholder (§10). Build and run the whole flow.
6. Delete the old code (§12).

---

## 2. Shared pieces

| File | Folder | Why there |
|---|---|---|
| `AppLinks` | `core/utils/constants` | URLs, not UI |
| `AppToastMessage` | `core/common/components/feedback` | every ViewModel that shows a toast |
| `AppNoticeCard` | `core/common/components/feedback` | inline success / info cards everywhere |
| `AppInlineAlert` | `core/common/components/feedback` | DS 4.4 inline alert (doc 12.12b) |
| `AppOrDivider` | `core/common/components/dividers` | "or" between buttons (auth now, checkout later) |
| `AppStepIndicator` | `core/common/components/display` | any multi-step flow |
| `AppIconTile` (changed) | `core/common/components/display` | gradient tiles |
| `AppPromptLink` | `core/common/components/buttons` | doc 17 §3.6 |
| `openEmailApp()` | `core/utils/extension` | two screens open the mail app |
| `AuthFormColumn`, `legalText`, `AuthHeader`, `ResendPrompt` | `features/auth/presentation/components/common` | auth only |

### `core/utils/constants/AppLinks.kt`

```kotlin
package com.example.dukkanapp.core.utils.constants

/** Public web pages opened from the app. Replace with the real URLs before release. */
object AppLinks {
    const val TERMS = "https://dukkan.tn/terms"
    const val PRIVACY = "https://dukkan.tn/privacy"
}
```

### `feedback/AppToastMessage.kt`

The ViewModel can't hold a `Context`, so it can't build strings. It sends `AppUiText`; the screen turns it into text when it shows the toast.

```kotlin
package com.example.dukkanapp.core.common.components.feedback

import android.content.Context
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.core.common.text.asString

/**
 * What a ViewModel sends to show a toast. It holds [AppUiText], not strings, so the ViewModel
 * never needs a Context; the screen turns it into [AppToastData] with [toToastData].
 */
data class AppToastMessage(
    val title: AppUiText,
    val type: AppToastType,
    val subtitle: AppUiText? = null,
)

fun AppToastMessage.toToastData(context: Context): AppToastData = AppToastData(
    title = title.asString(context),
    type = type,
    subtitle = subtitle?.asString(context),
)

/** Shortcut for `toastState.show(message.toToastData(context))`. */
fun AppToastState.show(message: AppToastMessage, context: Context) = show(message.toToastData(context))

/** Any failure from a repository becomes an Error toast with its user-facing message. */
fun AppFailure.toToastMessage(): AppToastMessage = AppToastMessage(title = toUiText(), type = AppToastType.Error)
```

How a screen uses it (the same five lines in every auth screen):

```kotlin
val toastState = rememberAppToastState()
val context = LocalContext.current
AppCollectEffect(viewModel.effect) { effect ->
    when (effect) {
        is LoginEffect.ShowToast -> toastState.show(effect.message, context)
        // … navigation effects …
    }
}
LoginScreenContent(state, viewModel::onIntent, toastState) // → AppScaffold(toastState = toastState)
```

### `AppToastHost` / `AppScaffold`: bottom offset

The bottom placement used to always leave room for the bottom nav (`navBar + space12`). Auth screens have no nav bar, so the offset is now a parameter. In `AppToastHost` add the parameter and use it:

```kotlin
fun AppToastHost(
    state: AppToastState,
    modifier: Modifier = Modifier,
    placement: AppToastPlacement = AppToastPlacement.Top,
    bottomOffset: Dp = AppDimens.navBar + AppDimens.space12,
) {
    // …
                        Modifier
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(bottom = bottomOffset)
```

In `AppScaffold` add `toastBottomOffset: Dp = AppDimens.space12` and pass it on: `AppToastHost(state = it, placement = toastPlacement, bottomOffset = toastBottomOffset)`.

### `feedback/AppNoticeCard.kt`

```kotlin
package com.example.dukkanapp.core.common.components.feedback

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.theme.appShadow
import com.example.dukkanapp.core.utils.constants.AppIcons

/**
 * Inline card that explains the state of the screen (it stays; a toast goes away):
 * - [Success]: `status/success-soft`, `radius/lg`, everything in `status/success-text`
 *   (Figma 02.4 "Check your inbox").
 * - [Neutral]: white card with `Elevation/Card`, `radius/card`, icon in `brand`
 *   (Figma 02.7 "Can't find it?").
 *
 * Errors are never shown here: they go to a toast (doc 12.11).
 */
enum class AppNoticeTone { Success, Neutral }

@Composable
fun AppNoticeCard(
    title: String,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    tone: AppNoticeTone = AppNoticeTone.Neutral,
    lines: List<String> = emptyList(),
) {
    val c = AppTheme.colors
    val isSuccess = tone == AppNoticeTone.Success
    val shape: Shape = RoundedCornerShape(if (isSuccess) AppDimens.radiusLg else AppDimens.radiusCard)
    val titleColor: Color = if (isSuccess) c.successText else c.textPrimary
    val bodyColor: Color = if (isSuccess) c.successText else c.textSecondary
    val iconColor: Color = if (isSuccess) c.success else c.brand

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (isSuccess) Modifier else Modifier.appShadow(AppTheme.shadows.card, shape))
            .background(if (isSuccess) c.successSoft else c.card, shape)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(AppDimens.space16),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space12),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier
                .padding(top = AppDimens.space2)
                .size(AppDimens.iconSm),
        )
        Column(verticalArrangement = Arrangement.spacedBy(AppDimens.space2)) {
            Text(title, style = AppTheme.textStyles.bodyStrong, color = titleColor)
            lines.forEach { line ->
                Text(line, style = AppTheme.textStyles.supporting, color = bodyColor)
            }
        }
    }
}

@Preview
@Composable
private fun AppNoticeCardPreview() {
    AppTheme {
        Column(Modifier.padding(AppDimens.space16), verticalArrangement = Arrangement.spacedBy(AppDimens.space12)) {
            AppNoticeCard(
                title = "Check your inbox",
                icon = AppIcons.Mail,
                tone = AppNoticeTone.Success,
                lines = listOf("Link sent to amira@gmail.com", "It expires in 1 hour."),
            )
            AppNoticeCard(
                title = "Can't find it?",
                icon = AppIcons.Info,
                lines = listOf("Check Spam or Promotions.", "Links expire after 24 hours."),
            )
        }
    }
}
```

### `dividers/AppOrDivider.kt`

Figma's divider has hairlines on both sides ("Divider", `border/default`) and the text in `helper` `textTertiary`.

```kotlin
package com.example.dukkanapp.core.common.components.dividers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme

/** Figma `Divider`: hairlines in `border/default` with "or" / "or continue with" in `helper` `text/tertiary`. */
@Composable
fun AppOrDivider(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space12),
    ) {
        HorizontalDivider(Modifier.weight(1f), thickness = AppDimens.strokeHairline, color = AppTheme.colors.border)
        Text(text = text, style = AppTheme.textStyles.helper, color = AppTheme.colors.textTertiary)
        HorizontalDivider(Modifier.weight(1f), thickness = AppDimens.strokeHairline, color = AppTheme.colors.border)
    }
}

@Preview(showBackground = true)
@Composable
private fun AppOrDividerPreview() {
    AppTheme { AppOrDivider("or continue with") }
}
```

### `display/AppStepIndicator.kt`

```kotlin
package com.example.dukkanapp.core.common.components.display

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.dukkanapp.R
import com.example.dukkanapp.core.theme.AppTheme

/**
 * "Step x of y" in a top bar (Figma 02.3 "1/2", 02.6 "2/2"): a progress track that fills the row,
 * then the count in `labelMedium` `text/secondary`. Call it from `AppScaffold(topBarActions = { … })`.
 */
@Composable
fun RowScope.AppStepIndicator(step: Int, totalSteps: Int) {
    AppProgressBar(
        progress = step.toFloat() / totalSteps,
        modifier = Modifier.weight(1f),
    )
    Text(
        text = stringResource(R.string.step_count, step, totalSteps),
        style = MaterialTheme.typography.labelMedium,
        color = AppTheme.colors.textSecondary,
    )
}
```

### `display/AppIconTile.kt` (changed: accepts a gradient)

```kotlin
package com.example.dukkanapp.core.common.components.display

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons

/**
 * A decorative tile holding one icon. The text next to it carries the meaning.
 * Pass [container] as a gradient for the brand tiles (auth headers, gift tile) or a solid colour.
 */
@Composable
fun AppIconTile(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    size: Dp = AppDimens.infoTile,
    iconSize: Dp = AppDimens.iconMd,
    radius: Dp = AppDimens.radiusFull,
    container: Brush = SolidColor(AppTheme.colors.card),
    iconColor: Color = AppTheme.colors.brand,
) {
    Box(
        modifier = modifier
            .size(size)
            .background(container, RoundedCornerShape(radius)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Preview
@Composable
private fun AppIconTilePreview() {
    AppTheme {
        AppIconTile(
            icon = AppIcons.UserPlus,
            size = AppDimens.logoMark,
            iconSize = AppDimens.icon,
            radius = AppDimens.radiusMd,
            container = AppTheme.gradients.brand,
            iconColor = AppTheme.colors.onBrand,
        )
    }
}
```

### `core/utils/extension/ContextExtension.kt`

```kotlin
package com.example.dukkanapp.core.utils.extension

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent

/**
 * Opens the user's mail app on its inbox (not a "compose" screen).
 * Returns false when the device has no mail app, so the caller can say so instead of crashing.
 */
fun Context.openEmailApp(): Boolean {
    val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
```

### `common/AuthFormColumn.kt`

Every auth screen scrolls (small phones, big fonts, keyboard) **and** keeps its footer at the bottom when there is room. The trick is a minimum height equal to the viewport: `Spacer(Modifier.weight(1f))` then takes the free space, and when the content is taller the column simply scrolls. `BoxWithConstraints` sits outside the scroll so `maxHeight` is the real screen height.

```kotlin
package com.example.dukkanapp.features.auth.presentation.components.common

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.utils.extension.clearFocusOnTap

@Composable
fun AuthFormColumn(
    padding: PaddingValues,
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(padding)
            .clearFocusOnTap()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(
                    horizontal = AppDimens.screenPadding
                )
                .padding(
                    bottom = AppDimens.space16
                ),
            horizontalAlignment = horizontalAlignment,
            content = content
        )
    }
}
```

### `common/LegalText.kt`

"By continuing you accept the **Terms** and **Privacy Policy**": two words of a translated sentence are links. `indexOf` finds them in any language; `LinkAnnotation.Clickable` makes TalkBack list them as links.

```kotlin
package com.example.dukkanapp.features.auth.presentation.components.common

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.example.dukkanapp.R
import com.example.dukkanapp.core.theme.AppTheme

/**
 * Builds "<template with %1$s = Terms, %2$s = Privacy Policy>" where both
 * placeholders are tappable brand-colored links.
 */
@Composable
fun legalText(
    @StringRes templateRes: Int,
    onTermsClick: () -> Unit,
    onPrivacyClick: () -> Unit,
): AnnotatedString {
    val terms = stringResource(R.string.auth_terms)
    val privacy = stringResource(R.string.auth_privacy)
    val sentence = stringResource(templateRes, terms, privacy)
    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = AppTheme.colors.brand,
            fontWeight = FontWeight.Bold
        )
    )

    return buildAnnotatedString {
        append(sentence)
        val termsStart = sentence.indexOf(terms)
        if (termsStart >= 0) {
            addLink(
                LinkAnnotation.Clickable("terms", linkStyles) { onTermsClick() },
                termsStart,
                termsStart + terms.length
            )
        }
        val privacyStart = sentence.indexOf(privacy)
        if (privacyStart >= 0) {
            addLink(
                LinkAnnotation.Clickable("privacy", linkStyles) { onPrivacyClick() },
                privacyStart,
                privacyStart + privacy.length
            )
        }
    }
}
```

### `common/AuthHeader.kt` (replaces `AppAuthHeader`)

| Screen | Logo | Align |
|---|---|---|
| 02.1 Welcome | mark 48 (`logoMark`) | centre |
| 02.2 Log in | mark 32 (`logoMarkSm`) | centre |
| 02.3 Sign up · 02.4 Forgot · 02.6 Verify | 48 dp gradient tile (`radiusMd`) with `user-plus` · `lock` · `mail-check` 20 dp | start |

Gaps: logo → title `space24` (mark) or `space16` (tile); title → subtitle `space4`.

```kotlin
package com.example.dukkanapp.features.auth.presentation.components.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.example.dukkanapp.core.common.components.AppLogoMark
import com.example.dukkanapp.core.common.components.display.AppIconTile
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme

/** What sits above the title. */
sealed interface AuthHeaderLogo {
    /** The Dukkan mark, centred header (02.1 Welcome 48 dp, 02.2 Log in 32 dp). */
    data class Mark(val size: Dp) : AuthHeaderLogo

    /** 48 dp brand gradient tile with a white icon, start-aligned header (02.3, 02.4, 02.6). */
    data class Tile(@param:DrawableRes val icon: Int) : AuthHeaderLogo
}

/** Logo or tile, then the title (`headlineLarge` 24 ExtraBold) and the subtitle (`bodySmall`). */
@Composable
fun AuthHeader(
    title: String,
    subtitle: String,
    logo: AuthHeaderLogo,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val centered = logo is AuthHeaderLogo.Mark
    val textAlign = if (centered) TextAlign.Center else TextAlign.Start

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        when (logo) {
            is AuthHeaderLogo.Mark -> AppLogoMark(size = logo.size)
            is AuthHeaderLogo.Tile -> AppIconTile(
                icon = logo.icon,
                size = AppDimens.logoMark,
                iconSize = AppDimens.icon,
                radius = AppDimens.radiusMd,
                container = AppTheme.gradients.brand,
                iconColor = colors.onBrand,
            )
        }
        Spacer(Modifier.height(if (centered) AppDimens.space24 else AppDimens.space16))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            color = colors.textPrimary,
            textAlign = textAlign,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(AppDimens.space4))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            textAlign = textAlign,
        )
    }
}
```

> The alignment follows the logo type: a mark means centred, a tile means start-aligned (right in Arabic). A `sealed interface` makes `when (logo)` cover both cases, and the compiler checks it.

### `common/ResendPrompt.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.components.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppPromptLink
import com.example.dukkanapp.core.utils.constants.AppIcons
import java.util.Locale

/**
 * "Didn't get it? Resend in 0:42" (clock, disabled) → "Didn't get it? Resend link" (refresh, enabled).
 * Figma 02.4 and 02.6 / 02.7. The countdown always uses Latin digits, like prices.
 */
@Composable
fun ResendPrompt(
    cooldownSeconds: Int,
    onResend: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val isCountingDown = cooldownSeconds > 0
    AppPromptLink(
        prompt = stringResource(R.string.resend_prompt),
        action = if (isCountingDown) {
            stringResource(R.string.resend_in, String.format(Locale.ROOT, "0:%02d", cooldownSeconds))
        } else {
            stringResource(R.string.verify_resend_link)
        },
        onClick = onResend,
        enabled = enabled && !isCountingDown,
        leadingIcon = if (isCountingDown) AppIcons.Clock else AppIcons.RefreshCw,
        modifier = modifier,
    )
}
```

---

## 3. Welcome (02.1)

| y | Element | Component and tokens |
|---|---|---|
| 0–520 | aurora | `AppScaffold(background = AuroraTall)` |
| 134 | mark 48 | `AuthHeader(Mark(logoMark))` |
| 223 | "Welcome to Dukkan" | `headlineLarge` |
| 262 | subtitle (2 lines) | `bodySmall` `textSecondary` |
| 322 | ⚡ 30 min · 💵 Cash on delivery · ↻ Easy returns | `iconXs` `brand` + `helper` `textLabel` |
| 446 / 510 | Continue with Google / Facebook | `AppSocialButton`, full width, gap `space12` |
| 583 | — or — | `AppOrDivider`, `space20` above and below |
| 618 | ✉ Continue with email | `AppButton(Primary)` |
| 688 | By continuing you accept the **Terms** and **Privacy Policy** | `supporting` `textSecondary`, links `brand` |
| 776 | Already have an account? **Log in** | `AppPromptLink` |

No ViewModel: every action is navigation or an external link.

### `components/authoptions/AuthOptionsScreenContent.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.components.authoptions

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppButton
import com.example.dukkanapp.core.common.components.buttons.AppPromptLink
import com.example.dukkanapp.core.common.components.buttons.AppSocialButton
import com.example.dukkanapp.core.common.components.dividers.AppOrDivider
import com.example.dukkanapp.core.common.components.scaffold.AppScaffold
import com.example.dukkanapp.core.common.components.scaffold.AppScreenBackground
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPreviews
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.auth.presentation.components.common.AuthFormColumn
import com.example.dukkanapp.features.auth.presentation.components.common.AuthHeader
import com.example.dukkanapp.features.auth.presentation.components.common.AuthHeaderLogo
import com.example.dukkanapp.features.auth.presentation.components.common.legalText

/** Figma 02.1 · Welcome. No ViewModel: every action is navigation or an external link. */
@Composable
fun AuthOptionsScreenContent(
    onGoogleClick: () -> Unit,
    onFacebookClick: () -> Unit,
    onEmailClick: () -> Unit,
    onLoginClick: () -> Unit,
    onTermsClick: () -> Unit,
    onPrivacyClick: () -> Unit,
) {
    AppScaffold(background = AppScreenBackground.AuroraTall) { padding ->
        AuthFormColumn(padding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(AppDimens.space64))
            AuthHeader(
                title = stringResource(R.string.auth_welcome_title),
                subtitle = stringResource(R.string.auth_welcome_subtitle),
                logo = AuthHeaderLogo.Mark(size = AppDimens.logoMark),
            )
            Spacer(Modifier.height(AppDimens.space16))
            AuthPerksRow()

            Spacer(
                Modifier
                    .weight(1f)
                    .heightIn(min = AppDimens.space32),
            )

            AppSocialButton(
                text = stringResource(R.string.auth_welcome_google),
                logo = painterResource(AppIcons.Google),
                onClick = onGoogleClick,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(AppDimens.space12))
            AppSocialButton(
                text = stringResource(R.string.auth_welcome_facebook),
                logo = painterResource(AppIcons.Facebook),
                onClick = onFacebookClick,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(AppDimens.space20))
            AppOrDivider(text = stringResource(R.string.auth_welcome_or))
            Spacer(Modifier.height(AppDimens.space20))
            AppButton(
                text = stringResource(R.string.auth_welcome_email),
                onClick = onEmailClick,
                leadingIcon = painterResource(AppIcons.Mail),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(AppDimens.space16))
            Text(
                text = legalText(R.string.auth_legal_consent, onTermsClick, onPrivacyClick),
                style = AppTheme.textStyles.supporting,
                color = AppTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
            )

            Spacer(
                Modifier
                    .weight(1f)
                    .heightIn(min = AppDimens.space24),
            )

            AppPromptLink(
                prompt = stringResource(R.string.auth_already_have_account),
                action = stringResource(R.string.action_log_in),
                onClick = onLoginClick,
            )
        }
    }
}

/** Figma "Perks": 30 min · Cash on delivery · Easy returns (14 dp `brand` icon + `helper` text). */
@Composable
private fun AuthPerksRow() {
    Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.space16)) {
        AuthPerk(icon = AppIcons.Zap, text = stringResource(R.string.auth_perk_fast))
        AuthPerk(icon = AppIcons.Banknote, text = stringResource(R.string.auth_perk_cash))
        AuthPerk(icon = AppIcons.RefreshCw, text = stringResource(R.string.auth_perk_returns))
    }
}

@Composable
private fun AuthPerk(@DrawableRes icon: Int, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space4),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = AppTheme.colors.brand, modifier = Modifier.size(AppDimens.iconXs))
        Text(text, style = AppTheme.textStyles.helper, color = AppTheme.colors.textLabel)
    }
}

@AppPreviews
@Composable
private fun AuthOptionsPreview() {
    AppTheme { AuthOptionsScreenContent({}, {}, {}, {}, {}, {}) }
}
```

### `screens/AuthOptionsScreen.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import com.example.dukkanapp.core.utils.constants.AppLinks
import com.example.dukkanapp.features.auth.presentation.components.authoptions.AuthOptionsScreenContent

@Composable
fun AuthOptionsScreen(
    onNavigateToLogin: () -> Unit,
    onNavigateToSignUp: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    AuthOptionsScreenContent(
        onGoogleClick = { /* TODO(social-login): Google sign-in (auth guide §15) */ },
        onFacebookClick = { /* TODO(social-login): Facebook sign-in */ },
        onEmailClick = onNavigateToSignUp,
        onLoginClick = onNavigateToLogin,
        onTermsClick = { uriHandler.openUri(AppLinks.TERMS) },
        onPrivacyClick = { uriHandler.openUri(AppLinks.PRIVACY) },
    )
}
```

---

## 4. Log in (02.2)

| y | Element | Component and tokens |
|---|---|---|
| 0–610 | aurora | `AuroraShort` |
| 58 | ← back | `AppScaffold(onNavigationBack = …)` |
| 119 | mark 32 | `AuthHeader(Mark(logoMarkSm))` |
| 175 / 210 | "Welcome back" / "Log in to track orders and see your coupons." | centred |
| 254 | Email (focused: white + brand border + ring, × clear) | `AppTextField` + `ClearTextButton` (`cd_clear_text`) |
| 346 | Password (eye) | `AppPasswordTextField` |
| 436 | ☑ Keep me logged in · **Forgot password?** | `AppCheckbox` + `AppButton(Ghost, Small)` |
| 484 | Log in → | `AppButton(Primary)` |
| 567 | — or continue with — | `AppOrDivider` |
| 600 | Google · Facebook (half width each) | two `AppSocialButton`, `weight(1f)`, gap `space12` |
| 776 | New to Dukkan? **Create account** | `AppPromptLink` |

### `logic/login/LoginUiState.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.login

import com.example.dukkanapp.core.common.text.AppUiText

/** Field errors live here (shown under the field). Errors from the server are toasts: see [LoginEffect.ShowToast]. */
data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val emailError: AppUiText? = null,
    val passwordError: AppUiText? = null,
    val rememberMe: Boolean = true,
    val isLoading: Boolean = false,
)
```

### `logic/login/LoginIntent.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.login

sealed interface LoginIntent {
    data class EmailChanged(val email: String) : LoginIntent
    data class PasswordChanged(val password: String) : LoginIntent
    data class RememberMeChanged(val checked: Boolean) : LoginIntent
    data object LoginClicked : LoginIntent
    data object GoogleClicked : LoginIntent
    data object FacebookClicked : LoginIntent
    data object ForgotPasswordClicked : LoginIntent
    data object SignUpClicked : LoginIntent
    data object BackClicked : LoginIntent
}
```

### `logic/login/LoginEffect.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.login

import com.example.dukkanapp.core.common.components.feedback.AppToastMessage

sealed interface LoginEffect {
    data object NavigateToHome : LoginEffect
    data object NavigateToSignUp : LoginEffect
    data object NavigateToForgotPassword : LoginEffect
    data object NavigateBack : LoginEffect

    /** A failure from the server ("Wrong email or password", "No internet"…), Figma toast 4.4. */
    data class ShowToast(val message: AppToastMessage) : LoginEffect
}
```

### `logic/login/LoginViewModel.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.login

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.features.auth.domain.validation.AuthFormValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor() : AppViewModel<LoginUiState, LoginIntent, LoginEffect>(
    initialState = LoginUiState(),
) {
    override fun onIntent(intent: LoginIntent) {
        when (intent) {
            // Typing again clears that field's error.
            is LoginIntent.EmailChanged -> setState { copy(email = intent.email, emailError = null) }
            is LoginIntent.PasswordChanged -> setState { copy(password = intent.password, passwordError = null) }
            is LoginIntent.RememberMeChanged -> setState { copy(rememberMe = intent.checked) }
            LoginIntent.LoginClicked -> onLoginClicked()
            LoginIntent.GoogleClicked -> Unit // TODO(social-login): Google sign-in (auth guide §15)
            LoginIntent.FacebookClicked -> Unit // TODO(social-login): Facebook sign-in
            LoginIntent.SignUpClicked -> sendEffect(LoginEffect.NavigateToSignUp)
            LoginIntent.ForgotPasswordClicked -> sendEffect(LoginEffect.NavigateToForgotPassword)
            LoginIntent.BackClicked -> sendEffect(LoginEffect.NavigateBack)
        }
    }

    private fun onLoginClicked() {
        val current = currentState
        if (current.isLoading) return

        val emailError = AuthFormValidator.validateEmail(current.email.trim())
        val passwordError = AuthFormValidator.validateExistingPassword(current.password)
        if (emailError != null || passwordError != null) {
            setState { copy(emailError = emailError?.toUiText(), passwordError = passwordError?.toUiText()) }
            return
        }

        // Set synchronously, before launch, so a double tap can't start two logins.
        setState { copy(isLoading = true) }
        viewModelScope.launch {
            // TODO(firebase): signInWithEmail(email, password, rememberMe)
            //   .onSuccess { sendEffect(LoginEffect.NavigateToHome) }
            //   .onFailure { failure -> sendEffect(LoginEffect.ShowToast(failure.toToastMessage())) }
            setState { copy(isLoading = false) }
            sendEffect(LoginEffect.NavigateToHome)
        }
    }
}
```

> **The old file didn't compile:** its `when` didn't handle `GoogleClicked` and `FacebookClicked`. Kotlin requires a `when` over a sealed type to cover every case.

### `screens/LoginScreen.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dukkanapp.core.common.components.feedback.rememberAppToastState
import com.example.dukkanapp.core.common.components.feedback.show
import com.example.dukkanapp.core.common.mvi.AppCollectEffect
import com.example.dukkanapp.features.auth.presentation.components.login.LoginScreenContent
import com.example.dukkanapp.features.auth.presentation.logic.login.LoginEffect
import com.example.dukkanapp.features.auth.presentation.logic.login.LoginViewModel

@Composable
fun LoginScreen(
    onNavigateToHome: () -> Unit,
    onNavigateToForgotPassword: () -> Unit,
    onNavigateToSignUp: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toastState = rememberAppToastState()
    val context = LocalContext.current

    AppCollectEffect(viewModel.effect) { effect ->
        when (effect) {
            LoginEffect.NavigateToHome -> onNavigateToHome()
            LoginEffect.NavigateToForgotPassword -> onNavigateToForgotPassword()
            LoginEffect.NavigateToSignUp -> onNavigateToSignUp()
            LoginEffect.NavigateBack -> onNavigateBack()
            is LoginEffect.ShowToast -> toastState.show(effect.message, context)
        }
    }

    LoginScreenContent(state = state, onIntent = viewModel::onIntent, toastState = toastState)
}
```

### `components/login/LoginScreenContent.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.components.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppButton
import com.example.dukkanapp.core.common.components.buttons.AppPromptLink
import com.example.dukkanapp.core.common.components.buttons.AppSocialButton
import com.example.dukkanapp.core.common.components.dividers.AppOrDivider
import com.example.dukkanapp.core.common.components.feedback.AppToastState
import com.example.dukkanapp.core.common.components.feedback.rememberAppToastState
import com.example.dukkanapp.core.common.components.scaffold.AppScaffold
import com.example.dukkanapp.core.common.components.scaffold.AppScreenBackground
import com.example.dukkanapp.core.common.components.selection.AppCheckbox
import com.example.dukkanapp.core.common.components.textfield.AppFieldStatus
import com.example.dukkanapp.core.common.components.textfield.AppPasswordTextField
import com.example.dukkanapp.core.common.components.textfield.AppTextField
import com.example.dukkanapp.core.common.text.asString
import com.example.dukkanapp.core.theme.AppButtonSize
import com.example.dukkanapp.core.theme.AppButtonVariant
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPreviews
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.auth.presentation.components.common.AuthFormColumn
import com.example.dukkanapp.features.auth.presentation.components.common.AuthHeader
import com.example.dukkanapp.features.auth.presentation.components.common.AuthHeaderLogo
import com.example.dukkanapp.features.auth.presentation.logic.login.LoginIntent
import com.example.dukkanapp.features.auth.presentation.logic.login.LoginUiState

/** Figma 02.2 · Log in. */
@Composable
fun LoginScreenContent(
    state: LoginUiState,
    onIntent: (LoginIntent) -> Unit,
    toastState: AppToastState,
) {
    val focusManager = LocalFocusManager.current
    AppScaffold(
        background = AppScreenBackground.AuroraShort,
        onNavigationBack = { onIntent(LoginIntent.BackClicked) },
        toastState = toastState,
    ) { padding ->
        AuthFormColumn(padding = padding) {
            Spacer(Modifier.height(AppDimens.space16))
            AuthHeader(
                title = stringResource(R.string.login_title),
                subtitle = stringResource(R.string.login_subtitle),
                logo = AuthHeaderLogo.Mark(size = AppDimens.logoMarkSm),
            )
            Spacer(Modifier.height(AppDimens.space24))

            AppTextField(
                value = state.email,
                onValueChange = { onIntent(LoginIntent.EmailChanged(it)) },
                label = stringResource(R.string.label_email),
                placeholder = stringResource(R.string.auth_email_placeholder),
                leadingIcon = painterResource(AppIcons.Mail),
                trailingIcon = if (state.email.isNotEmpty()) {
                    { ClearTextButton(onClick = { onIntent(LoginIntent.EmailChanged("")) }) }
                } else {
                    null
                },
                helperText = state.emailError?.asString(),
                status = if (state.emailError != null) AppFieldStatus.Error else AppFieldStatus.Default,
                enabled = !state.isLoading,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
            )
            Spacer(Modifier.height(AppDimens.space16))
            AppPasswordTextField(
                value = state.password,
                onValueChange = { onIntent(LoginIntent.PasswordChanged(it)) },
                label = stringResource(R.string.label_password),
                placeholder = stringResource(R.string.label_password),
                helperText = state.passwordError?.asString(),
                status = if (state.passwordError != null) AppFieldStatus.Error else AppFieldStatus.Default,
                enabled = !state.isLoading,
                keyboardActions = KeyboardActions(onDone = {
                    focusManager.clearFocus()
                    onIntent(LoginIntent.LoginClicked)
                }),
            )
            Spacer(Modifier.height(AppDimens.space8))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AppCheckbox(
                    checked = state.rememberMe,
                    onCheckedChange = { onIntent(LoginIntent.RememberMeChanged(it)) },
                    label = stringResource(R.string.login_remember_me),
                    enabled = !state.isLoading,
                    modifier = Modifier.weight(1f),
                )
                AppButton(
                    text = stringResource(R.string.login_forgot_password),
                    onClick = { onIntent(LoginIntent.ForgotPasswordClicked) },
                    variant = AppButtonVariant.Ghost,
                    size = AppButtonSize.Small,
                )
            }
            Spacer(Modifier.height(AppDimens.space16))
            AppButton(
                text = stringResource(R.string.action_log_in),
                onClick = {
                    focusManager.clearFocus()
                    onIntent(LoginIntent.LoginClicked)
                },
                trailingIcon = painterResource(AppIcons.ArrowRight),
                isLoading = state.isLoading,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(AppDimens.space24))
            AppOrDivider(text = stringResource(R.string.auth_or_continue_with))
            Spacer(Modifier.height(AppDimens.space20))
            Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.space12)) {
                AppSocialButton(
                    text = stringResource(R.string.auth_google),
                    logo = painterResource(AppIcons.Google),
                    onClick = { onIntent(LoginIntent.GoogleClicked) },
                    enabled = !state.isLoading,
                    modifier = Modifier.weight(1f),
                )
                AppSocialButton(
                    text = stringResource(R.string.auth_facebook),
                    logo = painterResource(AppIcons.Facebook),
                    onClick = { onIntent(LoginIntent.FacebookClicked) },
                    enabled = !state.isLoading,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(
                Modifier
                    .weight(1f)
                    .heightIn(min = AppDimens.space24),
            )

            AppPromptLink(
                prompt = stringResource(R.string.login_no_account),
                action = stringResource(R.string.signup_create_account),
                onClick = { onIntent(LoginIntent.SignUpClicked) },
            )
        }
    }
}

/** The × in a filled email field (Figma 02.2 "Trailing"). */
@Composable
private fun ClearTextButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            painter = painterResource(AppIcons.X),
            contentDescription = stringResource(R.string.cd_clear_text),
            tint = AppTheme.colors.textTertiary,
            modifier = Modifier.size(AppDimens.iconSm),
        )
    }
}

@AppPreviews
@Composable
private fun LoginPreview() {
    AppTheme {
        LoginScreenContent(
            state = LoginUiState(email = "amira.bensalah@gmail.com", password = "Dukkan#2026"),
            onIntent = {},
            toastState = rememberAppToastState(),
        )
    }
}
```

---

## 5. Sign up (02.3)

| y | Element | Component and tokens |
|---|---|---|
| 58 | ← back · progress ─── · 1/2 | `AppScaffold(onNavigationBack, topBarActions = { AppStepIndicator(1, 2) })`, plain background |
| 124 | tile `user-plus` | `AuthHeader(Tile(UserPlus))` |
| 188 / 224 | "Create your account" / "It's free and takes less than a minute." | start-aligned |
| 266 | Full name | `AppTextField`, `user-round` |
| 356 | Email + "✓ Looks good" when valid | `AppTextField(status = Success)` |
| 466 | Password (focused) + strength "Strong · 8+ characters, a number and a symbol" | `AppPasswordTextField` + `AppPasswordStrength` |
| 600 | ☑ I agree to the **Terms** and **Privacy Policy** | `AppCheckbox(legalText(…))` |
| 632 | ☐ Send me deals by email | `AppCheckbox` |
| 688 | Create account → | `AppButton(Primary)` |
| 776 | Already have an account? **Log in** | `AppPromptLink` |

### `logic/signup/SignUpUiState.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.signup

import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.utils.extension.isValidEmail

/** Field errors live here. Errors from the server are toasts: see [SignUpEffect.ShowToast]. */
data class SignUpUiState(
    val fullName: String = "",
    val email: String = "",
    val password: String = "",
    val acceptedTerms: Boolean = false,
    val marketingOptIn: Boolean = false,
    val fullNameError: AppUiText? = null,
    val emailError: AppUiText? = null,
    val passwordError: AppUiText? = null,
    val termsError: AppUiText? = null,
    val isLoading: Boolean = false,
) {
    /** Green "Looks good" under the email (Figma 02.3): no error and a well-formed address. */
    val isValidEmail: Boolean get() = emailError == null && email.trim().isValidEmail()
}
```

> **Bug fixed:** the old `isValidEmail` was `emailError != null && …`, so "Looks good" showed only when there *was* an error.

`SignUpIntent.kt` doesn't change.

### `logic/signup/SignUpEffect.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.signup

import com.example.dukkanapp.core.common.components.feedback.AppToastMessage

sealed interface SignUpEffect {
    data class NavigateToEmailVerification(val email: String, val emailJustSent: Boolean) : SignUpEffect
    data object NavigateToLogin : SignUpEffect
    data object NavigateBack : SignUpEffect
    data class OpenUrl(val url: String) : SignUpEffect

    /** A failure from the server ("Email already in use", "No internet"…). */
    data class ShowToast(val message: AppToastMessage) : SignUpEffect
}
```

### `logic/signup/SignUpViewModel.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.signup

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.core.utils.constants.AppLinks
import com.example.dukkanapp.features.auth.domain.validation.AuthFormValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SignUpViewModel @Inject constructor() : AppViewModel<SignUpUiState, SignUpIntent, SignUpEffect>(
    initialState = SignUpUiState(),
) {
    override fun onIntent(intent: SignUpIntent) {
        when (intent) {
            // Typing again clears that field's error.
            is SignUpIntent.FullNameChanged -> setState { copy(fullName = intent.fullName, fullNameError = null) }
            is SignUpIntent.EmailChanged -> setState { copy(email = intent.email, emailError = null) }
            is SignUpIntent.PasswordChanged -> setState { copy(password = intent.password, passwordError = null) }
            is SignUpIntent.AcceptTermsChanged -> setState { copy(acceptedTerms = intent.checked, termsError = null) }
            is SignUpIntent.MarketingOptInChanged -> setState { copy(marketingOptIn = intent.checked) }
            SignUpIntent.TermsClicked -> sendEffect(SignUpEffect.OpenUrl(AppLinks.TERMS))
            SignUpIntent.PrivacyClicked -> sendEffect(SignUpEffect.OpenUrl(AppLinks.PRIVACY))
            SignUpIntent.SignUpClicked -> onSignUpClicked()
            SignUpIntent.LoginClicked -> sendEffect(SignUpEffect.NavigateToLogin)
            SignUpIntent.BackClicked -> sendEffect(SignUpEffect.NavigateBack)
        }
    }

    private fun onSignUpClicked() {
        val current = currentState
        if (current.isLoading) return

        val fullName = current.fullName.trim()
        val email = current.email.trim()
        val fullNameError = AuthFormValidator.validateFullName(fullName)
        val emailError = AuthFormValidator.validateEmail(email)
        val passwordError = AuthFormValidator.validateNewPassword(current.password)
        val termsError = AuthFormValidator.validateTermsAccepted(current.acceptedTerms)

        if (listOf(fullNameError, emailError, passwordError, termsError).any { it != null }) {
            setState {
                copy(
                    fullNameError = fullNameError?.toUiText(),
                    emailError = emailError?.toUiText(),
                    passwordError = passwordError?.toUiText(),
                    termsError = termsError?.toUiText(),
                )
            }
            return
        }

        setState { copy(isLoading = true) }
        viewModelScope.launch {
            // TODO(firebase): signUpWithEmail(email, password, fullName, marketingOptIn, rememberMe = true)
            //   .onSuccess { sendEffect(SignUpEffect.NavigateToEmailVerification(email, emailJustSent = true)) }
            //   .onFailure { failure -> sendEffect(SignUpEffect.ShowToast(failure.toToastMessage())) }
            setState { copy(isLoading = false) }
            sendEffect(SignUpEffect.NavigateToEmailVerification(email = email, emailJustSent = true))
        }
    }
}
```

### `screens/SignUpScreen.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dukkanapp.core.common.components.feedback.rememberAppToastState
import com.example.dukkanapp.core.common.components.feedback.show
import com.example.dukkanapp.core.common.mvi.AppCollectEffect
import com.example.dukkanapp.features.auth.presentation.components.signup.SignUpScreenContent
import com.example.dukkanapp.features.auth.presentation.logic.signup.SignUpEffect
import com.example.dukkanapp.features.auth.presentation.logic.signup.SignUpViewModel

@Composable
fun SignUpScreen(
    onNavigateBack: () -> Unit,
    onNavigateToEmailVerification: (email: String, emailJustSent: Boolean) -> Unit,
    onNavigateToLogin: () -> Unit,
    viewModel: SignUpViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toastState = rememberAppToastState()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    AppCollectEffect(viewModel.effect) { effect ->
        when (effect) {
            is SignUpEffect.NavigateToEmailVerification -> onNavigateToEmailVerification(effect.email, effect.emailJustSent)
            is SignUpEffect.OpenUrl -> uriHandler.openUri(effect.url)
            is SignUpEffect.ShowToast -> toastState.show(effect.message, context)
            SignUpEffect.NavigateToLogin -> onNavigateToLogin()
            SignUpEffect.NavigateBack -> onNavigateBack()
        }
    }

    SignUpScreenContent(state = state, onIntent = viewModel::onIntent, toastState = toastState)
}
```

### `components/signup/SignUpScreenContent.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.components.signup

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppButton
import com.example.dukkanapp.core.common.components.buttons.AppPromptLink
import com.example.dukkanapp.core.common.components.display.AppStepIndicator
import com.example.dukkanapp.core.common.components.feedback.AppToastState
import com.example.dukkanapp.core.common.components.feedback.rememberAppToastState
import com.example.dukkanapp.core.common.components.scaffold.AppScaffold
import com.example.dukkanapp.core.common.components.selection.AppCheckbox
import com.example.dukkanapp.core.common.components.textfield.AppFieldStatus
import com.example.dukkanapp.core.common.components.textfield.AppPasswordStrength
import com.example.dukkanapp.core.common.components.textfield.AppPasswordTextField
import com.example.dukkanapp.core.common.components.textfield.AppTextField
import com.example.dukkanapp.core.common.text.asString
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPreviews
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.auth.presentation.components.common.AuthFormColumn
import com.example.dukkanapp.features.auth.presentation.components.common.AuthHeader
import com.example.dukkanapp.features.auth.presentation.components.common.AuthHeaderLogo
import com.example.dukkanapp.features.auth.presentation.components.common.legalText
import com.example.dukkanapp.features.auth.presentation.logic.signup.SignUpIntent
import com.example.dukkanapp.features.auth.presentation.logic.signup.SignUpUiState

/** Sign-up is step 1 of 2; email verification is step 2 (Figma 02.3 "1/2", 02.6 "2/2"). */
internal const val SIGN_UP_TOTAL_STEPS = 2
private const val SIGN_UP_STEP = 1

/** Figma 02.3 · Sign up. */
@Composable
fun SignUpScreenContent(
    state: SignUpUiState,
    onIntent: (SignUpIntent) -> Unit,
    toastState: AppToastState,
) {
    val focusManager = LocalFocusManager.current
    AppScaffold(
        onNavigationBack = { onIntent(SignUpIntent.BackClicked) },
        topBarActions = { AppStepIndicator(step = SIGN_UP_STEP, totalSteps = SIGN_UP_TOTAL_STEPS) },
        toastState = toastState,
    ) { padding ->
        AuthFormColumn(padding = padding) {
            Spacer(Modifier.height(AppDimens.space20))
            AuthHeader(
                title = stringResource(R.string.signup_title),
                subtitle = stringResource(R.string.signup_subtitle),
                logo = AuthHeaderLogo.Tile(icon = AppIcons.UserPlus),
            )
            Spacer(Modifier.height(AppDimens.space24))

            AppTextField(
                value = state.fullName,
                onValueChange = { onIntent(SignUpIntent.FullNameChanged(it)) },
                label = stringResource(R.string.label_full_name),
                placeholder = stringResource(R.string.placeholder_full_name),
                leadingIcon = painterResource(AppIcons.UserRound),
                helperText = state.fullNameError?.asString(),
                status = if (state.fullNameError != null) AppFieldStatus.Error else AppFieldStatus.Default,
                enabled = !state.isLoading,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
            )
            Spacer(Modifier.height(AppDimens.space16))
            AppTextField(
                value = state.email,
                onValueChange = { onIntent(SignUpIntent.EmailChanged(it)) },
                label = stringResource(R.string.label_email),
                placeholder = stringResource(R.string.auth_email_placeholder),
                leadingIcon = painterResource(AppIcons.Mail),
                helperText = state.emailError?.asString()
                    ?: if (state.isValidEmail) stringResource(R.string.helper_email_ok) else null,
                status = when {
                    state.emailError != null -> AppFieldStatus.Error
                    state.isValidEmail -> AppFieldStatus.Success
                    else -> AppFieldStatus.Default
                },
                enabled = !state.isLoading,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
            )
            Spacer(Modifier.height(AppDimens.space16))
            AppPasswordTextField(
                value = state.password,
                onValueChange = { onIntent(SignUpIntent.PasswordChanged(it)) },
                label = stringResource(R.string.label_password),
                placeholder = stringResource(R.string.label_password),
                helperText = state.passwordError?.asString(),
                status = if (state.passwordError != null) AppFieldStatus.Error else AppFieldStatus.Default,
                enabled = !state.isLoading,
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            )
            if (state.passwordError == null && state.password.isNotEmpty()) {
                AppPasswordStrength(password = state.password, modifier = Modifier.padding(top = AppDimens.space8))
            }
            Spacer(Modifier.height(AppDimens.space12))
            AppCheckbox(
                checked = state.acceptedTerms,
                onCheckedChange = { onIntent(SignUpIntent.AcceptTermsChanged(it)) },
                label = legalText(
                    templateRes = R.string.signup_accept_terms,
                    onTermsClick = { onIntent(SignUpIntent.TermsClicked) },
                    onPrivacyClick = { onIntent(SignUpIntent.PrivacyClicked) },
                ),
                enabled = !state.isLoading,
            )
            state.termsError?.let { error ->
                Text(
                    text = error.asString(),
                    style = AppTheme.textStyles.helper,
                    color = AppTheme.colors.error,
                    modifier = Modifier.padding(start = AppDimens.space32),
                )
            }
            AppCheckbox(
                checked = state.marketingOptIn,
                onCheckedChange = { onIntent(SignUpIntent.MarketingOptInChanged(it)) },
                label = stringResource(R.string.signup_marketing_opt_in),
                enabled = !state.isLoading,
            )
            Spacer(Modifier.height(AppDimens.space16))
            AppButton(
                text = stringResource(R.string.signup_create_account),
                onClick = {
                    focusManager.clearFocus()
                    onIntent(SignUpIntent.SignUpClicked)
                },
                trailingIcon = painterResource(AppIcons.ArrowRight),
                isLoading = state.isLoading,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(
                Modifier
                    .weight(1f)
                    .heightIn(min = AppDimens.space24),
            )

            AppPromptLink(
                prompt = stringResource(R.string.auth_already_have_account),
                action = stringResource(R.string.action_log_in),
                onClick = { onIntent(SignUpIntent.LoginClicked) },
            )
        }
    }
}

@AppPreviews
@Composable
private fun SignUpPreview() {
    AppTheme {
        SignUpScreenContent(
            state = SignUpUiState(
                fullName = "Amira Ben Salah",
                email = "amira.bensalah@gmail.com",
                password = "Dukkan#2026",
                acceptedTerms = true,
            ),
            onIntent = {},
            toastState = rememberAppToastState(),
        )
    }
}
```

---

## 6. Forgot password (02.4)

| y | Element | Component and tokens |
|---|---|---|
| 58 | ← back | plain background |
| 124 | tile `lock` | `AuthHeader(Tile(Lock))` |
| 188 / 224 | "Reset your password" / "We'll email you a secure link to set a new one." | |
| 266 | Email | `AppTextField` |
| 368 | *(after sending)* ✉ **Check your inbox** · Link sent to … · It expires in 1 hour. | `AppNoticeCard(Success)` |
| 466 | *(before)* Send reset link → / *(after)* ✉ Open email app | `AppButton(Primary)` |
| 533 | *(after)* Didn't get it? 🕑 Resend in 0:42 → ↻ Resend link | `ResendPrompt` |
| 730 | toast ✓ **Reset link sent** | `AppToastHost(placement = Bottom)` |

The names are **Forgot**Password everywhere now (the old files said "Forget").

### `logic/forgotpassword/ForgotPasswordUiState.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.forgotpassword

import com.example.dukkanapp.core.common.text.AppUiText

/**
 * Figma 02.4 has two moments: before sending (email + "Send reset link") and after
 * ([isLinkSent]: green "Check your inbox" card, "Open email app", resend countdown).
 */
data class ForgotPasswordUiState(
    val email: String = "",
    val emailError: AppUiText? = null,
    val isSending: Boolean = false,
    val isLinkSent: Boolean = false,
    val resendCooldownSeconds: Int = 0,
) {
    val canResend: Boolean get() = !isSending && resendCooldownSeconds == 0
}
```

### `logic/forgotpassword/ForgotPasswordIntent.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.forgotpassword

sealed interface ForgotPasswordIntent {
    data class EmailChanged(val email: String) : ForgotPasswordIntent
    data object SendLinkClicked : ForgotPasswordIntent
    data object ResendClicked : ForgotPasswordIntent
    data object OpenEmailAppClicked : ForgotPasswordIntent

    /** The screen tried to open a mail app and the device has none. */
    data object EmailAppUnavailable : ForgotPasswordIntent
    data object BackClicked : ForgotPasswordIntent
}
```

### `logic/forgotpassword/ForgotPasswordEffect.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.forgotpassword

import com.example.dukkanapp.core.common.components.feedback.AppToastMessage

sealed interface ForgotPasswordEffect {
    data object NavigateBack : ForgotPasswordEffect

    /** Needs a Context, so the screen does it, not the ViewModel. */
    data object OpenEmailApp : ForgotPasswordEffect
    data class ShowToast(val message: AppToastMessage) : ForgotPasswordEffect
}
```

### `logic/forgotpassword/ForgotPasswordViewModel.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.forgotpassword

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.feedback.AppToastMessage
import com.example.dukkanapp.core.common.components.feedback.AppToastType
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.features.auth.domain.validation.AuthFormValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ForgotPasswordViewModel @Inject constructor() :
    AppViewModel<ForgotPasswordUiState, ForgotPasswordIntent, ForgotPasswordEffect>(
        initialState = ForgotPasswordUiState(),
    ) {
    private var cooldownJob: Job? = null

    override fun onIntent(intent: ForgotPasswordIntent) {
        when (intent) {
            // Editing the email after sending starts over: the old link was for the old address.
            is ForgotPasswordIntent.EmailChanged ->
                setState { copy(email = intent.email, emailError = null, isLinkSent = false) }
            ForgotPasswordIntent.SendLinkClicked -> sendLink()
            ForgotPasswordIntent.ResendClicked -> if (currentState.canResend) sendLink()
            ForgotPasswordIntent.OpenEmailAppClicked -> sendEffect(ForgotPasswordEffect.OpenEmailApp)
            ForgotPasswordIntent.EmailAppUnavailable -> sendEffect(
                ForgotPasswordEffect.ShowToast(
                    AppToastMessage(AppUiText.Res(R.string.email_verification_no_email_app), AppToastType.Error),
                ),
            )
            ForgotPasswordIntent.BackClicked -> sendEffect(ForgotPasswordEffect.NavigateBack)
        }
    }

    private fun sendLink() {
        val current = currentState
        if (current.isSending) return

        val email = current.email.trim()
        val emailError = AuthFormValidator.validateEmail(email)
        if (emailError != null) {
            setState { copy(emailError = emailError.toUiText()) }
            return
        }

        setState { copy(isSending = true) }
        viewModelScope.launch {
            // TODO(firebase): sendPasswordResetEmail(email)
            //   .onFailure { failure -> sendEffect(ForgotPasswordEffect.ShowToast(failure.toToastMessage())); return }
            setState { copy(isSending = false, isLinkSent = true) }
            sendEffect(
                ForgotPasswordEffect.ShowToast(
                    AppToastMessage(
                        title = AppUiText.Res(R.string.forgot_toast_title),
                        subtitle = AppUiText.Res(R.string.forgot_sent_body, listOf(email)),
                        type = AppToastType.Success,
                    ),
                ),
            )
            startResendCooldown()
        }
    }

    private fun startResendCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (seconds in RESEND_COOLDOWN_SECONDS downTo 1) {
                setState { copy(resendCooldownSeconds = seconds) }
                delay(ONE_SECOND_MS)
            }
            setState { copy(resendCooldownSeconds = 0) }
        }
    }

    private companion object {
        const val RESEND_COOLDOWN_SECONDS = 60
        const val ONE_SECOND_MS = 1_000L
    }
}
```

> **The old ViewModel had no `@HiltViewModel` / `@Inject constructor()`** but the screen created it with `hiltViewModel()`: that crashes at runtime.

### `screens/ForgotPasswordScreen.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dukkanapp.core.common.components.feedback.rememberAppToastState
import com.example.dukkanapp.core.common.components.feedback.show
import com.example.dukkanapp.core.common.mvi.AppCollectEffect
import com.example.dukkanapp.core.utils.extension.openEmailApp
import com.example.dukkanapp.features.auth.presentation.components.forgotpassword.ForgotPasswordScreenContent
import com.example.dukkanapp.features.auth.presentation.logic.forgotpassword.ForgotPasswordEffect
import com.example.dukkanapp.features.auth.presentation.logic.forgotpassword.ForgotPasswordIntent
import com.example.dukkanapp.features.auth.presentation.logic.forgotpassword.ForgotPasswordViewModel

@Composable
fun ForgotPasswordScreen(
    onNavigateBack: () -> Unit,
    viewModel: ForgotPasswordViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toastState = rememberAppToastState()
    val context = LocalContext.current

    AppCollectEffect(viewModel.effect) { effect ->
        when (effect) {
            ForgotPasswordEffect.NavigateBack -> onNavigateBack()
            ForgotPasswordEffect.OpenEmailApp ->
                if (!context.openEmailApp()) viewModel.onIntent(ForgotPasswordIntent.EmailAppUnavailable)
            is ForgotPasswordEffect.ShowToast -> toastState.show(effect.message, context)
        }
    }

    ForgotPasswordScreenContent(state = state, onIntent = viewModel::onIntent, toastState = toastState)
}
```

### `components/forgotpassword/ForgotPasswordScreenContent.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.components.forgotpassword

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppButton
import com.example.dukkanapp.core.common.components.feedback.AppNoticeCard
import com.example.dukkanapp.core.common.components.feedback.AppNoticeTone
import com.example.dukkanapp.core.common.components.feedback.AppToastPlacement
import com.example.dukkanapp.core.common.components.feedback.AppToastState
import com.example.dukkanapp.core.common.components.feedback.rememberAppToastState
import com.example.dukkanapp.core.common.components.scaffold.AppScaffold
import com.example.dukkanapp.core.common.components.textfield.AppFieldStatus
import com.example.dukkanapp.core.common.components.textfield.AppTextField
import com.example.dukkanapp.core.common.text.asString
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPreviews
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.auth.presentation.components.common.AuthFormColumn
import com.example.dukkanapp.features.auth.presentation.components.common.AuthHeader
import com.example.dukkanapp.features.auth.presentation.components.common.AuthHeaderLogo
import com.example.dukkanapp.features.auth.presentation.components.common.ResendPrompt
import com.example.dukkanapp.features.auth.presentation.logic.forgotpassword.ForgotPasswordIntent
import com.example.dukkanapp.features.auth.presentation.logic.forgotpassword.ForgotPasswordUiState

/**
 * Figma 02.4 · Forgot password. The success toast sits at the bottom, so it doesn't cover the
 * "Check your inbox" card it confirms.
 */
@Composable
fun ForgotPasswordScreenContent(
    state: ForgotPasswordUiState,
    onIntent: (ForgotPasswordIntent) -> Unit,
    toastState: AppToastState,
) {
    val focusManager = LocalFocusManager.current
    AppScaffold(
        onNavigationBack = { onIntent(ForgotPasswordIntent.BackClicked) },
        toastState = toastState,
        toastPlacement = AppToastPlacement.Bottom,
    ) { padding ->
        AuthFormColumn(padding = padding) {
            Spacer(Modifier.height(AppDimens.space20))
            AuthHeader(
                title = stringResource(R.string.forgot_title),
                subtitle = stringResource(R.string.forgot_subtitle),
                logo = AuthHeaderLogo.Tile(icon = AppIcons.Lock),
            )
            Spacer(Modifier.height(AppDimens.space24))
            AppTextField(
                value = state.email,
                onValueChange = { onIntent(ForgotPasswordIntent.EmailChanged(it)) },
                label = stringResource(R.string.label_email),
                placeholder = stringResource(R.string.auth_email_placeholder),
                leadingIcon = painterResource(AppIcons.Mail),
                helperText = state.emailError?.asString(),
                status = if (state.emailError != null) AppFieldStatus.Error else AppFieldStatus.Default,
                enabled = !state.isSending,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    focusManager.clearFocus()
                    onIntent(ForgotPasswordIntent.SendLinkClicked)
                }),
            )
            AnimatedVisibility(visible = state.isLinkSent) {
                AppNoticeCard(
                    title = stringResource(R.string.forgot_sent_title),
                    icon = AppIcons.Mail,
                    tone = AppNoticeTone.Success,
                    lines = listOf(
                        stringResource(R.string.forgot_sent_body, state.email.trim()),
                        stringResource(R.string.forgot_sent_expiry),
                    ),
                    modifier = Modifier.padding(top = AppDimens.space24),
                )
            }
            Spacer(Modifier.height(AppDimens.space24))
            if (state.isLinkSent) {
                SentActions(state = state, onIntent = onIntent)
            } else {
                AppButton(
                    text = stringResource(R.string.forgot_send_link),
                    onClick = {
                        focusManager.clearFocus()
                        onIntent(ForgotPasswordIntent.SendLinkClicked)
                    },
                    trailingIcon = painterResource(AppIcons.ArrowRight),
                    isLoading = state.isSending,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** After sending: "Open email app" and the resend countdown. */
@Composable
private fun SentActions(state: ForgotPasswordUiState, onIntent: (ForgotPasswordIntent) -> Unit) {
    Column {
        AppButton(
            text = stringResource(R.string.action_open_email_app),
            onClick = { onIntent(ForgotPasswordIntent.OpenEmailAppClicked) },
            leadingIcon = painterResource(AppIcons.Mail),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(AppDimens.space8))
        ResendPrompt(
            cooldownSeconds = state.resendCooldownSeconds,
            onResend = { onIntent(ForgotPasswordIntent.ResendClicked) },
            enabled = !state.isSending,
        )
    }
}

@AppPreviews
@Composable
private fun ForgotPasswordSentPreview() {
    AppTheme {
        ForgotPasswordScreenContent(
            state = ForgotPasswordUiState(email = "amira.bensalah@gmail.com", isLinkSent = true, resendCooldownSeconds = 42),
            onIntent = {},
            toastState = rememberAppToastState(),
        )
    }
}
```

---

## 7. Verify email (02.6 / 02.7)

| y | 02.6 Verify your email | 02.7 Not verified yet |
|---|---|---|
| 58 | ← back · progress full · 2/2 | same |
| 124 | tile `mail-check` | same |
| 189 / 224 | "Verify your email" / "We sent a verification link to your inbox." | same |
| 262 | **Sent to** card: ✉ + "Sent to" + email + **Change** (`field` pill) | same |
| 342 | **Steps** card: ① Open the email from Dukkan · ② Tap "Verify my email" · ③ Come back and tap I've verified | **Inline alert (Error)** in place: ⓘ Your email isn't verified yet · Open the link we sent, then tap I've verified. · × + **Can't find it?** card |
| 640 | ✉ Open email app (`mail-open`) | same |
| 704 | ✓ I've verified (Outline) | same |
| 776 | Didn't get it? 🕑 Resend in 0:60 | Didn't get it? ↻ **Resend link** |

Figma: *sendEmailVerification() → user.reload() on "I've verified"; resend unlocks after 60 s*. The screen also re-checks on every resume (coming back from the mail app), silently.

> **Why an inline alert, not a toast?** It explains the state of the screen and must stay next to the help card, so it replaces the steps card, has no timer, and its × goes back to 02.6 (Figma DS 4.4 `Inline alert`). Transient messages ("Verification email sent", "No email app") are floating toasts.

### `logic/emailverification/EmailVerificationUiState.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.emailverification

/**
 * [isNotVerified] switches Figma 02.6 (three steps) to 02.7 (error toast in place + "Can't find it?").
 * Messages that come and go (resent, no mail app) are toasts: see [EmailVerificationEffect.ShowToast].
 */
data class EmailVerificationUiState(
    val email: String = "",
    val isChecking: Boolean = false,
    val isResending: Boolean = false,
    val isSigningOut: Boolean = false,
    val resendCooldownSeconds: Int = 0,
    val isNotVerified: Boolean = false,
) {
    val canResend: Boolean get() = !isResending && resendCooldownSeconds == 0
}
```

### `logic/emailverification/EmailVerificationIntent.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.emailverification

sealed interface EmailVerificationIntent {
    /** Sent on every ON_RESUME, e.g. when the user comes back from their mail app. */
    data object ScreenResumed : EmailVerificationIntent

    /** "I've verified". */
    data object CheckClicked : EmailVerificationIntent
    data object ResendClicked : EmailVerificationIntent
    data object OpenEmailAppClicked : EmailVerificationIntent

    /** The screen tried to open a mail app and the device has none. */
    data object EmailAppUnavailable : EmailVerificationIntent

    /** × on the 02.7 "isn't verified yet" toast: back to the steps of 02.6. */
    data object NotVerifiedDismissed : EmailVerificationIntent

    /** "Change" on the Sent-to card: the only way to fix a typo is to sign up again. */
    data object ChangeEmailClicked : EmailVerificationIntent
    data object BackClicked : EmailVerificationIntent
}
```

### `logic/emailverification/EmailVerificationEffect.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.emailverification

import com.example.dukkanapp.core.common.components.feedback.AppToastMessage

sealed interface EmailVerificationEffect {
    data object NavigateToHome : EmailVerificationEffect
    data class NavigateToAllSet(val firstName: String) : EmailVerificationEffect
    data object NavigateToAuthOptions : EmailVerificationEffect
    data object NavigateToSignUp : EmailVerificationEffect

    /** Needs a Context, so the screen does it, not the ViewModel. */
    data object OpenEmailApp : EmailVerificationEffect
    data class ShowToast(val message: AppToastMessage) : EmailVerificationEffect
}
```

### `logic/emailverification/EmailVerificationViewModel.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.logic.emailverification

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.feedback.AppToastMessage
import com.example.dukkanapp.core.common.components.feedback.AppToastType
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.navigation.AppRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EmailVerificationViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
) : AppViewModel<EmailVerificationUiState, EmailVerificationIntent, EmailVerificationEffect>(
    initialState = EmailVerificationUiState(
        // TODO(firebase): read it from GetCurrentUserUseCase()?.email instead of the route.
        email = savedStateHandle.toRoute<AppRoute.EmailVerificationScreen>().email,
    ),
) {
    /** True when sign-up has just sent the email, i.e. a brand-new account. */
    private val emailJustSent = savedStateHandle.toRoute<AppRoute.EmailVerificationScreen>().emailJustSent

    /** "Amira Ben Salah" → "Amira", for the All set greeting. TODO(firebase): currentUser.displayName. */
    private val firstName = ""

    private var checkJob: Job? = null
    private var cooldownJob: Job? = null

    init {
        // Sign-up has just sent the email: resending right away would hit Firebase's rate limit.
        if (emailJustSent) startResendCooldown()
    }

    override fun onIntent(intent: EmailVerificationIntent) {
        when (intent) {
            EmailVerificationIntent.ScreenResumed -> checkVerification(silent = true)
            EmailVerificationIntent.CheckClicked -> checkVerification(silent = false)
            EmailVerificationIntent.ResendClicked -> resend()
            EmailVerificationIntent.OpenEmailAppClicked -> sendEffect(EmailVerificationEffect.OpenEmailApp)
            EmailVerificationIntent.EmailAppUnavailable ->
                showToast(R.string.email_verification_no_email_app, AppToastType.Error)
            EmailVerificationIntent.NotVerifiedDismissed -> setState { copy(isNotVerified = false) }
            EmailVerificationIntent.ChangeEmailClicked -> signOutAndLeave(toSignUp = true)
            EmailVerificationIntent.BackClicked -> signOutAndLeave()
        }
    }

    /**
     * [silent] = automatic check on resume: only navigates, never shows 02.7.
     * One check at a time: a resume during a manual check doesn't start a second one.
     */
    private fun checkVerification(silent: Boolean) {
        if (checkJob?.isActive == true) return
        if (!silent) setState { copy(isChecking = true) }

        checkJob = viewModelScope.launch {
            // TODO(firebase): checkEmailVerification()
            //   .onSuccess { isVerified -> … same `when` as below … }
            //   .onFailure { failure -> handleFailure(failure, silent) }
            val isVerified = false
            when {
                isVerified -> sendEffect(
                    if (emailJustSent) EmailVerificationEffect.NavigateToAllSet(firstName)
                    else EmailVerificationEffect.NavigateToHome,
                )
                // Figma 02.7: the error toast replaces the steps card.
                !silent -> setState { copy(isNotVerified = true) }
            }
            setState { copy(isChecking = false) }
        }
    }

    private fun resend() {
        if (!currentState.canResend) return
        // A new link is on its way: back from 02.7 to 02.6.
        setState { copy(isResending = true, isNotVerified = false) }

        viewModelScope.launch {
            // TODO(firebase): sendEmailVerification().onFailure { failure -> … ShowToast(failure.toToastMessage()) }
            showToast(R.string.email_verification_resent_success, AppToastType.Success)
            startResendCooldown()
            setState { copy(isResending = false) }
        }
    }

    /** Back and "Change" leave this screen signed out, so the auth flow starts clean. */
    private fun signOutAndLeave(toSignUp: Boolean = false) {
        if (currentState.isSigningOut) return
        setState { copy(isSigningOut = true) }

        viewModelScope.launch {
            // TODO(firebase): signOut()
            sendEffect(
                if (toSignUp) EmailVerificationEffect.NavigateToSignUp
                else EmailVerificationEffect.NavigateToAuthOptions,
            )
        }
    }

    private fun startResendCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (seconds in RESEND_COOLDOWN_SECONDS downTo 1) {
                setState { copy(resendCooldownSeconds = seconds) }
                delay(ONE_SECOND_MS)
            }
            setState { copy(resendCooldownSeconds = 0) }
        }
    }

    private fun showToast(@StringRes titleRes: Int, type: AppToastType) =
        sendEffect(EmailVerificationEffect.ShowToast(AppToastMessage(AppUiText.Res(titleRes), type)))

    private companion object {
        const val RESEND_COOLDOWN_SECONDS = 60
        const val ONE_SECOND_MS = 1_000L
    }
}
```

> When you write the auth guide's use cases, inject them here (`GetCurrentUserUseCase`, `CheckEmailVerificationUseCase`, `SendEmailVerificationUseCase`, `SignOutUseCase`) and replace each `TODO(firebase)` with the call written next to it. The rest of the logic (one check at a time, cooldown, "account gone" → sign out) stays.

### `screens/EmailVerificationScreen.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dukkanapp.core.common.components.feedback.rememberAppToastState
import com.example.dukkanapp.core.common.components.feedback.show
import com.example.dukkanapp.core.common.mvi.AppCollectEffect
import com.example.dukkanapp.core.utils.extension.openEmailApp
import com.example.dukkanapp.features.auth.presentation.components.emailverification.EmailVerificationScreenContent
import com.example.dukkanapp.features.auth.presentation.logic.emailverification.EmailVerificationEffect
import com.example.dukkanapp.features.auth.presentation.logic.emailverification.EmailVerificationIntent
import com.example.dukkanapp.features.auth.presentation.logic.emailverification.EmailVerificationViewModel

@Composable
fun EmailVerificationScreen(
    onNavigateToHome: () -> Unit,
    onNavigateToAllSet: (firstName: String) -> Unit,
    onNavigateToAuthOptions: () -> Unit,
    onNavigateToSignUp: () -> Unit,
    viewModel: EmailVerificationViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toastState = rememberAppToastState()
    val context = LocalContext.current

    // Re-check whenever the user comes back to the app (e.g. after tapping the link in the mail app).
    LifecycleResumeEffect(Unit) {
        viewModel.onIntent(EmailVerificationIntent.ScreenResumed)
        onPauseOrDispose { }
    }

    AppCollectEffect(viewModel.effect) { effect ->
        when (effect) {
            EmailVerificationEffect.NavigateToHome -> onNavigateToHome()
            is EmailVerificationEffect.NavigateToAllSet -> onNavigateToAllSet(effect.firstName)
            EmailVerificationEffect.NavigateToAuthOptions -> onNavigateToAuthOptions()
            EmailVerificationEffect.NavigateToSignUp -> onNavigateToSignUp()
            EmailVerificationEffect.OpenEmailApp ->
                if (!context.openEmailApp()) viewModel.onIntent(EmailVerificationIntent.EmailAppUnavailable)
            is EmailVerificationEffect.ShowToast -> toastState.show(effect.message, context)
        }
    }

    EmailVerificationScreenContent(state = state, onIntent = viewModel::onIntent, toastState = toastState)
}
```

### `components/emailverification/EmailVerificationScreenContent.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.components.emailverification

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppButton
import com.example.dukkanapp.core.common.components.display.AppStepIndicator
import com.example.dukkanapp.core.common.components.feedback.AppNoticeCard
import com.example.dukkanapp.core.common.components.feedback.AppInlineAlert
import com.example.dukkanapp.core.common.components.feedback.AppInlineAlertType
import com.example.dukkanapp.core.common.components.feedback.AppToastState
import com.example.dukkanapp.core.common.components.feedback.rememberAppToastState
import com.example.dukkanapp.core.common.components.scaffold.AppScaffold
import com.example.dukkanapp.core.common.components.scaffold.AppScreenBackground
import com.example.dukkanapp.core.theme.AppButtonVariant
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPreviews
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.auth.presentation.components.common.AuthFormColumn
import com.example.dukkanapp.features.auth.presentation.components.common.AuthHeader
import com.example.dukkanapp.features.auth.presentation.components.common.AuthHeaderLogo
import com.example.dukkanapp.features.auth.presentation.components.common.ResendPrompt
import com.example.dukkanapp.features.auth.presentation.components.signup.SIGN_UP_TOTAL_STEPS
import com.example.dukkanapp.features.auth.presentation.logic.emailverification.EmailVerificationIntent
import com.example.dukkanapp.features.auth.presentation.logic.emailverification.EmailVerificationUiState

/** Sign-up step 2 of 2. */
private const val VERIFY_STEP = 2

/** Figma 02.6 · Verify your email, and 02.7 · Not verified yet ([EmailVerificationUiState.isNotVerified]). */
@Composable
fun EmailVerificationScreenContent(
    state: EmailVerificationUiState,
    onIntent: (EmailVerificationIntent) -> Unit,
    toastState: AppToastState,
) {
    AppScaffold(
        background = AppScreenBackground.AuroraShort,
        onNavigationBack = { onIntent(EmailVerificationIntent.BackClicked) },
        topBarActions = { AppStepIndicator(step = VERIFY_STEP, totalSteps = SIGN_UP_TOTAL_STEPS) },
        toastState = toastState,
    ) { padding ->
        AuthFormColumn(padding = padding) {
            Spacer(Modifier.height(AppDimens.space20))
            AuthHeader(
                title = stringResource(R.string.verify_title),
                subtitle = stringResource(R.string.verify_subtitle),
                logo = AuthHeaderLogo.Tile(icon = AppIcons.MailCheck),
            )
            Spacer(Modifier.height(AppDimens.space24))
            SentToCard(
                email = state.email,
                onChangeClick = { onIntent(EmailVerificationIntent.ChangeEmailClicked) },
                enabled = !state.isSigningOut,
            )
            Spacer(Modifier.height(AppDimens.space20))

            AnimatedContent(targetState = state.isNotVerified, label = "verifyHelp") { isNotVerified ->
                if (isNotVerified) {
                    NotVerifiedHelp(onDismiss = { onIntent(EmailVerificationIntent.NotVerifiedDismissed) })
                } else {
                    VerifySteps()
                }
            }

            Spacer(
                Modifier
                    .weight(1f)
                    .heightIn(min = AppDimens.space24),
            )

            AppButton(
                text = stringResource(R.string.action_open_email_app),
                onClick = { onIntent(EmailVerificationIntent.OpenEmailAppClicked) },
                leadingIcon = painterResource(AppIcons.MailOpen),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(AppDimens.space12))
            AppButton(
                text = stringResource(R.string.verify_i_have_verified),
                onClick = { onIntent(EmailVerificationIntent.CheckClicked) },
                variant = AppButtonVariant.Outline,
                leadingIcon = painterResource(AppIcons.CircleCheck),
                isLoading = state.isChecking,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(AppDimens.space8))
            ResendPrompt(
                cooldownSeconds = state.resendCooldownSeconds,
                onResend = { onIntent(EmailVerificationIntent.ResendClicked) },
                enabled = !state.isResending,
            )
        }
    }
}

/**
 * 02.7: the Error inline alert (Figma 4.4) sits where the steps were. It explains the state of the
 * screen, so it stays, has no timer and closes with ×. Then the "Can't find it?" tips.
 */
@Composable
private fun NotVerifiedHelp(onDismiss: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.space16)) {
        AppInlineAlert(
            title = stringResource(R.string.verify_not_verified_title),
            body = stringResource(R.string.verify_not_verified_body),
            type = AppInlineAlertType.Error,
            onClose = onDismiss,
        )
        AppNoticeCard(
            title = stringResource(R.string.verify_help_title),
            icon = AppIcons.Info,
            lines = listOf(
                stringResource(R.string.verify_help_spam),
                stringResource(R.string.verify_help_expiry),
            ),
        )
    }
}

@AppPreviews
@Composable
private fun EmailVerificationPreview() {
    AppTheme {
        EmailVerificationScreenContent(
            state = EmailVerificationUiState(email = "amira.bensalah@gmail.com", resendCooldownSeconds = 60),
            onIntent = {},
            toastState = rememberAppToastState(),
        )
    }
}

@AppPreviews
@Composable
private fun EmailNotVerifiedPreview() {
    AppTheme {
        EmailVerificationScreenContent(
            state = EmailVerificationUiState(email = "amira.bensalah@gmail.com", isNotVerified = true),
            onIntent = {},
            toastState = rememberAppToastState(),
        )
    }
}
```

### `components/emailverification/VerifyCards.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.components.emailverification

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppButton
import com.example.dukkanapp.core.theme.AppButtonSize
import com.example.dukkanapp.core.theme.AppButtonVariant
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPillShape
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.theme.appShadow
import com.example.dukkanapp.core.utils.constants.AppIcons

/** Figma "Email card": `surface/field` pill, mail icon in `brand`, "Sent to" + email, "Change". */
@Composable
internal fun SentToCard(email: String, onChangeClick: () -> Unit, enabled: Boolean) {
    val c = AppTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.field, AppPillShape)
            .padding(start = AppDimens.space20, end = AppDimens.space4, top = AppDimens.space8, bottom = AppDimens.space8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space12),
    ) {
        Icon(painterResource(AppIcons.Mail), contentDescription = null, tint = c.brand, modifier = Modifier.size(AppDimens.iconMd))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.verify_sent_to), style = AppTheme.textStyles.caption, color = c.textSecondary)
            Text(email, style = AppTheme.textStyles.bodyStrong, color = c.textPrimary, maxLines = 1)
        }
        AppButton(
            text = stringResource(R.string.action_change),
            onClick = onChangeClick,
            variant = AppButtonVariant.Ghost,
            size = AppButtonSize.Small,
            enabled = enabled,
        )
    }
}

/** Figma 02.6 "Steps": white card, three numbered rows separated by hairlines. */
@Composable
internal fun VerifySteps() {
    val shape = RoundedCornerShape(AppDimens.radiusCard)
    val steps = listOf(
        R.string.verify_step1_title to R.string.verify_step1_body,
        R.string.verify_step2_title to R.string.verify_step2_body,
        R.string.verify_step3_title to R.string.verify_step3_body,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .appShadow(AppTheme.shadows.card, shape)
            .background(AppTheme.colors.card, shape)
            .padding(horizontal = AppDimens.space16),
    ) {
        steps.forEachIndexed { index, (titleRes, bodyRes) ->
            if (index > 0) HorizontalDivider(thickness = AppDimens.strokeHairline, color = AppTheme.colors.borderSubtle)
            StepRow(number = index + 1, title = stringResource(titleRes), body = stringResource(bodyRes))
        }
    }
}

@Composable
private fun StepRow(number: Int, title: String, body: String) {
    val c = AppTheme.colors
    Row(
        modifier = Modifier.padding(vertical = AppDimens.space12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space12),
    ) {
        Box(
            modifier = Modifier
                .size(AppDimens.stepNumber)
                .background(c.brandSoft, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(number.toString(), style = AppTheme.textStyles.labelStrong, color = c.brandSoftText)
        }
        Column {
            Text(title, style = AppTheme.textStyles.bodyStrong, color = c.textPrimary)
            Text(body, style = AppTheme.textStyles.supporting, color = c.textSecondary)
        }
    }
}
```

---

## 8. All set (02.5)

| y | Element | Component and tokens |
|---|---|---|
| 0–780 | aurora | `AuroraTall` |
| 154 | success rings 192 / 140 + 96 brand circle + 40 check, confetti around | `AppHeroRings(Compact)` + `AppGradientIconCircle` + `drawConfetti` |
| 383 | "You're all set, Amira!" | `headlineLarge`, centred |
| 422 | "Your account is ready. Here's a little welcome gift to get you started." | `bodySmall` `textSecondary` |
| 488 | gift card: 🎁 deal tile 44 · **3 free deliveries** · Plus 15% off with WELCOME15 · ✓ Unlocked | `radiusCard` card, `AppIconTile(gradients.deal)`, `AppBadge(Applied)` |
| 688 | 📍 Add my delivery address | `AppButton(Primary)` |
| 758 | Start shopping | `AppButton(Ghost, Small)` |

No ViewModel: the name comes from the route, both buttons only navigate. "Add my delivery address" goes Home until the address flow (Figma 03) exists.

### `components/allset/AllSetScreenContent.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.components.allset

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppButton
import com.example.dukkanapp.core.common.components.display.AppBadge
import com.example.dukkanapp.core.common.components.display.AppBadgeVariant
import com.example.dukkanapp.core.common.components.display.AppGradientIconCircle
import com.example.dukkanapp.core.common.components.display.AppHeroRings
import com.example.dukkanapp.core.common.components.display.AppHeroRingsSize
import com.example.dukkanapp.core.common.components.display.AppIconTile
import com.example.dukkanapp.core.common.components.scaffold.AppScaffold
import com.example.dukkanapp.core.common.components.scaffold.AppScreenBackground
import com.example.dukkanapp.core.theme.AppButtonSize
import com.example.dukkanapp.core.theme.AppButtonVariant
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPreviews
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.theme.appShadow
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.auth.presentation.components.common.AuthFormColumn

/** Figma 02.5 · All set: shown once, right after the email is verified. */
@Composable
fun AllSetScreenContent(
    firstName: String,
    onAddAddressClick: () -> Unit,
    onStartShoppingClick: () -> Unit,
) {
    AppScaffold(background = AppScreenBackground.AuroraTall) { padding ->
        AuthFormColumn(padding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(AppDimens.space48))
            SuccessBadge()
            Spacer(Modifier.height(AppDimens.space32))
            Text(
                text = if (firstName.isBlank()) {
                    stringResource(R.string.all_set_title_no_name)
                } else {
                    stringResource(R.string.all_set_title, firstName)
                },
                style = MaterialTheme.typography.headlineLarge,
                color = AppTheme.colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(AppDimens.space8))
            Text(
                text = stringResource(R.string.all_set_body),
                style = MaterialTheme.typography.bodySmall,
                color = AppTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(AppDimens.space24))
            WelcomeGiftCard()

            Spacer(
                Modifier
                    .weight(1f)
                    .heightIn(min = AppDimens.space32),
            )

            AppButton(
                text = stringResource(R.string.action_add_address),
                onClick = onAddAddressClick,
                leadingIcon = painterResource(AppIcons.MapPin),
                modifier = Modifier.fillMaxWidth(),
            )
            AppButton(
                text = stringResource(R.string.action_start_shopping),
                onClick = onStartShoppingClick,
                variant = AppButtonVariant.Ghost,
                size = AppButtonSize.Small,
                modifier = Modifier.padding(top = AppDimens.space8),
            )
        }
    }
}

/** Compact rings + brand check + a few confetti pieces around them (decoration only). */
@Composable
private fun SuccessBadge() {
    val c = AppTheme.colors
    // Figma 02.5 confetti, in the order of the spots below.
    val confetti = listOf(c.confettiRose, c.confettiSky, c.success, c.gold, c.confettiBlue, c.deal)
    Box(contentAlignment = Alignment.Center) {
        AppHeroRings(size = AppHeroRingsSize.Compact) {
            AppGradientIconCircle(
                icon = AppIcons.Check,
                size = AppDimens.heroCoreCompact,
                iconSize = AppDimens.heroIconLg,
            )
        }
        Canvas(Modifier.matchParentSize()) { drawConfetti(confetti) }
    }
}

/**
 * Six pieces placed like Figma 02.5, as fractions of the 192 dp ring box so they scale with it.
 * Even indexes are 8 × 14 bars, odd ones 10 dp dots.
 */
private fun DrawScope.drawConfetti(colors: List<Color>) {
    val spots = listOf(
        Offset(0.15f, 1.12f), Offset(0.86f, -0.36f), Offset(1.12f, 0.87f),
        Offset(-0.10f, 0.73f), Offset(1.04f, -0.02f), Offset(0.02f, 0.01f),
    )
    val bar = Size(AppDimens.confettiBarWidth.toPx(), AppDimens.confettiBarHeight.toPx())
    val radius = AppDimens.confettiBarRadius.toPx()
    val dot = AppDimens.confettiDot.toPx() / 2
    spots.forEachIndexed { index, spot ->
        val topLeft = Offset(size.width * spot.x, size.height * spot.y)
        val color = colors[index % colors.size]
        if (index % 2 == 0) {
            drawRoundRect(color = color, topLeft = topLeft, size = bar, cornerRadius = CornerRadius(radius))
        } else {
            drawCircle(color = color, radius = dot, center = topLeft + Offset(dot, dot))
        }
    }
}

/** Figma "Gift": deal-gradient tile, "3 free deliveries", WELCOME15 line, "Unlocked" badge. */
@Composable
private fun WelcomeGiftCard() {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(AppDimens.radiusCard)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .appShadow(AppTheme.shadows.card, shape)
            .background(c.card, shape)
            .padding(AppDimens.listRowPaddingH),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space12),
    ) {
        AppIconTile(
            icon = AppIcons.Gift,
            size = AppDimens.liveOrderTile,
            iconSize = AppDimens.icon,
            radius = AppDimens.radiusMd,
            container = AppTheme.gradients.deal,
            iconColor = c.onBrand,
        )
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.all_set_gift_title), style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(stringResource(R.string.all_set_gift_subtitle), style = AppTheme.textStyles.supporting, color = c.textSecondary)
        }
        AppBadge(
            text = stringResource(R.string.all_set_unlocked),
            variant = AppBadgeVariant.Applied,
            leadingIcon = painterResource(AppIcons.Check),
        )
    }
}

@AppPreviews
@Composable
private fun AllSetPreview() {
    AppTheme { AllSetScreenContent(firstName = "Amira", onAddAddressClick = {}, onStartShoppingClick = {}) }
}
```

> **Confetti colours** are Figma's decorative tokens `confetti/rose`, `confetti/sky`, `confetti/blue` (`AppColors.confettiRose`, `confettiSky`, `confettiBlue`, doc 03) plus `success`, `gold` and `deal`. A feature never reads `AppPalette` (doc 00 rule 1).

### `screens/AllSetScreen.kt`

```kotlin
package com.example.dukkanapp.features.auth.presentation.screens

import androidx.compose.runtime.Composable
import com.example.dukkanapp.features.auth.presentation.components.allset.AllSetScreenContent

/**
 * No ViewModel: the name comes from the route and both buttons only navigate.
 * TODO(address): "Add my delivery address" opens the address flow (Figma 03) once it exists.
 */
@Composable
fun AllSetScreen(
    firstName: String,
    onNavigateToAddAddress: () -> Unit,
    onNavigateToHome: () -> Unit,
) {
    AllSetScreenContent(
        firstName = firstName,
        onAddAddressClick = onNavigateToAddAddress,
        onStartShoppingClick = onNavigateToHome,
    )
}
```

---

## 9. Navigation

### `core/navigation/AppRoute.kt`

`ForgetPasswordScreen` → `ForgotPasswordScreen`, `ResetPasswordScreen` removed, `EmailVerificationScreen` carries the email.

```kotlin
package com.example.dukkanapp.core.navigation

import kotlinx.serialization.Serializable

sealed interface AppRoute {
    @Serializable
    data object LanguageSelectionScreen : AppRoute

    @Serializable
    data object OnboardingScreen : AppRoute

    @Serializable
    data object AuthOptionsScreen : AppRoute

    @Serializable
    data object HomeScreen : AppRoute

    @Serializable
    data object LoginScreen : AppRoute

    @Serializable
    data object SignUpScreen : AppRoute

    /** [email] is shown on the "Sent to" card; [emailJustSent] = a brand-new account (starts the resend timer). */
    @Serializable
    data class EmailVerificationScreen(val email: String = "", val emailJustSent: Boolean = false) : AppRoute

    @Serializable
    data object ForgotPasswordScreen : AppRoute

    @Serializable
    data class AllSetScreen(val firstName: String) : AppRoute
}
```

### `core/navigation/AppNavHost.kt`

```kotlin
package com.example.dukkanapp.core.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.dukkanapp.features.auth.presentation.screens.AllSetScreen
import com.example.dukkanapp.features.auth.presentation.screens.AuthOptionsScreen
import com.example.dukkanapp.features.auth.presentation.screens.EmailVerificationScreen
import com.example.dukkanapp.features.auth.presentation.screens.ForgotPasswordScreen
import com.example.dukkanapp.features.auth.presentation.screens.LoginScreen
import com.example.dukkanapp.features.auth.presentation.screens.SignUpScreen
import com.example.dukkanapp.features.language.presentation.screens.LanguageSelectionScreen
import com.example.dukkanapp.features.onboarding.presentation.screens.OnboardingScreen

/*
   AppNavHost                -> HOW to navigate (popUpTo, launchSingleTop). Knows routes.
   XxxScreen                 -> glue: collects state + effects, maps effects to the lambdas below
   XxxViewModel              -> WHEN and WHERE to navigate (sends an Effect). Never sees NavController.
   XxxScreenContent          -> stateless UI: state + onIntent
 */
@Composable
fun AppNavHost(startDestination: AppRoute) {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = startDestination) {

        composable<AppRoute.LanguageSelectionScreen> {
            LanguageSelectionScreen(
                onNavigationToOnboarding = {
                    navController.navigate(AppRoute.OnboardingScreen) {
                        popUpTo(AppRoute.LanguageSelectionScreen) { inclusive = true }
                    }
                },
            )
        }

        composable<AppRoute.OnboardingScreen> {
            OnboardingScreen(
                onNavigateToLogin = {
                    navController.navigate(AppRoute.LoginScreen) {
                        popUpTo(AppRoute.OnboardingScreen) { inclusive = true }
                    }
                },
                onNavigateToAuthOptions = {
                    navController.navigate(AppRoute.AuthOptionsScreen) {
                        popUpTo(AppRoute.OnboardingScreen) { inclusive = true }
                    }
                },
            )
        }

        composable<AppRoute.AuthOptionsScreen> {
            AuthOptionsScreen(
                onNavigateToSignUp = { navController.navigate(AppRoute.SignUpScreen) { launchSingleTop = true } },
                onNavigateToLogin = { navController.navigate(AppRoute.LoginScreen) { launchSingleTop = true } },
            )
        }

        composable<AppRoute.LoginScreen> {
            LoginScreen(
                onNavigateBack = { navController.backOrAuthOptions() },
                onNavigateToHome = { navController.navigateAsRoot(AppRoute.HomeScreen) },
                onNavigateToSignUp = {
                    navController.navigate(AppRoute.SignUpScreen) {
                        popUpTo(AppRoute.LoginScreen) { inclusive = true }
                        launchSingleTop = true // no second copy if it's already on top
                    }
                },
                onNavigateToForgotPassword = { navController.navigate(AppRoute.ForgotPasswordScreen) },
            )
        }

        composable<AppRoute.SignUpScreen> {
            SignUpScreen(
                onNavigateBack = { navController.backOrAuthOptions() },
                onNavigateToLogin = {
                    navController.navigate(AppRoute.LoginScreen) {
                        popUpTo(AppRoute.SignUpScreen) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToEmailVerification = { email, emailJustSent ->
                    navController.navigateAsRoot(AppRoute.EmailVerificationScreen(email, emailJustSent))
                },
            )
        }

        composable<AppRoute.EmailVerificationScreen> {
            EmailVerificationScreen(
                onNavigateToHome = { navController.navigateAsRoot(AppRoute.HomeScreen) },
                onNavigateToAllSet = { firstName -> navController.navigateAsRoot(AppRoute.AllSetScreen(firstName)) },
                onNavigateToAuthOptions = { navController.navigateAsRoot(AppRoute.AuthOptionsScreen) },
                onNavigateToSignUp = { navController.navigateAsRoot(AppRoute.SignUpScreen) },
            )
        }

        composable<AppRoute.ForgotPasswordScreen> {
            ForgotPasswordScreen(onNavigateBack = { navController.popBackStack() })
        }

        composable<AppRoute.AllSetScreen> { entry ->
            val route = entry.toRoute<AppRoute.AllSetScreen>()
            AllSetScreen(
                firstName = route.firstName,
                // TODO(address): open the address flow (Figma 03) once it exists.
                onNavigateToAddAddress = { navController.navigateAsRoot(AppRoute.HomeScreen) },
                onNavigateToHome = { navController.navigateAsRoot(AppRoute.HomeScreen) },
            )
        }

        composable<AppRoute.HomeScreen> {
            // TODO(home): Home screen (Figma 04).
        }
    }
}

/** [route] becomes the only screen: "back" exits the app instead of returning to the auth forms. */
private fun NavController.navigateAsRoot(route: AppRoute) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
    }
}

/**
 * Back from Log in / Sign up. When they were opened from onboarding ("Already have an account?")
 * there is nothing behind them, so go to Welcome instead of closing the app.
 */
private fun NavController.backOrAuthOptions() {
    if (previousBackStackEntry != null) popBackStack() else navigateAsRoot(AppRoute.AuthOptionsScreen)
}
```

> **`backOrAuthOptions()`**: onboarding opens Log in with `popUpTo(Onboarding) { inclusive = true }`, so nothing is behind Log in. A plain `popBackStack()` would then leave an empty screen; this sends the user to Welcome instead.

---

## 10. Auth data placeholder

The auth domain interfaces exist, but not their Firebase implementation. Two small changes let the app compile and run until you write it:

1. In `AuthRepository`, `currentUser` is **nullable**, as in the auth guide (null = signed out):

```kotlin
    /** Cached on disk by Firebase: no network call, safe to read at app start. null = signed out. */
    val currentUser: AuthUser?
```

2. `AuthRepositoryImpl` is a placeholder: signed out, every call fails with `AppFailure.Unknown`.

```kotlin
package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import javax.inject.Inject

/**
 * Placeholder until the Firebase implementation from the auth guide (§7) is written.
 * Everyone is signed out and every call fails with [AppFailure.Unknown], so the app runs
 * (language → onboarding → auth screens) without Firebase.
 */
class AuthRepositoryImpl @Inject constructor() : AuthRepository {

    override val currentUser: AuthUser? = null

    override suspend fun signUpWithEmail(email: String, password: String): AppResult<AuthUser> =
        notImplemented()

    override suspend fun signInWithEmail(email: String, password: String): AppResult<AuthUser> =
        notImplemented()

    override suspend fun sendEmailVerification(languageCode: String): EmptyResult = notImplemented()

    override suspend fun reloadCurrentUser(): AppResult<AuthUser> = notImplemented()

    override fun signOut() = Unit

    // TODO(firebase): replace with FirebaseAuth calls (auth guide §7).
    private fun notImplemented(): AppResult.Failure = AppResult.Failure(AppFailure.Unknown)
}
```

3. `ResolveStartDestinationUseCase` asks `currentUser` instead of the removed `isLoggedIn()`:

```kotlin
package com.example.dukkanapp.core.navigation.startup

import com.example.dukkanapp.core.navigation.AppRoute
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import com.example.dukkanapp.features.onboarding.domain.repository.OnboardingRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

class ResolveStartDestinationUseCase @Inject constructor(
    private val languageRepository: LanguageRepository,
    private val onboardingRepository: OnboardingRepository,
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke(): AppRoute = coroutineScope {
        // Run reads concurrently for maximum performance during app startup
        val hasLanguageDeferred = async { languageRepository.hasSelectedLanguage() }
        val hasOnboardingDeferred = async { onboardingRepository.hasSeenOnboarding() }

        when {
            !hasLanguageDeferred.await() -> AppRoute.LanguageSelectionScreen
            !hasOnboardingDeferred.await() -> AppRoute.OnboardingScreen
            authRepository.currentUser == null -> AppRoute.AuthOptionsScreen
            else -> AppRoute.HomeScreen
        }
    }


}
```

When you write the real repository (auth guide §7), only `AuthRepositoryImpl` changes.

---

## 11. Strings

All of these are in the project (`values`, `values-ar`, `values-fr`); the table is generated from them.

| Key | EN | AR | FR |
|---|---|---|---|
| `action_log_in` | Log in | تسجيل الدخول | Se connecter |
| `action_continue` | Continue | متابعة | Continuer |
| `action_change` | Change | تغيير | Modifier |
| `action_open_email_app` | Open email app | فتح تطبيق البريد | Ouvrir l’app e-mail |
| `action_add_address` | Add my delivery address | أضف عنوان التوصيل | Ajouter mon adresse |
| `action_start_shopping` | Start shopping | ابدأ التسوق | Commencer mes achats |
| `cd_back` | Back | رجوع | Retour |
| `cd_clear_text` | Clear text | مسح النص | Effacer le texte |
| `cd_show_password` | Show password | إظهار كلمة المرور | Afficher le mot de passe |
| `cd_hide_password` | Hide password | إخفاء كلمة المرور | Masquer le mot de passe |
| `step_count` | %1$d/%2$d | %1$d/%2$d | %1$d/%2$d |
| `label_email` | Email | البريد الإلكتروني | E-mail |
| `label_password` | Password | كلمة المرور | Mot de passe |
| `label_full_name` | Full name | الاسم الكامل | Nom complet |
| `auth_email_placeholder` | Email address | البريد الإلكتروني | Adresse e-mail |
| `placeholder_full_name` | Your full name | اسمك الكامل | Votre nom complet |
| `helper_email_ok` | Looks good | يبدو جيدًا | Parfait |
| `auth_welcome_title` | Welcome to Dukkan | مرحبًا بك في دكان | Bienvenue sur Dukkan |
| `auth_welcome_subtitle` | Fashion, tech, beauty and home — from stores near you, delivered fast. | أزياء، تقنية، جمال ومنزل — من متاجر قريبة منك، يصلك بسرعة. | Mode, high-tech, beauté et maison — des boutiques près de chez vous, livrés rapidement. |
| `auth_perk_fast` | 30 min | 30 دقيقة | 30 min |
| `auth_perk_cash` | Cash on delivery | الدفع عند الاستلام | Paiement à la livraison |
| `auth_perk_returns` | Easy returns | إرجاع سهل | Retours faciles |
| `auth_welcome_google` | Continue with Google | المتابعة عبر Google | Continuer avec Google |
| `auth_welcome_facebook` | Continue with Facebook | المتابعة عبر Facebook | Continuer avec Facebook |
| `auth_welcome_or` | or | أو | ou |
| `auth_welcome_email` | Continue with email | المتابعة بالبريد الإلكتروني | Continuer avec l'e-mail |
| `auth_terms` | Terms | الشروط | Conditions |
| `auth_privacy` | Privacy Policy | سياسة الخصوصية | Politique de confidentialité |
| `auth_legal_consent` | By continuing you accept the %1$s and %2$s | بالمتابعة، فإنك توافق على %1$s و%2$s | En continuant, vous acceptez les %1$s et la %2$s |
| `auth_already_have_account` | Already have an account? | لديك حساب بالفعل؟ | Vous avez déjà un compte ? |
| `login_title` | Welcome back | مرحبًا بعودتك | Bon retour |
| `login_subtitle` | Log in to track orders and see your coupons. | سجّل الدخول لتتبع طلباتك ورؤية قسائمك. | Connectez-vous pour suivre vos commandes et voir vos coupons. |
| `login_remember_me` | Keep me logged in | ابقَ متصلًا | Rester connecté |
| `login_forgot_password` | Forgot password? | نسيت كلمة المرور؟ | Mot de passe oublié ? |
| `auth_or_continue_with` | or continue with | أو تابع باستخدام | ou continuer avec |
| `auth_google` | Google | Google | Google |
| `auth_facebook` | Facebook | Facebook | Facebook |
| `login_no_account` | New to Dukkan? | جديد في دكّان؟ | Nouveau sur Dukkan ? |
| `signup_title` | Create your account | أنشئ حسابك | Créez votre compte |
| `signup_subtitle` | It's free and takes less than a minute. | مجاني ولا يستغرق أكثر من دقيقة. | C'est gratuit et ça prend moins d'une minute. |
| `signup_accept_terms` | I agree to the %1$s and %2$s | أوافق على %1$s و%2$s | J’accepte les %1$s et la %2$s |
| `signup_marketing_opt_in` | Send me deals by email | أرسل لي العروض عبر البريد الإلكتروني | Recevoir les offres par e-mail |
| `signup_create_account` | Create account | إنشاء حساب | Créer un compte |
| `forgot_title` | Reset your password | إعادة تعيين كلمة المرور | Réinitialiser le mot de passe |
| `forgot_subtitle` | We’ll email you a secure link to set a new one. | سنرسل لك رابطًا آمنًا لتعيين كلمة مرور جديدة. | Nous vous enverrons un lien sécurisé pour en définir un nouveau. |
| `forgot_send_link` | Send reset link | إرسال رابط إعادة التعيين | Envoyer le lien |
| `forgot_sent_title` | Check your inbox | تحقق من بريدك الوارد | Consultez votre boîte de réception |
| `forgot_sent_body` | Link sent to %1$s | تم إرسال الرابط إلى %1$s | Lien envoyé à %1$s |
| `forgot_sent_expiry` | It expires in 1 hour. | تنتهي صلاحيته خلال ساعة واحدة. | Il expire dans 1 heure. |
| `forgot_toast_title` | Reset link sent | تم إرسال رابط إعادة التعيين | Lien de réinitialisation envoyé |
| `resend_prompt` | Didn’t get it? | لم يصلك؟ | Pas reçu&#160;? |
| `resend_in` | Resend in %1$s | إعادة الإرسال خلال %1$s | Renvoyer dans %1$s |
| `verify_resend_link` | Resend link | إعادة إرسال الرابط | Renvoyer le lien |
| `verify_title` | Verify your email | تحقّق من بريدك الإلكتروني | Vérifiez votre e-mail |
| `verify_subtitle` | We sent a verification link to your inbox. | أرسلنا رابط التحقق إلى بريدك الوارد. | Nous avons envoyé un lien de vérification dans votre boîte. |
| `verify_sent_to` | Sent to | أُرسل إلى | Envoyé à |
| `verify_step1_title` | Open the email from Dukkan | افتح الرسالة من دكّان | Ouvrez l’e-mail de Dukkan |
| `verify_step1_body` | Subject: “Verify your Dukkan account” | الموضوع: «تحقّق من حسابك في دكّان» | Objet&#160;: « Vérifiez votre compte Dukkan » |
| `verify_step2_title` | Tap “Verify my email” | اضغط «تحقّق من بريدي» | Appuyez sur « Vérifier mon e-mail » |
| `verify_step2_body` | The link works for 24 hours | الرابط صالح لمدة 24 ساعة | Le lien est valable 24 heures |
| `verify_step3_title` | Come back and tap I’ve verified | عُد واضغط «تحقّقت» | Revenez et appuyez sur J’ai vérifié |
| `verify_step3_body` | We’ll take you to Home | سننقلك إلى الصفحة الرئيسية | Nous vous emmènerons à l’accueil |
| `verify_i_have_verified` | I’ve verified | تحقّقت | J’ai vérifié |
| `verify_not_verified_title` | Your email isn’t verified yet | لم يتم التحقق من بريدك بعد | Votre e-mail n’est pas encore vérifié |
| `verify_not_verified_body` | Open the link we sent, then tap I’ve verified. | افتح الرابط الذي أرسلناه ثم اضغط «تحقّقت». | Ouvrez le lien envoyé, puis appuyez sur J’ai vérifié. |
| `verify_help_title` | Can’t find it? | لم تجده؟ | Vous ne le trouvez pas&#160;? |
| `verify_help_spam` | Check Spam or Promotions, or search “Dukkan”. | تحقّق من البريد العشوائي أو العروض، أو ابحث عن «Dukkan». | Vérifiez les spams ou promotions, ou cherchez « Dukkan ». |
| `verify_help_expiry` | Links expire after 24 hours. | تنتهي صلاحية الروابط بعد 24 ساعة. | Les liens expirent après 24 heures. |
| `email_verification_no_email_app` | We couldn’t find an email app on this device. | لم نعثر على تطبيق بريد على هذا الجهاز. | Aucune application e-mail trouvée sur cet appareil. |
| `email_verification_resent_success` | Verification email sent. Check your inbox. | تم إرسال رسالة التحقق. تحقق من بريدك الوارد. | E-mail de vérification envoyé. Consultez votre boîte de réception. |
| `all_set_title` | You’re all set, %1$s! | كل شيء جاهز يا %1$s! | Tout est prêt, %1$s&#160;! |
| `all_set_title_no_name` | You’re all set! | كل شيء جاهز! | Tout est prêt ! |
| `all_set_body` | Your account is ready. Here’s a little welcome gift to get you started. | حسابك جاهز. إليك هدية ترحيب صغيرة لتبدأ. | Votre compte est prêt. Voici un petit cadeau de bienvenue pour commencer. |
| `all_set_gift_title` | 3 free deliveries | 3 توصيلات مجانية | 3 livraisons offertes |
| `all_set_gift_subtitle` | Plus 15% off with WELCOME15 | بالإضافة إلى خصم 15% مع WELCOME15 | Plus 15&#160;% de remise avec WELCOME15 |
| `all_set_unlocked` | Unlocked | مفعّل | Débloqué |

Delete the old keys: `signup_step` (now `step_count`), `signup_confirm_password_placeholder`, `forgetpassword_title`, `forgetpassword_subtitle`, `forgetpassword_send_reset_link`, `forgetpassword_back_to_login`, `action_resend`.

---

## 12. Delete the old code

| Delete | Replaced by |
|---|---|
| `core/common/components/header/AppAuthHeader.kt`, `header/AppAccountRecoveryHeader.kt` | `AuthHeader` |
| `core/common/components/footer/AppAuthFooterLink.kt`, `footer/AppAccountRecoveryFooter.kt` | `AppPromptLink` |
| `features/auth/…/common/AppAuthHeader.kt`, `AppAuthFooterLink.kt`, `AuthOrDivider.kt` | `AuthHeader`, `AppPromptLink`, `AppOrDivider` |
| `core/common/components/banner/AppMessageBanner.kt` | toasts + `AppNoticeCard` |
| `core/common/components/checkbox/AppCheckBox.kt` (old) | `selection/AppCheckBox.kt` (doc 12.1) |
| `core/utils/constants/AppShapes.kt` (old) | `core/theme/AppShapes.kt` (doc 07) |
| `features/auth/…/forgetpassword/*`, `logic/forgetpassword/*`, `screens/ForgetPasswordScreen.kt` | `forgotpassword` |
| `features/auth/…/resetpassword/*`, `logic/resetpassword/*`, `screens/ResetPasswordScreen.kt` | nothing (decision 7) |

---

## Check

- [ ] Welcome → Continue with email → Sign up (1/2) → Create account → Verify email (2/2) shows the typed address.
- [ ] Sign up: "Looks good" appears under a valid email; empty fields show their error under the field; Create account without the Terms shows the terms error.
- [ ] Verify: the resend line counts down from 0:60, then says "Resend link"; "I've verified" shows the red toast and the "Can't find it?" card (02.7); its × goes back to the steps (02.6).
- [ ] Back on Verify goes to Welcome (signed out); "Change" goes to Sign up.
- [ ] Log in: × clears the email; Forgot password opens 02.4; "Create account" opens Sign up; back goes to Welcome when opened from onboarding.
- [ ] Forgot password: Send reset link → green "Check your inbox" card, a toast at the bottom, "Open email app" opens the mail app (or a toast says there is none).
- [ ] No `AppMessageBanner`, `AppAuthHeader`, `AppAuthFooterLink`, `ForgetPassword` or `ResetPassword` left: `grep -rnE "AppMessageBanner|AppAuthHeader|AppAuthFooterLink|ForgetPassword|ResetPassword" app/src/main/java` returns nothing.
- [ ] Arabic (Figma 13.4) and dark (13.2): every screen mirrors, arrows flip, cards get the dark outline.
