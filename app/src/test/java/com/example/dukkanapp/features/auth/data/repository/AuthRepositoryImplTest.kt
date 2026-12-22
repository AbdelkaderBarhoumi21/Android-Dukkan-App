package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.getOrNull
import com.example.dukkanapp.core.error.mapper.DefaultFailureMapper
import com.example.dukkanapp.features.auth.data.datasources.remote.AuthRemoteDataSource
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.example.dukkanapp.testutil.FakeErrorReporter
import com.example.dukkanapp.testutil.fakeFirebaseUser
import com.google.firebase.auth.AdditionalUserInfo
import com.google.firebase.auth.AuthResult
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertNull
import junit.framework.TestCase.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AuthRepositoryImplTest {
    private val remote = mockk<AuthRemoteDataSource>()
    private val reporter = FakeErrorReporter()
    private val repository = AuthRepositoryImpl(remote, DefaultFailureMapper(reporter))
    private val firebaseUser = fakeFirebaseUser()

    private fun socialResult(isNewUser: Boolean?): AuthResult {
        val result = mockk<AuthResult>()
        every { result.user } returns firebaseUser
        if (isNewUser == null) {
            every {
                result.additionalUserInfo
            } returns null
        } else {
            val info = mockk<AdditionalUserInfo>()
            every { info.isNewUser } returns isNewUser
            every {
                result.additionalUserInfo
            } returns info
        }
        return result
    }

    @Test
    fun `currentUser is null when signed out`() {
        every {
            remote.currentUser
        } returns null
        assertNull(repository.currentUser)
    }

    @Test
    fun `currentUser maps the cached Firebase user`() {
        every {
            remote.currentUser
        } returns firebaseUser

        assertEquals(
            "uid-", repository.currentUser?.uid
        )
    }

    @Test
    fun `signUpWithEmail creates the account and saves the name`() = runTest {
        coEvery {
            remote.createUser(any(), any())
        } returns firebaseUser

        coEvery {
            remote.updateDisplayName(any(), any())
        } just Runs

        val result = repository.signUpWithEmail("ab@gmail.com", "secret123", "abdelkader barhoumi")

        assertEquals(
            "uid-1", result.getOrNull()?.uid
        )
        coVerify {
            remote.updateDisplayName(firebaseUser, "abdelkader barhoumi")

        }
    }

    @Test
    fun `signUpWithEmail succeeds even when the name could not be saved`() = runTest {
        coEvery { remote.createUser(any(), any()) } returns firebaseUser
        coEvery {
            remote.updateDisplayName(
                any(),
                any()
            )
        } throws AppException.Network.NoConnection()

        val result = repository.signUpWithEmail("amira@example.com", "secret123", "Amira Ben Salah")

        assertTrue(result is AppResult.Success)
    }

    @Test
    fun `signUpWithEmail returns EmailAlreadyInUse`() = runTest {
        coEvery { remote.createUser(any(), any()) } throws AppException.Auth.EmailAlreadyInUse()

        val result = repository.signUpWithEmail("amira@example.com", "secret123", "Amira Ben Salah")

        assertEquals(AppResult.Failure(AppFailure.Auth.EmailAlreadyInUse), result)
    }

    @Test
    fun `signInWithEmail hides whether the email exists`() = runTest {
        coEvery { remote.signInWithEmail(any(), any()) } throws AppException.Auth.UserNotFound()

        val result = repository.signInWithEmail("nobody@example.com", "secret123")

        assertEquals(AppResult.Failure(AppFailure.Auth.InvalidCredentials), result)
    }

    @Test
    fun `signInWithSocial tells when the account is new`() = runTest {
        coEvery { remote.signInWithCredential(any()) } returns socialResult(isNewUser = true)

        val result = repository.signInWithSocial(SocialCredential.Google("id-token"))

        assertEquals(true, result.getOrNull()?.isNewUser)
        assertEquals("uid-1", result.getOrNull()?.user?.uid)
    }

    @Test
    fun `signInWithSocial treats missing info as an existing account`() = runTest {
        coEvery { remote.signInWithCredential(any()) } returns socialResult(isNewUser = null)

        val result = repository.signInWithSocial(SocialCredential.Google("id-token"))

        assertEquals(false, result.getOrNull()?.isNewUser)
    }

    @Test
    fun `sendEmailVerification offline returns NoConnection`() = runTest {
        coEvery { remote.sendEmailVerification(any()) } throws AppException.Network.NoConnection()

        val result = repository.sendEmailVerification("fr")

        assertEquals(AppResult.Failure(AppFailure.Network.NoConnection), result)
    }

    @Test
    fun `reloadCurrentUser returns the fresh user`() = runTest {
        coEvery { remote.reloadCurrentUser() } returns fakeFirebaseUser(isEmailVerified = true)

        val result = repository.reloadCurrentUser()

        assertEquals(true, result.getOrNull()?.isEmailVerified)
    }

    @Test
    fun `sendPasswordResetEmail succeeds`() = runTest {
        coEvery { remote.sendPasswordResetEmail(any(), any()) } just Runs

        assertEquals(
            AppResult.Success(Unit),
            repository.sendPasswordResetEmail("amira@example.com", "fr")
        )
    }

    @Test
    fun `an unexpected bug becomes Unknown and is reported`() = runTest {
        val bug = IllegalStateException("bug")
        coEvery { remote.signInWithEmail(any(), any()) } throws bug

        val result = repository.signInWithEmail("amira@example.com", "secret123")

        assertEquals(AppResult.Failure(AppFailure.Unknown), result)
        assertEquals(listOf<Throwable>(bug), reporter.reported)
    }

    @Test
    fun `signOut delegates to the data source`() {
        every { remote.signOut() } just Runs

        repository.signOut()

        verify(exactly = 1) { remote.signOut() }
    }

}