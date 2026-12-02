package io.github.ericchen1121.eightfold

import android.content.Context

class OverlayPrefs(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var startExpanded: Boolean
        get() = prefs.getBoolean(KEY_START_EXPANDED, false)
        set(value) = prefs.edit().putBoolean(KEY_START_EXPANDED, value).apply()

    var snapToEdge: Boolean
        get() = prefs.getBoolean(KEY_SNAP_TO_EDGE, true)
        set(value) = prefs.edit().putBoolean(KEY_SNAP_TO_EDGE, value).apply()

    var bubbleSizeDp: Int
        get() = prefs.getInt(KEY_BUBBLE_SIZE_DP, 56).coerceIn(48, 64)
        set(value) = prefs.edit().putInt(KEY_BUBBLE_SIZE_DP, value.coerceIn(48, 64)).apply()

    var opacityPercent: Int
        get() = prefs.getInt(KEY_OPACITY_PERCENT, 100).coerceIn(60, 100)
        set(value) = prefs.edit().putInt(KEY_OPACITY_PERCENT, value.coerceIn(60, 100)).apply()

    fun getBubbleFractionX(isLandscape: Boolean): Float {
        val key = if (isLandscape) KEY_LANDSCAPE_X else KEY_PORTRAIT_X
        return prefs.getFloat(key, 1f).coerceIn(0f, 1f)
    }

    fun getBubbleFractionY(isLandscape: Boolean): Float {
        val key = if (isLandscape) KEY_LANDSCAPE_Y else KEY_PORTRAIT_Y
        return prefs.getFloat(key, 0.25f).coerceIn(0f, 1f)
    }

    fun saveBubbleFraction(isLandscape: Boolean, xFraction: Float, yFraction: Float) {
        val keyX = if (isLandscape) KEY_LANDSCAPE_X else KEY_PORTRAIT_X
        val keyY = if (isLandscape) KEY_LANDSCAPE_Y else KEY_PORTRAIT_Y
        prefs.edit()
            .putFloat(keyX, xFraction.coerceIn(0f, 1f))
            .putFloat(keyY, yFraction.coerceIn(0f, 1f))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "eightfold_overlay_prefs"
        private const val KEY_START_EXPANDED = "start_expanded"
        private const val KEY_SNAP_TO_EDGE = "snap_to_edge"
        private const val KEY_BUBBLE_SIZE_DP = "bubble_size_dp"
        private const val KEY_OPACITY_PERCENT = "opacity_percent"
        private const val KEY_PORTRAIT_X = "portrait_x"
        private const val KEY_PORTRAIT_Y = "portrait_y"
        private const val KEY_LANDSCAPE_X = "landscape_x"
        private const val KEY_LANDSCAPE_Y = "landscape_y"
    }
}
