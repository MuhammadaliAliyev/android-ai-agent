package com.phoneagent.app.control

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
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
    val bounds: List<Int>
)

class UiTreeParser {
    private val json = Json { encodeDefaults = false }
    private val nodeMap = mutableMapOf<Int, AccessibilityNodeInfo>()
    private var nextId = 1

    fun parse(root: AccessibilityNodeInfo?): Pair<String, Map<Int, AccessibilityNodeInfo>> {
        nodeMap.clear()
        nextId = 1
        if (root == null) return "[]" to emptyMap()

        val nodes = mutableListOf<CompactUiNode>()
        traverse(root, nodes)
        return json.encodeToString(nodes) to nodeMap.toMap()
    }

    private fun traverse(node: AccessibilityNodeInfo, out: MutableList<CompactUiNode>) {
        if (!node.isVisibleToUser) return

        val text = node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val desc = node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val isInteractive = node.isClickable || node.isEditable || node.isCheckable || node.isLongClickable

        if (isInteractive || text != null || desc != null) {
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
                        text = text?.take(80),
                        desc = desc?.take(80),
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        bounds = listOf(rect.left, rect.top, rect.right, rect.bottom)
                    )
                )
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            traverse(child, out)
        }
    }
}
