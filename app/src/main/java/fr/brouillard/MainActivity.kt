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
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView

class MainActivity : Activity() {
    private lateinit var mapView: MapView
    private lateinit var fog: FogView
    private val styleUrl = "https://tiles.openfreemap.org/styles/liberty"
    private var placing = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        MapLibre.getInstance(this)
        Store.load(this)
        mapView = MapView(this)
        mapView.onCreate(state)
        fog = FogView(this)

        val buttons = LinearLayout(this).apply { gravity = Gravity.CENTER }
        fun button(label: String, action: () -> Unit) =
            buttons.addView(Button(this).apply { text = label; textSize = 11f; isAllCaps = false; setPadding(0, 0, 0, 0); setOnClickListener { action() } },
                LinearLayout.LayoutParams(0, -2, 1f))
        button("Démarrer") { start() }
        button("Arrêter") { stopService(Intent(this, TrackingService::class.java)) }
        button("Cartes") { mapView.getMapAsync { m -> Cartes.show(this, styleUrl, m.projection.visibleRegion.latLngBounds, m.cameraPosition.zoom) { m.setStyle(Cartes.style(this, styleUrl)) } } }
        button("Quêtes") { showQuests() }
        button("Boutique") { shop() }

        setContentView(FrameLayout(this).apply {
            fitsSystemWindows = true
            addView(mapView)
            addView(fog)
            addView(buttons, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        })

        mapView.getMapAsync { m ->
            fog.map = m
            m.uiSettings.isRotateGesturesEnabled = false
            m.uiSettings.isTiltGesturesEnabled = false
            m.cameraPosition = CameraPosition.Builder().target(Store.cells.lastOrNull()?.let { Store.center(it) }?.let { LatLng(it.first, it.second) } ?: LatLng(20.0, 0.0))
                .zoom(if (Store.cells.isEmpty()) 1.0 else 13.0).build()
            m.addOnCameraMoveListener { fog.invalidate() }
            m.addOnCameraIdleListener { fog.invalidate() }
            m.setStyle(Cartes.style(this, styleUrl))
            m.addOnMapClickListener { p ->
                val active = placing
                if (active) {
                    val ok = Game.place(this, Store.cellAt(p.latitude, p.longitude))
                    if (ok) { placing = false; fog.invalidate() }
                    toast(if (ok) "Maison posée !" else "Touche une case explorée et libre")
                }
                active
            }
        }
    }

    private fun toast(t: String) { Toast.makeText(this, t, Toast.LENGTH_SHORT).show() }

    private fun dialog(title: String, text: String) =
        android.app.AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton("OK", null)

    private fun showQuests() {
        toast("Chargement des quêtes…")
        Thread {
            try {
                Game.downloadCities(this)
                val text = Game.quests(this).joinToString("\n") { (if (Game.isDone(this, it)) "✅ " else "⬜ ") + it.name }
                val list = text.ifEmpty { "Démarre l'enregistrement dehors pour générer tes quêtes." }
                runOnUiThread { dialog("Cette année : 1 pièce par ville", "$list\n\nPièces : ${Game.coins(this)}\nVilles : GeoNames").show() }
            } catch (e: Exception) {
                runOnUiThread { toast("Internet nécessaire la première fois") }
            }
        }.start()
    }

    private fun shop() {
        val d = dialog("Boutique", "Maison : 10 pièces\nTu as ${Game.coins(this)} pièce(s).")
        if (Game.coins(this) >= 10) d.setNegativeButton("Placer une maison") { _, _ ->
            placing = true
            toast("Touche une case explorée")
        }
        d.show()
    }

    private fun start() {
        val wanted = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) wanted.add(Manifest.permission.POST_NOTIFICATIONS)
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(wanted.toTypedArray(), 1)
        else startForegroundService(Intent(this, TrackingService::class.java))
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) start()
    }

    override fun onStart() { super.onStart(); mapView.onStart() }
    override fun onResume() {
        super.onResume(); mapView.onResume()
        Store.onChange = { fog.invalidate() }
        fog.invalidate()
    }
    override fun onPause() { Store.onChange = null; mapView.onPause(); super.onPause() }
    override fun onStop() { mapView.onStop(); super.onStop() }
    override fun onLowMemory() { super.onLowMemory(); mapView.onLowMemory() }
    override fun onDestroy() { mapView.onDestroy(); super.onDestroy() }
}
