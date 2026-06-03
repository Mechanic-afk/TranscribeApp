package com.example.mytranscribeapp.data.mapper

import com.example.mytranscribeapp.data.local.entity.TranscribedAudioDbModel
import com.example.mytranscribeapp.domain.entity.TranscribedAudio
import com.example.mytranscribeapp.domain.entity.Transcription

fun TranscribedAudio.toDbModel() = TranscribedAudioDbModel(
    id = id,
    audioFileUri = audioFileUri,
    coverUri = coverUri,
    title = title,
    author = author,
    duration = duration,
)

fun TranscribedAudioDbModel.toDomain(transcription: Transcription) = TranscribedAudio(
    id = id,
    audioFileUri = audioFileUri,
    coverUri = coverUri,
    title = title,
    author = author,
    duration = duration,
    transcription = transcription,
)
