package com.example.dukkanapp.features.auth.data.mapper

import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FacebookAuthProvider
import com.google.firebase.auth.GoogleAuthProvider

/** Each provider knows how to become a Firebase credential. Adding Apple = one branch here. */
fun SocialCredential.toFirebaseCredential(): AuthCredential = when (this) {
    is SocialCredential.Google -> GoogleAuthProvider.getCredential(idToken, null)
    is SocialCredential.Facebook -> FacebookAuthProvider.getCredential(accessToken)
}