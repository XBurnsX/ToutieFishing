package com.toutie.fishing.feature.logbook.add_catch.presentation

import android.content.Context
import android.content.IntentSender
import android.graphics.Bitmap
import androidx.activity.result.IntentSenderRequest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.LocationSettingsResponse
import com.google.android.gms.location.Priority
import com.google.android.gms.location.SettingsClient
import com.google.android.gms.tasks.Task
import com.toutie.fishing.core.compat.GeoPoint
import com.toutie.fishing.core.billing.domain.BillingManager
import com.toutie.fishing.core.common.helper.LocationHelper
import com.toutie.fishing.core.common.util.Constant
import com.toutie.fishing.core.common.util.getReadableLocation
import com.toutie.fishing.core.common.util.toTimestamp
import com.toutie.fishing.core.datastore.bait_manager.domain.BaitManager
import com.toutie.fishing.core.datastore.preference.domain.AiLanguage
import com.toutie.fishing.core.datastore.preference.domain.usecase.AiLanguageUseCase
import com.toutie.fishing.core.datastore.species_manager.domain.SpeciesManager
import com.toutie.fishing.core.firebase.firestore.domain.model.Constant.QUOTA_EXCEEDED_MESSAGE
import com.toutie.fishing.core.firebase.firestore.domain.model.Logbook
import com.toutie.fishing.core.firebase.firestore.domain.usecase.AddLogbook
import com.toutie.fishing.core.location.domain.LocationTracker
import com.toutie.fishing.feature.logbook.add_catch.domain.usecase.ReadIntroShown
import com.toutie.fishing.feature.logbook.add_catch.domain.usecase.SaveIntroShown
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

@HiltViewModel
class AddCatchViewModel
@Inject
constructor(
    private val addLogbook: AddLogbook,
    private val weatherHolder: com.toutie.fishing.feature.session.CurrentWeatherHolder,
    private val baitManager: BaitManager,
    private val speciesManager: SpeciesManager,
    private val locationTracker: LocationTracker,
    private val locationHelper: LocationHelper,
    private val saveIntroShown: SaveIntroShown,
    private val readIntroShown: ReadIntroShown,
    private val aiLanguageUseCase: AiLanguageUseCase,
    private val billingManager: BillingManager,
) : ViewModel() {

    private val _state = MutableStateFlow(AddCatchState())
    val state: StateFlow<AddCatchState> = _state.asStateFlow()

    private val _isLocationEnabled = MutableStateFlow(false)
    val isLocationEnabled: StateFlow<Boolean> = _isLocationEnabled.asStateFlow()

    private val _geoPoint = MutableStateFlow<GeoPoint?>(null)

    private val _aiLanguage = MutableStateFlow(AiLanguage.ENGLISH)

    private val _eventFlow = MutableSharedFlow<UIEvent>()
    val eventFlow: SharedFlow<UIEvent> = _eventFlow.asSharedFlow()

    init {
        updateLocationServiceStatus()
        readIntroShown()
        getAiLanguage()
        getBaitSuggestions()
        getFishTypeSuggestions()
        getPlusPriceLabel()
        dismissPaywallWhenSubscribed()
    }

    fun onEvent(event: AddCatchEvent) {
        when (event) {
            AddCatchEvent.SaveIntroShown -> saveIntroShown()
            is AddCatchEvent.SetFishImage -> setFishImage(event.imageBitmaps)
            is AddCatchEvent.SetFishType -> setFishType(event.fishType)
            AddCatchEvent.IdentifyFishType -> identifyFish()
            is AddCatchEvent.SetFishQuantity -> setFishQuantity(event.fishQuantity)
            is AddCatchEvent.SetFishWeight -> setFishWeight(event.fishWeight)
            is AddCatchEvent.SetFishLength -> setFishLength(event.fishLength)
            is AddCatchEvent.SetBait -> setBait(event.bait)
            is AddCatchEvent.SetIsReleased -> setIsReleased(event.isReleased)
            is AddCatchEvent.SetCaptureDate -> setCaptureDate(event.captureDate)
            is AddCatchEvent.SetCaptureTime -> setCaptureTime(event.captureTime)
            is AddCatchEvent.SetCaptureLocation -> setCaptureLocation(event.captureLocation)
            is AddCatchEvent.SetCurrentLocation ->
                setCurrentLocation(event.isCurrentLocation, event.context)

            is AddCatchEvent.EnableLocationRequest ->
                enableLocationRequest(event.context, event.makeRequest)

            is AddCatchEvent.SetNotes -> setNotes(event.notes)
            is AddCatchEvent.UploadCatchData -> uploadCatchData(event.context)
            AddCatchEvent.DismissPaywall -> _state.update { it.copy(showPaywallSheet = false) }
            is AddCatchEvent.SubscribeToPlus -> billingManager.launchPurchaseFlow(event.activity)
        }
    }

    private fun getPlusPriceLabel() {
        billingManager.planProductDetails
            .onEach { productDetails ->
                val price =
                    productDetails
                        ?.subscriptionOfferDetails
                        ?.firstOrNull()
                        ?.pricingPhases
                        ?.pricingPhaseList
                        ?.firstOrNull()
                        ?.formattedPrice
                _state.update { it.copy(plusPriceLabel = price) }
            }
            .launchIn(viewModelScope)
    }

    private fun dismissPaywallWhenSubscribed() {
        billingManager.isPlus
            .onEach { isPlus ->
                if (isPlus) {
                    _state.update { it.copy(showPaywallSheet = false) }
                }
            }
            .launchIn(viewModelScope)
    }

    private fun getAiLanguage() {
        aiLanguageUseCase
            .getAiLanguage()
            .onEach { language -> _aiLanguage.value = language }
            .launchIn(viewModelScope)
    }

    private fun uploadCatchData(context: Context) {
        if (validateCatchData()) {
            _state.value = _state.value.copy(isUploading = true)
            viewModelScope.launch {
                // Pas de date saisie: la prise est enregistrée à l'heure de maintenant (avant, aucune heure n'était gardée).
                val typedAt = "${_state.value.captureDate} ${_state.value.captureTime}".toTimestamp(context)
                val whenMs = (typedAt?.toDate()?.time) ?: System.currentTimeMillis()
                // La météo actuelle ne vaut que pour une prise de maintenant (±90 min): pas pour une saisie rétroactive.
                val w = weatherHolder.weather.value?.current?.takeIf { kotlin.math.abs(System.currentTimeMillis() - whenMs) <= 90 * 60_000L }
                val addLogbook =
                    addLogbook.invoke(
                        logbook =
                            Logbook(
                                id = null,
                                email = null,
                                jenisIkan = _state.value.fishType,
                                jumlahIkan = _state.value.fishQuantity.toInt(),
                                waktuPenangkapan = typedAt ?: com.toutie.fishing.core.compat.Timestamp(java.util.Date(whenMs)),
                                tempatPenangkapan = _state.value.captureLocation,
                                fotoIkan = null,
                                beratIkan = _state.value.fishWeight.toDoubleOrNull()?.let { com.toutie.fishing.core.Units.lbToKg(it) },
                                panjangIkan = _state.value.fishLength.toDoubleOrNull()?.let { com.toutie.fishing.core.Units.inToCm(it) },
                                umpan = _state.value.bait.ifBlank { null },
                                dilepaskan = _state.value.isReleased,
                                catatan = _state.value.notes,
                                sky = w?.let { com.toutie.fishing.feature.session.skyCategory(it.weatherCode) },
                                tempC = w?.temperature2m,
                                windKmh = w?.windSpeed10m,
                                pressureHpa = w?.pressureMsl,
                            ),
                        fishImage = _state.value.imageBitmaps,
                        lat = _geoPoint.value?.latitude,
                        long = _geoPoint.value?.longitude,
                    )
                if (addLogbook.message == QUOTA_EXCEEDED_MESSAGE) {
                    _state.value = _state.value.copy(isUploading = false, showPaywallSheet = true)
                    return@launch
                }
                addLogbook.data?.let { isUploaded ->
                    if (isUploaded && _state.value.bait.isNotBlank()) {
                        baitManager.addBait(_state.value.bait)
                    }
                    if (isUploaded && _state.value.fishType.isNotBlank()) {
                        speciesManager.addSpecies(_state.value.fishType)
                    }
                    _state.value = _state.value.copy(isUploaded = isUploaded, isUploading = false)
                    _eventFlow.emit(
                        UIEvent.ShowSnackbar(
                            if (isUploaded) "Prise enregistrée"
                            else "Échec de l'enregistrement de la prise"
                        )
                    )
                }
            }
        }
    }

    private fun validateCatchData(): Boolean {
        var isValid = true
        if (_state.value.isIdentifying) {
            return false
        }
        if (_state.value.fishType.isEmpty()) {
            _state.value = _state.value.copy(fishTypeError = "*L'espèce est obligatoire")
            isValid = false
        }
        if (_state.value.fishQuantity.isEmpty()) {
            _state.value = _state.value.copy(fishQuantityError = "*La quantité est obligatoire")
            isValid = false
        }
        if (
            _state.value.fishWeight.isNotEmpty() &&
                _state.value.fishWeight.toDoubleOrNull().let { it == null || it <= 0.0 }
        ) {
            _state.value = _state.value.copy(fishWeightError = "*Entre un poids valide")
            isValid = false
        }
        if (
            _state.value.fishLength.isNotEmpty() &&
                _state.value.fishLength.toDoubleOrNull().let { it == null || it <= 0.0 }
        ) {
            _state.value = _state.value.copy(fishLengthError = "*Entre une longueur valide")
            isValid = false
        }
        return isValid
    }

    private fun setFishImage(imageBitmaps: Bitmap?) {
        _state.value = _state.value.copy(imageBitmaps = imageBitmaps)
    }

    private fun setFishType(fishType: String) {
        _state.value = _state.value.copy(fishType = fishType)
    }

    private fun setFishQuantity(fishQuantity: String) {
        _state.value = _state.value.copy(fishQuantity = fishQuantity)
    }

    private fun setFishWeight(fishWeight: String) {
        _state.value = _state.value.copy(fishWeight = fishWeight)
    }

    private fun setFishLength(fishLength: String) {
        _state.value = _state.value.copy(fishLength = fishLength)
    }

    private fun setBait(bait: String) {
        _state.value = _state.value.copy(bait = bait)
    }

    private fun setIsReleased(isReleased: Boolean) {
        _state.value = _state.value.copy(isReleased = isReleased)
    }

    private fun getBaitSuggestions() {
        baitManager
            .readBaits()
            .onEach { baits -> _state.value = _state.value.copy(baitSuggestions = baits.sorted()) }
            .launchIn(viewModelScope)
    }

    private fun getFishTypeSuggestions() {
        speciesManager
            .readSpecies()
            .onEach { species ->
                _state.value = _state.value.copy(fishTypeSuggestions = species.sorted())
            }
            .launchIn(viewModelScope)
    }

    private fun setCaptureDate(captureDate: String) {
        _state.value = _state.value.copy(captureDate = captureDate)
    }

    private fun setCaptureTime(captureTime: String) {
        _state.value = _state.value.copy(captureTime = captureTime)
    }

    private fun setCaptureLocation(captureLocation: String) {
        _state.value = _state.value.copy(captureLocation = captureLocation)
    }

    private fun setCurrentLocation(isCurrentLocationChecked: Boolean, context: Context) =
        viewModelScope.launch {
            _state.value = _state.value.copy(isCurrentLocation = isCurrentLocationChecked)

            updateLocationServiceStatus()

            if (!isCurrentLocationChecked) {
                _state.value = _state.value.copy(captureLocation = "")
                _geoPoint.value = null
                return@launch
            }

            if (!_isLocationEnabled.value) {
                return@launch
            }

            val currentLocation = async { locationTracker.getCurrentLocation() }
            val (lat, lon) = currentLocation.await()?.latitude to currentLocation.await()?.longitude

            if (lat == null || lon == null) {
                _eventFlow.emit(UIEvent.ShowSnackbar("Impossible d’obtenir la position actuelle"))
                return@launch
            }

            _geoPoint.value = GeoPoint(lat, lon)

            _state.value =
                _state.value.copy(captureLocation = getReadableLocation(lat, lon, context) ?: "")
        }

    private fun setNotes(notes: String) {
        _state.value = _state.value.copy(notes = notes)
    }

    private fun identifyFish() {
        viewModelScope.launch {
            _eventFlow.emit(UIEvent.ShowSnackbar("Identification par photo non disponible"))
        }
    }

    private fun updateLocationServiceStatus() {
        _isLocationEnabled.value = locationHelper.isConnected()
    }

    private fun enableLocationRequest(
        context: Context,
        makeRequest:
            (
                intentSenderRequest: IntentSenderRequest
            ) -> Unit, // Lambda to call when locations are off.
    ) {
        val locationRequest =
            LocationRequest.Builder( // Create a location request object
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY, // Self explanatory
                    10000, // Interval -> shorter the interval more frequent location updates
                )
                .build()

        val builder = LocationSettingsRequest.Builder().addLocationRequest(locationRequest)

        val client: SettingsClient = LocationServices.getSettingsClient(context)
        val task: Task<LocationSettingsResponse> =
            client.checkLocationSettings(builder.build()) // Checksettings with building a request
        task.addOnSuccessListener { locationSettingsResponse ->
            Timber.tag("Localisation")
                .d(
                    "enableLocationRequest: LocationService Already Enabled $locationSettingsResponse"
                )
        }
        task.addOnFailureListener { exception ->
            if (exception is ResolvableApiException) {
                // Location settings are not satisfied, but this can be fixed
                // by showing the user a dialog.
                try {
                    val intentSenderRequest =
                        IntentSenderRequest.Builder(exception.resolution)
                            .build() // Create the request prompt
                    makeRequest(intentSenderRequest) // Make the request from UI
                } catch (sendEx: IntentSender.SendIntentException) {
                    // Ignore the error.
                }
            }
        }
    }

    private fun saveIntroShown() = viewModelScope.launch { saveIntroShown.invoke() }

    private fun readIntroShown() {
        readIntroShown
            .invoke()
            .onEach { isIntroShown -> _state.update { it.copy(showIntroShowCase = !isIntroShown) } }
            .launchIn(viewModelScope)
    }

    sealed class UIEvent {
        data class ShowSnackbar(val message: String) : UIEvent()
    }
}
