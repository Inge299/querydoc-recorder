package com.querydoc.lecturerecorder.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.draw.clip
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.querydoc.lecturerecorder.config.AppLinks
import com.querydoc.lecturerecorder.data.remote.AccountSummary
import com.querydoc.lecturerecorder.data.remote.ApiClient
import com.querydoc.lecturerecorder.data.remote.ApiResult
import com.querydoc.lecturerecorder.data.remote.ConspectSummary
import com.querydoc.lecturerecorder.data.remote.GroupLibraryItem
import com.querydoc.lecturerecorder.data.remote.GroupSubjectSummary
import com.querydoc.lecturerecorder.data.remote.StudyGroupSummary
import com.querydoc.lecturerecorder.data.remote.TeacherInviteCreated
import kotlinx.coroutines.launch

private val GroupInk = Color(0xFF0F172A)
private val GroupMuted = Color(0xFF64748B)
private val GroupAccent = Color(0xFF4338CA)
private val GroupCanvas = Color(0xFFF4F6FB)
private val GroupPaper = Color(0xFFFFFFFF)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupLibraryScreen(
    api: ApiClient,
    group: StudyGroupSummary,
    onBack: () -> Unit,
) {
    var tab by remember { mutableStateOf("library") }
    var items by remember { mutableStateOf<List<GroupLibraryItem>>(emptyList()) }
    var groupSubjects by remember { mutableStateOf<List<GroupSubjectSummary>>(emptyList()) }
    var me by remember { mutableStateOf<AccountSummary?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var actionMessage by remember { mutableStateOf("") }
    var libraryFocusSubjectId by remember { mutableStateOf("") }
    var selectedGroupSubjectId by remember { mutableStateOf("") }
    var conspects by remember { mutableStateOf<List<ConspectSummary>>(emptyList()) }
    var showShare by remember { mutableStateOf(false) }
    var shareQuery by remember { mutableStateOf("") }
    var shareSelected by remember { mutableStateOf(setOf<String>()) }
    var shareMismatchConfirmed by remember { mutableStateOf(false) }
    var shareBusy by remember { mutableStateOf(false) }
    var selectedItem by remember { mutableStateOf<GroupLibraryItem?>(null) }
    var pendingDelete by remember { mutableStateOf<GroupLibraryItem?>(null) }
    var deleteBusy by remember { mutableStateOf(false) }
    var showCreateSubject by remember { mutableStateOf(false) }
    var subjectName by remember { mutableStateOf("") }
    var subjectAsTeacher by remember { mutableStateOf(true) }
    var subjectBusy by remember { mutableStateOf(false) }
    var subjectError by remember { mutableStateOf("") }
    var assigningSubjectId by remember { mutableStateOf("") }
    var showInvite by remember { mutableStateOf(false) }
    var inviteSubjectId by remember { mutableStateOf("") }
    var inviteContact by remember { mutableStateOf("") }
    var inviteBusy by remember { mutableStateOf(false) }
    var inviteError by remember { mutableStateOf("") }
    var createdInvite by remember { mutableStateOf<TeacherInviteCreated?>(null) }
    var showQr by remember { mutableStateOf(false) }
    var showInviteChooser by remember { mutableStateOf(false) }
    var selectedSubject by remember { mutableStateOf<GroupSubjectSummary?>(null) }
    var showInviteSubjectMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) {
            val value = readContactValue(context, uri)
            if (value.isNullOrBlank()) {
                inviteError = "В выбранном контакте нет телефона"
            } else {
                inviteContact = value
                inviteError = ""
            }
        }
    }
    val contactPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            contactPicker.launch(null)
        } else {
            inviteError = "Без доступа к контактам выберите получателя вручную"
        }
    }

    fun pickContact() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            contactPicker.launch(null)
        } else {
            contactPermission.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    val isOwner = group.role == "owner"
    val myContact = me?.phone?.takeIf { it.isNotBlank() }
        ?: me?.email?.takeIf { it.isNotBlank() }
        ?: ""
    val canTakeQuiz = !(group.role == "teacher" && !group.isMember)

    fun amTeacher(subject: GroupSubjectSummary): Boolean =
        subject.teachers.any { it.userId == me?.id } ||
            (subject.teacherUserId.isNotBlank() && subject.teacherUserId == me?.id)

    fun load() {
        scope.launch {
            loading = true
            error = ""
            when (val result = api.groupLibrary(group.id)) {
                is ApiResult.Ok -> items = result.value
                is ApiResult.Failure -> error = result.message
            }
            when (val result = api.groupSubjects(group.id)) {
                is ApiResult.Ok -> {
                    groupSubjects = result.value
                    if (selectedGroupSubjectId.isBlank()) {
                        selectedGroupSubjectId = result.value.firstOrNull()?.id.orEmpty()
                    }
                }
                is ApiResult.Failure -> if (error.isBlank()) error = result.message
            }
            when (val result = api.me()) {
                is ApiResult.Ok -> me = result.value
                is ApiResult.Failure -> Unit
            }
            loading = false
        }
    }

    fun loadConspects() {
        scope.launch {
            when (val result = api.listConspects()) {
                is ApiResult.Ok -> conspects = result.value
                is ApiResult.Failure -> error = result.message
            }
            when (val result = api.groupSubjects(group.id)) {
                is ApiResult.Ok -> {
                    groupSubjects = result.value
                    if (selectedGroupSubjectId.isBlank()) {
                        selectedGroupSubjectId = result.value.firstOrNull()?.id.orEmpty()
                    }
                }
                is ApiResult.Failure -> Unit
            }
        }
    }

    fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, "Отправить приглашение"))
    }

    fun copyText(text: String, label: String = "Ссылка скопирована") {
        clipboard.setText(AnnotatedString(text))
        Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
    }

    fun assignSelf(subject: GroupSubjectSummary) {
        if (myContact.isBlank()) {
            error = "В аккаунте нет телефона или email — пригласите преподавателя по контакту."
            return
        }
        assigningSubjectId = subject.id
        error = ""
        scope.launch {
            when (val result = api.assignGroupSubjectTeacher(group.id, subject.id, myContact)) {
                is ApiResult.Ok -> {
                    groupSubjects = groupSubjects.map { if (it.id == result.value.id) result.value else it }
                    actionMessage = "Вы назначены преподавателем предмета «${result.value.name}»."
                }
                is ApiResult.Failure -> error = result.message
            }
            assigningSubjectId = ""
        }
    }

    LaunchedEffect(group.id) { load() }

    val activeItem = selectedItem
    if (activeItem != null) {
        GroupLibraryReaderScreen(
            api = api,
            groupId = group.id,
            item = activeItem,
            onBack = { selectedItem = null },
            canTakeQuiz = canTakeQuiz,
        )
        return
    }
    BackHandler { onBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GroupCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Назад", tint = GroupInk)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    group.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = GroupInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    roleLabel(group.role),
                    style = MaterialTheme.typography.bodySmall,
                    color = GroupMuted,
                )
            }
            if (isOwner) {
                OutlinedButton(
                    onClick = { showInviteChooser = true },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = GroupAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Пригласить", style = MaterialTheme.typography.labelMedium, color = GroupAccent)
                }
            }
        }
        if (group.role == "teacher") {
            Text(
                "Приглашать преподавателей может владелец группы — попросите его добавить коллег.",
                style = MaterialTheme.typography.labelSmall,
                color = GroupMuted,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 8.dp)
                .background(Color(0xFFE7EAF3), RoundedCornerShape(12.dp))
                .padding(3.dp),
        ) {
            TabPill("Библиотека", tab == "library", Modifier.weight(1f)) { tab = "library" }
            TabPill("Предметы", tab == "subjects", Modifier.weight(1f)) { tab = "subjects" }
            if (group.isMember && group.role != "owner") {
                TabPill("Прогресс", tab == "personal", Modifier.weight(1f)) { tab = "personal" }
            }
            if (isOwner || group.role == "teacher") {
                TabPill("Люди", tab == "progress", Modifier.weight(1f)) { tab = "progress" }
            }
        }

        val teacherIds = groupSubjects.flatMap { subject ->
            val activeIds = subject.teachers.map { it.userId }.filter { it.isNotBlank() }
            if (activeIds.isNotEmpty()) activeIds else listOf(subject.teacherUserId).filter { it.isNotBlank() }
        }.distinct()
        GroupCountsCard(
            subjects = groupSubjects.size,
            teachers = teacherIds.size,
            students = group.memberCount,
        )

        if (actionMessage.isNotBlank()) {
            Text(
                actionMessage,
                color = Color(0xFF047857),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        if (error.isNotBlank()) {
            Text(
                error,
                color = Color(0xFFB91C1C),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = GroupAccent)
            }
        } else if (tab == "library") {
            LibraryTab(
                items = items,
                groupSubjects = groupSubjects,
                focusSubjectId = libraryFocusSubjectId,
                onOpen = { selectedItem = it },
                onDelete = { pendingDelete = it },
            )
        } else if (tab == "personal") {
            GroupPersonalProgressTab(api = api, groupId = group.id)
        } else if (tab == "progress") {
            GroupProgressTab(api = api, groupId = group.id, subjects = groupSubjects)
        } else {
            SubjectsTab(
                subjects = groupSubjects,
                items = items,
                isOwner = isOwner,
                amTeacher = ::amTeacher,
                onOpenSubject = { selectedSubject = it },
                onAddMaterial = { subject ->
                    selectedSubject = null
                    selectedGroupSubjectId = subject.id
                    shareQuery = ""
                    shareSelected = emptySet()
                    shareMismatchConfirmed = false
                    loadConspects()
                    showShare = true
                },
                onAddSubject = {
                    subjectName = ""
                    subjectAsTeacher = true
                    subjectError = ""
                    showCreateSubject = true
                },
            )
        }
    }

    if (showShare) {
        // Нижняя панель вместо AlertDialog: раньше каждый конспект публиковался
        // по первому тапу (без выбора и подтверждения), а список был плоским.
        val publishedIds = items.map { it.sourceSessionId }.filter { it.isNotBlank() }.toSet()
        val query = shareQuery.trim().lowercase(Locale.getDefault())
        val visible = conspects.filter { conspect ->
            query.isEmpty() ||
                conspect.title.lowercase(Locale.getDefault()).contains(query) ||
                conspect.subject.lowercase(Locale.getDefault()).contains(query)
        }
        val grouped = visible.groupBy { shareMonthLabel(it.completedAt) }
        val selectedToShare = visible.filter { it.sessionId in shareSelected && it.sessionId !in publishedIds }
        val targetSubject = groupSubjects.firstOrNull { it.id == selectedGroupSubjectId }
        val mismatchedSubjects = if (targetSubject == null) emptyList() else {
            selectedToShare
                .filter { !subjectNamesMatch(it.subject, targetSubject.name) }
                .map { it.subject.ifBlank { "Без предмета" } }
                .distinct()
        }
        val needsSubjectConfirmation = mismatchedSubjects.isNotEmpty()

        ModalBottomSheet(
            onDismissRequest = { if (!shareBusy) showShare = false },
            containerColor = GroupPaper,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
            ) {
                Text(
                    "Добавить конспект",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = GroupInk,
                )
                Text(
                    "Групповая копия; личный конспект останется у вас.",
                    style = MaterialTheme.typography.bodySmall,
                    color = GroupMuted,
                    modifier = Modifier.padding(top = 4.dp),
                )

                if (groupSubjects.isEmpty()) {
                    Text(
                        "Сначала добавьте предмет на вкладке «Предметы».",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB45309),
                        modifier = Modifier.padding(top = 10.dp),
                    )
                } else {
                    Text(
                        "Предмет группы",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF475569),
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .padding(vertical = 6.dp)
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        groupSubjects.forEach { subject ->
                            FilterChip(
                                selected = selectedGroupSubjectId == subject.id,
                                onClick = {
                                    selectedGroupSubjectId = subject.id
                                    shareMismatchConfirmed = false
                                },
                                label = { Text(subject.name) },
                            )
                        }
                    }
                }
                if (isOwner) {
                    TextButton(
                        onClick = {
                            subjectName = ""
                            subjectAsTeacher = true
                            subjectError = ""
                            showCreateSubject = true
                        },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                    ) {
                        Text("Создать новый предмет", style = MaterialTheme.typography.labelMedium, color = GroupAccent)
                    }
                }

                if (needsSubjectConfirmation) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = shareMismatchConfirmed,
                                onCheckedChange = { shareMismatchConfirmed = it },
                            )
                            Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                                Text(
                                    "Названия не совпадают",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF92400E),
                                )
                                Text(
                                    "Материал: ${mismatchedSubjects.joinToString(", ")}. Раздел: ${targetSubject?.name.orEmpty()}. Подтвердите, что это один и тот же курс.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF92400E),
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = shareQuery,
                    onValueChange = { shareQuery = it },
                    singleLine = true,
                    placeholder = { Text("Найти конспект") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                )

                if (conspects.isEmpty()) {
                    Text(
                        "У вас пока нет конспектов для добавления.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GroupMuted,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                } else if (visible.isEmpty()) {
                    Text(
                        "Ничего не найдено по запросу «$shareQuery».",
                        style = MaterialTheme.typography.bodySmall,
                        color = GroupMuted,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .padding(top = 4.dp),
                    ) {
                        grouped.forEach { (month, monthItems) ->
                            item(key = "month-$month") {
                                Text(
                                    month.uppercase(Locale.getDefault()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GroupMuted,
                                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                                )
                            }
                            items(monthItems, key = { it.sessionId }) { conspect ->
                                val published = conspect.sessionId in publishedIds
                                val checked = conspect.sessionId in shareSelected
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = !published && !shareBusy) {
                                            shareSelected = if (checked) {
                                                shareSelected - conspect.sessionId
                                            } else {
                                                shareSelected + conspect.sessionId
                                            }
                                            shareMismatchConfirmed = false
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        enabled = !published && !shareBusy,
                                        onCheckedChange = {
                                            shareSelected = if (checked) {
                                                shareSelected - conspect.sessionId
                                            } else {
                                                shareSelected + conspect.sessionId
                                            }
                                            shareMismatchConfirmed = false
                                        },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            conspect.title.ifBlank { "Конспект" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (published) GroupMuted else GroupInk,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            listOfNotNull(
                                                shareDateLabel(conspect.completedAt).takeIf { it.isNotBlank() },
                                                conspect.subject.takeIf { it.isNotBlank() },
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = GroupMuted,
                                        )
                                    }
                                    if (published) {
                                        Text(
                                            "в библиотеке",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = GroupAccent,
                                            modifier = Modifier.padding(start = 8.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val selectedCount = selectedToShare.size
                Button(
                    onClick = {
                        val target = selectedToShare
                        if (target.isEmpty()) return@Button
                        shareBusy = true
                        scope.launch {
                            var added = 0
                            var failure = ""
                            target.forEach { conspect ->
                                when (val result = api.shareConspectToGroup(
                                    group.id,
                                    conspect.sessionId,
                                    selectedGroupSubjectId,
                                    confirmSubjectMismatch = needsSubjectConfirmation,
                                )) {
                                    is ApiResult.Ok -> added += 1
                                    is ApiResult.Failure -> if (failure.isBlank()) failure = result.message
                                }
                            }
                            shareBusy = false
                            if (added > 0) {
                                shareSelected = emptySet()
                                showShare = false
                                actionMessage = if (added == 1) {
                                    "Конспект добавлен в библиотеку группы."
                                } else {
                                    "Добавлено конспектов: $added"
                                }
                                load()
                            }
                            if (failure.isNotBlank()) error = failure
                        }
                    },
                    enabled = !shareBusy && selectedCount > 0 && selectedGroupSubjectId.isNotBlank() &&
                        (!needsSubjectConfirmation || shareMismatchConfirmed),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GroupAccent),
                ) {
                    if (shareBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    } else {
                        Text(
                            when {
                                selectedGroupSubjectId.isBlank() -> "Выберите предмет"
                                needsSubjectConfirmation && !shareMismatchConfirmed -> "Подтвердите предмет"
                                selectedCount > 0 -> "Добавить ($selectedCount)"
                                else -> "Выберите конспекты"
                            },
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { if (!deleteBusy) pendingDelete = null },
            title = { Text("Удалить материал?") },
            text = {
                Text(
                    "«${item.title.ifBlank { "Конспект" }}» будет удалён из общей библиотеки группы. Личная копия останется у автора.",
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !deleteBusy,
                    onClick = {
                        deleteBusy = true
                        scope.launch {
                            when (val result = api.deleteGroupLibraryItem(group.id, item.id)) {
                                is ApiResult.Ok -> {
                                    actionMessage = "Материал удалён из библиотеки группы."
                                    pendingDelete = null
                                    load()
                                }
                                is ApiResult.Failure -> {
                                    error = result.message
                                    pendingDelete = null
                                }
                            }
                            deleteBusy = false
                        }
                    },
                ) { Text(if (deleteBusy) "Удаляем…" else "Удалить", color = Color(0xFFB91C1C)) }
            },
            dismissButton = {
                TextButton(enabled = !deleteBusy, onClick = { pendingDelete = null }) { Text("Отмена") }
            },
        )
    }

    if (showInviteChooser) {
        Dialog(onDismissRequest = { showInviteChooser = false }) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color.White,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("Пригласить", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = GroupInk)
                    Text("Выберите, кого пригласить.", style = MaterialTheme.typography.bodySmall, color = GroupMuted, modifier = Modifier.padding(top = 2.dp))
                    InviteChoice(
                        icon = Icons.Filled.School,
                        title = "Преподавателя",
                        subtitle = "Ссылка или приглашение",
                        onClick = {
                            showInviteChooser = false
                            inviteSubjectId = groupSubjects.firstOrNull()?.id.orEmpty()
                            inviteContact = ""
                            inviteError = ""
                            showInvite = true
                        },
                    )
                    if (group.inviteCode.isNotBlank()) {
                        InviteChoice(
                            icon = Icons.Filled.QrCode2,
                            title = "Студентов",
                            subtitle = "Показать код и QR",
                            onClick = {
                                showInviteChooser = false
                                showQr = true
                            },
                        )
                    }
                    TextButton(
                        onClick = { showInviteChooser = false },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Отмена", color = GroupMuted) }
                }
            }
        }
    }

    selectedSubject?.let { subject ->
        val mine = amTeacher(subject)
        val names = subject.teachers.mapNotNull { it.name.takeIf { name -> name.isNotBlank() } }
        Dialog(onDismissRequest = { selectedSubject = null }) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color.White,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(36.dp).background(Color(0xFFF1F5F9), RoundedCornerShape(11.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Folder, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(21.dp))
                        }
                        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(subject.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = GroupInk)
                            Text("Преподавателей: ${subject.teacherCount} из ${subject.teacherSlots}", style = MaterialTheme.typography.bodySmall, color = GroupMuted)
                        }
                        IconButton(onClick = { selectedSubject = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "Закрыть", tint = GroupMuted)
                        }
                    }
                    Text(
                        if (names.isEmpty()) "Преподаватель не назначен" else names.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (names.isEmpty()) Color(0xFFB45309) else GroupMuted,
                        modifier = Modifier.padding(top = 14.dp),
                    )
                    if (isOwner) {
                        if (!mine) {
                            Button(
                                onClick = {
                                    assignSelf(subject)
                                    selectedSubject = null
                                },
                                modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = GroupAccent),
                            ) { Text("Назначить себя") }
                        }
                        if (subject.canAddTeacher) {
                            OutlinedButton(
                                onClick = {
                                    selectedSubject = null
                                    inviteSubjectId = subject.id
                                    inviteContact = ""
                                    inviteError = ""
                                    showInvite = true
                                },
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) { Text("Пригласить преподавателя") }
                        }
                    }
                    Button(
                        onClick = {
                            selectedSubject = null
                            selectedGroupSubjectId = subject.id
                            shareQuery = ""
                            shareSelected = emptySet()
                            shareMismatchConfirmed = false
                            loadConspects()
                            showShare = true
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GroupAccent),
                    ) { Text("Добавить материал") }
                    OutlinedButton(
                        onClick = {
                            selectedSubject = null
                            libraryFocusSubjectId = subject.id
                            tab = "library"
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Показать в библиотеке") }
                    TextButton(
                        onClick = { selectedSubject = null },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Закрыть", color = GroupMuted) }
                }
            }
        }
    }

    if (showCreateSubject) {
        AlertDialog(
            onDismissRequest = { if (!subjectBusy) showCreateSubject = false },
            title = { Text("Новый предмет") },
            text = {
                Column {
                    Text("Предмет появится в библиотеке и в проверках группы.")
                    OutlinedTextField(
                        value = subjectName,
                        onValueChange = {
                            subjectName = it.take(80)
                            subjectError = ""
                        },
                        singleLine = true,
                        label = { Text("Название предмета") },
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Я буду преподавателем",
                                style = MaterialTheme.typography.bodyMedium,
                                color = GroupInk,
                            )
                            Text(
                                "Можно выключить и пригласить преподавателя позже.",
                                style = MaterialTheme.typography.bodySmall,
                                color = GroupMuted,
                            )
                        }
                        Switch(
                            checked = subjectAsTeacher,
                            onCheckedChange = { subjectAsTeacher = it },
                        )
                    }
                    if (subjectError.isNotBlank()) {
                        Text(
                            subjectError,
                            color = Color(0xFFB91C1C),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = subjectName.isNotBlank() && !subjectBusy,
                    onClick = {
                        subjectBusy = true
                        subjectError = ""
                        scope.launch {
                            when (val result = api.createGroupSubject(
                                groupId = group.id,
                                name = subjectName,
                                teacherContact = if (subjectAsTeacher) myContact else "",
                            )) {
                                is ApiResult.Ok -> {
                                    groupSubjects = (groupSubjects + result.value).distinctBy { it.id }
                                    selectedGroupSubjectId = result.value.id
                                    showCreateSubject = false
                                    actionMessage = "Предмет «${result.value.name}» добавлен."
                                }
                                is ApiResult.Failure -> subjectError = result.message
                            }
                            subjectBusy = false
                        }
                    },
                ) { Text(if (subjectBusy) "Создаём…" else "Создать") }
            },
            dismissButton = {
                TextButton(enabled = !subjectBusy, onClick = { showCreateSubject = false }) { Text("Отмена") }
            },
        )
    }

    if (showInvite) {
        val inviteSubject = groupSubjects.firstOrNull { it.id == inviteSubjectId }
        Dialog(onDismissRequest = { if (!inviteBusy) showInvite = false }) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color.White,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 640.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .background(Color(0xFFEEF2FF), RoundedCornerShape(15.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.PersonAdd,
                                    contentDescription = null,
                                    tint = GroupAccent,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(enabled = !inviteBusy, onClick = { showInvite = false }) {
                                Icon(Icons.Filled.Close, contentDescription = "Закрыть", tint = GroupMuted)
                            }
                        }
                        Text(
                            "Пригласить преподавателя",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = GroupInk,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                        Text(
                            "Отправьте ссылку — преподаватель примет её в приложении.",
                            style = MaterialTheme.typography.bodySmall,
                            color = GroupMuted,
                            modifier = Modifier.padding(top = 2.dp),
                        )

                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Предмет",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = GroupMuted,
                        )
                        Box(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            OutlinedButton(
                                onClick = { showInviteSubjectMenu = true },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                            ) {
                                Icon(Icons.Filled.Folder, contentDescription = null, tint = GroupAccent, modifier = Modifier.size(18.dp))
                                Text(
                                    inviteSubject?.name ?: "Выберите предмет",
                                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = GroupInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = GroupMuted)
                            }
                            DropdownMenu(
                                expanded = showInviteSubjectMenu,
                                onDismissRequest = { showInviteSubjectMenu = false },
                                modifier = Modifier.heightIn(max = 360.dp),
                            ) {
                                groupSubjects.forEach { subject ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                subject.name,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        onClick = {
                                            inviteSubjectId = subject.id
                                            showInviteSubjectMenu = false
                                            inviteError = ""
                                        },
                                    )
                                }
                            }
                        }
                        if (groupSubjects.isEmpty()) {
                            Text(
                                "Сначала добавьте предмет.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB45309),
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }

                        Spacer(Modifier.height(18.dp))
                        Text(
                            "Телефон",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = GroupMuted,
                        )
                        OutlinedTextField(
                            value = inviteContact,
                            onValueChange = {
                                inviteContact = it
                                inviteError = ""
                            },
                            singleLine = true,
                            label = { Text("Телефон") },
                            placeholder = { Text("+7 999 123-45-67") },
                            leadingIcon = {
                                Icon(Icons.Filled.Phone, contentDescription = null, tint = GroupMuted)
                            },
                            trailingIcon = {
                                IconButton(onClick = { pickContact() }) {
                                    Icon(
                                        Icons.Filled.Contacts,
                                        contentDescription = "Выбрать из контактов",
                                        tint = GroupAccent,
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Phone,
                                imeAction = ImeAction.Done,
                            ),
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        )
                        Text(
                            "Только телефон. Контакт — справа.",
                            style = MaterialTheme.typography.bodySmall,
                            color = GroupMuted,
                            modifier = Modifier.padding(top = 6.dp),
                        )

                        if (inviteError.isNotBlank()) {
                            Text(
                                inviteError,
                                color = Color(0xFFB91C1C),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 20.dp),
                    ) {
                        Button(
                            enabled = inviteContact.isNotBlank() && inviteSubjectId.isNotBlank() && !inviteBusy,
                            onClick = {
                                inviteBusy = true
                                inviteError = ""
                                scope.launch {
                                    when (val result = api.createTeacherInvite(group.id, inviteSubjectId, inviteContact)) {
                                        is ApiResult.Ok -> {
                                            createdInvite = result.value
                                            showInvite = false
                                        }
                                        is ApiResult.Failure -> inviteError = result.message
                                    }
                                    inviteBusy = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GroupAccent),
                        ) {
                            Text(
                                if (inviteBusy) "Создаём…" else "Пригласить",
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        TextButton(
                            enabled = !inviteBusy,
                            onClick = { showInvite = false },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Отмена", color = GroupMuted)
                        }
                    }
                }
            }
        }
    }

    createdInvite?.let { invite ->
        Dialog(onDismissRequest = { createdInvite = null }) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color.White,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 620.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .background(Color(0xFFECFDF5), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF059669),
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    Text(
                        "Приглашение готово",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = GroupInk,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    Text(
                        "Отправьте ссылку преподавателю — он примет её в приложении.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GroupMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Text(
                        "Ссылка для ${invite.contactMasked}",
                        style = MaterialTheme.typography.labelMedium,
                        color = GroupInk,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    if (invite.acceptUrl.isNotBlank()) {
                        QrCodeImage(
                            content = invite.acceptUrl,
                            size = 180.dp,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFC),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) {
                            Text(
                                invite.acceptUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = GroupAccent,
                                modifier = Modifier.padding(10.dp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Button(
                        onClick = {
                            if (invite.acceptUrl.isNotBlank()) {
                                shareText(
                                    "Приглашаю Вас в группу «${group.name}» в QueryDoc как преподавателя предмета «${invite.subjectName}». " +
                                        "Откройте ссылку и войдите или зарегистрируйтесь: ${invite.acceptUrl}",
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GroupAccent),
                    ) {
                        Text("Поделиться", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = {
                            if (invite.acceptUrl.isNotBlank()) {
                                copyText(invite.acceptUrl, "Ссылка-приглашение скопирована")
                            }
                            createdInvite = null
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Копировать")
                    }
                    TextButton(
                        onClick = { createdInvite = null },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Готово", color = GroupMuted)
                    }
                }
            }
        }
    }

    if (showQr && group.inviteCode.isNotBlank()) {
        val joinUrl = api.webUrl("/join/${group.inviteCode}")
        AlertDialog(
            onDismissRequest = { showQr = false },
            title = { Text("Код группы") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Студенты вступают по коду или QR.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GroupMuted,
                    )
                    Text(
                        group.inviteCode,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = GroupInk,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    QrCodeImage(
                        content = joinUrl,
                        size = 210.dp,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Text(
                        joinUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = GroupAccent,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { shareText("Вступайте в группу «${group.name}» в QueryDoc: $joinUrl") }) {
                    Text("Поделиться")
                }
            },
            dismissButton = {
                TextButton(onClick = { copyText(joinUrl, "Ссылка на группу скопирована") }) {
                    Text("Копировать")
                }
            },
        )
    }
}

@Composable
private fun TabPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .background(if (selected) GroupPaper else Color.Transparent, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) GroupInk else GroupMuted,
        )
    }
}

@Composable
private fun LibraryTab(
    items: List<GroupLibraryItem>,
    groupSubjects: List<GroupSubjectSummary>,
    focusSubjectId: String,
    onOpen: (GroupLibraryItem) -> Unit,
    onDelete: (GroupLibraryItem) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(groupSubjects.map { it.id }) {
        if (expanded.isEmpty() && groupSubjects.isNotEmpty()) expanded = setOf(groupSubjects.first().id)
    }
    LaunchedEffect(focusSubjectId) {
        if (focusSubjectId.isNotBlank()) expanded = expanded + focusSubjectId
    }
    val normalizedQuery = query.trim().lowercase(Locale.getDefault())
    val matchingItems = if (normalizedQuery.isBlank()) items else items.filter { item ->
        item.title.lowercase(Locale.getDefault()).contains(normalizedQuery) ||
            item.subject.lowercase(Locale.getDefault()).contains(normalizedQuery) ||
            item.groupSubjectName.lowercase(Locale.getDefault()).contains(normalizedQuery)
    }
    val visibleSubjects = if (normalizedQuery.isBlank()) {
        groupSubjects
    } else {
        groupSubjects.filter { subject -> matchingItems.any { it.groupSubjectId == subject.id } }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            placeholder = { Text("Поиск по материалам") },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null, tint = GroupMuted)
            },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Очистить поиск", tint = GroupMuted)
                    }
                }
            } else null,
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
        )
        if (groupSubjects.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = GroupPaper),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Filled.Description, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(34.dp))
                    Text(
                        "Пока нет предметов",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = GroupInk,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        "Добавьте предмет во вкладке «Предметы» — материалы добавляются внутри предмета.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GroupMuted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        } else if (visibleSubjects.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = GroupPaper),
            ) {
                Text(
                    "Ничего не найдено. Попробуйте изменить запрос.",
                    style = MaterialTheme.typography.bodySmall,
                    color = GroupMuted,
                    modifier = Modifier.padding(18.dp),
                )
            }
        } else {
            visibleSubjects.forEach { subject ->
                val subjectItems = matchingItems.filter { it.groupSubjectId == subject.id }
                val isOpen = normalizedQuery.isNotBlank() || expanded.contains(subject.id)
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (normalizedQuery.isBlank()) {
                                    expanded = if (isOpen) expanded - subject.id else expanded + subject.id
                                }
                            }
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
                            Text(
                                subject.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1E1B4B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "Материалов: ${subjectItems.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GroupMuted,
                            )
                        }
                        Icon(
                            if (isOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (isOpen) "Свернуть предмет" else "Раскрыть предмет",
                            tint = Color(0xFF64748B),
                        )
                    }
                    if (isOpen) {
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
                            Column(modifier = Modifier.weight(1f)) {
                                if (subjectItems.isEmpty()) {
                                    Text(
                                        "Материалов пока нет. Добавьте материал в этом предмете.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = GroupMuted,
                                        modifier = Modifier.padding(vertical = 10.dp),
                                    )
                                } else {
                                    subjectItems.forEach { item ->
                                        val uploader = item.addedByName.ifBlank {
                                            when (item.addedByRole) {
                                                "owner" -> "Владелец"
                                                "teacher" -> "Преподаватель"
                                                else -> "Участник"
                                            }
                                        }
                                        Card(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 8.dp)
                                                .clickable { onOpen(item) },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = CardDefaults.cardColors(containerColor = GroupPaper),
                                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                            border = BorderStroke(1.dp, Color(0xFFE8ECF3)),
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
                                                    Icon(Icons.Filled.Description, contentDescription = null, tint = GroupAccent, modifier = Modifier.size(18.dp))
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        item.title.ifBlank { "Конспект" },
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = GroupInk,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        "Добавил: $uploader",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = GroupMuted,
                                                    )
                                                    if (item.timeline.isNotEmpty()) {
                                                        Text(
                                                            "Таймкоды: ${item.timeline.size}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = GroupAccent,
                                                        )
                                                    }
                                                }
                                                if (item.canDelete) {
                                                    IconButton(onClick = { onDelete(item) }) {
                                                        Icon(
                                                            Icons.Filled.Delete,
                                                            contentDescription = "Удалить из группы",
                                                            tint = Color(0xFFB91C1C),
                                                            modifier = Modifier.size(20.dp),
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
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun GroupCountsCard(
    subjects: Int,
    teachers: Int,
    students: Int,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF0B1320), Color(0xFF1F3B5A), Color(0xFF4338CA)),
                ),
            )
            .padding(horizontal = 10.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            GroupCountCell("Предметов", subjects, Modifier.weight(1f))
            GroupCountCell("Преподавателей", teachers, Modifier.weight(1f))
            GroupCountCell("Студентов", students, Modifier.weight(1f))
        }
    }
}

@Composable
private fun GroupCountCell(label: String, value: Int, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value.toString(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFCBD5E1),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SubjectsTab(
    subjects: List<GroupSubjectSummary>,
    items: List<GroupLibraryItem>,
    isOwner: Boolean,
    amTeacher: (GroupSubjectSummary) -> Boolean,
    onOpenSubject: (GroupSubjectSummary) -> Unit,
    onAddMaterial: (GroupSubjectSummary) -> Unit,
    onAddSubject: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        if (isOwner) {
            Button(
                onClick = onAddSubject,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GroupAccent),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Добавить предмет")
            }
            Spacer(Modifier.height(10.dp))
        }
        if (subjects.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = GroupPaper),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Filled.Folder, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(34.dp))
                    Text(
                        "Пока нет предметов",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = GroupInk,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        if (isOwner) "Добавьте предмет и назначьте преподавателя." else "Владелец ещё не добавил предметы.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GroupMuted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        } else {
            subjects.forEach { subject ->
                val mine = amTeacher(subject)
                val names = subject.teachers.mapNotNull { it.name.takeIf { name -> name.isNotBlank() } }
                val teacherLabel = when {
                    mine -> "Вы преподаватель"
                    names.isNotEmpty() -> names.joinToString(", ")
                    else -> "Преподаватель не назначен"
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clickable { onOpenSubject(subject) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = GroupPaper),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .background(Color(0xFFF1F5F9), RoundedCornerShape(9.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Folder, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                        }
                        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(
                                subject.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = GroupInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                teacherLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (names.isEmpty() && !mine) Color(0xFFB45309) else GroupMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "Материалов: ${items.count { it.groupSubjectId == subject.id }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GroupMuted,
                            )
                        }
                        IconButton(onClick = { onAddMaterial(subject) }) {
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = "Добавить материал",
                                tint = GroupAccent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun roleLabel(role: String): String = when (role) {
    "owner" -> "Владелец"
    "teacher" -> "Преподаватель"
    else -> "Участник"
}


private fun readContactValue(context: Context, uri: Uri): String? {
    val contactId = uri.lastPathSegment ?: return null
    context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
        "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
        arrayOf(contactId),
        null,
    )?.use { cursor ->
        if (cursor.moveToFirst()) {
            val number = cursor.getString(0)?.trim()
            if (!number.isNullOrBlank()) return number
        }
    }
    return null
}


@Composable
private fun InviteChoice(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .background(Color(0xFFF8FAFC), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp).background(Color(0xFFEEF2FF), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = GroupAccent, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = GroupInk)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = GroupMuted)
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
    }
}

/** Дата конспекта в панели выбора: «4 декабря, 14:30». */
private fun shareDateLabel(value: String): String {
    if (value.isBlank()) return ""
    return runCatching {
        val instant = Instant.parse(value)
        DateTimeFormatter.ofPattern("d MMMM, HH:mm", Locale("ru"))
            .withZone(ZoneId.systemDefault())
            .format(instant)
    }.getOrElse { "" }
}

/** Заголовок группы списка: «ноябрь 2026». */
private fun shareMonthLabel(value: String): String {
    if (value.isBlank()) return "Без даты"
    return runCatching {
        val instant = Instant.parse(value)
        DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))
            .withZone(ZoneId.systemDefault())
            .format(instant)
    }.getOrElse { "Без даты" }
}
