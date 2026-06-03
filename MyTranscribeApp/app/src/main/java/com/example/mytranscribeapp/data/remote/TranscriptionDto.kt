package com.example.mytranscribeapp.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TranscriptionDto(
    @SerialName("language") val language: String,
    @SerialName("segments") val segments: List<SegmentDto>,
)
