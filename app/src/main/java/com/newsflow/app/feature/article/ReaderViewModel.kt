package com.newsflow.app.feature.article

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.newsflow.app.NewsFlowApp
import com.newsflow.app.data.remote.ArticleReader
import com.newsflow.app.domain.model.ReaderState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReaderViewModel(private val reader: ArticleReader) : ViewModel() {
    private val _state = MutableStateFlow<ReaderState?>(null)
    val state = _state.asStateFlow()

    fun load(url: String) {
        if (_state.value != null) return
        _state.value = ReaderState.Loading
        viewModelScope.launch { _state.value = withContext(Dispatchers.IO) { reader.read(url) } }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { ReaderViewModel((this[APPLICATION_KEY] as NewsFlowApp).container.reader) }
        }
    }
}
