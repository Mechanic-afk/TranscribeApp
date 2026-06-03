package com.example.mytranscribeapp.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.mytranscribeapp.data.local.entity.SegmentDbModel

@Dao
interface SegmentsDao {

    @Insert
    suspend fun insert(segment: SegmentDbModel): Long

    @Insert
    suspend fun insertAll(segments: List<SegmentDbModel>)

    @Update
    suspend fun updateAll(segments: List<SegmentDbModel>)

    @Query("DELETE FROM segment WHERE id = :segmentId")
    suspend fun delete(segmentId: Int)

    @Query("DELETE FROM segment WHERE transcriptionId = :transcriptionId")
    suspend fun deleteByTranscriptionId(transcriptionId: Int)

    @Query("SELECT * FROM segment WHERE transcriptionId = :transcriptionId")
    suspend fun getSegmentsByTranscriptionId(transcriptionId: Int): List<SegmentDbModel>
}
