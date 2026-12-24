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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartdial.app.domain.model.Contact
import com.smartdial.app.domain.model.ContactAccountSource
import com.smartdial.app.ui.components.CallerAvatar
import com.smartdial.app.ui.components.stripPhoneHyphens
import com.smartdial.app.ui.theme.LocalSmartDialColors

/**
 * Full Contact Card detail & editor sheet:
 * - Displays all merged phone numbers under one name with individual Call & Message actions
 * - Opens Google Photos search pre-filled with the contact's name
 * - Picks a photo from Google Photos / Photo Picker and immediately opens [PhotoCropDialog]
 *   so users can zoom/pan/crop group photos before saving through [ImageOptimizationEngine]
 * - Delete contact lives strictly inside this card with a confirmation warning dialog.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ContactCardSheet(
    contact: Contact,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        phoneNumber: String,
        label: String,
        email: String?,
        accountSource: ContactAccountSource,
        accountName: String?
    ) -> Unit,
    onSaveCroppedPhoto: (Bitmap) -> Unit,
    onRemovePhoto: () -> Unit,
    onCallNumber: (String) -> Unit,
    onMessageNumber: (String) -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalSmartDialColors.current

    var name by remember(contact.id) { mutableStateOf(contact.name) }
    var phone by remember(contact.id) { mutableStateOf(stripPhoneHyphens(contact.phoneNumber)) }
    var label by remember(contact.id) { mutableStateOf(contact.label) }
    var email by remember(contact.id) { mutableStateOf(contact.email.orEmpty()) }
    var accountSource by remember(contact.id) { mutableStateOf(contact.accountSource) }
    var accountName by remember(contact.id) { mutableStateOf(contact.accountName.orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }

    val fallbackPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pendingCropUri = uri
    }

    val googlePhotosLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        if (uri != null) pendingCropUri = uri
    }

    fun launchPhotoPickerAndCrop() {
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
                .padding(horizontal = 22.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Avatar header
            Box(contentAlignment = Alignment.BottomEnd) {
                CallerAvatar(
                    name = contact.name,
                    avatarKey = contact.avatarKey,
                    cachedPhotoPath = contact.photoCachePath,
                    size = 96.dp,
                    isWork = contact.label.equals("Work", ignoreCase = true) && contact.avatarKey == null,
                    onClick = { launchPhotoPickerAndCrop() }
                )
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .size(32.dp)
                        .clickable { launchPhotoPickerAndCrop() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Crop,
                            contentDescription = "Change & crop photo",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = contact.name,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
            )
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Text(
                    text = if (!contact.accountName.isNullOrBlank()) {
                        "${contact.accountSource.label} • ${contact.accountName}"
                    } else {
                        contact.accountSource.label
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            Spacer(Modifier.height(12.dp))

            // Single clean photo picker & 9:16 cropper button
            Button(
                onClick = { launchPhotoPickerAndCrop() },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Crop, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Choose & Crop Photo")
            }

            if (!contact.photoCachePath.isNullOrBlank()) {
                TextButton(onClick = onRemovePhoto) {
                    Text("Remove Contact Photo", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Spacer(Modifier.height(6.dp))
            }

            // Quick Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = colors.acceptGreen.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onCallNumber(contact.phoneNumber) }
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.Call, "Call", tint = colors.acceptGreen)
                        Spacer(Modifier.height(2.dp))
                        Text("Call", style = MaterialTheme.typography.labelMedium, color = colors.acceptGreen)
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onMessageNumber(contact.phoneNumber) }
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Chat, "Message", tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        Spacer(Modifier.height(2.dp))
                        Text("Message", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onToggleFavorite)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = if (contact.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                            contentDescription = "Favorite",
                            tint = if (contact.isFavorite) Color(0xFFE3A018) else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (contact.isFavorite) "Starred" else "Favorite",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            // Show all merged phone numbers when contact has 2+ numbers
            if (contact.allNumbers.size > 1) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            text = "Phone Numbers (${contact.allNumbers.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        contact.allNumbers.forEachIndexed { idx, num ->
                            val clean = stripPhoneHyphens(num)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(clean, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = if (idx == 0) "Primary • ${contact.label}" else "Additional #${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onMessageNumber(clean) }) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Chat,
                                        contentDescription = "Message $clean",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = { onCallNumber(clean) }) {
                                    Icon(
                                        Icons.Rounded.Call,
                                        contentDescription = "Call $clean",
                                        tint = colors.acceptGreen,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (idx < contact.allNumbers.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            // Editable Details Section
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Edit Contact Details", style = MaterialTheme.typography.titleMedium)

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = stripPhoneHyphens(it) },
                    label = { Text("Primary Phone Number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Label",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Mobile", "Work", "Home").forEach { option ->
                        FilterChip(
                            selected = label.equals(option, ignoreCase = true),
                            onClick = { label = option },
                            label = { Text(option) }
                        )
                    }
                }

                Text(
                    text = "Account Source",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ContactAccountSource.entries.forEach { source ->
                        FilterChip(
                            selected = accountSource == source,
                            onClick = { accountSource = source },
                            label = { Text(source.label) }
                        )
                    }
                }

                if (accountSource == ContactAccountSource.GOOGLE) {
                    OutlinedTextField(
                        value = accountName,
                        onValueChange = { accountName = it },
                        label = { Text("Google Account (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = {
                    if (name.isNotBlank() && phone.isNotBlank()) {
                        onSave(
                            name,
                            stripPhoneHyphens(phone),
                            label,
                            email.takeIf { it.isNotBlank() },
                            accountSource,
                            if (accountSource == ContactAccountSource.GOOGLE) accountName.takeIf { it.isNotBlank() } else null
                        )
                        onDismiss()
                    }
                },
                enabled = name.isNotBlank() && phone.isNotBlank(),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(Icons.Rounded.Save, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save Changes")
            }

            Spacer(Modifier.height(10.dp))

            // Delete action lives strictly inside Contact Card detail view with warning confirmation
            OutlinedButton(
                onClick = { confirmDelete = true },
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Delete Contact")
            }
        }
    }

    pendingCropUri?.let { uri ->
        PhotoCropDialog(
            sourceUri = uri,
            contactName = contact.name,
            onCancel = { pendingCropUri = null },
            onConfirmCrop = { croppedBitmap ->
                pendingCropUri = null
                onSaveCroppedPhoto(croppedBitmap)
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = "Warning",
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Delete Contact?") },
            text = {
                Text(
                    "Are you sure you want to delete ${contact.name} (${stripPhoneHyphens(contact.phoneNumber)})? " +
                        "This removes the contact from SmartDial and cannot be undone."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                        onDismiss()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
