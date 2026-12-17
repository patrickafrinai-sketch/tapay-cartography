package bi.tapay.platform.cartography.domain

import bi.tapay.platform.cartography.data.BusRoute
import bi.tapay.platform.cartography.data.BusStop
import org.json.JSONArray
import org.json.JSONObject

/**
 * Fichier d'échange `tapay_lines.json` lu par TAPAY Mobile et TAPAY Validator.
 * Contient les champs du schéma serveur (snake_case) ET les anciens champs
 * pour rester compatible avec les applications déjà installées.
 * Seules les lignes et arrêts ACTIFS et non supprimés sont exportés.
 */
object LinesJson {
    fun routeToJson(r: BusRoute): JSONObject = JSONObject()
        .put("id", r.busRouteId)
        .put("name", "${r.startingRoute} – ${r.arrivalRoute}")
        .put("bus_route_id", r.busRouteId)
        .put("route_code", r.routeCode)
        .put("starting_route", r.startingRoute)
        .put("arrival_route", r.arrivalRoute)
        .put("starting_latitude", r.startingLatitude)
        .put("starting_longitude", r.startingLongitude)
        .put("arrival_latitude", r.arrivalLatitude)
        .put("arrival_longitude", r.arrivalLongitude)
        .put("route_kilometer", r.routeKilometer)
        .put("route_status", r.routeStatus)
        .put("is_deleted", r.isDeleted)
        .put("created_at", r.createdAt)
        .put("updated_at", r.updatedAt)

    fun stopToJson(s: BusStop, routeId: String? = null): JSONObject = JSONObject()
        .put("id", s.busStopId)
        .put("routeId", routeId ?: s.routeCode)
        .put("name", s.busStopName)
        .put("lat", s.latitude)
        .put("lng", s.longitude)
        .put("seq", s.position)
        .put("fare", s.fare)
        .put("bus_stop_id", s.busStopId)
        .put("route_code", s.routeCode)
        .put("bus_stop_code", s.busStopCode)
        .put("bus_stop_name", s.busStopName)
        .put("latitude", s.latitude)
        .put("longitude", s.longitude)
        .put("position", s.position)
        .put("bus_stop_status", s.busStopStatus)
        .put("is_deleted", s.isDeleted)
        .put("created_at", s.createdAt)
        .put("updated_at", s.updatedAt)

    fun export(routes: List<BusRoute>, stops: List<BusStop>): String {
        val activeRoutes = routes.filter { !it.isDeleted && it.routeStatus == "ACTIVE" }
        val idByCode = activeRoutes.associate { it.routeCode to it.busRouteId }

        val ra = JSONArray(activeRoutes.map { r -> routeToJson(r) })
        val sa = JSONArray(
            stops
                .filter { !it.isDeleted && it.busStopStatus == "ACTIVE" && it.routeCode in idByCode }
                .sortedWith(compareBy({ it.routeCode }, { it.position }))
                .map { s -> stopToJson(s, routeId = idByCode[s.routeCode]) }
        )

        return JSONObject()
            .put("format", "tapay-lines")
            .put("version", 2)
            .put("generated_at", System.currentTimeMillis())
            .put("routes", ra)
            .put("stops", sa)
            .toString(2)
    }

    /** Lit un fichier au nouveau format ou à l'ancien (id, name, routeId, lat, lng, seq, fare). */
    fun parse(text: String): Pair<List<BusRoute>, List<BusStop>> {
        val o = JSONObject(text)
        val ra = o.getJSONArray("routes")
        val sa = o.getJSONArray("stops")
        val now = System.currentTimeMillis()

        val routes = (0 until ra.length()).mapNotNull { i ->
            val x = ra.getJSONObject(i)
            val id = x.optString("bus_route_id", x.optString("id")).trim()
            if (id.isEmpty()) return@mapNotNull null

            val name = x.optString("name", "")
            val startLat = x.optDouble("starting_latitude", 0.0)
            val startLng = x.optDouble("starting_longitude", 0.0)
            val arrLat = x.optDouble("arrival_latitude", 0.0)
            val arrLng = x.optDouble("arrival_longitude", 0.0)

            BusRoute(
                busRouteId = id,
                routeCode = x.optString("route_code", id),
                startingRoute = x.optString("starting_route", name.substringBefore(" – ")),
                arrivalRoute = x.optString(
                    "arrival_route",
                    if (name.contains(" – ")) name.substringAfter(" – ") else ""
                ),
                startingLatitude = if (Geo.isValidCoordinate(startLat, startLng)) startLat else 0.0,
                startingLongitude = if (Geo.isValidCoordinate(startLat, startLng)) startLng else 0.0,
                arrivalLatitude = if (Geo.isValidCoordinate(arrLat, arrLng)) arrLat else 0.0,
                arrivalLongitude = if (Geo.isValidCoordinate(arrLat, arrLng)) arrLng else 0.0,
                routeKilometer = x.optInt("route_kilometer", 0).coerceAtLeast(0),
                routeStatus = x.optString("route_status", "ACTIVE"),
                syncState = "SYNCED",
                isDeleted = x.optBoolean("is_deleted", false),
                createdAt = x.optLong("created_at", now),
                updatedAt = x.optLong("updated_at", now)
            )
        }

        val codeById = routes.associate { it.busRouteId to it.routeCode }
        val stops = (0 until sa.length()).mapNotNull { i ->
            val x = sa.getJSONObject(i)
            val id = x.optString("bus_stop_id", x.optString("id")).trim()
            if (id.isEmpty()) return@mapNotNull null

            val rcode = x.optString(
                "route_code",
                codeById[x.optString("routeId")] ?: x.optString("routeId")
            )
            val lat = x.optDouble("latitude", x.optDouble("lat", 0.0))
            val lng = x.optDouble("longitude", x.optDouble("lng", 0.0))

            BusStop(
                busStopId = id,
                routeCode = rcode,
                busStopCode = x.optString("bus_stop_code", "$rcode-S%02d".format(i + 1)),
                busStopName = x.optString("bus_stop_name", x.optString("name")),
                latitude = if (Geo.isValidCoordinate(lat, lng)) lat else 0.0,
                longitude = if (Geo.isValidCoordinate(lat, lng)) lng else 0.0,
                position = x.optInt("position", x.optInt("seq", i)).coerceAtLeast(0),
                fare = x.optDouble("fare", 0.0).coerceAtLeast(0.0),
                busStopStatus = x.optString("bus_stop_status", "ACTIVE"),
                syncState = "SYNCED",
                isDeleted = x.optBoolean("is_deleted", false),
                createdAt = x.optLong("created_at", now),
                updatedAt = x.optLong("updated_at", now)
            )
        }

        return routes to stops
    }
}