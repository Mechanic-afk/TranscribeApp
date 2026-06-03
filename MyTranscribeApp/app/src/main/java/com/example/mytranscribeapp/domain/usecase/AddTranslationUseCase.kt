package com.example.mytranscribeapp.domain.usecase

import com.example.mytranscribeapp.domain.entity.TranslationLanguage
import com.example.mytranscribeapp.domain.repository.TranscriptionRepository
import javax.inject.Inject

class AddTranslationUseCase @Inject constructor(private val repository: TranscriptionRepository) {
    suspend operator fun invoke(transcriptionId: Int, language: TranslationLanguage) {
        repository.addTranslation(transcriptionId, language)
    }
}
