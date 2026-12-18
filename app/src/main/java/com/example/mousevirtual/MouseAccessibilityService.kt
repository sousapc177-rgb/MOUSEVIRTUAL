package com.example.mousevirtual

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

class MouseAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: MouseAccessibilityService? = null
    }

    private var pressing = false
    private var dispatching = false
    private var releaseRequested = false
    private var hasPending = false
    private var lastStroke: GestureDescription.StrokeDescription? = null
    private var lastX = 0f
    private var lastY = 0f
    private var pendX = 0f
    private var pendY = 0f

    private val callback = object : GestureResultCallback() {
        override fun onCompleted(gestureDescription: GestureDescription?) {
            dispatching = false
            dispatchNext()
        }

        override fun onCancelled(gestureDescription: GestureDescription?) {
            resetHold()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    fun tap(x: Float, y: Float) {
        if (pressing) return
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 40)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 250) {
        if (pressing) return
        val path = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun back() {
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    fun pressDown(x: Float, y: Float) {
        if (pressing) return
        pressing = true
        releaseRequested = false
        hasPending = false
        lastX = x
        lastY = y
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 20, true)
        lastStroke = stroke
        dispatching = true
        if (!dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), callback, null)) {
            resetHold()
        }
    }

    fun moveTo(x: Float, y: Float) {
        if (!pressing || releaseRequested) return
        pendX = x
        pendY = y
        hasPending = true
        dispatchNext()
    }

    fun pressUp() {
        if (!pressing) return
        releaseRequested = true
        dispatchNext()
    }

    private fun dispatchNext() {
        if (dispatching) return
        val prev = lastStroke ?: return
        if (!hasPending && !releaseRequested) return

        val tx = if (hasPending) pendX else lastX
        val ty = if (hasPending) pendY else lastY
        val path = Path().apply {
            moveTo(lastX, lastY)
            if (tx != lastX || ty != lastY) lineTo(tx, ty)
        }
        val last = releaseRequested
        val stroke = prev.continueStroke(path, 0, if (last) 10L else 20L, !last)

        hasPending = false
        lastX = tx
        lastY = ty
        if (last) {
            lastStroke = null
            pressing = false
            releaseRequested = false
        } else {
            lastStroke = stroke
        }

        dispatching = true
        if (!dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), callback, null)) {
            resetHold()
        }
    }

    private fun resetHold() {
        pressing = false
        dispatching = false
        releaseRequested = false
        hasPending = false
        lastStroke = null
    }
}
