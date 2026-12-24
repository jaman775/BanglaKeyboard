package com.newsflow.app.core.navigation

import com.newsflow.app.feature.following.PublisherScreen
import com.newsflow.app.feature.following.CollectionsScreen
import com.newsflow.app.domain.model.ReaderState
import com.newsflow.app.feature.article.ReaderViewModel
import com.newsflow.app.feature.article.TextSizeControls
import com.newsflow.app.feature.following.SourceEditorDialog
import com.newsflow.app.core.design.EmptyState
import com.newsflow.app.core.design.LoadingIndicator
import com.newsflow.app.feature.settings.NotificationScreen
import com.newsflow.app.feature.settings.rememberNotificationToggle
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import com.newsflow.app.feature.settings.SyncScreen
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import com.newsflow.app.R
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.newsflow.app.core.common.NewsViewModel
import com.newsflow.app.feature.home.HomeScreen
import com.newsflow.app.feature.discover.DiscoverScreen
import com.newsflow.app.feature.following.FollowingScreen
import com.newsflow.app.feature.bookmarks.SavedScreen
import com.newsflow.app.feature.history.ProfileScreen
import com.newsflow.app.feature.article.ArticleScreen
import com.newsflow.app.feature.search.SearchScreen
import com.newsflow.app.domain.model.ThemeMode
import com.newsflow.app.feature.settings.SettingsScreen

enum class Route(val path: String, @StringRes val title: Int, val icon: ImageVector? = null) {
    Home("home", R.string.home, Icons.Filled.Home),
    Discover("discover", R.string.discover, Icons.Filled.Star),
    Following("following", R.string.following, Icons.Filled.Add),
    Saved("saved", R.string.saved, Icons.Filled.Favorite),
    Profile("history", R.string.history),
    Article("article/{id}", R.string.article),
    Search("search", R.string.search),
    Settings("settings", R.string.settings, Icons.Filled.Settings),
    Sync("sync", R.string.sync_title),
    Alerts("alerts", R.string.notifications),
    Source("source/{id}", R.string.publisher),
    Collections("collections", R.string.collections),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsFlowNavigation(themeMode: ThemeMode, onThemeChange: (ThemeMode) -> Unit,
    openArticle: String? = null, onArticleOpened: () -> Unit = {}) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = Route.entries.firstOrNull { it.path == entry?.destination?.route } ?: Route.Home
    val isTab = current.icon != null

    val vm: NewsViewModel = viewModel(factory = NewsViewModel.Factory)
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val message = s.feedback?.let { stringResource(it) }
    LaunchedEffect(message) {
        if (message != null) { snackbar.showSnackbar(message); vm.feedbackShown() }
    }

    val toggleAlerts = rememberNotificationToggle(vm::notifications)

    s.editor?.let { SourceEditorDialog(it, vm::changeSource, vm::saveSource, vm::closeSource) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (current == Route.Home) R.string.app_name else current.title)) },
                navigationIcon = {
                    if (!isTab) IconButton({ nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    if (isTab) {
                        IconButton({ nav.navigate(Route.Search.path) { launchSingleTop = true } }) {
                            Icon(Icons.Filled.Search, stringResource(R.string.search))
                        }
                    }
                },
            )
        },
        bottomBar = { if (isTab) BottomBar(current) { route ->
            nav.navigate(route.path) {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        } },
    ) { padding ->
        fun go(path: String) = nav.navigate(path) { launchSingleTop = true }
        val open: (String) -> Unit = { vm.opened(it); go("article/$it") }
        val search: (String) -> Unit = { vm.query(it); go(Route.Search.path) }
        NavHost(
            nav, Route.Home.path, Modifier.padding(padding),
            enterTransition = { fadeIn(tween(250)) }, exitTransition = { fadeOut(tween(200)) },
        ) {
            composable(Route.Home.path) {
                PullToRefreshBox(s.refreshing, { vm.refresh() }) {
                    HomeScreen(s, vm::language, vm::category, open, vm::toggleSaved, { vm.refresh() }, vm::loadMore)
                }
            }
            composable(Route.Alerts.path) {
                NotificationScreen(s, toggleAlerts, vm::pref, { vm.openedAlert(it); go("article/$it") }, vm::clearAlerts)
            }
            composable(Route.Sync.path) { SyncScreen(s, vm::autoSync, vm::wifiOnly, vm::interval) { vm.refresh() } }
            composable(Route.Discover.path) {
                DiscoverScreen(s, search, { vm.category(it); vm.language(null); nav.popBackStack(Route.Home.path, false) }, vm::toggleFollow) { vm.editSource(null) }
            }
            composable(Route.Following.path) { val counts by vm.counts.collectAsStateWithLifecycle(emptyMap())
                FollowingScreen(s, counts, { vm.editSource(null) }, { go("source/$it") }, vm::enable, vm::refresh,
                    vm::editSource, vm::deleteSource, { go(Route.Collections.path) }) { vm.refresh() }
            }
            composable(Route.Source.path) { back ->
                val counts by vm.counts.collectAsStateWithLifecycle(emptyMap())
                val id = back.arguments?.getString("id").orEmpty()
                PullToRefreshBox(s.refreshing, { vm.refresh(id) }) {
                    PublisherScreen(id, s, counts[id] ?: 0, vm, open) {
                        nav.popBackStack()
                        go("source/$it")
                    }
                }
            }
            composable(Route.Collections.path) { CollectionsScreen(s, vm, open) }
            composable(Route.Saved.path) { SavedScreen(s, open, vm::toggleSaved) }
            composable(Route.Profile.path) { ProfileScreen(s, open, vm::toggleSaved) }
            composable(Route.Search.path) { SearchScreen(s, { vm.query(it); vm.remember() }, open, vm::toggleSaved) }
            composable(Route.Settings.path) { SettingsScreen(themeMode, onThemeChange, s.notifications, toggleAlerts, { go(Route.Sync.path) }, { go(Route.Alerts.path) }) {
                TextSizeControls(s.textSize) { vm.pref("reader.size", it.toString()) }
                TextButton({ go(Route.Profile.path) }) { Text(stringResource(R.string.history)) }
            } }
            composable(Route.Article.path) { back ->
                val id = back.arguments?.getString("id").orEmpty()
                val stored by remember(id) { vm.article(id) }.collectAsStateWithLifecycle(null)
                (s.articles.find { it.id == id } ?: stored)?.let {
                    val rvm: ReaderViewModel = viewModel(factory = ReaderViewModel.Factory)
                    val reader by rvm.state.collectAsStateWithLifecycle()
                    LaunchedEffect(it.url) { it.url?.let(rvm::load) }
                    LaunchedEffect(reader) {
                        val page = reader as? ReaderState.Ready
                        if (page != null && page.headline.isNotEmpty()) vm.correct(it.id, page.headline, page.image)
                    }
                    ArticleScreen(it, it.id in s.saved, reader, s.textSize, { size -> vm.pref("reader.size", "$size") }) {
                        vm.toggleSaved(it.id)
                    }
                } ?: if (s.loaded) EmptyState(stringResource(R.string.article), stringResource(R.string.unavailable)) else LoadingIndicator()
            }
        }
        LaunchedEffect(openArticle) {
            openArticle?.let { vm.openedAlert(it); go("article/$it"); onArticleOpened() }
        }
    }
}

@Composable
private fun BottomBar(current: Route, onSelect: (Route) -> Unit) {
    NavigationBar {
        Route.entries.forEach { route ->
            route.icon?.let { icon ->
                NavigationBarItem(
                    selected = current == route,
                    onClick = { onSelect(route) },
                    icon = { Icon(icon, null) },
                    label = { Text(stringResource(route.title), maxLines = 1) },
                )
            }
        }
    }
}
