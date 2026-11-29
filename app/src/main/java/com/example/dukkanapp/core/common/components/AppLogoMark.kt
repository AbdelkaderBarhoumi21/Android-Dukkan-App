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
