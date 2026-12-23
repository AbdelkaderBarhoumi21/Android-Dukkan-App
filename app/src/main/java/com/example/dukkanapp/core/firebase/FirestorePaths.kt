package com.example.dukkanapp.core.firebase

/**
 * Firestore collection names. A typo in a path string creates a NEW collection silently,
 * so every path is written exactly once, here. Must match firestore.rules (doc 05).
 */
object FirestorePaths {
    const val USERS = "users"

    /** Subcollection of users/{uid}: one document per app install (later, see "Later"). */
    const val DEVICES = "devices"
}