package com.abaye.derechkohanim.ui.components

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

/**
 * The driver's marker while navigating: an arrow pointing in the driving direction, drawn once as
 * a bitmap so both map providers show the same thing. It points up (north) at rotation 0; the map
 * rotates it by the heading, flat on the map so it stays aligned with the road as the map turns.
 * The night variant is a brighter blue with a light-blue glow, so it still stands out on the navy
 * night map; the white outline keeps it apart from the blue route line in both looks.
 */
internal object NavPuck {

    private const val SIZE_DP = 58f
    private const val DAY_FILL = 0xFF1A73E8.toInt()
    private const val DAY_HALO = 0x331A73E8
    private const val NIGHT_FILL = 0xFF3D8BFF.toInt()
    private const val NIGHT_HALO = 0x4D63A9FF
    private const val OUTLINE = 0xFFFFFFFF.toInt()

    private val dayBitmap: Bitmap by lazy { draw(Resources.getSystem().displayMetrics.density, DAY_FILL, DAY_HALO) }
    private val nightBitmap: Bitmap by lazy { draw(Resources.getSystem().displayMetrics.density, NIGHT_FILL, NIGHT_HALO) }

    /** The arrow for the map's current look. */
    fun bitmap(night: Boolean): Bitmap = if (night) nightBitmap else dayBitmap

    private fun draw(density: Float, fill: Int, halo: Int): Bitmap {
        val size = (SIZE_DP * density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = size / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // A soft halo, so the arrow reads on any map colour.
        paint.color = halo
        canvas.drawCircle(c, c, c, paint)

        // A navigation arrow: a tip at the top and a notched tail.
        val r = size * 0.36f
        val arrow = Path().apply {
            moveTo(c, c - r)
            lineTo(c + r * 0.78f, c + r * 0.82f)
            lineTo(c, c + r * 0.42f)
            lineTo(c - r * 0.78f, c + r * 0.82f)
            close()
        }
        paint.style = Paint.Style.FILL
        paint.color = fill
        canvas.drawPath(arrow, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = 2.5f * density
        paint.color = OUTLINE
        canvas.drawPath(arrow, paint)
        return bitmap
    }
}
