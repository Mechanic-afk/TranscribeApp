package com.example.mytranscribeapp.domain.usecase

import com.example.mytranscribeapp.domain.repository.TranscriptionRepository
import javax.inject.Inject

class DeleteTranscribedAudioUseCase @Inject constructor(
    private val repository: TranscriptionRepository,
) {
    suspend operator fun invoke(transcribedAudioId: Int) {
        repository.deleteTranscribedAudio(transcribedAudioId)
    }
}
