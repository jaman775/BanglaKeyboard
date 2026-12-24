package com.newsflow.app.feature.home

import com.newsflow.app.feature.settings.formatTime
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
import androidx.compose.ui.tooling.preview.Preview
import com.newsflow.app.data.repository.SampleNewsRepository

@Composable
fun HomeScreen(s: NewsUiState, onLanguage: (String?) -> Unit, onCategory: (Category) -> Unit, open: (String) -> Unit, save: (String) -> Unit, refresh: () -> Unit, more: () -> Unit = {}) = ScreenList {
    item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(null, "bn", "en")) { v ->
                val label = when (v) { "bn" -> "বাংলা"; "en" -> "English"; else -> stringResource(R.string.all) }
                CategoryChip(label, s.language == v) { onLanguage(v) }
            }
        }
    }
    item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(Category.ALL) + Category.filterable) { CategoryChip(stringResource(it.label), s.category == it) { onCategory(it) } }
        }
    }
    item {
        if (s.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
        else TextButton(refresh) { Text(stringResource(R.string.refresh_all)) }
        if (s.failed.isNotEmpty()) Text(stringResource(R.string.load_error), color = MaterialTheme.colorScheme.error)
    }
    item {
        if (!s.online) Text(stringResource(R.string.offline), color = MaterialTheme.colorScheme.error)
        s.runs.firstOrNull { it.failed < it.total }?.let {
            Text(stringResource(R.string.last_updated, formatTime(it.startedAt)), style = MaterialTheme.typography.bodySmall)
        }
    }
    val list = s.filtered
    if (list.isEmpty()) item { Text(stringResource(R.string.empty_message)) }
    else {
        item { SectionTitle(R.string.top_stories) }
        newsItems(list.take(2), s.saved, open, save)
        if (list.size > 2) {
            item { SectionTitle(R.string.latest) }
            newsItems(list.drop(2), s.saved, open, save)
        }
    }
    if (s.articles.size >= s.limit) item { TextButton(more) { Text(stringResource(R.string.load_more)) } }
}

@Preview(showBackground = true)
@Composable
private fun HomePreview() = AppTheme(false) {
    HomeScreen(NewsUiState(SampleNewsRepository.articles), {}, {}, {}, {}, {})
}
