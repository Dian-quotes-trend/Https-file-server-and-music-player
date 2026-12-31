package com.example.lanfilebox.hub

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import com.example.FsiScheduler
import com.example.ServerPreferences
import com.example.lanfilebox.HostAccessibilityManager
import com.example.lanfilebox.HostAccessibilityService
import kotlin.math.min

/**
 * Manages the persistent Shazam-style floating Hub bubble.
 * Automatically prefers the optional Accessibility overlay layer (TYPE_ACCESSIBILITY_OVERLAY)
 * when LAN FileBox's Remote Navigation Bridge is connected so the bubble can remain visible
 * over modern Android lock screens, and falls back to TYPE_APPLICATION_OVERLAY otherwise.
 */
object FloatingHubBubbleManager {
  private const val TAG = "FloatingHubBubble"
  private const val BUBBLE_SIZE_DP = 56
  private const val EDGE_MARGIN_DP = 8

  private enum class LayerMode { NONE, ACCESSIBILITY, APP_OVERLAY }

  private val mainHandler = Handler(Looper.getMainLooper())
  private var bubbleView: FloatingHubMedallionView? = null
  private var activeWm: WindowManager? = null
  private var activeParams: WindowManager.LayoutParams? = null
  private var activeLayer: LayerMode = LayerMode.NONE
  private var snapAnimator: ValueAnimator? = null
  @Volatile private var hubCurrentlyVisible: Boolean = false

  private val idleDimRunnable = Runnable {
    bubbleView?.animate()?.alpha(FloatingHubGeometry.IDLE_DIM_ALPHA)?.setDuration(260L)?.start()
  }

  fun setHubVisible(context: Context, visible: Boolean) {
    hubCurrentlyVisible = visible
    sync(context.applicationContext)
  }

  fun onAccessibilityDetached(service: HostAccessibilityService) {
    val appCtx = service.applicationContext
    mainHandler.post {
      if (activeLayer == LayerMode.ACCESSIBILITY) {
        removeViewLocked()
      }
      syncOnMain(appCtx)
    }
  }

  fun sync(context: Context) {
    val appCtx = context.applicationContext
    if (Looper.myLooper() == Looper.getMainLooper()) {
      syncOnMain(appCtx)
    } else {
      mainHandler.post { syncOnMain(appCtx) }
    }
  }

  fun currentLayerLabel(context: Context): String {
    val a11yService = HostAccessibilityManager.getActiveService()
    val overlayOk = FsiScheduler.canDrawOverlays(context)
    return when {
      a11yService != null -> "Accessibility overlay (lock-screen capable)"
      overlayOk -> "Standard overlay (unlocked screens)"
      else -> "Permission required"
    }
  }

  fun canShowBubble(context: Context): Boolean =
    HostAccessibilityManager.getActiveService() != null || FsiScheduler.canDrawOverlays(context)

  fun hideImmediately() {
    if (Looper.myLooper() == Looper.getMainLooper()) {
      removeViewLocked()
    } else {
      mainHandler.post { removeViewLocked() }
    }
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun syncOnMain(appCtx: Context, allowFallbackToAppOverlay: Boolean = true) {
    val prefs = ServerPreferences(appCtx)
    if (!prefs.isFloatingHubEnabled() || hubCurrentlyVisible) {
      removeViewLocked()
      return
    }

    val a11yService = HostAccessibilityManager.getActiveService()
    val overlayPermitted = FsiScheduler.canDrawOverlays(appCtx)

    val desiredLayer =
      when {
        allowFallbackToAppOverlay && a11yService != null -> LayerMode.ACCESSIBILITY
        overlayPermitted -> LayerMode.APP_OVERLAY
        else -> LayerMode.NONE
      }

    if (desiredLayer == LayerMode.NONE) {
      removeViewLocked()
      return
    }

    if (bubbleView != null && activeLayer == desiredLayer) {
      bubbleView?.visibility = View.VISIBLE
      return
    }

    removeViewLocked()

    val hostContext: Context =
      if (desiredLayer == LayerMode.ACCESSIBILITY && a11yService != null) a11yService else appCtx
    val wm =
      runCatching { hostContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager }
        .getOrNull() ?: return

    val density = hostContext.resources.displayMetrics.density
    val bubbleSizePx = (BUBBLE_SIZE_DP * density).toInt()
    val edgeMarginPx = (EDGE_MARGIN_DP * density).toInt()
    val screenBounds = readScreenSizePx(wm, hostContext)
    val screenW = screenBounds.first
    val screenH = screenBounds.second
    val minY = (48 * density).toInt()
    val maxY = (screenH - bubbleSizePx - (72 * density).toInt()).coerceAtLeast(minY)

    val savedEdge = prefs.getFloatingHubEdge()
    val restoredY =
      FloatingHubGeometry.resolveRestoredY(
        yFraction = prefs.getFloatingHubYFraction(),
        screenHeightPx = screenH,
        minY = minY,
        maxY = maxY,
      )
    val initialX =
      if (savedEdge == FloatingHubGeometry.EDGE_LEFT) edgeMarginPx
      else (screenW - bubbleSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)

    val windowType =
      when {
        desiredLayer == LayerMode.ACCESSIBILITY -> WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else -> {
          @Suppress("DEPRECATION")
          WindowManager.LayoutParams.TYPE_PHONE
        }
      }

    val params =
      WindowManager.LayoutParams(
        bubbleSizePx,
        bubbleSizePx,
        windowType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
          WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = initialX
        y = restoredY
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
      }

    val touchSlop = ViewConfiguration.get(hostContext).scaledTouchSlop.toFloat()
    val view = FloatingHubMedallionView(hostContext).apply {
      contentDescription = "Open LAN FileBox Server Hub"
      alpha = FloatingHubGeometry.ACTIVE_ALPHA
    }

    var downRawX = 0f
    var downRawY = 0f
    var startParamX = 0
    var startParamY = 0
    var dragged = false

    view.setOnTouchListener { v, event ->
      val lp = activeParams ?: return@setOnTouchListener false
      val windowMgr = activeWm ?: return@setOnTouchListener false
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          snapAnimator?.cancel()
          mainHandler.removeCallbacks(idleDimRunnable)
          v.animate().alpha(FloatingHubGeometry.ACTIVE_ALPHA).scaleX(1.06f).scaleY(1.06f).setDuration(120L).start()
          downRawX = event.rawX
          downRawY = event.rawY
          startParamX = lp.x
          startParamY = lp.y
          dragged = false
          true
        }
        MotionEvent.ACTION_MOVE -> {
          val dx = event.rawX - downRawX
          val dy = event.rawY - downRawY
          if (!dragged && !FloatingHubGeometry.isTapGesture(dx, dy, touchSlop)) {
            dragged = true
          }
          if (dragged) {
            val curBounds = readScreenSizePx(windowMgr, hostContext)
            val dynMaxY = (curBounds.second - bubbleSizePx - (64 * density).toInt()).coerceAtLeast(minY)
            lp.x = (startParamX + dx.toInt()).coerceIn(0, (curBounds.first - bubbleSizePx).coerceAtLeast(0))
            lp.y = (startParamY + dy.toInt()).coerceIn(minY, dynMaxY)
            runCatching { windowMgr.updateViewLayout(v, lp) }
          }
          true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          v.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
          if (!dragged && event.actionMasked == MotionEvent.ACTION_UP) {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            FsiScheduler.triggerHub(
              context = appCtx,
              preferNotificationOnly = false,
              assumeForeground = desiredLayer == LayerMode.ACCESSIBILITY,
              forceImmediate = true,
              isFromAlarm = FsiScheduler.isDeviceLocked(appCtx),
              isExplicitUserTrigger = true,
            )
            scheduleIdleDim()
          } else {
            val curBounds = readScreenSizePx(windowMgr, hostContext)
            val dynMaxY = (curBounds.second - bubbleSizePx - (64 * density).toInt()).coerceAtLeast(minY)
            val snap =
              FloatingHubGeometry.computeSnap(
                currentX = lp.x,
                currentY = lp.y,
                bubbleSizePx = bubbleSizePx,
                screenWidthPx = curBounds.first,
                screenHeightPx = curBounds.second,
                edgeMarginPx = edgeMarginPx,
                minY = minY,
                maxY = dynMaxY,
              )
            prefs.saveFloatingHubPosition(snap.edge, snap.yFraction)
            animateSnapX(v, lp, windowMgr, lp.x, snap.targetX)
            scheduleIdleDim()
          }
          true
        }
        else -> false
      }
    }

    val added =
      runCatching {
        wm.addView(view, params)
        true
      }.getOrElse { e ->
        Log.w(TAG, "Failed to attach floating bubble on $desiredLayer: ${e.message}")
        false
      }

    if (added) {
      bubbleView = view
      activeWm = wm
      activeParams = params
      activeLayer = desiredLayer
      scheduleIdleDim()
    } else if (desiredLayer == LayerMode.ACCESSIBILITY && overlayPermitted) {
      // One-time fallback to standard overlay if Accessibility overlay window rejected.
      bubbleView = null
      activeWm = null
      activeParams = null
      activeLayer = LayerMode.NONE
      syncOnMain(appCtx, allowFallbackToAppOverlay = false)
    }
  }

  private fun animateSnapX(
    view: View,
    params: WindowManager.LayoutParams,
    wm: WindowManager,
    fromX: Int,
    toX: Int,
  ) {
    snapAnimator?.cancel()
    snapAnimator =
      ValueAnimator.ofInt(fromX, toX).apply {
        duration = 210L
        interpolator = DecelerateInterpolator()
        addUpdateListener { anim ->
          params.x = anim.animatedValue as Int
          if (bubbleView === view && view.isAttachedToWindow) {
            runCatching { wm.updateViewLayout(view, params) }
          }
        }
        start()
      }
  }

  private fun scheduleIdleDim() {
    mainHandler.removeCallbacks(idleDimRunnable)
    mainHandler.postDelayed(idleDimRunnable, FloatingHubGeometry.IDLE_DIM_DELAY_MS)
  }

  private fun removeViewLocked() {
    snapAnimator?.cancel()
    snapAnimator = null
    mainHandler.removeCallbacks(idleDimRunnable)
    val v = bubbleView
    val wm = activeWm
    bubbleView = null
    activeWm = null
    activeParams = null
    activeLayer = LayerMode.NONE
    if (v != null && wm != null) {
      runCatching { wm.removeViewImmediate(v) }
    }
  }

  private fun readScreenSizePx(wm: WindowManager, context: Context): Pair<Int, Int> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val bounds = wm.currentWindowMetrics.bounds
      bounds.width() to bounds.height()
    } else {
      val dm = context.resources.displayMetrics
      dm.widthPixels to dm.heightPixels
    }
  }

  /**
   * Custom Shazam-inspired glowing circular Hub medallion.
   */
  private class FloatingHubMedallionView(context: Context) : View(context) {
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.argb(110, 2, 10, 28)
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      color = Color.rgb(56, 189, 248) // crisp cyan glow rim
    }
    private val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeCap = Paint.Cap.ROUND
      color = Color.WHITE
    }
    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
    }

    override fun onDraw(canvas: Canvas) {
      val w = width.toFloat()
      val h = height.toFloat()
      val cx = w / 2f
      val cy = h / 2f
      val radius = min(w, h) * 0.44f

      // Soft contact shadow
      canvas.drawCircle(cx, cy + radius * 0.12f, radius * 1.03f, shadowPaint)

      // Radial deep-navy to electric-blue sphere
      bodyPaint.shader =
        RadialGradient(
          cx - radius * 0.25f,
          cy - radius * 0.28f,
          radius * 1.35f,
          intArrayOf(Color.rgb(53, 160, 255), Color.rgb(22, 119, 255), Color.rgb(7, 26, 61)),
          floatArrayOf(0f, 0.55f, 1f),
          Shader.TileMode.CLAMP,
        )
      canvas.drawCircle(cx, cy, radius, bodyPaint)

      // Outer cyan rim
      rimPaint.strokeWidth = radius * 0.11f
      canvas.drawCircle(cx, cy, radius * 0.94f, rimPaint)

      // Minimal concentric Hub / signal emblem (Shazam-inspired simplicity)
      innerRingPaint.strokeWidth = radius * 0.11f
      canvas.drawArc(
        cx - radius * 0.48f,
        cy - radius * 0.48f,
        cx + radius * 0.48f,
        cy + radius * 0.48f,
        -150f,
        120f,
        false,
        innerRingPaint,
      )
      canvas.drawArc(
        cx - radius * 0.48f,
        cy - radius * 0.48f,
        cx + radius * 0.48f,
        cy + radius * 0.48f,
        30f,
        120f,
        false,
        innerRingPaint,
      )
      canvas.drawCircle(cx, cy, radius * 0.15f, centerDotPaint)
    }
  }
}
