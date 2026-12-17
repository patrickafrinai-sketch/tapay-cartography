package bi.tapay.platform.cartography.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * LIGNE DE BUS — table `BusRoute` du schéma serveur.
 * Une ligne relie un point de départ à un point d'arrivée et contient plusieurs arrêts.
 * Les coordonnées de départ/arrivée et les kilomètres sont CALCULÉS à partir des arrêts (voir RouteRules.recalc).
 */
@Entity(
    tableName = "bus_route",
    indices = [Index(value = ["routeCode"], unique = true)]
)
data class BusRoute(
    @PrimaryKey val busRouteId: String,      // bus_route_id (UUID)
    val routeCode: String,                   // route_code : code unique, ex. "R001"
    val startingRoute: String,               // starting_route : nom du départ
    val arrivalRoute: String,                // arrival_route : nom de l'arrivée
    val startingLatitude: Double,            // = premier arrêt actif
    val startingLongitude: Double,
    val arrivalLatitude: Double,             // = dernier arrêt actif
    val arrivalLongitude: Double,
    val routeKilometer: Int,                 // route_kilometer : somme des distances entre arrêts
    val routeStatus: String = "ACTIVE",      // route_status : ACTIVE ou INACTIVE
    val syncState: String = "PENDING",       // état local de synchro : PENDING, SYNCED, CONFLICT
    val isDeleted: Boolean = false,          // tombstone pour propagation propre des suppressions
    val createdAt: Long,
    val updatedAt: Long
)

/**
 * ARRÊT — table `BusStop` du schéma serveur.
 * `position` donne l'ordre sur la ligne : 0 = départ, 1, 2, … = arrêts suivants, dernier = arrivée.
 * `fare` (tarif en BIF depuis le départ) n'existe PAS encore dans le schéma serveur : extension locale à confirmer.
 */
@Entity(
    tableName = "bus_stop",
    indices = [Index("routeCode"), Index(value = ["busStopCode"], unique = true)]
)
data class BusStop(
    @PrimaryKey val busStopId: String,       // bus_stop_id (UUID)
    val routeCode: String,                   // route_code : lien vers la ligne
    val busStopCode: String,                 // bus_stop_code : code unique, ex. "R001-S01"
    val busStopName: String,                 // bus_stop_name
    val latitude: Double,
    val longitude: Double,
    val position: Int,                       // ordre sur la ligne (0, 1, 2, …)
    val fare: Double = 0.0,                  // EXTENSION : tarif depuis le départ (BIF)
    val busStopStatus: String = "ACTIVE",    // ACTIVE ou INACTIVE
    val syncState: String = "PENDING",       // état local de synchro : PENDING, SYNCED, CONFLICT
    val isDeleted: Boolean = false,          // tombstone pour propagation propre des suppressions
    val createdAt: Long,
    val updatedAt: Long
)