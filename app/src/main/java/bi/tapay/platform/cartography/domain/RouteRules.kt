package bi.tapay.platform.cartography.domain

import bi.tapay.platform.cartography.data.BusRoute
import bi.tapay.platform.cartography.data.BusStop
import kotlin.math.roundToInt

/** Toutes les règles de gestion de l'application sont ici (faciles à lire et à modifier). */
object RouteRules {
    /** Propose le prochain code de ligne libre : R001, R002, … */
    fun suggestRouteCode(existing: List<BusRoute>): String {
        var n = existing.size + 1
        while (existing.any { it.routeCode == "R%03d".format(n) }) n++
        return "R%03d".format(n)
    }

    /** Propose le prochain code d'arrêt libre pour une ligne : R001-S01, R001-S02, … */
    fun suggestStopCode(routeCode: String, stops: List<BusStop>): String {
        var n = stops.size + 1
        while (stops.any { it.busStopCode == "$routeCode-S%02d".format(n) }) n++
        return "$routeCode-S%02d".format(n)
    }

    /** @return un message d'erreur, ou null si tout est correct. */
    fun validateRoute(
        code: String,
        start: String,
        arrival: String,
        all: List<BusRoute>,
        editingId: String?
    ): String? = when {
        code.isBlank() -> "Le code de la ligne est obligatoire."
        start.isBlank() || arrival.isBlank() -> "Le départ et l'arrivée sont obligatoires."
        all.any { !it.isDeleted && it.routeCode.equals(code, true) && it.busRouteId != editingId } ->
            "Ce code de ligne existe déjà."
        else -> null
    }

    fun validateStop(
        code: String,
        name: String,
        lat: Double?,
        lng: Double?,
        all: List<BusStop>,
        editingId: String?
    ): String? = when {
        code.isBlank() || name.isBlank() -> "Le code et le nom de l'arrêt sont obligatoires."
        lat == null || lng == null -> "Latitude et longitude doivent être des nombres."
        !Geo.isValidCoordinate(lat, lng) -> "Coordonnées GPS hors limites."
        all.any { !it.isDeleted && it.busStopCode.equals(code, true) && it.busStopId != editingId } ->
            "Ce code d'arrêt existe déjà."
        else -> null
    }

    /** Remet les positions à 0, 1, 2, … sans trou ni doublon. */
    fun renumber(list: List<BusStop>): List<BusStop> =
        list.sortedBy { it.position }.mapIndexed { i, s -> s.copy(position = i) }

    /**
     * Recalcule la ligne depuis ses arrêts ACTIFS et non supprimés :
     *  - départ = premier arrêt, arrivée = dernier arrêt (coordonnées GPS) ;
     *  - kilomètres = somme des distances entre arrêts consécutifs.
     * Renvoie la même ligne s'il n'y a rien à changer (évite des envois inutiles au serveur).
     */
    fun recalc(r: BusRoute, stops: List<BusStop>): BusRoute {
        val act = stops
            .filter { !it.isDeleted && it.busStopStatus == "ACTIVE" }
            .sortedBy { it.position }

        var sLat = 0.0
        var sLng = 0.0
        var aLat = 0.0
        var aLng = 0.0
        var km = 0

        if (act.isNotEmpty()) {
            sLat = act.first().latitude
            sLng = act.first().longitude
            aLat = act.last().latitude
            aLng = act.last().longitude
        }
        if (act.size >= 2) {
            var metersSum = 0.0
            for (i in 1 until act.size) {
                metersSum += Geo.meters(
                    act[i - 1].latitude,
                    act[i - 1].longitude,
                    act[i].latitude,
                    act[i].longitude
                )
            }
            km = (metersSum / 1000.0).roundToInt()
        }

        val same = r.startingLatitude == sLat &&
                r.startingLongitude == sLng &&
                r.arrivalLatitude == aLat &&
                r.arrivalLongitude == aLng &&
                r.routeKilometer == km

        return if (same) {
            r
        } else {
            r.copy(
                startingLatitude = sLat,
                startingLongitude = sLng,
                arrivalLatitude = aLat,
                arrivalLongitude = aLng,
                routeKilometer = km,
                syncState = "PENDING",
                updatedAt = System.currentTimeMillis()
            )
        }
    }
}