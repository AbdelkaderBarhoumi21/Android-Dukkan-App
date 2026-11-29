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
