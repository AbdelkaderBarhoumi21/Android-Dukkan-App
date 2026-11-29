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
