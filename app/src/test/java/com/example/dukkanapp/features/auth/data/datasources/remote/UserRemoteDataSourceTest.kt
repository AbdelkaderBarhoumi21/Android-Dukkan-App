package com.example.dukkanapp.features.auth.data.datasources.remote

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.firebase.FirestorePaths
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Transaction
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UserRemoteDataSourceTest {
    private val firestore = mockk<FirebaseFirestore>()
    private val collection = mockk<CollectionReference>()
    private val ref = mockk<DocumentReference>()
    private val transaction = mockk<Transaction>()
    private val snapshot = mockk<DocumentSnapshot>()
    private val dataSource = UserRemoteDataSource(firestore)

    private val newDocument =
        mapOf<String, Any?>("email" to "amira@example.com", "firstName" to "Amira")
    private val syncFields = mapOf<String, Any?>("email" to "amira@example.com")

    @Before
    fun setUp() {
        every {
            firestore.collection(FirestorePaths.USERS)
        } returns collection
        every {
            collection.document("uid-1")
        } returns ref

        every {
            transaction.get(ref)
        } returns snapshot
        every {
            transaction.set(ref, any())
        } returns transaction
        every {
            transaction.update(ref, any<Map<String, Any?>>())
        } returns transaction
        // Run the transaction body at once with our fake Transaction, like the server's first try.
        every { firestore.runTransaction(any<Transaction.Function<Any?>>()) } answers {
            Tasks.forResult(firstArg<Transaction.Function<Any?>>().apply(transaction))
        }
    }


    @Test
    fun `creates the document when it does not exist`() = runTest {
        every { snapshot.exists() } returns false

        dataSource.createOrUpdate("uid-1", newDocument, syncFields)

        verify(exactly = 1) { transaction.set(ref, newDocument) }
        verify(exactly = 0) { transaction.update(ref, any<Map<String, Any>>()) }
    }

    @Test
    fun `updates only the sync fields when it exists`() = runTest {
        every { snapshot.exists() } returns true

        dataSource.createOrUpdate("uid-1", newDocument, syncFields)

        verify(exactly = 1) { transaction.update(ref, syncFields) }
        verify(exactly = 0) { transaction.set(ref, any()) }
    }

    @Test
    fun `turns a rules rejection into PermissionDenied`() = runTest {
        every { firestore.runTransaction(any<Transaction.Function<Any?>>()) } returns
                Tasks.forException(
                    FirebaseFirestoreException(
                        "denied",
                        FirebaseFirestoreException.Code.PERMISSION_DENIED
                    ),
                )

        val thrown = runCatching {
            dataSource.createOrUpdate(
                "uid-1",
                newDocument,
                syncFields
            )
        }.exceptionOrNull()

        assertTrue(thrown is AppException.Firestore.PermissionDenied)
    }
}