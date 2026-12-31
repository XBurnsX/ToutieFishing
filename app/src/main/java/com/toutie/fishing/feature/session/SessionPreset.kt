package com.toutie.fishing.feature.session

import javax.inject.Inject
import javax.inject.Singleton

/** Spot à présélectionner à l'ouverture de l'écran de départ (bouton « Commencer à pêcher ici »). */
@Singleton
class SessionPreset @Inject constructor() {
    @Volatile var spotId: Long? = null

    fun take(): Long? = spotId.also { spotId = null }
}
