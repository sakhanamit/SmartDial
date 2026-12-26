# Room & database entities/DAOs
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class androidx.room.** { *; }
-keep class com.smartdial.app.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase

# Telecom services & WorkManager workers (instantiated by reflection)
-keep class com.smartdial.app.telecom.SmartDialInCallService { *; }
-keep class com.smartdial.app.telecom.SmartDialScreeningService { *; }
-keep class com.smartdial.app.data.photos.ContactPhotoSyncWorker { *; }
-keep class com.smartdial.app.data.spam.SpamBlocklistSyncWorker { *; }
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Domain models & DataStore
-keep class com.smartdial.app.domain.model.** { *; }
-keep class androidx.datastore.** { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Keep Kotlin metadata for Compose / Coroutines
-dontwarn kotlinx.coroutines.**
-dontwarn org.slf4j.**
