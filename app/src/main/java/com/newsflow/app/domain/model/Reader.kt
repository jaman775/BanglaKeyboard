package com.newsflow.app.domain.model


enum class ReaderProblem { PAYWALL, BLOCKED, ROBOTS, OFFLINE, NO_TEXT }
sealed interface ReaderState {
    data object Loading : ReaderState
    data class Ready(val paragraphs: List<String>, val author: String,
        val headline: String = "", val image: String? = null) : ReaderState
    data class Unavailable(val problem: ReaderProblem) : ReaderState
}
