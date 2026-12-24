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
import com.newsflow.app.feature.settings.formatTime
import com.newsflow.app.core.common.NewsUiState
import com.newsflow.app.core.design.*
import com.newsflow.app.domain.model.*
import androidx.compose.foundation.clickable

@Composable
fun SourceHeader(p: Publisher, count: Int, modifier: Modifier = Modifier, status: SourceStatus? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (p.logoUrl.isNotEmpty()) AsyncImage(p.logoUrl, null, Modifier.padding(end = 12.dp).size(40.dp))
        Column {
            Text(p.name, style = MaterialTheme.typography.titleMedium)
            val language = languageName(p.lang).ifEmpty { stringResource(R.string.unknown_language) }
            Text(language + " · " + stringResource(R.string.article_count, count), style = MaterialTheme.typography.bodySmall)
            Text(p.websiteUrl.removePrefix("https://").trimEnd('/'), style = MaterialTheme.typography.bodySmall)
            val updated = status?.lastSuccess
            Text(if (updated == null) stringResource(R.string.never_updated) else stringResource(R.string.last_updated, formatTime(updated)),
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun SourceActions(p: Publisher, refreshing: Boolean, enable: (String, Boolean) -> Unit, refresh: (String) -> Unit,
    edit: (Publisher) -> Unit, delete: (String) -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(p.enabled, { enable(p.id, it) })
        TextButton({ refresh(p.id) }, enabled = !refreshing) { Text(stringResource(R.string.refresh)) }
        TextButton({ edit(p) }) { Text(stringResource(R.string.edit_website)) }
        TextButton({ confirm = true }) { Text(stringResource(R.string.delete)) }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        text = { Text(stringResource(R.string.delete_warning, p.name)) },
        confirmButton = { TextButton({ confirm = false; delete(p.id) }) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun FollowingScreen(s: NewsUiState, counts: Map<String, Int>, add: () -> Unit, open: (String) -> Unit,
    enable: (String, Boolean) -> Unit, refresh: (String) -> Unit, edit: (Publisher) -> Unit, delete: (String) -> Unit,
    openCollections: () -> Unit = {}, refreshAll: () -> Unit = {}) {
    var query by remember { mutableStateOf("") }
    ScreenList {
        item { PrimaryButton(stringResource(R.string.add_website), add, Modifier.fillMaxWidth()) }
        item { TextButton(openCollections) { Text(stringResource(R.string.collections)) } }
        item {
            if (s.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
            else TextButton(refreshAll) { Text(stringResource(R.string.refresh_all)) }
        }
        item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.search)) })
        }
        val list = s.publishers.filter { it.name.contains(query, true) || it.websiteUrl.contains(query, true) }
        if (list.isEmpty()) item { Text(stringResource(R.string.empty_message)) }
        items(list, key = { it.id }) { p ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    SourceHeader(p, counts[p.id] ?: 0, Modifier.clickable { open(p.id) }, s.statuses[p.id])
                    SourceActions(p, s.refreshing, enable, refresh, edit, delete)
                    if (p.id in s.failed || s.statuses[p.id]?.failed == true) Text(stringResource(R.string.load_error), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
