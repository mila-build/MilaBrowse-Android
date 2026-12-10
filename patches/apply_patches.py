#!/usr/bin/env python3
"""Apply small, guarded patches to the Apktool-decoded Mila Browse baseline."""
from __future__ import annotations

import argparse
from pathlib import Path


def replace_once(source: str, old: str, new: str, description: str) -> str:
    count = source.count(old)
    if count != 1:
        raise SystemExit(
            f"Refusing patch {description!r}: expected one exact match, found {count}. "
            "The baseline may have changed; review before editing."
        )
    return source.replace(old, new, 1)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("smali_root", type=Path)
    args = parser.parse_args()
    target = args.smali_root / "com/milagro/browser/browser/BrowserActivity.smali"
    if not target.is_file():
        raise SystemExit(f"BrowserActivity smali not found: {target}")

    source = target.read_text(encoding="utf-8")

    on_new_intent_old = """    :cond_0
    invoke-static {p1}, Lcom/milagro/browser/browser/BrowserActivity;->u(Landroid/content/Intent;)Ljava/lang/String;

    .line 26
    .line 27
    .line 28
    move-result-object p1

    .line 29
    if-eqz p1, :cond_3

    .line 30
    .line 31
    iget-boolean v0, p0, Lcom/milagro/browser/browser/BrowserActivity;->C:Z
"""
    on_new_intent_new = """    :cond_0
    move-object v2, p1

    invoke-static {p1}, Lcom/milagro/browser/browser/BrowserActivity;->u(Landroid/content/Intent;)Ljava/lang/String;

    .line 26
    .line 27
    .line 28
    move-result-object p1

    .line 29
    if-nez p1, :cond_mila_exit_url_ready

    const-string v0, "mila.exit_private"

    invoke-virtual {v2, v0, v1}, Landroid/content/Intent;->getBooleanExtra(Ljava/lang/String;Z)Z

    move-result v0

    if-eqz v0, :cond_3

    const-string p1, "about:blank"

    :cond_mila_exit_url_ready
    .line 30
    .line 31
    iget-boolean v0, p0, Lcom/milagro/browser/browser/BrowserActivity;->C:Z
"""
    source = replace_once(
        source, on_new_intent_old, on_new_intent_new,
        "route explicit private-exit intent through existing owner-profile restoration",
    )

    back_old = """    :cond_2
    invoke-virtual {p0}, Landroid/app/Activity;->finish()V

    .line 57
    .line 58
    .line 59
    return-void
.end method
"""
    back_new = """    :cond_2
    iget-boolean v0, p0, Lcom/milagro/browser/browser/BrowserActivity;->C:Z

    if-eqz v0, :cond_mila_back_finish

    new-instance v0, Landroid/content/Intent;

    const-class v1, Lcom/milagro/browser/browser/BrowserActivity;

    invoke-direct {v0, p0, v1}, Landroid/content/Intent;-><init>(Landroid/content/Context;Ljava/lang/Class;)V

    const-string v1, "mila.exit_private"

    const/4 v2, 0x1

    invoke-virtual {v0, v1, v2}, Landroid/content/Intent;->putExtra(Ljava/lang/String;Z)Landroid/content/Intent;

    invoke-virtual {p0, v0}, Lcom/milagro/browser/browser/BrowserActivity;->onNewIntent(Landroid/content/Intent;)V

    return-void

    :cond_mila_back_finish
    invoke-virtual {p0}, Landroid/app/Activity;->finish()V

    .line 57
    .line 58
    .line 59
    return-void
.end method
"""
    source = replace_once(
        source, back_old, back_new,
        "exit private mode on back from the final blank private page",
    )

    if source.count("mila.exit_private") != 2:
        raise SystemExit("Private-exit patch verification failed")
    if source.count(":cond_mila_exit_url_ready") != 2:
        raise SystemExit("Private-exit URL label verification failed")
    if source.count(":cond_mila_back_finish") != 2:
        raise SystemExit("Private-exit back label verification failed")

    # Root Browser/Settings navigation uses the app_animations transition
    # preference. Default it off to avoid the reported black transition
    # flashes; the existing Customizations toggle still allows users to
    # turn the animations back on.
    preferences = args.smali_root / "wk.smali"
    if not preferences.is_file():
        raise SystemExit(f"Preference defaults smali not found: {preferences}")
    preferences_source = preferences.read_text(encoding="utf-8")
    animation_default_old = """    const-string v2, "app_animations"

    .line 184
    .line 185
    invoke-direct {v1, v2, v7}, Lk41;-><init>(Ljava/lang/Object;Ljava/lang/Object;)V
"""
    animation_default_new = """    const-string v2, "app_animations"

    const-string v0, "false"

    .line 184
    .line 185
    invoke-direct {v1, v2, v0}, Lk41;-><init>(Ljava/lang/Object;Ljava/lang/Object;)V
"""
    preferences_source = replace_once(
        preferences_source,
        animation_default_old,
        animation_default_new,
        "default app animation preference off",
    )

    target.write_text(source, encoding="utf-8")
    preferences.write_text(preferences_source, encoding="utf-8")
    print("Applied guarded BrowserActivity private-exit patches:")
    print("- an explicit exit intent reuses the existing owner-profile restoration path")
    print("- Back on the final blank private page exits private mode instead of finishing the browser Activity")
    print("Applied guarded navigation transition preference patch:")
    print("- app_animations now defaults to false; the existing Customizations toggle remains available")


if __name__ == "__main__":
    main()
