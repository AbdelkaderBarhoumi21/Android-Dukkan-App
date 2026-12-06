package com.example.dukkanapp.core.error

import com.example.dukkanapp.core.error.mapper.AppFirebaseExceptionMapper
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AppFirebaseExceptionMapperTest {

    @Test
    fun `no internet becomes NoConnection and keeps the original as cause`() {
        // arrange
        val original = FirebaseNetworkException("offline")
        // act
        val result = AppFirebaseExceptionMapper.map(original)
        // assert
        assertTrue(result is AppException.Network.NoConnection)
        assertSame(original, result.cause)
    }

    @Test
    fun `too many requests becomes TooManyRequests`() {
        val result = AppFirebaseExceptionMapper.map(FirebaseTooManyRequestsException("slow down"))

        assertTrue(result is AppException.Network.TooManyRequests)
    }

    @Test
    fun `email already in use is matched by its error code`() {
        val error = FirebaseAuthUserCollisionException("ERROR_EMAIL_ALREADY_IN_USE", "taken")

        assertTrue(AppFirebaseExceptionMapper.map(error) is AppException.Auth.EmailAlreadyInUse)
    }

    @Test
    fun `invalid credential is matched by its error code`() {
        val error = FirebaseAuthInvalidCredentialsException("ERROR_INVALID_CREDENTIAL", "bad")

        assertTrue(AppFirebaseExceptionMapper.map(error) is AppException.Auth.InvalidCredential)
    }

    @Test
    fun `weak password is matched by its class`() {
        val error = FirebaseAuthWeakPasswordException("ERROR_WEAK_PASSWORD", "weak", "too short")

        assertTrue(AppFirebaseExceptionMapper.map(error) is AppException.Auth.WeakPassword)
    }

    @Test
    fun `password policy error becomes PasswordRequirementsNotMet`() {
        val error = FirebaseAuthInvalidCredentialsException(
            "ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS",
            "policy",
        )

        assertTrue(AppFirebaseExceptionMapper.map(error) is AppException.Auth.PasswordRequirementsNotMet)
    }

    @Test
    fun `missing email becomes InvalidEmail`() {
        val error = FirebaseAuthException("ERROR_MISSING_EMAIL", "no email")

        assertTrue(AppFirebaseExceptionMapper.map(error) is AppException.Auth.InvalidEmail)
    }

    @Test
    fun `an unknown auth code becomes Unexpected`() {
        val error = FirebaseAuthException("ERROR_SOMETHING_NEW", "new code")

        assertTrue(AppFirebaseExceptionMapper.map(error) is AppException.Unexpected)
    }

    @Test
    fun `an AppException passes through unchanged`() {
        val error = AppException.Auth.NoCurrentUser()

        assertSame(error, AppFirebaseExceptionMapper.map(error))
    }

    @Test
    fun `any other exception becomes Unexpected`() {
        val result = AppFirebaseExceptionMapper.map(IllegalStateException("bug"))

        assertTrue(result is AppException.Unexpected)
    }
}