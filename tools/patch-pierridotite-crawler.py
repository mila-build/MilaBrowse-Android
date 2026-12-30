#!/usr/bin/env python3
"""Apply a deterministic scroll-aware patch to the pinned Pierridotite Android robot.

The upstream repository stays pinned. This patch is applied only to its ephemeral
CI checkout and refuses to modify source when the expected upstream contract moves.
"""
from __future__ import annotations

import ast
import sys
from pathlib import Path

MARKER = "MILA_BROWSE_SCROLL_AWARE_CRAWL = True"


def replace_once(source: str, old: str, new: str, label: str) -> str:
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"Pierridotite crawler patch {label!r} matched {count} times; expected exactly one.")
    return source.replace(old, new, 1)


def patch(source: str, filename: str = "crawl.py") -> str:
    if MARKER in source:
        return source

    source = replace_once(
        source,
        "from ecr_trace import parse_xml_bytes  # noqa: E402\n",
        "from ecr_trace import parse_xml_bytes  # noqa: E402\nimport progress  # noqa: E402\n",
        "package-scoped crash filter import",
    )

    source = replace_once(
        source,
        "\n\nclass Phone:\n",
        """

def read_scrollable(xml_path):
    \"\"\"Return the largest accessible vertical scroll container and a visible-content signature.\"\"\"
    try:
        root = ET.parse(xml_path).getroot()
    except (OSError, ET.ParseError):
        return None

    candidates = []
    for node in root.iter("node"):
        if node.get("scrollable") != "true":
            continue
        bounds = [int(v) for v in re.findall(r"-?\d+", node.get("bounds", ""))]
        if len(bounds) != 4 or bounds[2] <= bounds[0] or bounds[3] <= bounds[1]:
            continue
        left, top, right, bottom = bounds
        width, height = right - left, bottom - top
        if width < 160 or height < 180:
            continue

        visible = []
        for child in node.iter("node"):
            if child is node:
                continue
            text = " ".join((child.get("text") or "").split())
            desc = " ".join((child.get("content-desc") or "").split())
            if not (text or desc):
                continue
            child_bounds = [int(v) for v in re.findall(r"-?\d+", child.get("bounds", ""))]
            if len(child_bounds) != 4:
                continue
            x1, y1, x2, y2 = child_bounds
            if x2 <= left or x1 >= right or y2 <= top or y1 >= bottom:
                continue
            visible.append((
                text[:100],
                desc[:100],
                tuple(child_bounds),
                child.get("class", ""),
                child.get("clickable", "false"),
            ))

        if visible:
            candidates.append({
                "bounds": tuple(bounds),
                "signature": tuple(sorted(visible)),
                "area": width * height,
            })

    if not candidates:
        return None
    chosen = max(candidates, key=lambda item: item["area"])
    return {"bounds": chosen["bounds"], "signature": chosen["signature"]}


MILA_BROWSE_SCROLL_AWARE_CRAWL = True


class Phone:
""",
        "scroll-aware helpers",
    )

    source = replace_once(
        source,
        """    def back(self):
        self.adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1.5)

    def type(self, text):
""",
        """    def back(self):
        self.adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1.5)

    def scroll(self, bounds):
        \"\"\"Scroll a visible container; the adb shim records the swipe as a replayable ECR action.\"\"\"
        left, top, right, bottom = [int(v) for v in bounds]
        width, height = right - left, bottom - top
        if width < 160 or height < 180:
            return False
        x = left + width // 2
        start_y = top + height * 82 // 100
        end_y = top + height * 30 // 100
        if not (top < end_y < start_y < bottom):
            return False
        self.adb(
            "shell", "input", "swipe",
            str(x), str(start_y), str(x), str(end_y), "420"
        )
        time.sleep(1.2)
        return True

    def type(self, text):
""",
        "Phone.scroll",
    )

    source = replace_once(
        source,
        """        if "ERRORS SINCE LAST SCREENSHOT" in printed:
            self.issues.append({"title": "An error or a crash was logged", "severity": "major",
                                "screens": [f"{self.folder.name}/{number}"], "folder": self.folder.name})
        texts = set(re.findall(r'text="([^"]+)"', xml_text))
        self.view = {"number": number, "packages": packages, "fields": fields, "controls": controls, "texts": texts,
                     "signature": signature(fields, controls), "xml": xml_path}
""",
        """        if "ERRORS SINCE LAST SCREENSHOT:" in printed:
            log_excerpt = printed.split("ERRORS SINCE LAST SCREENSHOT:", 1)[1]
            app_problems = progress.android_problems(log_excerpt, self.app_id)
            if app_problems:
                self.issues.append({
                    "title": "Mila Browse logged a crash or ANR",
                    "severity": "major",
                    "screens": [f"{self.folder.name}/{number}"],
                    "folder": self.folder.name,
                    "problems": app_problems,
                })
            else:
                # Launcher, emulator and other system messages are not app crashes.
                self.system_log_warnings += 1
        texts = set(re.findall(r'text="([^"]+)"', xml_text))
        self.view = {"number": number, "packages": packages, "fields": fields, "controls": controls, "texts": texts,
                     "signature": signature(fields, controls), "xml": xml_path,
                     "scrollable": read_scrollable(xml_path)}
""",
        "package-scoped crash reporting and scroll metadata",
    )

    source = replace_once(
        source,
        """        self.taps, self.starts, self.number = 0, 0, 0
        self.folder, self.filled, self.view, self.here = None, set(), None, None
""",
        """        self.taps, self.starts, self.number = 0, 0, 0
        self.scrolls, self.system_log_warnings = 0, 0
        self.folder, self.filled, self.view, self.here = None, set(), None, None
""",
        "crawler counters",
    )

    source = replace_once(
        source,
        """                  "fields": len(view["fields"]), "leads": set(), "pending": None, "answered": False, "seen": [f"{self.folder.name}/{view['number']}"]}
""",
        """                  "fields": len(view["fields"]), "leads": set(), "pending": None, "answered": False,
                  "scroll_done": False, "scroll_steps": 0,
                  "seen": [f"{self.folder.name}/{view['number']}"]}
""",
        "scroll state on screens",
    )

    source = replace_once(
        source,
        """    def arrive(self, parent=None, step=None):
        \"\"\"Which screen the robot is on now, added when it is new and not too deep.\"\"\"
        if not self.in_app():
            self.here = None
            return None
        screen = self.match()
""",
        """    def arrive(self, parent=None, step=None, force_new=False):
        \"\"\"Which screen the robot is on now, added when it is new and not too deep.\"\"\"
        if not self.in_app():
            self.here = None
            return None
        screen = None if force_new else self.match()
""",
        "scroll path identity",
    )

    source = replace_once(
        source,
        """            control = self.find(step)
            if control is None:
                return False
            self.tap(control)
            self.look()
            self.arrive()
""",
        """            if step.get("scroll"):
                parent = self.here
                scrollable = self.view.get("scrollable")
                bounds = step.get("bounds") or (scrollable or {}).get("bounds")
                if not bounds or not self.phone.scroll(bounds):
                    return False
                self.look()
                # Reuse the known viewport node during replay; only initial discovery
                # forces a fresh node when a scroll changes the visible content.
                self.arrive(parent, step)
            else:
                control = self.find(step)
                if control is None:
                    return False
                self.tap(control)
                self.look()
                self.arrive()
""",
        "scroll trace replay",
    )

    source = replace_once(
        source,
        """            if control is None:
                screen["done"] = True
                target = self.next_target()
""",
        """            if control is None:
                scrollable = self.view.get("scrollable")
                if (scrollable and not screen["scroll_done"]
                        and screen["scroll_steps"] < 10
                        and len(screen["path"]) < self.depth):
                    before = scrollable["signature"]
                    bounds = scrollable["bounds"]
                    if self.phone.scroll(bounds):
                        self.look()
                        after = self.view.get("scrollable")
                        if after and after["signature"] != before:
                            screen["scroll_steps"] += 1
                            self.scrolls += 1
                            scroll_step = {
                                "scroll": True,
                                "bounds": list(bounds),
                                "index": screen["scroll_steps"],
                            }
                            self.arrive(screen, scroll_step, force_new=True)
                            if self.here is not None and self.here is not screen:
                                screen["leads"].add(self.here["index"])
                            continue
                    screen["scroll_done"] = True
                else:
                    screen["scroll_done"] = True
                screen["done"] = True
                target = self.next_target()
""",
        "scroll at the end of visible controls",
    )

    source = replace_once(
        source,
        """                   "left_app": self.left_app, "taps": self.taps, "starts": self.starts,
                   "finished": not self.out_of_budget(), "seconds": round(self.clock() - self.began)}
""",
        """                   "left_app": self.left_app, "taps": self.taps, "starts": self.starts,
                   "scrolls": self.scrolls, "system_log_warnings": self.system_log_warnings,
                   "finished": not self.out_of_budget(), "seconds": round(self.clock() - self.began)}
""",
        "scroll and system-warning report fields",
    )

    source = replace_once(
        source,
        """                 f"{len(self.screens)} screens found with {self.taps} taps and {self.starts} starts of the app"
""",
        """                 f"{len(self.screens)} screens found with {self.taps} taps, {self.scrolls} scroll steps "
                 f"and {self.starts} starts of the app"
""",
        "scroll report summary",
    )

    source = replace_once(
        source,
        """        if self.issues:
            lines += ["", "## Errors", ""] + [f"- {i['title']} ({', '.join(i['screens'])})" for i in self.issues]
        lines += ["", "Not opened by design: controls that delete, pay, buy or sign out, and anything below the fold (no scrolling)."]
""",
        """        if self.issues:
            lines += ["", "## Mila Browse crashes/ANRs", ""] + [f"- {i['title']} ({', '.join(i['screens'])})" for i in self.issues]
        if self.system_log_warnings:
            lines += ["", "## Emulator/system log warnings", "",
                      f"- {self.system_log_warnings} screenshot(s) had system log messages; no Mila Browse crash or ANR matched the package filter."]
        lines += ["", "Not opened by design: controls that delete, pay, buy or sign out. Accessible scroll containers are explored up to the depth/budget limits."]
""",
        "honest map report",
    )

    source = replace_once(
        source,
        """    parser.add_argument("--taps", type=int, default=150)
    parser.add_argument("--minutes", type=float, default=15)
    parser.add_argument("--depth", type=int, default=8)
""",
        """    parser.add_argument("--taps", type=int, default=int(os.environ.get("MILA_CRAWL_TAPS", "260")))
    parser.add_argument("--minutes", type=float, default=float(os.environ.get("MILA_CRAWL_MINUTES", "25")))
    parser.add_argument("--depth", type=int, default=int(os.environ.get("MILA_CRAWL_DEPTH", "14")))
""",
        "larger model-free discovery defaults",
    )

    try:
        ast.parse(source, filename=filename)
        compile(source, filename, "exec")
    except SyntaxError as exc:
        raise SystemExit(f"Patched Pierridotite crawler failed Python syntax validation: {exc}") from exc
    return source


def main() -> int:
    if len(sys.argv) != 2:
        print("Usage: patch-pierridotite-crawler.py PATH_TO_PINNED_CRAWL.PY", file=sys.stderr)
        return 2
    target = Path(sys.argv[1])
    if not target.is_file():
        raise SystemExit(f"Pinned Pierridotite crawler not found: {target}")
    current = target.read_text(encoding="utf-8")
    patched = patch(current, str(target))
    if patched != current:
        target.write_text(patched, encoding="utf-8")
        print(f"Patched scroll-aware crawler: {target}")
    else:
        print(f"Crawler already has the Mila scroll-aware patch: {target}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
