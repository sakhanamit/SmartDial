package com.smartdial.app.data.photos

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/**
 * Helper to open Google Photos directly on its search view pre-filled with a contact's name
 * so saved photos of that person appear immediately.
 */
object GooglePhotosSearchHelper {

    fun openSearchForContact(context: Context, contactName: String) {
        val cleanName = contactName.trim()
        if (cleanName.isEmpty()) return

        // Copy name to clipboard so user can also paste easily if the device Photos app opens on home
        runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Contact name", cleanName))
        }

        val encoded = Uri.encode(cleanName)
        val searchUri = Uri.parse("https://photos.google.com/search/$encoded")

        val photosIntent = Intent(Intent.ACTION_VIEW, searchUri).apply {
            setPackage("com.google.android.apps.photos")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val launchedInApp = runCatching {
            context.startActivity(photosIntent)
            true
        }.getOrDefault(false)

        if (!launchedInApp) {
            val fallbackIntent = Intent(Intent.ACTION_VIEW, searchUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val launchedBrowser = runCatching {
                context.startActivity(fallbackIntent)
                true
            }.getOrDefault(false)

            if (!launchedBrowser) {
                Toast.makeText(
                    context,
                    "Copied \"$cleanName\" — open Google Photos to search",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
        }

        Toast.makeText(
            context,
            "Searching Google Photos for \"$cleanName\"",
            Toast.LENGTH_SHORT
        ).show()
    }
}
