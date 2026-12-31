package com.example.ui

import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.WebView
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.isForwardPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * Adds smooth left-mouse-button hold-and-drag scrolling and Shift+wheel / trackpad scrolling
 * for standard Compose verticalScroll containers without changing visual UI.
 */
fun Modifier.mouseDragToScroll(
  scrollState: ScrollState,
  enabled: Boolean = true,
): Modifier = composed {
  if (!enabled) return@composed this
  val scope = rememberCoroutineScope()
  this.pointerInput(scrollState) {
    val slop = viewConfiguration.touchSlop
    awaitPointerEventScope {
      var dragging = false
      var accumulated = 0f
      var lastY = 0f
      while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull() ?: continue
        val isMouse = change.type == PointerType.Mouse || change.type == PointerType.Stylus
        if (!isMouse) continue
        when (event.type) {
          PointerEventType.Press -> {
            if (event.buttons.isPrimaryPressed) {
              dragging = false
              accumulated = 0f
              lastY = change.position.y
            }
          }
          PointerEventType.Move -> {
            if (event.buttons.isPrimaryPressed) {
              val dy = change.position.y - lastY
              lastY = change.position.y
              accumulated += dy
              if (!dragging && abs(accumulated) > slop) {
                dragging = true
              }
              if (dragging && dy != 0f) {
                scope.launch { scrollState.scrollBy(-dy) }
                change.consume()
              }
            }
          }
          PointerEventType.Release -> {
            if (dragging) {
              change.consume()
            }
            dragging = false
            accumulated = 0f
          }
          else -> Unit
        }
      }
    }
  }
}

/**
 * Adds smooth left-mouse-button hold-and-drag scrolling for LazyColumn lists.
 */
fun Modifier.mouseDragToScrollLazy(
  listState: LazyListState,
  enabled: Boolean = true,
): Modifier = composed {
  if (!enabled) return@composed this
  val scope = rememberCoroutineScope()
  this.pointerInput(listState) {
    val slop = viewConfiguration.touchSlop
    awaitPointerEventScope {
      var dragging = false
      var accumulated = 0f
      var lastY = 0f
      while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull() ?: continue
        val isMouse = change.type == PointerType.Mouse || change.type == PointerType.Stylus
        if (!isMouse) continue
        when (event.type) {
          PointerEventType.Press -> {
            if (event.buttons.isPrimaryPressed) {
              dragging = false
              accumulated = 0f
              lastY = change.position.y
            }
          }
          PointerEventType.Move -> {
            if (event.buttons.isPrimaryPressed) {
              val dy = change.position.y - lastY
              lastY = change.position.y
              accumulated += dy
              if (!dragging && abs(accumulated) > slop) {
                dragging = true
              }
              if (dragging && dy != 0f) {
                scope.launch { listState.scrollBy(-dy) }
                change.consume()
              }
            }
          }
          PointerEventType.Release -> {
            if (dragging) {
              change.consume()
            }
            dragging = false
            accumulated = 0f
          }
          else -> Unit
        }
      }
    }
  }
}

/**
 * Adds smooth left-mouse-button hold-and-drag scrolling for LazyVerticalGrid views.
 */
fun Modifier.mouseDragToScrollGrid(
  gridState: LazyGridState,
  enabled: Boolean = true,
): Modifier = composed {
  if (!enabled) return@composed this
  val scope = rememberCoroutineScope()
  this.pointerInput(gridState) {
    val slop = viewConfiguration.touchSlop
    awaitPointerEventScope {
      var dragging = false
      var accumulated = 0f
      var lastY = 0f
      while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull() ?: continue
        val isMouse = change.type == PointerType.Mouse || change.type == PointerType.Stylus
        if (!isMouse) continue
        when (event.type) {
          PointerEventType.Press -> {
            if (event.buttons.isPrimaryPressed) {
              dragging = false
              accumulated = 0f
              lastY = change.position.y
            }
          }
          PointerEventType.Move -> {
            if (event.buttons.isPrimaryPressed) {
              val dy = change.position.y - lastY
              lastY = change.position.y
              accumulated += dy
              if (!dragging && abs(accumulated) > slop) {
                dragging = true
              }
              if (dragging && dy != 0f) {
                scope.launch { gridState.scrollBy(-dy) }
                change.consume()
              }
            }
          }
          PointerEventType.Release -> {
            if (dragging) {
              change.consume()
            }
            dragging = false
            accumulated = 0f
          }
          else -> Unit
        }
      }
    }
  }
}

/**
 * Intercepts hardware mouse Back / Forward side buttons (and Android mouse back/forward flags).
 */
fun Modifier.mouseBackForwardNavigation(
  onBack: (() -> Unit)? = null,
  onForward: (() -> Unit)? = null,
): Modifier = this.pointerInput(onBack, onForward) {
  awaitPointerEventScope {
    var backHandled = false
    var fwdHandled = false
    while (true) {
      val event = awaitPointerEvent(PointerEventPass.Initial)
      val backPressed = event.buttons.isBackPressed
      val fwdPressed = event.buttons.isForwardPressed
      if (backPressed && !backHandled && onBack != null) {
        backHandled = true
        onBack()
        event.changes.forEach { it.consume() }
      } else if (!backPressed) {
        backHandled = false
      }
      if (fwdPressed && !fwdHandled && onForward != null) {
        fwdHandled = true
        onForward()
        event.changes.forEach { it.consume() }
      } else if (!fwdPressed) {
        fwdHandled = false
      }
    }
  }
}

/**
 * Detects secondary-button (right-click) mouse press for context menus without altering touch UI.
 */
fun Modifier.onMouseSecondaryClick(
  onClick: () -> Unit,
): Modifier = this.pointerInput(onClick) {
  awaitPointerEventScope {
    var triggered = false
    while (true) {
      val event = awaitPointerEvent(PointerEventPass.Main)
      val isMouse = event.changes.any { it.type == PointerType.Mouse }
      if (isMouse && event.type == PointerEventType.Press && event.buttons.isSecondaryPressed && !triggered) {
        triggered = true
        onClick()
        event.changes.forEach { it.consume() }
      } else if (!event.buttons.isSecondaryPressed) {
        triggered = false
      }
    }
  }
}

/**
 * Enhances Android WebView with full desktop-style mouse wheel scrolling (V/H),
 * Ctrl+wheel zooming, click-hold-and-drag panning, and mouse Back/Forward buttons.
 */
fun attachWebViewMouseNavigation(
  webView: WebView,
  onNavigateBack: (() -> Unit)? = null,
  onNavigateForward: (() -> Unit)? = null,
) {
  val touchSlop = ViewConfiguration.get(webView.context).scaledTouchSlop
  val wheelStepPx = (96f * webView.context.resources.displayMetrics.density).toInt().coerceAtLeast(64)

  webView.isFocusable = true
  webView.isFocusableInTouchMode = true
  webView.isVerticalScrollBarEnabled = true
  webView.isHorizontalScrollBarEnabled = true
  webView.overScrollMode = WebView.OVER_SCROLL_IF_CONTENT_SCROLLS

  webView.setOnGenericMotionListener { v, event ->
    val wv = v as? WebView ?: return@setOnGenericMotionListener false
    when (event.actionMasked) {
      MotionEvent.ACTION_SCROLL -> {
        val vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
        val hScroll = event.getAxisValue(MotionEvent.AXIS_HSCROLL)
        if ((event.metaState and KeyEvent.META_CTRL_ON) != 0 && vScroll != 0f) {
          if (vScroll > 0f) wv.zoomIn() else wv.zoomOut()
          return@setOnGenericMotionListener true
        }
        val dx = (-hScroll * wheelStepPx).toInt()
        val dy = (-vScroll * wheelStepPx).toInt()
        if (dx != 0 || dy != 0) {
          val targetX = clampWebViewHorizontalTarget(wv, dx)
          val maxScrollY = (wv.contentHeightPx() - wv.height).coerceAtLeast(0)
          val targetY = (wv.scrollY + dy).coerceIn(0, maxScrollY)
          wv.scrollTo(targetX, targetY)
          return@setOnGenericMotionListener true
        }
        false
      }
      MotionEvent.ACTION_BUTTON_PRESS -> {
        when (event.actionButton) {
          MotionEvent.BUTTON_BACK -> {
            if (wv.canGoBack()) wv.goBack() else onNavigateBack?.invoke()
            true
          }
          MotionEvent.BUTTON_FORWARD -> {
            if (wv.canGoForward()) wv.goForward() else onNavigateForward?.invoke()
            true
          }
          else -> false
        }
      }
      else -> false
    }
  }

  var mouseDownX = 0f
  var mouseDownY = 0f
  var lastMouseX = 0f
  var lastMouseY = 0f
  var isMouseDragging = false

  webView.setOnTouchListener { v, event ->
    val wv = v as? WebView ?: return@setOnTouchListener false
    val isMouse = event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE
    if (!isMouse) return@setOnTouchListener false

    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        if ((event.buttonState and MotionEvent.BUTTON_BACK) != 0) {
          if (wv.canGoBack()) wv.goBack() else onNavigateBack?.invoke()
          return@setOnTouchListener true
        }
        if ((event.buttonState and MotionEvent.BUTTON_FORWARD) != 0) {
          if (wv.canGoForward()) wv.goForward() else onNavigateForward?.invoke()
          return@setOnTouchListener true
        }
        mouseDownX = event.x
        mouseDownY = event.y
        lastMouseX = event.x
        lastMouseY = event.y
        isMouseDragging = false
        false // Let WebView keep focus/tap handling
      }
      MotionEvent.ACTION_MOVE -> {
        if ((event.buttonState and MotionEvent.BUTTON_PRIMARY) == 0) return@setOnTouchListener false
        val totalDx = event.x - mouseDownX
        val totalDy = event.y - mouseDownY
        if (!isMouseDragging && (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop)) {
          isMouseDragging = true
        }
        if (isMouseDragging) {
          val dx = (lastMouseX - event.x).toInt()
          val dy = (lastMouseY - event.y).toInt()
          lastMouseX = event.x
          lastMouseY = event.y
          val targetX = clampWebViewHorizontalTarget(wv, dx)
          val maxScrollY = (wv.contentHeightPx() - wv.height).coerceAtLeast(0)
          wv.scrollTo(targetX, (wv.scrollY + dy).coerceIn(0, maxScrollY))
          return@setOnTouchListener true
        }
        false
      }
      MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
        val consumed = isMouseDragging
        isMouseDragging = false
        consumed
      }
      else -> false
    }
  }
}

private fun clampWebViewHorizontalTarget(wv: WebView, dx: Int): Int {
  return when {
    dx > 0 && wv.canScrollHorizontally(1) -> (wv.scrollX + dx).coerceAtLeast(0)
    dx < 0 && wv.canScrollHorizontally(-1) -> (wv.scrollX + dx).coerceAtLeast(0)
    else -> wv.scrollX
  }
}

private fun WebView.contentHeightPx(): Int {
  @Suppress("DEPRECATION")
  return (contentHeight * scale).toInt().coerceAtLeast(height)
}
