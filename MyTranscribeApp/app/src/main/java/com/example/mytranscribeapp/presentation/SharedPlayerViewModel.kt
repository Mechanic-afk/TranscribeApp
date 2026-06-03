package com.example.mytranscribeapp.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mytranscribeapp.domain.entity.TranscribedAudio
import com.example.mytranscribeapp.domain.player.AudioPlayer
import com.example.mytranscribeapp.domain.usecase.GetAllTranscribedAudioUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SharedPlayerViewModel @Inject constructor(
    private val audioPlayer: AudioPlayer,
    private val getAllTranscribedAudioUseCase: GetAllTranscribedAudioUseCase,
) : ViewModel() {

    private val playlist = MutableStateFlow<List<TranscribedAudio>>(emptyList())

    val state: StateFlow<SharedPlayerState> = combine(
        audioPlayer.state,
        playlist,
    ) { playerState, playlist ->
        val track = playerState.currentTrack
        val currentIndex = if (track != null) {
            playlist.indexOfFirst { it.id == track.id }
        } else {
            -1
        }

        SharedPlayerState(
            currentTrack = track,
            isPlaying = playerState.isPlaying,
            positionMs = playerState.positionMs,
            durationMs = playerState.durationMs,
            hasNext = currentIndex in 0 until playlist.lastIndex,
            hasPrevious = currentIndex > 0,
            error = playerState.error,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SharedPlayerState(),
    )

    init {
        viewModelScope.launch {
            getAllTranscribedAudioUseCase().collect { tracks ->
                playlist.value = tracks
                audioPlayer.setPlaylist(tracks)
            }
        }
    }

    fun processCommand(command: SharedPlayerCommand) {
        when (command) {
            is SharedPlayerCommand.PlayTrack -> {
                val index = playlist.value.indexOfFirst { it.id == command.trackId }
                if (index >= 0) {
                    audioPlayer.selectTrack(index)
                }
            }

            SharedPlayerCommand.TogglePlayPause -> audioPlayer.togglePlayPause()
            SharedPlayerCommand.SkipToNext -> audioPlayer.skipToNext()
            SharedPlayerCommand.SkipToPrevious -> audioPlayer.skipToPrevious()
            is SharedPlayerCommand.SeekTo -> audioPlayer.seekTo(command.positionMs)
            SharedPlayerCommand.DismissError -> audioPlayer.clearError()
        }
    }
}

sealed interface SharedPlayerCommand {
    data class PlayTrack(val trackId: Int) : SharedPlayerCommand
    data object TogglePlayPause : SharedPlayerCommand
    data object SkipToNext : SharedPlayerCommand
    data object SkipToPrevious : SharedPlayerCommand
    data class SeekTo(val positionMs: Long) : SharedPlayerCommand
    data object DismissError : SharedPlayerCommand
}

data class SharedPlayerState(
    val currentTrack: TranscribedAudio? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val error: String? = null,
)
