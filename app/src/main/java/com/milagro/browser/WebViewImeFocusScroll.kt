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

              const active = document.activeElement;
              const editable = active && (
                active.matches('input:not([type=hidden]), textarea, select, [contenteditable="true"], [role="textbox"]') ||
                active.isContentEditable
              );

              // Restore any temporary lift as the IME closes. It is a transform,
              // not a height/padding change, so the page's layout viewport is intact.
              const previousLift = window.__milaImeFocusLiftElement;
              const restorePreviousLift = () => {
                if (!previousLift) return;
                previousLift.style.transform = previousLift.__milaImeOriginalTransform || "";
                previousLift.style.transition = previousLift.__milaImeOriginalTransition || "";
                delete previousLift.__milaImeOriginalTransform;
                delete previousLift.__milaImeOriginalTransition;
                window.__milaImeFocusLiftElement = null;
                window.__milaImeFocusLiftCss = 0;
              };
              if (occlusionCss <= 0) {
                restorePreviousLift();
                window.__milaImeFocusScrollApplied = false;
                return;
              }
              if (!editable || active === document.body || active === document.documentElement) return;

              const visual = window.visualViewport;
              const visibleTop = visual ? visual.offsetTop : 0;
              const viewportBottom = visual
                ? visual.offsetTop + visual.height
                : window.innerHeight;
              const visibleBottom = Math.max(visibleTop + 48, viewportBottom - occlusionCss - 12);

              let rect = active.getBoundingClientRect();
              let stickyContainer = active;
              while (stickyContainer &&
                     stickyContainer !== document.body &&
                     stickyContainer !== document.documentElement) {
                const position = window.getComputedStyle(stickyContainer).position;
                if (position === "fixed" || position === "sticky") break;
                stickyContainer = stickyContainer.parentElement;
              }

              if (previousLift && previousLift !== stickyContainer) {
                restorePreviousLift();
                rect = active.getBoundingClientRect();
              }

              if (stickyContainer && stickyContainer !== document.body &&
                  stickyContainer !== document.documentElement) {
                if (!stickyContainer.hasOwnProperty("__milaImeOriginalTransform")) {
                  stickyContainer.__milaImeOriginalTransform = stickyContainer.style.transform;
                  stickyContainer.__milaImeOriginalTransition = stickyContainer.style.transition;
                }
                const currentLift = window.__milaImeFocusLiftCss || 0;
                const originalBottom = rect.bottom + currentLift;
                const desiredLift = Math.max(0, originalBottom - visibleBottom + 12);
                const originalTransition = stickyContainer.__milaImeOriginalTransition || "";
                stickyContainer.style.transition = originalTransition
                  ? originalTransition + ", transform 90ms ease-out"
                  : "transform 90ms ease-out";
                const originalTransform = stickyContainer.__milaImeOriginalTransform || "";
                const baseTransform = originalTransform && originalTransform !== "none"
                  ? originalTransform + " "
                  : "";
                stickyContainer.style.transform =
                  "translate3d(0, -" + desiredLift + "px, 0) " + baseTransform;
                window.__milaImeFocusLiftElement = stickyContainer;
                window.__milaImeFocusLiftCss = desiredLift;
                window.__milaImeFocusScrollApplied = true;
                return;
              }

              // For ordinary in-flow editors, scroll the nearest scrollable
              // ancestor first, then the document. This moves page content only;
              // it never changes innerHeight, CSS height or the viewport itself.
              let scrollContainer = active.parentElement;
              let scrolledContainer = false;
              while (scrollContainer &&
                     scrollContainer !== document.body &&
                     scrollContainer !== document.documentElement) {
                const style = window.getComputedStyle(scrollContainer);
                const overflowCanScroll = /(auto|scroll|overlay)/.test(style.overflowY);
                if (overflowCanScroll &&
                    scrollContainer.scrollHeight > scrollContainer.clientHeight + 2) {
                  const containerRect = scrollContainer.getBoundingClientRect();
                  const containerVisibleBottom = Math.min(containerRect.bottom, visibleBottom);
                  const containerVisibleTop = Math.max(containerRect.top, visibleTop);
                  let delta = 0;
                  if (rect.bottom > containerVisibleBottom - 8) {
                    delta = rect.bottom - containerVisibleBottom + 12;
                  } else if (rect.top < containerVisibleTop + 8) {
                    delta = rect.top - containerVisibleTop - 12;
                  }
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
                  : rect.top < visibleTop + 8
                    ? rect.top - visibleTop - 12
                    : 0;
                if (delta !== 0) window.scrollBy(0, delta);
              }
              window.__milaImeFocusScrollApplied = true;
            })();
        """.trimIndent()
    }
}
