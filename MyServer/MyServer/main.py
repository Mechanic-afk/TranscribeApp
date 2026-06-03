import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI

from routers import transcription, translation
from services.separation_service import SeparationService
from services.translation_service import TranslationService
from services.whisper_service import WhisperService

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
)
logger = logging.getLogger(__name__)


@asynccontextmanager
async def lifespan(app: FastAPI):
    logger.info("Starting up: loading Whisper model...")
    transcription.whisper_service = WhisperService()
    logger.info("Starting up: loading separation model...")
    transcription.separation_service = SeparationService()
    logger.info("Starting up: loading translation model...")
    translation.translation_service = TranslationService()
    logger.info("Startup complete")
    yield
    logger.info("Shutting down")


app = FastAPI(title="Transcription Server", lifespan=lifespan)

app.include_router(transcription.router)
app.include_router(translation.router)


@app.get("/health")
async def health():
    return {"status": "ok"}
