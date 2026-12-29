@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.querydoc.lecturerecorder.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.querydoc.lecturerecorder.data.remote.ApiClient
import com.querydoc.lecturerecorder.data.remote.ApiResult
import com.querydoc.lecturerecorder.diagnostics.Analytics
import com.querydoc.lecturerecorder.data.local.BookmarkStore
import com.querydoc.lecturerecorder.data.remote.LectureCitation
import com.querydoc.lecturerecorder.data.remote.QaHistoryTurn
import com.querydoc.lecturerecorder.data.local.AudioBookmark
import com.querydoc.lecturerecorder.data.local.LocalAccountStore
import com.querydoc.lecturerecorder.data.local.ReadingPositionStore
import com.querydoc.lecturerecorder.work.ConspectCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ConspectReaderScreen(
    api: ApiClient,
    sessionId: String,
    initialMarkdown: String?,
    sourceType: String = "",
    playerState: RecorderUiState,
    pauseAudioOnLeave: Boolean,
    onPlay: (String, Float?) -> Unit,
    onPause: (String) -> Unit,
    onStop: (String) -> Unit,
    onSeek: (String, Float) -> Unit,
    onPrepareAudio: (String) -> Unit,
    onAudioTabChanged: (Boolean) -> Unit = {},
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalAccountStore.current(context)
    val conspectScrollState = rememberScrollState()
    val isDocument = sourceType == "pdf" || sourceType == "docx" || sourceType == "transcript"
    var markdown by remember { mutableStateOf(initialMarkdown.orEmpty()) }
    var loading by remember { mutableStateOf(markdown.isBlank()) }
    var offline by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    var transcript by remember { mutableStateOf(ConspectCache.getTranscript(context, sessionId, owner).orEmpty()) }
    var transcriptLoading by remember { mutableStateOf(false) }
    var transcriptError by remember { mutableStateOf("") }
    var transcriptReload by remember { mutableStateOf(0) }
    var showStudyKit by remember { mutableStateOf(false) }
    var qaMessages by remember(sessionId) { mutableStateOf(listOf<QaMessage>()) }
    var showToc by remember(sessionId) { mutableStateOf(false) }
    var showSearch by remember(sessionId) { mutableStateOf(false) }
    var searchQuery by remember(sessionId) { mutableStateOf("") }
    var collapsedSections by remember(sessionId) { mutableStateOf(emptySet<String>()) }
    var bodyScale by remember(sessionId) { mutableFloatStateOf(1f) }
    var scrollTarget by remember { mutableStateOf<String?>(null) }
    var scrollViewportTop by remember { mutableIntStateOf(0) }
    var scrollViewportHeight by remember { mutableIntStateOf(0) }
    var fontAnchor by remember { mutableStateOf<FontAnchor?>(null) }
    var positionRestored by remember(sessionId) { mutableStateOf(false) }

    LaunchedEffect(sessionId) {
        Analytics.track(context, "conspect_open")
    }

    LaunchedEffect(tab, showStudyKit) {
        onAudioTabChanged(!showStudyKit && tab == 2)
    }

    DisposableEffect(sessionId) {
        val startedAt = System.currentTimeMillis()
        onDispose {
            val max = conspectScrollState.maxValue
            if (max > 0) {
                ReadingPositionStore.save(
                    context,
                    sessionId,
                    owner,
                    conspectScrollState.value.toFloat() / max.toFloat(),
                )
            }
            val seconds = ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(0L)
            Analytics.track(context, "conspect_read", mapOf("sessionId" to sessionId, "seconds" to seconds.toString()))
        }
    }

    LaunchedEffect(reload) {
        val cached = ConspectCache.get(context, sessionId, owner)
        if (markdown.isBlank() && cached != null) markdown = cached
        loading = markdown.isBlank()
        when (val result = api.conspect(sessionId)) {
            is ApiResult.Ok -> {
                markdown = result.value.markdown
                offline = false
                error = ""
            }
            is ApiResult.Failure -> {
                if (markdown.isBlank() && cached != null) markdown = cached
                offline = markdown.isNotBlank()
                error = if (markdown.isBlank()) result.message else ""
            }
        }
        loading = false
    }

    LaunchedEffect(sessionId, loading, markdown) {
        if (loading || markdown.isBlank() || positionRestored) return@LaunchedEffect
        delay(180)
        val saved = ReadingPositionStore.get(context, sessionId, owner)
        if (saved != null && conspectScrollState.maxValue > 0) {
            conspectScrollState.scrollTo((saved * conspectScrollState.maxValue).toInt())
        }
        positionRestored = true
    }

    LaunchedEffect(sessionId, tab) {
        if (tab != 0) return@LaunchedEffect
        while (true) {
            delay(1_000)
            val max = conspectScrollState.maxValue
            if (max > 0) {
                ReadingPositionStore.save(
                    context,
                    sessionId,
                    owner,
                    conspectScrollState.value.toFloat() / max.toFloat(),
                )
            }
        }
    }

    LaunchedEffect(tab, transcriptReload) {
        if (tab != 1 || transcript.isNotBlank()) return@LaunchedEffect
        transcriptLoading = true
        transcriptError = ""
        when (val result = api.transcript(sessionId)) {
            is ApiResult.Ok -> {
                transcript = result.value.transcript
                ConspectCache.saveTranscript(context, sessionId, transcript, owner)
            }
            is ApiResult.Failure -> {
                transcript = ConspectCache.getTranscript(context, sessionId, owner).orEmpty()
                transcriptError = if (transcript.isBlank()) result.message else ""
            }
        }
        transcriptLoading = false
    }

    val bodyMarkdown = markdown.replaceFirst(Regex("(?m)^# .*\\n?"), "").trimStart()
    val title = markdown.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.startsWith("# ") }
        ?.removePrefix("# ")
        ?.trim()
        .orEmpty()
        .ifBlank { "Конспект" }
    val shareText = when (tab) { 0 -> markdown; 1 -> transcript; else -> "" }
    val canShare = (tab == 0 || tab == 1) && shareText.isNotBlank()
    val sectionTitles = remember(bodyMarkdown) { conspectSectionTitles(bodyMarkdown) }
    val sectionRequesters = remember(sessionId, bodyMarkdown) {
        sectionTitles.associateWith { BringIntoViewRequester() }.toMutableMap()
    }
    val sectionPositions = remember(sessionId, bodyMarkdown) { mutableMapOf<String, Int>() }
    val searchHits = remember(searchQuery, bodyMarkdown) {
        searchConspectSections(bodyMarkdown, searchQuery)
    }
    LaunchedEffect(scrollTarget) {
        val target = scrollTarget ?: return@LaunchedEffect
        val headingY = sectionPositions[target]
        if (headingY != null) {
            // sectionPositions already refer to the scrollable content; adding
            // the current scroll here would double-count it and land at the end.
            val targetScroll = headingY - scrollViewportTop
            conspectScrollState.animateScrollTo(targetScroll.coerceIn(0, conspectScrollState.maxValue))
        }
        scrollTarget = null
    }
    fun captureFontAnchor(): FontAnchor {
        val scroll = conspectScrollState.value
        val max = conspectScrollState.maxValue
        val total = max + scrollViewportHeight
        if (max <= 0 || total <= 0) return FontAnchor(null, 0f)
        val sections = sectionPositions.entries
            .map { entry -> entry.key to (entry.value - scrollViewportTop) }
            .sortedBy { it.second }
        val current = sections.lastOrNull { it.second <= scroll + 1 }
        if (current == null || current.second < 0) {
            return FontAnchor(null, (scroll.toFloat() / max.toFloat()).coerceIn(0f, 1f))
        }
        val next = sections.firstOrNull { it.second > current.second }?.second ?: total
        val span = (next - current.second).coerceAtLeast(1)
        return FontAnchor(
            title = current.first,
            fraction = ((scroll - current.second).toFloat() / span.toFloat()).coerceIn(0f, 1f),
        )
    }
    LaunchedEffect(bodyScale, fontAnchor) {
        val anchor = fontAnchor ?: return@LaunchedEffect
        // Let the resized markdown be laid out and report fresh section offsets.
        withFrameNanos { }
        withFrameNanos { }
        val max = conspectScrollState.maxValue
        val target = if (anchor.title == null) {
            (anchor.fraction * max.toFloat()).roundToInt()
        } else {
            val start = sectionPositions[anchor.title]?.minus(scrollViewportTop)
            if (start == null) {
                (anchor.fraction * max.toFloat()).roundToInt()
            } else {
                val total = max + scrollViewportHeight
                val next = sectionPositions.entries
                    .map { it.value - scrollViewportTop }
                    .filter { it > start }
                    .minOrNull() ?: total
                val span = (next - start).coerceAtLeast(1)
                (start + anchor.fraction * span.toFloat()).roundToInt()
            }
        }
        conspectScrollState.scrollTo(target.coerceIn(0, max))
        fontAnchor = null
    }
    fun pauseIfLeavingAudio(nextTab: Int) {
        if (pauseAudioOnLeave && tab == 2 && nextTab != 2 && playerState.currentPlaybackItemId == sessionId) {
            onPause(sessionId)
        }
    }
    fun selectTab(nextTab: Int) {
        pauseIfLeavingAudio(nextTab)
        tab = nextTab
    }
    fun closeReader() {
        val max = conspectScrollState.maxValue
        if (max > 0) {
            ReadingPositionStore.save(
                context,
                sessionId,
                owner,
                conspectScrollState.value.toFloat() / max.toFloat(),
            )
        }
        pauseIfLeavingAudio(-1)
        onBack()
    }

    if (showStudyKit) {
        StudyKitScreen(api = api, sessionId = sessionId, onBack = { showStudyKit = false })
        return
    }

    BackHandler { closeReader() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF4F6FB))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { closeReader() }) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Назад", tint = Color(0xFF0F172A))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (tab) { 0 -> "Конспект"; 1 -> if (isDocument) "Текст документа" else "Транскрипт"; 2 -> "Аудиозапись"; else -> if (isDocument) "Вопросы по материалу" else "Вопросы по лекции" },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF0F172A),
                )
                if (offline && tab == 0) {
                    Text(
                        text = "Сохранённая копия",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF92400E),
                    )
                }
            }
            if (tab == 0) {
                IconButton(onClick = { showStudyKit = true }) {
                    Icon(Icons.Filled.School, contentDescription = "Проверка", tint = Color(0xFF4338CA))
                }
            }
            if (canShare) {
                IconButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(if (tab == 0) "Конспект" else "Транскрипт", shareText))
                    Analytics.track(context, "export_conspect", mapOf("sessionId" to sessionId, "format" to "clipboard"))
                    Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
                }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Копировать", tint = Color(0xFF4338CA))
                }
                IconButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, title)
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    Analytics.track(context, "export_conspect", mapOf("sessionId" to sessionId, "format" to "share"))
                    context.startActivity(Intent.createChooser(send, "Поделиться"))
                }) {
                    Icon(Icons.Filled.Share, contentDescription = "Поделиться", tint = Color(0xFF4338CA))
                }
            }
        }

        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .fillMaxWidth()
                .background(Color(0xFFE7EAF3), RoundedCornerShape(12.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            ReaderTab("Конспект", selected = tab == 0, modifier = Modifier.weight(1f)) { selectTab(0) }
            ReaderTab("Текст", selected = tab == 1, modifier = Modifier.weight(1f)) { selectTab(1) }
            if (!isDocument) {
                ReaderTab("Аудио", selected = tab == 2, modifier = Modifier.weight(1f)) { selectTab(2) }
            }
            ReaderTab("Вопрос", selected = tab == 3, modifier = Modifier.weight(1f)) { selectTab(3) }
        }

        if (tab == 0 && !loading && error.isBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { showToc = true },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Icon(Icons.Filled.List, contentDescription = null, tint = Color(0xFF4338CA), modifier = Modifier.size(16.dp))
                    Text(" Содержание", style = MaterialTheme.typography.labelMedium, color = Color(0xFF4338CA))
                }
                TextButton(
                    onClick = { showSearch = true },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = Color(0xFF4338CA), modifier = Modifier.size(16.dp))
                    Text(" Поиск", style = MaterialTheme.typography.labelMedium, color = Color(0xFF4338CA))
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = {
                        fontAnchor = captureFontAnchor()
                        bodyScale = when {
                            bodyScale < 1.1f -> 1.15f
                            bodyScale < 1.25f -> 1.3f
                            else -> 1f
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text("Aa", style = MaterialTheme.typography.titleSmall, color = Color(0xFF4338CA))
                }
            }
        }

        if (tab == 0) {
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF4338CA))
                }

                error.isNotBlank() -> ReaderError(error) { reload += 1 }

                else -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(conspectScrollState)
                        .onGloballyPositioned {
                            scrollViewportTop = it.positionInRoot().y.roundToInt()
                            scrollViewportHeight = it.size.height
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(listOf(Color(0xFF0B1320), Color(0xFF1F3B5A))),
                                RoundedCornerShape(18.dp),
                            )
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                    ) {
                        Column {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Конспект лекции",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFC7D2FE),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            ConspectMarkdown(
                                markdown = bodyMarkdown,
                                collapsedSections = collapsedSections,
                                onToggleSection = { section ->
                                    collapsedSections = if (section in collapsedSections) {
                                        collapsedSections - section
                                    } else {
                                        collapsedSections + section
                                    }
                                },
                                sectionRequesters = sectionRequesters,
                                sectionPositions = sectionPositions,
                                bodyScale = bodyScale,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { showStudyKit = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.School, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  Проверить себя")
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        } else if (tab == 1) {
            when {
                transcriptLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF4338CA))
                }

                transcriptError.isNotBlank() -> ReaderError(transcriptError) { transcriptReload += 1 }

                else -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Text(
                                text = if (isDocument) "Текст документа" else "Распознанная речь",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF0F172A),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = transcript.ifBlank { "Транскрипт пуст." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF334155),
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        } else if (tab == 2) {
            LaunchedEffect(sessionId, tab) {
                if (tab == 2) onPrepareAudio(sessionId)
            }
            AudioTabContent(
                sessionId = sessionId,
                playerState = playerState,
                onPlay = onPlay,
                onPause = onPause,
                onStop = onStop,
                onSeek = onSeek,
                onBackToQuestions = {
                    if (pauseAudioOnLeave && playerState.currentPlaybackItemId == sessionId) {
                        onPause(sessionId)
                    }
                    tab = 3
                },
            )
        } else {
            LectureQaContent(
                api = api,
                sessionId = sessionId,
                playerState = playerState,
                messages = qaMessages,
                onMessagesChange = { qaMessages = it },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onOpenCitation = { citation ->
                    val recording = playerState.recordings.firstOrNull { it.id == sessionId }
                    val total = recording?.durationMs?.coerceAtLeast(1L) ?: 1L
                    // ASR starts are slightly late relative to the heard phrase.
                    // Start a little earlier so the first words are not lost.
                    val leadMs = 800L
                    val targetMs = (citation.startMs - leadMs).coerceAtLeast(0L)
                    val fraction = (targetMs.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    tab = 2
                    if (playerState.currentPlaybackItemId == sessionId) {
                        onSeek(sessionId, fraction)
                    } else {
                        onPlay(sessionId, fraction)
                    }
                },
            )
        }
    }

    if (showToc) {
        AlertDialog(
            onDismissRequest = { showToc = false },
            title = { Text("Содержание") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (sectionTitles.isEmpty()) {
                        Text("В конспекте нет разделов", style = MaterialTheme.typography.bodyMedium)
                    }
                    sectionTitles.forEach { section ->
                        TextButton(
                            onClick = {
                                collapsedSections = collapsedSections - section
                                scrollTarget = section
                                showToc = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = section,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Start,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showToc = false }) { Text("Закрыть") }
            },
        )
    }

    if (showSearch) {
        AlertDialog(
            onDismissRequest = { showSearch = false },
            title = { Text("Поиск по конспекту") },
            text = {
                Column {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("Слово или фраза") },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = null, tint = Color(0xFF64748B))
                        },
                    )
                    Spacer(Modifier.height(6.dp))
                    when {
                        searchQuery.trim().length < 2 -> Text(
                            "Введите хотя бы 2 символа",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF64748B),
                        )
                        searchHits.isEmpty() -> Text(
                            "Ничего не найдено",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF64748B),
                        )
                        else -> Column(
                            modifier = Modifier
                                .heightIn(max = 320.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            searchHits.forEach { hit ->
                                TextButton(
                                    onClick = {
                                        collapsedSections = collapsedSections - hit.section
                                        scrollTarget = hit.section
                                        showSearch = false
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = hit.section.ifBlank { "Конспект" },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color(0xFF4338CA),
                                        )
                                        Text(
                                            text = hit.snippet,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF334155),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSearch = false }) { Text("Закрыть") }
            },
        )
    }
}

private data class ConspectSearchHit(
    val section: String,
    val snippet: String,
)

private fun conspectSectionTitles(markdown: String): List<String> =
    markdown.lines()
        .map { it.trim() }
        .filter { it.startsWith("## ") }
        .map { it.removePrefix("## ").trim() }
        .filter { it.isNotBlank() }

private fun searchConspectSections(markdown: String, query: String): List<ConspectSearchHit> {
    val needle = query.trim()
    if (needle.length < 2) return emptyList()
    val initialSection = conspectSectionTitles(markdown).firstOrNull().orEmpty()
    var section = initialSection
    val hits = mutableListOf<ConspectSearchHit>()
    markdown.lines().forEach { line ->
        val trimmed = line.trim()
        if (trimmed.startsWith("## ")) {
            section = trimmed.removePrefix("## ").trim()
            if (trimmed.contains(needle, ignoreCase = true)) {
                hits.add(ConspectSearchHit(section, trimmed))
            }
        } else if (trimmed.isNotEmpty() && trimmed.contains(needle, ignoreCase = true)) {
            hits.add(ConspectSearchHit(section, trimmed.take(220)))
        }
    }
    return hits.take(40)
}

private data class QaMessage(
    val role: String,
    val text: String,
    val citations: List<LectureCitation> = emptyList(),
)

@Composable
private fun LectureQaContent(
    api: ApiClient,
    sessionId: String,
    playerState: RecorderUiState,
    messages: List<QaMessage>,
    onMessagesChange: (List<QaMessage>) -> Unit,
    modifier: Modifier = Modifier,
    onOpenCitation: (LectureCitation) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var input by remember(sessionId) { mutableStateOf("") }
    var loading by remember(sessionId) { mutableStateOf(false) }
    var error by remember(sessionId) { mutableStateOf("") }
    var showQuestions by remember(sessionId) { mutableStateOf(messages.isEmpty()) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    fun send(question: String) {
        val trimmed = question.trim()
        if (trimmed.isBlank() || loading) return
        Analytics.track(context, "qa_asked")
        val history = messages.map { QaHistoryTurn(it.role, it.text) }
        showQuestions = false
        onMessagesChange(messages + QaMessage("user", trimmed))
        input = ""
        error = ""
        loading = true
        scope.launch {
            when (val result = api.askLecture(sessionId, trimmed, history)) {
                is ApiResult.Ok -> {
                    onMessagesChange(messages + QaMessage("assistant", result.value.answer, result.value.citations))
                }
                is ApiResult.Failure -> {
                    error = result.message
                }
            }
            loading = false
        }
    }

    LaunchedEffect(messages.size, loading) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem((messages.size + if (loading) 1 else 0).coerceAtLeast(1) - 1)
        }
    }

    Box(modifier = modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(bottom = 76.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, top = if (messages.isNotEmpty()) 44.dp else 8.dp, end = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (messages.isEmpty()) {
                item(key = "qa_empty") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.SmartToy, contentDescription = null, tint = Color(0xFF4338CA), modifier = Modifier.size(28.dp))
                            Text("Спросите лекцию", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Ответ строится только по этой лекции. В цитатах будут таймкоды — можно сразу перейти к нужному месту.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF64748B),
                            )
                        }
                    }
                }
            }
            if (messages.isEmpty() || showQuestions) {
                item(key = "qa_suggestions") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Быстрые вопросы",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF64748B),
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        listOf(
                            "О чём эта лекция?",
                            "Объясни главную мысль",
                            "Какие выводы нужно запомнить?",
                        ).forEach { text ->
                            TextButton(onClick = { send(text) }, enabled = !loading) {
                                Text(text, color = Color(0xFF4338CA))
                            }
                        }
                    }
                }
            }
            itemsIndexed(messages, key = { index, message -> "${index}_${message.role}" }) { _, message ->
                val isUser = message.role == "user"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(0.92f),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isUser) Color(0xFF4338CA) else Color.White,
                        ),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isUser) {
                                Text(
                                    message.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White,
                                )
                            } else {
                                QaAnswerText(
                                    text = message.text,
                                    citations = message.citations,
                                    onOpenCitation = onOpenCitation,
                                )
                            }
                        }
                    }
                }
            }
            if (loading) {
                item(key = "qa_loading") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Ищу ответ по лекции…", style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))
                    }
                }
            }
            if (error.isNotBlank()) {
                item(key = "qa_error") {
                    Text(error, style = MaterialTheme.typography.bodySmall, color = Color(0xFFDC2626))
                }
            }
        }

        if (messages.isNotEmpty()) {
            TextButton(
                onClick = {
                    showQuestions = true
                    scope.launch { listState.animateScrollToItem(0) }
                },
                modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 2.dp).background(Color(0xFFF4F6FB)),
            ) {
                Icon(Icons.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("К вопросам", style = MaterialTheme.typography.labelMedium)
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xFFF4F6FB))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.take(2_000) },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Вопрос по лекции…") },
                maxLines = 3,
            )
            IconButton(
                onClick = { send(input) },
                enabled = input.isNotBlank() && !loading,
                modifier = Modifier.size(48.dp).background(Color(0xFF4338CA), RoundedCornerShape(24.dp)),
            ) {
                Icon(Icons.Filled.Send, contentDescription = "Отправить", tint = Color.White)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QaAnswerText(
    text: String,
    citations: List<LectureCitation>,
    onOpenCitation: (LectureCitation) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        text.lines().forEach { rawLine ->
            val line = rawLine.trimEnd()
            if (line.isBlank()) {
                Spacer(Modifier.height(2.dp))
            } else {
                val heading = line.startsWith("# ")
                val bullet = line.startsWith("- ") || line.startsWith("* ")
                val body = line
                    .removePrefix("# ")
                    .removePrefix("## ")
                    .removePrefix("- ")
                    .removePrefix("* ")
                    .replace("**", "")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (bullet) {
                        Text("•", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF4338CA))
                    }
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        val regex = Regex("\\[\\d+]")
                        var cursor = 0
                        regex.findAll(body).forEach { match ->
                            if (match.range.first > cursor) {
                                Text(
                                    body.substring(cursor, match.range.first),
                                    style = if (heading) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (heading) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                            val index = match.value.removeSurrounding("[", "]").toIntOrNull()
                            val citation = citations.firstOrNull { it.index == index }
                            Text(
                                text = match.value,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF4338CA),
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.clickable(enabled = citation != null) {
                                    citation?.let(onOpenCitation)
                                },
                            )
                            cursor = match.range.last + 1
                        }
                        if (cursor < body.length) {
                            Text(
                                body.substring(cursor),
                                style = if (heading) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                                fontWeight = if (heading) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioTabContent(
    sessionId: String,
    playerState: RecorderUiState,
    onPlay: (String, Float?) -> Unit,
    onPause: (String) -> Unit,
    onStop: (String) -> Unit,
    onSeek: (String, Float) -> Unit,
    onBackToQuestions: () -> Unit,
) {
    val recording = playerState.recordings.firstOrNull { it.id == sessionId }
    val isCurrent = playerState.currentPlaybackItemId == sessionId
    val totalMs = if (isCurrent && playerState.playbackDurationMs > 0L) playerState.playbackDurationMs else (recording?.durationMs ?: 0L)
    val savedPositionMs = playerState.audioPositions[sessionId] ?: 0L
    val positionMs = if (isCurrent) playerState.playbackPositionMs else savedPositionMs
    val progress = if (totalMs > 0L) (positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f
    var sliderValue by remember(sessionId, progress, totalMs) { mutableFloatStateOf(progress) }
    val isPlaying = isCurrent && playerState.isPlayingLocalAudio
    val seekBy = { deltaMs: Long ->
        val base = if (isCurrent) positionMs else savedPositionMs
        val target = (base + deltaMs).coerceIn(0L, totalMs.coerceAtLeast(0L))
        val fraction = if (totalMs > 0L) target.toFloat() / totalMs.toFloat() else 0f
        if (isCurrent) onSeek(sessionId, fraction) else onPlay(sessionId, fraction)
    }
    val context = LocalContext.current
    val owner = LocalAccountStore.current(context)
    val conspectScrollState = rememberScrollState()
    var bookmarks by remember(sessionId) { mutableStateOf(BookmarkStore.list(context, sessionId)) }
    var showBookmarkDialog by remember { mutableStateOf(false) }
    var bookmarkLabel by remember { mutableStateOf("") }
    var deleteBookmarkTarget by remember { mutableStateOf<AudioBookmark?>(null) }
    val bookmarkPositionMs = if (isCurrent) positionMs else (totalMs * sliderValue).toLong()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(Color(0xFFE0E7FF), RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Headphones, contentDescription = null, tint = Color(0xFF4338CA), modifier = Modifier.size(22.dp))
                    }
                    Column {
                        Text("Аудиозапись лекции", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (recording == null) "Файл недоступен на устройстве" else "Можно слушать прямо здесь",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF64748B),
                        )
                    }
                }
                val downloading = playerState.audioDownloadSessionId == sessionId && playerState.audioDownloadActive
                if (downloading) {
                    val total = playerState.audioDownloadTotal.coerceAtLeast(1)
                    val fraction = (playerState.audioDownloadCompleted.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                    )
                    Text(
                        text = "Сохраняем для офлайна: ${playerState.audioDownloadCompleted} из ${playerState.audioDownloadTotal}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Slider(
                    value = sliderValue,
                    onValueChange = { sliderValue = it },
                    onValueChangeFinished = { onSeek(sessionId, sliderValue) },
                    valueRange = 0f..1f,
                    enabled = recording != null,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatAudioTime(if (isCurrent) positionMs else (totalMs * sliderValue).toLong()), style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                    Text(formatAudioTime(totalMs), style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { seekBy(-10_000L) },
                        enabled = recording != null,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Filled.Replay10, contentDescription = "Назад на 10 секунд", tint = Color(0xFF64748B))
                    }
                    IconButton(
                        onClick = { if (isPlaying) onPause(sessionId) else onPlay(sessionId, if (isCurrent) null else sliderValue) },
                        enabled = recording != null,
                        modifier = Modifier.size(56.dp).background(Color(0xFF4338CA), RoundedCornerShape(28.dp)),
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Пауза" else "Слушать",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    IconButton(
                        onClick = { seekBy(30_000L) },
                        enabled = recording != null,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Filled.Forward30, contentDescription = "Вперед на 30 секунд", tint = Color(0xFF64748B))
                    }
                    IconButton(
                        onClick = {
                            if (isCurrent) onSeek(sessionId, 0f) else onPlay(sessionId, 0f)
                        },
                        enabled = recording != null,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Filled.Replay, contentDescription = "В начало", tint = Color(0xFF64748B))
                    }
                }
                if (playerState.playbackStatus.isNotBlank()) {
                    Text(
                        text = playerState.playbackStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        TextButton(onClick = onBackToQuestions) {
            Text("← К вопросам по лекции", color = Color(0xFF4338CA))
        }

        TextButton(
            onClick = {
                bookmarkLabel = ""
                showBookmarkDialog = true
            },
            enabled = recording != null,
        ) {
            Icon(Icons.Filled.BookmarkBorder, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(" Добавить закладку", color = Color(0xFF4338CA))
        }

        if (bookmarks.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(
                        "Закладки",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF64748B),
                    )
                    bookmarks.forEach { bookmark ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    val fraction = if (totalMs > 0L) (bookmark.positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f
                                    if (isCurrent) onSeek(sessionId, fraction) else onPlay(sessionId, fraction)
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Перейти к закладке", tint = Color(0xFF4338CA), modifier = Modifier.size(18.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bookmark.label, style = MaterialTheme.typography.bodySmall, color = Color(0xFF0F172A), maxLines = 1)
                                Text(formatAudioTime(bookmark.positionMs), style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                            }
                            IconButton(
                                onClick = { deleteBookmarkTarget = bookmark },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Удалить закладку", tint = Color(0xFF94A3B8), modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBookmarkDialog) {
        AlertDialog(
            onDismissRequest = { showBookmarkDialog = false },
            title = { Text("Новая закладка") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Время: ${formatAudioTime(bookmarkPositionMs)}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))
                    OutlinedTextField(
                        value = bookmarkLabel,
                        onValueChange = { bookmarkLabel = it },
                        singleLine = true,
                        label = { Text("Название (необязательно)") },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    BookmarkStore.add(context, sessionId, bookmarkPositionMs, bookmarkLabel)
                    bookmarks = BookmarkStore.list(context, sessionId)
                    showBookmarkDialog = false
                }) { Text("Добавить") }
            },
            dismissButton = {
                TextButton(onClick = { showBookmarkDialog = false }) { Text("Отмена") }
            },
        )
    }

    deleteBookmarkTarget?.let { bookmark ->
        AlertDialog(
            onDismissRequest = { deleteBookmarkTarget = null },
            title = { Text("Удалить закладку?") },
            text = { Text("«${bookmark.label}» · ${formatAudioTime(bookmark.positionMs)}") },
            confirmButton = {
                TextButton(onClick = {
                    BookmarkStore.remove(context, sessionId, bookmark.id)
                    bookmarks = BookmarkStore.list(context, sessionId)
                    deleteBookmarkTarget = null
                }) { Text("Удалить", color = Color(0xFFDC2626)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteBookmarkTarget = null }) { Text("Отмена") }
            },
        )
    }
}

private fun formatAudioTime(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

@Composable
private fun ReaderTab(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .background(if (selected) Color.White else Color.Transparent, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color(0xFF4338CA) else Color(0xFF64748B),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun ReaderError(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Не удалось открыть",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF0F172A),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF64748B),
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) { Text("Повторить") }
    }
}

private data class FontAnchor(val title: String?, val fraction: Float)
