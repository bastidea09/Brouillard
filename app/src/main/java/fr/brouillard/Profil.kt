package fr.brouillard

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.io.File
import java.time.LocalDate
import java.util.zip.*

/** Statistiques, badges et sauvegarde. */
object Profil {
    private val fichiers = listOf("rues.txt", "visites.txt", "attente.txt", "lieux.txt")
    private fun stats(c: Context) = c.getSharedPreferences("stats", 0)

    fun marche(c: Context, metres: Float) {
        val p = stats(c)
        val jour = LocalDate.now().toEpochDay()
        val dernier = p.getLong("jour", 0)
        val serie = when (dernier) { jour -> p.getInt("serie", 1); jour - 1 -> p.getInt("serie", 0) + 1; else -> 1 }
        p.edit().putFloat("metres", p.getFloat("metres", 0f) + metres).putLong("jour", jour).putInt("serie", serie).apply()
    }

    private var cacheKm = -1 to 0.0

    fun km(c: Context): Double {
        val n = Rues.liste.size
        if (cacheKm.first != n) cacheKm = n to Rues.liste.sumOf { r ->
            r.points.zipWithNext { a, b ->
                val d = FloatArray(1)
                android.location.Location.distanceBetween(a.first, a.second, b.first, b.second, d)
                d[0].toDouble()
            }.sum()
        } / 1000
        return cacheKm.second
    }

    fun show(a: Activity) {
        val p = stats(a)
        val parcouru = p.getFloat("metres", 0f) / 1000
        val rues = km(a)
        val serie = if (p.getLong("jour", 0) >= LocalDate.now().toEpochDay() - 1) p.getInt("serie", 0) else 0
        val badges = listOf("🥉 Curieux : 5 km de rues" to (rues >= 5), "🥈 Explorateur : 50 km de rues" to (rues >= 50),
            "🥇 Cartographe : 500 km de rues" to (rues >= 500), "🔥 Régulier : 7 jours de suite" to (serie >= 7),
            "👟 Marathonien : 42 km parcourus" to (parcouru >= 42))
        val texte = "Rues dévoilées : %.1f km\nDistance parcourue : %.1f km\nSérie : %d jour(s)\n\n".format(rues, parcouru, serie) +
            badges.joinToString("\n") { (if (it.second) "✅ " else "🔒 ") + it.first }
        AlertDialog.Builder(a).setTitle("Mon profil").setMessage(texte).setPositiveButton("OK", null)
            .setNeutralButton("Sauvegarder") { _, _ ->
                a.startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip")
                    .putExtra(Intent.EXTRA_TITLE, "brouillard-sauvegarde.zip"), 10)
            }
            .setNegativeButton("Restaurer") { _, _ ->
                a.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/zip"), 11)
            }.show()
    }

    private fun prefsFile(c: Context, n: String) = File(c.applicationInfo.dataDir, "shared_prefs/$n.xml")

    fun export(c: Context, uri: Uri) {
        ZipOutputStream(c.contentResolver.openOutputStream(uri)!!).use { z ->
            val all = fichiers.map { it to File(c.filesDir, it) } + listOf("jeu", "stats", "social").map { "$it.xml" to prefsFile(c, it) }
            for ((nom, f) in all) if (f.exists()) {
                z.putNextEntry(ZipEntry(nom)); f.inputStream().use { it.copyTo(z) }
            }
        }
    }

    fun restore(a: Activity, uri: Uri) {
        var n = 0
        ZipInputStream(a.contentResolver.openInputStream(uri)!!).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val f = when (e.name) {
                    in fichiers -> File(a.filesDir, e.name)
                    "jeu.xml", "stats.xml", "social.xml" -> prefsFile(a, e.name.removeSuffix(".xml"))
                    else -> continue
                }
                f.parentFile?.mkdirs(); f.outputStream().use { z.copyTo(it) }; n++
            }
        }
        if (n == 0) { Toast.makeText(a, "Ce n'est pas une sauvegarde", Toast.LENGTH_LONG).show(); return }
        // Redémarrage pour relire les données
        a.stopService(Intent(a, TrackingService::class.java))
        a.startActivity(Intent.makeRestartActivityTask(a.componentName))
        Runtime.getRuntime().exit(0)
    }
}
