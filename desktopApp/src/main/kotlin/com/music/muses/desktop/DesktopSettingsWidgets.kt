package com.music.muses.desktop

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp
import com.music.muses.ui.icons.MusesIcons

/**
 * Whether a collapsible settings group shows its rows. The user's own open/closed choice rules,
 * except while searching: then every group is open so matching rows can be found and counted.
 */
internal fun settingsGroupExpanded(open: Boolean, query: String): Boolean = open || query.isNotBlank()

/**
 * Whether a row's detail text is on screen: opened by the user, or opened by a search that hit
 * the detail text (so a match inside it is never hidden).
 */
internal fun settingsDetailShown(open: Boolean, query: String, detail: String): Boolean =
    open || (query.isNotBlank() && detail.contains(query, ignoreCase = true))

/** The text a search matches for a row: the subtitle, plus the detail when there is one. */
internal fun settingsMatchText(subtitle: String, detail: String?): String =
    if (detail.isNullOrEmpty()) subtitle else "$subtitle $detail"

/**
 * A [SettingsGroup] whose heading folds the rows away. Same look and same search behaviour as
 * SettingsGroup (a name hit shows the whole group, otherwise only matching rows, and the heading
 * goes when nothing matches), plus a chevron. Forced open while the settings search is not blank.
 */
@Composable
internal fun CollapsibleSettingsGroup(
    title: String,
    startOpen: Boolean = false,
    content: @Composable () -> Unit,
) {
    val query: String = LocalSettingsQuery.current
    var open: Boolean by remember { mutableStateOf(startOpen) }
    val expanded: Boolean = settingsGroupExpanded(open, query)
    val wholeGroup: Boolean = query.isBlank() || title.contains(query, ignoreCase = true)
    val matched = remember(query) { mutableStateListOf<String>() }
    val visible: Boolean = wholeGroup || matched.isNotEmpty()
    val categoryMatches: MutableList<String>? = LocalSettingsCategoryMatches.current
    DisposableEffect(visible, title, categoryMatches) {
        if (visible) categoryMatches?.add(title)
        onDispose { if (visible) categoryMatches?.remove(title) }
    }
    val chevronTurn: Float by animateFloatAsState(if (expanded) 90f else 0f)
    Column(if (visible) Modifier.padding(bottom = if (expanded) 20.dp else 6.dp) else Modifier) {
        if (visible) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .desktopRowClickable(enabled = query.isBlank()) { open = !open }
                    .padding(top = 10.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title.uppercase(),
                    color = DesktopSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    MusesIcons.ChevronRight,
                    contentDescription = null,
                    tint = DesktopSecondary,
                    modifier = Modifier.size(16.dp).rotate(chevronTurn),
                )
            }
        }
        if (expanded) {
            Column {
                CompositionLocalProvider(
                    LocalSettingsQuery provides if (wholeGroup) "" else query,
                    LocalSettingsMatches provides matched,
                ) {
                    content()
                }
            }
        }
    }
}

/** The small info button that opens or closes a row's detail text. */
@Composable
internal fun SettingsDetailButton(open: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier.size(28.dp).clip(CircleShape).clickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Info,
            contentDescription = null,
            tint = if (open) DesktopAccent else DesktopSecondary,
            modifier = Modifier.size(17.dp),
        )
    }
}

/** A row's detail text, shown under the row. */
@Composable
internal fun SettingsDetailText(detail: String) {
    Text(
        detail,
        color = DesktopSecondary,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.fillMaxWidth().padding(start = 2.dp, end = 40.dp, bottom = 12.dp),
    )
}
