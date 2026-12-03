package com.music.muses.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

/**
 * ABOUT P03: the credits list at the top of the Credits and licences page, grouped as "Built on",
 * "Libraries", "Models and runtimes", followed by a heading for the licence text that was there
 * before. Added to the page's own LazyColumn; the licence groups are drawn by the caller after it.
 */
internal fun LazyListScope.desktopCreditsItems() {
    DesktopCreditGroup.entries.forEach { group ->
        val credits: List<DesktopCredit> = DesktopCredits.inGroup(group)
        if (credits.isEmpty()) return@forEach
        item(key = "credits-group-${group.name}") {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    group.title().uppercase(),
                    color = DesktopSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                )
                credits.forEach { credit -> DesktopCreditRow(credit) }
            }
        }
    }
    item(key = "credits-licence-texts-heading") {
        Text(
            DesktopStrings["credits_licence_texts", "Licence texts"].uppercase(),
            color = DesktopSecondary,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(top = 18.dp),
        )
    }
}

@androidx.compose.runtime.Composable
private fun DesktopCreditRow(credit: DesktopCredit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(credit.name, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(10.dp))
            Text(
                credit.licence,
                color = DesktopAccent,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        Text(
            credit.use,
            color = DesktopSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            credit.url,
            color = DesktopSecondary.copy(alpha = 0.7f),
            style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.Underline),
            modifier = Modifier.desktopRowClickable { DesktopExternalLinks.open(credit.url) },
        )
    }
}
