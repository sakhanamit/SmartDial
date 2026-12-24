package com.smartdial.app.telecom

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat

data class PermissionGroupSpec(
    val id: String,
    val title: String,
    val description: String,
    val permissions: List<String>,
    val isMandatory: Boolean = true
)

/**
 * Centralized runtime permissions and Android Telecom role helper (API 26–35).
 */
object PermissionHelper {

    fun requiredPermissionGroups(): List<PermissionGroupSpec> = buildList {
        add(
            PermissionGroupSpec(
                id = "phone",
                title = "Phone & Calling",
                description = "Place, answer, and manage cellular calls directly.",
                permissions = buildList {
                    add(Manifest.permission.CALL_PHONE)
                    add(Manifest.permission.READ_PHONE_STATE)
                    add(Manifest.permission.READ_PHONE_NUMBERS)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        add(Manifest.permission.ANSWER_PHONE_CALLS)
                    }
                },
                isMandatory = true
            )
        )
        add(
            PermissionGroupSpec(
                id = "contacts",
                title = "Contacts",
                description = "Match caller ID photos, names, and T9 smart search.",
                permissions = listOf(Manifest.permission.READ_CONTACTS),
                isMandatory = true
            )
        )
        add(
            PermissionGroupSpec(
                id = "call_log",
                title = "Call History",
                description = "Sync incoming, outgoing, missed, and blocked calls.",
                permissions = listOf(
                    Manifest.permission.READ_CALL_LOG,
                    Manifest.permission.WRITE_CALL_LOG
                ),
                isMandatory = true
            )
        )
        add(
            PermissionGroupSpec(
                id = "audio",
                title = "Microphone / Recording",
                description = "Enable the in-call recording toggle and audio capture.",
                permissions = listOf(Manifest.permission.RECORD_AUDIO),
                isMandatory = true
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(
                PermissionGroupSpec(
                    id = "notifications",
                    title = "Notifications",
                    description = "Show incoming call alerts, missed calls, and sync status.",
                    permissions = listOf(Manifest.permission.POST_NOTIFICATIONS),
                    isMandatory = false
                )
            )
        }
    }

    fun allRequestedPermissions(): Array<String> =
        requiredPermissionGroups().flatMap { it.permissions }.distinct().toTypedArray()

    fun missingPermissions(context: Context): List<String> =
        allRequestedPermissions().filter { !isPermissionGranted(context, it) }

    fun isPermissionGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun isGroupGranted(context: Context, group: PermissionGroupSpec): Boolean =
        group.permissions.all { isPermissionGranted(context, it) }

    fun areMandatoryPermissionsGranted(context: Context): Boolean =
        requiredPermissionGroups()
            .filter { it.isMandatory }
            .all { isGroupGranted(context, it) }

    fun isDefaultDialer(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                return roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
            }
        }
        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        return telecomManager?.defaultDialerPackage == context.packageName
    }

    fun isDialerRoleAvailable(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            roleManager?.isRoleAvailable(RoleManager.ROLE_DIALER) == true
        } else {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        }
    }

    fun createDefaultDialerIntent(context: Context): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager ?: return null
            if (roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
            } else null
        } else {
            Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
            }
        }
    }

    fun isCallScreeningRoleHeld(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager ?: return false
        return roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) &&
            roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
    }

    fun createCallScreeningRoleIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager ?: return null
        return if (roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
        } else null
    }

    fun createAppSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
