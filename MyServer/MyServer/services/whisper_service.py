import logging
import os
import threading

from faster_whisper import WhisperModel

logger = logging.getLogger(__name__)

DEFAULT_MODEL = "mobiuslabsgmbh/faster-whisper-large-v3-turbo"

class TranscriptionCancelled(Exception):
    """Raised when the client disconnects mid-transcription."""


class WhisperService:
    def __init__(self):
        model_id = os.getenv("WHISPER_MODEL", DEFAULT_MODEL)
        try:
            logger.info(f"Loading Whisper model '{model_id}' on CUDA (float16)...")
            self.model = WhisperModel(
                model_id, device="cuda", compute_type="float16"
            )
            logger.info("Whisper loaded on CUDA")
        except Exception as e:
            logger.warning(
                f"CUDA unavailable ({type(e).__name__}: {e}), falling back to CPU..."
            )
            self.model = WhisperModel(
                model_id, device="cpu", compute_type="int8"
            )
            logger.info("Whisper loaded on CPU (int8)")

    def transcribe(
        self,
        audio_path: str,
        language: str | None = None,
        cancel_event: threading.Event | None = None,
    ):
        # faster-whisper returns a generator — segments are decoded lazily, so
        # iterating manually gives us a natural cancellation point between
        # chunks. list(segments) would block until the whole file is decoded
        # and ignore any disconnect that happens midway.
        segments_gen, info = self.model.transcribe(
            audio_path,
            beam_size=5,
            language=language,
        )
        collected = []
        for segment in segments_gen:
            if cancel_event is not None and cancel_event.is_set():
                raise TranscriptionCancelled()
            collected.append(segment)
        return info, collected
