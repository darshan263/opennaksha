package app.opennaksha.feature.catalog

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import app.opennaksha.BuildConfig
import app.opennaksha.R
import app.opennaksha.Routes
import app.opennaksha.core.data.CatalogMeta
import app.opennaksha.core.data.CatalogRepository
import app.opennaksha.core.data.City
import app.opennaksha.core.data.SettingsRepository
import app.opennaksha.core.model.CityNews
import app.opennaksha.core.model.SchemeSummary
import app.opennaksha.core.model.SchemeTypes
import app.opennaksha.core.model.Times
import app.opennaksha.core.model.compareVersions
import app.opennaksha.core.model.newsSince
import app.opennaksha.core.ui.IconBadge
import app.opennaksha.core.ui.SectionHeader
import app.opennaksha.core.ui.accentTone
import app.opennaksha.core.ui.Tone
import app.opennaksha.core.ui.TypeTile
import app.opennaksha.core.ui.isGujarati
import app.opennaksha.core.ui.localizedName
import app.opennaksha.core.ui.openUrl
import app.opennaksha.core.ui.schemeTitle
import app.opennaksha.core.ui.typeIcon
import app.opennaksha.core.ui.typeLabel
import app.opennaksha.core.ui.typeTone
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

const val ANYROR_URL = "https://anyror.gujarat.gov.in/"

data class HomeState(
    val cities: List<City> = emptyList(),
    val recent: List<SchemeSummary> = emptyList(),
    val news: List<CityNews> = emptyList(),
    val meta: CatalogMeta? = null,
    val previousVisitMs: Long? = null,
    val loaded: Boolean = false,
    /** Map types present in the catalog with their counts, in SchemeTypes.ALL order. */
    val types: List<Pair<String, Int>> = emptyList(),
    val totalMaps: Int = 0,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repo: CatalogRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val refreshing = repo.refreshing

    val state: StateFlow<HomeState> = combine(
        repo.cities, repo.recent, repo.schemes, repo.meta, settings.settings,
    ) { cities, recent, schemes, meta, s ->
        // What's new since the last visit; on first launch, the last 7 days.
        val since = s.previousVisitMs ?: (System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7))
        val counts = schemes.groupingBy { it.schemeType }.eachCount()
        val types = SchemeTypes.ALL.mapNotNull { t -> counts[t]?.let { t to it } }
        HomeState(
            cities, recent, newsSince(schemes, since), meta, s.previousVisitMs,
            loaded = true, types = types, totalMaps = schemes.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    /** Notifications that are new since the Notices screen was last opened. */
    val newNotices: StateFlow<Int> = combine(repo.notices, settings.settings) { notices, s ->
        countNewNotices(notices, noticesNewSince(s.noticesSeenMs, s.previousVisitMs))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun refresh() = viewModelScope.launch { repo.refresh() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: NavController, vm: HomeViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val newNotices by vm.newNotices.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val gu = isGujarati()
    val listState = rememberLazyListState()
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 40 } }
    val scrimAlpha by animateFloatAsState(if (scrolled) 0.96f else 0f, label = "statusScrim")

    // No top app bar: the header below draws behind the status bar.
    Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0)) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { vm.refresh() },
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
                item {
                    HomeHeader(
                        state = state,
                        onSearch = { nav.navigate(Routes.schemes(focus = true)) },
                        onWhatsNew = { nav.navigate(Routes.WHATS_NEW) },
                    )
                }
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val primary = Tone(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                        val accent = accentTone()
                        val tertiary = Tone(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                        QuickAction(Icons.Filled.Gavel, stringResource(R.string.quick_notices), accent, newNotices, Modifier.weight(1f)) {
                            nav.navigate(Routes.NOTICES)
                        }
                        QuickAction(Icons.Filled.Calculate, stringResource(R.string.quick_converter), primary, 0, Modifier.weight(1f)) {
                            nav.navigate(Routes.CONVERTER)
                        }
                        QuickAction(Icons.Filled.Landscape, stringResource(R.string.quick_anyror), tertiary, 0, Modifier.weight(1f)) {
                            openUrl(context, ANYROR_URL)
                        }
                    }
                }
                val latest = state.meta?.latestAppVersion
                if (latest != null && compareVersions(latest, BuildConfig.VERSION_NAME) > 0) {
                    item {
                        InfoCard(
                            icon = Icons.Filled.SystemUpdate,
                            title = stringResource(R.string.new_version_available, latest),
                            lines = emptyList(),
                            tone = Tone(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer),
                            action = stringResource(R.string.new_version_download),
                            onClick = state.meta?.latestAppUrl?.let { url -> { openUrl(context, url) } },
                        )
                    }
                }
                if (state.news.isNotEmpty()) {
                    item {
                        val lines = state.news.flatMap { n ->
                            val city = state.cities.firstOrNull { it.id == n.cityId }
                            val name = city?.let { if (gu) it.nameGu else it.nameEn } ?: n.cityId
                            listOfNotNull(
                                if (n.newCount > 0) pluralStringResource(R.plurals.news_new, n.newCount, n.newCount, name) else null,
                                if (n.updatedCount > 0) pluralStringResource(R.plurals.news_updated, n.updatedCount, n.updatedCount, name) else null,
                            )
                        }
                        InfoCard(
                            icon = Icons.Filled.NewReleases,
                            title = stringResource(R.string.whats_new_title),
                            lines = lines,
                            tone = accentTone(),
                            action = stringResource(R.string.home_see_all),
                            onClick = { nav.navigate(Routes.WHATS_NEW) },
                        )
                    }
                }
                if (state.types.size > 1) {
                    item { SectionHeader(stringResource(R.string.home_types)) }
                    items(state.types.chunked(2)) { pair ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            pair.forEach { (type, count) ->
                                TypeCard(type, count, Modifier.weight(1f).fillMaxHeight()) { nav.navigate(Routes.schemes(type = type)) }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                item { SectionHeader(stringResource(R.string.home_cities)) }
                if (state.loaded && state.cities.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.home_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                }
                items(state.cities.chunked(2), key = { it.first().id }) { pair ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { city ->
                            CityCard(city, gu, Modifier.weight(1f).fillMaxHeight()) { nav.navigate(Routes.schemes(city = city.id)) }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                if (state.recent.isNotEmpty()) {
                    item { SectionHeader(stringResource(R.string.home_recent)) }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(state.recent, key = { "recent-" + it.id }) { s ->
                                val city = state.cities.firstOrNull { it.id == s.cityId }
                                RecentCard(s, city?.let { if (gu) it.nameGu else it.nameEn }) { nav.navigate(Routes.scheme(s.id)) }
                            }
                        }
                    }
                }
                item {
                    Text(
                        stringResource(R.string.disclaimer_short),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
                    )
                }
            }
            // Keeps the clock and icons readable once the header has scrolled away.
            Box(
                Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = scrimAlpha)),
            )
        }
    }
}

@Composable
private fun HomeHeader(state: HomeState, onSearch: () -> Unit, onWhatsNew: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().background(
            Brush.verticalGradient(listOf(scheme.primaryContainer, scheme.surface)),
        ),
    ) {
        Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = scheme.onPrimaryContainer,
                    )
                    Text(
                        stringResource(R.string.home_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                }
                IconButton(onClick = onWhatsNew) {
                    BadgedBox(badge = { if (state.news.isNotEmpty()) Badge() }) {
                        Icon(Icons.Filled.NewReleases, contentDescription = stringResource(R.string.whats_new_title), tint = scheme.onPrimaryContainer)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Surface(
                onClick = onSearch,
                shape = CircleShape,
                color = scheme.surfaceContainerLowest,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
            ) {
                Row(Modifier.padding(horizontal = 18.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = scheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(R.string.home_search_pill),
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (state.loaded) {
                Spacer(Modifier.height(12.dp))
                val generated = state.meta?.generatedAt?.takeIf { Times.millis(it) > 0 }
                val stats = listOfNotNull(
                    pluralStringResource(R.plurals.maps_count, state.totalMaps, state.totalMaps),
                    pluralStringResource(R.plurals.cities_count, state.cities.size, state.cities.size),
                    generated?.let { stringResource(R.string.home_updated_short, Times.formatDate(it).orEmpty()) },
                )
                Text(
                    stats.joinToString("  ·  "),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, tone: Tone, count: Int, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier) {
        Column(
            Modifier.padding(vertical = 14.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BadgedBox(badge = { if (count > 0) Badge { Text(if (count > 99) "99+" else count.toString()) } }) {
                IconBadge(icon, tone, size = 44.dp)
            }
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun InfoCard(
    icon: ImageVector,
    title: String,
    lines: List<String>,
    tone: Tone,
    action: String,
    onClick: (() -> Unit)?,
) {
    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        shape = MaterialTheme.shapes.large,
        color = tone.container,
        contentColor = tone.content,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, contentDescription = null, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                lines.take(4).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                if (lines.size > 4) Text("…", style = MaterialTheme.typography.bodyMedium)
            }
            if (onClick != null) {
                TextButton(onClick = onClick) {
                    Text(action, color = tone.content, fontWeight = FontWeight.SemiBold)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = tone.content, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun TypeCard(type: String, count: Int, modifier: Modifier, onClick: () -> Unit) {
    val t = typeTone(type)
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large, color = t.container, contentColor = t.content, modifier = modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(typeIcon(type), contentDescription = null)
            Text(typeLabel(type), style = MaterialTheme.typography.titleSmall, maxLines = 2)
            Text(pluralStringResource(R.plurals.maps_count, count, count), style = MaterialTheme.typography.bodySmall)
        }
    }
}

private val monogramTones = listOf(
    0xFF0B6B63 to 0xFFB2EFE5,
    0xFF4355B9 to 0xFFDEE0FF,
    0xFF9A4600 to 0xFFFFDCC7,
    0xFF7B3196 to 0xFFF3DAFF,
    0xFF1E7B34 to 0xFFC8F0CF,
    0xFF8A5100 to 0xFFFFE08A,
    0xFF006781 to 0xFFBDE9FF,
)

@Composable
private fun CityCard(city: City, gu: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val (fg, bg) = monogramTones[Math.floorMod(city.id.hashCode(), monogramTones.size)]
    val primary = if (gu) city.nameGu else city.nameEn
    val other = if (gu) city.nameEn else city.nameGu
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(Modifier.padding(16.dp)) {
            Box(
                Modifier.size(44.dp).background(Color(bg), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    primary.take(1),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color(fg),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(primary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(other, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Spacer(Modifier.height(8.dp))
            Text(
                pluralStringResource(R.plurals.maps_count, city.schemeCount, city.schemeCount),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun RecentCard(s: SchemeSummary, cityName: String?, onClick: () -> Unit) {
    val title = schemeTitle(s.schemeType, s.schemeNo)
    val name = localizedName(s.nameEn, s.nameGu)
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.width(240.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            TypeTile(s.schemeType, s.schemeNo, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(name ?: title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(if (name != null) title else null, cityName).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
