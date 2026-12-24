package com.smartdial.app.data.photos

import android.content.Context
import android.net.Uri
import com.smartdial.app.data.device.DeviceTelephonySync
import com.smartdial.app.data.local.PhotoCacheEntity
import com.smartdial.app.data.local.PhotoSuggestionEntity
import com.smartdial.app.data.local.SmartDialDatabase
import com.smartdial.app.data.repository.DialerRepository
import com.smartdial.app.domain.model.PhotoSource
import com.smartdial.app.domain.model.PhotoSuggestion
import com.smartdial.app.domain.model.PhotoSuggestionStatus
import com.smartdial.app.domain.model.PhotoSyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Coordinates Google Photos contact photo syncing and the silent 300-photo backend LRU cache.
 * No cache counts or byte indicators are surfaced to the UI.
 */
class GooglePhotosRepository(
    private val context: Context,
    private val database: SmartDialDatabase,
    private val dialerRepository: DialerRepository,
    val cacheManager: ContactPhotoCacheManager,
    private val apiClient: GooglePhotosApiClient = GooglePhotosApiClient()
) {
    private val photoSyncDao = database.photoSyncDao()

    private val _syncStatus = MutableStateFlow(
        PhotoSyncStatus(
            isSyncing = false,
            isConnectedToAccount = apiClient.isLiveApiConfigured,
            isDemoMode = !apiClient.isLiveApiConfigured,
            cachedPhotoCount = 0,
            cachedBytes = 0L,
            statusMessage = "Ready to sync contact photos"
        )
    )
    val syncStatus: StateFlow<PhotoSyncStatus> = _syncStatus.asStateFlow()

    val suggestions: Flow<List<PhotoSuggestion>> = photoSyncDao.observeSuggestions().map { list ->
        list.map { it.toDomain() }
    }

    /**
     * Dedicated solely to syncing contact photos (both device contact photos and
     * remote Google Photos Picker items when OAuth is configured).
     */
    suspend fun syncNow(): Int {
        _syncStatus.update {
            it.copy(isSyncing = true, statusMessage = "Syncing contact photos…")
        }

        return try {
            val now = System.currentTimeMillis()
            val devicePhotosSynced = DeviceTelephonySync.syncContactPhotosOnly(
                context = context,
                database = database,
                photoCacheManager = cacheManager
            )

            var remoteCached = 0
            if (apiClient.isLiveApiConfigured) {
                val contacts = dialerRepository.contacts.first()
                val mediaItems = apiClient.fetchCandidatePhotos()
                val matched = SmartPhotoMatcher.buildSuggestions(contacts, mediaItems)
                val mediaById = mediaItems.associateBy { it.mediaItemId }

                for (suggestion in matched) {
                    val media = mediaById[suggestion.mediaItemId] ?: continue
                    val cachedFile = if (!media.baseUrl.isNullOrBlank()) {
                        cacheManager.cacheFromRemoteUrl(media.mediaItemId, media.baseUrl)
                    } else null

                    if (cachedFile != null) {
                        remoteCached++
                        photoSyncDao.upsertCache(
                            PhotoCacheEntity(
                                mediaItemId = media.mediaItemId,
                                contactId = suggestion.contactId,
                                localPath = cachedFile.localPath,
                                sizeBytes = cachedFile.sizeBytes,
                                contentHash = cachedFile.contentHash,
                                syncedAtMillis = now
                            )
                        )
                    }

                    val existing = photoSyncDao.findSuggestion(suggestion.contactId, suggestion.mediaItemId)
                    photoSyncDao.upsertSuggestion(
                        PhotoSuggestionEntity(
                            id = existing?.id ?: 0L,
                            contactId = suggestion.contactId,
                            contactName = suggestion.contactName,
                            mediaItemId = suggestion.mediaItemId,
                            previewKey = suggestion.previewKey,
                            remoteUrl = suggestion.remoteUrl,
                            cachedPreviewPath = cachedFile?.localPath ?: existing?.cachedPreviewPath,
                            confidenceScore = suggestion.confidenceScore,
                            matchReason = suggestion.matchReason,
                            status = existing?.status ?: PhotoSuggestionStatus.PENDING.name,
                            createdAtMillis = existing?.createdAtMillis ?: now
                        )
                    )
                }
            }

            val totalNew = devicePhotosSynced + remoteCached
            _syncStatus.update {
                it.copy(
                    isSyncing = false,
                    cachedPhotoCount = 0, // intentionally hidden from UI
                    cachedBytes = 0L,
                    lastSyncedAtMillis = now,
                    statusMessage = if (totalNew > 0) {
                        "Updated $totalNew contact photo${if (totalNew == 1) "" else "s"}"
                    } else {
                        "Contact photos are up to date"
                    }
                )
            }
            totalNew
        } catch (_: Exception) {
            _syncStatus.update {
                it.copy(
                    isSyncing = false,
                    statusMessage = "Photo sync unavailable. Check Contacts permission."
                )
            }
            0
        }
    }

    /**
     * On-demand HD photo assignment: caches the selected image directly from Google Photos
     * (or Android Photo Picker) into the silent 300-photo backend cache and updates the contact.
     */
    suspend fun assignPickedHdPhoto(contactId: Long, uri: Uri): Boolean {
        val now = System.currentTimeMillis()
        val cached = cacheManager.cacheFromPickedUri("id_$contactId", uri) ?: return false
        dialerRepository.updateContactPhotoPath(
            id = contactId,
            cachePath = cached.localPath,
            source = PhotoSource.GOOGLE_PHOTOS_CACHED
        )
        photoSyncDao.upsertCache(
            PhotoCacheEntity(
                mediaItemId = "picked_contact_$contactId",
                contactId = contactId,
                localPath = cached.localPath,
                sizeBytes = cached.sizeBytes,
                contentHash = cached.contentHash,
                syncedAtMillis = now
            )
        )
        _syncStatus.update {
            it.copy(
                lastSyncedAtMillis = now,
                statusMessage = "High-definition photo saved"
            )
        }
        return true
    }

    /**
     * Saves an in-app cropped bitmap through [ImageOptimizationEngine] into the silent
     * 300-photo backend cache and updates the contact record.
     */
    suspend fun assignCroppedHdPhoto(contactId: Long, bitmap: android.graphics.Bitmap): Boolean {
        val now = System.currentTimeMillis()
        val cached = cacheManager.cacheFromCroppedBitmap("id_$contactId", bitmap) ?: return false
        dialerRepository.updateContactPhotoPath(
            id = contactId,
            cachePath = cached.localPath,
            source = PhotoSource.GOOGLE_PHOTOS_CACHED
        )
        photoSyncDao.upsertCache(
            PhotoCacheEntity(
                mediaItemId = "picked_contact_$contactId",
                contactId = contactId,
                localPath = cached.localPath,
                sizeBytes = cached.sizeBytes,
                contentHash = cached.contentHash,
                syncedAtMillis = now
            )
        )
        _syncStatus.update {
            it.copy(
                lastSyncedAtMillis = now,
                statusMessage = "Photo cropped & saved"
            )
        }
        return true
    }

    suspend fun applySuggestion(suggestionId: Long) {
        val entity = photoSyncDao.getSuggestionById(suggestionId) ?: return
        var cachedPath = entity.cachedPreviewPath
        if (cachedPath.isNullOrBlank() && !entity.remoteUrl.isNullOrBlank()) {
            cachedPath = cacheManager.cacheFromRemoteUrl(entity.mediaItemId, entity.remoteUrl)?.localPath
        }

        database.contactDao().updatePhoto(
            id = entity.contactId,
            avatarKey = entity.previewKey,
            cachePath = cachedPath,
            source = PhotoSource.GOOGLE_PHOTOS_CACHED.name,
            updatedAt = System.currentTimeMillis()
        )
        photoSyncDao.updateSuggestionStatus(
            id = suggestionId,
            status = PhotoSuggestionStatus.APPLIED.name,
            cachedPreviewPath = cachedPath
        )
    }

    suspend fun dismissSuggestion(suggestionId: Long) {
        photoSyncDao.updateSuggestionStatus(
            id = suggestionId,
            status = PhotoSuggestionStatus.DISMISSED.name
        )
    }

    suspend fun clearOfflineCache() {
        cacheManager.clearAll()
        photoSyncDao.clearCache()
    }

    suspend fun refreshCacheMetrics() {
        // Silent backend cache — metrics are intentionally not exposed to the UI.
    }
}

private fun PhotoSuggestionEntity.toDomain() = PhotoSuggestion(
    id = id,
    contactId = contactId,
    contactName = contactName,
    mediaItemId = mediaItemId,
    previewKey = previewKey,
    remoteUrl = remoteUrl,
    cachedPreviewPath = cachedPreviewPath,
    confidenceScore = confidenceScore,
    matchReason = matchReason,
    status = runCatching { PhotoSuggestionStatus.valueOf(status) }.getOrDefault(PhotoSuggestionStatus.PENDING),
    createdAtMillis = createdAtMillis
)
