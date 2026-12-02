package io.github.ericchen1121.eightfold

import kotlin.math.hypot
import kotlin.math.roundToInt

data class PointInt(val x: Int, val y: Int)

data class PanelMetrics(
    val widthPx: Int,
    val heightPx: Int
)

object OverlayMath {
    val OPACITY_STEPS = intArrayOf(100, 90, 78)

    fun clampBubblePosition(
        x: Int,
        y: Int,
        bubbleSizePx: Int,
        screenWidth: Int,
        screenHeight: Int,
        topInset: Int = 0,
        bottomInset: Int = 0,
        sideMargin: Int = 0
    ): PointInt {
        val minX = sideMargin.coerceAtLeast(0)
        val maxX = (screenWidth - bubbleSizePx - minX).coerceAtLeast(minX)
        val minY = topInset.coerceAtLeast(0)
        val maxY = (screenHeight - bubbleSizePx - bottomInset.coerceAtLeast(0)).coerceAtLeast(minY)
        return PointInt(
            x = x.coerceIn(minX, maxX),
            y = y.coerceIn(minY, maxY)
        )
    }

    fun snapBubbleX(
        x: Int,
        bubbleSizePx: Int,
        screenWidth: Int,
        sideMargin: Int = 0
    ): Int {
        val minX = sideMargin.coerceAtLeast(0)
        val maxX = (screenWidth - bubbleSizePx - minX).coerceAtLeast(minX)
        val centerX = x + bubbleSizePx / 2f
        return if (centerX < screenWidth / 2f) minX else maxX
    }

    fun isInsideDismissZone(
        bubbleCenterX: Float,
        bubbleCenterY: Float,
        screenWidth: Int,
        screenHeight: Int,
        dismissCenterBottomOffsetPx: Float,
        hitRadiusPx: Float
    ): Boolean {
        val targetX = screenWidth / 2f
        val targetY = screenHeight - dismissCenterBottomOffsetPx
        return hypot(bubbleCenterX - targetX, bubbleCenterY - targetY) <= hitRadiusPx
    }

    fun positionFromFraction(
        xFraction: Float,
        yFraction: Float,
        bubbleSizePx: Int,
        screenWidth: Int,
        screenHeight: Int,
        topInset: Int = 0,
        bottomInset: Int = 0,
        sideMargin: Int = 0
    ): PointInt {
        val minX = sideMargin.coerceAtLeast(0)
        val maxX = (screenWidth - bubbleSizePx - minX).coerceAtLeast(minX)
        val minY = topInset.coerceAtLeast(0)
        val maxY = (screenHeight - bubbleSizePx - bottomInset.coerceAtLeast(0)).coerceAtLeast(minY)
        val x = minX + ((maxX - minX) * xFraction.coerceIn(0f, 1f)).roundToInt()
        val y = minY + ((maxY - minY) * yFraction.coerceIn(0f, 1f)).roundToInt()
        return PointInt(x, y)
    }

    fun fractionFromPosition(
        x: Int,
        y: Int,
        bubbleSizePx: Int,
        screenWidth: Int,
        screenHeight: Int,
        topInset: Int = 0,
        bottomInset: Int = 0,
        sideMargin: Int = 0
    ): Pair<Float, Float> {
        val minX = sideMargin.coerceAtLeast(0)
        val maxX = (screenWidth - bubbleSizePx - minX).coerceAtLeast(minX)
        val minY = topInset.coerceAtLeast(0)
        val maxY = (screenHeight - bubbleSizePx - bottomInset.coerceAtLeast(0)).coerceAtLeast(minY)
        val fx = if (maxX == minX) 0f else (x - minX).toFloat() / (maxX - minX).toFloat()
        val fy = if (maxY == minY) 0f else (y - minY).toFloat() / (maxY - minY).toFloat()
        return Pair(fx.coerceIn(0f, 1f), fy.coerceIn(0f, 1f))
    }

    fun computePanelMetrics(
        screenWidth: Int,
        screenHeight: Int,
        isLandscape: Boolean
    ): PanelMetrics {
        val widthRatio = if (isLandscape) 0.90f else 0.95f
        val heightRatio = if (isLandscape) 0.92f else 0.86f
        val width = (screenWidth * widthRatio).roundToInt().coerceAtLeast(300.coerceAtMost(screenWidth))
        val height = (screenHeight * heightRatio).roundToInt().coerceAtLeast(300.coerceAtMost(screenHeight))
        return PanelMetrics(widthPx = width, heightPx = height)
    }

    fun nextOpacity(currentPercent: Int): Int {
        val idx = OPACITY_STEPS.indexOf(currentPercent)
        return if (idx < 0) OPACITY_STEPS[0] else OPACITY_STEPS[(idx + 1) % OPACITY_STEPS.size]
    }
}
