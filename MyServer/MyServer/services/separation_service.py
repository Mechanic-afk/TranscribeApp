import logging
import os
import threading

import torch
from demucs.apply import apply_model
from demucs.audio import AudioFile, save_audio
from demucs.pretrained import get_model

logger = logging.getLogger(__name__)

# htdemucs (Hybrid Transformer Demucs v4) — best general quality, ~80 MB.
# We pick out the "vocals" stem and discard the rest. Other stems
# (drums/bass/other) are computed too because Demucs is a 4-stem model;
# CLI's --two-stems flag is just sugar around the same forward pass.
DEFAULT_MODEL = "htdemucs"


class SeparationCancelled(Exception):
    """Raised when the client disconnects mid-separation."""


class SeparationService:
    """
    Vocal extraction via Demucs.

    Runs on CPU on purpose: GTX 1650 is already saturated by Whisper-large
    (~2.5 GB) + NLLB-600M (~1.3 GB), and Demucs adds another ~2 GB during
    inference. CPU separation of a 3–4 min song takes ~60–90 s, which is
    acceptable on top of Whisper's own latency.
    """

    def __init__(self):
        model_id = os.getenv("DEMUCS_MODEL", DEFAULT_MODEL)
        logger.info(f"Loading Demucs model '{model_id}' on CPU...")
        self.model = get_model(model_id)
        self.model.to("cpu")
        self.model.eval()
        self.device = "cpu"

        # Stem order is model-defined; the index is what apply_model returns
        # along the first axis. Caching it avoids a string lookup per call.
        if "vocals" not in self.model.sources:
            raise RuntimeError(
                f"Demucs model '{model_id}' has no 'vocals' stem. "
                f"Sources: {self.model.sources}"
            )
        self.vocal_index = self.model.sources.index("vocals")
        logger.info(f"Demucs loaded. Sources: {self.model.sources}")

    @torch.inference_mode()
    def extract_vocals(
        self,
        audio_path: str,
        output_path: str,
        cancel_event: threading.Event | None = None,
    ) -> None:
        """
        Read [audio_path], separate, write the vocal stem to [output_path]
        as a wav. Caller owns both files.

        Cancellation is checked before and after the heavy `apply_model` call
        — Demucs has no in-loop hook, so a cancel during inference will only
        take effect when the segment-stitching pass returns.
        """
        if cancel_event is not None and cancel_event.is_set():
            raise SeparationCancelled()

        wav = AudioFile(audio_path).read(
            streams=0,
            samplerate=self.model.samplerate,
            channels=self.model.audio_channels,
        )
        # Per-channel z-normalisation matches what the demucs CLI does — the
        # model was trained on normalised inputs and quality drops noticeably
        # without it. We undo the transform on the output stems below.
        ref = wav.mean(0)
        mean = ref.mean()
        std = ref.std()
        wav_normalized = (wav - mean) / std

        sources = apply_model(
            self.model,
            wav_normalized[None],  # add batch dim
            device=self.device,
            progress=False,
        )[0]
        sources = sources * std + mean

        if cancel_event is not None and cancel_event.is_set():
            raise SeparationCancelled()

        vocals = sources[self.vocal_index]
        save_audio(vocals, output_path, samplerate=self.model.samplerate)
        logger.info(f"Vocals written to {output_path}")
