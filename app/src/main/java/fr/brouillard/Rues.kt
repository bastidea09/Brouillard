package fr.brouillard

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.math.*

/** Rues découvertes, à partir des données OpenStreetMap (serveur Overpass). */
object Rues {
    class Rue(val id: Long, val points: List<Pair<Double, Double>>) {
        val s = points.minOf { it.first }; val n = points.maxOf { it.first }
        val w = points.minOf { it.second }; val e = points.maxOf { it.second }
    }
    val liste = CopyOnWriteArrayList<Rue>()
    val ids: MutableSet<Long> = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()
    private val attente = ArrayList<Pair<Double, Double>>()
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var dir: File
    private var loaded = false
    /** Ce que fait la recherche de rues, affiché à l'écran. */
    @Volatile var etat = ""

    private fun signaler(t: String) {
        etat = t
        Handler(Looper.getMainLooper()).post { Store.onChange?.invoke() }
    }

    private fun texte(p: Pair<Double, Double>) = "${p.first},${p.second}"
    private fun point(t: String) = t.split(",").let { it[0].toDouble() to it[1].toDouble() }

    @Synchronized fun load(c: Context) {
        if (loaded) return
        loaded = true
        dir = c.filesDir
        File(dir, "rues.txt").takeIf { it.exists() }?.forEachLine { l ->
            try {
                val (id, pts) = l.split(";")
                if (ids.add(id.toLong())) liste.add(Rue(id.toLong(), pts.split(" ").map(::point)))
            } catch (e: Exception) {}
        }
        val f = File(dir, "attente.txt")
        if (f.exists()) f.forEachLine { try { attente.add(point(it)) } catch (e: Exception) {} }
        // Première fois : on convertit les anciennes cases
        else Store.cells.forEach { attente.add(Store.center(it)) }
        save()
        kick()
    }

    @Synchronized private fun save() = File(dir, "attente.txt").writeText(attente.joinToString("") { texte(it) + "\n" })

    @Synchronized fun add(lat: Double, lon: Double) {
        attente.add(lat to lon)
        save()
        kick()
    }

    @Synchronized fun addAll(points: List<Pair<Double, Double>>) {
        attente.addAll(points)
        save()
        kick()
    }

    fun ways(q: String) = overpass(q).map { it.rue }

    /** Distance en mètres entre un point et une ligne. */
    private fun distance(p: Pair<Double, Double>, line: List<Pair<Double, Double>>): Double {
        val k = 111320.0
        val kx = k * cos(Math.toRadians(p.first))
        var best = Double.MAX_VALUE
        for (i in 1 until line.size) {
            val ax = (line[i - 1].second - p.second) * kx; val ay = (line[i - 1].first - p.first) * k
            val dx = (line[i].second - p.second) * kx - ax; val dy = (line[i].first - p.first) * k - ay
            val t = if (dx == 0.0 && dy == 0.0) 0.0 else (-(ax * dx + ay * dy) / (dx * dx + dy * dy)).coerceIn(0.0, 1.0)
            best = min(best, hypot(ax + t * dx, ay + t * dy))
        }
        return best
    }

    fun covered(p: Pair<Double, Double>) = liste.any {
        p.first > it.s - 0.001 && p.first < it.n + 0.001 && p.second > it.w - 0.001 && p.second < it.e + 0.001 &&
            distance(p, it.points) < 12
    }

    private fun kick() {
        worker.execute {
            while (true) {
                val p = synchronized(this) { attente.firstOrNull() } ?: break
                try {
                    if (!covered(p)) {
                        signaler("Recherche : ${synchronized(this) { attente.size }} point(s)")
                        chercher(p)
                        Thread.sleep(1500)
                    }
                } catch (e: Exception) {
                    signaler("Nouvel essai dans 30 s : ${e.message?.take(60)}")
                    Thread.sleep(30000)
                    continue
                }
                synchronized(this) { attente.removeAt(0); save() }
                signaler("")
            }
        }
    }

    private class Way(val rue: Rue, val nom: String)

    fun requete(q: String): org.json.JSONArray {
        val c = URL("https://overpass-api.de/api/interpreter").openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        c.doOutput = true
        c.setRequestProperty("User-Agent", "Brouillard/1.0 (fr.brouillard, test personnel)")
        c.setRequestProperty("Accept", "*/*")
        c.outputStream.use { it.write(("data=" + URLEncoder.encode("[out:json][timeout:25];$q", "UTF-8")).toByteArray()) }
        if (c.responseCode != 200) throw java.io.IOException("serveur occupé ou refus (code ${c.responseCode})")
        return JSONObject(c.inputStream.bufferedReader().use { it.readText() }).getJSONArray("elements")
    }

    private fun overpass(q: String): List<Way> {
        val els = requete(q)
        return (0 until els.length()).map { i ->
            val o = els.getJSONObject(i)
            val g = o.getJSONArray("geometry")
            val pts = (0 until g.length()).map { g.getJSONObject(it).getDouble("lat") to g.getJSONObject(it).getDouble("lon") }
            Way(Rue(o.getLong("id"), pts), o.optJSONObject("tags")?.optString("name") ?: "")
        }
    }

    private fun chercher(p: Pair<Double, Double>) {
        val proches = overpass("way(around:25,${p.first},${p.second})[highway];out tags geom;")
            .map { it to distance(p, it.rue.points) }.sortedBy { it.second }
        val (way, d) = proches.firstOrNull() ?: return
        // Au carrefour, on ignore le point pour ne pas dévoiler la rue d'à côté
        if (d > 25 || proches.filter { it.second < 8 }.map { it.first.nom }.distinct().size > 1) return
        val rue = if (way.nom.isEmpty()) listOf(way) else {
            val nom = way.nom.replace("\\", "\\\\").replace("\"", "\\\"")
            overpass("way(around:1500,${p.first},${p.second})[highway][name=\"$nom\"];out tags geom;")
        }
        for (w in rue) if (ids.add(w.rue.id)) {
            liste.add(w.rue)
            File(dir, "rues.txt").appendText("${w.rue.id};" + w.rue.points.joinToString(" ") { texte(it) } + "\n")
        }
        Handler(Looper.getMainLooper()).post { Store.onChange?.invoke() }
    }
}
