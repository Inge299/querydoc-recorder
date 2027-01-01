@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.querydoc.lecturerecorder.ui

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.querydoc.lecturerecorder.data.remote.ApiClient
import com.querydoc.lecturerecorder.data.remote.ApiResult
import com.querydoc.lecturerecorder.data.remote.AudioSessionSource
import com.querydoc.lecturerecorder.data.remote.GroupLibraryItem
import com.querydoc.lecturerecorder.config.AppLinks
import com.querydoc.lecturerecorder.data.remote.SubjectSummary
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupLibraryReaderScreen(
    api: ApiClient,
    groupId: String,
    item: GroupLibraryItem,
    onBack: () -> Unit,
    canTakeQuiz: Boolean = true,
) {
    var audio by remember(item.id) { mutableStateOf<AudioSessionSource?>(null) }
    var loadingAudio by remember(item.id) { mutableStateOf(true) }
    var audioError by remember(item.id) { mutableStateOf("") }
    var player by remember(item.id) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(item.id) { mutableStateOf(false) }
    var paused by remember(item.id) { mutableStateOf(false) }
    var showTimeline by remember(item.id) { mutableStateOf(false) }
    var timelineQuery by remember(item.id) { mutableStateOf("") }
    var timelineExpandedBuckets by remember(item.id) { mutableStateOf<Set<Long>>(emptySet()) }
    var positionMs by remember(item.id) { mutableStateOf(0L) }
    var durationMs by remember(item.id) { mutableStateOf(0L) }
    var playbackOffsetMs by remember(item.id) { mutableStateOf(0L) }
    var quizSubject by remember(item.id) { mutableStateOf<SubjectSummary?>(null) }
    var quizError by remember(item.id) { mutableStateOf("") }
    var reportOpen by remember(item.id) { mutableStateOf(false) }
    var reportReason by remember(item.id) { mutableStateOf("prohibited") }
    var reportDetails by remember(item.id) { mutableStateOf("") }
    var reportBusy by remember(item.id) { mutableStateOf(false) }
    var reportError by remember(item.id) { mutableStateOf("") }
    var reportSent by remember(item.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(item.id, item.sourceSessionId) {
        loadingAudio = true
        if (item.sourceSessionId.isBlank()) {
            audioError = "У этого материала нет исходного аудио."
            loadingAudio = false
            return@LaunchedEffect
        }
        when (val result = api.audioSession(item.sourceSessionId)) {
            is ApiResult.Ok -> audio = result.value
            is ApiResult.Failure -> audioError = result.message
        }
        loadingAudio = false
    }
    DisposableEffect(item.id) {
        onDispose {
            player?.release()
            player = null
        }
    }
    LaunchedEffect(playing, player) {
        while (playing) {
            positionMs = (playbackOffsetMs + (player?.currentPosition?.toLong() ?: 0L)).coerceAtLeast(0L)
            delay(500)
        }
    }
    BackHandler { onBack() }

    fun playFrom(globalMs: Long, autoplay: Boolean = true) {
        val source = audio ?: return
        var offset = 0L
        val chunk = source.chunks.firstOrNull { candidate ->
            val end = offset + candidate.durationMs.coerceAtLeast(1L)
            if (globalMs in offset until end) true else {
                offset = end
                false
            }
        } ?: source.chunks.firstOrNull() ?: return
        val localMs = (globalMs - offset).coerceAtLeast(0L).toInt()
        val totalMs = source.chunks.sumOf { it.durationMs.coerceAtLeast(1L) }
        player?.release()
        playing = false
        paused = false
        playbackOffsetMs = offset
        durationMs = totalMs
        positionMs = globalMs.coerceIn(0L, totalMs)
        val next = MediaPlayer()
        player = next
        runCatching {
            next.setDataSource(chunk.url)
            next.setOnPreparedListener {
                it.seekTo(localMs)
                if (autoplay) {
                    it.start()
                    playing = true
                    paused = false
                } else {
                    playing = false
                    paused = true
                }
            }
            next.setOnCompletionListener {
                playing = false
                paused = false
                positionMs = durationMs
            }
            next.setOnErrorListener { _, _, _ ->
                playing = false
                paused = false
                audioError = "Не удалось воспроизвести аудио"
                true
            }
            next.prepareAsync()
        }.onFailure {
            playing = false
            audioError = it.message ?: "Не удалось воспроизвести аудио"
        }
    }

    fun togglePlayback() {
        if (playing) {
            player?.pause()
            playing = false
            paused = true
        } else if (paused && player != null) {
            player?.start()
            playing = true
            paused = false
        } else {
            playFrom(0L)
        }
    }

    fun stopPlayback() {
        player?.release()
        player = null
        playing = false
        paused = false
        positionMs = 0L
        durationMs = 0L
        playbackOffsetMs = 0L
    }

    fun seekToFraction(fraction: Float) {
        if (durationMs <= 0L || player == null) return
        val wasPlaying = playing
        val target = (durationMs * fraction.coerceIn(0f, 1f)).toLong()
        playFrom(target, autoplay = wasPlaying)
    }

    val timelineDuration = durationMs.coerceAtLeast(item.timeline.maxOfOrNull { it.endMs } ?: 0L)
    val timelineBucket = if (timelineDuration > 0L) (positionMs.coerceIn(0L, timelineDuration) / 600_000L) else 0L
    LaunchedEffect(showTimeline) {
        if (showTimeline) {
            timelineQuery = ""
            timelineExpandedBuckets = setOf(timelineBucket)
        }
    }

    val activeQuiz = quizSubject
    if (activeQuiz != null) {
        SubjectQuizScreen(
            api = api,
            subject = activeQuiz,
            groupId = groupId,
            groupSubjectId = item.groupSubjectId,
            groupLibraryItemId = item.id,
            onBack = { quizSubject = null },
            onFinished = { quizSubject = null },
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF4F6FB))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Назад", tint = Color(0xFF0F172A))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Конспект группы", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
                Text(item.groupSubjectName.ifBlank { item.subject.ifBlank { "Без предмета" } }, style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))
            }
            IconButton(onClick = {
                reportReason = "prohibited"
                reportDetails = ""
                reportError = ""
                reportSent = false
                reportOpen = true
            }) {
                Icon(Icons.Filled.ReportProblem, contentDescription = "Пожаловаться", tint = Color(0xFF64748B))
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .padding(bottom = if (playing || paused) 72.dp else 0.dp),
        ) {
            Text(item.title.ifBlank { "Конспект" }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
            Text(
                "Добавил: ${groupUploaderLabel(item)}",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF64748B),
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(
                "Материал из общей библиотеки группы. Личная копия автора не изменяется.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF64748B),
                modifier = Modifier.padding(top = 2.dp, bottom = 12.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (canTakeQuiz) {
                Button(
                    onClick = {
                        val wanted = item.groupSubjectName.ifBlank { item.subject }.trim()
                        if (wanted.isBlank()) {
                            quizError = "У материала не указан предмет."
                            return@Button
                        }
                        if (item.markdownSnapshot.isBlank()) {
                            quizError = "В материале нет текста для проверки."
                            return@Button
                        }
                        quizError = ""
                        quizSubject = SubjectSummary(id = item.id, name = wanted, count = 1)
                    },
                ) {
                    Text("Пройти проверку")
                }
                }
            }
            if (canTakeQuiz && quizError.isNotBlank()) {
                Text(
                    quizError,
                    color = Color(0xFF92400E),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
            when {
                loadingAudio -> CircularProgressIndicator(color = Color(0xFF4338CA), modifier = Modifier.padding(8.dp))
                audioError.isNotBlank() -> Text(audioError, color = Color(0xFF92400E), style = MaterialTheme.typography.bodySmall)
                else -> {
                    val source = audio
                    Row(
                        modifier = Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(onClick = { togglePlayback() }) {
                            Icon(
                                if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (playing) "Пауза" else "Слушать",
                                tint = Color(0xFF4338CA),
                            )
                        }
                        Text(if (source?.chunks.isNullOrEmpty()) "Аудио недоступно" else "Слушать лекцию", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF334155))
                    }
                }
            }

            if (item.timeline.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showTimeline = true
                        }
                        .padding(top = 18.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Таймкоды (${item.timeline.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF0F172A),
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.Filled.ExpandMore,
                        contentDescription = "Открыть таймкоды",
                        tint = Color(0xFF64748B),
                    )
                }
            }

            Text("Конспект", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A), modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
            ConspectMarkdown(item.markdownSnapshot.ifBlank { "Конспект пуст." })
        }
        }
        if (playing || paused) {
            GroupAudioMiniPlayer(
                title = item.title.ifBlank { "Конспект" },
                isPlaying = playing,
                positionMs = positionMs,
                durationMs = durationMs,
                onToggle = ::togglePlayback,
                onStop = ::stopPlayback,
                onSeek = ::seekToFraction,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }


    if (showTimeline) {
        val normalizedQuery = timelineQuery.trim().lowercase(Locale.getDefault())
        val filteredTimeline = item.timeline.filter { entry ->
            normalizedQuery.isBlank() ||
                entry.text.lowercase(Locale.getDefault()).contains(normalizedQuery) ||
                formatTimeline(entry.startMs).contains(normalizedQuery)
        }
        val allGroupedTimeline = item.timeline.groupBy { it.startMs / 600_000L }.toSortedMap()
        val groupedTimeline = filteredTimeline.groupBy { it.startMs / 600_000L }.toSortedMap()
        val timelineListState = rememberLazyListState()
        val expandedForSearch: (Long) -> Boolean = { bucket ->
            normalizedQuery.isNotBlank() || bucket in timelineExpandedBuckets
        }
        ModalBottomSheet(
            onDismissRequest = { showTimeline = false },
            containerColor = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Таймкоды",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A),
                        )
                        Text(
                            "${formatTimeline(positionMs.coerceAtMost(timelineDuration))} / ${formatTimeline(timelineDuration)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF64748B),
                        )
                    }
                    TextButton(
                        onClick = {
                            timelineQuery = ""
                            timelineExpandedBuckets = setOf(timelineBucket)
                            if (allGroupedTimeline.containsKey(timelineBucket)) {
                                val targetIndex = allGroupedTimeline.keys.takeWhile { it != timelineBucket }.size
                                scope.launch {
                                    delay(80)
                                    timelineListState.animateScrollToItem(targetIndex)
                                }
                            }
                        },
                    ) {
                        Text("К текущему", color = Color(0xFF4338CA))
                    }
                }
                OutlinedTextField(
                    value = timelineQuery,
                    onValueChange = { timelineQuery = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    placeholder = { Text("Поиск по таймкодам") },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = Color(0xFF64748B))
                    },
                    trailingIcon = if (timelineQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { timelineQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Очистить поиск", tint = Color(0xFF64748B))
                            }
                        }
                    } else null,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
                if (groupedTimeline.isEmpty()) {
                    Text(
                        if (normalizedQuery.isBlank()) "Таймкодов пока нет." else "Ничего не найдено.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF64748B),
                        modifier = Modifier.padding(vertical = 18.dp),
                    )
                } else {
                    LazyColumn(
                        state = timelineListState,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
                    ) {
                        groupedTimeline.forEach { (bucket, entries) ->
                            val isOpen = expandedForSearch(bucket)
                            item(key = "bucket_$bucket") {
                                val startMs = bucket * 600_000L
                                val endMs = minOf(startMs + 600_000L, timelineDuration.coerceAtLeast(startMs + 1L)) - 1L
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = normalizedQuery.isBlank()) {
                                            timelineExpandedBuckets = if (isOpen) {
                                                timelineExpandedBuckets - bucket
                                            } else {
                                                timelineExpandedBuckets + bucket
                                            }
                                        }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        "${formatTimeline(startMs)}–${formatTimeline(endMs.coerceAtLeast(startMs))}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF0F172A),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "${entries.size} ${timelineWord(entries.size)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF64748B),
                                    )
                                    Icon(
                                        if (isOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = if (isOpen) "Свернуть" else "Развернуть",
                                        tint = Color(0xFF64748B),
                                    )
                                }
                            }
                            if (isOpen) {
                                items(entries) { entry ->
                                    val isCurrent = positionMs >= entry.startMs && positionMs < entry.endMs
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                if (isCurrent) Color(0xFFEEF2FF) else Color.Transparent,
                                                RoundedCornerShape(10.dp),
                                            )
                                            .clickable {
                                                playFrom(entry.startMs)
                                                showTimeline = false
                                            }
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Text(
                                            formatTimeline(entry.startMs),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color(0xFF4338CA),
                                        )
                                        Text(
                                            entry.text,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF334155),
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (reportOpen) {
        AlertDialog(
            onDismissRequest = { if (!reportBusy) reportOpen = false },
            title = { Text("Пожаловаться на материал?") },
            text = {
                Column {
                    if (reportSent) {
                        Text(
                            "Жалоба отправлена. Мы проверим материал и при необходимости удалим его.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF0F172A),
                        )
                    } else {
                        Text(
                            "«${item.title.ifBlank { "Конспект" }}». Жалоба уйдёт администратору.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF64748B),
                        )
                        val reasons = listOf(
                            "prohibited" to "Запрещённый контент",
                            "offensive" to "Оскорбления, травля",
                            "spam" to "Спам или реклама",
                            "copyright" to "Нарушение авторских прав",
                            "other" to "Другое",
                        )
                        reasons.forEach { (value, label) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = reportReason == value,
                                    onClick = { reportReason = value },
                                    enabled = !reportBusy,
                                )
                                Text(label, style = MaterialTheme.typography.bodySmall, color = Color(0xFF0F172A))
                            }
                        }
                        OutlinedTextField(
                            value = reportDetails,
                            onValueChange = { reportDetails = it.take(500) },
                            label = { Text("Комментарий (необязательно)") },
                            enabled = !reportBusy,
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        )
                        if (reportError.isNotBlank()) {
                            Text(
                                reportError,
                                color = Color(0xFFB91C1C),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        TextButton(
                            onClick = { openExternalUrl(context, AppLinks.RULES) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                        ) {
                            Text("Правила групп", style = MaterialTheme.typography.labelSmall, color = Color(0xFF4338CA))
                        }
                    }
                }
            },
            confirmButton = {
                if (reportSent) {
                    TextButton(onClick = { reportOpen = false }) { Text("Закрыть") }
                } else {
                    TextButton(
                        enabled = !reportBusy,
                        onClick = {
                            reportBusy = true
                            reportError = ""
                            scope.launch {
                                when (val result = api.reportGroupLibraryItem(groupId, item.id, reportReason, reportDetails)) {
                                    is ApiResult.Ok -> reportSent = true
                                    is ApiResult.Failure -> reportError = result.message
                                }
                                reportBusy = false
                            }
                        },
                    ) { Text(if (reportBusy) "Отправляем…" else "Отправить жалобу") }
                }
            },
            dismissButton = {
                if (!reportSent) {
                    TextButton(enabled = !reportBusy, onClick = { reportOpen = false }) { Text("Отмена") }
                }
            },
        )
    }
}

private fun openExternalUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

@Composable
private fun GroupAudioMiniPlayer(
    title: String,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onToggle: () -> Unit,
    onStop: () -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val duration = durationMs.coerceAtLeast(1L)
    val progress = (positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    var dragFraction by remember { mutableFloatStateOf(progress) }
    var dragging by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.White,
        shadowElevation = 8.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Filled.Headphones,
                    contentDescription = null,
                    tint = Color(0xFF4338CA),
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${if (isPlaying) "Воспроизведение" else "Пауза"} · ${formatTimeline(positionMs)} / ${formatTimeline(durationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B),
                    )
                }
                IconButton(
                    modifier = Modifier.size(36.dp),
                    onClick = onToggle,
                ) {
                    Icon(
                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Пауза" else "Продолжить",
                        tint = Color(0xFF0F172A),
                    )
                }
                IconButton(
                    modifier = Modifier.size(36.dp),
                    onClick = onStop,
                ) {
                    Icon(
                        Icons.Filled.Stop,
                        contentDescription = "Остановить",
                        tint = Color(0xFF475569),
                    )
                }
            }
            Slider(
                value = if (dragging) dragFraction else progress,
                onValueChange = {
                    dragging = true
                    dragFraction = it
                },
                onValueChangeFinished = {
                    dragging = false
                    onSeek(dragFraction)
                },
                valueRange = 0f..1f,
                modifier = Modifier.fillMaxWidth().height(28.dp),
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF4338CA),
                    activeTrackColor = Color(0xFF4338CA),
                    inactiveTrackColor = Color(0xFFE2E8F0),
                ),
            )
        }
    }
}

private fun timelineWord(count: Int): String = when {
    count % 10 == 1 && count % 100 != 11 -> "фрагмент"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "фрагмента"
    else -> "фрагментов"
}

private fun groupUploaderLabel(item: GroupLibraryItem): String =
    item.addedByName.ifBlank {
        when (item.addedByRole) {
            "owner" -> "Владелец"
            "teacher" -> "Преподаватель"
            else -> "Участник"
        }
    }

private fun formatTimeline(ms: Long): String {
    val total = (ms.coerceAtLeast(0L) / 1000L).toInt()
    return String.format(Locale.ROOT, "%d:%02d", total / 60, total % 60)
}
