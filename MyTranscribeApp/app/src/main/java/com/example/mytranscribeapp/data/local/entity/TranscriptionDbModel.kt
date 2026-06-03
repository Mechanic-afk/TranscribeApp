package com.example.mytranscribeapp.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transcription",
    foreignKeys = [
        ForeignKey(
            entity = TranscribedAudioDbModel::class,
            parentColumns = ["id"],
            childColumns = ["audioId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("audioId")],
)
data class TranscriptionDbModel(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val audioId: Int,
    val languageCode: String,
    val translationLanguageCode: String?,
)
