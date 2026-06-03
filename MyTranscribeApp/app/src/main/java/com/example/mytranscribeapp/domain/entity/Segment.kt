package com.example.mytranscribeapp.domain.entity

data class Segment(
    val id: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val translatedText: String?,
)
