package com.phoneagent.app.data

import java.util.Locale

data class TokenBudgetStatus(
    val usedTokens: Long,
    val limitTokens: Long,
    val ratio: Float,
    val isWarning: Boolean,
    val isExceeded: Boolean
)

data class PersonaPreset(
    val id: String,
    val labelUz: String,
    val labelEn: String,
    val instruction: String
) {
    fun label(isUz: Boolean): String = if (isUz) labelUz else labelEn
}

/**
 * Pure v5.5 helpers for:
 * 1. Estimating approximate API spend (USD) for global and per-chat token usage.
 * 2. Evaluating soft token budget limits so users never hit surprise bills.
 * 3. Per-chat Role / Persona presets.
 */
object UsageCostEstimator {

    data class ModelPricingPerMillion(val inputUsd: Double, val outputUsd: Double)

    fun pricingForModel(modelName: String, aiMode: AiMode = AiMode.CLOUD_API): ModelPricingPerMillion {
        if (aiMode == AiMode.LOCAL) return ModelPricingPerMillion(0.0, 0.0)
        val m = modelName.trim().lowercase()
        return when {
            m.contains("gemini") && m.contains("pro") -> ModelPricingPerMillion(1.25, 5.00)
            m.contains("gemini") && m.contains("lite") -> ModelPricingPerMillion(0.075, 0.30)
            m.contains("gemini") -> ModelPricingPerMillion(0.15, 0.60)
            m.contains("gpt-4o-mini") || m.contains("gpt-4.1-mini") || m.contains("gpt-4.1-nano") ->
                ModelPricingPerMillion(0.15, 0.60)
            m.contains("gpt-4") || m.contains("o1") || m.contains("o3") ->
                ModelPricingPerMillion(2.50, 10.00)
            m.contains("claude") && m.contains("haiku") -> ModelPricingPerMillion(0.80, 4.00)
            m.contains("claude") -> ModelPricingPerMillion(3.00, 15.00)
            m.contains("deepseek") || m.contains("llama") || m.contains("qwen") || m.contains("mixtral") || m.contains("gemma") ->
                ModelPricingPerMillion(0.10, 0.25)
            else -> ModelPricingPerMillion(0.20, 0.80)
        }
    }

    fun estimateUsd(
        stats: ApiUsageStats,
        modelName: String,
        aiMode: AiMode = AiMode.CLOUD_API
    ): Double {
        if (stats.totalTokens <= 0L || aiMode == AiMode.LOCAL) return 0.0
        val p = pricingForModel(modelName, aiMode)
        val inCost = (stats.promptTokens / 1_000_000.0) * p.inputUsd
        val outCost = (stats.completionTokens / 1_000_000.0) * p.outputUsd
        return (inCost + outCost).coerceAtLeast(0.0)
    }

    fun formatUsd(usd: Double): String {
        val safe = usd.coerceAtLeast(0.0)
        return when {
            safe == 0.0 -> "$0.00"
            safe < 0.0001 -> "<$0.0001"
            safe < 0.01 -> String.format(Locale.US, "$%.4f", safe)
            else -> String.format(Locale.US, "$%.2f", safe)
        }
    }

    fun evaluateBudget(usedTokens: Long, limitTokens: Long): TokenBudgetStatus? {
        if (limitTokens <= 0L) return null
        val ratio = (usedTokens.toDouble() / limitTokens.toDouble()).toFloat().coerceAtLeast(0f)
        return TokenBudgetStatus(
            usedTokens = usedTokens.coerceAtLeast(0L),
            limitTokens = limitTokens,
            ratio = ratio.coerceIn(0f, 1f),
            isWarning = ratio >= 0.80f && ratio < 1.0f,
            isExceeded = usedTokens >= limitTokens
        )
    }

    val BUDGET_PRESETS_TOKENS: List<Long> = listOf(
        0L,
        100_000L,
        500_000L,
        1_000_000L,
        5_000_000L
    )

    val PERSONA_PRESETS: List<PersonaPreset> = listOf(
        PersonaPreset(
            id = "none",
            labelUz = "⚖️ Oddiy (Rolsiz)",
            labelEn = "⚖️ Default",
            instruction = ""
        ),
        PersonaPreset(
            id = "english_tutor",
            labelUz = "🇬🇧 Ingliz tili ustozi",
            labelEn = "🇬🇧 English Tutor",
            instruction = "Act as a patient, encouraging English tutor. Gently correct grammar mistakes and give natural examples."
        ),
        PersonaPreset(
            id = "senior_dev",
            labelUz = "💻 Senior Dasturchi",
            labelEn = "💻 Senior Developer",
            instruction = "Act as a pragmatic senior software engineer. Provide clean, idiomatic code, concrete trade-offs, and edge-case checks."
        ),
        PersonaPreset(
            id = "editor",
            labelUz = "✍️ Tarjimon / Muharrir",
            labelEn = "✍️ Translator & Editor",
            instruction = "Act as a professional translator and editor. Deliver natural, fluent, error-free wording suited to the audience."
        ),
        PersonaPreset(
            id = "business",
            labelUz = "📊 Biznes tahlilchi",
            labelEn = "📊 Business Analyst",
            instruction = "Act as a sharp business strategist. Focus on clear metrics, structured action plans, and practical ROI."
        )
    )

    fun buildPersonaContextBlock(customPersona: String): String {
        val clean = customPersona.trim().take(320)
        if (clean.isEmpty()) return ""
        return "\nChat-Specific Role / Persona: $clean"
    }
}
