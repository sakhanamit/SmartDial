package com.smartdial.app.domain.model

enum class ThemeStyle(val label: String, val subtitle: String) {
    LIGHT("Light", "Crisp white glassmorphic surface"),
    DARK_OLED("Dark OLED", "True black with high-contrast accents"),
    GRADIENT_AURORA("Gradient / Aurora", "Teal-to-lavender frosted glass"),
    MATERIAL_YOU("Minimalist Material You", "Adaptive pastel tonal palette")
}

enum class CallButtonLayout(val label: String, val subtitle: String) {
    SIDE_BY_SIDE("Side-by-Side Circular", "Classic circular Decline & Accept"),
    HORIZONTAL_SWIPE("Horizontal Swipe Slider", "Slide left/right to answer or decline"),
    VERTICAL_SWIPE("Vertical Swipe Up/Down", "Swipe up to accept, down to decline"),
    FLOATING_PILLS("Floating Pill Buttons", "Compact translucent floating pills")
}

enum class TrayBlurMode(val label: String, val subtitle: String) {
    TRAY_ONLY("Bottom Tray 50% Blur (Final)", "Sharp caller photo, blur confined to tray"),
    FULL_SCREEN("Full Screen 50% Blur", "Comparison mode with blurred backdrop")
}

enum class CallDirection {
    INCOMING,
    OUTGOING,
    MISSED,
    BLOCKED,
    SPAM
}

enum class CallHistoryFilter(val label: String) {
    ALL("All"),
    MISSED("Missed"),
    SPAM("Spam"),
    RECORDED("Recorded")
}

enum class CallPhase {
    IDLE,
    INCOMING,          // Frame 1: Initial state with pulsing ring around Accept
    ANSWERING,         // Frame 2: User initiated answer swipe/tap + ripple/trail
    MORPHING,          // Frame 3: Photo shrinks to circle, backdrop blurs, Decline fades
    CONNECTING,        // Frame 4: Status changes to Connecting..., tray slides up
    CONNECTED,         // Frame 5: Call is live, full tray revealed, timer running
    ON_HOLD,
    ENDING
}

enum class AudioRoute {
    EARPIECE,
    SPEAKER,
    BLUETOOTH,
    HEADSET
}

enum class ContactAccountSource(val label: String) {
    PHONE("Phone"),
    SIM("SIM"),
    GOOGLE("Google")
}

enum class ContactAccountFilter(val label: String) {
    ALL("All"),
    PHONE("Phone"),
    SIM("SIM"),
    GOOGLE("Google")
}

enum class PhotoSource {
    NONE,
    BUNDLED,
    GOOGLE_PHOTOS_CACHED
}

enum class PhotoSuggestionStatus {
    PENDING,
    APPLIED,
    DISMISSED
}

data class AccountFilterOption(
    val key: String,
    val label: String,
    val source: ContactAccountSource? = null,
    val accountName: String? = null
) {
    companion object {
        val ALL = AccountFilterOption(key = "ALL", label = "All")
        val PHONE = AccountFilterOption(key = "PHONE", label = "Phone", source = ContactAccountSource.PHONE)
        val SIM = AccountFilterOption(key = "SIM", label = "SIM", source = ContactAccountSource.SIM)
        fun forGoogleAccount(emailOrName: String) = AccountFilterOption(
            key = "GOOGLE:$emailOrName",
            label = emailOrName,
            source = ContactAccountSource.GOOGLE,
            accountName = emailOrName
        )
    }
}

data class Contact(
    val id: Long,
    val name: String,
    val phoneNumber: String,
    val additionalNumbers: List<String> = emptyList(),
    val label: String = "Mobile",
    val avatarKey: String? = null,
    val isFavorite: Boolean = false,
    val isBlocked: Boolean = false,
    val email: String? = null,
    val photoCachePath: String? = null,
    val photoSource: PhotoSource = PhotoSource.NONE,
    val photoUpdatedAtMillis: Long = 0L,
    val accountSource: ContactAccountSource = ContactAccountSource.PHONE,
    val accountName: String? = null
) {
    val allNumbers: List<String>
        get() = listOf(phoneNumber) + additionalNumbers
}

data class GooglePhotosMediaItem(
    val mediaItemId: String,
    val fileName: String,
    val description: String = "",
    val baseUrl: String? = null,
    val bundledKey: String? = null,
    val faceClusterLabel: String? = null,
    val widthPx: Int = 1080,
    val heightPx: Int = 1440,
    val capturedAtMillis: Long = 0L
)

data class PhotoSuggestion(
    val id: Long,
    val contactId: Long,
    val contactName: String,
    val mediaItemId: String,
    val previewKey: String? = null,
    val remoteUrl: String? = null,
    val cachedPreviewPath: String? = null,
    val confidenceScore: Float,
    val matchReason: String,
    val status: PhotoSuggestionStatus = PhotoSuggestionStatus.PENDING,
    val createdAtMillis: Long = 0L
)

data class PhotoSyncStatus(
    val isSyncing: Boolean = false,
    val isConnectedToAccount: Boolean = false,
    val isDemoMode: Boolean = true,
    val cachedPhotoCount: Int = 0,
    val cachedBytes: Long = 0L,
    val lastSyncedAtMillis: Long? = null,
    val statusMessage: String = "Ready to sync"
)

data class CallEntry(
    val id: Long,
    val contactName: String?,
    val phoneNumber: String,
    val label: String = "Mobile",
    val direction: CallDirection,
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

data class SpamInfo(
    val phoneNumber: String,
    val normalizedNumber: String,
    val reason: String,
    val isBlocked: Boolean,
    val reportCount: Int,
    val flaggedAtMillis: Long
)

data class CallRecording(
    val id: Long,
    val callLogId: Long,
    val phoneNumber: String,
    val contactName: String?,
    val filePath: String,
    val durationSeconds: Long,
    val createdAtMillis: Long,
    val isSimulated: Boolean = false
)

data class ActiveCallState(
    val callId: String = "",
    val callerName: String = "",
    val phoneNumber: String = "",
    val label: String = "Mobile",
    val avatarKey: String? = null,
    val photoCachePath: String? = null,
    val phase: CallPhase = CallPhase.IDLE,
    val isOutgoing: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isOnHold: Boolean = false,
    val isRecording: Boolean = false,
    val isHdAudio: Boolean = true,
    val audioRoute: AudioRoute = AudioRoute.EARPIECE,
    val durationSeconds: Long = 0,
    val recordingSeconds: Long = 0,
    val isSpamWarning: Boolean = false,
    val spamReason: String? = null,
    val dtmfDigits: String = "",
    val isSimulated: Boolean = false,
    val activeRecordingPath: String? = null,
    val hasSecondCall: Boolean = false,
    val quickReplySent: String? = null,
    val announcingLanguageLabel: String? = null
)

data class UserPreferences(
    val themeStyle: ThemeStyle = ThemeStyle.LIGHT,
    val buttonLayout: CallButtonLayout = CallButtonLayout.SIDE_BY_SIDE,
    val trayBlurMode: TrayBlurMode = TrayBlurMode.TRAY_ONLY,
    val autoBlockSpam: Boolean = true,
    val hapticFeedback: Boolean = true,
    val dtmfTones: Boolean = true,
    val googlePhotosAutoSync: Boolean = true,
    val googlePhotosWifiOnly: Boolean = true,
    val announceCallerName: Boolean = true,
    val announcementLanguage: AnnouncementLanguage = AnnouncementLanguage.HINDI,
    val announceSpamWarnings: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val callLogClearedAtMillis: Long = 0L,
    val customBlockedPrefixes: Set<String> = emptySet(),
    val communityBlocklistEnabled: Boolean = true,
    val blocklistLastUpdatedMillis: Long = 0L
)

data class T9MatchResult(
    val contact: Contact,
    val matchedNameRanges: List<IntRange> = emptyList(),
    val matchedNumberRanges: List<IntRange> = emptyList(),
    val score: Int = 0
)
