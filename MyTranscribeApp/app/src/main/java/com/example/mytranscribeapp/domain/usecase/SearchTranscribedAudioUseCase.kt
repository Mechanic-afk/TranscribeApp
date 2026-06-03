package com.example.mytranscribeapp.domain.usecase

import com.example.mytranscribeapp.domain.entity.TranscribedAudio
import com.example.mytranscribeapp.domain.repository.TranscriptionRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class SearchTranscribedAudioUseCase @Inject constructor(
    private val repository: TranscriptionRepository,
) {
    operator fun invoke(query: String): Flow<List<TranscribedAudio>> =
        repository.searchTranscribedAudio(query)
}
