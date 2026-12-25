package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppUpdateChecker
import com.example.data.AppUpdateInfo
import com.example.data.LocationProvider
import com.example.data.PrayerCalculator
import com.example.data.PrayerRepository
import com.example.data.PreferencesRepository
import com.example.data.UpdateCheckResult
import com.example.model.ActivePrayerInfo
import com.example.model.AlertSettings
import com.example.model.AsrSchool
import com.example.model.CalculationMethod
import com.example.model.CitySearchResult
import com.example.model.DndSettings
import com.example.model.JamaatTimes
import com.example.model.LocationInfo
import com.example.model.LocationStatus
import com.example.model.MinuteAdjustments
import com.example.model.PrayerId
import com.example.model.PrayerTimetable
import com.example.model.UserPreferences
import com.example.notifications.AzanScheduler
import com.example.widget.NamazHomeWidgetProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

data class NamazUiState(
    val now: Calendar = Calendar.getInstance(),
    val preferences: UserPreferences = UserPreferences(),
    val timetable: PrayerTimetable? = null,
    val activeInfo: ActivePrayerInfo? = null,
    val locationStatus: LocationStatus = LocationStatus.IDLE,
    val isSyncingApi: Boolean = false,
    val statusMessage: String? = null,
    val searchQuery: String = "",
    val searchResults: List<CitySearchResult> = emptyList(),
    val isSearching: Boolean = false,
    val availableUpdate: AppUpdateInfo? = null,
    val isCheckingUpdate: Boolean = false
)

class NamazViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = PreferencesRepository(application)
    private val locationProvider = LocationProvider(application)
    private val prayerRepo = PrayerRepository()

    private val _uiState = MutableStateFlow(NamazUiState())
    val uiState: StateFlow<NamazUiState> = _uiState.asStateFlow()

    private var lastCalculatedDayKey: String = ""
    private var apiSyncJob: Job? = null
    private var searchJob: Job? = null

    init {
        startClockTicker()
        observePreferences()
        checkForUpdates(manual = false)
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                val now = Calendar.getInstance()
                val dayKey = "${now.get(Calendar.YEAR)}-${now.get(Calendar.DAY_OF_YEAR)}"
                val current = _uiState.value
                val dayChanged = lastCalculatedDayKey.isNotEmpty() && lastCalculatedDayKey != dayKey
                val table = if (dayChanged && current.preferences.location != null) {
                    lastCalculatedDayKey = dayKey
                    val loc = current.preferences.location
                    val local = prayerRepo.computeLocal(
                        loc,
                        now,
                        current.preferences.method,
                        current.preferences.adjustments
                    )
                    syncFromApi(loc, now, current.preferences.method, current.preferences.adjustments)
                    local
                } else {
                    current.timetable
                }
                val active = table?.let {
                    PrayerCalculator.resolveActivePrayer(
                        it,
                        now,
                        current.preferences.primaryAsrSchool == AsrSchool.HANAFI
                    )
                }
                _uiState.update { state ->
                    state.copy(
                        now = now,
                        timetable = table,
                        activeInfo = active
                    )
                }
                delay(1000L - (System.currentTimeMillis() % 1000L).coerceAtMost(950L))
            }
        }
    }

    private fun observePreferences() {
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                val now = Calendar.getInstance()
                val loc = prefs.location
                val prevPrefs = _uiState.value.preferences
                val needRecalc = loc != null && (
                    loc != prevPrefs.location ||
                        prefs.method != prevPrefs.method ||
                        prefs.adjustments != prevPrefs.adjustments ||
                        _uiState.value.timetable == null
                    )

                val timetable = if (loc != null && needRecalc) {
                    lastCalculatedDayKey = "${now.get(Calendar.YEAR)}-${now.get(Calendar.DAY_OF_YEAR)}"
                    prayerRepo.computeLocal(loc, now, prefs.method, prefs.adjustments)
                } else {
                    _uiState.value.timetable
                }

                val active = timetable?.let {
                    PrayerCalculator.resolveActivePrayer(
                        it,
                        now,
                        prefs.primaryAsrSchool == AsrSchool.HANAFI
                    )
                }

                _uiState.update { state ->
                    state.copy(
                        preferences = prefs,
                        timetable = timetable,
                        activeInfo = active,
                        locationStatus = if (loc != null && state.locationStatus == LocationStatus.IDLE) {
                            LocationStatus.READY
                        } else {
                            state.locationStatus
                        }
                    )
                }

                if (loc != null && needRecalc) {
                    syncFromApi(loc, now, prefs.method, prefs.adjustments)
                }
                if (loc != null && timetable != null) {
                    AzanScheduler.scheduleDailyAlerts(
                        getApplication(),
                        timetable,
                        prefs.alerts,
                        prefs.dnd,
                        prefs.primaryAsrSchool == AsrSchool.HANAFI,
                        loc.displayName
                    )
                    NamazHomeWidgetProvider.updateAllWidgets(getApplication())
                }
            }
        }
    }

    private fun syncFromApi(
        location: LocationInfo,
        calendar: Calendar,
        method: CalculationMethod,
        adjustments: MinuteAdjustments
    ) {
        apiSyncJob?.cancel()
        apiSyncJob = viewModelScope.launch {
            _uiState.update { it.copy(isSyncingApi = true) }
            val remote = prayerRepo.fetchFromApi(location, calendar, method, adjustments)
            _uiState.update { state ->
                if (remote != null && state.preferences.location == location) {
                    val active = PrayerCalculator.resolveActivePrayer(
                        remote,
                        state.now,
                        state.preferences.primaryAsrSchool == AsrSchool.HANAFI
                    )
                    AzanScheduler.scheduleDailyAlerts(
                        getApplication(),
                        remote,
                        state.preferences.alerts,
                        state.preferences.dnd,
                        state.preferences.primaryAsrSchool == AsrSchool.HANAFI,
                        location.displayName
                    )
                    NamazHomeWidgetProvider.updateAllWidgets(getApplication())
                    state.copy(
                        timetable = remote,
                        activeInfo = active,
                        isSyncingApi = false
                    )
                } else {
                    state.copy(isSyncingApi = false)
                }
            }
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        if (granted) {
            refreshGpsLocation()
        } else {
            _uiState.update { state ->
                state.copy(
                    locationStatus = if (state.preferences.location != null) {
                        LocationStatus.READY
                    } else {
                        LocationStatus.PERMISSION_REQUIRED
                    },
                    statusMessage = "Location permission denied. Tap location to search city."
                )
            }
        }
    }

    fun refreshGpsLocation() {
        viewModelScope.launch {
            _uiState.update { it.copy(locationStatus = LocationStatus.DETECTING, statusMessage = null) }
            val info = locationProvider.fetchCurrentLocation()
            if (info != null) {
                prefsRepo.saveLocation(info)
                _uiState.update {
                    it.copy(
                        locationStatus = LocationStatus.READY,
                        statusMessage = "Updated to ${info.displayName}"
                    )
                }
            } else {
                _uiState.update { state ->
                    state.copy(
                        locationStatus = if (state.preferences.location != null) {
                            LocationStatus.READY
                        } else {
                            LocationStatus.ERROR
                        },
                        statusMessage = "Could not fetch GPS. Enable location or search your city."
                    )
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true) }
            delay(350L)
            val results = locationProvider.searchCities(query)
            _uiState.update { it.copy(searchResults = results, isSearching = false) }
        }
    }

    fun selectManualCity(city: CitySearchResult) {
        viewModelScope.launch {
            val info = LocationInfo(
                latitude = city.latitude,
                longitude = city.longitude,
                displayName = city.shortName,
                isManual = true
            )
            prefsRepo.saveLocation(info)
            _uiState.update {
                it.copy(
                    locationStatus = LocationStatus.READY,
                    searchQuery = "",
                    searchResults = emptyList(),
                    statusMessage = "Location set to ${city.shortName}"
                )
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun saveMasjidName(name: String) {
        viewModelScope.launch { prefsRepo.saveMasjidName(name) }
    }

    fun saveMethod(method: CalculationMethod) {
        viewModelScope.launch { prefsRepo.saveMethod(method) }
    }

    fun saveAsrSchool(school: AsrSchool) {
        viewModelScope.launch { prefsRepo.saveAsrSchool(school) }
    }

    fun save24HourFormat(use24Hour: Boolean) {
        viewModelScope.launch { prefsRepo.save24HourFormat(use24Hour) }
    }

    fun saveDarkMode(darkMode: Boolean) {
        viewModelScope.launch { prefsRepo.saveDarkMode(darkMode) }
    }

    fun saveHideSystemClock(hide: Boolean) {
        viewModelScope.launch { prefsRepo.saveHideSystemClock(hide) }
    }

    fun saveKeepScreenOn(keepOn: Boolean) {
        viewModelScope.launch { prefsRepo.saveKeepScreenOn(keepOn) }
    }

    fun saveWallpaperTopOffsetDp(dpValue: Int) {
        viewModelScope.launch { prefsRepo.saveWallpaperTopOffsetDp(dpValue) }
    }

    fun saveJamaatTimes(jamaat: JamaatTimes) {
        viewModelScope.launch { prefsRepo.saveJamaatTimes(jamaat) }
    }

    fun saveAdjustments(adjustments: MinuteAdjustments) {
        viewModelScope.launch { prefsRepo.saveAdjustments(adjustments) }
    }

    fun toggleMasterAlerts(enabled: Boolean) {
        val current = _uiState.value.preferences.alerts
        saveAlerts(current.copy(enabled = enabled))
    }

    fun togglePrayerAlert(prayer: PrayerId, enabled: Boolean) {
        val a = _uiState.value.preferences.alerts
        val updated = when (prayer) {
            PrayerId.FAJR -> a.copy(fajr = enabled)
            PrayerId.ZOHAR -> a.copy(zohar = enabled)
            PrayerId.ASR -> a.copy(asr = enabled)
            PrayerId.MAGHRIB -> a.copy(maghrib = enabled)
            PrayerId.ISHA -> a.copy(isha = enabled)
            PrayerId.JUMA -> a.copy(juma = enabled)
        }
        saveAlerts(updated)
    }

    fun saveAlerts(alerts: AlertSettings) {
        viewModelScope.launch { prefsRepo.saveAlerts(alerts) }
    }

    fun saveDnd(dnd: DndSettings) {
        viewModelScope.launch { prefsRepo.saveDnd(dnd) }
    }

    fun saveShowRamadanBanner(show: Boolean) {
        viewModelScope.launch { prefsRepo.saveShowRamadanBanner(show) }
    }

    fun checkForUpdates(manual: Boolean) {
        if (_uiState.value.isCheckingUpdate) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdate = true) }
            when (val res = AppUpdateChecker.checkLatestRelease()) {
                is UpdateCheckResult.Available -> {
                    _uiState.update {
                        it.copy(isCheckingUpdate = false, availableUpdate = res.info)
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            statusMessage = if (manual) "You're on the latest version (v${res.currentVersion})" else it.statusMessage
                        )
                    }
                }
                is UpdateCheckResult.Failed -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            statusMessage = if (manual) res.message else it.statusMessage
                        )
                    }
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(availableUpdate = null) }
    }
}
