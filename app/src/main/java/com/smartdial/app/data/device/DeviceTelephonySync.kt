package com.smartdial.app.data.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.provider.CallLog
import android.provider.ContactsContract
import com.smartdial.app.data.local.CallLogEntity
import com.smartdial.app.data.local.ContactEntity
import com.smartdial.app.data.local.PhotoCacheEntity
import com.smartdial.app.data.local.SmartDialDatabase
import com.smartdial.app.data.photos.ContactPhotoCacheManager
import com.smartdial.app.domain.model.CallDirection
import com.smartdial.app.domain.model.ContactAccountSource
import com.smartdial.app.domain.model.PhotoSource
import com.smartdial.app.domain.t9.T9Matcher
import com.smartdial.app.telecom.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class DeviceSyncSummary(
    val contactsImported: Int = 0,
    val callLogsImported: Int = 0,
    val photosCached: Int = 0,
    val duplicatesRemoved: Int = 0,
    val callLogDuplicatesRemoved: Int = 0
)

/**
 * Syncs real device Contacts (keeping multiple Google accounts separate while merging
 * 2+ phone numbers for the same contact into one row), optimized contact photos, and
 * Call Log entries into SmartDial's Room database with canonical deduplication across
 * country codes (`+91`, `0`, `+1`).
 */
object DeviceTelephonySync {

    // Prevents concurrent syncFromDevice() calls (e.g. startup init + onboarding/manual sync)
    // from reading the same empty snapshot and double-inserting every contact or call log.
    private val syncMutex = Mutex()

    @SuppressLint("MissingPermission")
    suspend fun syncFromDevice(
        context: Context,
        database: SmartDialDatabase,
        photoCacheManager: ContactPhotoCacheManager? = null,
        maxContacts: Int = 5000,
        maxCallLogs: Int = 250,
        ignoreCallsBeforeMillis: Long = 0L
    ): DeviceSyncSummary = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val cache = photoCacheManager ?: ContactPhotoCacheManager(context.applicationContext)
            var contactsCount = 0
            var photosCount = 0
            var logsCount = 0

            // Always collapse any existing duplicate rows in Room first (e.g. 1000 -> 500 contacts, 1509 -> ~755 logs)
            var duplicatesRemoved = deduplicateExistingContacts(database)
            var callLogDuplicatesRemoved = deduplicateExistingCallLogs(database)

            if (PermissionHelper.isPermissionGranted(context, Manifest.permission.READ_CONTACTS)) {
                val result = importContactsAndPhotos(context, database, cache, maxContacts)
                contactsCount = result.first
                photosCount = result.second
                duplicatesRemoved += deduplicateExistingContacts(database)
            }

            if (PermissionHelper.isPermissionGranted(context, Manifest.permission.READ_CALL_LOG)) {
                logsCount = importCallLogs(context, database, maxCallLogs, ignoreCallsBeforeMillis)
                callLogDuplicatesRemoved += deduplicateExistingCallLogs(database)
            }

            DeviceSyncSummary(
                contactsImported = contactsCount,
                callLogsImported = logsCount,
                photosCached = photosCount,
                duplicatesRemoved = duplicatesRemoved,
                callLogDuplicatesRemoved = callLogDuplicatesRemoved
            )
        }
    }

    /**
     * Dedicated photo-only sync that refreshes contact photos without modifying contact fields or call logs.
     */
    @SuppressLint("MissingPermission")
    suspend fun syncContactPhotosOnly(
        context: Context,
        database: SmartDialDatabase,
        photoCacheManager: ContactPhotoCacheManager
    ): Int = withContext(Dispatchers.IO) {
        if (!PermissionHelper.isPermissionGranted(context, Manifest.permission.READ_CONTACTS)) {
            return@withContext 0
        }
        val existingList = database.contactDao().getAll()
        val existingByKey = mutableMapOf<String, ContactEntity>()
        for (entity in existingList) {
            for (num in entityNumbers(entity)) {
                val k = canonicalNumberKey(num)
                if (k.isNotEmpty() && !existingByKey.containsKey(k)) {
                    existingByKey[k] = entity
                }
            }
        }

        val now = System.currentTimeMillis()
        var syncedCount = 0
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
        )

        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                val contactIdCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val numCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val photoUriCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                val thumbUriCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)

                while (cursor.moveToNext()) {
                    val key = canonicalNumberKey(cursor.getString(numCol).orEmpty())
                    val existing = existingByKey[key] ?: continue
                    val contactId = if (contactIdCol >= 0) cursor.getLong(contactIdCol) else null
                    val photoUri = (if (photoUriCol >= 0) cursor.getString(photoUriCol) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: (if (thumbUriCol >= 0) cursor.getString(thumbUriCol) else null)
                            ?.takeIf { it.isNotBlank() }

                    if (photoUri == null && contactId == null) continue
                    // Skip overwriting user-picked custom HD/cropped photos from Google Photos
                    if (ContactPhotoCacheManager.isUserPickedPhoto(existing.photoCachePath)) continue

                    val cached = photoCacheManager.cacheFromContactPhoto(key, contactId, photoUri)
                    if (cached != null && cached.localPath != existing.photoCachePath) {
                        database.contactDao().updatePhoto(
                            id = existing.id,
                            avatarKey = existing.avatarKey,
                            cachePath = cached.localPath,
                            source = PhotoSource.GOOGLE_PHOTOS_CACHED.name,
                            updatedAt = now
                        )
                        database.photoSyncDao().upsertCache(
                            PhotoCacheEntity(
                                mediaItemId = "device_contact_$key",
                                contactId = existing.id,
                                localPath = cached.localPath,
                                sizeBytes = cached.sizeBytes,
                                contentHash = cached.contentHash,
                                syncedAtMillis = now
                            )
                        )
                        val updated = existing.copy(photoCachePath = cached.localPath)
                        for (num in entityNumbers(updated)) {
                            val k = canonicalNumberKey(num)
                            if (k.isNotEmpty()) existingByKey[k] = updated
                        }
                        syncedCount++
                    }
                }
            }
        }
        syncedCount
    }

    fun canonicalNumberKey(raw: String): String {
        val digits = T9Matcher.numericDigitsOnly(raw)
        return if (digits.length > 10) digits.takeLast(10) else digits
    }

    fun cleanStoredNumber(raw: String): String {
        val trimmed = raw.trim()
        val hasPlus = trimmed.startsWith("+")
        val digits = T9Matcher.numericDigitsOnly(trimmed)
        return if (hasPlus) "+$digits" else digits
    }

    fun classifyAccountSource(accountType: String?): ContactAccountSource {
        val type = accountType?.lowercase().orEmpty()
        return when {
            type.contains("google") -> ContactAccountSource.GOOGLE
            type.contains("sim") ||
                type.contains("icc") ||
                type.contains("usim") ||
                type.contains("ruim") ||
                type.contains("adn") ||
                type.contains("card") -> ContactAccountSource.SIM
            else -> ContactAccountSource.PHONE
        }
    }

    private fun entityNumbers(entity: ContactEntity): List<String> = buildList {
        add(entity.phoneNumber)
        if (entity.additionalNumbers.isNotBlank()) {
            addAll(entity.additionalNumbers.split("|").map { it.trim() }.filter { it.isNotEmpty() })
        }
    }

    private fun contactGroupKey(
        name: String,
        accountSource: ContactAccountSource,
        accountName: String?
    ): String {
        val normalizedName = name.trim().lowercase().replace(Regex("\\s+"), " ")
        val normalizedAccount = accountName?.trim()?.lowercase().orEmpty()
        return "$normalizedName|${accountSource.name}|$normalizedAccount"
    }

    private fun sourcePriority(source: ContactAccountSource): Int = when (source) {
        ContactAccountSource.GOOGLE -> 3
        ContactAccountSource.PHONE -> 2
        ContactAccountSource.SIM -> 1
    }

    /**
     * Symmetric rule for deciding whether two contact rows represent the same contact entry
     * (and should be merged) vs. two distinct Google accounts (which stay separate).
     */
    fun shouldMergeContactAccounts(
        sourceA: ContactAccountSource,
        accountNameA: String?,
        sourceB: ContactAccountSource,
        accountNameB: String?
    ): Boolean {
        val normA = accountNameA?.trim()?.lowercase().orEmpty()
        val normB = accountNameB?.trim()?.lowercase().orEmpty()
        // Keep contacts from two DIFFERENT named Google accounts separate
        if (sourceA == ContactAccountSource.GOOGLE && sourceB == ContactAccountSource.GOOGLE &&
            normA.isNotEmpty() && normB.isNotEmpty() && normA != normB
        ) {
            return false
        }
        return true
    }

    /**
     * Collapses any existing duplicate contacts already stored in Room (for instance, from
     * an earlier concurrent sync or Google + Phone/SIM/WhatsApp duplicate rows), preserving
     * favorites, blocked status, emails, custom picked photos, and all merged phone numbers.
     */
    suspend fun deduplicateExistingContacts(database: SmartDialDatabase): Int {
        val all = database.contactDao().getAll()
        if (all.size <= 1) return 0

        // Prefer richer / higher-priority rows as the canonical keeper
        val sorted = all.sortedWith(
            compareByDescending<ContactEntity> {
                sourcePriority(
                    runCatching { ContactAccountSource.valueOf(it.accountSource) }
                        .getOrDefault(ContactAccountSource.PHONE)
                )
            }
                .thenByDescending { ContactPhotoCacheManager.isUserPickedPhoto(it.photoCachePath) }
                .thenByDescending { !it.photoCachePath.isNullOrBlank() }
                .thenByDescending { it.isFavorite }
                .thenByDescending { !it.accountName.isNullOrBlank() }
                .thenBy { it.id }
        )

        val keepers = mutableListOf<ContactEntity>()
        val keepersByGroup = mutableMapOf<String, Int>()
        val keepersByNumber = mutableMapOf<String, MutableList<Int>>()
        val idsToDelete = mutableListOf<Long>()
        val modifiedKeeperIds = mutableSetOf<Long>()

        for (candidate in sorted) {
            val candSrc = runCatching { ContactAccountSource.valueOf(candidate.accountSource) }
                .getOrDefault(ContactAccountSource.PHONE)
            val candGroup = contactGroupKey(candidate.name, candSrc, candidate.accountName)
            val candNums = entityNumbers(candidate)
            val candNumKeys = candNums.map { canonicalNumberKey(it) }.filter { it.isNotEmpty() }

            var matchIdx = keepersByGroup[candGroup]
            if (matchIdx == null) {
                val candNameNorm = candidate.name.trim().lowercase().replace(Regex("\\s+"), " ")
                outer@ for (nk in candNumKeys) {
                    val list = keepersByNumber[nk] ?: continue
                    for (idx in list) {
                        val k = keepers[idx]
                        val kSrc = runCatching { ContactAccountSource.valueOf(k.accountSource) }
                            .getOrDefault(ContactAccountSource.PHONE)
                        val kNameNorm = k.name.trim().lowercase().replace(Regex("\\s+"), " ")
                        if (shouldMergeContactAccounts(kSrc, k.accountName, candSrc, candidate.accountName) &&
                            (kNameNorm == candNameNorm || candSrc != kSrc || k.accountName.isNullOrBlank() || candidate.accountName.isNullOrBlank())
                        ) {
                            matchIdx = idx
                            break@outer
                        }
                    }
                }
            }

            if (matchIdx != null) {
                val keeper = keepers[matchIdx]
                val mergedNumbers = (entityNumbers(keeper) + candNums)
                    .map { cleanStoredNumber(it) }
                    .filter { it.isNotEmpty() }
                    .distinctBy { canonicalNumberKey(it) }
                val primaryNum = mergedNumbers.firstOrNull() ?: keeper.phoneNumber
                val extrasSerialized = mergedNumbers.drop(1).joinToString("|")

                val keeperSrc = runCatching { ContactAccountSource.valueOf(keeper.accountSource) }
                    .getOrDefault(ContactAccountSource.PHONE)
                val bestSrc = if (sourcePriority(candSrc) > sourcePriority(keeperSrc)) candSrc else keeperSrc
                val bestAccountName = keeper.accountName?.takeIf { it.isNotBlank() }
                    ?: candidate.accountName?.takeIf { it.isNotBlank() }
                val bestEmail = keeper.email?.takeIf { it.isNotBlank() }
                    ?: candidate.email?.takeIf { it.isNotBlank() }
                val bestFav = keeper.isFavorite || candidate.isFavorite
                val bestBlocked = keeper.isBlocked || candidate.isBlocked
                val candHasPicked = ContactPhotoCacheManager.isUserPickedPhoto(candidate.photoCachePath)
                val keeperHasPicked = ContactPhotoCacheManager.isUserPickedPhoto(keeper.photoCachePath)
                val useCandPhoto = (candHasPicked && !keeperHasPicked) ||
                    (keeper.photoCachePath.isNullOrBlank() && !candidate.photoCachePath.isNullOrBlank())

                val updated = keeper.copy(
                    phoneNumber = primaryNum,
                    additionalNumbers = extrasSerialized,
                    isFavorite = bestFav,
                    isBlocked = bestBlocked,
                    email = bestEmail,
                    accountSource = bestSrc.name,
                    accountName = bestAccountName,
                    photoCachePath = if (useCandPhoto) candidate.photoCachePath else keeper.photoCachePath,
                    photoSource = if (useCandPhoto) candidate.photoSource else keeper.photoSource,
                    avatarKey = keeper.avatarKey ?: candidate.avatarKey
                )
                if (updated != keeper) {
                    keepers[matchIdx] = updated
                    modifiedKeeperIds += updated.id
                }
                for (nk in candNumKeys) {
                    val list = keepersByNumber.getOrPut(nk) { mutableListOf() }
                    if (matchIdx !in list) list += matchIdx
                }
                idsToDelete += candidate.id
            } else {
                val idx = keepers.size
                keepers += candidate
                keepersByGroup[candGroup] = idx
                for (nk in candNumKeys) {
                    keepersByNumber.getOrPut(nk) { mutableListOf() } += idx
                }
            }
        }

        if (idsToDelete.isEmpty()) return 0

        for (keeper in keepers) {
            if (keeper.id in modifiedKeeperIds) {
                database.contactDao().updateDetails(
                    id = keeper.id,
                    name = keeper.name,
                    phoneNumber = keeper.phoneNumber,
                    label = keeper.label,
                    email = keeper.email,
                    accountSource = keeper.accountSource,
                    accountName = keeper.accountName
                )
                database.contactDao().updateAdditionalNumbers(keeper.id, keeper.additionalNumbers)
                database.contactDao().setFavorite(keeper.id, keeper.isFavorite)
                database.contactDao().setBlockedById(keeper.id, keeper.isBlocked)
                if (!keeper.photoCachePath.isNullOrBlank()) {
                    database.contactDao().updatePhoto(
                        id = keeper.id,
                        avatarKey = keeper.avatarKey,
                        cachePath = keeper.photoCachePath,
                        source = keeper.photoSource,
                        updatedAt = keeper.photoUpdatedAtMillis
                    )
                }
            }
        }
        for (delId in idsToDelete) {
            database.contactDao().deleteById(delId)
        }
        return idsToDelete.size
    }

    private data class RawAccountInfo(
        val source: ContactAccountSource,
        val accountName: String?
    )

    private fun loadContactAccounts(context: Context): Map<Long, List<RawAccountInfo>> {
        val result = mutableMapOf<Long, MutableList<RawAccountInfo>>()
        val projection = arrayOf(
            ContactsContract.RawContacts.CONTACT_ID,
            ContactsContract.RawContacts.ACCOUNT_TYPE,
            ContactsContract.RawContacts.ACCOUNT_NAME
        )
        runCatching {
            context.contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                projection,
                "${ContactsContract.RawContacts.DELETED} = 0",
                null,
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID)
                val typeCol = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                val nameCol = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                while (cursor.moveToNext()) {
                    val contactId = if (idCol >= 0) cursor.getLong(idCol) else continue
                    if (contactId <= 0L) continue
                    val accountType = if (typeCol >= 0) cursor.getString(typeCol) else null
                    val accountName = (if (nameCol >= 0) cursor.getString(nameCol) else null)
                        ?.trim()?.takeIf { it.isNotBlank() }
                    val source = classifyAccountSource(accountType)
                    val list = result.getOrPut(contactId) { mutableListOf() }
                    val info = RawAccountInfo(source, accountName)
                    if (list.none { it.source == source && it.accountName.equals(accountName, ignoreCase = true) }) {
                        list += info
                    }
                }
            }
        }
        return result
    }

    private suspend fun importContactsAndPhotos(
        context: Context,
        database: SmartDialDatabase,
        cache: ContactPhotoCacheManager,
        limit: Int
    ): Pair<Int, Int> {
        val accountMap = loadContactAccounts(context)

        // Track existing contacts by (normalizedName, accountSource, accountName) so 2+ numbers
        // for the same person merge into ONE row while distinct Google accounts stay separate.
        val existingAll = database.contactDao().getAll()
        val existingByGroupKey = mutableMapOf<String, ContactEntity>()
        val existingByNumberKey = mutableMapOf<String, ContactEntity>()
        for (entity in existingAll) {
            val src = runCatching { ContactAccountSource.valueOf(entity.accountSource) }
                .getOrDefault(ContactAccountSource.PHONE)
            existingByGroupKey[contactGroupKey(entity.name, src, entity.accountName)] = entity
            for (num in entityNumbers(entity)) {
                val k = canonicalNumberKey(num)
                if (k.isNotEmpty() && !existingByNumberKey.containsKey(k)) {
                    existingByNumberKey[k] = entity
                }
            }
        }

        val now = System.currentTimeMillis()
        var inserted = 0
        var cachedPhotos = 0

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.STARRED,
            ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
        )

        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val contactIdCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                val starCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)
                val photoUriCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                val thumbUriCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)

                var seen = 0
                while (cursor.moveToNext() && seen < limit) {
                    val name = cursor.getString(nameCol)?.trim().orEmpty()
                    val rawNumber = cursor.getString(numCol)?.trim().orEmpty()
                    val cleaned = cleanStoredNumber(rawNumber)
                    val numKey = canonicalNumberKey(cleaned)
                    if (name.isEmpty() || numKey.length < 3) continue

                    val contactId = if (contactIdCol >= 0) cursor.getLong(contactIdCol) else null
                    val accounts = contactId?.let { accountMap[it] }
                        ?.takeIf { it.isNotEmpty() }
                        ?: listOf(RawAccountInfo(ContactAccountSource.PHONE, null))

                    // Pick the primary account info (prefer Google > Phone > SIM)
                    val primaryAccount = accounts.maxByOrNull { sourcePriority(it.source) }
                        ?: RawAccountInfo(ContactAccountSource.PHONE, null)

                    val photoUri = (if (photoUriCol >= 0) cursor.getString(photoUriCol) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: (if (thumbUriCol >= 0) cursor.getString(thumbUriCol) else null)
                            ?.takeIf { it.isNotBlank() }

                    val groupKey = contactGroupKey(name, primaryAccount.source, primaryAccount.accountName)
                    val existing = existingByGroupKey[groupKey] ?: run {
                        // Symmetric fallback: merge same number across Google + Phone/SIM/WhatsApp
                        // while keeping two DIFFERENT named Google accounts separate.
                        val byNum = existingByNumberKey[numKey]
                        if (byNum != null) {
                            val byNumSrc = runCatching {
                                ContactAccountSource.valueOf(byNum.accountSource)
                            }.getOrDefault(ContactAccountSource.PHONE)
                            if (shouldMergeContactAccounts(
                                    byNumSrc,
                                    byNum.accountName,
                                    primaryAccount.source,
                                    primaryAccount.accountName
                                )
                            ) byNum else null
                        } else null
                    }

                    if (existing != null) {
                        var current = existing

                        // Merge 2+ phone numbers belonging to the same contact into ONE row
                        val existingNumberKeys = entityNumbers(current).map { canonicalNumberKey(it) }.toSet()
                        if (numKey !in existingNumberKeys) {
                            val updatedExtras = buildList {
                                if (current.additionalNumbers.isNotBlank()) {
                                    addAll(current.additionalNumbers.split("|").filter { it.isNotBlank() })
                                }
                                add(cleaned)
                            }.distinctBy { canonicalNumberKey(it) }
                            val serialized = updatedExtras.joinToString("|")
                            database.contactDao().updateAdditionalNumbers(current.id, serialized)
                            current = current.copy(additionalNumbers = serialized)
                            existingByNumberKey[numKey] = current
                        }

                        // Upgrade source metadata (Google > Phone > SIM) without duplicating rows
                        val existingSource = runCatching {
                            ContactAccountSource.valueOf(current.accountSource)
                        }.getOrDefault(ContactAccountSource.PHONE)
                        if (sourcePriority(primaryAccount.source) > sourcePriority(existingSource) ||
                            (current.accountName.isNullOrBlank() && !primaryAccount.accountName.isNullOrBlank())
                        ) {
                            val upgradedName = primaryAccount.accountName ?: current.accountName
                            database.contactDao().updateDetails(
                                id = current.id,
                                name = current.name,
                                phoneNumber = current.phoneNumber,
                                label = current.label,
                                email = current.email,
                                accountSource = primaryAccount.source.name,
                                accountName = upgradedName
                            )
                            current = current.copy(
                                accountSource = primaryAccount.source.name,
                                accountName = upgradedName
                            )
                        }

                        // Refresh missing contact photo on existing contacts
                        val currentPhotoMissing = current.photoCachePath.isNullOrBlank() ||
                            (!ContactPhotoCacheManager.isUserPickedPhoto(current.photoCachePath) &&
                                !java.io.File(current.photoCachePath).exists())
                        if (currentPhotoMissing && (photoUri != null || contactId != null)) {
                            val cached = cache.cacheFromContactPhoto(numKey, contactId, photoUri)
                            if (cached != null) {
                                database.contactDao().updatePhoto(
                                    id = current.id,
                                    avatarKey = current.avatarKey,
                                    cachePath = cached.localPath,
                                    source = PhotoSource.GOOGLE_PHOTOS_CACHED.name,
                                    updatedAt = now
                                )
                                database.photoSyncDao().upsertCache(
                                    PhotoCacheEntity(
                                        mediaItemId = "device_contact_$numKey",
                                        contactId = current.id,
                                        localPath = cached.localPath,
                                        sizeBytes = cached.sizeBytes,
                                        contentHash = cached.contentHash,
                                        syncedAtMillis = now
                                    )
                                )
                                current = current.copy(photoCachePath = cached.localPath)
                                cachedPhotos++
                            }
                        }

                        existingByGroupKey[groupKey] = current
                        for (num in entityNumbers(current)) {
                            val k = canonicalNumberKey(num)
                            if (k.isNotEmpty()) existingByNumberKey[k] = current
                        }
                        continue
                    }

                    seen++
                    val type = if (typeCol >= 0) cursor.getInt(typeCol) else ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    val label = when (type) {
                        ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> "Work"
                        ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> "Home"
                        else -> "Mobile"
                    }
                    val starred = starCol >= 0 && cursor.getInt(starCol) == 1

                    val cached = if (photoUri != null || contactId != null) {
                        cache.cacheFromContactPhoto(numKey, contactId, photoUri)
                    } else null

                    val newEntity = ContactEntity(
                        name = name,
                        phoneNumber = cleaned,
                        additionalNumbers = "",
                        label = label,
                        isFavorite = starred,
                        photoCachePath = cached?.localPath,
                        photoSource = if (cached != null) PhotoSource.GOOGLE_PHOTOS_CACHED.name else PhotoSource.NONE.name,
                        photoUpdatedAtMillis = if (cached != null) now else 0L,
                        accountSource = primaryAccount.source.name,
                        accountName = primaryAccount.accountName
                    )
                    val newId = database.contactDao().insert(newEntity)
                    val savedEntity = newEntity.copy(id = newId)
                    existingByGroupKey[groupKey] = savedEntity
                    existingByNumberKey[numKey] = savedEntity
                    inserted++

                    if (cached != null) {
                        database.photoSyncDao().upsertCache(
                            PhotoCacheEntity(
                                mediaItemId = "device_contact_$numKey",
                                contactId = newId,
                                localPath = cached.localPath,
                                sizeBytes = cached.sizeBytes,
                                contentHash = cached.contentHash,
                                syncedAtMillis = now
                            )
                        )
                        cachedPhotos++
                    }
                }
            }
        }

        return inserted to cachedPhotos
    }

    /**
     * Canonical signature used to catch exact duplicate call log entries even if formatted
     * with different country codes (`+91` vs `0`) or synced twice within a 5-second window.
     */
    fun callLogDedupeSignature(
        phoneNumber: String,
        direction: String,
        durationSeconds: Long,
        timestampMillis: Long
    ): String {
        val key = canonicalNumberKey(phoneNumber).ifEmpty { phoneNumber.trim() }
        val bucketMs = if (durationSeconds > 0L) 60_000L else 5_000L
        return "$key|$direction|$durationSeconds|${timestampMillis / bucketMs}"
    }

    /**
     * Checks whether two call log entries represent the same physical call (handles both
     * exact duplicate sync rows AND CallManager logging end-time vs system CallLog start-time).
     */
    fun areDuplicateCallLogs(
        phoneA: String,
        directionA: String,
        durationA: Long,
        timestampA: Long,
        phoneB: String,
        directionB: String,
        durationB: Long,
        timestampB: Long
    ): Boolean {
        val keyA = canonicalNumberKey(phoneA).ifEmpty { phoneA.trim() }
        val keyB = canonicalNumberKey(phoneB).ifEmpty { phoneB.trim() }
        if (keyA != keyB || directionA != directionB || durationA != durationB) return false
        val diff = kotlin.math.abs(timestampA - timestampB)
        if (diff <= 15_000L) return true
        // Real Telecom calls: CallManager logs at end-of-call while Android CallLog records start-of-call
        if (durationA > 0L) {
            val expectedShift = durationA * 1000L
            if (kotlin.math.abs(diff - expectedShift) <= 15_000L) return true
        }
        return false
    }

    /**
     * Removes duplicate call log rows already persisted in Room (e.g. from concurrent syncs),
     * keeping the richest record (recorded audio, blocked/spam flag, contact name, photo).
     */
    suspend fun deduplicateExistingCallLogs(database: SmartDialDatabase): Int {
        val all = database.callLogDao().getAll()
        if (all.size <= 1) return 0

        // Prefer richer rows as the keeper (recorded > blocked/spam > named > photo > older id)
        val sorted = all.sortedWith(
            compareByDescending<CallLogEntity> { it.isRecorded }
                .thenByDescending { it.isBlocked }
                .thenByDescending { it.isSpam }
                .thenByDescending { !it.contactName.isNullOrBlank() }
                .thenByDescending { !it.photoCachePath.isNullOrBlank() }
                .thenBy { it.id }
        )

        val keepersByKey = mutableMapOf<String, MutableList<CallLogEntity>>()
        val idsToDelete = mutableListOf<Long>()

        for (entry in sorted) {
            val key = canonicalNumberKey(entry.phoneNumber).ifEmpty { entry.phoneNumber.trim() }
            val bucket = keepersByKey.getOrPut(key) { mutableListOf() }
            val isDup = bucket.any { existing ->
                areDuplicateCallLogs(
                    existing.phoneNumber, existing.direction, existing.durationSeconds, existing.timestampMillis,
                    entry.phoneNumber, entry.direction, entry.durationSeconds, entry.timestampMillis
                )
            }
            if (isDup) {
                idsToDelete += entry.id
            } else {
                bucket += entry
            }
        }

        for (id in idsToDelete) {
            database.callLogDao().deleteById(id)
        }
        return idsToDelete.size
    }

    private suspend fun importCallLogs(
        context: Context,
        database: SmartDialDatabase,
        limit: Int,
        ignoreCallsBeforeMillis: Long = 0L
    ): Int {
        val existingLogs = database.callLogDao().getAll()
        val existingByKey = mutableMapOf<String, MutableList<CallLogEntity>>()
        for (log in existingLogs) {
            val k = canonicalNumberKey(log.phoneNumber).ifEmpty { log.phoneNumber.trim() }
            existingByKey.getOrPut(k) { mutableListOf() } += log
        }

        // Map ALL numbers (primary + additionalNumbers) to their contact entity
        val contactsByKey = mutableMapOf<String, ContactEntity>()
        for (entity in database.contactDao().getAll()) {
            for (num in entityNumbers(entity)) {
                val k = canonicalNumberKey(num)
                if (k.isNotEmpty() && !contactsByKey.containsKey(k)) {
                    contactsByKey[k] = entity
                }
            }
        }

        val toInsert = mutableListOf<CallLogEntity>()
        val projection = arrayOf(
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION
        )

        runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val numCol = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val typeCol = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val dateCol = cursor.getColumnIndex(CallLog.Calls.DATE)
                val durCol = cursor.getColumnIndex(CallLog.Calls.DURATION)

                while (cursor.moveToNext() && toInsert.size < limit) {
                    val rawNumber = cursor.getString(numCol)?.trim().orEmpty()
                    if (rawNumber.isEmpty()) continue
                    val timestamp = cursor.getLong(dateCol)
                    if (ignoreCallsBeforeMillis > 0L && timestamp <= ignoreCallsBeforeMillis) continue

                    val cleaned = cleanStoredNumber(rawNumber)
                    val key = canonicalNumberKey(cleaned).ifEmpty { cleaned }
                    val duration = cursor.getLong(durCol)
                    val direction = when (cursor.getInt(typeCol)) {
                        CallLog.Calls.INCOMING_TYPE -> CallDirection.INCOMING
                        CallLog.Calls.OUTGOING_TYPE -> CallDirection.OUTGOING
                        CallLog.Calls.MISSED_TYPE -> CallDirection.MISSED
                        // Declining/rejecting a call is NOT blocking the contact
                        CallLog.Calls.REJECTED_TYPE -> CallDirection.MISSED
                        CallLog.Calls.BLOCKED_TYPE -> CallDirection.BLOCKED
                        else -> CallDirection.INCOMING
                    }

                    val bucket = existingByKey.getOrPut(key) { mutableListOf() }
                    val alreadyExists = bucket.any { existing ->
                        areDuplicateCallLogs(
                            existing.phoneNumber, existing.direction, existing.durationSeconds, existing.timestampMillis,
                            cleaned, direction.name, duration, timestamp
                        )
                    }
                    if (alreadyExists) continue

                    val matchedContact = contactsByKey[key]
                    val cachedName = cursor.getString(nameCol)?.takeIf { it.isNotBlank() }
                        ?: matchedContact?.name
                    val entity = CallLogEntity(
                        contactName = cachedName,
                        phoneNumber = cleaned,
                        label = if (direction == CallDirection.BLOCKED) "Blocked" else (matchedContact?.label ?: "Mobile"),
                        direction = direction.name,
                        timestampMillis = timestamp,
                        durationSeconds = duration,
                        avatarKey = matchedContact?.avatarKey,
                        photoCachePath = matchedContact?.photoCachePath,
                        isBlocked = direction == CallDirection.BLOCKED
                    )
                    bucket += entity
                    toInsert += entity
                }
            }
        }

        if (toInsert.isNotEmpty()) {
            database.callLogDao().insertAll(toInsert)
        }
        return toInsert.size
    }
}
