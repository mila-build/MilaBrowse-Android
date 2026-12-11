"use strict";

const NATIVE_APP = "milaBrowseScripts";

async function runMilaUserScripts() {
  try {
    const scripts = await browser.runtime.sendNativeMessage(NATIVE_APP, {
      action: "getScripts",
      url: window.location.href
    });
    if (!Array.isArray(scripts)) return;

    for (const item of scripts) {
      if (!item || typeof item.source !== "string") continue;
      try {
        // Execute in the isolated extension/content-script world. The script
        // can still work with the page DOM, without being injected into the
        // page's own JavaScript global scope.
        const execute = new Function(item.source);
        execute();
      } catch (error) {
        console.error("Mila user script failed", item.id || "", error);
      }
    }
  } catch (error) {
    // No scripts is a normal case; native bridge failures should not break pages.
    console.debug("Mila user-script bridge unavailable", error);
  }
}

runMilaUserScripts();
