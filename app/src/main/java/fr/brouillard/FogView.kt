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
        canvas.drawColor(Game.theme(context))
        map?.let { m ->
            val b = m.projection.visibleRegion.latLngBounds
            val street = Paint(hole).apply {
                style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
                strokeWidth = max(5f, (20.0 / m.projection.getMetersPerPixelAtLatitude(b.center.latitude)).toFloat())
            }
            for (r in Rues.liste) {
                if (r.n < b.latitudeSouth || r.s > b.latitudeNorth || r.e < b.longitudeWest || r.w > b.longitudeEast) continue
                val path = Path()
                r.points.forEachIndexed { i, q ->
                    val p = m.projection.toScreenLocation(LatLng(q.first, q.second))
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                canvas.drawPath(path, street)
            }
        }
        canvas.restoreToCount(save)
        map?.let { m ->
            for (h in Game.houses(context)) {
                val t = h.split(",")
                val y = t[0].toInt(); val x = t[1].toInt()
                val (lat, lon) = Store.center(y to x)
                val p = m.projection.toScreenLocation(LatLng(lat, lon))
                val size = max(36f, (30.0 / m.projection.getMetersPerPixelAtLatitude(lat)).toFloat())
                canvas.drawText(t.getOrNull(2) ?: "\uD83C\uDFE0", p.x, p.y + size / 3, Paint().apply { textSize = size; textAlign = Paint.Align.CENTER })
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
