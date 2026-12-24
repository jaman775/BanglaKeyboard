package com.newsflow.app.domain.model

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

enum class Category(val label: Int) {
    ALL(R.string.all), BANGLADESH(R.string.bangladesh), WORLD(R.string.world), POLITICS(R.string.politics),
    BUSINESS(R.string.business), TECH(R.string.tech), SPORTS(R.string.sports), SCIENCE(R.string.science),
    HEALTH(R.string.health), ENTERTAINMENT(R.string.entertainment), ENVIRONMENT(R.string.environment),
    EDUCATION(R.string.education), UNCATEGORIZED(R.string.uncategorized);
    companion object { val filterable get() = entries - ALL - UNCATEGORIZED }
}
data class Publisher(val id: String, val name: String, val lang: String, val enabled: Boolean = true,
    val custom: Boolean = false, val websiteUrl: String = "", val feedUrl: String = "",
    val logoUrl: String = "",
    /** The name as saved; [name] may carry an added language label. */
    val baseName: String = name)
data class Article(val id: String, val title: String, val publisher: Publisher, val category: Category, val lang: String, val date: String,
    val description: String = "", val url: String? = null, val imageUrl: String? = null)
