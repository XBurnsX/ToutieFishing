package com.toutie.fishing.feature.backup

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BackupUi(
    val lastBackupAt: Long = 0L,
    val lastSummary: String = "",
    val busy: Boolean = false,
    val message: String? = null,
    val error: Boolean = false,
    val restoreDone: Boolean = false,
)

@HiltViewModel
class BackupViewModel @Inject constructor(private val manager: BackupManager) : ViewModel() {
    private val _ui = MutableStateFlow(BackupUi(lastBackupAt = manager.lastBackupAt(), lastSummary = manager.lastSummary()))
    val ui: StateFlow<BackupUi> = _ui.asStateFlow()

    fun export(uri: Uri) {
        _ui.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            manager.export(uri)
                .onSuccess { s ->
                    _ui.update {
                        it.copy(
                            busy = false,
                            lastBackupAt = manager.lastBackupAt(),
                            lastSummary = manager.lastSummary(),
                            error = false,
                            message = "Sauvegarde faite: ${s.catches} prise(s), ${s.sessions} session(s), ${s.spots} spot(s), ${s.equipment} équipement(s), ${s.photos} photo(s).",
                        )
                    }
                }
                .onFailure { e -> _ui.update { it.copy(busy = false, error = true, message = "Échec de la sauvegarde: ${e.message ?: "erreur inconnue"}") } }
        }
    }

    fun restore(uri: Uri) {
        _ui.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            manager.restore(uri)
                .onSuccess { s ->
                    _ui.update { it.copy(busy = false, error = false, restoreDone = true, message = "Restauré: ${s.catches} prise(s), ${s.sessions} session(s), ${s.spots} spot(s). Redémarrage…") }
                }
                .onFailure { e -> _ui.update { it.copy(busy = false, error = true, message = "Restauration annulée, rien n'a été remplacé. ${e.message ?: ""}") } }
        }
    }

    fun restart() {
        viewModelScope.launch {
            delay(1200)
            manager.restartApp()
        }
    }
}
