package com.example.mytranscribeapp.data.mapper

import com.example.mytranscribeapp.data.local.entity.SegmentDbModel
import com.example.mytranscribeapp.data.remote.SegmentDto
import com.example.mytranscribeapp.domain.entity.Segment

fun Segment.toDbModel(transcriptionId: Int) = SegmentDbModel(
    id = id,
    transcriptionId = transcriptionId,
    startMs = startMs,
    endMs = endMs,
    text = text,
    translatedText = translatedText,
)

fun SegmentDbModel.toDomain() = Segment(
    id = id,
    startMs = startMs,
    endMs = endMs,
    text = text,
    translatedText = translatedText,
)

fun List<Segment>.toDbModel(transcriptionId: Int): List<SegmentDbModel> = this.map {
    it.toDbModel(transcriptionId)
}

@JvmName("dbSegmentsToDomain")
fun List<SegmentDbModel>.toDomain(): List<Segment> = this.map { it.toDomain() }

@JvmName("dtoSegmentsToDomain")
fun List<SegmentDto>.toDomain(): List<Segment> = this.map { segmentDto ->
    Segment(
        id = 0,
        startMs = segmentDto.start.toMilliseconds(),
        endMs = segmentDto.end.toMilliseconds(),
        text = segmentDto.text,
        translatedText = null,
    )
}
