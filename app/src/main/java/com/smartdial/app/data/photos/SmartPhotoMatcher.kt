package com.smartdial.app.data.photos

import com.smartdial.app.domain.model.Contact
import com.smartdial.app.domain.model.GooglePhotosMediaItem
import com.smartdial.app.domain.model.PhotoSuggestion
import com.smartdial.app.domain.model.PhotoSuggestionStatus
import kotlin.math.min

/**
 * Pure-Kotlin contact-to-photo matching engine that scores Google Photos media items
 * against contacts using:
 *  - Face-cluster label matching (when available from user-selected Photos metadata)
 *  - Name & email token matching in filename / description
 *  - Portrait orientation & resolution suitability for full-screen caller ID
 *  - Capture recency boost
 */
object SmartPhotoMatcher {

    const val DEFAULT_MIN_CONFIDENCE = 0.55f

    data class ScoredCandidate(
        val mediaItem: GooglePhotosMediaItem,
        val confidence: Float,
        val reasons: List<String>
    )

    fun matchForContact(
        contact: Contact,
        candidates: List<GooglePhotosMediaItem>,
        minConfidence: Float = DEFAULT_MIN_CONFIDENCE
    ): List<ScoredCandidate> {
        val nameTokens = tokenize(contact.name)
        val emailPrefixTokens = contact.email
            ?.substringBefore('@')
            ?.let { tokenize(it.replace('.', ' ').replace('_', ' ')) }
            .orEmpty()

        val now = System.currentTimeMillis()
        val ninetyDaysMs = 90L * 24 * 60 * 60 * 1000L

        return candidates.mapNotNull { item ->
            var score = 0f
            val reasons = mutableListOf<String>()

            val cluster = item.faceClusterLabel?.trim().orEmpty()
            if (cluster.isNotEmpty()) {
                when {
                    cluster.equals(contact.name.trim(), ignoreCase = true) -> {
                        score += 0.62f
                        reasons += "Face group match"
                    }
                    nameTokens.any { it.length >= 3 && cluster.contains(it, ignoreCase = true) } -> {
                        score += 0.48f
                        reasons += "Partial face label"
                    }
                }
            }

            val metaText = "${item.fileName} ${item.description}".lowercase()
            val fullNameHits = nameTokens.count { it.length >= 3 && metaText.contains(it) }
            if (fullNameHits > 0) {
                val boost = if (fullNameHits >= 2) 0.42f else 0.28f
                score += boost
                reasons += if (fullNameHits >= 2) "Name match in metadata" else "Keyword match"
            } else if (emailPrefixTokens.any { it.length >= 4 && metaText.contains(it) }) {
                score += 0.22f
                reasons += "Email handle match"
            }

            // Skip unrelated images with no identity signal at all
            if (score <= 0f) return@mapNotNull null

            // Bonus for crisp high-res portrait suitable for full-screen incoming call screen
            if (item.heightPx >= item.widthPx && item.widthPx >= 720) {
                score += 0.14f
                reasons += "High-res portrait"
            } else if (item.widthPx >= 640 && item.heightPx >= 640) {
                score += 0.08f
                reasons += "Sharp resolution"
            }

            // Recency bonus
            if (item.capturedAtMillis > 0L && (now - item.capturedAtMillis) <= ninetyDaysMs) {
                score += 0.08f
                reasons += "Recent photo"
            }

            val clamped = min(score, 0.99f)
            if (clamped >= minConfidence) {
                ScoredCandidate(item, clamped, reasons)
            } else {
                null
            }
        }.sortedByDescending { it.confidence }
    }

    fun buildSuggestions(
        contacts: List<Contact>,
        mediaItems: List<GooglePhotosMediaItem>,
        minConfidence: Float = DEFAULT_MIN_CONFIDENCE,
        nowMillis: Long = System.currentTimeMillis()
    ): List<PhotoSuggestion> {
        return contacts.mapNotNull { contact ->
            val best = matchForContact(contact, mediaItems, minConfidence).firstOrNull()
                ?: return@mapNotNull null
            PhotoSuggestion(
                id = 0L,
                contactId = contact.id,
                contactName = contact.name,
                mediaItemId = best.mediaItem.mediaItemId,
                previewKey = best.mediaItem.bundledKey,
                remoteUrl = best.mediaItem.baseUrl,
                cachedPreviewPath = null,
                confidenceScore = best.confidence,
                matchReason = best.reasons.joinToString(" • "),
                status = PhotoSuggestionStatus.PENDING,
                createdAtMillis = nowMillis
            )
        }.sortedByDescending { it.confidenceScore }
    }

    private fun tokenize(input: String): List<String> =
        input.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotBlank() }
}
