package com.newsflow.app.feature.search

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.newsflow.app.R
import com.newsflow.app.core.design.CategoryChip
import com.newsflow.app.domain.model.*
import java.time.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipGroup(title: Int, options: List<T>, selected: (T) -> Boolean, label: @Composable (T) -> String, click: (T) -> Unit) {
    Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { CategoryChip(label(it), selected(it)) { click(it) } }
    }
}
private fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v

@Composable
fun CategoryFilterChips(f: SearchFilters, set: (SearchFilters) -> Unit) =
    ChipGroup(R.string.categories, Category.filterable, { it in f.categories }, { stringResource(it.label) }) { set(f.copy(categories = f.categories.toggle(it))) }

@Composable
fun LanguageFilter(f: SearchFilters, set: (SearchFilters) -> Unit) =
    ChipGroup(R.string.language, listOf("", "bn", "en"), { it == f.language },
        { when (it) { "bn" -> "বাংলা"; "en" -> "English"; else -> stringResource(R.string.all) } }) { set(f.copy(language = it)) }

@Composable
fun PublisherFilter(publishers: List<Publisher>, f: SearchFilters, set: (SearchFilters) -> Unit) =
    ChipGroup(R.string.publisher, publishers, { it.id in f.publishers }, { it.name }) { set(f.copy(publishers = f.publishers.toggle(it.id))) }

@Composable
fun SortSelector(f: SearchFilters, set: (SearchFilters) -> Unit) =
    ChipGroup(R.string.sort, SortOrder.entries, { it == f.sort }, {
        stringResource(when (it) { SortOrder.NEWEST -> R.string.newest; SortOrder.OLDEST -> R.string.oldest; SortOrder.PUBLISHER -> R.string.publisher_name })
    }) { set(f.copy(sort = it)) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRangeFilter(f: SearchFilters, set: (SearchFilters) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    ChipGroup(R.string.date, DatePreset.entries, { it == f.date }, {
        stringResource(when (it) {
            DatePreset.ANY -> R.string.any_time; DatePreset.TODAY -> R.string.today; DatePreset.WEEK -> R.string.last_7
            DatePreset.MONTH -> R.string.last_30; DatePreset.CUSTOM -> R.string.custom
        })
    }) { if (it == DatePreset.CUSTOM) picking = true else set(f.copy(date = it)) }
    if (f.date == DatePreset.CUSTOM) Text("${f.from} – ${f.to}")
    if (picking) {
        val state = rememberDateRangePickerState()
        // The picker reports UTC midnight, so read the calendar date in UTC.
        fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton({
                    val start = day(state.selectedStartDateMillis!!)
                    set(f.copy(date = DatePreset.CUSTOM, from = start, to = state.selectedEndDateMillis?.let(::day) ?: start))
                    picking = false
                }, enabled = state.selectedStartDateMillis != null) { Text(stringResource(R.string.apply)) }
            },
        ) { DateRangePicker(state, Modifier.height(480.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterBottomSheet(f: SearchFilters, publishers: List<Publisher>, set: (SearchFilters) -> Unit, dismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = dismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SortSelector(f, set)
            DateRangeFilter(f, set)
            LanguageFilter(f, set)
            CategoryFilterChips(f, set)
            PublisherFilter(publishers, f, set)
            TextButton({ set(SearchFilters()) }) { Text(stringResource(R.string.clear_filters)) }
        }
    }
}
