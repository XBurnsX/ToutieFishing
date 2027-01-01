package com.toutie.fishing.feature.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory

/** Petit point vert pour une prise: il ne cache pas l'épingle du spot qui reste toujours par-dessus. */
fun catchDot(density: Float): BitmapDescriptor {
    val size = (18 * density).toInt().coerceAtLeast(18)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = 0xFFFFFFFF.toInt()
    c.drawCircle(size / 2f, size / 2f, size / 2f, p)
    p.color = 0xFF2ECC71.toInt()
    c.drawCircle(size / 2f, size / 2f, size / 2f - 2.5f * density, p)
    return BitmapDescriptorFactory.fromBitmap(bmp)
}

/** Point mauve: prise d'un autre pêcheur (jamais comptée dans les statistiques). */
fun otherDot(density: Float): BitmapDescriptor {
    val size = (18 * density).toInt().coerceAtLeast(18)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = 0xFFFFFFFF.toInt()
    c.drawCircle(size / 2f, size / 2f, size / 2f, p)
    p.color = 0xFF9B59B6.toInt()
    c.drawCircle(size / 2f, size / 2f, size / 2f - 2.5f * density, p)
    return BitmapDescriptorFactory.fromBitmap(bmp)
}

const val Z_CATCH = 1f
const val Z_PIN = 2f
const val Z_SPOT = 3f
