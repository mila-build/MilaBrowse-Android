package com.milagro.browser

import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewImeFocusScrollTest {
    @Test
    fun scriptUsesActualImeOverlapAndCssPixelRatio() {
        val script = WebViewImeFocusScroll.scriptFor(720)

        assertTrue(script.contains("const occlusionPx = 720"))
        assertTrue(script.contains("window.devicePixelRatio"))
        assertTrue(script.contains("window.__milaImeOcclusionBottomCss"))
    }

    @Test
    fun scriptScrollsFocusedEditableWithoutChangingThePageViewportSize() {
        val script = WebViewImeFocusScroll.scriptFor(600)

        assertTrue(script.contains("document.activeElement"))
        assertTrue(script.contains("input:not([type=hidden]), textarea, select"))
        assertTrue(script.contains("window.scrollBy(0, delta)"))
        assertTrue(script.contains("scrollContainer.scrollTop += delta"))
        assertTrue(script.contains("position === \"fixed\" || position === \"sticky\""))
        assertTrue(script.contains("translate3d(0, -"))
        assertTrue(script.contains("window.__milaImeFocusLiftElement"))
        assertTrue(!script.contains("window.innerHeight ="))
        assertTrue(!script.contains("document.documentElement.style.height"))
    }

    @Test
    fun hiddenImeClearsTheOcclusionWithoutScrollingOrBlurring() {
        val script = WebViewImeFocusScroll.scriptFor(0)

        assertTrue(script.contains("const occlusionPx = 0"))
        assertTrue(script.contains("if (occlusionCss <= 0) {"))
        assertTrue(script.contains("restorePreviousLift()"))
        assertTrue(script.contains("window.__milaImeFocusScrollApplied = false"))
        assertTrue(!script.contains(".blur("))
    }
    @Test
    fun scriptReappliesFocusAdjustmentWhenFocusChangesWhileImeRemainsVisible() {
        val script = WebViewImeFocusScroll.scriptFor(600)
        assertTrue(script.contains("document.addEventListener(\"focusin\", scheduleFocusScroll, true)"))
        assertTrue(script.contains("document.addEventListener(\"focusout\", scheduleFocusScroll, true)"))
        assertTrue(script.contains("window.__milaApplyImeFocusScroll = applyFocusedControl"))
        assertTrue(script.contains("window.requestAnimationFrame(run)"))
        assertTrue(script.contains("mila:ime-occlusion-change"))
    }

    @Test
    fun stickyFocusHandoffCanMoveTheContainerDownWhenTheNewFieldIsAboveViewport() {
        val script = WebViewImeFocusScroll.scriptFor(600)

        assertTrue(script.contains("const originalTop = rect.top + currentLift"))
        assertTrue(script.contains("const originalBottom = rect.bottom + currentLift"))
        assertTrue(script.contains("else if (originalTop < visibleTop + 8)"))
        assertTrue(script.contains("desiredLift = -(visibleTop + 12 - originalTop)"))
        assertTrue(script.contains("window.__milaImeFocusLiftCss = desiredLift"))
    }

}
