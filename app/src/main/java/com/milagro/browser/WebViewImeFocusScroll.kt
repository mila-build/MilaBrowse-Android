package com.milagro.browser

/**
 * Legacy WebView providers do not adjust their visual viewport for the Android
 * IME. Keep the WebView's Android bounds and CSS layout size unchanged, while
 * scrolling the focused HTML control or lifting only its sticky/fixed container
 * into the portion of the existing viewport above the floating keyboard.
 */
internal object WebViewImeFocusScroll {
    fun scriptFor(imeOcclusionPx: Int): String {
        val safeOcclusion = imeOcclusionPx.coerceAtLeast(0)
        return """
            (function() {
              const occlusionPx = $safeOcclusion;
              const ratio = window.devicePixelRatio || 1;
              const occlusionCss = occlusionPx / ratio;
              window.__milaImeOcclusionBottomCss = occlusionCss;
              const restorePreviousLift = function() {
                const element = window.__milaImeFocusLiftElement;
                if (!element) return;
                element.style.transform = element.__milaImeOriginalTransform || "";
                element.style.transition = element.__milaImeOriginalTransition || "";
                delete element.__milaImeOriginalTransform;
                delete element.__milaImeOriginalTransition;
                window.__milaImeFocusLiftElement = null;
                window.__milaImeFocusLiftCss = 0;
              };
              const applyFocusedControl = function() {
                const occlusionCss = Math.max(0, Number(window.__milaImeOcclusionBottomCss || 0));
                const active = document.activeElement;
                const editable = active && (
                  active.matches('input:not([type=hidden]), textarea, select, [contenteditable="true"], [role="textbox"]') ||
                  active.isContentEditable
                );
                if (occlusionCss <= 0) {
                  restorePreviousLift();
                  window.__milaImeFocusScrollApplied = false;
                  return;
                }
                if (!editable || active === document.body ||
                    active === document.documentElement) {
                  restorePreviousLift();
                  window.__milaImeFocusScrollApplied = false;
                  return;
                }
                const visual = window.visualViewport;
                const visibleTop = visual ? visual.offsetTop : 0;
                const viewportBottom = visual ? visual.offsetTop + visual.height : window.innerHeight;
                const visibleBottom = Math.max(visibleTop + 48, viewportBottom - occlusionCss - 12);
                let rect = active.getBoundingClientRect();
                let stickyContainer = active;
                while (stickyContainer && stickyContainer !== document.body &&
                       stickyContainer !== document.documentElement) {
                  const position = window.getComputedStyle(stickyContainer).position;
                  if (position === "fixed" || position === "sticky") break;
                  stickyContainer = stickyContainer.parentElement;
                }
                const previousLift = window.__milaImeFocusLiftElement;
                if (previousLift && previousLift !== stickyContainer) {
                  restorePreviousLift();
                  rect = active.getBoundingClientRect();
                }
                if (stickyContainer && stickyContainer !== document.body &&
                    stickyContainer !== document.documentElement) {
                  if (!Object.prototype.hasOwnProperty.call(stickyContainer, "__milaImeOriginalTransform")) {
                    stickyContainer.__milaImeOriginalTransform = stickyContainer.style.transform;
                    stickyContainer.__milaImeOriginalTransition = stickyContainer.style.transition;
                  }
                  const currentLift = window.__milaImeFocusLiftElement === stickyContainer
                    ? (window.__milaImeFocusLiftCss || 0) : 0;
                  // The browser may auto-scroll a newly focused field above the visible
                  // viewport. A sticky parent therefore needs a signed translation:
                  // positive lifts content above the keyboard; negative brings an
                  // overscrolled field back down into the visible part of the page.
                  const originalTop = rect.top + currentLift;
                  const originalBottom = rect.bottom + currentLift;
                  let desiredLift = 0;
                  if (originalBottom > visibleBottom - 8) {
                    desiredLift = originalBottom - visibleBottom + 12;
                  } else if (originalTop < visibleTop + 8) {
                    desiredLift = -(visibleTop + 12 - originalTop);
                  }
                  const originalTransition = stickyContainer.__milaImeOriginalTransition || "";
                  stickyContainer.style.transition = originalTransition
                    ? originalTransition + ", transform 90ms ease-out"
                    : "transform 90ms ease-out";
                  const originalTransform = stickyContainer.__milaImeOriginalTransform || "";
                  const baseTransform = originalTransform && originalTransform !== "none"
                    ? originalTransform + " " : "";
                  stickyContainer.style.transform =
                    "translate3d(0, -" + desiredLift + "px, 0) " + baseTransform;
                  window.__milaImeFocusLiftElement = stickyContainer;
                  window.__milaImeFocusLiftCss = desiredLift;
                  window.__milaImeFocusScrollApplied = true;
                  return;
                }
                if (window.__milaImeFocusLiftElement) {
                  restorePreviousLift();
                  rect = active.getBoundingClientRect();
                }
                let scrollContainer = active.parentElement;
                let scrolledContainer = false;
                while (scrollContainer && scrollContainer !== document.body &&
                       scrollContainer !== document.documentElement) {
                  const style = window.getComputedStyle(scrollContainer);
                  const overflowCanScroll = /(auto|scroll|overlay)/.test(style.overflowY);
                  if (overflowCanScroll && scrollContainer.scrollHeight > scrollContainer.clientHeight + 2) {
                    const containerRect = scrollContainer.getBoundingClientRect();
                    const containerVisibleBottom = Math.min(containerRect.bottom, visibleBottom);
                    const containerVisibleTop = Math.max(containerRect.top, visibleTop);
                    let delta = 0;
                    if (rect.bottom > containerVisibleBottom - 8) delta = rect.bottom - containerVisibleBottom + 12;
                    else if (rect.top < containerVisibleTop + 8) delta = rect.top - containerVisibleTop - 12;
                    if (delta !== 0) {
                      scrollContainer.scrollTop += delta;
                      scrolledContainer = true;
                      break;
                    }
                  }
                  scrollContainer = scrollContainer.parentElement;
                }
                if (!scrolledContainer) {
                  const delta = rect.bottom > visibleBottom - 8
                    ? rect.bottom - visibleBottom + 12
                    : rect.top < visibleTop + 8 ? rect.top - visibleTop - 12 : 0;
                  if (delta !== 0) window.scrollBy(0, delta);
                }
                window.__milaImeFocusScrollApplied = true;
              };
              window.__milaApplyImeFocusScroll = applyFocusedControl;
              const scheduleFocusScroll = function() {
                const run = function() {
                  const apply = window.__milaApplyImeFocusScroll;
                  if (typeof apply === "function") apply();
                };
                if (window.requestAnimationFrame) window.requestAnimationFrame(run);
                else window.setTimeout(run, 0);
              };
              if (!window.__milaImeFocusListenersInstalled) {
                document.addEventListener("focusin", scheduleFocusScroll, true);
                document.addEventListener("focusout", scheduleFocusScroll, true);
                window.addEventListener("pageshow", scheduleFocusScroll);
                window.__milaImeFocusListenersInstalled = true;
              }
              try {
                window.dispatchEvent(new CustomEvent("mila:ime-occlusion-change", {
                  detail: { bottomCss: window.__milaImeOcclusionBottomCss }
                }));
              } catch (_error) { }
              applyFocusedControl();
            })();
        """.trimIndent()
    }
}
