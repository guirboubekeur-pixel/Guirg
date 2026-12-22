package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class BoreholeRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول بحساب Google للوصول إلى سجل المناقب.")

    private fun userCollection(uid: String) =
        db.collection("users").document(uid).collection("boreholes")

    fun observeBoreholes(uid: String): Flow<List<BoreholeRecord>> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$uid/boreholes"
        emitAll(
            userCollection(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BoreholeRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addBorehole(record: BoreholeRecord): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/boreholes"
        return try {
            val uid = requireUserId()
            val docRef = userCollection(uid).document()
            docPath = docRef.path
            docRef.set(record.toCreateMap(uid)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addBoreholesBatch(records: List<BoreholeRecord>): Result<Int> {
        if (records.isEmpty()) return Result.success(0)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/boreholes"
        return try {
            val uid = requireUserId()
            val col = userCollection(uid)
            path = col.path
            val batch = db.batch()
            records.forEach { record ->
                val docRef = col.document()
                batch.set(docRef, record.toCreateMap(uid))
            }
            batch.commit().await()
            Result.success(records.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBorehole(record: BoreholeRecord): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/boreholes/${record.id}"
        return try {
            val uid = requireUserId()
            require(record.id.isNotBlank()) { "Borehole ID must not be blank for update" }
            val docRef = userCollection(uid).document(record.id)
            docPath = docRef.path
            docRef.update(record.toUpdateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBorehole(boreholeId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/boreholes/$boreholeId"
        return try {
            val uid = requireUserId()
            require(boreholeId.isNotBlank()) { "Borehole ID must not be blank for delete" }
            val docRef = userCollection(uid).document(boreholeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
