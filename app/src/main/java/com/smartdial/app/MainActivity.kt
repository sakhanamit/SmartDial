package com.smartdial.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartdial.app.domain.model.CallPhase
import com.smartdial.app.domain.model.ThemeStyle
import com.smartdial.app.telecom.PermissionHelper
import com.smartdial.app.ui.components.DialerTab
import com.smartdial.app.ui.components.SmartDialBottomBar
import com.smartdial.app.ui.screens.CallScreen
import com.smartdial.app.ui.screens.ContactCardSheet
import com.smartdial.app.ui.screens.ContactsScreen
import com.smartdial.app.ui.screens.DialerScreen
import com.smartdial.app.ui.screens.FavoritesScreen
import com.smartdial.app.ui.screens.GooglePhotosSheet
import com.smartdial.app.ui.screens.OnboardingScreen
import com.smartdial.app.ui.screens.OnboardingStep
import com.smartdial.app.ui.screens.RecentsScreen
import com.smartdial.app.ui.screens.SettingsSheet
import com.smartdial.app.ui.theme.LocalSmartDialColors
import com.smartdial.app.ui.theme.SmartDialTheme
import com.smartdial.app.ui.viewmodel.DialerViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: DialerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDialIntent(intent)

        setContent {
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val isDark = preferences.themeStyle == ThemeStyle.DARK_OLED
            SideEffect {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }
            SmartDialTheme(themeStyle = preferences.themeStyle) {
                SmartDialRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDialIntent(intent)
    }

    private fun handleDialIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "tel") {
            val number = data.schemeSpecificPart.orEmpty()
                .filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
                .take(32)
            if (number.isNotEmpty()) {
                viewModel.setDialQuery(number)
            }
        }
    }
}

@Composable
private fun SmartDialRoot(viewModel: DialerViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val customColors = LocalSmartDialColors.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()

    // Live check for default dialer status & mandatory permissions
    var resumeTick by remember { mutableIntStateOf(0) }
    var unlockedWithoutRoleOnNonTelephony by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val dialerRoleAvailable = remember { PermissionHelper.isDialerRoleAvailable(context) }
    val isDefaultDialer = remember(resumeTick) { PermissionHelper.isDefaultDialer(context) }
    val hasMandatoryPerms = remember(resumeTick) { PermissionHelper.areMandatoryPermissionsGranted(context) }

    val gatePassed = (isDefaultDialer || (!dialerRoleAvailable && unlockedWithoutRoleOnNonTelephony)) &&
        (hasMandatoryPerms || preferences.onboardingCompleted)

    if (!gatePassed || (!preferences.onboardingCompleted && !isDefaultDialer)) {
        val initialStep = when {
            preferences.onboardingCompleted && !hasMandatoryPerms -> OnboardingStep.PERMISSIONS
            preferences.onboardingCompleted && !isDefaultDialer -> OnboardingStep.DEFAULT_DIALER
            hasMandatoryPerms && !isDefaultDialer -> OnboardingStep.DEFAULT_DIALER
            else -> OnboardingStep.WELCOME
        }
        OnboardingScreen(
            initialStep = initialStep,
            onCompleted = {
                if (!dialerRoleAvailable) {
                    unlockedWithoutRoleOnNonTelephony = true
                }
                resumeTick++
                viewModel.completeOnboarding()
            }
        )
        return
    }

    val filteredLogs by viewModel.filteredCallLogs.collectAsStateWithLifecycle()
    val topSpam by viewModel.topSpamBanner.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val contacts by viewModel.filteredContacts.collectAsStateWithLifecycle()
    val allContacts by viewModel.contacts.collectAsStateWithLifecycle()
    val availableAccountFilters by viewModel.availableAccountFilters.collectAsStateWithLifecycle()
    val accountFilterCounts by viewModel.accountFilterCounts.collectAsStateWithLifecycle()
    val selectedAccountFilter by viewModel.selectedAccountFilter.collectAsStateWithLifecycle()
    val contactSearch by viewModel.contactSearch.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val dialQuery by viewModel.dialQuery.collectAsStateWithLifecycle()
    val t9Matches by viewModel.t9Matches.collectAsStateWithLifecycle()
    val activeCall by viewModel.activeCall.collectAsStateWithLifecycle()
    val photoSyncStatus by viewModel.photoSyncStatus.collectAsStateWithLifecycle()
    val photoSuggestions by viewModel.photoSuggestions.collectAsStateWithLifecycle()
    val pendingSuggestionsCount by viewModel.pendingPhotoSuggestionsCount.collectAsStateWithLifecycle()
    val announcementStatusNote by viewModel.announcementStatusNote.collectAsStateWithLifecycle()
    val spamList by viewModel.spamList.collectAsStateWithLifecycle()
    val blocklistEntryCount by viewModel.blocklistEntryCount.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(DialerTab.RECENTS) }
    var showSettings by remember { mutableStateOf(false) }
    var showGooglePhotos by remember { mutableStateOf(false) }
    var selectedContactCardId by remember { mutableStateOf<Long?>(null) }
    var unsavedAvatarNumber by remember { mutableStateOf<Pair<String, String?>?>(null) }

    val selectedContact = selectedContactCardId?.let { id ->
        allContacts.firstOrNull { it.id == id }
    }

    fun openContactCardForEntry(entry: com.smartdial.app.domain.model.CallEntry) {
        val match = viewModel.findContactByNumberSync(entry.phoneNumber)
        if (match != null) {
            selectedContactCardId = match.id
        } else {
            unsavedAvatarNumber = entry.phoneNumber to entry.contactName
        }
    }

    val backgroundModifier = if (customColors.screenGradient != null) {
        Modifier
            .fillMaxSize()
            .background(customColors.screenGradient)
    } else {
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    }

    Box(modifier = backgroundModifier) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                SmartDialBottomBar(
                    currentTab = if (showSettings) DialerTab.SETTINGS else currentTab,
                    onSelectTab = { tab ->
                        if (tab == DialerTab.SETTINGS) {
                            showSettings = true
                        } else {
                            showSettings = false
                            currentTab = tab
                        }
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (currentTab) {
                    DialerTab.RECENTS -> RecentsScreen(
                        callLogs = filteredLogs,
                        topSpamEntry = topSpam,
                        selectedFilter = selectedFilter,
                        onSelectFilter = viewModel::selectFilter,
                        onCallBack = { entry ->
                            viewModel.placeCall(
                                number = entry.phoneNumber,
                                name = entry.contactName,
                                label = entry.label,
                                avatarKey = entry.avatarKey
                            )
                        },
                        onBlockNumber = { number, reason ->
                            viewModel.blockNumber(number, reason)
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val res = snackbarHostState.showSnackbar(
                                    message = "Blocked ${com.smartdial.app.ui.components.stripPhoneHyphens(number)}",
                                    actionLabel = "Undo",
                                    duration = androidx.compose.material3.SnackbarDuration.Long
                                )
                                if (res == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                    viewModel.unblockNumber(number)
                                }
                            }
                        },
                        onReportSpam = { number, reason ->
                            viewModel.reportSpam(number, reason)
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val res = snackbarHostState.showSnackbar(
                                    message = "Marked ${com.smartdial.app.ui.components.stripPhoneHyphens(number)} as spam",
                                    actionLabel = "Undo",
                                    duration = androidx.compose.material3.SnackbarDuration.Long
                                )
                                if (res == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                    viewModel.unmarkSpam(number)
                                }
                            }
                        },
                        onUnblockNumber = { number ->
                            viewModel.unblockNumber(number)
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar("Unblocked ${com.smartdial.app.ui.components.stripPhoneHyphens(number)}")
                            }
                        },
                        onUnmarkSpam = { number ->
                            viewModel.unmarkSpam(number)
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar("Removed spam flag for ${com.smartdial.app.ui.components.stripPhoneHyphens(number)}")
                            }
                        },
                        onDeleteLog = viewModel::deleteCallLog,
                        onDeleteSelectedLogs = { ids, deletedAll ->
                            viewModel.deleteSelectedCallLogs(ids, deletedAll) {
                                scope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar(
                                        if (deletedAll) "Call history cleared"
                                        else "Deleted ${ids.size} ${if (ids.size == 1) "entry" else "entries"}"
                                    )
                                }
                            }
                        },
                        onSimulateIncomingCall = viewModel::simulateIncomingCall,
                        onSimulateSpamCall = viewModel::simulateSpamIncomingCall,
                        onOpenSettings = { showSettings = true },
                        onAvatarClick = { entry -> openContactCardForEntry(entry) }
                    )

                    DialerTab.CONTACTS -> ContactsScreen(
                        contacts = contacts,
                        availableAccountFilters = availableAccountFilters,
                        allContactsCountByFilter = accountFilterCounts,
                        searchQuery = contactSearch,
                        selectedAccountFilter = selectedAccountFilter,
                        onSelectAccountFilter = viewModel::selectAccountFilter,
                        onOpenSettings = { showSettings = true },
                        onSearchChange = viewModel::updateContactSearch,
                        onOpenContactCard = { c -> selectedContactCardId = c.id },
                        onCallContact = { c ->
                            viewModel.placeCall(c.phoneNumber, c.name, c.label, c.avatarKey)
                        },
                        onToggleFavorite = viewModel::toggleFavorite,
                        onAddContact = { name, phone, label, fav, source ->
                            viewModel.addContact(name, phone, label, fav, source)
                        }
                    )

                    DialerTab.DIALER -> DialerScreen(
                        query = dialQuery,
                        matches = t9Matches,
                        hapticEnabled = preferences.hapticFeedback,
                        onAppendDigit = viewModel::appendDialDigit,
                        onBackspace = viewModel::backspaceDialDigit,
                        onClear = viewModel::clearDialQuery,
                        onCallContact = { c ->
                            viewModel.placeCall(c.phoneNumber, c.name, c.label, c.avatarKey)
                        },
                        onCallNumber = { num ->
                            viewModel.placeCall(num)
                        },
                        onMessageContact = { c ->
                            val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${c.phoneNumber}"))
                            runCatching { context.startActivity(smsIntent) }
                        },
                        onAvatarClick = { c -> selectedContactCardId = c.id }
                    )

                    DialerTab.SETTINGS -> Unit
                }
            }
        }

        // Full-screen overlay for active/incoming call with smooth horizontal entrance & exit
        AnimatedVisibility(
            visible = activeCall.phase != CallPhase.IDLE,
            enter = slideInHorizontally { it / 2 } + fadeIn(),
            exit = slideOutHorizontally { -it / 2 } + fadeOut()
        ) {
            CallScreen(
                state = activeCall,
                buttonLayout = preferences.buttonLayout,
                trayBlurMode = preferences.trayBlurMode
            )
        }

        selectedContact?.let { contact ->
            ContactCardSheet(
                contact = contact,
                onDismiss = { selectedContactCardId = null },
                onSave = { name, phone, label, email, source, accountName ->
                    viewModel.updateContactDetails(contact.id, name, phone, label, email, source, accountName)
                    scope.launch { snackbarHostState.showSnackbar("Saved $name") }
                },
                onSaveCroppedPhoto = { croppedBitmap ->
                    viewModel.assignCroppedHdPhoto(contact.id, croppedBitmap) { ok ->
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (ok) "Photo cropped & saved" else "Could not save cropped photo"
                            )
                        }
                    }
                },
                onRemovePhoto = {
                    viewModel.removeContactPhoto(contact.id)
                    scope.launch { snackbarHostState.showSnackbar("Removed photo") }
                },
                onCallNumber = { number ->
                    viewModel.placeCall(number, contact.name, contact.label, contact.avatarKey)
                },
                onMessageNumber = { number ->
                    val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number"))
                    runCatching { context.startActivity(smsIntent) }
                },
                onToggleFavorite = { viewModel.toggleFavorite(contact) },
                onDelete = {
                    viewModel.deleteContact(contact.id)
                    selectedContactCardId = null
                    scope.launch { snackbarHostState.showSnackbar("Deleted ${contact.name}") }
                }
            )
        }

        unsavedAvatarNumber?.let { (rawNumber, maybeName) ->
            var name by remember(rawNumber) { mutableStateOf(maybeName.orEmpty()) }
            val cleanNumber = com.smartdial.app.ui.components.stripPhoneHyphens(rawNumber)
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { unsavedAvatarNumber = null },
                title = { androidx.compose.material3.Text("Save Contact") },
                text = {
                    androidx.compose.foundation.layout.Column(
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                    ) {
                        androidx.compose.material3.Text(
                            text = "This number isn't saved yet. Add a name to create its Contact Card.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        androidx.compose.material3.OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { androidx.compose.material3.Text("Full Name") },
                            singleLine = true
                        )
                        androidx.compose.material3.Text(
                            text = cleanNumber,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            if (name.isNotBlank()) {
                                viewModel.addContact(name.trim(), cleanNumber)
                                scope.launch { snackbarHostState.showSnackbar("Saved $name") }
                                unsavedAvatarNumber = null
                            }
                        }
                    ) { androidx.compose.material3.Text("Save") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(
                        onClick = { unsavedAvatarNumber = null }
                    ) { androidx.compose.material3.Text("Cancel") }
                }
            )
        }

        if (showSettings) {
            SettingsSheet(
                preferences = preferences,
                photoSyncStatus = photoSyncStatus,
                pendingPhotoSuggestionsCount = pendingSuggestionsCount,
                announcementStatusNote = announcementStatusNote,
                spamList = spamList,
                blocklistEntryCount = blocklistEntryCount,
                onToggleCommunityBlocklist = viewModel::setCommunityBlocklistEnabled,
                onUpdateCommunityBlocklist = {
                    viewModel.updateCommunityBlocklist { msg ->
                        scope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(msg)
                        }
                    }
                },
                onAddBlockedPrefix = { prefix ->
                    viewModel.addBlockedPrefix(prefix)
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar("Blocking prefix $prefix locally")
                    }
                },
                onRemoveBlockedPrefix = { prefix ->
                    viewModel.removeBlockedPrefix(prefix)
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar("Removed prefix $prefix")
                    }
                },
                onUnblockNumber = { number ->
                    viewModel.unblockNumber(number)
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar("Unblocked ${com.smartdial.app.ui.components.stripPhoneHyphens(number)}")
                    }
                },
                onUnmarkSpam = { number ->
                    viewModel.unmarkSpam(number)
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar("Removed spam flag for ${com.smartdial.app.ui.components.stripPhoneHyphens(number)}")
                    }
                },
                onOpenGooglePhotos = { showGooglePhotos = true },
                onDismiss = { showSettings = false },
                onSelectTheme = viewModel::setThemeStyle,
                onSelectLayout = viewModel::setButtonLayout,
                onSelectBlurMode = viewModel::setTrayBlurMode,
                onToggleAutoBlock = viewModel::setAutoBlockSpam,
                onToggleHaptics = viewModel::setHapticFeedback,
                onToggleDtmf = viewModel::setDtmfTones,
                onToggleAnnounceCaller = viewModel::setAnnounceCallerName,
                onSelectAnnouncementLanguage = viewModel::setAnnouncementLanguage,
                onToggleAnnounceSpam = viewModel::setAnnounceSpamWarnings,
                onPreviewAnnouncement = viewModel::previewAnnouncement,
                onSyncDeviceTelephony = {
                    viewModel.syncDeviceTelephony { msg ->
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                },
                onSimulateIncoming = viewModel::simulateIncomingCall,
                onSimulateSpam = viewModel::simulateSpamIncomingCall
            )
        }

        if (showGooglePhotos) {
            GooglePhotosSheet(
                syncStatus = photoSyncStatus,
                suggestions = photoSuggestions,
                contacts = allContacts,
                preferences = preferences,
                onDismiss = { showGooglePhotos = false },
                onSyncNow = viewModel::syncGooglePhotosNow,
                onSaveCroppedPhotoForContact = { contactId, croppedBitmap ->
                    viewModel.assignCroppedHdPhoto(contactId, croppedBitmap) { ok ->
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (ok) "Photo cropped & saved" else "Could not save cropped photo"
                            )
                        }
                    }
                },
                onApplySuggestion = { id ->
                    viewModel.applyPhotoSuggestion(id)
                    scope.launch { snackbarHostState.showSnackbar("Contact photo applied") }
                },
                onDismissSuggestion = viewModel::dismissPhotoSuggestion,
                onToggleAutoSync = viewModel::setGooglePhotosAutoSync,
                onToggleWifiOnly = viewModel::setGooglePhotosWifiOnly
            )
        }
    }
}
