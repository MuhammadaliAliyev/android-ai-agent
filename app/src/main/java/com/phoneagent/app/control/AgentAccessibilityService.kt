package com.phoneagent.app.control

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class AgentAccessibilityService : AccessibilityService() {

    private val parser = UiTreeParser()
    private var lastNodeMap: Map<Int, AccessibilityNodeInfo> = emptyMap()
    private var lastCompactNodes: List<CompactUiNode> = emptyList()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.packageName?.toString()?.let { pkg ->
            if (pkg.isNotBlank() && pkg != packageName) {
                _currentPackage.value = pkg
            } else if (pkg == packageName && rootInActiveWindow?.packageName?.toString() == packageName) {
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

    fun observeScreenJson(redactSensitiveData: Boolean = true): String {
        val candidateRoots = collectObservableWindowRoots()
        val roots = if (candidateRoots.isNotEmpty()) {
            candidateRoots
        } else {
            listOfNotNull(rootInActiveWindow)
        }

        val activePkg = roots.firstOrNull()?.packageName?.toString()
            ?: rootInActiveWindow?.packageName?.toString()
        if (!activePkg.isNullOrBlank()) {
            _currentPackage.value = activePkg
        }

        val snapshot = parser.parseSnapshot(roots, redactSensitiveData)
        lastNodeMap = snapshot.nodeMap
        lastCompactNodes = snapshot.nodes
        return snapshot.json
    }

    fun getLastCompactNodes(): List<CompactUiNode> = lastCompactNodes

    fun getScreenSize(): Pair<Int, Int> {
        val dm = resources.displayMetrics
        return dm.widthPixels to dm.heightPixels
    }

    /**
     * Captures a native screenshot on Android 11+ (API 30+) without requiring MediaProjection
     * permission dialogs, blacks out any password boxes, and overlays Set-of-Mark `[id]` badges.
     */
    suspend fun captureAnnotatedVisionFrame(
        redactPasswords: Boolean = true
    ): AnnotatedVisionFrame? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val rawBitmap = captureRawScreenshotBitmap() ?: return null
        return withContext(Dispatchers.Default) {
            try {
                SetOfMarkAnnotator.annotateToJpegBase64(
                    source = rawBitmap,
                    nodes = lastCompactNodes,
                    redactPasswords = redactPasswords
                )
            } finally {
                runCatching { rawBitmap.recycle() }
            }
        }
    }

    private suspend fun captureRawScreenshotBitmap(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        onBeforeScreenshotCapture?.invoke()
        // Brief pause so floating overlay can fade to invisible before capture
        if (onBeforeScreenshotCapture != null) {
            delay(45)
        }
        return try {
            withTimeoutOrNull(2500L) {
                suspendCancellableCoroutine { cont ->
                    runCatching {
                        takeScreenshot(
                            Display.DEFAULT_DISPLAY,
                            mainExecutor,
                            object : TakeScreenshotCallback {
                                override fun onSuccess(screenshot: ScreenshotResult) {
                                    val swBitmap = try {
                                        screenshot.hardwareBuffer.use { hwBuffer ->
                                            val hwBitmap = Bitmap.wrapHardwareBuffer(
                                                hwBuffer,
                                                screenshot.colorSpace
                                            )
                                            val copy = hwBitmap?.copy(Bitmap.Config.ARGB_8888, true)
                                            hwBitmap?.recycle()
                                            copy
                                        }
                                    } catch (_: Throwable) {
                                        null
                                    }
                                    if (cont.isActive) cont.resume(swBitmap)
                                }

                                override fun onFailure(errorCode: Int) {
                                    if (cont.isActive) cont.resume(null)
                                }
                            }
                        )
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        } finally {
            onAfterScreenshotCapture?.invoke()
        }
    }

    private fun collectObservableWindowRoots(): List<AccessibilityNodeInfo> {
        val allWindows = runCatching { windows }.getOrNull().orEmpty()
        if (allWindows.isEmpty()) return emptyList()

        val roots = mutableListOf<AccessibilityNodeInfo>()
        for (win in allWindows) {
            val type = win.type
            if (type != AccessibilityWindowInfo.TYPE_APPLICATION &&
                type != AccessibilityWindowInfo.TYPE_SYSTEM
            ) {
                continue
            }
            val root = runCatching { win.root }.getOrNull() ?: continue
            val rootPkg = root.packageName?.toString().orEmpty()
            if (rootPkg == packageName && !win.isActive) continue
            if (rootPkg == "com.android.systemui" && !win.isActive) continue
            roots.add(root)
        }
        return roots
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
        if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            return true
        }
        return if (setClipboard(text)) {
            node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        } else {
            false
        }
    }

    fun clearText(nodeId: Int): Boolean {
        val node = lastNodeMap[nodeId] ?: return false
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "")
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun pasteText(nodeId: Int, text: String? = null): Boolean {
        val node = lastNodeMap[nodeId] ?: return false
        if (!text.isNullOrEmpty()) {
            setClipboard(text)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        return node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
    }

    fun setClipboard(text: String): Boolean = runCatching {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("PhoneAgent", text))
        true
    }.getOrDefault(false)

    fun pressEnter(nodeId: Int? = null): Boolean {
        val target = nodeId?.let { lastNodeMap[it] }
            ?: runCatching { rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
            ?: return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) {
                return true
            }
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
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

    fun swipeCoordinates(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long = 320L
    ): Boolean {
        if (x1 < 0f || y1 < 0f || x2 < 0f || y2 < 0f) return false
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val safeDuration = durationMs.coerceIn(100L, 2000L)
        val stroke = GestureDescription.StrokeDescription(path, 0, safeDuration)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun scroll(direction: String): Boolean {
        val metrics = resources.displayMetrics
        val cx = metrics.widthPixels / 2f
        val cy = metrics.heightPixels / 2f
        return when (direction.uppercase()) {
            "DOWN" -> swipeCoordinates(cx, cy * 1.45f, cx, cy * 0.45f, 320L)
            "UP" -> swipeCoordinates(cx, cy * 0.45f, cx, cy * 1.45f, 320L)
            "LEFT" -> swipeCoordinates(cx * 1.6f, cy, cx * 0.4f, cy, 320L)
            "RIGHT" -> swipeCoordinates(cx * 0.4f, cy, cx * 1.6f, cy, 320L)
            else -> false
        }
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

        var onBeforeScreenshotCapture: (() -> Unit)? = null
        var onAfterScreenshotCapture: (() -> Unit)? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected

        private val _currentPackage = MutableStateFlow("")
        val currentPackage: StateFlow<String> = _currentPackage
    }
}
