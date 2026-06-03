package com.example.mytranscribeapp.domain.entity

data class TranscribedAudio(
    val id: Int,
    val audioFileUri: String,
    val coverUri: String?,
    val title: String,
    val author: String,
    val duration: Long,
    val transcription: Transcription,
)
