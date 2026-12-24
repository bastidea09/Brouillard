package fr.brouillard

import android.annotation.SuppressLint
import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder

class TrackingService : Service() {
    companion object { var running = false }
    private var last: Location? = null
    private val listener = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            if (l.accuracy > 40f) return
            if (last == null || l.distanceTo(last!!) > 15f) veiller()
            Plus.check(this@TrackingService, l)
            val p = last?.takeIf { it.distanceTo(l) < 200f } ?: l
            Store.addPath(p.latitude, p.longitude, l.latitude, l.longitude)
            last?.takeIf { it.distanceTo(l) < 200f }?.let { Profil.marche(this@TrackingService, it.distanceTo(l)) }
            last = l
            Rues.add(l.latitude, l.longitude)
            Game.check(this@TrackingService, l)
        }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val pause = Runnable { dormir() }
    private val reveil = Runnable { gps() }
    private val mouvement = object : android.hardware.TriggerEventListener() {
        override fun onTrigger(e: android.hardware.TriggerEvent?) { gps() }
    }
    private fun capteurs() = getSystemService(android.hardware.SensorManager::class.java)

    /** GPS actif : un point toutes les 8 s et 20 m au plus. */
    @SuppressLint("MissingPermission")
    private fun gps() {
        handler.removeCallbacks(reveil)
        getSystemService(LocationManager::class.java)
            .requestLocationUpdates(LocationManager.GPS_PROVIDER, 8000L, 20f, listener)
        veiller()
    }

    private fun veiller() {
        handler.removeCallbacks(pause)
        handler.postDelayed(pause, 180000)
    }

    /** Immobile 3 min : GPS coupé jusqu'au prochain mouvement. */
    private fun dormir() {
        val capteur = capteurs().getDefaultSensor(android.hardware.Sensor.TYPE_SIGNIFICANT_MOTION) ?: return
        if (!capteurs().requestTriggerSensor(mouvement, capteur)) return
        getSystemService(LocationManager::class.java).removeUpdates(listener)
        handler.postDelayed(reveil, 600000) // vérification de secours
    }

    @SuppressLint("MissingPermission")
    override fun onCreate() {
        super.onCreate()
        Store.load(this)
        Rues.load(this)
        running = true
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("gps", "Exploration", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "gps")
            .setContentTitle("Exploration en cours")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        else startForeground(1, n)
        gps()
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        capteurs().getDefaultSensor(android.hardware.Sensor.TYPE_SIGNIFICANT_MOTION)?.let { capteurs().cancelTriggerSensor(mouvement, it) }
        getSystemService(LocationManager::class.java).removeUpdates(listener)
        super.onDestroy()
    }

    override fun onBind(i: Intent?): IBinder? = null
}
