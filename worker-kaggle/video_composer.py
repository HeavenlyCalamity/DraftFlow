import logging
import os
import shutil
import subprocess
from dataclasses import dataclass
from typing import Sequence

from tts_engine import SceneAudio, probe_media_duration

logger = logging.getLogger("draftflow.composer")


@dataclass(frozen=True)
class RenderResult:
    video_path: str
    thumbnail_path: str
    duration_seconds: float
    video_size_bytes: int
    thumbnail_size_bytes: int


def resolve_ffmpeg_binaries() -> tuple[str, str]:
    ffmpeg_bin = shutil.which("ffmpeg")
    ffprobe_bin = shutil.which("ffprobe")
    if not ffmpeg_bin:
        try:
            import imageio_ffmpeg
            ffmpeg_bin = imageio_ffmpeg.get_ffmpeg_exe()
        except Exception as exc:
            raise RuntimeError("ffmpeg binary not found on PATH or via imageio-ffmpeg") from exc
    return ffmpeg_bin, (ffprobe_bin or "ffprobe")


def build_zoompan_filter(camera_cue: str, width: int, height: int, duration: float, fps: int = 30) -> str:
    cue = (camera_cue or "").lower()
    frames = max(30, int(round(duration * fps)))
    up_w, up_h = width * 2, height * 2

    if "zoom out" in cue:
        zoom_expr = "max(1.0,1.15-0.0012*on)"
        x_expr = "iw/2-(iw/zoom/2)"
        y_expr = "ih/2-(ih/zoom/2)"
    elif "pan left" in cue:
        zoom_expr = "1.12"
        x_expr = f"max(0,(iw-iw/zoom)*(1-on/{frames}))"
        y_expr = "ih/2-(ih/zoom/2)"
    elif "pan right" in cue:
        zoom_expr = "1.12"
        x_expr = f"min(iw-iw/zoom,(iw-iw/zoom)*(on/{frames}))"
        y_expr = "ih/2-(ih/zoom/2)"
    else:
        # Smooth cinematic zoom-in default
        zoom_expr = "min(1.15,1.0+0.0012*on)"
        x_expr = "iw/2-(iw/zoom/2)"
        y_expr = "ih/2-(ih/zoom/2)"

    return (
        f"scale={up_w}:{up_h}:force_original_aspect_ratio=increase,"
        f"crop={up_w}:{up_h},"
        f"zoompan=z='{zoom_expr}':x='{x_expr}':y='{y_expr}':d={frames}:s={width}x{height}:fps={fps},"
        f"format=yuv420p"
    )


def render_scene_clip(
    image_path: str,
    audio: SceneAudio,
    camera_cue: str,
    width: int,
    height: int,
    output_clip_path: str,
    ffmpeg_bin: str = "ffmpeg",
) -> str:
    vf = build_zoompan_filter(camera_cue, width, height, audio.scene_duration)
    cmd = [
        ffmpeg_bin,
        "-y",
        "-loop", "1",
        "-i", image_path,
        "-i", audio.audio_path,
        "-filter_complex",
        f"[0:v]{vf}[v];[1:a]aresample=44100,aformat=channel_layouts=stereo,apad=whole_dur={audio.scene_duration:.3f}[a]",
        "-map", "[v]",
        "-map", "[a]",
        "-t", f"{audio.scene_duration:.3f}",
        "-c:v", "libx264",
        "-preset", "veryfast",
        "-crf", "18",
        "-c:a", "aac",
        "-b:a", "192k",
        output_clip_path,
    ]
    subprocess.run(cmd, check=True, capture_output=True, text=True)
    return output_clip_path


def render_animated_scene_clip(
    video_path: str,
    audio: SceneAudio,
    width: int,
    height: int,
    output_clip_path: str,
    ffmpeg_bin: str = "ffmpeg",
) -> str:
    """Normalize a generated motion clip and pair it with scene narration."""
    duration = max(1.0, audio.scene_duration)
    vf = (
        f"scale={width}:{height}:force_original_aspect_ratio=increase,"
        f"crop={width}:{height},fps=30,"
        f"tpad=stop_mode=clone:stop_duration={duration:.3f},"
        f"trim=duration={duration:.3f},setpts=PTS-STARTPTS,setsar=1,format=yuv420p"
    )
    cmd = [
        ffmpeg_bin,
        "-y",
        "-i", video_path,
        "-i", audio.audio_path,
        "-filter_complex",
        f"[0:v]{vf}[v];[1:a]aresample=44100,aformat=channel_layouts=stereo,apad=whole_dur={duration:.3f}[a]",
        "-map", "[v]",
        "-map", "[a]",
        "-t", f"{duration:.3f}",
        "-r", "30",
        "-c:v", "libx264",
        "-preset", "veryfast",
        "-crf", "18",
        "-pix_fmt", "yuv420p",
        "-c:a", "aac",
        "-b:a", "192k",
        output_clip_path,
    ]
    subprocess.run(cmd, check=True, capture_output=True, text=True)
    return output_clip_path


def compose_final_video(
    scene_clip_paths: Sequence[str],
    ass_subtitles_path: str,
    job_dir: str,
    ffmpeg_bin: str = "ffmpeg",
    ffprobe_bin: str = "ffprobe",
    bgm_path: str | None = None,
    narration_audio_path: str | None = None,
) -> RenderResult:
    merged_raw = os.path.join(job_dir, "merged_raw.mp4")
    if narration_audio_path:
        transition_seconds = 0.42
        transitions = ("fade", "smoothleft", "wipeleft", "slideright")
        clip_durations = [probe_media_duration(path, ffprobe_bin=ffprobe_bin) for path in scene_clip_paths]
        filters = [
            f"[{index}:v]fps=30,settb=AVTB,setpts=PTS-STARTPTS,format=yuv420p[v{index}]"
            for index in range(len(scene_clip_paths))
        ]
        current_video = "v0"
        accumulated_duration = clip_durations[0]
        for index in range(1, len(scene_clip_paths)):
            output_label = f"vx{index}"
            offset = max(0.0, accumulated_duration - transition_seconds)
            transition = transitions[(index - 1) % len(transitions)]
            filters.append(
                f"[{current_video}][v{index}]xfade=transition={transition}:"
                f"duration={transition_seconds:.3f}:offset={offset:.3f}[{output_label}]"
            )
            current_video = output_label
            accumulated_duration += clip_durations[index] - transition_seconds

        overlap_total = transition_seconds * max(0, len(scene_clip_paths) - 1)
        if overlap_total > 0:
            filters.append(
                f"[{current_video}]tpad=stop_mode=clone:stop_duration={overlap_total:.3f},format=yuv420p[vout]"
            )
            current_video = "vout"

        cmd = [ffmpeg_bin, "-y"]
        for clip in scene_clip_paths:
            cmd.extend(["-i", os.path.basename(clip)])
        cmd.extend([
            "-filter_complex", ";".join(filters),
            "-map", f"[{current_video}]",
            "-an",
            "-c:v", "libx264",
            "-preset", "medium",
            "-crf", "18",
            "-pix_fmt", "yuv420p",
            "-movflags", "+faststart",
            os.path.basename(merged_raw),
        ])
        subprocess.run(cmd, cwd=job_dir, check=True, capture_output=True, text=True)
    else:
        concat_txt = os.path.join(job_dir, "concat.txt")
        with open(concat_txt, "w", encoding="utf-8") as fh:
            for clip in scene_clip_paths:
                fh.write(f"file '{os.path.basename(clip)}'\n")
        subprocess.run(
            [
                ffmpeg_bin,
                "-y",
                "-f", "concat",
                "-safe", "0",
                "-i", os.path.basename(concat_txt),
                "-c", "copy",
                os.path.basename(merged_raw),
            ],
            cwd=job_dir,
            check=True,
            capture_output=True,
            text=True,
        )

    final_video = os.path.join(job_dir, "final.mp4")
    ass_basename = os.path.basename(ass_subtitles_path)
    vf_chain = f"ass={ass_basename}"

    if narration_audio_path:
        audio_duration = probe_media_duration(narration_audio_path, ffprobe_bin=ffprobe_bin)
        cmd = [
            ffmpeg_bin,
            "-y",
            "-i", os.path.basename(merged_raw),
            "-i", os.path.basename(narration_audio_path),
        ]
        if bgm_path and os.path.exists(bgm_path):
            cmd.extend(["-stream_loop", "-1", "-i", bgm_path])
            filter_complex = (
                f"[0:v]ass={ass_basename}[v];"
                "[1:a]aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo[narration];"
                "[2:a]volume=0.14[bgm];"
                "[narration][bgm]amix=inputs=2:duration=first:dropout_transition=2,"
                "loudnorm=I=-14:TP=-1.5:LRA=11[a]"
            )
        else:
            filter_complex = (
                f"[0:v]ass={ass_basename}[v];"
                "[1:a]aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo,"
                "loudnorm=I=-14:TP=-1.5:LRA=11[a]"
            )
        cmd.extend([
            "-filter_complex", filter_complex,
            "-map", "[v]",
            "-map", "[a]",
            "-t", f"{audio_duration:.3f}",
            "-c:v", "libx264",
            "-preset", "medium",
            "-crf", "18",
            "-pix_fmt", "yuv420p",
            "-movflags", "+faststart",
            "-c:a", "aac",
            "-b:a", "192k",
            os.path.basename(final_video),
        ])
    elif bgm_path and os.path.exists(bgm_path):
        cmd = [
            ffmpeg_bin,
            "-y",
            "-i", os.path.basename(merged_raw),
            "-stream_loop", "-1",
            "-i", bgm_path,
            "-filter_complex",
            f"[0:v]{vf_chain}[v];"
            "[1:a]volume=0.14[bgm];"
            "[0:a][bgm]amix=inputs=2:duration=first:dropout_transition=2,"
            "loudnorm=I=-14:TP=-1.5:LRA=11[a]",
            "-map", "[v]",
            "-map", "[a]",
            "-c:v", "libx264",
            "-preset", "medium",
            "-crf", "18",
            "-pix_fmt", "yuv420p",
            "-movflags", "+faststart",
            "-c:a", "aac",
            "-b:a", "192k",
            os.path.basename(final_video),
        ]
    else:
        cmd = [
            ffmpeg_bin,
            "-y",
            "-i", os.path.basename(merged_raw),
            "-vf", vf_chain,
            "-af", "loudnorm=I=-14:TP=-1.5:LRA=11",
            "-c:v", "libx264",
            "-preset", "medium",
            "-crf", "18",
            "-pix_fmt", "yuv420p",
            "-movflags", "+faststart",
            "-c:a", "aac",
            "-b:a", "192k",
            os.path.basename(final_video),
        ]

    subprocess.run(cmd, cwd=job_dir, check=True, capture_output=True, text=True)

    thumbnail_path = os.path.join(job_dir, "thumbnail.jpg")
    subprocess.run(
        [
            ffmpeg_bin,
            "-y",
            "-ss", "0.8",
            "-i", os.path.basename(final_video),
            "-vframes", "1",
            "-q:v", "2",
            os.path.basename(thumbnail_path),
        ],
        cwd=job_dir,
        check=True,
        capture_output=True,
        text=True,
    )

    try:
        duration = probe_media_duration(final_video, ffprobe_bin=ffprobe_bin)
    except Exception:
        duration = 0.0

    return RenderResult(
        video_path=final_video,
        thumbnail_path=thumbnail_path,
        duration_seconds=duration,
        video_size_bytes=os.path.getsize(final_video),
        thumbnail_size_bytes=os.path.getsize(thumbnail_path),
    )
