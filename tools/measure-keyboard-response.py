#!/usr/bin/env python3
"""Measure the first rendered software-keyboard toolbar frame in an MP4.

Compares the lower keyboard-toolbar region with a pre-tap screen capture. The
measurement is based on rendered pixels, not WindowInsets or IME visibility flags.
"""
from __future__ import annotations

import argparse
import glob
import os
import shutil
import subprocess
import sys

try:
    import numpy as np
    from PIL import Image
except ImportError as error:
    raise SystemExit(
        "Keyboard frame analysis requires numpy and Pillow; install them in the CI job."
    ) from error


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--video", required=True)
    parser.add_argument("--baseline", required=True)
    parser.add_argument("--tap-offset-ms", required=True, type=float,
                        help="Tap position relative to first encoded video frame")
    parser.add_argument("--label", default="keyboard")
    parser.add_argument("--max-ms", default=100, type=float)
    parser.add_argument("--fps", default=30, type=int)
    args = parser.parse_args()

    if not shutil.which("ffmpeg"):
        raise SystemExit("ffmpeg is required to decode the emulator screen recording.")
    if args.fps not in (30, 60):
        raise SystemExit("Supported analysis frame rates are 30 and 60 fps.")

    baseline = np.asarray(Image.open(args.baseline).convert("RGB"), dtype=np.int16)
    height, width, _ = baseline.shape
    top = int(height * 0.70)
    bottom = int(height * 0.84)
    baseline_band = baseline[top:bottom]

    with subprocess.Popen(
        ["ffmpeg", "-hide_banner", "-loglevel", "error", "-i", args.video,
         "-vf", f"fps={args.fps}", "-vsync", "0",
         os.path.join(os.path.dirname(args.baseline), "keyboard-frame-%05d.png")],
        stdout=subprocess.DEVNULL,
        stderr=subprocess.PIPE,
        text=True,
    ) as proc:
        proc.wait()
        if proc.returncode != 0:
            raise SystemExit(f"Could not decode screen recording: {proc.stderr.read().strip()}")

    pattern = os.path.join(os.path.dirname(args.baseline), "keyboard-frame-*.png")
    paths = sorted(glob.glob(pattern))
    try:
        first = None
        total_pixels = max(1, (bottom - top) * width)
        for index, frame_path in enumerate(paths):
            frame = np.asarray(Image.open(frame_path).convert("RGB"), dtype=np.int16)
            if frame.shape != baseline.shape:
                continue
            band = frame[top:bottom]
            delta = np.max(np.abs(band - baseline_band), axis=2)
            changed = delta > 40
            ratio = float(np.count_nonzero(changed)) / total_pixels
            active_cols = int(np.count_nonzero(np.count_nonzero(changed, axis=0) > 5))
            active_rows = int(np.count_nonzero(np.count_nonzero(changed, axis=1) > 5))
            if ratio >= 0.015 and active_cols >= int(width * 0.35) and active_rows >= 20:
                frame_time_ms = index * (1000.0 / args.fps)
                elapsed_ms = frame_time_ms - args.tap_offset_ms
                if elapsed_ms >= -20:
                    first = (elapsed_ms, ratio, active_cols, active_rows,
                             int(np.count_nonzero(changed)))
                    break
        if first is None:
            raise SystemExit(
                f"{args.label}: no rendered keyboard toolbar was detected in "
                f"{len(paths)} frames; IME inset visibility alone is not accepted."
            )
        elapsed, ratio, cols, rows, pixels = first
        print(
            f"{args.label}: first keyboard toolbar frame at {elapsed:.0f}ms "
            f"(visual-change={ratio:.3f}, columns={cols}, rows={rows}, "
            f"changed_pixels={pixels}, frame_rate={args.fps})"
        )
        if elapsed < 1 or elapsed > args.max_ms:
            print(
                f"{args.label}: rendered keyboard response missed the 1-{args.max_ms:.0f}ms target.",
                file=sys.stderr,
            )
            return 1
        return 0
    finally:
        for frame_path in paths:
            try:
                os.remove(frame_path)
            except OSError:
                pass


if __name__ == "__main__":
    raise SystemExit(main())
