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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DialerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SmartDialApp
    private val repository = app.repository
    private val prefsRepo = app.preferencesRepository
    private val photosRepo = app.googlePhotosRepository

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
        contacts
    ) { logs, allContacts ->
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
        logs.map { entry ->
            val key = DeviceTelephonySync.canonicalNumberKey(entry.phoneNumber)
            val contact = byKey[key]
            if (contact != null) {
                entry.copy(
                    contactName = entry.contactName ?: contact.name,
                    avatarKey = entry.avatarKey ?: contact.avatarKey,
                    photoCachePath = contact.photoCachePath ?: entry.photoCachePath
                )
            } else entry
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
            if (com.smartdial.app.telecom.PermissionHelper.isPermissionGranted(app, android.Manifest.permission.READ_CONTACTS) ||
                com.smartdial.app.telecom.PermissionHelper.isPermissionGranted(app, android.Manifest.permission.READ_CALL_LOG)
            ) {
                DeviceTelephonySync.syncFromDevice(
                    app,
                    app.database,
                    app.photoCacheManager
                )
                photosRepo.refreshCacheMetrics()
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
            repository.removeContactPhoto(contactId)
        }
    }

    fun blockNumber(phoneNumber: String, reason: String = "Number from a high-volume spam pool.") {
        viewModelScope.launch {
            repository.blockNumber(phoneNumber, reason)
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
        }
    }

    fun unmarkSpam(phoneNumber: String) {
        viewModelScope.launch {
            repository.unmarkSpam(phoneNumber)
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

    fun clearCallHistory() {
        viewModelScope.launch {
            repository.clearCallHistory()
        }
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
            val summary = DeviceTelephonySync.syncFromDevice(
                app,
                app.database,
                app.photoCacheManager
            )
            photosRepo.refreshCacheMetrics()
            val msg = if (summary.contactsImported > 0 || summary.callLogsImported > 0 || summary.photosCached > 0) {
                "Synced ${summary.contactsImported} contacts, ${summary.photosCached} photos & ${summary.callLogsImported} logs"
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
