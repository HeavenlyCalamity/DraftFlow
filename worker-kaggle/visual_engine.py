import base64
import logging
import os
from typing import Optional

import requests
from PIL import Image, ImageDraw

from config import WorkerConfig

logger = logging.getLogger("draftflow.visual")


class VisualGenerator:
    """Generates crisp scene keyframes via NVIDIA NIM GenAI, local CUDA diffusers, or procedural fallback."""

    def __init__(self, config: WorkerConfig):
        self.config = config
        self._local_pipe = None
        self._nvidia_unavailable = False

    def generate_scene_image(
        self,
        prompt: str,
        width: int,
        height: int,
        output_path: str,
        seed: int = 42,
    ) -> str:
        os.makedirs(os.path.dirname(output_path), exist_ok=True)
        enhanced_prompt = (
            f"{prompt.strip()}, polished stylized 3D cartoon animation, expressive character design, "
            "clear readable silhouettes, appealing animated-film proportions, vibrant storybook environment, "
            "cinematic color palette, clean detailed shapes, soft film lighting, no photorealism, no text, no watermark"
        )
        backend = self.config.visual_backend

        if backend in ("auto", "nvidia-nim") and self.config.nvidia_api_key and not self._nvidia_unavailable:
            try:
                return self._generate_nvidia_nim(enhanced_prompt, width, height, output_path, seed)
            except Exception as exc:
                logger.warning("NVIDIA NIM image generation failed (%s)", exc)
                if "404" in str(exc) or "410" in str(exc):
                    self._nvidia_unavailable = True
                if backend == "nvidia-nim":
                    raise

        if backend in ("auto", "gpu-diffusers"):
            try:
                return self._generate_local_gpu(enhanced_prompt, width, height, output_path, seed)
            except Exception as exc:
                logger.warning("Local CUDA diffusers failed (%s)", exc)
                if backend == "gpu-diffusers":
                    raise

        return self._generate_procedural_card(prompt, width, height, output_path, seed)

    def _generate_nvidia_nim(
        self,
        prompt: str,
        width: int,
        height: int,
        output_path: str,
        seed: int,
    ) -> str:
        gen_w, gen_h = (768, 1344) if height >= width else (1344, 768)
        url = f"https://ai.api.nvidia.com/v1/genai/{self.config.nvidia_genai_model}"
        steps = 4 if "schnell" in self.config.nvidia_genai_model.lower() else 25

        payload = {
            "prompt": prompt,
            "width": gen_w,
            "height": gen_h,
            "steps": steps,
            "seed": seed,
        }
        headers = {
            "Authorization": f"Bearer {self.config.nvidia_api_key}",
            "Accept": "application/json",
            "Content-Type": "application/json",
        }

        resp = requests.post(url, headers=headers, json=payload, timeout=120)
        resp.raise_for_status()
        data = resp.json()
        artifacts = data.get("artifacts") or []
        if not artifacts or not artifacts[0].get("base64"):
            raise RuntimeError(f"NVIDIA NIM returned no image artifacts: {data}")

        raw_bytes = base64.b64decode(artifacts[0]["base64"])
        temp_path = output_path + ".raw.png"
        with open(temp_path, "wb") as fh:
            fh.write(raw_bytes)

        with Image.open(temp_path) as img:
            resized = img.convert("RGB").resize((width, height), Image.Resampling.LANCZOS)
            resized.save(output_path, format="PNG")
        os.remove(temp_path)
        return output_path

    def _generate_local_gpu(
        self,
        prompt: str,
        width: int,
        height: int,
        output_path: str,
        seed: int,
    ) -> str:
        import torch
        from diffusers import AutoPipelineForText2Image

        if not torch.cuda.is_available():
            raise RuntimeError("CUDA GPU not available for local diffusers")

        if self._local_pipe is None:
            logger.info("Loading local diffusers pipeline %s", self.config.local_diffusers_model)
            self._local_pipe = AutoPipelineForText2Image.from_pretrained(
                self.config.local_diffusers_model,
                torch_dtype=torch.float16,
                variant="fp16",
            )
            self._local_pipe.enable_model_cpu_offload()

        gen_w, gen_h = (576, 1024) if height >= width else (1024, 576)
        steps = 4 if "turbo" in self.config.local_diffusers_model.lower() else 20
        guidance = 0.0 if "turbo" in self.config.local_diffusers_model.lower() else 5.0

        generator = torch.Generator(device="cpu").manual_seed(seed)
        image = self._local_pipe(
            prompt=prompt,
            width=gen_w,
            height=gen_h,
            num_inference_steps=steps,
            guidance_scale=guidance,
            generator=generator,
        ).images[0]

        resized = image.convert("RGB").resize((width, height), Image.Resampling.LANCZOS)
        resized.save(output_path, format="PNG")
        return output_path

    def _generate_procedural_card(
        self,
        prompt: str,
        width: int,
        height: int,
        output_path: str,
        seed: int,
    ) -> str:
        palette = [
            ((14, 22, 48), (32, 82, 149)),
            ((24, 14, 46), (112, 41, 140)),
            ((12, 36, 38), (24, 128, 114)),
            ((38, 18, 22), (168, 52, 68)),
        ]
        c1, c2 = palette[seed % len(palette)]
        img = Image.new("RGB", (width, height))
        draw = ImageDraw.Draw(img)
        for y in range(height):
            t = y / max(1, height - 1)
            r = int(c1[0] * (1 - t) + c2[0] * t)
            g = int(c1[1] * (1 - t) + c2[1] * t)
            b = int(c1[2] * (1 - t) + c2[2] * t)
            draw.line([(0, y), (width, y)], fill=(r, g, b))
        img.save(output_path, format="PNG")
        return output_path
