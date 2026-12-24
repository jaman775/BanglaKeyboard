package com.newsflow.app.feature.search

import androidx.lifecycle.*
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.newsflow.app.NewsFlowApp
import com.newsflow.app.di.AppContainer
import com.newsflow.app.domain.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

private const val PAGE = 30

data class SearchResult(val articles: List<Article> = emptyList(), val loading: Boolean = true, val error: Boolean = false, val more: Boolean = false)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(private val c: AppContainer) : ViewModel() {
    val query = MutableStateFlow("")
    val filters = MutableStateFlow(SearchFilters())
    private val limit = MutableStateFlow(PAGE)
    private val attempt = MutableStateFlow(0)
    private var started = false

    val result = combine(query.debounce { if (it.isEmpty()) 0L else 300L }.distinctUntilChanged(), filters, limit, attempt) { q, f, l, _ -> Triple(q, f, l) }
        .flatMapLatest { (q, f, l) ->
            flow { emitAll(c.search.search(q, f, l + 1)) }
                .map { SearchResult(it.take(l), loading = false, more = it.size > l) }
                .catch { emit(SearchResult(loading = false, error = true)) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchResult())

    fun start(initial: String) { if (!started) { started = true; query.value = initial } }
    fun type(q: String) { query.value = q; limit.value = PAGE }
    fun filter(f: SearchFilters) { filters.value = f; limit.value = PAGE }
    fun loadMore() { limit.value += PAGE }
    fun retry() { attempt.value++ }
    fun clearRecent() { viewModelScope.launch { c.preferences.put("recent", "") } }

    companion object {
        val Factory = viewModelFactory { initializer { SearchViewModel((this[APPLICATION_KEY] as NewsFlowApp).container) } }
    }
}
