package fr.brouillard

import android.content.Context
import java.io.File
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/** Carrés visités d'environ 22 m, gardés sur le téléphone. */
object Store {
    const val DLAT = 0.0002
    const val DLON = 0.00027
    val cells = LinkedHashSet<Pair<Int, Int>>()
    var position: Pair<Double, Double>? = null
    var target: Pair<Double, Double>? = null
    var onChange: (() -> Unit)? = null
    private var file: File? = null

    fun load(c: Context) {
        if (file != null) return
        val f = File(c.filesDir, "visites.txt")
        file = f
        if (f.exists()) f.forEachLine {
            val p = it.split(",")
            val y = p.getOrNull(0)?.toIntOrNull()
            val x = p.getOrNull(1)?.toIntOrNull()
            if (y != null && x != null) cells.add(y to x)
        }
    }

    fun cellAt(lat: Double, lon: Double) = floor(lat / DLAT).toInt() to floor(lon / DLON).toInt()

    fun center(c: Pair<Int, Int>) = (c.first + 0.5) * DLAT to (c.second + 0.5) * DLON

    /** Ajoute le trajet entre deux points, sans trous. */
    fun addPath(lat1: Double, lon1: Double, lat2: Double, lon2: Double) {
        if (abs(lon2 - lon1) > 180) return addPath(lat2, lon2, lat2, lon2)
        val n = max(1, max(abs(lat2 - lat1) / DLAT, abs(lon2 - lon1) / DLON).toInt() + 1)
        for (i in 0..n) {
            val lat = lat1 + (lat2 - lat1) * i / n
            val lon = lon1 + (lon2 - lon1) * i / n
            val c = floor(lat / DLAT).toInt() to floor(lon / DLON).toInt()
            if (cells.add(c)) file?.appendText("${c.first},${c.second}\n")
        }
        position = lat2 to lon2
        onChange?.invoke()
    }
}
