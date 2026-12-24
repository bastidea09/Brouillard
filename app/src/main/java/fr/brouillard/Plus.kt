package fr.brouillard

import android.app.Activity
import android.app.AlertDialog
import android.content.*
import android.graphics.*
import android.location.Location
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Xml
import android.widget.Toast
import org.xmlpull.v1.XmlPullParser
import java.io.File

object Plus {
    private fun metres(a: Pair<Double, Double>, b: Pair<Double, Double>): Float {
        val d = FloatArray(1)
        Location.distanceBetween(a.first, a.second, b.first, b.second, d)
        return d[0]
    }
    private fun longueur(p: List<Pair<Double, Double>>) = p.zipWithNext(::metres).sum()
    private fun ici() = Store.position ?: Store.cells.lastOrNull()?.let { Store.center(it) }
    private fun toast(a: Activity, t: String) = a.runOnUiThread { Toast.makeText(a, t, Toast.LENGTH_LONG).show() }
    private fun info(a: Activity, titre: String, t: String) = a.runOnUiThread {
        AlertDialog.Builder(a).setTitle(titre).setMessage(t).setPositiveButton("OK", null).show()
    }
    private fun fond(a: Activity, f: () -> Unit) {
        toast(a, "Un instant…")
        Thread { try { f() } catch (e: Exception) { toast(a, "Échec, vérifie internet et réessaie") } }.start()
    }

    fun menu(a: Activity, montrer: (Double, Double) -> Unit) {
        val choix = arrayOf("📊 % de ma commune", "🏰 Lieux à collectionner", "🚶 Idée de balade", "📥 Importer un GPX", "🖼 Partager ma carte")
        AlertDialog.Builder(a).setItems(choix) { _, i ->
            val p = ici()
            when {
                i == 3 -> a.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), 12)
                i == 4 -> partager(a)
                p == null -> toast(a, "Lance d'abord Explorer")
                i == 0 -> fond(a) { commune(a, p) }
                i == 1 -> fond(a) { lieux(a, p, montrer) }
                else -> fond(a) { balade(a, p, montrer) }
            }
        }.show()
    }

    private fun commune(a: Activity, p: Pair<Double, Double>) {
        val zone = Rues.requete("is_in(${p.first},${p.second})->.z;rel(pivot.z)[boundary=administrative][admin_level=8];out tags;")
        if (zone.length() == 0) { info(a, "Commune", "Aucune commune trouvée ici."); return }
        val o = zone.getJSONObject(0)
        val nom = o.getJSONObject("tags").optString("name")
        val rues = Rues.ways("way(area:${3600000000L + o.getLong("id")})[highway~\"^(primary|secondary|tertiary|unclassified|residential|living_street|pedestrian)$\"];out geom;")
        val total = rues.sumOf { longueur(it.points).toDouble() }
        val vu = rues.filter { it.id in Rues.ids }.sumOf { longueur(it.points).toDouble() }
        info(a, nom, "%.1f %% des rues découvertes\n%.1f km sur %.1f km".format(100 * vu / maxOf(total, 1.0), vu / 1000, total / 1000))
    }

    private var cache: List<List<String>>? = null
    private fun liste(c: Context) = cache ?: File(c.filesDir, "lieux.txt").let { f ->
        if (f.exists()) f.readLines().map { it.split("|", limit = 4) } else emptyList()
    }.also { cache = it }
    private fun pris(c: Context) = c.getSharedPreferences("jeu", 0).getStringSet("lieux", emptySet())!!.toSet()

    /** Appelé à chaque position : collectionne à moins de 150 m. */
    fun check(c: Context, l: Location) {
        for (x in liste(c)) {
            val cle = "${x[1]},${x[2]}"
            if (metres(l.latitude to l.longitude, x[1].toDouble() to x[2].toDouble()) < 150 && cle !in pris(c)) {
                c.getSharedPreferences("jeu", 0).edit().putStringSet("lieux", pris(c) + cle).apply()
                Toast.makeText(c, "${x[0]} ${x[3]} ajouté à ta collection", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun lieux(a: Activity, p: Pair<Double, Double>, montrer: (Double, Double) -> Unit) {
        val z = "(around:20000,${p.first},${p.second})[name]"
        val els = Rues.requete("(nwr$z[historic=castle];nwr$z[natural=beach];nwr$z[tourism=viewpoint];);out tags center 80;")
        val neufs = (0 until els.length()).map { i ->
            val o = els.getJSONObject(i)
            val t = o.getJSONObject("tags")
            val c = o.optJSONObject("center") ?: o
            val icone = if (t.has("historic")) "🏰" else if (t.has("natural")) "🏖" else "🔭"
            listOf(icone, c.getDouble("lat").toString(), c.getDouble("lon").toString(), t.getString("name").replace("\n", " "))
        }
        val tous = (liste(a) + neufs).distinctBy { it[1] + it[2] }
        File(a.filesDir, "lieux.txt").writeText(tous.joinToString("") { it.joinToString("|") + "\n" })
        cache = tous
        val tries = tous.sortedBy { metres(p, it[1].toDouble() to it[2].toDouble()) }.take(50)
        val noms = tries.map { (if ("${it[1]},${it[2]}" in pris(a)) "✅ " else "") + "${it[0]} ${it[3]}" }.toTypedArray()
        a.runOnUiThread {
            AlertDialog.Builder(a).setTitle("Collection : ${pris(a).size}")
                .setItems(noms) { _, i -> montrer(tries[i][1].toDouble(), tries[i][2].toDouble()) }
                .setPositiveButton("Fermer", null).show()
        }
    }

    private fun balade(a: Activity, p: Pair<Double, Double>, montrer: (Double, Double) -> Unit) {
        val rues = Rues.ways("way(around:1500,${p.first},${p.second})[highway~\"^(residential|living_street|pedestrian|unclassified|tertiary)$\"];out geom;")
        val but = rues.filter { it.id !in Rues.ids }.flatMap { it.points }.filter { !Rues.covered(it) }.minByOrNull { metres(p, it) }
        if (but == null) info(a, "Balade", "Tu as tout découvert à 1,5 km à la ronde !")
        else a.runOnUiThread { montrer(but.first, but.second); toast(a, "Rue inconnue à %.0f m".format(metres(p, but))) }
    }

    fun importer(a: Activity, uri: Uri) = fond(a) {
        val points = ArrayList<Pair<Double, Double>>()
        a.contentResolver.openInputStream(uri)!!.use { flux ->
            val x = Xml.newPullParser()
            x.setInput(flux, null)
            while (x.next() != XmlPullParser.END_DOCUMENT) {
                if (x.eventType != XmlPullParser.START_TAG || x.name != "trkpt") continue
                val q = x.getAttributeValue(null, "lat").toDouble() to x.getAttributeValue(null, "lon").toDouble()
                if (points.isEmpty() || metres(points.last(), q) > 40) points.add(q)
            }
        }
        Rues.addAll(points)
        toast(a, "${points.size} points à analyser, les rues apparaîtront peu à peu")
    }

    private fun partager(a: Activity) {
        if (Build.VERSION.SDK_INT < 29) return toast(a, "Android 10 minimum pour partager")
        val rues = Rues.liste.toList()
        if (rues.isEmpty()) return toast(a, "Aucune rue découverte pour l'instant")
        fond(a) {
            val s = rues.minOf { it.s }; val n = rues.maxOf { it.n }
            val w = rues.minOf { it.w }; val e = rues.maxOf { it.e }
            val k = Math.cos(Math.toRadians((s + n) / 2))
            val echelle = 1000 / maxOf(n - s, (e - w) * k, 0.001)
            val image = Bitmap.createBitmap(1080, 1200, Bitmap.Config.ARGB_8888)
            val c = Canvas(image)
            c.drawColor(Color.BLACK)
            val trait = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 204, 80); strokeWidth = 3f }
            for (r in rues) r.points.zipWithNext { u, v ->
                fun x(q: Pair<Double, Double>) = (540 + (q.second - (w + e) / 2) * k * echelle).toFloat()
                fun y(q: Pair<Double, Double>) = (540 - (q.first - (s + n) / 2) * echelle).toFloat()
                c.drawLine(x(u), y(u), x(v), y(v), trait)
            }
            trait.textSize = 44f
            c.drawText("Mes rues : %.1f km · © OpenStreetMap".format(Profil.km(a)), 40f, 1150f, trait)
            val v = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "brouillard.png"); put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            }
            val uri = a.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
            a.contentResolver.openOutputStream(uri)!!.use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val envoi = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.runOnUiThread { a.startActivity(Intent.createChooser(envoi, "Partager")) }
        }
    }
}
