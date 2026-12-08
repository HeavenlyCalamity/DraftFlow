import logging
import os
import threading
from typing import Any, Optional

import requests

logger = logging.getLogger("draftflow.client")


class BackendClient:
    """HTTP pull-queue client talking to the Render-hosted DraftFlow Java backend."""

    def __init__(self, api_url: str, worker_secret: str, timeout_seconds: int = 30):
        self.api_url = api_url.rstrip("/")
        self.timeout_seconds = timeout_seconds
        self.session = requests.Session()
        self.session.headers.update({
            "X-Worker-Secret": worker_secret,
            "Content-Type": "application/json",
        })

    def claim_next_job(self, worker_id: str) -> Optional[dict[str, Any]]:
        resp = self.session.post(
            f"{self.api_url}/api/worker/jobs/claim",
            json={"workerId": worker_id},
            timeout=self.timeout_seconds,
        )
        if resp.status_code == 204:
            return None
        resp.raise_for_status()
        return resp.json()

    def send_heartbeat(self, job_id: str, worker_id: str) -> None:
        resp = self.session.post(
            f"{self.api_url}/api/worker/jobs/{job_id}/heartbeat",
            json={"workerId": worker_id},
            timeout=self.timeout_seconds,
        )
        resp.raise_for_status()

    def upload_presigned(self, upload_url: str, file_path: str, content_type: str) -> int:
        size_bytes = os.path.getsize(file_path)
        with open(file_path, "rb") as fh:
            resp = requests.put(
                upload_url,
                data=fh,
                headers={"Content-Type": content_type},
                timeout=300,
            )
            resp.raise_for_status()
        return size_bytes

    def complete_job(
        self,
        job_id: str,
        video_size_bytes: int,
        duration_seconds: float,
        thumbnail_size_bytes: Optional[int] = None,
    ) -> None:
        payload: dict[str, Any] = {
            "videoSizeBytes": video_size_bytes,
            "durationSeconds": round(duration_seconds, 2),
        }
        if thumbnail_size_bytes is not None:
            payload["thumbnailSizeBytes"] = thumbnail_size_bytes
        resp = self.session.post(
            f"{self.api_url}/api/worker/jobs/{job_id}/complete",
            json=payload,
            timeout=self.timeout_seconds,
        )
        resp.raise_for_status()

    def fail_job(self, job_id: str, error_message: str, retryable: bool = True) -> None:
        resp = self.session.post(
            f"{self.api_url}/api/worker/jobs/{job_id}/fail",
            json={"errorMessage": error_message[:4000], "retryable": retryable},
            timeout=self.timeout_seconds,
        )
        resp.raise_for_status()


class HeartbeatContext:
    """Background daemon thread keeping job heartbeats fresh during GPU rendering."""

    def __init__(self, client: BackendClient, job_id: str, worker_id: str, interval_seconds: int = 20):
        self.client = client
        self.job_id = job_id
        self.worker_id = worker_id
        self.interval_seconds = max(5, interval_seconds)
        self._stop_event = threading.Event()
        self._thread = threading.Thread(target=self._run, daemon=True, name=f"hb-{job_id}")

    def __enter__(self) -> "HeartbeatContext":
        self._thread.start()
        return self

    def __exit__(self, exc_type, exc_val, exc_tb) -> None:
        self._stop_event.set()
        self._thread.join(timeout=5)

    def _run(self) -> None:
        while not self._stop_event.wait(self.interval_seconds):
            try:
                self.client.send_heartbeat(self.job_id, self.worker_id)
            except Exception as exc:
                logger.warning("Heartbeat failed for job %s: %s", self.job_id, exc)
