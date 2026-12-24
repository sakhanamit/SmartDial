package com.smartdial.app.ui.components

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun formatDurationTimer(seconds: Long): String {
    val hrs = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hrs > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

fun formatCallDurationHuman(seconds: Long): String {
    if (seconds <= 0) return ""
    val mins = seconds / 60
    val secs = seconds % 60
    return when {
        mins >= 60 -> "${mins / 60}h ${mins % 60}m"
        mins > 0 -> "${mins}m ${secs}s"
        else -> "${secs}s"
    }
}

fun formatRelativeTimestamp(timestampMillis: Long): String {
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = timestampMillis }
    val timeText = SimpleDateFormat("h:mm a", Locale.US).format(Date(timestampMillis))

    return when {
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR) -> {
            "$timeText, Today"
        }

        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR) == 1 -> {
            "$timeText, Yesterday"
        }

        else -> {
            SimpleDateFormat("MMM d, h:mm a", Locale.US).format(Date(timestampMillis))
        }
    }
}

/**
 * Strips formatting hyphens/spaces/parentheses so dialed numbers match stored contacts cleanly
 * (e.g., `9760363` instead of `976-036-3`).
 */
fun formatDialQueryDisplay(digits: String): String =
    digits.filter { it in '0'..'9' || it == '+' || it == '*' || it == '#' }

/**
 * Removes visual hyphens and parentheses from displayed phone numbers while preserving leading `+`.
 */
fun stripPhoneHyphens(phone: String): String =
    phone.filter { it in '0'..'9' || it == '+' || it == '*' || it == '#' }
