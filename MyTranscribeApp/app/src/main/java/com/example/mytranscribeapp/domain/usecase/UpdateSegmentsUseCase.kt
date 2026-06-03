package com.example.mytranscribeapp.domain.usecase

import com.example.mytranscribeapp.domain.entity.Segment
import com.example.mytranscribeapp.domain.repository.TranscriptionRepository
import javax.inject.Inject

class UpdateSegmentsUseCase @Inject constructor(private val repository: TranscriptionRepository) {
    suspend operator fun invoke(transcriptionId: Int, segments: List<Segment>) {
        repository.updateSegments(transcriptionId, segments)
    }
}
