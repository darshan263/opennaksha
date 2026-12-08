package app.opennaksha.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Cottage
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.opennaksha.R
import app.opennaksha.core.model.Badge
import app.opennaksha.core.model.SchemeSummary
import app.opennaksha.core.model.Times
import app.opennaksha.core.model.badgeFor
import app.opennaksha.core.ui.theme.LocalDarkTheme

/** A container colour and the content colour drawn on it. */
data class Tone(val container: Color, val content: Color)

private fun tone(dark: Boolean, light: Pair<Long, Long>, night: Pair<Long, Long>): Tone {
    val (c, f) = if (dark) night else light
    return Tone(Color(c), Color(f))
}

/** One colour per map type, so a TP scheme and a DP sheet can be told apart at a glance. */
@Composable
@ReadOnlyComposable
fun typeTone(type: String): Tone {
    val dark = LocalDarkTheme.current
    return when (type) {
        "TP" -> tone(dark, 0xFFCDEEE8 to 0xFF00504A, 0xFF00504A to 0xFFB2EFE5)
        "DP" -> tone(dark, 0xFFDEE0FF to 0xFF293CA0, 0xFF293CA0 to 0xFFDEE0FF)
        "LAP" -> tone(dark, 0xFFFFE08A to 0xFF5A4300, 0xFF5A4300 to 0xFFFFE08A)
        "VILLAGE" -> tone(dark, 0xFFD4EFC0 to 0xFF23500F, 0xFF2E5A1A to 0xFFC9EFB0)
        else -> Tone(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Saffron highlight for "something new here" (What's new, notifications). */
@Composable
@ReadOnlyComposable
fun accentTone(): Tone =
    if (LocalDarkTheme.current) Tone(Color(0xFF763300), Color(0xFFFFDCC7)) else Tone(Color(0xFFFFDCC7), Color(0xFF321200))

/** Status colours: final green, draft amber, preliminary blue, variation purple, unknown grey. */
@Composable
@ReadOnlyComposable
fun statusColor(status: String): Color {
    val dark = LocalDarkTheme.current
    return when (status) {
        "final" -> Color(if (dark) 0xFF81C995 else 0xFF1E7B34)
        "draft" -> Color(if (dark) 0xFFFFC069 else 0xFFA65E00)
        "preliminary" -> Color(if (dark) 0xFF9CC8FF else 0xFF1B62B8)
        "sanctioned_variation" -> Color(if (dark) 0xFFD7A6E6 else 0xFF7B3196)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

fun typeIcon(type: String): ImageVector = when (type) {
    "TP" -> Icons.Filled.GridView
    "DP" -> Icons.Filled.Layers
    "LAP" -> Icons.Filled.LocationCity
    "VILLAGE" -> Icons.Filled.Cottage
    else -> Icons.Filled.Description
}

@Composable
@ReadOnlyComposable
fun typeAbbr(type: String): String = if (type == "VILLAGE") stringResource(R.string.type_abbr_village) else type

/**
 * Coloured square: the map type on top and the scheme number below ("TP / 14"). Numbers too long
 * to read at this size (e.g. "DP-2012"), or no number at all, show the type's icon instead.
 */
@Composable
fun TypeTile(type: String, no: String, modifier: Modifier = Modifier, size: Dp = 52.dp) {
    val t = typeTone(type)
    Surface(color = t.container, contentColor = t.content, shape = MaterialTheme.shapes.medium, modifier = modifier.size(size)) {
        Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            val abbr = typeAbbr(type)
            when {
                abbr.isEmpty() -> {}
                // "Village" does not fit a small tile: its icon says the same thing.
                abbr.length > 3 && no.isNotEmpty() -> Icon(typeIcon(type), contentDescription = null, modifier = Modifier.size(size * 0.3f))
                else -> Text(abbr, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Clip)
            }
            if (no.isNotEmpty() && no.length <= 4) {
                Text(
                    no,
                    style = when (no.length) {
                        in 0..2 -> MaterialTheme.typography.titleLarge
                        3 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            } else {
                Icon(typeIcon(type), contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Round icon on a tinted background. */
@Composable
fun IconBadge(icon: ImageVector, tone: Tone, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier.size(size).background(tone.container, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tone.content, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun StatusPill(status: String, modifier: Modifier = Modifier) {
    val c = statusColor(status)
    Surface(color = c.copy(alpha = 0.13f), contentColor = c, shape = CircleShape, modifier = modifier) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).background(c, CircleShape))
            Spacer(Modifier.width(5.dp))
            Text(statusLabel(status), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
fun BadgeChip(badge: Badge) {
    val (text, container, content) = when (badge) {
        Badge.NEW -> Triple(stringResource(R.string.badge_new), MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
        Badge.UPDATED -> Triple(stringResource(R.string.badge_updated), MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.onSecondary)
        Badge.REMOVED -> Triple(stringResource(R.string.badge_removed), MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError)
    }
    Surface(color = container, contentColor = content, shape = CircleShape) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/**
 * A scheme in a list: coloured type tile, the area name (or "TP 14" when there is none), the
 * status pill, then date · authority (· city when the list spans cities).
 */
@Composable
fun SchemeRow(s: SchemeSummary, previousVisitMs: Long?, cityName: String? = null, onClick: () -> Unit) {
    val badge = badgeFor(s.firstSeenMs, s.lastChangedMs, s.removedFromSource, previousVisitMs)
    val title = schemeTitle(s.schemeType, s.schemeNo)
    val name = localizedName(s.nameEn, s.nameGu)
    ListItem(
        leadingContent = { TypeTile(s.schemeType, s.schemeNo) },
        headlineContent = { Text(name ?: title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                StatusPill(s.status)
                Spacer(Modifier.width(8.dp))
                val meta = listOfNotNull(if (name != null) title else null, Times.formatDate(s.statusDate), s.authority, cityName)
                Text(meta.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        trailingContent = badge?.let { { BadgeChip(it) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    )
}

/** Section title with an optional "See all" action on the right. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 24.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(action)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** A search box drawn as a pill. */
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.action_clear))
                }
            }
        },
        singleLine = true,
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth().let { if (focusRequester != null) it.focusRequester(focusRequester) else it },
    )
}

@Composable
fun EmptyState(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    title: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            IconBadge(
                icon,
                Tone(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer),
                size = 72.dp,
            )
            Spacer(Modifier.height(4.dp))
        }
        if (title != null) Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            text,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (actionLabel != null && onAction != null) {
            FilledTonalButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}
