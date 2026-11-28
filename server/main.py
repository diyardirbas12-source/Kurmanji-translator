import os
import shutil
import tempfile
from pathlib import Path

from fastapi import FastAPI, UploadFile, File, Form, HTTPException
from faster_whisper import WhisperModel
from transformers import AutoTokenizer, AutoModelForSeq2SeqLM

app = FastAPI(title="Kurmanji Translator Omega API", version="0.1.0")
ASR_MODEL = os.getenv("ASR_MODEL", "large-v3")
TRANSLATION_MODEL = os.getenv("TRANSLATION_MODEL", "facebook/nllb-200-distilled-600M")
DEVICE = os.getenv("DEVICE", "cpu")
COMPUTE = os.getenv("COMPUTE_TYPE", "int8")

asr = None
tokenizer = None
translator = None


@app.on_event("startup")
def load_models():
    global asr, tokenizer, translator
    asr = WhisperModel(ASR_MODEL, device=DEVICE, compute_type=COMPUTE)
    tokenizer = AutoTokenizer.from_pretrained(TRANSLATION_MODEL)
    translator = AutoModelForSeq2SeqLM.from_pretrained(TRANSLATION_MODEL)


def stamp(seconds):
    ms = int(seconds * 1000)
    h, ms = divmod(ms, 3600000)
    m, ms = divmod(ms, 60000)
    s, ms = divmod(ms, 1000)
    return f"{h:02}:{m:02}:{s:02},{ms:03}"


def to_srt(segments):
    out = []
    for i, seg in enumerate(segments, 1):
        start = max(0, seg["start"])
        end = max(start, seg["end"])
        out += [str(i), f"{stamp(start)} --> {stamp(end)}", seg["text"].strip(), ""]
    return "\n".join(out)


def translate_text(text, target_code):
    tokenizer.src_lang = "kmr_Latn"
    inputs = tokenizer(text, return_tensors="pt", truncation=True, max_length=900)
    forced_id = tokenizer.convert_tokens_to_ids(target_code)
    generated = translator.generate(**inputs, forced_bos_token_id=forced_id, max_length=900)
    return tokenizer.batch_decode(generated, skip_special_tokens=True)[0]


@app.get("/health")
def health():
    return {"status": "ok", "asr_model": ASR_MODEL, "translation_model": TRANSLATION_MODEL}


@app.post("/v1/translate")
async def translate(file: UploadFile = File(...), arabic: bool = Form(True), english: bool = Form(True)):
    suffix = Path(file.filename or "upload.bin").suffix or ".bin"
    with tempfile.NamedTemporaryFile(delete=False, suffix=suffix) as tmp:
        shutil.copyfileobj(file.file, tmp)
        path = tmp.name
    try:
        segments_iter, info = asr.transcribe(
            path, language="ku", beam_size=5, vad_filter=True,
            initial_prompt="Kurmanji Kurdish spoken language. Preserve Kurmanji words and names."
        )
        segments = [{"start": s.start, "end": s.end, "text": s.text} for s in segments_iter]
        transcript = "\n".join(s["text"].strip() for s in segments)
        if not transcript.strip():
            raise HTTPException(422, "لم يتم التعرف على كلام واضح في الملف")
        result = {"transcript": transcript, "detected_language": info.language}
        if arabic:
            ar_segments = [dict(s, text=translate_text(s["text"], "arb_Arab")) for s in segments]
            result["arabic_srt"] = to_srt(ar_segments)
        if english:
            en_segments = [dict(s, text=translate_text(s["text"], "eng_Latn")) for s in segments]
            result["english_srt"] = to_srt(en_segments)
        return result
    except HTTPException:
        raise
    except Exception as exc:
        raise HTTPException(500, f"Processing failed: {type(exc).__name__}: {exc}")
    finally:
        os.unlink(path)
