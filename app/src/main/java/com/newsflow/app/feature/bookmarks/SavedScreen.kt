package com.newsflow.app.feature.bookmarks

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
fun SavedScreen(s: NewsUiState, open: (String) -> Unit, save: (String) -> Unit) {
    val list = s.articles.filter { it.id in s.saved }
    if (list.isEmpty()) EmptyState(stringResource(R.string.saved), stringResource(R.string.empty_message))
    else ScreenList { newsItems(list, s.saved, open, save) }
}
