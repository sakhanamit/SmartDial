package com.smartdial.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ContactDao {
    @Query("SELECT * FROM contacts ORDER BY isFavorite DESC, name ASC")
    fun observeAll(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts WHERE isFavorite = 1 ORDER BY name ASC")
    fun observeFavorites(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts")
    suspend fun getAll(): List<ContactEntity>

    @Query("SELECT COUNT(*) FROM contacts")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(contacts: List<ContactEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(contact: ContactEntity): Long

    @Query("UPDATE contacts SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE contacts SET isBlocked = :blocked WHERE phoneNumber = :phoneNumber")
    suspend fun setBlockedByNumber(phoneNumber: String, blocked: Boolean)

    @Query("UPDATE contacts SET isBlocked = :blocked WHERE id = :id")
    suspend fun setBlockedById(id: Long, blocked: Boolean)

    @Query("UPDATE contacts SET avatarKey = :avatarKey, photoCachePath = :cachePath, photoSource = :source, photoUpdatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updatePhoto(
        id: Long,
        avatarKey: String?,
        cachePath: String?,
        source: String,
        updatedAt: Long
    )

    @Query(
        "UPDATE contacts SET name = :name, phoneNumber = :phoneNumber, label = :label, " +
            "email = :email, accountSource = :accountSource, accountName = :accountName " +
            "WHERE id = :id"
    )
    suspend fun updateDetails(
        id: Long,
        name: String,
        phoneNumber: String,
        label: String,
        email: String?,
        accountSource: String,
        accountName: String?
    )

    @Query("UPDATE contacts SET additionalNumbers = :additionalNumbers WHERE id = :id")
    suspend fun updateAdditionalNumbers(id: Long, additionalNumbers: String)

    @Query("DELETE FROM contacts WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CallLogDao {
    @Query("SELECT * FROM call_logs ORDER BY timestampMillis DESC")
    fun observeAll(): Flow<List<CallLogEntity>>

    @Query("SELECT * FROM call_logs ORDER BY timestampMillis DESC")
    suspend fun getAll(): List<CallLogEntity>

    @Query("SELECT COUNT(*) FROM call_logs")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: CallLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<CallLogEntity>)

    @Query("UPDATE call_logs SET isBlocked = :blocked, isSpam = :isSpam, spamReason = :reason, direction = :direction WHERE phoneNumber = :phoneNumber")
    suspend fun markNumberAsSpam(
        phoneNumber: String,
        blocked: Boolean,
        isSpam: Boolean,
        reason: String,
        direction: String
    )

    @Query("UPDATE call_logs SET isBlocked = :blocked, isSpam = :isSpam, spamReason = :reason, direction = :direction WHERE id = :id")
    suspend fun updateSpamBlockById(
        id: Long,
        blocked: Boolean,
        isSpam: Boolean,
        reason: String?,
        direction: String
    )

    @Query(
        "UPDATE call_logs SET isBlocked = 0, isSpam = 0, spamReason = NULL, " +
            "direction = CASE WHEN durationSeconds > 0 THEN 'INCOMING' ELSE 'MISSED' END " +
            "WHERE phoneNumber = :phoneNumber"
    )
    suspend fun clearSpamAndBlock(phoneNumber: String)

    @Query(
        "UPDATE call_logs SET isSpam = 0, spamReason = CASE WHEN isBlocked = 1 THEN spamReason ELSE NULL END, " +
            "direction = CASE WHEN isBlocked = 1 THEN 'BLOCKED' WHEN durationSeconds > 0 THEN 'INCOMING' ELSE 'MISSED' END " +
            "WHERE phoneNumber = :phoneNumber"
    )
    suspend fun clearSpamKeepBlocked(phoneNumber: String)

    @Query("UPDATE call_logs SET isRecorded = 1, recordingId = :recordingId, recordingDurationSeconds = :durationSeconds WHERE id = :callLogId")
    suspend fun attachRecording(callLogId: Long, recordingId: Long, durationSeconds: Long)

    @Query("DELETE FROM call_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM call_logs")
    suspend fun clearAll()
}

@Dao
interface SpamDao {
    @Query("SELECT * FROM spam_list ORDER BY flaggedAtMillis DESC")
    fun observeAll(): Flow<List<SpamEntryEntity>>

    @Query("SELECT * FROM spam_list")
    suspend fun getAll(): List<SpamEntryEntity>

    @Query("SELECT * FROM spam_list WHERE normalizedNumber = :normalized LIMIT 1")
    suspend fun findByNormalized(normalized: String): SpamEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SpamEntryEntity): Long

    @Update
    suspend fun update(entry: SpamEntryEntity)

    @Query("DELETE FROM spam_list WHERE normalizedNumber = :normalized")
    suspend fun remove(normalized: String)

    @Query("DELETE FROM spam_list WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM spam_list")
    suspend fun count(): Int
}

@Dao
interface RecordingDao {
    @Query("SELECT * FROM call_recordings ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<CallRecordingEntity>>

    @Query("SELECT * FROM call_recordings WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CallRecordingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(recording: CallRecordingEntity): Long

    @Query("SELECT COUNT(*) FROM call_recordings")
    suspend fun count(): Int
}

@Dao
interface PhotoSyncDao {
    @Query("SELECT * FROM photo_suggestions ORDER BY status = 'PENDING' DESC, confidenceScore DESC")
    fun observeSuggestions(): Flow<List<PhotoSuggestionEntity>>

    @Query("SELECT * FROM photo_suggestions WHERE id = :id LIMIT 1")
    suspend fun getSuggestionById(id: Long): PhotoSuggestionEntity?

    @Query("SELECT * FROM photo_suggestions WHERE contactId = :contactId AND mediaItemId = :mediaItemId LIMIT 1")
    suspend fun findSuggestion(contactId: Long, mediaItemId: String): PhotoSuggestionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSuggestion(entity: PhotoSuggestionEntity): Long

    @Query("UPDATE photo_suggestions SET status = :status, cachedPreviewPath = COALESCE(:cachedPreviewPath, cachedPreviewPath) WHERE id = :id")
    suspend fun updateSuggestionStatus(id: Long, status: String, cachedPreviewPath: String? = null)

    @Query("DELETE FROM photo_suggestions WHERE status = 'DISMISSED'")
    suspend fun clearDismissed()

    @Query("SELECT * FROM photo_cache ORDER BY syncedAtMillis DESC")
    fun observeCacheEntries(): Flow<List<PhotoCacheEntity>>

    @Query("SELECT * FROM photo_cache WHERE mediaItemId = :mediaItemId LIMIT 1")
    suspend fun findCacheByMediaId(mediaItemId: String): PhotoCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCache(entry: PhotoCacheEntity): Long

    @Query("DELETE FROM photo_cache")
    suspend fun clearCache()

    @Query("SELECT COUNT(*) FROM photo_cache")
    suspend fun cacheCount(): Int

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM photo_cache")
    suspend fun totalCacheBytes(): Long
}
