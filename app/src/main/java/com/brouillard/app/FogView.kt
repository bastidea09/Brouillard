package com.brouillard.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos

/**
 * Vue personnalisée qui dessine le "brouillard".
 * Fond noir + cases visitées en gris clair, centrées sur la position actuelle.
 */
class FogView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val backgroundPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }

    private val cellPaint = Paint().apply {
        color = Color.parseColor("#4A4A4A") // gris moyen
        style = Paint.Style.FILL
    }

    private val currentPaint = Paint().apply {
        color = Color.parseColor("#00E676") // vert pour la position actuelle
        style = Paint.Style.FILL
    }

    private val textPaint = Paint().apply {
        color = Color.WHITE
        textSize = 36f
        isAntiAlias = true
    }

    // Position actuelle
    var currentLat: Double? = null
    var currentLon: Double? = null

    // Cases visitées
    var visitedCells: Set<String> = emptySet()
        set(value) {
            field = value
            invalidate()
        }

    private val store = VisitedCellsStore(context)

    // Échelle : combien de mètres par pixel (plus petit = plus zoomé)
    var metersPerPixel = 2.5f
        private set

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // Fond noir
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), backgroundPaint)

        val lat = currentLat
        val lon = currentLon

        if (lat == null || lon == null) {
            canvas.drawText("En attente de position GPS…", 40f, height / 2f, textPaint)
            return
        }

        val centerX = width / 2f
        val centerY = height / 2f

        // Taille approximative d'une case en pixels
        val cellSizeMeters = 20.0
        val cellSizePx = (cellSizeMeters / metersPerPixel).toFloat()

        // Dessine les cases visitées
        for (key in visitedCells) {
            val (cellLat, cellLon) = store.keyToLatLon(key) ?: continue

            val dxMeters = (cellLon - lon) * 111320.0 * cos(Math.toRadians(lat))
            val dyMeters = (cellLat - lat) * 110540.0

            val x = centerX + (dxMeters / metersPerPixel).toFloat()
            val y = centerY - (dyMeters / metersPerPixel).toFloat() // nord vers le haut

            // Ne dessine que si visible à l'écran (optimisation)
            if (x > -cellSizePx && x < width + cellSizePx &&
                y > -cellSizePx && y < height + cellSizePx
            ) {
                canvas.drawRect(
                    x - cellSizePx / 2,
                    y - cellSizePx / 2,
                    x + cellSizePx / 2,
                    y + cellSizePx / 2,
                    cellPaint
                )
            }
        }

        // Point de position actuelle
        canvas.drawCircle(centerX, centerY, 14f, currentPaint)

        // Infos en bas
        val info = "Cases visitées : ${visitedCells.size}"
        canvas.drawText(info, 30f, height - 40f, textPaint)
    }

    fun updatePosition(lat: Double, lon: Double) {
        currentLat = lat
        currentLon = lon
        invalidate()
    }

    fun setZoom(metersPerPixel: Float) {
        this.metersPerPixel = metersPerPixel.coerceIn(1f, 20f)
        invalidate()
    }
}
