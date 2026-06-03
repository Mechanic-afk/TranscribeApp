package com.example.mytranscribeapp.data.player

import android.content.Context
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.mytranscribeapp.domain.entity.TranscribedAudio
import com.example.mytranscribeapp.domain.player.AudioPlayer
import com.example.mytranscribeapp.domain.player.PlayerState
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Singleton
class ExoAudioPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val exoPlayer: ExoPlayer,
) : AudioPlayer {

    private var playlist: List<TranscribedAudio> = emptyList()

    private val _state = MutableStateFlow(PlayerState())
    override val state: Flow<PlayerState> = _state.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    init {
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                Log.d(TAG, "onIsPlayingChanged: $isPlaying")
                _state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val currentIndex = exoPlayer.currentMediaItemIndex
                val track = playlist.getOrNull(currentIndex)
                Log.d(
                    TAG,
                    "onMediaItemTransition: index=$currentIndex, " +
                        "track=${track?.title}, reason=$reason",
                )

                _state.update {
                    it.copy(
                        currentTrack = track,
                        positionMs = 0,
                        durationMs = exoPlayer.duration.coerceAtLeast(0),
                        error = null,
                    )
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val stateName = when (playbackState) {
                    Player.STATE_IDLE -> "IDLE"
                    Player.STATE_BUFFERING -> "BUFFERING"
                    Player.STATE_READY -> "READY"
                    Player.STATE_ENDED -> "ENDED"
                    else -> "UNKNOWN($playbackState)"
                }
                Log.d(TAG, "onPlaybackStateChanged: $stateName")

                if (playbackState == Player.STATE_READY) {
                    _state.update {
                        it.copy(durationMs = exoPlayer.duration.coerceAtLeast(0))
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(
                    TAG,
                    "Player error: code=${error.errorCodeName}, " +
                        "message=${error.message}",
                    error,
                )
                _state.update { it.copy(error = error.toUserMessage()) }
            }
        })

        scope.launch {
            while (isActive) {
                if (exoPlayer.isPlaying) {
                    _state.update {
                        it.copy(
                            positionMs = exoPlayer.currentPosition,
                            durationMs = exoPlayer.duration.coerceAtLeast(0),
                        )
                    }
                }
                delay(500)
            }
        }
    }

    override fun setPlaylist(tracks: List<TranscribedAudio>, startIndex: Int) {
        if (tracks.map { it.id } == playlist.map { it.id }) {
            playlist = tracks
            val currentId = _state.value.currentTrack?.id
            if (currentId != null) {
                val refreshedCurrent = tracks.firstOrNull { it.id == currentId }
                if (refreshedCurrent != null && refreshedCurrent !== _state.value.currentTrack) {
                    _state.update { it.copy(currentTrack = refreshedCurrent) }
                }
            }
            return
        }

        Log.d(TAG, "setPlaylist: size=${tracks.size}, startIndex=$startIndex")
        playlist = tracks

        if (tracks.isEmpty()) {
            exoPlayer.clearMediaItems()
            _state.update { PlayerState() }
            return
        }

        val mediaItems = tracks.map { MediaItem.fromUri(it.audioFileUri) }

        val currentTrackId = _state.value.currentTrack?.id
        val newIndex = if (currentTrackId != null) {
            tracks.indexOfFirst { it.id == currentTrackId }
                .takeIf { it >= 0 } ?: startIndex
        } else {
            startIndex
        }

        val currentPosition = if (currentTrackId != null) exoPlayer.currentPosition else 0L
        val wasPlaying = exoPlayer.isPlaying

        exoPlayer.setMediaItems(mediaItems, newIndex, currentPosition)
        exoPlayer.prepare()
        if (wasPlaying) exoPlayer.play()
    }

    override fun selectTrack(index: Int) {
        if (index !in playlist.indices) {
            Log.w(TAG, "selectTrack: index $index out of bounds (size=${playlist.size})")
            return
        }

        Log.d(TAG, "selectTrack: index=$index, track=${playlist[index].title}")

        // После ошибки плеер остаётся в IDLE и требует prepare перед play.
        if (exoPlayer.playbackState == Player.STATE_IDLE) {
            Log.d(TAG, "selectTrack: player was IDLE, calling prepare()")
            exoPlayer.prepare()
        }

        exoPlayer.seekTo(index, 0L)
        exoPlayer.playWhenReady = true
    }

    override fun play() {
        if (exoPlayer.playbackState == Player.STATE_IDLE) {
            exoPlayer.prepare()
        }
        exoPlayer.playWhenReady = true
    }

    override fun pause() {
        exoPlayer.playWhenReady = false
    }

    override fun togglePlayPause() {
        Log.d(
            TAG,
            "togglePlayPause: isPlaying=${exoPlayer.isPlaying}, " +
                "playWhenReady=${exoPlayer.playWhenReady}, " +
                "playbackState=${exoPlayer.playbackState}",
        )
        if (exoPlayer.playWhenReady) {
            exoPlayer.playWhenReady = false
        } else {
            if (exoPlayer.playbackState == Player.STATE_IDLE) {
                exoPlayer.prepare()
            }
            exoPlayer.playWhenReady = true
        }
    }

    override fun skipToNext() {
        exoPlayer.seekToNext()
        exoPlayer.playWhenReady = true
    }

    override fun skipToPrevious() {
        exoPlayer.seekToPrevious()
        exoPlayer.playWhenReady = true
    }

    override fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs)
        _state.update { it.copy(positionMs = exoPlayer.currentPosition) }
    }

    override fun clearError() {
        _state.update { it.copy(error = null) }
    }

    private fun PlaybackException.toUserMessage(): String = when (errorCode) {
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        ->
            "Файл недоступен — возможно, он был удалён или перемещён. " +
                "Текст транскрипции сохранён."

        else ->
            "Не удалось воспроизвести аудио."
    }

    companion object {
        private const val TAG = "ExoAudioPlayer"
    }
}
