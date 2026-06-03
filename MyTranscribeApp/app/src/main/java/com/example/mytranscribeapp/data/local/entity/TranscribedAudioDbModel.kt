package com.example.mytranscribeapp.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(
    tableName = "transcribed_audio",
)
data class TranscribedAudioDbModel(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val audioFileUri: String,
    val coverUri: String?,
    val title: String,
    val author: String,
    val duration: Long,
)
