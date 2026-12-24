package com.smartdial.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartdial.app.domain.model.CallDirection
import com.smartdial.app.domain.model.CallEntry
import com.smartdial.app.domain.model.CallHistoryFilter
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
    onSimulateIncomingCall: () -> Unit,
    onSimulateSpamCall: () -> Unit,
    onOpenSettings: () -> Unit,
    onAvatarClick: (CallEntry) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalSmartDialColors.current
    var expandedEntryId by remember { mutableStateOf<Long?>(null) }
    var playingRecordingEntry by remember { mutableStateOf<CallEntry?>(null) }
    var entryPendingDelete by remember { mutableStateOf<CallEntry?>(null) }
    var entryPendingBlock by remember { mutableStateOf<CallEntry?>(null) }
    var entryPendingSpam by remember { mutableStateOf<CallEntry?>(null) }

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
                    onClick = { onSelectFilter(filter) },
                    label = { Text(filter.label) }
                )
            }
        }

        // Call History List Card with pinned header so scrolling rows never clip at the rounded top
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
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
                            val isExpanded = expandedEntryId == entry.id
                            CallHistoryRow(
                                entry = entry,
                                isExpanded = isExpanded,
                                onToggleExpand = {
                                    expandedEntryId = if (isExpanded) null else entry.id
                                },
                                onCallBack = { onCallBack(entry) },
                                onBlock = { entryPendingBlock = entry },
                                onUnblock = { onUnblockNumber(entry.phoneNumber) },
                                onReportSpam = { entryPendingSpam = entry },
                                onUnmarkSpam = { onUnmarkSpam(entry.phoneNumber) },
                                onDelete = { entryPendingDelete = entry },
                                onOpenRecording = { playingRecordingEntry = entry },
                                onAvatarClick = { onAvatarClick(entry) }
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

@Composable
private fun CallHistoryRow(
    entry: CallEntry,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onCallBack: () -> Unit,
    onBlock: () -> Unit,
    onUnblock: () -> Unit,
    onReportSpam: () -> Unit,
    onUnmarkSpam: () -> Unit,
    onDelete: () -> Unit,
    onOpenRecording: () -> Unit,
    onAvatarClick: () -> Unit
) {
    val colors = LocalSmartDialColors.current
    val displayName = entry.contactName ?: com.smartdial.app.ui.components.stripPhoneHyphens(entry.phoneNumber)
    val cleanNumber = com.smartdial.app.ui.components.stripPhoneHyphens(entry.phoneNumber)
    val isWork = entry.label.equals("Work", ignoreCase = true) && entry.avatarKey == null
    val isSpamRow = entry.isSpam || entry.direction == CallDirection.SPAM || entry.direction == CallDirection.BLOCKED

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand)
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
        AnimatedVisibility(visible = isExpanded) {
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
                        icon = Icons.Rounded.Undo,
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
