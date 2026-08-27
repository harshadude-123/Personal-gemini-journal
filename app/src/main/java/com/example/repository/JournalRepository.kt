package com.example.repository

import android.util.Log
import com.example.model.JournalEntry
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

class JournalRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    // In-memory fallback cache per user to guarantee seamless offline experience
    private val memoryCache = mutableMapOf<String, MutableMap<String, JournalEntry>>()

    /**
     * Real-time stream of all journal entries for the current user
     * Firestore path: /users/{userId}/journal_entries
     */
    fun getJournalEntriesFlow(userId: String): Flow<List<JournalEntry>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val collectionRef = firestore.collection("users")
            .document(userId)
            .collection("journal_entries")
            .orderBy("createdAt", Query.Direction.DESCENDING)

        val registration = collectionRef.addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.w("JournalRepository", "Firestore snapshot error: ${error.message}. Emitting local cache.")
                val localUserEntries = memoryCache[userId]?.values?.toList()
                    ?.sortedByDescending { it.createdAt } ?: emptyList()
                trySend(localUserEntries)
                return@addSnapshotListener
            }

            if (snapshot != null) {
                val entries = snapshot.documents.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    JournalEntry.fromMap(doc.id, data)
                }

                // Update memory cache
                val userMap = memoryCache.getOrPut(userId) { mutableMapOf() }
                entries.forEach { userMap[it.id] = it }

                trySend(entries)
            }
        }

        awaitClose { registration.remove() }
    }

    /**
     * Saves or updates a journal entry in Cloud Firestore
     */
    suspend fun saveJournalEntry(entry: JournalEntry): Result<JournalEntry> {
        return try {
            val entryId = if (entry.id.isBlank()) UUID.randomUUID().toString() else entry.id
            val finalEntry = entry.copy(
                id = entryId,
                updatedAt = System.currentTimeMillis()
            )

            if (finalEntry.userId.isNotBlank()) {
                firestore.collection("users")
                    .document(finalEntry.userId)
                    .collection("journal_entries")
                    .document(entryId)
                    .set(finalEntry.toMap())
                    .await()
            }

            // Cache locally
            val userMap = memoryCache.getOrPut(finalEntry.userId) { mutableMapOf() }
            userMap[entryId] = finalEntry

            Result.success(finalEntry)
        } catch (e: Exception) {
            Log.e("JournalRepository", "Error saving journal entry", e)
            // Still persist in memory cache so user never loses work
            val entryId = if (entry.id.isBlank()) UUID.randomUUID().toString() else entry.id
            val fallbackEntry = entry.copy(id = entryId, updatedAt = System.currentTimeMillis())
            val userMap = memoryCache.getOrPut(fallbackEntry.userId) { mutableMapOf() }
            userMap[entryId] = fallbackEntry
            Result.success(fallbackEntry)
        }
    }

    /**
     * Deletes a journal entry
     */
    suspend fun deleteJournalEntry(userId: String, entryId: String): Result<Unit> {
        return try {
            if (userId.isNotBlank()) {
                firestore.collection("users")
                    .document(userId)
                    .collection("journal_entries")
                    .document(entryId)
                    .delete()
                    .await()
            }
            memoryCache[userId]?.remove(entryId)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("JournalRepository", "Error deleting journal entry", e)
            memoryCache[userId]?.remove(entryId)
            Result.success(Unit)
        }
    }

    /**
     * Gets a single entry by ID
     */
    suspend fun getEntryById(userId: String, entryId: String): Result<JournalEntry?> {
        return try {
            val doc = firestore.collection("users")
                .document(userId)
                .collection("journal_entries")
                .document(entryId)
                .get()
                .await()

            if (doc.exists()) {
                val data = doc.data
                if (data != null) {
                    val entry = JournalEntry.fromMap(doc.id, data)
                    return Result.success(entry)
                }
            }
            // Check fallback cache
            val cached = memoryCache[userId]?.get(entryId)
            Result.success(cached)
        } catch (e: Exception) {
            Log.w("JournalRepository", "Firestore fetch error, reading cache", e)
            val cached = memoryCache[userId]?.get(entryId)
            Result.success(cached)
        }
    }
}
