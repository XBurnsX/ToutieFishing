package com.toutie.fishing.feature.equipment

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.toutie.fishing.core.local.db.EquipmentDao
import com.toutie.fishing.core.local.db.EquipmentEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class EquipmentViewModel @Inject constructor(dao: EquipmentDao, private val coffre: CoffreRepository) : ViewModel() {
    val items: StateFlow<List<EquipmentEntity>> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val profile: StateFlow<CoffreProfile?> = coffre.profile

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()
    private val _scanError = MutableStateFlow<String?>(null)
    val scanError: StateFlow<String?> = _scanError.asStateFlow()

    fun signature(list: List<EquipmentEntity>) = coffre.signatureOf(list)

    fun scan() {
        if (_scanning.value) return
        _scanning.value = true
        _scanError.value = null
        viewModelScope.launch {
            coffre.analyze(items.value).onFailure { e -> _scanError.value = e.message ?: "Erreur" }
            _scanning.value = false
        }
    }
}

data class EquipmentAddState(
    val photoUri: Uri? = null,
    val weight: String = "",
    val brand: String = "",
    val name: String = "",
    val subcategory: String = "",
    val color: String = "",
    val depth: String = "",
    val conditionsJson: String = "",
    val speciesJson: String = "",
    val adviceJson: String = "",
    val notes: String = "",
    val specs: Map<String, String> = emptyMap(),
    val confidence: String = "",
    val analyzing: Boolean = false,
    val saving: Boolean = false,
    val message: String? = null,
)

@HiltViewModel
class EquipmentAddViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val dao: EquipmentDao,
    private val analyzer: LureAnalyzer,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val category = EquipmentCategory.fromKey(savedStateHandle.get<String>("category"))
    private val _state = MutableStateFlow(EquipmentAddState())
    val state = _state.asStateFlow()

    fun update(block: EquipmentAddState.() -> EquipmentAddState) = _state.update { it.block() }

    private fun weightValue(): Double? = _state.value.weight.replace(',', '.').toDoubleOrNull()

    private suspend fun knownTypes(): List<String> {
        val custom =
            dao.observeAll().first().filter { it.category == category.name }.map { it.subcategory }
        return (category.subcategories + custom.filter { it.isNotBlank() }).distinct()
    }

    fun analyze() {
        val uri = _state.value.photoUri ?: return
        _state.update { it.copy(analyzing = true, message = null) }
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) { loadScaledBitmap(context, uri, 1024) }
            if (bitmap == null) {
                _state.update { it.copy(analyzing = false, message = "Impossible de lire la photo") }
                return@launch
            }
            val known = knownTypes()
            analyzer
                .analyze(bitmap, weightValue(), known, _state.value.specs["longueur_po"]?.replace(',', '.')?.toDoubleOrNull(), _state.value.brand, _state.value.name)
                .onSuccess { a0 ->
                    val a = a0.copy(subcategory = snapType(a0.subcategory, known))
                    _state.update {
                        it.copy(
                            analyzing = false,
                            brand = it.brand.ifBlank { a.brand },
                            name = it.name.ifBlank { a.name },
                            subcategory = a.subcategory,
                            color = a.color,
                            depth = a.depth,
                            conditionsJson = a.conditionsJson,
                            speciesJson = a.speciesJson,
                            adviceJson = a.adviceJson,
                            confidence = a.confidence,
                            message =
                                when {
                                    a.subcategory.isNotBlank() && a.subcategory !in category.subcategories ->
                                        "Le type « ${a.subcategory} » n'est pas dans ta liste. Je le garde comme nouveau type."
                                    a.brand.isBlank() && a.name.isBlank() && it.brand.isBlank() && it.name.isBlank() ->
                                        "L'IA ne reconnaît pas ce leurre sur la photo (aucune marque visible). Écris la marque et le nom plus bas, puis relance l'analyse: Toutie s'en servira."
                                    else -> null
                                },
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(analyzing = false, message = e.message ?: "Erreur") } }
        }
    }

    fun save(onDone: () -> Unit) {
        val s = _state.value
        if (s.name.isBlank() && s.brand.isBlank()) {
            _state.update { it.copy(message = "Indique au moins un nom ou une marque") }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val finalType = snapType(s.subcategory, knownTypes())
            val path =
                s.photoUri?.let { uri ->
                    withContext(Dispatchers.IO) {
                        val saved = loadScaledBitmap(context, uri)?.let { saveJpeg(context, it) }
                        // La photo prise dans l'app est temporaire: on la supprime du cache
                        if (uri.scheme == "file") runCatching { File(uri.path!!).delete() }
                        saved
                    }
                }
            dao.insert(
                EquipmentEntity(
                    category = category.name,
                    subcategory = finalType,
                    brand = s.brand.trim(),
                    name = s.name.trim(),
                    color = s.color.trim(),
                    depth = s.depth.trim(),
                    weightG = weightValue(),
                    photoPath = path,
                    conditions = s.conditionsJson,
                    species = s.speciesJson,
                    notes = s.notes.trim(),
                    advice = s.adviceJson,
                    specs = org.json.JSONObject(s.specs.filterValues { v -> v.isNotBlank() }).toString().takeIf { s.specs.values.any { v -> v.isNotBlank() } } ?: "",
                    favorite = false,
                    createdAt = System.currentTimeMillis(),
                )
            )
            onDone()
        }
    }
}

@HiltViewModel
class EquipmentDetailViewModel
@Inject
constructor(private val dao: EquipmentDao, savedStateHandle: SavedStateHandle) : ViewModel() {
    private val id: Long = savedStateHandle.get<Long>("id") ?: -1L
    val item: StateFlow<EquipmentEntity?> =
        dao.observe(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun changeQuantity(delta: Int) {
        val current = item.value ?: return
        val q = (current.quantity + delta).coerceAtLeast(0)
        if (q != current.quantity) viewModelScope.launch { dao.update(current.copy(quantity = q)) }
    }

    fun toggleFavorite() {
        val current = item.value ?: return
        viewModelScope.launch { dao.update(current.copy(favorite = !current.favorite)) }
    }

    fun delete(onDone: () -> Unit) {
        val current = item.value ?: return
        viewModelScope.launch {
            if (dao.historyCount(current.id) > 0) {
                // Déjà utilisé en session: on le retire du coffre mais on garde la fiche pour l'historique.
                dao.update(current.copy(archived = true, quantity = 0, favorite = false))
            } else {
                dao.delete(current)
                current.photoPath?.let { runCatching { File(it).delete() } }
            }
            onDone()
        }
    }
}
