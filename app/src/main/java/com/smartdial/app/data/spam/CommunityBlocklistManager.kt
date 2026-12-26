package com.smartdial.app.data.spam

import android.content.Context
import com.smartdial.app.domain.spam.SpamEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class BlocklistSyncResult(
    val updated: Boolean,
    val entryCount: Int,
    val message: String
)

/**
 * Pure one-way, read-only downloader for an open community spam blocklist JSON file.
 * Strictly zero data collection: sends a plain HTTPS GET request with NO phone numbers,
 * NO query parameters, NO device IDs, and NO user uploads of any kind.
 */
class CommunityBlocklistManager(private val context: Context) {

    private val localFile: File = File(context.filesDir, LOCAL_FILE_NAME)

    fun loadCachedMap(): Map<String, String> {
        if (!localFile.exists()) return emptyMap()
        return runCatching { parseBlocklistJson(localFile.readText()) }.getOrDefault(emptyMap())
    }

    fun cachedCount(): Int = loadCachedMap().size

    suspend fun syncIfStale(lastUpdatedMillis: Long, minIntervalHours: Long = 24L): BlocklistSyncResult? {
        val elapsed = System.currentTimeMillis() - lastUpdatedMillis
        if (lastUpdatedMillis > 0L && elapsed < minIntervalHours * 60L * 60L * 1000L) {
            return null
        }
        return forceSync()
    }

    suspend fun forceSync(feedUrl: String = DEFAULT_FEED_URL): BlocklistSyncResult = withContext(Dispatchers.IO) {
        val parsedUrl = runCatching { URL(feedUrl) }.getOrNull()
        if (parsedUrl == null ||
            !parsedUrl.protocol.equals("https", ignoreCase = true) ||
            !parsedUrl.host.equals("sakhanamit.github.io", ignoreCase = true)
        ) {
            return@withContext BlocklistSyncResult(
                updated = false,
                entryCount = cachedCount(),
                message = "Rejected untrusted blocklist feed URL"
            )
        }
        val conn = runCatching {
            (parsedUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                useCaches = true
                instanceFollowRedirects = false
                // Plain read-only GET — zero identifying headers or payloads
            }
        }.getOrNull() ?: return@withContext BlocklistSyncResult(
            updated = false,
            entryCount = cachedCount(),
            message = "Offline — using local blocklist"
        )

        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext BlocklistSyncResult(
                    updated = false,
                    entryCount = cachedCount(),
                    message = if (code == 404) "Blocklist feed not published yet (using local list)" else "Could not update blocklist (HTTP $code)"
                )
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            if (body.length > MAX_FEED_BYTES) {
                return@withContext BlocklistSyncResult(
                    updated = false,
                    entryCount = cachedCount(),
                    message = "Blocklist feed exceeded size limit"
                )
            }
            val parsed = parseBlocklistJson(body)
            val tmp = File(context.filesDir, "$LOCAL_FILE_NAME.tmp")
            tmp.writeText(body)
            if (!tmp.renameTo(localFile)) {
                tmp.copyTo(localFile, overwrite = true)
                tmp.delete()
            }
            BlocklistSyncResult(
                updated = true,
                entryCount = parsed.size,
                message = "Updated local blocklist (${parsed.size} entries)"
            )
        } catch (_: Exception) {
            BlocklistSyncResult(
                updated = false,
                entryCount = cachedCount(),
                message = "Offline — using local blocklist"
            )
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val DEFAULT_FEED_URL = "https://sakhanamit.github.io/SmartDial/spam_blocklist.json"
        private const val LOCAL_FILE_NAME = "spam_blocklist.json"
        private const val MAX_FEED_BYTES = 2 * 1024 * 1024 // 2 MB cap

        fun parseBlocklistJson(jsonText: String): Map<String, String> {
            val root = JSONObject(jsonText)
            val array = root.optJSONArray("entries") ?: return emptyMap()
            val result = mutableMapOf<String, String>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val rawNum = obj.optString("number").trim()
                val key = SpamEngine.canonicalKey(rawNum)
                if (key.length < 6) continue
                // Never allow a remote feed to tag TRAI 140/1600/1601 designated series as spam
                if (SpamEngine.classifyIndiaSeries(rawNum) != com.smartdial.app.domain.spam.IndiaSeriesCategory.NONE) {
                    continue
                }
                val reason = obj.optString("reason", "Community spam report").trim()
                    .ifEmpty { "Community spam report" }
                result[key] = reason
            }
            return result
        }
    }
}
