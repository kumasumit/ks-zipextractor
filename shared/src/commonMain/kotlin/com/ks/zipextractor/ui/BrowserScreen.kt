package com.ks.zipextractor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ks.zipextractor.archive.GatewayTreeNode
import com.ks.zipextractor.archive.formatBytes
import com.ks.zipextractor.archive.formatRatio
import com.ks.zipextractor.resources.Res
import com.ks.zipextractor.resources.browser_all_files
import com.ks.zipextractor.resources.browser_clear_filter
import com.ks.zipextractor.resources.browser_clear_selection
import com.ks.zipextractor.resources.browser_col_compressed
import com.ks.zipextractor.resources.browser_col_modified
import com.ks.zipextractor.resources.browser_col_name
import com.ks.zipextractor.resources.browser_col_ratio
import com.ks.zipextractor.resources.browser_col_size
import com.ks.zipextractor.resources.browser_empty_folder
import com.ks.zipextractor.resources.browser_encrypted
import com.ks.zipextractor.resources.browser_extract_selected
import com.ks.zipextractor.resources.browser_extract_smart
import com.ks.zipextractor.resources.browser_extract_to
import com.ks.zipextractor.resources.browser_filter_placeholder
import com.ks.zipextractor.resources.browser_header_encrypted_badge
import com.ks.zipextractor.resources.browser_loading_archive
import com.ks.zipextractor.resources.browser_multi_volume_badge
import com.ks.zipextractor.resources.browser_new_archive
import com.ks.zipextractor.resources.browser_no_matches
import com.ks.zipextractor.resources.browser_root
import com.ks.zipextractor.resources.browser_select_all
import com.ks.zipextractor.resources.browser_selected_summary
import com.ks.zipextractor.resources.browser_status_summary
import com.ks.zipextractor.resources.browser_symlink
import com.ks.zipextractor.resources.browser_test_integrity
import com.ks.zipextractor.resources.browser_toggle_tree
import com.ks.zipextractor.resources.browser_up
import org.jetbrains.compose.resources.stringResource

@Composable
fun BrowserScreen(app: ZipExtractorState, tab: ArchiveTabState) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthClass = widthClassOf(maxWidth.value)
        Column(Modifier.fillMaxSize()) {
            BrowserToolbar(
                app = app,
                tab = tab,
                compact = widthClass == WidthClass.Compact,
                showSidebarToggle = widthClass == WidthClass.Expanded,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            when {
                tab.isLoading -> {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(Res.string.browser_loading_archive))
                        }
                    }
                }
                tab.loadError != null && tab.listing == null -> {
                    Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            errorText(tab.loadError!!, tab.displayName),
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                else -> {
                    val listing = tab.listing
                    if (listing != null) {
                        NavigationAndFilterBar(tab, widthClass)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                        if (tab.selectedPaths.isNotEmpty()) {
                            val (selCount, selBytes) = tab.selectedEntryCountAndBytes()
                            SelectionBanner(
                                selectedCount = selCount.coerceAtLeast(tab.selectedPaths.size),
                                selectedBytes = selBytes,
                                onSelectAll = tab::selectAllVisible,
                                onClear = tab::clearSelection,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        }

                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            if (widthClass == WidthClass.Expanded && tab.sidebarExpanded) {
                                FolderTreeSidebar(
                                    rootTree = listing.rootTree,
                                    currentFolder = tab.currentFolder,
                                    onSelectFolder = { path ->
                                        tab.currentFolder = path
                                        tab.filterQuery = ""
                                    },
                                    modifier = Modifier.width(240.dp).fillMaxHeight(),
                                )
                                VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                            }
                            EntryTable(
                                app = app,
                                tab = tab,
                                widthClass = widthClass,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        BrowserStatusBar(listing)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BrowserToolbar(
    app: ZipExtractorState,
    tab: ArchiveTabState,
    compact: Boolean,
    showSidebarToggle: Boolean,
) {
    val hasListing = tab.listing != null
    val hasSelection = tab.selectedPaths.isNotEmpty()
    val buttonContent: @Composable () -> Unit = {
        Button(
            onClick = { app.extractSmart(tab) },
            enabled = hasListing,
            shape = RoundedCornerShape(10.dp),
        ) {
            Icon(ZipIcons.Extract, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.browser_extract_smart), maxLines = 1)
        }
        OutlinedButton(
            onClick = { app.extractTo(tab) },
            enabled = hasListing,
            shape = RoundedCornerShape(10.dp),
        ) {
            Text(stringResource(Res.string.browser_extract_to), maxLines = 1)
        }
        OutlinedButton(
            onClick = { app.extractSelected(tab) },
            enabled = hasListing && hasSelection,
            shape = RoundedCornerShape(10.dp),
        ) {
            Text(stringResource(Res.string.browser_extract_selected), maxLines = 1)
        }
        OutlinedButton(
            onClick = { app.testIntegrity(tab) },
            enabled = hasListing,
            shape = RoundedCornerShape(10.dp),
        ) {
            Icon(ZipIcons.ShieldCheck, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.browser_test_integrity), maxLines = 1)
        }
        OutlinedButton(
            onClick = { app.openCreateDialog() },
            shape = RoundedCornerShape(10.dp),
        ) {
            Icon(ZipIcons.Plus, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.browser_new_archive), maxLines = 1)
        }
        if (showSidebarToggle) {
            TextButton(onClick = { tab.sidebarExpanded = !tab.sidebarExpanded }) {
                Icon(ZipIcons.Sidebar, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.browser_toggle_tree), maxLines = 1)
            }
        }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        if (compact) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                buttonContent()
            }
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                buttonContent()
            }
        }
    }
}

@Composable
private fun NavigationAndFilterBar(tab: ArchiveTabState, widthClass: WidthClass) {
    val breadcrumbs = tab.breadcrumbs()
    val compact = widthClass == WidthClass.Compact
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
    ) {
        BreadcrumbStrip(tab, breadcrumbs, Modifier.weight(1f))
        FilterField(
            tab = tab,
            modifier = if (compact) Modifier.width(150.dp) else Modifier.widthIn(min = 180.dp, max = 280.dp),
        )
    }
}

@Composable
private fun BreadcrumbStrip(
    tab: ArchiveTabState,
    breadcrumbs: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = {
                val parts = tab.currentFolder.split('/').filter { it.isNotBlank() }
                tab.currentFolder = if (parts.size <= 1) "" else parts.dropLast(1).joinToString("/")
            },
            enabled = tab.currentFolder.isNotBlank(),
            modifier = Modifier.size(32.dp),
        ) {
            Icon(ZipIcons.ArrowUp, stringResource(Res.string.browser_up), Modifier.size(16.dp))
        }
        TextButton(onClick = { tab.currentFolder = ""; tab.filterQuery = "" }) {
            Text(stringResource(Res.string.browser_root), fontWeight = if (tab.currentFolder.isBlank()) FontWeight.SemiBold else FontWeight.Normal)
        }
        breadcrumbs.forEach { (segment, path) ->
            Icon(ZipIcons.ChevronRight, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { tab.currentFolder = path; tab.filterQuery = "" }) {
                Text(
                    segment,
                    fontWeight = if (path == tab.currentFolder) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun FilterField(tab: ArchiveTabState, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = tab.filterQuery,
        onValueChange = { tab.filterQuery = it },
        modifier = modifier,
        singleLine = true,
        placeholder = { Text(stringResource(Res.string.browser_filter_placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(ZipIcons.Search, null, Modifier.size(16.dp)) },
        trailingIcon = {
            if (tab.filterQuery.isNotEmpty()) {
                IconButton(onClick = { tab.filterQuery = "" }) {
                    Icon(ZipIcons.Close, stringResource(Res.string.browser_clear_filter), Modifier.size(16.dp))
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectionBanner(
    selectedCount: Int,
    selectedBytes: Long,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                stringResource(Res.string.browser_selected_summary, selectedCount, formatBytes(selectedBytes)),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
            TextButton(onClick = onSelectAll) { Text(stringResource(Res.string.browser_select_all)) }
            TextButton(onClick = onClear) { Text(stringResource(Res.string.browser_clear_selection)) }
        }
    }
}

private data class FlatTreeFolder(
    val node: GatewayTreeNode,
    val depth: Int,
    val hasSubfolders: Boolean,
)

@Composable
private fun FolderTreeSidebar(
    rootTree: GatewayTreeNode,
    currentFolder: String,
    onSelectFolder: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val expanded = remember(rootTree) { mutableStateMapOf<String, Boolean>().apply { put("", true) } }
    val flatFolders = remember(rootTree, expanded.toMap()) {
        val list = mutableListOf<FlatTreeFolder>()
        fun walk(node: GatewayTreeNode, depth: Int) {
            val childDirs = node.children.filter { it.isDirectory }
            for (child in childDirs) {
                val grandDirs = child.children.any { it.isDirectory }
                list += FlatTreeFolder(child, depth, grandDirs)
                if (expanded[child.fullPath] == true) {
                    walk(child, depth + 1)
                }
            }
        }
        walk(rootTree, 0)
        list
    }

    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surface) {
        LazyColumn(Modifier.fillMaxSize().padding(vertical = 6.dp)) {
            item(key = "__root__") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (currentFolder.isBlank()) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface)
                        .clickable { onSelectFolder("") }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(ZipIcons.Archive, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(Res.string.browser_all_files),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (currentFolder.isBlank()) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
            items(flatFolders, key = { it.node.fullPath }) { item ->
                val isSelected = item.node.fullPath == currentFolder
                val isOpen = expanded[item.node.fullPath] == true
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface)
                        .clickable { onSelectFolder(item.node.fullPath) }
                        .padding(start = (12 + item.depth * 14).dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.hasSubfolders) {
                        Icon(
                            if (isOpen) ZipIcons.ChevronDown else ZipIcons.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { expanded[item.node.fullPath] = !isOpen },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Spacer(Modifier.width(16.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Icon(ZipIcons.Folder, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        item.node.name,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun EntryTable(
    app: ZipExtractorState,
    tab: ArchiveTabState,
    widthClass: WidthClass,
    modifier: Modifier = Modifier,
) {
    val rows = tab.visibleRows()
    val allVisibleSelected = rows.isNotEmpty() && rows.all { it.fullPath in tab.selectedPaths }
    val compact = widthClass == WidthClass.Compact
    val showExtendedCols = widthClass == WidthClass.Expanded

    Column(modifier.fillMaxSize()) {
        // Table Header
        Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = allVisibleSelected,
                    onCheckedChange = { checked ->
                        if (checked) tab.selectAllVisible() else tab.clearSelection()
                    },
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.width(6.dp))
                SortHeaderCell(
                    label = stringResource(Res.string.browser_col_name),
                    column = SortColumn.NAME,
                    tab = tab,
                    modifier = Modifier.weight(1f),
                )
                SortHeaderCell(
                    label = stringResource(Res.string.browser_col_size),
                    column = SortColumn.SIZE,
                    tab = tab,
                    modifier = Modifier.width(if (compact) 78.dp else 90.dp),
                    alignEnd = true,
                )
                if (!compact) {
                    SortHeaderCell(
                        label = stringResource(Res.string.browser_col_compressed),
                        column = SortColumn.COMPRESSED,
                        tab = tab,
                        modifier = Modifier.width(96.dp),
                        alignEnd = true,
                    )
                    SortHeaderCell(
                        label = stringResource(Res.string.browser_col_ratio),
                        column = SortColumn.RATIO,
                        tab = tab,
                        modifier = Modifier.width(66.dp),
                        alignEnd = true,
                    )
                }
                if (showExtendedCols) {
                    SortHeaderCell(
                        label = stringResource(Res.string.browser_col_modified),
                        column = SortColumn.MODIFIED,
                        tab = tab,
                        modifier = Modifier.width(136.dp),
                        alignEnd = true,
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

        if (rows.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (tab.filterQuery.isNotBlank()) stringResource(Res.string.browser_no_matches, tab.filterQuery)
                    else stringResource(Res.string.browser_empty_folder),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(rows, key = { "${it.isDirectory}:${it.fullPath}" }) { row ->
                    val checked = row.fullPath in tab.selectedPaths
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface)
                            .clickable {
                                if (row.isDirectory) {
                                    tab.currentFolder = row.fullPath
                                    tab.filterQuery = ""
                                } else {
                                    tab.toggleSelect(row.fullPath)
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { tab.toggleSelect(row.fullPath) },
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            if (row.isDirectory) ZipIcons.Folder else ZipIcons.FileDoc,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (row.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    row.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (row.isDirectory) FontWeight.Medium else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (row.isEncrypted) {
                                    Icon(
                                        ZipIcons.Lock,
                                        contentDescription = stringResource(Res.string.browser_encrypted),
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                                if (row.isSymlink) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                    ) {
                                        Text(
                                            stringResource(Res.string.browser_symlink),
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                            }
                            if (compact) {
                                val meta = buildString {
                                    if (!row.isDirectory) {
                                        append(formatRatio(row.uncompressedSize, row.compressedSize))
                                    }
                                    row.lastModifiedEpochMs?.let { ts ->
                                        if (isNotEmpty()) append(" · ")
                                        append(formatEpochMillis(ts, app.language))
                                    }
                                }
                                if (meta.isNotEmpty()) {
                                    Text(
                                        meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Text(
                            if (row.isDirectory && row.uncompressedSize <= 0L) "—" else formatBytes(row.uncompressedSize),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.width(if (compact) 78.dp else 90.dp),
                        )
                        if (!compact) {
                            Text(
                                if (row.isDirectory && row.compressedSize <= 0L) "—" else formatBytes(row.compressedSize),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                modifier = Modifier.width(96.dp),
                            )
                            Text(
                                if (row.isDirectory) "—" else formatRatio(row.uncompressedSize, row.compressedSize),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                modifier = Modifier.width(66.dp),
                            )
                        }
                        if (showExtendedCols) {
                            Text(
                                row.lastModifiedEpochMs?.let { formatEpochMillis(it, app.language) } ?: "—",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                modifier = Modifier.width(136.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                }
            }
        }
    }
}

@Composable
private fun SortHeaderCell(
    label: String,
    column: SortColumn,
    tab: ArchiveTabState,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
) {
    val active = tab.sortColumn == column
    val arrow = if (!active) "" else if (tab.sortAscending) " ▲" else " ▼"
    Text(
        text = "$label$arrow",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clickable { tab.toggleSort(column) }
            .padding(vertical = 4.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BrowserStatusBar(listing: com.ks.zipextractor.archive.GatewayListing) {
    val filesCount = listing.entries.count { !it.isDirectory }
    val foldersCount = listing.entries.count { it.isDirectory }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(
                    Res.string.browser_status_summary,
                    filesCount,
                    foldersCount,
                    formatBytes(listing.totalUncompressedSize),
                    formatBytes(listing.totalCompressedSize),
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            StatusBadge(listing.formatId.uppercase())
            if (listing.volumeCount > 1) {
                StatusBadge(stringResource(Res.string.browser_multi_volume_badge, listing.volumeCount))
            }
            if (listing.isHeaderEncrypted) {
                StatusBadge(stringResource(Res.string.browser_header_encrypted_badge))
            } else if (listing.hasEncryptedEntries) {
                StatusBadge(stringResource(Res.string.browser_encrypted))
            }
        }
    }
}

@Composable
private fun StatusBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
