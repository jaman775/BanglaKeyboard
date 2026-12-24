package com.newsflow.app.feature.search

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.newsflow.app.domain.model.SearchFilters
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.newsflow.app.R
import com.newsflow.app.core.design.*
import com.newsflow.app.core.common.*
import com.newsflow.app.domain.model.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction

@Composable
fun SearchScreen(s: NewsUiState, submit: (String) -> Unit, open: (String) -> Unit, save: (String) -> Unit) {
    val vm: SearchViewModel = viewModel(factory = SearchViewModel.Factory)
    LaunchedEffect(Unit) { vm.start(s.query) }
    val query by vm.query.collectAsStateWithLifecycle()
    val filters by vm.filters.collectAsStateWithLifecycle()
    val result by vm.result.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf(false) }

    Column {
        OutlinedTextField(
            query, vm::type, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true,
            label = { Text(stringResource(R.string.search)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit(query) }),
        )
        Row(Modifier.padding(horizontal = 8.dp)) {
            TextButton({ sheet = true }) { Text(stringResource(R.string.filters)) }
            if (filters != SearchFilters()) TextButton({ vm.filter(SearchFilters()) }) { Text(stringResource(R.string.clear_filters)) }
        }
        val showRecent = query.isBlank() && filters == SearchFilters()
        SearchResultList(result, showRecent, s, vm, { submit(query); open(it) }, save)
    }
    if (sheet) FilterBottomSheet(filters, s.publishers, vm::filter) { sheet = false }
}

@Composable
private fun SearchResultList(r: SearchResult, showRecent: Boolean, s: NewsUiState, vm: SearchViewModel, open: (String) -> Unit, save: (String) -> Unit) {
    if (r.error) ErrorState(stringResource(R.string.search_error), vm::retry)
    else ScreenList {
        if (showRecent) {
            if (s.recent.isNotEmpty()) {
                item { SectionTitle(R.string.recent) }
                items(s.recent) { TextButton({ vm.type(it) }) { Text(it) } }
                item { TextButton(vm::clearRecent) { Text(stringResource(R.string.clear_recent)) } }
            } else item { Text(stringResource(R.string.search_hint)) }
        } else if (r.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        else if (r.articles.isEmpty()) item { Text(stringResource(R.string.no_results)) }
        else {
            newsItems(r.articles, s.saved, open, save)
            if (r.more) item { TextButton(vm::loadMore) { Text(stringResource(R.string.load_more)) } }
        }
    }
}
