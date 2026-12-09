import argparse
import json
import logging
import os
import shutil
import subprocess
import time
from typing import Any

from backend_client import BackendClient, HeartbeatContext
from caption_engine import generate_captions
from cartoon_engine import render_cartoon_scene_clip
from config import WorkerConfig
from tts_engine import SceneAudio, synthesize_scene_audio
from veo_engine import generate_veo_scene_clip
from video_composer import compose_final_video, render_animated_scene_clip, resolve_ffmpeg_binaries

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s - %(message)s",
)
logger = logging.getLogger("draftflow.worker")


def parse_job_scenes(payload: dict[str, Any]) -> tuple[int, int, list[dict[str, Any]]]:
    width = int(payload.get("width") or 1080)
    height = int(payload.get("height") or 1920)
    storyboard = payload.get("storyboard") or payload
    scenes = storyboard.get("scenes") or []
    if not scenes:
        topic = payload.get("topicPrompt") or storyboard.get("title") or "AI Video Story"
        scenes = [
            {
                "sceneNumber": 1,
                "narration": str(topic),
                "visualPrompt": str(topic),
                "cameraCue": "zoom in",
                "targetDurationSeconds": 4.0,
            }
        ]
    return width, height, scenes


def concat_audio_files(audio_paths: list[str], output_wav_path: str, ffmpeg_bin: str) -> str:
    list_path = os.path.join(os.path.dirname(output_wav_path), "audio_concat.txt")
    with open(list_path, "w", encoding="utf-8") as fh:
        for idx, p in enumerate(audio_paths):
            norm_wav = os.path.join(os.path.dirname(output_wav_path), f"norm_{idx:02d}.wav")
            subprocess.run(
                [ffmpeg_bin, "-y", "-i", p, "-ar", "16000", "-ac", "1", norm_wav],
                check=True,
                capture_output=True,
                text=True,
            )
            fh.write(f"file '{os.path.basename(norm_wav)}'\n")

    subprocess.run(
        [
            ffmpeg_bin,
            "-y",
            "-f", "concat",
            "-safe", "0",
            "-i", os.path.basename(list_path),
            "-c", "copy",
            os.path.basename(output_wav_path),
        ],
        cwd=os.path.dirname(output_wav_path),
        check=True,
        capture_output=True,
        text=True,
    )
    return output_wav_path


def process_render_job(
    assignment: dict[str, Any],
    config: WorkerConfig,
    visual_gen: Any = None,
    mock_tts: bool = False,
    use_whisper: bool = True,
) -> tuple[str, str, float, int, int]:
    job_id = str(assignment["jobId"])
    payload = json.loads(assignment["payloadJson"])
    width, height, scenes = parse_job_scenes(payload)
    storyboard = payload.get("storyboard") or payload
    narration_language = str(storyboard.get("narrationLanguage") or "Hindi").lower()
    voice = str(storyboard.get("voice") or ("hi-IN-SwaraNeural" if narration_language == "hindi" else config.tts_voice))
    if config.tts_backend == "google-cloud" and narration_language == "hindi":
        if not config.google_tts_voice.startswith("hi-IN-Chirp3-HD-"):
            raise ValueError("GOOGLE_TTS_VOICE must be a Hindi Chirp 3 HD voice for Hindi narration")
        voice = config.google_tts_voice
    if narration_language == "hindi" and not voice.startswith("hi-IN-"):
        logger.warning("Non-Hindi voice %r requested for Hindi narration; using hi-IN-SwaraNeural", voice)
        voice = "hi-IN-SwaraNeural"

    job_dir = os.path.abspath(os.path.join(config.work_dir, job_id))
    os.makedirs(job_dir, exist_ok=True)

    ffmpeg_bin, ffprobe_bin = resolve_ffmpeg_binaries()

    scene_audios: list[SceneAudio] = []
    scene_clips: list[str] = []

    for idx, scene in enumerate(scenes):
        scene_num = int(scene.get("sceneNumber") or (idx + 1))
        narration = str(scene.get("narration") or "").strip()
        visual_prompt = str(scene.get("visualPrompt") or narration or "cinematic abstract tech").strip()
        motion_prompt = str(scene.get("motionPrompt") or "").strip()
        target_dur = float(scene.get("targetDurationSeconds") or 4.5)

        logger.info("Job %s | Scene %d/%d: synthesizing narration", job_id, idx + 1, len(scenes))
        audio = synthesize_scene_audio(
            scene_number=scene_num,
            narration=narration,
            target_duration_seconds=target_dur,
            output_dir=job_dir,
            voice=voice,
            ffprobe_bin=ffprobe_bin,
            mock_mode=mock_tts,
            tts_backend=config.tts_backend,
        )
        scene_audios.append(audio)

        clip_path = os.path.join(job_dir, f"clip_{scene_num:02d}.mp4")
        if config.video_backend == "vertex-veo":
            generated_path = os.path.join(job_dir, f"veo_{scene_num:02d}.mp4")
            generate_veo_scene_clip(
                config=config,
                visual_prompt=visual_prompt,
                motion_prompt=motion_prompt,
                width=width,
                height=height,
                target_duration_seconds=audio.scene_duration,
                output_path=generated_path,
            )
            render_animated_scene_clip(
                video_path=generated_path,
                audio=audio,
                width=width,
                height=height,
                output_clip_path=clip_path,
                ffmpeg_bin=ffmpeg_bin,
            )
        elif config.video_backend == "cartoon-code":
            render_cartoon_scene_clip(
                prompt=visual_prompt,
                motion_prompt=motion_prompt,
                narration=narration,
                audio=audio,
                width=width,
                height=height,
                output_clip_path=clip_path,
                ffmpeg_bin=ffmpeg_bin,
            )
        else:
            raise RuntimeError(f"Unsupported VIDEO_BACKEND: {config.video_backend}")
        scene_clips.append(clip_path)

    combined_audio = os.path.join(job_dir, "combined_narration.wav")
    concat_audio_files([a.audio_path for a in scene_audios], combined_audio, ffmpeg_bin=ffmpeg_bin)

    ass_path = os.path.join(job_dir, "captions.ass")
    generate_captions(
        combined_audio_path=combined_audio,
        scene_audios=scene_audios,
        output_ass_path=ass_path,
        width=width,
        height=height,
        whisper_model=config.whisper_model,
        use_whisper=use_whisper and not mock_tts,
        language="hi" if narration_language == "hindi" else None,
    )

    result = compose_final_video(
        scene_clip_paths=scene_clips,
        ass_subtitles_path=ass_path,
        job_dir=job_dir,
        ffmpeg_bin=ffmpeg_bin,
        ffprobe_bin=ffprobe_bin,
        narration_audio_path=combined_audio,
    )
    return (
        result.video_path,
        result.thumbnail_path,
        result.duration_seconds,
        result.video_size_bytes,
        result.thumbnail_size_bytes,
    )


def run_once(client: BackendClient, config: WorkerConfig, visual_gen: Any = None) -> bool:
    assignment = client.claim_next_job(config.worker_id)
    if not assignment:
        return False

    job_id = str(assignment["jobId"])
    logger.info("Claimed job %s (attempt %s)", job_id, assignment.get("attempt"))
    job_dir = os.path.abspath(os.path.join(config.work_dir, job_id))

    try:
        with HeartbeatContext(client, job_id, config.worker_id, config.heartbeat_interval_seconds):
            video_path, thumb_path, duration, video_bytes, thumb_bytes = process_render_job(
                assignment=assignment,
                config=config,
            )

            video_upload_url = assignment.get("videoUploadUrl")
            thumb_upload_url = assignment.get("thumbnailUploadUrl")
            if video_upload_url:
                logger.info("Uploading rendered MP4 (%d bytes)...", video_bytes)
                client.upload_presigned(video_upload_url, video_path, "video/mp4")
            if thumb_upload_url:
                client.upload_presigned(thumb_upload_url, thumb_path, "image/jpeg")

            client.complete_job(
                job_id=job_id,
                video_size_bytes=video_bytes,
                duration_seconds=duration,
                thumbnail_size_bytes=thumb_bytes,
            )
            logger.info("Job %s completed (%.2fs video)", job_id, duration)
    except Exception as exc:
        logger.exception("Job %s failed: %s", job_id, exc)
        try:
            client.fail_job(job_id, str(exc), retryable=True)
        except Exception as report_exc:
            logger.error("Failed to report job failure for %s: %s", job_id, report_exc)
    finally:
        shutil.rmtree(job_dir, ignore_errors=True)

    return True


def main() -> None:
    parser = argparse.ArgumentParser(description="DraftFlow Kaggle GPU Pull-Worker")
    parser.add_argument("--once", action="store_true", help="Process at most one job and exit")
    args = parser.parse_args()

    config = WorkerConfig.from_env()
    client = BackendClient(config.api_url, config.worker_secret)
    logger.info("DraftFlow worker %s polling %s", config.worker_id, config.api_url)
    if args.once:
        processed = run_once(client, config)
        logger.info("Run once finished (processed=%s)", processed)
        return

    while True:
        try:
            processed = run_once(client, config)
            if not processed:
                time.sleep(config.poll_interval_seconds)
        except KeyboardInterrupt:
            logger.info("Shutting down worker")
            break
        except Exception as exc:
            logger.warning("Polling error: %s", exc)
            time.sleep(config.poll_interval_seconds)


if __name__ == "__main__":
    main()
