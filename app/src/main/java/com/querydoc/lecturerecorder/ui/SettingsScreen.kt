package com.querydoc.lecturerecorder.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsVoice
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.querydoc.lecturerecorder.BuildConfig
import com.querydoc.lecturerecorder.config.AppLinks
import com.querydoc.lecturerecorder.data.remote.ApiClient
import com.querydoc.lecturerecorder.data.remote.AccountSummary
import com.querydoc.lecturerecorder.data.remote.ApiResult
import com.querydoc.lecturerecorder.data.remote.UsageSummary
import com.querydoc.lecturerecorder.data.remote.StudyGroupSummary
import com.querydoc.lecturerecorder.data.remote.TeacherInviteSummary
import com.querydoc.lecturerecorder.recording.EnvironmentProfile
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    api: ApiClient,
    farLecturerMode: Boolean,
    environmentProfile: EnvironmentProfile,
    pauseOnInterruptions: Boolean,
    pauseAudioOnLeave: Boolean,
    recognitionLanguage: RecognitionLanguage,
    maxRecordingMinutes: Int,
    onSetMaxRecordingMinutes: (Int) -> Unit,
    audioRetentionDays: Int,
    audioStorageLimitGb: Int,
    storageDays: Int,
    onSetAudioRetentionDays: (Int) -> Unit,
    onSetAudioStorageLimitGb: (Int) -> Unit,
    onClearLocalAudio: () -> Unit,
    onToggleFarLecturerMode: () -> Unit,
    onSetPauseOnInterruptions: (Boolean) -> Unit,
    onSetPauseAudioOnLeave: (Boolean) -> Unit,
    onSetEnvironmentProfile: (EnvironmentProfile) -> Unit,
    onSetRecognitionLanguage: (RecognitionLanguage) -> Unit,
    onLogout: () -> Unit,
    onOpenLegal: () -> Unit,
    onOpenPlans: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenGroup: (StudyGroupSummary) -> Unit,
    onDeleteAccount: (String, (Boolean, String) -> Unit) -> Unit,
    onBack: () -> Unit,
    showBack: Boolean = true,
) {
    var logoutConfirm by remember { mutableStateOf(false) }
    var changePasswordOpen by remember { mutableStateOf(false) }
    var showMicModeDialog by remember { mutableStateOf(false) }
    var showAcousticDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showLimitDialog by remember { mutableStateOf(false) }
    var showRetentionDialog by remember { mutableStateOf(false) }
    var showStorageLimitDialog by remember { mutableStateOf(false) }
    var clearAudioConfirm by remember { mutableStateOf(false) }
    var showInviteApp by remember { mutableStateOf(false) }
    var showDisplayName by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf("") }
    var displayNameBusy by remember { mutableStateOf(false) }
    var displayNameError by remember { mutableStateOf("") }
    var usage by remember { mutableStateOf<UsageSummary?>(null) }
    var usageError by remember { mutableStateOf("") }
    var groups by remember { mutableStateOf<List<StudyGroupSummary>>(emptyList()) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var groupCode by remember { mutableStateOf("") }
    var groupError by remember { mutableStateOf("") }
    var groupBusy by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var groupName by remember { mutableStateOf("") }
    var groupCreateError by remember { mutableStateOf("") }
    var groupCreateBusy by remember { mutableStateOf(false) }
    var groupsError by remember { mutableStateOf("") }
    var groupsReload by remember { mutableStateOf(0) }
    var invites by remember { mutableStateOf<List<TeacherInviteSummary>>(emptyList()) }
    var inviteBusyId by remember { mutableStateOf("") }
    var inviteError by remember { mutableStateOf("") }
    var inviteNotice by remember { mutableStateOf("") }
    var account by remember { mutableStateOf<AccountSummary?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var deleteDialog by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var deleteBusy by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf("") }
    LaunchedEffect(groupsReload) {
        when (val result = api.usage()) {
            is ApiResult.Ok -> usage = result.value
            is ApiResult.Failure -> usageError = result.message
        }
        when (val result = api.me()) {
            is ApiResult.Ok -> account = result.value
            is ApiResult.Failure -> Unit
        }
        when (val result = api.listStudyGroups()) {
            is ApiResult.Ok -> {
                groups = result.value
                groupsError = ""
            }
            is ApiResult.Failure -> groupsError = result.message
        }
        when (val result = api.listTeacherInvites()) {
            is ApiResult.Ok -> invites = result.value
            is ApiResult.Failure -> Unit
        }
    }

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
            if (showBack) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Назад", tint = Color(0xFF0F172A))
                }
            }
            Text(
                text = "Настройки",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF0F172A),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SettingsSection(title = "АККАУНТ") {
                val phone = account?.phone?.takeIf { it.isNotBlank() }
                val email = account?.email?.takeIf { it.isNotBlank() }
                val plan = usage?.planName?.takeIf { it.isNotBlank() } ?: planLabel(account?.currentTariff)
                val freePlan = plan == "Бесплатный" || plan == "—"
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .background(Color(0xFFEEF2FF), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Person,
                            contentDescription = null,
                            tint = Color(0xFF4338CA),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                phone?.let(::formatPhone) ?: email ?: "Загружаем данные…",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .background(
                                        if (freePlan) Color(0xFFF1F5F9) else Color(0xFFEEF2FF),
                                        RoundedCornerShape(50),
                                    )
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    plan,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (freePlan) Color(0xFF475569) else Color(0xFF4338CA),
                                )
                            }
                        }
                        Text(
                            when {
                                phone != null && email != null -> email
                                phone != null -> "Email не привязан"
                                email != null -> "Телефон не привязан"
                                else -> " "
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                SettingDivider()
                SettingRow(
                    icon = Icons.Filled.Lock,
                    title = "Сменить пароль",
                    subtitle = "Текущий и новый пароль",
                    onClick = { changePasswordOpen = true },
                )
                SettingDivider()
                SettingRow(
                    icon = Icons.Filled.Person,
                    title = "Имя в группах",
                    subtitle = account?.displayName?.takeIf { it.isNotBlank() }
                        ?: "Не задано — покажем телефон",
                    onClick = {
                        displayName = account?.displayName.orEmpty()
                        displayNameError = ""
                        showDisplayName = true
                    },
                    trailing = { Chevron() },
                )
            }

            SettingsSection(title = "СООБЩЕНИЯ") {
                SettingRow(
                    icon = Icons.Filled.Notifications,
                    title = "Уведомления",
                    subtitle = "Платежи и обновления",
                    onClick = onOpenNotifications,
                )
                SettingDivider()
                SettingRow(
                    icon = Icons.Filled.Phone,
                    title = "Поддержка",
                    subtitle = "Вопросы и проблемы",
                    onClick = onOpenSupport,
                    trailing = { Chevron() },
                )
            }

            SettingsSection(title = "ДРУЗЬЯ") {
                SettingRow(
                    icon = Icons.Filled.PersonAdd,
                    title = "Пригласить в приложение",
                    subtitle = "Ссылка и QR на RuStore",
                    onClick = { showInviteApp = true },
                    trailing = { Chevron() },
                )
            }

            SettingsSection(title = "МИКРОФОН") {
                SettingRow(
                    icon = Icons.Filled.Info,
                    title = "Максимальная длина записи",
                    subtitle = "$maxRecordingMinutes мин",
                    onClick = { showLimitDialog = true },
                    trailing = { Chevron() },
                )
                SettingDivider()
                SettingRow(
                    icon = Icons.Filled.Mic,
                    title = "Режим",
                    subtitle = if (farLecturerMode) "Дальний лектор" else "Обычный микрофон",
                    onClick = { showMicModeDialog = true },
                    trailing = { Chevron() },
                )
                SettingDivider()
                SettingRow(
                    icon = Icons.Filled.SettingsVoice,
                    title = "Акустика",
                    subtitle = environmentProfile.labelRu(),
                    onClick = { showAcousticDialog = true },
                    trailing = { Chevron() },
                )
                SettingDivider()
                ToggleRow(
                    icon = Icons.Filled.Phone,
                    title = "Автопауза",
                    subtitle = "При входящем звонке запись ставится на паузу",
                    checked = pauseOnInterruptions,
                    onCheckedChange = onSetPauseOnInterruptions,
                )
            }

            SettingsSection(title = "АУДИО") {
                ToggleRow(
                    icon = Icons.Filled.Headphones,
                    title = "Пауза при переходе",
                    subtitle = "Останавливать аудио при уходе с вкладки «Аудио»",
                    checked = pauseAudioOnLeave,
                    onCheckedChange = onSetPauseAudioOnLeave,
                )
                SettingDivider()
                SettingRow(
                    icon = Icons.Filled.Info,
                    title = "Хранение аудио",
                    subtitle = "$audioRetentionDays дней",
                    onClick = { showRetentionDialog = true },
                    trailing = { Chevron() },
                )
                SettingDivider()
                SettingRow(
                    icon = Icons.Filled.Info,
                    title = "Лимит аудио на устройстве",
                    subtitle = "$audioStorageLimitGb ГБ",
                    onClick = { showStorageLimitDialog = true },
                    trailing = { Chevron() },
                )
                SettingDivider()
                SettingRow(
                    icon = Icons.Filled.DeleteForever,
                    title = "Удалить аудио с устройства",
                    subtitle = "Конспекты и транскрипты останутся",
                    onClick = { clearAudioConfirm = true },
                    trailing = { Chevron() },
                )
            }

            SettingsSection(title = "РАСПОЗНАВАНИЕ") {
                SettingRow(
                    icon = Icons.Filled.Language,
                    title = "Язык лекции",
                    subtitle = recognitionLanguage.label,
                    onClick = { showLanguageDialog = true },
                    trailing = { Chevron() },
                )
            }

            SettingsSection(title = "ПОДПИСКА") {
                SettingRow(
                    icon = Icons.Filled.Info,
                    title = "Тарифы и лимиты",
                    subtitle = "Сменить тариф, докупить часы",
                    onClick = onOpenPlans,
                )
            }

            SettingsSection(title = "ДОКУМЕНТЫ") {
                SettingRow(
                    icon = Icons.Filled.Info,
                    title = "Правовая информация",
                    subtitle = "Политика, согласие, условия использования",
                    onClick = onOpenLegal,
                )
            }

            SettingsSection(title = "СЕССИЯ") {
                SettingRow(
                    icon = Icons.Filled.Logout,
                    title = "Выйти из аккаунта",
                    subtitle = "Потребуется снова ввести пароль",
                    tint = Color(0xFFDC2626),
                    onClick = { logoutConfirm = true },
                )
                SettingDivider()
                SettingRow(
                    icon = Icons.Filled.DeleteForever,
                    title = "Удалить аккаунт",
                    subtitle = "Удалить данные и выйти навсегда",
                    tint = Color(0xFFDC2626),
                    onClick = {
                        deletePassword = ""
                        deleteError = ""
                        deleteDialog = true
                    },
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = Color(0xFF64748B))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("QueryDoc", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Версия ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF64748B),
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showMicModeDialog) {
        ChoiceDialog(
            title = "Режим микрофона",
            options = listOf("Обычный микрофон", "Дальний лектор"),
            selectedIndex = if (farLecturerMode) 1 else 0,
            onSelect = { index ->
                showMicModeDialog = false
                if ((index == 1) != farLecturerMode) onToggleFarLecturerMode()
            },
            onDismiss = { showMicModeDialog = false },
        )
    }

    if (showAcousticDialog) {
        ChoiceDialog(
            title = "Акустика",
            options = EnvironmentProfile.entries.map { it.labelRu() },
            selectedIndex = EnvironmentProfile.entries.indexOf(environmentProfile),
            onSelect = { index ->
                showAcousticDialog = false
                onSetEnvironmentProfile(EnvironmentProfile.entries[index])
            },
            onDismiss = { showAcousticDialog = false },
        )
    }

    if (showLanguageDialog) {
        ChoiceDialog(
            title = "Язык распознавания",
            options = RecognitionLanguage.entries.map { it.label },
            selectedIndex = RecognitionLanguage.entries.indexOf(recognitionLanguage),
            onSelect = { index ->
                showLanguageDialog = false
                onSetRecognitionLanguage(RecognitionLanguage.entries[index])
            },
            onDismiss = { showLanguageDialog = false },
        )
    }

    if (showLimitDialog) {
        val options = listOf(30, 60, 90, 120)
        ChoiceDialog(
            title = "Максимальная длина записи",
            options = options.map { "$it минут" },
            selectedIndex = options.indexOf(maxRecordingMinutes).coerceAtLeast(0),
            onSelect = { index ->
                showLimitDialog = false
                onSetMaxRecordingMinutes(options[index])
            },
            onDismiss = { showLimitDialog = false },
        )
    }

    if (showRetentionDialog) {
        val effectiveStorageDays = usage?.storageDays ?: storageDays
        val options = com.querydoc.lecturerecorder.recording.AudioStorageStore.retentionOptions(effectiveStorageDays)
        ChoiceDialog(
            title = "Сколько хранить аудио",
            options = options.map { "$it дней" },
            selectedIndex = options.indexOf(audioRetentionDays).coerceAtLeast(0),
            onSelect = { index ->
                showRetentionDialog = false
                onSetAudioRetentionDays(options[index])
            },
            onDismiss = { showRetentionDialog = false },
        )
    }

    if (showStorageLimitDialog) {
        val options = listOf(1, 2, 4, 8)
        ChoiceDialog(
            title = "Лимит аудио на устройстве",
            options = options.map { "$it ГБ" },
            selectedIndex = options.indexOf(audioStorageLimitGb).coerceAtLeast(0),
            onSelect = { index ->
                showStorageLimitDialog = false
                onSetAudioStorageLimitGb(options[index])
            },
            onDismiss = { showStorageLimitDialog = false },
        )
    }

    if (clearAudioConfirm) {
        AlertDialog(
            onDismissRequest = { clearAudioConfirm = false },
            title = { Text("Удалить аудио с устройства?") },
            text = { Text("Локальные аудиофайлы будут удалены. Конспекты и транскрипты останутся, аудио можно будет скачать из облака, если срок хранения не истёк.") },
            confirmButton = {
                TextButton(onClick = {
                    clearAudioConfirm = false
                    onClearLocalAudio()
                }) { Text("Удалить", color = Color(0xFFDC2626)) }
            },
            dismissButton = {
                TextButton(onClick = { clearAudioConfirm = false }) { Text("Отмена") }
            },
        )
    }

    if (logoutConfirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { logoutConfirm = false },
            title = { Text("Выйти из аккаунта?") },
            text = { Text("Локальные записи останутся на устройстве. Для новой загрузки понадобится войти снова.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    logoutConfirm = false
                    onLogout()
                }) { Text("Выйти", color = Color(0xFFDC2626)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { logoutConfirm = false }) { Text("Отмена") }
            },
        )
    }

    if (showDisplayName) {
        AlertDialog(
            onDismissRequest = { if (!displayNameBusy) showDisplayName = false },
            title = { Text("Имя в группах") },
            text = {
                Column {
                    Text(
                        "Так вас увидят участники групп. Телефон останется маскированным — видны только 4 последние цифры.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF64748B),
                    )
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = {
                            displayName = it.take(40)
                            displayNameError = ""
                        },
                        singleLine = true,
                        label = { Text("Имя или никнейм") },
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .fillMaxWidth(),
                    )
                    if (displayNameError.isNotBlank()) {
                        Text(
                            displayNameError,
                            color = Color(0xFFB91C1C),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !displayNameBusy && displayName.trim().length != 1,
                    onClick = {
                        displayNameBusy = true
                        displayNameError = ""
                        scope.launch {
                            when (val result = api.updateDisplayName(displayName)) {
                                is ApiResult.Ok -> {
                                    account = account?.copy(displayName = result.value)
                                    showDisplayName = false
                                }
                                is ApiResult.Failure -> displayNameError = result.message
                            }
                            displayNameBusy = false
                        }
                    },
                ) { Text(if (displayNameBusy) "Сохраняем…" else "Сохранить") }
            },
            dismissButton = {
                TextButton(enabled = !displayNameBusy, onClick = { showDisplayName = false }) { Text("Отмена") }
            },
        )
    }

    if (showInviteApp) {
        AlertDialog(
            onDismissRequest = { showInviteApp = false },
            title = { Text("Пригласить друзей") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "Покажите QR-код или отправьте ссылку — друг откроет QueryDoc в RuStore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF64748B),
                    )
                    QrCodeImage(
                        content = AppLinks.RUSTORE,
                        size = 220.dp,
                        modifier = Modifier.padding(top = 14.dp),
                    )
                    Text(
                        "Наведите камеру на QR-код",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF64748B),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        AppLinks.RUSTORE,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF4338CA),
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            "QueryDoc — запись лекций и конспекты: ${AppLinks.RUSTORE}",
                        )
                    }
                    context.startActivity(Intent.createChooser(send, "Пригласить в QueryDoc"))
                }) { Text("Поделиться") }
            },
            dismissButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(AppLinks.RUSTORE))
                    Toast.makeText(context, "Ссылка скопирована", Toast.LENGTH_SHORT).show()
                    showInviteApp = false
                }) { Text("Копировать") }
            },
        )
    }

    if (showGroupDialog) {
        AlertDialog(
            onDismissRequest = { if (!groupBusy) showGroupDialog = false },
            title = { Text("Присоединиться к группе") },
            text = {
                Column {
                    Text("Введите код, который выдал преподаватель.")
                    Text(
                        "Преподаватель увидит количество ваших конспектов и статистику проверок, но не содержимое лекций.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF64748B),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = groupCode,
                        onValueChange = { groupCode = it.uppercase().take(8) },
                        singleLine = true,
                        label = { Text("Код группы") },
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    if (groupError.isNotBlank()) {
                        Text(groupError, color = Color(0xFFB91C1C), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = groupCode.isNotBlank() && !groupBusy,
                    onClick = {
                        groupBusy = true
                        scope.launch {
                            when (val result = api.joinStudyGroup(groupCode)) {
                                is ApiResult.Ok -> {
                                    groups = (groups + result.value).distinctBy { it.id }
                                    showGroupDialog = false
                                }
                                is ApiResult.Failure -> groupError = result.message
                            }
                            groupBusy = false
                        }
                    },
                ) { Text(if (groupBusy) "Входим…" else "Войти") }
            },
            dismissButton = { TextButton(enabled = !groupBusy, onClick = { showGroupDialog = false }) { Text("Отмена") } },
        )
    }

    if (showCreateGroupDialog) {
        AlertDialog(
            onDismissRequest = { if (!groupCreateBusy) showCreateGroupDialog = false },
            title = { Text("Создать группу") },
            text = {
                Column {
                    Text("Студенты вступят по коду. Создавать группы может преподаватель на платном тарифе.")
                    androidx.compose.material3.OutlinedTextField(
                        value = groupName,
                        onValueChange = {
                            groupName = it.take(60)
                            groupCreateError = ""
                        },
                        singleLine = true,
                        label = { Text("Название группы") },
                        modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                    )
                    if (groupCreateError.isNotBlank()) {
                        Text(
                            groupCreateError,
                            color = Color(0xFFB91C1C),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = groupName.isNotBlank() && !groupCreateBusy,
                    onClick = {
                        groupCreateBusy = true
                        groupCreateError = ""
                        scope.launch {
                            when (val result = api.createStudyGroup(groupName)) {
                                is ApiResult.Ok -> {
                                    groups = (groups + result.value).distinctBy { it.id }
                                    showCreateGroupDialog = false
                                    groupsError = ""
                                }
                                is ApiResult.Failure -> groupCreateError = result.message
                            }
                            groupCreateBusy = false
                        }
                    },
                ) { Text(if (groupCreateBusy) "Создаём…" else "Создать") }
            },
            dismissButton = {
                TextButton(enabled = !groupCreateBusy, onClick = { showCreateGroupDialog = false }) { Text("Отмена") }
            },
        )
    }

    if (deleteDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!deleteBusy) deleteDialog = false },
            title = { Text("Удалить аккаунт?") },
            text = {
                Column {
                    Text("Будут удалены конспекты, аудио, транскрипты и настройки. Действие необратимо.")
                    androidx.compose.material3.OutlinedTextField(
                        value = deletePassword,
                        onValueChange = { deletePassword = it },
                        singleLine = true,
                        label = { Text("Пароль") },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    )
                    if (deleteError.isNotBlank()) {
                        Text(deleteError, color = Color(0xFFDC2626), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !deleteBusy && deletePassword.isNotBlank(),
                    onClick = {
                        deleteBusy = true
                        deleteError = ""
                        // deletion is handled by the caller through the API callback below
                        onDeleteAccount(deletePassword) { success, message ->
                            deleteBusy = false
                            if (success) {
                                deleteDialog = false
                                onLogout()
                            } else {
                                deleteError = message
                            }
                        }
                    },
                ) { Text(if (deleteBusy) "Удаляем…" else "Удалить", color = Color(0xFFDC2626)) }
            },
            dismissButton = {
                TextButton(onClick = { if (!deleteBusy) deleteDialog = false }) { Text("Отмена") }
            },
        )
    }

    if (changePasswordOpen) {
        ChangePasswordDialog(
            api = api,
            onDismiss = { changePasswordOpen = false },
            onForgotPassword = {
                changePasswordOpen = false
                onLogout()
            },
        )
    }
}

@Composable
private fun UsageRow(label: String, used: Int, limit: Int, unit: String) {
    val fraction = if (limit > 0) (used.toFloat() / limit.toFloat()).coerceIn(0f, 1f) else 0f
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF334155))
            Text(
                "$used / $limit${if (unit.isNotBlank()) " $unit" else ""}",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF64748B),
            )
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().padding(top = 5.dp).height(4.dp),
            color = if (fraction > 0.9f) Color(0xFFDC2626) else Color(0xFF4338CA),
            trackColor = Color(0xFFE2E8F0),
        )
    }
}

@Composable
private fun StorageUsageRow(usedBytes: Long, limitBytes: Long) {
    val fraction = if (limitBytes > 0) (usedBytes.toFloat() / limitBytes.toFloat()).coerceIn(0f, 1f) else 0f
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Хранилище S3", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF334155))
            Text(
                "${formatStorageBytes(usedBytes)} / ${formatStorageBytes(limitBytes)}",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF64748B),
            )
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().padding(top = 5.dp).height(4.dp),
            color = if (fraction > 0.9f) Color(0xFFDC2626) else Color(0xFF4338CA),
            trackColor = Color(0xFFE2E8F0),
        )
    }
}

private fun formatStorageBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 ГБ"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) String.format("%.1f ГБ", gb) else "${bytes / (1024 * 1024)} МБ"
}

@Composable
private fun UsageDivider() {
    Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(Color(0xFFF1F5F9)))
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            color = Color(0xFF64748B),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 6.dp),
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Column { content() }
        }
    }
}

@Composable
private fun ChoiceDialog(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEachIndexed { index, label ->
                    RadioRow(
                        title = label,
                        selected = index == selectedIndex,
                        onClick = { onSelect(index) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        },
    )
}

@Composable
private fun InviteRow(
    invite: TeacherInviteSummary,
    busy: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Filled.Email,
                contentDescription = null,
                tint = Color(0xFF4338CA),
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    invite.subjectName.ifBlank { "Предмет" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFF0F172A),
                )
                Text(
                    listOfNotNull(
                        invite.groupName.ifBlank { "Группа" },
                        invite.message.takeIf { it.isNotBlank() },
                        "приглашение преподавателя",
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF64748B),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onAccept,
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4338CA)),
                modifier = Modifier.weight(1f),
            ) {
                Text(if (busy) "Подождите…" else "Принять")
            }
            OutlinedButton(
                onClick = onDecline,
                enabled = !busy,
                modifier = Modifier.weight(1f),
            ) {
                Text("Отклонить")
            }
        }
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color = Color(0xFF4338CA),
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (tint == Color(0xFFDC2626)) tint else Color(0xFF0F172A))
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))
            }
        }
        trailing?.invoke()
    }
}

@Composable
private fun SettingsLabelRow(icon: ImageVector, title: String, subtitle: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color(0xFF4338CA), modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Color(0xFF0F172A))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))
        }
    }
}

@Composable
private fun RadioRow(title: String, subtitle: String? = null, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) Color(0xFF4338CA) else Color(0xFF334155),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
            }
        }
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = Color(0xFF4338CA), modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color(0xFF4338CA), modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Color(0xFF0F172A))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 50.dp)
            .height(1.dp)
            .background(Color(0xFFF1F5F9)),
    )
}

@Composable
private fun CheckMark() {
    Icon(Icons.Filled.Check, contentDescription = null, tint = Color(0xFF4338CA), modifier = Modifier.size(20.dp))
}

@Composable
private fun Chevron() {
    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(20.dp))

}


private fun planLabel(plan: String?): String = when (plan) {
    "student" -> "Студенческий"
    "basic" -> "Базовый"
    "pro" -> "Профессиональный"
    "free" -> "Бесплатный"
    null, "" -> "—"
    else -> plan
}


private fun formatPhone(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    return if (digits.length == 11 && (digits.startsWith("7") || digits.startsWith("8"))) {
        "+7 ${digits.substring(1, 4)} ${digits.substring(4, 7)}-${digits.substring(7, 9)}-${digits.substring(9, 11)}"
    } else {
        raw
    }
}
