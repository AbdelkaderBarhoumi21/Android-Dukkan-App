package com.example.dukkanapp.features.auth.data.datasources.remote

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.error.guard.guardException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/**
 * Thin wrapper over FirebaseAuth: one Firebase call per method, no business rules.
 * Every method returns a value or throws [AppException] (never a Firebase exception).
 */
class AuthRemoteDataSource @Inject constructor(
    private val auth: FirebaseAuth,
) {
    /** Read from Firebase's disk cache. No network, never throws. */
    val currentUser: FirebaseUser?
        get() = auth.currentUser

    suspend fun createUser(email: String, password: String): FirebaseUser = guardException {
        auth.createUserWithEmailAndPassword(email, password).await().user
            ?: throw AppException.Auth.NoCurrentUser()
    }

    suspend fun updateDisplayName(user: FirebaseUser, displayName: String) {
        guardException {
            user.updateProfile(userProfileChangeRequest { this.displayName = displayName }).await()
        }
    }

    suspend fun signInWithEmail(email: String, password: String): FirebaseUser = guardException {
        auth.signInWithEmailAndPassword(email, password).await().user
            ?: throw AppException.Auth.NoCurrentUser()
    }

    /** Google, Facebook (and any future provider). Returns the full result for isNewUser. */
    suspend fun signInWithCredential(credential: AuthCredential): AuthResult = guardException {
        auth.signInWithCredential(credential).await()
    }

    suspend fun sendEmailVerification(languageCode: String) {
        guardException {
            val user = requireUser()
            auth.setLanguageCode(languageCode)
            user.sendEmailVerification().await()
        }
    }

    /** Asks the server for the latest user (isEmailVerified, disabled, deleted…). */
    suspend fun reloadCurrentUser(): FirebaseUser = guardException {
        requireUser().reload().await()
        requireUser()
    }

    suspend fun sendPasswordResetEmail(email: String, languageCode: String) {
        guardException {
            auth.setLanguageCode(languageCode)
            auth.sendPasswordResetEmail(email).await()
        }
    }

    fun signOut() = auth.signOut()

    private fun requireUser(): FirebaseUser =
        auth.currentUser ?: throw AppException.Auth.NoCurrentUser()
}