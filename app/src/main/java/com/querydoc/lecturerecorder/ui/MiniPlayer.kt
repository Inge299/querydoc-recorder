package com.querydoc.lecturerecorder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun MiniPlayer(
    state: RecorderUiState,
    onPlay: (String) -> Unit,
    onPause: (String) -> Unit,
    onStop: (String) -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentId = state.currentPlaybackItemId ?: return
    val item = state.recordings.firstOrNull { it.id == currentId }
    val duration = state.playbackDurationMs.coerceAtLeast(1L)
    val fraction = (state.playbackPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val isPlaying = state.isPlayingLocalAudio
    val isPaused = state.isPlaybackPaused
    var dragFraction by remember { mutableFloatStateOf(fraction) }
    var dragging by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.White,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Headphones,
                    contentDescription = null,
                    tint = Color(0xFF4338CA),
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item?.createdAtLabel ?: "Аудиозапись",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${when {
                            isPlaying -> "Воспроизведение"
                            isPaused -> "Пауза"
                            else -> "Аудио"
                        }} · ${formatMiniTime(state.playbackPositionMs)} / ${formatMiniTime(state.playbackDurationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B),
                    )
                }
                IconButton(
                    modifier = Modifier.size(36.dp),
                    onClick = {
                        if (isPlaying) onPause(currentId) else onPlay(currentId)
                    },
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Пауза" else "Продолжить",
                        tint = Color(0xFF0F172A),
                    )
                }
                IconButton(
                    modifier = Modifier.size(36.dp),
                    onClick = { onStop(currentId) },
                ) {
                    Icon(
                        imageVector = Icons.Filled.Stop,
                        contentDescription = "Остановить",
                        tint = Color(0xFF475569),
                    )
                }
            }
            Slider(
                value = if (dragging) dragFraction else fraction,
                onValueChange = {
                    dragging = true
                    dragFraction = it
                },
                onValueChangeFinished = {
                    dragging = false
                    onSeek(dragFraction)
                },
                valueRange = 0f..1f,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF4338CA),
                    activeTrackColor = Color(0xFF4338CA),
                    inactiveTrackColor = Color(0xFFE2E8F0),
                ),
            )
        }
    }
}

private fun formatMiniTime(ms: Long): String {
    val total = (ms.coerceAtLeast(0L) / 1000L)
    return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
}
