package com.ks.zipextractor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ks.zipextractor.resources.Res
import com.ks.zipextractor.resources.common_settings
import com.ks.zipextractor.resources.home_tab
import com.ks.zipextractor.resources.menu_close_tab
import org.jetbrains.compose.resources.stringResource

/** Single-window multi-tab application shell. */
@Composable
fun ZipExtractorApp(app: ZipExtractorState) {
    ProvideLanguage(app.language) {
        val dark = app.host.theme.isDark(isSystemInDarkTheme())
        ZipExtractorTheme(dark) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize()) {
                    TopTabBar(app)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        val active = app.activeTab
                        if (active == null) {
                            HomeScreen(app)
                        } else {
                            BrowserScreen(app, active)
                        }
                    }
                }
                app.createDialog?.let { dlg -> CreateArchiveDialog(app, dlg) }
                OperationDialogs(app)
                if (app.showSettings) SettingsDialog(app)
            }
        }
    }
}

@Composable
private fun TopTabBar(app: ZipExtractorState) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val homeSelected = app.activeTabId == null
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (homeSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    border = if (homeSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)) else null,
                    modifier = Modifier.clickable { app.selectHome() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            ZipIcons.Home,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = if (homeSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(Res.string.home_tab),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (homeSelected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }

                app.tabs.forEach { tab ->
                    val selected = app.activeTabId == tab.id
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)) else null,
                        modifier = Modifier
                            .widthIn(max = 220.dp)
                            .clickable { app.selectTab(tab.id) },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (tab.listing?.isHeaderEncrypted == true || tab.listing?.hasEncryptedEntries == true) {
                                Icon(
                                    ZipIcons.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                                Spacer(Modifier.width(5.dp))
                            }
                            Text(
                                tab.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(Modifier.width(4.dp))
                            IconButton(
                                onClick = { app.closeTab(tab.id) },
                                modifier = Modifier.size(24.dp),
                            ) {
                                Icon(
                                    ZipIcons.Close,
                                    contentDescription = stringResource(Res.string.menu_close_tab),
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            // Settings icon always sits in its own dedicated right slot so tabs never overlap it.
            IconButton(onClick = { app.showSettings = true }, modifier = Modifier.size(36.dp)) {
                Icon(
                    ZipIcons.Settings,
                    contentDescription = stringResource(Res.string.common_settings),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
