package com.example.dukkanapp.features.auth.data.model

import com.example.dukkanapp.features.auth.domain.model.AuthProvider
import com.example.dukkanapp.testutil.testAuthUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthUserTest {

    @Test
    fun `an unverified email account needs verification`() {
        val user =
            testAuthUser(isEmailVerified = false, providerIds = listOf(AuthProvider.PASSWORD))

        assertTrue(user.needsEmailVerification)
    }

    @Test
    fun `a verified email account does not need verification`() {
        val user = testAuthUser(isEmailVerified = true, providerIds = listOf(AuthProvider.PASSWORD))

        assertFalse(user.needsEmailVerification)
    }

    @Test
    fun `a Google account never needs verification`() {
        val user = testAuthUser(isEmailVerified = false, providerIds = listOf(AuthProvider.GOOGLE))

        assertFalse(user.needsEmailVerification)
    }

    @Test
    fun `an email account linked to Google does not need verification`() {
        val user = testAuthUser(
            isEmailVerified = false,
            providerIds = listOf(AuthProvider.PASSWORD, AuthProvider.GOOGLE),
        )

        assertFalse(user.needsEmailVerification)
    }

    @Test
    fun `firstName is the first word of the display name`() {
        assertEquals("Amira", testAuthUser(displayName = "Amira Ben Salah").firstName)
    }

    @Test
    fun `firstName is empty without a display name`() {
        assertEquals("", testAuthUser(displayName = null).firstName)
    }

    @Test
    fun `firstName ignores surrounding spaces`() {
        assertEquals("Amira", testAuthUser(displayName = "  Amira  ").firstName)
    }
}