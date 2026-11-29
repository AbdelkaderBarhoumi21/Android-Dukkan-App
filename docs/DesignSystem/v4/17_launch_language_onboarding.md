# 17: Launch screens: splash, language, onboarding (Figma 01.1–01.5)

This doc rebuilds the first-launch flow from the Figma page **Customer app → 01 · Splash & onboarding**:

```
01.1 Splash  →  01.2 Language  →  01.3 / 01.4 / 01.5 Onboarding  →  02.1 Welcome (doc 14)
```

Every file here is complete: type it as it is. The code in this doc is copied from the project, so it compiles. Every size is an `AppDimens` token (doc 07), every colour an `AppTheme.colors` token (doc 03), every text a string resource (§7).

**Before you start:** docs 02–13 and 16.5 (`AppOptionRow`) are typed.

---

## Contents

- [0. What changes](#0-what-changes)
- [1. Order](#1-order)
- [2. New tokens](#2-new-tokens)
- [3. New and changed shared components](#3-new-and-changed-shared-components)
- [4. Splash (01.1)](#4-splash-011)
- [5. Language (01.2)](#5-language-012)
- [6. Onboarding (01.3–01.5)](#6-onboarding-013015)
- [7. Strings](#7-strings)
- [8. Delete the old code](#8-delete-the-old-code)
- [Check](#check)

---

## 0. What changes

| Screen | Old code | Figma now |
|---|---|---|
| Language | Title + search field + list of flag rows (`LanguageItemCard`, `LanguageSearchField`, `ic_flag_*`) | Small logo, brand **hero card** "Marhba · Bienvenue" with 3 language chips, title, 3 **option rows** (code badge "ع" / "FR" / "EN" + radio), RTL tip, Continue |
| Onboarding | Big illustration images (`img_onboarding_*`), `AppPrimaryButton` | Aurora background, **hero rings** with a brand icon, 3 **floating cards** per slide, white **bottom card** (pager, title, body, Next / Get started, "Already have an account? Log in"), Skip |
| Splash | System splash (icon) | Figma draws rings + wordmark + "Shop smart. Delivered fast."; we keep the system splash (§4) |

Two bugs are fixed on the way:

- `OnboardingViewModel.onPageChanged` returned early when the list was **not** empty (`if (pages.isNotEmpty()) return`), so swiping never updated the page. It must be `isEmpty()`.
- `AppPagerIndicator` passed its own `modifier` to every dot and used a 4 dp gap. Figma's pager is 6 + **8** + 6 + **8** + 22.

---

## 1. Order

1. Tokens (§2) in `AppDimens.kt`.
2. Shared components (§3). Build.
3. Strings (§7) in `values`, `values-ar`, `values-fr`. Build.
4. Language (§5): data → domain → presentation. Build and run: the first screen is the language screen.
5. Onboarding (§6). Build and run.
6. Delete the old files (§8). Build.

---

## 2. New tokens

Add these at the end of `AppDimens` (doc 07). They are measured in Figma 01.1–01.5 and 02.5 (All set, doc 14).

```kotlin
    // Hero rings: splash 01.1, onboarding 01.3–01.5, all set 02.5 (doc 17)
    val heroRingOuter = 264.dp     // white at 28 %
    val heroRingMiddle = 200.dp    // white at 45 %
    val heroRingInner = 140.dp     // white + float shadow (onboarding) / 65 % (all set)
    val heroRingCompact = 192.dp   // all set outer ring, white at 40 %
    val heroCore = 100.dp          // brand gradient circle in onboarding
    val heroCoreCompact = 96.dp    // brand gradient circle in all set
    val heroIcon = 32.dp
    val heroIconLg = 40.dp         // all set check
    val confettiDot = 10.dp
    val confettiBarWidth = 8.dp
    val confettiBarHeight = 14.dp
    val confettiBarRadius = 3.dp

    // Launch screens (doc 17)
    val bottomSheetCardRadius = 32.dp // onboarding bottom card top corners
    val languageHero = 156.dp      // "Marhba · Bienvenue" brand card
    val languageChip = 32.dp       // language chips inside that card
    val languageWatermark = 70.dp  // mark outline in the card corner
    val splashLoaderWidth = 40.dp
    val splashLoaderFill = 20.dp

    // Logo
    val logoMarkSm = 32.dp         // log in header
    val logoMark = 48.dp           // welcome header, splash
    val logoLockupMark = 26.dp     // language screen top-start lockup
```

Remove the old feature sizes `onboardingIllustrationHeight`, `flagSize`, `productImageHeight` and `logoMarkLg`: nothing uses them any more. (`logoMarkLg` was 56; Figma's welcome mark is 48 = `logoMark`.)

---

## 3. New and changed shared components

These live in `core/common/components` because more than one screen uses them.

| Component | Used by | Figma |
|---|---|---|
| `AppHeroRings` + `AppGradientIconCircle` | onboarding, all set (doc 14) | "Rings", "Success" |
| `AppFloatingCard` | onboarding (and later: Home promos) | `Card/…` |
| `AppLogo(size = Small)` | language | `Logo/Dukkan` |
| `AppPagerIndicator` (fixed) | onboarding, product gallery later | `Pager` |
| `AppOptionRow` | language, checkout payment, settings language (doc 16.5) | `Option/…` |
| `AppPromptLink` | onboarding, every auth footer, resend lines (doc 14) | "Footer" |

### 3.1 `display/AppHeroRings.kt`

Soft white rings behind a big icon. Two sizes because Figma has two: `Large` (onboarding) and `Compact` (all set). The centre is a slot, so the splash can put the logo there and onboarding a gradient circle.

```kotlin
package com.example.dukkanapp.core.common.components.display

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.theme.appShadow
import com.example.dukkanapp.core.utils.constants.AppIcons

/**
 * The soft white rings behind a hero icon (Figma 01.1 splash, 01.3–01.5 onboarding, 02.5 all set).
 *
 * [Large]: 264 (28 %) → 200 (45 %) → 140 solid white with a float shadow.
 * [Compact]: 192 (40 %) → 140 (65 %), no shadow (the all-set success badge).
 */
enum class AppHeroRingsSize { Large, Compact }

@Composable
fun AppHeroRings(
    modifier: Modifier = Modifier,
    size: AppHeroRingsSize = AppHeroRingsSize.Large,
    center: @Composable BoxScope.() -> Unit,
) {
    val card = AppTheme.colors.card
    val outer = if (size == AppHeroRingsSize.Large) AppDimens.heroRingOuter else AppDimens.heroRingCompact

    Box(modifier = modifier.size(outer), contentAlignment = Alignment.Center) {
        when (size) {
            AppHeroRingsSize.Large -> {
                Ring(outer, card.copy(alpha = 0.28f))
                Ring(AppDimens.heroRingMiddle, card.copy(alpha = 0.45f))
                Box(
                    Modifier
                        .size(AppDimens.heroRingInner)
                        .appShadow(AppTheme.shadows.float, CircleShape)
                        .background(card, CircleShape),
                )
            }

            AppHeroRingsSize.Compact -> {
                Ring(outer, card.copy(alpha = 0.40f))
                Ring(AppDimens.heroRingInner, card.copy(alpha = 0.65f))
            }
        }
        center()
    }
}

@Composable
private fun Ring(size: Dp, color: Color) {
    Box(
        Modifier
            .size(size)
            .background(color, CircleShape),
    )
}

/** Brand gradient circle with a white icon: the centre of the onboarding and all-set heroes. */
@Composable
fun AppGradientIconCircle(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    size: Dp = AppDimens.heroCore,
    iconSize: Dp = AppDimens.heroIcon,
) {
    Box(
        modifier = modifier
            .size(size)
            .appShadow(AppTheme.shadows.button, CircleShape)
            .background(AppTheme.gradients.brand, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = AppTheme.colors.onBrand,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AppHeroRingsPreview() {
    AppTheme {
        AppHeroRings { AppGradientIconCircle(icon = AppIcons.ShoppingBag) }
    }
}
```

> **Why `appShadow` before `background`:** the shadow is drawn behind the shape, then the white fill on top (doc 05). Reversed, the shadow would be clipped.

### 3.2 `card/AppFloatingCard.kt`

```kotlin
package com.example.dukkanapp.core.common.components.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.theme.appShadow

/**
 * Small white card that floats over a hero (Figma 01.3–01.5 `Card/…` layers):
 * `surface/card`, `radius/lg`, `Elevation/Float · sheet`. Content is a row: leading visual + text.
 */
@Composable
fun AppFloatingCard(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(AppDimens.radiusLg)
    Row(
        modifier = modifier
            .appShadow(AppTheme.shadows.float, shape)
            .background(AppTheme.colors.card, shape)
            .padding(horizontal = AppDimens.space12, vertical = AppDimens.space8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space8),
        content = content,
    )
}

@Preview
@Composable
private fun AppFloatingCardPreview() {
    AppTheme {
        AppFloatingCard(Modifier.padding(AppDimens.space16)) {
            Text("Live tracking", style = AppTheme.textStyles.bodyStrong, color = AppTheme.colors.textPrimary)
        }
    }
}
```

### 3.3 `AppLogoMark.kt`: `AppLogo` gets a size

The language screen shows a smaller lockup (26 dp mark) than the rest of the app.

```kotlin
package com.example.dukkanapp.core.common.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import com.example.dukkanapp.R
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme

/** The Dukkan mark alone. Use it at 48 dp and below (Figma rule). */
@Composable
fun AppLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = AppDimens.logoMark,
) {
    Image(
        painter = painterResource(R.drawable.ic_dukkan_mark),
        contentDescription = stringResource(R.string.app_name),
        modifier = modifier.size(size),
    )
}

/**
 * Mark + "dukkan" wordmark (Figma `Logo/Dukkan`, ExtraBold, −3.5 % tracking).
 * [Small]: the 26 dp lockup at the top of the language screen. [Medium]: everywhere else.
 */
enum class AppLogoSize { Small, Medium }

@Composable
fun AppLogo(
    modifier: Modifier = Modifier,
    size: AppLogoSize = AppLogoSize.Medium,
) {
    val markSize = if (size == AppLogoSize.Small) AppDimens.logoLockupMark else AppDimens.controlSm
    val textStyle: TextStyle =
        if (size == AppLogoSize.Small) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (size == AppLogoSize.Small) AppDimens.space4 else AppDimens.space8),
    ) {
        AppLogoMark(size = markSize)
        Text(
            text = stringResource(R.string.logo_wordmark),
            style = textStyle.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.035).em),
            color = AppTheme.colors.textPrimary,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AppLogoPreview() {
    AppTheme { AppLogo(size = AppLogoSize.Small) }
}
```

### 3.4 `display/AppPagerIndicator.kt` (fixed)

```kotlin
package com.example.dukkanapp.core.common.components.display

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.example.dukkanapp.R
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPillShape
import com.example.dukkanapp.core.theme.AppTheme

/** Figma `Pager`: 6 dp dots, 8 dp apart; the current one is a 22 × 6 `brand` pill. */
@Composable
fun AppPagerIndicator(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.cd_pager_indicator, currentPage + 1, pageCount)
    Row(
        modifier = modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space8),
    ) {
        repeat(pageCount) { index ->
            val selected = index == currentPage
            val width by animateDpAsState(
                targetValue = if (selected) AppDimens.pagerIndicatorSelectedWidth else AppDimens.pagerIndicatorSize,
                label = "dotWidth",
            )
            Box(
                Modifier
                    .size(width = width, height = AppDimens.pagerIndicatorSize)
                    .background(if (selected) AppTheme.colors.brand else AppTheme.colors.border, AppPillShape),
            )
        }
    }
}

@Preview
@Composable
private fun AppPagerIndicatorPreview() {
    AppTheme { AppPagerIndicator(pageCount = 3, currentPage = 1) }
}
```

> The `semantics { contentDescription = … }` reads "Page 2 of 3" once, instead of TalkBack skipping three silent boxes.

### 3.5 `selection/AppOptionRow.kt`

Same component as doc 16.5. `AppOptionLeading.Code` draws the "EN" / "FR" / "ع" badge; the height is `optionSm` (48) for language rows and `optionLg` (66) for payment rows.

```kotlin
package com.example.dukkanapp.core.common.components.selection

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPillShape
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons

/** What sits at the start of the row: an icon tile (payment) or a short code badge (language). */
sealed interface AppOptionLeading {
    data class IconTile(val icon: Painter) : AppOptionLeading
    data class Code(val text: String) : AppOptionLeading
}

/**
 * Figma `Option/…` (doc 16.5): pill row, leading tile or badge, two lines of text, radio at the end.
 * The whole row is the radio button. Wrap a group in `Modifier.selectableGroup()`.
 */
@Composable
fun AppOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    leading: AppOptionLeading,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val c = AppTheme.colors
    val isCode = leading is AppOptionLeading.Code
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (isCode) AppDimens.optionSm else AppDimens.optionLg)
            .clip(AppPillShape)
            .background(if (selected) c.brandSoft else c.card)
            .border(
                width = if (selected) AppDimens.strokeControl else AppDimens.strokeThin,
                color = if (selected) c.brand else c.border,
                shape = AppPillShape,
            )
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = AppDimens.space12, vertical = AppDimens.space4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space12),
    ) {
        when (leading) {
            is AppOptionLeading.IconTile -> Box(
                Modifier
                    .size(AppDimens.optionTile)
                    .background(if (selected) c.card else c.field, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = leading.icon,
                    contentDescription = null,
                    tint = if (selected) c.brand else c.textLabel,
                    modifier = Modifier.size(AppDimens.icon),
                )
            }

            is AppOptionLeading.Code -> Box(
                Modifier
                    .size(AppDimens.languageBadge)
                    .background(if (selected) c.brand else c.field, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = leading.text,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) c.onBrand else c.textSecondary,
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.textStyles.bodyStrong, color = c.textPrimary)
            subtitle?.let { Text(it, style = AppTheme.textStyles.supporting, color = c.textSecondary) }
        }
        AppRadio(selected = selected)
    }
}

@Preview(showBackground = true)
@Composable
private fun AppOptionRowPreview() {
    AppTheme {
        Column(
            Modifier
                .padding(AppDimens.space16)
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(AppDimens.space12),
        ) {
            AppOptionRow("Français", false, {}, AppOptionLeading.Code("FR"), subtitle = "French")
            AppOptionRow("English", true, {}, AppOptionLeading.Code("EN"), subtitle = "Phone language")
            AppOptionRow(
                "Cash on delivery", true, {},
                AppOptionLeading.IconTile(painterResource(AppIcons.Banknote)),
                subtitle = "Pay when your order arrives",
            )
        }
    }
}
```

### 3.6 `buttons/AppPromptLink.kt`

"Already have an account? **Log in**". It replaces the auth-only `AppAuthFooterLink`: onboarding needs it too, and the resend line on 02.4 / 02.6 needs a leading icon and a disabled state.

```kotlin
package com.example.dukkanapp.core.common.components.buttons

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons

/**
 * "Already have an account? **Log in**", "Didn't get it? **Resend link**" (Figma footers).
 * Prompt in `bodySmall` `text/secondary`, action in `bodyStrong` `brand` (or `text/tertiary` when disabled,
 * e.g. "Resend in 0:42"). The whole row is one 48 dp touch target, so TalkBack reads one button.
 */
@Composable
fun AppPromptLink(
    prompt: String,
    action: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes leadingIcon: Int? = null,
) {
    val c = AppTheme.colors
    val actionColor = if (enabled) c.brand else c.textTertiary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppDimens.touchTargetMin)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space4, Alignment.CenterHorizontally),
    ) {
        leadingIcon?.let {
            Icon(painterResource(it), contentDescription = null, tint = actionColor, modifier = Modifier.size(AppDimens.iconXs))
        }
        Text(text = prompt, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        Text(text = action, style = AppTheme.textStyles.bodyStrong, color = actionColor)
    }
}

@Preview(showBackground = true)
@Composable
private fun AppPromptLinkPreview() {
    AppTheme {
        AppPromptLink("Didn't get it?", "Resend link", {}, leadingIcon = AppIcons.RefreshCw)
    }
}
```

> **One button, not two.** The whole row is clickable with `Role.Button`, so TalkBack reads "Already have an account? Log in, button" in one go, and the touch target is 48 dp tall even though the text is 18.

---

## 4. Splash (01.1)

Figma now has two parts:

- **01.1 · Splash (brand reference)**: rings, wordmark, slogan, loader. A brand picture only; **not built**.
- **01.1a / 01.1b / 01.1c · Android splash**: what the app really shows. This is the Android 12+ **system** splash, so there is no Compose screen for it.

| 01.1c setting | Light | Dark |
|---|---|---|
| `windowSplashScreenBackground` | `surface/background` `#F7F9FB` (`@color/dukkan_background`) | `#0B1220` (`@color/dukkan_background_dark`) |
| `windowSplashScreenAnimatedIcon` | `ic_splash_logo`: the Dukkan mark alone, **no circle, no icon background**, ≈ 120 dp in the 288 dp canvas (192 dp safe circle) | same |
| exit | `setKeepOnScreenCondition` holds until the start route is known, then 01.2 or Home. **No second in-app splash.** | |

`MainActivity` already does the exit part (`installSplashScreen()` + `setKeepOnScreenCondition { startDestination == null }`); on Android 11 and below `core-splashscreen` gives the same look.

### `res/drawable/ic_splash_logo.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<!--
  Figma 01.1c "Android splash spec": the Dukkan mark alone, no circle behind it.
  Android 12+ draws the splash icon on a 288 dp canvas and shows the 192 dp circle in the middle.
  An 84 dp inset on every side leaves a 120 dp mark (288 - 2 x 84), centred inside that circle.
-->
<inset xmlns:android="http://schemas.android.com/apk/res/android"
    android:drawable="@drawable/ic_dukkan_mark"
    android:inset="84dp" />
```

### `res/values/themes.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>

    <style name="Theme.DukkanApp" parent="Theme.AppCompat.Light.NoActionBar" />

    <!-- Figma 01.1a / 01.1c: surface/background + the mark, nothing else. -->
    <style name="Theme.DukkanApp.Splash" parent="Theme.SplashScreen">
        <item name="windowSplashScreenBackground">@color/dukkan_background</item>
        <item name="windowSplashScreenAnimatedIcon">@drawable/ic_splash_logo</item>
        <item name="postSplashScreenTheme">@style/Theme.DukkanApp</item>
    </style>
</resources>
```

### `res/values-night/themes.xml` (new)

Without it the dark splash shows the light background for a moment.

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>

    <style name="Theme.DukkanApp" parent="Theme.AppCompat.NoActionBar" />

    <!-- Figma 01.1b: the dark splash uses surface/background dark (#0B1220). -->
    <style name="Theme.DukkanApp.Splash" parent="Theme.SplashScreen">
        <item name="windowSplashScreenBackground">@color/dukkan_background_dark</item>
        <item name="windowSplashScreenAnimatedIcon">@drawable/ic_splash_logo</item>
        <item name="postSplashScreenTheme">@style/Theme.DukkanApp</item>
    </style>
</resources>
```

Remove the template colours nothing uses from `values/colors.xml` (`purple_*`, `teal_*`, `black`, `white`).

---

## 5. Language (01.2)

### Layout (393 × 852 frame, measured)

| y | Element | Component and tokens |
|---|---|---|
| 60 | "dukkan" lockup, start | `AppLogo(size = Small)` (26 dp mark, `headlineMedium` ExtraBold) |
| 104 | hero card 353 × 156 | `languageHero`, `radiusCard`, `gradients.brand`, `shadows.button` |
| +22 | "Marhba · Bienvenue" | `headlineMedium` `onBrand` |
| +52 | "Welcome to Dukkan" | `bodySmall` `onBrand` |
| +92 | chips 32 tall, gap 8 | selected: `card` + `brandSoftText`; others: `card` at 20 % + `onBrand`; `labelMedium` |
| corner | mark outline 70 dp | `ic_dukkan_mark_white` at 20 % |
| 276 | "Choose your language" | `headlineMedium`, `textPrimary`, heading |
| 306 | "Pick your preferred language…" | `bodySmall`, `textSecondary` |
| 360 / 420 / 480 | العربية · Français · English | `AppOptionRow(Code)`, 48 tall, gap `space12` |
| 544 | tip pill 44 tall | `field`, `globe` `iconMd` `brand`, `supporting` `textLabel` |
| 756 | Continue → | `AppButton(Primary)` in the scaffold `bottomBar` |

The subtitle under each language is **"Phone language"** for the phone's own language, otherwise the English name ("French", "Arabic"), translated.

### Data: `data/datasource/PlatformLocaleDataSource.kt`

`deviceLanguageCode()` is new. It reads the **system** locale, which doesn't change when the app's language changes.

```kotlin
package com.example.dukkanapp.features.language.data.datasource

import android.content.res.Resources
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import javax.inject.Inject

class PlatformLocaleDataSource @Inject constructor() {
    fun setAppLocal(languageCode: String) {
        val localList = LocaleListCompat.forLanguageTags(languageCode)
        AppCompatDelegate.setApplicationLocales(localList)
    }

    fun currentLocaleTag(): String? =
        AppCompatDelegate.getApplicationLocales().toLanguageTags().takeIf { it.isNotBlank() }

    /**
     * The phone's own language (Settings → System → Languages), e.g. "fr".
     * Read from the system resources, so changing the app's language doesn't change it.
     */
    fun deviceLanguageCode(): String = Resources.getSystem().configuration.locales[0].language
}
```

### Domain: `domain/model/LanguageModel.kt`

```kotlin
package com.example.dukkanapp.features.language.domain.model

/**
 * Pure data, no Android types.
 * [code] is the BCP-47 tag ("ar" / "fr" / "en"), [displayName] the autonym ("Français"):
 * a language is always shown in its own name, never translated.
 * [isDeviceLanguage] marks the phone's language (Figma 01.2 shows "Phone language" under it).
 */
data class LanguageModel(
    val code: String,
    val displayName: String,
    val isDeviceLanguage: Boolean = false,
)
```

### Data: `data/repository/LanguageRepositoryImpl.kt`

Figma order (العربية, Français, English), the device flag, and a better default: the phone's language when we support it.

```kotlin
package com.example.dukkanapp.features.language.data.repository

import com.example.dukkanapp.features.language.data.datasource.LanguagePreferenceLocalDataSource
import com.example.dukkanapp.features.language.data.datasource.PlatformLocaleDataSource
import com.example.dukkanapp.features.language.domain.model.LanguageModel
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class LanguageRepositoryImpl @Inject constructor(
    private val localDataStore: LanguagePreferenceLocalDataSource,
    private val platformLocaleDataSource: PlatformLocaleDataSource,
) : LanguageRepository {

    /** Figma 01.2 order: العربية, Français, English. */
    override fun getSupportedLanguages(): List<LanguageModel> {
        val deviceCode = platformLocaleDataSource.deviceLanguageCode()
        return SUPPORTED.map { (code, name) ->
            LanguageModel(code = code, displayName = name, isDeviceLanguage = code == deviceCode)
        }
    }

    override val selectedLanguageCode: Flow<String> =
        localDataStore.savedLanguageCode.map { saved ->
            saved ?: platformLocaleDataSource.currentLocaleTag() ?: defaultCode()
        }

    override suspend fun selectLanguage(code: String) {
        localDataStore.saveLanguageCode(code = code)
        platformLocaleDataSource.setAppLocal(code)
    }

    override suspend fun hasSelectedLanguage(): Boolean =
        localDataStore.savedLanguageCode.first() != null

    /** The phone's language when we support it, English otherwise. */
    private fun defaultCode(): String =
        platformLocaleDataSource.deviceLanguageCode().takeIf { code -> SUPPORTED.any { it.first == code } }
            ?: FALLBACK_CODE

    private companion object {
        const val FALLBACK_CODE = "en"
        val SUPPORTED = listOf(
            "ar" to "العربية",
            "fr" to "Français",
            "en" to "English",
        )
    }
}
```

### Presentation: `model/LanguageUiModel.kt`

```kotlin
package com.example.dukkanapp.features.language.presentation.model

import androidx.annotation.StringRes
import com.example.dukkanapp.R
import com.example.dukkanapp.features.language.domain.model.LanguageModel

/**
 * One language as Figma 01.2 draws it.
 * [title] is the autonym ("Français"), [badge] the short code in the circle ("FR", "ع"),
 * [chipLabel] the shorter name on the hero chips ("عربي"), [subtitleRes] the second line.
 */
data class LanguageUiModel(
    val code: String,
    val title: String,
    val badge: String,
    val chipLabel: String,
    @get:StringRes val subtitleRes: Int,
)

fun LanguageModel.toUiModel(): LanguageUiModel = LanguageUiModel(
    code = code,
    title = displayName,
    badge = when (code) {
        "ar" -> "ع"
        else -> code.uppercase()
    },
    chipLabel = when (code) {
        "ar" -> "عربي"
        else -> displayName
    },
    subtitleRes = when {
        isDeviceLanguage -> R.string.language_phone_language
        code == "ar" -> R.string.language_name_arabic
        code == "fr" -> R.string.language_name_french
        else -> R.string.language_name_english
    },
)
```

### `logic/LanguageSelectionUiState.kt`

The search query is gone (three languages need no search).

```kotlin
package com.example.dukkanapp.features.language.presentation.logic

import com.example.dukkanapp.features.language.presentation.model.LanguageUiModel

data class LanguageSelectionUiState(
    val languages: List<LanguageUiModel> = emptyList(),
    val selectedCode: String = "",
    val isSaving: Boolean = false,
)
```

### `logic/LanguageSelectionIntent.kt`

```kotlin
package com.example.dukkanapp.features.language.presentation.logic

sealed interface LanguageSelectionIntent {
    /** A row or a hero chip was tapped. */
    data class LanguageSelected(val code: String) : LanguageSelectionIntent
    data object ContinueClicked : LanguageSelectionIntent
}
```

### `logic/LanguageSelectionViewModel.kt`

```kotlin
package com.example.dukkanapp.features.language.presentation.logic

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.features.language.domain.usecase.GetSupportedLanguagesUseCase
import com.example.dukkanapp.features.language.domain.usecase.ObserveSelectedLanguageUseCase
import com.example.dukkanapp.features.language.domain.usecase.SelectLanguageUseCase
import com.example.dukkanapp.features.language.presentation.model.toUiModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LanguageSelectionViewModel @Inject constructor(
    getSupportedLanguages: GetSupportedLanguagesUseCase,
    private val observeSelectedLanguage: ObserveSelectedLanguageUseCase,
    private val selectLanguage: SelectLanguageUseCase,
) : AppViewModel<LanguageSelectionUiState, LanguageSelectionIntent, LanguageSelectionEffect>(
    initialState = LanguageSelectionUiState(languages = getSupportedLanguages().map { it.toUiModel() }),
) {
    init {
        viewModelScope.launch {
            observeSelectedLanguage().collect { code -> setState { copy(selectedCode = code) } }
        }
    }

    override fun onIntent(intent: LanguageSelectionIntent) {
        when (intent) {
            is LanguageSelectionIntent.LanguageSelected -> onLanguageSelected(intent.code)
            LanguageSelectionIntent.ContinueClicked -> onContinueClicked()
        }
    }

    /**
     * Applied right away, so the user sees the screen switch (Arabic flips it to right-to-left,
     * Figma tip). The activity is recreated; this ViewModel survives it.
     */
    private fun onLanguageSelected(code: String) {
        if (code == currentState.selectedCode) return
        setState { copy(selectedCode = code) }
        viewModelScope.launch { selectLanguage(code) }
    }

    /** Saves even when nothing was tapped, so "has chosen a language" is true on the next launch. */
    private fun onContinueClicked() {
        if (currentState.isSaving) return
        setState { copy(isSaving = true) }
        viewModelScope.launch {
            selectLanguage(currentState.selectedCode)
            setState { copy(isSaving = false) }
            sendEffect(LanguageSelectionEffect.NavigateToOnboarding)
        }
    }
}
```

`LanguageSelectionEffect.kt` and `screens/LanguageSelectionScreen.kt` don't change.

### `components/LanguageSelectionScreenContent.kt`

```kotlin
package com.example.dukkanapp.features.language.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.AppLogo
import com.example.dukkanapp.core.common.components.AppLogoSize
import com.example.dukkanapp.core.common.components.buttons.AppButton
import com.example.dukkanapp.core.common.components.scaffold.AppScaffold
import com.example.dukkanapp.core.common.components.selection.AppOptionLeading
import com.example.dukkanapp.core.common.components.selection.AppOptionRow
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPreviews
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.language.domain.model.LanguageModel
import com.example.dukkanapp.features.language.presentation.logic.LanguageSelectionIntent
import com.example.dukkanapp.features.language.presentation.logic.LanguageSelectionUiState
import com.example.dukkanapp.features.language.presentation.model.toUiModel

/** Figma 01.2 · Language. */
@Composable
fun LanguageSelectionScreenContent(
    state: LanguageSelectionUiState,
    onIntent: (LanguageSelectionIntent) -> Unit,
) {
    AppScaffold(
        bottomBar = {
            AppButton(
                text = stringResource(R.string.action_continue),
                onClick = { onIntent(LanguageSelectionIntent.ContinueClicked) },
                trailingIcon = painterResource(AppIcons.ArrowRight),
                isLoading = state.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = AppDimens.screenPadding, vertical = AppDimens.space16),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppDimens.screenPadding),
        ) {
            Spacer(Modifier.height(AppDimens.space16))
            AppLogo(size = AppLogoSize.Small)
            Spacer(Modifier.height(AppDimens.space16))
            LanguageHeroCard(
                languages = state.languages,
                selectedCode = state.selectedCode,
                onSelect = { onIntent(LanguageSelectionIntent.LanguageSelected(it)) },
            )
            Spacer(Modifier.height(AppDimens.space16))
            Text(
                text = stringResource(R.string.language_title),
                style = MaterialTheme.typography.headlineMedium,
                color = AppTheme.colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(AppDimens.space4))
            Text(
                text = stringResource(R.string.language_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = AppTheme.colors.textSecondary,
            )
            Spacer(Modifier.height(AppDimens.space16))
            Column(
                modifier = Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(AppDimens.space12),
            ) {
                state.languages.forEach { language ->
                    AppOptionRow(
                        title = language.title,
                        subtitle = stringResource(language.subtitleRes),
                        selected = language.code == state.selectedCode,
                        onClick = { onIntent(LanguageSelectionIntent.LanguageSelected(language.code)) },
                        leading = AppOptionLeading.Code(language.badge),
                    )
                }
            }
            Spacer(Modifier.height(AppDimens.space16))
            LanguageTip()
            Spacer(Modifier.height(AppDimens.space16))
        }
    }
}

@AppPreviews
@Composable
private fun LanguageSelectionPreview() {
    AppTheme {
        LanguageSelectionScreenContent(
            state = LanguageSelectionUiState(
                languages = listOf(
                    LanguageModel("ar", "العربية"),
                    LanguageModel("fr", "Français"),
                    LanguageModel("en", "English", isDeviceLanguage = true),
                ).map { it.toUiModel() },
                selectedCode = "en",
            ),
            onIntent = {},
        )
    }
}
```

### `components/LanguageHeroCard.kt`

```kotlin
package com.example.dukkanapp.features.language.presentation.components

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.example.dukkanapp.R
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPillShape
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.theme.appShadow
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.language.presentation.model.LanguageUiModel

/**
 * Figma 01.2 "Hero": brand gradient card, "Marhba · Bienvenue", and one chip per language.
 * The chips are a quick way to pick; they do exactly what the rows below do.
 */
@Composable
internal fun LanguageHeroCard(
    languages: List<LanguageUiModel>,
    selectedCode: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(AppDimens.radiusCard)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(AppDimens.languageHero)
            .appShadow(AppTheme.shadows.button, shape)
            .clip(shape)
            .background(AppTheme.gradients.brand),
    ) {
        // Mark outline in the bottom-end corner, 20 % white: decoration only.
        Image(
            painter = painterResource(R.drawable.ic_dukkan_mark_white),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(AppDimens.space16)
                .size(AppDimens.languageWatermark)
                .alpha(0.2f),
        )
        Column(Modifier.padding(AppDimens.space20)) {
            Text(
                text = stringResource(R.string.language_hero_title),
                style = MaterialTheme.typography.headlineMedium,
                color = c.onBrand,
            )
            Text(
                text = stringResource(R.string.language_hero_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = c.onBrand,
            )
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.space8)) {
                languages.forEach { language ->
                    LanguageChip(
                        label = language.chipLabel,
                        selected = language.code == selectedCode,
                        onClick = { onSelect(language.code) },
                    )
                }
            }
        }
    }
}

/** Selected = solid white with `brand/soft-text`; others = white at 20 % with white text. */
@Composable
private fun LanguageChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    Box(
        modifier = Modifier
            .heightIn(min = AppDimens.languageChip)
            .clip(AppPillShape)
            .background(if (selected) c.card else c.card.copy(alpha = 0.2f))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = AppDimens.space12),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) c.brandSoftText else c.onBrand,
        )
    }
}

/** Figma "Tip": `surface/field` pill, globe icon in `brand`, `supporting` in `text/label`. */
@Composable
internal fun LanguageTip(modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppDimens.iconButton)
            .background(c.field, AppPillShape)
            .padding(horizontal = AppDimens.space16),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space8),
    ) {
        Icon(
            painter = painterResource(AppIcons.Globe),
            contentDescription = null,
            tint = c.brand,
            modifier = Modifier.size(AppDimens.iconMd),
        )
        Text(
            text = stringResource(R.string.language_tip_rtl),
            style = AppTheme.textStyles.supporting,
            color = c.textLabel,
        )
    }
}
```

> **Chips and rows are two views of one choice.** Both send `LanguageSelected(code)`; the state has one `selectedCode`. That's why they can never disagree.

---

## 6. Onboarding (01.3–01.5)

### Layout (393 × 852 frame, measured)

| Part | Figma | Component and tokens |
|---|---|---|
| Background | aurora 780 tall | `AppScreenBackgroundBox(AuroraTall)` |
| Skip | top-end, `bodyStrong` `textSecondary` | `AppButton(Ghost, Small)` |
| Hero | rings at y 168, centre 100 dp brand circle + 32 dp icon | `AppHeroRings` + `AppGradientIconCircle` (shopping-bag / truck / wallet) |
| Floating cards | top-start, end, bottom-start of the rings | `AppFloatingCard` ×3 (`radiusLg`, `shadows.float`) |
| Bottom card | 393 × 334, top corners 32, `card`, `shadows.float` | `OnboardingBottomCard` |
| ↳ pager | 50 × 6 at y +26 | `AppPagerIndicator` |
| ↳ title | `headlineMedium` 22/28 ExtraBold, centred | |
| ↳ body | `bodySmall` `textSecondary`, centred, 2 lines | |
| ↳ button | Next → / Get started → | `AppButton(Primary)`, gap `space24` above |
| ↳ footer | Already have an account? **Log in** | `AppPromptLink` |

| Slide | Title | Hero icon | Cards (top-start · end · bottom-start) |
|---|---|---|---|
| 01.3 | Everything you need, in one bag | `shopping-bag` | product "Pulse Max · 459.000 TND · −13 %" · 3 avatars "+12,000" · ★ "4.9 · 38k reviews / Top rated in Tunis" |
| 01.4 | Delivered in 30 minutes | `truck` | courier "Karim is on the way / Scooter · 8 min away" · "ARRIVING 12:40" · ⚡ "Live tracking" |
| 01.5 | Pay your way, save more | `wallet` | 💵 "Cash on delivery ✓" · "Coupon applied / −15% WELCOME15" · ✨ "+120 points on this order" |

The hero cards are an **illustration**: they're hidden from TalkBack (`clearAndSetSemantics { }`), and the title and body say the same thing in words. Figma uses photos for the product and avatars; until you add real images, the product is a headphones icon tile and the avatars show initials (`AppAvatar`).

### Domain: `domain/model/OnboardingPageModel.kt`

```kotlin
package com.example.dukkanapp.features.onboarding.domain.model

/** One onboarding slide. The domain only knows its id; the presentation layer owns texts and visuals. */
data class OnboardingPageModel(
    val id: String,
) {
    companion object {
        const val SHOP = "shop"
        const val DELIVERY = "delivery"
        const val PAY = "pay"
    }
}
```

In `OnboardingRepositoryImpl.getPages()` return the three ids:

```kotlin
    override fun getPages(): List<OnboardingPageModel> = listOf(
        OnboardingPageModel(id = OnboardingPageModel.SHOP),
        OnboardingPageModel(id = OnboardingPageModel.DELIVERY),
        OnboardingPageModel(id = OnboardingPageModel.PAY),
    )
```

### Presentation: `model/OnboardingPageUiModel.kt`

```kotlin
package com.example.dukkanapp.features.onboarding.presentation.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.dukkanapp.R
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.onboarding.domain.model.OnboardingPageModel

/** Which hero the slide draws (Figma 01.3, 01.4, 01.5). */
enum class OnboardingHero { Shop, Delivery, Pay }

data class OnboardingPageUiModel(
    val hero: OnboardingHero,
    @get:StringRes val titleRes: Int,
    @get:StringRes val bodyRes: Int,
    @get:DrawableRes val heroIcon: Int,
)

fun OnboardingPageModel.toUiModel(): OnboardingPageUiModel = when (id) {
    OnboardingPageModel.DELIVERY -> OnboardingPageUiModel(
        hero = OnboardingHero.Delivery,
        titleRes = R.string.onboarding_delivery_title,
        bodyRes = R.string.onboarding_delivery_body,
        heroIcon = AppIcons.Truck,
    )

    OnboardingPageModel.PAY -> OnboardingPageUiModel(
        hero = OnboardingHero.Pay,
        titleRes = R.string.onboarding_pay_title,
        bodyRes = R.string.onboarding_pay_body,
        heroIcon = AppIcons.Wallet,
    )

    else -> OnboardingPageUiModel(
        hero = OnboardingHero.Shop,
        titleRes = R.string.onboarding_shop_title,
        bodyRes = R.string.onboarding_shop_body,
        heroIcon = AppIcons.ShoppingBag,
    )
}
```

### `logic/OnboardingUiState.kt`

```kotlin
package com.example.dukkanapp.features.onboarding.presentation.logic

import com.example.dukkanapp.R
import com.example.dukkanapp.features.onboarding.presentation.model.OnboardingPageUiModel

data class OnboardingUiState(
    val pages: List<OnboardingPageUiModel> = emptyList(),
    val currentPage: Int = 0,
    val isFinishing: Boolean = false,
) {
    val isLastPage: Boolean get() = pages.isNotEmpty() && currentPage >= pages.lastIndex

    /** "Next" on slides 1–2, "Get started" on the last one (Figma 01.5). */
    val primaryActionRes: Int get() = if (isLastPage) R.string.action_get_started else R.string.action_next
}
```

### `logic/OnboardingIntent.kt`

```kotlin
package com.example.dukkanapp.features.onboarding.presentation.logic

sealed interface OnboardingIntent {
    /** The user swiped to [page]. */
    data class PageChanged(val page: Int) : OnboardingIntent

    /** "Next" on slides 1–2, "Get started" on the last slide. */
    data object PrimaryActionClicked : OnboardingIntent
    data object SkipClicked : OnboardingIntent
    data object LoginClicked : OnboardingIntent
}
```

### `logic/OnboardingViewModel.kt`

```kotlin
package com.example.dukkanapp.features.onboarding.presentation.logic

import androidx.lifecycle.viewModelScope
import com.example.dukkanapp.core.common.mvi.AppViewModel
import com.example.dukkanapp.features.onboarding.domain.usecases.GetOnboardingPagesUseCase
import com.example.dukkanapp.features.onboarding.domain.usecases.SetOnboardingCompletedUseCase
import com.example.dukkanapp.features.onboarding.presentation.model.toUiModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    getOnboardingPages: GetOnboardingPagesUseCase,
    private val setOnboardingCompleted: SetOnboardingCompletedUseCase,
) : AppViewModel<OnboardingUiState, OnboardingIntent, OnboardingEffect>(
    initialState = OnboardingUiState(pages = getOnboardingPages().map { it.toUiModel() }),
) {
    override fun onIntent(intent: OnboardingIntent) {
        when (intent) {
            is OnboardingIntent.PageChanged -> onPageChanged(intent.page)
            OnboardingIntent.PrimaryActionClicked -> onPrimaryActionClicked()
            OnboardingIntent.SkipClicked -> finish(OnboardingEffect.NavigateToAuthOptions)
            OnboardingIntent.LoginClicked -> finish(OnboardingEffect.NavigateToLogin)
        }
    }

    private fun onPageChanged(page: Int) {
        if (currentState.pages.isEmpty()) return // coerceIn(0, -1) would throw
        setState { copy(currentPage = page.coerceIn(0, pages.lastIndex)) }
    }

    private fun onPrimaryActionClicked() {
        if (currentState.isLastPage) finish(OnboardingEffect.NavigateToAuthOptions)
        else setState { copy(currentPage = currentPage + 1) }
    }

    /** Save first, navigate after: the "seen" flag is on disk before the screen leaves. */
    private fun finish(destination: OnboardingEffect) {
        if (currentState.isFinishing) return
        setState { copy(isFinishing = true) }
        viewModelScope.launch {
            setOnboardingCompleted()
            sendEffect(destination)
        }
    }
}
```

`OnboardingEffect.kt` and `screens/OnboardingScreen.kt` don't change (Skip reuses `NavigateToAuthOptions`).

### `components/OnboardingScreenContent.kt`

```kotlin
package com.example.dukkanapp.features.onboarding.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppButton
import com.example.dukkanapp.core.common.components.scaffold.AppScreenBackground
import com.example.dukkanapp.core.common.components.scaffold.AppScreenBackgroundBox
import com.example.dukkanapp.core.theme.AppButtonSize
import com.example.dukkanapp.core.theme.AppButtonVariant
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPreviews
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.features.onboarding.domain.model.OnboardingPageModel
import com.example.dukkanapp.features.onboarding.presentation.logic.OnboardingIntent
import com.example.dukkanapp.features.onboarding.presentation.logic.OnboardingUiState
import com.example.dukkanapp.features.onboarding.presentation.model.toUiModel

/**
 * Figma 01.3–01.5. The hero swipes (a pager); the white bottom card stays and only its text changes.
 * The ViewModel owns [OnboardingUiState.currentPage]; the pager follows it and reports swipes back.
 */
@Composable
fun OnboardingScreenContent(
    state: OnboardingUiState,
    onIntent: (OnboardingIntent) -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = state.currentPage) { state.pages.size }

    // ViewModel → pager: "Next" moves the pager.
    LaunchedEffect(state.currentPage) {
        if (pagerState.currentPage != state.currentPage) pagerState.animateScrollToPage(state.currentPage)
    }
    // Pager → ViewModel: a swipe updates the state once the page has settled.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { onIntent(OnboardingIntent.PageChanged(it)) }
    }

    AppScreenBackgroundBox(background = AppScreenBackground.AuroraTall) {
        Column(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = AppDimens.space8),
                contentAlignment = Alignment.CenterEnd,
            ) {
                AppButton(
                    text = stringResource(R.string.onboarding_skip),
                    onClick = { onIntent(OnboardingIntent.SkipClicked) },
                    variant = AppButtonVariant.Ghost,
                    size = AppButtonSize.Small,
                    enabled = !state.isFinishing,
                )
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { index ->
                OnboardingHeroFor(state.pages[index].hero, state.pages[index].heroIcon)
            }
            OnboardingBottomCard(
                state = state,
                onPrimaryClick = { onIntent(OnboardingIntent.PrimaryActionClicked) },
                onLoginClick = { onIntent(OnboardingIntent.LoginClicked) },
            )
        }
    }
}

@AppPreviews
@Composable
private fun OnboardingPreview() {
    AppTheme {
        OnboardingScreenContent(
            state = OnboardingUiState(
                pages = listOf(OnboardingPageModel.SHOP, OnboardingPageModel.DELIVERY, OnboardingPageModel.PAY)
                    .map { OnboardingPageModel(it).toUiModel() },
            ),
            onIntent = {},
        )
    }
}
```

> **Who owns the page?** The ViewModel. The pager only *shows* it: when "Next" changes `state.currentPage`, the first `LaunchedEffect` scrolls the pager; when the user swipes, the second one sends `PageChanged` once the page has settled. `settledPage` (not `currentPage`) avoids sending an intent for every frame of a swipe.

### `components/OnboardingBottomCard.kt`

```kotlin
package com.example.dukkanapp.features.onboarding.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppButton
import com.example.dukkanapp.core.common.components.buttons.AppPromptLink
import com.example.dukkanapp.core.common.components.display.AppPagerIndicator
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.theme.appShadow
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.onboarding.presentation.logic.OnboardingUiState

/**
 * Figma "Bottom card": white, 32 dp top corners, float shadow.
 * Pager → title (`headlineMedium`) → body (`bodySmall`) → Next / Get started → "Already have an account? Log in".
 */
@Composable
internal fun OnboardingBottomCard(
    state: OnboardingUiState,
    onPrimaryClick: () -> Unit,
    onLoginClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(topStart = AppDimens.bottomSheetCardRadius, topEnd = AppDimens.bottomSheetCardRadius)
    val page = state.pages.getOrNull(state.currentPage) ?: return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .appShadow(AppTheme.shadows.float, shape)
            .background(AppTheme.colors.card, shape)
            .navigationBarsPadding()
            .padding(start = AppDimens.screenPadding, end = AppDimens.screenPadding, top = AppDimens.space24),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppPagerIndicator(pageCount = state.pages.size, currentPage = state.currentPage)
        Spacer(Modifier.height(AppDimens.space16))
        AnimatedContent(
            targetState = page,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "onboardingText",
        ) { shown ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(shown.titleRes),
                    style = MaterialTheme.typography.headlineMedium,
                    color = AppTheme.colors.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(AppDimens.space8))
                Text(
                    text = stringResource(shown.bodyRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = AppTheme.colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(AppDimens.space24))
        AppButton(
            text = stringResource(state.primaryActionRes),
            onClick = onPrimaryClick,
            trailingIcon = painterResource(AppIcons.ArrowRight),
            isLoading = state.isFinishing,
            modifier = Modifier.fillMaxWidth(),
        )
        AppPromptLink(
            prompt = stringResource(R.string.auth_already_have_account),
            action = stringResource(R.string.action_log_in),
            onClick = onLoginClick,
            enabled = !state.isFinishing,
        )
    }
}
```

### `components/OnboardingHero.kt`

```kotlin
package com.example.dukkanapp.features.onboarding.presentation.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.card.AppFloatingCard
import com.example.dukkanapp.core.common.components.display.AppAvatar
import com.example.dukkanapp.core.common.components.display.AppAvatarSize
import com.example.dukkanapp.core.common.components.display.AppBadge
import com.example.dukkanapp.core.common.components.display.AppBadgeVariant
import com.example.dukkanapp.core.common.components.display.AppGradientIconCircle
import com.example.dukkanapp.core.common.components.display.AppHeroRings
import com.example.dukkanapp.core.common.components.display.AppIconTile
import com.example.dukkanapp.core.common.components.display.AppPriceSize
import com.example.dukkanapp.core.common.components.display.AppPriceText
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.onboarding.presentation.model.OnboardingHero

/**
 * The swiping part of a slide: rings with the brand icon in the centre, and three floating cards
 * around them (top-start, end, bottom-start). Pure illustration: hidden from TalkBack, the title
 * and body in the bottom card say the same thing in words.
 */
@Composable
internal fun OnboardingHeroFor(hero: OnboardingHero, @DrawableRes icon: Int) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            AppHeroRings { AppGradientIconCircle(icon = icon) }
            when (hero) {
                OnboardingHero.Shop -> ShopCards()
                OnboardingHero.Delivery -> DeliveryCards()
                OnboardingHero.Pay -> PayCards()
            }
        }
    }
}

// The three card slots, measured around the 264 dp rings in Figma 01.3–01.5.
// `offset` follows the layout direction, so in Arabic the cards mirror with the rest of the screen.
private fun BoxScope.topSlot(): Modifier =
    Modifier.align(Alignment.TopStart).offset(x = -AppDimens.space32, y = -AppDimens.space32)

private fun BoxScope.endSlot(): Modifier =
    Modifier.align(Alignment.CenterEnd).offset(x = AppDimens.space48, y = AppDimens.space16)

private fun BoxScope.bottomSlot(): Modifier =
    Modifier.align(Alignment.BottomStart).offset(x = -AppDimens.space32, y = AppDimens.space24)

@Composable
private fun BoxScope.ShopCards() {
    val c = AppTheme.colors
    AppFloatingCard(topSlot()) {
        AppIconTile(
            icon = AppIcons.Headphones,
            size = AppDimens.optionTile,
            iconSize = AppDimens.icon,
            radius = AppDimens.radiusMd,
            container = SolidColor(c.field),
            iconColor = c.textPrimary,
        )
        Column {
            Text(stringResource(R.string.onboarding_card_product), style = MaterialTheme.typography.labelMedium, color = c.textPrimary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppDimens.space4)) {
                AppPriceText(
                    millimes = 459_000,
                    currency = stringResource(R.string.currency_tnd),
                    size = AppPriceSize.Compact,
                    color = c.brand,
                )
                AppBadge(text = stringResource(R.string.onboarding_card_discount), variant = AppBadgeVariant.Discount)
            }
        }
    }
    AppFloatingCard(endSlot()) {
        Row(horizontalArrangement = Arrangement.spacedBy(-AppDimens.space8)) {
            listOf("A", "Y", "S").forEach { initial ->
                AppAvatar(initial = initial, size = AppAvatarSize.Small)
            }
        }
        Text(stringResource(R.string.onboarding_card_shoppers), style = AppTheme.textStyles.labelStrong, color = c.textPrimary)
    }
    AppFloatingCard(bottomSlot()) {
        CardIcon(AppIcons.StarFilled, c.gold)
        TwoLines(stringResource(R.string.onboarding_card_rating), stringResource(R.string.onboarding_card_rating_caption))
    }
}

@Composable
private fun BoxScope.DeliveryCards() {
    val c = AppTheme.colors
    AppFloatingCard(topSlot()) {
        AppAvatar(initial = "K", size = AppAvatarSize.Small)
        TwoLines(stringResource(R.string.onboarding_card_courier), stringResource(R.string.onboarding_card_courier_caption))
    }
    AppFloatingCard(endSlot()) {
        Column {
            Text(stringResource(R.string.onboarding_card_eta_label), style = AppTheme.textStyles.overline, color = c.brand)
            Text(stringResource(R.string.onboarding_card_eta_time), style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
        }
    }
    AppFloatingCard(bottomSlot()) {
        CardIcon(AppIcons.Zap, c.brand)
        Text(stringResource(R.string.onboarding_card_live), style = MaterialTheme.typography.labelMedium, color = c.textPrimary)
    }
}

@Composable
private fun BoxScope.PayCards() {
    val c = AppTheme.colors
    AppFloatingCard(topSlot()) {
        CardIcon(AppIcons.Banknote, c.success)
        Text(stringResource(R.string.onboarding_card_cash), style = MaterialTheme.typography.labelMedium, color = c.textPrimary)
        Box(
            Modifier
                .size(AppDimens.iconMd)
                .background(c.success, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(AppIcons.Check), null, tint = c.onBrand, modifier = Modifier.size(AppDimens.iconXxs))
        }
    }
    AppFloatingCard(endSlot()) {
        Column {
            Text(stringResource(R.string.onboarding_card_coupon_caption), style = AppTheme.textStyles.supporting, color = c.textSecondary)
            Text(
                text = buildAnnotatedString {
                    withStyle(MaterialTheme.typography.titleMedium.toSpanStyle().copy(color = c.deal)) {
                        append(stringResource(R.string.onboarding_card_coupon_discount))
                    }
                    append(" ")
                    withStyle(AppTheme.textStyles.overline.toSpanStyle().copy(color = c.textPrimary)) {
                        append(stringResource(R.string.onboarding_card_coupon_code))
                    }
                },
            )
        }
    }
    AppFloatingCard(bottomSlot()) {
        CardIcon(AppIcons.Sparkles, c.gold)
        Text(stringResource(R.string.onboarding_card_points), style = MaterialTheme.typography.labelMedium, color = c.textPrimary)
    }
}

@Composable
private fun CardIcon(@DrawableRes icon: Int, tint: Color) {
    Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(AppDimens.iconSm))
}

@Composable
private fun TwoLines(title: String, caption: String) {
    Column {
        Text(title, style = MaterialTheme.typography.labelMedium, color = AppTheme.colors.textPrimary)
        Text(caption, style = AppTheme.textStyles.supporting, color = AppTheme.colors.textSecondary)
    }
}
```

> **Card slots, not coordinates.** Each card is aligned to a corner of the 264 dp ring box and nudged with `space` tokens. On a narrow phone the cards stay attached to the rings instead of to fixed screen positions, and `offset` mirrors in Arabic.

---

## 7. Strings

Add to `values/strings.xml`, `values-ar/strings.xml` and `values-fr/strings.xml` (same keys in all three).

| Key | EN | AR | FR |
|---|---|---|---|
| `action_get_started` *(update)* | Get started | ابدأ | Commencer |
| `currency_tnd` | TND | د.ت | TND |
| `step_count` | %1$d/%2$d | %1$d/%2$d | %1$d/%2$d |
| `language_title` | Choose your language | اختر لغتك | Choisissez votre langue |
| `language_subtitle` | Pick your preferred language. You can change it anytime in Settings. | اختر لغتك المفضلة. يمكنك تغييرها في أي وقت من الإعدادات. | Choisissez votre langue préférée. Vous pourrez la changer à tout moment dans les Paramètres. |
| `language_hero_title` | Marhba · Bienvenue | Marhba · Bienvenue | Marhba · Bienvenue |
| `language_hero_subtitle` | Welcome to Dukkan | مرحبًا بك في دكّان | Bienvenue sur Dukkan |
| `language_tip_rtl` | Arabic switches the whole app to right-to-left. | العربية تجعل التطبيق كله من اليمين إلى اليسار. | L'arabe passe toute l'app de droite à gauche. |
| `language_phone_language` | Phone language | لغة الهاتف | Langue du téléphone |
| `language_name_arabic` | Arabic | العربية | Arabe |
| `language_name_french` | French | الفرنسية | Français |
| `language_name_english` | English | الإنجليزية | Anglais |
| `onboarding_skip` | Skip | تخطي | Passer |
| `onboarding_shop_title` | Everything you need, in one bag | كل ما تحتاجه في حقيبة واحدة | Tout ce qu'il vous faut, dans un seul sac |
| `onboarding_shop_body` | Fashion, tech, beauty and home picks from local stores and trusted brands. | أزياء وتقنية وجمال ومنزل من متاجر محلية وعلامات موثوقة. | Mode, high-tech, beauté et maison, de boutiques locales et de marques de confiance. |
| `onboarding_delivery_title` | Delivered in 30 minutes | توصيل في 30 دقيقة | Livré en 30 minutes |
| `onboarding_delivery_body` | Live tracking from the store to your door, anywhere in Grand Tunis. | تتبع مباشر من المتجر إلى بابك، في أي مكان في تونس الكبرى. | Suivi en direct du magasin à votre porte, partout dans le Grand Tunis. |
| `onboarding_pay_title` | Pay your way, save more | ادفع كما تريد ووفّر أكثر | Payez comme vous voulez, économisez plus |
| `onboarding_pay_body` | Cash on delivery or card. Coupons, flash deals and points help you spend less. | الدفع عند الاستلام أو بالبطاقة. القسائم والعروض السريعة والنقاط تساعدك على التوفير. | Paiement à la livraison ou par carte. Coupons, offres flash et points pour dépenser moins. |
| `onboarding_card_product` | Pulse Max | Pulse Max | Pulse Max |
| `onboarding_card_discount` | -13% | -13% | -13% |
| `onboarding_card_shoppers` | +12,000 | +12,000 | +12 000 |
| `onboarding_card_rating` | 4.9 · 38k reviews | 4.9 · 38 ألف تقييم | 4,9 · 38k avis |
| `onboarding_card_rating_caption` | Top rated in Tunis | الأعلى تقييمًا في تونس | Le mieux noté à Tunis |
| `onboarding_card_courier` | Karim is on the way | كريم في الطريق | Karim est en route |
| `onboarding_card_courier_caption` | Scooter · 8 min away | دراجة · على بعد 8 دقائق | Scooter · à 8 min |
| `onboarding_card_eta_label` | ARRIVING | يصل | ARRIVÉE |
| `onboarding_card_eta_time` | 12:40 | 12:40 | 12:40 |
| `onboarding_card_live` | Live tracking | تتبع مباشر | Suivi en direct |
| `onboarding_card_cash` | Cash on delivery | الدفع عند الاستلام | Paiement à la livraison |
| `onboarding_card_coupon_caption` | Coupon applied | تم تطبيق القسيمة | Coupon appliqué |
| `onboarding_card_coupon_discount` | -15% | -15% | -15% |
| `onboarding_card_coupon_code` | WELCOME15 | WELCOME15 | WELCOME15 |
| `onboarding_card_points` | +120 points on this order | +120 نقطة على هذا الطلب | +120 points sur cette commande |

**XML notes:** write an apostrophe as `\'` (`L\'arabe`), and add `formatted="false"` to strings with a `%` that is not a placeholder (`-13%`, `-15%`), otherwise lint reports "multiple substitutions".

Delete the old keys: `language_selection_title`, `language_selection_subtitle`, `language_selection_you_selected`, `language_selection_all_languages`, `language_selection_search_hint`, `onboarding_discover_*`, `onboarding_checkout_*`, `onboarding_shopping_*`.

---

## 8. Delete the old code

| Delete | Replaced by |
|---|---|
| `features/language/presentation/components/LanguageItemCard.kt` | `AppOptionRow` |
| `features/language/presentation/components/LanguageSearchField.kt` | nothing (no search) |
| `features/language/presentation/components/LanguageSelectionIndicator.kt` | `AppRadio` inside `AppOptionRow` |
| `features/onboarding/presentation/components/OnboardingIllustration.kt` | `OnboardingHero.kt` |
| `core/common/components/pager/AppHorizontalPager.kt`, `pager/AppPagerIndicator.kt` | Compose `HorizontalPager`, `display/AppPagerIndicator.kt` |
| `core/common/components/buttons/AppPrimaryButton.kt`, `AppTextButton.kt` | `AppButton` (doc 10) |
| `res/drawable/img_onboarding_discover.xml`, `…_checkout.xml`, `…_shopping.xml` | hero rings + cards |
| `res/drawable/ic_flag_ar.xml`, `ic_flag_en.xml`, `ic_flag_fr.xml` | code badges |

Then run the leak greps of doc 15 §3: no raw `dp`, no `Color(0x…)`, no old imports.

---

## Check

- [ ] The splash shows only the mark on `#F7F9FB` (dark: `#0B1220`), no circle, then goes straight to the first screen.
- [ ] First launch opens the language screen; the phone's language is pre-selected and says "Phone language". On a phone in another language (e.g. German) no row says "Phone language" and English is selected.
- [ ] Tapping a chip or a row selects the same language; Arabic flips the screen to right-to-left at once.
- [ ] Continue opens onboarding; on the next launch the language screen is skipped.
- [ ] Onboarding: swiping moves the pager dots and the bottom text; "Next" swipes the hero; the last slide says "Get started".
- [ ] Skip and Get started open Welcome; "Log in" opens Log in; back from Log in goes to Welcome, not out of the app.
- [ ] TalkBack on onboarding reads "Page 1 of 3", the title and the body, and skips the floating cards.
- [ ] Dark mode: rings are white at low alpha on the dark aurora, cards are `card` with the dark outline (doc 05).
- [ ] Arabic: cards mirror (the product card moves to the top-right), arrows on buttons point left.
