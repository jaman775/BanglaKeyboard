package com.newsflow.app.feature.following

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.newsflow.app.R
import com.newsflow.app.core.common.NewsUiState
import com.newsflow.app.core.design.*
import com.newsflow.app.domain.model.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newsflow.app.core.common.NewsViewModel

@Composable
fun PublisherScreen(id: String, s: NewsUiState, count: Int, vm: NewsViewModel, open: (String) -> Unit, switchTo: (String) -> Unit) {
    val p = s.publishers.firstOrNull { it.id == id } ?: return
    var limit by rememberSaveable(id) { mutableStateOf(20) }
    val flow = remember(id, limit) { vm.sourceArticles(id, limit) }
    val list by flow.collectAsStateWithLifecycle(emptyList())
    ScreenList {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(s.publishers, key = { it.id }) {
                    CategoryChip(it.name + " · " + languageName(it.lang), it.id == id) { switchTo(it.id) }
                }
            }
        }
        item { SourceHeader(p, count, status = s.statuses[id]) }
        if (id in s.failed || s.statuses[id]?.failed == true) item {
            Text(stringResource(R.string.load_error), color = MaterialTheme.colorScheme.error)
        }
        item { SourceActions(p, s.refreshing, vm::enable, vm::refresh, vm::editSource, vm::deleteSource) }
        item {
            CategoryChip(stringResource(if (id in s.followed) R.string.following else R.string.follow), id in s.followed) { vm.toggleFollow(id) }
        }
        if (s.refreshing) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (list.isEmpty()) item { Text(stringResource(R.string.empty_message)) }
        newsItems(list, s.saved, open, vm::toggleSaved)
        if (list.size >= limit) item { TextButton({ limit += 20 }) { Text(stringResource(R.string.load_more)) } }
    }
}
