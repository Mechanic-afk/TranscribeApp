package com.example.mytranscribeapp.domain.repository

import com.example.mytranscribeapp.domain.entity.Segment
import com.example.mytranscribeapp.domain.entity.TranscribedAudio
import com.example.mytranscribeapp.domain.entity.TranslationLanguage
import kotlinx.coroutines.flow.Flow

interface TranscriptionRepository {
    suspend fun transcribeAudio(audioFileUri: String, separateVocals: Boolean): TranscribedAudio
    suspend fun saveTranscribedAudio(transcribedAudio: TranscribedAudio)
    suspend fun deleteTranscribedAudio(transcribeAudioId: Int)
    fun getAllTranscribedAudio(): Flow<List<TranscribedAudio>>
    fun searchTranscribedAudio(query: String): Flow<List<TranscribedAudio>>

    suspend fun addTranslation(transcriptionId: Int, language: TranslationLanguage)
    suspend fun updateSegments(transcriptionId: Int, segments: List<Segment>)
}
