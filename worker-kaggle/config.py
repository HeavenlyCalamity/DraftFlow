import os
from dataclasses import dataclass


@dataclass(frozen=True)
class WorkerConfig:
    api_url: str
    worker_secret: str
    worker_id: str
    nvidia_api_key: str
    visual_backend: str
    nvidia_genai_model: str
    local_diffusers_model: str
    tts_voice: str
    whisper_model: str
    poll_interval_seconds: int
    heartbeat_interval_seconds: int
    work_dir: str
    video_backend: str = "nvidia-cosmos"
    nvidia_video_endpoint: str = "https://ai.api.nvidia.com/v1/cosmos/nvidia/cosmos3-nano"

    @classmethod
    def from_env(cls) -> "WorkerConfig":
        return cls(
            api_url=os.getenv("DRAFTFLOW_API_URL", "http://localhost:8080").rstrip("/"),
            worker_secret=os.getenv("WORKER_SHARED_SECRET", "dev-worker-secret"),
            worker_id=os.getenv("WORKER_ID", f"kaggle-worker-{os.getpid()}"),
            nvidia_api_key=os.getenv("NVIDIA_API_KEY", "").strip(),
            visual_backend=os.getenv("VISUAL_BACKEND", "auto").strip().lower(),
            video_backend=os.getenv("VIDEO_BACKEND", "nvidia-cosmos").strip().lower(),
            nvidia_video_endpoint=os.getenv("NVIDIA_VIDEO_ENDPOINT", "https://ai.api.nvidia.com/v1/cosmos/nvidia/cosmos3-nano").strip(),
            nvidia_genai_model=os.getenv("NVIDIA_GENAI_MODEL", "black-forest-labs/flux.1-schnell").strip(),
            local_diffusers_model=os.getenv("LOCAL_DIFFUSERS_MODEL", "stabilityai/sdxl-turbo").strip(),
            tts_voice=os.getenv("TTS_VOICE", "en-US-AndrewMultilingualNeural").strip(),
            whisper_model=os.getenv("WHISPER_MODEL", "base").strip(),
            poll_interval_seconds=int(os.getenv("POLL_INTERVAL_SECONDS", "15")),
            heartbeat_interval_seconds=int(os.getenv("HEARTBEAT_INTERVAL_SECONDS", "20")),
            work_dir=os.getenv("DRAFTFLOW_WORK_DIR", "./tmp_media"),
        )
