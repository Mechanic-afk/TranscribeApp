package com.example.mytranscribeapp.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TranslateRequestDto(
    @SerialName("segments") val segments: List<String>,
    @SerialName("source_language") val sourceLanguage: String,
    @SerialName("target_language") val targetLanguage: String,
)

@Serializable
data class TranslateResponseDto(
    @SerialName("translated_segments") val translatedSegments: List<String>,
)
