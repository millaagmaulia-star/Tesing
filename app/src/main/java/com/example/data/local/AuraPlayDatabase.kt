package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "offline_tracks")
data class OfflineTrackEntity(
    @PrimaryKey val trackId: String,
    val localFilePath: String,
    val fileSizeBytes: Long,
    val downloadedAtMs: Long
)

@Entity(tableName = "listening_history")
data class ListeningHistoryEntity(
    @PrimaryKey val trackId: String,
    val genre: String,
    val artist: String,
    val playCount: Int,
    val lastPlayedAtMs: Long
)

@Dao
interface OfflineTrackDao {
    @Query("SELECT * FROM offline_tracks ORDER BY downloadedAtMs DESC")
    fun observeAll(): Flow<List<OfflineTrackEntity>>

    @Query("SELECT * FROM offline_tracks WHERE trackId = :trackId LIMIT 1")
    suspend fun getById(trackId: String): OfflineTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: OfflineTrackEntity)

    @Query("DELETE FROM offline_tracks WHERE trackId = :trackId")
    suspend fun deleteById(trackId: String)
}

@Dao
interface ListeningHistoryDao {
    @Query("SELECT * FROM listening_history ORDER BY lastPlayedAtMs DESC")
    fun observeAll(): Flow<List<ListeningHistoryEntity>>

    @Query("SELECT * FROM listening_history WHERE trackId = :trackId LIMIT 1")
    suspend fun getById(trackId: String): ListeningHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ListeningHistoryEntity)
}

@Database(
    entities = [OfflineTrackEntity::class, ListeningHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AuraPlayDatabase : RoomDatabase() {
    abstract fun offlineTrackDao(): OfflineTrackDao
    abstract fun listeningHistoryDao(): ListeningHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: AuraPlayDatabase? = null

        fun getInstance(context: Context): AuraPlayDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AuraPlayDatabase::class.java,
                    "auraplay_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
