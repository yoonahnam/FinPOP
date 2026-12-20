package com.finpop.app.feature.news

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.finpop.app.data.news.MarketIndicator
import com.finpop.app.data.news.NewsApiException
import com.finpop.app.data.news.NewsArticle
import com.finpop.app.data.news.NewsCategory
import com.finpop.app.data.news.NewsDataSource
import com.finpop.app.data.news.NewsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NewsUiState(
    val category: NewsCategory = NewsCategory.ALL,
    /** 검색창에 입력 중인 글자 */
    val queryInput: String = "",
    /** 실제로 검색에 적용된 검색어 */
    val appliedQuery: String = "",
    val articles: List<NewsArticle> = emptyList(),
    val page: Int = 0,
    val hasNext: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val newsError: String? = null,
    val loadMoreError: String? = null,
    val isSampleNews: Boolean = false,
    val fetchedAt: String? = null,
    val indicators: List<MarketIndicator> = emptyList(),
    val marketLoading: Boolean = false,
    val marketError: String? = null,
    val isSampleMarket: Boolean = false,
)

class NewsViewModel(private val source: NewsDataSource = NewsRepository) : ViewModel() {
    private val _state = MutableStateFlow(NewsUiState())
    val state: StateFlow<NewsUiState> = _state.asStateFlow()

    private var newsJob: Job? = null
    private var marketJob: Job? = null

    init {
        loadFirstPage()
        loadMarket()
    }

    fun selectCategory(category: NewsCategory) {
        if (category == _state.value.category) return
        _state.update { it.copy(category = category) }
        loadFirstPage()
    }

    fun onQueryChange(text: String) {
        _state.update { it.copy(queryInput = text.take(100)) }
    }

    fun search() {
        val q = _state.value.queryInput.trim()
        _state.update { it.copy(queryInput = q, appliedQuery = q) }
        loadFirstPage()
    }

    fun clearSearch() {
        val hadQuery = _state.value.appliedQuery.isNotEmpty()
        _state.update { it.copy(queryInput = "", appliedQuery = "") }
        if (hadQuery) loadFirstPage()
    }

    fun refresh() {
        loadFirstPage()
        loadMarket()
    }

    fun retryNews() = loadFirstPage()
    fun retryMarket() = loadMarket()

    /** 주제·검색어가 바뀌면 이전 요청을 취소하고 1페이지부터 다시 불러온다. */
    private fun loadFirstPage() {
        newsJob?.cancel()
        _state.update { it.copy(loading = true, loadingMore = false, newsError = null, loadMoreError = null) }
        val s = _state.value
        newsJob = viewModelScope.launch {
            try {
                val page = source.news(s.category, s.appliedQuery, page = 1)
                _state.update {
                    it.copy(
                        articles = page.items, page = page.page, hasNext = page.hasNext,
                        isSampleNews = page.isSample, fetchedAt = page.fetchedAt, loading = false,
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(articles = emptyList(), hasNext = false, loading = false, newsError = e.userMessage("뉴스를 불러오지 못했어요.")) }
            }
        }
    }

    /** "더 보기": 다음 페이지를 이어 붙인다. 같은 기사가 겹치면 한 번만 보여준다. */
    fun loadMore() {
        val s = _state.value
        if (s.loading || s.loadingMore || !s.hasNext) return
        _state.update { it.copy(loadingMore = true, loadMoreError = null) }
        newsJob = viewModelScope.launch {
            try {
                val next = source.news(s.category, s.appliedQuery, page = s.page + 1)
                _state.update {
                    it.copy(
                        articles = (it.articles + next.items).distinctBy { a -> a.articleId },
                        page = next.page, hasNext = next.hasNext, loadingMore = false,
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(loadingMore = false, loadMoreError = e.userMessage("기사를 더 불러오지 못했어요.")) }
            }
        }
    }

    private fun loadMarket() {
        marketJob?.cancel()
        _state.update { it.copy(marketLoading = true, marketError = null) }
        marketJob = viewModelScope.launch {
            try {
                val result = source.marketIndicators()
                _state.update { it.copy(indicators = result.items, isSampleMarket = result.isSample, marketLoading = false) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(marketLoading = false, marketError = e.userMessage("시장 지표를 불러오지 못했어요.")) }
            }
        }
    }

    private fun Exception.userMessage(fallback: String) =
        (this as? NewsApiException)?.message?.takeIf { it.isNotBlank() } ?: fallback

    companion object {
        val Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = NewsViewModel() as T
        }
    }
}
