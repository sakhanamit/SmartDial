package com.smartdial.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartdial.app.domain.model.CallDirection
import com.smartdial.app.domain.model.CallEntry
import com.smartdial.app.domain.model.CallHistoryFilter
import com.smartdial.app.domain.spam.IndiaSeriesCategory
import com.smartdial.app.domain.spam.SpamEngine
import com.smartdial.app.ui.components.CallerAvatar
import com.smartdial.app.ui.components.formatCallDurationHuman
import com.smartdial.app.ui.components.formatDurationTimer
import com.smartdial.app.ui.components.formatRelativeTimestamp
import com.smartdial.app.ui.theme.LocalSmartDialColors

/**
 * Call History screen combining `08_dialer_call_history.png` and `09_dialer_spam_rec_t9.png`:
 * - Filter chips (All, Missed, Spam, Recorded)
 * - Clean status icons, avatars, timestamps, duration, quick callback, and REC badges
 * - Warning confirmation dialogs before Block / Spam + persistent Unblock / Not Spam reverse actions
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecentsScreen(
    callLogs: List<CallEntry>,
    topSpamEntry: CallEntry?,
    selectedFilter: CallHistoryFilter,
    onSelectFilter: (CallHistoryFilter) -> Unit,
    onCallBack: (CallEntry) -> Unit,
    onBlockNumber: (String, String) -> Unit,
    onReportSpam: (String, String) -> Unit,
    onUnblockNumber: (String) -> Unit = {},
    onUnmarkSpam: (String) -> Unit = {},
    onDeleteLog: (Long) -> Unit,
    onDeleteSelectedLogs: (List<Long>, Boolean) -> Unit = { ids, _ -> ids.forEach(onDeleteLog) },
    onSimulateIncomingCall: () -> Unit,
    onSimulateSpamCall: () -> Unit,
    onOpenSettings: () -> Unit,
    onAvatarClick: (CallEntry) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalSmartDialColors.current
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    var expandedEntryId by remember { mutableStateOf<Long?>(null) }
    var playingRecordingEntry by remember { mutableStateOf<CallEntry?>(null) }
    var entryPendingDelete by remember { mutableStateOf<CallEntry?>(null) }
    var entryPendingBlock by remember { mutableStateOf<CallEntry?>(null) }
    var entryPendingSpam by remember { mutableStateOf<CallEntry?>(null) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showDeleteSelectedDialog by remember { mutableStateOf(false) }

    val isSelectionMode = selectedIds.isNotEmpty()
    val allVisibleIds = remember(callLogs) { callLogs.map { it.id }.toSet() }
    val allSelected = isSelectionMode && allVisibleIds.isNotEmpty() && selectedIds.containsAll(allVisibleIds)

    Column(modifier = modifier.fillMaxSize()) {
        // Top App Bar (no top-right Settings icon; Settings lives in bottom nav bar)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Call History",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(CallHistoryFilter.entries) { filter ->
                FilterChip(
                    selected = filter == selectedFilter,
                    onClick = {
                        selectedIds = emptySet()
                        onSelectFilter(filter)
                    },
                    label = { Text(filter.label) }
                )
            }
        }

        // Call History List Card with pinned header (transforms into multi-select bar on long press)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (isSelectionMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancel selection",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${selectedIds.size} selected",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                selectedIds = if (allSelected) emptySet() else allVisibleIds
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SelectAll,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (allSelected) "None" else "Select All")
                        }
                        IconButton(onClick = { showDeleteSelectedDialog = true }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete selected entries",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Call History",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${callLogs.size} entries",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                )

                if (callLogs.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No calls match this filter",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(callLogs, key = { it.id }) { entry ->
                            val isExpanded = !isSelectionMode && expandedEntryId == entry.id
                            val isSelected = entry.id in selectedIds
                            CallHistoryRow(
                                entry = entry,
                                isExpanded = isExpanded,
                                isSelectionMode = isSelectionMode,
                                isSelected = isSelected,
                                onToggleExpand = {
                                    if (isSelectionMode) {
                                        selectedIds = if (isSelected) selectedIds - entry.id else selectedIds + entry.id
                                    } else {
                                        expandedEntryId = if (isExpanded) null else entry.id
                                    }
                                },
                                onLongPress = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    expandedEntryId = null
                                    selectedIds = if (isSelected) selectedIds - entry.id else selectedIds + entry.id
                                },
                                onCallBack = { onCallBack(entry) },
                                onBlock = { entryPendingBlock = entry },
                                onUnblock = { onUnblockNumber(entry.phoneNumber) },
                                onReportSpam = { entryPendingSpam = entry },
                                onUnmarkSpam = { onUnmarkSpam(entry.phoneNumber) },
                                onReport1909 = {
                                    val clean = com.smartdial.app.ui.components.stripPhoneHyphens(entry.phoneNumber)
                                    val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:1909")).apply {
                                        putExtra("sms_body", "Unsolicited commercial call from $clean")
                                    }
                                    runCatching { context.startActivity(smsIntent) }
                                },
                                onDelete = { entryPendingDelete = entry },
                                onOpenRecording = { playingRecordingEntry = entry },
                                onAvatarClick = {
                                    if (isSelectionMode) {
                                        selectedIds = if (isSelected) selectedIds - entry.id else selectedIds + entry.id
                                    } else {
                                        onAvatarClick(entry)
                                    }
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteSelectedDialog) {
        val count = selectedIds.size
        val deletingAll = selectedFilter == CallHistoryFilter.ALL && allVisibleIds.isNotEmpty() && selectedIds.containsAll(allVisibleIds)
        AlertDialog(
            onDismissRequest = { showDeleteSelectedDialog = false },
            icon = { Icon(Icons.Rounded.Warning, contentDescription = "Warning", tint = MaterialTheme.colorScheme.error) },
            title = { Text("Delete $count ${if (count == 1) "Entry" else "Entries"}?") },
            text = {
                Text(
                    if (deletingAll) {
                        "Delete all $count entries from Call History? Cleared entries will not re-appear after restart."
                    } else {
                        "Delete the $count selected call history ${if (count == 1) "entry" else "entries"}?"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val ids = selectedIds.toList()
                        showDeleteSelectedDialog = false
                        selectedIds = emptySet()
                        onDeleteSelectedLogs(ids, deletingAll)
                    },
                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSelectedDialog = false }) { Text("Cancel") }
            }
        )
    }

    entryPendingBlock?.let { entry ->
        val cleanNum = com.smartdial.app.ui.components.stripPhoneHyphens(entry.phoneNumber)
        val labelName = entry.contactName ?: cleanNum
        AlertDialog(
            onDismissRequest = { entryPendingBlock = null },
            icon = { Icon(Icons.Rounded.Warning, contentDescription = "Warning", tint = colors.spamBadge) },
            title = { Text("Block Number?") },
            text = {
                Text(
                    "Block calls from $labelName ($cleanNum)? " +
                        "You can reverse this anytime using Unblock in Call History."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onBlockNumber(entry.phoneNumber, "Blocked from Call History")
                        entryPendingBlock = null
                    },
                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                        contentColor = colors.spamBadge
                    )
                ) { Text("Block") }
            },
            dismissButton = {
                TextButton(onClick = { entryPendingBlock = null }) { Text("Cancel") }
            }
        )
    }

    entryPendingSpam?.let { entry ->
        val cleanNum = com.smartdial.app.ui.components.stripPhoneHyphens(entry.phoneNumber)
        val labelName = entry.contactName ?: cleanNum
        AlertDialog(
            onDismissRequest = { entryPendingSpam = null },
            icon = { Icon(Icons.Rounded.Warning, contentDescription = "Warning", tint = MaterialTheme.colorScheme.error) },
            title = { Text("Mark as Spam?") },
            text = {
                Text(
                    "Mark $labelName ($cleanNum) as spam? " +
                        "You can reverse this anytime using Not Spam in Call History."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onReportSpam(entry.phoneNumber, "Reported spam from Call History")
                        entryPendingSpam = null
                    },
                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) { Text("Mark Spam") }
            },
            dismissButton = {
                TextButton(onClick = { entryPendingSpam = null }) { Text("Cancel") }
            }
        )
    }

    entryPendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { entryPendingDelete = null },
            icon = { Icon(Icons.Rounded.Warning, contentDescription = "Warning", tint = MaterialTheme.colorScheme.error) },
            title = { Text("Delete Call Log?") },
            text = {
                Text(
                    "Remove this call with ${entry.contactName ?: com.smartdial.app.ui.components.stripPhoneHyphens(entry.phoneNumber)} from Call History?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteLog(entry.id)
                        entryPendingDelete = null
                    },
                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { entryPendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    playingRecordingEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { playingRecordingEntry = null },
            icon = { Icon(Icons.Rounded.PlayCircle, null, tint = colors.recRed) },
            title = { Text("Call Recording") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = entry.contactName ?: entry.phoneNumber,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Duration: ${formatDurationTimer(entry.recordingDurationSeconds.coerceAtLeast(entry.durationSeconds))}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Recorded ${formatRelativeTimestamp(entry.timestampMillis)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Indexed locally in Room database.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { playingRecordingEntry = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CallHistoryRow(
    entry: CallEntry,
    isExpanded: Boolean,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleExpand: () -> Unit,
    onLongPress: () -> Unit = {},
    onCallBack: () -> Unit,
    onBlock: () -> Unit,
    onUnblock: () -> Unit,
    onReportSpam: () -> Unit,
    onUnmarkSpam: () -> Unit,
    onReport1909: () -> Unit = {},
    onDelete: () -> Unit,
    onOpenRecording: () -> Unit,
    onAvatarClick: () -> Unit
) {
    val colors = LocalSmartDialColors.current
    val displayName = entry.contactName ?: com.smartdial.app.ui.components.stripPhoneHyphens(entry.phoneNumber)
    val cleanNumber = com.smartdial.app.ui.components.stripPhoneHyphens(entry.phoneNumber)
    val isWork = entry.label.equals("Work", ignoreCase = true) && entry.avatarKey == null
    val seriesCategory = SpamEngine.classifyIndiaSeries(entry.phoneNumber)
    val isBlockedBadge = entry.isBlocked || entry.direction == CallDirection.BLOCKED
    val isSpamOnlyBadge = !isBlockedBadge && (entry.isSpam || entry.direction == CallDirection.SPAM)
    val isSpamRow = isBlockedBadge || isSpamOnlyBadge
    val rowBg = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f) else Color.Transparent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .combinedClickable(
                onClick = onToggleExpand,
                onLongClick = onLongPress
            )
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "Selected" else "Not selected",
                    tint = if (isSelected) colors.connectedTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(12.dp))
            }

            CallerAvatar(
                name = displayName,
                avatarKey = entry.avatarKey,
                cachedPhotoPath = entry.photoCachePath,
                size = 46.dp,
                isSpam = isSpamRow,
                isWork = isWork,
                onClick = onAvatarClick
            )

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = if (entry.direction == CallDirection.MISSED) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface
                        ),
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isBlockedBadge || isSpamOnlyBadge) {
                        Spacer(Modifier.width(6.dp))
                        val badgeColor = if (isBlockedBadge) colors.spamBadge else MaterialTheme.colorScheme.error
                        val badgeText = if (isBlockedBadge) "BLOCKED" else "SPAM"
                        Surface(
                            color = badgeColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = badgeText,
                                color = badgeColor,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (seriesCategory != IndiaSeriesCategory.NONE && seriesCategory.label != null) {
                        // Neutral informational label per TRAI Reg 34A — never auto-tagged as spam
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = seriesCategory.label.orEmpty(),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (entry.isRecorded) {
                        Spacer(Modifier.width(6.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.recRed.copy(alpha = 0.14f))
                                .clickable(onClick = onOpenRecording)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FiberManualRecord,
                                contentDescription = "Recorded call",
                                tint = colors.recRed,
                                modifier = Modifier.size(8.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "REC",
                                color = colors.recRed,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append(cleanNumber)
                        val dur = formatCallDurationHuman(entry.durationSeconds)
                        if (dur.isNotEmpty()) append(" • $dur")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CallDirectionIcon(direction = entry.direction)
                    if (!isSelectionMode) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                                .clickable(onClick = onCallBack),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Call back",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = formatRelativeTimestamp(entry.timestampMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // Clean full-width equal-weight action strip — never wraps or crushes Delete!
        AnimatedVisibility(visible = isExpanded && !isSelectionMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (entry.isRecorded) {
                    ActionPill(
                        label = "Recording",
                        icon = Icons.Rounded.PlayCircle,
                        tint = colors.recRed,
                        onClick = onOpenRecording,
                        modifier = Modifier.weight(1f)
                    )
                }
                val isBlockedRow = entry.isBlocked || entry.direction == CallDirection.BLOCKED
                val isMarkedSpam = entry.isSpam || entry.direction == CallDirection.SPAM
                if (isBlockedRow) {
                    ActionPill(
                        label = "Unblock",
                        icon = Icons.Rounded.CheckCircleOutline,
                        tint = colors.connectedTeal,
                        onClick = onUnblock,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    ActionPill(
                        label = "Block",
                        icon = Icons.Rounded.Block,
                        tint = colors.spamBadge,
                        onClick = onBlock,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (isMarkedSpam && !isBlockedRow) {
                    ActionPill(
                        label = "Not Spam",
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        tint = colors.connectedTeal,
                        onClick = onUnmarkSpam,
                        modifier = Modifier.weight(1f)
                    )
                } else if (!isBlockedRow) {
                    ActionPill(
                        label = "Spam",
                        icon = Icons.Rounded.Report,
                        tint = MaterialTheme.colorScheme.error,
                        onClick = onReportSpam,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (isBlockedRow || isMarkedSpam || entry.contactName == null) {
                    ActionPill(
                        label = "1909",
                        icon = Icons.Rounded.Sms,
                        tint = MaterialTheme.colorScheme.primary,
                        onClick = onReport1909,
                        modifier = Modifier.weight(1f)
                    )
                }
                ActionPill(
                    label = "Delete",
                    icon = Icons.Rounded.DeleteOutline,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onDelete,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CallDirectionIcon(direction: CallDirection) {
    val colors = LocalSmartDialColors.current
    val (icon, tint, desc) = when (direction) {
        CallDirection.INCOMING -> Triple(Icons.AutoMirrored.Rounded.CallReceived, colors.connectedTeal, "Incoming")
        CallDirection.OUTGOING -> Triple(Icons.AutoMirrored.Rounded.CallMade, MaterialTheme.colorScheme.onSurfaceVariant, "Outgoing")
        CallDirection.MISSED -> Triple(Icons.Rounded.Close, MaterialTheme.colorScheme.error, "Missed")
        CallDirection.BLOCKED, CallDirection.SPAM -> Triple(Icons.Rounded.PriorityHigh, colors.spamBadge, "Spam or blocked")
    }
    Icon(
        imageVector = icon,
        contentDescription = desc,
        tint = tint,
        modifier = Modifier.size(16.dp)
    )
}

@Composable
private fun ActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = tint.copy(alpha = 0.12f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                color = tint,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
