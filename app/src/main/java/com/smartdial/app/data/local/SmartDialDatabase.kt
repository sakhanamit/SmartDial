package com.smartdial.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.smartdial.app.domain.model.CallDirection
import java.util.concurrent.TimeUnit

@Database(
    entities = [
        ContactEntity::class,
        CallLogEntity::class,
        SpamEntryEntity::class,
        CallRecordingEntity::class,
        PhotoCacheEntity::class,
        PhotoSuggestionEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class SmartDialDatabase : RoomDatabase() {
    abstract fun contactDao(): ContactDao
    abstract fun callLogDao(): CallLogDao
    abstract fun spamDao(): SpamDao
    abstract fun recordingDao(): RecordingDao
    abstract fun photoSyncDao(): PhotoSyncDao

    companion object {
        @Volatile
        private var INSTANCE: SmartDialDatabase? = null

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE spam_list ADD COLUMN source TEXT NOT NULL DEFAULT 'USER'")
            }
        }

        fun getInstance(context: Context): SmartDialDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SmartDialDatabase::class.java,
                    "smartdial.db"
                )
                    .addMigrations(MIGRATION_5_6)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }

        /**
         * Kept as a no-op so SmartDial starts clean with only real device contacts and call logs
         * (no synthetic test contacts, fake call history, or hardcoded spam entries).
         */
        suspend fun seedIfEmpty(@Suppress("UNUSED_PARAMETER") db: SmartDialDatabase) {
            // Clean startup: real data is synced from Android ContactsContract & CallLog.
        }
    }
}
