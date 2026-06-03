package com.example.mytranscribeapp.presentation.screens.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mytranscribeapp.domain.entity.Segment
import com.example.mytranscribeapp.domain.player.AudioPlayer
import com.example.mytranscribeapp.presentation.TextDisplayMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class PlayerViewModel @Inject constructor(private val audioPlayer: AudioPlayer) : ViewModel() {

    private val displayMode = MutableStateFlow(TextDisplayMode.ORIGINAL)

    val state: StateFlow<PlayerScreenState> = combine(
        audioPlayer.state,
        displayMode,
    ) { playerState, displayMode ->
        val track = playerState.currentTrack
        val segments = track?.transcription?.segments.orEmpty()
        val hasTranslation = track?.transcription?.translationLanguage != null

        // Если у трека нет перевода показываем оригинал не меняя выбор пользователя.
        val effectiveMode = if (displayMode == TextDisplayMode.TRANSLATION && !hasTranslation) {
            TextDisplayMode.ORIGINAL
        } else {
            displayMode
        }

        PlayerScreenState(
            segments = segments,
            activeSegmentIndex = findActiveSegment(segments, playerState.positionMs),
            displayMode = effectiveMode,
            hasTranslation = hasTranslation,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlayerScreenState(),
    )

    fun processCommand(command: PlayerScreenCommand) {
        when (command) {
            is PlayerScreenCommand.SeekToSegment -> {
                val segment = state.value.segments.getOrNull(command.segmentIndex)
                if (segment != null) {
                    audioPlayer.seekTo(segment.startMs)
                }
            }

            is PlayerScreenCommand.SetDisplayMode -> {
                displayMode.value = command.mode
            }
        }
    }

    private fun findActiveSegment(segments: List<Segment>, positionMs: Long): Int? =
        segments.indexOfFirst {
            positionMs in it.startMs until it.endMs
        }
            .takeIf { it >= 0 }
}

sealed interface PlayerScreenCommand {
    data class SeekToSegment(val segmentIndex: Int) : PlayerScreenCommand
    data class SetDisplayMode(val mode: TextDisplayMode) : PlayerScreenCommand
}

data class PlayerScreenState(
    val segments: List<Segment> = emptyList(),
    val activeSegmentIndex: Int? = null,
    val displayMode: TextDisplayMode = TextDisplayMode.ORIGINAL,
    val hasTranslation: Boolean = false,
)
