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
