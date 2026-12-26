package com.smartdial.app.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smartdial.app.SmartDialApp
import com.smartdial.app.data.device.DeviceTelephonySync
import com.smartdial.app.data.local.ContactEntity
import com.smartdial.app.data.photos.ContactPhotoSyncWorker
import com.smartdial.app.domain.model.AccountFilterOption
import com.smartdial.app.domain.model.ActiveCallState
import com.smartdial.app.domain.model.AnnouncementLanguage
import com.smartdial.app.domain.model.CallButtonLayout
import com.smartdial.app.domain.model.CallEntry
import com.smartdial.app.domain.model.CallHistoryFilter
import com.smartdial.app.domain.model.CallRecording
import com.smartdial.app.domain.model.Contact
import com.smartdial.app.domain.model.ContactAccountSource
import com.smartdial.app.domain.model.PhotoSuggestion
import com.smartdial.app.domain.model.PhotoSuggestionStatus
import com.smartdial.app.domain.model.PhotoSyncStatus
import com.smartdial.app.domain.model.SpamInfo
import com.smartdial.app.domain.model.T9MatchResult
import com.smartdial.app.domain.model.ThemeStyle
import com.smartdial.app.domain.model.TrayBlurMode
import com.smartdial.app.domain.model.UserPreferences
import com.smartdial.app.domain.t9.T9Matcher
import com.smartdial.app.telecom.CallManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DialerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SmartDialApp
    private val repository = app.repository
    private val prefsRepo = app.preferencesRepository
    private val photosRepo = app.googlePhotosRepository
    private val blocklistManager = com.smartdial.app.data.spam.CommunityBlocklistManager(app)

    private val _blocklistEntryCount = MutableStateFlow(blocklistManager.cachedCount())
    val blocklistEntryCount: StateFlow<Int> = _blocklistEntryCount.asStateFlow()

    val photoSyncStatus: StateFlow<PhotoSyncStatus> = photosRepo.syncStatus

    val photoSuggestions: StateFlow<List<PhotoSuggestion>> = photosRepo.suggestions.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val pendingPhotoSuggestionsCount: StateFlow<Int> = photoSuggestions
        .map { list -> list.count { it.status == PhotoSuggestionStatus.PENDING } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        UserPreferences()
    )

    val contacts: StateFlow<List<Contact>> = repository.contacts.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val favorites: StateFlow<List<Contact>> = repository.favorites.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val allCallLogs: StateFlow<List<CallEntry>> = combine(
        repository.callLogs,
        contacts,
        repository.spamList
    ) { logs, allContacts, spamEntries ->
        // Index all numbers (primary + additionalNumbers) for matching avatars and names
        val byKey = mutableMapOf<String, Contact>()
        for (c in allContacts) {
            for (num in c.allNumbers) {
                val k = DeviceTelephonySync.canonicalNumberKey(num)
                if (k.isNotEmpty() && !byKey.containsKey(k)) {
                    byKey[k] = c
                }
            }
        }
        val spamByKey = mutableMapOf<String, SpamInfo>()
        for (s in spamEntries) {
            val k = DeviceTelephonySync.canonicalNumberKey(s.phoneNumber)
                .ifEmpty { DeviceTelephonySync.canonicalNumberKey(s.normalizedNumber) }
            if (k.isNotEmpty()) {
                val existing = spamByKey[k]
                if (existing == null || (s.isBlocked && !existing.isBlocked)) {
                    spamByKey[k] = s
                }
            }
        }
        logs.map { entry ->
            val key = DeviceTelephonySync.canonicalNumberKey(entry.phoneNumber)
            val contact = byKey[key]
            val spam = spamByKey[key]
            val base = if (contact != null) {
                entry.copy(
                    contactName = entry.contactName ?: contact.name,
                    avatarKey = entry.avatarKey ?: contact.avatarKey,
                    photoCachePath = contact.photoCachePath ?: entry.photoCachePath
                )
            } else entry
            if (spam != null) {
                base.copy(
                    isBlocked = base.isBlocked || spam.isBlocked,
                    isSpam = true,
                    spamReason = base.spamReason ?: spam.reason,
                    direction = if (spam.isBlocked) com.smartdial.app.domain.model.CallDirection.BLOCKED
                    else if (base.direction == com.smartdial.app.domain.model.CallDirection.BLOCKED) base.direction
                    else com.smartdial.app.domain.model.CallDirection.SPAM
                )
            } else base
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val spamList: StateFlow<List<SpamInfo>> = repository.spamList.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val recordings: StateFlow<List<CallRecording>> = repository.recordings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val activeCall: StateFlow<ActiveCallState> = CallManager.activeCall

    private val _selectedFilter = MutableStateFlow(CallHistoryFilter.ALL)
    val selectedFilter: StateFlow<CallHistoryFilter> = _selectedFilter.asStateFlow()

    val filteredCallLogs: StateFlow<List<CallEntry>> = combine(
        allCallLogs,
        _selectedFilter
    ) { logs, filter ->
        when (filter) {
            CallHistoryFilter.ALL -> logs
            CallHistoryFilter.MISSED -> logs.filter { it.direction.name == "MISSED" }
            CallHistoryFilter.SPAM -> logs.filter { it.isSpam || it.isBlocked }
            CallHistoryFilter.RECORDED -> logs.filter { it.isRecorded }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val topSpamBanner: StateFlow<CallEntry?> = allCallLogs.combine(_selectedFilter) { logs, _ ->
        logs.firstOrNull { it.isSpam || it.isBlocked }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _dialQuery = MutableStateFlow("")
    val dialQuery: StateFlow<String> = _dialQuery.asStateFlow()

    init {
        viewModelScope.launch {
            val prefs = runCatching { prefsRepo.preferencesFlow.first() }.getOrNull()
            val clearedAt = prefs?.callLogClearedAtMillis ?: 0L
            if (com.smartdial.app.telecom.PermissionHelper.isPermissionGranted(app, android.Manifest.permission.READ_CONTACTS) ||
                com.smartdial.app.telecom.PermissionHelper.isPermissionGranted(app, android.Manifest.permission.READ_CALL_LOG)
            ) {
                DeviceTelephonySync.syncFromDevice(
                    app,
                    app.database,
                    app.photoCacheManager,
                    ignoreCallsBeforeMillis = clearedAt
                )
                photosRepo.refreshCacheMetrics()
            } else {
                DeviceTelephonySync.deduplicateExistingContacts(app.database)
                DeviceTelephonySync.deduplicateExistingCallLogs(app.database)
            }
            if (prefs?.communityBlocklistEnabled != false) {
                val res = blocklistManager.syncIfStale(prefs?.blocklistLastUpdatedMillis ?: 0L)
                if (res != null) {
                    _blocklistEntryCount.value = res.entryCount
                    if (res.updated) {
                        prefsRepo.setBlocklistLastUpdatedMillis(System.currentTimeMillis())
                    }
                }
            }
        }
    }

    val t9Matches: StateFlow<List<T9MatchResult>> = combine(
        _dialQuery,
        contacts
    ) { query, allContacts ->
        if (query.isBlank()) emptyList() else T9Matcher.search(query, allContacts)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _contactSearch = MutableStateFlow("")
    val contactSearch: StateFlow<String> = _contactSearch.asStateFlow()

    private val _selectedAccountFilter = MutableStateFlow(AccountFilterOption.ALL)
    val selectedAccountFilter: StateFlow<AccountFilterOption> = _selectedAccountFilter.asStateFlow()

    /**
     * Dynamically exposes All, Phone, SIM, and one separate filter entry per Google account email
     * so users with 2+ Google accounts can inspect each account independently.
     */
    val availableAccountFilters: StateFlow<List<AccountFilterOption>> = contacts.map { all ->
        val googleAccounts = all
            .filter { it.accountSource == ContactAccountSource.GOOGLE }
            .map { it.accountName?.trim().takeUnless { name -> name.isNullOrEmpty() } ?: "Google" }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }

        buildList {
            add(AccountFilterOption.ALL)
            add(AccountFilterOption.PHONE)
            add(AccountFilterOption.SIM)
            googleAccounts.forEach { email ->
                add(AccountFilterOption.forGoogleAccount(email))
            }
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        listOf(AccountFilterOption.ALL, AccountFilterOption.PHONE, AccountFilterOption.SIM)
    )

    val accountFilterCounts: StateFlow<Map<String, Int>> = combine(
        contacts,
        availableAccountFilters
    ) { all, options ->
        options.associate { opt -> opt.key to all.count { matchesAccountFilter(it, opt) } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val filteredContacts: StateFlow<List<Contact>> = combine(
        _contactSearch,
        _selectedAccountFilter,
        contacts
    ) { query, option, all ->
        val bySource = all.filter { matchesAccountFilter(it, option) }
        if (query.isBlank()) bySource
        else {
            val cleanQueryDigits = T9Matcher.numericDigitsOnly(query)
            bySource.filter { contact ->
                contact.name.contains(query, ignoreCase = true) ||
                    contact.allNumbers.any { num ->
                        num.contains(query, ignoreCase = true) ||
                            (cleanQueryDigits.isNotEmpty() &&
                                T9Matcher.numericDigitsOnly(num).contains(cleanQueryDigits))
                    }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun matchesAccountFilter(contact: Contact, option: AccountFilterOption): Boolean {
        return when {
            option.source == null -> true
            option.source == ContactAccountSource.GOOGLE -> {
                if (contact.accountSource != ContactAccountSource.GOOGLE) return false
                val target = option.accountName?.trim().orEmpty()
                val actual = contact.accountName?.trim().takeUnless { it.isNullOrEmpty() } ?: "Google"
                target.isEmpty() || actual.equals(target, ignoreCase = true)
            }
            else -> contact.accountSource == option.source
        }
    }

    fun selectAccountFilter(filter: AccountFilterOption) {
        _selectedAccountFilter.value = filter
    }

    fun selectFilter(filter: CallHistoryFilter) {
        _selectedFilter.value = filter
    }

    fun appendDialDigit(digit: String) {
        val current = _dialQuery.value
        if (current.length < 18) {
            _dialQuery.value = current + digit
            if (preferences.value.dtmfTones && digit.length == 1) {
                CallManager.playTone(digit[0])
            }
        }
    }

    fun setDialQuery(query: String) {
        _dialQuery.value = query
    }

    fun backspaceDialDigit() {
        val current = _dialQuery.value
        if (current.isNotEmpty()) {
            _dialQuery.value = current.dropLast(1)
        }
    }

    fun clearDialQuery() {
        _dialQuery.value = ""
    }

    fun updateContactSearch(query: String) {
        _contactSearch.value = query
    }

    fun toggleFavorite(contact: Contact) {
        viewModelScope.launch {
            repository.toggleFavorite(contact.id, !contact.isFavorite)
        }
    }

    fun findContactByNumberSync(phoneNumber: String): Contact? {
        val key = DeviceTelephonySync.canonicalNumberKey(phoneNumber)
        if (key.isEmpty()) return null
        return contacts.value.firstOrNull { contact ->
            contact.allNumbers.any { DeviceTelephonySync.canonicalNumberKey(it) == key }
        }
    }

    fun addContact(
        name: String,
        phoneNumber: String,
        label: String = "Mobile",
        favorite: Boolean = false,
        accountSource: ContactAccountSource = ContactAccountSource.PHONE
    ) {
        if (name.isBlank() || phoneNumber.isBlank()) return
        viewModelScope.launch {
            app.database.contactDao().insert(
                ContactEntity(
                    name = name.trim(),
                    phoneNumber = DeviceTelephonySync.cleanStoredNumber(phoneNumber),
                    label = label.trim().ifEmpty { "Mobile" },
                    isFavorite = favorite,
                    accountSource = accountSource.name
                )
            )
        }
    }

    fun updateContactDetails(
        id: Long,
        name: String,
        phoneNumber: String,
        label: String,
        email: String?,
        accountSource: ContactAccountSource,
        accountName: String?
    ) {
        viewModelScope.launch {
            repository.updateContactDetails(id, name, phoneNumber, label, email, accountSource, accountName)
        }
    }

    fun assignPickedHdPhoto(contactId: Long, uri: Uri, onDone: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch {
            val ok = photosRepo.assignPickedHdPhoto(contactId, uri)
            onDone?.invoke(ok)
        }
    }

    fun assignCroppedHdPhoto(contactId: Long, bitmap: Bitmap, onDone: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch {
            val ok = photosRepo.assignCroppedHdPhoto(contactId, bitmap)
            onDone?.invoke(ok)
        }
    }

    fun removeContactPhoto(contactId: Long) {
        viewModelScope.launch {
            app.photoCacheManager.deletePickedPhotosForKey("id_$contactId")
            repository.removeContactPhoto(contactId)
        }
    }

    private fun syncSystemBlockState(phoneNumber: String, block: Boolean) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.N) return
        runCatching {
            if (!android.provider.BlockedNumberContract.canCurrentUserBlockNumbers(app)) return
            val resolver = app.contentResolver
            val targetKey = DeviceTelephonySync.canonicalNumberKey(phoneNumber)
            val cleaned = DeviceTelephonySync.cleanStoredNumber(phoneNumber)
            if (block) {
                if (cleaned.isNotBlank()) {
                    val values = android.content.ContentValues().apply {
                        put(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, cleaned)
                    }
                    resolver.insert(android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI, values)
                }
            } else {
                // Remove ALL matching entries from Android's system blocked list regardless of formatting
                val idsToDelete = mutableListOf<Long>()
                resolver.query(
                    android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                    arrayOf(
                        android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ID,
                        android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER,
                        android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_E164_NUMBER
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndex(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ID)
                    val origCol = cursor.getColumnIndex(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER)
                    val e164Col = cursor.getColumnIndex(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_E164_NUMBER)
                    while (cursor.moveToNext()) {
                        val orig = if (origCol >= 0) cursor.getString(origCol).orEmpty() else ""
                        val e164 = if (e164Col >= 0) cursor.getString(e164Col).orEmpty() else ""
                        if (targetKey.isNotEmpty() && (
                                DeviceTelephonySync.canonicalNumberKey(orig) == targetKey ||
                                    DeviceTelephonySync.canonicalNumberKey(e164) == targetKey
                                )
                        ) {
                            if (idCol >= 0) idsToDelete += cursor.getLong(idCol)
                        }
                    }
                }
                idsToDelete.forEach { id ->
                    resolver.delete(
                        android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                        "${android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ID} = ?",
                        arrayOf(id.toString())
                    )
                }
                if (cleaned.isNotBlank()) {
                    android.provider.BlockedNumberContract.unblock(app, cleaned)
                }
                if (phoneNumber.isNotBlank() && phoneNumber != cleaned) {
                    android.provider.BlockedNumberContract.unblock(app, phoneNumber)
                }
            }
        }
    }

    fun blockNumber(phoneNumber: String, reason: String = "Number from a high-volume spam pool.") {
        viewModelScope.launch {
            repository.blockNumber(phoneNumber, reason)
            syncSystemBlockState(phoneNumber, block = true)
        }
    }

    fun reportSpam(phoneNumber: String, reason: String = "Reported as spam by user.") {
        viewModelScope.launch {
            repository.reportSpam(phoneNumber, reason)
        }
    }

    fun unblockNumber(phoneNumber: String) {
        viewModelScope.launch {
            repository.unblockNumber(phoneNumber)
            syncSystemBlockState(phoneNumber, block = false)
        }
    }

    fun unmarkSpam(phoneNumber: String) {
        viewModelScope.launch {
            repository.unmarkSpam(phoneNumber)
            val stillBlocked = repository.lookupSpam(phoneNumber)?.isBlocked == true
            if (!stillBlocked) {
                syncSystemBlockState(phoneNumber, block = false)
            }
        }
    }

    fun deleteContact(id: Long) {
        viewModelScope.launch {
            repository.deleteContact(id)
        }
    }

    fun deleteCallLog(id: Long) {
        viewModelScope.launch {
            repository.deleteCallLog(id)
        }
    }

    fun clearCallHistory(onDone: (() -> Unit)? = null) {
        viewModelScope.launch {
            prefsRepo.setCallLogClearedAtMillis(System.currentTimeMillis())
            repository.clearCallHistory()
            onDone?.invoke()
        }
    }

    fun clearFilteredCallLogs(ids: List<Long>, onDone: (() -> Unit)? = null) {
        viewModelScope.launch {
            ids.forEach { repository.deleteCallLog(it) }
            onDone?.invoke()
        }
    }

    fun cleanDuplicateCallLogs(onDone: ((Int) -> Unit)? = null) {
        viewModelScope.launch {
            val removed = DeviceTelephonySync.deduplicateExistingCallLogs(app.database)
            onDone?.invoke(removed)
        }
    }

    fun deleteSelectedCallLogs(ids: List<Long>, deletedAllEntries: Boolean, onDone: (() -> Unit)? = null) {
        viewModelScope.launch {
            if (deletedAllEntries) {
                prefsRepo.setCallLogClearedAtMillis(System.currentTimeMillis())
                repository.clearCallHistory()
            } else {
                ids.forEach { repository.deleteCallLog(it) }
            }
            onDone?.invoke()
        }
    }

    fun setCommunityBlocklistEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setCommunityBlocklistEnabled(enabled) }
    }

    fun updateCommunityBlocklist(onDone: ((String) -> Unit)? = null) {
        viewModelScope.launch {
            val result = blocklistManager.forceSync()
            _blocklistEntryCount.value = result.entryCount
            if (result.updated) {
                prefsRepo.setBlocklistLastUpdatedMillis(System.currentTimeMillis())
            }
            onDone?.invoke(result.message)
        }
    }

    fun addBlockedPrefix(prefix: String) {
        viewModelScope.launch { prefsRepo.addBlockedPrefix(prefix) }
    }

    fun removeBlockedPrefix(prefix: String) {
        viewModelScope.launch { prefsRepo.removeBlockedPrefix(prefix) }
    }

    fun setThemeStyle(style: ThemeStyle) {
        viewModelScope.launch { prefsRepo.setThemeStyle(style) }
    }

    fun setButtonLayout(layout: CallButtonLayout) {
        viewModelScope.launch { prefsRepo.setButtonLayout(layout) }
    }

    fun setTrayBlurMode(mode: TrayBlurMode) {
        viewModelScope.launch { prefsRepo.setTrayBlurMode(mode) }
    }

    fun setAutoBlockSpam(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoBlockSpam(enabled) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setHapticFeedback(enabled) }
    }

    fun setDtmfTones(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDtmfTones(enabled) }
    }

    fun placeCall(number: String, name: String? = null, label: String = "Mobile", avatarKey: String? = null) {
        if (number.isBlank()) return
        CallManager.startOutgoingCall(number, name, label, avatarKey, context = app)
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            prefsRepo.setOnboardingCompleted(true)
            syncDeviceTelephony()
        }
    }

    fun syncDeviceTelephony(onDone: ((String) -> Unit)? = null) {
        viewModelScope.launch {
            val clearedAt = runCatching { prefsRepo.preferencesFlow.first().callLogClearedAtMillis }.getOrDefault(0L)
            val summary = DeviceTelephonySync.syncFromDevice(
                app,
                app.database,
                app.photoCacheManager,
                ignoreCallsBeforeMillis = clearedAt
            )
            photosRepo.refreshCacheMetrics()
            val totalDupes = summary.duplicatesRemoved + summary.callLogDuplicatesRemoved
            val msg = if (summary.contactsImported > 0 || summary.callLogsImported > 0 || summary.photosCached > 0 || totalDupes > 0) {
                buildString {
                    append("Synced ${summary.contactsImported} contacts, ${summary.photosCached} photos & ${summary.callLogsImported} logs")
                    if (totalDupes > 0) {
                        append(" (cleaned $totalDupes duplicates)")
                    }
                }
            } else {
                "Device contacts, photos & call log up to date"
            }
            onDone?.invoke(msg)
        }
    }

    fun simulateIncomingCall() {
        CallManager.startSimulatedIncomingCall(
            callerName = "Sarah Jenkins",
            phoneNumber = "+12325567280",
            label = "Mobile",
            avatarKey = "sarah",
            isSpam = false
        )
    }

    fun simulateSpamIncomingCall() {
        CallManager.startSimulatedIncomingCall(
            callerName = "Unknown Number",
            phoneNumber = "+12325567791",
            label = "Suspected Spam",
            avatarKey = null,
            isSpam = true,
            spamReason = "Number from a high-volume spam pool."
        )
    }

    fun syncGooglePhotosNow() {
        viewModelScope.launch {
            photosRepo.syncNow()
        }
    }

    fun applyPhotoSuggestion(suggestionId: Long) {
        viewModelScope.launch {
            photosRepo.applySuggestion(suggestionId)
        }
    }

    fun dismissPhotoSuggestion(suggestionId: Long) {
        viewModelScope.launch {
            photosRepo.dismissSuggestion(suggestionId)
        }
    }

    fun clearPhotoCache() {
        viewModelScope.launch {
            photosRepo.clearOfflineCache()
        }
    }

    fun setGooglePhotosAutoSync(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setGooglePhotosAutoSync(enabled)
            if (enabled) {
                ContactPhotoSyncWorker.schedulePeriodic(app, preferences.value.googlePhotosWifiOnly)
            } else {
                ContactPhotoSyncWorker.cancelPeriodic(app)
            }
        }
    }

    fun setGooglePhotosWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch {
            prefsRepo.setGooglePhotosWifiOnly(wifiOnly)
            if (preferences.value.googlePhotosAutoSync) {
                ContactPhotoSyncWorker.schedulePeriodic(app, wifiOnly)
            }
        }
    }

    val announcementStatusNote: StateFlow<String?> = CallManager.announcerStatusNote

    fun setAnnounceCallerName(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAnnounceCallerName(enabled) }
    }

    fun setAnnouncementLanguage(language: AnnouncementLanguage) {
        viewModelScope.launch { prefsRepo.setAnnouncementLanguage(language) }
    }

    fun setAnnounceSpamWarnings(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAnnounceSpamWarnings(enabled) }
    }

    fun previewAnnouncement(language: AnnouncementLanguage) {
        CallManager.previewAnnouncement(language)
    }
}
