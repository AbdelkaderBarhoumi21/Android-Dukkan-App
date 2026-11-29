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
