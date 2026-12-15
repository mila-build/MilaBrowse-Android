package com.milagro.browser

/**
 * Legacy WebView providers do not adjust their visual viewport for the Android
 * IME. Keep the WebView's layout size unchanged and scroll only the focused HTML
 * control into the unobscured part of the existing viewport.
 *
 * [imeOcclusionPx] is the overlap between the bottom of the WebView and the
 * keyboard top, in physical Android pixels (IME inset minus any already-excluded
 * navigation-bar inset). The JS converts it to CSS pixels using devicePixelRatio.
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
              window.__milaImeFocusScrollApplied = false;
              if (occlusionCss <= 0) return;

              const active = document.activeElement;
              if (!active || active === document.body || active === document.documentElement) return;
              const editable = active.matches(
                'input:not([type=hidden]), textarea, select, [contenteditable="true"], [role="textbox"]'
              ) || active.isContentEditable;
              if (!editable) return;

              const visual = window.visualViewport;
              const visibleTop = visual ? visual.offsetTop : 0;
              const viewportBottom = visual
                ? visual.offsetTop + visual.height
                : window.innerHeight;
              const visibleBottom = Math.max(visibleTop + 48, viewportBottom - occlusionCss - 12);

              let rect = active.getBoundingClientRect();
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
