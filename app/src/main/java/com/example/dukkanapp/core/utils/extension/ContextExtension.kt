package com.example.dukkanapp.core.utils.extension

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent

/**
 * Opens the user's mail app on its inbox (not a "compose" screen).
 * Returns false when the device has no mail app, so the caller can say so instead of crashing.
 */
fun Context.openEmailApp(): Boolean {
    val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
