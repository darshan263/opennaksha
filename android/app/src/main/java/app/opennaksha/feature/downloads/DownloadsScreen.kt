package app.opennaksha.feature.downloads

import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import app.opennaksha.R
import app.opennaksha.Routes
import app.opennaksha.core.data.CatalogRepository
import app.opennaksha.core.data.DownloadRepository
import app.opennaksha.core.data.DownloadState
import app.opennaksha.core.data.db.DownloadEntity
import app.opennaksha.core.data.isUpdateAvailable
import app.opennaksha.core.model.SchemeRecord
import app.opennaksha.core.model.Times
import app.opennaksha.core.ui.EmptyState
import app.opennaksha.core.ui.IconBadge
import app.opennaksha.core.ui.Tone
import app.opennaksha.core.ui.TypeTile
import app.opennaksha.core.ui.clickableRow
import app.opennaksha.core.ui.displayName
import app.opennaksha.navigateTopLevel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DownloadRow(val entity: DownloadEntity, val record: SchemeRecord?, val updateAvailable: Boolean)
data class DownloadsState(val rows: List<DownloadRow>? = null, val totalBytes: Long = 0)

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val repo: CatalogRepository,
    private val downloads: DownloadRepository,
) : ViewModel() {
    val progress = downloads.states

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<DownloadsState> = combine(downloads.downloads, repo.meta) { list, _ -> list }
        .mapLatest { list ->
            val rows = list.map { d ->
                val rec = repo.schemeNow(d.schemeId)
                DownloadRow(d, rec, isUpdateAvailable(d, rec))
            }
            DownloadsState(rows, downloads.totalBytes(list))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadsState())

    fun delete(url: String) = viewModelScope.launch { downloads.delete(url) }

    /** Downloads the catalog's current version of this file (same URL, or the scheme's current map). */
    fun update(row: DownloadRow) {
        val rec = row.record ?: return
        val file = rec.currentFiles.firstOrNull { it.url == row.entity.fileUrl } ?: rec.currentMap ?: return
        downloads.start(rec.id, file)
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(nav: NavController, vm: DownloadsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDelete by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_downloads)) }) }) { padding ->
        val rows = state.rows ?: return@Scaffold
        if (rows.isEmpty()) {
            EmptyState(
                text = stringResource(R.string.downloads_empty),
                title = stringResource(R.string.downloads_empty_title),
                icon = Icons.Filled.CloudDownload,
                actionLabel = stringResource(R.string.downloads_browse),
                onAction = { nav.navigateTopLevel(Routes.HOME) },
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(
                            Icons.Filled.Storage,
                            Tone(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer),
                        )
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(
                                stringResource(R.string.downloads_storage, Formatter.formatShortFileSize(context, state.totalBytes)),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                pluralStringResource(R.plurals.downloads_count, rows.size, rows.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            items(rows, key = { it.entity.fileUrl }) { row ->
                val d = row.entity
                val running = progress[d.fileUrl] is DownloadState.Running
                ListItem(
                    leadingContent = {
                        val rec = row.record
                        if (rec != null) TypeTile(rec.schemeType, rec.schemeNo, size = 48.dp)
                    },
                    headlineContent = { Text(row.record?.displayName() ?: d.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Column {
                            Text(
                                listOfNotNull(d.title, Formatter.formatShortFileSize(context, d.sizeBytes), Times.formatDate(d.downloadedAtMs))
                                    .joinToString(" · "),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (row.updateAvailable) {
                                Text(
                                    stringResource(R.string.file_update_available),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (running) {
                                CircularProgressIndicator(Modifier.padding(8.dp).size(24.dp))
                            } else if (row.updateAvailable) {
                                IconButton(onClick = { vm.update(row) }) {
                                    Icon(Icons.Filled.SystemUpdate, contentDescription = stringResource(R.string.action_update), tint = MaterialTheme.colorScheme.secondary)
                                }
                            }
                            IconButton(onClick = { confirmDelete = d.fileUrl }) {
                                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete))
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickableRow { nav.navigate(Routes.viewer(d.schemeId, d.fileUrl)) },
                )
            }
        }
    }

    confirmDelete?.let { url ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
            title = { Text(stringResource(R.string.downloads_delete_title)) },
            text = { Text(stringResource(R.string.downloads_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(url)
                    confirmDelete = null
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

