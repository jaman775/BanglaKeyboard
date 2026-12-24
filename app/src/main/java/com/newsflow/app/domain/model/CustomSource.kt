package com.newsflow.app.domain.model


enum class SourceError { NAME_REQUIRED, INVALID_URL, UNREACHABLE, NO_FEED, DUPLICATE, BLOCKED, ROBOTS, JS_ONLY }
data class SourceForm(val id: String? = null, val name: String = "", val website: String = "", val feed: String = "",
    val saving: Boolean = false, val error: SourceError? = null, val lang: String = "")
sealed interface SaveResult {
    data class Saved(val id: String) : SaveResult
    data class Failed(val error: SourceError) : SaveResult
}
