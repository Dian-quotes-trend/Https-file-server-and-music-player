package com.example.lanfilebox.hub

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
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
import com.example.FsiScheduler
import com.example.ServerPreferences
import com.example.lanfilebox.HostAccessibilityManager
import com.example.lanfilebox.HostAccessibilityService
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Manages the persistent Shazam-style floating Hub bubble.
 * Automatically prefers the optional Accessibility overlay layer (TYPE_ACCESSIBILITY_OVERLAY)
 * when LAN FileBox's Remote Navigation Bridge is connected so the bubble can remain visible
 * over modern Android lock screens, and falls back to TYPE_APPLICATION_OVERLAY otherwise.
 */
object FloatingHubBubbleManager {
  private const val TAG = "FloatingHubBubble"
  private const val BUBBLE_SIZE_DP = 56
  private const val WINDOW_PADDING_DP = 6
  private const val WINDOW_SIZE_DP = BUBBLE_SIZE_DP + WINDOW_PADDING_DP * 2
  private const val EDGE_MARGIN_DP = 8

  private enum class LayerMode { NONE, ACCESSIBILITY, APP_OVERLAY }

  private val mainHandler = Handler(Looper.getMainLooper())
  private var bubbleView: FloatingHubMedallionView? = null
  private var activeWm: WindowManager? = null
  private var activeParams: WindowManager.LayoutParams? = null
  private var activeLayer: LayerMode = LayerMode.NONE
  private var currentEdge: String = FloatingHubGeometry.EDGE_RIGHT
  private var currentBubbleSizePx: Int = 0
  private var snapAnimator: ValueAnimator? = null
  private var transformAnimator: ValueAnimator? = null
  private var isCollapsing: Boolean = false
  private var removeGeneration: Int = 0
  @Volatile private var hubCurrentlyVisible: Boolean = false

  private val idleDimRunnable = Runnable {
    val v = bubbleView ?: return@Runnable
    if (isCollapsing) return@Runnable
    val tuckX = FloatingHubGeometry.computeEdgeTuckPx(currentEdge, currentBubbleSizePx)
    animateTransform(
      view = v,
      targetScale = FloatingHubGeometry.COLLAPSED_SCALE,
      targetAlpha = FloatingHubGeometry.IDLE_DIM_ALPHA,
      targetTranslationX = tuckX,
      durationMs = FloatingHubGeometry.IDLE_COLLAPSE_DURATION_MS,
      dampingRatio = FloatingHubGeometry.COLLAPSE_DAMPING_RATIO,
    )
  }

  fun setHubVisible(context: Context, visible: Boolean) {
    hubCurrentlyVisible = visible
    sync(context.applicationContext)
  }

  fun onAccessibilityDetached(service: HostAccessibilityService) {
    val appCtx = service.applicationContext
    mainHandler.post {
      if (activeLayer == LayerMode.ACCESSIBILITY) {
        removeViewImmediateLocked()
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
      removeViewImmediateLocked()
    } else {
      mainHandler.post { removeViewImmediateLocked() }
    }
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun syncOnMain(appCtx: Context, allowFallbackToAppOverlay: Boolean = true) {
    val prefs = ServerPreferences(appCtx)
    if (!prefs.isFloatingHubEnabled() || hubCurrentlyVisible) {
      collapseAndRemoveLocked()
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
      collapseAndRemoveLocked()
      return
    }

    val existing = bubbleView
    if (existing != null && activeLayer == desiredLayer) {
      existing.visibility = View.VISIBLE
      if (isCollapsing) {
        // Cancel pending collapse and spring smoothly back open.
        removeGeneration++
        isCollapsing = false
        animateTransform(
          view = existing,
          targetScale = FloatingHubGeometry.EXPANDED_SCALE,
          targetAlpha = FloatingHubGeometry.ACTIVE_ALPHA,
          targetTranslationX = 0f,
          durationMs = FloatingHubGeometry.EXPAND_DURATION_MS,
          dampingRatio = FloatingHubGeometry.EXPAND_DAMPING_RATIO,
        )
        scheduleIdleDim()
      }
      return
    }

    removeViewImmediateLocked()

    val hostContext: Context =
      if (desiredLayer == LayerMode.ACCESSIBILITY && a11yService != null) a11yService else appCtx
    val wm =
      runCatching { hostContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager }
        .getOrNull() ?: return

    val density = hostContext.resources.displayMetrics.density
    val bubbleSizePx = (BUBBLE_SIZE_DP * density).toInt()
    val paddingPx = (WINDOW_PADDING_DP * density).toInt()
    val windowSizePx = (WINDOW_SIZE_DP * density).toInt()
    val edgeMarginPx = ((EDGE_MARGIN_DP - WINDOW_PADDING_DP).coerceAtLeast(0) * density).toInt()
    val screenBounds = readScreenSizePx(wm, hostContext)
    val screenW = screenBounds.first
    val screenH = screenBounds.second
    val minY = (48 * density).toInt()
    val maxY = (screenH - windowSizePx - (72 * density).toInt()).coerceAtLeast(minY)

    val savedEdge = FloatingHubGeometry.normalizeEdge(prefs.getFloatingHubEdge())
    val restoredY =
      FloatingHubGeometry.resolveRestoredY(
        yFraction = prefs.getFloatingHubYFraction(),
        screenHeightPx = screenH,
        minY = minY,
        maxY = maxY,
      )
    val initialX =
      if (savedEdge == FloatingHubGeometry.EDGE_LEFT) edgeMarginPx
      else (screenW - windowSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)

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
        windowSizePx,
        windowSizePx,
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

    val entryTuckX = FloatingHubGeometry.computeEdgeTuckPx(savedEdge, bubbleSizePx)
    val touchSlop = ViewConfiguration.get(hostContext).scaledTouchSlop.toFloat()
    val view = FloatingHubMedallionView(hostContext).apply {
      contentDescription = "Open LAN FileBox Server Hub"
      if (animationsEnabled()) {
        alpha = 0f
        scaleX = FloatingHubGeometry.HIDDEN_SCALE
        scaleY = FloatingHubGeometry.HIDDEN_SCALE
        translationX = entryTuckX
      } else {
        alpha = FloatingHubGeometry.ACTIVE_ALPHA
        scaleX = FloatingHubGeometry.EXPANDED_SCALE
        scaleY = FloatingHubGeometry.EXPANDED_SCALE
        translationX = 0f
      }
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
          if (isCollapsing) {
            removeGeneration++
            isCollapsing = false
          }
          animateTransform(
            view = v,
            targetScale = FloatingHubGeometry.PRESSED_SCALE,
            targetAlpha = FloatingHubGeometry.ACTIVE_ALPHA,
            targetTranslationX = 0f,
            durationMs = FloatingHubGeometry.PRESS_DURATION_MS,
            dampingRatio = FloatingHubGeometry.EXPAND_DAMPING_RATIO,
          )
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
            val dynMaxY = (curBounds.second - windowSizePx - (64 * density).toInt()).coerceAtLeast(minY)
            lp.x =
              (startParamX + dx.toInt())
                .coerceIn(-paddingPx, (curBounds.first - windowSizePx + paddingPx).coerceAtLeast(-paddingPx))
            lp.y = (startParamY + dy.toInt()).coerceIn(minY, dynMaxY)
            runCatching { windowMgr.updateViewLayout(v, lp) }
          }
          true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          if (!dragged && event.actionMasked == MotionEvent.ACTION_UP) {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            animateTapPulse(v)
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
            val dynMaxY = (curBounds.second - windowSizePx - (64 * density).toInt()).coerceAtLeast(minY)
            val snap =
              FloatingHubGeometry.computeSnap(
                currentX = lp.x,
                currentY = lp.y,
                bubbleSizePx = windowSizePx,
                screenWidthPx = curBounds.first,
                screenHeightPx = curBounds.second,
                edgeMarginPx = edgeMarginPx,
                minY = minY,
                maxY = dynMaxY,
              )
            currentEdge = snap.edge
            prefs.saveFloatingHubPosition(snap.edge, snap.yFraction)
            animateTransform(
              view = v,
              targetScale = FloatingHubGeometry.EXPANDED_SCALE,
              targetAlpha = FloatingHubGeometry.ACTIVE_ALPHA,
              targetTranslationX = 0f,
              durationMs = FloatingHubGeometry.EXPAND_DURATION_MS,
              dampingRatio = FloatingHubGeometry.EXPAND_DAMPING_RATIO,
            )
            animateSnapX(
              view = v,
              params = lp,
              wm = windowMgr,
              fromX = lp.x,
              toX = snap.targetX,
              minX = -paddingPx,
              maxX = (curBounds.first - windowSizePx + paddingPx).coerceAtLeast(-paddingPx),
            )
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
      currentEdge = savedEdge
      currentBubbleSizePx = bubbleSizePx
      isCollapsing = false
      animateTransform(
        view = view,
        targetScale = FloatingHubGeometry.EXPANDED_SCALE,
        targetAlpha = FloatingHubGeometry.ACTIVE_ALPHA,
        targetTranslationX = 0f,
        durationMs = FloatingHubGeometry.ENTER_DURATION_MS,
        dampingRatio = FloatingHubGeometry.EXPAND_DAMPING_RATIO,
      )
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

  private fun animateTransform(
    view: View,
    targetScale: Float,
    targetAlpha: Float,
    targetTranslationX: Float,
    durationMs: Long,
    dampingRatio: Float,
    onEnd: (() -> Unit)? = null,
  ) {
    transformAnimator?.cancel()
    transformAnimator = null

    if (!animationsEnabled()) {
      view.scaleX = targetScale
      view.scaleY = targetScale
      view.alpha = targetAlpha.coerceIn(0f, 1f)
      view.translationX = targetTranslationX
      onEnd?.invoke()
      return
    }

    val startScale = view.scaleX
    val startAlpha = view.alpha
    val startTx = view.translationX
    var cancelled = false

    transformAnimator =
      ValueAnimator.ofFloat(0f, 1f).apply {
        duration = durationMs
        addUpdateListener { anim ->
          if (bubbleView !== view) return@addUpdateListener
          val progress = anim.animatedValue as Float
          val spring = FloatingHubGeometry.evaluateSpring(progress, dampingRatio)
          val clamped = progress.coerceIn(0f, 1f)
          val scale = FloatingHubGeometry.lerp(startScale, targetScale, spring).coerceAtLeast(0f)
          view.scaleX = scale
          view.scaleY = scale
          view.alpha = FloatingHubGeometry.lerp(startAlpha, targetAlpha, clamped).coerceIn(0f, 1f)
          view.translationX = FloatingHubGeometry.lerp(startTx, targetTranslationX, spring)
        }
        addListener(
          object : AnimatorListenerAdapter() {
            override fun onAnimationCancel(animation: Animator) {
              cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
              if (!cancelled && bubbleView === view) {
                view.scaleX = targetScale
                view.scaleY = targetScale
                view.alpha = targetAlpha.coerceIn(0f, 1f)
                view.translationX = targetTranslationX
                onEnd?.invoke()
              }
            }
          }
        )
        start()
      }
  }

  private fun animateTapPulse(view: View) {
    transformAnimator?.cancel()
    transformAnimator = null

    if (!animationsEnabled()) {
      view.scaleX = FloatingHubGeometry.EXPANDED_SCALE
      view.scaleY = FloatingHubGeometry.EXPANDED_SCALE
      view.alpha = FloatingHubGeometry.ACTIVE_ALPHA
      view.translationX = 0f
      return
    }

    val startAlpha = view.alpha
    val startTx = view.translationX
    val startScale = view.scaleX
    var cancelled = false
    transformAnimator =
      ValueAnimator.ofFloat(0f, 1f).apply {
        duration = FloatingHubGeometry.TAP_PULSE_DURATION_MS
        addUpdateListener { anim ->
          if (bubbleView !== view) return@addUpdateListener
          val progress = anim.animatedValue as Float
          val scale =
            FloatingHubGeometry.evaluateTapPulseScale(
              progress = progress,
              baseScale = FloatingHubGeometry.EXPANDED_SCALE,
              dipScale = FloatingHubGeometry.TAP_DIP_SCALE.coerceAtMost(startScale),
            )
          view.scaleX = scale
          view.scaleY = scale
          view.alpha = FloatingHubGeometry.lerp(startAlpha, FloatingHubGeometry.ACTIVE_ALPHA, progress)
          view.translationX = FloatingHubGeometry.lerp(startTx, 0f, progress)
        }
        addListener(
          object : AnimatorListenerAdapter() {
            override fun onAnimationCancel(animation: Animator) {
              cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
              if (!cancelled && bubbleView === view) {
                view.scaleX = FloatingHubGeometry.EXPANDED_SCALE
                view.scaleY = FloatingHubGeometry.EXPANDED_SCALE
                view.alpha = FloatingHubGeometry.ACTIVE_ALPHA
                view.translationX = 0f
              }
            }
          }
        )
        start()
      }
  }

  private fun animateSnapX(
    view: View,
    params: WindowManager.LayoutParams,
    wm: WindowManager,
    fromX: Int,
    toX: Int,
    minX: Int,
    maxX: Int,
  ) {
    snapAnimator?.cancel()
    snapAnimator = null

    if (!animationsEnabled()) {
      params.x = toX.coerceIn(minX, maxX)
      if (bubbleView === view && view.isAttachedToWindow) {
        runCatching { wm.updateViewLayout(view, params) }
      }
      return
    }

    snapAnimator =
      ValueAnimator.ofFloat(0f, 1f).apply {
        duration = FloatingHubGeometry.SNAP_SPRING_DURATION_MS
        addUpdateListener { anim ->
          if (bubbleView !== view || !view.isAttachedToWindow) return@addUpdateListener
          val progress = anim.animatedValue as Float
          val spring =
            FloatingHubGeometry.evaluateSpring(
              progress = progress,
              dampingRatio = FloatingHubGeometry.SNAP_DAMPING_RATIO,
            )
          val nextX =
            FloatingHubGeometry.lerp(fromX.toFloat(), toX.toFloat(), spring)
              .roundToInt()
              .coerceIn(minX, maxX)
          params.x = nextX
          runCatching { wm.updateViewLayout(view, params) }
        }
        start()
      }
  }

  private fun scheduleIdleDim() {
    mainHandler.removeCallbacks(idleDimRunnable)
    mainHandler.postDelayed(idleDimRunnable, FloatingHubGeometry.IDLE_DIM_DELAY_MS)
  }

  private fun collapseAndRemoveLocked() {
    val v = bubbleView ?: return
    if (activeWm == null) {
      removeViewImmediateLocked()
      return
    }
    if (isCollapsing) return
    mainHandler.removeCallbacks(idleDimRunnable)
    snapAnimator?.cancel()
    snapAnimator = null

    if (!animationsEnabled()) {
      removeViewImmediateLocked()
      return
    }

    isCollapsing = true
    val gen = ++removeGeneration
    val exitTuckX = FloatingHubGeometry.computeEdgeTuckPx(currentEdge, currentBubbleSizePx)
    animateTransform(
      view = v,
      targetScale = FloatingHubGeometry.HIDDEN_SCALE,
      targetAlpha = 0f,
      targetTranslationX = exitTuckX,
      durationMs = FloatingHubGeometry.EXIT_DURATION_MS,
      dampingRatio = FloatingHubGeometry.COLLAPSE_DAMPING_RATIO,
      onEnd = {
        if (gen == removeGeneration) {
          removeViewImmediateLocked()
        }
      },
    )
  }

  private fun removeViewImmediateLocked() {
    removeGeneration++
    isCollapsing = false
    snapAnimator?.cancel()
    snapAnimator = null
    transformAnimator?.cancel()
    transformAnimator = null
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

  private fun animationsEnabled(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()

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
   * Custom Shazam-inspired glowing circular Hub medallion sized inside a padded overlay
   * window so spring overshoot and soft glow shadow never clip against surface borders.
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
      // Medallion keeps 56dp visual proportion inside the 68dp window container for unclipped spring bounce.
      val radius = min(w, h) * (BUBBLE_SIZE_DP.toFloat() / WINDOW_SIZE_DP.toFloat()) * 0.44f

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
