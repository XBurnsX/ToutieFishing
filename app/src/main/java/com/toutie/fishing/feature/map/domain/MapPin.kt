package com.toutie.fishing.feature.map.domain

import com.google.maps.android.clustering.ClusterItem
import com.toutie.fishing.core.firebase.firestore.domain.model.Logbook

data class MapPin(val mapItem: MapItem, val logbook: Logbook) : ClusterItem by mapItem
