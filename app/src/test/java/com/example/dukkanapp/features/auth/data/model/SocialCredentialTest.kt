package com.example.dukkanapp.features.auth.data.model

import com.example.dukkanapp.features.auth.domain.model.AuthProvider
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SocialCredentialTest {
    @Test
    fun `a google credential hides its token in logs`() {
        val credential = SocialCredential.Google(idToken = "secret-google-token")

        assertFalse(credential.toString().contains("secret-google-token"))
        assertEquals(AuthProvider.GOOGLE, credential.providerId)
    }

    @Test
    fun `a facebook credential hides its token in logs`() {
        val credential = SocialCredential.Facebook("secret-facebook-token")
        assertFalse(credential.toString().contains("secret-facebook-token"))
        assertEquals(AuthProvider.FACEBOOK, credential.providerId)
    }
}