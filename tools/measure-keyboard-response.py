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
import tempfile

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
    parser.add_argument("--fps", default=None, type=int,
                        help="Deprecated compatibility option; actual encoded frame timestamps are used.")
    args = parser.parse_args()

    if not shutil.which("ffmpeg") or not shutil.which("ffprobe"):
        raise SystemExit("ffmpeg and ffprobe are required to decode and timestamp the emulator recording.")

    baseline = np.asarray(Image.open(args.baseline).convert("RGB"), dtype=np.int16)
    height, width, _ = baseline.shape
    top = int(height * 0.70)
    bottom = int(height * 0.84)
    baseline_band = baseline[top:bottom]

    with tempfile.TemporaryDirectory(prefix="mila-keyboard-frames-") as temp_dir:
        frame_pattern = os.path.join(temp_dir, "frame-%05d.png")
        # Probe the presentation timestamp of every real encoded frame.
        # Do not synthesize/interpolate frames: emulator screenrecord can be
        # variable-frame-rate under load, and fps=60 would duplicate frames
        # while pretending the sampling resolution was 16.7 ms.
        probe = subprocess.run(
            ["ffprobe", "-v", "error", "-select_streams", "v:0",
             "-show_entries", "frame=best_effort_timestamp_time",
             "-of", "csv=p=0", args.video],
            capture_output=True,
            text=True,
            check=False,
        )
        if probe.returncode != 0:
            raise SystemExit(f"Could not read encoded frame timestamps: {probe.stderr.strip()}")
        frame_times = []
        for line in probe.stdout.splitlines():
            field = line.strip().split(",", 1)[0]
            try:
                frame_times.append(float(field) * 1000.0)
            except ValueError:
                continue
        result = subprocess.run(
            ["ffmpeg", "-hide_banner", "-loglevel", "error", "-i", args.video,
             "-vsync", "0", frame_pattern],
            capture_output=True,
            text=True,
            check=False,
        )
        if result.returncode != 0:
            raise SystemExit(
                f"Could not decode screen recording: {result.stderr.strip()}"
            )
        paths = sorted(glob.glob(os.path.join(temp_dir, "frame-*.png")))
        if len(paths) != len(frame_times):
            raise SystemExit(
                f"Decoded {len(paths)} frames but ffprobe reported {len(frame_times)} timestamps; "
                "refusing to infer a frame rate."
            )
        if len(frame_times) < 2:
            raise SystemExit("The emulator recording contains too few timestamped frames.")
        frame_intervals = [
            frame_times[i] - frame_times[i - 1]
            for i in range(1, len(frame_times))
            if frame_times[i] > frame_times[i - 1]
        ]
        median_interval = float(np.median(frame_intervals)) if frame_intervals else 0.0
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
                frame_time_ms = frame_times[index]
                elapsed_ms = frame_time_ms - args.tap_offset_ms
                if elapsed_ms >= -20:
                    previous_interval = (
                        frame_times[index] - frame_times[index - 1] if index > 0 else 0.0
                    )
                    first = (elapsed_ms, ratio, active_cols, active_rows,
                             int(np.count_nonzero(changed)), previous_interval)
                    break
        if first is None:
            raise SystemExit(
                f"{args.label}: no rendered keyboard toolbar was detected in "
                f"{len(paths)} frames; IME inset visibility alone is not accepted."
            )
        elapsed, ratio, cols, rows, pixels, sample_gap = first
        print(
            f"{args.label}: first captured keyboard toolbar frame at {elapsed:.1f}ms "
            f"(visual-change={ratio:.3f}, columns={cols}, rows={rows}, "
            f"changed_pixels={pixels}, encoded_frames={len(paths)}, "
            f"median_sample_interval={median_interval:.1f}ms, "
            f"preceding_interval={sample_gap:.1f}ms)"
        )
        if elapsed < 1 or elapsed > args.max_ms:
            print(
                f"{args.label}: rendered keyboard response missed the 1-{args.max_ms:.0f}ms target.",
                file=sys.stderr,
            )
            return 1
        return 0


if __name__ == "__main__":
    raise SystemExit(main())
