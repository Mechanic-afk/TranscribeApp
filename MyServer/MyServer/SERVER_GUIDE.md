# Подробное описание сервера транскрипции

Этот документ объясняет, как устроен сервер `MyServer`, строчка за строчкой. Читай его целиком, если хочешь по-настоящему понять, что происходит при каждом запросе.

---

## Оглавление

1. [Что это за сервер и зачем он нужен](#1-что-это-за-сервер-и-зачем-он-нужен)
2. [Стек технологий](#2-стек-технологий)
3. [Структура проекта](#3-структура-проекта)
4. [Ключевые концепции, без которых ничего не понять](#4-ключевые-концепции-без-которых-ничего-не-понять)
5. [Жизненный цикл сервера: что происходит при старте](#5-жизненный-цикл-сервера-что-происходит-при-старте)
6. [Файл `main.py`: точка входа](#6-файл-mainpy-точка-входа)
7. [Файл `services/whisper_service.py`: распознавание речи](#7-файл-serviceswhisper_servicepy-распознавание-речи)
8. [Файл `services/separation_service.py`: выделение вокала](#8-файл-servicesseparation_servicepy-выделение-вокала)
9. [Файл `services/translation_service.py`: перевод](#9-файл-servicestranslation_servicepy-перевод)
10. [Файл `models/schemas.py`: контракт API](#10-файл-modelsschemaspy-контракт-api)
11. [Файл `routers/transcription.py`: обработка загрузки файла](#11-файл-routerstranscriptionpy-обработка-загрузки-файла)
12. [Файл `routers/translation.py`: обработка перевода](#12-файл-routerstranslationpy-обработка-перевода)
13. [Отмена запроса клиентом](#13-отмена-запроса-клиентом)
14. [Полный путь одного запроса транскрипции](#14-полный-путь-одного-запроса-транскрипции)
15. [Обработка ошибок: какие ответы получит клиент](#15-обработка-ошибок-какие-ответы-получит-клиент)
16. [Thread-safety и параллельные запросы](#16-thread-safety-и-параллельные-запросы)
17. [Работа с временными файлами](#17-работа-с-временными-файлами)
18. [Как запустить сервер](#18-как-запустить-сервер)
19. [Как протестировать](#19-как-протестировать)
20. [Troubleshooting: типичные проблемы](#20-troubleshooting-типичные-проблемы)

---

## 1. Что это за сервер и зачем он нужен

Это HTTP-сервер, который предоставляет два сервиса для Android-приложения `MyTranscribeApp`:

1. **Транскрипция аудио** — клиент присылает аудиофайл (песню), сервер сначала **выделяет из него вокал** (убирает музыку), затем распознаёт речь в чистом вокале, разбивает текст на сегменты с тайм-кодами и возвращает JSON.
2. **Перевод** — клиент присылает список строк текста, исходный и целевой язык; сервер возвращает список переведённых строк в том же порядке.

Все три модели (распознавание, разделение, перевод) работают **локально** — никаких внешних API (OpenAI, Google и т.д.) не используется.

**Почему локальный сервер, а не API провайдера?**
- Не нужен интернет-тариф у провайдера
- Не надо регистрироваться и платить за ключи
- Аудиофайлы не уходят на внешние серверы (приватность)

**Минус:** сервер должен работать на машине с GPU (или мощным CPU), и клиент должен быть в той же локальной сети (или подключен через туннель).

---

## 2. Стек технологий

| Компонент | Технология | Зачем |
|-----------|-----------|-------|
| Язык | Python 3.10+ | `str \| None` синтаксис требует 3.10 |
| Веб-фреймворк | **FastAPI** | Async HTTP + автогенерация схемы, встроенная валидация через Pydantic |
| ASGI сервер | **Uvicorn** | Запускает FastAPI-приложение, обслуживает HTTP |
| Валидация | **Pydantic v2** | Схемы запросов/ответов, автоматическая сериализация в JSON |
| Распознавание речи | **faster-whisper** | Обёртка над Whisper (large-v3-turbo), быстрее оригинала в 4-8 раз благодаря CTranslate2 |
| Выделение вокала | **Demucs v4 (htdemucs)** | Отделяет голос от музыки; существенно поднимает качество распознавания песен |
| Перевод | **NLLB-200-distilled-600M** (через `transformers`) | Нейронный машинный перевод, 200 языков, свободно доступная модель |
| Работа с файлами загрузки | **python-multipart** | Парсит `multipart/form-data` |

---

## 3. Структура проекта

```
MyServer/
├── .venv/                          # виртуальное окружение Python (не коммитится)
├── main.py                         # точка входа: FastAPI-приложение, lifespan, маршруты
├── requirements.txt                # список прямых зависимостей
├── models/
│   ├── __init__.py                 # (пустой, помечает папку как Python-пакет)
│   └── schemas.py                  # Pydantic-схемы: контракт запросов и ответов
├── routers/
│   ├── __init__.py                 # (пустой)
│   ├── transcription.py            # эндпоинт POST /transcribe (separation + whisper)
│   └── translation.py              # эндпоинт POST /translate
├── services/
│   ├── __init__.py                 # (пустой)
│   ├── whisper_service.py          # обёртка над WhisperModel
│   ├── separation_service.py       # обёртка над Demucs
│   └── translation_service.py      # обёртка над NLLB
└── test_audio/                     # папка для тестовых аудиофайлов
```

### Принцип разделения по слоям

Код разделён на три слоя, и это **важный архитектурный паттерн**, который стоит понимать:

- **`routers/`** — обработка HTTP. Только парсинг запроса, валидация, оркестрация сервисов, формирование ответа. Не содержит ML-логики.
- **`services/`** — работа с ML-моделями. Не знает про HTTP, не знает про FastAPI.
- **`models/`** — Pydantic-схемы. Описывают формат входа и выхода.

Это разделение значит, что если ты завтра захочешь переписать сервер с FastAPI на gRPC — тебе достаточно переписать `routers/` и оставить `services/` и `models/` как есть. А если захочешь поменять модель распознавания — меняешь только `services/whisper_service.py`, роутер трогать не нужно.

---

## 4. Ключевые концепции, без которых ничего не понять

### 4.1 Async/await и event loop

FastAPI работает поверх **asyncio** — это модель конкурентности Python, где один поток может переключаться между множеством задач, пока они ждут I/O. Это делается через ключевые слова `async def` и `await`.

**Важное правило:** внутри `async def` функции нельзя делать блокирующие вызовы, которые занимают поток надолго. Если ты это делаешь, **ты блокируешь весь event loop**, и сервер перестаёт обрабатывать все остальные запросы.

Примеры блокирующих вызовов:
- `time.sleep(5)`
- `requests.get(...)` — синхронная HTTP-библиотека
- `model.transcribe(...)` — **наш Whisper-инференс**
- `apply_model(...)` — **наш Demucs-инференс**
- `model.generate(...)` — **наш NLLB-инференс**

### 4.2 `asyncio.to_thread` — спасение от блокировок

```python
result = await asyncio.to_thread(my_blocking_function, arg1, arg2)
```

Под капотом `asyncio.to_thread` берёт пул потоков, отправляет туда вызов, а текущая корутина «засыпает» до тех пор, пока поток не закончит. В это время event loop занимается другими задачами.

**Мы используем `to_thread` для всех трёх ML-вызовов** — Whisper, Demucs, NLLB.

### 4.3 `asyncio.Semaphore` — сериализация

Semaphore — это счётчик, который ограничивает количество одновременно работающих корутин.

```python
lock = asyncio.Semaphore(1)  # только одна корутина может войти одновременно

async with lock:
    do_something_non_thread_safe()
```

У нас **два независимых семафора**:
- `_transcription_lock` в `routers/transcription.py` — сериализует `/transcribe` (покрывает и separation, и whisper в рамках одного запроса)
- `_translation_lock` в `routers/translation.py` — сериализует `/translate`

Это потому что и `WhisperModel`, и `Demucs`, и NLLB не потокобезопасны на одном инстансе: концурентные вызовы на одном объекте повреждают внутренние буферы / beam search / KV-кеш.

### 4.4 FastAPI `lifespan`

```python
@asynccontextmanager
async def lifespan(app: FastAPI):
    # Здесь код выполняется ОДИН РАЗ при старте сервера
    yield
    # Здесь код выполняется ОДИН РАЗ при остановке сервера
```

Мы используем его для загрузки всех трёх моделей **один раз при старте**. Без lifespan модели пришлось бы загружать при импорте (проблемы с uvicorn `--reload`) или при каждом запросе (катастрофически медленно).

### 4.5 Pydantic схемы и автоматическая валидация

FastAPI использует Pydantic автоматически: если параметр эндпоинта описан как Pydantic-модель, то FastAPI парсит JSON, валидирует по схеме и, если валидация провалилась, автоматически возвращает `422 Unprocessable Entity`. Если всё OK — передаёт тебе готовый объект.

### 4.6 HTTPException

В FastAPI способ отправить HTTP-ошибку клиенту — бросить `HTTPException`:

```python
raise HTTPException(status_code=413, detail="File too large")
```

FastAPI поймает это и превратит в `{"detail": "File too large"}` с HTTP-статусом 413.

### 4.7 Отмена запроса и `threading.Event`

Транскрипция может идти минуту и больше. Если клиент за это время закрыл соединение (ушёл из экрана, потерял сеть) — бессмысленно продолжать молотить GPU.

Мы передаём в блокирующие функции сервисов `threading.Event`. Параллельно висит корутина-«наблюдатель» (`watch_disconnect`), которая раз в 500 мс опрашивает `request.is_disconnected()` и, если клиент ушёл, выставляет event. Сервисы между итерациями сверяются с event'ом и бросают свой `*Cancelled`-эксепшн. Роутер ловит его и отдаёт **499 Client Closed Request** (nginx-конвенция — клиенту некому отвечать, но лог чище).

---

## 5. Жизненный цикл сервера: что происходит при старте

1. **Uvicorn импортирует модуль `main.py`.**
2. **При импорте `main.py` выполняется:**
   - Настройка логирования (`logging.basicConfig(...)`)
   - Импорт роутеров из `routers/transcription.py` и `routers/translation.py`
     - В каждом роутере на модульном уровне создаются `router = APIRouter()`, `*_service: *Service | None = None` и нужные семафоры
   - Создаётся объект `app = FastAPI(title=..., lifespan=lifespan)`
   - Подключаются роутеры: `app.include_router(...)`
   - Регистрируется health-эндпоинт
3. **Uvicorn вызывает `lifespan(app)`:**
   - «Starting up: loading Whisper model...» — создаётся `WhisperService()` (large-v3-turbo, CUDA fp16 → fallback CPU int8). Кладётся в `transcription.whisper_service`.
   - «Starting up: loading separation model...» — создаётся `SeparationService()` (htdemucs, принудительно на CPU из-за тесной VRAM). Кладётся в `transcription.separation_service`.
   - «Starting up: loading translation model...» — создаётся `TranslationService()` (NLLB-200-distilled-600M, CUDA fp16 → fallback CPU fp32). Кладётся в `translation.translation_service`.
   - «Startup complete»
4. **Lifespan `yield`'ит управление обратно uvicorn'у.**
5. **Uvicorn начинает принимать HTTP-запросы.** Сервер готов.

При `Ctrl+C`:
- Uvicorn дожидается активных запросов
- Выполняется код после `yield`: «Shutting down»
- Процесс завершается

**Замечание про VRAM.** На 4 GB карте Whisper-large-v3-turbo (~2.5 GB) + NLLB fp16 (~1.3 GB) живут одновременно почти впритык. Demucs намеренно грузится на CPU, чтобы не перегружать GPU: его вклад на CPU — +60–90 с к обработке песни, что приемлемо на фоне самой транскрипции.

---

## 6. Файл `main.py`: точка входа

```python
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
```

**Важная деталь:** `transcription.whisper_service = ...` — это присваивание **атрибуту модуля**, не локальной переменной. После него внутри `routers/transcription.py` глобальная `whisper_service` (которая раньше была `None`) содержит настоящий объект. Это техника «инъекции зависимости через модульный атрибут» — более идиоматичный `app.state` / `Depends` тоже работает, но модульные переменные короче.

**Health-эндпоинт** — простой GET, возвращает `{"status": "ok"}`. Нужен для проверки «жив ли сервер» без загрузки тяжёлых ресурсов и для автоматических health-чеков.

---

## 7. Файл `services/whisper_service.py`: распознавание речи

```python
DEFAULT_MODEL = "mobiuslabsgmbh/faster-whisper-large-v3-turbo"
```

Это Hugging Face model ID — faster-whisper резолвит такие идентификаторы через `huggingface_hub` и скачивает модель в локальный кеш (`~/.cache/huggingface/hub/`). Почему именно large-v3-turbo: state-of-the-art по качеству, «Turbo» примерно в 5 раз быстрее обычной large-v3 при почти том же качестве, требует около 4-6 ГБ VRAM.

```python
class WhisperService:
    def __init__(self):
        model_id = os.getenv("WHISPER_MODEL", DEFAULT_MODEL)
        try:
            self.model = WhisperModel(model_id, device="cuda", compute_type="float16")
        except Exception:
            self.model = WhisperModel(model_id, device="cpu", compute_type="int8")
```

**GPU с fallback на CPU.** Пытаемся загрузить на GPU в fp16; если не получилось — ловим любое исключение и грузим на CPU в int8. `float16` на CPU не поддерживается большинством процессоров, а `int8` на CPU работает заметно быстрее `float32` при минимальной потере качества.

```python
def transcribe(self, audio_path, language=None, cancel_event=None):
    segments_gen, info = self.model.transcribe(audio_path, beam_size=5, language=language)
    collected = []
    for segment in segments_gen:
        if cancel_event is not None and cancel_event.is_set():
            raise TranscriptionCancelled()
        collected.append(segment)
    return info, collected
```

**Метод синхронный** (не `async def`) — faster-whisper не имеет async API. Роутер обернёт его в `asyncio.to_thread`.

**Важное:** `segments_gen` — это **ленивый генератор**, декодирование происходит при итерации. Мы итерируем вручную и проверяем `cancel_event` **между сегментами**, чтобы дать клиенту возможность прервать длинный файл. `list(segments_gen)` сработал бы тоже, но прерывание в середине файла тогда невозможно.

`beam_size=5` — стандартный компромисс между точностью и скоростью. `language=None` — модель сама детектирует язык по первым 30 секундам; если указан код (`"en"`, `"ru"` и т. д.) — детекция пропускается.

---

## 8. Файл `services/separation_service.py`: выделение вокала

```python
DEFAULT_MODEL = "htdemucs"  # Hybrid Transformer Demucs v4
```

Demucs — библиотека для разделения музыкальных треков на инструментальные стемы (вокал, барабаны, бас, прочее). Нам нужен только **вокал**: на очищенном от музыки голосе Whisper работает значительно точнее, особенно на песнях с громким аккомпанементом.

**Почему CPU, а не GPU.** GTX 1650 (4 GB) уже занята Whisper и NLLB. Добавление Demucs туда приведёт к OOM. На CPU htdemucs обрабатывает 3-4 минутный трек за 60-90 секунд — приемлемо на фоне самого Whisper.

```python
def extract_vocals(self, audio_path, output_path, cancel_event=None):
    if cancel_event is not None and cancel_event.is_set():
        raise SeparationCancelled()

    wav = AudioFile(audio_path).read(...)
    mean = ref.mean(); std = ref.std()
    wav_normalized = (wav - mean) / std

    sources = apply_model(self.model, wav_normalized[None], device="cpu", progress=False)[0]
    sources = sources * std + mean

    if cancel_event is not None and cancel_event.is_set():
        raise SeparationCancelled()

    vocals = sources[self.vocal_index]
    save_audio(vocals, output_path, samplerate=self.model.samplerate)
```

**Нормализация.** Demucs обучался на z-нормализованных (mean=0, std=1) входах; без этого качество заметно падает. После инференса мы «разнормализуем» выход, чтобы амплитуда вокала соответствовала исходной.

**Ограничение отмены.** Demucs не имеет внутреннего хука прогресса/прерывания, поэтому `cancel_event` проверяется **только до и после** тяжёлого `apply_model`. Если клиент закрыл соединение посреди разделения — сервер всё равно доведёт текущий `apply_model` до конца, и только потом отдаст 499. Для песен 3-4 минуты это +60-90 с задержки на отмену — жить можно.

**Результат** — WAV-файл только с вокальным стемом, который дальше передаётся в Whisper.

---

## 9. Файл `services/translation_service.py`: перевод

```python
DEFAULT_MODEL = "facebook/nllb-200-distilled-600M"

NLLB_LANG_CODES = {
    "en": "eng_Latn",
    "ru": "rus_Cyrl",
}
```

**NLLB-200-distilled-600M** — дистиллированная версия большой NLLB-200 от Meta. ~2.4 GB на диске, ~1.3 GB VRAM в fp16. Качество en→ru заметно лучше Opus-MT, а 1.3B-сестра не влезает на 4 GB вместе с Whisper.

Лицензия: CC-BY-NC 4.0 (некоммерческое использование — для пет-проекта OK).

**NLLB-коды языков** — не ISO 639-1, а BCP-47-подобные с суффиксом скрипта: `eng_Latn`, `rus_Cyrl` и т. д. Клиент шлёт короткий код (`en`, `ru`), мы мапим. **Whitelist — только en→ru**; попытка любой другой пары бросает `ValueError`, который роутер превращает в 400.

```python
def translate(self, segments, source_language, target_language):
    if source_language != "en" or target_language != "ru":
        raise ValueError(...)

    # Пустые строки отфильтровываем — NLLB на них галлюцинирует ("Thanks for watching!")
    non_empty_indices, non_empty_texts = [], []
    for i, s in enumerate(segments):
        if s and s.strip():
            non_empty_indices.append(i)
            non_empty_texts.append(s)

    self.tokenizer.src_lang = src_lang
    forced_bos_token_id = self._target_lang_token_id(tgt_lang)

    translated_non_empty = []
    for start in range(0, len(non_empty_texts), self.batch_size):
        batch = non_empty_texts[start:start + self.batch_size]
        translated_non_empty.extend(self._translate_batch(batch, forced_bos_token_id))

    result = list(segments)
    for idx, translation in zip(non_empty_indices, translated_non_empty):
        result[idx] = translation
    return result
```

**Почему фильтруем пустые строки.** NLLB склонна галлюцинировать фразы типа «Thanks for watching!» и имена YouTube-каналов, если подать ей пустой или состоящий из пробелов текст. Мы прогоняем через модель только непустые строки, а пустые оставляем в выходе нетронутыми (`result = list(segments)` + замена по индексам).

**`tokenizer.src_lang`** — у NLLB-токенизатора это stateful-атрибут, который управляет тем, какой токен языка добавляется в начало входа. Ставим один раз на запрос.

**`forced_bos_token_id`** — задаёт первый декодер-токен, заставляя генерацию переводить именно в целевой язык. У NLLB сам код (`rus_Cyrl`) — это реальный токен в словаре, найденный через `convert_tokens_to_ids`.

**Батчинг.** Маленький батч (8) — на CPU больше особо не помогает (не latency-bound), а VRAM на GPU мы экономим.

**Генерация** — `num_beams=4, max_new_tokens=512` под `@torch.inference_mode()` (отключает autograd, экономит память).

---

## 10. Файл `models/schemas.py`: контракт API

```python
class SegmentResponse(BaseModel):
    start: float
    end: float
    text: str

class TranscriptionResponse(BaseModel):
    language: str
    segments: list[SegmentResponse]

class TranslateRequest(BaseModel):
    segments: list[str]
    source_language: str
    target_language: str

class TranslateResponse(BaseModel):
    translated_segments: list[str]
```

Это формальное описание того, как выглядят данные между сервером и клиентом. FastAPI использует схемы для:
1. **Валидации входа.** Невалидный JSON → автоматический 422.
2. **Сериализации выхода.** Роутер возвращает Pydantic-модель, FastAPI сам делает `.model_dump()` и `json.dumps(...)`.
3. **Документации.** `http://host:8000/docs` — автосгенерированный Swagger UI.

**TranslateRequest — только текст, без тайм-кодов.** Тайм-коды клиент хранит у себя и после получения ответа сам смёрживает их обратно по индексам. Это экономит трафик и держит схему простой.

**Длина `translated_segments` всегда равна длине входного `segments`** — это контракт. Клиент полагается на это.

---

## 11. Файл `routers/transcription.py`: обработка загрузки файла

Это самый сложный файл в проекте. Разберу его по блокам.

### 11.1 Импорты и модульное состояние

```python
import asyncio, logging, os, shutil, tempfile, threading

from fastapi import APIRouter, File, Form, HTTPException, Request, UploadFile

from models.schemas import SegmentResponse, TranscriptionResponse
from services.separation_service import SeparationCancelled, SeparationService
from services.whisper_service import TranscriptionCancelled, WhisperService

router = APIRouter()

whisper_service: WhisperService | None = None
separation_service: SeparationService | None = None

_transcription_lock = asyncio.Semaphore(1)

MAX_FILE_SIZE_BYTES = 30 * 1024 * 1024  # 30 MB
ALLOWED_AUDIO_EXTENSIONS = {
    ".mp3", ".wav", ".m4a", ".flac", ".ogg", ".oga",
    ".aac", ".wma", ".opus", ".webm",
}
```

**`whisper_service` и `separation_service` — модульные атрибуты**, заполняются lifespan'ом при старте. Семафор один на оба сервиса, потому что они работают последовательно внутри одного запроса.

**`MAX_FILE_SIZE_BYTES = 30 МБ`** — синхронизовано с константой клиента `MAX_AUDIO_FILE_SIZE_BYTES`. Клиент показывает то же сообщение об ошибке.

### 11.2 Декоратор эндпоинта и защита готовности

```python
@router.post("/transcribe", response_model=TranscriptionResponse)
async def transcribe_audio(
    request: Request,
    file: UploadFile = File(...),
    language: str = Form(None),
):
    if whisper_service is None or separation_service is None:
        raise HTTPException(status_code=503, detail="Models are not ready")
```

**Параметры:**
- `request: Request` — нужен для `request.is_disconnected()` в watcher'е.
- `file: UploadFile = File(...)` — обязательное поле `multipart/form-data`.
- `language: str = Form(None)` — опциональный ISO-код языка (клиент его не шлёт, но сервер принимает на будущее).

**503 на незагруженные модели** — защита от редкого race condition, когда запрос пришёл между стартом uvicorn и завершением lifespan.

### 11.3 Валидация размера и типа

```python
if file.size is not None and file.size > MAX_FILE_SIZE_BYTES:
    raise HTTPException(413, detail=f"File too large: ...")

content_type = (file.content_type or "").lower()
original_ext = os.path.splitext(file.filename or "")[1].lower()
is_audio_content_type = content_type.startswith("audio/")
is_known_extension = original_ext in ALLOWED_AUDIO_EXTENSIONS
if not is_audio_content_type and not is_known_extension:
    raise HTTPException(415, detail=f"Unsupported file type: ...")
```

**Размер:** `file.size` может быть `None`, если клиент не прислал `Content-Length`. Тогда пропускаем проверку (риск, но выбор осознанный).

**Тип:** приняли файл, если **хотя бы одно** из двух: `content_type` начинается с `audio/` или расширение в белом списке. Android через SAF часто шлёт `application/octet-stream`, поэтому проверка через OR, а не AND — компромисс между строгостью и совместимостью с клиентом.

### 11.4 Сохранение во временные файлы

```python
suffix = original_ext or ".bin"
tmp_path: str | None = None
vocals_path: str | None = None
try:
    with tempfile.NamedTemporaryFile(delete=False, suffix=suffix) as tmp:
        shutil.copyfileobj(file.file, tmp)
        tmp_path = tmp.name

    with tempfile.NamedTemporaryFile(delete=False, suffix=".wav") as vtmp:
        vocals_path = vtmp.name
```

**Два временных файла:** `tmp_path` — оригинал от клиента; `vocals_path` — куда Demucs запишет вокальный стем. Оба создаём **до** тяжёлых операций, чтобы `finally` всегда знал, что удалять, даже если что-то упало в середине.

**`shutil.copyfileobj(file.file, tmp)`** копирует чанками по 16 КБ — не грузит весь файл в память. Да, синхронно, но для 30 МБ достаточно быстро.

### 11.5 Watcher отмены + сериализация + два этапа ML

```python
cancel_event = threading.Event()

async def watch_disconnect() -> None:
    try:
        while not cancel_event.is_set():
            if await request.is_disconnected():
                cancel_event.set()
                return
            await asyncio.sleep(0.5)
    except asyncio.CancelledError:
        pass

async with _transcription_lock:
    watcher = asyncio.create_task(watch_disconnect())
    try:
        # Stage 1: vocal separation
        await asyncio.to_thread(
            separation_service.extract_vocals,
            tmp_path, vocals_path, cancel_event,
        )
        # Stage 2: transcribe the vocal stem
        normalized_language = language if language else None
        info, segments = await asyncio.to_thread(
            whisper_service.transcribe,
            vocals_path, normalized_language, cancel_event,
        )
    finally:
        cancel_event.set()
        watcher.cancel()
```

**Семафор взят на оба этапа целиком** — separation и whisper работают на общих ML-ресурсах, и имеет смысл не пускать сюда следующий запрос до конца всей обработки.

**Watcher запускается внутри семафора**, чтобы отменять только реально идущую работу, а не ожидание очереди.

**`normalized_language`** — нормализуем пустую строку в `None`, иначе faster-whisper получит `language=""` и упадёт на детекции. Android этого поля не передаёт, но защита стоит копейки.

**`finally` в блоке семафора** критически важен: он гарантирует, что watcher остановится даже на success-пути. Без этого он остался бы висеть до следующего `request.is_disconnected()` и кушал CPU.

### 11.6 Формирование ответа

```python
return TranscriptionResponse(
    language=info.language,
    segments=[
        SegmentResponse(start=s.start, end=s.end, text=s.text.strip())
        for s in segments
    ],
)
```

**`s.text.strip()`** — faster-whisper часто возвращает текст с ведущим пробелом; обрезаем.

### 11.7 Обработка ошибок

```python
except HTTPException:
    raise
except (TranscriptionCancelled, SeparationCancelled):
    raise HTTPException(status_code=499, detail="Job cancelled by client")
except Exception as e:
    logger.exception("Transcription failed")
    raise HTTPException(status_code=500, detail=f"Transcription failed: {e}")
```

- Любой явный `HTTPException` (413, 415, 503) пробрасываем как есть.
- Отмена от клиента — **499 Client Closed Request**. Это nginx-конвенция; клиента уже нет, но логи выглядят честно. Именно этот код клиент (см. `ErrorMessage.kt`) превращает в сообщение «Транскрибация отменена».
- Всё остальное — **500** с логированием полного traceback через `logger.exception(...)` и кратким сообщением для клиента.

### 11.8 Cleanup

```python
finally:
    for path in (tmp_path, vocals_path):
        if path and os.path.exists(path):
            try:
                os.unlink(path)
            except OSError as e:
                logger.warning(f"Failed to delete temp file {path}: {e}")
```

Удаляем оба временных файла. `finally` срабатывает всегда — и при успехе, и при исключении. Если `os.unlink` упадёт (например, файл заблокирован антивирусом) — не валимся, пишем warning и идём дальше; ОС подчистит рано или поздно.

---

## 12. Файл `routers/translation.py`: обработка перевода

```python
import asyncio, logging
from fastapi import APIRouter, HTTPException

from models.schemas import TranslateRequest, TranslateResponse
from services.translation_service import TranslationService

router = APIRouter()
translation_service: TranslationService | None = None

_translation_lock = asyncio.Semaphore(1)


@router.post("/translate", response_model=TranslateResponse)
async def translate(request: TranslateRequest):
    if translation_service is None:
        raise HTTPException(503, detail="Translation service not initialized")

    try:
        async with _translation_lock:
            translated = await asyncio.to_thread(
                translation_service.translate,
                request.segments,
                request.source_language,
                request.target_language,
            )
    except ValueError as e:
        raise HTTPException(400, detail=str(e))
    except Exception as e:
        logger.exception("Translation failed")
        raise HTTPException(500, detail=f"Translation failed: {e}")

    return TranslateResponse(translated_segments=translated)
```

**По сравнению с `/transcribe` всё проще:**
- Вход — JSON, валидируется Pydantic'ом автоматически (несоответствие схеме → 422).
- Нет работы с файлами.
- Нет отмены — перевод короткий, watcher не нужен.
- Есть **свой** семафор (`_translation_lock`), потому что `model.generate()` NLLB мутирует состояние единственного инстанса и concurrent-вызовы его портят.
- Есть `asyncio.to_thread` — `generate()` с beam search на CPU занимает секунды, без обёртки бы заблокировался event loop.
- `ValueError` (неподдерживаемая языковая пара) → **400** (клиентская ошибка).
- Любое другое исключение → **500** с traceback в лог.

**Важно:** `translation_service.translate` **сохраняет порядок и длину списка**, заменяя только непустые строки в позициях их индексов. Клиент может мёржить результат с тайм-кодами по индексам без дополнительных проверок.

---

## 13. Отмена запроса клиентом

Механика отмены — заметная фича `/transcribe`, стоит отдельного раздела.

**Кто участвует:**
- Корутина-эндпоинт (`transcribe_audio`)
- Корутина-наблюдатель (`watch_disconnect`)
- Два блокирующих рабочих потока (Demucs в `extract_vocals`, Whisper в `transcribe`)
- Объект `threading.Event` — общий «флажок отмены»

**Как это работает:**

1. При начале тяжёлой работы создаётся `cancel_event = threading.Event()`.
2. `watch_disconnect` раз в 500 мс спрашивает `request.is_disconnected()`. Если `True` — ставит event.
3. `extract_vocals` проверяет event **до и после** `apply_model` (внутри хука нет, Demucs не даёт). Если event — бросает `SeparationCancelled`.
4. `whisper_service.transcribe` проверяет event **между сегментами** декодирования. Если event — бросает `TranscriptionCancelled`.
5. Роутер ловит оба типа исключений в одном `except` и отдаёт **499**.
6. В `finally` семафора ставим `cancel_event.set()` и `watcher.cancel()` — чтобы watcher гарантированно вышел даже на success-пути.

**Границы отмены:**
- Whisper — гранулярность «сегмент», это примерно 1-5 секунд аудио.
- Demucs — гранулярность «весь apply_model», это 60-90 секунд на CPU. Отмена посреди разделения сработает только когда Demucs доведёт текущий вызов до конца.

---

## 14. Полный путь одного запроса транскрипции

Проследим запрос Android-клиента сквозь сервер.

### Шаг 0: Клиент формирует запрос

Android OkHttp собирает `multipart/form-data` запрос:
```
POST /transcribe HTTP/1.1
Host: 192.168.137.1:8000
Content-Type: multipart/form-data; boundary=----boundary123
Content-Length: 5242880

------boundary123
Content-Disposition: form-data; name="file"; filename="song.mp3"
Content-Type: audio/mpeg

<бинарные данные MP3-файла>
------boundary123--
```

### Шаг 1: TCP + роутинг + парсинг

Uvicorn принимает соединение, парсит хедеры, находит функцию-обработчик `transcribe_audio` через `app.include_router(...)`, `python-multipart` парсит тело, создаётся `UploadFile` с ленивым доступом к содержимому.

### Шаг 2: Проверки

- `whisper_service` и `separation_service` не `None` — OK.
- Размер < 30 МБ — OK.
- `content_type="audio/mpeg"` — OK.

### Шаг 3: Копирование + создание путей

Созданы `tmp_path` (оригинал MP3) и `vocals_path` (будущий WAV-вокал).

### Шаг 4: Захват семафора + запуск watcher'а

Если уже идёт другая транскрипция — встаём в очередь. Как только освободится — захватываем, стартует `watch_disconnect`.

### Шаг 5: Demucs (60-90 с на CPU)

`asyncio.to_thread(separation_service.extract_vocals, tmp_path, vocals_path, cancel_event)`. Потоковый вызов Demucs, event loop свободен. Результат — WAV-файл с вокалом в `vocals_path`.

### Шаг 6: Whisper (5-30 с на GPU)

`asyncio.to_thread(whisper_service.transcribe, vocals_path, None, cancel_event)`. Модель прогоняет вокал через GPU, итератор сегментов собирается с проверкой `cancel_event` между шагами. Возвращается `(info, [Segment, ...])`.

### Шаг 7: Освобождение семафора

`finally` ставит `cancel_event`, отменяет watcher, выходит из `async with`.

### Шаг 8: Формирование ответа

```python
TranscriptionResponse(
    language="ru",
    segments=[SegmentResponse(start=0.0, end=2.5, text="Первая строка"), ...],
)
```

FastAPI сериализует в JSON, отправляет клиенту с `Content-Type: application/json`.

### Шаг 9: Cleanup

`finally` (внешний) удаляет `tmp_path` и `vocals_path`.

### Шаг 10: Клиент парсит

Android: Retrofit + kotlinx.serialization превращает JSON в `TranscriptionDto` → маппер → `Transcription` в domain → `TranscribedAudio` → Room.

---

## 15. Обработка ошибок: какие ответы получит клиент

| Сценарий | HTTP-код | Ответ | Сообщение клиенту |
|----------|----------|-------|-------------------|
| Успех | 200 | JSON с результатом | — |
| Файл > 30 МБ | 413 | `{"detail": "File too large: ..."}` | «Файл слишком большой. Максимальный размер — 30 МБ.» |
| Файл не аудио | 415 | `{"detail": "Unsupported file type: ..."}` | «Формат файла не поддерживается.» |
| Клиент отменил запрос | 499 | `{"detail": "Job cancelled by client"}` | «Транскрибация отменена.» |
| Модели ещё грузятся | 503 | `{"detail": "Models are not ready"}` | «Сервер ещё не готов — идёт загрузка модели. Попробуйте через минуту.» |
| Неподдерживаемая пара языков | 400 | `{"detail": "Unsupported language pair: ..."}` | «Ошибка запроса к серверу (код 400).» |
| Невалидный JSON на `/translate` | 422 | Автоматически от Pydantic | Попадает в «Ошибка запроса к серверу». |
| Whisper/Demucs/NLLB упали | 500 | `{"detail": "... failed: ..."}` | «Внутренняя ошибка сервера. Попробуйте позже.» |
| Несуществующий путь | 404 | Автоматически от FastAPI | Попадает в «Ошибка запроса к серверу». |

Сопоставление HTTP-кодов с сообщениями клиента — в `presentation/ErrorMessage.kt`.

---

## 16. Thread-safety и параллельные запросы

### 16.1 Почему это важно

Все три модели не потокобезопасны на одном инстансе:
- **WhisperModel** — мутирует GPU-буферы, beam search, KV-кеш CTranslate2.
- **Demucs (htdemucs)** — stateful PyTorch-модуль.
- **NLLB** — `model.generate()` с beam search держит стейт между шагами.

Concurrent-вызов любой из них двумя потоками на одном объекте → повреждение данных, иногда краш CUDA-контекста.

### 16.2 Что защищает

- `_transcription_lock = asyncio.Semaphore(1)` в `routers/transcription.py` — сериализует `/transcribe` (покрывает и Demucs, и Whisper разом).
- `_translation_lock = asyncio.Semaphore(1)` в `routers/translation.py` — сериализует `/translate`.

Семафоры **независимы**: `/transcribe` и `/translate` могут выполняться одновременно. Это ОК по thread-safety (разные модели), но создаёт риск по VRAM — см. ниже.

### 16.3 Event loop не блокируется

Пока 9 запросов ждут свой семафор, они **не занимают поток event loop'а**. Event loop в это время обслуживает `/health`, принимает новые соединения, парсит тела запросов. Это и есть главное преимущество async-модели.

### 16.4 Оговорка: VRAM

На 4 GB GPU Whisper (~2.5 GB) + NLLB (~1.3 GB) уже близко к лимиту. Если `/translate` придёт посреди `/transcribe` и оба пойдут на GPU, возможен OOM. В нашем use-case (один пользователь) вероятность низкая. Если хочешь полностью обезопаситься — объедини оба семафора в один «GPU-семафор», либо принудительно перенеси NLLB на CPU.

---

## 17. Работа с временными файлами

Клиент шлёт аудио, нам нужно положить его на диск (Demucs и faster-whisper читают с диска). Варианты были:

1. **Не сохранять, передавать в памяти** — не поддерживается ни Demucs, ни faster-whisper.
2. **Сохранять в постоянную папку типа `uploads/`** — коллизии имён, забитый диск.
3. **`tempfile`** — наш выбор.

### `tempfile.NamedTemporaryFile`

- Гарантирует уникальное имя в системной папке временных файлов (`%TEMP%` / `/tmp`).
- `delete=False` — потому что мы хотим использовать путь к файлу после закрытия `with`-блока. Ручная очистка в `finally`.
- `suffix=".mp3"` / `suffix=".wav"` — расширение подсказывает ffmpeg формат декодирования.

### Очистка

В `finally` удаляем **оба** файла (`tmp_path` и `vocals_path`). Защита:
- ОС тоже чистит свой tmp-каталог (Linux — при старте, Windows — периодически).
- Если сервер крашнется — файлы останутся, но ОС их приберёт.
- `os.unlink` обёрнут в `try/except OSError` — не падаем на залоченных файлах.

---

## 18. Как запустить сервер

### 18.1 Подготовка окружения (один раз)

```
cd C:\Users\genna\MyTranscribeApp\MyServer\MyServer
python -m venv .venv
.venv\Scripts\activate
pip install -r requirements.txt
```

Первая установка `torch`, `faster-whisper`, `demucs`, `transformers` может занять 10+ минут — зависимости очень большие.

### 18.2 Запуск

```
.venv\Scripts\activate
uvicorn main:app --host 0.0.0.0 --port 8000
```

- `main:app` — `app` в модуле `main.py`.
- `--host 0.0.0.0` — слушать на всех интерфейсах (иначе Android с телефона не достучится).
- `--port 8000` — порт.

**Что увидишь в логах при успешном старте:**
```
INFO:     Started server process [12345]
INFO:     Waiting for application startup.
[INFO] __main__: Starting up: loading Whisper model...
[INFO] services.whisper_service: Whisper loaded on CUDA
[INFO] __main__: Starting up: loading separation model...
[INFO] services.separation_service: Demucs loaded. Sources: ['drums', 'bass', 'other', 'vocals']
[INFO] __main__: Starting up: loading translation model...
[INFO] services.translation_service: Translation model loaded on CUDA (float16)
[INFO] __main__: Startup complete
INFO:     Application startup complete.
INFO:     Uvicorn running on http://0.0.0.0:8000
```

Первый холодный старт — 30-60 секунд (подгружаются три модели).

### 18.3 Запуск с другими моделями (env-переменные)

- `WHISPER_MODEL=small` — маленькая быстрая модель для разработки.
- `DEMUCS_MODEL=htdemucs_ft` — файн-тюн htdemucs (чуть лучше качество, больше весов).
- `TRANSLATION_MODEL=facebook/nllb-200-distilled-1.3B` — если есть свободная VRAM.
- `TRANSLATION_BATCH_SIZE=16` — увеличить батч (при достатке VRAM).

PowerShell:
```
$env:WHISPER_MODEL="small"; uvicorn main:app --host 0.0.0.0 --port 8000
```

### 18.4 Запуск без GPU

Whisper и NLLB автоматически fallback'нутся на CPU при отсутствии CUDA. Demucs и так на CPU. На CPU всё работает, но примерно в 5-20 раз медленнее.

---

## 19. Как протестировать

### 19.1 Проверка жив ли сервер

```
curl http://localhost:8000/health
```

Ответ: `{"status":"ok"}`

### 19.2 Транскрипция через curl

```
curl -X POST http://localhost:8000/transcribe -F "file=@C:\path\to\test.mp3"
```

Опционально — с языком:
```
curl -X POST http://localhost:8000/transcribe -F "file=@test.mp3" -F "language=en"
```

### 19.3 Перевод через curl

```
curl -X POST http://localhost:8000/translate ^
    -H "Content-Type: application/json" ^
    -d "{\"segments\":[\"Hello\",\"World\"],\"source_language\":\"en\",\"target_language\":\"ru\"}"
```

### 19.4 Swagger UI

```
http://localhost:8000/docs
```

Интерактивный UI со всеми эндпоинтами и схемами.

### 19.5 Проверка отмены

1. Запусти `/transcribe` на длинный файл через curl.
2. Нажми `Ctrl+C` до завершения.
3. В логах сервера должно быть `Client disconnected, cancelling job...`, потом `Transcription failed: Job cancelled by client` и 499 в access-логе.

---

## 20. Troubleshooting: типичные проблемы

### «Models are not ready» (503)

Модели ещё грузятся (после старта процесса или после выставления `--reload` с изменённым кодом). Подожди 30-60 секунд.

### CUDA не стартует, fallback на CPU

- Проверь `nvidia-smi` — работает ли драйвер.
- Проверь, какое колесо `ctranslate2` установилось (должна быть GPU-сборка). Можно переустановить: `pip install --force-reinstall ctranslate2`.
- `torch.cuda.is_available()` в Python-консоли должно возвращать `True`.

### Out of memory на GPU

Whisper + NLLB впритык на 4 GB. Если не влезают:
- Переведи NLLB на CPU (`TRANSLATION_MODEL` трогать не надо — достаточно `CUDA_VISIBLE_DEVICES=""` только на этот процесс, но это выключит и Whisper). Проще — форкни `TranslationService.__init__` и выставь `device="cpu"` жёстко.
- Возьми Whisper поменьше (`WHISPER_MODEL=medium`).

### Транскрипция песни вышла неточной

- Попробуй другую модель Demucs: `DEMUCS_MODEL=htdemucs_ft`.
- Если в песне очень тихий вокал, повысь нормализацию вручную (см. `separation_service.py`). Но обычно помогает сразу.
- Укажи язык явно через `-F "language=en"` — модель не будет тратить первые 30 секунд на детекцию.

### Android клиент не достукивается

1. `uvicorn` запущен с `--host 0.0.0.0`, а не `127.0.0.1`.
2. Файрвол не блокирует порт 8000.
3. Телефон в той же сети.
4. В `DataModule.kt` правильный IP сервера.

### Модель не найдена в кеше

При первом запуске HF-модели качаются в `~/.cache/huggingface/hub/`. Это может занять время на медленном интернете. Можно указать явный путь через env-переменную, если модель лежит где-то ещё.

### Логи не показывают нужной детализации

```python
logging.basicConfig(level=logging.DEBUG, ...)
```

---

Конец. Если что-то осталось непонятным — спрашивай.
