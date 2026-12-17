#!/usr/bin/env python3
"""Measure the first actual-present frame on Android's software IME surface."""
from __future__ import annotations

import argparse
import re
import sys

try:
    import numpy as np
    from PIL import Image
except ImportError as error:
    raise SystemExit("Install numpy and Pillow to verify rendered keyboard pixels.") from error


def read_latency_sections(path: str) -> dict[str, list[int]]:
    sections: dict[str, list[int]] = {}
    current: str | None = None
    with open(path, encoding="utf-8", errors="replace") as stream:
        for raw in stream:
            line = raw.strip()
            if line.startswith("=== ") and line.endswith(" ==="):
                current = line[4:-4]
                sections[current] = []
                continue
            if current is None:
                continue
            values = line.split()
            if len(values) < 3 or not all(re.fullmatch(r"-?\d+", v) for v in values[:3]):
                continue
            # SurfaceFlinger --latency columns: frame-start, preceding-vsync,
            # and the timestamp immediately after submission to hardware.
            # Use column 3 as the first presentation timestamp.
            actual_present_ns = int(values[2])
            if 0 < actual_present_ns < (1 << 63) - 1:
                sections[current].append(actual_present_ns)
    return sections


def verify_keyboard_pixels(before_path: str, after_path: str) -> tuple[bool, float, int, int]:
    before = np.asarray(Image.open(before_path).convert("RGB"), dtype=np.int16)
    after = np.asarray(Image.open(after_path).convert("RGB"), dtype=np.int16)
    if before.shape != after.shape:
        return False, 0.0, 0, 0
    height, width, _ = before.shape
    top, bottom = int(height * 0.66), int(height * 0.90)
    changed = np.max(np.abs(after[top:bottom] - before[top:bottom]), axis=2) > 40
    ratio = float(np.count_nonzero(changed)) / max(1, changed.size)
    columns = int(np.count_nonzero(np.count_nonzero(changed, axis=0) > 5))
    rows = int(np.count_nonzero(np.count_nonzero(changed, axis=1) > 5))
    return ratio >= 0.035 and columns >= int(width * 0.35) and rows >= 30, ratio, columns, rows


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--latency-file", required=True)
    parser.add_argument("--tap-uptime", required=True, type=float)
    parser.add_argument("--before", required=True)
    parser.add_argument("--after", required=True)
    parser.add_argument("--label", default="keyboard")
    parser.add_argument("--max-ms", type=float, default=100.0)
    args = parser.parse_args()

    tap_ns = round(args.tap_uptime * 1_000_000_000)
    sections = read_latency_sections(args.latency_file)
    candidates: list[tuple[int, str]] = []
    for layer, timestamps in sections.items():
        # Avoid the IME placeholder: it can exist before the real keyboard UI.
        if "ImePlaceholder" in layer:
            continue
        for timestamp in timestamps:
            if timestamp >= tap_ns:
                candidates.append((timestamp, layer))
    if not candidates:
        print(
            f"{args.label}: no post-tap actual-present frame was recorded on an "
            "InputMethod surface.",
            file=sys.stderr,
        )
        return 1

    first_ns, layer = min(candidates)
    elapsed_ms = (first_ns - tap_ns) / 1_000_000.0
    pixels_ok, ratio, columns, rows = verify_keyboard_pixels(args.before, args.after)
    print(
        f"{args.label}: first IME surface frame actually presented at "
        f"{elapsed_ms:.1f}ms (layer={layer!r}); "
        f"keyboard-pixel-change={ratio:.3f}, columns={columns}, rows={rows}."
    )
    if not pixels_ok:
        print(
            f"{args.label}: SurfaceFlinger timing was recorded but the after-screenshot "
            "did not show a broad keyboard-sized pixel change.",
            file=sys.stderr,
        )
        return 1
    if elapsed_ms < 1 or elapsed_ms > args.max_ms:
        print(
            f"{args.label}: first visible IME surface frame missed the 1-{args.max_ms:.0f}ms target.",
            file=sys.stderr,
        )
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
