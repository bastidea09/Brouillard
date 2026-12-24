package fr.brouillard

import android.content.Context
import android.graphics.*
import android.view.View
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import kotlin.math.max

class FogView(c: Context) : View(c) {
    var map: MapLibreMap? = null
    private val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

    override fun onDraw(canvas: Canvas) {
        val save = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        canvas.drawColor(Color.argb(245, 18, 20, 28))
        map?.let { m ->
            val b = m.projection.visibleRegion.latLngBounds
            for (cell in Store.cells) {
                val (lat, lon) = Store.center(cell)
                if (lat < b.latitudeSouth - 0.001 || lat > b.latitudeNorth + 0.001 ||
                    lon < b.longitudeWest - 0.001 || lon > b.longitudeEast + 0.001) continue
                val p = m.projection.toScreenLocation(LatLng(lat, lon))
                val r = max(3f, (30.0 / m.projection.getMetersPerPixelAtLatitude(lat)).toFloat())
                canvas.drawCircle(p.x, p.y, r, hole)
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
    }
}
