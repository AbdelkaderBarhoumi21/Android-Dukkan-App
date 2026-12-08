package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.features.auth.domain.repository.UserRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

class SyncSignedInUserUseCase @Inject constructor(
    private val repository: UserRepository,
    private val languageRepository: LanguageRepository
) {
    suspend operator fun invoke(user: AuthUser, newProfile: NewUserProfile? = null) {
        val languageCode = languageRepository.selectedLanguageCode.first()
        // If Firestore takes too long, it stops after 5 s and returns null instead of crashing. The user waits 5 s at most.
        withTimeoutOrNull(TIMEOUT_MS.milliseconds) {
            repository.createOrSyncProfile(
                user = user,
                newProfile = newProfile,
                languageCode = languageCode
            )
        }
    }

    companion object {
        const val TIMEOUT_MS = 5_000L
    }
}