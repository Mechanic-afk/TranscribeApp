from pydantic import BaseModel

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