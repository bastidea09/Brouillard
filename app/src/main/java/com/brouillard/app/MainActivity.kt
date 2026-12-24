package com.brouillard.app

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.os.Looper
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.brouillard.app.databinding.ActivityMainBinding
import com.google.android.gms.location.*

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback
    private lateinit var store: VisitedCellsStore

    private var isTracking = false

    companion object {
        private const val LOCATION_PERMISSION_REQUEST = 1001
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        store = VisitedCellsStore(this)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        // Charge les cases déjà visitées
        binding.fogView.visitedCells = store.getAll()
        updateStats()

        setupLocationCallback()
        setupButtons()
    }

    private fun setupLocationCallback() {
        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                onNewLocation(location)
            }
        }
    }

    private fun setupButtons() {
        binding.btnStartStop.setOnClickListener {
            if (isTracking) {
                stopTracking()
            } else {
                startTracking()
            }
        }

        binding.btnClear.setOnClickListener {
            store.clear()
            binding.fogView.visitedCells = emptySet()
            updateStats()
            Toast.makeText(this, "Zones effacées", Toast.LENGTH_SHORT).show()
        }

        binding.btnZoomIn.setOnClickListener {
            val newZoom = (binding.fogView.metersPerPixel * 0.7f).coerceAtLeast(1.0f)
            binding.fogView.setZoom(newZoom)
        }

        binding.btnZoomOut.setOnClickListener {
            val newZoom = (binding.fogView.metersPerPixel * 1.4f).coerceAtMost(12f)
            binding.fogView.setZoom(newZoom)
        }
    }

    private fun startTracking() {
        if (!hasLocationPermission()) {
            requestLocationPermission()
            return
        }

        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            3000L // toutes les 3 secondes
        ).apply {
            setMinUpdateDistanceMeters(8f) // ou tous les 8 mètres
            setWaitForAccurateLocation(false)
        }.build()

        try {
            fusedLocationClient.requestLocationUpdates(
                request,
                locationCallback,
                Looper.getMainLooper()
            )
            isTracking = true
            binding.btnStartStop.text = "Arrêter"
            binding.statusText.text = "Enregistrement en cours…"
            Toast.makeText(this, "Suivi démarré", Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(this, "Permission refusée", Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopTracking() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
        isTracking = false
        binding.btnStartStop.text = "Démarrer"
        binding.statusText.text = "Arrêté"
    }

    private fun onNewLocation(location: Location) {
        val lat = location.latitude
        val lon = location.longitude

        // Ajoute la case
        store.add(lat, lon)

        // Met à jour la vue
        binding.fogView.updatePosition(lat, lon)
        binding.fogView.visitedCells = store.getAll()

        updateStats()
    }

    private fun updateStats() {
        binding.statsText.text = "Cases visitées : ${store.count()}"
    }

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestLocationPermission() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ),
            LOCATION_PERMISSION_REQUEST
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startTracking()
            } else {
                Toast.makeText(
                    this,
                    "Permission de localisation nécessaire",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        // On arrête le suivi quand l'appli n'est plus visible (version simple)
        if (isTracking) {
            stopTracking()
            Toast.makeText(this, "Suivi arrêté (appli en arrière-plan)", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isTracking) {
            fusedLocationClient.removeLocationUpdates(locationCallback)
        }
    }
}
