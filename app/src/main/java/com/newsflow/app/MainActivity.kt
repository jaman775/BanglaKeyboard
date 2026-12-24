package com.newsflow.app

import com.newsflow.app.core.common.articleIdFrom
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.newsflow.app.core.design.AppTheme
import com.newsflow.app.core.navigation.NewsFlowNavigation
import com.newsflow.app.domain.model.ThemeMode
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private var openArticle by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openArticle = articleIdFrom(intent.data?.toString())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) openArticle = articleIdFrom(intent.data?.toString())
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = (application as NewsFlowApp).container.settings
        setContent {
            val saved by settings.themeMode.collectAsStateWithLifecycle(initialValue = null)
            val mode = saved ?: return@setContent
            val dark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(style, style)
            }
            AppTheme(dark) {
                NewsFlowNavigation(mode, { lifecycleScope.launch { settings.setThemeMode(it) } },
                    openArticle) { openArticle = null }
            }
        }
    }
}
