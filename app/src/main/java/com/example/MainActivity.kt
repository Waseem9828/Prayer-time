package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.NamazDashboardScreen
import com.example.ui.theme.NamazTheme
import com.example.viewmodel.NamazViewModel
import com.example.wallpaper.NamazLiveWallpaperService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: NamazViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val context = LocalContext.current

            // Hide phone's own status bar clock/timer when immersive mode is enabled (ON by default)
            LaunchedEffect(uiState.preferences.hideSystemClock) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (uiState.preferences.hideSystemClock) {
                    controller.hide(WindowInsetsCompat.Type.statusBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.statusBars())
                }
            }

            // Optional keep-screen-awake for dedicated desk/mosque clock display
            LaunchedEffect(uiState.preferences.keepScreenOn) {
                if (uiState.preferences.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            val locationLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { permissions ->
                val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                viewModel.onLocationPermissionResult(granted)
            }

            val notificationLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                viewModel.toggleMasterAlerts(granted)
            }

            fun requestOrFetchLocation() {
                val hasFine = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                val hasCoarse = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                if (hasFine || hasCoarse) {
                    viewModel.refreshGpsLocation()
                } else {
                    locationLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            }

            LaunchedEffect(Unit) {
                if (uiState.preferences.location == null) {
                    requestOrFetchLocation()
                } else if (!uiState.preferences.location!!.isManual) {
                    val hasFine = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    val hasCoarse = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasFine || hasCoarse) {
                        viewModel.refreshGpsLocation()
                    }
                }
            }

            NamazTheme(darkTheme = uiState.preferences.darkMode) {
                NamazDashboardScreen(
                    uiState = uiState,
                    onRequestLocationPermission = { requestOrFetchLocation() },
                    onRefreshGps = { viewModel.refreshGpsLocation() },
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onSelectCity = viewModel::selectManualCity,
                    onSaveMasjidName = viewModel::saveMasjidName,
                    onSelectMethod = viewModel::saveMethod,
                    onSelectAsrSchool = viewModel::saveAsrSchool,
                    onSaveJamaat = viewModel::saveJamaatTimes,
                    onSaveAdjustments = viewModel::saveAdjustments,
                    onToggleMasterAlerts = { enable ->
                        if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val hasNotif = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasNotif) {
                                viewModel.toggleMasterAlerts(true)
                            } else {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        } else {
                            viewModel.toggleMasterAlerts(enable)
                        }
                    },
                    onTogglePrayerAlert = viewModel::togglePrayerAlert,
                    onSaveAlerts = viewModel::saveAlerts,
                    onSaveDnd = viewModel::saveDnd,
                    onToggleRamadanBanner = viewModel::saveShowRamadanBanner,
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val hasNotif = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasNotif) {
                                viewModel.toggleMasterAlerts(true)
                            } else {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        } else {
                            viewModel.toggleMasterAlerts(true)
                        }
                    },
                    onToggle24Hour = viewModel::save24HourFormat,
                    onToggleDarkMode = viewModel::saveDarkMode,
                    onToggleHideSystemClock = viewModel::saveHideSystemClock,
                    onToggleKeepScreenOn = viewModel::saveKeepScreenOn,
                    onSaveWallpaperTopOffset = viewModel::saveWallpaperTopOffsetDp,
                    onSetLiveWallpaper = {
                        NamazLiveWallpaperService.launchLiveWallpaperPicker(context)
                    },
                    onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                    onDismissUpdate = viewModel::dismissUpdateDialog,
                    onClearMessage = viewModel::clearStatusMessage
                )
            }
        }
    }
}
