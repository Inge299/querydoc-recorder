package com.querydoc.lecturerecorder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.querydoc.lecturerecorder.data.remote.ApiClient
import com.querydoc.lecturerecorder.data.remote.ApiResult
import com.querydoc.lecturerecorder.data.remote.ConspectSummary
import com.querydoc.lecturerecorder.data.remote.SubjectSummary
import com.querydoc.lecturerecorder.data.local.LocalAccountStore
import com.querydoc.lecturerecorder.work.ConspectCache
import com.querydoc.lecturerecorder.study.StudyPlanStore
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class ReviewQueueItem(
    val subject: String,
    val unseen: Int,
    val examDays: Long?,
)

@Composable
fun ConspectsScreen(
    api: ApiClient,
    onDeleteLocalPackage: (String) -> Unit,
    onBack: () -> Unit,
    onOpen: (ConspectSummary) -> Unit,
) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var offline by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf<List<ConspectSummary>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var deleteTarget by remember { mutableStateOf<ConspectSummary?>(null) }
    var subjectTarget by remember { mutableStateOf<ConspectSummary?>(null) }
    var subjects by remember { mutableStateOf<List<SubjectSummary>>(emptyList()) }
    var showSubjectsManager by remember { mutableStateOf(false) }
    var expandedSubjects by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingScrollSubject by remember { mutableStateOf<String?>(null) }
    var mode by remember { mutableStateOf("library") }
    var trainingQuizSubject by remember { mutableStateOf<SubjectSummary?>(null) }
    val listState = rememberLazyListState()
    var deleting by remember { mutableStateOf(false) }
    val owner = LocalAccountStore.current(context)
    var cachedIds by remember { mutableStateOf(ConspectCache.list(context, owner).map { it.sessionId }.toSet()) }
    val conspectPrefs = remember { context.getSharedPreferences("conspect_prefs", android.content.Context.MODE_PRIVATE) }
    var sortByName by remember { mutableStateOf(conspectPrefs.getBoolean("sort_by_name", false)) }
    var searchQuery by remember { mutableStateOf("") }
    var actionsMenuExpanded by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<ConspectSummary>?>(null) }
    var seenSessionIds by remember {
        mutableStateOf(conspectPrefs.getStringSet("seen_session_ids", emptySet())?.toSet() ?: emptySet())
    }
    val scope = rememberCoroutineScope()

    if (showSubjectsManager) {
        SubjectsManagerScreen(
            api = api,
            onBack = { showSubjectsManager = false },
            onChanged = { reload += 1 },
        )
        return
    }

    LaunchedEffect(reload) {
        loading = true
        when (val result = api.listConspects()) {
            is ApiResult.Ok -> {
                items = result.value
                val serverIds = items.map { it.sessionId }.toSet()
                ConspectCache.list(context, owner)
                    .map { it.sessionId }
                    .filterNot { it in serverIds }
                    .forEach { ConspectCache.remove(context, it) }
                cachedIds = ConspectCache.list(context, owner).map { it.sessionId }.toSet()
                offline = false
                when (val subjectResult = api.listSubjects()) {
                    is ApiResult.Ok -> subjects = subjectResult.value
                    is ApiResult.Failure -> Unit
                }
            }
            is ApiResult.Failure -> {
                items = ConspectCache.list(context, owner)
                cachedIds = items.map { it.sessionId }.toSet()
                offline = true
            }
        }
        loading = false
    }

    LaunchedEffect(searchQuery) {
        val query = searchQuery.trim()
        if (query.length < 2) {
            searchResults = null
            return@LaunchedEffect
        }
        searchResults = null
        delay(350)
        when (val result = api.listConspects(query)) {
            is ApiResult.Ok -> searchResults = result.value
            is ApiResult.Failure -> searchResults = null
        }
    }

    val activeTrainingQuiz = trainingQuizSubject
    if (activeTrainingQuiz != null) {
        SubjectQuizScreen(
            api = api,
            subject = activeTrainingQuiz,
            onBack = { trainingQuizSubject = null },
            onFinished = { trainingQuizSubject = null },
        )
        return
    }

    val query = searchQuery.trim()
    val localFiltered = remember(items, query) {
        if (query.isEmpty()) {
            items
        } else {
            items.filter { item ->
                item.title.contains(query, ignoreCase = true) ||
                    item.sourceTitle.contains(query, ignoreCase = true) ||
                    item.subject.contains(query, ignoreCase = true) ||
                    item.preview.contains(query, ignoreCase = true) ||
                    item.markdown?.contains(query, ignoreCase = true) == true
            }
        }
    }
    val visibleItems = if (query.length < 2) items else (searchResults ?: localFiltered)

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
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Назад", tint = Color(0xFF0F172A))
            }
            Text(
                text = "Конспекты",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF0F172A),
                modifier = Modifier.weight(1f),
            )
            Box {
                IconButton(onClick = { actionsMenuExpanded = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Действия библиотеки", tint = Color(0xFF4338CA))
                }
                DropdownMenu(
                    expanded = actionsMenuExpanded,
                    onDismissRequest = { actionsMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Предметы") },
                        leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null, tint = Color(0xFF4338CA)) },
                        onClick = {
                            actionsMenuExpanded = false
                            showSubjectsManager = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (sortByName) "Сортировать по времени" else "Сортировать по названию") },
                        leadingIcon = { Icon(Icons.Filled.Sort, contentDescription = null, tint = Color(0xFF4338CA)) },
                        onClick = {
                            actionsMenuExpanded = false
                            sortByName = !sortByName
                            conspectPrefs.edit().putBoolean("sort_by_name", sortByName).apply()
                            Toast.makeText(context, if (sortByName) "Сортировка по названию" else "Сортировка по времени", Toast.LENGTH_SHORT).show()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Обновить") },
                        leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null, tint = Color(0xFF4338CA)) },
                        onClick = {
                            actionsMenuExpanded = false
                            reload += 1
                        },
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 4.dp)
                .fillMaxWidth()
                .background(Color(0xFFE7EAF3), RoundedCornerShape(12.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            ModeTab("Библиотека", mode == "library", Modifier.weight(1f)) { mode = "library" }
            ModeTab("Тренировка", mode == "training", Modifier.weight(1f)) { mode = "training" }
        }
        if (mode == "training") {
            TrainingScreen(api = api, onOpenQuiz = { trainingQuizSubject = it })
            return
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 4.dp)
                .fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            placeholder = { Text("Поиск по конспектам") },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null, tint = Color(0xFF64748B))
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Очистить поиск", tint = Color(0xFF64748B))
                    }
                }
            },
        )

        Box(
            modifier = Modifier
                .padding(horizontal = 14.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF0B1320), Color(0xFF1F3B5A), Color(0xFF4338CA)),
                    ),
                )
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Column {
                Text(
                    text = when {
                        items.isEmpty() -> "Пока пусто"
                        query.length >= 2 -> "Найдено: ${visibleItems.size}"
                        else -> "${items.size} ${conspectWord(items.size)}"
                    },
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = StudyPlanStore.nearest(context)?.daysUntil()?.let { days ->
                        if (days >= 0) "Ближайший экзамен: через $days дн. · только готовые конспекты" else "Только готовые конспекты"
                    } ?: "Только готовые конспекты",
                    color = Color(0xFF9CA3AF),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        if (offline) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.CloudOff, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(16.dp))
                Text(
                    text = "Нет сети — показаны сохранённые конспекты",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF92400E),
                )
            }
        }

        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color(0xFF4338CA))
            }

            items.isEmpty() -> EmptyConspects(
                offline = offline,
                onRefresh = { reload += 1 },
            )

            visibleItems.isEmpty() -> Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "Ничего не найдено",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color(0xFF334155),
                )
                Text(
                    text = "Попробуйте изменить запрос",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF64748B),
                    modifier = Modifier.padding(top = 4.dp),
                )
                TextButton(onClick = { searchQuery = "" }) { Text("Сбросить поиск") }
            }

            else -> {
                val subjectGroups = visibleItems
                    .groupBy { displaySubject(it.subject) }
                    .entries
                    .map { (subject, rows) ->
                        subject to if (sortByName) {
                            rows.sortedWith { a, b -> naturalCompare(conspectTitle(a), conspectTitle(b)) }
                        } else {
                            rows
                        }
                    }
                    .sortedWith(compareBy({ it.first == "Без предмета" }, { it.first }))
                val reviewItems = subjectGroups.mapNotNull { (subject, rows) ->
                    if (subject == "Без предмета") return@mapNotNull null
                    val unseen = rows.count { it.sessionId !in seenSessionIds }
                    if (unseen <= 0) return@mapNotNull null
                    val deadline = rows.firstOrNull { it.subjectId.isNotBlank() }?.let { row ->
                        StudyPlanStore.forSubject(context, row.subjectId, subject)
                    }
                    ReviewQueueItem(subject, unseen, deadline?.daysUntil())
                }.sortedWith(compareBy({ it.examDays == null }, { it.examDays ?: Long.MAX_VALUE }, { -it.unseen })).take(3)
                LaunchedEffect(pendingScrollSubject, expandedSubjects, reviewItems) {
                    val target = pendingScrollSubject ?: return@LaunchedEffect
                    var targetIndex = if (reviewItems.isNotEmpty()) 1 else 0
                    for ((name, rows) in subjectGroups) {
                        if (name == target) break
                        targetIndex += 1 + if (name in expandedSubjects) rows.size else 0
                    }
                    listState.animateScrollToItem(targetIndex)
                    pendingScrollSubject = null
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (reviewItems.isNotEmpty()) {
                        item(key = "review_queue") {
                            ReviewQueueCard(
                                items = reviewItems,
                                onOpenSubject = { subject ->
                                    expandedSubjects = expandedSubjects + subject
                                    pendingScrollSubject = subject
                                },
                            )
                        }
                    }
                    subjectGroups.forEach { (subject, rows) ->
                        item(key = "subject_$subject") {
                            val subjectDeadline = rows.firstOrNull { it.subjectId.isNotBlank() }?.let { row ->
                                StudyPlanStore.forSubject(context, row.subjectId, subject)
                            }
                            SubjectHeader(
                                subject = subject,
                                count = rows.size,
                                hasUnread = rows.any { it.sessionId !in seenSessionIds },
                                examDays = subjectDeadline?.daysUntil(),
                                lastLectureDate = rows.maxOfOrNull { it.completedAt }?.let { formatSubjectDate(it) }.orEmpty(),
                                expanded = subject in expandedSubjects,
                                onToggle = {
                                    expandedSubjects = if (subject in expandedSubjects) {
                                        expandedSubjects - subject
                                    } else {
                                        expandedSubjects + subject
                                    }
                                },
                            )
                        }
                        if (subject in expandedSubjects) {
                            items(rows, key = { it.sessionId }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp)
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .fillMaxHeight()
                                        .background(Color(0xFFDDE4FF), RoundedCornerShape(2.dp)),
                                )
                                ConspectRow(
                                    item = item,
                                    hasLocalCopy = item.sessionId in cachedIds,
                                    hasUnread = item.sessionId !in seenSessionIds,
                                    onClick = {
                                        seenSessionIds = seenSessionIds + item.sessionId
                                        conspectPrefs.edit()
                                            .putStringSet("seen_session_ids", seenSessionIds)
                                            .apply()
                                        onOpen(item)
                                    },
                                    onRemoveLocal = {
                                        onDeleteLocalPackage(item.sessionId)
                                        cachedIds = cachedIds - item.sessionId
                                        if (offline) items = items.filterNot { it.sessionId == item.sessionId }
                                        Toast.makeText(context, "Пакет удалён с устройства", Toast.LENGTH_SHORT).show()
                                    },
                                    onDeleteRemote = { deleteTarget = item },
                                    onEditSubject = { subjectTarget = item },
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


    subjectTarget?.let { target ->
        SubjectAssignDialog(
            api = api,
            item = target,
            subjects = subjects,
            onDismiss = { subjectTarget = null },
            onManage = {
                subjectTarget = null
                showSubjectsManager = true
            },
            onAssigned = { subjectId, subjectName ->
                items = items.map {
                    if (it.sessionId == target.sessionId) it.copy(subjectId = subjectId, subject = subjectName) else it
                }
                subjectTarget = null
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!deleting) deleteTarget = null },
            title = { Text("Удалить конспект?") },
            text = { Text("Будут удалены аудиозапись, транскрипт и конспект — с сервера и с устройства. Действие необратимо.") },
            confirmButton = {
                TextButton(
                    enabled = !deleting,
                    onClick = {
                        deleting = true
                        scope.launch {
                            when (val result = api.deleteAudioSession(target.sessionId)) {
                                is ApiResult.Ok -> {
                                    onDeleteLocalPackage(target.sessionId)
                                    items = items.filterNot { it.sessionId == target.sessionId }
                                    cachedIds = cachedIds - target.sessionId
                                    deleteTarget = null
                                    Toast.makeText(context, "Пакет удалён", Toast.LENGTH_SHORT).show()
                                }
                                is ApiResult.Failure -> {
                                    Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                                }
                            }
                            deleting = false
                        }
                    },
                ) { Text(if (deleting) "Удаляем…" else "Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { if (!deleting) deleteTarget = null }) { Text("Отмена") }
            },
        )
    }
}

private fun displaySubject(value: String): String {
    val trimmed = value.trim()
    if (trimmed.isBlank()) return "Без предмета"
    return trimmed.replaceFirstChar { char -> if (char.isLowerCase()) char.titlecase() else char.toString() }
}

private fun conspectWord(count: Int): String = when {
    count % 10 == 1 && count % 100 != 11 -> "конспект"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "конспекта"
    else -> "конспектов"
}

@Composable
private fun SubjectAssignDialog(
    api: ApiClient,
    item: ConspectSummary,
    subjects: List<SubjectSummary>,
    onDismiss: () -> Unit,
    onManage: () -> Unit,
    onAssigned: (String, String) -> Unit,
) {
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var newName by remember { mutableStateOf(item.subject) }
    val scope = rememberCoroutineScope()

    fun assign(subjectId: String?, name: String?) {
        if (busy) return
        busy = true
        error = ""
        scope.launch {
            when (val result = api.assignSubject(item.sessionId, subjectId, name)) {
                is ApiResult.Ok -> {
                    onAssigned(result.value.subjectId, result.value.subject)
                }
                is ApiResult.Failure -> error = result.message
            }
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Предмет лекции") },
        text = {
            Column(
                modifier = Modifier
                    .height(360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    if (item.subject.isBlank()) "Выберите предмет или создайте новый." else "Похоже на «${item.subject}». Подтвердите или выберите другой.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF64748B),
                )
                subjects.forEach { subject ->
                    TextButton(
                        onClick = { assign(subject.id, null) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            (if (subject.id == item.subjectId) "✓ " else "") + subject.name,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Start,
                        )
                    }
                }
                if (item.subject.isNotBlank() && subjects.none { it.name.equals(item.subject, ignoreCase = true) }) {
                    TextButton(
                        onClick = { assign(null, item.subject) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Создать «${item.subject}»", color = Color(0xFF4338CA))
                    }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it.take(80) },
                    singleLine = true,
                    label = { Text("Новый предмет") },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = { if (newName.isNotBlank()) assign(null, newName.trim()) },
                    enabled = newName.isNotBlank() && !busy,
                ) { Text("Сохранить новый") }
                TextButton(onClick = onManage, enabled = !busy) { Text("Управлять предметами") }
                if (error.isNotBlank()) Text(error, color = Color(0xFFDC2626), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { assign(null, null) }, enabled = !busy) {
                Text("Без предмета", color = Color(0xFF64748B))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Отмена") } },
    )
}

private fun formatConspectDate(value: String): String {
    if (value.isBlank()) return ""
    return runCatching {
        val instant = Instant.parse(value)
        DateTimeFormatter.ofPattern("d MMMM, HH:mm", Locale("ru"))
            .withZone(ZoneId.systemDefault())
            .format(instant)
    }.getOrElse { value.take(10) }
}

@Composable
private fun formatSubjectDate(value: String): String {
    if (value.isBlank()) return ""
    return runCatching {
        DateTimeFormatter.ofPattern("d MMM", Locale("ru"))
            .withZone(ZoneId.systemDefault())
            .format(Instant.parse(value))
    }.getOrElse { value.take(10) }
}

@Composable
private fun ModeTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        modifier = modifier
            .background(if (selected) Color.White else Color.Transparent, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) Color(0xFF4338CA) else Color(0xFF64748B),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
}

@Composable
private fun ReviewQueueCard(items: List<ReviewQueueItem>, onOpenSubject: (String) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("ЧТО ПОВТОРИТЬ", style = MaterialTheme.typography.labelMedium, color = Color(0xFF92400E), fontWeight = FontWeight.SemiBold)
            items.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenSubject(item.subject) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.subject, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                        Text(
                            buildString {
                                append("${item.unseen} ${conspectWord(item.unseen)}")
                                when {
                                    item.examDays == null -> Unit
                                    item.examDays < 0 -> append(" · экзамен прошёл")
                                    item.examDays == 0L -> append(" · экзамен сегодня")
                                    else -> append(" · экзамен через ${item.examDays} дн.")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF92400E),
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun SubjectHeader(subject: String, count: Int, hasUnread: Boolean, examDays: Long?, lastLectureDate: String, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(Color(0xFFF1F5F9), RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Folder, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
        }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        subject,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF1E1B4B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (hasUnread) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(Color(0xFF4338CA), CircleShape),
                        )
                    }
                }
                Text(
                    buildString {
                        append("$count ${conspectWord(count)}")
                        if (lastLectureDate.isNotBlank()) {
                            append(" · последняя ")
                            append(lastLectureDate)
                        }
                        if (examDays != null) {
                            append(
                                when {
                                    examDays < 0 -> " · экзамен прошёл"
                                    examDays == 0L -> " · экзамен сегодня"
                                    else -> " · экзамен через $examDays дн."
                                },
                            )
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF64748B),
                )
            }
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Свернуть предмет" else "Развернуть предмет",
                tint = Color(0xFF64748B),
            )
        }
}

@Composable
private fun ConspectRow(
    item: ConspectSummary,
    hasLocalCopy: Boolean,
    hasUnread: Boolean,
    onClick: () -> Unit,
    onRemoveLocal: () -> Unit,
    onDeleteRemote: () -> Unit,
    onEditSubject: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE8ECF3)),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFFEEF2FF)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Description, contentDescription = null, tint = Color(0xFF4338CA), modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasUnread) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(Color(0xFF4338CA), CircleShape),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (item.completedAt.isNotBlank()) {
                        Text(
                            text = formatConspectDate(item.completedAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8),
                        )
                    }
                    Box {
                        IconButton(
                            modifier = Modifier.size(26.dp),
                            onClick = { menuExpanded = true },
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Действия", tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            if (hasLocalCopy) {
                                DropdownMenuItem(
                                    text = { Text("Удалить с устройства") },
                                    onClick = {
                                        menuExpanded = false
                                        onRemoveLocal()
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Изменить предмет") },
                                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null, tint = Color(0xFF4338CA)) },
                                onClick = {
                                    menuExpanded = false
                                    onEditSubject()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Удалить везде", color = Color(0xFFDC2626)) },
                                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = Color(0xFFDC2626)) },
                                onClick = {
                                    menuExpanded = false
                                    onDeleteRemote()
                                },
                            )
                        }
                    }
                }
                Text(
                    text = displayTitle(conspectTitle(item)),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF1E1B4B),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (item.preview.isNotBlank()) {
                    Text(
                        text = item.preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF64748B),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                Row(
                    modifier = Modifier.padding(top = 8.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val sizeLabel = if (item.length >= 1000) "${item.length / 1000} тыс. знаков" else "${item.length} знаков"
                    Text(
                        text = "$sizeLabel · ≈ ${readingMinutes(item.length)} мин чтения",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

private fun readingMinutes(length: Int): Int = ((length + 999) / 1000).coerceAtLeast(1)

private fun conspectTitle(item: ConspectSummary): String = item.sourceTitle.ifBlank { item.title }

private fun naturalCompare(a: String, b: String): Int {
    val left = Regex("(\\d+|\\D+)").findAll(a.lowercase()).map { it.value }.toList()
    val right = Regex("(\\d+|\\D+)").findAll(b.lowercase()).map { it.value }.toList()
    for (i in 0 until minOf(left.size, right.size)) {
        val l = left[i]
        val r = right[i]
        val lNum = l.toLongOrNull()
        val rNum = r.toLongOrNull()
        val cmp = if (lNum != null && rNum != null) lNum.compareTo(rNum) else l.compareTo(r)
        if (cmp != 0) return cmp
    }
    return left.size.compareTo(right.size)
}

private fun displayTitle(raw: String): String {
    val title = raw.trim()
    if (title.isBlank()) return "Конспект лекции"
    if (title.startsWith("Аудиозапись", ignoreCase = true) || title.startsWith("Аудиосессия", ignoreCase = true)) {
        return "Конспект лекции"
    }
    val unwrapped = title
        .removePrefix("Конспект лекции «")
        .removeSuffix("»")
        .trim()
    return if (unwrapped.startsWith("Аудиозапись", ignoreCase = true) || unwrapped.startsWith("Аудиосессия", ignoreCase = true)) {
        "Конспект лекции"
    } else {
        unwrapped.ifBlank { "Конспект лекции" }
    }
}

@Composable
private fun EmptyConspects(offline: Boolean, onRefresh: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFFE0E7FF)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Article, contentDescription = null, tint = Color(0xFF4338CA), modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = if (offline) "Нет сети" else "Конспектов пока нет",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF0F172A),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (offline) "Подключитесь к интернету, чтобы загрузить список." else "Запишите лекцию — конспект появится здесь автоматически.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF64748B),
        )
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onRefresh) {
            Text("Обновить")
        }
    }
}
