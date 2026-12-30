package com.toutie.fishing.core.datastore.preference.domain.usecase

import com.toutie.fishing.core.datastore.preference.domain.PreferenceManager
import com.toutie.fishing.core.datastore.preference.domain.Theme
import javax.inject.Inject

class ThemeUseCase @Inject constructor(private val preferenceManager: PreferenceManager) {

    suspend fun setTheme(theme: Theme) {
        preferenceManager.setTheme(theme)
    }

    fun getTheme() = preferenceManager.getTheme()
}
