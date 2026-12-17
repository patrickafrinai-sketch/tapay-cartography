package bi.tapay.platform.cartography.domain

import android.location.Location

object Geo {
    /** Vérifie que les coordonnées GPS sont finies et dans les bornes valides. */
    fun isValidCoordinate(lat: Double, lng: Double): Boolean =
        lat.isFinite() && lng.isFinite() && lat in -90.0..90.0 && lng in -180.0..180.0

    /** Distance en mètres entre deux points GPS (retourne 0.0 si une coordonnée est invalide). */
    fun meters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        if (!isValidCoordinate(lat1, lng1) || !isValidCoordinate(lat2, lng2)) return 0.0
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lng1, lat2, lng2, results)
        return results[0].toDouble()
    }

    /** Distance en kilomètres entre deux points GPS. */
    fun kilometers(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double =
        meters(lat1, lng1, lat2, lng2) / 1000.0
}