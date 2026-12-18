package com.finpop.app.feature.news

import com.finpop.app.data.news.NewsArticle

internal const val NEWS_BATCH = 3

internal fun visibleNews(articles: List<NewsArticle>, featured: NewsArticle?, limit: Int): List<NewsArticle> =
    (listOfNotNull(featured) + articles.filterNot { it.articleId == featured?.articleId }).take(limit)
