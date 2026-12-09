package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.core.usecase.UseCase
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.features.auth.domain.repository.UserRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

data class SyncSignedInUserUseCaseParams(
    val user: AuthUser,
    val newProfile: NewUserProfile? = null,
)

class SyncSignedInUserUseCase @Inject constructor(
    private val repository: UserRepository,
    private val languageRepository: LanguageRepository
) : UseCase<SyncSignedInUserUseCaseParams, Unit> {
    override suspend operator fun invoke(params: SyncSignedInUserUseCaseParams): EmptyResult {
        val languageCode = languageRepository.selectedLanguageCode.first()
        // If Firestore takes too long, give up after 5 s instead of hanging. The user waits 5 s at most.
        return withTimeoutOrNull(TIMEOUT_MS.milliseconds) {
            repository.createOrSyncProfile(
                user = params.user,
                newProfile = params.newProfile,
                languageCode = languageCode
            )
        } ?: AppResult.Failure(AppFailure.Network.ServiceUnavailable)
    }

    companion object {
        const val TIMEOUT_MS = 5_000L
    }
}