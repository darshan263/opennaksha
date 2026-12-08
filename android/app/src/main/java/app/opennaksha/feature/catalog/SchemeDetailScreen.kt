package app.opennaksha.feature.catalog

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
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
import app.opennaksha.core.data.DownloadRepository
import app.opennaksha.core.data.DownloadState
import app.opennaksha.core.data.db.DownloadEntity
import app.opennaksha.core.data.isUpdateAvailable
import app.opennaksha.core.model.FileEntry
import app.opennaksha.core.model.SchemeRecord
import app.opennaksha.core.model.Times
import app.opennaksha.core.ui.BackButton
import app.opennaksha.core.ui.EmptyState
import app.opennaksha.core.ui.IconBadge
import app.opennaksha.core.ui.StatusPill
import app.opennaksha.core.ui.Tone
import app.opennaksha.core.ui.TypeTile
import app.opennaksha.core.ui.displayName
import app.opennaksha.core.ui.fileKindLabel
import app.opennaksha.core.ui.isGujarati
import app.opennaksha.core.ui.localizedName
import app.opennaksha.core.ui.openUrl
import app.opennaksha.core.ui.reportIntent
import app.opennaksha.core.ui.schemeTitle
import app.opennaksha.core.ui.shareText
import app.opennaksha.core.ui.startSafely
import app.opennaksha.core.ui.statusLabel
import app.opennaksha.core.ui.typeLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DetailState(
    val record: SchemeRecord? = null,
    val city: City? = null,
    val downloads: Map<String, DownloadEntity> = emptyMap(),
    val progress: Map<String, DownloadState> = emptyMap(),
    val loaded: Boolean = false,
)

@HiltViewModel
class SchemeDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: CatalogRepository,
    private val downloads: DownloadRepository,
) : ViewModel() {
    val id: String = handle.get<String>("id").orEmpty()

    val state: StateFlow<DetailState> = combine(
        repo.scheme(id), repo.cities, downloads.downloads, downloads.states,
    ) { record, cities, dl, progress ->
        DetailState(record, cities.firstOrNull { it.id == record?.cityId }, dl.associateBy { it.fileUrl }, progress, loaded = true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailState())

    init {
        viewModelScope.launch { repo.markViewed(id) }
    }

    fun download(file: FileEntry) = downloads.start(id, file)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchemeDetailScreen(nav: NavController, vm: SchemeDetailViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val record = state.record
    val gu = isGujarati()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(record?.let { schemeTitle(it.schemeType, it.schemeNo) } ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { BackButton { nav.popBackStack() } },
                actions = {
                    if (record != null) {
                        val shareBody = stringResource(R.string.share_scheme_text, record.displayName(), record.sourcePageUrl)
                        IconButton(onClick = { shareText(context, shareBody) }) {
                            Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share))
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (record == null) {
            if (state.loaded) EmptyState(stringResource(R.string.detail_not_found), Modifier.padding(padding))
            return@Scaffold
        }
        val cityName = state.city?.let { if (gu) it.nameGu else it.nameEn }
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header: type tile, name, where, status.
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                TypeTile(record.schemeType, record.schemeNo, size = 64.dp)
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val name = localizedName(record.nameEn, record.nameGu)
                    Text(name ?: schemeTitle(record.schemeType, record.schemeNo), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        listOfNotNull(typeLabel(record.schemeType), cityName, record.authority).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    StatusPill(record.status)
                }
            }

            if (record.removedFromSource) Notice(stringResource(R.string.detail_removed), error = true)
            record.mapUpdatedAt?.let { Notice(stringResource(R.string.detail_map_updated, Times.formatDate(it).orEmpty())) }

            // Main actions: view the map, or go to the government page.
            val map = record.currentMap
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (map != null && map.url.isViewable()) {
                    Button(onClick = { nav.navigate(Routes.viewer(record.id, map.url)) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.detail_view_map), maxLines = 1)
                    }
                }
                OutlinedButton(onClick = { openUrl(context, record.sourcePageUrl) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.detail_official_site), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (record.hasOverlay) {
                FilledTonalButton(onClick = { nav.navigate(Routes.map(record.id)) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.detail_view_on_map))
                }
                if (record.overlay.isOutdated) Notice(stringResource(R.string.map_outdated), error = true)
            }

            SectionLabel(stringResource(R.string.detail_files))
            record.currentFiles.forEach { file ->
                FileCard(
                    file = file,
                    download = state.downloads[file.url],
                    progress = state.progress[file.url],
                    updateAvailable = state.downloads[file.url]?.let { isUpdateAvailable(it, record) } == true,
                    onOpen = { nav.navigate(Routes.viewer(record.id, file.url)) },
                    onDownload = { vm.download(file) },
                    onBrowser = { openUrl(context, file.url) },
                )
            }
            if (record.olderFiles.isNotEmpty()) {
                var showOlder by rememberSaveable { mutableStateOf(false) }
                TextButton(onClick = { showOlder = !showOlder }) {
                    Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("${stringResource(R.string.detail_older_files)} (${record.olderFiles.size})")
                    Icon(if (showOlder) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
                }
                if (showOlder) {
                    record.olderFiles.forEach { file ->
                        Row(
                            Modifier.fillMaxWidth().padding(start = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(file.title, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    listOfNotNull(fileKindLabel(file.kind), Times.formatDate(file.firstSeen)).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { openUrl(context, file.url) }) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = stringResource(R.string.action_open_browser))
                            }
                        }
                    }
                }
            }

            SectionLabel(stringResource(R.string.detail_about))
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    cityName?.let { InfoRow(Icons.Filled.LocationCity, stringResource(R.string.detail_city), it) }
                    InfoRow(Icons.Filled.AccountBalance, stringResource(R.string.detail_authority), record.authority)
                    InfoRow(Icons.Filled.Flag, stringResource(R.string.detail_status), statusLabel(record.status))
                    record.statusLabel?.takeIf { it.isNotBlank() && !it.equals(statusLabel(record.status), ignoreCase = true) }?.let {
                        InfoRow(Icons.Filled.Info, stringResource(R.string.detail_status_source), it)
                    }
                    Times.formatDate(record.statusDate)?.let { InfoRow(Icons.Filled.Event, stringResource(R.string.detail_status_date), it) }
                    record.nameEn?.let { InfoRow(Icons.Filled.Translate, stringResource(R.string.detail_name_en), it) }
                    record.nameGu?.let { InfoRow(Icons.Filled.Translate, stringResource(R.string.detail_name_gu), it) }
                    Times.formatDate(record.firstSeen)?.let { InfoRow(Icons.Filled.History, stringResource(R.string.detail_first_seen), it) }
                }
            }

            reportIntent(context, record)?.let { intent ->
                TextButton(onClick = { startSafely(context, intent) }) { Text(stringResource(R.string.detail_report)) }
            }
            Text(
                stringResource(R.string.disclaimer_short),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun InfoRow(icon: ImageVector, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private fun kindIcon(kind: String): ImageVector = when (kind) {
    "map" -> Icons.Filled.Map
    "scheme_book" -> Icons.AutoMirrored.Filled.MenuBook
    "notification" -> Icons.Filled.Gavel
    "redistribution_statement" -> Icons.Filled.TableChart
    else -> Icons.AutoMirrored.Filled.Article
}

@Composable
private fun FileCard(
    file: FileEntry,
    download: DownloadEntity?,
    progress: DownloadState?,
    updateAvailable: Boolean,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onBrowser: () -> Unit,
) {
    val context = LocalContext.current
    val viewable = file.url.isViewable()
    val tone = if (file.kind == "map") {
        Tone(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
    } else {
        Tone(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Surface(
        onClick = { if (viewable) onOpen() else onBrowser() },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBadge(kindIcon(file.kind), tone, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(file.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(fileKindLabel(file.kind), file.sizeBytes?.let { Formatter.formatShortFileSize(context, it) }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    when {
                        updateAvailable -> Text(
                            stringResource(R.string.file_update_available),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        download != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.file_downloaded), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                when {
                    progress is DownloadState.Running -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        val f = progress.fraction
                        if (f != null) CircularProgressIndicator(progress = { f }, modifier = Modifier.size(28.dp)) else CircularProgressIndicator(Modifier.size(28.dp))
                    }
                    updateAvailable -> FilledTonalIconButton(onClick = onDownload) {
                        Icon(Icons.Filled.SystemUpdate, contentDescription = stringResource(R.string.action_update))
                    }
                    download == null -> FilledTonalIconButton(onClick = onDownload) {
                        Icon(Icons.Filled.Download, contentDescription = stringResource(R.string.action_download))
                    }
                }
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (viewable) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_open)) },
                                leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null) },
                                onClick = { menu = false; onOpen() },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_open_browser)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                            onClick = { menu = false; onBrowser() },
                        )
                    }
                }
            }
            if (progress is DownloadState.Running && progress.fraction != null) {
                LinearProgressIndicator(progress = { progress.fraction ?: 0f }, modifier = Modifier.fillMaxWidth())
            }
            if (progress is DownloadState.Failed) {
                HorizontalDivider()
                Text(
                    stringResource(R.string.download_failed, progress.message),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

/**
 * Files the in-app viewer can show: PDFs and JPG/PNG maps, and ZIPs holding one (unpacked after
 * download). Links without an extension are checked by their bytes.
 */
private fun String.isViewable(): Boolean {
    val path = substringBefore('?').lowercase()
    return !Regex("""\.(rar|dwg|dxf|kmz?|docx?|xlsx?|pptx?)$""").containsMatchIn(path)
}

@Composable
fun Notice(text: String, error: Boolean = false) {
    val container = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (error) Icons.Filled.Warning else Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

