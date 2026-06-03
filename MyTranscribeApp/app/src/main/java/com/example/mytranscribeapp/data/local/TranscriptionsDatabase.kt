package com.example.mytranscribeapp.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.mytranscribeapp.data.local.dao.SegmentsDao
import com.example.mytranscribeapp.data.local.dao.TranscribedAudioDao
import com.example.mytranscribeapp.data.local.dao.TranscriptionDao
import com.example.mytranscribeapp.data.local.entity.SegmentDbModel
import com.example.mytranscribeapp.data.local.entity.TranscribedAudioDbModel
import com.example.mytranscribeapp.data.local.entity.TranscriptionDbModel

@Database(
    entities = [
        TranscribedAudioDbModel::class,
        TranscriptionDbModel::class,
        SegmentDbModel::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class TranscriptionsDatabase : RoomDatabase() {
    abstract fun transcribedAudioDao(): TranscribedAudioDao
    abstract fun transcriptionDao(): TranscriptionDao
    abstract fun segmentsDao(): SegmentsDao
}
