package com.smartdial.app.data.repository

import com.smartdial.app.data.local.CallLogEntity
import com.smartdial.app.data.local.CallRecordingEntity
import com.smartdial.app.data.local.ContactEntity
import com.smartdial.app.data.local.SmartDialDatabase
import com.smartdial.app.data.local.SpamEntryEntity
import com.smartdial.app.data.spam.SpamBlocklistFeed
import com.smartdial.app.data.spam.SpamFeedEntry
import com.smartdial.app.data.spam.SpamFeedPrefix
import com.smartdial.app.domain.model.CallDirection
import com.smartdial.app.domain.model.CallEntry
import com.smartdial.app.domain.model.CallRecording
import com.smartdial.app.domain.model.Contact
import com.smartdial.app.domain.model.SpamInfo
import com.smartdial.app.domain.t9.T9Matcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DialerRepository(
    private val database: SmartDialDatabase,
    private val feedPrefixMatcher: ((String) -> SpamFeedPrefix?)? = null
) {

    val contacts: Flow<List<Contact>> = database.contactDao().observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val favorites: Flow<List<Contact>> = database.contactDao().observeFavorites().map { list ->
        list.map { it.toDomain() }
    }

    val callLogs: Flow<List<CallEntry>> = database.callLogDao().observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val spamList: Flow<List<SpamInfo>> = database.spamDao().observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val recordings: Flow<List<CallRecording>> = database.recordingDao().observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun toggleFavorite(contactId: Long, isFavorite: Boolean) {
        database.contactDao().setFavorite(contactId, isFavorite)
    }

    suspend fun addContact(name: String, phoneNumber: String, label: String = "Mobile", favorite: Boolean = false) {
        database.contactDao().insert(
            ContactEntity(
                name = name.trim(),
                phoneNumber = phoneNumber.trim(),
                label = label,
                isFavorite = favorite
            )
        )
    }

    suspend fun logCall(
        contactName: String?,
        phoneNumber: String,
        label: String,
        direction: CallDirection,
        durationSeconds: Long,
        avatarKey: String? = null,
        isSpam: Boolean = false,
        spamReason: String? = null,
        isBlocked: Boolean = false,
        recordingPath: String? = null,
        recordingDurationSeconds: Long = 0,
        isSimulatedRecording: Boolean = false
    ): Long {
        val now = System.currentTimeMillis()
        val callLogId = database.callLogDao().insert(
            CallLogEntity(
                contactName = contactName,
                phoneNumber = phoneNumber,
                label = label,
                direction = direction.name,
                timestampMillis = now,
                durationSeconds = durationSeconds,
                avatarKey = avatarKey,
                isSpam = isSpam,
                spamReason = spamReason,
                isBlocked = isBlocked,
                isRecorded = recordingPath != null,
                recordingDurationSeconds = recordingDurationSeconds
            )
        )
        if (recordingPath != null) {
            val recId = database.recordingDao().insert(
                CallRecordingEntity(
                    callLogId = callLogId,
                    phoneNumber = phoneNumber,
                    contactName = contactName,
                    filePath = recordingPath,
                    durationSeconds = recordingDurationSeconds,
                    createdAtMillis = now,
                    isSimulated = isSimulatedRecording
                )
            )
            database.callLogDao().attachRecording(callLogId, recId, recordingDurationSeconds)
        }
        return callLogId
    }

    suspend fun blockNumber(phoneNumber: String, reason: String = "Manually blocked by user") {
        val normalized = normalizeNumber(phoneNumber)
        val existing = database.spamDao().findByNormalized(normalized)
        if (existing != null) {
            database.spamDao().update(
                existing.copy(
                    isBlocked = true,
                    reason = reason,
                    flaggedAtMillis = System.currentTimeMillis(),
                    source = SpamBlocklistFeed.SOURCE_USER
                )
            )
        } else {
            database.spamDao().upsert(
                SpamEntryEntity(
                    phoneNumber = phoneNumber,
                    normalizedNumber = normalized,
                    reason = reason,
                    isBlocked = true,
                    reportCount = 1,
                    flaggedAtMillis = System.currentTimeMillis(),
                    source = SpamBlocklistFeed.SOURCE_USER
                )
            )
        }
        database.contactDao().setBlockedByNumber(phoneNumber, true)
        database.callLogDao().markNumberAsSpam(
            phoneNumber = phoneNumber,
            blocked = true,
            isSpam = true,
            reason = reason,
            direction = CallDirection.BLOCKED.name
        )
    }

    suspend fun reportSpam(phoneNumber: String, reason: String = "Reported as spam by user") {
        val normalized = normalizeNumber(phoneNumber)
        val existing = database.spamDao().findByNormalized(normalized)
        if (existing != null) {
            database.spamDao().update(
                existing.copy(
                    reportCount = existing.reportCount + 1,
                    reason = reason,
                    flaggedAtMillis = System.currentTimeMillis(),
                    source = SpamBlocklistFeed.SOURCE_USER
                )
            )
        } else {
            database.spamDao().upsert(
                SpamEntryEntity(
                    phoneNumber = phoneNumber,
                    normalizedNumber = normalized,
                    reason = reason,
                    isBlocked = false,
                    reportCount = 1,
                    flaggedAtMillis = System.currentTimeMillis(),
                    source = SpamBlocklistFeed.SOURCE_USER
                )
            )
        }
        database.callLogDao().markNumberAsSpam(
            phoneNumber = phoneNumber,
            blocked = existing?.isBlocked ?: false,
            isSpam = true,
            reason = reason,
            direction = CallDirection.SPAM.name
        )
    }

    suspend fun unblockNumber(phoneNumber: String) {
        val normalized = normalizeNumber(phoneNumber)
        val targetKey = canonicalKey(normalized)
        val existing = database.spamDao().findByNormalized(normalized)
        if (existing != null) {
            // Preserve user allow-override so future remote feed syncs never re-block it.
            database.spamDao().update(
                existing.copy(
                    isBlocked = false,
                    source = SpamBlocklistFeed.SOURCE_USER_ALLOWED,
                    flaggedAtMillis = System.currentTimeMillis()
                )
            )
        } else {
            database.spamDao().upsert(
                SpamEntryEntity(
                    phoneNumber = phoneNumber,
                    normalizedNumber = normalized,
                    reason = "Allowed by user",
                    isBlocked = false,
                    reportCount = 0,
                    flaggedAtMillis = System.currentTimeMillis(),
                    source = SpamBlocklistFeed.SOURCE_USER_ALLOWED
                )
            )
        }
        // Clear matching contacts and call log rows across all formatting variants (+91 / 0 / hyphens)
        database.contactDao().setBlockedByNumber(phoneNumber, false)
        database.callLogDao().clearSpamAndBlock(phoneNumber)
        if (targetKey.isNotEmpty()) {
            database.contactDao().getAll()
                .filter { canonicalKey(normalizeNumber(it.phoneNumber)) == targetKey }
                .forEach { database.contactDao().setBlockedByNumber(it.phoneNumber, false) }
            database.callLogDao().getAll()
                .filter { (it.isBlocked || it.isSpam) && canonicalKey(normalizeNumber(it.phoneNumber)) == targetKey }
                .map { it.phoneNumber }
                .distinct()
                .forEach { database.callLogDao().clearSpamAndBlock(it) }
        }
    }

    suspend fun unmarkSpam(phoneNumber: String) {
        val normalized = normalizeNumber(phoneNumber)
        val targetKey = canonicalKey(normalized)
        val existing = database.spamDao().findByNormalized(normalized)
        if (existing != null && existing.isBlocked) {
            database.callLogDao().clearSpamKeepBlocked(phoneNumber)
        } else if (existing != null) {
            database.spamDao().update(
                existing.copy(
                    isBlocked = false,
                    source = SpamBlocklistFeed.SOURCE_USER_ALLOWED,
                    flaggedAtMillis = System.currentTimeMillis()
                )
            )
            database.callLogDao().clearSpamAndBlock(phoneNumber)
        } else {
            database.spamDao().upsert(
                SpamEntryEntity(
                    phoneNumber = phoneNumber,
                    normalizedNumber = normalized,
                    reason = "Allowed by user",
                    isBlocked = false,
                    reportCount = 0,
                    flaggedAtMillis = System.currentTimeMillis(),
                    source = SpamBlocklistFeed.SOURCE_USER_ALLOWED
                )
            )
            database.callLogDao().clearSpamAndBlock(phoneNumber)
        }
        if (targetKey.isNotEmpty() && existing?.isBlocked != true) {
            database.callLogDao().getAll()
                .filter { it.isSpam && canonicalKey(normalizeNumber(it.phoneNumber)) == targetKey }
                .map { it.phoneNumber }
                .distinct()
                .forEach { database.callLogDao().clearSpamAndBlock(it) }
        }
    }

    /**
     * Merges entries from the self-hosted `spam_list.json` feed into Room.
     * Never overwrites manual user entries (`USER`) or overrides (`USER_ALLOWED`).
     */
    suspend fun syncRemoteBlocklist(entries: List<SpamFeedEntry>) {
        val now = System.currentTimeMillis()
        val incomingKeys = entries.map { it.normalizedNumber }.toSet()

        // Remove stale entries previously added by the remote feed
        val existingFeedRows = database.spamDao().getRemoteFeedEntries()
        existingFeedRows.forEach { row ->
            if (row.normalizedNumber !in incomingKeys) {
                database.spamDao().remove(row.normalizedNumber)
            }
        }

        // Insert or update feed entries without touching USER or USER_ALLOWED rows
        entries.forEach { entry ->
            val existing = database.spamDao().findByNormalized(entry.normalizedNumber)
            if (!SpamBlocklistFeed.canOverwriteSource(existing?.source)) {
                return@forEach
            }
            if (existing != null) {
                database.spamDao().update(
                    existing.copy(
                        phoneNumber = entry.number,
                        reason = entry.reason,
                        isBlocked = entry.block,
                        flaggedAtMillis = now,
                        source = SpamBlocklistFeed.SOURCE_REMOTE_FEED
                    )
                )
            } else {
                database.spamDao().upsert(
                    SpamEntryEntity(
                        phoneNumber = entry.number,
                        normalizedNumber = entry.normalizedNumber,
                        reason = entry.reason,
                        isBlocked = entry.block,
                        reportCount = 1,
                        flaggedAtMillis = now,
                        source = SpamBlocklistFeed.SOURCE_REMOTE_FEED
                    )
                )
            }
        }
    }

    suspend fun lookupSpam(phoneNumber: String): SpamInfo? {
        val normalized = normalizeNumber(phoneNumber)
        val targetKey = canonicalKey(normalized)
        val entity = database.spamDao().findByNormalized(normalized)
        if (entity != null) {
            if (entity.source == SpamBlocklistFeed.SOURCE_USER_ALLOWED) {
                return null
            }
            return entity.toDomain()
        }

        // Respect USER_ALLOWED overrides across formatting variants (+91 / 0 / hyphens)
        if (targetKey.isNotEmpty() &&
            database.spamDao().getAllowedEntries().any { canonicalKey(it.normalizedNumber) == targetKey }
        ) {
            return null
        }

        // Match cached prefix rules from the self-hosted spam_list.json feed
        val prefixMatch = feedPrefixMatcher?.invoke(phoneNumber)
        if (prefixMatch != null) {
            return SpamInfo(
                phoneNumber = phoneNumber,
                normalizedNumber = normalized,
                reason = prefixMatch.reason,
                isBlocked = prefixMatch.block,
                reportCount = 1,
                flaggedAtMillis = System.currentTimeMillis()
            )
        }

        // Heuristic fallback for known high-volume toll-free / spam pool prefixes
        if (normalized.endsWith("7791") || normalized.contains("5550199")) {
            return SpamInfo(
                phoneNumber = phoneNumber,
                normalizedNumber = normalized,
                reason = "Number from a high-volume spam pool.",
                isBlocked = false,
                reportCount = 24,
                flaggedAtMillis = System.currentTimeMillis()
            )
        }
        return null
    }

    suspend fun findContactByNumber(phoneNumber: String): Contact? {
        val target = normalizeNumber(phoneNumber)
        if (target.isEmpty()) return null
        val targetKey = if (target.length > 10) target.takeLast(10) else target
        return database.contactDao().getAll().firstOrNull { entity ->
            val numbers = buildList {
                add(entity.phoneNumber)
                if (entity.additionalNumbers.isNotBlank()) {
                    addAll(entity.additionalNumbers.split("|").filter { it.isNotBlank() })
                }
            }
            numbers.any { num ->
                val candidate = normalizeNumber(num)
                val candidateKey = if (candidate.length > 10) candidate.takeLast(10) else candidate
                candidate == target || candidateKey == targetKey ||
                    (target.length >= 7 && candidate.endsWith(target.takeLast(7)))
            }
        }?.toDomain()
    }

    suspend fun updateContactDetails(
        id: Long,
        name: String,
        phoneNumber: String,
        label: String,
        email: String?,
        accountSource: com.smartdial.app.domain.model.ContactAccountSource,
        accountName: String?
    ) {
        database.contactDao().updateDetails(
            id = id,
            name = name.trim(),
            phoneNumber = com.smartdial.app.data.device.DeviceTelephonySync.cleanStoredNumber(phoneNumber),
            label = label.trim().ifEmpty { "Mobile" },
            email = email?.trim()?.takeIf { it.isNotEmpty() },
            accountSource = accountSource.name,
            accountName = accountName?.trim()?.takeIf { it.isNotEmpty() }
        )
    }

    suspend fun updateContactPhotoPath(
        id: Long,
        cachePath: String,
        source: com.smartdial.app.domain.model.PhotoSource = com.smartdial.app.domain.model.PhotoSource.GOOGLE_PHOTOS_CACHED
    ) {
        database.contactDao().updatePhoto(
            id = id,
            avatarKey = null,
            cachePath = cachePath,
            source = source.name,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun removeContactPhoto(id: Long) {
        database.contactDao().updatePhoto(
            id = id,
            avatarKey = null,
            cachePath = null,
            source = com.smartdial.app.domain.model.PhotoSource.NONE.name,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun deleteContact(id: Long) {
        database.contactDao().deleteById(id)
    }

    suspend fun deleteCallLog(id: Long) {
        database.callLogDao().deleteById(id)
    }

    suspend fun clearCallHistory() {
        database.callLogDao().clearAll()
    }

    suspend fun ensureSeeded() {
        SmartDialDatabase.seedIfEmpty(database)
    }

    companion object {
        fun normalizeNumber(phone: String): String = T9Matcher.numericDigitsOnly(phone)

        fun canonicalKey(digits: String): String =
            if (digits.length > 10) digits.takeLast(10) else digits
    }
}

private fun ContactEntity.toDomain() = Contact(
    id = id,
    name = name,
    phoneNumber = phoneNumber,
    additionalNumbers = additionalNumbers.split("|").map { it.trim() }.filter { it.isNotEmpty() },
    label = label,
    avatarKey = avatarKey,
    isFavorite = isFavorite,
    isBlocked = isBlocked,
    email = email,
    photoCachePath = photoCachePath,
    photoSource = runCatching { com.smartdial.app.domain.model.PhotoSource.valueOf(photoSource) }
        .getOrDefault(com.smartdial.app.domain.model.PhotoSource.NONE),
    photoUpdatedAtMillis = photoUpdatedAtMillis,
    accountSource = runCatching { com.smartdial.app.domain.model.ContactAccountSource.valueOf(accountSource) }
        .getOrDefault(com.smartdial.app.domain.model.ContactAccountSource.PHONE),
    accountName = accountName
)

private fun CallLogEntity.toDomain() = CallEntry(
    id = id,
    contactName = contactName,
    phoneNumber = phoneNumber,
    label = label,
    direction = runCatching { CallDirection.valueOf(direction) }.getOrDefault(CallDirection.INCOMING),
    timestampMillis = timestampMillis,
    durationSeconds = durationSeconds,
    avatarKey = avatarKey,
    photoCachePath = photoCachePath,
    isSpam = isSpam,
    spamReason = spamReason,
    isBlocked = isBlocked,
    isRecorded = isRecorded,
    recordingId = recordingId,
    recordingDurationSeconds = recordingDurationSeconds
)

private fun SpamEntryEntity.toDomain() = SpamInfo(
    phoneNumber = phoneNumber,
    normalizedNumber = normalizedNumber,
    reason = reason,
    isBlocked = isBlocked,
    reportCount = reportCount,
    flaggedAtMillis = flaggedAtMillis
)

private fun CallRecordingEntity.toDomain() = CallRecording(
    id = id,
    callLogId = callLogId,
    phoneNumber = phoneNumber,
    contactName = contactName,
    filePath = filePath,
    durationSeconds = durationSeconds,
    createdAtMillis = createdAtMillis,
    isSimulated = isSimulated
)
