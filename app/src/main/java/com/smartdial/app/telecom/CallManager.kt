package com.smartdial.app.telecom

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.VideoProfile
import com.smartdial.app.data.preferences.UserPreferencesRepository
import com.smartdial.app.data.repository.DialerRepository
import com.smartdial.app.domain.model.ActiveCallState
import com.smartdial.app.domain.model.AnnouncementLanguage
import com.smartdial.app.domain.model.AudioRoute
import com.smartdial.app.domain.model.CallDirection
import com.smartdial.app.domain.model.CallPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Centralized reactive call state machine supporting:
 * 1) Real Android Telecom calls bound through [SmartDialInCallService].
 * 2) Seamless interactive simulated calls so the full 5-frame answer transition,
 *    50%-blur bottom tray, recording indicator, spam banner, and Indian-language
 *    caller announcements can be exercised on any device.
 */
object CallManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _activeCall = MutableStateFlow(ActiveCallState())
    val activeCall: StateFlow<ActiveCallState> = _activeCall.asStateFlow()

    private var currentTelecomCall: Call? = null
    private var inCallService: SmartDialInCallService? = null
    private var appContext: Context? = null
    private var repository: DialerRepository? = null
    private var preferencesRepository: UserPreferencesRepository? = null
    private var recorderManager: CallRecorderManager? = null
    private var callerAnnouncer: CallerAnnouncer? = null

    val announcerStatusNote: StateFlow<String?>
        get() = callerAnnouncer?.lastStatusNote ?: MutableStateFlow(null)

    private var timerJob: Job? = null
    private var transitionJob: Job? = null
    private var callWasAnswered: Boolean = false
    private var recordingResultForLog: RecordingResult? = null
    private var savedRecordingDuration: Long = 0

    private val telecomCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            syncFromTelecomState(call, state)
        }
    }

    private fun syncCallNotification() {
        val ctx = inCallService ?: appContext ?: return
        CallNotificationManager.showOrUpdate(ctx, _activeCall.value, inCallService)
    }

    fun init(
        context: Context,
        repo: DialerRepository,
        prefsRepo: UserPreferencesRepository? = null
    ) {
        appContext = context.applicationContext
        repository = repo
        if (prefsRepo != null) preferencesRepository = prefsRepo
        if (recorderManager == null) {
            recorderManager = CallRecorderManager(context.applicationContext)
        }
        if (callerAnnouncer == null) {
            callerAnnouncer = CallerAnnouncer(context.applicationContext)
        }
    }

    fun stopAnnouncement() {
        callerAnnouncer?.stop()
        _activeCall.update { it.copy(announcingLanguageLabel = null) }
    }

    fun previewAnnouncement(language: AnnouncementLanguage, sampleName: String = "Sarah Jenkins") {
        callerAnnouncer?.announce(sampleName, language, isSpam = false)
    }

    private fun maybeAnnounceIncoming(callerName: String, isSpam: Boolean) {
        val prefsRepo = preferencesRepository ?: return
        scope.launch {
            val prefs = prefsRepo.preferencesFlow.first()
            if (!prefs.announceCallerName) return@launch
            if (isSpam && !prefs.announceSpamWarnings) return@launch
            val lang = prefs.announcementLanguage
            _activeCall.update { it.copy(announcingLanguageLabel = lang.nativeName) }
            callerAnnouncer?.announce(callerName, lang, isSpam)
        }
    }

    fun attachInCallService(service: SmartDialInCallService?) {
        inCallService = service
        if (service != null) {
            appContext = service.applicationContext
        }
    }

    fun onTelecomCallAdded(call: Call) {
        currentTelecomCall = call
        call.registerCallback(telecomCallback)
        callWasAnswered = false
        recordingResultForLog = null
        savedRecordingDuration = 0

        val rawNumber = call.details.handle?.schemeSpecificPart.orEmpty()
        val display = call.details.callerDisplayName?.takeIf { it.isNotBlank() }

        scope.launch {
            val contact = repository?.findContactByNumber(rawNumber)
            val spam = repository?.lookupSpam(rawNumber)
            val telecomState = getTelecomCallState(call)
            val initialPhase = when (telecomState) {
                Call.STATE_RINGING -> CallPhase.INCOMING
                Call.STATE_DIALING, Call.STATE_CONNECTING -> CallPhase.CONNECTING
                Call.STATE_ACTIVE -> CallPhase.CONNECTED
                Call.STATE_HOLDING -> CallPhase.ON_HOLD
                else -> CallPhase.INCOMING
            }
            val resolvedName = contact?.name ?: display ?: rawNumber.ifEmpty { "Unknown Caller" }
            _activeCall.value = ActiveCallState(
                callId = UUID.randomUUID().toString(),
                callerName = resolvedName,
                phoneNumber = contact?.phoneNumber ?: rawNumber.ifEmpty { "Private Number" },
                label = if (spam != null) "Suspected Spam" else (contact?.label ?: "Mobile"),
                avatarKey = contact?.avatarKey,
                photoCachePath = contact?.photoCachePath,
                phase = initialPhase,
                isOutgoing = telecomState == Call.STATE_DIALING || telecomState == Call.STATE_CONNECTING,
                isSpamWarning = spam != null,
                spamReason = spam?.reason,
                isSimulated = false
            )
            syncCallNotification()
            if (initialPhase == CallPhase.INCOMING) {
                maybeAnnounceIncoming(resolvedName, spam != null)
            } else if (initialPhase == CallPhase.CONNECTED) {
                callWasAnswered = true
                startCallTimer()
            }
        }
    }

    private fun getTelecomCallState(call: Call): Int =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            call.details.state
        } else {
            @Suppress("DEPRECATION")
            call.state
        }

    fun onTelecomCallRemoved(call: Call) {
        call.unregisterCallback(telecomCallback)
        if (currentTelecomCall == call) {
            currentTelecomCall = null
            finalizeCall()
        }
    }

    fun onAudioStateChanged(state: CallAudioState) {
        val route = when (state.route) {
            CallAudioState.ROUTE_SPEAKER -> AudioRoute.SPEAKER
            CallAudioState.ROUTE_BLUETOOTH -> AudioRoute.BLUETOOTH
            CallAudioState.ROUTE_WIRED_HEADSET -> AudioRoute.HEADSET
            else -> AudioRoute.EARPIECE
        }
        _activeCall.update {
            it.copy(
                isMuted = state.isMuted,
                isSpeakerOn = route == AudioRoute.SPEAKER,
                audioRoute = route
            )
        }
        syncCallNotification()
    }

    /**
     * Launches a simulated incoming call for testing the full UI/UX flow without a cellular SIM.
     */
    fun startSimulatedIncomingCall(
        callerName: String = "Sarah Jenkins",
        phoneNumber: String = "+1 (232) 556-7280",
        label: String = "Mobile",
        avatarKey: String? = "sarah",
        isSpam: Boolean = false,
        spamReason: String? = null
    ) {
        cancelJobs()
        callWasAnswered = false
        recordingResultForLog = null
        savedRecordingDuration = 0
        currentTelecomCall = null

        _activeCall.value = ActiveCallState(
            callId = UUID.randomUUID().toString(),
            callerName = callerName,
            phoneNumber = phoneNumber,
            label = if (isSpam) "Suspected Spam" else label,
            avatarKey = avatarKey,
            phase = CallPhase.INCOMING,
            isOutgoing = false,
            isSpamWarning = isSpam,
            spamReason = spamReason,
            isHdAudio = !isSpam,
            isSimulated = true
        )
        syncCallNotification()
        maybeAnnounceIncoming(callerName, isSpam)
    }

    /**
     * Places a real cellular call via [android.telecom.TelecomManager] when SmartDial holds
     * the default dialer role and `CALL_PHONE` permission on a telephony device; otherwise
     * falls back cleanly to an interactive simulated outgoing call.
     */
    @android.annotation.SuppressLint("MissingPermission")
    fun startOutgoingCall(
        phoneNumber: String,
        callerName: String? = null,
        label: String = "Mobile",
        avatarKey: String? = null,
        context: Context? = null
    ) {
        cancelJobs()
        stopAnnouncement()
        callWasAnswered = true
        recordingResultForLog = null
        savedRecordingDuration = 0
        currentTelecomCall = null

        if (context != null &&
            PermissionHelper.isDefaultDialer(context) &&
            PermissionHelper.isPermissionGranted(context, android.Manifest.permission.CALL_PHONE)
        ) {
            val placed = runCatching {
                val tm = context.getSystemService(Context.TELECOM_SERVICE) as android.telecom.TelecomManager
                val uri = android.net.Uri.fromParts("tel", phoneNumber.trim(), null)
                tm.placeCall(uri, android.os.Bundle())
            }.isSuccess
            if (placed) return
        }

        scope.launch {
            val resolved = if (callerName == null) repository?.findContactByNumber(phoneNumber) else null
            _activeCall.value = ActiveCallState(
                callId = UUID.randomUUID().toString(),
                callerName = callerName ?: resolved?.name ?: phoneNumber,
                phoneNumber = resolved?.phoneNumber ?: phoneNumber,
                label = resolved?.label ?: label,
                avatarKey = avatarKey ?: resolved?.avatarKey,
                photoCachePath = resolved?.photoCachePath,
                phase = CallPhase.CONNECTING,
                isOutgoing = true,
                isHdAudio = true,
                isSimulated = true
            )
            syncCallNotification()
            transitionJob = scope.launch {
                delay(900)
                _activeCall.update { it.copy(phase = CallPhase.CONNECTED) }
                syncCallNotification()
                startCallTimer()
            }
        }
    }

    /**
     * Plays the crisp 5-frame horizontal answer transition:
     * INCOMING (Frame 1) -> ANSWERING (Frame 2) -> MORPHING (Frame 3) -> CONNECTING (Frame 4) -> CONNECTED (Frame 5)
     */
    fun answerCall() {
        val current = _activeCall.value
        if (current.phase != CallPhase.INCOMING) return
        stopAnnouncement()
        callWasAnswered = true

        transitionJob?.cancel()
        transitionJob = scope.launch {
            // Frame 2: Answer Gesture / Ripple trail
            _activeCall.update { it.copy(phase = CallPhase.ANSWERING) }
            delay(280)

            // Answer underlying Telecom call if real
            currentTelecomCall?.answer(VideoProfile.STATE_AUDIO_ONLY)

            // Frame 3: Material You morph transition (photo shrinks to avatar, backdrop blurs)
            _activeCall.update { it.copy(phase = CallPhase.MORPHING) }
            delay(420)

            // Frame 4: Connection phase (tray slides up)
            _activeCall.update { it.copy(phase = CallPhase.CONNECTING) }
            syncCallNotification()
            delay(520)

            // Frame 5: Call Connected (timer starts)
            if (_activeCall.value.phase == CallPhase.CONNECTING) {
                _activeCall.update { it.copy(phase = CallPhase.CONNECTED) }
                syncCallNotification()
                startCallTimer()
            }
        }
    }

    fun declineOrEndCall() {
        stopAnnouncement()
        val state = _activeCall.value
        if (state.phase == CallPhase.IDLE) return

        val call = currentTelecomCall
        if (call != null) {
            if (state.phase == CallPhase.INCOMING) {
                call.reject(false, null)
            } else {
                call.disconnect()
            }
        }
        finalizeCall()
    }

    fun sendQuickReply(message: String) {
        _activeCall.update { it.copy(quickReplySent = message) }
        scope.launch {
            delay(650)
            declineOrEndCall()
        }
    }

    fun toggleMute() {
        val next = !_activeCall.value.isMuted
        inCallService?.setMuted(next)
        _activeCall.update { it.copy(isMuted = next) }
        syncCallNotification()
    }

    fun toggleSpeaker() {
        val next = !_activeCall.value.isSpeakerOn
        val route = if (next) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE
        @Suppress("DEPRECATION")
        inCallService?.setAudioRoute(route)
        _activeCall.update {
            it.copy(
                isSpeakerOn = next,
                audioRoute = if (next) AudioRoute.SPEAKER else AudioRoute.EARPIECE
            )
        }
        syncCallNotification()
    }

    fun toggleHold() {
        val next = !_activeCall.value.isOnHold
        val call = currentTelecomCall
        if (call != null) {
            if (next) call.hold() else call.unhold()
        }
        _activeCall.update {
            it.copy(
                isOnHold = next,
                phase = if (next) CallPhase.ON_HOLD else CallPhase.CONNECTED
            )
        }
        syncCallNotification()
    }

    fun toggleRecording() {
        val state = _activeCall.value
        if (state.isRecording) {
            val res = recorderManager?.stopRecording()
            if (res != null) {
                recordingResultForLog = res
                savedRecordingDuration = state.recordingSeconds.coerceAtLeast(1)
            }
            _activeCall.update { it.copy(isRecording = false) }
        } else {
            val res = recorderManager?.startRecording(state.phoneNumber)
            if (res != null) {
                recordingResultForLog = res
            }
            _activeCall.update {
                it.copy(
                    isRecording = true,
                    activeRecordingPath = res?.filePath
                )
            }
        }
        syncCallNotification()
    }

    fun addSecondCallDemo() {
        _activeCall.update { it.copy(hasSecondCall = !it.hasSecondCall) }
    }

    fun sendDtmf(digit: Char) {
        val call = currentTelecomCall
        if (call != null) {
            call.playDtmfTone(digit)
            scope.launch {
                delay(120)
                call.stopDtmfTone()
            }
        }
        playTone(digit)
        _activeCall.update { it.copy(dtmfDigits = (it.dtmfDigits + digit).takeLast(20)) }
    }

    fun blockCurrentCallerAndEnd() {
        val num = _activeCall.value.phoneNumber
        val reason = _activeCall.value.spamReason ?: "Blocked during incoming call"
        scope.launch {
            repository?.blockNumber(num, reason)
            declineOrEndCall()
        }
    }

    fun reportSpamAndEnd() {
        val num = _activeCall.value.phoneNumber
        val reason = _activeCall.value.spamReason ?: "Reported as spam during call"
        scope.launch {
            repository?.reportSpam(num, reason)
            declineOrEndCall()
        }
    }

    /**
     * Jumps directly to a specific animation frame (1..5) for visual inspection of the storyboard.
     */
    fun jumpToStoryboardFrame(frame: Int) {
        if (_activeCall.value.phase == CallPhase.IDLE) {
            startSimulatedIncomingCall()
        }
        transitionJob?.cancel()
        when (frame) {
            1 -> _activeCall.update { it.copy(phase = CallPhase.INCOMING) }
            2 -> _activeCall.update { it.copy(phase = CallPhase.ANSWERING) }
            3 -> _activeCall.update { it.copy(phase = CallPhase.MORPHING) }
            4 -> _activeCall.update { it.copy(phase = CallPhase.CONNECTING) }
            5 -> {
                callWasAnswered = true
                _activeCall.update { it.copy(phase = CallPhase.CONNECTED) }
                startCallTimer()
            }
        }
        syncCallNotification()
    }

    fun dismissEndedCall() {
        cancelJobs()
        _activeCall.value = ActiveCallState()
        syncCallNotification()
    }

    private fun syncFromTelecomState(call: Call, state: Int) {
        when (state) {
            Call.STATE_RINGING -> _activeCall.update { it.copy(phase = CallPhase.INCOMING) }
            Call.STATE_DIALING, Call.STATE_CONNECTING -> _activeCall.update { it.copy(phase = CallPhase.CONNECTING) }
            Call.STATE_ACTIVE -> {
                callWasAnswered = true
                _activeCall.update { it.copy(phase = CallPhase.CONNECTED, isOnHold = false) }
                startCallTimer()
            }
            Call.STATE_HOLDING -> _activeCall.update { it.copy(phase = CallPhase.ON_HOLD, isOnHold = true) }
            Call.STATE_DISCONNECTED -> {
                finalizeCall()
                return
            }
        }
        syncCallNotification()
    }

    private fun finalizeCall() {
        val state = _activeCall.value
        if (state.phase == CallPhase.IDLE || state.phase == CallPhase.ENDING) return

        cancelJobs()
        if (state.isRecording) {
            recordingResultForLog = recorderManager?.stopRecording() ?: recordingResultForLog
            savedRecordingDuration = state.recordingSeconds.coerceAtLeast(1)
        }

        _activeCall.update { it.copy(phase = CallPhase.ENDING, isRecording = false) }
        syncCallNotification()

        val direction = when {
            state.isSpamWarning && !callWasAnswered -> CallDirection.SPAM
            state.isOutgoing -> CallDirection.OUTGOING
            callWasAnswered -> CallDirection.INCOMING
            else -> CallDirection.MISSED
        }

        val recRes = recordingResultForLog
        val recDur = savedRecordingDuration
        scope.launch {
            repository?.logCall(
                contactName = state.callerName.takeIf { it.isNotBlank() && it != state.phoneNumber },
                phoneNumber = state.phoneNumber,
                label = state.label,
                direction = direction,
                durationSeconds = state.durationSeconds,
                avatarKey = state.avatarKey,
                isSpam = state.isSpamWarning,
                spamReason = state.spamReason,
                isBlocked = false,
                recordingPath = recRes?.filePath,
                recordingDurationSeconds = recDur,
                isSimulatedRecording = recRes?.isSimulated ?: false
            )
            delay(650)
            _activeCall.value = ActiveCallState()
            recordingResultForLog = null
            savedRecordingDuration = 0
        }
    }

    private fun startCallTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive) {
                delay(1000)
                _activeCall.update { state ->
                    if (state.phase == CallPhase.CONNECTED || state.phase == CallPhase.ON_HOLD) {
                        state.copy(
                            durationSeconds = state.durationSeconds + 1,
                            recordingSeconds = if (state.isRecording) state.recordingSeconds + 1 else state.recordingSeconds
                        )
                    } else {
                        state
                    }
                }
            }
        }
    }

    private fun cancelJobs() {
        timerJob?.cancel()
        transitionJob?.cancel()
    }

    fun playTone(digit: Char) {
        runCatching {
            val toneType = when (digit) {
                '0' -> ToneGenerator.TONE_DTMF_0
                '1' -> ToneGenerator.TONE_DTMF_1
                '2' -> ToneGenerator.TONE_DTMF_2
                '3' -> ToneGenerator.TONE_DTMF_3
                '4' -> ToneGenerator.TONE_DTMF_4
                '5' -> ToneGenerator.TONE_DTMF_5
                '6' -> ToneGenerator.TONE_DTMF_6
                '7' -> ToneGenerator.TONE_DTMF_7
                '8' -> ToneGenerator.TONE_DTMF_8
                '9' -> ToneGenerator.TONE_DTMF_9
                '*' -> ToneGenerator.TONE_DTMF_S
                '#' -> ToneGenerator.TONE_DTMF_P
                else -> return
            }
            val gen = ToneGenerator(AudioManager.STREAM_DTMF, 65)
            gen.startTone(toneType, 90)
            scope.launch {
                delay(130)
                gen.release()
            }
        }
    }
}
