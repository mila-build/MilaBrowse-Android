#!/usr/bin/env python3
"""Local HTTP server for Mila Browse browser acceptance fixtures.

The two History API routes are client-side SPA paths. If an older WebView
reloads a same-document history entry instead of restoring its document,
serve the SPA shell so the URL remains reloadable, as it would on a real SPA
host with a history fallback. All other unknown paths keep normal 404 behavior.
"""
from __future__ import annotations

import argparse
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit


SPA_ROUTES = {
    "/spa-route-from-pushstate",
    "/spa-route-from-replacestate",
}


class MilaFixtureHandler(SimpleHTTPRequestHandler):
    def translate_path(self, path: str) -> str:
        parsed = urlsplit(path)
        if parsed.path in SPA_ROUTES:
            path = "/search-target.html"
        return super().translate_path(path)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, default=8765)
    args = parser.parse_args()
    fixture_root = Path(__file__).resolve().parent
    handler = partial(MilaFixtureHandler, directory=str(fixture_root))
    server = ThreadingHTTPServer(("127.0.0.1", args.port), handler)
    print(f"Serving Mila Browse fixtures from {fixture_root} on 127.0.0.1:{args.port}", flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
