import asyncio
import logging
import os
import shutil
import tempfile
import threading

from fastapi import APIRouter, File, Form, HTTPException, Request, UploadFile

from models.schemas import SegmentResponse, TranscriptionResponse
from services.separation_service import SeparationCancelled, SeparationService
from services.whisper_service import TranscriptionCancelled, WhisperService

logger = logging.getLogger(__name__)
router = APIRouter()

# Set by the FastAPI lifespan in main.py after the models are loaded.
whisper_service: WhisperService | None = None
separation_service: SeparationService | None = None

# WhisperModel is NOT thread-safe for concurrent calls on the same instance,
# so we serialize all transcription requests through a semaphore. The same
# lock covers separation — Demucs is also stateful per-instance.
_transcription_lock = asyncio.Semaphore(1)

MAX_FILE_SIZE_BYTES = 30 * 1024 * 1024  # 30 MB
ALLOWED_AUDIO_EXTENSIONS = {
    ".mp3", ".wav", ".m4a", ".flac", ".ogg", ".oga",
    ".aac", ".wma", ".opus", ".webm",
}


@router.post("/transcribe", response_model=TranscriptionResponse)
async def transcribe_audio(
    request: Request,
    file: UploadFile = File(...),
    language: str = Form(None),
    separate_vocals: bool = Form(True),
):
    # separation_service нужен только при separate_vocals=True; если клиент
    # отказался от разделения вокала, запрос должен пройти даже когда Demucs
    # не загрузился.
    if whisper_service is None:
        raise HTTPException(status_code=503, detail="Models are not ready")
    if separate_vocals and separation_service is None:
        raise HTTPException(status_code=503, detail="Models are not ready")

    # --- Validate size ---
    if file.size is not None and file.size > MAX_FILE_SIZE_BYTES:
        raise HTTPException(
            status_code=413,
            detail=(
                f"File too large: {file.size} bytes "
                f"(max {MAX_FILE_SIZE_BYTES})"
            ),
        )

    # --- Validate type ---
    content_type = (file.content_type or "").lower()
    original_ext = os.path.splitext(file.filename or "")[1].lower()
    is_audio_content_type = content_type.startswith("audio/")
    is_known_extension = original_ext in ALLOWED_AUDIO_EXTENSIONS
    if not is_audio_content_type and not is_known_extension:
        raise HTTPException(
            status_code=415,
            detail=(
                f"Unsupported file type: content_type='{content_type}', "
                f"extension='{original_ext}'"
            ),
        )

    suffix = original_ext or ".bin"
    tmp_path: str | None = None
    vocals_path: str | None = None
    try:
        # --- Stream copy to temp file (no full read into RAM) ---
        with tempfile.NamedTemporaryFile(delete=False, suffix=suffix) as tmp:
            shutil.copyfileobj(file.file, tmp)
            tmp_path = tmp.name

        # Pre-allocate the vocals path only when separation is requested — для
        # speech-only файлов Demucs бесполезен, и нет смысла занимать диск под
        # неиспользуемый временный .wav.
        if separate_vocals:
            with tempfile.NamedTemporaryFile(delete=False, suffix=".wav") as vtmp:
                vocals_path = vtmp.name

        logger.info(
            f"Transcribing '{file.filename}' "
            f"(size={file.size}, content_type='{content_type}', "
            f"separate_vocals={separate_vocals}) "
            f"input={tmp_path} vocals={vocals_path}"
        )

        # cancel_event is shared between this coroutine (which polls the
        # client connection) and the worker thread (which checks it between
        # decoded segments / separation passes). The first one to set it
        # wins; the worker then raises and frees GPU/CPU/semaphore.
        cancel_event = threading.Event()

        async def watch_disconnect() -> None:
            try:
                while not cancel_event.is_set():
                    if await request.is_disconnected():
                        logger.info(
                            f"Client disconnected, cancelling job for "
                            f"'{file.filename}'"
                        )
                        cancel_event.set()
                        return
                    await asyncio.sleep(0.5)
            except asyncio.CancelledError:
                pass

        async with _transcription_lock:
            watcher = asyncio.create_task(watch_disconnect())
            try:
                # --- Stage 1: optional vocal separation (CPU, ~60–90 s) ---
                if separate_vocals:
                    logger.info("Separating vocals...")
                    await asyncio.to_thread(
                        separation_service.extract_vocals,
                        tmp_path,
                        vocals_path,
                        cancel_event,
                    )
                    audio_for_whisper = vocals_path
                else:
                    logger.info("Separation skipped by client request")
                    audio_for_whisper = tmp_path

                # --- Stage 2: transcribe (GPU) ---
                logger.info("Transcribing...")
                # Empty-string language from a form field would be passed to
                # faster-whisper as an explicit "" code and crash language
                # detection — normalize blanks to None so detection kicks in.
                normalized_language = language if language else None
                info, segments = await asyncio.to_thread(
                    whisper_service.transcribe,
                    audio_for_whisper,
                    normalized_language,
                    cancel_event,
                )
            finally:
                # Ensure the watcher exits on the success path too.
                cancel_event.set()
                watcher.cancel()

        logger.info(
            f"Transcribed {len(segments)} segments "
            f"in language '{info.language}'"
        )

        return TranscriptionResponse(
            language=info.language,
            segments=[
                SegmentResponse(
                    start=segment.start,
                    end=segment.end,
                    text=segment.text.strip(),
                )
                for segment in segments
            ],
        )
    except HTTPException:
        raise
    except (TranscriptionCancelled, SeparationCancelled):
        # 499 = nginx convention for "Client Closed Request" — there is no
        # one to send the response to anyway, but a status keeps logs honest.
        raise HTTPException(
            status_code=499, detail="Job cancelled by client"
        )
    except Exception as e:
        logger.exception("Transcription failed")
        raise HTTPException(
            status_code=500, detail=f"Transcription failed: {e}"
        )
    finally:
        for path in (tmp_path, vocals_path):
            if path and os.path.exists(path):
                try:
                    os.unlink(path)
                except OSError as e:
                    logger.warning(f"Failed to delete temp file {path}: {e}")
