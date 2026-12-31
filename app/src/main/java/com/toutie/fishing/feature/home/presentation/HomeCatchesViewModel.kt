package com.toutie.fishing.feature.home.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.toutie.fishing.core.local.db.SessionCatchEntity
import com.toutie.fishing.core.local.db.SessionDao
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** Les prises enregistrées pendant les sessions, pour les tuiles de l'accueil. */
@HiltViewModel
class HomeCatchesViewModel @Inject constructor(dao: SessionDao) : ViewModel() {
    val catches: StateFlow<List<SessionCatchEntity>> =
        dao.observeAllCatches().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}
