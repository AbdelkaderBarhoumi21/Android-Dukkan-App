package com.example.dukkanapp.features.auth.data.datasources

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.features.auth.data.datasources.remote.AuthRemoteDataSource
import com.example.dukkanapp.testutil.fakeFirebaseUser
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthRemoteDataSourceTest {
    private val auth = mockk<FirebaseAuth>()
    private val user = fakeFirebaseUser()
    private val dataSource = AuthRemoteDataSource(auth)

    private fun authResultWith(user: FirebaseUser?): AuthResult {
        val result = mockk<AuthResult>()
        every { result.user } returns user
        return result
    }

    @Test
    fun `createUser returns the new Firebase user`() = runTest {
        every { auth.createUserWithEmailAndPassword("amira@example.com", "secret123") } returns
                Tasks.forResult(authResultWith(user))

        val result = dataSource.createUser("amira@example.com", "secret123")

        assertSame(user, result)
    }

    @Test
    fun `createUser turns email already in use into an AppException`() = runTest {
        every { auth.createUserWithEmailAndPassword(any(), any()) } returns
                Tasks.forException<AuthResult>(
                    FirebaseAuthUserCollisionException(
                        "ERROR_EMAIL_ALREADY_IN_USE",
                        "taken"
                    )
                )

        val thrown = runCatching {
            dataSource.createUser(
                "amira@example.com",
                "secret123"
            )
        }.exceptionOrNull()

        assertTrue(thrown is AppException.Auth.EmailAlreadyInUse)
    }

    @Test
    fun `createUser fails cleanly when Firebase returns no user`() = runTest {
        every { auth.createUserWithEmailAndPassword(any(), any()) } returns Tasks.forResult(
            authResultWith(null)
        )

        val thrown = runCatching {
            dataSource.createUser(
                "amira@example.com",
                "secret123"
            )
        }.exceptionOrNull()

        assertTrue(thrown is AppException.Auth.NoCurrentUser)
    }

    @Test
    fun `SigInWithEmail turns a wrong password into an AppException`() = runTest {
        every {
            auth.signInWithEmailAndPassword(any(), any())
        } returns Tasks.forException<AuthResult>(
            FirebaseAuthInvalidCredentialsException(
                "ERROR_INVALID_CREDENTIAL",
                "bad"
            )
        )

        val thrown =
            runCatching { dataSource.signInWithEmail("ab@gmail.com", "wrong") }.exceptionOrNull()
        assertTrue(thrown is AppException.Auth.InvalidCredential)
    }

    @Test
    fun `updateDisplayName sends the new name`() = runTest {
        val request = slot<UserProfileChangeRequest>()
        every {
            user.updateProfile(capture(request))
        } returns Tasks.forResult<Void>(null)

        dataSource.updateDisplayName(user, "Abdelkader Barhoumi")
        assertEquals("Abdelkader Barhoumi", request.captured.displayName)
    }

    @Test
    fun `sendEmailVerification should sets the email language before sending`() = runTest {
        every {
            auth.currentUser
        } returns user
        every {
            auth.setLanguageCode(any())
        } just Runs
        every {
            user.sendEmailVerification()
        } returns Tasks.forResult<Void>(null)

        dataSource.sendEmailVerification("fr")
        verifyOrder {
            auth.setLanguageCode("fr")
            user.sendEmailVerification()
        }
    }

    @Test
    fun `sendEmailVerification fails with NoCurrentUser when signed out`() = runTest {
        every {
            auth.currentUser
        } returns null

        val thrown = runCatching {
            dataSource.sendEmailVerification("fr")
        }.exceptionOrNull()

        assertTrue(thrown is AppException.Auth.NoCurrentUser)
    }

    @Test
    fun `reloadCurrentUser asks the server then returns the fresh user`() = runTest {
        every {
            auth.currentUser
        } returns user
        every {
            user.reload()
        } returns Tasks.forResult<Void>(null)
        val result = dataSource.reloadCurrentUser()
        verify(exactly = 1) {
            user.reload()
        }
        assertSame(
            user, result
        )
    }

    @Test
    fun `sendPasswordResetEmail sets the language then sends`() = runTest {
        every {
            auth.setLanguageCode(any())
        } just Runs

        every {
            auth.sendPasswordResetEmail("ab@gmail.com")
        } returns Tasks.forResult<Void>(null)

        dataSource.sendPasswordResetEmail("ab@gmail.com", "fr")
        verifyOrder {
            auth.setLanguageCode("fr")
            auth.sendPasswordResetEmail("ab@gmail.com")
        }
    }

    @Test
    fun `signOut is local and delegates to firebaseAuth`() {
        every {
            auth.signOut()
        } just Runs
        dataSource.signOut()
        verify(exactly = 1) {
            auth.signOut()
        }
    }
}