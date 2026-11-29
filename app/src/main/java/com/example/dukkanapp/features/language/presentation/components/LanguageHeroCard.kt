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
