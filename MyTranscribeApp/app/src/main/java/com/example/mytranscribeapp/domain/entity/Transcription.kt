package com.example.mytranscribeapp.domain.entity

data class Transcription(
    val id: Int,
    val language: String,
    val translationLanguage: TranslationLanguage?,
    val segments: List<Segment>,
)
