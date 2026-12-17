package bi.tapay.platform.cartography

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import bi.tapay.platform.cartography.data.BusRoute
import bi.tapay.platform.cartography.data.BusStop
import bi.tapay.platform.cartography.domain.LinesJson
import bi.tapay.platform.cartography.domain.RouteRules
import bi.tapay.platform.cartography.domain.toApiPayload
import bi.tapay.platform.cartography.domain.toSync
import bi.tapay.platform.cartography.sync.SyncHub
import kotlinx.coroutines.launch
import java.util.Collections
import java.util.UUID

/**
 * Cerveau de l'application. Chaque action suit toujours le même chemin :
 * 1) vérifier la session déverrouillée et les règles (RouteRules)
 * 2) enregistrer dans la base chiffrée et la file outbox dans une transaction atomique
 * 3) recalculer la ligne (GPS + kilomètres) si ses arrêts ont changé
 * 4) rafraîchir l'écran
 */
class CartoVM(app: Application) : AndroidViewModel(app) {
    private val cartoApp = app as CartoApp
    private val db = cartoApp.db
    private val dao = db.dao()
    val sync: SyncHub = cartoApp.sync

    var sessionUnlocked by mutableStateOf(false)
        private set

    var routes by mutableStateOf<List<BusRoute>>(emptyList())
        private set

    var stops by mutableStateOf<List<BusStop>>(emptyList())
        private set

    var selectedRouteCode by mutableStateOf<String?>(null)
    var msg by mutableStateOf<String?>(null)

    /** Appelé après validation du PIN et déverrouillage de la session. */
    fun onSessionUnlocked() = viewModelScope.launch {
        sessionUnlocked = true
        refresh()
    }

    /** Appelé lors de la déconnexion pour verrouiller et purger l'état sensible en mémoire. */
    fun onSessionLocked() {
        sessionUnlocked = false
        routes = emptyList()
        stops = emptyList()
        selectedRouteCode = null
        msg = null
    }

    /** Point d'entrée unique utilisé notamment depuis HelpScreen lors de la déconnexion. */
    fun lockSession() {
        onSessionLocked()
    }

    private suspend fun refresh() {
        if (!sessionUnlocked) return
        routes = dao.routes()
        stops = dao.stops()
        if (routes.none { it.routeCode == selectedRouteCode }) {
            selectedRouteCode = routes.firstOrNull()?.routeCode
        }
    }

    fun stopsOf(code: String): List<BusStop> =
        stops.filter { it.routeCode == code }.sortedBy { it.position }

    private suspend fun persist(r: BusRoute, isUpdate: Boolean = false) {
        db.runInAtomicTx {
            dao.save(r)
            sync.enqueue(
                entity = "bus_route",
                entityId = r.busRouteId,
                payload = r.toApiPayload(isUpdate = isUpdate),
                op = "UPSERT"
            )
        }
    }

    private suspend fun persist(s: BusStop, op: String = "UPSERT", isUpdate: Boolean = false) {
        val parentRoute = dao.routes().firstOrNull { it.routeCode == s.routeCode }
        db.runInAtomicTx {
            dao.save(s)
            sync.enqueue(
                entity = "bus_stop",
                entityId = s.busStopId,
                payload = s.toApiPayload(route = parentRoute, isUpdate = isUpdate),
                op = op
            )
        }
    }

    private suspend fun recalc(routeCode: String) {
        val r = dao.routes().firstOrNull { it.routeCode == routeCode } ?: return
        val updated = RouteRules.recalc(r, dao.stops().filter { it.routeCode == routeCode })
        if (updated != r) {
            persist(updated, isUpdate = true)
        }
    }

    // ---------------- LIGNES ----------------

    /**
     * Crée ou met à jour une ligne.
     * @param onDone null = succès, sinon message d'erreur à afficher.
     */
    fun saveRoute(
        existing: BusRoute?,
        code: String,
        start: String,
        arrival: String,
        onDone: (String?) -> Unit
    ) = viewModelScope.launch {
        if (!sessionUnlocked) return@launch onDone("Session verrouillée.")
        val cleanCode = existing?.routeCode ?: code.trim().uppercase()
        val cleanStart = start.trim()
        val cleanArrival = arrival.trim()

        val err = RouteRules.validateRoute(
            cleanCode,
            cleanStart,
            cleanArrival,
            dao.routes(),
            existing?.busRouteId
        )
        if (err != null) return@launch onDone(err)

        val now = System.currentTimeMillis()
        val isUpdate = existing != null
        val route = existing?.copy(
            startingRoute = cleanStart,
            arrivalRoute = cleanArrival,
            updatedAt = now
        ) ?: BusRoute(
            busRouteId = UUID.randomUUID().toString(),
            routeCode = cleanCode,
            startingRoute = cleanStart,
            arrivalRoute = cleanArrival,
            startingLatitude = 0.0,
            startingLongitude = 0.0,
            arrivalLatitude = 0.0,
            arrivalLongitude = 0.0,
            routeKilometer = 0,
            routeStatus = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )

        persist(route, isUpdate = isUpdate)
        selectedRouteCode = cleanCode
        refresh()
        onDone(null)
    }

    /** Active ou désactive une ligne sans la supprimer afin de préserver la cohérence de l'historique. */
    fun toggleRoute(r: BusRoute) = viewModelScope.launch {
        if (!sessionUnlocked) return@launch
        persist(
            r.copy(
                routeStatus = if (r.routeStatus == "ACTIVE") "INACTIVE" else "ACTIVE",
                updatedAt = System.currentTimeMillis()
            ),
            isUpdate = true
        )
        refresh()
    }

    // ---------------- ARRÊTS ----------------

    fun saveStop(
        existing: BusStop?,
        routeCode: String,
        code: String,
        name: String,
        lat: Double?,
        lng: Double?,
        fare: Double,
        onDone: (String?) -> Unit
    ) = viewModelScope.launch {
        if (!sessionUnlocked) return@launch onDone("Session verrouillée.")
        val cleanCode = code.trim().uppercase()
        val cleanName = name.trim()

        val err = RouteRules.validateStop(
            cleanCode,
            cleanName,
            lat,
            lng,
            dao.stops(),
            existing?.busStopId
        )
        if (err != null) return@launch onDone(err)

        val validLat = lat!!
        val validLng = lng!!
        val now = System.currentTimeMillis()
        val isUpdate = existing != null

        val stop = existing?.copy(
            busStopCode = cleanCode,
            busStopName = cleanName,
            latitude = validLat,
            longitude = validLng,
            fare = fare,
            updatedAt = now
        ) ?: BusStop(
            busStopId = UUID.randomUUID().toString(),
            routeCode = routeCode,
            busStopCode = cleanCode,
            busStopName = cleanName,
            latitude = validLat,
            longitude = validLng,
            position = (dao.stops().filter { it.routeCode == routeCode }.maxOfOrNull { it.position } ?: -1) + 1,
            fare = fare,
            busStopStatus = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )

        persist(stop, isUpdate = isUpdate)
        recalc(routeCode)
        refresh()
        onDone(null)
    }

    fun toggleStop(s: BusStop) = viewModelScope.launch {
        if (!sessionUnlocked) return@launch
        persist(
            s.copy(
                busStopStatus = if (s.busStopStatus == "ACTIVE") "INACTIVE" else "ACTIVE",
                updatedAt = System.currentTimeMillis()
            ),
            isUpdate = true
        )
        recalc(s.routeCode)
        refresh()
    }

    /** Supprime un arrêt localement, ajoute l'opération DELETE dans l'outbox et recalcule la ligne. */
    fun deleteStop(s: BusStop) = viewModelScope.launch {
        if (!sessionUnlocked) return@launch
        db.runInAtomicTx {
            dao.deleteStop(s)
            sync.enqueue(
                entity = "bus_stop",
                entityId = s.busStopId,
                payload = s.toSync(),
                op = "DELETE"
            )
        }
        recalc(s.routeCode)
        refresh()
    }

    /** Monte (delta = -1) ou descend (delta = +1) un arrêt en renumérotant les positions sans trou. */
    fun moveStop(s: BusStop, delta: Int) = viewModelScope.launch {
        if (!sessionUnlocked) return@launch
        val list = dao.stops()
            .filter { it.routeCode == s.routeCode }
            .sortedBy { it.position }
            .toMutableList()
        val i = list.indexOfFirst { it.busStopId == s.busStopId }
        val j = i + delta
        if (i < 0 || j !in list.indices) return@launch

        val before = list.associate { it.busStopId to it.position }
        Collections.swap(list, i, j)
        val now = System.currentTimeMillis()

        RouteRules.renumber(list.mapIndexed { idx, st -> st.copy(position = idx) }).forEach { st ->
            if (before[st.busStopId] != st.position) {
                persist(st.copy(updatedAt = now), isUpdate = true)
            }
        }
        recalc(s.routeCode)
        refresh()
    }

    // ---------------- ÉCHANGE DE FICHIERS ----------------

    fun exportJson(): String = LinesJson.export(routes, stops)

    /** Importe un JSON et met en file d'attente les lignes et arrêts importés. */
    fun importJson(text: String): Boolean {
        if (!sessionUnlocked) return false
        val parsed = runCatching { LinesJson.parse(text) }.getOrNull() ?: return false
        val (rs, ss) = parsed
        val routesByCode = rs.associateBy { it.routeCode }

        viewModelScope.launch {
            db.runInAtomicTx {
                dao.saveRoutes(rs)
                dao.saveStops(ss)
                rs.forEach { route ->
                    sync.enqueue(
                        entity = "bus_route",
                        entityId = route.busRouteId,
                        payload = route.toApiPayload(isUpdate = false),
                        op = "UPSERT"
                    )
                }
                ss.forEach { stop ->
                    sync.enqueue(
                        entity = "bus_stop",
                        entityId = stop.busStopId,
                        payload = stop.toApiPayload(route = routesByCode[stop.routeCode], isUpdate = false),
                        op = "UPSERT"
                    )
                }
            }
            rs.forEach { recalc(it.routeCode) }
            refresh()
        }
        return true
    }
}