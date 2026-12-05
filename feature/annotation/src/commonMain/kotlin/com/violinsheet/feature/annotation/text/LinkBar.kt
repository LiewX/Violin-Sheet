package com.violinsheet.feature.annotation.text

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.violinsheet.feature.annotation.BAR_ELEVATION

@Composable
internal fun LinkBar(links: TextLinks) {
    val prompt by links.prompt.collectAsState()
    val shown = prompt ?: return
    val uriHandler = LocalUriHandler.current
    val open = {
        runCatching { uriHandler.openUri(shown.url) }
        links.dismiss()
    }
    if (!shown.ask) {
        LaunchedEffect(shown) { open() }
        return
    }
    Surface(shape = RoundedCornerShape(24.dp), tonalElevation = BAR_ELEVATION, shadowElevation = BAR_ELEVATION) {
        Row(
            Modifier.padding(start = 16.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Open ${linkSite(shown.url)}?", style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = links::dismiss) { Text("Cancel") }
            TextButton(onClick = { open() }) { Text("Open") }
        }
    }
}
