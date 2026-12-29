package com.phoneagent.app.control

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.phoneagent.app.safety.SensitiveDataRedactor
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class CompactUiNode(
    val id: Int,
    val cls: String,
    val text: String? = null,
    val desc: String? = null,
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val scrollable: Boolean = false,
    val checked: Boolean = false,
    val password: Boolean = false,
    val bounds: List<Int>
)

data class ParsedUiSnapshot(
    val json: String,
    val nodes: List<CompactUiNode>,
    val nodeMap: Map<Int, AccessibilityNodeInfo>
)

class UiTreeParser {
    private val json = Json { encodeDefaults = false }
    private val nodeMap = mutableMapOf<Int, AccessibilityNodeInfo>()
    private var nextId = 1

    fun parse(
        root: AccessibilityNodeInfo?,
        redactSensitiveData: Boolean = true
    ): Pair<String, Map<Int, AccessibilityNodeInfo>> {
        if (root == null) return "[]" to emptyMap()
        val snap = parseSnapshot(listOf(root), redactSensitiveData)
        return snap.json to snap.nodeMap
    }

    fun parseRoots(
        roots: List<AccessibilityNodeInfo>,
        redactSensitiveData: Boolean = true
    ): Pair<String, Map<Int, AccessibilityNodeInfo>> {
        val snap = parseSnapshot(roots, redactSensitiveData)
        return snap.json to snap.nodeMap
    }

    fun parseSnapshot(
        roots: List<AccessibilityNodeInfo>,
        redactSensitiveData: Boolean = true
    ): ParsedUiSnapshot {
        nodeMap.clear()
        nextId = 1
        if (roots.isEmpty()) return ParsedUiSnapshot("[]", emptyList(), emptyMap())

        val nodes = mutableListOf<CompactUiNode>()
        for (root in roots) {
            traverse(root, nodes, redactSensitiveData)
        }
        return ParsedUiSnapshot(
            json = json.encodeToString(nodes),
            nodes = nodes.toList(),
            nodeMap = nodeMap.toMap()
        )
    }

    private fun traverse(
        node: AccessibilityNodeInfo,
        out: MutableList<CompactUiNode>,
        redactSensitiveData: Boolean
    ) {
        if (!node.isVisibleToUser) return
        if (out.size >= MAX_NODES) return

        val isPassword = node.isPassword
        val rawText = node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val rawDesc = node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }

        val safeText = SensitiveDataRedactor.redact(
            text = rawText,
            isPasswordField = isPassword,
            enabled = redactSensitiveData
        )
        val safeDesc = SensitiveDataRedactor.redact(
            text = rawDesc,
            isPasswordField = false,
            enabled = redactSensitiveData
        )

        val isInteractive = node.isClickable ||
            node.isEditable ||
            node.isCheckable ||
            node.isLongClickable ||
            node.isScrollable

        if (isInteractive || safeText != null || safeDesc != null) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (rect.width() > 0 && rect.height() > 0) {
                val id = nextId++
                nodeMap[id] = node
                val shortClass = node.className?.toString()?.substringAfterLast('.') ?: "View"
                out.add(
                    CompactUiNode(
                        id = id,
                        cls = shortClass,
                        text = safeText?.take(100),
                        desc = safeDesc?.take(100),
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        scrollable = node.isScrollable,
                        checked = node.isChecked,
                        password = isPassword,
                        bounds = listOf(rect.left, rect.top, rect.right, rect.bottom)
                    )
                )
            }
        }

        for (i in 0 until node.childCount) {
            if (out.size >= MAX_NODES) break
            val child = node.getChild(i) ?: continue
            traverse(child, out, redactSensitiveData)
        }
    }

    companion object {
        private const val MAX_NODES = 160
    }
}
