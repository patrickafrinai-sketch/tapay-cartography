package bi.tapay.platform.cartography

import android.app.Application
import bi.tapay.platform.cartography.data.CDb
import bi.tapay.platform.cartography.data.PassphraseProvider
import bi.tapay.platform.cartography.sync.HttpSyncApi
import bi.tapay.platform.cartography.sync.SyncHub
import bi.tapay.platform.cartography.sync.SyncProvider

/**
 * Point d'entrée de l'application : initialise la base Room chiffrée (CDb)
 * avant de démarrer le moteur de synchronisation hors-ligne (SyncHub).
 */
class CartoApp : Application(), SyncProvider {
    lateinit var db: CDb
        private set

    private lateinit var syncHub: SyncHub

    // Expose SyncHub via SyncProvider pour CartoVM et SyncWorker
    override val sync: SyncHub
        get() = syncHub

    override fun onCreate() {
        super.onCreate()

        // 1. Toujours initialiser la base locale en premier
        val database = CDb.build(this)
        db = database

        // 2. Créer l'API HTTP (pointant sur BuildConfig.SYNC_BASE_URL / endpoints Swagger)
        val api = HttpSyncApi(
            ctx = this,
            passphraseProvider = PassphraseProvider(this)
        )

        // 3. Initialiser et démarrer SyncHub (écoute réseau + WorkManager)
        val hub = SyncHub(
            ctx = this,
            dao = database.outboxDao(),
            api = api
        )
        syncHub = hub
        hub.start()
    }

    override fun onTerminate() {
        if (::syncHub.isInitialized) {
            syncHub.close()
        }
        super.onTerminate()
    }
}