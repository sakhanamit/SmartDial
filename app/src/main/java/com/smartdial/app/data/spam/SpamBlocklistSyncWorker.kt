package com.smartdial.app.data.spam

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.smartdial.app.SmartDialApp
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Lightweight local cache for the self-hosted `spam_list.json` feed metadata
 * and prefix rules. Stored purely on-device in SharedPreferences.
 */
object SpamBlocklistCache {
    private const val PREFS_NAME = "smartdial_spam_feed"
    private const val KEY_VERSION = "feed_version"
    private const val KEY_UPDATED_AT = "feed_updated_at"
    private const val KEY_ETAG = "feed_etag"
    private const val KEY_LAST_SYNC_MILLIS = "feed_last_sync_millis"
    private const val KEY_PREFIXES = "feed_prefixes"

    fun getEtag(context: Context): String? =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ETAG, null)

    fun getVersion(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_VERSION, 0)

    fun getLastSyncMillis(context: Context): Long =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_SYNC_MILLIS, 0L)

    fun getPrefixes(context: Context): List<SpamFeedPrefix> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PREFIXES, null)
        return SpamBlocklistFeed.decodePrefixes(raw)
    }

    fun matchPrefix(context: Context, rawPhoneNumber: String): SpamFeedPrefix? {
        val prefixes = getPrefixes(context)
        if (prefixes.isEmpty()) return null
        val candidates = SpamBlocklistFeed.candidatePrefixes(rawPhoneNumber)
        return prefixes.firstOrNull { rule ->
            candidates.any { candidate -> candidate.startsWith(rule.prefix) }
        }
    }

    fun saveFeedMetadata(
        context: Context,
        version: Int,
        updatedAt: String,
        etag: String?,
        prefixes: List<SpamFeedPrefix>,
        syncedAtMillis: Long = System.currentTimeMillis()
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_VERSION, version)
            .putString(KEY_UPDATED_AT, updatedAt)
            .putString(KEY_ETAG, etag)
            .putLong(KEY_LAST_SYNC_MILLIS, syncedAtMillis)
            .putString(KEY_PREFIXES, SpamBlocklistFeed.encodePrefixes(prefixes))
            .apply()
    }

    fun touchLastSync(context: Context, syncedAtMillis: Long = System.currentTimeMillis()) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_SYNC_MILLIS, syncedAtMillis)
            .apply()
    }
}

/**
 * WorkManager worker that downloads the static `spam_list.json` feed from GitHub
 * once a day over Wi-Fi and updates local Room spam entries while preserving
 * user overrides (`USER` and `USER_ALLOWED`).
 *
 * Zero server cost — only downloads the public feed; call numbers never leave the device.
 */
class SpamBlocklistSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? SmartDialApp ?: return Result.failure()
        return runCatching {
            val existingEtag = SpamBlocklistCache.getEtag(applicationContext)
            when (val fetch = fetchFeed(SpamBlocklistFeed.DEFAULT_FEED_URL, existingEtag)) {
                is FetchResult.NotModified -> {
                    SpamBlocklistCache.touchLastSync(applicationContext)
                    Result.success()
                }
                is FetchResult.Downloaded -> {
                    val feed = SpamBlocklistFeed.parseOrNull(fetch.body)
                        ?: return@runCatching Result.failure()
                    app.repository.syncRemoteBlocklist(feed.entries)
                    SpamBlocklistCache.saveFeedMetadata(
                        context = applicationContext,
                        version = feed.version,
                        updatedAt = feed.updatedAt,
                        etag = fetch.etag,
                        prefixes = feed.prefixes
                    )
                    Result.success()
                }
                is FetchResult.Error -> {
                    if (runAttemptCount < 3) Result.retry() else Result.failure()
                }
            }
        }.getOrElse {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    private sealed class FetchResult {
        data object NotModified : FetchResult()
        data class Downloaded(val body: String, val etag: String?) : FetchResult()
        data class Error(val code: Int) : FetchResult()
    }

    private fun fetchFeed(feedUrl: String, etag: String?): FetchResult {
        val url = URL(feedUrl)
        // Enforce HTTPS and pinned GitHub raw host to prevent downgrade or open-redirect attacks
        if (!url.protocol.equals("https", ignoreCase = true) ||
            !url.host.equals("raw.githubusercontent.com", ignoreCase = true)
        ) {
            return FetchResult.Error(-1)
        }
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            useCaches = false
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            if (!etag.isNullOrBlank()) {
                setRequestProperty("If-None-Match", etag)
            }
        }
        return try {
            val code = connection.responseCode
            when (code) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> FetchResult.NotModified
                HttpURLConnection.HTTP_OK -> {
                    val body = readBoundedUtf8(connection, SpamBlocklistFeed.MAX_FEED_BYTES)
                        ?: return FetchResult.Error(code)
                    FetchResult.Downloaded(body, connection.getHeaderField("ETag"))
                }
                else -> FetchResult.Error(code)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun readBoundedUtf8(connection: HttpURLConnection, maxBytes: Int): String? {
        BufferedInputStream(connection.inputStream).use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) return null
                out.write(buffer, 0, read)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "smartdial_spam_blocklist_sync_daily"

        fun schedulePeriodic(context: Context, wifiOnly: Boolean = true) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<SpamBlocklistSyncWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun enqueueImmediate(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<SpamBlocklistSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueue(request)
        }
    }
}
