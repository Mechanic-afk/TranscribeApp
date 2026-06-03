package com.example.mytranscribeapp.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "segment",
    foreignKeys = [
        ForeignKey(
            entity = TranscriptionDbModel::class,
            parentColumns = ["id"],
            childColumns = ["transcriptionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("transcriptionId")],
)
data class SegmentDbModel(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val transcriptionId: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val translatedText: String?,
)
