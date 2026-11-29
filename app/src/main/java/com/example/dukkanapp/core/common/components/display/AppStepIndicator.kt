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
