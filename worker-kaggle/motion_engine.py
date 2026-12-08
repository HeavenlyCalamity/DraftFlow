"""Image-to-video animation for storyboard scenes."""

import base64
import logging
import os

import requests
from PIL import Image

from config import WorkerConfig

logger = logging.getLogger("draftflow.motion")


def animate_scene(
    config: WorkerConfig,
    image_path: str,
    visual_prompt: str,
    motion_prompt: str,
    camera_cue: str,
    width: int,
    height: int,
    duration_seconds: float,
    output_path: str,
) -> bool:
    """Generate a short, continuous image-conditioned clip. Returns False when disabled/unavailable."""
    backend = config.video_backend
    if backend in ("off", "kenburns", "none"):
        return False
    if not config.nvidia_api_key:
        if backend in ("nvidia", "cosmos3", "nvidia-cosmos"):
            raise RuntimeError("VIDEO_BACKEND requires NVIDIA_API_KEY")
        return False

    from io import BytesIO

    image_buffer = BytesIO()
    with Image.open(image_path) as image:
        image.convert("RGB").save(image_buffer, format="JPEG", quality=88, optimize=True)
    image_data = base64.b64encode(image_buffer.getvalue()).decode("ascii")

    portrait = height > width
    resolution = "480_9_16" if portrait else "480_16_9"
    frames = max(25, min(197, int(round(max(1.05, min(duration_seconds, 8.2)) * 24))))
    action = motion_prompt.strip() or "Natural continuous movement, subtle secondary motion, stable character design."
    prompt = (
        f"{visual_prompt.strip()}. Preserve the polished stylized 3D cartoon look and animate this exact image "
        "into one continuous cinematic shot. "
        f"Action: {action} Camera: {camera_cue.strip()}. Preserve the subject's identity, clothing, "
        "composition, character design, and art style. Natural expressive character motion, stable anatomy, "
        "no cuts, no text, no new subjects."
    )
    payload = {
        "model_mode": "image2video",
        "prompt": prompt,
        "input_reference": f"data:image/jpeg;base64,{image_data}",
        "resolution": resolution,
        "num_frames": frames,
        "num_inference_steps": 35,
        "fps": 24,
    }
    logger.info("Generating animated scene with NVIDIA Cosmos (%s, %d frames)", resolution, frames)
    response = requests.post(
        config.nvidia_video_endpoint,
        headers={
            "Authorization": f"Bearer {config.nvidia_api_key}",
            "Accept": "application/json",
            "Content-Type": "application/json",
        },
        json=payload,
        timeout=(30, 900),
    )
    if not response.ok:
        raise RuntimeError(f"NVIDIA video generation failed ({response.status_code}): {response.text[:1000]}")
    encoded_video = response.json().get("b64_video")
    if not encoded_video:
        raise RuntimeError("NVIDIA video generation response did not contain b64_video")

    os.makedirs(os.path.dirname(output_path), exist_ok=True)
    with open(output_path, "wb") as output_file:
        output_file.write(base64.b64decode(encoded_video, validate=True))
    return True
