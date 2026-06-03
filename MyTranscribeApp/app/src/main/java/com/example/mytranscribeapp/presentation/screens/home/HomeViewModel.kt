package com.example.mytranscribeapp.presentation.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mytranscribeapp.data.preferences.ServerSettings
import com.example.mytranscribeapp.domain.entity.TranscribedAudio
import com.example.mytranscribeapp.domain.entity.TranslationLanguage
import com.example.mytranscribeapp.domain.usecase.AddTranslationUseCase
import com.example.mytranscribeapp.domain.usecase.DeleteTranscribedAudioUseCase
import com.example.mytranscribeapp.domain.usecase.GetAllTranscribedAudioUseCase
import com.example.mytranscribeapp.domain.usecase.SaveTranscribedAudioUseCase
import com.example.mytranscribeapp.domain.usecase.SearchTranscribedAudioUseCase
import com.example.mytranscribeapp.domain.usecase.TranscribeAudioUseCase
import com.example.mytranscribeapp.presentation.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// Должно совпадать с лимитом MAX_FILE_SIZE_BYTES на сервере.
const val MAX_AUDIO_FILE_SIZE_BYTES: Long = 30L * 1024 * 1024

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val addTranslationUseCase: AddTranslationUseCase,
    private val deleteTranscribedAudioUseCase: DeleteTranscribedAudioUseCase,
    private val searchTranscribedAudioUseCase: SearchTranscribedAudioUseCase,
    private val getAllTranscribedAudioUseCase: GetAllTranscribedAudioUseCase,
    private val transcribeAudioUseCase: TranscribeAudioUseCase,
    private val saveTranscribedAudio: SaveTranscribedAudioUseCase,
    private val serverSettings: ServerSettings,
) : ViewModel() {

    private val _state = MutableStateFlow(
        HomeScreenState(serverAddress = serverSettings.host),
    )
    val state: StateFlow<HomeScreenState> = _state.asStateFlow()

    private var transcribeJob: Job? = null

    init {
        _state
            .map { it.query }
            .distinctUntilChanged()
            .debounce(300)
            .flatMapLatest { query ->
                if (query.isBlank()) {
                    getAllTranscribedAudioUseCase()
                } else {
                    searchTranscribedAudioUseCase(query)
                }
            }
            .onEach { list ->
                _state.update { it.copy(transcribedAudioList = list) }
            }
            .launchIn(viewModelScope)
    }

    fun processCommand(command: HomeScreenCommand) {
        when (command) {
            is HomeScreenCommand.UpdateQuery -> {
                _state.update { it.copy(query = command.query) }
            }

            is HomeScreenCommand.PickFile -> {
                if (command.size > MAX_AUDIO_FILE_SIZE_BYTES) {
                    val sizeMb = command.size / (1024.0 * 1024.0)
                    _state.update {
                        it.copy(
                            error = "Файл слишком большой (%.1f МБ). ".format(sizeMb) +
                                "Максимальный размер — 30 МБ.",
                            pendingFile = null,
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            pendingFile = PendingFile(
                                uri = command.uri,
                                name = command.name,
                                size = command.size,
                            ),
                        )
                    }
                }
            }

            HomeScreenCommand.DismissPendingFile -> {
                _state.update { it.copy(pendingFile = null) }
            }

            is HomeScreenCommand.ConfirmTranscribe -> {
                val pending = _state.value.pendingFile ?: return
                _state.update { it.copy(pendingFile = null) }
                startTranscription(pending.uri, command.separateVocals)
            }

            HomeScreenCommand.CancelTranscription -> {
                transcribeJob?.cancel()
            }

            is HomeScreenCommand.DeleteTranscribedAudio -> {
                viewModelScope.launch {
                    try {
                        deleteTranscribedAudioUseCase(command.transcribedAudioId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _state.update { it.copy(error = e.toUserMessage()) }
                    }
                }
            }

            is HomeScreenCommand.TranslateAudio -> {
                viewModelScope.launch {
                    _state.update { it.copy(isTranslating = true, error = null) }
                    try {
                        addTranslationUseCase(
                            command.transcribedAudio.transcription.id,
                            command.language,
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _state.update { it.copy(error = e.toUserMessage()) }
                    } finally {
                        _state.update { it.copy(isTranslating = false) }
                    }
                }
            }

            HomeScreenCommand.DismissError -> {
                _state.update { it.copy(error = null) }
            }

            is HomeScreenCommand.UpdateServerAddress -> {
                serverSettings.host = command.address
                _state.update { it.copy(serverAddress = serverSettings.host) }
            }
        }
    }

    private fun startTranscription(audioFileUri: String, separateVocals: Boolean) {
        transcribeJob?.cancel()
        transcribeJob = viewModelScope.launch {
            _state.update { it.copy(isTranscribing = true, error = null) }
            try {
                val transcribedAudio = transcribeAudioUseCase(audioFileUri, separateVocals)
                saveTranscribedAudio(transcribedAudio)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(isTranscribing = false) }
            }
        }
    }
}

sealed interface HomeScreenCommand {
    data class UpdateQuery(val query: String) : HomeScreenCommand
    data class PickFile(val uri: String, val name: String, val size: Long) : HomeScreenCommand
    data class ConfirmTranscribe(val separateVocals: Boolean) : HomeScreenCommand
    data object DismissPendingFile : HomeScreenCommand
    data object CancelTranscription : HomeScreenCommand
    data class DeleteTranscribedAudio(val transcribedAudioId: Int) : HomeScreenCommand
    data class TranslateAudio(
        val transcribedAudio: TranscribedAudio,
        val language: TranslationLanguage,
    ) : HomeScreenCommand
    data object DismissError : HomeScreenCommand
    data class UpdateServerAddress(val address: String) : HomeScreenCommand
}

data class PendingFile(val uri: String, val name: String, val size: Long)

data class HomeScreenState(
    val query: String = "",
    val transcribedAudioList: List<TranscribedAudio> = emptyList(),
    val isTranscribing: Boolean = false,
    val isTranslating: Boolean = false,
    val pendingFile: PendingFile? = null,
    val error: String? = null,

    val serverAddress: String = "",
)
