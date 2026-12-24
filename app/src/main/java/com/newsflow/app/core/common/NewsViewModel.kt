package com.newsflow.app.core.common

import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.newsflow.app.data.local.NotificationEntity
import com.newsflow.app.R
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.newsflow.app.core.design.*
import com.newsflow.app.core.common.*
import com.newsflow.app.domain.model.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.launch
import com.newsflow.app.NewsFlowApp
import com.newsflow.app.di.AppContainer
import kotlinx.coroutines.flow.*

data class NewsUiState(
    val articles: List<Article> = emptyList(),
    val publishers: List<Publisher> = emptyList(),
    val language: String? = null,
    val category: Category = Category.ALL,
    val query: String = "",
    val recent: List<String> = emptyList(),
    val saved: Set<String> = emptySet(),
    val followed: Set<String> = emptySet(),
    val history: List<String> = emptyList(),
    val notifications: Boolean = false,
    val refreshing: Boolean = false,
    val sync: SyncSettings = SyncSettings(),
    val runs: List<SyncRun> = emptyList(),
    val online: Boolean = true,
    val feedback: Int? = null,
    val notify: NotificationSettings = NotificationSettings.from(emptyMap()),
    val alerts: List<NotificationEntity> = emptyList(),
    val loaded: Boolean = false,
    val limit: Int = 40,
    val editor: SourceForm? = null,
    val textSize: Int = 18,
    val failed: Set<String> = emptySet(),
    val statuses: Map<String, SourceStatus> = emptyMap(),
    val collections: Map<String, Set<String>> = emptyMap(),
) {
    val filtered: List<Article> by lazy {
        articles.filter {
        it.publisher.enabled &&
        (language == null || it.lang == language) && (category == Category.ALL || it.category == category)
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class NewsViewModel(private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(NewsUiState())
    val state = _state.asStateFlow()
    private val pageSize = MutableStateFlow(40)

    init {
        write {
            c.feeds.ensureSources()
            val wifiOnly = SyncSettings.from(c.preferences.values.first()).wifiOnly
            if (!wifiOnly || !c.network.isMetered) load(null, false)
        }
        observe(c.sync.syncing) { copy(refreshing = it) }
        observe(c.sync.runs) { copy(runs = it) }
        observe(c.network.online) { copy(online = it) }
        val filters = c.preferences.values.map { p ->
            val category = Category.entries.firstOrNull { it.name == p["category"] && it != Category.ALL }
            p["language"].orEmpty() to category?.name.orEmpty()
        }.distinctUntilChanged()
        observe(combine(pageSize, filters) { size, f -> size to f }.flatMapLatest { (size, f) -> c.articles.latest(size, f.first, f.second) }) {
            copy(articles = it, loaded = true)
        }
        observe(c.sync.statuses) { list -> copy(statuses = list.associateBy { it.sourceId }) }
        observe(c.notifications.observe()) { copy(alerts = it) }
        observe(c.sources.sources) { copy(publishers = it.filter { p -> p.custom }) }
        observe(c.bookmarks.ids) { copy(saved = it) }
        observe(c.following.ids) { copy(followed = it) }
        observe(c.history.ids) { copy(history = it) }
        observe(c.preferences.values) { p ->
            copy(
                language = p["language"]?.ifEmpty { null },
                category = Category.entries.firstOrNull { it.name == p["category"] } ?: Category.ALL,
                collections = Collections.read(p),
                recent = p["recent"].orEmpty().split("\n").filter { it.isNotEmpty() },
                notifications = p["notifications"].toBoolean(),
                sync = SyncSettings.from(p),
                textSize = p["reader.size"]?.toIntOrNull() ?: 18,
                notify = NotificationSettings.from(p),
            )
        }
    }

    private fun <T> observe(flow: Flow<T>, reduce: NewsUiState.(T) -> NewsUiState) {
        viewModelScope.launch { flow.collect { value -> _state.update { it.reduce(value) } } }
    }
    private fun write(block: suspend () -> Unit) { viewModelScope.launch { block() } }

    private suspend fun load(id: String?, manual: Boolean) {
        if (id == null && _state.value.refreshing) return
        try {
            val failed = c.feeds.refresh(id, manual)
            _state.update {
                it.copy(
                    failed = if (id == null) failed else it.failed - id + failed,
                    feedback = if (!manual) it.feedback else if (failed.isEmpty()) R.string.sync_ok else R.string.load_error,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(feedback = R.string.sync_failed) }
        }
    }
    fun pref(key: String, value: String) = write { c.preferences.put(key, value) }
    fun clearAlerts() = write { c.notifications.clear() }
    fun openedAlert(id: String) = write {
        c.notifications.markRead(id)
        if (c.notifications.articleExists(id)) c.history.record(id)
    }
    fun editSource(p: Publisher?) = _state.update {
        it.copy(editor = if (p == null) SourceForm() else SourceForm(p.id, p.baseName, p.websiteUrl.ifEmpty { p.feedUrl }, p.feedUrl, lang = p.lang))
    }
    fun changeSource(form: SourceForm) = _state.update { it.copy(editor = form.copy(error = null)) }
    fun closeSource() = _state.update { it.copy(editor = null) }
    fun deleteSource(id: String) = write { c.customSources.delete(id) }
    fun saveSource() {
        val form = _state.value.editor ?: return
        if (form.saving) return
        _state.update { it.copy(editor = form.copy(saving = true, error = null)) }
        write {
            val result = try {
                c.customSources.save(form.id, form.name, form.website, form.feed, form.lang)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SaveResult.Failed(SourceError.UNREACHABLE)
            }
            when (result) {
                is SaveResult.Failed -> _state.update { it.copy(editor = it.editor?.copy(saving = false, error = result.error)) }
                is SaveResult.Saved -> {
                    closeSource()
                    if (form.id == null) c.following.toggle(result.id)
                    val failed = c.feeds.refresh(result.id, true)
                    _state.update { it.copy(failed = it.failed - result.id + failed,
                        feedback = if (failed.isEmpty()) R.string.sync_ok else R.string.load_error) }
                }
            }
        }
    }
    fun correct(id: String, title: String, image: String?) = write { c.correctArticle(id, title, image) }
    val counts = c.search.counts()
    fun article(id: String) = c.search.article(id)
    fun sourceArticles(id: String, limit: Int) = c.search.search("", SearchFilters(publishers = setOf(id)), limit)
    fun saveCollection(name: String, ids: Set<String>) = pref(Collections.key(name), Collections.encode(ids))
    fun deleteCollection(name: String) = pref(Collections.key(name), "")
    // An empty publisher filter means "all", so an empty collection must not reach the search.
    fun collectionArticles(ids: Set<String>, limit: Int): Flow<List<Article>> =
        if (ids.isEmpty()) flowOf(emptyList()) else c.search.search("", SearchFilters(publishers = ids), limit)
    fun loadMore() {
        pageSize.value += 40
        _state.update { it.copy(limit = pageSize.value) }
    }
    fun feedbackShown() = _state.update { it.copy(feedback = null) }
    fun autoSync(on: Boolean) = write { c.preferences.put("autoSync", on.toString()) }
    fun wifiOnly(on: Boolean) = write { c.preferences.put("wifiOnly", on.toString()) }
    fun interval(minutes: Long) = write { c.preferences.put("interval", minutes.toString()) }
    fun refresh(id: String? = null) = write { load(id, true) }
    fun enable(id: String, on: Boolean) = write { c.feeds.setEnabled(id, on) }
    fun query(v: String) = _state.update { it.copy(query = v) }
    fun language(v: String?) = write { c.preferences.put("language", v.orEmpty()) }
    fun category(v: Category) = write { c.preferences.put("category", v.name) }
    fun notifications(v: Boolean) = write { c.preferences.put("notifications", v.toString()) }
    fun remember() {
        val q = state.value.query.trim()
        if (q.isNotEmpty()) write {
            c.preferences.put("recent", (listOf(q) + (state.value.recent - q)).take(5).joinToString("\n"))
        }
    }
    fun toggleSaved(id: String) = write { c.bookmarks.toggle(id) }
    fun toggleFollow(id: String) = write { c.following.toggle(id) }
    fun opened(id: String) = write { c.history.record(id) }

    companion object {
        val Factory = viewModelFactory {
            initializer { NewsViewModel((this[APPLICATION_KEY] as NewsFlowApp).container) }
        }
    }
}
