package com.phoneagent.app.system

import android.net.Uri
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.safety.SensitiveDataRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class WebPageSummary(
    val url: String,
    val title: String,
    val content: String
)

/**
 * Live Web Tools (v4.4):
 * - Safe public webpage reader (`fetchWebpage`) with SSRF protection & HTML text extraction.
 * - Zero-API-key instant web search (`searchWeb`) via DuckDuckGo Instant Answer + Wikipedia OpenSearch.
 * - Live currency exchange rate lookup (`fetchExchangeRate`) via open.er-api.com.
 */
object LiveWebTools {

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    var httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    // Test hook for deterministic orchestrator unit testing without network calls
    @Volatile
    internal var testFetcherOverride: ((String) -> Result<String>)? = null

    suspend fun fetchWebpage(
        rawUrl: String,
        redactSensitiveData: Boolean = true
    ): Result<WebPageSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val safeUrl = normalizeAndValidatePublicUrl(rawUrl)
                ?: error("Blocked or invalid URL: $rawUrl")

            testFetcherOverride?.let { override ->
                val text = override(safeUrl).getOrThrow()
                return@runCatching WebPageSummary(safeUrl, "", text)
            }

            val req = Request.Builder()
                .url(safeUrl)
                .addHeader("User-Agent", "PhoneAgent-AI/4.4 (Android)")
                .addHeader("Accept", "text/html, text/plain, application/json;q=0.9")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code} fetching $safeUrl")
                val body = resp.body?.source()?.let { src ->
                    src.request(MAX_DOWNLOAD_BYTES)
                    src.buffer.clone().readUtf8(minOf(src.buffer.size, MAX_DOWNLOAD_BYTES))
                }.orEmpty()
                val (title, text) = extractReadableHtml(body, redactSensitiveData)
                WebPageSummary(url = safeUrl, title = title, content = text)
            }
        }
    }

    suspend fun searchWeb(query: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            require(clean.isNotEmpty()) { "Empty search query" }

            testFetcherOverride?.let { override ->
                return@runCatching override("search:$clean").getOrThrow()
            }

            val encoded = URLEncoder.encode(clean, "UTF-8")
            val ddgUrl = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            val ddgReq = Request.Builder()
                .url(ddgUrl)
                .addHeader("User-Agent", "PhoneAgent-AI/4.4 (Android)")
                .get()
                .build()

            val ddgSummary = runCatching {
                httpClient.newCall(ddgReq).execute().use { resp ->
                    if (!resp.isSuccessful) "" else parseDuckDuckGoJson(resp.body?.string().orEmpty(), json)
                }
            }.getOrDefault("")

            if (ddgSummary.isNotBlank()) return@runCatching ddgSummary

            // Fallback: Wikipedia OpenSearch for concise factual snippets
            val wikiUrl = "https://en.wikipedia.org/w/api.php?action=opensearch&search=$encoded&limit=4&namespace=0&format=json"
            val wikiReq = Request.Builder()
                .url(wikiUrl)
                .addHeader("User-Agent", "PhoneAgent-AI/4.4 (Android)")
                .get()
                .build()
            val wikiSummary = runCatching {
                httpClient.newCall(wikiReq).execute().use { resp ->
                    if (!resp.isSuccessful) "" else parseWikipediaOpenSearchJson(resp.body?.string().orEmpty(), json)
                }
            }.getOrDefault("")

            wikiSummary.ifBlank { "No instant web summary found for '$clean'." }
        }
    }

    suspend fun fetchExchangeRate(base: String = "USD", target: String = "UZS"): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanBase = base.trim().uppercase(Locale.US).ifBlank { "USD" }
                val cleanTarget = target.trim().uppercase(Locale.US).ifBlank { "UZS" }
                require(cleanBase.matches(Regex("[A-Z]{3}")) && cleanTarget.matches(Regex("[A-Z]{3}"))) {
                    "Invalid currency code (use 3-letter ISO like USD, UZS, EUR)"
                }

                testFetcherOverride?.let { override ->
                    return@runCatching override("rate:$cleanBase:$cleanTarget").getOrThrow()
                }

                val url = "https://open.er-api.com/v6/latest/$cleanBase"
                val req = Request.Builder()
                    .url(url)
                    .addHeader("User-Agent", "PhoneAgent-AI/4.4 (Android)")
                    .get()
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("Exchange rate API (${resp.code})")
                    parseExchangeRateJson(resp.body?.string().orEmpty(), cleanBase, cleanTarget, json)
                }
            }
        }

    fun normalizeAndValidatePublicUrl(rawUrl: String): String? {
        val normalized = SystemActionHandler.normalizeSafeHttpUrl(rawUrl) ?: return null
        val host = runCatching { Uri.parse(normalized).host?.lowercase(Locale.US) }.getOrNull()
            ?: return null
        if (isPrivateOrLocalHost(host)) return null
        return normalized
    }

    fun isPrivateOrLocalHost(host: String): Boolean {
        val h = host.trim().lowercase(Locale.US).removeSurrounding("[", "]")
        if (h.isBlank() || h == "localhost" || h.endsWith(".local") || h.endsWith(".internal")) return true
        if (h == "::1" || h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd")) return true
        val ipv4 = h.split(".")
        if (ipv4.size == 4 && ipv4.all { it.toIntOrNull() in 0..255 }) {
            val a = ipv4[0].toInt()
            val b = ipv4[1].toInt()
            if (a == 127 || a == 10 || a == 0) return true
            if (a == 169 && b == 254) return true
            if (a == 192 && b == 168) return true
            if (a == 172 && b in 16..31) return true
        }
        return false
    }

    private val titleRegex = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val stripBlockRegex = Regex("<(script|style|noscript|svg)[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val tagRegex = Regex("<[^>]+>")
    private val whitespaceRegex = Regex("\\s+")

    fun extractReadableHtml(
        html: String,
        redactSensitiveData: Boolean = true,
        maxChars: Int = MAX_EXTRACTED_CHARS
    ): Pair<String, String> {
        val rawTitle = titleRegex.find(html)?.groupValues?.getOrNull(1).orEmpty()
        val title = decodeBasicEntities(rawTitle).replace(whitespaceRegex, " ").trim().take(160)
        val withoutBlocks = stripBlockRegex.replace(html, " ")
        val withoutTags = tagRegex.replace(withoutBlocks, " ")
        val cleaned = decodeBasicEntities(withoutTags)
            .replace(whitespaceRegex, " ")
            .trim()
            .take(maxChars)
        val finalText = if (redactSensitiveData) {
            SensitiveDataRedactor.redact(cleaned).orEmpty()
        } else {
            cleaned
        }
        return title to finalText
    }

    private fun decodeBasicEntities(text: String): String = text
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")

    fun parseDuckDuckGoJson(
        rawJson: String,
        jsonParser: Json = json
    ): String {
        if (rawJson.isBlank()) return ""
        val root = runCatching { jsonParser.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return ""
        val parts = mutableListOf<String>()
        val heading = root["Heading"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val abstractText = root["AbstractText"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val abstractUrl = root["AbstractURL"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val answer = root["Answer"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

        if (answer.isNotBlank()) parts.add("Instant Answer: $answer")
        if (abstractText.isNotBlank()) {
            val prefix = if (heading.isNotBlank()) "$heading: " else ""
            parts.add("$prefix$abstractText")
        }
        if (abstractUrl.isNotBlank()) parts.add("Source: $abstractUrl")

        val related = root["RelatedTopics"]?.jsonArray.orEmpty()
        var added = 0
        for (item in related) {
            if (added >= 4) break
            val obj = runCatching { item.jsonObject }.getOrNull() ?: continue
            val text = obj["Text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val url = obj["FirstURL"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (text.isNotBlank()) {
                parts.add("- $text" + if (url.isNotBlank()) " ($url)" else "")
                added++
            }
        }
        return parts.joinToString("\n").take(3500)
    }

    fun parseWikipediaOpenSearchJson(
        rawJson: String,
        jsonParser: Json = json
    ): String {
        if (rawJson.isBlank()) return ""
        val arr = runCatching { jsonParser.parseToJsonElement(rawJson).jsonArray }.getOrNull() ?: return ""
        if (arr.size < 4) return ""
        val titles = arr[1].jsonArray
        val urls = arr[3].jsonArray
        val lines = mutableListOf<String>()
        for (i in 0 until minOf(titles.size, urls.size, 4)) {
            val t = titles[i].jsonPrimitive.contentOrNull.orEmpty()
            val u = urls[i].jsonPrimitive.contentOrNull.orEmpty()
            if (t.isNotBlank()) lines.add("- $t ($u)")
        }
        return if (lines.isEmpty()) "" else "Wikipedia Results:\n" + lines.joinToString("\n")
    }

    fun parseExchangeRateJson(
        rawJson: String,
        base: String,
        target: String,
        jsonParser: Json = json
    ): String {
        val root = jsonParser.parseToJsonElement(rawJson).jsonObject
        val rates = root["rates"]?.jsonObject ?: error("No exchange rates in response")
        val rate = rates[target]?.jsonPrimitive?.doubleOrNull
            ?: error("Currency '$target' not found")
        val updated = root["time_last_update_utc"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val formatted = String.format(Locale.US, "%,.2f", rate)
        return buildString {
            append("1 $base = $formatted $target")
            if (updated.isNotBlank()) append(" (Updated: $updated)")
        }
    }

    private const val MAX_DOWNLOAD_BYTES = 262_144L // 256 KB cap
    private const val MAX_EXTRACTED_CHARS = 6_000
}
