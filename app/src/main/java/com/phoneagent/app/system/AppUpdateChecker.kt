package com.phoneagent.app.system

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

data class UpdateCheckResult(
    val currentVersion: String,
    val latestVersion: String,
    val isUpdateAvailable: Boolean,
    val releaseNotes: String,
    val downloadUrl: String
)

/**
 * Checks GitHub Releases for newer PhoneAgent AI versions (v4.2).
 */
@Singleton
class AppUpdateChecker @Inject constructor(
    private val client: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkLatestRelease(
        currentVersion: String,
        repoOwner: String = DEFAULT_REPO_OWNER,
        repoName: String = DEFAULT_REPO_NAME
    ): Result<UpdateCheckResult> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.github.com/repos/$repoOwner/$repoName/releases/latest"
            val req = Request.Builder()
                .url(url)
                .addHeader("Accept", "application/vnd.github+json")
                .addHeader("User-Agent", "PhoneAgent-AI/$currentVersion")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.code == 404) {
                    return@runCatching UpdateCheckResult(
                        currentVersion = currentVersion,
                        latestVersion = currentVersion,
                        isUpdateAvailable = false,
                        releaseNotes = "",
                        downloadUrl = "https://github.com/$repoOwner/$repoName/releases"
                    )
                }
                if (!resp.isSuccessful) {
                    error("GitHub Releases (${resp.code}): ${raw.take(180)}")
                }
                parseReleaseJson(raw, currentVersion, json)
            }
        }
    }

    companion object {
        const val DEFAULT_REPO_OWNER = "MuhammadaliAliyev"
        const val DEFAULT_REPO_NAME = "android-ai-agent"

        fun parseReleaseJson(
            rawJson: String,
            currentVersion: String,
            jsonParser: Json = Json { ignoreUnknownKeys = true }
        ): UpdateCheckResult {
            val root = jsonParser.parseToJsonElement(rawJson).jsonObject
            val tag = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val latestClean = tag.removePrefix("v").removePrefix("V").ifBlank { currentVersion }
            val htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val body = root["body"]?.jsonPrimitive?.contentOrNull.orEmpty().take(500)

            val apkAssetUrl = root["assets"]?.jsonArray
                ?.firstNotNullOfOrNull { assetEl ->
                    val obj = assetEl.jsonObject
                    val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                    val dl = obj["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (name.endsWith(".apk") && dl.isNotBlank()) dl else null
                }

            return UpdateCheckResult(
                currentVersion = currentVersion,
                latestVersion = latestClean,
                isUpdateAvailable = compareSemanticVersions(latestClean, currentVersion) > 0,
                releaseNotes = body,
                downloadUrl = apkAssetUrl ?: htmlUrl
            )
        }

        /**
         * Returns > 0 if [a] is newer than [b], 0 if equal, < 0 if [a] is older.
         */
        fun compareSemanticVersions(a: String, b: String): Int {
            val partsA = a.removePrefix("v").removePrefix("V")
                .substringBefore("-")
                .split(".")
                .map { it.toIntOrNull() ?: 0 }
            val partsB = b.removePrefix("v").removePrefix("V")
                .substringBefore("-")
                .split(".")
                .map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(partsA.size, partsB.size)
            for (i in 0 until maxLen) {
                val va = partsA.getOrElse(i) { 0 }
                val vb = partsB.getOrElse(i) { 0 }
                if (va != vb) return va.compareTo(vb)
            }
            return 0
        }
    }
}
