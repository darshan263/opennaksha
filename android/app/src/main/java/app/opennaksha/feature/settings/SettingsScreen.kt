package app.opennaksha.feature.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import app.opennaksha.BuildConfig
import app.opennaksha.R
import app.opennaksha.Routes
import app.opennaksha.core.config.AppConfig
import app.opennaksha.core.data.CatalogRepository
import app.opennaksha.core.data.OverlayRepository
import app.opennaksha.core.data.Settings
import app.opennaksha.core.data.SettingsRepository
import app.opennaksha.core.data.UpdateResult
import app.opennaksha.core.model.Times
import app.opennaksha.core.ui.clickableRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepo: SettingsRepository,
    private val catalog: CatalogRepository,
    private val overlays: OverlayRepository,
    private val client: OkHttpClient,
    val config: AppConfig,
) : ViewModel() {
    val settings: StateFlow<Settings> = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val meta = catalog.meta.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val refreshing = catalog.refreshing

    suspend fun checkNow(): UpdateResult = catalog.refresh()
    fun setAutoCheck(on: Boolean) = viewModelScope.launch { settingsRepo.setAutoCheck(on) }
    fun setWifiOnly(on: Boolean) = viewModelScope.launch { settingsRepo.setWifiOnly(on) }

    /** Clears the HTTP and overlay caches. Downloaded maps are kept. */
    suspend fun clearCache() = withContext(Dispatchers.IO) {
        runCatching { client.cache?.evictAll() }
        overlays.clear()
    }
}

private fun currentLanguage(): String = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore(',').substringBefore('-')

private fun setLanguage(tag: String) {
    AppCompatDelegate.setApplicationLocales(
        if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag),
    )
}

private fun resultMessageRes(r: UpdateResult): Int = when (r) {
    is UpdateResult.Updated -> R.string.update_result_updated
    UpdateResult.NotModified, UpdateResult.UpToDate -> R.string.update_result_current
    UpdateResult.NotConfigured -> R.string.settings_not_configured
    is UpdateResult.Failed -> R.string.update_result_failed
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(nav: NavController, vm: SettingsViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val meta by vm.meta.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var showDisclaimer by remember { mutableStateOf(false) }
    val lang = currentLanguage()
    val messages = mapOf(
        R.string.update_result_updated to stringResource(R.string.update_result_updated),
        R.string.update_result_current to stringResource(R.string.update_result_current),
        R.string.settings_not_configured to stringResource(R.string.settings_not_configured),
        R.string.update_result_failed to stringResource(R.string.update_result_failed),
    )
    val cacheCleared = stringResource(R.string.settings_cache_cleared)

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_settings)) }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GroupTitle(stringResource(R.string.settings_language))
            val options = listOf(
                "" to stringResource(R.string.settings_language_system),
                "en" to stringResource(R.string.settings_language_en),
                "gu" to stringResource(R.string.settings_language_gu),
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                options.forEachIndexed { i, (tag, label) ->
                    SegmentedButton(
                        selected = lang == tag,
                        onClick = { setLanguage(tag) },
                        shape = SegmentedButtonDefaults.itemShape(i, options.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        label = { Text(label, maxLines = 1) },
                    )
                }
            }

            GroupTitle(stringResource(R.string.settings_updates))
            Group {
                val generated = meta?.generatedAt?.takeIf { Times.millis(it) > 0 }
                val status = listOfNotNull(
                    generated?.let { stringResource(R.string.last_updated, Times.formatDate(it).orEmpty()) }
                        ?: stringResource(R.string.last_updated_never),
                    meta?.lastCheckedMs?.let { stringResource(R.string.last_checked, Times.formatDateTime(it)) },
                    if (vm.config.catalogBaseUrl == null) stringResource(R.string.settings_not_configured) else null,
                ).joinToString("\n")
                SettingRow(
                    Icons.Filled.Sync,
                    stringResource(if (refreshing) R.string.settings_checking else R.string.settings_check_now),
                    status,
                    trailing = { if (refreshing) CircularProgressIndicator(Modifier.padding(4.dp).size(20.dp), strokeWidth = 2.dp) },
                ) {
                    if (!refreshing) scope.launch { snackbar.showSnackbar(messages.getValue(resultMessageRes(vm.checkNow()))) }
                }
                GroupDivider()
                SettingRow(
                    Icons.Filled.Schedule,
                    stringResource(R.string.settings_auto_check),
                    trailing = { Switch(checked = settings.autoCheck, onCheckedChange = { vm.setAutoCheck(it) }) },
                ) { vm.setAutoCheck(!settings.autoCheck) }
                GroupDivider()
                SettingRow(
                    Icons.Filled.Wifi,
                    stringResource(R.string.settings_wifi_only),
                    enabled = settings.autoCheck,
                    trailing = { Switch(checked = settings.wifiOnly, enabled = settings.autoCheck, onCheckedChange = { vm.setWifiOnly(it) }) },
                ) { vm.setWifiOnly(!settings.wifiOnly) }
                GroupDivider()
                SettingRow(Icons.Filled.CleaningServices, stringResource(R.string.settings_clear_cache), stringResource(R.string.settings_clear_cache_desc)) {
                    scope.launch {
                        vm.clearCache()
                        snackbar.showSnackbar(cacheCleared)
                    }
                }
            }

            GroupTitle(stringResource(R.string.home_tools))
            Group {
                SettingRow(Icons.Filled.Calculate, stringResource(R.string.tools_converter), chevron = true) { nav.navigate(Routes.CONVERTER) }
                GroupDivider()
                SettingRow(Icons.Filled.Gavel, stringResource(R.string.tools_notices), stringResource(R.string.tools_notices_desc), chevron = true) {
                    nav.navigate(Routes.NOTICES)
                }
            }

            GroupTitle(stringResource(R.string.settings_about))
            Group {
                SettingRow(Icons.Filled.Info, stringResource(R.string.settings_version, BuildConfig.VERSION_NAME), stringResource(R.string.settings_about_text))
                GroupDivider()
                SettingRow(Icons.Filled.Gavel, stringResource(R.string.disclaimer_title), chevron = true) { showDisclaimer = true }
                GroupDivider()
                SettingRow(Icons.Filled.Description, stringResource(R.string.settings_licenses), chevron = true) { nav.navigate(Routes.LICENSES) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showDisclaimer) {
        AlertDialog(
            onDismissRequest = { showDisclaimer = false },
            title = { Text(stringResource(R.string.disclaimer_title)) },
            text = { Text(stringResource(R.string.disclaimer_text)) },
            confirmButton = { TextButton(onClick = { showDisclaimer = false }) { Text(stringResource(R.string.action_ok)) } },
        )
    }
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 16.dp),
    )
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(content = content)
    }
}

@Composable
private fun GroupDivider() = HorizontalDivider(Modifier.padding(start = 56.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    chevron: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = when {
            trailing != null -> trailing
            chevron -> { { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) } }
            else -> null
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = if (onClick != null && enabled) Modifier.clickableRow(onClick) else Modifier,
    )
}
