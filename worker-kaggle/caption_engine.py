import logging
import os
from dataclasses import dataclass
from typing import Iterable, Sequence

from tts_engine import SceneAudio

logger = logging.getLogger("draftflow.captions")


@dataclass(frozen=True)
class WordTiming:
    word: str
    start: float
    end: float


def format_ass_timestamp(seconds: float) -> str:
    total_cs = max(0, int(round(seconds * 100)))
    hours = total_cs // 360000
    minutes = (total_cs % 360000) // 6000
    secs = (total_cs % 6000) // 100
    cs = total_cs % 100
    return f"{hours}:{minutes:02d}:{secs:02d}.{cs:02d}"


def _load_wav_float32(audio_path: str):
    """Read a 16kHz mono PCM WAV file into a float32 numpy array, avoiding PyAV av.open() quirks."""
    import wave
    import numpy as np

    with wave.open(audio_path, "rb") as wf:
        frames = wf.readframes(wf.getnframes())
    return np.frombuffer(frames, dtype=np.int16).astype(np.float32) / 32768.0


def extract_word_timings_whisper(
    audio_path: str,
    model_size: str = "base",
    language: str | None = None,
) -> list[WordTiming]:
    """Use faster-whisper on CUDA (if available) or CPU to obtain word-level timestamps."""
    from faster_whisper import WhisperModel

    device = "cpu"
    compute_type = "int8"
    try:
        import torch
        if torch.cuda.is_available():
            device = "cuda"
            compute_type = "float16"
    except Exception:
        pass

    model = WhisperModel(model_size, device=device, compute_type=compute_type)
    audio_input = _load_wav_float32(audio_path) if audio_path.lower().endswith(".wav") else audio_path
    segments, _ = model.transcribe(
        audio_input,
        word_timestamps=True,
        language=language,
        task="transcribe",
    )
    words: list[WordTiming] = []
    for seg in segments:
        if not seg.words:
            continue
        for w in seg.words:
            clean = (w.word or "").strip()
            if clean:
                words.append(WordTiming(word=clean, start=float(w.start), end=float(w.end)))
    return words


def build_proportional_word_timings(scene_audios: Sequence[SceneAudio]) -> list[WordTiming]:
    """Deterministic fallback timing when faster-whisper is unavailable or audio is silent."""
    timings: list[WordTiming] = []
    cursor = 0.0
    for scene in scene_audios:
        tokens = [tok for tok in (scene.narration or "").split() if tok]
        if tokens:
            speak_window = max(0.5, scene.audio_duration)
            step = speak_window / len(tokens)
            for idx, tok in enumerate(tokens):
                start = cursor + idx * step
                end = min(cursor + speak_window, start + step * 0.95)
                timings.append(WordTiming(word=tok, start=start, end=max(start + 0.05, end)))
        cursor += scene.scene_duration
    return timings


def group_words_into_captions(
    words: Sequence[WordTiming],
    words_per_line: int = 3,
) -> list[tuple[float, float, str]]:
    """Group consecutive words into punchy short-form caption blocks with active-word highlight."""
    events: list[tuple[float, float, str]] = []
    for i in range(0, len(words), words_per_line):
        chunk = words[i : i + words_per_line]
        if not chunk:
            continue
        for active_idx, active_word in enumerate(chunk):
            parts = []
            for j, w in enumerate(chunk):
                safe_word = w.word.replace("{", "").replace("}", "")
                if j == active_idx:
                    parts.append(r"{\c&H00D4FF&}" + safe_word + r"{\c&HFFFFFF&}")
                else:
                    parts.append(safe_word)
            start = active_word.start
            end = chunk[active_idx + 1].start if active_idx + 1 < len(chunk) else active_word.end
            if end <= start:
                end = start + 0.12
            events.append((start, end, " ".join(parts)))
    return events


def write_ass_subtitles(
    output_path: str,
    words: Sequence[WordTiming],
    width: int,
    height: int,
) -> str:
    os.makedirs(os.path.dirname(output_path), exist_ok=True)
    is_portrait = height >= width
    font_size = 66 if is_portrait else 48
    margin_v = 340 if is_portrait else 70

    header = f"""[Script Info]
ScriptType: v4.00+
PlayResX: {width}
PlayResY: {height}
ScaledBorderAndShadow: yes

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Default,DejaVu Sans,{font_size},&H00FFFFFF,&H0000D4FF,&H00101010,&H80000000,-1,0,0,0,100,100,0,0,1,4,2,2,60,60,{margin_v},1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
"""
    events = group_words_into_captions(words, words_per_line=3)
    lines = [header]
    for start, end, text in events:
        lines.append(
            f"Dialogue: 0,{format_ass_timestamp(start)},{format_ass_timestamp(end)},Default,,0,0,0,,{text}\n"
        )

    with open(output_path, "w", encoding="utf-8") as fh:
        fh.writelines(lines)
    return output_path


def generate_captions(
    combined_audio_path: str,
    scene_audios: Sequence[SceneAudio],
    output_ass_path: str,
    width: int,
    height: int,
    whisper_model: str = "base.en",
    use_whisper: bool = True,
    language: str | None = None,
) -> str:
    words: list[WordTiming] = []
    if use_whisper and os.path.exists(combined_audio_path):
        try:
            words = extract_word_timings_whisper(
                combined_audio_path,
                model_size=whisper_model,
                language=language,
            )
        except Exception as exc:
            logger.warning("Whisper caption alignment failed (%s); using proportional timings", exc)

    if not words:
        words = build_proportional_word_timings(scene_audios)

    return write_ass_subtitles(output_ass_path, words, width=width, height=height)
