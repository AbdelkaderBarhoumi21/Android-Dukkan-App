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
