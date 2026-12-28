package com.phoneagent.app.llm

import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HybridLlmRouter @Inject constructor(
    private val localProvider: LocalSlmProvider,
    private val cloudProvider: CloudApiProvider,
    private val settingsRepo: SettingsRepository
) {
    fun activeProvider(stepCount: Int = 1): LlmProvider {
        val settings = settingsRepo.settings.value
        return when (settings.aiMode) {
            AiMode.LOCAL -> localProvider
            AiMode.CLOUD_API -> cloudProvider
            AiMode.HYBRID_AUTO -> {
                if (stepCount <= 2 && settings.localModelPath.isNotBlank()) localProvider
                else cloudProvider
            }
        }
    }
}