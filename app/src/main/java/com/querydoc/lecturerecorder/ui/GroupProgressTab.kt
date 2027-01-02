package com.querydoc.lecturerecorder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.querydoc.lecturerecorder.data.remote.ApiClient
import com.querydoc.lecturerecorder.data.remote.ApiResult
import com.querydoc.lecturerecorder.data.remote.GroupMemberProgress
import com.querydoc.lecturerecorder.data.remote.GroupProgress
import com.querydoc.lecturerecorder.data.remote.GroupSubjectSummary
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

private val ProgressInk = Color(0xFF0F172A)
private val ProgressMuted = Color(0xFF64748B)
private val ProgressAccent = Color(0xFF4338CA)
private val ProgressPaper = Color(0xFFFFFFFF)
private val ProgressCanvas = Color(0xFFF4F6FB)
private val OkColor = Color(0xFF047857)
private val WarnColor = Color(0xFFB45309)
private val BadColor = Color(0xFFB91C1C)

/**
 * Люди группы: преподаватели и студенты, их предметы и учебный прогресс.
 *
 * Полный состав доступен владельцу и преподавателям; студент видит только
 * собственный прогресс, чтобы не раскрывать список других участников.
 */
@Composable
fun GroupProgressTab(
    api: ApiClient,
    groupId: String,
    subjects: List<GroupSubjectSummary> = emptyList(),
) {
    var progress by remember { mutableStateOf<GroupProgress?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val teacherRows = remember(subjects) {
        subjects.flatMap { subject ->
            val rows = if (subject.teachers.isNotEmpty()) {
                subject.teachers.map { it.userId to it.name }
            } else if (subject.teacherUserId.isNotBlank()) {
                listOf(subject.teacherUserId to subject.teacherName)
            } else {
                emptyList()
            }
            rows.map { (teacherId, teacherName) -> Triple(teacherId, teacherName, subject.name) }
        }.groupBy { it.first }.map { (teacherId, rows) ->
            TeacherRoster(
                id = teacherId,
                name = rows.firstOrNull()?.second?.ifBlank { "Преподаватель" } ?: "Преподаватель",
                subjects = rows.map { it.third }.filter { it.isNotBlank() }.distinct(),
            )
        }.sortedBy { it.name.lowercase() }
    }

    suspend fun load() {
        loading = true
        when (val result = api.teacherGroupProgress(groupId)) {
            is ApiResult.Ok -> {
                progress = result.value
                error = ""
            }
            is ApiResult.Failure -> error = result.message
        }
        loading = false
    }

    LaunchedEffect(groupId) { load() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ProgressCanvas),
    ) {
        when {
            loading && progress == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ProgressAccent)
            }

            error.isNotBlank() && progress == null -> Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(error, color = BadColor, style = MaterialTheme.typography.bodyMedium)
                Button(
                    onClick = { scope.launch { load() } },
                    modifier = Modifier.padding(top = 12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ProgressAccent),
                ) { Text("Повторить") }
            }

            else -> {
                val data = progress
                if (data == null) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text("Нет данных о составе группы", color = ProgressMuted, style = MaterialTheme.typography.bodyMedium)
                        Button(
                            onClick = { scope.launch { load() } },
                            modifier = Modifier.padding(top = 12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ProgressAccent),
                        ) { Text("Повторить") }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 8.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            SummaryRow(data)
                        }
                        item {
                            RosterSectionHeader("Преподаватели", teacherRows.size)
                        }
                        if (teacherRows.isEmpty()) {
                            item {
                                EmptyRoster("Преподаватели не назначены. Добавьте их в разделе «Предметы».")
                            }
                        } else {
                            items(teacherRows, key = { "teacher_${it.id}" }) { teacher ->
                                TeacherRosterCard(teacher)
                            }
                        }
                        item {
                            RosterSectionHeader("Студенты", data.members.size)
                        }
                        if (data.members.isEmpty()) {
                            item {
                                EmptyRoster("Студентов пока нет. Они появятся после входа по коду или QR.")
                            }
                        } else {
                            items(data.members, key = { "member_${it.id}" }) { member ->
                                MemberCard(member)
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class TeacherRoster(
    val id: String,
    val name: String,
    val subjects: List<String>,
)

@Composable
private fun RosterSectionHeader(title: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = ProgressInk,
            modifier = Modifier.weight(1f),
        )
        Text(
            count.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = ProgressMuted,
        )
    }
}

@Composable
private fun EmptyRoster(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ProgressPaper),
    ) {
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = ProgressMuted,
            modifier = Modifier.padding(14.dp),
        )
    }
}

@Composable
private fun TeacherRosterCard(teacher: TeacherRoster) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ProgressPaper),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(Color(0xFFEEF2FF), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    teacher.name.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = ProgressAccent,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    teacher.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = ProgressInk,
                )
                Text(
                    if (teacher.subjects.isEmpty()) "Предмет не указан" else "Ведёт: ${teacher.subjects.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ProgressMuted,
                )
            }
        }
    }
}

@Composable
private fun SummaryRow(data: GroupProgress) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatTile("Активных", data.activeStudents.toString(), Modifier.weight(1f))
        StatTile("Средняя точность", "${data.averageAccuracy}%", Modifier.weight(1f))
        StatTile("Конспектов", data.totalConspects.toString(), Modifier.weight(1f))
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxHeight(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = ProgressPaper),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = ProgressMuted)
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = ProgressInk,
            )
        }
    }
}

@Composable
private fun MemberCard(member: GroupMemberProgress) {
    val tone = readinessTone(member.readiness)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ProgressPaper),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        member.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ProgressInk,
                    )
                    Text(
                        "${member.accuracy}% точность · ${member.attempts} ответов",
                        style = MaterialTheme.typography.bodySmall,
                        color = ProgressMuted,
                    )
                }
                Text(
                    readinessLabel(member.readiness),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tone,
                    modifier = Modifier
                        .background(tone.copy(alpha = 0.12f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            Text(
                activityLabel(member.lastActivity),
                style = MaterialTheme.typography.labelSmall,
                color = ProgressMuted,
                modifier = Modifier.padding(top = 8.dp),
            )

            if (member.weakSubjects.isNotEmpty()) {
                Text(
                    "Слабые темы",
                    style = MaterialTheme.typography.labelSmall,
                    color = ProgressMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
                member.weakSubjects.take(3).forEach { (name, accuracy) ->
                    Text(
                        "• $name — $accuracy%",
                        style = MaterialTheme.typography.bodySmall,
                        color = BadColor,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

private fun readinessTone(readiness: String): Color = when (readiness) {
    "высокая" -> OkColor
    "средняя" -> WarnColor
    "низкая" -> BadColor
    else -> ProgressMuted
}

private fun readinessLabel(readiness: String): String = when (readiness) {
    "высокая" -> "В норме"
    "средняя" -> "Средне"
    "низкая" -> "Отстаёт"
    else -> "Мало данных"
}

/** «Сегодня», «3 дня назад», «12 ноября». */
private fun activityLabel(value: String?): String {
    if (value.isNullOrBlank()) return "Ещё не отвечал"
    return runCatching {
        val instant = Instant.parse(value)
        val days = ChronoUnit.DAYS.between(instant, Instant.now())
        when {
            days <= 0 -> "Активность сегодня"
            days == 1L -> "Был активен вчера"
            days < 7 -> "Не заходил $days дня"
            days < 30 -> "Не заходил ${days / 7} нед."
            else -> "Последняя активность: " +
                DateTimeFormatter.ofPattern("d MMMM", java.util.Locale("ru"))
                    .withZone(ZoneId.systemDefault())
                    .format(instant)
        }
    }.getOrElse { "Последняя активность неизвестна" }
}
