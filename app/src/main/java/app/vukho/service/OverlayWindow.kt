package app.vukho.service

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.vukho.R
import app.vukho.settings.SettingsRepository
import app.vukho.ui.OverlayHost
import app.vukho.ui.theme.VukhoTheme

class OverlayWindow(
    private val context: Context,
    private val onStartStop: () -> Unit,
    private val onOpenApp: () -> Unit,
) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private val expanded = mutableStateOf(false)
    private var host: View? = null
    private var composeView: ComposeView? = null
    private var owner: OverlayOwner? = null
    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        baseFlags(),
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        val saved = SettingsRepository.overlayPosition()
        if (saved != null) {
            x = saved.first
            y = saved.second
        } else {
            val safe = safeBounds()
            val margin = dp(12)
            x = safe.right - dp(72)
            y = safe.top + (safe.height() * 0.28f).toInt()
            x = x.coerceAtLeast(safe.left + margin)
        }
    }

    fun show() {
        if (host != null) return
        // No FLAG_BLUR_BEHIND: it blurs the entire display behind the bubble,
        // so the video being translated turns into a smear.
        attach(blur = false)
    }

    private fun attach(blur: Boolean) {
        if (blur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.flags = baseFlags() or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            params.blurBehindRadius = 64
        } else {
            clearBlur()
        }
        val themed = ContextThemeWrapper(context, R.style.Theme_Vukho)
        val lifecycle = OverlayOwner()
        lifecycle.create()
        val compose = ComposeView(themed).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(lifecycle)
            setViewTreeViewModelStoreOwner(lifecycle)
            setViewTreeSavedStateRegistryOwner(lifecycle)
            setContent {
                VukhoTheme {
                    OverlayHost(
                        expanded = expanded.value,
                        onExpand = { setExpanded(true) },
                        onCollapse = { setExpanded(false) },
                        onDrag = ::nudge,
                        onDragEnd = ::persist,
                        onStartStop = onStartStop,
                        onOpenApp = {
                            setExpanded(false)
                            onOpenApp()
                        },
                    )
                }
            }
        }
        // Compose resolves the lifecycle from the window's root view, not from itself.
        // Without these on the root, attaching the bubble kills the whole process.
        val root = FrameLayout(themed).apply {
            setViewTreeLifecycleOwner(lifecycle)
            setViewTreeViewModelStoreOwner(lifecycle)
            setViewTreeSavedStateRegistryOwner(lifecycle)
            addView(compose)
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_OUTSIDE && expanded.value) {
                    setExpanded(false)
                }
                false
            }
        }
        owner = lifecycle
        composeView = compose
        host = root
        wm.addView(root, params)
        lifecycle.resume()
        root.viewTreeObserver.addOnGlobalLayoutListener {
            try {
                clamp()
            } catch (_: Throwable) {
            }
        }
    }

    private fun clearBlur() {
        params.flags = baseFlags()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) params.blurBehindRadius = 0
    }

    fun hide() {
        val view = host ?: return
        host = null
        composeView = null
        try {
            wm.removeView(view)
        } catch (_: Throwable) {
        }
        owner?.destroy()
        owner = null
    }

    private fun setExpanded(value: Boolean) {
        expanded.value = value
        apply()
    }

    private fun nudge(dx: Int, dy: Int) {
        params.x += dx
        params.y += dy
        clamp()
    }

    private fun persist() {
        SettingsRepository.setOverlayPosition(params.x, params.y)
    }

    private fun clamp() {
        val view = host ?: return
        if (view.width == 0 || view.height == 0) return
        val safe = safeBounds()
        val margin = dp(8)
        val maxX = (safe.right - view.width - margin).coerceAtLeast(safe.left + margin)
        val maxY = (safe.bottom - view.height - margin).coerceAtLeast(safe.top + margin)
        val nextX = params.x.coerceIn(safe.left + margin, maxX)
        val nextY = params.y.coerceIn(safe.top + margin, maxY)
        if (nextX == params.x && nextY == params.y) return
        params.x = nextX
        params.y = nextY
        apply()
    }

    private fun apply() {
        val view = host ?: return
        try {
            wm.updateViewLayout(view, params)
        } catch (_: IllegalArgumentException) {
        }
    }

    private fun safeBounds(): Rect {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val metrics = wm.currentWindowMetrics
                val bounds = metrics.bounds
                val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
                )
                val rect = Rect(
                    bounds.left + insets.left,
                    bounds.top + insets.top,
                    bounds.right - insets.right,
                    bounds.bottom - insets.bottom,
                )
                if (rect.width() > 0 && rect.height() > 0) return rect
            }
        } catch (_: Throwable) {
        }
        val dm = context.resources.displayMetrics
        val top = dp(32)
        return Rect(0, top, dm.widthPixels, (dm.heightPixels - dp(48)).coerceAtLeast(top + dp(64)))
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    private fun baseFlags(): Int {
        return WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
    }
}

private class OverlayOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val controller = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    fun create() {
        controller.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
    }

    fun resume() {
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        if (registry.currentState == Lifecycle.State.DESTROYED) return
        registry.currentState = Lifecycle.State.DESTROYED
        store.clear()
    }
}
