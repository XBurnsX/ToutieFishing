package com.toutie.fishing.core.compat

import android.os.Parcelable
import java.util.Date
import kotlinx.parcelize.Parcelize

/** Remplace com.google.firebase.Timestamp (Firebase retiré). */
@Parcelize
data class Timestamp(val seconds: Long, val nanoseconds: Int) : Parcelable, Comparable<Timestamp> {
    constructor(
        date: Date
    ) : this(
        Math.floorDiv(date.time, 1000L),
        (Math.floorMod(date.time, 1000L) * 1_000_000L).toInt(),
    )

    fun toDate(): Date = Date(seconds * 1000L + nanoseconds / 1_000_000)

    override fun compareTo(other: Timestamp): Int =
        compareValuesBy(this, other, { it.seconds }, { it.nanoseconds })

    companion object {
        fun now(): Timestamp = Timestamp(Date())
    }
}

/** Remplace com.google.firebase.firestore.GeoPoint. */
@Parcelize
data class GeoPoint(val latitude: Double, val longitude: Double) : Parcelable

/** Remplace com.google.firebase.firestore.DocumentReference (on ne garde que l'identifiant). */
@Parcelize data class DocumentReference(val id: String) : Parcelable

@Retention(AnnotationRetention.SOURCE) annotation class DocumentId

@Retention(AnnotationRetention.SOURCE) annotation class PropertyName(val value: String)
