# SQLCipher Android
-keep class net.zetetic.database.** { *; }
-dontwarn net.zetetic.database.**

# Room & KSP généré
-keep class * extends androidx.room.RoomDatabase
-keep class androidx.room.** { *; }
-dontwarn androidx.room.**

# Entités et DAO de l'application (noms de colonnes / constructeurs)
-keepclassmembers,allowobfuscation class bi.tapay.platform.cartography.data.** {
    <init>(...);
}

# WorkManager SyncWorker
-keep class bi.tapay.platform.cartography.sync.SyncWorker {
    <init>(...);
}