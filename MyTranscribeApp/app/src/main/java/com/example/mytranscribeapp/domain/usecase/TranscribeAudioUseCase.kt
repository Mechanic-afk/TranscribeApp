package com.example.mytranscribeapp.domain.usecase

import com.example.mytranscribeapp.domain.entity.TranscribedAudio
import com.example.mytranscribeapp.domain.repository.TranscriptionRepository
import javax.inject.Inject

class TranscribeAudioUseCase @Inject constructor(private val repository: TranscriptionRepository) {
    suspend operator fun invoke(audioFileUri: String, separateVocals: Boolean): TranscribedAudio =
        repository.transcribeAudio(audioFileUri, separateVocals)
}
