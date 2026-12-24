package com.newsflow.app.feature.following

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newsflow.app.R
import com.newsflow.app.core.common.NewsUiState
import com.newsflow.app.core.common.NewsViewModel
import com.newsflow.app.core.design.*
import com.newsflow.app.domain.model.*

@Composable
fun CollectionsScreen(s: NewsUiState, vm: NewsViewModel, open: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    var limit by rememberSaveable(selected) { mutableStateOf(30) }
    val members = s.collections[selected]
    val active = s.publishers.filter { it.enabled && it.id in members.orEmpty() }.map { it.id }.toSet()
    val flow = remember(active, limit) { vm.collectionArticles(active, limit) }
    val list by flow.collectAsStateWithLifecycle(emptyList())
    ScreenList {
        item {
            OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.collection_name)) })
            TextButton({
                val title = name.trim()
                if (title !in s.collections) vm.saveCollection(title, emptySet())
                selected = title
                editing = true
                name = ""
            }, enabled = name.isNotBlank()) { Text(stringResource(R.string.create_collection)) }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(s.collections.keys.toList()) { CategoryChip(it, it == selected) { selected = it; editing = false } }
            }
        }
        if (members != null) {
            item {
                Row {
                    TextButton({ editing = !editing }) { Text(stringResource(R.string.choose_sources)) }
                    TextButton({ vm.deleteCollection(selected); selected = "" }) { Text(stringResource(R.string.delete)) }
                }
            }
            if (editing) items(s.publishers, key = { "source-" + it.id }) { p ->
                CategoryChip(p.name, p.id in members) {
                    vm.saveCollection(selected, if (p.id in members) members - p.id else members + p.id)
                }
            }
            if (list.isEmpty()) item { Text(stringResource(R.string.empty_message)) }
            newsItems(list, s.saved, open, vm::toggleSaved)
            if (list.size >= limit) item { TextButton({ limit += 30 }) { Text(stringResource(R.string.load_more)) } }
        }
    }
}
