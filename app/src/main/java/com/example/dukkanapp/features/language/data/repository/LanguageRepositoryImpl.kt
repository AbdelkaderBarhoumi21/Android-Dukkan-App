package com.example.dukkanapp.features.language.data.repository

import com.example.dukkanapp.features.language.data.datasource.LanguagePreferenceLocalDataSource
import com.example.dukkanapp.features.language.data.datasource.PlatformLocaleDataSource
import com.example.dukkanapp.features.language.domain.model.LanguageModel
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class LanguageRepositoryImpl @Inject constructor(
    private val localDataStore: LanguagePreferenceLocalDataSource,
    private val platformLocaleDataSource: PlatformLocaleDataSource,
) : LanguageRepository {

    /** Figma 01.2 order: العربية, Français, English. */
    override fun getSupportedLanguages(): List<LanguageModel> {
        val deviceCode = platformLocaleDataSource.deviceLanguageCode()
        return SUPPORTED.map { (code, name) ->
            LanguageModel(code = code, displayName = name, isDeviceLanguage = code == deviceCode)
        }
    }

    override val selectedLanguageCode: Flow<String> =
        localDataStore.savedLanguageCode.map { saved ->
            saved ?: platformLocaleDataSource.currentLocaleTag() ?: defaultCode()
        }

    override suspend fun selectLanguage(code: String) {
        localDataStore.saveLanguageCode(code = code)
        platformLocaleDataSource.setAppLocal(code)
    }

    override suspend fun hasSelectedLanguage(): Boolean =
        localDataStore.savedLanguageCode.first() != null

    /** The phone's language when we support it, English otherwise. */
    private fun defaultCode(): String =
        platformLocaleDataSource.deviceLanguageCode().takeIf { code -> SUPPORTED.any { it.first == code } }
            ?: FALLBACK_CODE

    private companion object {
        const val FALLBACK_CODE = "en"
        val SUPPORTED = listOf(
            "ar" to "العربية",
            "fr" to "Français",
            "en" to "English",
        )
    }
}
