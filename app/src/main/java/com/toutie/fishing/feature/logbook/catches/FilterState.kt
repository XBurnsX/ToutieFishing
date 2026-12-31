package com.toutie.fishing.feature.logbook.catches

enum class ReleaseFilter(val value: String) {
    ALL("Toutes"),
    RELEASED("Remises à l'eau"),
    KEPT("Gardée"),
}

data class FilterState(
    val releaseFilter: ReleaseFilter = ReleaseFilter.ALL,
    val selectedBaits: Set<String> = emptySet(),
) {
    val isActive: Boolean
        get() = releaseFilter != ReleaseFilter.ALL || selectedBaits.isNotEmpty()
}
