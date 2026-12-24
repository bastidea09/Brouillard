package com.brouillard.app

import android.content.Context
import android.content.SharedPreferences
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Stocke les cases visitées (~20 mètres de côté).
 * Utilise SharedPreferences pour la simplicité.
 */
class VisitedCellsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("visited_cells", Context.MODE_PRIVATE)

    // ~20 mètres en degrés de latitude
    private val cellSizeLat = 0.00018

    fun cellKey(lat: Double, lon: Double): String {
        val latCell = (lat / cellSizeLat).roundToInt()
        // Ajuste la longitude selon la latitude (pour que les cases restent ~carrées)
        val cellSizeLon = cellSizeLat / cos(Math.toRadians(lat)).coerceAtLeast(0.01)
        val lonCell = (lon / cellSizeLon).roundToInt()
        return "$latCell,$lonCell"
    }

    fun add(lat: Double, lon: Double) {
        val key = cellKey(lat, lon)
        val set = prefs.getStringSet("cells", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        if (set.add(key)) {
            prefs.edit().putStringSet("cells", set).apply()
        }
    }

    fun getAll(): Set<String> {
        return prefs.getStringSet("cells", emptySet()) ?: emptySet()
    }

    fun clear() {
        prefs.edit().remove("cells").apply()
    }

    fun count(): Int = getAll().size

    /**
     * Convertit une clé de cellule en coordonnées approximatives (centre de la case)
     */
    fun keyToLatLon(key: String): Pair<Double, Double>? {
        val parts = key.split(",")
        if (parts.size != 2) return null
        val latCell = parts[0].toIntOrNull() ?: return null
        val lonCell = parts[1].toIntOrNull() ?: return null

        val lat = latCell * cellSizeLat
        val cellSizeLon = cellSizeLat / cos(Math.toRadians(lat)).coerceAtLeast(0.01)
        val lon = lonCell * cellSizeLon
        return lat to lon
    }
}
