package com.example.dukkanapp.features.auth.data.mapper

import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.testutil.fakeFirebaseUser
import com.example.dukkanapp.testutil.fakeUserInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthUserMapperTest {
    @Test
    fun `copies the fields and drops the firebase provider entry`() {
        val firebaseUser = fakeFirebaseUser()
        val result = firebaseUser.toAuthUser()
        val expected = AuthUser(
            uid = "uid-1",
            email = "amira@example.com",
            displayName = "Amira Ben Salah",
            photoUrl = null,
            isEmailVerified = false,
            providerIds = listOf("password"),
        )
        assertEquals(
            expected, result
        )
    }

    @Test
    fun `falls backs to the provider email when the top level email is missing `() {
        val firebaseUser = fakeFirebaseUser(
            email = null,
            providerData = listOf(
                fakeUserInfo(
                    "firebase",
                ), fakeUserInfo("facebook.com", "ab@gmail.com")
            )
        )
        assertEquals("ab@gmail.com", firebaseUser.toAuthUser().email)

    }

    @Test
    fun `a blank display name becomes null`() {
        assertNull(fakeFirebaseUser(displayName = "   ").toAuthUser().displayName)
    }

    @Test
    fun `a provider listed twice appears once`() {
        val firebaseUser = fakeFirebaseUser(
            providerData = listOf(
                fakeUserInfo("firebase"),
                fakeUserInfo("google.com"),
                fakeUserInfo("google.com")
            ),
        )
        assertEquals(listOf("google.com"), firebaseUser.toAuthUser().providerIds)
    }
}