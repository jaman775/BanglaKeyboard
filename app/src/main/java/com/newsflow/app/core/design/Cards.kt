package com.newsflow.app.core.design

import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.newsflow.app.core.utils.shareArticle
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.Alignment

@Composable
fun NewsCard(a: Article, saved: Boolean, onOpen: () -> Unit, onSave: () -> Unit) {
    val context = LocalContext.current
    Card(onOpen, Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        NewsImage(a.imageUrl, a.title, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(a.category.label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(a.publisher.name, style = MaterialTheme.typography.labelLarge)
            Text(a.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (a.description.isNotBlank()) Text(a.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(a.date, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(onSave) {
                    Icon(if (saved) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        stringResource(if (saved) R.string.remove_saved else R.string.save))
                }
                IconButton({ context.shareArticle(a) }) { Icon(Icons.Filled.Share, stringResource(R.string.share)) }
            }
        }
    }
}

@Composable
fun PublisherCard(p: Publisher, followed: Boolean, onFollow: () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (p.logoUrl.isNotEmpty()) AsyncImage(p.logoUrl, null, Modifier.padding(end = 12.dp).size(32.dp))
            Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            FilterChip(followed, onFollow, { Text(stringResource(if (followed) R.string.following else R.string.follow)) })
        }
    }
}

@Composable
fun SectionTitle(id: Int) = Text(stringResource(id), style = MaterialTheme.typography.titleLarge)

@Composable
fun ScreenList(content: LazyListScope.() -> Unit) = LazyColumn(
    Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
)

fun LazyListScope.newsItems(list: List<Article>, saved: Set<String>, open: (String) -> Unit, save: (String) -> Unit) =
    items(list, key = { it.id }) { NewsCard(it, it.id in saved, { open(it.id) }, { save(it.id) }) }
