package com.voyagersquare.sx77

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.OrientationEventListener
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.voyagersquare.sx77.camera.AnalogStops
import com.voyagersquare.sx77.camera.Camera2Controller
import com.voyagersquare.sx77.camera.ExposureMode
import com.voyagersquare.sx77.film.PolaroidFilmCatalog
import com.voyagersquare.sx77.film.PolaroidFilmProfile
import com.voyagersquare.sx77.film.PolaroidTzArtistic
import com.voyagersquare.sx77.gl.PreviewRenderer
import com.voyagersquare.sx77.gl.StillPolaroidProcessor
import com.voyagersquare.sx77.ui.CameraPermissionScreen
import com.voyagersquare.sx77.ui.CameraScreen
import com.voyagersquare.sx77.ui.CameraUiState
import com.voyagersquare.sx77.ui.theme.SX77Theme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    companion object {
        private const val PREFS_NAME = "sx77_prefs"
        private const val KEY_ACTIVE_FILM_ID = "active_film_id"
    }

    private var hasCameraPermission by mutableStateOf(false)
    private var permissionPermanentlyDenied by mutableStateOf(false)

    private var uiState by mutableStateOf(
        CameraUiState(
            filmProfile = PolaroidTzArtistic.Profile,
            availableFilms = PolaroidFilmCatalog.all
        )
    )

    private var cameraController: Camera2Controller? = null
    private var previewRenderer: PreviewRenderer? = null
    private var activeSurfaceTexture: SurfaceTexture? = null
    private lateinit var stillProcessor: StillPolaroidProcessor

    private var lastSavedUri: Uri? = null
    private var deviceOrientationDegrees: Int = 0
    private var orientationListener: OrientationEventListener? = null
    private var statusClearJob: Job? = null

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            permissionPermanentlyDenied = false
            activeSurfaceTexture?.let { startCamera(it) }
        } else {
            permissionPermanentlyDenied =
                !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val initialFilm = PolaroidFilmCatalog.byId(prefs.getString(KEY_ACTIVE_FILM_ID, null))
        uiState = uiState.copy(
            filmProfile = initialFilm,
            availableFilms = PolaroidFilmCatalog.all
        )

        stillProcessor = StillPolaroidProcessor(applicationContext)
        hasCameraPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        setupOrientationListener()
        initCameraController()

        setContent {
            SX77Theme {
                if (hasCameraPermission) {
                    CameraScreen(
                        uiState = uiState,
                        onSurfaceTextureReady = { st ->
                            activeSurfaceTexture = st
                            if (hasCameraPermission) startCamera(st)
                        },
                        onRendererCreated = { renderer -> previewRenderer = renderer },
                        onSelectFilm = ::handleSelectFilm,
                        onGlobalZoomChange = ::handleGlobalZoomChange,
                        onExposureModeChange = ::handleExposureModeChange,
                        onEvChange = ::handleEvChange,
                        onManualShutterChange = ::handleManualShutterChange,
                        onToggleAeLock = ::handleToggleAeLock,
                        onRemeterManual = ::handleRemeterManual,
                        onToggleGrid = { uiState = uiState.copy(showGrid = !uiState.showGrid) },
                        onTapFocus = { nx, ny -> cameraController?.triggerFocusOnly(nx, ny) },
                        onShutterClick = ::triggerShutterCapture,
                        onOpenGallery = ::openLastPhotoInGallery
                    )
                } else {
                    CameraPermissionScreen(
                        permanentlyDenied = permissionPermanentlyDenied,
                        onRequestPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                        onOpenSettings = {
                            startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", packageName, null)
                                )
                            )
                        }
                    )
                }
            }
        }

        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onResume() {
        super.onResume()
        orientationListener?.enable()
        hasCameraPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCameraPermission) {
            activeSurfaceTexture?.let { startCamera(it) }
        }
    }

    override fun onPause() {
        orientationListener?.disable()
        cameraController?.stop()
        super.onPause()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (hasCameraPermission &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)
        ) {
            triggerShutterCapture()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun setupOrientationListener() {
        orientationListener = object : OrientationEventListener(this) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                deviceOrientationDegrees = when (orientation) {
                    in 45..134 -> 90
                    in 135..224 -> 180
                    in 225..314 -> 270
                    else -> 0
                }
            }
        }
    }

    private fun initCameraController() {
        cameraController = Camera2Controller(
            context = applicationContext,
            onCapabilitiesReady = { caps, rawSupported ->
                runOnUiThread {
                    val defaultShutter = AnalogStops.nearestShutterStop(
                        uiState.manualShutterNs,
                        caps.supportedShutterStopsNs()
                    )
                    uiState = uiState.copy(
                        capabilities = caps,
                        rawSupported = rawSupported,
                        manualShutterNs = defaultShutter
                    )
                }
            },
            onZoomStateReady = { zoomState ->
                runOnUiThread {
                    uiState = uiState.copy(
                        focalPresets = zoomState.presets,
                        minGlobalZoom = zoomState.minGlobalZoom,
                        maxGlobalZoom = zoomState.maxGlobalZoom,
                        currentGlobalZoom = zoomState.currentGlobalZoom,
                        currentEquivalent35mm = zoomState.currentEquivalent35mm,
                        rawSupported = zoomState.rawActiveForZoom
                    )
                }
            },
            onPreviewSizeChosen = { width, height, sensorOrientation ->
                previewRenderer?.updateCameraBufferSize(width, height, sensorOrientation)
            },
            onTelemetryUpdated = { telemetry ->
                runOnUiThread { uiState = uiState.copy(liveTelemetry = telemetry) }
            },
            onError = { message ->
                runOnUiThread { showStatusBanner(message) }
            }
        )
    }

    private fun startCamera(st: SurfaceTexture) {
        val controller = cameraController ?: return
        controller.setFilmNominalIso(uiState.filmProfile.nominalIso)
        controller.start(st)
        controller.setExposureMode(uiState.exposureMode, uiState.manualShutterNs, uiState.evCompensation)
    }

    private fun handleSelectFilm(profile: PolaroidFilmProfile) {
        if (profile.id == uiState.filmProfile.id) return
        uiState = uiState.copy(filmProfile = profile)
        cameraController?.setFilmNominalIso(profile.nominalIso)
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE_FILM_ID, profile.id)
            .apply()
        showStatusBanner("${profile.displayName} · ISO ${profile.nominalIso}")
    }

    private fun handleGlobalZoomChange(requestedZoom: Float) {
        val clamped = requestedZoom.coerceIn(uiState.minGlobalZoom, uiState.maxGlobalZoom)
        uiState = uiState.copy(currentGlobalZoom = clamped)
        cameraController?.setGlobalZoom(clamped)
    }

    private fun handleExposureModeChange(mode: ExposureMode) {
        if (mode == uiState.exposureMode) return
        if (mode == ExposureMode.MANUAL) {
            val metered = uiState.liveTelemetry
            val fixedIso = uiState.filmProfile.nominalIso.coerceIn(uiState.capabilities.isoRange)
            val shutterStops = uiState.capabilities.supportedShutterStopsNs()
            val snapped = AnalogStops.nearestShutterStop(
                (metered.meteredExposureProduct / fixedIso.toDouble()).toLong(),
                shutterStops
            )
            uiState = uiState.copy(
                exposureMode = ExposureMode.MANUAL,
                aeLocked = false,
                manualShutterNs = snapped,
                meteredBaselineProduct = metered.meteredExposureProduct
            )
            cameraController?.setExposureMode(ExposureMode.MANUAL, snapped, 0f)
        } else {
            uiState = uiState.copy(exposureMode = ExposureMode.AUTO)
            cameraController?.setExposureMode(ExposureMode.AUTO, uiState.manualShutterNs, uiState.evCompensation)
        }
    }

    private fun handleEvChange(ev: Float) {
        uiState = uiState.copy(evCompensation = ev)
        cameraController?.setEvCompensation(ev)
    }

    private fun handleManualShutterChange(shutterNs: Long) {
        uiState = uiState.copy(manualShutterNs = shutterNs)
        cameraController?.setManualShutter(shutterNs)
    }

    private fun handleToggleAeLock() {
        val next = !uiState.aeLocked
        uiState = uiState.copy(aeLocked = next)
        cameraController?.setAeLock(next)
    }

    private fun handleRemeterManual() {
        val fixedIso = uiState.filmProfile.nominalIso.coerceIn(uiState.capabilities.isoRange)
        val shutterStops = uiState.capabilities.supportedShutterStopsNs()
        val snapped = AnalogStops.nearestShutterStop(
            (uiState.meteredBaselineProduct / fixedIso.toDouble()).toLong(),
            shutterStops
        )
        uiState = uiState.copy(manualShutterNs = snapped)
        cameraController?.setManualShutter(snapped)
        showStatusBanner("ISO $fixedIso · ${AnalogStops.formatShutter(snapped)}")
    }

    private fun triggerShutterCapture() {
        if (uiState.isCapturing) return
        uiState = uiState.copy(isCapturing = true, shutterFlashActive = true)
        lifecycleScope.launch {
            delay(115L)
            uiState = uiState.copy(shutterFlashActive = false)
        }

        val profile = uiState.filmProfile
        cameraController?.captureStillPhoto(
            deviceRotationDegrees = deviceOrientationDegrees,
            onRawReady = { rawPayload ->
                lifecycleScope.launch {
                    try {
                        val result = withContext(Dispatchers.Default) {
                            stillProcessor.processRawAndSave(rawPayload, profile)
                        }
                        lastSavedUri = result.uri
                        uiState = uiState.copy(
                            isCapturing = false,
                            frameCount = uiState.frameCount + 1,
                            lastThumbnail = result.thumbnail
                        )
                        showStatusBanner("SX-70 RAW ${result.equivalent35mm}mm → ${profile.code}")
                    } catch (e: Exception) {
                        uiState = uiState.copy(isCapturing = false)
                        showStatusBanner("Greška obrade: ${e.message ?: "nepoznata"}")
                    }
                }
            },
            onJpegReady = { jpegPayload ->
                lifecycleScope.launch {
                    try {
                        val result = withContext(Dispatchers.Default) {
                            stillProcessor.processJpegAndSave(jpegPayload, profile)
                        }
                        lastSavedUri = result.uri
                        uiState = uiState.copy(
                            isCapturing = false,
                            frameCount = uiState.frameCount + 1,
                            lastThumbnail = result.thumbnail
                        )
                        showStatusBanner("SX-70 ${result.equivalent35mm}mm → ${profile.code}")
                    } catch (e: Exception) {
                        uiState = uiState.copy(isCapturing = false)
                        showStatusBanner("Greška obrade: ${e.message ?: "nepoznata"}")
                    }
                }
            },
            onFailure = { errorMsg ->
                runOnUiThread {
                    uiState = uiState.copy(isCapturing = false)
                    showStatusBanner(errorMsg)
                }
            }
        )
    }

    private fun openLastPhotoInGallery() {
        val uri = lastSavedUri ?: return
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "image/jpeg")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(intent) }
    }

    private fun showStatusBanner(message: String) {
        statusClearJob?.cancel()
        uiState = uiState.copy(statusBanner = message)
        statusClearJob = lifecycleScope.launch {
            delay(2200L)
            uiState = uiState.copy(statusBanner = null)
        }
    }
}
