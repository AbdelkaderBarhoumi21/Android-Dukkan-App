package com.example.dukkanapp.features.language.data.datasource

import android.content.res.Resources
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import javax.inject.Inject

class PlatformLocaleDataSource @Inject constructor() {
    fun setAppLocal(languageCode: String) {
        val localList = LocaleListCompat.forLanguageTags(languageCode)
        AppCompatDelegate.setApplicationLocales(localList)
    }

    fun currentLocaleTag(): String? =
        AppCompatDelegate.getApplicationLocales().toLanguageTags().takeIf { it.isNotBlank() }

    /**
     * The phone's own language (Settings → System → Languages), e.g. "fr".
     * Read from the system resources, so changing the app's language doesn't change it.
     */
    fun deviceLanguageCode(): String = Resources.getSystem().configuration.locales[0].language
}
