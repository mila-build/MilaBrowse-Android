#!/usr/bin/env python3
"""Local HTTP server for Mila Browse browser acceptance fixtures.

The two History API routes are client-side SPA paths. If an older WebView
reloads a same-document history entry instead of restoring its document,
serve the SPA shell so the URL remains reloadable, as it would on a real SPA
host with a history fallback. All other unknown paths keep normal 404 behavior.
"""
from __future__ import annotations

import argparse
import hashlib
import re
import threading
import time
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlsplit


SPA_ROUTES = {
    "/spa-route-from-pushstate",
    "/spa-route-from-replacestate",
}


RANGE_FIXTURE_LENGTH = 1024 * 1024
RANGE_FIXTURE_BYTES = bytes((index * 31 + 17) & 0xFF for index in range(RANGE_FIXTURE_LENGTH))
RANGE_FIXTURE_SHA256 = hashlib.sha256(RANGE_FIXTURE_BYTES).hexdigest()
RANGE_LOG_LOCK = threading.Lock()
INTERACTION_LOG_LOCK = threading.Lock()

# Large enough to keep a parallel Fetch transfer active while the emulator
# drives pause/resume/cancel/retry controls. The byte payload is deterministic.
SLOW_FIXTURE_LENGTH = 8 * 1024 * 1024
SLOW_FIXTURE_BYTES = bytes((index * 19 + 23) & 0xFF for index in range(SLOW_FIXTURE_LENGTH))
SLOW_FIXTURE_CHUNK_BYTES = 4096
SLOW_FIXTURE_CHUNK_DELAY_SECONDS = 0.05


class MilaFixtureHandler(SimpleHTTPRequestHandler):
    range_log_path = Path("/tmp/mila-download-range-requests.log")
    interaction_log_path = Path("/tmp/mila-live-interactions.log")

    def do_GET(self) -> None:
        parsed = urlsplit(self.path)
        if parsed.path == "/live-interaction":
            query = parse_qs(parsed.query)
            token = query.get("token", [""])[0]
            count = query.get("count", [""])[0]
            if re.fullmatch(r"TAB_STATE_\d+", token) and count in {"1", "2"}:
                with INTERACTION_LOG_LOCK:
                    with self.interaction_log_path.open("a", encoding="ascii") as stream:
                        stream.write(f"{token} {count}\n")
                self.send_response(204)
                self.send_header("Cache-Control", "no-store")
                self.end_headers()
            else:
                self.send_error(400, "Invalid live interaction marker")
            return
        if parsed.path == "/mila-range-16.bin":
            self.serve_parallel_range_fixture()
            return
        if parsed.path == "/mila-slow-controls.bin":
            self.serve_slow_controls_fixture()
            return
        if parsed.path == "/mila-range-16.sha256":
            payload = (RANGE_FIXTURE_SHA256 + "  mila-range-16.bin\n").encode("ascii")
            self.send_response(200)
            self.send_header("Content-Type", "text/plain; charset=utf-8")
            self.send_header("Content-Length", str(len(payload)))
            self.end_headers()
            self.wfile.write(payload)
            return
        super().do_GET()

    def serve_parallel_range_fixture(self) -> None:
        range_header = self.headers.get("Range", "")
        match = re.fullmatch(r"bytes=(\d+)-(\d*)", range_header.strip())
        if not match:
            self.send_response(200)
            self.send_header("Content-Type", "application/octet-stream")
            self.send_header("Content-Disposition", 'attachment; filename="mila-range-16.bin"')
            self.send_header("Accept-Ranges", "bytes")
            self.send_header("ETag", '"mila-range-fixture-v1"')
            self.send_header("Content-Length", str(RANGE_FIXTURE_LENGTH))
            self.end_headers()
            self.wfile.write(RANGE_FIXTURE_BYTES)
            return

        start = int(match.group(1))
        end = min(int(match.group(2)) if match.group(2) else RANGE_FIXTURE_LENGTH - 1,
                  RANGE_FIXTURE_LENGTH - 1)
        if start >= RANGE_FIXTURE_LENGTH or end < start:
            self.send_response(416)
            self.send_header("Content-Range", f"bytes */{RANGE_FIXTURE_LENGTH}")
            self.send_header("Content-Length", "0")
            self.end_headers()
            return

        with RANGE_LOG_LOCK:
            with self.range_log_path.open("a", encoding="ascii") as stream:
                stream.write(f"{start}-{end}\n")

        payload = RANGE_FIXTURE_BYTES[start:end + 1]
        self.send_response(206)
        self.send_header("Content-Type", "application/octet-stream")
        self.send_header("Content-Disposition", 'attachment; filename="mila-range-16.bin"')
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("ETag", '"mila-range-fixture-v1"')
        self.send_header("Content-Range", f"bytes {start}-{end}/{RANGE_FIXTURE_LENGTH}")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        try:
            self.wfile.write(payload)
        except (BrokenPipeError, ConnectionResetError):
            pass

    def serve_slow_controls_fixture(self) -> None:
        range_header = self.headers.get("Range", "")
        match = re.fullmatch(r"bytes=(\d+)-(\d*)", range_header.strip())
        if match:
            start = int(match.group(1))
            end = min(
                int(match.group(2)) if match.group(2) else SLOW_FIXTURE_LENGTH - 1,
                SLOW_FIXTURE_LENGTH - 1,
            )
            if start >= SLOW_FIXTURE_LENGTH or end < start:
                self.send_response(416)
                self.send_header("Content-Range", f"bytes */{SLOW_FIXTURE_LENGTH}")
                self.send_header("Content-Length", "0")
                self.end_headers()
                return
            payload = SLOW_FIXTURE_BYTES[start:end + 1]
            self.send_response(206)
            self.send_header("Content-Range", f"bytes {start}-{end}/{SLOW_FIXTURE_LENGTH}")
        else:
            payload = SLOW_FIXTURE_BYTES
            self.send_response(200)
        self.send_header("Content-Type", "application/octet-stream")
        self.send_header("Content-Disposition", 'attachment; filename="mila-slow-controls.bin"')
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("ETag", '"mila-slow-controls-v1"')
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        try:
            for offset in range(0, len(payload), SLOW_FIXTURE_CHUNK_BYTES):
                chunk = payload[offset:offset + SLOW_FIXTURE_CHUNK_BYTES]
                self.wfile.write(chunk)
                self.wfile.flush()
                time.sleep(SLOW_FIXTURE_CHUNK_DELAY_SECONDS)
        except (BrokenPipeError, ConnectionResetError):
            # Fetch closes its active range sockets when the user pauses or cancels.
            return

    def translate_path(self, path: str) -> str:
        parsed = urlsplit(path)
        if parsed.path in SPA_ROUTES:
            path = "/search-target.html"
        return super().translate_path(path)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--range-log", type=Path, default=Path("/tmp/mila-download-range-requests.log"))
    parser.add_argument("--interaction-log", type=Path, default=Path("/tmp/mila-live-interactions.log"))
    args = parser.parse_args()
    fixture_root = Path(__file__).resolve().parent
    MilaFixtureHandler.range_log_path = args.range_log
    MilaFixtureHandler.range_log_path.parent.mkdir(parents=True, exist_ok=True)
    MilaFixtureHandler.interaction_log_path = args.interaction_log
    MilaFixtureHandler.interaction_log_path.parent.mkdir(parents=True, exist_ok=True)
    handler = partial(MilaFixtureHandler, directory=str(fixture_root))
    server = ThreadingHTTPServer(("127.0.0.1", args.port), handler)
    print(f"Serving Mila Browse fixtures from {fixture_root} on 127.0.0.1:{args.port}", flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
