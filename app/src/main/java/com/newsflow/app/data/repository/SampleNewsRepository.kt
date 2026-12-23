package com.newsflow.app.data.repository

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
import com.newsflow.app.domain.repository.NewsRepository

/** Placeholder content for UI work only. Not real news. */
object SampleNewsRepository : NewsRepository {
    override val publishers = listOf(
        Publisher("a", "Sample Publisher A", "en"),
        Publisher("b", "নমুনা প্রকাশক", "bn"),
        Publisher("c", "Sample Publisher C", "en"),
    )
    override val articles = Category.entries.drop(1).mapIndexed { i, c ->
        val p = publishers[i % 3]
        val title = if (p.lang == "bn") "নমুনা শিরোনাম ${i + 1}: এটি আসল খবর নয়" else "Sample headline ${i + 1}: this is not real news"
        Article("s$i", title, p, c, p.lang, "Sample date")
    }
}
