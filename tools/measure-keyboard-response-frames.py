#!/usr/bin/env python3
"""Measure the first visible software-keyboard frame from timestamped screencaps.

Unlike a resampled video, every PNG is a real device capture. The sampler
records device uptime immediately before and after each screencap, giving a
conservative interval for when the captured pixels reached the host.
"""
from __future__ import annotations

import argparse
import os
import sys

try:
    import numpy as np
    from PIL import Image
except ImportError as error:
    raise SystemExit(
        "Keyboard frame analysis requires numpy and Pillow; install them in the CI job."
    ) from error


def has_keyboard_toolbar(frame: np.ndarray, baseline_band: np.ndarray,
                         width: int, total_pixels: int) -> tuple[bool, float, int, int, int]:
    band = frame[int(frame.shape[0] * 0.70):int(frame.shape[0] * 0.84)]
    delta = np.max(np.abs(band.astype(np.int16) - baseline_band), axis=2)
    changed = delta > 40
    ratio = float(np.count_nonzero(changed)) / total_pixels
    active_cols = int(np.count_nonzero(np.count_nonzero(changed, axis=0) > 5))
    active_rows = int(np.count_nonzero(np.count_nonzero(changed, axis=1) > 5))
    pixels = int(np.count_nonzero(changed))
    detected = (
        ratio >= 0.015
        and active_cols >= int(width * 0.35)
        and active_rows >= 20
    )
    return detected, ratio, active_cols, active_rows, pixels


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--frames-dir", required=True)
    parser.add_argument("--timestamps", required=True)
    parser.add_argument("--baseline", required=True)
    parser.add_argument("--tap-uptime", required=True, type=float,
                        help="Device /proc/uptime timestamp captured immediately before input tap")
    parser.add_argument("--label", default="keyboard")
    parser.add_argument("--max-ms", default=100, type=float)
    args = parser.parse_args()

    baseline = np.asarray(Image.open(args.baseline).convert("RGB"), dtype=np.uint8)
    height, width, _ = baseline.shape
    top = int(height * 0.70)
    bottom = int(height * 0.84)
    baseline_band = baseline[top:bottom]
    total_pixels = max(1, (bottom - top) * width)
    tap_ms = args.tap_uptime * 1000.0

    try:
        rows = []
        with open(args.timestamps, encoding="utf-8") as stream:
            for line in stream:
                fields = line.split()
                if len(fields) != 3:
                    continue
                index, before, after = fields
                rows.append((int(index), float(before) * 1000.0, float(after) * 1000.0))
    except OSError as error:
        raise SystemExit(f"Could not read frame timestamps: {error}") from error

    if not rows:
        raise SystemExit(f"{args.label}: the on-device screencap sampler produced no timestamps.")

    sample_intervals = [after - before for _, before, after in rows if after >= before]
    median_capture_ms = float(np.median(sample_intervals)) if sample_intervals else 0.0
    first = None
    decoded = 0
    for index, before_ms, after_ms in rows:
        # Only use captures whose screencap command began after the tap. This
        # avoids treating a frame that straddles the input event as post-tap.
        if before_ms < tap_ms or after_ms < before_ms:
            continue
        image_path = os.path.join(args.frames_dir, f"frame-{index:04d}.png")
        if not os.path.isfile(image_path):
            continue
        frame = np.asarray(Image.open(image_path).convert("RGB"), dtype=np.uint8)
        decoded += 1
        if frame.shape != baseline.shape:
            continue
        detected, ratio, cols, rows_count, pixels = has_keyboard_toolbar(
            frame, baseline_band, width, total_pixels
        )
        if detected:
            first = (
                before_ms - tap_ms,
                after_ms - tap_ms,
                ratio,
                cols,
                rows_count,
                pixels,
                index,
            )
            break

    if first is None:
        raise SystemExit(
            f"{args.label}: no rendered keyboard toolbar was found in {decoded} "
            "real post-tap screencaps; an IME inset alone is not accepted."
        )

    lower, upper, ratio, cols, rows_count, pixels, index = first
    capture_width = upper - lower
    print(
        f"{args.label}: first captured keyboard toolbar frame in "
        f"{lower:.1f}-{upper:.1f}ms after tap "
        f"(capture={capture_width:.1f}ms, median_screencap={median_capture_ms:.1f}ms, "
        f"sample={index}, visual-change={ratio:.3f}, columns={cols}, "
        f"rows={rows_count}, changed_pixels={pixels}, decoded_frames={decoded})"
    )
    if lower < 1 or upper > args.max_ms:
        print(
            f"{args.label}: rendered keyboard response could not be proven within "
            f"1-{args.max_ms:.0f}ms from the captured-frame interval.",
            file=sys.stderr,
        )
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
