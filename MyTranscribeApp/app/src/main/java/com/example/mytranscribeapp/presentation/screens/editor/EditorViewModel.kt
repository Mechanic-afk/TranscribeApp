package com.example.mytranscribeapp.presentation.screens.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mytranscribeapp.domain.entity.Segment
import com.example.mytranscribeapp.domain.player.AudioPlayer
import com.example.mytranscribeapp.domain.usecase.UpdateSegmentsUseCase
import com.example.mytranscribeapp.presentation.TextDisplayMode
import com.example.mytranscribeapp.presentation.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class EditorViewModel @Inject constructor(
    private val audioPlayer: AudioPlayer,
    private val updateSegmentsUseCase: UpdateSegmentsUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow(EditorScreenState())
    val state: StateFlow<EditorScreenState> = _state.asStateFlow()

    private var clientIdCounter: Long = 0

    private var currentTrackId: Int? = null
    private var currentTranscriptionId: Int? = null

    init {
        // Фильтр по id трека чтобы побочные эмиты не затирали несохранённые правки.
        audioPlayer.state
            .map { it.currentTrack }
            .distinctUntilChanged { a, b -> a?.id == b?.id }
            .onEach { track ->
                if (track == null) {
                    currentTrackId = null
                    currentTranscriptionId = null
                    _state.update {
                        it.copy(
                            segments = emptyList(),
                            selectedClientId = null,
                            hasTranslation = false,
                            displayMode = TextDisplayMode.ORIGINAL,
                        )
                    }
                } else {
                    currentTrackId = track.id
                    currentTranscriptionId = track.transcription.id

                    val loaded = track.transcription.segments.map { it.toEditable() }
                    val hasTranslation = track.transcription.translationLanguage != null

                    _state.update { prev ->
                        val nextMode = if (prev.displayMode == TextDisplayMode.TRANSLATION &&
                            !hasTranslation
                        ) {
                            TextDisplayMode.ORIGINAL
                        } else {
                            prev.displayMode
                        }
                        prev.copy(
                            segments = loaded,
                            selectedClientId = null,
                            hasTranslation = hasTranslation,
                            displayMode = nextMode,
                            message = null,
                        )
                    }
                }
            }
            .launchIn(viewModelScope)
    }

    fun processCommand(command: EditorScreenCommand) {
        when (command) {
            is EditorScreenCommand.SelectSegment -> {
                _state.update { it.copy(selectedClientId = command.clientId) }
            }

            is EditorScreenCommand.UpdateText -> {
                _state.update { prev ->
                    val updated = prev.segments.map { seg ->
                        if (seg.clientId == command.clientId) {
                            when (prev.displayMode) {
                                TextDisplayMode.ORIGINAL -> seg.copy(text = command.text)
                                TextDisplayMode.TRANSLATION -> seg.copy(
                                    translatedText = command.text,
                                )
                            }
                        } else {
                            seg
                        }
                    }
                    prev.copy(segments = updated)
                }
            }

            is EditorScreenCommand.UpdateStart -> {
                _state.update { prev ->
                    val updated = prev.segments.map { seg ->
                        if (seg.clientId == command.clientId) {
                            seg.copy(startMs = command.startMs)
                        } else {
                            seg
                        }
                    }
                    prev.copy(segments = updated)
                }
            }

            is EditorScreenCommand.UpdateEnd -> {
                _state.update { prev ->
                    val updated = prev.segments.map { seg ->
                        if (seg.clientId == command.clientId) {
                            seg.copy(endMs = command.endMs)
                        } else {
                            seg
                        }
                    }
                    prev.copy(segments = updated)
                }
            }

            EditorScreenCommand.AddSegment -> {
                _state.update { prev ->
                    val segments = prev.segments
                    val selectedIndex = prev.selectedClientId?.let { id ->
                        segments.indexOfFirst { it.clientId == id }.takeIf { it >= 0 }
                    }

                    val insertPos = if (selectedIndex == null) 0 else selectedIndex + 1
                    val prevSeg = segments.getOrNull(insertPos - 1)
                    val nextSeg = segments.getOrNull(insertPos)

                    val startCandidate = prevSeg?.endMs ?: 0L
                    val endCandidate = nextSeg?.startMs
                        ?: (startCandidate + DEFAULT_NEW_SEGMENT_DURATION_MS)

                    val newSeg = EditableSegment(
                        clientId = clientIdCounter++,
                        persistedId = null,
                        startMs = startCandidate,
                        endMs = endCandidate,
                        text = "",
                        translatedText = if (prev.hasTranslation) "" else null,
                    )
                    val updated = segments.toMutableList().apply { add(insertPos, newSeg) }
                    prev.copy(
                        segments = updated,
                        selectedClientId = newSeg.clientId,
                    )
                }
            }

            EditorScreenCommand.DeleteSelected -> {
                _state.update { prev ->
                    val selectedId = prev.selectedClientId ?: return@update prev
                    val updated = prev.segments.filterNot { it.clientId == selectedId }
                    prev.copy(segments = updated, selectedClientId = null)
                }
            }

            EditorScreenCommand.Save -> save()

            is EditorScreenCommand.SetDisplayMode -> {
                _state.update { it.copy(displayMode = command.mode) }
            }

            EditorScreenCommand.DismissMessage -> {
                _state.update { it.copy(message = null) }
            }
        }
    }

    private fun save() {
        val transcriptionId = currentTranscriptionId ?: run {
            _state.update { it.copy(message = "Нет выбранного трека") }
            return
        }

        val segments = _state.value.segments
        if (!segments.allValid()) {
            _state.update {
                it.copy(message = "Есть сегменты с некорректным временем — исправьте их")
            }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, message = null) }
            try {
                val domain = segments
                    .sortedBy { it.startMs }
                    .map { it.toDomain() }
                updateSegmentsUseCase(transcriptionId, domain)
                _state.update { it.copy(message = "Сохранено") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(message = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(isSaving = false) }
            }
        }
    }

    private fun Segment.toEditable(): EditableSegment = EditableSegment(
        clientId = clientIdCounter++,
        persistedId = id,
        startMs = startMs,
        endMs = endMs,
        text = text,
        translatedText = translatedText,
    )

    private fun EditableSegment.toDomain(): Segment = Segment(
        id = persistedId ?: 0,
        startMs = startMs,
        endMs = endMs,
        text = text,
        translatedText = translatedText,
    )

    companion object {
        private const val DEFAULT_NEW_SEGMENT_DURATION_MS = 1000L
    }
}

data class EditorScreenState(
    val segments: List<EditableSegment> = emptyList(),
    val selectedClientId: Long? = null,
    val displayMode: TextDisplayMode = TextDisplayMode.ORIGINAL,
    val hasTranslation: Boolean = false,
    val isSaving: Boolean = false,
    val message: String? = null,
)

data class EditableSegment(
    val clientId: Long,
    val persistedId: Int?,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val translatedText: String?,
)

sealed interface EditorScreenCommand {
    data class SelectSegment(val clientId: Long?) : EditorScreenCommand
    data class UpdateText(val clientId: Long, val text: String) : EditorScreenCommand
    data class UpdateStart(val clientId: Long, val startMs: Long) : EditorScreenCommand
    data class UpdateEnd(val clientId: Long, val endMs: Long) : EditorScreenCommand
    data class SetDisplayMode(val mode: TextDisplayMode) : EditorScreenCommand
    data object AddSegment : EditorScreenCommand
    data object DeleteSelected : EditorScreenCommand
    data object Save : EditorScreenCommand
    data object DismissMessage : EditorScreenCommand
}

fun EditableSegment.isValid(allSegments: List<EditableSegment>): Boolean {
    if (startMs < 0 || endMs <= startMs) return false
    return allSegments.none { other ->
        other.clientId != clientId && startMs < other.endMs && other.startMs < endMs
    }
}

fun List<EditableSegment>.allValid(): Boolean = all { it.isValid(this) }
