package io.github.ericchen1121.eightfold

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayMathTest {

    @Test
    fun clampBubblePosition_keepsBubbleWithinSafeBounds() {
        val clampedTopLeft = OverlayMath.clampBubblePosition(
            x = -40,
            y = -10,
            bubbleSizePx = 150,
            screenWidth = 1080,
            screenHeight = 2400,
            topInset = 80,
            bottomInset = 100,
            sideMargin = 16
        )
        assertEquals(PointInt(16, 80), clampedTopLeft)

        val clampedBottomRight = OverlayMath.clampBubblePosition(
            x = 2000,
            y = 3000,
            bubbleSizePx = 150,
            screenWidth = 1080,
            screenHeight = 2400,
            topInset = 80,
            bottomInset = 100,
            sideMargin = 16
        )
        assertEquals(PointInt(1080 - 150 - 16, 2400 - 150 - 100), clampedBottomRight)
    }

    @Test
    fun snapBubbleX_snapsToNearestHorizontalEdge() {
        assertEquals(12, OverlayMath.snapBubbleX(x = 200, bubbleSizePx = 160, screenWidth = 1080, sideMargin = 12))
        assertEquals(1080 - 160 - 12, OverlayMath.snapBubbleX(x = 600, bubbleSizePx = 160, screenWidth = 1080, sideMargin = 12))
    }

    @Test
    fun isInsideDismissZone_detectsBottomCenterTarget() {
        assertTrue(
            OverlayMath.isInsideDismissZone(
                bubbleCenterX = 540f,
                bubbleCenterY = 2240f,
                screenWidth = 1080,
                screenHeight = 2400,
                dismissCenterBottomOffsetPx = 180f,
                hitRadiusPx = 160f
            )
        )
        assertFalse(
            OverlayMath.isInsideDismissZone(
                bubbleCenterX = 120f,
                bubbleCenterY = 600f,
                screenWidth = 1080,
                screenHeight = 2400,
                dismissCenterBottomOffsetPx = 180f,
                hitRadiusPx = 160f
            )
        )
    }

    @Test
    fun fractionRoundTrip_preservesBubblePosition() {
        val pos = OverlayMath.positionFromFraction(
            xFraction = 1f,
            yFraction = 0.5f,
            bubbleSizePx = 160,
            screenWidth = 2400,
            screenHeight = 1080,
            topInset = 40,
            bottomInset = 40,
            sideMargin = 20
        )
        val (fx, fy) = OverlayMath.fractionFromPosition(
            x = pos.x,
            y = pos.y,
            bubbleSizePx = 160,
            screenWidth = 2400,
            screenHeight = 1080,
            topInset = 40,
            bottomInset = 40,
            sideMargin = 20
        )
        assertEquals(1f, fx, 0.01f)
        assertEquals(0.5f, fy, 0.01f)
    }

    @Test
    fun computePanelMetrics_adaptsToPortraitAndLandscape() {
        val portrait = OverlayMath.computePanelMetrics(1080, 2400, isLandscape = false)
        assertTrue(portrait.widthPx in 950..1080)
        assertTrue(portrait.heightPx in 1900..2200)

        val landscape = OverlayMath.computePanelMetrics(2400, 1080, isLandscape = true)
        assertTrue(landscape.widthPx in 2000..2300)
        assertTrue(landscape.heightPx in 950..1050)
    }

    @Test
    fun nextOpacity_cyclesThroughSteps() {
        assertEquals(90, OverlayMath.nextOpacity(100))
        assertEquals(78, OverlayMath.nextOpacity(90))
        assertEquals(100, OverlayMath.nextOpacity(78))
        assertEquals(100, OverlayMath.nextOpacity(50))
    }
}
