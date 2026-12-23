package com.newsflow.app.feature.history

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
fun ProfileScreen(s: NewsUiState, open: (String) -> Unit, save: (String) -> Unit, settings: () -> Unit) = ScreenList {
    item { Text(stringResource(R.string.guest), style = MaterialTheme.typography.headlineMedium) }
    item { OutlinedButton(settings, Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings)) } }
    item { SectionTitle(R.string.history) }
    val list = s.history.mapNotNull { id -> s.articles.find { it.id == id } }
    if (list.isEmpty()) item { Text(stringResource(R.string.empty_message)) }
    else newsItems(list, s.saved, open, save)
}
