@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.querydoc.lecturerecorder.ui

import android.content.res.Configuration

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.querydoc.lecturerecorder.config.AppConfig
import com.querydoc.lecturerecorder.data.local.UploadStatus
import com.querydoc.lecturerecorder.recording.EnvironmentProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

@Composable
fun RecorderScreen(
    state: StateFlow<RecorderUiState>,
    onStartRecording: () -> Unit,
    onToggleFarLecturerMode: () -> Unit,
    onSetPauseOnInterruptions: (Boolean) -> Unit,
    onSetEnvironmentProfile: (EnvironmentProfile) -> Unit,
    onSetRecognitionLanguage: (RecognitionLanguage) -> Unit,
    onLogout: () -> Unit,
    onPauseOrResumeRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onPlayRecording: (String, Float?) -> Unit,
    onPausePlaybackForItem: (String) -> Unit,
    onStopPlaybackForItem: (String) -> Unit,
    onSeekRecording: (String, Float) -> Unit,
    onDeleteRecordings: (Set<String>, Boolean) -> Unit,
    onBrightnessRequested: (Float?) -> Unit,
    onRequestConspect: (String) -> Unit,
    onDismissConspect: () -> Unit,
    onOpenConspects: () -> Unit,
    onRefreshUsage: () -> Unit,
    onOpenPlans: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenImport: () -> Unit,
    onDismissImport: () -> Unit,
    unreadNotifications: Int,
    onOpenNotifications: () -> Unit,
    isMinor: Boolean = false,
) {
    val uiState by state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    var focusedItemId by remember { mutableStateOf<String?>(null) }
    var lingeringItemId by remember { mutableStateOf<String?>(null) }
    var lastPlayingItemId by remember { mutableStateOf<String?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    val selectedMap = remember { mutableStateMapOf<String, Boolean>() }
    val seekByItem = remember { mutableStateMapOf<String, Float>() }
    var deleteTargets by remember { mutableStateOf<Set<String>?>(null) }
    val selectedIds: Set<String> = selectedMap.filterValues { it }.keys
    val rootTapInteraction = remember { MutableInteractionSource() }

    LaunchedEffect(uiState.isRecording, uiState.energySaverEnabled) {
        if (uiState.isRecording && uiState.energySaverEnabled) {
            onBrightnessRequested(AppConfig.Power.recordingScreenBrightness)
        } else {
            onBrightnessRequested(null)
        }
    }

    LaunchedEffect(uiState.recordings) {
        val validIds = uiState.recordings.map { it.id }.toSet()
        selectedMap.keys.filter { it !in validIds }.forEach { selectedMap.remove(it) }
        if (selectedMap.none { it.value }) selectionMode = false
    }

    LaunchedEffect(focusedItemId, uiState.isPlayingLocalAudio, selectionMode) {
        if (selectionMode || focusedItemId == null || uiState.isPlayingLocalAudio) return@LaunchedEffect
        delay(5_000)
        if (!selectionMode && !uiState.isPlayingLocalAudio) focusedItemId = null
    }

    LaunchedEffect(uiState.importState?.stage) {
        if (uiState.importState?.stage == ImportStage.READY) {
            delay(8_000)
            onDismissImport()
        }
    }

    LaunchedEffect(uiState.isPlayingLocalAudio, uiState.currentPlaybackItemId) {
        if (uiState.isPlayingLocalAudio) {
            lastPlayingItemId = uiState.currentPlaybackItemId
            return@LaunchedEffect
        }
        val finishedId = lastPlayingItemId ?: return@LaunchedEffect
        val finishedNow = uiState.currentPlaybackItemId == finishedId &&
            uiState.playbackDurationMs > 0L &&
            uiState.playbackPositionMs >= (uiState.playbackDurationMs - 800L)
        if (finishedNow) {
            lingeringItemId = finishedId
            focusedItemId = null
            delay(1600)
            if (lingeringItemId == finishedId) lingeringItemId = null
        }
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val sectionShape = RoundedCornerShape(14.dp)
    val activeRecording = uiState.isRecording || uiState.isRecordingPaused
    val displayedRecording = uiState.recordings.firstOrNull { it.id == uiState.activeSessionId }
        ?: if (!activeRecording) uiState.recordings.firstOrNull() else null
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF4F6FB))
            .clickable(
                interactionSource = rootTapInteraction,
                indication = null,
                enabled = !selectionMode
            ) {
                focusedItemId = null
                lingeringItemId = null
            }
            .statusBarsPadding()
            .then(if (isLandscape) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "QueryDoc",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF0F172A)
                )
                Text(
                    text = "Запись лекции",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF64748B)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                NotificationBell(
                    unread = unreadNotifications,
                    onClick = onOpenNotifications,
                    tint = Color(0xFF475569),
                    modifier = Modifier.size(40.dp),
                )
                IconButton(
                    modifier = Modifier.size(40.dp),
                    onClick = onOpenPlans,
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountBalanceWallet,
                        contentDescription = "Тарифы и лимиты",
                        tint = Color(0xFF475569),
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(
                    modifier = Modifier.size(40.dp),
                    onClick = onOpenSettings,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Настройки",
                        tint = Color(0xFF475569),
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }

        Card(
            shape = sectionShape,
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE8ECF3))
        ) {
            val bonusMinutes = uiState.recordingBonusMinutes.coerceAtLeast(0)
            val limit = (uiState.recordingLimitMinutes + bonusMinutes).coerceAtLeast(1)
            val used = uiState.recordingUsedMinutes.coerceIn(0, limit)
            val fraction = (used.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
            val meterColor = if (uiState.isRecording && !uiState.isRecordingPaused) {
                levelColor(uiState.soundLevel)
            } else {
                Color(0xFF94A3B8)
            }
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!activeRecording && !isMinor) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    "Микрофон",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF475569),
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    levelWord(uiState.soundLevel),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = meterColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            LevelBar(
                                label = "",
                                level = uiState.soundLevel,
                                average = uiState.averageSoundLevel,
                                color = meterColor
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Лимит",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF475569),
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                if (uiState.usageLoaded) "$used / $limit мин" else "…",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF64748B),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = if (fraction > 0.9f) Color(0xFFDC2626) else Color(0xFF4338CA),
                            trackColor = Color(0xFFE2E8F0),
                        )
                    }
                }
                if (uiState.usageLoaded && bonusMinutes > 0) {
                    Text(
                        "${uiState.recordingLimitMinutes} мин по тарифу + $bonusMinutes мин",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B),
                    )
                }
                if (uiState.usageError.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            uiState.usageError,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFB91C1C),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRefreshUsage) { Text("Проверить") }
                    }
                } else if (
                    uiState.usageLoaded &&
                    bonusMinutes == 0 &&
                    uiState.recordingLimitMinutes <= 90 &&
                    uiState.recordingRemainingMinutes <= 15 &&
                    !uiState.isRecording
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Лимит почти закончился",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFB45309),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onOpenPlans, modifier = Modifier.padding(0.dp)) {
                            Text("Student — 12 часов", color = Color(0xFF4338CA))
                        }
                    }
                }
            }
        }

        if (uiState.statusText.contains("Не удалось") || uiState.statusText.contains("Нет сети") || uiState.statusText.contains("Ошибка")) {
            Text(
                uiState.statusText,
                modifier = Modifier.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFB91C1C),
            )
        }

        Card(
            shape = sectionShape,
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE8ECF3))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isMinor && !uiState.isRecording) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
                        Text(
                            "Запись и импорт аудио доступны с 18 лет — голос не обрабатывается.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF64748B),
                        )
                    }
                } else if (!uiState.isRecording) {
                    ControlButton(
                        icon = Icons.Filled.FiberManualRecord,
                        label = "Запись",
                        enabled = true,
                        accent = Color(0xFFEF4444),
                        onClick = onStartRecording,
                    )
                    ControlButton(
                        icon = Icons.Filled.UploadFile,
                        label = "Импорт",
                        enabled = true,
                        accent = Color(0xFF4338CA),
                        onClick = onOpenImport,
                    )
                } else {
                    ControlButton(
                        icon = if (uiState.isRecordingPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        label = if (uiState.isRecordingPaused) "Продолжить" else "Пауза",
                        enabled = true,
                        accent = Color(0xFF334155),
                        onClick = onPauseOrResumeRecording,
                    )
                    ControlButton(
                        icon = Icons.Filled.Stop,
                        label = "Стоп",
                        enabled = true,
                        accent = Color(0xFF334155),
                        onClick = onStopRecording,
                    )
                }
            }
        }

        Card(
            shape = sectionShape,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isLandscape) Modifier.height(360.dp) else Modifier.weight(1f)),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE8ECF3))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "История", style = MaterialTheme.typography.bodySmall)
                    if (selectionMode) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 4.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconChip(Icons.Filled.DoneAll, "Выбрать все", enabled = uiState.recordings.isNotEmpty()) {
                                uiState.recordings.forEach { selectedMap[it.id] = true }
                            }
                            IconChip(Icons.Filled.DeleteSweep, "Удалить выбранные", enabled = selectedIds.isNotEmpty()) {
                                deleteTargets = selectedIds.toSet()
                            }
                            IconChip(Icons.Filled.Close, "Отмена", enabled = true) {
                                selectionMode = false
                                selectedMap.clear()
                            }
                        }
                    }
                }

                uiState.importState?.let { importState ->
                    ImportProgressCard(
                        state = importState,
                        onOpenConspects = onOpenConspects,
                        onDismiss = onDismissImport,
                    )
                }

                val recognizing = displayedRecording?.conspectStatus == "queued" ||
                    displayedRecording?.conspectStatus == "running"
                if (activeRecording || recognizing) {
                    RecordingStatusCard(
                        uiState = uiState,
                        displayedRecording = displayedRecording,
                        activeRecording = activeRecording
                    )
                }

                val visibleRecordings = uiState.recordings
                if (visibleRecordings.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "Пока нет записей",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color(0xFF334155),
                        )
                        Text(
                            text = if (isMinor) "Записи аудио для аккаунтов 16–17 лет недоступны." else "Нажмите «Запись» или «Импорт», чтобы начать",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF64748B),
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                } else {
                    val listTapInteraction = remember { MutableInteractionSource() }
                    val dateGroups = HistoryBucket.entries
                        .map { bucket -> bucket to visibleRecordings.filter { historyBucket(it.createdAtMs) == bucket } }
                        .filter { it.second.isNotEmpty() }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = listTapInteraction,
                                indication = null,
                                enabled = !selectionMode
                            ) {
                                focusedItemId = null
                                lingeringItemId = null
                            },
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        dateGroups.forEach { (bucket, rows) ->
                            item(key = "date_${bucket.name}") {
                                HistoryDateHeader(bucket = bucket, count = rows.size)
                            }
                            items(rows, key = { it.id }) { item ->
                            val isCurrent = item.id == uiState.currentPlaybackItemId
                            val isFocused = focusedItemId == item.id || lingeringItemId == item.id || (isCurrent && uiState.isPlayingLocalAudio)
                            val progress = if (isCurrent) {
                                val dur = uiState.playbackDurationMs.coerceAtLeast(1L)
                                (uiState.playbackPositionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                            } else {
                                seekByItem[item.id] ?: 0f
                            }
                            RecordingItemRow(
                                item = item,
                                isCurrent = isCurrent,
                                isFocused = isFocused,
                                isSelected = selectedMap[item.id] == true,
                                isSelectionMode = selectionMode,
                                isRecordingNow = uiState.isRecording,
                                isPlayingNow = isCurrent && uiState.isPlayingLocalAudio,
                                isPausedNow = isCurrent && uiState.isPlaybackPaused,
                                progress = progress,
                                playbackPositionMs = if (isCurrent) uiState.playbackPositionMs else (item.durationMs * progress).toLong(),
                                playbackDurationMs = if (isCurrent) uiState.playbackDurationMs else item.durationMs,
                                onFocus = {
                                    focusedItemId = item.id
                                    lingeringItemId = null
                                },
                                onEnterSelection = {
                                    selectionMode = true
                                    selectedMap[item.id] = !(selectedMap[item.id] ?: false)
                                },
                                onToggleSelection = { selectedMap[item.id] = !(selectedMap[item.id] ?: false) },
                                onPlay = { id, start -> onPlayRecording(id, start) },
                                onPause = onPausePlaybackForItem,
                                onStop = onStopPlaybackForItem,
                                onSeek = { id, value ->
                                    seekByItem[id] = value
                                    onSeekRecording(id, value)
                                },
                                onRequestConspect = onRequestConspect
                            )
                            }
                        }
                    }
                }
            }
        }
    }

    deleteTargets?.let { targets ->
        AlertDialog(
            onDismissRequest = { deleteTargets = null },
            title = { Text("Удалить записи?") },
            text = {
                Text(
                    "«С устройства» удалит локальные аудиофайлы и карточки — конспекты останутся. " +
                        "«Везде» удалит аудио, транскрипт и конспект с сервера и устройства."
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            deleteTargets = null
                            targets.forEach {
                                selectedMap.remove(it)
                                seekByItem.remove(it)
                                if (focusedItemId == it) focusedItemId = null
                                if (lingeringItemId == it) lingeringItemId = null
                            }
                            selectionMode = false
                            onDeleteRecordings(targets, false)
                        }
                    ) { Text("С устройства") }
                    TextButton(
                        onClick = {
                            deleteTargets = null
                            targets.forEach {
                                selectedMap.remove(it)
                                seekByItem.remove(it)
                                if (focusedItemId == it) focusedItemId = null
                                if (lingeringItemId == it) lingeringItemId = null
                            }
                            selectionMode = false
                            onDeleteRecordings(targets, true)
                        }
                    ) { Text("Везде", color = Color(0xFFDC2626)) }
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargets = null }) { Text("Отмена") }
            },
        )
    }

    uiState.conspectDialog?.let { conspect ->
        AlertDialog(
            onDismissRequest = onDismissConspect,
            title = { Text(if (conspect.status == "completed") "Конспект" else "Конспект не готов") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (conspect.status == "completed") {
                        ConspectMarkdown(conspect.markdown.ifBlank { "Конспект пуст." })
                    } else {
                        Text(
                            text = conspect.error.ifBlank { "Не удалось подготовить конспект." },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissConspect) { Text("Закрыть") }
            },
        )
    }
}

private enum class HistoryBucket(val label: String) {
    TODAY("Сегодня"),
    YESTERDAY("Вчера"),
    THIS_WEEK("На этой неделе"),
    EARLIER("Ранее"),
}

private fun historyBucket(createdAtMs: Long): HistoryBucket {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(createdAtMs.coerceAtLeast(0L)).atZone(zone).toLocalDate()
    val today = java.time.LocalDate.now(zone)
    val days = java.time.temporal.ChronoUnit.DAYS.between(date, today)
    return when {
        days <= 0L -> HistoryBucket.TODAY
        days == 1L -> HistoryBucket.YESTERDAY
        days <= 7L -> HistoryBucket.THIS_WEEK
        else -> HistoryBucket.EARLIER
    }
}

@Composable
private fun HistoryDateHeader(bucket: HistoryBucket, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(modifier = Modifier.size(6.dp).background(Color(0xFF818CF8), CircleShape))
        Text(
            text = bucket.label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF64748B),
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF94A3B8),
        )
    }
}

@Composable
private fun IconChip(icon: ImageVector, contentDescription: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(
        modifier = Modifier
            .size(40.dp)
            .background(if (enabled) Color(0xFFE0E7FF) else Color(0xFFE2E8F0), CircleShape)
            .border(1.dp, if (enabled) Color(0xFFC7D2FE) else Color(0xFFCBD5E1), CircleShape),
        onClick = onClick,
        enabled = enabled,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) Color(0xFF4338CA) else Color(0xFF94A3B8),
            modifier = Modifier.size(19.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecordingItemRow(
    item: RecordingListItem,
    isCurrent: Boolean,
    isFocused: Boolean,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    isRecordingNow: Boolean,
    isPlayingNow: Boolean,
    isPausedNow: Boolean,
    progress: Float,
    playbackPositionMs: Long,
    playbackDurationMs: Long,
    onFocus: () -> Unit,
    onEnterSelection: () -> Unit,
    onToggleSelection: () -> Unit,
    onPlay: (String, Float?) -> Unit,
    onPause: (String) -> Unit,
    onStop: (String) -> Unit,
    onSeek: (String, Float) -> Unit,
    onRequestConspect: (String) -> Unit
) {
    val safeDuration = playbackDurationMs.coerceAtLeast(1L)
    var sliderState by remember(progress, safeDuration) { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    val isRecognizing = item.conspectStatus == "queued" || item.conspectStatus == "running"
    var clockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val recognitionCreatedMs = remember(item.conspectCreatedAt) {
        runCatching { Instant.parse(item.conspectCreatedAt).toEpochMilli() }.getOrDefault(0L)
    }
    LaunchedEffect(isRecognizing, recognitionCreatedMs) {
        while (isRecognizing) {
            clockMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { if (isSelectionMode) onToggleSelection() else onFocus() },
                onLongClick = { if (isSelectionMode) onToggleSelection() else onEnterSelection() }
            ),
        colors = CardDefaults.cardColors(containerColor = if (isSelected) Color(0xFFDDEAFD) else Color.White),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) Color(0xFF93C5FD) else Color(0xFFE8ECF3)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatusBadge(status = item.status, stage = item.stage)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.createdAtLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF0F172A),
                        maxLines = 1
                    )
                    Text(
                        text = itemHint(item),
                        style = MaterialTheme.typography.labelSmall,
                        color = hintColor(item),
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.conspectStatus == "completed") {
                        Row(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .background(Color(0xFFF1F5F9), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                Icons.Filled.Folder,
                                contentDescription = null,
                                tint = Color(0xFF64748B),
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = item.conspectSubject.ifBlank { "Без предмета" },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Text(
                    text = if (isCurrent) {
                        "${formatDurationMs(playbackPositionMs)}/${formatDurationMs(safeDuration)}"
                    } else {
                        formatDurationMs(safeDuration)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF475569)
                )
            }
            val uploadFraction = if (item.totalChunks > 0) {
                item.uploadedChunks.toFloat() / item.totalChunks.toFloat()
            } else 0f
            when {
                item.uploadedChunks < item.totalChunks && item.status != UploadStatus.FAILED && item.status != UploadStatus.REJECTED -> {
                    LinearProgressIndicator(
                        progress = { uploadFraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().padding(top = 3.dp),
                    )
                    Text(
                        text = "Загрузка в облако: ${item.uploadedChunks} из ${item.totalChunks}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF0284C7),
                    )
                }
                item.conspectStatus == "queued" || item.conspectStatus == "running" -> {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().padding(top = 3.dp),
                    )
                    val elapsed = clockMs - recognitionCreatedMs
                    val elapsedLabel = if (recognitionCreatedMs > 0L) {
                        " · прошло ${formatElapsed(elapsed)}"
                    } else ""
                    val etaLabel = if (item.conspectEtaSeconds > 0L) {
                        " · " + if (item.conspectEtaSeconds < 60L) {
                            "меньше минуты"
                        } else {
                            "≈ ${(item.conspectEtaSeconds / 60L).coerceAtLeast(1L)} мин"
                        }
                    } else ""
                    Text(
                        text = if (item.conspectStatus == "queued") {
                            "В очереди на распознавание$elapsedLabel$etaLabel"
                        } else {
                            "Распознаётся…$elapsedLabel$etaLabel"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF7C3AED),
                    )
                }
                item.conspectStatus == "payment_required" -> {
                    Text(
                        text = "Запись сохранена. Нужна оплата для расшифровки.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFB45309),
                    )
                    TextButton(onClick = { onRequestConspect(item.id) }) {
                        Text("Докупить часы", color = Color(0xFF4338CA))
                    }
                }
                item.conspectStatus == "failed" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Не удалось распознать",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFDC2626),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onRequestConspect(item.id) }) {
                            Text("Повторить", color = Color(0xFF4338CA))
                        }
                    }
                }
                item.status == UploadStatus.UPLOADED &&
                    item.stage == RecordingStage.CLOUD &&
                    (item.conspectStatus.isBlank() || item.conspectStatus == "not_started") -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Распознавание не запущено",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF0284C7),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onRequestConspect(item.id) }) {
                            Text("Распознать", color = Color(0xFF4338CA))
                        }
                    }
                }
            }
            if (isFocused) {
                if (!isRecordingNow) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(modifier = Modifier.size(26.dp), onClick = {
                            if (isPlayingNow) {
                                onStop(item.id)
                            } else if (isPausedNow) {
                                onPlay(item.id, null)
                            } else {
                                onPlay(item.id, sliderState)
                            }
                        }) {
                            Icon(
                                imageVector = if (isPlayingNow) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlayingNow) "Стоп" else "Воспроизвести",
                                tint = Color(0xFF0F172A),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            modifier = Modifier.size(26.dp),
                            onClick = { onPause(item.id) },
                            enabled = isCurrent && (isPlayingNow || isPausedNow)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = "Пауза",
                                tint = if (isCurrent && (isPlayingNow || isPausedNow)) Color(0xFF0F172A) else Color(0xFF94A3B8),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (item.status == UploadStatus.UPLOADED) {
                            IconButton(
                                modifier = Modifier.size(26.dp),
                                onClick = { onRequestConspect(item.id) }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Description,
                                    contentDescription = "Сделать конспект",
                                    tint = Color(0xFF4338CA),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Slider(
                            modifier = Modifier
                                .weight(1f)
                                .height(20.dp),
                            value = sliderState,
                            onValueChange = { sliderState = it },
                            onValueChangeFinished = { onSeek(item.id, sliderState) },
                            valueRange = 0f..1f
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingStatusCard(
    uiState: RecorderUiState,
    displayedRecording: RecordingListItem?,
    activeRecording: Boolean
) {
    val uploadedSeconds = (displayedRecording?.uploadedDurationMs ?: 0L) / 1000L
    val recognizedSeconds = displayedRecording?.recognizedSeconds ?: 0L
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        border = if (activeRecording) {
            BorderStroke(1.dp, if (uiState.isRecordingPaused) Color(0xFFF59E0B) else Color(0xFF34D399))
        } else null,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(Color(0xFF0B1320), Color(0xFF1F3B5A))))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (activeRecording) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(
                                    if (uiState.isRecordingPaused) Color(0xFFF59E0B) else Color(0xFF34D399),
                                    CircleShape
                                )
                        )
                    }
                    Text(
                        text = when {
                            uiState.isRecordingPaused -> "Текущая запись · пауза"
                            uiState.isRecording -> "Текущая запись"
                            displayedRecording != null -> "Последняя запись"
                            else -> "Готово к записи"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                }
                if (activeRecording) {
                    Text(
                        text = "Записано: ${uiState.elapsedSeconds} с",
                        color = Color(0xFFDDEAFD),
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        text = "Загружено в облако: $uploadedSeconds с",
                        color = Color(0xFFDDEAFD),
                        style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(Modifier.height(2.dp))
                    val waveformBars = (List(28) { 0f } + uiState.waveform).takeLast(28)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        waveformBars.forEach { level ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height((4f + 20f * level.coerceIn(0f, 1f)).dp)
                                    .background(
                                        if (uiState.isRecordingPaused) Color(0xFFF59E0B) else Color(0xFF34D399),
                                        RoundedCornerShape(2.dp)
                                    )
                            )
                        }
                    }
                } else if (displayedRecording != null) {
                    val recognizing = displayedRecording.conspectStatus == "queued" ||
                        displayedRecording.conspectStatus == "running"
                    val failed = displayedRecording.stage == RecordingStage.FAILED ||
                        displayedRecording.status == UploadStatus.FAILED ||
                        displayedRecording.status == UploadStatus.REJECTED
                    val recognitionLine = when {
                        recognizedSeconds > 0L -> "Распознано: $recognizedSeconds с"
                        recognizing -> "Распознаётся…"
                        failed -> "Не распознано"
                        displayedRecording.stage == RecordingStage.RECOGNIZED ->
                            "Распознано: ${displayedRecording.durationMs / 1000L} с"
                        else -> "Распознано: 0 с"
                    }
                    Text(
                        text = recognitionLine,
                        color = Color(0xFFDDEAFD),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

private fun levelWord(level: Float): String = when {
    level < 0.02f -> "Тишина"
    level < 0.18f -> "Тихо"
    level < 0.82f -> "Хорошо"
    else -> "Громко"
}

@Composable
private fun ControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val diameter = 64.dp
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier
                .size(diameter)
                .background(
                    if (enabled) accent.copy(alpha = 0.10f) else Color(0xFFE2E8F0),
                    CircleShape,
                )
                .border(
                    1.dp,
                    if (enabled) accent.copy(alpha = 0.28f) else Color(0xFFCBD5E1),
                    CircleShape,
                ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) accent else Color(0xFF94A3B8),
                modifier = Modifier.size(25.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) Color(0xFF334155) else Color(0xFF94A3B8),
            maxLines = 1,
        )
    }
}

private fun stageColor(stage: RecordingStage): Color = when (stage) {
    RecordingStage.LOCAL -> Color(0xFFF59E0B)
    RecordingStage.CLOUD -> Color(0xFF0284C7)
    RecordingStage.RECOGNIZED -> Color(0xFF16A34A)
    RecordingStage.FAILED -> Color(0xFFDC2626)
}

private fun formatElapsed(ms: Long): String {
    val total = (ms / 1_000L).coerceAtLeast(0L)
    val minutes = total / 60L
    val seconds = total % 60L
    return if (minutes > 0) "%d:%02d".format(minutes, seconds) else "0:%02d".format(seconds)
}

private fun itemHint(item: RecordingListItem): String = when {
    item.status == UploadStatus.REJECTED -> "Слишком короткая — сохранена на устройстве"
    item.uploadedChunks < item.totalChunks && item.status != UploadStatus.FAILED -> "Загрузка в облако"
    item.conspectStatus == "queued" -> "В очереди на распознавание"
    item.conspectStatus == "running" -> "Распознаётся…"
    item.conspectStatus == "failed" -> "Ошибка распознавания"
    else -> stageHint(item.stage)
}

private fun hintColor(item: RecordingListItem): Color = when {
    item.status == UploadStatus.REJECTED -> Color(0xFFB45309)
    item.conspectStatus == "failed" -> Color(0xFFDC2626)
    item.conspectStatus == "queued" || item.conspectStatus == "running" -> Color(0xFF7C3AED)
    item.uploadedChunks < item.totalChunks && item.status != UploadStatus.FAILED -> Color(0xFF0284C7)
    else -> stageColor(item.stage)
}

private fun stageHint(stage: RecordingStage): String = when (stage) {
    RecordingStage.LOCAL -> "Записано на устройстве"
    RecordingStage.CLOUD -> "Загружено в облако"
    RecordingStage.RECOGNIZED -> "Конспект готов"
    RecordingStage.FAILED -> "Нужно повторить загрузку"
}

@Composable
private fun StatusBadge(status: UploadStatus, stage: RecordingStage) {
    val color = stageColor(stage)
    val icon = when (stage) {
        RecordingStage.LOCAL -> Icons.Filled.Mic
        RecordingStage.CLOUD -> if (status == UploadStatus.UPLOADING) Icons.Filled.CloudUpload else Icons.Filled.CloudDone
        RecordingStage.RECOGNIZED -> Icons.Filled.CheckCircle
        RecordingStage.FAILED -> Icons.Filled.ErrorOutline
    }
    Box(
        modifier = Modifier
            .size(36.dp)
            .background(color.copy(alpha = 0.14f), CircleShape)
            .border(1.dp, color.copy(alpha = 0.30f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "Статус: ${stage.label}",
            tint = color,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun StatusIcon(status: UploadStatus) {
    val (icon, tint, cd) = when (status) {
        UploadStatus.PENDING -> Triple(Icons.Filled.Schedule, Color(0xFF94A3B8), "Ожидает")
        UploadStatus.UPLOADING -> Triple(Icons.Filled.CloudUpload, Color(0xFF0284C7), "Загружается")
        UploadStatus.UPLOADED -> Triple(Icons.Filled.CheckCircle, Color(0xFF16A34A), "Загружено")
        UploadStatus.FAILED -> Triple(Icons.Filled.ErrorOutline, Color(0xFFDC2626), "Ошибка")
        UploadStatus.REJECTED -> Triple(Icons.Filled.ErrorOutline, Color(0xFFB45309), "Слишком короткая")
    }
    Icon(imageVector = icon, contentDescription = cd, tint = tint, modifier = Modifier.size(14.dp))
}

@Composable
private fun LevelBar(label: String, level: Float, average: Float, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .background(Color(0xFFE2E8F0), RoundedCornerShape(8.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(level.coerceIn(0f, 1f))
                    .height(8.dp)
                    .background(color, RoundedCornerShape(8.dp))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(average.coerceIn(0f, 1f))
                    .height(8.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(8.dp)
                        .background(Color(0xFF0F172A), RoundedCornerShape(2.dp))
                )
            }
        }
    }
}

private fun levelColor(level: Float): Color {
    return when {
        level < 0.18f -> Color(0xFFF59E0B)
        level < 0.82f -> Color(0xFF22C55E)
        else -> Color(0xFFEF4444)
    }
}

private fun formatDuration(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return "%02d:%02d:%02d".format(h, m, s)
}

private fun formatDurationMs(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%02d:%02d".format(m, s)
}


@Composable
private fun ImportProgressCard(
    state: ImportUiState,
    onOpenConspects: () -> Unit,
    onDismiss: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = when (state.stage) {
                ImportStage.ERROR -> Color(0xFFFEF2F2)
                ImportStage.READY -> Color(0xFFECFDF5)
                else -> Color(0xFFEEF2FF)
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                if (state.batchTotal > 1) "Импорт лекций · ${state.batchIndex} из ${state.batchTotal}" else "Импорт лекции",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF475569),
            )
            if (state.fileName.isNotBlank()) {
                Text(state.fileName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A), maxLines = 1)
            }
            Text(
                state.message.ifBlank { "Обрабатываем файл…" },
                style = MaterialTheme.typography.bodySmall,
                color = if (state.stage == ImportStage.ERROR) Color(0xFFB91C1C) else Color(0xFF4338CA),
            )
            if (state.stage == ImportStage.PREPARING || state.stage == ImportStage.UPLOADING || state.stage == ImportStage.PROCESSING) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    color = Color(0xFF4338CA),
                    trackColor = Color(0xFFE2E8F0),
                )
            }
            when (state.stage) {
                ImportStage.READY -> TextButton(onClick = onOpenConspects) { Text("Открыть конспекты") }
                ImportStage.ERROR, ImportStage.PROCESSING -> TextButton(onClick = onDismiss) { Text("Закрыть") }
                else -> Unit
            }
        }
    }
}
