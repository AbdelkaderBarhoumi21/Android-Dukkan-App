package com.example.dukkanapp.core.common.components.feedback

import android.content.Context
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.core.common.text.asString

/**
 * What a ViewModel sends to show a toast. It holds [AppUiText], not strings, so the ViewModel
 * never needs a Context; the screen turns it into [AppToastData] with [toToastData].
 */
data class AppToastMessage(
    val title: AppUiText,
    val type: AppToastType,
    val subtitle: AppUiText? = null,
)

fun AppToastMessage.toToastData(context: Context): AppToastData = AppToastData(
    title = title.asString(context),
    type = type,
    subtitle = subtitle?.asString(context),
)

/** Shortcut for `toastState.show(message.toToastData(context))`. */
fun AppToastState.show(message: AppToastMessage, context: Context) = show(message.toToastData(context))

/** Any failure from a repository becomes an Error toast with its user-facing message. */
fun AppFailure.toToastMessage(): AppToastMessage = AppToastMessage(title = toUiText(), type = AppToastType.Error)
