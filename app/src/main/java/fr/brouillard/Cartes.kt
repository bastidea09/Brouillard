package fr.brouillard

import android.app.Activity
import android.app.AlertDialog
import android.widget.Toast
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.*

/** Liste des cartes hors ligne. */
object Cartes {
    private const val MONDE = "https://raw.githubusercontent.com/nvkelso/natural-earth-vector/v5.1.2/geojson/ne_10m_admin_0_countries.geojson"

    private fun fichier(a: Activity) = java.io.File(a.filesDir, "monde.geojson")
    private fun prefs(a: Activity) = a.getSharedPreferences("carte", 0)

    /** Carte à afficher : simplifiée (hors ligne) ou détaillée. */
    fun style(a: Activity, detail: String): org.maplibre.android.maps.Style.Builder {
        val b = org.maplibre.android.maps.Style.Builder()
        if (!prefs(a).getBoolean("simple", false) || !fichier(a).exists()) return b.fromUri(detail)
        return b.fromJson("""{"version":8,
            "sources":{"m":{"type":"geojson","data":"file://${fichier(a).absolutePath}"}},
            "layers":[{"id":"mer","type":"background","paint":{"background-color":"#a9d3e8"}},
            {"id":"terre","type":"fill","source":"m","paint":{"fill-color":"#eeeae0"}},
            {"id":"frontieres","type":"line","source":"m","paint":{"line-color":"#8a8178"}}]}""")
    }

    private fun choose(a: Activity, simple: Boolean, apply: () -> Unit) {
        Thread {
            try {
                if (simple && !fichier(a).exists()) {
                    toast(a, "Téléchargement (environ 13 Mo)…")
                    val tmp = java.io.File(a.filesDir, "monde.tmp")
                    java.net.URL(MONDE).openStream().use { i -> tmp.outputStream().use { i.copyTo(it) } }
                    tmp.renameTo(fichier(a))
                }
                prefs(a).edit().putBoolean("simple", simple).apply()
                a.runOnUiThread { apply() }
            } catch (e: Exception) { toast(a, "Échec, vérifie internet") }
        }.start()
    }

    private fun toast(a: Activity, t: String) = a.runOnUiThread { Toast.makeText(a, t, Toast.LENGTH_SHORT).show() }

    fun show(a: Activity, style: String, view: LatLngBounds, zoom: Double, apply: () -> Unit) {
        OfflineManager.getInstance(a).listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                val saved = offlineRegions.orEmpty().toList()
                val simple = prefs(a).getBoolean("simple", false)
                val labels = (listOf("⬇️ Zone affichée à l'écran",
                    if (simple) "🗺️ Revenir à la carte détaillée" else "🌍 Monde entier simplifié") +
                    saved.map { "✅ " + String(it.metadata) }).toTypedArray()
                AlertDialog.Builder(a).setTitle("Cartes hors ligne")
                    .setItems(labels) { _, i ->
                        when (i) {
                            0 -> if (zoom < 8) toast(a, "Zoome davantage sur la zone voulue")
                                else create(a, style, "Zone %.2f, %.2f".format(view.center.latitude, view.center.longitude), view, 14.0)
                            1 -> choose(a, !simple, apply)
                            else -> {
                                val r = saved[i - 2]
                                val nom = String(r.metadata)
                                AlertDialog.Builder(a).setTitle(nom).setNegativeButton("Annuler", null)
                                    .setPositiveButton("Reprendre / vérifier") { _, _ -> follow(a, r, nom) }
                                    .setNeutralButton("Supprimer") { _, _ -> delete(a, r) }.show()
                            }
                        }
                    }
                    .setPositiveButton("Fermer", null).show()
            }
            override fun onError(error: String) { toast(a, "Erreur : $error") }
        })
    }

    private fun create(a: Activity, style: String, nom: String, bounds: LatLngBounds, max: Double) {
        val def = OfflineTilePyramidRegionDefinition(style, bounds, 0.0, max, a.resources.displayMetrics.density)
        OfflineManager.getInstance(a).createOfflineRegion(def, nom.toByteArray(),
            object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) = follow(a, offlineRegion, nom)
                override fun onError(error: String) { toast(a, "Erreur : $error") }
            })
    }

    private fun follow(a: Activity, region: OfflineRegion, nom: String) {
        toast(a, "$nom : garde l'appli ouverte")
        var shown = -1L
        region.setObserver(object : OfflineRegion.OfflineRegionObserver {
            override fun onStatusChanged(status: OfflineRegionStatus) {
                val pc = 100 * status.completedResourceCount / maxOf(1L, status.requiredResourceCount)
                if (status.isComplete) {
                    region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                    toast(a, "$nom : prête hors ligne")
                } else if (pc / 10 > shown) { shown = pc / 10; toast(a, "$nom : $pc %") }
            }
            override fun onError(error: OfflineRegionError) {}
            override fun mapboxTileCountLimitExceeded(limit: Long) { toast(a, "Carte trop grande") }
        })
        region.setDownloadState(OfflineRegion.STATE_ACTIVE)
    }

    private fun delete(a: Activity, region: OfflineRegion) {
        region.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
            override fun onDelete() { toast(a, "Carte supprimée") }
            override fun onError(error: String) { toast(a, "Erreur : $error") }
        })
    }
}
