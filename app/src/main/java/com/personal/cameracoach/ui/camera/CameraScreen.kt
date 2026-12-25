package com.personal.cameracoach.ui.camera

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Exposure
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.FlipCameraAndroid
import androidx.compose.material.icons.outlined.GridOff
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.ScreenRotationAlt
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TimerOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.personal.cameracoach.R
import com.personal.cameracoach.camera.CameraController
import com.personal.cameracoach.camera.CameraUiState
import com.personal.cameracoach.camera.CameraViewModel
import com.personal.cameracoach.camera.FlashOption
import com.personal.cameracoach.coach.LiveCoachAnalyzer
import com.personal.cameracoach.ideas.ShotIdeasCoordinator
import com.personal.cameracoach.ideas.StyleGalleryStore
import com.personal.cameracoach.sensor.LevelSensorManager
import com.personal.cameracoach.ui.ideas.ShotIdeasSheet
import com.personal.cameracoach.ui.ideas.ShotIdeasUiState
import com.personal.cameracoach.ui.ideas.rememberStyleBitmap
import android.os.SystemClock
import com.personal.cameracoach.director.AutoCaptureGate
import com.personal.cameracoach.director.HudMode
import com.personal.cameracoach.director.PeakShutterController
import com.personal.cameracoach.director.RangefinderHaptics
import com.personal.cameracoach.director.SubjectFramingSolver
import com.personal.cameracoach.ui.director.HudLegendSheet
import com.personal.cameracoach.ui.director.VisualDirectorHud
import com.personal.cameracoach.ui.theme.CameraAmber
import com.personal.cameracoach.ui.theme.CameraCyan
import com.personal.cameracoach.ui.theme.CameraEmerald
import com.personal.cameracoach.ui.theme.CameraSurface
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.ZoomIn
import com.personal.cameracoach.hunter.CandidateCrop
import com.personal.cameracoach.hunter.CandidateCropGenerator
import com.personal.cameracoach.hunter.HunterMode
import com.personal.cameracoach.hunter.HunterUiState
import com.personal.cameracoach.hunter.LockOnMission
import com.personal.cameracoach.hunter.OfflineAestheticTournament
import com.personal.cameracoach.hunter.RotationTracker
import com.personal.cameracoach.hunter.ScoutKeyframe
import com.personal.cameracoach.hunter.ScoutPin
import com.personal.cameracoach.hunter.SpatialPinProjector
import com.personal.cameracoach.hunter.XFeatRunner
import com.personal.cameracoach.ui.hunter.ShotHunterOverlay
import com.personal.cameracoach.ui.ideas.rememberBlueprintBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CameraScreen(
    viewModel: CameraViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current
    val uiState by viewModel.uiState.collectAsState()

    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            arrayOf(Manifest.permission.CAMERA, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            arrayOf(Manifest.permission.CAMERA)
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        permissionRequested = true
        hasCameraPermission = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    // Re-check permission if the user returns from system app settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Auto-dismiss transient toast/snackbar messages.
    LaunchedEffect(uiState.message) {
        if (uiState.message != null) {
            delay(if (uiState.isErrorMessage) 3000L else 1600L)
            viewModel.clearMessage()
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionScreen(
            showSettingsButton = permissionRequested,
            onRequestPermission = { permissionLauncher.launch(requiredPermissions) },
            onOpenSettings = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                context.startActivity(intent)
            }
        )
        return
    }

    val cameraController = remember(context) { CameraController(context) }
    val levelSensorManager = remember(context) { LevelSensorManager(context) }
    val levelState by levelSensorManager.levelState.collectAsState()
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // PERFORMANCE uses SurfaceView hardware overlay for much smoother preview FPS on MediaTek.
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
    }

    val coroutineScope = rememberCoroutineScope()
    val ideasCoordinator = remember(context) { ShotIdeasCoordinator(context.applicationContext) }
    var ideasState by remember {
        mutableStateOf(
            ShotIdeasUiState(
                modelInfo = ideasCoordinator.currentModelInfo(),
                stylePhotos = ideasCoordinator.listStylePhotos()
            )
        )
    }

    var cameraSwitchRotation by remember { mutableStateOf(0f) }
    val switchIconAngle by animateFloatAsState(
        targetValue = cameraSwitchRotation,
        label = "switchCameraAngle"
    )

    val savedText = stringResource(R.string.photo_saved)
    val captureErrorText = stringResource(R.string.error_capture_failed)
    val noStockCameraText = stringResource(R.string.error_no_stock_camera)
    val autoShutterOnText = stringResource(R.string.auto_shutter_on)
    val autoShutterOffText = stringResource(R.string.auto_shutter_off)
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

    val rangefinderHaptics = remember(context) { RangefinderHaptics(context.applicationContext) }
    val peakShutterController = remember { PeakShutterController() }

    val executeImmediateCapture: () -> Unit = remember(cameraController, viewModel, savedText, captureErrorText, view) {
        {
            if (!viewModel.uiState.value.isCapturing) {
                viewModel.setWaitingPeakShutter(false)
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                viewModel.onCaptureStarted()
                cameraController.capturePhoto(
                    onSaved = { uri -> viewModel.onPhotoSaved(uri, savedText) },
                    onError = { err ->
                        viewModel.onCaptureError(
                            err.localizedMessage?.let { "$captureErrorText: $it" } ?: captureErrorText
                        )
                    }
                )
            }
        }
    }

    val triggerCapture: () -> Unit = remember(
        cameraController,
        viewModel,
        peakShutterController,
        executeImmediateCapture,
        coroutineScope
    ) {
        {
            val s = viewModel.uiState.value
            if (!s.isCapturing && !peakShutterController.isWaiting) {
                val ds = s.directorSnapshot
                val canUsePeak = s.peakShutterEnabled && (s.coachMode.usesFaceModel || s.coachMode.usesPoseModel)
                val fireNow = peakShutterController.onShutterPressed(
                    enabled = canUsePeak,
                    nowMs = SystemClock.elapsedRealtime(),
                    hasFace = ds.hasFaceDetected,
                    blinkLeft = ds.blinkLeft,
                    blinkRight = ds.blinkRight,
                    motionMagnitude = levelSensorManager.levelState.value.motionMagnitude
                )
                if (fireNow) {
                    executeImmediateCapture()
                } else {
                    viewModel.setWaitingPeakShutter(true)
                    // Guarantee capture never exceeds 450 ms even if no analyzer tick arrives.
                    coroutineScope.launch {
                        delay(PeakShutterController.MAX_WAIT_MS + 10L)
                        val latest = viewModel.uiState.value.directorSnapshot
                        if (peakShutterController.poll(
                                nowMs = SystemClock.elapsedRealtime(),
                                hasFace = latest.hasFaceDetected,
                                blinkLeft = latest.blinkLeft,
                                blinkRight = latest.blinkRight,
                                motionMagnitude = levelSensorManager.levelState.value.motionMagnitude
                            )
                        ) {
                            executeImmediateCapture()
                        }
                    }
                }
            }
        }
    }

    val liveCoachAnalyzer = remember(
        context,
        levelSensorManager,
        cameraController,
        viewModel,
        rangefinderHaptics,
        peakShutterController,
        executeImmediateCapture,
        mainExecutor
    ) {
        LiveCoachAnalyzer(
            context = context.applicationContext,
            levelStateProvider = { levelSensorManager.levelState.value },
            zoomStateProvider = { cameraController.currentZoomRange() },
            onFrameAnalyzed = { frameInput ->
                mainExecutor.execute {
                    val shouldCapture = viewModel.onCoachFrame(frameInput)
                    if (shouldCapture) {
                        triggerCapture()
                    }
                }
            },
            onDirectorUpdate = { snapshot ->
                mainExecutor.execute {
                    viewModel.onDirectorSnapshot(snapshot)
                    val s = viewModel.uiState.value
                    rangefinderHaptics.update(
                        convergenceScore = snapshot.convergenceScore,
                        isLocked = snapshot.isFullyLocked,
                        enabled = s.hapticsEnabled && s.hudMode != HudMode.OFF,
                        nowMs = SystemClock.elapsedRealtime()
                    )
                    if (peakShutterController.poll(
                            nowMs = SystemClock.elapsedRealtime(),
                            hasFace = snapshot.hasFaceDetected,
                            blinkLeft = snapshot.blinkLeft,
                            blinkRight = snapshot.blinkRight,
                            motionMagnitude = levelSensorManager.levelState.value.motionMagnitude
                        )
                    ) {
                        executeImmediateCapture()
                    }
                }
            },
            onModelError = { errorMsg ->
                mainExecutor.execute { viewModel.showError(errorMsg) }
            }
        )
    }

    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            ideasState = ideasState.copy(
                isBusy = true,
                errorText = null,
                statusText = "Copying model into private app storage…"
            )
            val result = withContext(Dispatchers.IO) {
                ideasCoordinator.importModel(uri) { copied, total ->
                    val copiedMb = copied / (1024L * 1024L)
                    val msg = if (total > 0L) {
                        val totalMb = total / (1024L * 1024L)
                        "Importing model… $copiedMb / $totalMb MB"
                    } else {
                        "Importing model… $copiedMb MB"
                    }
                    mainExecutor.execute {
                        ideasState = ideasState.copy(statusText = msg)
                    }
                }
            }
            ideasState = result.fold(
                onSuccess = { info ->
                    ideasState.copy(
                        isBusy = false,
                        statusText = null,
                        errorText = null,
                        modelInfo = info,
                        lastResult = null
                    )
                },
                onFailure = { err ->
                    ideasState.copy(
                        isBusy = false,
                        statusText = null,
                        errorText = "Model import failed: ${err.localizedMessage ?: err.javaClass.simpleName}"
                    )
                }
            )
        }
    }

    val stylePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(StyleGalleryStore.MAX_PHOTOS)
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            ideasState = ideasState.copy(
                isBusy = true,
                errorText = null,
                statusText = "Saving resized private thumbnails…"
            )
            val updated = withContext(Dispatchers.IO) {
                ideasCoordinator.importStylePhotos(uris) { done, total ->
                    mainExecutor.execute {
                        ideasState = ideasState.copy(
                            statusText = "Saving private thumbnails ($done/$total)…"
                        )
                    }
                }
            }
            ideasState = ideasState.copy(
                isBusy = false,
                statusText = null,
                stylePhotos = updated
            )
        }
    }

    val runCoachMe: () -> Unit = {
        coroutineScope.launch {
            val snapshot = withContext(Dispatchers.Default) {
                liveCoachAnalyzer.captureLatestFrame(maxDimensionPx = 512)
            }
            if (snapshot == null) {
                ideasState = ideasState.copy(
                    errorText = "Wait a moment for the live camera frame, then try again."
                )
                return@launch
            }

            liveCoachAnalyzer.setPausedForIdeas(true)
            ideasState = ideasState.copy(
                isBusy = true,
                errorText = null,
                statusText = "Preparing EmbeddingGemma 2…"
            )
            try {
                val result = withContext(Dispatchers.IO) {
                    try {
                        ideasCoordinator.analyzeFrame(
                            frame512 = snapshot,
                            sourceMode = ideasState.sourceMode,
                            onStatus = { status ->
                                mainExecutor.execute {
                                    ideasState = ideasState.copy(statusText = status)
                                }
                            }
                        )
                    } finally {
                        if (!snapshot.isRecycled) snapshot.recycle()
                    }
                }
                ideasState = result.fold(
                    onSuccess = { ideas ->
                        ideasState.copy(
                            isBusy = false,
                            statusText = null,
                            errorText = null,
                            lastResult = ideas
                        )
                    },
                    onFailure = { err ->
                        ideasState.copy(
                            isBusy = false,
                            statusText = null,
                            errorText = err.localizedMessage ?: err.javaClass.simpleName
                        )
                    }
                )
            } finally {
                liveCoachAnalyzer.setPausedForIdeas(false)
            }
        }
    }

    // Keep analyzer config synced instantly when mode, HUD mode, or lens changes (no CameraX rebind).
    LaunchedEffect(uiState.coachMode, uiState.hudMode, uiState.lensFacing, uiState.coachEnabled) {
        rangefinderHaptics.reset()
        liveCoachAnalyzer.updateConfig(
            mode = uiState.coachMode,
            hudMode = uiState.hudMode,
            frontCamera = uiState.lensFacing == CameraSelector.LENS_FACING_FRONT,
            enabled = uiState.coachEnabled
        )
    }

    val rotationTracker = remember(context) { RotationTracker(context.applicationContext) }
    val orientation by rotationTracker.orientation.collectAsState()
    val tournament = remember(context) { OfflineAestheticTournament(context.applicationContext) }
    val autoCaptureGate = remember { AutoCaptureGate() }
    var showHudLegend by remember { mutableStateOf(false) }
    var xFeatRunner by remember { mutableStateOf<XFeatRunner?>(null) }
    var hunterState by remember { mutableStateOf(HunterUiState()) }
    var hunterJob by remember { mutableStateOf<Job?>(null) }
    var lastHuntCandidates by remember { mutableStateOf<List<CandidateCrop>>(emptyList()) }
    var lastHuntHadPortal by remember { mutableStateOf(false) }

    val startInstantHunt: () -> Unit = {
        hunterJob?.cancel()
        hunterJob = coroutineScope.launch {
            val snapshot = withContext(Dispatchers.Default) {
                liveCoachAnalyzer.captureLatestFrame(maxDimensionPx = 640)
            }
            if (snapshot == null) {
                viewModel.showInfo("Wait a moment for preview frame")
                return@launch
            }
            val ds = viewModel.uiState.value.directorSnapshot
            val salSnap = liveCoachAnalyzer.latestSaliencySnapshot()
            val candidates = CandidateCropGenerator.generateInstantCandidates(
                subjects = ds.subjects,
                portal = ds.geometry.portal,
                maxZoomRatio = viewModel.uiState.value.maxZoomRatio
            )
            lastHuntCandidates = candidates
            lastHuntHadPortal = ds.geometry.portal != null
            val useStyle = ideasState.sourceMode == com.personal.cameracoach.ideas.IdeasSourceMode.MY_STYLE
            hunterState = HunterUiState(
                mode = HunterMode.HUNT_FROZEN,
                frozenBitmap = snapshot,
                topCrops = emptyList(),
                isScoring = true,
                statusText = "Finding best crops…",
                useMyStyle = useStyle,
                canAiRank = tournament.hasImportedModel()
            )
            val outcome = withContext(Dispatchers.Default) {
                tournament.scoreAndRank(
                    baseBitmap = snapshot,
                    candidates = candidates,
                    saliency = salSnap?.values ?: FloatArray(0),
                    saliencyW = salSnap?.width ?: 0,
                    saliencyH = salSnap?.height ?: 0,
                    hasPortal = lastHuntHadPortal,
                    useMyStyle = useStyle,
                    enableEmbeddingModel = false // Instant Fast CV — never hangs phone!
                )
            }
            hunterState = hunterState.copy(
                isScoring = false,
                statusText = null,
                topCrops = outcome.ranked,
                usedEmbeddingModel = false
            )
        }
    }

    val runOptionalAiRank: () -> Unit = {
        val snap = hunterState.frozenBitmap
        if (snap != null && !snap.isRecycled && lastHuntCandidates.isNotEmpty() && !hunterState.isScoring) {
            hunterJob?.cancel()
            hunterJob = coroutineScope.launch {
                val salSnap = liveCoachAnalyzer.latestSaliencySnapshot()
                hunterState = hunterState.copy(isScoring = true, statusText = "Running AI Rank…")
                liveCoachAnalyzer.setPausedForIdeas(true)
                try {
                    val outcome = withContext(Dispatchers.IO) {
                        tournament.scoreAndRank(
                            baseBitmap = snap,
                            candidates = lastHuntCandidates,
                            saliency = salSnap?.values ?: FloatArray(0),
                            saliencyW = salSnap?.width ?: 0,
                            saliencyH = salSnap?.height ?: 0,
                            hasPortal = lastHuntHadPortal,
                            useMyStyle = hunterState.useMyStyle,
                            enableEmbeddingModel = true
                        )
                    }
                    hunterState = hunterState.copy(
                        isScoring = false,
                        statusText = null,
                        topCrops = outcome.ranked,
                        usedEmbeddingModel = outcome.usedEmbeddingModel
                    )
                    outcome.skippedReason?.let { reason ->
                        viewModel.showInfo(reason)
                    }
                } finally {
                    liveCoachAnalyzer.setPausedForIdeas(false)
                }
            }
        }
    }

    val startScout360: () -> Unit = {
        if (hunterState.mode != HunterMode.SCOUTING_360) {
            if (!rotationTracker.isAvailable) {
                viewModel.showError("3D rotation sensor unavailable on this device")
            } else {
                hunterJob?.cancel()
                hunterJob = coroutineScope.launch {
                    val useXFeat = tournament.hasSafeRamForEmbeddingModel()
                    val runner = if (useXFeat) {
                        xFeatRunner ?: XFeatRunner(context.applicationContext).also { xFeatRunner = it }
                    } else {
                        null
                    }
                    val keyframes = ArrayList<ScoutKeyframe>(6)
                    val maxZoom = viewModel.uiState.value.maxZoomRatio
                    hunterState = HunterUiState(mode = HunterMode.SCOUTING_360, scoutProgress = 0f, scoutKeyframeCount = 0)
                    val steps = 6
                    val stepDelay = 450L
                    for (i in 0 until steps) {
                        delay(stepDelay)
                        val bmp = withContext(Dispatchers.Default) {
                            liveCoachAnalyzer.captureLatestFrame(maxDimensionPx = 480)
                        }
                        val orient = rotationTracker.orientation.value
                        val salSnap = liveCoachAnalyzer.latestSaliencySnapshot()
                        val ds = viewModel.uiState.value.directorSnapshot
                        if (bmp != null) {
                            val kps = if (runner != null) {
                                withContext(Dispatchers.Default) { runner.extractKeypoints(bmp, maxKeypoints = 40) }
                            } else {
                                emptyList()
                            }
                            keyframes.add(
                                ScoutKeyframe(
                                    id = "kf_$i",
                                    bitmap512 = bmp,
                                    azimuthDeg = orient.azimuthDeg,
                                    pitchDeg = orient.pitchDeg,
                                    keypoints = kps,
                                    saliencyValues = salSnap?.values ?: FloatArray(0),
                                    saliencyW = salSnap?.width ?: 0,
                                    saliencyH = salSnap?.height ?: 0,
                                    hasPortal = ds.geometry.portal != null
                                )
                            )
                        }
                        hunterState = hunterState.copy(
                            scoutProgress = (i + 1).toFloat() / steps.toFloat(),
                            scoutKeyframeCount = keyframes.size
                        )
                    }

                    hunterState = hunterState.copy(isScoring = true)
                    val allPins = withContext(Dispatchers.Default) {
                        val scored = ArrayList<ScoutPin>()
                        for (kf in keyframes) {
                            val zoomCrops = CandidateCropGenerator.generateScoutZoomCrops(
                                baseId = kf.id,
                                hasPortal = kf.hasPortal,
                                maxZoomRatio = maxZoom
                            )
                            val outcome = tournament.scoreAndRank(
                                baseBitmap = kf.bitmap512,
                                candidates = zoomCrops,
                                saliency = kf.saliencyValues,
                                saliencyW = kf.saliencyW,
                                saliencyH = kf.saliencyH,
                                hasPortal = kf.hasPortal,
                                useMyStyle = false,
                                enableEmbeddingModel = false // Never load 440M LLM inside 6-keyframe sweep!
                            )
                            outcome.ranked.firstOrNull()?.let { winner ->
                                scored.add(
                                    ScoutPin(
                                        id = winner.id,
                                        label = winner.styleTag,
                                        tag = winner.styleTag,
                                        score = winner.score,
                                        zoomRatio = winner.zoomRatio,
                                        cropRect = winner.rect,
                                        azimuthDeg = kf.azimuthDeg,
                                        pitchDeg = kf.pitchDeg,
                                        referenceKeypoints = kf.keypoints
                                    )
                                )
                            }
                        }
                        // Spread top 3 pins across distinct angles when possible.
                        val sorted = scored.sortedByDescending { it.score }
                        val picked = ArrayList<ScoutPin>(3)
                        for (pin in sorted) {
                            if (picked.size >= 3) break
                            if (picked.none { abs(SpatialPinProjector.shortestAngleDeltaDeg(it.azimuthDeg, pin.azimuthDeg)) < 14f }) {
                                picked.add(pin)
                            }
                        }
                        if (picked.size < 3) {
                            for (pin in sorted) {
                                if (picked.size >= 3) break
                                if (picked.none { it.id == pin.id }) picked.add(pin)
                            }
                        }
                        picked
                    }
                    keyframes.forEach { if (!it.bitmap512.isRecycled) it.bitmap512.recycle() }
                    hunterState = if (allPins.isNotEmpty()) {
                        HunterUiState(mode = HunterMode.PINS_ACTIVE, pins = allPins)
                    } else {
                        HunterUiState(mode = HunterMode.IDLE)
                    }
                }
            }
        }
    }

    val clearPins: () -> Unit = {
        hunterJob?.cancel()
        xFeatRunner?.close()
        xFeatRunner = null
        hunterState = HunterUiState(mode = HunterMode.IDLE)
    }

    // Lifecycle-aware sensor, orientation, analyzer & CameraX cleanup.
    DisposableEffect(lifecycleOwner, levelSensorManager, rotationTracker, cameraController, liveCoachAnalyzer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    levelSensorManager.start()
                    rotationTracker.start()
                    cameraController.startOrientationTracking()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    levelSensorManager.stop()
                    rotationTracker.stop()
                    cameraController.stopOrientationTracking()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            levelSensorManager.start()
            rotationTracker.start()
            cameraController.startOrientationTracking()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            levelSensorManager.stop()
            rotationTracker.stop()
            cameraController.stopOrientationTracking()
            xFeatRunner?.close()
            xFeatRunner = null
            liveCoachAnalyzer.close()
            cameraController.release()
        }
    }

    // Rebind CameraX whenever the active lens changes.
    val initErrorText = stringResource(R.string.error_camera_init)
    LaunchedEffect(uiState.lensFacing, lifecycleOwner, previewView) {
        cameraController.bind(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            lensFacing = uiState.lensFacing,
            flashOption = uiState.flashOption,
            analyzer = liveCoachAnalyzer,
            onCapabilitiesReady = { capabilities ->
                viewModel.onCapabilitiesReady(capabilities)
            },
            onError = { error ->
                viewModel.showError(error.localizedMessage?.let { "$initErrorText: $it" } ?: initErrorText)
            }
        )
    }

    val lastThumbnail = rememberLastPhotoThumbnail(context, uiState.lastCapturedUri)
    val ghostGuideBitmap = rememberStyleBitmap(ideasState.activeGuidePhoto?.filePath)
    val blueprintBitmap = rememberBlueprintBitmap(ideasState.blueprintPhoto?.filePath)

    // Keep Lock-On Mission alignment updated from gyro (pins themselves project directly inside ShotHunterOverlay).
    LaunchedEffect(orientation, hunterState.mode, hunterState.activeMission?.id, uiState.zoomRatio) {
        if (hunterState.mode == HunterMode.MISSION) {
            val m = hunterState.activeMission ?: return@LaunchedEffect
            val zoomOk = abs(uiState.zoomRatio - m.targetZoomRatio) <= 0.18f
            val angleOk = if (m.isFrom360 && m.targetAzimuthDeg != null) {
                abs(SpatialPinProjector.shortestAngleDeltaDeg(orientation.azimuthDeg, m.targetAzimuthDeg)) < 7.5f
            } else {
                true
            }
            val nowLocked = zoomOk && angleOk
            if (nowLocked != m.isLocked) {
                if (nowLocked) {
                    rangefinderHaptics.update(
                        convergenceScore = 1f,
                        isLocked = true,
                        enabled = uiState.hapticsEnabled,
                        nowMs = SystemClock.elapsedRealtime()
                    )
                }
                hunterState = hunterState.copy(activeMission = m.copy(isLocked = nowLocked))
            }
        }
    }

    // Unified instant Auto-Capture across X-Ray LOCKED (350ms), Mission SHOT LOCKED (300ms), and Minimal Ready (450ms).
    LaunchedEffect(uiState.autoShutterEnabled) {
        if (!uiState.autoShutterEnabled) {
            autoCaptureGate.reset()
            viewModel.updateAutoShutterProgress(0f)
            return@LaunchedEffect
        }
        while (true) {
            val s = viewModel.uiState.value
            val missionLocked = hunterState.mode == HunterMode.MISSION && hunterState.activeMission?.isLocked == true
            val xrayLocked = hunterState.mode == HunterMode.IDLE &&
                s.hudMode == HudMode.X_RAY &&
                s.directorSnapshot.isFullyLocked
            val minimalReady = hunterState.mode == HunterMode.IDLE &&
                s.hudMode == HudMode.MINIMAL &&
                s.activeTip?.isReady == true
            val decision = autoCaptureGate.update(
                enabled = s.autoShutterEnabled && hunterState.mode != HunterMode.HUNT_FROZEN && hunterState.mode != HunterMode.SCOUTING_360,
                isCapturing = s.isCapturing,
                isMissionLocked = missionLocked,
                isXrayLocked = xrayLocked,
                isMinimalReady = minimalReady,
                nowMs = SystemClock.elapsedRealtime()
            )
            viewModel.updateAutoShutterProgress(decision.progress)
            if (decision.shouldCapture) {
                triggerCapture()
            }
            delay(50L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Full-screen CameraX preview with tap-to-focus + tap-to-lock subject gesture.
        AndroidView(
            factory = { previewView },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(cameraController, liveCoachAnalyzer) {
                    detectTapGestures { offset ->
                        val locked = if (viewModel.uiState.value.hudMode != HudMode.OFF) {
                            liveCoachAnalyzer.onTapAtScreen(
                                viewX = offset.x,
                                viewY = offset.y,
                                viewWidth = previewView.width.toFloat(),
                                viewHeight = previewView.height.toFloat()
                            )
                        } else {
                            false
                        }
                        cameraController.focusAt(offset.x, offset.y)
                        viewModel.onTapToFocus(offset.x, offset.y)
                        view.performHapticFeedback(
                            if (locked) HapticFeedbackConstants.VIRTUAL_KEY else HapticFeedbackConstants.CLOCK_TICK
                        )
                    }
                }
        )

        // Optional translucent My Style ghost photo overlay
        if (ghostGuideBitmap != null) {
            Image(
                bitmap = ghostGuideBitmap.asImageBitmap(),
                contentDescription = "My Style framing guide",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.28f)
            )
        }

        // Optional My Style Sobel contour blueprint overlay (transparent background)
        if (blueprintBitmap != null) {
            Image(
                bitmap = blueprintBitmap.asImageBitmap(),
                contentDescription = "My Style blueprint trace overlay",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(ideasState.blueprintOpacity.coerceIn(0.10f, 0.40f))
            )
        }

        // Rule-of-thirds overlay
        if (uiState.showGrid) {
            RuleOfThirdsGrid()
        }

        // 60 FPS gliding Leica/rangefinder Visual Director X-Ray HUD
        VisualDirectorHud(
            snapshot = uiState.directorSnapshot,
            hudMode = if (hunterState.mode == HunterMode.HUNT_FROZEN) HudMode.OFF else uiState.hudMode,
            levelMode = levelState.mode
        )

        // Milestone 5 Shot Hunter / 360 Room Scout / Live Lock-On Mission overlay
        val missionYawDelta = hunterState.activeMission?.targetAzimuthDeg?.let {
            SpatialPinProjector.shortestAngleDeltaDeg(orientation.azimuthDeg, it)
        } ?: 0f
        val missionPitchDelta = hunterState.activeMission?.targetPitchDeg?.let {
            SpatialPinProjector.shortestAngleDeltaDeg(orientation.pitchDeg, it)
        } ?: 0f
        ShotHunterOverlay(
            state = hunterState,
            orientation = orientation,
            currentZoomRatio = uiState.zoomRatio,
            yawDeltaDeg = missionYawDelta,
            pitchDeltaDeg = missionPitchDelta,
            onSelectCrop = { crop ->
                hunterJob?.cancel()
                hunterState.frozenBitmap?.let { if (!it.isRecycled) it.recycle() }
                hunterState = hunterState.copy(
                    mode = HunterMode.MISSION,
                    frozenBitmap = null,
                    activeMission = LockOnMission(
                        id = crop.id,
                        title = crop.label,
                        targetZoomRatio = crop.zoomRatio,
                        targetCropRect = crop.rect,
                        isFrom360 = false
                    )
                )
            },
            onDismissHunt = {
                hunterJob?.cancel()
                hunterState.frozenBitmap?.let { if (!it.isRecycled) it.recycle() }
                hunterState = HunterUiState(mode = HunterMode.IDLE)
            },
            onAiRank = runOptionalAiRank,
            onSelectPin = { pin ->
                hunterState = hunterState.copy(
                    mode = HunterMode.MISSION,
                    activeMission = LockOnMission(
                        id = pin.id,
                        title = pin.label,
                        targetZoomRatio = pin.zoomRatio,
                        targetCropRect = pin.cropRect,
                        targetAzimuthDeg = pin.azimuthDeg,
                        targetPitchDeg = pin.pitchDeg,
                        isFrom360 = true
                    )
                )
            },
            onClearPins = clearPins,
            onMatchZoom = { ratio ->
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                cameraController.setZoomRatio(ratio)?.let { applied ->
                    viewModel.onZoomRatioChanged(applied)
                }
            },
            onCancelMission = {
                hunterState = if (hunterState.pins.isNotEmpty()) {
                    hunterState.copy(mode = HunterMode.PINS_ACTIVE, activeMission = null)
                } else {
                    HunterUiState(mode = HunterMode.IDLE)
                }
            }
        )

        // Horizon / Flat-lay level indicator
        if (uiState.showLevel) {
            LevelIndicator(levelState = levelState)
        }

        // Focus ring overlay
        FocusReticleOverlay(focusIndicator = uiState.focusIndicator)

        // Brief shutter flash feedback
        ShutterFlashOverlay(flashTick = uiState.shutterFlashTick)

        // Top controls bar + Coach mode strip + compact HUD/Peak/Haptics strip
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TopControlBar(
                uiState = uiState,
                hasLevelSensor = levelSensorManager.isSensorAvailable,
                onToggleFlash = {
                    val next = viewModel.toggleFlash()
                    cameraController.setFlashOption(next)
                },
                onToggleGrid = { viewModel.toggleGrid() },
                onToggleLevel = { viewModel.toggleLevel() },
                onToggleAutoShutter = {
                    val turningOn = !uiState.autoShutterEnabled
                    viewModel.toggleAutoShutter()
                    viewModel.showInfo(if (turningOn) autoShutterOnText else autoShutterOffText)
                },
                onOpenStockCamera = {
                    if (!openStockCamera(context)) {
                        viewModel.showError(noStockCameraText)
                    }
                }
            )

            CoachModeSelector(
                selectedMode = uiState.coachMode,
                onSelectMode = { mode ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    viewModel.selectCoachMode(mode)
                }
            )

            // Minimal rangefinder toggles: X-Ray/Minimal/Off | Peak | Haptics
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = CameraSurface,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .border(
                            1.dp,
                            if (uiState.hudMode == HudMode.X_RAY) CameraCyan.copy(alpha = 0.65f)
                            else Color.White.copy(alpha = 0.22f),
                            RoundedCornerShape(999.dp)
                        )
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            viewModel.cycleHudMode()
                        }
                ) {
                    Text(
                        text = uiState.hudMode.label,
                        color = if (uiState.hudMode == HudMode.OFF) Color.White.copy(alpha = 0.55f) else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                val peakActive = uiState.peakShutterEnabled && (uiState.coachMode.usesFaceModel || uiState.coachMode.usesPoseModel)
                Surface(
                    color = CameraSurface,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .border(
                            1.dp,
                            if (peakActive) CameraEmerald.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.20f),
                            RoundedCornerShape(999.dp)
                        )
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            viewModel.togglePeakShutter()
                        }
                ) {
                    Text(
                        text = if (uiState.isWaitingPeakShutter) "Peak…" else "Peak",
                        color = if (peakActive) CameraEmerald else Color.White.copy(alpha = 0.55f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Surface(
                    color = CameraSurface,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .border(
                            1.dp,
                            if (uiState.hapticsEnabled) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.14f),
                            RoundedCornerShape(999.dp)
                        )
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            viewModel.toggleHaptics()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Vibration,
                            contentDescription = "Toggle haptics",
                            tint = if (uiState.hapticsEnabled) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                // Clear labeled Auto-Capture toggle pill
                Surface(
                    color = CameraSurface,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .border(
                            1.dp,
                            if (uiState.autoShutterEnabled) CameraAmber.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.20f),
                            RoundedCornerShape(999.dp)
                        )
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            val turningOn = !uiState.autoShutterEnabled
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            viewModel.toggleAutoShutter()
                            viewModel.showInfo(if (turningOn) autoShutterOnText else autoShutterOffText)
                        }
                ) {
                    Text(
                        text = if (uiState.autoShutterEnabled) "Auto ON" else "Auto",
                        color = if (uiState.autoShutterEnabled) CameraAmber else Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                // 1-tap ? visual guide explaining every line, box, and dot
                Surface(
                    color = CameraSurface,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .border(1.dp, CameraCyan.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            showHudLegend = true
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.HelpOutline,
                            contentDescription = "HUD guide",
                            tint = CameraCyan,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        // Bottom controls column (status/micro-pill + 1-tap zoom chip + Coach Me + exposure slider + shutter row)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(
                visible = uiState.message != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                uiState.message?.let { message ->
                    val isToastNeutral = message == autoShutterOnText || message == autoShutterOffText
                    Surface(
                        color = if (uiState.isErrorMessage && !isToastNeutral) {
                            Color(0xDD991B1B)
                        } else {
                            Color(0xCC0F172A)
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Text(
                            text = message,
                            color = if (uiState.isErrorMessage && !isToastNeutral) {
                                Color.White
                            } else {
                                CameraEmerald
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Minimal 2–3 word micro-pill in X-Ray mode (with 1-tap Zoom action), or classic tip pill in Minimal mode.
            val ds = uiState.directorSnapshot
            val suggestedZoom = ds.attention.distraction?.suggestedZoomRatio
                ?: ds.targetGuide?.suggestedZoomRatio
            val chipLabel = ds.activeChipLabel
            if (uiState.hudMode == HudMode.X_RAY && chipLabel != null) {
                val isZoomChip = suggestedZoom != null && chipLabel.startsWith("Zoom")
                val accent = when {
                    ds.isFullyLocked || chipLabel == "LEVEL WALLS" -> CameraEmerald
                    chipLabel == "PORTAL" -> CameraCyan
                    else -> Color.White
                }
                Surface(
                    color = Color(0xCC0D1117),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .then(
                            if (isZoomChip) {
                                Modifier.clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                    val applied = cameraController.setZoomRatio(suggestedZoom)
                                    if (applied != null) {
                                        viewModel.onZoomRatioChanged(applied)
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (isZoomChip) {
                            Icon(
                                imageVector = Icons.Outlined.ZoomIn,
                                contentDescription = null,
                                tint = CameraEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = chipLabel,
                            color = accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.4.sp
                        )
                    }
                }
            } else if (uiState.hudMode == HudMode.MINIMAL && uiState.coachEnabled) {
                LiveCoachTipPill(
                    tip = uiState.activeTip,
                    autoShutterEnabled = uiState.autoShutterEnabled,
                    autoShutterProgress = uiState.autoShutterProgress,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            // Compact Blueprint opacity slider (10%–40%, default 20%) + 1-tap clear when tracing
            if (ideasState.blueprintPhoto != null) {
                Surface(
                    color = CameraSurface,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .padding(bottom = 6.dp)
                        .border(1.dp, CameraCyan.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Trace ${(ideasState.blueprintOpacity * 100f).roundToInt()}%",
                            color = CameraCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Slider(
                            value = ideasState.blueprintOpacity,
                            onValueChange = { v ->
                                ideasState = ideasState.copy(blueprintOpacity = v.coerceIn(0.10f, 0.40f))
                            },
                            valueRange = 0.10f..0.40f,
                            colors = SliderDefaults.colors(
                                thumbColor = CameraCyan,
                                activeTrackColor = CameraCyan,
                                inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier.width(120.dp)
                        )
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear blueprint",
                            tint = Color.White,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { ideasState = ideasState.copy(blueprintPhoto = null) }
                        )
                    }
                }
            }

            // Visible Shot Hunter row: Find Shots | 360° Scout | Style (no hidden long-press!)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Surface(
                    color = CameraSurface,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .border(1.dp, CameraEmerald.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            startInstantHunt()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Explore,
                            contentDescription = null,
                            tint = CameraEmerald,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Find Shots",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    color = CameraSurface,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .border(1.dp, CameraCyan.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            startScout360()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ViewInAr,
                            contentDescription = null,
                            tint = CameraCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "360° Scout",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    color = CameraSurface,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            ideasState = ideasState.copy(
                                isVisible = true,
                                modelInfo = ideasCoordinator.currentModelInfo(),
                                stylePhotos = ideasCoordinator.listStylePhotos()
                            )
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = CameraCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Style",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (ideasState.activeGuidePhoto != null) {
                    Surface(
                        color = Color(0xCC0F172A),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                ideasState = ideasState.copy(activeGuidePhoto = null)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Guide",
                                color = CameraEmerald,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Hide guide",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            if (uiState.supportsExposureCompensation) {
                ExposureSliderBar(
                    uiState = uiState,
                    onExposureChange = { index ->
                        viewModel.setExposureIndex(index)
                        cameraController.setExposureIndex(index)
                    },
                    onReset = {
                        viewModel.resetExposure()
                        cameraController.setExposureIndex(0)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            BottomCaptureBar(
                isCapturing = uiState.isCapturing,
                autoShutterEnabled = uiState.autoShutterEnabled,
                autoShutterProgress = uiState.autoShutterProgress,
                lastCapturedUri = uiState.lastCapturedUri,
                lastThumbnail = lastThumbnail,
                switchIconAngle = switchIconAngle,
                onOpenLastPhoto = { uri -> openInGallery(context, uri) },
                onShutterClick = triggerCapture,
                onSwitchCamera = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    cameraSwitchRotation += 180f
                    viewModel.switchCamera()
                }
            )
        }

        if (showHudLegend) {
            HudLegendSheet(onDismiss = { showHudLegend = false })
        }

        if (ideasState.isVisible) {
            ShotIdeasSheet(
                state = ideasState,
                onDismiss = {
                    ideasState = ideasState.copy(isVisible = false)
                },
                onSelectSourceMode = { mode ->
                    ideasState = ideasState.copy(
                        sourceMode = mode,
                        errorText = null
                    )
                },
                onImportModelClick = {
                    modelPickerLauncher.launch(arrayOf("*/*"))
                },
                onRunCoachMe = runCoachMe,
                onPickStylePhotos = {
                    stylePickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onRemoveStylePhoto = { id ->
                    val updated = ideasCoordinator.removeStylePhoto(id)
                    ideasState = ideasState.copy(
                        stylePhotos = updated,
                        activeGuidePhoto = ideasState.activeGuidePhoto?.takeIf { it.id != id },
                        blueprintPhoto = ideasState.blueprintPhoto?.takeIf { it.id != id }
                    )
                },
                onClearStylePhotos = {
                    ideasCoordinator.clearStylePhotos()
                    ideasState = ideasState.copy(
                        stylePhotos = emptyList(),
                        activeGuidePhoto = null,
                        blueprintPhoto = null,
                        lastResult = null
                    )
                },
                onToggleGuidePhoto = { photo ->
                    ideasState = ideasState.copy(
                        activeGuidePhoto = photo,
                        isVisible = if (photo != null) false else ideasState.isVisible
                    )
                },
                onSelectBlueprintPhoto = { photo ->
                    ideasState = ideasState.copy(
                        blueprintPhoto = photo,
                        isVisible = if (photo != null) false else ideasState.isVisible
                    )
                }
            )
        }
    }
}

@Composable
private fun TopControlBar(
    uiState: CameraUiState,
    hasLevelSensor: Boolean,
    onToggleFlash: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleLevel: () -> Unit,
    onToggleAutoShutter: () -> Unit,
    onOpenStockCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CameraSurface,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val flashIcon = when (uiState.flashOption) {
                FlashOption.OFF -> Icons.Outlined.FlashOff
                FlashOption.ON -> Icons.Outlined.FlashOn
                FlashOption.AUTO -> Icons.Outlined.FlashAuto
            }
            val flashTint = when {
                !uiState.hasFlashUnit -> Color.White.copy(alpha = 0.30f)
                uiState.flashOption == FlashOption.OFF -> Color.White
                else -> CameraAmber
            }
            ControlIconButton(
                icon = flashIcon,
                contentDescription = "${stringResource(R.string.cd_flash)}: ${uiState.flashOption.label}",
                tint = flashTint,
                enabled = uiState.hasFlashUnit,
                onClick = onToggleFlash
            )

            ControlIconButton(
                icon = if (uiState.showGrid) Icons.Outlined.GridOn else Icons.Outlined.GridOff,
                contentDescription = stringResource(R.string.cd_grid),
                tint = if (uiState.showGrid) CameraEmerald else Color.White.copy(alpha = 0.78f),
                onClick = onToggleGrid
            )

            if (hasLevelSensor) {
                ControlIconButton(
                    icon = Icons.Outlined.ScreenRotationAlt,
                    contentDescription = stringResource(R.string.cd_level),
                    tint = if (uiState.showLevel) CameraEmerald else Color.White.copy(alpha = 0.78f),
                    onClick = onToggleLevel
                )
            }

            ControlIconButton(
                icon = if (uiState.autoShutterEnabled) Icons.Outlined.Timer else Icons.Outlined.TimerOff,
                contentDescription = stringResource(R.string.cd_auto_shutter),
                tint = if (uiState.autoShutterEnabled) CameraAmber else Color.White.copy(alpha = 0.78f),
                onClick = onToggleAutoShutter
            )

            Spacer(
                modifier = Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(Color.White.copy(alpha = 0.2f))
            )

            ControlIconButton(
                icon = Icons.Outlined.CameraAlt,
                contentDescription = stringResource(R.string.cd_stock_camera),
                tint = Color.White,
                onClick = onOpenStockCamera
            )
        }
    }
}

@Composable
private fun ControlIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(44.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun ExposureSliderBar(
    uiState: CameraUiState,
    onExposureChange: (Int) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CameraSurface,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Exposure,
                contentDescription = null,
                tint = if (uiState.exposureIndex == 0) Color.White.copy(alpha = 0.75f) else CameraAmber,
                modifier = Modifier.size(18.dp)
            )
            Slider(
                value = uiState.exposureIndex.toFloat(),
                onValueChange = { onExposureChange(it.roundToInt()) },
                valueRange = uiState.exposureMinIndex.toFloat()..uiState.exposureMaxIndex.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = if (uiState.exposureIndex == 0) Color.White else CameraAmber,
                    activeTrackColor = CameraAmber,
                    inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
            )
            val evLabel = String.format(Locale.US, "%+.1f", uiState.exposureEv)
            Text(
                text = if (uiState.exposureIndex == 0) "0.0" else evLabel,
                color = if (uiState.exposureIndex == 0) Color.White.copy(alpha = 0.85f) else CameraAmber,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onReset)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun BottomCaptureBar(
    isCapturing: Boolean,
    autoShutterEnabled: Boolean,
    autoShutterProgress: Float,
    lastCapturedUri: Uri?,
    lastThumbnail: Bitmap?,
    switchIconAngle: Float,
    onOpenLastPhoto: (Uri) -> Unit,
    onShutterClick: () -> Unit,
    onSwitchCamera: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Last photo thumbnail button
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(CameraSurface)
                .border(1.5.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                .clickable(enabled = lastCapturedUri != null) {
                    lastCapturedUri?.let(onOpenLastPhoto)
                },
            contentAlignment = Alignment.Center
        ) {
            if (lastThumbnail != null) {
                Image(
                    bitmap = lastThumbnail.asImageBitmap(),
                    contentDescription = stringResource(R.string.cd_last_photo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.PhotoLibrary,
                    contentDescription = stringResource(R.string.cd_last_photo),
                    tint = Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Tactile Shutter button with optional auto-shutter progress ring
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val buttonScale by animateFloatAsState(
            targetValue = if (isPressed) 0.90f else 1.0f,
            label = "shutterScale"
        )
        val animatedSweep by animateFloatAsState(
            targetValue = if (autoShutterEnabled) autoShutterProgress * 360f else 0f,
            label = "autoShutterArc"
        )

        Box(
            modifier = Modifier
                .size(84.dp)
                .scale(buttonScale),
            contentAlignment = Alignment.Center
        ) {
            if (animatedSweep > 1f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawArc(
                        color = CameraEmerald,
                        startAngle = -90f,
                        sweepAngle = animatedSweep,
                        useCenter = false,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(74.dp)
                    .border(
                        width = 4.dp,
                        color = if (animatedSweep > 1f) CameraEmerald.copy(alpha = 0.55f) else Color.White,
                        shape = CircleShape
                    )
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(if (isCapturing) Color.White.copy(alpha = 0.65f) else Color.White)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = !isCapturing,
                        onClick = onShutterClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isCapturing) {
                    CircularProgressIndicator(
                        color = Color.Black,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // Front/Back camera switch button
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(CameraSurface)
                .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                .clickable(onClick = onSwitchCamera),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.FlipCameraAndroid,
                contentDescription = stringResource(R.string.cd_switch_camera),
                tint = Color.White,
                modifier = Modifier
                    .size(24.dp)
                    .rotate(switchIconAngle)
            )
        }
    }
}

@Composable
private fun CameraPermissionScreen(
    showSettingsButton: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        color = Color.Black,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Outlined.CameraAlt,
                contentDescription = null,
                tint = CameraEmerald,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.permission_title),
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.permission_body),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(28.dp))
            Button(
                onClick = if (showSettingsButton) onOpenSettings else onRequestPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CameraEmerald,
                    contentColor = Color(0xFF052E16)
                ),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = stringResource(
                        if (showSettingsButton) R.string.permission_settings else R.string.permission_grant
                    ),
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun rememberLastPhotoThumbnail(context: Context, uri: Uri?): Bitmap? {
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri) {
        bitmap = if (uri == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { decodeThumbnail(context, uri, targetSizePx = 160) }.getOrNull()
            }
        }
    }
    return bitmap
}

private fun decodeThumbnail(context: Context, uri: Uri, targetSizePx: Int): Bitmap? {
    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, boundsOpts)
    } ?: return null

    var sampleSize = 1
    while (boundsOpts.outWidth / sampleSize > targetSizePx * 2 &&
        boundsOpts.outHeight / sampleSize > targetSizePx * 2
    ) {
        sampleSize *= 2
    }

    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
    }
}

private fun openStockCamera(context: Context): Boolean {
    val stillIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (stillIntent.resolveActivity(context.packageManager) != null) {
        return try {
            context.startActivity(stillIntent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    val fallbackIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return try {
        context.startActivity(fallbackIntent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

private fun openInGallery(context: Context, uri: Uri) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "image/jpeg")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Ignore if no viewer app exists
    }
}
