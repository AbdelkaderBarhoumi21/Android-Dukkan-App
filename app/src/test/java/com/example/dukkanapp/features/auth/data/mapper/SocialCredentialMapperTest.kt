package com.example.dukkanapp.features.auth.data.mapper

import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.google.firebase.auth.FacebookAuthProvider
import com.google.firebase.auth.GoogleAuthProvider
import org.junit.Assert.assertEquals
import org.junit.Test

class SocialCredentialMapperTest {
    @Test
    fun `a Google token becomes a Google credential`() {
        val credential = SocialCredential.Google("id-token").toFirebaseCredential()

        assertEquals(GoogleAuthProvider.PROVIDER_ID, credential.provider)
    }

    @Test
    fun `a Facebook access token becomes a Facebook credential`() {
        val credential = SocialCredential.Facebook("access-token").toFirebaseCredential()

        assertEquals(FacebookAuthProvider.PROVIDER_ID, credential.provider)
    }
}