package com.smartdial.app.ui.screens

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RingVolume
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.smartdial.app.domain.model.AnnouncementLanguage
import com.smartdial.app.domain.model.CallButtonLayout
import com.smartdial.app.domain.model.PhotoSyncStatus
import com.smartdial.app.domain.model.SpamInfo
import com.smartdial.app.domain.model.ThemeStyle
import com.smartdial.app.domain.model.TrayBlurMode
import com.smartdial.app.domain.model.UserPreferences

/**
 * Clean, tidy collapsible Settings sheet where all options stay hidden inside neat
 * accordion sections until clicked.
 * Intentionally keeps the 300-photo offline cache hidden in the backend with zero cache stats.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
    preferences: UserPreferences,
    photoSyncStatus: PhotoSyncStatus = PhotoSyncStatus(),
    pendingPhotoSuggestionsCount: Int = 0,
    announcementStatusNote: String? = null,
    spamList: List<SpamInfo> = emptyList(),
    blocklistEntryCount: Int = 0,
    onToggleCommunityBlocklist: (Boolean) -> Unit = {},
    onUpdateCommunityBlocklist: () -> Unit = {},
    onAddBlockedPrefix: (String) -> Unit = {},
    onRemoveBlockedPrefix: (String) -> Unit = {},
    onUnblockNumber: (String) -> Unit = {},
    onUnmarkSpam: (String) -> Unit = {},
    onOpenGooglePhotos: () -> Unit = {},
    onDismiss: () -> Unit,
    onSelectTheme: (ThemeStyle) -> Unit,
    onSelectLayout: (CallButtonLayout) -> Unit,
    onSelectBlurMode: (TrayBlurMode) -> Unit,
    onToggleAutoBlock: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleDtmf: (Boolean) -> Unit,
    onToggleAnnounceCaller: (Boolean) -> Unit = {},
    onSelectAnnouncementLanguage: (AnnouncementLanguage) -> Unit = {},
    onToggleAnnounceSpam: (Boolean) -> Unit = {},
    onPreviewAnnouncement: (AnnouncementLanguage) -> Unit = {},
    onSyncDeviceTelephony: () -> Unit = {},
    onSimulateIncoming: () -> Unit,
    onSimulateSpam: () -> Unit
) {
    val context = LocalContext.current
    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { /* Role result handled by Telecom */ }

    var expandedSection by remember { mutableStateOf<String?>(null) }
    var languagePickerExpanded by remember { mutableStateOf(false) }

    fun toggleSection(key: String) {
        expandedSection = if (expandedSection == key) null else key
        if (key != "announcement") languagePickerExpanded = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )

            // 1. Caller Name Announcement (collapsed; Language options nested inside its own expandable row!)
            AccordionSection(
                icon = Icons.Rounded.RecordVoiceOver,
                title = "Caller Name Announcement",
                subtitle = if (preferences.announceCallerName) {
                    "On • ${preferences.announcementLanguage.nativeName}"
                } else {
                    "Off"
                },
                expanded = expandedSection == "announcement",
                onToggle = { toggleSection("announcement") }
            ) {
                SettingSwitchRow("Announce incoming caller name", preferences.announceCallerName, onToggleAnnounceCaller)
                SettingSwitchRow("Announce spam warnings aloud", preferences.announceSpamWarnings, onToggleAnnounceSpam)

                if (preferences.announceCallerName) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                    // Nested Language section — all languages remain hidden until tapped!
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { languagePickerExpanded = !languagePickerExpanded }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Language", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                            Text(
                                text = if (preferences.announcementLanguage == AnnouncementLanguage.ENGLISH_IN) {
                                    "English (India)"
                                } else {
                                    "${preferences.announcementLanguage.nativeName} • ${preferences.announcementLanguage.displayName}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (languagePickerExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(
                        visible = languagePickerExpanded,
                        enter = expandVertically(),
                        exit = shrinkVertically()
                    ) {
                        Column(modifier = Modifier.padding(start = 6.dp)) {
                            AnnouncementLanguage.entries.forEach { lang ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSelectAnnouncementLanguage(lang)
                                            languagePickerExpanded = false
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = preferences.announcementLanguage == lang,
                                        onClick = {
                                            onSelectAnnouncementLanguage(lang)
                                            languagePickerExpanded = false
                                        }
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (lang == AnnouncementLanguage.ENGLISH_IN) {
                                            "English (India)"
                                        } else {
                                            "${lang.nativeName} • ${lang.displayName}"
                                        },
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { onPreviewAnnouncement(preferences.announcementLanguage) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Preview Announcement")
                    }
                    if (!announcementStatusNote.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = announcementStatusNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // 2. Themes (all themes hidden under Theme section)
            AccordionSection(
                icon = Icons.Rounded.Palette,
                title = "Theme",
                subtitle = preferences.themeStyle.label,
                expanded = expandedSection == "theme",
                onToggle = { toggleSection("theme") }
            ) {
                ThemeStyle.entries.forEach { style ->
                    RadioOptionRow(
                        title = style.label,
                        subtitle = style.subtitle,
                        selected = preferences.themeStyle == style,
                        onSelect = { onSelectTheme(style) }
                    )
                }
            }

            // 3. Incoming Call Layout
            AccordionSection(
                icon = Icons.Rounded.TouchApp,
                title = "Incoming Call Layout",
                subtitle = preferences.buttonLayout.label,
                expanded = expandedSection == "layout",
                onToggle = { toggleSection("layout") }
            ) {
                CallButtonLayout.entries.forEach { layout ->
                    RadioOptionRow(
                        title = layout.label,
                        subtitle = layout.subtitle,
                        selected = preferences.buttonLayout == layout,
                        onSelect = { onSelectLayout(layout) }
                    )
                }
            }

            // 4. Glassmorphic Blur
            AccordionSection(
                icon = Icons.Rounded.BlurOn,
                title = "Glassmorphic Blur",
                subtitle = preferences.trayBlurMode.label,
                expanded = expandedSection == "blur",
                onToggle = { toggleSection("blur") }
            ) {
                TrayBlurMode.entries.forEach { mode ->
                    RadioOptionRow(
                        title = mode.label,
                        subtitle = mode.subtitle,
                        selected = preferences.trayBlurMode == mode,
                        onSelect = { onSelectBlurMode(mode) }
                    )
                }
            }

            // 5. Calling & Spam
            AccordionSection(
                icon = Icons.Rounded.Shield,
                title = "Calling & Spam",
                subtitle = buildString {
                    append(if (preferences.autoBlockSpam) "On-device spam filter on" else "Spam filter warn-only")
                    if (preferences.customBlockedPrefixes.isNotEmpty()) {
                        append(" • ${preferences.customBlockedPrefixes.size} prefix")
                        if (preferences.customBlockedPrefixes.size != 1) append("es")
                    }
                },
                expanded = expandedSection == "calling",
                onToggle = { toggleSection("calling") }
            ) {
                var prefixInput by remember { mutableStateOf("") }
                val cleanPrefix = prefixInput.filter { it.isDigit() }
                val isTraiProtected = cleanPrefix.startsWith("140") ||
                    cleanPrefix.startsWith("1600") ||
                    cleanPrefix.startsWith("1601")

                SettingSwitchRow(
                    "Auto-block community & spoofed spam",
                    preferences.autoBlockSpam,
                    onToggleAutoBlock
                )
                SettingSwitchRow(
                    "Read-only community blocklist",
                    preferences.communityBlocklistEnabled,
                    onToggleCommunityBlocklist
                )
                Text(
                    text = "$blocklistEntryCount local entries • Zero phone data collected or uploaded",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
                )
                OutlinedButton(
                    onClick = onUpdateCommunityBlocklist,
                    enabled = preferences.communityBlocklistEnabled,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Update Blocklist")
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )

                Text(
                    text = "Custom Blocked Prefixes",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                )
                Text(
                    text = "Block unknown numbers starting with these digits locally. TRAI 140, 1600 & 1601 series stay informational-only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = prefixInput,
                        onValueChange = { raw ->
                            prefixInput = raw.filter { it.isDigit() }.take(12)
                        },
                        label = { Text("Prefix digits") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = isTraiProtected,
                        supportingText = if (isTraiProtected) {
                            { Text("140/1600/1601 are protected by TRAI rules") }
                        } else null,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            if (cleanPrefix.length >= 2 && !isTraiProtected) {
                                onAddBlockedPrefix(cleanPrefix)
                                prefixInput = ""
                            }
                        },
                        enabled = cleanPrefix.length >= 2 && !isTraiProtected,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
                if (preferences.customBlockedPrefixes.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        preferences.customBlockedPrefixes.sorted().forEach { prefix ->
                            InputChip(
                                selected = false,
                                onClick = { onRemoveBlockedPrefix(prefix) },
                                label = { Text(prefix) },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove $prefix",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
                SettingSwitchRow("Keypad haptic feedback", preferences.hapticFeedback, onToggleHaptics)
                SettingSwitchRow("DTMF dial tones", preferences.dtmfTones, onToggleDtmf)
            }

            // 6. Device Sync & Setup (no simulated call buttons)
            AccordionSection(
                icon = Icons.Rounded.Sync,
                title = "Device Sync & Setup",
                subtitle = "Sync contacts, call history & default phone app",
                expanded = expandedSection == "lab",
                onToggle = { toggleSection("lab") }
            ) {
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onSyncDeviceTelephony()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sync Device Contacts & Call History")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val roleManager = context.getSystemService(Context.ROLE_SERVICE) as RoleManager
                            if (roleManager.isRoleAvailable(RoleManager.ROLE_DIALER) &&
                                !roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
                            ) {
                                roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER))
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.PhoneAndroid, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Set SmartDial as Default Phone App")
                }
            }

            // Blocked & Spam Numbers (lets users unblock or clear spam flags even if call log was deleted)
            AccordionSection(
                icon = Icons.Rounded.Block,
                title = "Blocked & Spam",
                subtitle = if (spamList.isEmpty()) "No blocked or spam numbers" else "${spamList.size} number${if (spamList.size == 1) "" else "s"} flagged",
                expanded = expandedSection == "blocked",
                onToggle = { toggleSection("blocked") }
            ) {
                if (spamList.isEmpty()) {
                    Text(
                        text = "Blocked and spam-flagged numbers appear here so you can unblock or restore them anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    spamList.forEachIndexed { index, info ->
                        val displayNum = com.smartdial.app.ui.components.stripPhoneHyphens(info.phoneNumber)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayNum,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                                )
                                Text(
                                    text = (if (info.isBlocked) "Blocked" else "Spam") + " • ${info.reason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            TextButton(
                                onClick = {
                                    if (info.isBlocked) onUnblockNumber(info.phoneNumber)
                                    else onUnmarkSpam(info.phoneNumber)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircleOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (info.isBlocked) "Unblock" else "Not Spam")
                            }
                        }
                        if (index < spamList.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                }
            }

            // About Section
            val pkgInfo = remember(context) {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
            }
            val appVersionName = pkgInfo?.versionName ?: "1.5.8"
            val appVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo?.longVersionCode?.toString() ?: "14"
            } else {
                @Suppress("DEPRECATION")
                (pkgInfo?.versionCode ?: 14).toString()
            }

            AccordionSection(
                icon = Icons.Rounded.Info,
                title = "About SmartDial",
                subtitle = "Version $appVersionName (Build $appVersionCode)",
                expanded = expandedSection == "about",
                onToggle = { toggleSection("about") }
            ) {
                Text(
                    text = "SmartDial",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Modern Material 3 Android phone dialer with full-screen 9:16 caller ID, " +
                        "reversible spam protection, ongoing call notification controls, and " +
                        "11-language Indian caller name announcements.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                AboutInfoRow("Version", "$appVersionName (Build $appVersionCode)")
                AboutInfoRow("Developer", "Amit Sakhan")
                AboutInfoRow("Built With", "Kotlin • Jetpack Compose • Material 3")
                AboutInfoRow("Privacy", "100% On-Device • Zero Tracking")
                AboutInfoRow("License", "MIT Open Source")
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/sakhanamit/SmartDial"))
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("GitHub")
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://sakhanamit.github.io/SmartDial/"))
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Website")
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SettingsCardContainer(content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        content()
    }
}

@Composable
private fun AccordionSection(
    icon: ImageVector,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    SettingsCardContainer {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                ) {
                    HorizontalDivider(
                        modifier = Modifier.padding(bottom = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                    content()
                }
            }
        }
    }
}

@Composable
private fun RadioOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(Modifier.width(4.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
