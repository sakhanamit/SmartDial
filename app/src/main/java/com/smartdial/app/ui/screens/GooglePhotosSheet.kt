package com.smartdial.app.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartdial.app.data.photos.GooglePhotosSearchHelper
import com.smartdial.app.domain.model.Contact
import com.smartdial.app.domain.model.PhotoSuggestion
import com.smartdial.app.domain.model.PhotoSuggestionStatus
import com.smartdial.app.domain.model.PhotoSyncStatus
import com.smartdial.app.domain.model.UserPreferences
import com.smartdial.app.ui.components.CallerAvatar
import com.smartdial.app.ui.components.formatRelativeTimestamp
import com.smartdial.app.ui.components.stripPhoneHyphens
import com.smartdial.app.ui.theme.LocalSmartDialColors

/**
 * Dedicated Google Photos Contact Photo Sync sheet (opened from Settings).
 * - Dedicated **Sync Contact Photos** button
 * - Per-contact **Search** button opens Google Photos search pre-filled with the contact's name
 * - Per-contact **Pick & Crop** opens Google Photos / Photo Picker → immediate [PhotoCropDialog]
 * - Silent 300-photo LRU cache is managed strictly in the backend and intentionally hidden from the UI.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GooglePhotosSheet(
    syncStatus: PhotoSyncStatus,
    suggestions: List<PhotoSuggestion>,
    contacts: List<Contact>,
    preferences: UserPreferences,
    onDismiss: () -> Unit,
    onSyncNow: () -> Unit,
    onSaveCroppedPhotoForContact: (Long, Bitmap) -> Unit,
    onApplySuggestion: (Long) -> Unit,
    onDismissSuggestion: (Long) -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalSmartDialColors.current
    val contactsById = contacts.associateBy { it.id }
    val pendingSuggestions = suggestions.filter { it.status == PhotoSuggestionStatus.PENDING }

    var targetContact by remember { mutableStateOf<Contact?>(null) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }

    val fallbackPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && targetContact != null) {
            pendingCropUri = uri
        }
    }

    val googlePhotosLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        if (uri != null && targetContact != null) {
            pendingCropUri = uri
        }
    }

    fun launchPickerFor(contact: Contact) {
        targetContact = contact
        val intent = Intent(Intent.ACTION_PICK).apply {
            type = "image/*"
            setPackage("com.google.android.apps.photos")
        }
        val launched = runCatching {
            if (intent.resolveActivity(context.packageManager) != null) {
                googlePhotosLauncher.launch(intent)
                true
            } else false
        }.getOrDefault(false)
        if (!launched) {
            fallbackPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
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
                .padding(bottom = 32.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Google Photos Sync", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = syncStatus.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Dedicated Sync Contact Photos button
            Button(
                onClick = onSyncNow,
                enabled = !syncStatus.isSyncing,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                if (syncStatus.isSyncing) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Syncing Contact Photos…")
                } else {
                    Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sync Contact Photos")
                }
            }

            syncStatus.lastSyncedAtMillis?.let { ts ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Last synced ${formatRelativeTimestamp(ts)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Background photo sync", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = preferences.googlePhotosAutoSync, onCheckedChange = onToggleAutoSync)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sync on Wi-Fi only", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = preferences.googlePhotosWifiOnly, onCheckedChange = onToggleWifiOnly)
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Text("Search & Crop Contact Photos", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Tap the search icon to open Google Photos pre-filled with a contact's name, or Pick to select and crop a photo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            if (contacts.isEmpty()) {
                Text(
                    text = "No contacts available yet. Sync device contacts in Settings first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                contacts.take(15).forEach { contact ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clickable { launchPickerFor(contact) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CallerAvatar(
                                name = contact.name,
                                avatarKey = contact.avatarKey,
                                cachedPhotoPath = contact.photoCachePath,
                                size = 42.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text(
                                    text = "${stripPhoneHyphens(contact.phoneNumber)} • ${contact.accountSource.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            IconButton(
                                onClick = { GooglePhotosSearchHelper.openSearchForContact(context, contact.name) }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search ${contact.name} in Google Photos",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            OutlinedButton(
                                onClick = { launchPickerFor(contact) },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Pick")
                            }
                        }
                    }
                }
            }

            // Optional AI suggestions section when live Picker API OAuth matches exist
            if (pendingSuggestions.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = colors.spamBadge,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Smart Suggestions (${pendingSuggestions.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Spacer(Modifier.height(10.dp))

                pendingSuggestions.forEach { suggestion ->
                    val currentContact = contactsById[suggestion.contactId]
                    val confidencePct = (suggestion.confidenceScore * 100).toInt()
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp),
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CallerAvatar(
                                    name = suggestion.contactName,
                                    avatarKey = currentContact?.avatarKey,
                                    cachedPhotoPath = currentContact?.photoCachePath,
                                    size = 42.dp
                                )
                                Text("  →  ", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                                CallerAvatar(
                                    name = suggestion.contactName,
                                    avatarKey = suggestion.previewKey,
                                    cachedPhotoPath = suggestion.cachedPreviewPath,
                                    size = 54.dp,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(suggestion.contactName, style = MaterialTheme.typography.titleMedium)
                                    Surface(
                                        color = colors.connectedTeal.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.padding(vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = "$confidencePct% Match",
                                            color = colors.connectedTeal,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = suggestion.matchReason,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { onDismissSuggestion(suggestion.id) }) {
                                    Icon(Icons.Rounded.Close, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Dismiss")
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = { onApplySuggestion(suggestion.id) },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Apply Photo")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val cropTarget = targetContact
    val cropUri = pendingCropUri
    if (cropTarget != null && cropUri != null) {
        PhotoCropDialog(
            sourceUri = cropUri,
            contactName = cropTarget.name,
            onCancel = {
                pendingCropUri = null
                targetContact = null
            },
            onConfirmCrop = { croppedBitmap ->
                pendingCropUri = null
                val cid = cropTarget.id
                targetContact = null
                onSaveCroppedPhotoForContact(cid, croppedBitmap)
            }
        )
    }
}
