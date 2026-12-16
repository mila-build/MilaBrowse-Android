#!/usr/bin/env python3
"""Measure the first rendered software-keyboard toolbar frame in a screen recording.

The trigger is a visual change against the pre-tap baseline in the lower keyboard
toolbar band, spread across the screen. This deliberately does not use
WindowInsets.ime or dumpsys input_method as a proxy for rendered keyboard pixels.
"""
from __future__ import annotations

import argparse
import glob
import os
import shutil
import struct
import subprocess
import sys
import tempfile
import zlib


def decode_png(path: str) -> tuple[int, int, list[bytearray]]:
    data = open(path, "rb").read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError(f"Not a PNG: {path}")
    offset = 8
    chunks: list[bytes] = []
    width = height = depth = color = interlace = None
    while offset < len(data):
        size = struct.unpack(">I", data[offset:offset + 4])[0]
        kind = data[offset + 4:offset + 8]
        chunk = data[offset + 8:offset + 8 + size]
        offset += size + 12
        if kind == b"IHDR":
            width, height, depth, color, _, _, interlace = struct.unpack(">IIBBBBB", chunk)
        elif kind == b"IDAT":
            chunks.append(chunk)
        elif kind == b"IEND":
            break
    if depth != 8 or color not in (2, 6) or interlace != 0:
        raise ValueError(f"Unsupported PNG layout in {path}: {depth=}, {color=}, {interlace=}")
    bpp = 3 if color == 2 else 4
    stride = width * bpp
    raw = zlib.decompress(b"".join(chunks))
    rows: list[bytearray] = []
    previous = bytearray(stride)
    pos = 0
    for _ in range(height):
        filt = raw[pos]
        pos += 1
        row = bytearray(raw[pos:pos + stride])
        pos += stride
        for i in range(stride):
            left = row[i - bpp] if i >= bpp else 0
            up = previous[i]
            upper_left = previous[i - bpp] if i >= bpp else 0
            if filt == 1:
                row[i] = (row[i] + left) & 255
            elif filt == 2:
                row[i] = (row[i] + up) & 255
            elif filt == 3:
                row[i] = (row[i] + (left + up) // 2) & 255
            elif filt == 4:
                p = left + up - upper_left
                pa, pb, pc = abs(p - left), abs(p - up), abs(p - upper_left)
                predictor = left if pa <= pb and pa <= pc else (up if pb <= pc else upper_left)
                row[i] = (row[i] + predictor) & 255
            elif filt != 0:
                raise ValueError(f"Invalid PNG row filter {filt} in {path}")
        decoded_row = row
        if bpp == 4:
            # Drop alpha while keeping the rows compact for pixel comparisons.
            rgb = bytearray(width * 3)
            for x in range(width):
                src, dst = x * 4, x * 3
                rgb[dst:dst + 3] = row[src:src + 3]
            row = rgb
        rows.append(row)
        previous = decoded_row
    return width, height, rows


def response_metrics(base_rows: list[bytearray], frame_rows: list[bytearray],
                     width: int, height: int) -> tuple[float, int, int, int]:
    top = int(height * 0.70)
    bottom = int(height * 0.84)
    x_changes = [0] * width
    active_rows = 0
    changed = 0
    total = max(1, (bottom - top) * width)
    for y in range(top, bottom):
        base = base_rows[y]
        frame = frame_rows[y]
        row_changes = 0
        for x in range(width):
            p = x * 3
            delta = max(
                abs(frame[p] - base[p]),
                abs(frame[p + 1] - base[p + 1]),
                abs(frame[p + 2] - base[p + 2]),
            )
            if delta > 40:
                changed += 1
                row_changes += 1
                x_changes[x] += 1
        if row_changes > 5:
            active_rows += 1
    active_cols = sum(1 for count in x_changes if count > 5)
    return changed / total, active_cols, active_rows, changed


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--video", required=True)
    parser.add_argument("--baseline", required=True)
    parser.add_argument("--tap-offset-ms", required=True, type=float,
                        help="Tap time relative to the first recorded frame")
    parser.add_argument("--label", default="keyboard")
    parser.add_argument("--max-ms", default=100, type=float)
    args = parser.parse_args()

    if not shutil.which("ffmpeg"):
        raise SystemExit("ffmpeg is required to decode the emulator screen recording.")

    base_w, base_h, base_rows = decode_png(args.baseline)
    with tempfile.TemporaryDirectory(prefix="mila-keyboard-frames-") as temp:
        pattern = os.path.join(temp, "frame-%05d.png")
        proc = subprocess.run(
            ["ffmpeg", "-hide_banner", "-loglevel", "error", "-i", args.video,
             "-vf", "fps=30", "-vsync", "0", pattern],
            capture_output=True, text=True, check=False,
        )
        if proc.returncode != 0:
            raise SystemExit(f"Could not decode screen recording: {proc.stderr.strip()}")
        paths = sorted(glob.glob(os.path.join(temp, "frame-*.png")))
        first = None
        for index, frame_path in enumerate(paths):
            frame_w, frame_h, frame_rows = decode_png(frame_path)
            if (frame_w, frame_h) != (base_w, base_h):
                continue
            ratio, cols, rows, pixels = response_metrics(
                base_rows, frame_rows, base_w, base_h
            )
            # The Gboard toolbar first appears as a wide band of controls before
            # the key rows finish expanding. In the supplied reference recording
            # this row changes ~3-4% of the band across >70% of screen width.
            if ratio >= 0.015 and cols >= int(base_w * 0.35) and rows >= 20:
                frame_time_ms = index * (1000.0 / 30.0)
                elapsed_ms = frame_time_ms - args.tap_offset_ms
                if elapsed_ms >= -20:
                    first = (elapsed_ms, ratio, cols, rows, pixels, frame_path)
                    break
        if first is None:
            raise SystemExit(
                f"{args.label}: no rendered keyboard toolbar was detected in "
                f"{len(paths)} captured frames; inset visibility alone is not accepted."
            )
        elapsed, ratio, cols, rows, pixels, frame_path = first
        print(
            f"{args.label}: first keyboard toolbar frame at {elapsed:.0f}ms "
            f"(visual-change={ratio:.3f}, columns={cols}, rows={rows}, changed_pixels={pixels})"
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
