package com.toutie.fishing.core.firebase.firestore.data.dto

import com.toutie.fishing.core.compat.DocumentId
import com.toutie.fishing.core.compat.DocumentReference
import com.toutie.fishing.core.compat.GeoPoint
import com.toutie.fishing.core.compat.PropertyName

data class MapResponse(
    @DocumentId val id: String? = null,
    val email: String? = null,
    @get:PropertyName("logbook_ref")
    @set:PropertyName("logbook_ref")
    var logbookRef: DocumentReference? = null,
    @get:PropertyName("place_name") @set:PropertyName("place_name") var placeName: String? = null,
    @get:PropertyName("lat_long") @set:PropertyName("lat_long") var latLong: GeoPoint? = null,
)
