package com.example.dukkanapp.features.auth.data.datasources.remote

import com.example.dukkanapp.core.error.guard.guardException
import com.example.dukkanapp.core.firebase.FirestorePaths
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/** The only class that reads or writes users/{uid}. */
class UserRemoteDataSource @Inject constructor(
    private val firestore: FirebaseFirestore
) {
    /**
     * Creates the document when it's missing, otherwise updates [syncFields] only.
     * In a transaction, so two devices signing in at once can't both "create".
     */
    suspend fun createOrUpdate(
        uid: String,
        newDocument: Map<String, Any?>,
        syncFields: Map<String, Any?>,
    ) {
        guardException {
            val ref = userDocument(uid)
            firestore.runTransaction { transaction ->
                val exists = transaction.get(ref).exists()
                if (exists) transaction.update(ref, syncFields) else transaction.set(
                    ref,
                    newDocument
                )
                null
            }.await()
        }
    }

    private fun userDocument(uid: String): DocumentReference =
        firestore.collection(FirestorePaths.USERS).document(uid)
}