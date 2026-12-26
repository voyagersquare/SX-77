package com.voyagersquare.sx77.ui

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.voyagersquare.sx77.R
import com.voyagersquare.sx77.camera.AnalogStops
import com.voyagersquare.sx77.camera.CameraCapabilities
import com.voyagersquare.sx77.camera.ExposureMode
import com.voyagersquare.sx77.camera.FocalPreset
import com.voyagersquare.sx77.camera.LiveTelemetry
import com.voyagersquare.sx77.film.PolaroidFilmProfile
import com.voyagersquare.sx77.gl.PreviewRenderer
import com.voyagersquare.sx77.ui.theme.SX77Colors
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class CameraUiState(
    val filmProfile: PolaroidFilmProfile,
    val availableFilms: List<PolaroidFilmProfile> = emptyList(),
    val rawSupported: Boolean = false,
    val capabilities: CameraCapabilities = CameraCapabilities(),
    val focalPresets: List<FocalPreset> = listOf(FocalPreset("45", 45, 45f / 23f, false)),
    val minGlobalZoom: Float = 1.0f,
    val maxGlobalZoom: Float = 4.0f,
    val currentGlobalZoom: Float = 45f / 23f,
    val currentEquivalent35mm: Int = 45,
    val exposureMode: ExposureMode = ExposureMode.AUTO,
    val evCompensation: Float = 0.0f,
    val manualShutterNs: Long = 4_000_000L,
    val meteredBaselineProduct: Double = 100.0 * 4_000_000.0,
    val liveTelemetry: LiveTelemetry = LiveTelemetry(),
    val aeLocked: Boolean = false,
    val showGrid: Boolean = false,
    val isCapturing: Boolean = false,
    val shutterFlashActive: Boolean = false,
    val frameCount: Int = 0,
    val lastThumbnail: Bitmap? = null,
    val statusBanner: String? = null
)

private enum class SxControlTab {
    LIGHTEN_DARKEN,
    SHUTTER
}

@Composable
fun CameraScreen(
    uiState: CameraUiState,
    onSurfaceTextureReady: (SurfaceTexture) -> Unit,
    onRendererCreated: (PreviewRenderer) -> Unit,
    onSelectFilm: (PolaroidFilmProfile) -> Unit,
    onGlobalZoomChange: (Float) -> Unit,
    onExposureModeChange: (ExposureMode) -> Unit,
    onEvChange: (Float) -> Unit,
    onManualShutterChange: (Long) -> Unit,
    onToggleAeLock: () -> Unit,
    onRemeterManual: () -> Unit,
    onToggleGrid: () -> Unit,
    onTapFocus: (nx: Float, ny: Float) -> Unit,
    onShutterClick: () -> Unit,
    onOpenGallery: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var focusTapPoint by remember { mutableStateOf<Offset?>(null) }
    var viewfinderSize by remember { mutableStateOf(IntSize.Zero) }
    var showZoomHud by remember { mutableStateOf(false) }
    var showFilmSheet by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf<SxControlTab?>(SxControlTab.LIGHTEN_DARKEN) }

    val latestZoom by rememberUpdatedState(uiState.currentGlobalZoom)
    val latestMinZoom by rememberUpdatedState(uiState.minGlobalZoom)
    val latestMaxZoom by rememberUpdatedState(uiState.maxGlobalZoom)
    val latestOnZoomChange by rememberUpdatedState(onGlobalZoomChange)
    val latestOnTapFocus by rememberUpdatedState(onTapFocus)

    val filmAccent = Color(uiState.filmProfile.accentColorArgb)

    LaunchedEffect(focusTapPoint) {
        if (focusTapPoint != null) {
            delay(1500L)
            focusTapPoint = null
        }
    }
    LaunchedEffect(uiState.currentGlobalZoom, showZoomHud) {
        if (showZoomHud) {
            delay(1200L)
            showZoomHud = false
        }
    }
    LaunchedEffect(uiState.exposureMode) {
        if (uiState.exposureMode == ExposureMode.MANUAL && activeTab == SxControlTab.LIGHTEN_DARKEN) {
            activeTab = SxControlTab.SHUTTER
        } else if (uiState.exposureMode == ExposureMode.AUTO && activeTab == SxControlTab.SHUTTER) {
            activeTab = SxControlTab.LIGHTEN_DARKEN
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SX77Colors.DeepBlack)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. SX-77 TOP BAR (tap or swipe down -> SX-70 Film Pack List)
            Sx77TopBar(
                uiState = uiState,
                filmSheetOpen = showFilmSheet,
                onToggleFilmSheet = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showFilmSheet = !showFilmSheet
                },
                onOpenFilmSheetBySwipe = {
                    if (!showFilmSheet) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showFilmSheet = true
                    }
                }
            )

            // 2. UNOBSTRUCTED 1:1 SQUARE POLAROID SX-70 VIEWFINDER
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                val squareSide = minOf(maxWidth, maxHeight)

                Box(
                    modifier = Modifier
                        .size(squareSide)
                        .clip(RoundedCornerShape(3.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(3.dp))
                        .onSizeChanged { viewfinderSize = it }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val firstDown = awaitFirstDown(requireUnconsumed = false)
                                val downPos = firstDown.position
                                var lastPos = downPos
                                var wasMultiTouch = false
                                var movedTooMuch = false
                                var triggeredSwipe = false
                                var runningZoom = latestZoom

                                do {
                                    val event = awaitPointerEvent()
                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount >= 2) {
                                        wasMultiTouch = true
                                        val zoomDelta = event.calculateZoom()
                                        if (abs(zoomDelta - 1f) > 0.005f) {
                                            runningZoom = (runningZoom * zoomDelta)
                                                .coerceIn(latestMinZoom, latestMaxZoom)
                                            showZoomHud = true
                                            latestOnZoomChange(runningZoom)
                                            event.changes.forEach { it.consume() }
                                        }
                                    } else if (!wasMultiTouch && pressedCount == 1) {
                                        lastPos = event.changes.first().position
                                        val dx = lastPos.x - downPos.x
                                        val dy = lastPos.y - downPos.y
                                        if (abs(dx) > 22f || abs(dy) > 22f) movedTooMuch = true
                                        if (!triggeredSwipe && dy > 64f && abs(dy) > abs(dx) * 1.3f) {
                                            triggeredSwipe = true
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            showFilmSheet = true
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })

                                if (!wasMultiTouch && !movedTooMuch && !triggeredSwipe &&
                                    viewfinderSize.width > 0 && viewfinderSize.height > 0
                                ) {
                                    focusTapPoint = downPos
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    latestOnTapFocus(
                                        downPos.x / viewfinderSize.width.toFloat(),
                                        downPos.y / viewfinderSize.height.toFloat()
                                    )
                                }
                            }
                        }
                ) {
                    val liveEvFineGain = if (uiState.exposureMode == ExposureMode.AUTO) {
                        uiState.capabilities.splitGentleEv(uiState.evCompensation).residualLinearGain
                    } else 1.0f

                    LiveGlViewfinder(
                        filmProfile = uiState.filmProfile,
                        evFineGain = liveEvFineGain,
                        onSurfaceTextureReady = onSurfaceTextureReady,
                        onRendererCreated = onRendererCreated,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (uiState.showGrid) {
                        RuleOfThirdsGrid(modifier = Modifier.fillMaxSize())
                    }

                    // Focus square reticle (AF only)
                    focusTapPoint?.let { pt ->
                        val halfPx = with(LocalDensity.current) { 24.dp.toPx() }
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (pt.x - halfPx).roundToInt(),
                                        (pt.y - halfPx).roundToInt()
                                    )
                                }
                                .size(48.dp)
                                .border(1.5.dp, SX77Colors.WarmGold, RoundedCornerShape(2.dp))
                        )
                    }

                    // Floating focal length HUD on zoom
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showZoomHud && uiState.statusBanner == null,
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(260)),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                    ) {
                        val zoomLabel = String.format(Locale.US, "%.1fx", uiState.currentGlobalZoom)
                        Text(
                            text = "${uiState.currentEquivalent35mm}mm  ·  $zoomLabel",
                            color = SX77Colors.WarmGold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.70f), RoundedCornerShape(16.dp))
                                .border(0.5.dp, SX77Colors.WarmGold.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    // Status toast banner
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.statusBanner != null,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(300)),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                    ) {
                        Text(
                            text = uiState.statusBanner.orEmpty(),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.76f), RoundedCornerShape(16.dp))
                                .border(0.5.dp, SX77Colors.CardBorder, RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    // SX-70 1:1 Polaroid format & counter corner badge
                    Text(
                        text = String.format(Locale.US, "SX-70 · %02d", uiState.frameCount),
                        color = SX77Colors.ChromeSilver.copy(alpha = 0.90f),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )

                    // Mechanical SX-70 mirror/shutter flash blackout
                    val blackoutAlpha by animateFloatAsState(
                        targetValue = if (uiState.shutterFlashActive) 0.96f else 0f,
                        animationSpec = tween(durationMillis = 95),
                        label = "sx77Shutter"
                    )
                    if (blackoutAlpha > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(blackoutAlpha)
                                .background(Color.Black)
                        )
                    }
                }
            }

            // 3. BOTTOM SX-70 CONTROL DECK (100% live viewfinder visibility while dragging Lighten/Darken!)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SX77Colors.DeepBlack)
                    .padding(top = 4.dp, bottom = 14.dp, start = 14.dp, end = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Focal-length selector bar (15 · 23 · 35 · 45 · 115)
                if (uiState.focalPresets.size > 1) {
                    FocalLengthBar(
                        presets = uiState.focalPresets,
                        currentEquivalent35mm = uiState.currentEquivalent35mm,
                        onSelectPreset = { preset ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showZoomHud = true
                            onGlobalZoomChange(preset.globalZoom)
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Parameter strip: Reset · Lighten/Darken (EV) · Shutter (S) · ISO 100 · AE-L · 3x3
                val shownIso = uiState.filmProfile.nominalIso
                val shownShutter = if (uiState.exposureMode == ExposureMode.MANUAL) {
                    uiState.manualShutterNs
                } else {
                    uiState.liveTelemetry.shutterNs
                }
                val canReset = uiState.exposureMode == ExposureMode.MANUAL ||
                    abs(uiState.evCompensation) >= 0.05f ||
                    uiState.aeLocked

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Reset button
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(enabled = canReset) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (uiState.exposureMode == ExposureMode.MANUAL) onExposureModeChange(ExposureMode.AUTO)
                                if (abs(uiState.evCompensation) >= 0.05f) onEvChange(0f)
                                if (uiState.aeLocked) onToggleAeLock()
                                activeTab = SxControlTab.LIGHTEN_DARKEN
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "↺",
                            color = if (canReset) Color.White else Color.White.copy(alpha = 0.28f),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Lighten/Darken (EV) cell
                    val evSelected = activeTab == SxControlTab.LIGHTEN_DARKEN
                    val evValueText = if (uiState.exposureMode == ExposureMode.AUTO) {
                        AnalogStops.formatEv(uiState.evCompensation)
                    } else {
                        AnalogStops.formatEv(
                            AnalogStops.computeRelativeEv(shownIso, uiState.manualShutterNs, uiState.meteredBaselineProduct)
                        )
                    }
                    ParamCell(
                        value = evValueText,
                        label = "L/D EV",
                        selected = evSelected,
                        highlighted = evSelected || abs(uiState.evCompensation) >= 0.05f,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (uiState.exposureMode == ExposureMode.MANUAL) onExposureModeChange(ExposureMode.AUTO)
                            activeTab = if (evSelected) null else SxControlTab.LIGHTEN_DARKEN
                        },
                        modifier = Modifier.weight(1f)
                    )

                    // Shutter cell
                    val shutterSelected = activeTab == SxControlTab.SHUTTER
                    ParamCell(
                        value = AnalogStops.formatShutter(shownShutter),
                        label = if (uiState.exposureMode == ExposureMode.MANUAL) "S M" else "S A",
                        selected = shutterSelected,
                        highlighted = shutterSelected || uiState.exposureMode == ExposureMode.MANUAL,
                        onClick = {
                            if (uiState.capabilities.supportsManualExposure) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (shutterSelected) {
                                    activeTab = null
                                } else {
                                    if (uiState.exposureMode != ExposureMode.MANUAL) onExposureModeChange(ExposureMode.MANUAL)
                                    activeTab = SxControlTab.SHUTTER
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )

                    // Fixed SX-70 film ISO badge
                    ParamCell(
                        value = "$shownIso",
                        label = "SX-70 ISO",
                        selected = false,
                        highlighted = false,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showFilmSheet = true
                        },
                        modifier = Modifier.weight(1f)
                    )

                    // AE-L / Remeter cell
                    ParamCell(
                        value = if (uiState.exposureMode == ExposureMode.AUTO) {
                            if (uiState.aeLocked) "ON" else "OFF"
                        } else "18%",
                        label = if (uiState.exposureMode == ExposureMode.AUTO) "AE-L" else "MJER",
                        selected = false,
                        highlighted = uiState.aeLocked && uiState.exposureMode == ExposureMode.AUTO,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (uiState.exposureMode == ExposureMode.AUTO) onToggleAeLock() else onRemeterManual()
                        },
                        modifier = Modifier.weight(1f)
                    )

                    // 3x3 Grid cell
                    ParamCell(
                        value = if (uiState.showGrid) "ON" else "OFF",
                        label = "3x3",
                        selected = false,
                        highlighted = uiState.showGrid,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleGrid()
                        },
                        modifier = Modifier.weight(0.85f)
                    )
                }

                // Inline finger-drag SX-70 Lighten/Darken wheel or Shutter ruler
                if (activeTab != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    when (activeTab) {
                        SxControlTab.LIGHTEN_DARKEN -> {
                            TickRulerSlider(
                                stops = AnalogStops.EV_COMP_STOPS,
                                activeIndex = AnalogStops.EV_COMP_STOPS.indices.minByOrNull {
                                    abs(AnalogStops.EV_COMP_STOPS[it] - uiState.evCompensation)
                                } ?: (AnalogStops.EV_COMP_STOPS.size / 2),
                                currentLabel = AnalogStops.formatEv(uiState.evCompensation),
                                leftLabel = "● -2.0",
                                centerLabel = "0",
                                rightLabel = "+2.0 ○",
                                accent = SX77Colors.WarmGold,
                                onSelectIndex = { idx ->
                                    val chosen = AnalogStops.EV_COMP_STOPS[idx]
                                    if (abs(chosen - uiState.evCompensation) > 0.01f) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onEvChange(chosen)
                                    }
                                },
                                onResetTap = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onEvChange(0f)
                                }
                            )
                        }
                        SxControlTab.SHUTTER -> {
                            val shutterStops = remember(uiState.capabilities) {
                                uiState.capabilities.supportedShutterStopsNs()
                            }
                            val activeIdx = shutterStops.indices.minByOrNull {
                                abs(shutterStops[it] - uiState.manualShutterNs)
                            } ?: 0
                            TickRulerSlider(
                                stops = shutterStops,
                                activeIndex = activeIdx,
                                currentLabel = AnalogStops.formatShutter(uiState.manualShutterNs),
                                leftLabel = AnalogStops.formatShutter(shutterStops.first()),
                                centerLabel = AnalogStops.formatShutter(shutterStops[shutterStops.size / 2]),
                                rightLabel = AnalogStops.formatShutter(shutterStops.last()),
                                accent = SX77Colors.WarmGold,
                                onSelectIndex = { idx ->
                                    val chosen = shutterStops[idx]
                                    if (chosen != uiState.manualShutterNs) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onManualShutterChange(chosen)
                                    }
                                },
                                onResetTap = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRemeterManual()
                                }
                            )
                        }
                        null -> Unit
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Bottom 3-button Shutter Row: Mini Polaroid Print | SX-70 Red Shutter | Film Pack Button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Mini framed Polaroid thumbnail (88:107 ratio!)
                    Box(
                        modifier = Modifier
                            .size(width = 46.dp, height = 56.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(SX77Colors.TileBg)
                            .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(3.dp))
                            .clickable(enabled = uiState.lastThumbnail != null, onClick = onOpenGallery),
                        contentAlignment = Alignment.Center
                    ) {
                        if (uiState.lastThumbnail != null) {
                            Image(
                                bitmap = uiState.lastThumbnail.asImageBitmap(),
                                contentDescription = "Posljednja Polaroid fotografija",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = "SX-70",
                                color = Color.White.copy(alpha = 0.48f),
                                fontSize = 8.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    // Center: Iconic Polaroid SX-70 Red Shutter Button in chrome ring
                    Sx70RedShutterButton(
                        isCapturing = uiState.isCapturing,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onShutterClick()
                        }
                    )

                    // Right: Polaroid Film Pack selector button
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(SX77Colors.TileBg)
                            .border(1.2.dp, filmAccent.copy(alpha = 0.80f), CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showFilmSheet = !showFilmSheet
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        PolaroidPackIcon(
                            accent = filmAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // 4. TOP SWIPE-DOWN SX-70 FILM PACK LIST SHEET
        TopPolaroidFilmSheetOverlay(
            visible = showFilmSheet,
            films = uiState.availableFilms,
            activeFilm = uiState.filmProfile,
            onDismiss = { showFilmSheet = false },
            onSelectFilm = { chosen ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectFilm(chosen)
                showFilmSheet = false
            }
        )
    }
}

@Composable
private fun Sx77TopBar(
    uiState: CameraUiState,
    filmSheetOpen: Boolean,
    onToggleFilmSheet: () -> Unit,
    onOpenFilmSheetBySwipe: () -> Unit
) {
    val filmAccent = Color(uiState.filmProfile.accentColorArgb)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, dragAmount ->
                    if (dragAmount > 18f) onOpenFilmSheetBySwipe()
                }
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: SX-77 brand + iconic Polaroid 5-bar spectrum
        Row(verticalAlignment = Alignment.CenterVertically) {
            PolaroidRainbowBar(modifier = Modifier.height(14.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "SX-77",
                color = SX77Colors.ChromeSilver,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        // Center: Active Polaroid film selector chip
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(SX77Colors.CardDark)
                .border(1.dp, filmAccent.copy(alpha = 0.72f), RoundedCornerShape(18.dp))
                .clickable(onClick = onToggleFilmSheet)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(filmAccent)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = uiState.filmProfile.code,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (filmSheetOpen) "▲" else "▼",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 8.sp
            )
        }

        // Right: RAW / STD badge
        Text(
            text = if (uiState.rawSupported) "RAW16" else "SX-70",
            color = if (uiState.rawSupported) SX77Colors.WarmGold else Color.White.copy(alpha = 0.55f),
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun PolaroidRainbowBar(modifier: Modifier = Modifier) {
    Row(modifier = modifier) {
        listOf(
            SX77Colors.StripeBlue,
            SX77Colors.StripeGreen,
            SX77Colors.StripeYellow,
            SX77Colors.StripeOrange,
            SX77Colors.StripeRed
        ).forEach { c ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(14.dp)
                    .background(c)
            )
        }
    }
}

@Composable
private fun FocalLengthBar(
    presets: List<FocalPreset>,
    currentEquivalent35mm: Int,
    onSelectPreset: (FocalPreset) -> Unit
) {
    val activePreset = presets.minByOrNull { abs(it.equivalent35mm - currentEquivalent35mm) }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        presets.forEach { preset ->
            val isActive = preset == activePreset
            Box(
                modifier = Modifier
                    .size(if (isActive) 34.dp else 30.dp)
                    .clip(CircleShape)
                    .background(if (isActive) Color.White.copy(alpha = 0.16f) else SX77Colors.TileBg)
                    .border(
                        width = if (isActive) 1.2.dp else 0.6.dp,
                        color = if (isActive) SX77Colors.WarmGold else Color.White.copy(alpha = 0.18f),
                        shape = CircleShape
                    )
                    .clickable { onSelectPreset(preset) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = preset.label,
                    color = if (isActive) SX77Colors.WarmGold else Color.White.copy(alpha = 0.85f),
                    fontSize = if (isActive) 11.sp else 10.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun ParamCell(
    value: String,
    label: String,
    selected: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = if (selected || highlighted) SX77Colors.WarmGold else Color.White
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) SX77Colors.WarmGold.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = activeColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = if (selected) SX77Colors.WarmGold else Color.White.copy(alpha = 0.52f),
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun <T> TickRulerSlider(
    stops: List<T>,
    activeIndex: Int,
    currentLabel: String,
    leftLabel: String,
    centerLabel: String,
    rightLabel: String,
    accent: Color,
    onSelectIndex: (Int) -> Unit,
    onResetTap: () -> Unit
) {
    val latestOnSelect by rememberUpdatedState(onSelectIndex)
    val count = stops.size.coerceAtLeast(2)
    var rulerWidthPx by remember { mutableStateOf(1f) }
    var dragFraction by remember { mutableStateOf(activeIndex.toFloat() / (count - 1).toFloat()) }

    LaunchedEffect(activeIndex, count) {
        dragFraction = activeIndex.toFloat() / (count - 1).toFloat()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = leftLabel, color = Color.White.copy(alpha = 0.48f), fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            Text(
                text = currentLabel,
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.clickable(onClick = onResetTap)
            )
            Text(text = rightLabel, color = Color.White.copy(alpha = 0.48f), fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .onSizeChanged { rulerWidthPx = it.width.coerceAtLeast(1).toFloat() }
                .pointerInput(count) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / rulerWidthPx).coerceIn(0f, 1f)
                        val idx = (frac * (count - 1)).roundToInt().coerceIn(0, count - 1)
                        dragFraction = idx.toFloat() / (count - 1).toFloat()
                        latestOnSelect(idx)
                    }
                }
                .pointerInput(count) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val frac = (offset.x / rulerWidthPx).coerceIn(0f, 1f)
                            dragFraction = frac
                            val idx = (frac * (count - 1)).roundToInt().coerceIn(0, count - 1)
                            latestOnSelect(idx)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragFraction = (dragFraction + dragAmount / rulerWidthPx).coerceIn(0f, 1f)
                            val idx = (dragFraction * (count - 1)).roundToInt().coerceIn(0, count - 1)
                            latestOnSelect(idx)
                        }
                    )
                }
        ) {
            val pad = 12.dp.toPx()
            val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
            val baseY = size.height * 0.72f
            val centerIdx = count / 2

            for (i in 0 until count) {
                val x = pad + usableW * (i.toFloat() / (count - 1).toFloat())
                val isCenter = i == centerIdx
                val isMajor = isCenter || i == 0 || i == count - 1 || i % 5 == 0
                val isActive = i == activeIndex
                val tickH = when {
                    isActive -> 18.dp.toPx()
                    isCenter -> 15.dp.toPx()
                    isMajor -> 12.dp.toPx()
                    else -> 7.dp.toPx()
                }
                drawLine(
                    color = when {
                        isActive -> accent
                        isCenter -> Color.White.copy(alpha = 0.85f)
                        isMajor -> Color.White.copy(alpha = 0.55f)
                        else -> Color.White.copy(alpha = 0.28f)
                    },
                    start = Offset(x, baseY - tickH),
                    end = Offset(x, baseY),
                    strokeWidth = if (isActive) 2.4.dp.toPx() else if (isMajor) 1.4.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            val activeX = pad + usableW * (activeIndex.toFloat() / (count - 1).toFloat())
            drawCircle(color = accent, radius = 3.2.dp.toPx(), center = Offset(activeX, baseY + 6.dp.toPx()))
        }
    }
}

@Composable
private fun Sx70RedShutterButton(
    isCapturing: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(74.dp)
            .clip(CircleShape)
            .background(Color(0xFF1F1F1F))
            .border(3.2.dp, SX77Colors.ChromeSilver, CircleShape)
            .clickable(enabled = !isCapturing, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (isCapturing) {
            CircularProgressIndicator(
                color = SX77Colors.Sx70Red,
                strokeWidth = 2.6.dp,
                modifier = Modifier.size(30.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(SX77Colors.Sx70Red)
                    .border(1.5.dp, Color.Black.copy(alpha = 0.35f), CircleShape)
            )
        }
    }
}

@Composable
private fun PolaroidPackIcon(accent: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(
            color = SX77Colors.ChromeSilver,
            topLeft = Offset(w * 0.14f, h * 0.06f),
            size = Size(w * 0.72f, h * 0.88f),
            style = Stroke(width = 1.6.dp.toPx())
        )
        drawRect(
            color = accent,
            topLeft = Offset(w * 0.24f, h * 0.16f),
            size = Size(w * 0.52f, h * 0.46f)
        )
    }
}

@Composable
private fun TopPolaroidFilmSheetOverlay(
    visible: Boolean,
    films: List<PolaroidFilmProfile>,
    activeFilm: PolaroidFilmProfile,
    onDismiss: () -> Unit,
    onSelectFilm: (PolaroidFilmProfile) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(tween(220)) { -it } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(200)) { -it } + fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(SX77Colors.CardDark.copy(alpha = 0.96f))
                    .border(1.dp, SX77Colors.CardBorder, RoundedCornerShape(20.dp))
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PolaroidRainbowBar()
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "POLAROID SX-70 FILMOVI",
                            color = SX77Colors.ChromeSilver,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }
                    Text(
                        text = "ZATVORI",
                        color = SX77Colors.WarmGold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    films.forEach { film ->
                        val selected = film.id == activeFilm.id
                        val accent = Color(film.accentColorArgb)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) accent.copy(alpha = 0.16f) else SX77Colors.TileBg
                                )
                                .border(
                                    width = if (selected) 1.4.dp else 0.7.dp,
                                    color = if (selected) accent else SX77Colors.CardBorder,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onSelectFilm(film) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PolaroidPackIcon(accent = accent, modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = film.displayName,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = film.subtitle,
                                    color = Color.White.copy(alpha = 0.62f),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            if (selected) {
                                Text(
                                    text = "AKTIVAN",
                                    color = accent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RuleOfThirdsGrid(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val c = Color.White.copy(alpha = 0.24f)
        val stroke = 0.75.dp.toPx()
        for (i in 1..2) {
            val x = size.width * i / 3f
            val y = size.height * i / 3f
            drawLine(c, Offset(x, 0f), Offset(x, size.height), stroke)
            drawLine(c, Offset(0f, y), Offset(size.width, y), stroke)
        }
    }
}

@Composable
private fun LiveGlViewfinder(
    filmProfile: PolaroidFilmProfile,
    evFineGain: Float,
    onSurfaceTextureReady: (SurfaceTexture) -> Unit,
    onRendererCreated: (PreviewRenderer) -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var glSurfaceView by remember { mutableStateOf<GLSurfaceView?>(null) }
    var rendererRef by remember { mutableStateOf<PreviewRenderer?>(null) }

    LaunchedEffect(filmProfile, evFineGain) {
        rendererRef?.filmProfile = filmProfile
        rendererRef?.evFineGain = evFineGain
        glSurfaceView?.requestRender()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glSurfaceView?.onResume()
                Lifecycle.Event.ON_PAUSE -> glSurfaceView?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            rendererRef?.release()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            GLSurfaceView(context).apply {
                setEGLContextClientVersion(3)
                val renderer = PreviewRenderer(
                    onSurfaceTextureReady = onSurfaceTextureReady,
                    requestRender = { requestRender() }
                ).apply {
                    this.filmProfile = filmProfile
                    this.evFineGain = evFineGain
                }
                rendererRef = renderer
                onRendererCreated(renderer)
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                glSurfaceView = this
            }
        }
    )
}

@Composable
fun CameraPermissionScreen(
    permanentlyDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SX77Colors.DeepBlack)
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PolaroidRainbowBar()
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "SX-77",
            color = SX77Colors.ChromeSilver,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.permission_message),
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(22.dp))
        Button(
            onClick = if (permanentlyDenied) onOpenSettings else onRequestPermission,
            colors = ButtonDefaults.buttonColors(containerColor = SX77Colors.Sx70Red)
        ) {
            Text(
                text = stringResource(
                    if (permanentlyDenied) R.string.permission_settings else R.string.permission_grant
                ),
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
