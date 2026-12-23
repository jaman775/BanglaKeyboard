package com.newsflow.app.feature.article

import com.newsflow.app.core.utils.shareArticle
import android.content.ActivityNotFoundException
import android.net.Uri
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
import android.content.Intent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext

@Composable
fun ArticleScreen(a: Article, saved: Boolean, save: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        NewsImage(a.imageUrl, a.title, Modifier.fillMaxWidth().aspectRatio(4f / 3f))
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(a.category.label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(a.title, style = MaterialTheme.typography.headlineMedium)
            Text(a.publisher.name, style = MaterialTheme.typography.titleMedium)
            Text(a.date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (a.description.isNotBlank()) Text(a.description, style = MaterialTheme.typography.bodyLarge)
            Button({
                try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(a.url.orEmpty()))) }
                catch (_: ActivityNotFoundException) { }
            }, Modifier.fillMaxWidth(), enabled = a.url != null) { Text(stringResource(R.string.open_original)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ context.shareArticle(a) }) { Text(stringResource(R.string.share)) }
                OutlinedButton(save) { Text(stringResource(if (saved) R.string.remove_saved else R.string.save)) }
            }
        }
    }
}
