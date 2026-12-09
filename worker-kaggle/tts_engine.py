import asyncio
import logging
import math
import os
import struct
import subprocess
import wave
from dataclasses import dataclass
from typing import Optional

logger = logging.getLogger("draftflow.tts")


@dataclass(frozen=True)
class SceneAudio:
    scene_number: int
    narration: str
    audio_path: str
    audio_duration: float
    scene_duration: float


def probe_media_duration(file_path: str, ffprobe_bin: str = "ffprobe") -> float:
    """Measure exact duration in seconds via ffprobe, with WAV fallback."""
    if file_path.lower().endswith(".wav"):
        try:
            with wave.open(file_path, "rb") as wf:
                frames = wf.getnframes()
                rate = wf.getframerate()
                if rate > 0:
                    return frames / float(rate)
        except Exception:
            pass

    cmd = [
        ffprobe_bin,
        "-v", "error",
        "-show_entries", "format=duration",
        "-of", "default=noprint_wrappers=1:nokey=1",
        file_path,
    ]
    result = subprocess.run(cmd, capture_output=True, text=True, check=True)
    return float(result.stdout.strip())


def generate_silent_wav(output_path: str, duration_seconds: float, sample_rate: int = 24000) -> None:
    os.makedirs(os.path.dirname(output_path), exist_ok=True)
    num_frames = max(1, int(math.ceil(duration_seconds * sample_rate)))
    with wave.open(output_path, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(sample_rate)
        wf.writeframes(struct.pack("<" + "h" * num_frames, *([0] * num_frames)))


async def _synthesize_edge_tts(text: str, voice: str, output_path: str) -> None:
    import edge_tts

    communicate = edge_tts.Communicate(text=text, voice=voice)
    await communicate.save(output_path)


def _synthesize_google_cloud_tts(text: str, voice: str, output_path: str) -> None:
    from google.cloud import texttospeech

    locale = "-".join(voice.split("-")[:2])
    client = texttospeech.TextToSpeechClient()
    response = client.synthesize_speech(
        input=texttospeech.SynthesisInput(text=text),
        voice=texttospeech.VoiceSelectionParams(
            language_code=locale,
            name=voice,
        ),
        audio_config=texttospeech.AudioConfig(
            audio_encoding=texttospeech.AudioEncoding.MP3,
        ),
    )
    if not response.audio_content:
        raise RuntimeError(f"Google Cloud TTS returned empty audio for voice {voice}")
    with open(output_path, "wb") as audio_file:
        audio_file.write(response.audio_content)


def synthesize_scene_audio(
    scene_number: int,
    narration: str,
    target_duration_seconds: float,
    output_dir: str,
    voice: str,
    ffprobe_bin: str = "ffprobe",
    mock_mode: bool = False,
    tts_backend: str = "edge",
) -> SceneAudio:
    os.makedirs(output_dir, exist_ok=True)
    clean_text = (narration or "").strip()

    if voice.startswith("hi-IN-"):
        devanagari = sum("\u0900" <= char <= "\u097f" for char in clean_text)
        if devanagari == 0:
            raise ValueError(
                f"Scene {scene_number} is set to Hindi voice {voice}, but narration contains no Devanagari text. "
                "Regenerate the storyboard with natural Hindi narration in Devanagari."
            )

    if mock_mode or not clean_text:
        wav_path = os.path.join(output_dir, f"scene_{scene_number:02d}.wav")
        dur = max(2.5, float(target_duration_seconds or 4.0))
        generate_silent_wav(wav_path, dur)
        return SceneAudio(scene_number, clean_text, wav_path, dur, dur)

    mp3_path = os.path.join(output_dir, f"scene_{scene_number:02d}.mp3")
    try:
        if tts_backend == "google-cloud":
            _synthesize_google_cloud_tts(clean_text, voice, mp3_path)
        elif tts_backend == "edge":
            asyncio.run(_synthesize_edge_tts(clean_text, voice, mp3_path))
        else:
            raise ValueError(f"Unsupported TTS_BACKEND: {tts_backend}")
        audio_dur = probe_media_duration(mp3_path, ffprobe_bin=ffprobe_bin)
        scene_dur = max(audio_dur + 0.30, 2.5)
        return SceneAudio(scene_number, clean_text, mp3_path, audio_dur, scene_dur)
    except Exception as exc:
        raise RuntimeError(
            f"Voice synthesis failed for scene {scene_number} using {voice} via {tts_backend}; "
            "the render was stopped so silent or wrong-language audio cannot be published."
        ) from exc
