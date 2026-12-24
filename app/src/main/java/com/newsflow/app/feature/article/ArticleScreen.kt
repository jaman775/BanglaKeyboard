package com.newsflow.app.feature.article

import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.newsflow.app.R
import com.newsflow.app.core.design.NewsImage
import com.newsflow.app.core.utils.shareArticle
import com.newsflow.app.domain.model.*

@Composable
fun TextSizeControls(size: Int, change: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.text_size))
        OutlinedButton({ change(size - 2) }, enabled = size > 14) { Text("A−") }
        OutlinedButton({ change(size + 2) }, enabled = size < 28) { Text("A+") }
    }
}

@Composable
fun ArticleScreen(a: Article, saved: Boolean, reader: ReaderState? = null, textSize: Int = 18,
    onSize: (Int) -> Unit = {}, save: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val page = reader as? ReaderState.Ready
    val headline = page?.headline?.ifBlank { null } ?: a.title
    val articleText = page?.paragraphs?.joinToString("\n\n") ?: a.description
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        NewsImage(page?.image ?: a.imageUrl, headline, Modifier.fillMaxWidth().aspectRatio(4f / 3f))
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(a.category.label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            SelectionContainer { Text(headline, style = MaterialTheme.typography.headlineMedium) }
            Text(a.publisher.name, style = MaterialTheme.typography.titleMedium)
            Text(a.date, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ context.shareArticle(a) }) { Text(stringResource(R.string.share)) }
                OutlinedButton(save) { Text(stringResource(if (saved) R.string.remove_saved else R.string.save)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ clipboard.setText(AnnotatedString(headline)) }) { Text(stringResource(R.string.copy_headline)) }
                OutlinedButton({ clipboard.setText(AnnotatedString(articleText)) }, enabled = articleText.isNotBlank()) {
                    Text(stringResource(R.string.copy_text))
                }
            }
            TextSizeControls(textSize, onSize)
            val body = MaterialTheme.typography.bodyLarge.copy(fontSize = textSize.sp, lineHeight = (textSize * 1.6f).sp)
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (reader is ReaderState.Ready) {
                        if (reader.author.isNotBlank()) Text(reader.author, style = MaterialTheme.typography.labelLarge)
                        reader.paragraphs.forEach { Text(it, style = body) }
                    } else if (a.description.isNotBlank()) Text(a.description, style = body)
                }
            }
            if (reader == ReaderState.Loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (reader is ReaderState.Unavailable) Text(stringResource(when (reader.problem) {
                ReaderProblem.PAYWALL -> R.string.read_paywall
                ReaderProblem.BLOCKED -> R.string.read_blocked
                ReaderProblem.ROBOTS -> R.string.read_robots
                ReaderProblem.OFFLINE -> R.string.read_offline
                ReaderProblem.NO_TEXT -> R.string.read_no_text
            }), color = MaterialTheme.colorScheme.error)
            Button({
                try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(a.url.orEmpty()))) }
                catch (_: ActivityNotFoundException) { }
            }, Modifier.fillMaxWidth(), enabled = a.url != null) { Text(stringResource(R.string.open_original)) }
        }
    }
}
