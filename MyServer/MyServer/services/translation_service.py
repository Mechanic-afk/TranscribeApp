import logging
import os

import torch
from transformers import AutoModelForSeq2SeqLM, AutoTokenizer

logger = logging.getLogger(__name__)

# facebook/nllb-200-distilled-600M — multilingual NMT covering 200 languages.
# ~2.4 GB on disk, ~1.3 GB VRAM in fp16. Fits on GPU alongside Whisper-large
# on a 4 GB card (2.5 + 1.3 ≈ 3.8 GB). Quality is noticeably better than
# Opus-MT for en→ru; the 1.3B sibling is better still but doesn't fit.
# License: CC-BY-NC 4.0 (non-commercial — fine for a pet project).
DEFAULT_MODEL = "facebook/nllb-200-distilled-600M"

# Smaller batch than Marian: NLLB-1.3B is ~5x heavier per token, and on CPU
# bigger batches don't help much because computation isn't latency-limited.
DEFAULT_BATCH_SIZE = 8

# NLLB uses BCP-47-ish codes with a script suffix. We map our short ISO codes
# (whatever the client sends in source/target_language) to NLLB's vocabulary.
# Adding a pair here + listing it in SUPPORTED_PAIRS below is enough to enable
# a new direction — the model itself can handle 200×200 pairs.
NLLB_LANG_CODES: dict[str, str] = {
    "en": "eng_Latn",
    "ru": "rus_Cyrl",
    "ja": "jpn_Jpan",
    "fr": "fra_Latn",
}

# Whitelist направлений перевода. Whisper определяет язык источника автоматически
# и присылает его как source_language; добавление пары сюда + кода выше — это
# всё, что нужно для нового направления. Целевой язык на клиенте — только
# русский (см. TranslationLanguage enum на Android-стороне).
SUPPORTED_PAIRS: set[tuple[str, str]] = {
    ("en", "ru"),
    ("ja", "ru"),
    ("fr", "ru"),
}


class TranslationService:
    """
    Local translation via NLLB-200-distilled-600M.

    Loaded once at startup (same pattern as WhisperService). GPU is preferred
    with fp16; falls back to CPU fp32 if CUDA is unavailable.

    Supported source languages on the way to Russian: English, Japanese,
    French (see SUPPORTED_PAIRS). Other pairs raise ValueError, even though
    NLLB itself can do 200×200 — the whitelist is purely a project-level
    scope decision.
    """

    def __init__(self):
        model_id = os.getenv("TRANSLATION_MODEL", DEFAULT_MODEL)
        self.batch_size = int(
            os.getenv("TRANSLATION_BATCH_SIZE", DEFAULT_BATCH_SIZE)
        )

        logger.info(f"Loading translation model '{model_id}'...")
        # use_fast=True picks the tokenizers-backed implementation (much faster
        # than the slow sentencepiece path on long inputs).
        self.tokenizer = AutoTokenizer.from_pretrained(model_id, use_fast=True)

        if torch.cuda.is_available():
            try:
                self.device = "cuda"
                self.dtype = torch.float16
                self.model = AutoModelForSeq2SeqLM.from_pretrained(
                    model_id,
                    torch_dtype=self.dtype,
                    use_safetensors=False,
                ).to(self.device)
                logger.info("Translation model loaded on CUDA (float16)")
            except Exception as e:
                logger.warning(
                    f"CUDA load failed ({type(e).__name__}: {e}), "
                    "falling back to CPU..."
                )
                self.device = "cpu"
                self.dtype = torch.float32
                self.model = AutoModelForSeq2SeqLM.from_pretrained(
                    model_id,
                    low_cpu_mem_usage=True,
                    use_safetensors=False,
                ).to(self.device)
                logger.info("Translation model loaded on CPU (float32)")
        else:
            self.device = "cpu"
            self.dtype = torch.float32
            self.model = AutoModelForSeq2SeqLM.from_pretrained(
                model_id, use_safetensors=True
            ).to(self.device)
            logger.info("Translation model loaded on CPU (float32)")

        self.model.eval()

    def translate(
        self,
        segments: list[str],
        source_language: str,
        target_language: str,
    ) -> list[str]:
        if (source_language, target_language) not in SUPPORTED_PAIRS:
            supported = ", ".join(f"{s}→{t}" for s, t in sorted(SUPPORTED_PAIRS))
            raise ValueError(
                f"Unsupported language pair: {source_language}→{target_language}. "
                f"Supported: {supported}."
            )

        src_lang = NLLB_LANG_CODES[source_language]
        tgt_lang = NLLB_LANG_CODES[target_language]

        if not segments:
            return []

        # Preserve output length/order: blank inputs go through untouched.
        # NLLB tends to hallucinate "Thanks for watching!" / channel names
        # when fed empty strings, so we filter aggressively.
        non_empty_indices: list[int] = []
        non_empty_texts: list[str] = []
        for i, s in enumerate(segments):
            if s and s.strip():
                non_empty_indices.append(i)
                non_empty_texts.append(s)

        # NLLB tokenizers carry a stateful src_lang attribute that controls
        # which language token gets prepended. Set it once per request.
        self.tokenizer.src_lang = src_lang
        forced_bos_token_id = self._target_lang_token_id(tgt_lang)

        translated_non_empty: list[str] = []
        for start in range(0, len(non_empty_texts), self.batch_size):
            batch = non_empty_texts[start : start + self.batch_size]
            translated_non_empty.extend(
                self._translate_batch(batch, forced_bos_token_id)
            )

        result = list(segments)
        for idx, translation in zip(non_empty_indices, translated_non_empty):
            result[idx] = translation
        return result

    def _target_lang_token_id(self, tgt_lang: str) -> int:
        # NLLB uses convert_tokens_to_ids on the BCP-47 tag itself — it is a
        # real vocab token. forced_bos_token_id steers generation toward the
        # requested target language at the very first decoder step.
        return self.tokenizer.convert_tokens_to_ids(tgt_lang)

    @torch.inference_mode()
    def _translate_batch(
        self, batch: list[str], forced_bos_token_id: int
    ) -> list[str]:
        encoded = self.tokenizer(
            batch,
            return_tensors="pt",
            padding=True,
            truncation=True,
            max_length=512,
        ).to(self.device)

        generated = self.model.generate(
            **encoded,
            forced_bos_token_id=forced_bos_token_id,
            num_beams=4,
            max_new_tokens=512,
            early_stopping=True,
        )
        return self.tokenizer.batch_decode(generated, skip_special_tokens=True)
