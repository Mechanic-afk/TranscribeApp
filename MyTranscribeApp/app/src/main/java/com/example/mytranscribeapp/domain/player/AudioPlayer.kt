package com.example.mytranscribeapp.domain.player

import com.example.mytranscribeapp.domain.entity.TranscribedAudio
import kotlinx.coroutines.flow.Flow

interface AudioPlayer {
    val state: Flow<PlayerState>

    fun setPlaylist(tracks: List<TranscribedAudio>, startIndex: Int = 0)
    fun selectTrack(index: Int)
    fun play()
    fun pause()
    fun togglePlayPause()
    fun skipToNext()
    fun skipToPrevious()
    fun seekTo(positionMs: Long)

    fun clearError()
}

data class PlayerState(
    val currentTrack: TranscribedAudio? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,

    val error: String? = null,
)
