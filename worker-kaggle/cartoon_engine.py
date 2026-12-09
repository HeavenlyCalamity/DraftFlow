"""Frame-by-frame 2D cartoon scenes with continuous character motion."""
from __future__ import annotations

import math
import os
import subprocess
import tempfile
from typing import Iterable

from PIL import Image, ImageDraw

from tts_engine import SceneAudio

FPS = 30
BASE_W, BASE_H = 720, 1280
INK = (37, 42, 58)
SKIN = (255, 207, 159)


def _line(draw: ImageDraw.ImageDraw, points: Iterable[tuple[float, float]], fill, width: int) -> None:
    pts = [(int(x), int(y)) for x, y in points]
    draw.line(pts, fill=fill, width=width, joint="curve")
    radius = width // 2
    for x, y in (pts[0], pts[-1]):
        draw.ellipse((x-radius, y-radius, x+radius, y+radius), fill=fill)


def _action(text: str) -> str:
    text = text.lower()
    actions = [
        ("run", ("run", "running", "chase", " दौड़")),
        ("walk", ("walk", "walking", "approach", "leave", "เดิน")),
        ("jump", ("jump", "jumping", "leap", "celebrate")),
        ("wave", ("wave", "waving", "greet", "hello", "नमस्ते")),
        ("point", ("point", "pointing", "show", "indicate")),
        ("reach", ("reach", "reaching", "give", "offer", "hold", "pick")),
        ("think", ("think", "thinking", "wonder", "remember", "idea")),
        ("sit", ("sit", "sitting", "desk", "table", "conversation")),
        ("talk", ("talk", "talking", "speak", "explain", "friend", "listen")),
    ]
    return next((name for name, words in actions if any(word in text for word in words)), "talk")


def _draw_background(draw: ImageDraw.ImageDraw, prompt: str, w: int, h: int) -> None:
    lower = prompt.lower()
    sky = (185, 226, 250) if any(k in lower for k in ("outdoor", "park", "street", "sky", "sun")) else (226, 218, 255)
    draw.rectangle((0, 0, w, h), fill=sky)
    draw.ellipse((w-145, 75, w-55, 165), fill=(255, 214, 103))
    draw.rectangle((0, int(h*.70), w, h), fill=(143, 208, 155) if sky[0] == 185 else (247, 206, 167))
    draw.ellipse((-120, int(h*.61), w*.62, int(h*.79)), fill=(117, 190, 132) if sky[0] == 185 else (210, 183, 228))
    draw.ellipse((w*.45, int(h*.63), w+140, int(h*.80)), fill=(112, 183, 137) if sky[0] == 185 else (203, 176, 223))
    if any(k in lower for k in ("home", "room", "window", "inside", "office")):
        x, y = int(w*.08), int(h*.18)
        draw.rounded_rectangle((x, y, x+145, y+190), radius=18, fill=(255,255,255), outline=(119,139,181), width=8)
        draw.line((x+72,y+5,x+72,y+185), fill=(119,139,181), width=6)
        draw.line((x+5,y+95,x+140,y+95), fill=(119,139,181), width=6)
    if any(k in lower for k in ("park", "tree", "garden")):
        for x in (int(w*.12), int(w*.88)):
            draw.rectangle((x-12, int(h*.47), x+12, int(h*.72)), fill=(132,88,65))
            draw.ellipse((x-72, int(h*.36), x+72, int(h*.53)), fill=(72,164,111))
    # Gentle decorative ground marks give the frame a designed illustration feel.
    for x in range(24, w, 75):
        y = int(h*.75) + (x % 31)
        draw.ellipse((x, y, x+7, y+7), fill=(255,255,255,170))


def _draw_character(draw: ImageDraw.ImageDraw, cx: float, ground: float, t: float, action: str,
                    color: tuple[int, int, int], talking: bool, scale: float = 1.0,
                    mirrored: bool = False) -> None:
    s = scale
    direction = -1 if mirrored else 1
    bob = (10 if action == "run" else 7) * math.sin(t*(11 if action == "run" else 8) + (1.7 if mirrored else 0))
    gait = math.sin(t*(10 if action == "run" else 7) + (1.5 if mirrored else 0)) if action in ("walk", "run") else 0
    jump = max(0, math.sin((t % 1.5) / 1.5 * math.pi)) * 42 if action == "jump" else 0
    x, gy = cx, ground - bob - jump
    head_r = 48*s
    head_y = gy - 365*s
    stroke = max(7, int(13*s))
    draw.ellipse((x-head_r, head_y-head_r, x+head_r, head_y+head_r), fill=SKIN, outline=INK, width=stroke)
    # A simple swept fringe and side locks make the lead read as a designed cartoon character.
    hair = (45, 43, 62)
    draw.pieslice((x-head_r-5*s, head_y-head_r-11*s, x+head_r+5*s, head_y+head_r*.55),
                  180, 355, fill=hair, outline=INK, width=max(3, int(4*s)))
    draw.polygon(
        [(x-31*s, head_y-29*s), (x-7*s, head_y-48*s), (x+3*s, head_y-24*s),
         (x+23*s, head_y-43*s), (x+38*s, head_y-14*s), (x+12*s, head_y-22*s)],
        fill=hair,
    )
    # Eyes and expressive eyebrows
    look = 7 * direction
    for ex in (-17, 17):
        eye_x = x+ex*s+look
        draw.ellipse((eye_x-5*s, head_y-9*s, eye_x+5*s, head_y+5*s), fill=(255,255,255))
        draw.ellipse((eye_x-2*s, head_y-6*s, eye_x+3*s, head_y+3*s), fill=INK)
    draw.arc((x-25*s, head_y-34*s, x-4*s, head_y-17*s), 190, 345, fill=INK, width=max(3, int(4*s)))
    draw.arc((x+4*s, head_y-34*s, x+25*s, head_y-17*s), 190, 345, fill=INK, width=max(3, int(4*s)))
    draw.ellipse((x-31*s, head_y+18*s, x-20*s, head_y+25*s), fill=(245,151,145))
    draw.ellipse((x+20*s, head_y+18*s, x+31*s, head_y+25*s), fill=(245,151,145))
    mouth_open = talking and int(t*12) % 2 == 0
    if mouth_open:
        draw.ellipse((x-8*s, head_y+15*s, x+9*s, head_y+29*s), fill=(139,55,70))
    else:
        draw.arc((x-12*s, head_y+8*s, x+12*s, head_y+28*s), 10, 170, fill=(139,55,70), width=max(3, int(4*s)))

    shoulder_y = gy - 285*s
    hip_y = gy - 125*s
    torso_bottom = gy - 132*s
    # Bright shirt body, then ink outline and collar detail.
    draw.rounded_rectangle((x-34*s, shoulder_y, x+34*s, torso_bottom), radius=int(22*s), fill=color, outline=INK, width=stroke)
    draw.polygon([(x-12*s, shoulder_y+4*s), (x, shoulder_y+20*s), (x+12*s, shoulder_y+4*s)],
                 fill=(255,255,255), outline=INK)
    # Arms move independently; wave/point/reach create legible gestures.
    swing = gait * 42*s * direction
    left_hand = (x-76*s + swing, shoulder_y + 95*s)
    right_hand = (x+76*s - swing, shoulder_y + 95*s)
    if action == "wave":
        wave = math.sin(t*9)*34*s
        right_hand = (x+95*s, shoulder_y-105*s+wave)
    elif action == "point":
        right_hand = (x+132*s, shoulder_y-35*s)
    elif action == "reach":
        right_hand = (x+115*s, shoulder_y+28*s)
    elif action == "think":
        right_hand = (x+48*s, head_y+12*s)
    _line(draw, [(x-27*s, shoulder_y+20*s), left_hand], INK, stroke)
    _line(draw, [(x+27*s, shoulder_y+20*s), right_hand], INK, stroke)
    for hx, hy in (left_hand, right_hand):
        draw.ellipse((hx-12*s, hy-12*s, hx+12*s, hy+12*s), fill=SKIN, outline=INK, width=max(3, int(4*s)))
    leg_amp = 55*s if action == "run" else 35*s
    stride = gait * leg_amp
    _line(draw, [(x-17*s, hip_y), (x-23*s+stride, gy-54*s)], INK, stroke)
    _line(draw, [(x+17*s, hip_y), (x+23*s-stride, gy-54*s)], INK, stroke)
    # Colorful shoes
    draw.ellipse((x-42*s+stride, gy-63*s, x-5*s+stride, gy-45*s), fill=(255,112,93), outline=INK, width=max(2,int(3*s)))
    draw.ellipse((x+5*s-stride, gy-63*s, x+42*s-stride, gy-45*s), fill=(255,112,93), outline=INK, width=max(2,int(3*s)))


def _draw_props(draw: ImageDraw.ImageDraw, prompt: str, w: int, h: int, t: float) -> None:
    lower = prompt.lower()
    cx, cy = int(w*.76), int(h*.49)
    if any(k in lower for k in ("phone", "message", "text", "call")):
        draw.rounded_rectangle((cx-28, cy-70, cx+28, cy+70), radius=12, fill=(47,57,83), outline=(255,255,255), width=4)
        draw.rounded_rectangle((cx-20, cy-55, cx+20, cy+45), radius=7, fill=(177,226,255))
        draw.ellipse((cx-4, cy+52, cx+4, cy+60), fill=(255,255,255))
        draw.ellipse((cx+42, cy-95+int(5*math.sin(t*4)), cx+86, cy-51+int(5*math.sin(t*4))), fill=(255,119,139))
    elif any(k in lower for k in ("heart", "love", "friend", "friendship", "kind")):
        y = cy - 82 + int(math.sin(t*4)*9)
        draw.ellipse((cx-38, y-20, cx+2, y+20), fill=(255,104,131))
        draw.ellipse((cx-2, y-20, cx+38, y+20), fill=(255,104,131))
        draw.polygon([(cx-38,y-4),(cx+38,y-4),(cx,y+46)], fill=(255,104,131))
    elif any(k in lower for k in ("book", "learn", "study", "school")):
        draw.rounded_rectangle((cx-65, cy-45, cx, cy+45), radius=7, fill=(255,198,91), outline=INK, width=5)
        draw.rounded_rectangle((cx, cy-45, cx+65, cy+45), radius=7, fill=(255,230,157), outline=INK, width=5)
        draw.line((cx,cy-40,cx,cy+40), fill=INK, width=4)


def _frame(prompt: str, motion: str, number: int, total: int, narration: str, has_friend: bool) -> Image.Image:
    w, h = BASE_W, BASE_H
    t = number / FPS
    image = Image.new("RGB", (w, h), (238, 232, 255))
    draw = ImageDraw.Draw(image)
    _draw_background(draw, prompt, w, h)
    action = _action(motion + " " + prompt)
    bob_x = 18 * math.sin(t*1.3)
    ground = h*.76
    travel = 34 * math.sin(t*1.7) if action in ("walk", "run") else 0
    _draw_character(draw, w*.46+bob_x+travel, ground, t, action, (81,155,238), True, scale=1.08)
    if has_friend:
        # A second character reacts with an independent, gentle idle/talk cycle.
        _draw_character(draw, w*.78, ground+5, t, "talk", (255,143,108), False, scale=.78, mirrored=True)
    _draw_props(draw, prompt + " " + narration, w, h, t)
    # Small floating accents move independently to keep the scene alive.
    for i, (x, y) in enumerate(((.20,.34),(.83,.25),(.18,.53))):
        dx = int(math.sin(t*2+i)*8)
        yy = int(h*y + math.sin(t*3+i)*10)
        draw.ellipse((int(w*x)+dx-5, yy-5, int(w*x)+dx+5, yy+5), fill=(255,255,255))
    return image


def render_cartoon_scene_clip(prompt: str, motion_prompt: str, narration: str, audio: SceneAudio,
                              width: int, height: int, output_clip_path: str,
                              ffmpeg_bin: str = "ffmpeg") -> str:
    """Draw every frame from a character rig and encode it as a narrated scene clip."""
    duration = max(2.5, float(audio.scene_duration))
    frame_count = max(1, math.ceil(duration * FPS))
    has_friend = any(word in (prompt + " " + narration).lower()
                     for word in ("friend", "friends", "couple", "together", "दोस्त", "मित्र"))
    os.makedirs(os.path.dirname(output_clip_path), exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="draftflow-cartoon-") as frame_dir:
        for index in range(frame_count):
            frame = _frame(prompt, motion_prompt, index, frame_count, narration, has_friend)
            frame = frame.resize((width, height), Image.Resampling.LANCZOS)
            frame.save(os.path.join(frame_dir, f"frame_{index:05d}.jpg"), quality=90)
        subprocess.run([
            ffmpeg_bin, "-y", "-framerate", str(FPS), "-i", os.path.join(frame_dir, "frame_%05d.jpg"),
            "-i", audio.audio_path, "-filter_complex",
            f"[1:a]aresample=44100,aformat=channel_layouts=stereo,apad=whole_dur={duration:.3f}[a]",
            "-map", "0:v", "-map", "[a]", "-t", f"{duration:.3f}", "-r", str(FPS),
            "-c:v", "libx264", "-preset", "veryfast", "-crf", "19", "-pix_fmt", "yuv420p",
            "-c:a", "aac", "-b:a", "192k", output_clip_path,
        ], check=True, capture_output=True, text=True)
    return output_clip_path
