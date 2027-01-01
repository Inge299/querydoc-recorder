package com.querydoc.lecturerecorder

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.app.NotificationManagerCompat
import androidx.core.view.WindowCompat
import com.querydoc.lecturerecorder.data.remote.ApiClient
import com.querydoc.lecturerecorder.data.remote.ApiResult
import com.querydoc.lecturerecorder.data.remote.StudyGroupSummary
import com.querydoc.lecturerecorder.diagnostics.Analytics
import com.querydoc.lecturerecorder.diagnostics.CrashReporter
import com.querydoc.lecturerecorder.media.FolderImport
import com.querydoc.lecturerecorder.ui.ConspectReaderScreen
import com.querydoc.lecturerecorder.ui.GroupLibraryScreen
import com.querydoc.lecturerecorder.ui.ConspectsScreen
import com.querydoc.lecturerecorder.ui.IntroScreen
import com.querydoc.lecturerecorder.ui.LegalScreen
import com.querydoc.lecturerecorder.ui.LoginScreen
import com.querydoc.lecturerecorder.ui.MaterialsScreen
import com.querydoc.lecturerecorder.ui.MiniPlayer
import com.querydoc.lecturerecorder.ui.NotificationsScreen
import com.querydoc.lecturerecorder.ui.OnboardingScreen
import com.querydoc.lecturerecorder.ui.SupportScreen
import com.querydoc.lecturerecorder.ui.PlansScreen
import com.querydoc.lecturerecorder.ui.RecoveryScreen
import com.querydoc.lecturerecorder.ui.RegisterScreen
import com.querydoc.lecturerecorder.ui.RecorderScreen
import com.querydoc.lecturerecorder.ui.RecorderViewModel
import com.querydoc.lecturerecorder.ui.SettingsScreen
import com.querydoc.lecturerecorder.work.AdminAlertsScheduler
import com.querydoc.lecturerecorder.work.CleanupScheduler
import com.querydoc.lecturerecorder.data.local.LocalAccountStore
import com.querydoc.lecturerecorder.work.ConspectCache
import com.querydoc.lecturerecorder.work.ConspectScheduler
import com.querydoc.lecturerecorder.work.UploadScheduler
import com.querydoc.lecturerecorder.work.StudyPlanScheduler
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: RecorderViewModel by viewModels()
    private val pendingConspectSessionId = mutableStateOf<String?>(null)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        viewModel.onPermissionResult(result)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashReporter.install(applicationContext)
        CrashReporter.flush(applicationContext)
        pendingConspectSessionId.value = intent?.getStringExtra(EXTRA_CONSPECT_SESSION_ID)
        WindowCompat.setDecorFitsSystemWindows(window, true)

        setContent {
            val api = remember { ApiClient(applicationContext) }
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> viewModel.onAppForeground()
                        Lifecycle.Event.ON_STOP -> viewModel.onAppBackground()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    viewModel.onAppBackground()
                }
            }
            val recorderState by viewModel.state.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            val onboardingPrefs = remember { applicationContext.getSharedPreferences("onboarding", MODE_PRIVATE) }
            var loggedIn by remember { mutableStateOf(api.hasSession()) }
            var isMinor by remember { mutableStateOf(false) }
            var onboardingDone by rememberSaveable { mutableStateOf(onboardingPrefs.getBoolean("done", false)) }
            var showRegister by rememberSaveable { mutableStateOf(false) }
            var showRecovery by rememberSaveable { mutableStateOf(false) }
            var showLegal by rememberSaveable { mutableStateOf(false) }
            var introVisible by rememberSaveable { mutableStateOf(true) }
            var permissionsRequested by remember { mutableStateOf(false) }
            var restoreAttempted by remember { mutableStateOf(false) }
            var showConspects by rememberSaveable { mutableStateOf(false) }
            var showMaterials by rememberSaveable { mutableStateOf(true) }
            var showSettings by rememberSaveable { mutableStateOf(false) }
            var showPlans by rememberSaveable { mutableStateOf(false) }
            var showNotifications by rememberSaveable { mutableStateOf(false) }
            var showSupport by rememberSaveable { mutableStateOf(false) }
            var groupLibraryGroup by remember { mutableStateOf<StudyGroupSummary?>(null) }
            var showImportSource by rememberSaveable { mutableStateOf(false) }
            var readerOnAudioTab by remember { mutableStateOf(false) }
            var unreadNotifications by remember { mutableStateOf(0) }
            var readerSession by rememberSaveable { mutableStateOf<String?>(null) }
            var readerMarkdown by rememberSaveable { mutableStateOf<String?>(null) }
            var readerSourceType by rememberSaveable { mutableStateOf("") }
            val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
                if (uris.isNotEmpty()) {
                    viewModel.startImports(uris)
                    showSettings = false
                    showPlans = false
                    showConspects = false
                    showNotifications = false
                    showSupport = false
                    readerSession = null
                }
            }
            val folderImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
                if (treeUri != null) {
                    val requests = FolderImport.collect(applicationContext, treeUri)
                    if (requests.isEmpty()) {
                        Toast.makeText(applicationContext, "В папке нет поддерживаемых файлов", Toast.LENGTH_SHORT).show()
                    } else {
                        viewModel.startImportRequests(requests)
                        showSettings = false
                        showPlans = false
                        showConspects = false
                        showNotifications = false
                        showSupport = false
                        readerSession = null
                    }
                }
            }
            LaunchedEffect(Unit) {
                delay(1600)
                introVisible = false
            }
            LaunchedEffect(introVisible, loggedIn) {
                if (!introVisible && !restoreAttempted) {
                    restoreAttempted = true
                    if (!loggedIn && api.restoreSession()) loggedIn = true
                }
                if (!introVisible && loggedIn) {
                    Analytics.track(applicationContext, "app_open")
                    if (!viewModel.state.value.isRecording) {
                        NotificationManagerCompat.from(applicationContext).cancelAll()
                    }
                    if (pendingConspectSessionId.value.isNullOrBlank()) {
                        val latestConspect = ConspectScheduler.consumeLatestUnseen(applicationContext)
                        if (latestConspect != null) pendingConspectSessionId.value = latestConspect
                    }
                    UploadScheduler.enqueue(applicationContext)
                    CleanupScheduler.enqueue(applicationContext)
                    AdminAlertsScheduler.schedule(applicationContext)
                    if (!permissionsRequested && onboardingDone) {
                        permissionsRequested = true
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.RECORD_AUDIO,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ),
                        )
                    }
                }
            }
            val requestedConspect = pendingConspectSessionId.value
            LaunchedEffect(requestedConspect, introVisible, loggedIn) {
                if (!introVisible && loggedIn && !requestedConspect.isNullOrBlank()) {
                    pendingConspectSessionId.value = null
                    readerMarkdown = ConspectCache.get(applicationContext, requestedConspect, LocalAccountStore.current(applicationContext))
                    readerSession = requestedConspect
                }
            }
            val screen = when {
                introVisible -> "intro"
                !loggedIn && showRegister -> "register"
                !loggedIn && showRecovery -> "recovery"
                !loggedIn -> "login"
                !onboardingDone -> "onboarding"
                showLegal -> "legal"
                groupLibraryGroup != null -> "groupLibrary"
                readerSession != null -> "reader"
                showPlans -> "plans"
                showSupport -> "support"
                showNotifications -> "notifications"
                showSettings -> "settings"
                showConspects -> "conspects"
                showMaterials -> "materials"
                else -> "recorder"
            }
            LaunchedEffect(showConspects, readerSession) {
                if (showConspects || readerSession != null) {
                    NotificationManagerCompat.from(applicationContext).cancelAll()
                }
            }
            BackHandler(enabled = readerSession != null) {
                readerSession = null
                readerMarkdown = null
            }
            BackHandler(enabled = showRegister || showRecovery) {
                showRegister = false
                showRecovery = false
            }
            BackHandler(enabled = showLegal) {
                showLegal = false
            }
            BackHandler(enabled = showPlans) {
                showPlans = false
            }
            BackHandler(enabled = showNotifications) {
                showNotifications = false
            }
            BackHandler(enabled = showSupport) {
                showSupport = false
            }
            BackHandler(enabled = groupLibraryGroup != null) {
                groupLibraryGroup = null
            }
            BackHandler(enabled = showSettings) {
                showSettings = false
            }
            BackHandler(enabled = readerSession == null && showConspects) {
                showConspects = false
            }
            LaunchedEffect(recorderState.paywallRequested) {
                if (recorderState.paywallRequested) {
                    showPlans = true
                    viewModel.dismissPaywall()
                }
            }
            LaunchedEffect(loggedIn, showNotifications) {
                if (loggedIn) {
                    when (val inbox = api.notifications()) {
                        is ApiResult.Ok -> unreadNotifications = inbox.value.unread
                        is ApiResult.Failure -> Unit
                    }
                }
            }
            LaunchedEffect(loggedIn) {
                if (loggedIn) {
                    when (val account = api.me()) {
                        is ApiResult.Ok -> isMinor = account.value.isMinor
                        is ApiResult.Failure -> Unit
                    }
                } else {
                    isMinor = false
                }
            }
            LaunchedEffect(isMinor) {
                if (isMinor) showImportSource = false
                viewModel.setMinorStatus(isMinor)
            }
            LaunchedEffect(showSettings, showConspects, readerSession) {
                if (!showSettings && !showConspects && readerSession == null) {
                    viewModel.refreshRecordings()
                }
            }
            LaunchedEffect(loggedIn, onboardingDone) {
                if (loggedIn && onboardingDone) {
                    viewModel.refreshUsage()
                    StudyPlanScheduler.schedule(applicationContext)
                }
            }
            LaunchedEffect(screen) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = screen != "intro"
                controller.isAppearanceLightNavigationBars = false
            }
            LaunchedEffect(screen) {
                if (screen != "recorder") return@LaunchedEffect
                while (true) {
                    delay(10_000L)
                    viewModel.refreshRecordings()
                    if (!viewModel.state.value.isRecording) {
                        NotificationManagerCompat.from(applicationContext).cancelAll()
                    }
                }
            }
            val showBottomNav = screen == "materials" || screen == "recorder" || screen == "settings"
            val showMiniPlayer = !introVisible && loggedIn &&
                recorderState.currentPlaybackItemId != null &&
                !(screen == "reader" && readerOnAudioTab)
            MaterialTheme {
                Surface {
                    if (showImportSource) {
                AlertDialog(
                    onDismissRequest = { showImportSource = false },
                    title = { Text("Импорт лекций") },
                    text = { Text("Выберите один или несколько файлов либо папку с лекциями. Название папки станет предметом.") },
                    confirmButton = {
                        TextButton(onClick = {
                            showImportSource = false
                            importLauncher.launch(
                                arrayOf(
                                    "audio/*", "video/*", "application/pdf", "text/plain",
                                    "text/markdown",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                ),
                            )
                        }) { Text("Файлы") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            showImportSource = false
                            folderImportLauncher.launch(null)
                        }) { Text("Папку") }
                    },
                )
            }
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) {
                    Crossfade(
                        targetState = screen,
                        modifier = Modifier.fillMaxSize(),
                        animationSpec = tween(360),
                        label = "querydoc-root",
                    ) { target ->
                        when (target) {
                            "intro" -> IntroScreen()
                            "recorder" -> RecorderScreen(
                            state = viewModel.state,
                            onStartRecording = viewModel::startRecording,
                            onToggleFarLecturerMode = viewModel::toggleFarLecturerMode,
                            onSetPauseOnInterruptions = viewModel::setPauseOnInterruptions,
                            onSetEnvironmentProfile = viewModel::setEnvironmentProfile,
                            onSetRecognitionLanguage = viewModel::setRecognitionLanguage,
                            onLogout = { scope.launch { api.logout(); loggedIn = false } },
                            onPauseOrResumeRecording = viewModel::pauseOrResumeRecording,
                            onStopRecording = viewModel::stopRecording,
                            onPlayRecording = viewModel::playRecordingById,
                            onPausePlaybackForItem = viewModel::pausePlaybackForItem,
                            onStopPlaybackForItem = viewModel::stopPlaybackForItem,
                            onSeekRecording = viewModel::seekPlaybackPosition,
                            onDeleteRecordings = viewModel::deleteRecordings,
                            onBrightnessRequested = ::applyScreenBrightness,
                            onRequestConspect = viewModel::requestConspect,
                            onDismissConspect = viewModel::dismissConspect,
                            onOpenConspects = { showMaterials = true; showConspects = true },
                            onRefreshUsage = viewModel::refreshUsage,
                            onOpenPlans = { showPlans = true },
                            onOpenImport = { showImportSource = true },
                            onDismissImport = viewModel::clearImportState,
                            onOpenConspect = { readerSession = it },
                            isMinor = isMinor,
                        )
                            "legal" -> LegalScreen(onBack = { showLegal = false })
                            "materials" -> MaterialsScreen(
                                api = api,
                                showBack = false,
                                onBack = { showMaterials = false },
                                onOpenConspects = { showConspects = true },
                                onOpenGroup = { groupLibraryGroup = it },
                            )
                            "settings" -> SettingsScreen(
                                api = api,
                                farLecturerMode = recorderState.farLecturerMode,
                                environmentProfile = recorderState.environmentProfile,
                                pauseOnInterruptions = recorderState.pauseOnInterruptions,
                                pauseAudioOnLeave = recorderState.pauseAudioOnLeave,
                                recognitionLanguage = recorderState.recognitionLanguage,
                                maxRecordingMinutes = recorderState.maxRecordingMinutes,
                                onSetMaxRecordingMinutes = viewModel::setMaxRecordingMinutes,
                                audioRetentionDays = recorderState.audioRetentionDays,
                                audioStorageLimitGb = recorderState.audioStorageLimitGb,
                                storageDays = recorderState.storageDays,
                                onSetAudioRetentionDays = viewModel::setAudioRetentionDays,
                                onSetAudioStorageLimitGb = viewModel::setAudioStorageLimitGb,
                                onClearLocalAudio = viewModel::clearLocalAudioCache,
                                onToggleFarLecturerMode = viewModel::toggleFarLecturerMode,
                                onSetPauseOnInterruptions = viewModel::setPauseOnInterruptions,
                                onSetPauseAudioOnLeave = viewModel::setPauseAudioOnLeave,
                                onSetEnvironmentProfile = viewModel::setEnvironmentProfile,
                                onSetRecognitionLanguage = viewModel::setRecognitionLanguage,
                                onOpenLegal = { showLegal = true },
                                onOpenPlans = { showPlans = true },
                                onOpenNotifications = { showNotifications = true },
                                onOpenSupport = { showSupport = true },
                                onOpenGroup = { groupLibraryGroup = it },
                                onDeleteAccount = { password, callback ->
                                    scope.launch {
                                        when (val result = api.deleteAccount(password)) {
                                            is ApiResult.Ok -> {
                                                viewModel.clearLocalData()
                                                callback(true, "")
                                            }
                                            is ApiResult.Failure -> callback(false, result.message)
                                        }
                                    }
                                },
                                onLogout = {
                                    showSettings = false
                                    scope.launch { api.logout(); loggedIn = false }
                                },
                                onBack = { showSettings = false },
                                showBack = false,
                            )
                            "support" -> SupportScreen(
                                api = api,
                                onBack = { showSupport = false },
                            )
                            "notifications" -> NotificationsScreen(
                                api = api,
                                onBack = { showNotifications = false },
                                onOpenPlans = { showNotifications = false; showPlans = true },
                                onUnreadChanged = { unreadNotifications = it },
                                onOpenSupport = { showNotifications = false; showSupport = true },
                            )
                            "plans" -> PlansScreen(
                                api = api,
                                onBack = { showPlans = false },
                                onChanged = { viewModel.refreshUsage() },
                            )
                            "conspects" -> ConspectsScreen(
                                api = api,
                                onDeleteLocalPackage = viewModel::deleteLocalPackage,
                                onBack = { showConspects = false },
                                onOpen = { summary ->
                                    readerMarkdown = summary.markdown
                                    readerSourceType = summary.sourceType
                                    readerSession = summary.sessionId
                                },
                            )
                            "groupLibrary" -> GroupLibraryScreen(
                                api = api,
                                group = groupLibraryGroup ?: StudyGroupSummary(
                                    id = "",
                                    name = "",
                                    role = "",
                                    memberCount = 0,
                                    inviteCode = "",
                                ),
                                onBack = { groupLibraryGroup = null },
                            )
                            "reader" -> ConspectReaderScreen(
                                api = api,
                                sessionId = readerSession.orEmpty(),
                                initialMarkdown = readerMarkdown,
                                sourceType = readerSourceType,
                                playerState = recorderState,
                                pauseAudioOnLeave = recorderState.pauseAudioOnLeave,
                                onPlay = viewModel::playRecordingById,
                                onPause = viewModel::pausePlaybackForItem,
                                onStop = viewModel::stopPlaybackForItem,
                                onSeek = viewModel::seekPlaybackPosition,
                                onPrepareAudio = viewModel::ensureAudioSession,
                                onAudioTabChanged = { readerOnAudioTab = it },
                                onBack = {
                                    readerOnAudioTab = false
                                    readerSession = null
                                    readerMarkdown = null
                                    readerSourceType = ""
                                },
                            )
                            "onboarding" -> OnboardingScreen(
                                onFinish = {
                                    onboardingPrefs.edit().putBoolean("done", true).apply()
                                    onboardingDone = true
                                    Analytics.track(applicationContext, "onboarding_complete")
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.RECORD_AUDIO,
                                            Manifest.permission.POST_NOTIFICATIONS,
                                        ),
                                    )
                                },
                            )
                            "register" -> RegisterScreen(
                                api = api,
                                onBack = { showRegister = false },
                                onCompleted = {
                                    showRegister = false
                                    loggedIn = true
                                },
                            )
                            "recovery" -> RecoveryScreen(
                                api = api,
                                onBack = { showRecovery = false },
                                onCompleted = {
                                    showRecovery = false
                                    Toast.makeText(applicationContext, "Пароль изменён. Войдите снова.", Toast.LENGTH_LONG).show()
                                },
                            )
                            else -> LoginScreen(
                                api = api,
                                onLoggedIn = { loggedIn = true },
                                onRegister = { showRegister = true },
                                onRecover = { showRecovery = true },
                            )
                        }
                    }
                }
                if (showMiniPlayer) {
                    MiniPlayer(
                        state = recorderState,
                        onPlay = { viewModel.playRecordingById(it, null) },
                        onPause = viewModel::pausePlaybackForItem,
                        onStop = viewModel::stopPlaybackForItem,
                        onSeek = { fraction ->
                            recorderState.currentPlaybackItemId?.let { id ->
                                viewModel.seekPlaybackPosition(id, fraction)
                            }
                        },
                        modifier = if (!showBottomNav) Modifier.navigationBarsPadding() else Modifier,
                    )
                }
                if (showBottomNav) {
                    NavigationBar(
                        containerColor = Color.White,
                        tonalElevation = 0.dp,
                    ) {
                        NavigationBarItem(
                            selected = screen == "materials",
                            onClick = {
                                showMaterials = true
                                showSettings = false
                                showConspects = false
                            },
                            icon = { Icon(Icons.Filled.MenuBook, contentDescription = null) },
                            label = { Text("Материалы") },
                        )
                        NavigationBarItem(
                            selected = screen == "recorder",
                            onClick = {
                                showMaterials = false
                                showSettings = false
                                showConspects = false
                            },
                            icon = { Icon(Icons.Filled.Mic, contentDescription = null) },
                            label = { Text("Запись") },
                        )
                        NavigationBarItem(
                            selected = screen == "settings",
                            onClick = {
                                showSettings = true
                                showConspects = false
                            },
                            icon = {
                                BadgedBox(badge = {
                                    if (unreadNotifications > 0) {
                                        Badge { Text(if (unreadNotifications > 99) "99+" else unreadNotifications.toString()) }
                                    }
                                }) {
                                    Icon(Icons.Filled.Settings, contentDescription = null)
                                }
                            },
                            label = { Text("Настройки") },
                        )
                    }
                }
            }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshRecordings()
        if (!viewModel.state.value.isRecording) {
            NotificationManagerCompat.from(applicationContext).cancelAll()
        }
    }

    override fun onStop() {
        viewModel.persistPlaybackPosition()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingConspectSessionId.value = intent.getStringExtra(EXTRA_CONSPECT_SESSION_ID)
    }

    private fun applyScreenBrightness(brightness: Float?) {
        val layoutParams = window.attributes
        layoutParams.screenBrightness = brightness ?: android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = layoutParams
    }

    companion object {
        const val EXTRA_CONSPECT_SESSION_ID = "conspect_session_id"
    }
}
