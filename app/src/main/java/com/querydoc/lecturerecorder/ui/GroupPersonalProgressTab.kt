package com.querydoc.lecturerecorder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.querydoc.lecturerecorder.data.remote.ApiClient
import com.querydoc.lecturerecorder.data.remote.ApiResult
import com.querydoc.lecturerecorder.data.remote.GroupPersonalProgress
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private val PersonalInk = Color(0xFF0F172A)
private val PersonalMuted = Color(0xFF64748B)
private val PersonalAccent = Color(0xFF4338CA)
private val PersonalPaper = Color(0xFFFFFFFF)
private val PersonalCanvas = Color(0xFFF4F6FB)
private val PersonalOk = Color(0xFF047857)
private val PersonalBad = Color(0xFFB91C1C)

/** Личный прогресс студента в группе: ответы по предметам и последние проверки. */
@Composable
fun GroupPersonalProgressTab(api: ApiClient, groupId: String) {
    var progress by remember { mutableStateOf<GroupPersonalProgress?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        loading = true
        when (val result = api.groupPersonalProgress(groupId)) {
            is ApiResult.Ok -> {
                progress = result.value
                error = ""
            }
            is ApiResult.Failure -> error = result.message
        }
        loading = false
    }

    LaunchedEffect(groupId) { load() }

    Box(modifier = Modifier.fillMaxSize().background(PersonalCanvas)) {
        when {
            loading && progress == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = PersonalAccent)
            }

            error.isNotBlank() && progress == null -> Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(error, color = PersonalBad, style = MaterialTheme.typography.bodyMedium)
                Button(
                    onClick = { scope.launch { load() } },
                    modifier = Modifier.padding(top = 12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PersonalAccent),
                ) { Text("Повторить") }
            }

            else -> {
                val data = progress
                if (data == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Не удалось загрузить прогресс", color = PersonalMuted)
                    }
                } else if (data.attempts == 0) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            "Пока нет ответов",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PersonalInk,
                        )
                        Text(
                            "Откройте материал группы и нажмите «Пройти проверку». Результаты появятся здесь.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PersonalMuted,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PersonalTile("Ответов", data.attempts.toString(), Modifier.weight(1f))
                                PersonalTile("Точность", "${data.accuracy}%", Modifier.weight(1f))
                                PersonalTile("Точно", data.exactAttempts.toString(), Modifier.weight(1f))
                                PersonalTile("По названию", data.legacyAttempts.toString(), Modifier.weight(1f))
                            }
                        }

                        if (data.subjects.isNotEmpty()) {
                            item {
                                Text(
                                    "По предметам",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PersonalInk,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                            items(data.subjects, key = { it.groupSubjectId }) { subject ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = PersonalPaper),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                subject.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = PersonalInk,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                if (subject.legacyAttempts > 0) {
                                                    "точно ${subject.exactAttempts} · по названию ${subject.legacyAttempts}"
                                                } else {
                                                    "точно ${subject.exactAttempts}"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PersonalMuted,
                                            )
                                        }
                                        Text(
                                            "${subject.accuracy}%",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = PersonalAccent,
                                        )
                                    }
                                }
                            }
                        }

                        if (data.recent.isNotEmpty()) {
                            item {
                                Text(
                                    "Последние ответы",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PersonalInk,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                            items(data.recent, key = { "${it.createdAt ?: "attempt"}-${it.conspectTitle}" }) { attempt ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = PersonalPaper),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            attempt.conspectTitle.ifBlank { attempt.subjectName.ifBlank { "Проверка" } },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = PersonalInk,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            listOfNotNull(
                                                attempt.subjectName.takeIf { it.isNotBlank() },
                                                attempt.createdAt?.let { personalDate(it) },
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PersonalMuted,
                                        )
                                        Text(
                                            if (attempt.correct) "Верно" else "Неверно",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (attempt.correct) PersonalOk else PersonalBad,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                        Spacer(Modifier.padding(top = 2.dp))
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

@Composable
private fun PersonalTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = PersonalPaper),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = PersonalMuted, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PersonalInk)
        }
    }
}

private fun personalDate(value: String): String = runCatching {
    val instant = Instant.parse(value)
    DateTimeFormatter.ofPattern("d MMMM, HH:mm", java.util.Locale("ru"))
        .withZone(ZoneId.systemDefault())
        .format(instant)
}.getOrElse { "" }
