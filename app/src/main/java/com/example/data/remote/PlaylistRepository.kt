package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.model.SyncedPlaylist
import com.example.model.UserSyncPreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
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

class PlaylistRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observePlaylists(userId: String): Flow<List<SyncedPlaylist>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Authenticated user changed." }
        val path = "users/$uid/playlists"
        emitAll(
            db.collection("users").document(uid).collection("playlists")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SyncedPlaylist::class.java,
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

    fun observePreferences(userId: String): Flow<UserSyncPreferences?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Authenticated user changed." }
        val path = "users/$uid/preferences/sync_state"
        emitAll(
            db.collection("users").document(uid).collection("preferences").document("sync_state")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserSyncPreferences::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createPlaylist(
        userId: String,
        name: String,
        description: String,
        initialTrackIds: List<String> = emptyList(),
        accentHex: String = "#00E5FF"
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/playlists"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "User mismatch." }
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Playlist name cannot be empty." }
            val cleanDesc = description.trim().take(200)
            val cleanAccent = accentHex.trim().take(16)
            val docRef = db.collection("users").document(uid).collection("playlists").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "description" to cleanDesc,
                "trackIds" to initialTrackIds.distinct().take(100),
                "accentHex" to cleanAccent,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePlaylist(
        userId: String,
        playlistId: String,
        name: String,
        description: String,
        trackIds: List<String>,
        accentHex: String = "#00E5FF"
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/playlists/$playlistId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "User mismatch." }
            require(playlistId.isNotBlank()) { "Playlist ID cannot be blank." }
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Playlist name cannot be empty." }
            val cleanDesc = description.trim().take(200)
            val cleanAccent = accentHex.trim().take(16)
            val docRef = db.collection("users").document(uid)
                .collection("playlists").document(playlistId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "description" to cleanDesc,
                    "trackIds" to trackIds.distinct().take(100),
                    "accentHex" to cleanAccent,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePlaylist(userId: String, playlistId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/playlists/$playlistId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "User mismatch." }
            require(playlistId.isNotBlank()) { "Playlist ID cannot be blank." }
            val docRef = db.collection("users").document(uid)
                .collection("playlists").document(playlistId)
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

    suspend fun saveSyncPreferences(
        userId: String,
        favoriteTrackIds: List<String>,
        preferredGenres: List<String>,
        recentTrackIds: List<String>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/preferences/sync_state"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "User mismatch." }
            val docRef = db.collection("users").document(uid)
                .collection("preferences").document("sync_state")
            docPath = docRef.path
            val snap = docRef.get().await()
            val cleanFavs = favoriteTrackIds.distinct().take(200)
            val cleanGenres = preferredGenres.distinct().take(20)
            val cleanRecents = recentTrackIds.distinct().take(50)
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "favoriteTrackIds" to cleanFavs,
                        "preferredGenres" to cleanGenres,
                        "recentTrackIds" to cleanRecents,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "favoriteTrackIds" to cleanFavs,
                        "preferredGenres" to cleanGenres,
                        "recentTrackIds" to cleanRecents,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
