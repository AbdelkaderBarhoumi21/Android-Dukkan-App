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
