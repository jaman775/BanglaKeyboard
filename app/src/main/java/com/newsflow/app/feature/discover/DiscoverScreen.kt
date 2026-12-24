package com.newsflow.app.feature.discover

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

@Composable
fun DiscoverScreen(s: NewsUiState, search: (String) -> Unit, category: (Category) -> Unit, follow: (String) -> Unit, addSite: () -> Unit) = ScreenList {
    item { PrimaryButton(stringResource(R.string.add_website), addSite, Modifier.fillMaxWidth()) }
    item { OutlinedButton({ search("") }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.search)) } }
    item { SectionTitle(R.string.categories) }
    item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Category.filterable) { CategoryChip(stringResource(it.label), false) { category(it) } }
        }
    }
    item { SectionTitle(R.string.topics) }
    item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("Climate", "Election")) { CategoryChip(it, false) { search(it) } }
        }
    }
    item { SectionTitle(R.string.publishers) }
    items(s.publishers, key = { it.id }) { PublisherCard(it, it.id in s.followed) { follow(it.id) } }
}
