package app.opennaksha.feature.catalog

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import app.opennaksha.R
import app.opennaksha.Routes
import app.opennaksha.core.data.CatalogRepository
import app.opennaksha.core.data.City
import app.opennaksha.core.data.SettingsRepository
import app.opennaksha.core.model.NaturalOrder
import app.opennaksha.core.model.SchemeStatus
import app.opennaksha.core.model.SchemeSummary
import app.opennaksha.core.model.SchemeTypes
import app.opennaksha.core.model.Times
import app.opennaksha.core.ui.BackButton
import app.opennaksha.core.ui.EmptyState
import app.opennaksha.core.ui.SchemeRow
import app.opennaksha.core.ui.SearchField
import app.opennaksha.core.ui.isGujarati
import app.opennaksha.core.ui.statusLabel
import app.opennaksha.core.ui.typeLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

enum class SortBy { NUMBER, DATE }

data class ListFilter(
    val query: String = "",
    val status: String? = null,
    val type: String? = null,
    val sort: SortBy = SortBy.NUMBER,
) {
    val narrowed: Boolean get() = query.isNotBlank() || status != null || type != null
}

data class ListState(
    val filter: ListFilter = ListFilter(),
    val items: List<SchemeSummary> = emptyList(),
    val city: City? = null,
    /** Every city by id, to name the city on each row when the list spans cities. */
    val cities: Map<String, City> = emptyMap(),
    /** Types and statuses present in this list (before filtering), with counts. */
    val types: List<Pair<String, Int>> = emptyList(),
    val statuses: List<Pair<String, Int>> = emptyList(),
    val previousVisitMs: Long? = null,
    val loaded: Boolean = false,
)

fun applyFilter(all: List<SchemeSummary>, f: ListFilter): List<SchemeSummary> {
    val filtered = all.filter {
        it.matches(f.query) && (f.status == null || it.status == f.status) && (f.type == null || it.schemeType == f.type)
    }
    return when (f.sort) {
        SortBy.NUMBER -> filtered.sortedWith(
            compareBy<SchemeSummary> { SchemeTypes.ALL.indexOf(it.schemeType) }
                .thenBy(NaturalOrder) { it.schemeNo }
                .thenBy { it.cityId },
        )
        SortBy.DATE -> filtered.sortedByDescending { maxOf(Times.millis(it.statusDate), it.lastChangedMs) }
    }
}

/** Values of [key] present in [all], with counts, in [order]. */
private fun <T> present(all: List<SchemeSummary>, order: List<T>, key: (SchemeSummary) -> T): List<Pair<T, Int>> {
    val counts = all.groupingBy(key).eachCount()
    return order.mapNotNull { v -> counts[v]?.let { v to it } }
}

@HiltViewModel
class SchemeListViewModel @Inject constructor(
    handle: SavedStateHandle,
    repo: CatalogRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val cityId: String? = handle.get<String>("city")?.takeIf { it.isNotBlank() }
    /** Opened from the Home search box: show the keyboard straight away. */
    val autoFocus: Boolean = handle.get<Boolean>("focus") == true
    private val filter = MutableStateFlow(
        ListFilter(
            query = handle.get<String>("q").orEmpty(),
            type = handle.get<String>("type")?.takeIf { it.isNotBlank() },
        ),
    )

    private val source = if (cityId != null) repo.schemesInCity(cityId) else repo.schemes

    val state: StateFlow<ListState> = combine(source, filter, repo.cities, settings.settings) { all, f, cities, s ->
        ListState(
            filter = f,
            items = applyFilter(all, f),
            city = cities.firstOrNull { it.id == cityId },
            cities = cities.associateBy { it.id },
            types = present(all, SchemeTypes.ALL) { it.schemeType },
            statuses = present(all, SchemeStatus.ALL) { it.status },
            previousVisitMs = s.previousVisitMs,
            loaded = true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListState(filter.value))

    fun update(f: (ListFilter) -> ListFilter) = filter.update(f)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchemeListScreen(nav: NavController, vm: SchemeListViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val gu = isGujarati()
    val f = state.filter
    val title = state.city?.let { if (gu) it.nameGu else it.nameEn }
        ?: state.filter.type?.takeIf { vm.cityId == null && f.query.isBlank() }?.let { typeLabel(it) }
        ?: stringResource(R.string.search_results)
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (vm.autoFocus && !focused) {
            focused = true
            runCatching { focus.requestFocus() }
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text(title) }, navigationIcon = { BackButton { nav.popBackStack() } }) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            SearchField(
                value = f.query,
                onValueChange = { q -> vm.update { it.copy(query = q) } },
                placeholder = stringResource(R.string.home_search_pill),
                focusRequester = focus,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MenuChip(
                    label = f.status?.let { statusLabel(it) } ?: stringResource(R.string.filter_status),
                    selected = f.status != null,
                    options = listOf(null to stringResource(R.string.filter_all)) +
                        state.statuses.map { (st, n) -> st to "${statusLabel(st)} ($n)" },
                    current = f.status,
                    onSelect = { st -> vm.update { it.copy(status = st) } },
                )
                MenuChip(
                    label = stringResource(if (f.sort == SortBy.NUMBER) R.string.sort_number else R.string.sort_date),
                    selected = false,
                    options = listOf(SortBy.NUMBER to stringResource(R.string.sort_number), SortBy.DATE to stringResource(R.string.sort_date)),
                    current = f.sort,
                    onSelect = { s -> vm.update { it.copy(sort = s ?: SortBy.NUMBER) } },
                    leadingSort = true,
                )
                if (state.types.size > 1) {
                    state.types.forEach { (t, n) ->
                        FilterChip(
                            selected = f.type == t,
                            onClick = { vm.update { it.copy(type = if (it.type == t) null else t) } },
                            label = { Text(stringResource(R.string.type_count, typeLabel(t), n)) },
                            leadingIcon = if (f.type == t) {
                                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
            if (state.loaded) {
                Text(
                    pluralStringResource(R.plurals.maps_count, state.items.size, state.items.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            if (state.loaded && state.items.isEmpty()) {
                EmptyState(
                    text = stringResource(R.string.list_empty),
                    title = stringResource(R.string.list_no_match),
                    icon = Icons.Filled.SearchOff,
                    actionLabel = if (f.narrowed) stringResource(R.string.filter_clear) else null,
                    onAction = { vm.update { ListFilter(sort = it.sort) } },
                )
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(state.items, key = { it.id }) { s ->
                        val city = if (vm.cityId == null) state.cities[s.cityId]?.let { if (gu) it.nameGu else it.nameEn } else null
                        SchemeRow(s, state.previousVisitMs, cityName = city) {
                            focusManager.clearFocus()
                            nav.navigate(Routes.scheme(s.id))
                        }
                    }
                }
            }
        }
    }
}

/** A filter chip that opens a menu of [options]; the chosen one is ticked. */
@Composable
private fun <T> MenuChip(
    label: String,
    selected: Boolean,
    options: List<Pair<T?, String>>,
    current: T?,
    onSelect: (T?) -> Unit,
    leadingSort: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected,
            onClick = { open = true },
            label = { Text(label) },
            leadingIcon = if (leadingSort) {
                { Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
            } else {
                null
            },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    leadingIcon = { if (value == current) Icon(Icons.Filled.Check, contentDescription = null) },
                    onClick = {
                        open = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}
