package com.toutie.fishing.feature.map.presentation

import com.toutie.fishing.feature.logbook.catches.FilterState

sealed class MapEvent {

    data class UpdateSearchQuery(val searchQuery: String) : MapEvent()

    data object FilterIconClick : MapEvent()

    data class FilterMaps(val filterState: FilterState) : MapEvent()

    data object RecenterToMyLocation : MapEvent()
}
