package com.smartdial.app

import android.app.Application
import com.smartdial.app.data.local.SmartDialDatabase
import com.smartdial.app.data.photos.ContactPhotoCacheManager
import com.smartdial.app.data.photos.ContactPhotoSyncWorker
import com.smartdial.app.data.photos.GooglePhotosRepository
import com.smartdial.app.data.preferences.UserPreferencesRepository
import com.smartdial.app.data.repository.DialerRepository
import com.smartdial.app.data.spam.SpamBlocklistCache
import com.smartdial.app.data.spam.SpamBlocklistSyncWorker
import com.smartdial.app.telecom.CallManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SmartDialApp : Application() {

    lateinit var database: SmartDialDatabase
        private set

    lateinit var repository: DialerRepository
        private set

    lateinit var preferencesRepository: UserPreferencesRepository
        private set

    lateinit var photoCacheManager: ContactPhotoCacheManager
        private set

    lateinit var googlePhotosRepository: GooglePhotosRepository
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        database = SmartDialDatabase.getInstance(this)
        repository = DialerRepository(database) { number ->
            SpamBlocklistCache.matchPrefix(this, number)
        }
        preferencesRepository = UserPreferencesRepository(this)
        photoCacheManager = ContactPhotoCacheManager(this)
        googlePhotosRepository = GooglePhotosRepository(this, database, repository, photoCacheManager)
        CallManager.init(this, repository, preferencesRepository)

        appScope.launch {
            repository.ensureSeeded()
            googlePhotosRepository.syncNow()
            val prefs = preferencesRepository.preferencesFlow.first()
            if (prefs.googlePhotosAutoSync) {
                ContactPhotoSyncWorker.schedulePeriodic(this@SmartDialApp, prefs.googlePhotosWifiOnly)
            }
            SpamBlocklistSyncWorker.schedulePeriodic(this@SmartDialApp, wifiOnly = true)
        }
    }
}
