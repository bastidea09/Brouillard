package fr.brouillard

import android.content.Context
import android.location.Location
import java.io.File
import java.net.URL
import java.util.Calendar
import java.util.zip.ZipInputStream
import kotlin.random.Random

data class City(val name: String, val lat: Double, val lon: Double)

/** Quêtes, pièces et maisons. */
object Game {
    private fun prefs(c: Context) = c.getSharedPreferences("jeu", Context.MODE_PRIVATE)
    private fun year() = Calendar.getInstance().get(Calendar.YEAR)
    private fun key(city: City) = "${year()}:${city.name}:${city.lat}"
    private fun set(c: Context, k: String) = prefs(c).getStringSet(k, emptySet())!!.toSet()
    private var cache: Pair<Int, List<City>>? = null

    /** Télécharge une fois la liste GeoNames. À appeler hors du fil principal. */
    fun downloadCities(c: Context) {
        val out = File(c.filesDir, "villes.txt")
        if (out.exists()) return
        val tmp = File(c.filesDir, "villes.tmp")
        ZipInputStream(URL("https://download.geonames.org/export/dump/cities15000.zip").openStream()).use { z ->
            z.nextEntry
            tmp.outputStream().use { z.copyTo(it) }
        }
        tmp.renameTo(out)
    }

    /** 10 villes parmi les 60 plus proches de ton point de départ de l'année. */
    fun quests(c: Context): List<City> {
        cache?.let { if (it.first == year()) return it.second }
        val f = File(c.filesDir, "villes.txt")
        val start = prefs(c).getString("depart${year()}", null)?.split(",") ?: return emptyList()
        if (!f.exists()) return emptyList()
        val d = FloatArray(1)
        val list = f.readLines().map {
            val p = it.split("\t")
            City(p[1], p[4].toDouble(), p[5].toDouble())
        }.filter { !it.name.matches(Regex(".* \\d{1,2}")) }.sortedBy {
            Location.distanceBetween(start[0].toDouble(), start[1].toDouble(), it.lat, it.lon, d)
            d[0]
        }.take(60).shuffled(Random(year())).take(10)
        cache = year() to list
        return list
    }

    fun isDone(c: Context, city: City) = key(city) in set(c, "faites")

    fun check(c: Context, l: Location) {
        if (!prefs(c).contains("depart${year()}"))
            prefs(c).edit().putString("depart${year()}", "${l.latitude},${l.longitude}").apply()
        for (city in quests(c)) {
            val d = FloatArray(1)
            Location.distanceBetween(l.latitude, l.longitude, city.lat, city.lon, d)
            if (d[0] < 2000 && !isDone(c, city))
            {
                prefs(c).edit().putStringSet("faites", set(c, "faites") + key(city)).apply()
                android.widget.Toast.makeText(c, "🎉 ${city.name} : +1 pièce", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    fun houses(c: Context) = set(c, "maisons")
    fun coins(c: Context) = set(c, "faites").size - 10 * houses(c).size

    fun place(c: Context, cell: Pair<Int, Int>): Boolean {
        val k = "${cell.first},${cell.second}"
        if (coins(c) < 10 || cell !in Store.cells || k in houses(c)) return false
        prefs(c).edit().putStringSet("maisons", houses(c) + k).apply()
        return true
    }
}
