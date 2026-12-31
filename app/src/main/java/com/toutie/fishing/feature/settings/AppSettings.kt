package com.toutie.fishing.feature.settings

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Préférences de l'app, gardées dans un petit fichier local. */
@Singleton
class AppSettings @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _defaultSpecies = MutableStateFlow(prefs.getString(KEY_SPECIES, DEFAULT_SPECIES) ?: DEFAULT_SPECIES)

    /** Espèce cochée d'office quand on démarre une session sans spot (ou sans espèces sur le spot). */
    val defaultSpecies: StateFlow<String> = _defaultSpecies.asStateFlow()

    fun setDefaultSpecies(species: String) {
        prefs.edit().putString(KEY_SPECIES, species).apply()
        _defaultSpecies.value = species
    }

    companion object {
        const val DEFAULT_SPECIES = "Truite mouchetée"
        private const val KEY_SPECIES = "defaultSpecies"
    }
}
