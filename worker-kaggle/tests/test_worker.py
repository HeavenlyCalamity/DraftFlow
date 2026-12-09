import base64
import io
import json
import os
import sys
import tempfile
import unittest
from types import ModuleType, SimpleNamespace
from unittest.mock import MagicMock, patch

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))

from PIL import Image

from backend_client import BackendClient
from caption_engine import (
    WordTiming,
    build_proportional_word_timings,
    extract_word_timings_whisper,
    format_ass_timestamp,
    group_words_into_captions,
    write_ass_subtitles,
)
from config import WorkerConfig
from tts_engine import SceneAudio, synthesize_scene_audio
from video_composer import build_scene_concat_filter, build_zoompan_filter
from cartoon_engine import FPS
from veo_engine import build_video_prompt, choose_video_duration, extract_video_uri_from_operation
from visual_engine import VisualGenerator
import worker


class CaptionEngineTests(unittest.TestCase):
    def test_ass_timestamp_formatting(self):
        self.assertEqual(format_ass_timestamp(0.0), "0:00:00.00")
        self.assertEqual(format_ass_timestamp(65.34), "0:01:05.34")

    def test_proportional_timings_and_ass_generation(self):
        scenes = [
            SceneAudio(1, "Stop wasting RAM today.", "s1.wav", 2.0, 2.5),
            SceneAudio(2, "Use virtual threads instead.", "s2.wav", 2.5, 3.0),
        ]
        timings = build_proportional_word_timings(scenes)
        self.assertEqual(len(timings), 8)
        self.assertGreaterEqual(timings[4].start, 2.5)

        grouped = group_words_into_captions(timings, words_per_line=3)
        self.assertEqual(len(grouped), 8)
        self.assertIn(r"\c&H00D4FF&", grouped[0][2])

        with tempfile.TemporaryDirectory() as tmpdir:
            ass_path = os.path.join(tmpdir, "captions.ass")
            write_ass_subtitles(ass_path, timings, width=1080, height=1920)
            with open(ass_path, "r", encoding="utf-8") as fh:
                content = fh.read()
            self.assertIn("PlayResX: 1080", content)
            self.assertIn("PlayResY: 1920", content)
            self.assertIn("Dialogue:", content)

    def test_whisper_is_forced_to_transcribe_hindi(self):
        whisper_module = ModuleType("faster_whisper")
        whisper_module.WhisperModel = MagicMock()
        whisper_module.WhisperModel.return_value.transcribe.return_value = ([], None)

        with patch.dict(sys.modules, {"faster_whisper": whisper_module}):
            extract_word_timings_whisper("combined.mp3", language="hi")

        whisper_module.WhisperModel.return_value.transcribe.assert_called_once_with(
            "combined.mp3",
            word_timestamps=True,
            language="hi",
            task="transcribe",
        )


class VideoComposerFilterTests(unittest.TestCase):
    def test_animation_frame_rate_and_hard_cut_scene_join(self):
        self.assertEqual(FPS, 30)
        self.assertEqual(
            build_scene_concat_filter(3),
            "[v0][v1][v2]concat=n=3:v=1:a=0[vout]",
        )

    def test_camera_cue_filters(self):
        zoom_in = build_zoompan_filter("slow zoom in", 1080, 1920, 4.0)
        self.assertIn("scale=2160:3840", zoom_in)
        self.assertIn("1.0+0.0012*on", zoom_in)

        zoom_out = build_zoompan_filter("zoom out", 1920, 1080, 5.0)
        self.assertIn("1.15-0.0012*on", zoom_out)

        pan_left = build_zoompan_filter("pan left", 1080, 1920, 3.0)
        self.assertIn("1-on/90", pan_left)


class VeoPromptTests(unittest.TestCase):
    def test_selects_supported_duration_and_requests_2d_animation(self):
        self.assertEqual(choose_video_duration(4.5), 4)
        self.assertEqual(choose_video_duration(7.5), 8)
        prompt = build_video_prompt("A girl enters a library", "She runs in and waves")
        self.assertIn("hand-drawn 2D Japanese anime cartoon", prompt)
        self.assertIn("not a photograph", prompt)
        self.assertIn("She runs in and waves", prompt)

    def test_reads_generated_video_from_operation_result(self):
        operation = SimpleNamespace(
            result=SimpleNamespace(
                generated_videos=[
                    SimpleNamespace(video=SimpleNamespace(uri="gs://bucket/output/scene.mp4"))
                ]
            )
        )

        self.assertEqual(
            extract_video_uri_from_operation(operation),
            "gs://bucket/output/scene.mp4",
        )

    def test_reports_safety_filter_details_when_no_video_is_returned(self):
        operation = SimpleNamespace(
            result=SimpleNamespace(
                generated_videos=[],
                rai_media_filtered_count=1,
                rai_media_filtered_reasons=["policy"],
            )
        )

        with self.assertRaisesRegex(RuntimeError, "Safety-filtered count: 1"):
            extract_video_uri_from_operation(operation)


class GoogleTtsTests(unittest.TestCase):
    def test_google_tts_backend_synthesizes_with_configured_voice(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            with patch("tts_engine._synthesize_google_cloud_tts") as synthesize, patch(
                "tts_engine.probe_media_duration",
                return_value=2.0,
            ):
                audio = synthesize_scene_audio(
                    scene_number=1,
                    narration="यह एक परीक्षण है।",
                    target_duration_seconds=3.0,
                    output_dir=tmpdir,
                    voice="hi-IN-Chirp3-HD-Achernar",
                    tts_backend="google-cloud",
                )

        self.assertEqual(audio.audio_duration, 2.0)
        synthesize.assert_called_once_with(
            "यह एक परीक्षण है।",
            "hi-IN-Chirp3-HD-Achernar",
            os.path.join(tmpdir, "scene_01.mp3"),
        )


class VisualAndAudioFallbackTests(unittest.TestCase):
    def test_mock_tts_and_procedural_visual(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            audio = synthesize_scene_audio(
                scene_number=1,
                narration="Testing silent fallback",
                target_duration_seconds=3.0,
                output_dir=tmpdir,
                voice="en-US-AndrewMultilingualNeural",
                mock_mode=True,
            )
            self.assertTrue(os.path.exists(audio.audio_path))
            self.assertAlmostEqual(audio.scene_duration, 3.0, places=1)

            cfg = WorkerConfig(
                api_url="http://localhost:8080",
                worker_secret="sec",
                worker_id="w1",
                nvidia_api_key="",
                visual_backend="mock",
                nvidia_genai_model="black-forest-labs/flux.1-schnell",
                local_diffusers_model="stabilityai/sdxl-turbo",
                tts_voice="en-US-AndrewMultilingualNeural",
                whisper_model="base.en",
                poll_interval_seconds=5,
                heartbeat_interval_seconds=10,
                work_dir=tmpdir,
            )
            gen = VisualGenerator(cfg)
            img_path = os.path.join(tmpdir, "scene.png")
            gen.generate_scene_image("neon city", 1080, 1920, img_path, seed=2)
            with Image.open(img_path) as im:
                self.assertEqual(im.size, (1080, 1920))

    def test_nvidia_nim_image_decoding(self):
        buf = io.BytesIO()
        Image.new("RGB", (64, 64), (10, 20, 30)).save(buf, format="PNG")
        b64 = base64.b64encode(buf.getvalue()).decode("ascii")

        with tempfile.TemporaryDirectory() as tmpdir:
            cfg = WorkerConfig(
                api_url="http://localhost:8080",
                worker_secret="sec",
                worker_id="w1",
                nvidia_api_key="nv-test-key",
                visual_backend="nvidia-nim",
                nvidia_genai_model="black-forest-labs/flux.1-schnell",
                local_diffusers_model="stabilityai/sdxl-turbo",
                tts_voice="en-US-AndrewMultilingualNeural",
                whisper_model="base.en",
                poll_interval_seconds=5,
                heartbeat_interval_seconds=10,
                work_dir=tmpdir,
            )
            gen = VisualGenerator(cfg)
            mock_resp = MagicMock()
            mock_resp.json.return_value = {"artifacts": [{"base64": b64}]}
            with patch("visual_engine.requests.post", return_value=mock_resp) as post_mock:
                out_path = os.path.join(tmpdir, "nim.png")
                gen.generate_scene_image("cyberpunk server", 1080, 1920, out_path, seed=7)
                self.assertTrue(post_mock.called)
                with Image.open(out_path) as im:
                    self.assertEqual(im.size, (1080, 1920))


class WorkerPullLoopTests(unittest.TestCase):
    def test_run_once_success_and_failure_reporting(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            cfg = WorkerConfig(
                api_url="http://localhost:8080",
                worker_secret="sec",
                worker_id="w1",
                nvidia_api_key="",
                visual_backend="mock",
                nvidia_genai_model="black-forest-labs/flux.1-schnell",
                local_diffusers_model="stabilityai/sdxl-turbo",
                tts_voice="en-US-AndrewMultilingualNeural",
                whisper_model="base.en",
                poll_interval_seconds=5,
                heartbeat_interval_seconds=60,
                work_dir=tmpdir,
            )
            client = MagicMock(spec=BackendClient)
            client.claim_next_job.return_value = {
                "jobId": "job-1",
                "pipelineRunId": "run-1",
                "attempt": 1,
                "payloadJson": json.dumps({"width": 1080, "height": 1920, "storyboard": {"scenes": []}}),
                "videoUploadUrl": "https://upload.example/video.mp4",
                "thumbnailUploadUrl": "https://upload.example/thumb.jpg",
            }
            client.upload_presigned.return_value = 1234

            fake_video = os.path.join(tmpdir, "out.mp4")
            fake_thumb = os.path.join(tmpdir, "thumb.jpg")
            with open(fake_video, "wb") as fh:
                fh.write(b"mp4")
            with open(fake_thumb, "wb") as fh:
                fh.write(b"jpg")

            with patch("worker.process_render_job", return_value=(fake_video, fake_thumb, 12.5, 1024, 256)):
                processed = worker.run_once(client, cfg, VisualGenerator(cfg))

            self.assertTrue(processed)
            self.assertEqual(client.upload_presigned.call_count, 2)
            client.complete_job.assert_called_once_with(
                job_id="job-1",
                video_size_bytes=1024,
                duration_seconds=12.5,
                thumbnail_size_bytes=256,
            )

            # Failure path reports fail_job
            client.reset_mock()
            client.claim_next_job.return_value = {
                "jobId": "job-2",
                "pipelineRunId": "run-2",
                "attempt": 1,
                "payloadJson": "{}",
            }
            with patch("worker.process_render_job", side_effect=RuntimeError("ffmpeg missing")):
                processed = worker.run_once(client, cfg, VisualGenerator(cfg))
            self.assertTrue(processed)
            client.fail_job.assert_called_once()

    def test_parse_job_scenes_and_backend_client_contract(self):
        w, h, scenes = worker.parse_job_scenes({"topicPrompt": "AI Agents"})
        self.assertEqual((w, h), (1080, 1920))
        self.assertEqual(len(scenes), 1)
        self.assertEqual(scenes[0]["narration"], "AI Agents")

        client = BackendClient("https://api.example.com/", "secret-123")
        self.assertEqual(client.session.headers["X-Worker-Secret"], "secret-123")

        empty_resp = MagicMock(status_code=204)
        job_resp = MagicMock(status_code=200)
        job_resp.json.return_value = {"jobId": "j1"}

        with patch.object(client.session, "post", side_effect=[empty_resp, job_resp]) as post_mock:
            self.assertIsNone(client.claim_next_job("w1"))
            self.assertEqual(client.claim_next_job("w1"), {"jobId": "j1"})
            self.assertEqual(post_mock.call_count, 2)


if __name__ == "__main__":
    unittest.main()
