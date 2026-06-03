package com.example.mytranscribeapp.domain.usecase

import com.example.mytranscribeapp.domain.entity.TranscribedAudio
import com.example.mytranscribeapp.domain.repository.TranscriptionRepository
import javax.inject.Inject

class SaveTranscribedAudioUseCase @Inject constructor(
    private val repository: TranscriptionRepository,
) {
    suspend operator fun invoke(transcribedAudio: TranscribedAudio) {
        repository.saveTranscribedAudio(transcribedAudio)
    }
}
