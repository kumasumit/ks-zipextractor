package com.ks.zipextractor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ks.zipextractor.resources.Res
import com.ks.zipextractor.resources.app_name
import com.ks.zipextractor.resources.common_remove
import com.ks.zipextractor.resources.home_clear_recent
import com.ks.zipextractor.resources.home_create_archive
import com.ks.zipextractor.resources.home_drop_hint
import com.ks.zipextractor.resources.home_drop_hover
import com.ks.zipextractor.resources.home_drop_title
import com.ks.zipextractor.resources.home_open_archive
import com.ks.zipextractor.resources.home_recent
import com.ks.zipextractor.resources.home_recent_empty
import com.ks.zipextractor.resources.home_recent_missing
import com.ks.zipextractor.resources.home_subtitle
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(app: ZipExtractorState) {
    val m = LocalMetrics.current
    BoxWithConstraints(
        Modifier.fillMaxSize().padding(m.safe),
    ) {
        val widthClass = widthClassOf(maxWidth.value)
        val topPad = if (widthClass == WidthClass.Compact) 4.dp else 20.dp
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(top = topPad),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Wordmark(dev = app.host.isDev)
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(Res.string.home_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(if (widthClass == WidthClass.Compact) 16.dp else 24.dp))

                DropzoneCard(
                    isHovering = app.isDragHovering,
                    compact = widthClass == WidthClass.Compact,
                    onOpen = app::pickAndOpenArchive,
                    onCreate = { app.openCreateDialog() },
                )

                Spacer(Modifier.height(24.dp))
                RecentArchivesSection(app)
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun Wordmark(dev: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(10.dp)) {
            Icon(
                ZipIcons.Archive,
                contentDescription = null,
                modifier = Modifier.padding(8.dp).size(24.dp),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(Res.string.app_name) + if (dev) " DEV" else "",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DropzoneCard(
    isHovering: Boolean,
    compact: Boolean,
    onOpen: () -> Unit,
    onCreate: () -> Unit,
) {
    val borderColor = if (isHovering) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val containerColor = if (isHovering) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (isHovering) 2.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(if (compact) 16.dp else 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                ZipIcons.Extract,
                contentDescription = null,
                modifier = Modifier.size(if (compact) 28.dp else 36.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(if (isHovering) Res.string.home_drop_hover else Res.string.home_drop_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(Res.string.home_drop_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onOpen,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(ZipIcons.Folder, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.home_open_archive))
                }
                OutlinedButton(
                    onClick = onCreate,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(ZipIcons.Plus, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.home_create_archive))
                }
            }
        }
    }
}

@Composable
private fun RecentArchivesSection(app: ZipExtractorState) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                stringResource(Res.string.home_recent),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            if (app.recentArchives.isNotEmpty()) {
                TextButton(onClick = app::clearRecents) {
                    Text(stringResource(Res.string.home_clear_recent))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (app.recentArchives.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
            ) {
                Text(
                    stringResource(Res.string.home_recent_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
            ) {
                // Plain Column so the entire Home page scrolls cleanly without nested LazyColumn issues.
                Column(Modifier.fillMaxWidth()) {
                    app.recentArchives.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { app.openArchive(item.path) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                ZipIcons.Archive,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = if (item.exists) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        item.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (!item.exists) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                                        ) {
                                            Text(
                                                stringResource(Res.string.home_recent_missing),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                if (item.location.isNotBlank()) {
                                    Text(
                                        item.location,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            IconButton(onClick = { app.removeRecent(item.path) }) {
                                Icon(
                                    ZipIcons.Close,
                                    contentDescription = stringResource(Res.string.common_remove),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
