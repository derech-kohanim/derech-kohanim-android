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
 */
internal object NavPuck {

    private const val SIZE_DP = 44f
    private const val FILL = 0xFF1A73E8.toInt()
    private const val HALO = 0x331A73E8
    private const val OUTLINE = 0xFFFFFFFF.toInt()

    val bitmap: Bitmap by lazy { draw(Resources.getSystem().displayMetrics.density) }

    private fun draw(density: Float): Bitmap {
        val size = (SIZE_DP * density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = size / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // A soft halo, so the arrow reads on any map colour.
        paint.color = HALO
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
        paint.color = FILL
        canvas.drawPath(arrow, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = 2.5f * density
        paint.color = OUTLINE
        canvas.drawPath(arrow, paint)
        return bitmap
    }
}
