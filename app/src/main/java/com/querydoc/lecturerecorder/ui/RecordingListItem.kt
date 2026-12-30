package com.querydoc.lecturerecorder.ui

import com.querydoc.lecturerecorder.data.local.UploadStatus

data class RecordingListItem(
    val id: String,
    val title: String,
    val filePath: String,
    val chunkPaths: List<String>,
    val chunkDurationsMs: List<Long>,
    val durationMs: Long,
    val createdAtMs: Long = 0L,
    val createdAtLabel: String,
    val durationLabel: String,
    val status: UploadStatus,
    val stage: RecordingStage,
    val uploadedChunks: Int,
    val totalChunks: Int,
    val conspectStatus: String,
    val conspectSubject: String = "",
    val conspectCreatedAt: String,
    val conspectEtaSeconds: Long,
    val statusLabel: String,
    val deleteAfterLabel: String,
    val uploadedDurationMs: Long = 0L,
    val recognizedSeconds: Long = 0L
)
