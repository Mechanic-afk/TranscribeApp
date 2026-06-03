package com.example.mytranscribeapp.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.mytranscribeapp.data.local.entity.TranscriptionDbModel

@Dao
interface TranscriptionDao {

    @Insert
    suspend fun insert(transcription: TranscriptionDbModel): Long

    @Update
    suspend fun update(transcription: TranscriptionDbModel)

    @Query("DELETE FROM transcription WHERE id = :transcriptionId")
    suspend fun delete(transcriptionId: Int)

    @Query("SELECT * FROM transcription WHERE id = :transcriptionId")
    suspend fun getTranscriptionById(transcriptionId: Int): TranscriptionDbModel

    @Query("SELECT * FROM transcription WHERE audioId = :audioId")
    suspend fun getTranscriptionByAudioId(audioId: Int): TranscriptionDbModel?
}
