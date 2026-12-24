package fr.brouillard

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView

class MainActivity : Activity() {
    private lateinit var mapView: MapView
    private lateinit var fog: FogView
    private val styleUrl = "https://tiles.openfreemap.org/styles/liberty"
    private var placing = false
    private var objet = "🏠"

    private lateinit var stats: TextView
    private lateinit var track: Button
    private var follow = true

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun pill(color: Int) = android.graphics.drawable.GradientDrawable().apply {
        setColor(color); cornerRadius = dp(24).toFloat()
    }

    private fun button(label: String, color: Int = 0xF0263238.toInt(), action: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 12f; setPadding(0, 0, 0, 0); setTextColor(-1)
        background = pill(color); stateListAnimator = null
        setOnClickListener { action() }
    }

    private fun refresh() {
        stats.text = "🧭 ${Rues.liste.size} tronçons   🪙 ${Game.coins(this)}" + if (Rues.etat.isEmpty()) "" else "\n${Rues.etat}"
        track.text = if (TrackingService.running) "⏹ Arrêter" else "▶ Explorer"
        track.background = pill(if (TrackingService.running) 0xFFC62828.toInt() else 0xFF2E7D32.toInt())
        fog.invalidate()
    }

    private fun center(zoom: Double = 15.0) {
        val p = Store.position ?: Store.cells.lastOrNull()?.let { Store.center(it) } ?: return
        mapView.getMapAsync { it.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(p.first, p.second), zoom)) }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        MapLibre.getInstance(this)
        Store.load(this)
        Rues.load(this)
        mapView = MapView(this)
        mapView.onCreate(state)
        fog = FogView(this)
        stats = TextView(this).apply {
            textSize = 15f; setTextColor(-1); background = pill(0xE6263238.toInt())
            setPadding(dp(18), dp(10), dp(18), dp(10))
        }
        track = button("▶ Explorer") {
            if (TrackingService.running) {
                stopService(Intent(this, TrackingService::class.java))
                track.postDelayed({ refresh() }, 300)
            } else { follow = true; start() }
        }
        val menu = LinearLayout(this).apply { isBaselineAligned = false }
        fun item(label: String, action: () -> Unit) = menu.addView(button(label.replace(" ", "\n"), action = action),
            LinearLayout.LayoutParams(0, dp(60), 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        item("🗺 Cartes") { mapView.getMapAsync { m -> Cartes.show(this, styleUrl, m.projection.visibleRegion.latLngBounds, m.cameraPosition.zoom) { m.setStyle(Cartes.style(this, styleUrl)) } } }
        item("🎯 Quêtes") { showQuests() }
        item("🏠 Boutique") { shop() }
        item("🏆 Profil") { Profil.show(this) }
        item("✨ Plus") { Plus.menu(this) { lat, lon ->
            Store.target = lat to lon; follow = false
            mapView.getMapAsync { it.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), 15.0)) }
        } }
        if (Social.ACTIF) item("👥 Amis") { Social.show(this) }
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(8), 0, dp(8), dp(10))
            addView(button("◎") { follow = true; center() }, LinearLayout.LayoutParams(dp(52), dp(52)).apply { gravity = Gravity.END; bottomMargin = dp(8) })
            addView(track, LinearLayout.LayoutParams(-1, dp(56)).apply { setMargins(dp(4), 0, dp(4), dp(8)) })
            addView(menu)
        }
        setContentView(FrameLayout(this).apply {
            fitsSystemWindows = true
            addView(mapView)
            addView(fog)
            addView(stats, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(12) })
            addView(TextView(this@MainActivity).apply { text = "© OpenStreetMap · OpenFreeMap"; textSize = 10f; setTextColor(0xFFBBBBBB.toInt()) },
                FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { topMargin = dp(125); marginEnd = dp(8) })
            addView(bottom, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        })
        mapView.getMapAsync { m ->
            fog.map = m
            m.uiSettings.isRotateGesturesEnabled = false
            m.uiSettings.isTiltGesturesEnabled = false
            val last = Store.cells.lastOrNull()?.let { Store.center(it) }
            m.cameraPosition = CameraPosition.Builder()
                .target(LatLng(last?.first ?: 20.0, last?.second ?: 0.0))
                .zoom(if (last == null) 1.0 else 15.0).build()
            m.addOnCameraMoveListener { fog.invalidate() }
            m.addOnCameraIdleListener { fog.invalidate() }
            m.addOnCameraMoveStartedListener { if (it == 1) follow = false }
            m.setStyle(Cartes.style(this, styleUrl))
            m.addOnMapClickListener { p ->
                val active = placing
                if (active) {
                    val ok = Game.place(this, Store.cellAt(p.latitude, p.longitude), objet)
                    if (ok) { placing = false; refresh() }
                    toast(if (ok) "Objet posé !" else "Touche une rue découverte")
                }
                active
            }
        }
        Thread { try { Game.downloadCities(this) } catch (e: Exception) {} }.start()
    }

    private fun toast(t: String) { Toast.makeText(this, t, Toast.LENGTH_SHORT).show() }

    private fun dialog(title: String, text: String) =
        android.app.AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton("OK", null)

    private fun showQuests() {
        Thread {
            try {
                Game.downloadCities(this)
                val pos = Store.position ?: Store.cells.lastOrNull()?.let { Store.center(it) }
                val d = FloatArray(1)
                val list = Game.quests(this).map { city ->
                    if (pos != null) android.location.Location.distanceBetween(pos.first, pos.second, city.lat, city.lon, d)
                    city to d[0]
                }.sortedBy { it.second }
                val labels = list.map { (c, m) -> (if (Game.isDone(this, c)) "✅ " else "📍 ") + c.name + "  ·  %.0f km".format(m / 1000) }
                runOnUiThread {
                    if (list.isEmpty()) dialog("Quêtes", "Appuie sur Explorer dehors pour créer tes quêtes.").show()
                    else android.app.AlertDialog.Builder(this)
                        .setTitle("Quêtes ${list.count { Game.isDone(this, it.first) }}/${list.size}")
                        .setItems(labels.toTypedArray()) { _, i ->
                            val c = list[i].first
                            Store.target = c.lat to c.lon
                            follow = false
                            mapView.getMapAsync { it.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(c.lat, c.lon), 12.0)) }
                        }
                        .setPositiveButton("Fermer", null).show()
                }
            } catch (e: Exception) {
                runOnUiThread { toast("Internet nécessaire la première fois") }
            }
        }.start()
    }

    private fun shop() {
        val objets = Game.prix.keys.toList()
        val labels = (objets.map { "$it  ${Game.prix[it]} pièces" } +
            Game.themes.map { "🎨 Thème ${it.first}" + if (it.first == "Noir") "" else " (5 pièces)" }).toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Boutique · ${Game.coins(this)} pièce(s)")
            .setItems(labels) { _, i ->
                if (i >= objets.size) {
                    if (!Game.choisirTheme(this, i - objets.size)) toast("Pas assez de pièces")
                    refresh()
                } else if (Game.coins(this) < Game.prix.getValue(objets[i])) toast("Pas assez de pièces")
                else { objet = objets[i]; placing = true; toast("Touche une rue découverte") }
            }
            .setPositiveButton("Fermer", null).show()
    }

    private fun start() {
        val wanted = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) wanted.add(Manifest.permission.POST_NOTIFICATIONS)
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(wanted.toTypedArray(), 1)
        else {
            startForegroundService(Intent(this, TrackingService::class.java))
            track.postDelayed({ refresh() }, 300)
        }
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) start()
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (res != RESULT_OK) return
        try {
            if (req == 10) { Profil.export(this, uri); toast("Sauvegarde créée") }
            if (req == 11) Profil.restore(this, uri)
            if (req == 12) Plus.importer(this, uri)
        } catch (e: Exception) { toast("Échec de la sauvegarde ou restauration") }
    }

    override fun onStart() { super.onStart(); mapView.onStart() }
    override fun onResume() {
        super.onResume(); mapView.onResume()
        var vue = Store.position
        Store.onChange = { refresh(); if (follow && vue != Store.position) { vue = Store.position; center() } }
        refresh()
    }
    override fun onPause() { Store.onChange = null; mapView.onPause(); super.onPause() }
    override fun onStop() { mapView.onStop(); super.onStop() }
    override fun onLowMemory() { super.onLowMemory(); mapView.onLowMemory() }
    override fun onDestroy() { mapView.onDestroy(); super.onDestroy() }
}
