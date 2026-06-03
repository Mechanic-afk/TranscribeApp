package com.example.mytranscribeapp.data.mapper

import com.example.mytranscribeapp.data.local.entity.TranscriptionDbModel
import com.example.mytranscribeapp.data.remote.TranscriptionDto
import com.example.mytranscribeapp.domain.entity.Segment
import com.example.mytranscribeapp.domain.entity.Transcription
import com.example.mytranscribeapp.domain.entity.TranslationLanguage

fun Transcription.toDbModel(audioId: Int) = TranscriptionDbModel(
    id = id,
    audioId = audioId,
    languageCode = language,
    translationLanguageCode = translationLanguage?.code,
)

fun TranscriptionDbModel.toDomain(segments: List<Segment>) = Transcription(
    id = id,
    language = languageCode,

    translationLanguage = translationLanguageCode?.let { code ->
        TranslationLanguage.entries.firstOrNull { it.code == code }
    },
    segments = segments,
)

fun TranscriptionDto.toDomain(): Transcription = Transcription(
    id = 0,
    language = this.language,
    translationLanguage = null,
    segments = this.segments.toDomain(),
)

fun Double.toMilliseconds(): Long = (this * 1000).toLong()
