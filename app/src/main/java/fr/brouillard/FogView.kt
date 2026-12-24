package fr.brouillard

import android.content.Context
import android.graphics.*
import android.view.View
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import kotlin.math.floor
import kotlin.math.max

class FogView(c: Context) : View(c) {
    var map: MapLibreMap? = null
    private val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

    private val line = Paint().apply { color = Color.rgb(45, 45, 45); strokeWidth = 1f }

    override fun onDraw(canvas: Canvas) {
        val save = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        canvas.drawColor(Color.BLACK)
        map?.let { m ->
            fun point(y: Int, x: Int) = m.projection.toScreenLocation(LatLng(y * Store.DLAT, x * Store.DLON))
            val b = m.projection.visibleRegion.latLngBounds
            val south = floor(b.latitudeSouth / Store.DLAT).toInt()
            val north = floor(b.latitudeNorth / Store.DLAT).toInt() + 1
            val west = floor(b.longitudeWest / Store.DLON).toInt()
            val east = floor(b.longitudeEast / Store.DLON).toInt() + 1
            // Quadrillage seulement si les cases sont assez grandes à l'écran
            if (point(south, west + 1).x - point(south, west).x >= 14f) {
                for (x in west..east) point(south, x).x.let { canvas.drawLine(it, 0f, it, height.toFloat(), line) }
                for (y in south..north) point(y, west).y.let { canvas.drawLine(0f, it, width.toFloat(), it, line) }
            }
            for ((y, x) in Store.cells) {
                if (y < south - 1 || y > north || x < west - 1 || x > east) continue
                val low = point(y, x)
                val high = point(y + 1, x + 1)
                // Au moins 4 px pour voir le trajet en dézoomant
                canvas.drawRect(low.x - 0.5f, high.y - 0.5f, max(high.x, low.x + 4f) + 0.5f, max(low.y, high.y + 4f) + 0.5f, hole)
            }
        }
        canvas.restoreToCount(save)
        map?.let { m ->
            for (h in Game.houses(context)) {
                val (y, x) = h.split(",").map { it.toInt() }
                val (lat, lon) = Store.center(y to x)
                val p = m.projection.toScreenLocation(LatLng(lat, lon))
                val size = max(36f, (30.0 / m.projection.getMetersPerPixelAtLatitude(lat)).toFloat())
                canvas.drawText("\uD83C\uDFE0", p.x, p.y + size / 3, Paint().apply { textSize = size; textAlign = Paint.Align.CENTER })
            }
        }
        map?.let { m ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 64f; textAlign = Paint.Align.CENTER }
            Store.target?.let {
                val p = m.projection.toScreenLocation(LatLng(it.first, it.second))
                canvas.drawText("\uD83D\uDEA9", p.x, p.y, paint)
            }
            Store.position?.let {
                val p = m.projection.toScreenLocation(LatLng(it.first, it.second))
                paint.color = Color.WHITE
                canvas.drawCircle(p.x, p.y, 16f, paint)
                paint.color = Color.rgb(30, 136, 229)
                canvas.drawCircle(p.x, p.y, 11f, paint)
            }
        }
    }
}
