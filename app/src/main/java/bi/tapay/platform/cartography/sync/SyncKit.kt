package bi.tapay.platform.cartography.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.room.*
import androidx.work.*
import bi.tapay.platform.cartography.BuildConfig
import bi.tapay.platform.cartography.data.PassphraseProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

/*
- SYNCHRONISATION HORS-LIGNE -> SERVEUR (outbox)
- 1. Chaque écriture locale ajoute une tâche dans la table `outbox` (SyncHub.enqueue).
- 2. Dès qu'il y a du réseau : envoi automatique (WorkManager + écoute réseau + déclenchement immédiat) ou bouton « Mettre à jour ».
- 3. Chaque élément accepté passe en SYNCED ; en cas d'erreur réseau ou 5xx, il est réessayé.
- Les secrets (PIN, hash, sel, passphrase DB) ne sont JAMAIS envoyés.
 */

object ApiConfig {
    // Utilise BuildConfig.SYNC_BASE_URL (http://192.168.4.40:8950 en debug) avec repli local
    val BASE_URL: String
        get() = BuildConfig.SYNC_BASE_URL.ifBlank { "http://192.168.4.40:8950" }

    // Endpoints des lignes (route)
    const val CREATE_ROUTE_PATH = "/api/v1/route/create-route"
    const val UPDATE_ROUTE_PATH = "/api/v1/route/update-route"

    // Endpoints des arrêts (busStop)
    const val CREATE_STOP_PATH = "/api/v1/bus-stop/create-busStop"
    const val UPDATE_STOP_PATH = "/api/v1/bus-stop/update-busStop"

    /** Jeton d'authentification optionnel si le backend exige un Bearer token. */
    fun token(ctx: Context): String = ""
}

object SyncSql {
    const val CREATE =
        "CREATE TABLE IF NOT EXISTS `outbox` (`id` TEXT NOT NULL, `entity` TEXT NOT NULL, `entityId` TEXT NOT NULL, `op` TEXT NOT NULL, `payload` TEXT NOT NULL, `status` TEXT NOT NULL, `attempts` INTEGER NOT NULL, `lastError` TEXT, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
}

@Entity(tableName = "outbox")
data class OutboxItem(
    @PrimaryKey val id: String,
    val entity: String,      // "route" / "bus_route" ou "busStop" / "bus_stop"
    val entityId: String,
    val op: String,          // UPSERT | DELETE
    val payload: String,     // JSON sérialisé
    val status: String = "PENDING",
    val attempts: Int = 0,
    val lastError: String? = null,
    val createdAt: Long
)

@Dao
interface OutboxDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(i: OutboxItem)

    @Query("DELETE FROM outbox WHERE entity=:e AND entityId=:i AND op='UPSERT' AND status!='SYNCED'")
    suspend fun dropPendingUpserts(e: String, i: String)

    @Query("SELECT * FROM outbox WHERE status!='SYNCED' AND attempts<10 ORDER BY createdAt LIMIT :n")
    suspend fun pending(n: Int): List<OutboxItem>

    @Query("SELECT * FROM outbox WHERE status!='SYNCED' AND attempts<10 AND entity IN (:e) ORDER BY createdAt LIMIT :n")
    suspend fun pendingFor(e: List<String>, n: Int): List<OutboxItem>

    @Query("UPDATE outbox SET status='SYNCED', lastError=NULL WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    @Query("UPDATE outbox SET status='FAILED', attempts=attempts+1, lastError=:err WHERE id=:id")
    suspend fun markFailed(id: String, err: String)

    @Query("SELECT COUNT(*) FROM outbox WHERE status!='SYNCED'")
    fun pendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM outbox WHERE status!='SYNCED' AND entity IN (:e)")
    suspend fun countIn(e: List<String>): Int

    @Query("DELETE FROM outbox WHERE status='SYNCED' AND createdAt<:before")
    suspend fun purge(before: Long)
}

data class PushResult(val accepted: Set<String>, val rejected: Map<String, String>)
data class SyncResult(val sent: Int, val failed: Int, val note: String) // OK | NOT_CONFIGURED | OFFLINE | NETWORK_ERROR

interface SyncApi {
    val configured: Boolean
    suspend fun push(items: List<OutboxItem>): PushResult
}

interface SyncProvider {
    val sync: SyncHub
}

class SyncPrefs(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("tapay_sync", Context.MODE_PRIVATE)

    // Synchronisation automatique toujours active
    var auto: Boolean
        get() = true
        set(_) { p.edit().putBoolean("auto", true).apply() }

    var lastSyncAt: Long
        get() = p.getLong("last", 0)
        set(v) { p.edit().putLong("last", v).apply() }

    var lastNote: String
        get() = p.getString("note", "") ?: ""
        set(v) { p.edit().putString("note", v).apply() }

    var serverCursor: Long
        get() = p.getLong("cursor", 0L)
        set(v) { p.edit().putLong("cursor", v).apply() }

    val deviceId: String
        get() = p.getString("dev", null)
            ?: UUID.randomUUID().toString().also { p.edit().putString("dev", it).apply() }
}

/**
 * Envoie chaque élément de la `outbox` vers l'endpoint Swagger correspondant
 * (`POST` pour une création, `PUT` pour une mise à jour).
 */
class HttpSyncApi(
    private val ctx: Context,
    private val passphraseProvider: PassphraseProvider? = null
) : SyncApi {
    private val cleanBase: String
        get() = ApiConfig.BASE_URL.trim().trimEnd('/')

    // Accepte HTTP (réseau local Swagger) et HTTPS (production)
    override val configured: Boolean
        get() = cleanBase.startsWith("http://") || cleanBase.startsWith("https://")

    // Choisit la méthode HTTP et l'URL selon l'entité, l'opération et le drapeau _isUpdate
    private fun resolveRequest(item: OutboxItem, payloadJson: JSONObject): Pair<String, String>? {
        val isUpdate = payloadJson.optBoolean("_isUpdate", false) || item.op == "DELETE"
        return when (item.entity) {
            "route", "bus_route" -> {
                val path = if (isUpdate) ApiConfig.UPDATE_ROUTE_PATH else ApiConfig.CREATE_ROUTE_PATH
                val method = if (isUpdate) "PUT" else "POST"
                method to (cleanBase + path)
            }
            "busStop", "bus_stop" -> {
                val path = if (isUpdate) ApiConfig.UPDATE_STOP_PATH else ApiConfig.CREATE_STOP_PATH
                val method = if (isUpdate) "PUT" else "POST"
                method to (cleanBase + path)
            }
            else -> null
        }
    }

    override suspend fun push(items: List<OutboxItem>): PushResult = withContext(Dispatchers.IO) {
        val accepted = mutableSetOf<String>()
        val rejected = mutableMapOf<String, String>()

        for (item in items) {
            val jsonBody = JSONObject(item.payload)
            val target = resolveRequest(item, jsonBody)

            if (target == null) {
                rejected[item.id] = "Entité non supportée : ${item.entity}"
                continue
            }

            // Retire les champs techniques internes avant d'envoyer au serveur Swagger
            jsonBody.remove("_clientTs")
            jsonBody.remove("_isUpdate")

            val (method, urlStr) = target
            val rawBodyBytes = jsonBody.toString().toByteArray(Charsets.UTF_8)
            val conn = URL(urlStr).openConnection() as HttpURLConnection

            try {
                conn.requestMethod = method
                conn.connectTimeout = 15_000
                conn.readTimeout = 25_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                conn.setRequestProperty("Accept", "application/json")

                ApiConfig.token(ctx).takeIf { it.isNotBlank() }?.let {
                    conn.setRequestProperty("Authorization", "Bearer $it")
                }

                // Signature matérielle optionnelle de la requête
                passphraseProvider?.let { signer ->
                    runCatching {
                        val pubKeyB64 = signer.getDevicePublicKeyBase64()
                        val sigB64 = signer.signPayload(rawBodyBytes)
                        conn.setRequestProperty("X-Tapay-Device-Key", pubKeyB64)
                        conn.setRequestProperty("X-Tapay-Signature", sigB64)
                    }
                }

                conn.outputStream.use { it.write(rawBodyBytes) }

                val code = conn.responseCode
                val errBody = if (code !in 200..299) {
                    conn.errorStream?.bufferedReader()?.readText().orEmpty()
                } else {
                    ""
                }

                when {
                    code in 200..299 -> accepted.add(item.id)
                    code == 401 || code == 403 || code >= 500 -> throw IOException("HTTP $code")
                    else -> rejected[item.id] = "HTTP $code ${errBody.take(120)}"
                }
            } finally {
                conn.disconnect()
            }
        }

        PushResult(accepted = accepted, rejected = rejected)
    }
}

class SyncWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val hub = (applicationContext as SyncProvider).sync
        return if (hub.run(hub.autoSet()).note == "NETWORK_ERROR") Result.retry() else Result.success()
    }
}

object SyncScheduler {
    private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun enableAuto(ctx: Context) = WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
        "tapay_sync_periodic",
        ExistingPeriodicWorkPolicy.UPDATE,
        PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(net)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
    )

    fun requestNow(ctx: Context) = WorkManager.getInstance(ctx).enqueueUniqueWork(
        "tapay_sync_now",
        ExistingWorkPolicy.APPEND_OR_REPLACE,
        OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(net)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
    )
}

/** Centre de synchronisation : file d'attente, état du réseau, synchronisation toujours automatique et bouton toujours actif. */
class SyncHub(
    private val ctx: Context,
    private val dao: OutboxDao,
    private val api: SyncApi,
    private val autoEntities: () -> Set<String>? = { null },
    private val onSynced: suspend (List<OutboxItem>) -> Unit = {}
) {
    val prefs = SyncPrefs(ctx)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    val online = MutableStateFlow(false)
    val running = MutableStateFlow(false)

    // Toujours true : la synchronisation automatique ne peut pas être désactivée
    val auto = MutableStateFlow(true)
    val lastNote = MutableStateFlow(prefs.lastNote)
    val lastSyncAt = MutableStateFlow(prefs.lastSyncAt)
    val pending: StateFlow<Int> = dao.pendingCount().stateIn(scope, SharingStarted.Eagerly, 0)
    val configured get() = api.configured
    fun autoSet(): Set<String>? = autoEntities()

    fun start() {
        auto.value = true
        prefs.auto = true
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        online.value = cm.getNetworkCapabilities(cm.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                online.value = true
                if (pending.value > 0) {
                    SyncScheduler.requestNow(ctx)
                    syncNowAsync(autoSet())
                }
            }

            override fun onLost(network: Network) {
                online.value = false
            }
        })
        SyncScheduler.enableAuto(ctx)
        if (online.value && pending.value > 0) {
            syncNowAsync(autoSet())
        }
    }

    // Maintient toujours la synchronisation automatique active
    fun setAuto(@Suppress("UNUSED_PARAMETER") b: Boolean) {
        auto.value = true
        prefs.auto = true
        SyncScheduler.enableAuto(ctx)
        if (online.value && pending.value > 0) {
            SyncScheduler.requestNow(ctx)
            syncNowAsync(autoSet())
        }
    }

    /** Bouton « Mettre à jour » ou déclenchement automatique : envoi immédiat. */
    fun syncNowAsync(entities: Set<String>? = null) {
        scope.launch { run(entities) }
    }

    suspend fun enqueue(entity: String, entityId: String, payload: JSONObject, op: String = "UPSERT") {
        if (op == "UPSERT") dao.dropPendingUpserts(entity, entityId)
        dao.add(
            OutboxItem(
                id = UUID.randomUUID().toString(),
                entity = entity,
                entityId = entityId,
                op = op,
                payload = payload.put("_clientTs", System.currentTimeMillis()).toString(),
                createdAt = System.currentTimeMillis()
            )
        )
        if (online.value) {
            SyncScheduler.requestNow(ctx)
            syncNowAsync(autoSet())
        }
    }

    suspend fun run(entities: Set<String>? = null): SyncResult = mutex.withLock {
        if (entities != null && entities.isEmpty()) return@withLock SyncResult(0, 0, "OK")
        if (!api.configured) return@withLock finish(SyncResult(0, 0, "NOT_CONFIGURED"))
        if (!online.value) return@withLock finish(SyncResult(0, 0, "OFFLINE"))
        running.value = true
        var sent = 0
        var failed = 0
        var note = "OK"
        try {
            while (true) {
                val batch = if (entities == null) dao.pending(50) else dao.pendingFor(entities.toList(), 50)
                if (batch.isEmpty()) break
                val r = api.push(batch)
                if (r.accepted.isNotEmpty()) {
                    dao.markSynced(r.accepted.toList())
                    onSynced(batch.filter { it.id in r.accepted })
                    sent += r.accepted.size
                }
                r.rejected.forEach { (id, err) ->
                    dao.markFailed(id, err)
                    failed++
                }
                if (r.accepted.isEmpty()) break
            }
            dao.purge(System.currentTimeMillis() - 7L * 86_400_000)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            note = "NETWORK_ERROR"
        } finally {
            running.value = false
        }
        finish(SyncResult(sent, failed, note))
    }

    fun close() {
        scope.cancel()
    }

    private fun finish(r: SyncResult): SyncResult {
        lastNote.value = r.note
        prefs.lastNote = r.note
        if (r.note == "OK" && r.sent > 0) {
            val now = System.currentTimeMillis()
            lastSyncAt.value = now
            prefs.lastSyncAt = now
        }
        return r
    }
}

data class SyncLabels(
    val title: String = "Synchronisation",
    val online: String = "En ligne",
    val offline: String = "Hors ligne",
    val pending: String = "en attente",
    val auto: String = "Synchronisation automatique",
    val syncNow: String = "Mettre à jour",
    val last: String = "Dernière synchro",
    val never: String = "jamais",
    val notConfigured: String = "Serveur non configuré : les données restent enregistrées (chiffrées) sur l'appareil.",
    val error: String = "Échec de l'envoi, nouvel essai automatique.",
    val running: String = "Envoi en cours…"
)

@Composable
fun SyncCard(hub: SyncHub, l: SyncLabels = SyncLabels(), showAuto: Boolean = true) {
    val online by hub.online.collectAsState()
    val pending by hub.pending.collectAsState()
    val running by hub.running.collectAsState()
    val note by hub.lastNote.collectAsState()
    val last by hub.lastSyncAt.collectAsState()
    val formatter = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    ElevatedCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (online) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                    null,
                    tint = if (online) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(l.title, style = MaterialTheme.typography.titleMedium)
                    Text(if (online) l.online else l.offline, style = MaterialTheme.typography.bodySmall)
                }
                Text("$pending ${l.pending}", style = MaterialTheme.typography.titleSmall)
            }
            Text(
                "${l.last} : " + if (last == 0L) l.never else formatter.format(Date(last)),
                style = MaterialTheme.typography.bodySmall
            )
            if (!hub.configured) Text(l.notConfigured, style = MaterialTheme.typography.labelSmall)
            if (note == "NETWORK_ERROR") Text(l.error, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            if (showAuto) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(l.auto, Modifier.weight(1f))
                    Switch(checked = true, onCheckedChange = { hub.setAuto(true) }, enabled = false)
                }
            }
            // Bouton toujours activé
            Button({ hub.syncNowAsync() }, Modifier.fillMaxWidth(), enabled = true) {
                Icon(Icons.Filled.CloudUpload, null)
                Spacer(Modifier.width(8.dp))
                Text(if (running) l.running else l.syncNow)
            }
        }
    }
}

/** Bandeau discret affiché seulement s'il y a des données en attente (ou hors ligne) et qu'un serveur est configuré. */
@Composable
fun SyncBanner(hub: SyncHub, l: SyncLabels = SyncLabels()) {
    val online by hub.online.collectAsState()
    val pending by hub.pending.collectAsState()
    val running by hub.running.collectAsState()
    if (!hub.configured || (online && pending == 0 && !running)) return
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (online) MaterialTheme.colorScheme.primary.copy(alpha = .10f) else MaterialTheme.colorScheme.error.copy(alpha = .12f)
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (online) Icons.Filled.CloudUpload else Icons.Filled.CloudOff, null)
            Spacer(Modifier.width(8.dp))
            Text(
                (if (online) "" else l.offline + " • ") + "$pending ${l.pending}",
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium
            )
            if (online) {
                // Bouton toujours activé lorsqu'en ligne
                TextButton({ hub.syncNowAsync() }, enabled = true) {
                    Text(if (running) l.running else l.syncNow)
                }
            }
        }
    }
}