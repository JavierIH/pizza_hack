#!/usr/bin/env python3
"""Builds docs/hero.gif and docs/demo.gif from the frames recorded by ReadmeMediaTest.

    README_MEDIA=1 ./gradlew :app:recordRoborazziDebug --tests '*ReadmeMediaTest*'
    python3 docs/make_gifs.py
"""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
FRAMES = ROOT / "app/build/readme-frames"
OUT = ROOT / "docs"

PHONE_W, PHONE_H = 1200, 2580   # one 400x860dp screen at xxhdpi
DEMO_W = 360                    # GIF width


def load(name):
    return Image.open(FRAMES / f"{name}.png").convert("RGB")


def quantize(frames):
    # One shared palette keeps the neon colors stable between frames (no flicker).
    palette = frames[len(frames) // 2].quantize(colors=128, method=Image.MEDIANCUT)
    return [f.quantize(palette=palette, dither=Image.NONE) for f in frames]


def save(path, frames, durations):
    frames = quantize(frames)
    frames[0].save(path, save_all=True, append_images=frames[1:], duration=durations, loop=0, optimize=True, disposal=1)
    print(f"{path.relative_to(ROOT)}: {len(frames)} frames, {path.stat().st_size / 1024:.0f} KiB")


def hero():
    frames = [load(f"hero_{i:02d}").resize((600, 450), Image.LANCZOS) for i in range(33)]
    save(OUT / "hero.gif", frames, [80] * len(frames))


def demo():
    scenes = {n: (load(f"{n}_on"), load(f"{n}_off")) for n in ("home", "editor", "dominos")}
    frames, durations = [], []
    clock = [0]  # ms, drives the blinking cursor (530 ms on / 530 ms off)

    def shot(scene, y, ms):
        on, off = scenes[scene]
        src = on if (clock[0] // 530) % 2 == 0 else off
        y = int(max(0, min(y, src.height - PHONE_H)))
        frame = src.crop((0, y, PHONE_W, y + PHONE_H)).resize((DEMO_W, DEMO_W * PHONE_H // PHONE_W), Image.LANCZOS)
        frames.append(frame)
        durations.append(ms)
        clock[0] += ms

    def hold(scene, y, ms):
        # Split holds so the cursor keeps blinking.
        while ms > 0:
            step = min(ms, 530)
            shot(scene, y, step)
            ms -= step

    def pan(scene, y0, y1, ms, fps_ms=70):
        n = max(2, ms // fps_ms)
        for i in range(1, n + 1):
            t = i / n
            ease = t * t * (3 - 2 * t)
            shot(scene, y0 + (y1 - y0) * ease, fps_ms)

    hold("home", 0, 1600)
    pan("home", 0, 2700, 1800)
    hold("home", 2700, 900)
    pan("home", 2700, 0, 1000)
    hold("home", 0, 500)
    hold("editor", 0, 2100)
    hold("dominos", 0, 1100)
    pan("dominos", 0, 1800, 1300)
    hold("dominos", 1800, 1600)
    save(OUT / "demo.gif", frames, durations)


if __name__ == "__main__":
    OUT.mkdir(exist_ok=True)
    hero()
    demo()
