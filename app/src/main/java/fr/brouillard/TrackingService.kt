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
            val p = last?.takeIf { it.distanceTo(l) < 200f } ?: l
            Store.addPath(p.latitude, p.longitude, l.latitude, l.longitude)
            last = l
            Game.check(this@TrackingService, l)
        }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    @SuppressLint("MissingPermission")
    override fun onCreate() {
        super.onCreate()
        Store.load(this)
        running = true
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("gps", "Exploration", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "gps")
            .setContentTitle("Exploration en cours")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        else startForeground(1, n)
        getSystemService(LocationManager::class.java)
            .requestLocationUpdates(LocationManager.GPS_PROVIDER, 3000L, 10f, listener)
    }

    override fun onDestroy() {
        running = false
        getSystemService(LocationManager::class.java).removeUpdates(listener)
        super.onDestroy()
    }

    override fun onBind(i: Intent?): IBinder? = null
}
