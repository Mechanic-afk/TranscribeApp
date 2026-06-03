package com.example.mytranscribeapp.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.mytranscribeapp.data.local.entity.TranscribedAudioDbModel
import kotlinx.coroutines.flow.Flow

@Dao
interface TranscribedAudioDao {

    @Insert
    suspend fun insert(transcribedAudio: TranscribedAudioDbModel): Long

    @Query("DELETE FROM transcribed_audio WHERE id = :transcribedAudioId")
    suspend fun deleteById(transcribedAudioId: Int)

    // LEFT JOIN добавлен чтобы Room инвалидировал поток при правках в дочерних таблицах.
    @Query(
        """
            SELECT transcribed_audio.* FROM transcribed_audio
            LEFT JOIN transcription ON transcription.audioId = transcribed_audio.id
            LEFT JOIN segment ON segment.transcriptionId = transcription.id
            GROUP BY transcribed_audio.id
            ORDER BY transcribed_audio.id DESC
            """,
    )
    fun getAllTranscribedAudio(): Flow<List<TranscribedAudioDbModel>>

    @Query(
        """
            SELECT transcribed_audio.* FROM transcribed_audio
            LEFT JOIN transcription ON transcription.audioId = transcribed_audio.id
            LEFT JOIN segment ON segment.transcriptionId = transcription.id
            WHERE transcribed_audio.title LIKE '%' || :query || '%'
               OR transcribed_audio.author LIKE '%' || :query || '%'
            GROUP BY transcribed_audio.id
            ORDER BY transcribed_audio.id DESC
            """,
    )
    fun searchTranscribedAudio(query: String): Flow<List<TranscribedAudioDbModel>>

    @Query("SELECT * FROM transcribed_audio WHERE id = :transcribedAudioId")
    suspend fun getTranscribedAudioById(transcribedAudioId: Int): TranscribedAudioDbModel?
}
