package com.phoneagent.app.safety

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class PendingConfirmation(
    val actionDescription: String,
    val deferred: CompletableDeferred<Boolean>
)

@Singleton
class SafetyGuardrail @Inject constructor() {

    private val sensitiveKeywords = listOf(
        "pay", "transfer", "send money", "purchase", "buy", "delete", "remove", "erase",
        "o'chirish", "to'lash", "o'tkazma", "sotib olish", "yuborish", "confirm"
    )

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation

    fun isSensitiveAction(thought: String, targetText: String?, explicitFlag: Boolean): Boolean {
        if (explicitFlag) return true
        val combined = "$thought ${targetText.orEmpty()}".lowercase()
        return sensitiveKeywords.any { combined.contains(it) }
    }

    suspend fun requestUserApproval(description: String): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        _pendingConfirmation.value = PendingConfirmation(description, deferred)
        return try {
            deferred.await()
        } finally {
            _pendingConfirmation.value = null
        }
    }

    fun resolve(approved: Boolean) {
        _pendingConfirmation.value?.deferred?.complete(approved)
    }
}
