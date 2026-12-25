#!/usr/bin/env python3
"""Behavior tests for the runtime Pierridotite crawler patch."""
from __future__ import annotations

import importlib.util
import sys
import tempfile
from pathlib import Path
from unittest.mock import patch


def main() -> int:
    if len(sys.argv) != 2:
        raise SystemExit("Usage: test-pierridotite-crawler-patch.py PATH_TO_PATCHED_CRAWL.PY")
    crawler_path = Path(sys.argv[1]).resolve()
    repo_root = crawler_path.parent.parent.parent
    sys.path.insert(0, str(repo_root / "scripts"))
    patched_source = crawler_path.read_text(encoding="utf-8")
    go_to_source = patched_source.split("    def go_to(", 1)[1].split("    def next_target(", 1)[0]
    run_source = patched_source.split("    def run(", 1)[1].split("    # ---------- writing", 1)[0]
    if "self.arrive(parent, step)" not in go_to_source or "force_new=True" in go_to_source:
        raise SystemExit("Scroll replay must reuse an existing viewport node instead of creating duplicates.")
    if "self.arrive(screen, scroll_step, force_new=True)" not in run_source:
        raise SystemExit("Initial scroll discovery must create a new viewport node for changed content.")

    spec = importlib.util.spec_from_file_location("mila_patched_crawler", crawler_path)
    if spec is None or spec.loader is None:
        raise SystemExit("Could not import patched Pierridotite crawler.")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)

    first = """<hierarchy>
      <node package="com.milagro.browser" class="android.view.View"
       scrollable="true" bounds="[0,100][1080,1800]">
        <node package="com.milagro.browser" class="android.widget.TextView"
         text="Appearance" bounds="[20,200][400,260]" />
        <node package="com.milagro.browser" class="android.widget.TextView"
         text="Search &amp; home" bounds="[20,280][400,340]" />
      </node></hierarchy>"""
    second = """<hierarchy>
      <node package="com.milagro.browser" class="android.view.View"
       scrollable="true" bounds="[0,100][1080,1800]">
        <node package="com.milagro.browser" class="android.widget.TextView"
         text="Privacy &amp; security" bounds="[20,200][400,260]" />
        <node package="com.milagro.browser" class="android.widget.TextView"
         text="Performance" bounds="[20,280][400,340]" />
      </node></hierarchy>"""

    with tempfile.TemporaryDirectory(prefix="mila-crawler-patch-test-") as tmp:
        root = Path(tmp)
        xml_path = root / "01.xml"
        xml_path.write_text(first, encoding="utf-8")
        before = module.read_scrollable(xml_path)
        if before is None or before["bounds"] != (0, 100, 1080, 1800):
            raise SystemExit("Failed to locate the accessible scroll container.")
        xml_path.write_text(second, encoding="utf-8")
        after = module.read_scrollable(xml_path)
        if after is None or after["signature"] == before["signature"]:
            raise SystemExit("Scroll-content signature did not change after the viewport moved.")

        phone = module.Phone("com.milagro.browser")
        commands = []
        phone.adb = lambda *args, **kwargs: commands.append(args)
        with patch.object(module.time, "sleep"):
            if not phone.scroll(before["bounds"]):
                raise SystemExit("Phone.scroll rejected a valid scroll container.")
        if len(commands) != 1 or commands[0][:3] != ("shell", "input", "swipe"):
            raise SystemExit(f"Scroll gesture was not sent through the ECR adb shim: {commands!r}")

        # Verify scroll transitions are kept as new replayable path entries.
        crawler = module.Crawler(phone, root, "com.milagro.browser", taps=10, minutes=1, depth=4)
        crawler.folder = root
        xml_path.write_text(first, encoding="utf-8")
        parent = {"index": 0, "path": [], "signature": set(), "name": "Settings",
                  "fields": 0, "leads": set(), "pending": None, "answered": False,
                  "tried": set(), "done": False, "seen": ["map-01/01"]}
        crawler.screens = [parent]
        crawler.view = {
            "number": "01",
            "packages": {"com.milagro.browser"},
            "fields": [],
            "controls": [],
            "texts": {"Settings"},
            "signature": set(),
            "xml": xml_path,
            "scrollable": before,
        }
        step = {"scroll": True, "bounds": list(before["bounds"]), "index": 1}
        child = crawler.arrive(parent, step, force_new=True)
        if child is None or child is parent or child["path"] != [step]:
            raise SystemExit("Scroll transitions are not represented in the replay path.")

        # Android launcher/system errors must not be reported as Mila Browse crashes.
        def fake_look(folder, number):
            Path(folder, f"{number}.xml").write_text(first, encoding="utf-8")
            return ("ERRORS SINCE LAST SCREENSHOT:\\n"
                    "java.lang.IllegalStateException: Cannot broadcast before boot completed")
        phone.look = fake_look
        crawler.folder = root
        crawler.number = 0
        crawler.system_log_warnings = 0
        crawler.issues = []
        crawler.look()
        if crawler.issues or crawler.system_log_warnings != 1:
            raise SystemExit("A system-only boot warning was incorrectly reported as an app crash.")

        def app_crash_look(folder, number):
            Path(folder, f"{number}.xml").write_text(first, encoding="utf-8")
            return ("ERRORS SINCE LAST SCREENSHOT:\\n"
                    "FATAL EXCEPTION: main\\nProcess: com.milagro.browser, PID: 1234")
        phone.look = app_crash_look
        crawler.look()
        if len(crawler.issues) != 1:
            raise SystemExit("A Mila Browse process crash was not reported.")
    print("Pierridotite scroll detection, replay path and package-scoped crash filtering passed.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
