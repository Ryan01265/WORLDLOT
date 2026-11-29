package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.economy.EconomyConfig
import com.example.core.geo.GeoMath
import com.example.core.geo.NamedLocation
import com.example.core.geo.OsmPlaceSignal
import com.example.core.geo.ParcelGeometry
import com.example.core.i18n.AppLanguage
import com.example.data.model.CivilizationLevelConfig
import com.example.data.model.GameNotification
import com.example.data.model.GameSetting
import com.example.data.model.GeoZoneConfig
import com.example.data.model.MarketplaceListing
import com.example.data.model.MarketplaceOffer
import com.example.data.model.Parcel
import com.example.data.model.PlayerProfile
import com.example.data.model.UserProfile
import com.example.data.model.Wallet
import com.example.data.model.WalletTransaction
import com.example.data.remote.BackendActionResult
import com.example.data.remote.CloudFunctionsClient
import com.example.data.remote.GeocodingClient
import com.example.data.repository.LocalAppPreferences
import com.example.data.repository.SettingsRepository
import com.example.data.repository.WorldlotRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface StreamState<out T> {
    data object Loading : StreamState<Nothing>
    data class Ready<T>(val value: T) : StreamState<T>
    data class Error(val message: String) : StreamState<Nothing>
}

data class WorldlotUiState(
    val isInitializing: Boolean = true,
    val streamError: String? = null,
    val userProfile: UserProfile? = null,
    val wallet: Wallet? = null,
    val transactions: List<WalletTransaction> = emptyList(),
    val allParcels: List<Parcel> = emptyList(),
    val ownedParcels: List<Parcel> = emptyList(),
    val listings: List<MarketplaceListing> = emptyList(),
    val buyerOffers: List<MarketplaceOffer> = emptyList(),
    val sellerOffers: List<MarketplaceOffer> = emptyList(),
    val notifications: List<GameNotification> = emptyList(),
    val playerDirectory: List<PlayerProfile> = emptyList(),
    val civilizationLevels: List<CivilizationLevelConfig> = EconomyConfig.defaultCivilizationLevels,
    val civilizationConfiguredInDb: Boolean = false,
    val gameSettings: List<GameSetting> = EconomyConfig.defaultGameSettings,
    val geoZones: List<GeoZoneConfig> = EconomyConfig.defaultGeoZones,
    val localPreferences: LocalAppPreferences = LocalAppPreferences(),
    val isServerAdmin: Boolean = false,
    val adminUsers: List<UserProfile> = emptyList(),
    val adminTransactions: List<WalletTransaction> = emptyList(),
    val isActionRunning: Boolean = false,
    val snackbarMessage: String? = null,
    val searchResults: List<NamedLocation> = emptyList(),
    val isSearchingLocation: Boolean = false,
    val resolvedPlaceSignal: OsmPlaceSignal? = null,
    val isResolvingPlace: Boolean = false,
    val targetMapParcelId: String? = null
) {
    val activeLanguage: AppLanguage
        get() = AppLanguage.fromCode(userProfile?.preferredLanguage ?: localPreferences.language.code)

    val balanceW: Double
        get() = wallet?.balanceW ?: 0.0

    val totalHourlyIncomeW: Double
        get() = ownedParcels.sumOf { it.hourlyIncomeW }

    val unreadNotificationsCount: Int
        get() = notifications.count { !it.read }

    val baseReferencePriceW: Double
        get() = gameSettings.firstOrNull { it.key == EconomyConfig.KEY_BASE_PRICE_W }
            ?.value?.toDoubleOrNull() ?: EconomyConfig.BASE_REFERENCE_PRICE_W

    val standardParcelAreaSqM: Double
        get() = gameSettings.firstOrNull { it.key == EconomyConfig.KEY_STANDARD_AREA_SQM }
            ?.value?.toDoubleOrNull() ?: EconomyConfig.DEFAULT_STANDARD_PARCEL_AREA_SQM

    val cloudFunctionsBaseUrl: String
        get() = gameSettings.firstOrNull { it.key == EconomyConfig.KEY_CLOUD_FUNCTIONS_URL }
            ?.value?.takeIf { it.isNotBlank() } ?: EconomyConfig.DEFAULT_CLOUD_FUNCTIONS_BASE_URL

    val shouldShowOnboarding: Boolean
        get() = userProfile != null && !userProfile.onboardingCompleted && !localPreferences.localOnboardingSeen

    val marketTrend: EconomyConfig.MarketEconomicTrend
        get() = EconomyConfig.computeMarketEconomicTrend(
            totalParcelsCount = allParcels.size,
            activeListingsCount = listings.count { it.status == "ACTIVE" }
        )
}

private data class LocalInteractionState(
    val isInitializing: Boolean = true,
    val initError: String? = null,
    val isServerAdmin: Boolean = false,
    val adminUsers: List<UserProfile> = emptyList(),
    val adminTransactions: List<WalletTransaction> = emptyList(),
    val isActionRunning: Boolean = false,
    val snackbarMessage: String? = null,
    val searchResults: List<NamedLocation> = emptyList(),
    val isSearchingLocation: Boolean = false,
    val resolvedPlaceSignal: OsmPlaceSignal? = null,
    val isResolvingPlace: Boolean = false,
    val targetMapParcelId: String? = null
)

class WorldlotViewModel(
    private val repository: WorldlotRepository,
    private val settingsRepository: SettingsRepository,
    private val geocodingClient: GeocodingClient,
    private val cloudFunctionsClient: CloudFunctionsClient,
    private val currentUserId: String
) : ViewModel() {

    private val _localState = MutableStateFlow(LocalInteractionState())
    private var geocodeJob: Job? = null
    private var botLoopJob: Job? = null

    private fun <T> Flow<T>.toStreamState(tag: String): Flow<StreamState<T>> = this
        .map<T, StreamState<T>> { StreamState.Ready(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w("WorldlotVM", "Stream error in $tag", rootError)
            emit(StreamState.Error(rootError.localizedMessage ?: "Firestore error"))
        }

    private val coreFlow = combine(
        repository.observeCurrentUser(currentUserId).toStreamState("user"),
        repository.observeWallet(currentUserId).toStreamState("wallet"),
        repository.observeUserTransactions(currentUserId).toStreamState("transactions"),
        repository.observeAllParcels(currentUserId).toStreamState("parcels"),
        repository.observeAllListings(currentUserId).toStreamState("listings")
    ) { user, wallet, txs, parcels, listings ->
        listOf(user, wallet, txs, parcels, listings)
    }

    private val secondaryFlow = combine(
        repository.observeBuyerOffers(currentUserId).toStreamState("buyerOffers"),
        repository.observeSellerOffers(currentUserId).toStreamState("sellerOffers"),
        repository.observeNotifications(currentUserId).toStreamState("notifications"),
        repository.observePublicPlayerProfiles(currentUserId).toStreamState("profiles"),
        repository.observeCivilizationLevels(currentUserId).toStreamState("levels")
    ) { bo, so, notifs, profiles, levels ->
        listOf(bo, so, notifs, profiles, levels)
    }

    private val configFlow = combine(
        repository.observeGameSettings(currentUserId).toStreamState("settings"),
        repository.observeGeoZones(currentUserId).toStreamState("geoZones"),
        settingsRepository.preferencesFlow
    ) { settings, geo, prefs ->
        Triple(settings, geo, prefs)
    }

    val uiState: StateFlow<WorldlotUiState> = combine(
        coreFlow,
        secondaryFlow,
        configFlow,
        _localState.asStateFlow()
    ) { core, secondary, config, local ->
        val firstError = (core + secondary + listOf(config.first, config.second))
            .filterIsInstance<StreamState.Error>()
            .firstOrNull()

        @Suppress("UNCHECKED_CAST")
        val user = (core[0] as? StreamState.Ready<UserProfile?>)?.value
        @Suppress("UNCHECKED_CAST")
        val wallet = (core[1] as? StreamState.Ready<Wallet?>)?.value
        @Suppress("UNCHECKED_CAST")
        val txs = (core[2] as? StreamState.Ready<List<WalletTransaction>>)?.value.orEmpty()
        @Suppress("UNCHECKED_CAST")
        val parcels = (core[3] as? StreamState.Ready<List<Parcel>>)?.value.orEmpty()
        @Suppress("UNCHECKED_CAST")
        val listings = (core[4] as? StreamState.Ready<List<MarketplaceListing>>)?.value.orEmpty()

        @Suppress("UNCHECKED_CAST")
        val buyerOffers = (secondary[0] as? StreamState.Ready<List<MarketplaceOffer>>)?.value.orEmpty()
        @Suppress("UNCHECKED_CAST")
        val sellerOffers = (secondary[1] as? StreamState.Ready<List<MarketplaceOffer>>)?.value.orEmpty()
        @Suppress("UNCHECKED_CAST")
        val notifications = (secondary[2] as? StreamState.Ready<List<GameNotification>>)?.value.orEmpty()
        @Suppress("UNCHECKED_CAST")
        val profiles = (secondary[3] as? StreamState.Ready<List<PlayerProfile>>)?.value.orEmpty()
        @Suppress("UNCHECKED_CAST")
        val dbLevels = (secondary[4] as? StreamState.Ready<List<CivilizationLevelConfig>>)?.value.orEmpty()

        val dbSettings = (config.first as? StreamState.Ready<List<GameSetting>>)?.value.orEmpty()
        val dbGeoZones = (config.second as? StreamState.Ready<List<GeoZoneConfig>>)?.value.orEmpty()

        WorldlotUiState(
            isInitializing = local.isInitializing && user == null && firstError == null && local.initError == null,
            streamError = local.initError ?: firstError?.message,
            userProfile = user,
            wallet = wallet,
            transactions = txs,
            allParcels = parcels,
            ownedParcels = parcels.filter { it.ownerId == currentUserId },
            listings = listings,
            buyerOffers = buyerOffers,
            sellerOffers = sellerOffers,
            notifications = notifications,
            playerDirectory = profiles,
            civilizationLevels = if (dbLevels.size == 20) dbLevels else EconomyConfig.defaultCivilizationLevels,
            civilizationConfiguredInDb = dbLevels.size == 20,
            gameSettings = if (dbSettings.isNotEmpty()) dbSettings else EconomyConfig.defaultGameSettings,
            geoZones = if (dbGeoZones.isNotEmpty()) dbGeoZones else EconomyConfig.defaultGeoZones,
            localPreferences = config.third,
            isServerAdmin = local.isServerAdmin,
            adminUsers = local.adminUsers,
            adminTransactions = local.adminTransactions,
            isActionRunning = local.isActionRunning,
            snackbarMessage = local.snackbarMessage,
            searchResults = local.searchResults,
            isSearchingLocation = local.isSearchingLocation,
            resolvedPlaceSignal = local.resolvedPlaceSignal,
            isResolvingPlace = local.isResolvingPlace,
            targetMapParcelId = local.targetMapParcelId
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = WorldlotUiState()
    )

    init {
        retryInitialization()
    }

    fun retryInitialization() {
        viewModelScope.launch {
            _localState.update { it.copy(isInitializing = true, initError = null) }
            val initResult = repository.ensurePlayerInitialized(AppLanguage.DEFAULT.code)
            if (initResult.isFailure) {
                val msg = initResult.exceptionOrNull()?.localizedMessage ?: "Account initialization failed"
                _localState.update { it.copy(isInitializing = false, initError = msg) }
                return@launch
            }
            val isAdmin = repository.checkIsServerAdmin(currentUserId)
            _localState.update { it.copy(isInitializing = false, initError = null, isServerAdmin = isAdmin) }
            if (isAdmin) {
                val seedRes = repository.adminEnsureSeededIfMissing()
                if (seedRes.isFailure) {
                    val errMsg = seedRes.exceptionOrNull()?.localizedMessage ?: "Bot seeding error"
                    Log.w("WorldlotVM", "Admin seed failed: $errMsg")
                    _localState.update { it.copy(snackbarMessage = errMsg) }
                }
                loadAdminData()
                startBotSimulationLoop()
            } else {
                val starterRes = repository.ensureStarterBotsSeededIfMissing(isAdmin = false)
                if (starterRes.isFailure) {
                    val errMsg = starterRes.exceptionOrNull()?.localizedMessage ?: "Bot seeding error"
                    Log.w("WorldlotVM", "Starter bot seed failed: $errMsg")
                }
            }
        }
    }

    fun refreshMarketplaceAndBots() {
        val isAdmin = uiState.value.isServerAdmin
        val lang = uiState.value.activeLanguage
        viewModelScope.launch {
            _localState.update { it.copy(isActionRunning = true) }
            val res = if (isAdmin) {
                repository.adminEnsureSeededIfMissing().map { 1 }
                    .let { ensureRes ->
                        if (ensureRes.isSuccess) {
                            repository.adminRunBotTurn(lang)
                        } else {
                            ensureRes
                        }
                    }
            } else {
                repository.ensureStarterBotsSeededIfMissing(isAdmin = false)
            }
            if (isAdmin && res.isSuccess) {
                loadAdminData()
            }
            _localState.update {
                it.copy(
                    isActionRunning = false,
                    snackbarMessage = if (res.isSuccess) "MARKET_REFRESHED" else (res.exceptionOrNull()?.localizedMessage ?: "Error")
                )
            }
        }
    }

    private fun startBotSimulationLoop() {
        botLoopJob?.cancel()
        botLoopJob = viewModelScope.launch {
            while (isActive) {
                delay(300_000L)
                val res = repository.adminRunBotTurn(uiState.value.activeLanguage)
                if (res.isSuccess) {
                    loadAdminData()
                }
            }
        }
    }

    fun onAppForegrounded() {
        viewModelScope.launch {
            val isAdmin = uiState.value.isServerAdmin
            val lang = uiState.value.activeLanguage
            if (isAdmin) {
                repository.adminEnsureSeededIfMissing()
                repository.adminAddNewDailyBotIfDue(lang)
                repository.adminPruneExcessBotsIfDue()
                repository.adminRunBotTurn(lang)
                loadAdminData()
            }
        }
    }

    fun adminHardResetAllData() {
        viewModelScope.launch {
            _localState.update { it.copy(isActionRunning = true) }
            val res = repository.adminHardResetAllData()
            _localState.update {
                it.copy(
                    isActionRunning = false,
                    snackbarMessage = if (res.isSuccess) "HARD_RESET_SUCCESS" else (res.exceptionOrNull()?.localizedMessage ?: "Hard reset error")
                )
            }
            if (res.isSuccess) {
                retryInitialization()
            }
        }
    }

    fun dismissSnackbar() {
        _localState.update { it.copy(snackbarMessage = null) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            settingsRepository.setLanguage(language)
            repository.setPreferredLanguage(language.code)
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            settingsRepository.setLocalOnboardingSeen(true)
            repository.markOnboardingCompleted(true)
        }
    }

    fun replayOnboarding() {
        viewModelScope.launch {
            settingsRepository.setLocalOnboardingSeen(false)
            repository.markOnboardingCompleted(false)
        }
    }

    fun searchLocations(query: String) {
        viewModelScope.launch {
            _localState.update { it.copy(isSearchingLocation = true) }
            val results = geocodingClient.searchLocation(query)
            _localState.update { it.copy(isSearchingLocation = false, searchResults = results) }
        }
    }

    fun clearSearchResults() {
        _localState.update { it.copy(searchResults = emptyList()) }
    }

    fun resolveGeoContext(lat: Double, lng: Double) {
        geocodeJob?.cancel()
        geocodeJob = viewModelScope.launch {
            _localState.update { it.copy(isResolvingPlace = true, resolvedPlaceSignal = null) }
            val signal = geocodingClient.reverseGeocode(lat, lng)
            _localState.update { it.copy(isResolvingPlace = false, resolvedPlaceSignal = signal) }
        }
    }

    fun setKnownPlaceSignal(signal: OsmPlaceSignal?) {
        geocodeJob?.cancel()
        _localState.update { it.copy(isResolvingPlace = false, resolvedPlaceSignal = signal) }
    }

    fun focusParcelOnMap(parcelId: String) {
        _localState.update { it.copy(targetMapParcelId = parcelId) }
    }

    fun clearMapFocus() {
        _localState.update { it.copy(targetMapParcelId = null) }
    }

    fun purchaseParcel(
        geometry: ParcelGeometry,
        locationName: String,
        geoMultiplier: Double = 1.0
    ) {
        val current = uiState.value
        val overlap = current.allParcels.any { GeoMath.overlaps(geometry, it.toGeometry()) }
        if (overlap) {
            _localState.update { it.copy(snackbarMessage = "OVERLAP") }
            return
        }
        val level1IncomeW = current.civilizationLevels.firstOrNull { it.level == 1L }?.hourlyIncomeW ?: 1.0
        viewModelScope.launch {
            _localState.update { it.copy(isActionRunning = true) }
            val res = cloudFunctionsClient.purchaseParcel(
                baseUrl = current.cloudFunctionsBaseUrl,
                northLat = geometry.northLat,
                southLat = geometry.southLat,
                eastLng = geometry.eastLng,
                westLng = geometry.westLng,
                locationName = locationName,
                geoMultiplier = geoMultiplier
            )
            if (res is BackendActionResult.FunctionsNotDeployed) {
                val directRes = repository.purchaseParcelDirect(
                    geometry = geometry,
                    locationName = locationName,
                    basePriceW = current.baseReferencePriceW,
                    standardAreaSqM = current.standardParcelAreaSqM,
                    geoMultiplier = geoMultiplier,
                    level1IncomeW = level1IncomeW,
                    language = current.activeLanguage,
                    placeSignal = current.resolvedPlaceSignal,
                    geoZones = current.geoZones
                )
                handleDirectResult(directRes, "PARCEL_PURCHASED")
            } else {
                handleBackendResult(res, "PARCEL_PURCHASED")
            }
        }
    }

    fun upgradeParcel(parcelId: String) {
        val current = uiState.value
        viewModelScope.launch {
            _localState.update { it.copy(isActionRunning = true) }
            val res = cloudFunctionsClient.upgradeParcel(current.cloudFunctionsBaseUrl, parcelId)
            if (res is BackendActionResult.FunctionsNotDeployed) {
                val directRes = repository.upgradeParcelDirect(
                    parcelId = parcelId,
                    levels = current.civilizationLevels,
                    language = current.activeLanguage,
                    geoZones = current.geoZones,
                    standardAreaSqM = current.standardParcelAreaSqM
                )
                handleDirectResult(directRes, "PARCEL_UPGRADED")
            } else {
                handleBackendResult(res, "PARCEL_UPGRADED")
            }
        }
    }

    fun claimPassiveIncome() {
        val current = uiState.value
        viewModelScope.launch {
            _localState.update { it.copy(isActionRunning = true) }
            val res = cloudFunctionsClient.claimPassiveIncome(current.cloudFunctionsBaseUrl)
            if (res is BackendActionResult.FunctionsNotDeployed) {
                val directRes = repository.claimPassiveIncomeDirect(current.activeLanguage)
                handleDirectResult(directRes, "INCOME_CLAIMED")
            } else {
                handleBackendResult(res, "INCOME_CLAIMED")
            }
        }
    }

    fun createListing(parcelId: String, askingPriceW: Double) {
        val current = uiState.value
        viewModelScope.launch {
            _localState.update { it.copy(isActionRunning = true) }
            val res = cloudFunctionsClient.createListing(current.cloudFunctionsBaseUrl, parcelId, askingPriceW)
            if (res is BackendActionResult.FunctionsNotDeployed) {
                val directRes = repository.createListingDirect(parcelId, askingPriceW)
                handleDirectResult(directRes, "LISTING_CREATED")
            } else {
                handleBackendResult(res, "LISTING_CREATED")
            }
        }
    }

    fun cancelListing(listingId: String) {
        val current = uiState.value
        viewModelScope.launch {
            _localState.update { it.copy(isActionRunning = true) }
            val res = cloudFunctionsClient.cancelListing(current.cloudFunctionsBaseUrl, listingId)
            if (res is BackendActionResult.FunctionsNotDeployed) {
                val directRes = repository.cancelListingDirect(listingId)
                handleDirectResult(directRes, "LISTING_CANCELLED")
            } else {
                handleBackendResult(res, "LISTING_CANCELLED")
            }
        }
    }

    fun buyListedParcelNow(listingId: String) {
        val current = uiState.value
        viewModelScope.launch {
            _localState.update { it.copy(isActionRunning = true) }
            val directRes = repository.buyListedParcelDirect(listingId, current.activeLanguage)
            handleDirectResult(directRes, "LISTING_BOUGHT")
        }
    }

    fun submitOffer(listingId: String, offeredPriceW: Double) {
        val current = uiState.value
        viewModelScope.launch {
            _localState.update { it.copy(isActionRunning = true) }
            val res = cloudFunctionsClient.submitOffer(current.cloudFunctionsBaseUrl, listingId, offeredPriceW)
            if (res is BackendActionResult.FunctionsNotDeployed) {
                val directRes = repository.submitOfferDirect(listingId, offeredPriceW, current.activeLanguage)
                handleDirectResult(directRes, "OFFER_SUBMITTED")
            } else {
                handleBackendResult(res, "OFFER_SUBMITTED")
            }
        }
    }

    fun respondToOffer(offerId: String, action: String, counterPriceW: Double? = null) {
        val current = uiState.value
        viewModelScope.launch {
            _localState.update { it.copy(isActionRunning = true) }
            val res = cloudFunctionsClient.respondToOffer(current.cloudFunctionsBaseUrl, offerId, action, counterPriceW)
            if (res is BackendActionResult.FunctionsNotDeployed) {
                val directRes = repository.respondToOfferDirect(
                    offerId = offerId,
                    action = action,
                    counterPriceW = counterPriceW,
                    language = current.activeLanguage
                )
                handleDirectResult(directRes, "OFFER_UPDATED")
            } else {
                handleBackendResult(res, "OFFER_UPDATED")
            }
        }
    }

    private fun <T> handleBackendResult(result: BackendActionResult<T>, successCode: String) {
        when (result) {
            is BackendActionResult.Success -> {
                _localState.update { it.copy(isActionRunning = false, snackbarMessage = successCode) }
            }
            BackendActionResult.FunctionsNotDeployed -> {
                _localState.update { it.copy(isActionRunning = false) }
            }
            is BackendActionResult.Failure -> {
                _localState.update { it.copy(isActionRunning = false, snackbarMessage = result.message) }
            }
        }
    }

    private fun <T> handleDirectResult(result: Result<T>, successCode: String) {
        if (result.isSuccess) {
            _localState.update { it.copy(isActionRunning = false, snackbarMessage = successCode) }
        } else {
            val msg = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() } ?: "Error"
            _localState.update { it.copy(isActionRunning = false, snackbarMessage = msg) }
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notificationId)
        }
    }

    fun updateUsername(username: String, onDone: (Boolean) -> Unit) {
        val langCode = uiState.value.activeLanguage.code
        viewModelScope.launch {
            val res = repository.updateUserProfile(username, langCode)
            onDone(res.isSuccess)
            if (res.isFailure) {
                _localState.update { it.copy(snackbarMessage = res.exceptionOrNull()?.localizedMessage ?: "Error") }
            }
        }
    }

    fun loadAdminData() {
        viewModelScope.launch {
            val usersRes = repository.adminObserveAllUsers()
            val txRes = repository.adminObserveAllTransactions()
            _localState.update {
                it.copy(
                    adminUsers = usersRes.getOrDefault(emptyList()),
                    adminTransactions = txRes.getOrDefault(emptyList())
                )
            }
        }
    }

    fun adminSeedDefaultConfig() {
        viewModelScope.launch {
            _localState.update { it.copy(isActionRunning = true) }
            val res = repository.adminSeedDefaultConfig()
            _localState.update {
                it.copy(
                    isActionRunning = false,
                    snackbarMessage = if (res.isSuccess) "ADMIN_SEEDED" else (res.exceptionOrNull()?.localizedMessage ?: "Error")
                )
            }
        }
    }

    fun adminUpdateSetting(key: String, value: String, description: String) {
        viewModelScope.launch {
            val res = repository.adminUpdateSetting(key, value, description)
            _localState.update {
                it.copy(
                    snackbarMessage = if (res.isSuccess) "SETTING_SAVED" else (res.exceptionOrNull()?.localizedMessage ?: "Error")
                )
            }
        }
    }

    fun adminUpdateCivilizationLevel(config: CivilizationLevelConfig) {
        viewModelScope.launch {
            val res = repository.adminUpdateCivilizationLevel(config)
            _localState.update {
                it.copy(
                    snackbarMessage = if (res.isSuccess) "LEVEL_SAVED" else (res.exceptionOrNull()?.localizedMessage ?: "Error")
                )
            }
        }
    }

    fun adminAdjustUserWallet(targetUid: String, deltaW: Double, reason: String) {
        val lang = uiState.value.activeLanguage
        viewModelScope.launch {
            _localState.update { it.copy(isActionRunning = true) }
            val res = repository.adminAdjustUserWallet(targetUid, deltaW, reason, lang)
            _localState.update {
                it.copy(
                    isActionRunning = false,
                    snackbarMessage = if (res.isSuccess) "WALLET_ADJUSTED" else (res.exceptionOrNull()?.localizedMessage ?: "Error")
                )
            }
            if (res.isSuccess) loadAdminData()
        }
    }

    fun adminUpdateGeoZone(zone: GeoZoneConfig) {
        viewModelScope.launch {
            _localState.update { it.copy(isActionRunning = true) }
            val res = repository.adminUpdateGeoZone(zone)
            _localState.update {
                it.copy(
                    isActionRunning = false,
                    snackbarMessage = if (res.isSuccess) "GEO_ZONE_SAVED" else (res.exceptionOrNull()?.localizedMessage ?: "Error")
                )
            }
        }
    }

    fun adminSeedBots() {
        viewModelScope.launch {
            _localState.update { it.copy(isActionRunning = true) }
            val res = repository.adminSeedBotsIfMissing()
            _localState.update {
                it.copy(
                    isActionRunning = false,
                    snackbarMessage = if (res.isSuccess) "BOTS_SEEDED" else (res.exceptionOrNull()?.localizedMessage ?: "Error")
                )
            }
            if (res.isSuccess) loadAdminData()
        }
    }

    fun adminRunBotTurn() {
        val lang = uiState.value.activeLanguage
        viewModelScope.launch {
            _localState.update { it.copy(isActionRunning = true) }
            val res = repository.adminRunBotTurn(lang)
            _localState.update {
                it.copy(
                    isActionRunning = false,
                    snackbarMessage = if (res.isSuccess) "BOT_TURN_DONE" else (res.exceptionOrNull()?.localizedMessage ?: "Error")
                )
            }
            if (res.isSuccess) loadAdminData()
        }
    }
}
