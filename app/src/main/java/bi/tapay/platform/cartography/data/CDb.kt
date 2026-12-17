package bi.tapay.platform.cartography.data

import android.content.Context
import androidx.room.*
import bi.tapay.platform.cartography.sync.OutboxDao
import bi.tapay.platform.cartography.sync.OutboxItem
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Dao
interface CartoDao {
    @Query("SELECT * FROM bus_route ORDER BY routeCode")
    suspend fun routes(): List<BusRoute>

    @Query("SELECT * FROM bus_stop ORDER BY routeCode, position")
    suspend fun stops(): List<BusStop>

    @Upsert
    suspend fun save(r: BusRoute)

    @Upsert
    suspend fun save(s: BusStop)

    @Upsert
    suspend fun saveRoutes(list: List<BusRoute>)

    @Upsert
    suspend fun saveStops(list: List<BusStop>)

    @Upsert
    suspend fun downloadRoutes(list: List<BusRoute>)

    @Upsert
    suspend fun downloadStops(list: List<BusStop>)

    /** Supprime un arrêt spécifique de la base de données locale */
    @Delete
    suspend fun deleteStop(stop: BusStop)
}

/** Base locale CHIFFRÉE (SQLCipher). La clé est générée au hasard et protégée par Android Keystore. */
@Database(
    entities = [BusRoute::class, BusStop::class, OutboxItem::class],
    version = 1,
    exportSchema = true
)
abstract class CDb : RoomDatabase() {
    abstract fun dao(): CartoDao
    abstract fun outboxDao(): OutboxDao

    /** Exécute une suite d'opérations DAO dans une transaction atomique Room. */
    suspend fun runInAtomicTx(block: suspend () -> Unit) {
        withTransaction {
            block()
        }
    }

    companion object {
        @Volatile
        private var instance: CDb? = null

        /** Ouvre la base avec une passphrase déjà déverrouillée par la session authentifiée. */
        fun build(context: Context, passphrase: ByteArray): CDb {
            return instance ?: synchronized(this) {
                instance ?: run {
                    System.loadLibrary("sqlcipher")
                    val keyCopy = passphrase.copyOf()
                    Room.databaseBuilder(
                        context.applicationContext,
                        CDb::class.java,
                        "cartography_v2.db"
                    )
                        .openHelperFactory(SupportOpenHelperFactory(keyCopy))
                        .build()
                        .also { instance = it }
                }
            }
        }

        /** Compatibilité si `CartoApp` appelle `CDb.build(context)` directement. */
        fun build(context: Context): CDb {
            val passphrase = PassphraseProvider(context).getPassphrase()
            return build(context, passphrase)
        }

        /** Ferme et réinitialise l'instance en mémoire lors d'un verrouillage complet. */
        fun closeInstance() {
            synchronized(this) {
                instance?.close()
                instance = null
            }
        }
    }
}