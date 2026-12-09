"""Google Cloud Vertex AI Veo video generation."""

from __future__ import annotations

import logging
import os
import time
import uuid

from config import WorkerConfig

logger = logging.getLogger("draftflow.veo")

VIDEO_DURATIONS = (4, 6, 8)


def choose_video_duration(target_duration_seconds: float) -> int:
    return min(VIDEO_DURATIONS, key=lambda duration: (abs(duration - target_duration_seconds), -duration))


def build_video_prompt(visual_prompt: str, motion_prompt: str) -> str:
    action = motion_prompt.strip() or "The characters perform a clear, expressive action with natural secondary motion."
    return (
        "Create a polished, hand-drawn 2D Japanese anime cartoon shot. Use expressive character acting, "
        "clean ink outlines, intentional cel shading, richly illustrated backgrounds, and vivid cinematic colors. "
        "This must look like 2D animation, not a photograph, not live action, and not 3D CGI. "
        f"Scene: {visual_prompt.strip()}. Character action: {action}. "
        "Keep the camera steady with no zoom. Show continuous subject and background motion throughout the shot. "
        "One shot only; no cuts, transitions, text, subtitles, dialogue, or music."
    )


def extract_video_uri_from_operation(operation) -> str:
    result = operation.result
    generated_videos = result.generated_videos if result else None
    if not generated_videos:
        filtered_count = getattr(result, "rai_media_filtered_count", None)
        filtered_reasons = getattr(result, "rai_media_filtered_reasons", None)
        filter_details = ""
        if filtered_count or filtered_reasons:
            filter_details = (
                f" Safety-filtered count: {filtered_count}; reasons: {filtered_reasons}."
            )
        raise RuntimeError(
            "Vertex AI Veo operation completed without a generated video."
            f"{filter_details}"
        )

    video_uri = generated_videos[0].video.uri
    if not video_uri or not video_uri.startswith("gs://"):
        raise RuntimeError("Vertex AI Veo returned a video without a valid Google Cloud Storage URI")
    return video_uri


def generate_veo_scene_clip(
    config: WorkerConfig,
    visual_prompt: str,
    motion_prompt: str,
    width: int,
    height: int,
    target_duration_seconds: float,
    output_path: str,
) -> str:
    if not config.google_cloud_project:
        raise RuntimeError("VIDEO_BACKEND=vertex-veo requires GOOGLE_CLOUD_PROJECT")
    if not config.google_cloud_storage_bucket:
        raise RuntimeError("VIDEO_BACKEND=vertex-veo requires GOOGLE_CLOUD_STORAGE_BUCKET")

    from google import genai
    from google.cloud import storage
    from google.genai import types

    portrait = height > width
    aspect_ratio = "9:16" if portrait else "16:9"
    duration = choose_video_duration(target_duration_seconds)
    output_prefix = f"draftflow-veo/{uuid.uuid4().hex}/"
    output_gcs_uri = f"gs://{config.google_cloud_storage_bucket}/{output_prefix}"

    client = genai.Client(
        vertexai=True,
        project=config.google_cloud_project,
        location=config.google_cloud_location,
    )
    logger.info(
        "Generating %d-second %s Veo scene with %s",
        duration,
        aspect_ratio,
        config.google_video_model,
    )
    operation = client.models.generate_videos(
        model=config.google_video_model,
        prompt=build_video_prompt(visual_prompt, motion_prompt),
        config=types.GenerateVideosConfig(
            aspect_ratio=aspect_ratio,
            duration_seconds=duration,
            generate_audio=False,
            number_of_videos=1,
            output_gcs_uri=output_gcs_uri,
            resolution="720p",
        ),
    )
    while not operation.done:
        time.sleep(10)
        operation = client.operations.get(operation)

    video_uri = extract_video_uri_from_operation(operation)

    bucket_name, separator, object_name = video_uri[5:].partition("/")
    if not separator or not object_name:
        raise RuntimeError("Vertex AI Veo returned a malformed Google Cloud Storage URI")

    os.makedirs(os.path.dirname(os.path.abspath(output_path)), exist_ok=True)
    storage_client = storage.Client(project=config.google_cloud_project)
    blob = storage_client.bucket(bucket_name).blob(object_name)
    blob.download_to_filename(output_path)
    blob.delete()
    return output_path
