package com.finpop.app.data.news

import com.finpop.app.BuildConfig
import com.finpop.app.core.network.SupabaseProvider
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** API-34 주제 필터. 서버(finpop-news)의 category 값과 같다. */
enum class NewsCategory(val label: String) {
    ALL("전체"), FINANCE("금융"), STOCK("주식"), EXCHANGE("환율"), LIFE_ECONOMY("생활경제"),
}

@Serializable
data class NewsArticle(
    val articleId: String,
    val title: String,
    val description: String,
    val sourceName: String? = null,
    val originalUrl: String,
    val publishedAt: String? = null,
    val thumbnailUrl: String? = null,
)

@Serializable
data class NewsPage(
    val items: List<NewsArticle>,
    val page: Int,
    val size: Int,
    val hasNext: Boolean,
    val fetchedAt: String? = null,
    val isSample: Boolean = false,
)

@Serializable
data class MarketIndicator(
    val symbol: String,
    val value: Double? = null,
    val unit: String? = null,
    val baseDate: String? = null,
    val change: Double? = null,
    val changeRate: Double? = null,
    val source: String? = null,
    val status: String = "UNAVAILABLE",
    val fetchedAt: String? = null,
) {
    val available: Boolean get() = status == "AVAILABLE" && value != null
}

@Serializable
data class MarketIndicators(
    val items: List<MarketIndicator>,
    val isSample: Boolean = false,
)

class NewsApiException(val code: String, message: String) : IllegalStateException(message)

/** 화면(ViewModel)이 의존하는 계약. 테스트·Preview에서는 가짜 구현으로 바꿔 끼운다. */
interface NewsDataSource {
    suspend fun news(category: NewsCategory, query: String, page: Int, size: Int = PAGE_SIZE): NewsPage
    suspend fun marketIndicators(): MarketIndicators

    companion object { const val PAGE_SIZE = 5 }
}

/**
 * Supabase Edge Function `finpop-news` 호출.
 * NAVER·공공데이터 키는 서버에만 있고, 앱은 로그인 토큰으로 자체 API만 부른다.
 */
object NewsRepository : NewsDataSource {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun news(category: NewsCategory, query: String, page: Int, size: Int): NewsPage {
        val params = buildList {
            add("category=${category.name}")
            if (query.isNotBlank()) add("q=" + URLEncoder.encode(query.trim(), "UTF-8"))
            add("sort=date")
            add("page=$page")
            add("size=$size")
        }.joinToString("&")
        return json.decodeFromJsonElement<NewsPage>(get("/v1/news?$params"))
    }

    override suspend fun marketIndicators(): MarketIndicators =
        json.decodeFromJsonElement<MarketIndicators>(get("/v1/market-indicators"))

    private suspend fun accessToken(refresh: Boolean): String {
        val auth = SupabaseProvider.client.auth
        auth.awaitInitialization()
        if (refresh) auth.refreshCurrentSession()
        return auth.currentSessionOrNull()?.accessToken
            ?: throw NewsApiException("AUTH_REQUIRED", "다시 로그인해 주세요.")
    }

    /** 성공 시 data 객체를 돌려준다. 실패 시 서버 error.message 로 NewsApiException. */
    private suspend fun get(path: String): JsonObject {
        val base = BuildConfig.SUPABASE_URL.trimEnd('/')
        if (!base.startsWith("https://")) throw NewsApiException("CONFIG_REQUIRED", "프로젝트 연결 설정을 확인해 주세요.")
        val url = "$base/functions/v1/finpop-news$path"

        var (status, body) = request(url, accessToken(refresh = false))
        if (status == 401) {
            val retried = request(url, accessToken(refresh = true))
            status = retried.first; body = retried.second
        }
        val envelope = try { json.parseToJsonElement(body).jsonObject }
        catch (_: Exception) { throw NewsApiException("INVALID_SERVER_RESPONSE", "뉴스를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.") }
        if (status !in 200..299) {
            val error = envelope["error"] as? JsonObject
            throw NewsApiException(
                error?.get("code")?.jsonPrimitive?.contentOrNull ?: "HTTP_$status",
                error?.get("message")?.jsonPrimitive?.contentOrNull ?: "뉴스를 불러오지 못했어요. 인터넷 연결을 확인해 주세요.",
            )
        }
        return envelope["data"] as? JsonObject
            ?: throw NewsApiException("INVALID_SERVER_RESPONSE", "뉴스를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.")
    }

    private suspend fun request(url: String, token: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("apikey", BuildConfig.SUPABASE_KEY)
            connection.setRequestProperty("Authorization", "Bearer $token")
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            status to (stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } finally {
            connection.disconnect()
        }
    }
}
