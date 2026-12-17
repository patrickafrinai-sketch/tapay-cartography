package bi.tapay.platform.cartography.domain

import bi.tapay.platform.cartography.data.BusRoute
import bi.tapay.platform.cartography.data.BusStop
import org.json.JSONObject

/**
 * Sérialisation au format snake_case (utilisée notamment pour les échanges locaux
 * et l'historique des opérations).
 */
fun BusRoute.toSync(): JSONObject = JSONObject()
    .put("bus_route_id", busRouteId)
    .put("route_code", routeCode)
    .put("starting_route", startingRoute)
    .put("arrival_route", arrivalRoute)
    .put("starting_latitude", startingLatitude)
    .put("starting_longitude", startingLongitude)
    .put("arrival_latitude", arrivalLatitude)
    .put("arrival_longitude", arrivalLongitude)
    .put("route_kilometer", routeKilometer)
    .put("route_status", routeStatus)
    .put("is_deleted", isDeleted)
    .put("created_at", createdAt)
    .put("updated_at", updatedAt)

fun BusStop.toSync(): JSONObject = JSONObject()
    .put("bus_stop_id", busStopId)
    .put("route_code", routeCode)
    .put("bus_stop_code", busStopCode)
    .put("bus_stop_name", busStopName)
    .put("latitude", latitude)
    .put("longitude", longitude)
    .put("position", position)
    .put("fare", fare)
    .put("bus_stop_status", busStopStatus)
    .put("is_deleted", isDeleted)
    .put("created_at", createdAt)
    .put("updated_at", updatedAt)

/**
 * Payload direct attendu par POST /api/v1/route/create-route
 * et PUT /api/v1/route/update-route.
 * Le champ interne `_isUpdate` permet à HttpSyncApi de choisir POST ou PUT,
 * puis il est retiré juste avant l'envoi HTTP.
 */
fun BusRoute.toApiPayload(isUpdate: Boolean = false): JSONObject = JSONObject().apply {
    put("_isUpdate", isUpdate)
    if (isUpdate) {
        put("busRouteId", busRouteId)
    }
    put("routeCode", routeCode)
    put("startingRoute", startingRoute)
    put("arrivalRoute", arrivalRoute)
    put("startingLatitude", startingLatitude)
    put("startingLongitude", startingLongitude)
    put("arrivalLatitude", arrivalLatitude)
    put("arrivalLongitude", arrivalLongitude)
    put("routeKilometer", routeKilometer)
    put("routeStatus", if (isDeleted) "DELETED" else routeStatus)
}

/**
 * Payload direct attendu par POST /api/v1/bus-stop/create-busStop
 * et PUT /api/v1/bus-stop/update-busStop.
 */
fun BusStop.toApiPayload(route: BusRoute?, isUpdate: Boolean = false): JSONObject = JSONObject().apply {
    put("_isUpdate", isUpdate)
    if (isUpdate) {
        put("busStopId", busStopId)
    }
    put("busStopCode", busStopCode)
    put("busStopName", busStopName)
    put("routeCode", routeCode)
    put("startingRoute", route?.startingRoute ?: "")
    put("arrivalRoute", route?.arrivalRoute ?: "")
    put("latitude", latitude)
    put("longitude", longitude)
    put("position", position)
    put("busStopStatus", if (isDeleted) "DELETED" else busStopStatus)
}

/** Enveloppe optionnelle avec métadonnées d'opération. */
fun JSONObject.withSyncMeta(
    opId: String,
    opType: String,
    baseVersion: Long
): JSONObject = JSONObject()
    .put("op_id", opId)
    .put("op_type", opType)
    .put("base_version", baseVersion)
    .put("data", this)