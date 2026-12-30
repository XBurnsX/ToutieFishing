package com.toutie.fishing.feature.map.data

import com.google.android.gms.maps.model.LatLng
import com.toutie.fishing.core.firebase.firestore.domain.model.Map
import com.toutie.fishing.feature.map.domain.MapItem

internal fun Map.toMapItem() =
    MapItem(
        id = this.id,
        logbookRef = this.logbookRef,
        placeName = this.placeName,
        latLong = LatLng(this.latLong!!.latitude, this.latLong!!.longitude),
    )
