package com.example.dukkanapp.testutil

import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserInfo
import io.mockk.every
import io.mockk.mockk

/** One entry of FirebaseUser.providerData. */
fun fakeUserInfo(providerId: String, email: String? = null): UserInfo {
    val info = mockk<UserInfo>()
    every { info.providerId } returns providerId
    every { info.email } returns email
    return info
}

/** A FirebaseUser as Firebase returns it: providerData starts with the "firebase" entry. */
fun fakeFirebaseUser(
    uid: String = "uid-1",
    email: String? = "amira@example.com",
    displayName: String? = "Amira Ben Salah",
    isEmailVerified: Boolean = false,
    providerData: List<UserInfo> = listOf(
        fakeUserInfo("firebase"),
        fakeUserInfo("password", email)
    ),
): FirebaseUser {
    val user = mockk<FirebaseUser>()
    every { user.uid } returns uid
    every { user.email } returns email
    every { user.displayName } returns displayName
    every { user.photoUrl } returns null
    every { user.isEmailVerified } returns isEmailVerified
    every { user.providerData } returns providerData
    return user
}