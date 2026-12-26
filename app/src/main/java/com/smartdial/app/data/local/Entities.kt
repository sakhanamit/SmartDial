package com.smartdial.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.smartdial.app.domain.model.CallDirection

@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phoneNumber: String,
    val additionalNumbers: String = "",
    val label: String = "Mobile",
    val avatarKey: String? = null,
    val isFavorite: Boolean = false,
    val isBlocked: Boolean = false,
    val email: String? = null,
    val photoCachePath: String? = null,
    val photoSource: String = "NONE",
    val photoUpdatedAtMillis: Long = 0L,
    val accountSource: String = "PHONE",
    val accountName: String? = null
)

@Entity(tableName = "call_logs")
data class CallLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contactName: String?,
    val phoneNumber: String,
    val label: String = "Mobile",
    val direction: String = CallDirection.INCOMING.name,
    val timestampMillis: Long,
    val durationSeconds: Long = 0,
    val avatarKey: String? = null,
    val photoCachePath: String? = null,
    val isSpam: Boolean = false,
    val spamReason: String? = null,
    val isBlocked: Boolean = false,
    val isRecorded: Boolean = false,
    val recordingId: Long? = null,
    val recordingDurationSeconds: Long = 0
)

@Entity(
    tableName = "spam_list",
    indices = [Index(value = ["normalizedNumber"], unique = true)]
)
data class SpamEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val phoneNumber: String,
    val normalizedNumber: String,
    val reason: String,
    val isBlocked: Boolean = true,
    val reportCount: Int = 1,
    val flaggedAtMillis: Long,
    val source: String = "USER"
)

@Entity(tableName = "call_recordings")
data class CallRecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val callLogId: Long,
    val phoneNumber: String,
    val contactName: String?,
    val filePath: String,
    val durationSeconds: Long,
    val createdAtMillis: Long,
    val isSimulated: Boolean = false
)

@Entity(
    tableName = "photo_cache",
    indices = [Index(value = ["mediaItemId"], unique = true)]
)
data class PhotoCacheEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaItemId: String,
    val contactId: Long?,
    val localPath: String,
    val sizeBytes: Long,
    val contentHash: String,
    val syncedAtMillis: Long
)

@Entity(
    tableName = "photo_suggestions",
    indices = [Index(value = ["contactId", "mediaItemId"], unique = true)]
)
data class PhotoSuggestionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contactId: Long,
    val contactName: String,
    val mediaItemId: String,
    val previewKey: String?,
    val remoteUrl: String?,
    val cachedPreviewPath: String?,
    val confidenceScore: Float,
    val matchReason: String,
    val status: String = "PENDING",
    val createdAtMillis: Long
)
