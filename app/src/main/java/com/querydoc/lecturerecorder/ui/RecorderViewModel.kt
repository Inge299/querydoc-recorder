package com.querydoc.lecturerecorder.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.querydoc.lecturerecorder.AppGraph
import com.querydoc.lecturerecorder.data.remote.ApiResult
import com.querydoc.lecturerecorder.data.remote.ConspectState
import com.querydoc.lecturerecorder.config.AppConfig
import com.querydoc.lecturerecorder.diagnostics.Analytics
import com.querydoc.lecturerecorder.data.local.AudioCache
import com.querydoc.lecturerecorder.data.local.BookmarkStore
import com.querydoc.lecturerecorder.data.local.StudyProgressStore
import com.querydoc.lecturerecorder.data.local.PlaybackPositionStore
import com.querydoc.lecturerecorder.data.local.LocalAccountStore
import com.querydoc.lecturerecorder.data.local.UploadQueueEntity
import com.querydoc.lecturerecorder.data.local.UploadStatus
import com.querydoc.lecturerecorder.media.AudioImportExtractor
import com.querydoc.lecturerecorder.media.DocumentImportExtractor
import com.querydoc.lecturerecorder.media.ImportRequest
import com.querydoc.lecturerecorder.recording.AudioRecordingService
import com.querydoc.lecturerecorder.recording.EnvironmentProfile
import com.querydoc.lecturerecorder.recording.IdleMicLevelMonitor
import com.querydoc.lecturerecorder.recording.NotificationHelper
import com.querydoc.lecturerecorder.recording.RecordingLimitStore
import com.querydoc.lecturerecorder.recording.AudioStorageStore
import com.querydoc.lecturerecorder.recording.RecordingTelemetry
import com.querydoc.lecturerecorder.work.ConspectCache
import com.querydoc.lecturerecorder.data.local.ReadingPositionStore
import com.querydoc.lecturerecorder.work.ConspectScheduler
import com.querydoc.lecturerecorder.work.UploadScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RecorderViewModel(
    application: Application
) : AndroidViewModel(application) {
    private val app = getApplication<Application>()
    private val dao = AppGraph.db(app).uploadQueueDao()
    private val api = AppGraph.apiClient(app)
    private val conspectJobs = mutableSetOf<String>()
    private val idleMicMonitor = IdleMicLevelMonitor(app)
    private var isMinorAccount = false
    private val initialMaxRecordingMinutes = RecordingLimitStore.current(app)
    private val initialAudioRetentionDays = AudioStorageStore.retentionDays(app)
    private val initialAudioStorageLimitGb = (AudioStorageStore.limitBytes(app) / (1024L * 1024L * 1024L)).toInt().coerceAtLeast(1)
    private val dateFormatter = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("ru"))
    private val durationCacheMs = mutableMapOf<String, Long>()
    private val prefs = app.getSharedPreferences(PREFS_NAME, Application.MODE_PRIVATE)
    private val initialFarLecturerMode = prefs.getBoolean(KEY_FAR_MODE, true)
    private val initialPauseOnInterruptions = prefs.getBoolean(KEY_PAUSE_ON_INTERRUPTION, true)
    private val initialPauseAudioOnLeave = prefs.getBoolean(KEY_PAUSE_AUDIO_ON_LEAVE, true)
    private val initialEnvironmentProfile = EnvironmentProfile.fromName(
        prefs.getString(KEY_ENVIRONMENT_PROFILE, EnvironmentProfile.NORMAL.name)
    )
    private val initialRecognitionLanguage = RecognitionLanguage.fromName(
        prefs.getString(KEY_RECOGNITION_LANGUAGE, RecognitionLanguage.RU.name)
    )

    private val _state = MutableStateFlow(
        RecorderUiState(
            hasMicPermission = false,
            farLecturerMode = initialFarLecturerMode,
            pauseOnInterruptions = initialPauseOnInterruptions,
            pauseAudioOnLeave = initialPauseAudioOnLeave,
            environmentProfile = initialEnvironmentProfile,
            recognitionLanguage = initialRecognitionLanguage,
            energySaverEnabled = AppConfig.Power.enableEnergySaverByDefault,
            statusText = "Готово",
            audioPositions = PlaybackPositionStore.load(app)
        )
    )
    val state: StateFlow<RecorderUiState> = _state.asStateFlow()

    private var recordingsById: Map<String, RecordingListItem> = emptyMap()
    private var serverConspectDetails: Map<String, com.querydoc.lecturerecorder.data.remote.SessionProgress>? = null
    private val autoConspectRequested = mutableSetOf<String>()
    private val autoReuploadRequested = mutableSetOf<String>()
    private val audioCacheJobs = mutableMapOf<String, Job>()
    private var statusRefreshJob: Job? = null
    private var elapsedJob: Job? = null
    private var storageJob: Job? = null
    private var recordingStartedAtMs = 0L
    @Volatile
    private var appForeground = true
    private var warnedSecondsLeft: Int? = null
    private var pausedAtMs = 0L
    private var pausedDurationMs = 0L

    private var mediaPlayer: MediaPlayer? = null
    private var playbackMonitorJob: Job? = null
    private var playbackSessionId: String? = null
    private var playbackChunkPaths: List<String> = emptyList()
    private var playbackChunkDurationsMs: List<Long> = emptyList()
    private var playbackChunkIndex: Int = 0
    private var playbackBaseMs: Long = 0L

    init {
        idleMicMonitor.setFarLecturerMode(initialFarLecturerMode)
        idleMicMonitor.setEnvironmentProfile(initialEnvironmentProfile)
        startIdleMicIfAllowed()
        observeQueue()
        observePendingUploads()
        observeTelemetry()
        observeWaveform()
        refreshUsage()
        startStorageTicker()
    }

    fun onPermissionResult(result: Map<String, Boolean>) {
        val hasMic = result[Manifest.permission.RECORD_AUDIO] == true
        _state.update {
            it.copy(
                hasMicPermission = hasMic,
                maxRecordingMinutes = initialMaxRecordingMinutes,
                audioRetentionDays = initialAudioRetentionDays,
                audioStorageLimitGb = initialAudioStorageLimitGb,
                statusText = if (hasMic) "Готово" else "Нет доступа к микрофону"
            )
        }
        if (!hasMic) {
            idleMicMonitor.stop()
        } else if (!state.value.isRecording) {
            startIdleMicIfAllowed()
        }
    }

    fun setMinorStatus(minor: Boolean) {
        isMinorAccount = minor
        if (minor) {
            idleMicMonitor.stop()
        } else {
            startIdleMicIfAllowed()
        }
    }

    fun startRecording() {
        if (isMinorAccount) {
            _state.update { it.copy(statusText = "Запись аудио доступна с 18 лет") }
            return
        }
        if (!state.value.hasMicPermission) {
            _state.update { it.copy(statusText = "Разрешите доступ к микрофону") }
            return
        }
        if (state.value.isRecording) return
        _state.update { it.copy(activeSessionId = null) }
        stopPlaybackInternal(clearItem = true)
        val startIntent = Intent(app, AudioRecordingService::class.java).apply {
            action = AudioRecordingService.ACTION_START
            putExtra(AudioRecordingService.EXTRA_FAR_LECTURER_MODE, state.value.farLecturerMode)
            putExtra(AudioRecordingService.EXTRA_ENVIRONMENT_PROFILE, state.value.environmentProfile.name)
            putExtra(AudioRecordingService.EXTRA_PAUSE_ON_INTERRUPTION, state.value.pauseOnInterruptions)
            putExtra(AudioRecordingService.EXTRA_RECOGNITION_LANGUAGE, state.value.recognitionLanguage.code)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            app.startForegroundService(startIntent)
        } else {
            app.startService(startIntent)
        }
        Analytics.track(app, "recording_started")
        recordingStartedAtMs = System.currentTimeMillis()
        warnedSecondsLeft = null
        pausedDurationMs = 0L
        pausedAtMs = 0L
        idleMicMonitor.stop()
        _state.update {
            it.copy(
                isRecording = true,
                isRecordingPaused = false,
                elapsedSeconds = 0L,
                waveform = emptyList(),
                statusText = "Идет запись"
            )
        }
        startElapsedTicker()
    }

    fun pauseOrResumeRecording() {
        if (!state.value.isRecording) return
        val isPaused = state.value.isRecordingPaused
        if (isPaused) {
            if (pausedAtMs > 0L) {
                pausedDurationMs += (System.currentTimeMillis() - pausedAtMs)
                pausedAtMs = 0L
            }
            app.startService(Intent(app, AudioRecordingService::class.java).apply {
                action = AudioRecordingService.ACTION_RESUME
            })
            idleMicMonitor.stop()
            _state.update { it.copy(isRecordingPaused = false, statusText = "Идет запись") }
        } else {
            pausedAtMs = System.currentTimeMillis()
            app.startService(Intent(app, AudioRecordingService::class.java).apply {
                action = AudioRecordingService.ACTION_PAUSE
            })
            idleMicMonitor.stop()
            _state.update { it.copy(isRecordingPaused = true, statusText = "Пауза записи") }
        }
    }

    fun stopRecording() {
        if (!state.value.isRecording) return
        app.startService(Intent(app, AudioRecordingService::class.java).apply {
            action = AudioRecordingService.ACTION_STOP
        })
        if (pausedAtMs > 0L) {
            pausedDurationMs += (System.currentTimeMillis() - pausedAtMs)
            pausedAtMs = 0L
        }
        elapsedJob?.cancel()
        elapsedJob = null
        _state.update {
            it.copy(
                isRecording = false,
                isRecordingPaused = false,
                statusText = "Запись остановлена"
            )
        }
        val recordedSeconds = state.value.elapsedSeconds
        if (recordedSeconds > 0L) {
            Analytics.track(app, "session_abandoned", mapOf(
                "seconds" to recordedSeconds.toString(),
                "reason" to "manual_stop",
            ))
        }
        startIdleMicIfAllowed()
        refreshUsage()
    }

    fun toggleFarLecturerMode() {
        val next = !state.value.farLecturerMode
        idleMicMonitor.setFarLecturerMode(next)
        prefs.edit().putBoolean(KEY_FAR_MODE, next).apply()
        _state.update { it.copy(farLecturerMode = next) }
    }

    fun setPauseAudioOnLeave(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PAUSE_AUDIO_ON_LEAVE, enabled).apply()
        _state.update { it.copy(pauseAudioOnLeave = enabled) }
    }

    fun setPauseOnInterruptions(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PAUSE_ON_INTERRUPTION, enabled).apply()
        _state.update { it.copy(pauseOnInterruptions = enabled) }
    }

    fun setRecognitionLanguage(language: RecognitionLanguage) {
        prefs.edit().putString(KEY_RECOGNITION_LANGUAGE, language.name).apply()
        _state.update { it.copy(recognitionLanguage = language) }
    }

    fun setAudioRetentionDays(days: Int) {
        val allowed = state.value.storageDays.coerceAtLeast(7)
        AudioStorageStore.setRetentionDays(app, days.coerceAtMost(allowed))
        _state.update { it.copy(audioRetentionDays = AudioStorageStore.retentionDays(app)) }
    }

    fun setAudioStorageLimitGb(gb: Int) {
        AudioStorageStore.setLimitBytes(app, gb * 1024L * 1024L * 1024L)
        _state.update { it.copy(audioStorageLimitGb = gb) }
    }

    fun clearLocalAudioCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val dao = AppGraph.db(app).uploadQueueDao()
            ownedAudioItems().forEach { item ->
                runCatching { File(item.filePath).delete() }
            }
            File(app.filesDir, "audio_cache").deleteRecursively()
            _state.update { it.copy(playbackStatus = "Аудио удалено с устройства") }
        }
    }

    fun setMaxRecordingMinutes(minutes: Int) {
        val allowed = state.value.maxSessionMinutes.coerceAtLeast(30)
        RecordingLimitStore.set(app, minutes.coerceAtMost(allowed))
        warnedSecondsLeft = null
        _state.update { it.copy(maxRecordingMinutes = RecordingLimitStore.current(app)) }
    }

    fun setEnvironmentProfile(profile: EnvironmentProfile) {
        idleMicMonitor.setEnvironmentProfile(profile)
        prefs.edit().putString(KEY_ENVIRONMENT_PROFILE, profile.name).apply()
        _state.update { it.copy(environmentProfile = profile) }
    }

    fun onAuthorizationRequested() {
        _state.update { it.copy(statusText = "Авторизация будет добавлена позже") }
    }

    private val importQueue = ArrayDeque<ImportRequest>()
    private var importRunning = false
    private var importBatchTotal = 0
    private var importBatchDone = 0

    private fun importUi(
        stage: ImportStage,
        fileName: String = "",
        message: String = "",
        sessionId: String? = null,
    ) = ImportUiState(
        stage = stage,
        fileName = fileName,
        message = message,
        sessionId = sessionId,
        batchIndex = importBatchDone,
        batchTotal = importBatchTotal,
    )

    fun startImports(uris: List<Uri>) {
        startImportRequests(uris.distinct().map { ImportRequest(it) })
    }

    fun startImportRequests(requests: List<ImportRequest>) {
        val unique = requests.distinctBy { it.uri }
        if (unique.isEmpty()) return
        if (!importRunning) {
            importBatchTotal = unique.size
            importBatchDone = 0
        } else {
            importBatchTotal += unique.size
        }
        importQueue.addAll(unique)
        processNextImport()
    }

    fun startImport(uri: Uri) = startImports(listOf(uri))

    private fun processNextImport() {
        if (importRunning) return
        val next = importQueue.removeFirstOrNull() ?: return
        importRunning = true
        importBatchDone += 1
        importSingle(next) {
            importRunning = false
            processNextImport()
        }
    }

    private fun importSingle(request: ImportRequest, onDone: () -> Unit) {
        val uri = request.uri
        val mime = app.contentResolver.getType(uri).orEmpty().lowercase()
        val extension = (uri.lastPathSegment.orEmpty().substringAfterLast('.', "")).lowercase()
        if (
            mime == "application/pdf" ||
            mime == "text/plain" ||
            mime == "text/markdown" ||
            mime.contains("wordprocessingml.document") ||
            extension in setOf("pdf", "docx", "txt", "md", "markdown")
        ) {
            startDocumentImport(uri, request.subjectHint, onDone)
            return
        }
        _state.update { it.copy(importState = importUi(ImportStage.PREPARING, message = "Готовим аудио…")) }
        viewModelScope.launch {
            var preparedFile: File? = null
            try {
                val prepared = AudioImportExtractor.prepare(app, uri).getOrElse { throw it }
                preparedFile = prepared.file
                if (prepared.durationMs > 120 * 60 * 1000L) {
                    throw IllegalStateException("Лекция длиннее 120 минут")
                }
                _state.update {
                    it.copy(importState = importUi(ImportStage.UPLOADING, prepared.fileName, "Загружаем в облако…"))
                }
                val sessionId = java.util.UUID.randomUUID().toString()
                val chunkId = java.util.UUID.randomUUID().toString()
                val upload = when (val result = api.presign(
                    chunkId = chunkId,
                    sessionId = sessionId,
                    chunkIndex = 0,
                    chunkCount = 1,
                    sizeBytes = prepared.file.length(),
                    mimeType = prepared.mimeType,
                    fileName = prepared.fileName,
                    durationMs = prepared.durationMs,
                    capturedAtMs = System.currentTimeMillis(),
                    language = "ru-RU",
                )) {
                    is ApiResult.Ok -> result.value
                    is ApiResult.Failure -> throw IllegalStateException(result.message)
                }
                if (!upload.duplicate) {
                    when (val put = api.putObject(upload, prepared.file)) {
                        is ApiResult.Ok -> Unit
                        is ApiResult.Failure -> throw IllegalStateException(put.message)
                    }
                    when (val complete = api.complete(upload.uploadSessionId, chunkId)) {
                        is ApiResult.Ok -> Unit
                        is ApiResult.Failure -> throw IllegalStateException(complete.message)
                    }
                }
                prepared.file.delete()
                preparedFile = null
                _state.update {
                    it.copy(importState = importUi(ImportStage.PROCESSING, prepared.fileName, "Распознаём и готовим конспект…", sessionId))
                }
                var attempts = 0
                var finalStatus = ""
                var finalError = ""
                var lastFailure: ApiResult.Failure? = null
                while (attempts < 20) {
                    val conspect = api.finalizeConspect(sessionId)
                    if (conspect is ApiResult.Failure) {
                        lastFailure = conspect
                        finalError = conspect.message
                        if (conspect.status != 202 && conspect.status > 0) break
                    } else if (conspect is ApiResult.Ok) {
                        finalStatus = conspect.value.status
                        if (finalStatus == "completed" || finalStatus == "failed") break
                    }
                    attempts += 1
                    delay(3000)
                }
                when {
                    finalStatus == "completed" -> {
                        _state.update { it.copy(importState = importUi(ImportStage.READY, prepared.fileName, "Конспект готов", sessionId)) }
                        refreshUsage()
                    }
                    finalStatus == "failed" -> {
                        _state.update { it.copy(importState = importUi(ImportStage.ERROR, prepared.fileName, finalError.ifBlank { "Не удалось подготовить конспект" })) }
                    }
                    lastFailure?.status == 422 -> {
                        api.deleteAudioSession(sessionId)
                        _state.update { it.copy(importState = importUi(ImportStage.ERROR, prepared.fileName, "Слишком короткая запись — удалена")) }
                    }
                    else -> {
                        _state.update { it.copy(importState = importUi(ImportStage.PROCESSING, prepared.fileName, "Конспект обрабатывается в фоне", sessionId)) }
                    }
                }
            } catch (exception: Exception) {
                _state.update {
                    it.copy(importState = importUi(ImportStage.ERROR, preparedFile?.name.orEmpty(), exception.message ?: "Не удалось импортировать файл"))
                }
            } finally {
                preparedFile?.delete()
                onDone()
            }
        }
    }

    private fun startDocumentImport(uri: Uri, subjectHint: String, onDone: () -> Unit = {}) {
        _state.update { it.copy(importState = importUi(ImportStage.PREPARING, message = "Готовим документ…")) }
        viewModelScope.launch {
            var preparedFile: File? = null
            try {
                val prepared = DocumentImportExtractor.prepare(app, uri).getOrElse { throw it }
                preparedFile = prepared.file
                _state.update {
                    it.copy(importState = importUi(ImportStage.UPLOADING, prepared.fileName, "Загружаем документ в облако…"))
                }
                val target = when (val result = api.initiateDocumentUpload(prepared.fileName, prepared.mimeType, prepared.file.length())) {
                    is ApiResult.Ok -> result.value
                    is ApiResult.Failure -> throw IllegalStateException(result.message)
                }
                val materialFileId = target.upload.materialFileId ?: run {
                    if (!target.upload.duplicate) {
                        when (val put = api.putObject(target.upload, prepared.file, prepared.mimeType)) {
                            is ApiResult.Ok -> Unit
                            is ApiResult.Failure -> throw IllegalStateException(put.message)
                        }
                    }
                    when (val completed = api.completeDocumentUpload(target.upload.uploadSessionId)) {
                        is ApiResult.Ok -> completed.value
                        is ApiResult.Failure -> throw IllegalStateException(completed.message)
                    }
                }
                prepared.file.delete()
                preparedFile = null
                _state.update {
                    it.copy(importState = importUi(ImportStage.PROCESSING, prepared.fileName, "Извлекаем текст и готовим конспект…"))
                }
                when (val conspect = api.createDocumentConspect(materialFileId, subjectHint)) {
                    is ApiResult.Ok -> {
                        _state.update { it.copy(importState = importUi(ImportStage.READY, prepared.fileName, "Конспект документа готов", materialFileId)) }
                        refreshUsage()
                    }
                    is ApiResult.Failure -> throw IllegalStateException(conspect.message)
                }
            } catch (exception: Exception) {
                _state.update {
                    it.copy(importState = importUi(ImportStage.ERROR, preparedFile?.name.orEmpty(), exception.message ?: "Не удалось импортировать документ"))
                }
            } finally {
                preparedFile?.delete()
                onDone()
            }
        }
    }

    fun clearImportState() {
        _state.update { it.copy(importState = null) }
    }

    fun requestConspect(sessionId: String) {
        if (!conspectJobs.add(sessionId)) return
        autoConspectRequested.add(sessionId)
        val cached = ConspectCache.get(app, sessionId, currentQueueOwner())
        _state.update {
            it.copy(
                statusText = if (cached != null) "Конспект готов" else "Готовим конспект…",
                conspectDialog = cached?.let { ConspectState(sessionId, "completed", it, "", 0) },
            )
        }
        viewModelScope.launch {
            try {
                var current: ConspectState? = when (val result = api.finalizeConspect(sessionId)) {
                    is ApiResult.Ok -> result.value
                    is ApiResult.Failure -> {
                        if (cached != null && result.status == 0) {
                            _state.update { it.copy(statusText = "Нет сети — показан сохранённый конспект") }
                            refreshUsage()
                            return@launch
                        }
                        if (result.status == 422) {
                            viewModelScope.launch(Dispatchers.IO) { api.deleteAudioSession(sessionId) }
                            markShortSession(sessionId)
                            _state.update {
                                it.copy(
                                    statusText = "Слишком короткая запись — сохранена в истории",
                                    conspectDialog = null,
                                )
                            }
                            refreshUsage()
                            refreshRecordings()
                            return@launch
                        }
                        val quotaError = result.code == "recording_quota_exceeded" || result.code == "session_too_long"
                        _state.update {
                            it.copy(
                                statusText = if (quotaError) "Закончился лимит записи" else "Не удалось открыть конспект",
                                paywallRequested = quotaError,
                                conspectDialog = if (quotaError) null else ConspectState(sessionId, "failed", "", result.message, 0),
                            )
                        }
                        refreshUsage()
                        return@launch
                    }
                }
                refreshUsage()
                var polls = 0
                var tooShort = false
                while (current != null && current.status != "completed" && current.status != "failed" && polls < 150) {
                    delay(4_000)
                    polls += 1
                    when (val result = api.finalizeConspect(sessionId)) {
                        is ApiResult.Ok -> current = result.value
                        is ApiResult.Failure -> {
                            if (result.status == 0 && cached != null) {
                                _state.update { it.copy(statusText = "Нет сети — показан сохранённый конспект") }
                                return@launch
                            }
                            if (result.status == 422) {
                                tooShort = true
                                current = ConspectState(sessionId, "failed", "", result.message, 0)
                                break
                            }
                            // The aggregate may still be waiting for STT/indexing; retry finalize.
                            if (result.status != 404 && result.status != 202) {
                                current = ConspectState(sessionId, "failed", "", result.message, 0)
                            }
                        }
                    }
                }
                if (tooShort) {
                    viewModelScope.launch(Dispatchers.IO) { api.deleteAudioSession(sessionId) }
                    markShortSession(sessionId)
                    _state.update { it.copy(statusText = "Слишком короткая запись — сохранена в истории", conspectDialog = null) }
                    refreshUsage()
                    refreshRecordings()
                    return@launch
                }
                val finalState = current
                if (finalState != null && finalState.status == "completed") {
                    ConspectCache.save(app, sessionId, finalState.markdown, currentQueueOwner())
                    _state.update { it.copy(statusText = "Конспект готов", conspectDialog = finalState) }
                    refreshUsage()
                } else if (finalState != null && finalState.status == "failed") {
                    _state.update { it.copy(statusText = "Конспект не готов", conspectDialog = finalState) }
                    refreshUsage()
                } else {
                    _state.update { it.copy(statusText = "Конспект готовится дольше обычного") }
                }
            } finally {
                conspectJobs.remove(sessionId)
            }
        }
    }

    fun dismissConspect() {
        _state.update { it.copy(conspectDialog = null) }
    }

    fun dismissPaywall() {
        _state.update { it.copy(paywallRequested = false) }
    }

    private val audioPrepareJobs = mutableMapOf<String, Job>()

    fun ensureAudioSession(sessionId: String) {
        if (sessionId.isBlank() || recordingsById[sessionId] != null) return
        if (audioPrepareJobs[sessionId]?.isActive == true) return
        audioPrepareJobs[sessionId] = viewModelScope.launch {
            _state.update { it.copy(playbackStatus = "Загружаем аудио из облака…") }
            when (val result = api.audioSession(sessionId)) {
                is ApiResult.Ok -> {
                    if (result.value.chunks.isEmpty()) {
                        _state.update { it.copy(playbackStatus = "Аудио больше недоступно: истёк срок хранения") }
                        return@launch
                    }
                    val durations = result.value.chunks.map { it.durationMs.coerceAtLeast(1_000L) }
                    val remote = RecordingListItem(
                        id = sessionId,
                        title = "Аудиозапись лекции",
                        filePath = "",
                        chunkPaths = result.value.chunks.map { it.url },
                        chunkDurationsMs = durations,
                        durationMs = durations.sum(),
                        createdAtLabel = "",
                        durationLabel = formatDuration(durations.sum()),
                        status = UploadStatus.UPLOADED,
                        stage = RecordingStage.CLOUD,
                        uploadedChunks = result.value.chunks.size,
                        totalChunks = result.value.chunks.size,
                        conspectStatus = "completed",
                        conspectSubject = "",
                        conspectCreatedAt = "",
                        conspectEtaSeconds = 0L,
                        statusLabel = "В облаке",
                        deleteAfterLabel = "",
                    )
                    recordingsById = recordingsById + (sessionId to remote)
                    _state.update {
                        it.copy(
                            recordings = if (it.recordings.any { row -> row.id == sessionId }) it.recordings else it.recordings + remote,
                            playbackStatus = "Аудио готово",
                        )
                    }
                }
                is ApiResult.Failure -> _state.update { it.copy(playbackStatus = result.message) }
            }
        }
    }

    fun playRecordingById(id: String, startFraction: Float?) {
        if (state.value.isRecording) return
        val item = recordingsById[id] ?: return
        if (state.value.currentPlaybackItemId == id && state.value.isPlaybackPaused && startFraction == null) {
            val player = mediaPlayer ?: return
            player.start()
            _state.update { it.copy(isPlayingLocalAudio = true, isPlaybackPaused = false) }
            return
        }
        viewModelScope.launch {
            val playable = preparePlayableItem(item)
            if (playable != null) {
                val savedFraction = state.value.audioPositions[id]?.let { position ->
                    if (item.durationMs > 0L) (position.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                }
                startPlayback(playable, startFraction ?: savedFraction ?: 0f)
            }
        }
    }

    private suspend fun preparePlayableItem(item: RecordingListItem): RecordingListItem? {
        val allLocal = item.chunkPaths.isNotEmpty() && item.chunkPaths.all { File(it).exists() }
        if (allLocal) return item
        withContext(Dispatchers.IO) { AudioCache.cleanup(app) }
        val cached = withContext(Dispatchers.IO) { AudioCache.get(app, item.id) }
        if (cached != null) {
            val cachedItem = item.copy(
                chunkPaths = cached.paths,
                chunkDurationsMs = cached.durationsMs,
            )
            recordingsById = recordingsById + (item.id to cachedItem)
            return cachedItem
        }
        _state.update { it.copy(playbackStatus = "Загружаем аудио из облака…") }
        return when (val result = api.audioSession(item.id)) {
            is ApiResult.Ok -> {
                if (result.value.chunks.isEmpty()) {
                    _state.update { it.copy(playbackStatus = "Аудио недоступно") }
                    null
                } else {
                    val remote = item.copy(
                        chunkPaths = result.value.chunks.map { it.url },
                        chunkDurationsMs = result.value.chunks.map { it.durationMs.coerceAtLeast(1_000L) },
                    )
                    recordingsById = recordingsById + (item.id to remote)
                    startAudioCache(item.id, result.value.chunks)
                    _state.update { it.copy(playbackStatus = "Стримим из облака…") }
                    remote
                }
            }
            is ApiResult.Failure -> {
                _state.update { it.copy(playbackStatus = result.message) }
                null
            }
        }
    }

    fun pausePlaybackForItem(id: String) {
        if (state.value.currentPlaybackItemId != id) return
        val player = mediaPlayer ?: return
        if (!player.isPlaying) return
        player.pause()
        savePlaybackPosition(id, state.value.playbackPositionMs)
        _state.update { it.copy(isPlayingLocalAudio = false, isPlaybackPaused = true) }
    }

    fun stopPlaybackForItem(id: String) {
        if (state.value.currentPlaybackItemId != id) return
        savePlaybackPosition(id, state.value.playbackPositionMs)
        stopPlaybackInternal(clearItem = true)
        _state.update {
            it.copy(
                isPlayingLocalAudio = false,
                isPlaybackPaused = false,
                playbackPositionMs = 0L
            )
        }
    }

    fun persistPlaybackPosition() {
        val id = state.value.currentPlaybackItemId ?: return
        val position = state.value.playbackPositionMs
        if (position > 0L) savePlaybackPosition(id, position)
    }

    private fun savePlaybackPosition(sessionId: String, positionMs: Long) {
        if (sessionId.isBlank() || positionMs <= 0L) return
        PlaybackPositionStore.save(app, sessionId, positionMs)
        _state.update { it.copy(audioPositions = it.audioPositions + (sessionId to positionMs)) }
    }

    private fun clearSavedPosition(sessionId: String) {
        PlaybackPositionStore.clear(app, sessionId)
        _state.update { it.copy(audioPositions = it.audioPositions - sessionId) }
    }

    fun seekPlaybackPosition(id: String, fraction: Float) {
        val item = recordingsById[id] ?: return
        if (state.value.currentPlaybackItemId != id) return
        viewModelScope.launch {
            startPlayback(item, fraction.coerceIn(0f, 1f))
        }
    }

    private suspend fun markShortSession(sessionId: String) {
        withContext(Dispatchers.IO) {
            val items = ownedAudioItems().filter { item ->
                item.metadataJson?.contains("sessionId=$sessionId") == true
            }
            val now = System.currentTimeMillis()
            items.forEach { item ->
                dao.updateStatus(item.id, UploadStatus.REJECTED, item.retryCount, now)
            }
        }
    }

    fun deleteLocalPackage(sessionId: String) {
        if (state.value.currentPlaybackItemId == sessionId) {
            stopPlaybackInternal(clearItem = true)
        }
        viewModelScope.launch(Dispatchers.IO) {
            val item = recordingsById[sessionId]
            item?.chunkPaths?.forEach { path ->
                runCatching { File(path).delete() }
                runCatching { dao.deleteByFilePath(path) }
            }
            AudioCache.clear(app, sessionId)
            BookmarkStore.clearSession(app, sessionId)
            StudyProgressStore.clear(app, sessionId)
            PlaybackPositionStore.clear(app, sessionId)
            ConspectCache.remove(app, sessionId)
            ReadingPositionStore.clear(app, sessionId)
            recordingsById = recordingsById - sessionId
            _state.update {
                it.copy(
                    recordings = it.recordings.filterNot { row -> row.id == sessionId },
                    audioPositions = it.audioPositions - sessionId,
                    currentPlaybackItemId = if (it.currentPlaybackItemId == sessionId) null else it.currentPlaybackItemId,
                )
            }
        }
    }

    fun clearLocalData() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { ownedAudioItems() }.getOrDefault(emptyList()).forEach { item ->
                runCatching { File(item.filePath).delete() }
            }
            runCatching { val owner = currentQueueOwner(); if (owner.isNotBlank()) dao.deleteByOwner(owner) }
            runCatching { File(app.filesDir, "audio_chunks").deleteRecursively() }
            runCatching { File(app.filesDir, "audio_cache").deleteRecursively() }
            ConspectCache.clearOwner(app, currentQueueOwner())
            _state.update {
                it.copy(
                    recordings = emptyList(),
                    canPlayLocalAudio = false,
                    currentPlaybackItemId = null,
                    audioPositions = emptyMap(),
                )
            }
        }
    }

    fun deleteRecordings(ids: Set<String>, deleteEverywhere: Boolean = false) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            if (deleteEverywhere) {
                var failed = false
                ids.forEach { id ->
                    when (api.deleteAudioSession(id)) {
                        is ApiResult.Ok -> deleteLocalPackage(id)
                        is ApiResult.Failure -> failed = true
                    }
                }
                if (failed) {
                    _state.update { it.copy(statusText = "Не удалось удалить часть записей") }
                }
                return@launch
            }
            withContext(Dispatchers.IO) {
                ids.forEach { id ->
                    val item = recordingsById[id] ?: return@forEach
                    if (state.value.currentPlaybackItemId == id) {
                        withContext(Dispatchers.Main) { stopPlaybackInternal(clearItem = true) }
                    }
                    item.chunkPaths.forEach { path ->
                        runCatching { File(path).delete() }
                        runCatching { dao.deleteByFilePath(path) }
                    }
                }
            }
        }
    }

    private fun currentQueueOwner(): String = LocalAccountStore.current(app)

    private suspend fun ownedAudioItems(): List<UploadQueueEntity> {
        val owner = currentQueueOwner()
        return if (owner.isBlank()) emptyList() else dao.allAudioItems(owner)
    }

    private fun observeQueue() {
        viewModelScope.launch {
            LocalAccountStore.userId.collectLatest { owner ->
                if (owner.isBlank()) {
                    updateRecordings(emptyList())
                } else {
                    dao.observeAudioItems(owner).collect { queueItems ->
                        updateRecordings(queueItems)
                    }
                }
            }
        }
    }

    fun refreshRecordings() {
        viewModelScope.launch {
            val items = ownedAudioItems()
            updateRecordings(items)
            val sessionIds = items.mapNotNull { item ->
                parseMetadataValue(item.metadataJson, "sessionId")
            }.distinct().take(100)
            if (sessionIds.isEmpty()) return@launch
            when (val statuses = api.status(sessionIds)) {
                is ApiResult.Ok -> {
                    serverConspectDetails = statuses.value.associateBy { it.sessionId }
                    updateRecordings(items)
                    val statusById = statuses.value.associateBy { it.sessionId }
                    val localSessions = items.groupBy { item ->
                        parseMetadataValue(item.metadataJson, "sessionId")
                    }
                    var autoEnqueued = false
                    var reuploadScheduled = false
                    localSessions.forEach { (sessionId, sessionItems) ->
                        if (sessionId == null) return@forEach
                        val localUploaded = sessionItems.isNotEmpty() &&
                            sessionItems.all { it.status == UploadStatus.UPLOADED }
                        val status = statusById[sessionId]
                        if (localUploaded && (status == null || status.uploadedChunks == 0) &&
                            autoReuploadRequested.add(sessionId)
                        ) {
                            val now = System.currentTimeMillis()
                            sessionItems.forEach { item ->
                                dao.updateStatus(item.id, UploadStatus.PENDING, 0, now)
                            }
                            autoConspectRequested.remove(sessionId)
                            UploadScheduler.enqueue(app)
                            reuploadScheduled = true
                        }
                    }
                    val recordingNow = _state.value.isRecording
                    val activeRecordingSession = _state.value.activeSessionId
                    statuses.value.forEach { status ->
                        val uploaded = status.totalChunks > 0 && status.uploadedChunks >= status.totalChunks
                        val notStarted = status.conspectStatus.isBlank() || status.conspectStatus == "not_started"
                        // While recording, totalChunks only reflects chunks uploaded so far.
                        // Starting a full conspect here would process a partial lecture.
                        val activelyRecording = recordingNow && (
                            activeRecordingSession == null || activeRecordingSession == status.sessionId
                        )
                        if (uploaded && notStarted && !activelyRecording && autoConspectRequested.add(status.sessionId)) {
                            ConspectScheduler.enqueue(app, status.sessionId, force = true)
                            autoEnqueued = true
                        }
                    }
                    val hasPending = statuses.value.any {
                        it.conspectStatus == "queued" || it.conspectStatus == "running" ||
                            it.uploadedChunks < it.totalChunks
                    }
                    if (hasPending || autoEnqueued || reuploadScheduled) scheduleStatusRefresh()
                }
                is ApiResult.Failure -> Unit
            }
        }
    }

    private fun scheduleStatusRefresh() {
        statusRefreshJob?.cancel()
        statusRefreshJob = viewModelScope.launch {
            delay(10_000L)
            refreshRecordings()
        }
    }

    private fun updateRecordings(queueItems: List<UploadQueueEntity>) {
        val grouped = queueItems.groupBy { parseMetadataValue(it.metadataJson, "sessionId") ?: "legacy_${it.id}" }
        val records = grouped.values
            .map { buildRecordingSession(it) }
            .sortedByDescending { it.sortKey }
            .map { it.item }
        recordingsById = records.associateBy { it.id }
        _state.update {
            val current = it.currentPlaybackItemId
            val safeCurrent = if (current != null && records.any { row -> row.id == current }) current else null
            it.copy(
                recordings = records,
                canPlayLocalAudio = records.isNotEmpty(),
                currentPlaybackItemId = safeCurrent
            )
        }
    }

    private fun observePendingUploads() {
        viewModelScope.launch {
            LocalAccountStore.userId.collectLatest { owner ->
                if (owner.isBlank()) {
                    _state.update { it.copy(pendingUploads = 0) }
                } else {
                    dao.observePendingCount(owner).collect { pending ->
                        _state.update { it.copy(pendingUploads = pending) }
                    }
                }
            }
        }
    }

    private fun observeTelemetry() {
        viewModelScope.launch {
            RecordingTelemetry.sessionId.collect { sessionId ->
                _state.update { it.copy(activeSessionId = sessionId) }
            }
        }
        viewModelScope.launch {
            RecordingTelemetry.soundLevel.collect { level ->
                _state.update { it.copy(soundLevel = level) }
            }
        }
        viewModelScope.launch {
            RecordingTelemetry.averageSoundLevel.collect { avg ->
                _state.update { it.copy(averageSoundLevel = avg) }
            }
        }
        viewModelScope.launch {
            RecordingTelemetry.agcGain.collect { gain ->
                _state.update { it.copy(agcGain = gain) }
            }
        }
    }

    private fun observeWaveform() {
        viewModelScope.launch {
            while (true) {
                val snapshot = state.value
                if (snapshot.isRecording && !snapshot.isRecordingPaused) {
                    val level = RecordingTelemetry.soundLevel.value
                    _state.update { it.copy(waveform = (it.waveform + level).takeLast(28)) }
                } else if (!snapshot.isRecording && snapshot.waveform.isNotEmpty()) {
                    _state.update { it.copy(waveform = emptyList()) }
                }
                delay(80L)
            }
        }
    }

    private fun startElapsedTicker() {
        elapsedJob?.cancel()
        elapsedJob = viewModelScope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                val activePaused = if (state.value.isRecordingPaused && pausedAtMs > 0L) now - pausedAtMs else 0L
                val elapsedMs = (now - recordingStartedAtMs - pausedDurationMs - activePaused).coerceAtLeast(0L)
                val limitMinutes = RecordingLimitStore.current(app)
                if (limitMinutes != state.value.maxRecordingMinutes) {
                    warnedSecondsLeft = null
                    _state.update { it.copy(maxRecordingMinutes = limitMinutes) }
                }
                val limitSeconds = limitMinutes * 60L
                val secondsLeft = (limitSeconds - elapsedMs / 1000L).coerceAtLeast(0L)
                _state.update {
                    it.copy(
                        elapsedSeconds = elapsedMs / 1000L,
                        statusText = when {
                            it.isRecordingPaused -> it.statusText
                            secondsLeft <= 0L -> "Запись остановлена: достигнут лимит"
                            secondsLeft <= 60L -> "До остановки меньше минуты"
                            secondsLeft <= 300L -> "До остановки ${secondsLeft / 60 + 1} мин"
                            else -> it.statusText
                        }
                    )
                }
                if (!state.value.isRecordingPaused) {
                    if (secondsLeft <= 0L) {
                        stopRecording()
                        _state.update { it.copy(statusText = "Запись остановлена: достигнут лимит $limitMinutes мин") }
                        return@launch
                    }
                    val warning = when {
                        secondsLeft <= 60L -> 60
                        secondsLeft <= 300L -> 300
                        else -> null
                    }
                    if (warning != null && warnedSecondsLeft != warning) {
                        warnedSecondsLeft = warning
                        NotificationHelper.showLimitWarning(app, secondsLeft, limitMinutes, limitMinutes < RecordingLimitStore.HARD_MAX_MINUTES)
                    }
                }
                delay(250L)
            }
        }
    }

    fun onAppForeground() {
        appForeground = true
        refreshUsage()
        if (!state.value.isRecording || state.value.isRecordingPaused) startIdleMicIfAllowed()
    }

    fun onAppBackground() {
        appForeground = false
        if (!state.value.isRecording || state.value.isRecordingPaused) idleMicMonitor.stop()
    }

    private fun startIdleMicIfAllowed() {
        if (appForeground && state.value.hasMicPermission && !state.value.isRecording && !isMinorAccount) {
            idleMicMonitor.start()
        }
    }

    fun refreshUsage() {
        viewModelScope.launch {
            _state.update { it.copy(usageError = "") }
            when (val result = api.usage()) {
                is ApiResult.Ok -> _state.update {
                    val allowedDays = result.value.storageDays.coerceAtLeast(7)
                    if (it.audioRetentionDays > allowedDays) {
                        AudioStorageStore.setRetentionDays(app, allowedDays)
                    }
                    val allowedMax = result.value.maxSessionMinutes.coerceAtLeast(30)
                    val effectiveMax = it.maxRecordingMinutes.coerceAtMost(allowedMax)
                    if (effectiveMax != it.maxRecordingMinutes) RecordingLimitStore.set(app, effectiveMax)
                    it.copy(
                        recordingUsedMinutes = result.value.recordingUsedMinutes,
                        recordingLimitMinutes = result.value.recordingLimitMinutes,
                        recordingBonusMinutes = result.value.recordingBonusMinutes,
                        maxSessionMinutes = allowedMax,
                        maxRecordingMinutes = effectiveMax,
                        recordingRemainingMinutes = result.value.recordingRemainingMinutes,
                        storageDays = allowedDays,
                        audioRetentionDays = if (it.audioRetentionDays > allowedDays) allowedDays else it.audioRetentionDays,
                        usageLoaded = true,
                        usageError = "",
                    )
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(usageError = result.message.ifBlank { "Не удалось загрузить лимиты. Проверьте VPN или DNS." })
                }
            }
        }
    }

    private fun startStorageTicker() {
        storageJob?.cancel()
        storageJob = viewModelScope.launch {
            var ticks = 0
            while (true) {
                val remainingSec = estimateRemainingSeconds()
                _state.update { it.copy(remainingRecordSeconds = remainingSec) }
                if (ticks % 4 == 0) refreshUsage()
                ticks += 1
                delay(15_000L)
            }
        }
    }

    private fun estimateRemainingSeconds(): Long {
        val freeBytes = app.filesDir.usableSpace
        val bytesPerSecond = (AppConfig.Audio.bitRateBps / 8L).coerceAtLeast(1L)
        return (freeBytes / bytesPerSecond).coerceAtLeast(0L)
    }

    private fun startAudioCache(sessionId: String, chunks: List<com.querydoc.lecturerecorder.data.remote.AudioSourceChunk>) {
        if (audioCacheJobs[sessionId]?.isActive == true) return
        _state.update {
            it.copy(
                audioDownloadSessionId = sessionId,
                audioDownloadCompleted = 0,
                audioDownloadTotal = chunks.size,
                audioDownloadActive = true,
            )
        }
        audioCacheJobs[sessionId] = viewModelScope.launch(Dispatchers.IO) {
            val cached = AudioCache.store(app, sessionId, chunks, download = { url, file ->
                api.downloadAudio(url, file)
            }, onProgress = { completed, total ->
                _state.update {
                    it.copy(
                        audioDownloadSessionId = sessionId,
                        audioDownloadCompleted = completed,
                        audioDownloadTotal = total,
                        audioDownloadActive = true,
                    )
                }
            })
            _state.update {
                it.copy(
                    audioDownloadSessionId = sessionId,
                    audioDownloadCompleted = if (cached != null) chunks.size else it.audioDownloadCompleted,
                    audioDownloadTotal = chunks.size,
                    audioDownloadActive = false,
                    playbackStatus = if (it.currentPlaybackItemId == sessionId) "" else it.playbackStatus,
                )
            }
        }
    }

    private suspend fun startPlayback(item: RecordingListItem, fraction: Float) {
        val totalMs = item.durationMs.coerceAtLeast(1L)
        val targetMs = (totalMs * fraction.coerceIn(0f, 1f)).toLong()
        val (index, offsetMs, baseMs) = locateChunk(item.chunkDurationsMs, targetMs)
        playbackSessionId = item.id
        playbackChunkPaths = item.chunkPaths
        playbackChunkDurationsMs = item.chunkDurationsMs
        playbackChunkIndex = index
        playbackBaseMs = baseMs
        playChunk(index, offsetMs, totalMs)
    }

    private suspend fun playChunk(index: Int, seekMs: Long, totalMs: Long) {
        if (index >= playbackChunkPaths.size) {
            playbackSessionId?.let { clearSavedPosition(it) }
            stopPlaybackInternal(clearItem = false)
            _state.update {
                it.copy(
                    isPlayingLocalAudio = false,
                    isPlaybackPaused = false,
                    playbackPositionMs = totalMs,
                    playbackDurationMs = totalMs
                )
            }
            return
        }

        val path = playbackChunkPaths[index]
        val isRemote = path.startsWith("http://") || path.startsWith("https://")
        if (!isRemote && !File(path).exists()) {
            val nextBase = playbackBaseMs + playbackChunkDurationsMs.getOrElse(index) { 0L }
            playbackBaseMs = nextBase
            playChunk(index + 1, 0L, totalMs)
            return
        }

        stopPlayerOnly()
        val prepared = withContext(Dispatchers.IO) {
            runCatching {
                MediaPlayer().apply {
                    setDataSource(path)
                    prepare()
                }
            }.getOrNull()
        } ?: return

        mediaPlayer = prepared
        playbackChunkIndex = index
        prepared.setOnCompletionListener {
            viewModelScope.launch {
                val consumed = playbackChunkDurationsMs.getOrElse(playbackChunkIndex) { 0L }
                playbackBaseMs += consumed
                playChunk(playbackChunkIndex + 1, 0L, totalMs)
            }
        }
        prepared.setOnErrorListener { _, _, _ ->
            viewModelScope.launch {
                val consumed = playbackChunkDurationsMs.getOrElse(playbackChunkIndex) { 0L }
                playbackBaseMs += consumed
                playChunk(playbackChunkIndex + 1, 0L, totalMs)
            }
            true
        }

        val safeSeek = seekMs.coerceAtLeast(0L).toInt()
        if (safeSeek > 0) prepared.seekTo(safeSeek)
        prepared.start()
        _state.update {
            it.copy(
                currentPlaybackItemId = playbackSessionId,
                isPlayingLocalAudio = true,
                isPlaybackPaused = false,
                playbackDurationMs = totalMs,
                playbackPositionMs = (playbackBaseMs + seekMs).coerceIn(0L, totalMs)
            )
        }
        startPlaybackProgressTicker(totalMs)
    }

    private fun startPlaybackProgressTicker(totalMs: Long) {
        playbackMonitorJob?.cancel()
        playbackMonitorJob = viewModelScope.launch {
            var lastSavedBucket = -1L
            while (true) {
                val player = mediaPlayer
                if (player == null) {
                    delay(120L)
                    continue
                }
                val inChunk = runCatching { player.currentPosition.toLong() }.getOrDefault(0L)
                val absolute = (playbackBaseMs + inChunk).coerceIn(0L, totalMs)
                _state.update { it.copy(playbackPositionMs = absolute) }
                val bucket = absolute / 5_000L
                if (bucket != lastSavedBucket) {
                    lastSavedBucket = bucket
                    playbackSessionId?.let { savePlaybackPosition(it, absolute) }
                }
                delay(120L)
            }
        }
    }

    private fun stopPlaybackInternal(clearItem: Boolean) {
        playbackMonitorJob?.cancel()
        playbackMonitorJob = null
        stopPlayerOnly()
        playbackChunkPaths = emptyList()
        playbackChunkDurationsMs = emptyList()
        playbackChunkIndex = 0
        playbackBaseMs = 0L
        if (clearItem) playbackSessionId = null
        _state.update {
            it.copy(
                isPlayingLocalAudio = false,
                isPlaybackPaused = false,
                currentPlaybackItemId = if (clearItem) null else it.currentPlaybackItemId
            )
        }
    }

    private fun stopPlayerOnly() {
        val active = mediaPlayer
        mediaPlayer = null
        runCatching { active?.stop() }
        runCatching { active?.release() }
    }

    private fun buildRecordingSession(sessionItems: List<UploadQueueEntity>): SessionRow {
        val sorted = sessionItems.sortedWith(
            compareBy<UploadQueueEntity>({ parseMetadataValue(it.metadataJson, "chunkIndex")?.toIntOrNull() ?: Int.MAX_VALUE })
                .thenBy { it.createdAtMs }
        )
        val createdAt = sorted.firstOrNull()?.createdAtMs ?: 0L
        val chunkPaths = sorted.map { it.filePath }
        val chunkDurations = chunkPaths.map { resolveDuration(it) }
        val totalDuration = chunkDurations.sum().coerceAtLeast(1_000L)
        val sessionId = parseMetadataValue(sorted.firstOrNull()?.metadataJson, "sessionId") ?: sorted.first().id
        val uploadStatus = mergeStatus(sorted.map { it.status })
        val conspectDetails = serverConspectDetails?.get(sessionId)
        val conspectStatus = conspectDetails?.conspectStatus.orEmpty()
        val recognized = if (serverConspectDetails != null) {
            conspectStatus == "completed"
        } else {
            ConspectCache.get(app, sessionId, currentQueueOwner()) != null
        }
        val stage = when {
            uploadStatus == UploadStatus.FAILED || uploadStatus == UploadStatus.REJECTED -> RecordingStage.FAILED
            uploadStatus == UploadStatus.UPLOADED && recognized -> RecordingStage.RECOGNIZED
            uploadStatus == UploadStatus.UPLOADED -> RecordingStage.CLOUD
            else -> RecordingStage.LOCAL
        }
        val item = RecordingListItem(
            id = sessionId,
            title = "Запись",
            filePath = sorted.first().filePath,
            chunkPaths = chunkPaths,
            chunkDurationsMs = chunkDurations,
            durationMs = totalDuration,
            createdAtMs = createdAt,
            createdAtLabel = dateFormatter.format(Date(createdAt)),
            durationLabel = formatDuration(totalDuration),
            status = uploadStatus,
            stage = stage,
            uploadedChunks = sorted.count { it.status == UploadStatus.UPLOADED },
            totalChunks = sorted.size,
            conspectStatus = conspectStatus,
            conspectSubject = conspectDetails?.conspectSubject.orEmpty(),
            conspectCreatedAt = conspectDetails?.conspectCreatedAt.orEmpty(),
            conspectEtaSeconds = conspectDetails?.conspectEtaSeconds ?: 0L,
            statusLabel = "",
            deleteAfterLabel = "",
            uploadedDurationMs = sorted.indices
                .filter { sorted[it].status == UploadStatus.UPLOADED }
                .sumOf { chunkDurations.getOrElse(it) { 0L } },
            recognizedSeconds = run {
                val durationSeconds = totalDuration / 1000L
                val serverSeconds = conspectDetails?.recognizedSeconds ?: 0L
                if (serverSeconds > 0L) {
                    serverSeconds.coerceAtMost(durationSeconds)
                } else if (recognized) {
                    durationSeconds
                } else {
                    0L
                }
            }
        )
        return SessionRow(item = item, sortKey = sorted.maxOfOrNull { it.createdAtMs } ?: createdAt)
    }

    private fun resolveDuration(path: String): Long {
        durationCacheMs[path]?.let { return it }
        val ms = runCatching {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(path)
            val meta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            retriever.release()
            meta?.toLongOrNull()
        }.getOrNull()?.coerceAtLeast(500L) ?: (AppConfig.Audio.chunkDurationSec * 1000L)
        durationCacheMs[path] = ms
        return ms
    }

    private fun mergeStatus(statuses: List<UploadStatus>): UploadStatus {
        if (statuses.any { it == UploadStatus.REJECTED }) return UploadStatus.REJECTED
        if (statuses.any { it == UploadStatus.FAILED }) return UploadStatus.FAILED
        if (statuses.any { it == UploadStatus.UPLOADING }) return UploadStatus.UPLOADING
        if (statuses.any { it == UploadStatus.PENDING }) return UploadStatus.PENDING
        return UploadStatus.UPLOADED
    }

    private fun parseMetadataValue(metadata: String?, key: String): String? {
        if (metadata.isNullOrBlank()) return null
        return metadata
            .split(';')
            .firstOrNull { it.startsWith("$key=") }
            ?.substringAfter('=')
            ?.takeIf { it.isNotBlank() }
    }

    private fun locateChunk(durations: List<Long>, targetMs: Long): Triple<Int, Long, Long> {
        if (durations.isEmpty()) return Triple(0, 0L, 0L)
        var accumulated = 0L
        durations.forEachIndexed { index, duration ->
            val next = accumulated + duration
            if (targetMs < next) {
                return Triple(index, (targetMs - accumulated).coerceAtLeast(0L), accumulated)
            }
            accumulated = next
        }
        val lastIndex = durations.lastIndex
        return Triple(lastIndex, (durations[lastIndex] - 1L).coerceAtLeast(0L), durations.dropLast(1).sum())
    }

    private fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "%02d:%02d".format(minutes, seconds)
    }

    companion object {
        private const val PREFS_NAME = "recorder_preferences"
        private const val KEY_FAR_MODE = "far_mode"
        private const val KEY_PAUSE_ON_INTERRUPTION = "pause_on_interruption"
        private const val KEY_PAUSE_AUDIO_ON_LEAVE = "pause_audio_on_leave"
        private const val KEY_RECOGNITION_LANGUAGE = "recognition_language"
        private const val KEY_ENVIRONMENT_PROFILE = "environment_profile"
    }

    override fun onCleared() {
        persistPlaybackPosition()
        super.onCleared()
        elapsedJob?.cancel()
        storageJob?.cancel()
        playbackMonitorJob?.cancel()
        stopPlayerOnly()
        idleMicMonitor.release()
    }
}

private data class SessionRow(
    val item: RecordingListItem,
    val sortKey: Long
)
