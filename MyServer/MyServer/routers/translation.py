import asyncio
import logging

from fastapi import APIRouter, HTTPException

from models.schemas import TranslateRequest, TranslateResponse
from services.translation_service import TranslationService

logger = logging.getLogger(__name__)
router = APIRouter()

# Populated by main.py's lifespan at startup. Kept at module scope so tests
# can monkey-patch it if needed.
translation_service: TranslationService | None = None

# NLLB's .generate() mutates internal state on the single model instance, so
# concurrent calls from different requests would corrupt beam search / KV cache.
# Serialize translation the same way transcription does.
_translation_lock = asyncio.Semaphore(1)


@router.post("/translate", response_model=TranslateResponse)
async def translate(request: TranslateRequest):
    if translation_service is None:
        raise HTTPException(
            status_code=503, detail="Translation service not initialized"
        )

    try:
        async with _translation_lock:
            # NLLB generate() is a multi-second blocking CPU/GPU op — must run
            # off the event loop or every other request stalls (including
            # /health and any in-flight /transcribe disconnect watcher).
            translated = await asyncio.to_thread(
                translation_service.translate,
                request.segments,
                request.source_language,
                request.target_language,
            )
    except ValueError as e:
        # Unsupported language pair etc. — client error.
        raise HTTPException(status_code=400, detail=str(e))
    except Exception as e:
        logger.exception("Translation failed")
        raise HTTPException(
            status_code=500, detail=f"Translation failed: {e}"
        )

    return TranslateResponse(translated_segments=translated)
