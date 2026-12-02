package io.github.ericchen1121.eightfold

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlin.math.hypot
import kotlin.math.roundToInt

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: OverlayPrefs
    private lateinit var themedContext: Context

    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var isBubbleAttached = false

    private var dismissView: View? = null
    private var dismissParams: WindowManager.LayoutParams? = null
    private var isDismissAttached = false

    private var panelWrapper: OverlayBackFrameLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var overlayCard: View? = null
    private var btnOpacity: TextView? = null
    private var overlayProgress: ProgressBar? = null
    private var overlayErrorView: View? = null
    private var overlayErrorDetail: TextView? = null
    private var isPanelAttached = false

    private var webView: WebView? = null
    private var snapAnimator: ValueAnimator? = null
    private var isExpanded = false

    private class OverlayBackFrameLayout(
        context: Context,
        private val onBackPressed: () -> Unit
    ) : FrameLayout(context) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                onBackPressed()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        isRunning = true
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = OverlayPrefs(this)
        themedContext = ContextThemeWrapper(this, R.style.Theme_Eightfold)

        createNotificationChannel()
        startForegroundCompat(buildNotification())

        initWebView()
        initBubbleView()
        initDismissView()
        initPanelView()

        if (prefs.startExpanded) {
            expandOverlay()
        } else {
            attachBubble()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE -> {
                if (isExpanded) collapseOverlay() else expandOverlay()
            }
            ACTION_EXPAND -> expandOverlay()
            ACTION_COLLAPSE -> collapseOverlay()
            ACTION_REFRESH_PREFS -> {
                applyBubbleSize()
                applyPanelSizingAndOpacity()
                if (isBubbleAttached) {
                    repositionBubbleFromPrefs()
                }
            }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        snapAnimator?.cancel()
        if (isBubbleAttached) {
            repositionBubbleFromPrefs()
        }
        if (isPanelAttached) {
            applyPanelSizingAndOpacity()
        }
    }

    override fun onDestroy() {
        isRunning = false
        snapAnimator?.cancel()
        detachBubble()
        detachDismiss()
        detachPanel()
        webView?.apply {
            stopLoading()
            removeJavascriptInterface(WebViewTweaks.JS_BRIDGE_NAME)
            destroy()
        }
        webView = null
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val toggleIntent = Intent(this, OverlayService::class.java).apply { action = ACTION_TOGGLE }
        val togglePending = PendingIntent.getService(
            this,
            1,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, OverlayService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(togglePending)
            .addAction(0, getString(R.string.notif_action_toggle), togglePending)
            .addAction(0, getString(R.string.notif_action_stop), stopPending)
            .build()
    }

    private fun initWebView() {
        val wv = WebView(themedContext)
        WebViewTweaks.configureWebView(
            webView = wv,
            context = this,
            onPageLoading = { loading ->
                overlayProgress?.visibility = if (loading) View.VISIBLE else View.GONE
            },
            onLoadError = { err ->
                if (err != null) {
                    overlayErrorDetail?.text = "${getString(R.string.error_load_desc)}\n($err)"
                    overlayErrorView?.visibility = View.VISIBLE
                } else {
                    overlayErrorView?.visibility = View.GONE
                }
            },
            onCollapseRequested = { collapseOverlay() }
        )
        wv.loadUrl(WebViewTweaks.LIVE_URL)
        webView = wv
    }

    @SuppressLint("InflateParams", "ClickableViewAccessibility")
    private fun initBubbleView() {
        val view = LayoutInflater.from(themedContext).inflate(R.layout.overlay_bubble, null)
        bubbleView = view
        applyBubbleSize()

        val bounds = getScreenBounds()
        val bubblePx = dpToPx(prefs.bubbleSizeDp + 6)
        val isLand = isLandscape()
        val initial = OverlayMath.positionFromFraction(
            xFraction = prefs.getBubbleFractionX(isLand),
            yFraction = prefs.getBubbleFractionY(isLand),
            bubbleSizePx = bubblePx,
            screenWidth = bounds.width,
            screenHeight = bounds.height,
            topInset = bounds.topInset,
            bottomInset = bounds.bottomInset,
            sideMargin = dpToPx(6)
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initial.x
            y = initial.y
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        bubbleParams = params

        val touchSlop = ViewConfiguration.get(themedContext).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var isDragging = false
        var inDismiss = false

        val bubbleCircle = view.findViewById<View>(R.id.bubble_circle)
        bubbleCircle.setOnTouchListener { _, event ->
            val currentParams = bubbleParams ?: return@setOnTouchListener false
            val screen = getScreenBounds()
            val viewWidth = view.width.takeIf { it > 0 } ?: dpToPx(prefs.bubbleSizeDp + 6)
            val viewHeight = view.height.takeIf { it > 0 } ?: viewWidth

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = currentParams.x
                    startY = currentParams.y
                    isDragging = false
                    inDismiss = false
                    bubbleCircle.animate().scaleX(0.93f).scaleY(0.93f).setDuration(90).start()
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!isDragging && hypot(dx, dy) > touchSlop) {
                        isDragging = true
                        attachDismiss()
                    }
                    if (isDragging) {
                        val clamped = OverlayMath.clampBubblePosition(
                            x = (startX + dx).roundToInt(),
                            y = (startY + dy).roundToInt(),
                            bubbleSizePx = viewWidth,
                            screenWidth = screen.width,
                            screenHeight = screen.height,
                            topInset = screen.topInset,
                            bottomInset = screen.bottomInset,
                            sideMargin = dpToPx(4)
                        )
                        currentParams.x = clamped.x
                        currentParams.y = clamped.y
                        safeUpdateViewLayout(view, currentParams)

                        val centerX = clamped.x + viewWidth / 2f
                        val centerY = clamped.y + viewHeight / 2f
                        val nowInDismiss = OverlayMath.isInsideDismissZone(
                            bubbleCenterX = centerX,
                            bubbleCenterY = centerY,
                            screenWidth = screen.width,
                            screenHeight = screen.height,
                            dismissCenterBottomOffsetPx = dpToPx(54) + screen.bottomInset.toFloat(),
                            hitRadiusPx = dpToPx(64).toFloat()
                        )
                        if (nowInDismiss != inDismiss) {
                            inDismiss = nowInDismiss
                            updateDismissHoverState(nowInDismiss)
                            if (nowInDismiss) {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            }
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    bubbleCircle.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
                    detachDismiss()

                    if (!isDragging && event.actionMasked == MotionEvent.ACTION_UP) {
                        expandOverlay()
                    } else if (isDragging) {
                        if (inDismiss && event.actionMasked == MotionEvent.ACTION_UP) {
                            stopSelf()
                        } else {
                            finishBubbleDrag(view, currentParams, viewWidth, screen)
                        }
                    }
                    isDragging = false
                    inDismiss = false
                    true
                }

                else -> false
            }
        }
    }

    @SuppressLint("InflateParams")
    private fun initDismissView() {
        val view = LayoutInflater.from(themedContext).inflate(R.layout.overlay_dismiss, null)
        dismissView = view
        dismissParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dpToPx(24)
        }
    }

    @SuppressLint("InflateParams")
    private fun initPanelView() {
        val wrapper = OverlayBackFrameLayout(themedContext) { handleBackKey() }.apply {
            isFocusableInTouchMode = true
        }
        val content = LayoutInflater.from(themedContext).inflate(R.layout.overlay_panel, wrapper, false)
        wrapper.addView(content)
        panelWrapper = wrapper

        overlayCard = content.findViewById(R.id.overlay_card)
        overlayCard?.clipToOutline = true
        btnOpacity = content.findViewById(R.id.btn_opacity)
        overlayProgress = content.findViewById(R.id.overlay_progress)
        overlayErrorView = content.findViewById(R.id.overlay_error_view)
        overlayErrorDetail = content.findViewById(R.id.overlay_error_detail)

        val container = content.findViewById<FrameLayout>(R.id.webview_container)
        webView?.let { wv ->
            (wv.parent as? FrameLayout)?.removeView(wv)
            container.addView(
                wv,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        // Tap outside panel card collapses back to floating circle
        content.findViewById<View>(R.id.overlay_backdrop).setOnClickListener {
            collapseOverlay()
        }
        // Messenger-style tap on circular 8✦ icon collapses back to floating circle
        content.findViewById<View>(R.id.btn_circle_collapse).setOnClickListener {
            collapseOverlay()
        }
        content.findViewById<View>(R.id.btn_collapse).setOnClickListener {
            collapseOverlay()
        }
        content.findViewById<View>(R.id.btn_close_service).setOnClickListener {
            stopSelf()
        }
        content.findViewById<View>(R.id.btn_reload).setOnClickListener {
            reloadWebView()
        }
        content.findViewById<View>(R.id.btn_overlay_retry).setOnClickListener {
            reloadWebView()
        }
        btnOpacity?.setOnClickListener {
            val next = OverlayMath.nextOpacity(prefs.opacityPercent)
            prefs.opacityPercent = next
            applyPanelSizingAndOpacity()
        }

        panelParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        applyPanelSizingAndOpacity()
    }

    private fun reloadWebView() {
        overlayErrorView?.visibility = View.GONE
        webView?.let { wv ->
            if (wv.url.isNullOrBlank()) {
                wv.loadUrl(WebViewTweaks.LIVE_URL)
            } else {
                wv.reload()
            }
        }
    }

    private fun handleBackKey() {
        val wv = webView
        if (wv == null) {
            collapseOverlay()
            return
        }
        wv.evaluateJavascript("window.__eightfoldHandleBack ? window.__eightfoldHandleBack() : false") { result ->
            if (result == "true") {
                return@evaluateJavascript
            }
            if (wv.canGoBack()) {
                wv.goBack()
            } else {
                collapseOverlay()
            }
        }
    }

    private fun expandOverlay() {
        if (isExpanded) return
        isExpanded = true
        detachBubble()
        detachDismiss()
        applyPanelSizingAndOpacity()
        attachPanel()
        webView?.onResume()
        overlayCard?.apply {
            scaleX = 0.94f
            scaleY = 0.94f
            alpha = 0f
            animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(prefs.opacityPercent / 100f)
                .setDuration(150)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun collapseOverlay() {
        if (!isExpanded) return
        isExpanded = false
        detachPanel()
        repositionBubbleFromPrefs()
        attachBubble()
    }

    private fun finishBubbleDrag(
        view: View,
        params: WindowManager.LayoutParams,
        bubblePx: Int,
        screen: ScreenBounds
    ) {
        val sideMargin = dpToPx(6)
        val targetX = if (prefs.snapToEdge) {
            OverlayMath.snapBubbleX(params.x, bubblePx, screen.width, sideMargin)
        } else {
            params.x
        }
        val targetY = params.y

        if (targetX != params.x) {
            snapAnimator?.cancel()
            val startX = params.x
            snapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
                duration = 210L
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    params.x = anim.animatedValue as Int
                    safeUpdateViewLayout(view, params)
                }
                start()
            }
        }

        val (fx, fy) = OverlayMath.fractionFromPosition(
            x = targetX,
            y = targetY,
            bubbleSizePx = bubblePx,
            screenWidth = screen.width,
            screenHeight = screen.height,
            topInset = screen.topInset,
            bottomInset = screen.bottomInset,
            sideMargin = sideMargin
        )
        prefs.saveBubbleFraction(isLandscape(), fx, fy)
    }

    private fun applyBubbleSize() {
        val view = bubbleView ?: return
        val sizeDp = prefs.bubbleSizeDp
        val sizePx = dpToPx(sizeDp)
        val circle = view.findViewById<View>(R.id.bubble_circle)
        circle.layoutParams = circle.layoutParams.apply {
            width = sizePx
            height = sizePx
        }
        val digit = view.findViewById<TextView>(R.id.bubble_digit)
        val star = view.findViewById<TextView>(R.id.bubble_star)
        val scale = sizeDp / 56f
        digit.textSize = 28f * scale
        star.textSize = 13f * scale
        if (isBubbleAttached) {
            bubbleParams?.let { safeUpdateViewLayout(view, it) }
        }
    }

    private fun repositionBubbleFromPrefs() {
        val view = bubbleView ?: return
        val params = bubbleParams ?: return
        val screen = getScreenBounds()
        val bubblePx = dpToPx(prefs.bubbleSizeDp + 6)
        val isLand = isLandscape()
        val pos = OverlayMath.positionFromFraction(
            xFraction = prefs.getBubbleFractionX(isLand),
            yFraction = prefs.getBubbleFractionY(isLand),
            bubbleSizePx = bubblePx,
            screenWidth = screen.width,
            screenHeight = screen.height,
            topInset = screen.topInset,
            bottomInset = screen.bottomInset,
            sideMargin = dpToPx(6)
        )
        params.x = pos.x
        params.y = pos.y
        if (isBubbleAttached) {
            safeUpdateViewLayout(view, params)
        }
    }

    private fun applyPanelSizingAndOpacity() {
        val card = overlayCard ?: return
        val screen = getScreenBounds()
        val metrics = OverlayMath.computePanelMetrics(screen.width, screen.height, isLandscape())
        val lp = (card.layoutParams as? FrameLayout.LayoutParams)
            ?: FrameLayout.LayoutParams(metrics.widthPx, metrics.heightPx, Gravity.CENTER)
        lp.width = metrics.widthPx
        lp.height = metrics.heightPx
        lp.gravity = Gravity.CENTER
        card.layoutParams = lp

        val pct = prefs.opacityPercent
        card.alpha = pct / 100f
        btnOpacity?.text = "${pct}%"
    }

    private fun updateDismissHoverState(hovered: Boolean) {
        val circle = dismissView?.findViewById<View>(R.id.dismiss_circle) ?: return
        val targetScale = if (hovered) 1.24f else 1.0f
        circle.animate().scaleX(targetScale).scaleY(targetScale).setDuration(120).start()
    }

    private fun attachBubble() {
        if (isBubbleAttached) return
        val view = bubbleView ?: return
        val params = bubbleParams ?: return
        try {
            windowManager.addView(view, params)
            isBubbleAttached = true
        } catch (_: Exception) {
        }
    }

    private fun detachBubble() {
        if (!isBubbleAttached) return
        val view = bubbleView ?: return
        try {
            windowManager.removeViewImmediate(view)
        } catch (_: Exception) {
        }
        isBubbleAttached = false
    }

    private fun attachDismiss() {
        if (isDismissAttached) return
        val view = dismissView ?: return
        val params = dismissParams ?: return
        val screen = getScreenBounds()
        params.y = dpToPx(24) + screen.bottomInset
        try {
            view.alpha = 0f
            windowManager.addView(view, params)
            isDismissAttached = true
            view.animate().alpha(1f).setDuration(130).start()
        } catch (_: Exception) {
        }
    }

    private fun detachDismiss() {
        if (!isDismissAttached) return
        val view = dismissView ?: return
        try {
            windowManager.removeViewImmediate(view)
        } catch (_: Exception) {
        }
        isDismissAttached = false
    }

    private fun attachPanel() {
        if (isPanelAttached) return
        val view = panelWrapper ?: return
        val params = panelParams ?: return
        try {
            windowManager.addView(view, params)
            isPanelAttached = true
        } catch (_: Exception) {
        }
    }

    private fun detachPanel() {
        if (!isPanelAttached) return
        val view = panelWrapper ?: return
        try {
            windowManager.removeViewImmediate(view)
        } catch (_: Exception) {
        }
        isPanelAttached = false
    }

    private fun safeUpdateViewLayout(view: View, params: WindowManager.LayoutParams) {
        try {
            if (view.isAttachedToWindow) {
                windowManager.updateViewLayout(view, params)
            }
        } catch (_: Exception) {
        }
    }

    private data class ScreenBounds(
        val width: Int,
        val height: Int,
        val topInset: Int,
        val bottomInset: Int
    )

    private fun getScreenBounds(): ScreenBounds {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            ScreenBounds(
                width = metrics.bounds.width(),
                height = metrics.bounds.height(),
                topInset = insets.top,
                bottomInset = insets.bottom
            )
        } else {
            val dm = resources.displayMetrics
            ScreenBounds(
                width = dm.widthPixels,
                height = dm.heightPixels,
                topInset = dpToPx(24),
                bottomInset = dpToPx(24)
            )
        }
    }

    private fun isLandscape(): Boolean {
        val screen = getScreenBounds()
        return screen.width > screen.height
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).roundToInt()
    }

    companion object {
        private const val CHANNEL_ID = "eightfold_overlay_channel"
        private const val NOTIFICATION_ID = 8401

        const val ACTION_START = "io.github.ericchen1121.eightfold.action.START"
        const val ACTION_STOP = "io.github.ericchen1121.eightfold.action.STOP"
        const val ACTION_TOGGLE = "io.github.ericchen1121.eightfold.action.TOGGLE"
        const val ACTION_EXPAND = "io.github.ericchen1121.eightfold.action.EXPAND"
        const val ACTION_COLLAPSE = "io.github.ericchen1121.eightfold.action.COLLAPSE"
        const val ACTION_REFRESH_PREFS = "io.github.ericchen1121.eightfold.action.REFRESH_PREFS"

        @Volatile
        var isRunning: Boolean = false
            private set
    }
}
