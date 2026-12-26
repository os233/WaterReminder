package com.example.waterreminder.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14.*
import android.opengl.EGLConfig
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.TextureView
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import com.example.waterreminder.data.Visitor
import com.example.waterreminder.image
import com.example.waterreminder.R
import com.example.waterreminder.ui.theme.LocalOptions

@Composable
internal fun TideProgress(
    visitor: Visitor?, pulse: Long, modifier: Modifier = Modifier, gallery: Boolean = false
) {
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val motion = LocalOptions.current.motion
    var visible by remember { mutableStateOf(false) }
    var turn by remember(visitor) { mutableFloatStateOf(0f) }
    var dragWidth by remember { mutableFloatStateOf(1f) }
    val rotate = if (gallery && visitor != null) {
        val drag = rememberDraggableState { delta -> turn = (turn + delta * 180f / dragWidth) % 360f }
        Modifier.draggable(drag, Orientation.Horizontal).semantics {
            contentDescription = visitor.label + "，可左右拖动旋转"
            customActions = listOf(CustomAccessibilityAction("旋转伙伴") { turn += 45f; true })
        }
    } else Modifier
    Box(modifier.then(rotate).onGloballyPositioned {
        visible = !it.boundsInWindow().isEmpty
        dragWidth = it.size.width.coerceAtLeast(1).toFloat()
    }) {
        // 首帧和不支持 EGL 的设备也能看到同一模型的静帧。
        Image(painterResource(R.drawable.lagoon), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
        if (visitor != null) {
            Image(painterResource(visitor.image), null,
                Modifier.align(if (gallery) Alignment.Center else Alignment.CenterEnd)
                    .fillMaxWidth(if (gallery) .85f else .5f).fillMaxHeight(.88f))
        }
        AndroidView(factory = { BaySurface(it) }, modifier = Modifier.matchParentSize()) {
            val playing = motion && visible && state.isAtLeast(Lifecycle.State.RESUMED) && ValueAnimator.areAnimatorsEnabled()
            it.display(visitor, gallery, turn, pulse, playing)
        }
    }
}

internal data class BayFrame(
    val width: Int = 0, val height: Int = 0, val visitor: Visitor? = null,
    val gallery: Boolean = false, val turn: Float = 0f, val pulse: Long = 0L, val playing: Boolean = false
)

/** TextureView 跟随 Compose 圆角、滚动与转场。每个表面独占一个绘制线程。 */
private class BaySurface(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private var worker: BayWorker? = null
    private var frame = BayFrame()
        set(value) {
            if (field == value) return
            field = value
            worker?.update(value)
        }

    init {
        alpha = 0f
        surfaceTextureListener = this
    }

    fun display(visitor: Visitor?, gallery: Boolean, turn: Float, pulse: Long, playing: Boolean) {
        frame = frame.copy(visitor = visitor, gallery = gallery, turn = turn, pulse = pulse, playing = playing)
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        frame = frame.copy(width = width, height = height)
        worker = BayWorker(resources, surface, frame)
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        frame = frame.copy(width = width, height = height)
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) { alpha = 1f }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        worker?.close()
        worker = null
        alpha = 0f
        return false // 在绘制线程解绑 EGL 后释放 SurfaceTexture。
    }
}

private class BayWorker(
    private val resources: android.content.res.Resources,
    private val surface: SurfaceTexture,
    initial: BayFrame
) {
    private val thread = HandlerThread("Tide").apply { start() }
    private val handler = Handler(thread.looper)
    private val display = eglGetDisplay(EGL_DEFAULT_DISPLAY)
    private var context = EGL_NO_CONTEXT
    private var window = EGL_NO_SURFACE
    private var renderer: BayRenderer? = null
    private var frame = initial
    private var lastTick = 0L
    private var elapsed = 1470L
    private var lastPulse = 0L
    private var resized = false

    private fun start() {
        check(eglInitialize(display, null, 0, null, 0))
        val attributes = intArrayOf(
            EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
            EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_DEPTH_SIZE, 16, EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        check(eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) && count[0] > 0)
        context = eglCreateContext(display, configs[0], EGL_NO_CONTEXT,
            intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE), 0)
        check(context != EGL_NO_CONTEXT)
        window = eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL_NONE), 0)
        check(eglMakeCurrent(display, window, window, context))
        renderer = BayRenderer(resources)
    }

    private val render = object : Runnable {
        override fun run() {
            val engine = renderer ?: return
            val now = SystemClock.uptimeMillis()
            if (lastTick != 0L && frame.playing) elapsed += now - lastTick
            lastTick = if (frame.playing) now else 0L
            val pulse = if (lastPulse == 0L || !frame.playing) 0f else ((now - lastPulse) / 900f).coerceAtMost(1f)
            val time = (elapsed % 1_256_637L) / 1000f
            engine.draw(frame, time, pulse)
            if (!eglSwapBuffers(display, window)) return
            if (frame.playing) {
                handler.postAtTime(this, now + 40)
            } else if (resized) {
                // 部分驱动直到交换缓冲才切到新尺寸。静帧也要补画一次，避免旧画面露出。
                engine.draw(frame, time, pulse)
                eglSwapBuffers(display, window)
            }
            resized = false
        }
    }

    init {
        handler.post {
            try {
                start()
                render.run()
            } catch (failure: IllegalStateException) {
                Log.w("Tide", "海湾渲染不可用，保留静态预览", failure)
            }
        }
    }

    fun update(next: BayFrame) {
        handler.post {
            if (next.pulse != frame.pulse && next.pulse != 0L && next.playing) lastPulse = SystemClock.uptimeMillis()
            if (frame.width != next.width || frame.height != next.height) resized = true
            frame = next
            handler.removeCallbacks(render)
            handler.post(render)
        }
    }

    fun close() {
        handler.removeCallbacksAndMessages(null)
        handler.post {
            eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)
            if (window != EGL_NO_SURFACE) eglDestroySurface(display, window)
            if (context != EGL_NO_CONTEXT) eglDestroyContext(display, context)
            eglReleaseThread()
            eglTerminate(display)
            surface.release()
            thread.quit()
        }
    }
}
