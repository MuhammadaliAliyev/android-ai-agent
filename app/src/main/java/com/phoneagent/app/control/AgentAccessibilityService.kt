package com.phoneagent.app.control

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class AgentAccessibilityService : AccessibilityService() {

    private val parser = UiTreeParser()
    private var lastNodeMap: Map<Int, AccessibilityNodeInfo> = emptyMap()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.packageName?.toString()?.let { pkg ->
            if (pkg.isNotBlank()) {
                _currentPackage.value = pkg
            }
        }
    }

    override fun onInterrupt() {
        _isConnected.value = false
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        _isConnected.value = false
    }

    fun observeScreenJson(): String {
        val root = rootInActiveWindow
        root?.packageName?.toString()?.takeIf { it.isNotBlank() }?.let { _currentPackage.value = it }
        val (json, map) = parser.parse(root)
        lastNodeMap = map
        return json
    }

    fun tapNode(nodeId: Int): Boolean {
        val node = lastNodeMap[nodeId] ?: return false
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            current = current.parent
        }
        if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val rect = Rect()
        node.getBoundsInScreen(rect)
        return tapCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
    }

    fun longPressNode(nodeId: Int): Boolean {
        val node = lastNodeMap[nodeId] ?: return false
        if (node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) return true
        val rect = Rect()
        node.getBoundsInScreen(rect)
        return longPressCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
    }

    fun inputText(nodeId: Int, text: String): Boolean {
        val node = lastNodeMap[nodeId] ?: return false
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun tapCoordinates(x: Float, y: Float): Boolean {
        if (x < 0f || y < 0f) return false
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 60)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun longPressCoordinates(x: Float, y: Float): Boolean {
        if (x < 0f || y < 0f) return false
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 600)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun scroll(direction: String): Boolean {
        val metrics = resources.displayMetrics
        val cx = metrics.widthPixels / 2f
        val cy = metrics.heightPixels / 2f
        val path = Path()
        when (direction.uppercase()) {
            "DOWN" -> { path.moveTo(cx, cy * 1.45f); path.lineTo(cx, cy * 0.45f) }
            "UP" -> { path.moveTo(cx, cy * 0.45f); path.lineTo(cx, cy * 1.45f) }
            "LEFT" -> { path.moveTo(cx * 1.6f, cy); path.lineTo(cx * 0.4f, cy) }
            "RIGHT" -> { path.moveTo(cx * 0.4f, cy); path.lineTo(cx * 1.6f, cy) }
            else -> return false
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 320)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun executeGlobalAction(actionName: String): Boolean {
        val code = when (actionName.uppercase()) {
            "BACK" -> GLOBAL_ACTION_BACK
            "HOME" -> GLOBAL_ACTION_HOME
            "RECENTS" -> GLOBAL_ACTION_RECENTS
            "NOTIFICATIONS" -> GLOBAL_ACTION_NOTIFICATIONS
            "QUICK_SETTINGS" -> GLOBAL_ACTION_QUICK_SETTINGS
            else -> return false
        }
        return performGlobalAction(code)
    }

    suspend fun waitMs(ms: Long) {
        delay(ms.coerceIn(100L, 10_000L))
    }

    companion object {
        @Volatile
        var instance: AgentAccessibilityService? = null
            internal set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected

        private val _currentPackage = MutableStateFlow("")
        val currentPackage: StateFlow<String> = _currentPackage
    }
}
