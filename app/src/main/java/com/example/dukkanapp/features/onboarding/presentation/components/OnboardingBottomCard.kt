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
