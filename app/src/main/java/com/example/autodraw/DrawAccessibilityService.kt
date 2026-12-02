package com.example.autodraw

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import kotlin.math.hypot
import kotlin.math.max

/**
 * Performs the actual touch strokes on screen. One stroke per gesture on purpose:
 * several simultaneous strokes look like multi-touch (pinch/zoom) to most drawing apps.
 */
class DrawAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: DrawAccessibilityService? = null

        /** Stroke speed: higher = faster drawing but less accurate in some apps. */
        private const val PX_PER_MS = 2f
        private const val MIN_DURATION_MS = 10L
        private const val MAX_RETRIES = 2
    }

    @Volatile
    private var cancelled = false
    var isDrawing = false
        private set

    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {
        cancelled = true
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        cancelled = true
        return super.onUnbind(intent)
    }

    fun stop() {
        cancelled = true
    }

    /** [onDone] is called on the main thread with true if everything was drawn, false if stopped. */
    fun drawStrokes(segments: List<FloatArray>, onDone: (Boolean) -> Unit) {
        if (isDrawing) return
        cancelled = false
        isDrawing = true
        next(segments, 0, 0, onDone)
    }

    private fun next(segs: List<FloatArray>, index: Int, retry: Int, onDone: (Boolean) -> Unit) {
        if (cancelled) {
            isDrawing = false
            onDone(false)
            return
        }
        if (index >= segs.size) {
            isDrawing = false
            onDone(true)
            return
        }
        val s = segs[index]
        val path = Path().apply {
            moveTo(s[0], s[1])
            lineTo(s[2], s[3])
        }
        val len = hypot(s[2] - s[0], s[3] - s[1])
        val duration = max(MIN_DURATION_MS, (len / PX_PER_MS).toLong())
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, duration))
            .build()

        val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                next(segs, index + 1, 0, onDone)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (retry < MAX_RETRIES) next(segs, index, retry + 1, onDone)
                else next(segs, index + 1, 0, onDone) // skip this stroke
            }
        }, null)

        if (!accepted) {
            isDrawing = false
            onDone(false)
        }
    }
}
