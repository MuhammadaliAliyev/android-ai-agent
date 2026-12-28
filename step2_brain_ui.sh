#!/bin/bash
set -e

echo "🧠 PhoneAgent 2-bosqich (SI miya, Agent sikli va 4 ta UI ekran) o'rnatilmoqda..."

mkdir -p app/src/main/java/com/phoneagent/app/data
mkdir -p app/src/main/java/com/phoneagent/app/di
mkdir -p app/src/main/java/com/phoneagent/app/llm
mkdir -p app/src/main/java/com/phoneagent/app/agent
mkdir -p app/src/main/java/com/phoneagent/app/voice
mkdir -p app/src/main/java/com/phoneagent/app/ui/screens

# 1. app/build.gradle.kts yangilash (OkHttp, MediaPipe GenAI, Material Icons)
cat << 'EOF' > app/build.gradle.kts
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

android {
    namespace = "com.phoneagent.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.phoneagent.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    // Compose BOM
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Coroutines & Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // Networking (Cloud API: Gemini & OpenAI-compatible)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Local SLM (MediaPipe LLM Inference / LiteRT-LM)
    implementation("com.google.mediapipe:tasks-genai:0.10.14")

    // Hilt DI
    implementation("com.google.dagger:hilt-android:2.52")
    ksp("com.google.dagger:hilt-android-compiler:2.52")

    // Room DB
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // EncryptedSharedPreferences
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // Unit Testing
    testImplementation("junit:junit:4.13.2")
}
EOF

# 2. Room Database & Entities (Action Logs)
cat << 'EOF' > app/src/main/java/com/phoneagent/app/data/ActionLogEntity.kt
package com.phoneagent.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "action_logs")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val userGoal: String,
    val stepNumber: Int,
    val thought: String,
    val action: String,
    val status: String
)
EOF

cat << 'EOF' > app/src/main/java/com/phoneagent/app/data/ActionLogDao.kt
package com.phoneagent.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ActionLogDao {
    @Insert
    suspend fun insert(log: ActionLogEntity)

    @Query("SELECT * FROM action_logs ORDER BY timestamp DESC LIMIT 100")
    fun observeRecentLogs(): Flow<List<ActionLogEntity>>

    @Query("DELETE FROM action_logs")
    suspend fun clearAll()
}
EOF

cat << 'EOF' > app/src/main/java/com/phoneagent/app/data/PhoneAgentDatabase.kt
package com.phoneagent.app.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [ActionLogEntity::class], version = 1, exportSchema = false)
abstract class PhoneAgentDatabase : RoomDatabase() {
    abstract fun actionLogDao(): ActionLogDao
}
EOF

# 3. SettingsRepository (EncryptedSharedPreferences)
cat << 'EOF' > app/src/main/java/com/phoneagent/app/data/SettingsRepository.kt
package com.phoneagent.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class AiMode { LOCAL, CLOUD_API, HYBRID_AUTO }
enum class CloudProviderType { GEMINI, OPENAI_COMPATIBLE }

data class AgentSettings(
    val aiMode: AiMode = AiMode.CLOUD_API,
    val cloudProvider: CloudProviderType = CloudProviderType.GEMINI,
    val apiKey: String = "",
    val baseUrl: String = "https://openrouter.ai/api/v1",
    val cloudModelName: String = "gemini-2.5-flash",
    val localModelPath: String = "",
    val language: String = "uz",
    val maxSteps: Int = 15,
    val safetyConfirmEnabled: Boolean = true
)

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "phone_agent_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        context.getSharedPreferences("phone_agent_fallback_prefs", Context.MODE_PRIVATE)
    }

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AgentSettings> = _settings

    private fun load(): AgentSettings = AgentSettings(
        aiMode = AiMode.valueOf(prefs.getString("ai_mode", AiMode.CLOUD_API.name) ?: AiMode.CLOUD_API.name),
        cloudProvider = CloudProviderType.valueOf(prefs.getString("cloud_provider", CloudProviderType.GEMINI.name) ?: CloudProviderType.GEMINI.name),
        apiKey = prefs.getString("api_key", "") ?: "",
        baseUrl = prefs.getString("base_url", "https://openrouter.ai/api/v1") ?: "https://openrouter.ai/api/v1",
        cloudModelName = prefs.getString("cloud_model", "gemini-2.5-flash") ?: "gemini-2.5-flash",
        localModelPath = prefs.getString("local_model_path", "") ?: "",
        language = prefs.getString("language", "uz") ?: "uz",
        maxSteps = prefs.getInt("max_steps", 15),
        safetyConfirmEnabled = prefs.getBoolean("safety_confirm", true)
    )

    fun update(transform: (AgentSettings) -> AgentSettings) {
        val updated = transform(_settings.value)
        prefs.edit()
            .putString("ai_mode", updated.aiMode.name)
            .putString("cloud_provider", updated.cloudProvider.name)
            .putString("api_key", updated.apiKey)
            .putString("base_url", updated.baseUrl)
            .putString("cloud_model", updated.cloudModelName)
            .putString("local_model_path", updated.localModelPath)
            .putString("language", updated.language)
            .putInt("max_steps", updated.maxSteps)
            .putBoolean("safety_confirm", updated.safetyConfirmEnabled)
            .apply()
        _settings.value = updated
    }
}
EOF

# 4. Hilt DI Module
cat << 'EOF' > app/src/main/java/com/phoneagent/app/di/AppModule.kt
package com.phoneagent.app.di

import android.content.Context
import androidx.room.Room
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.PhoneAgentDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): PhoneAgentDatabase =
        Room.databaseBuilder(context, PhoneAgentDatabase::class.java, "phone_agent.db").build()

    @Provides
    fun provideActionLogDao(db: PhoneAgentDatabase): ActionLogDao = db.actionLogDao()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
}
EOF

# 5. LLM Models, Strict Parser & Hybrid Providers
cat << 'EOF' > app/src/main/java/com/phoneagent/app/llm/AgentActionModels.kt
package com.phoneagent.app.llm

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class AgentStepDecision(
    val thought: String = "",
    val action: String = "wait",
    val params: JsonObject = JsonObject(emptyMap()),
    @SerialName("requires_confirmation") val requiresConfirmation: Boolean = false,
    @SerialName("is_done") val isDone: Boolean = false,
    val message: String? = null
) {
    fun intParam(key: String): Int? = params[key]?.jsonPrimitive?.intOrNull
    fun stringParam(key: String): String? = params[key]?.jsonPrimitive?.content
}

object StrictActionParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parse(rawOutput: String): Result<AgentStepDecision> {
        return runCatching {
            val cleaned = rawOutput
                .replace(Regex("```json\\s*", RegexOption.IGNORE_CASE), "")
                .replace("```", "")
                .trim()
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            require(start >= 0 && end > start) { "No JSON object found in LLM output" }
            val jsonSlice = cleaned.substring(start, end + 1)
            json.decodeFromString<AgentStepDecision>(jsonSlice)
        }
    }
}
EOF

cat << 'EOF' > app/src/main/java/com/phoneagent/app/llm/LlmProvider.kt
package com.phoneagent.app.llm

interface LlmProvider {
    val name: String
    suspend fun generateNextAction(systemPrompt: String, userPrompt: String): Result<String>
}
EOF

cat << 'EOF' > app/src/main/java/com/phoneagent/app/llm/CloudApiProvider.kt
package com.phoneagent.app.llm

import com.phoneagent.app.data.CloudProviderType
import com.phoneagent.app.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CloudApiProvider @Inject constructor(
    private val client: OkHttpClient,
    private val settingsRepo: SettingsRepository
) : LlmProvider {

    override val name: String = "Cloud API"
    private val mediaType = "application/json; charset=utf-8".toMediaType()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun generateNextAction(systemPrompt: String, userPrompt: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cfg = settingsRepo.settings.value
                require(cfg.apiKey.isNotBlank()) { "API key is empty. Please set it in Settings." }

                when (cfg.cloudProvider) {
                    CloudProviderType.GEMINI -> callGemini(cfg.apiKey, cfg.cloudModelName, systemPrompt, userPrompt)
                    CloudProviderType.OPENAI_COMPATIBLE -> callOpenAi(cfg.baseUrl, cfg.apiKey, cfg.cloudModelName, systemPrompt, userPrompt)
                }
            }
        }

    private fun callGemini(apiKey: String, model: String, systemPrompt: String, userPrompt: String): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val bodyJson = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    add(buildJsonObject { put("text", JsonPrimitive(systemPrompt)) })
                })
            })
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", JsonPrimitive(userPrompt)) })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", JsonPrimitive(0.1))
                put("responseMimeType", JsonPrimitive("application/json"))
            })
        }.toString()

        val req = Request.Builder().url(url).post(bodyJson.toRequestBody(mediaType)).build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Gemini API error ${resp.code}:$raw")
            val root = json.parseToJsonElement(raw).jsonObject
            return root["candidates"]!!.jsonArray[0].jsonObject["content"]!!
                .jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        }
    }

    private fun callOpenAi(baseUrl: String, apiKey: String, model: String, systemPrompt: String, userPrompt: String): String {
        val cleanBase = baseUrl.trimEnd('/')
        val url = "$cleanBase/chat/completions"
        val bodyJson = buildJsonObject {
            put("model", JsonPrimitive(model))
            put("temperature", JsonPrimitive(0.1))
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", JsonPrimitive("system"))
                    put("content", JsonPrimitive(systemPrompt))
                })
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("content", JsonPrimitive(userPrompt))
                })
            })
        }.toString()

        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(bodyJson.toRequestBody(mediaType))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("API error ${resp.code}:$raw")
            val root = json.parseToJsonElement(raw).jsonObject
            return root["choices"]!!.jsonArray[0].jsonObject["message"]!!
                .jsonObject["content"]!!.jsonPrimitive.content
        }
    }
}
EOF

cat << 'EOF' > app/src/main/java/com/phoneagent/app/llm/LocalSlmProvider.kt
package com.phoneagent.