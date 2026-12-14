package com.ks.zipextractor.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.MenuScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.ks.zipextractor.archive.RealArchiveGateway
import com.ks.zipextractor.resources.Res
import com.ks.zipextractor.resources.app_name
import com.ks.zipextractor.resources.browser_extract_selected
import com.ks.zipextractor.resources.browser_extract_smart
import com.ks.zipextractor.resources.browser_extract_to
import com.ks.zipextractor.resources.browser_test_integrity
import com.ks.zipextractor.resources.common_app_update_check_button
import com.ks.zipextractor.resources.common_settings
import com.ks.zipextractor.resources.home_create_archive
import com.ks.zipextractor.resources.home_open_archive
import com.ks.zipextractor.resources.menu_archive
import com.ks.zipextractor.resources.menu_close_tab
import com.ks.zipextractor.resources.menu_file
import com.ks.zipextractor.resources.menu_full_screen
import com.ks.zipextractor.resources.menu_help
import com.ks.zipextractor.resources.menu_help_site
import com.ks.zipextractor.resources.menu_minimize
import com.ks.zipextractor.resources.menu_open_recent
import com.ks.zipextractor.resources.menu_quit
import com.ks.zipextractor.resources.menu_view
import com.ks.zipextractor.resources.menu_window
import com.ks.zipextractor.resources.menu_zoom
import com.ks.zipextractor.settings.ThemeSetting
import com.ks.zipextractor.theme.ThemeModeSetting
import com.ks.zipextractor.ui.PlatformHost
import com.ks.zipextractor.ui.ProvideLanguage
import com.ks.zipextractor.ui.ZipExtractorApp
import com.ks.zipextractor.ui.ZipExtractorState
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource
import java.awt.Desktop
import java.awt.Dimension
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.URI
import javax.imageio.ImageIO
import javax.swing.JFileChooser

interface DesktopIntegration {
    fun applyTheme(window: java.awt.Window, dark: Boolean) {}
    fun onFileOpened(file: File) {}
}

class DesktopConfig(
    val systemLanguages: List<String>,
    val initialFiles: List<File> = emptyList(),
    val systemAppMenu: Boolean = false,
    val useMetaShortcuts: Boolean = false,
    val nativeFolderDialog: Boolean = false,
    val folderPicker: ((Frame?, String?, (File?) -> Unit) -> Unit)? = null,
    val multiFilePicker: ((Frame?, String?, Boolean, (List<File>) -> Unit) -> Unit)? = null,
    val saveFilePicker: ((Frame?, String, String, (File?) -> Unit) -> Unit)? = null,
    val integration: DesktopIntegration? = null,
    val ownMenuBar: Boolean = false,
)

/**
 * Incoming file requests from Finder "Open With", Windows Explorer double-click (`SingleInstance`),
 * or CLI arguments.
 */
object ExternalOpen {
    internal val requests = Channel<List<String>>(Channel.UNLIMITED)

    fun open(files: List<File>) {
        val paths = files.map { it.absolutePath }
        if (paths.isNotEmpty()) requests.trySend(paths)
    }
}

fun commandLineFiles(args: Array<String>): List<File> =
    args.filter { it.isNotBlank() && !it.startsWith("--") }.map(::File)

fun runDesktopApp(config: DesktopConfig) {
    ExternalOpen.open(config.initialFiles)
    application {
        val gateway = remember { RealArchiveGateway() }
        val settings = remember { PrefsSettingsStore() }
        val restored = remember { loadBounds(settings)?.let { clampToScreens(it, currentScreens()) } }
        val windowState = rememberWindowState(
            size = restored?.let { DpSize(it.width.dp, it.height.dp) } ?: DpSize(1080.dp, 700.dp),
            position = restored?.let { WindowPosition(it.x.dp, it.y.dp) } ?: WindowPosition.PlatformDefault,
            placement = if (restored?.maximized == true) WindowPlacement.Maximized else WindowPlacement.Floating,
        )
        val windowRef = remember { arrayOfNulls<Frame>(1) }
        val menusNow = remember { arrayOf<List<TopMenu>>(emptyList()) }
        val fullScreenMemory = remember { FullScreenMemory() }
        val theme = remember { ThemeModeSetting(settings) }
        val host = remember {
            DesktopHost(
                nativeFolderDialog = config.nativeFolderDialog,
                folderPicker = config.folderPicker,
                multiFilePicker = config.multiFilePicker,
                saveFilePicker = config.saveFilePicker,
                theme = theme,
                window = { windowRef[0] },
            )
        }
        val appHolder = remember { arrayOfNulls<ZipExtractorState>(1) }
        val updater = remember {
            desktopUpdater(settings) {
                appHolder[0]?.closeAllTabsOnExit()
            }
        }
        val app = remember {
            ZipExtractorState(gateway, host, settings, config.systemLanguages, updater).also {
                appHolder[0] = it
            }
        }

        val quit = {
            app.closeAllTabsOnExit()
            exitApplication()
        }
        // DEV automation only: what the state report shows of the menu bar and the theme in effect.
        val devMenuTitles = remember { mutableStateOf(emptyList<String>()) }
        val devDark = remember { mutableStateOf(false) }

        Window(
            onCloseRequest = quit,
            state = windowState,
            title = DesktopVariant.appName,
            icon = windowIcon,
            onPreviewKeyEvent = remember { windowShortcutHandler(config.ownMenuBar) { menusNow[0] } },
        ) {
            windowRef[0] = window

            // Wire OS DropTarget on the AWT window so Finder/Explorer drops work reliably.
            LaunchedEffect(window) {
                installFileDropTarget(
                    root = window,
                    onHoverChanged = { app.isDragHovering = it },
                    onFilesDropped = { files ->
                        app.handleDroppedPaths(files.map { it.absolutePath })
                        if (window.state == Frame.ICONIFIED) window.state = Frame.NORMAL
                        window.toFront()
                    },
                )
            }

            StateReport.target(DesktopVariant.isDev)?.let { file ->
                LaunchedEffect(Unit) {
                    val report = {
                        DevAutomation.state(
                            app,
                            devMenuTitles.value,
                            windowState.size.width.value.toInt(),
                            windowState.size.height.value.toInt(),
                            devDark.value,
                        )
                    }
                    combine(snapshotFlow { report() }, app.updates?.status ?: flowOf(null)) { _, _ -> report() }
                        .collect { StateReport.write(file, it) }
                }
            }

            DevAutomation.dir(DesktopVariant.isDev)?.let { dir ->
                LaunchedEffect(Unit) {
                    val hooks = DevAutomation.Hooks(
                        resize = { w, h ->
                            windowState.placement = WindowPlacement.Floating
                            windowState.size = DpSize(w.dp, h.dp)
                        },
                        quit = quit,
                    )
                    while (true) {
                        DevAutomation.pending(dir).forEach { cmd ->
                            val results = cmd.readLines().map { line ->
                                val name = line.substringBefore('|').trim().lowercase()
                                val result = if (name == "wait" || name == "wait-prompt") {
                                    val ms = line.substringAfter('|', "30000").trim().toLongOrNull() ?: 30_000L
                                    val reached = withTimeoutOrNull(ms) {
                                        snapshotFlow { if (name == "wait") DevAutomation.isIdle(app) else DevAutomation.hasPromptOrResult(app) }
                                            .first { it }
                                    }
                                    if (reached == null) "error: timeout" else "ok"
                                } else {
                                    DevAutomation.run(app, line, hooks)
                                }
                                delay(150)
                                "$result\t$line"
                            }
                            File(dir, cmd.name.removeSuffix(".cmd") + ".result").writeText(results.joinToString("\n", postfix = "\n"))
                            cmd.renameTo(File(dir, cmd.name.removeSuffix(".cmd") + ".done"))
                        }
                        delay(300)
                    }
                }
            }

            LaunchedEffect(Unit) {
                if (config.systemAppMenu && Desktop.isDesktopSupported()) {
                    val desktop = Desktop.getDesktop()
                    if (desktop.isSupported(Desktop.Action.APP_PREFERENCES)) {
                        desktop.setPreferencesHandler {
                            javax.swing.SwingUtilities.invokeLater { app.showSettings = true }
                        }
                    }
                }
            }

            LaunchedEffect(Unit) {
                ExternalOpen.requests.receiveAsFlow().collect { paths ->
                    app.openIncomingFiles(paths)
                    paths.forEach { p ->
                        val f = File(p)
                        if (f.isFile) config.integration?.onFileOpened(f)
                    }
                    if (window.state == Frame.ICONIFIED) window.state = Frame.NORMAL
                    window.toFront()
                }
            }

            // Enforce minimum 480x360 dp at every DPI scale and persist window bounds across restarts.
            LaunchedEffect(Unit) {
                val scale = { screenScale(window) }
                window.minimumSize = minimumPixels(scale()).let { Dimension(it.first, it.second) }
                snapshotFlow { Triple(windowState.placement, windowState.size, windowState.position) }.collect { (placement, size, position) ->
                    if (placement == WindowPlacement.Fullscreen || !size.isSpecified || !position.isSpecified) return@collect
                    if (placement == WindowPlacement.Floating) {
                        window.minimumSize = minimumPixels(scale()).let { Dimension(it.first, it.second) }
                        val least = atLeastMinimum(size, scale())
                        if (least != size) {
                            windowState.size = least
                            return@collect
                        }
                        fullScreenMemory.noteNormal(FrameAccess(window))
                    }
                    val maximized = placement == WindowPlacement.Maximized
                    val old = loadBounds(settings)
                    val b = if (maximized && old != null) old.copy(maximized = true)
                    else WindowBounds(position.x.value.toInt(), position.y.value.toInt(), size.width.value.toInt(), size.height.value.toInt(), maximized)
                    saveBounds(settings, b)
                }
            }

            LaunchedEffect(app.fullScreen) {
                if (app.fullScreen) fullScreenMemory.enter(windowState, FrameAccess(window))
                else {
                    fullScreenMemory.leave(windowState)
                    fullScreenMemory.settle(windowState, FrameAccess(window))
                }
            }

            LaunchedEffect(Unit) {
                snapshotFlow { windowState.placement }.collect { app.fullScreen = it == WindowPlacement.Fullscreen }
            }

            val darkScreen = theme.isDark(isSystemInDarkTheme())
            LaunchedEffect(darkScreen, theme.selected) {
                config.integration?.applyTheme(window, darkScreen)
                if (System.getProperty("os.name").startsWith("Mac")) {
                    window.rootPane.putClientProperty(
                        "apple.awt.windowAppearance",
                        if (theme.selected == "system") null
                        else if (darkScreen) "NSAppearanceNameDarkAqua" else "NSAppearanceNameAqua",
                    )
                }
            }

            ProvideLanguage(app.language) {
                val appName = stringResource(Res.string.app_name) + if (DesktopVariant.isDev) " DEV" else ""
                val activeName = app.activeTab?.displayName
                window.title = if (activeName != null) "$activeName — $appName" else appName
                val menus = appMenus(app, config, quit, window)
                menusNow[0] = menus
                SideEffect {
                    devMenuTitles.value = menus.map { it.label }
                    devDark.value = darkScreen
                }
                if (!config.ownMenuBar) NativeMenuBar(menus)
                Column {
                    if (config.ownMenuBar && !app.fullScreen) {
                        AppMenuBar(menus, menuBarPalette(darkScreen))
                    }
                    Box(Modifier.weight(1f)) {
                        ZipExtractorApp(app)
                    }
                }
            }
        }
    }
}

@Composable
private fun appMenus(app: ZipExtractorState, config: DesktopConfig, quit: () -> Unit, window: Frame): List<TopMenu> {
    fun shortcut(key: Key, shift: Boolean = false) =
        if (config.useMetaShortcuts) MenuShortcut(key, meta = true, shift = shift)
        else MenuShortcut(key, ctrl = true, shift = shift)

    val activeTab = app.activeTab
    val hasArchive = activeTab?.listing != null

    val recentChildren: List<MenuNode> = app.recentArchives.map { item ->
        MenuItemNode(item.name, enabled = item.exists) { app.openArchive(item.path) }
    }

    val file = buildList {
        add(MenuItemNode(stringResource(Res.string.home_open_archive), shortcut = shortcut(Key.O), onClick = app::pickAndOpenArchive))
        add(MenuItemNode(stringResource(Res.string.home_create_archive), shortcut = shortcut(Key.N), onClick = { app.openCreateDialog() }))
        if (recentChildren.isNotEmpty()) {
            add(MenuItemNode(stringResource(Res.string.menu_open_recent), children = recentChildren))
        }
        add(MenuSeparator)
        add(MenuItemNode(
            stringResource(Res.string.menu_close_tab),
            enabled = activeTab != null,
            shortcut = shortcut(Key.W),
            onClick = { activeTab?.let { app.closeTab(it.id) } },
        ))
        if (!config.systemAppMenu) {
            add(MenuItemNode(stringResource(Res.string.common_settings), shortcut = shortcut(Key.Comma), onClick = { app.showSettings = true }))
            add(MenuSeparator)
            add(MenuItemNode(stringResource(Res.string.menu_quit), shortcut = shortcut(Key.Q), onClick = quit))
        }
    }

    val archive = listOf(
        MenuItemNode(
            stringResource(Res.string.browser_extract_smart),
            enabled = hasArchive,
            shortcut = shortcut(Key.E),
            onClick = { activeTab?.let(app::extractSmart) },
        ),
        MenuItemNode(
            stringResource(Res.string.browser_extract_to),
            enabled = hasArchive,
            shortcut = shortcut(Key.E, shift = true),
            onClick = { activeTab?.let(app::extractTo) },
        ),
        MenuItemNode(
            stringResource(Res.string.browser_extract_selected),
            enabled = activeTab != null && activeTab.selectedPaths.isNotEmpty(),
            onClick = { activeTab?.let(app::extractSelected) },
        ),
        MenuSeparator,
        MenuItemNode(
            stringResource(Res.string.browser_test_integrity),
            enabled = hasArchive,
            shortcut = shortcut(Key.T),
            onClick = { activeTab?.let { app.testIntegrity(it) } },
        ),
    )

    val view = listOf(
        MenuItemNode(
            stringResource(Res.string.menu_full_screen),
            shortcut = if (config.useMetaShortcuts) MenuShortcut(Key.F, meta = true, ctrl = true) else MenuShortcut(Key.F11),
            onClick = { app.fullScreen = !app.fullScreen },
        ),
    )

    val windowMenu = if (config.systemAppMenu) {
        listOf(
            MenuItemNode(stringResource(Res.string.menu_minimize), shortcut = shortcut(Key.M), onClick = { window.state = Frame.ICONIFIED }),
            MenuItemNode(stringResource(Res.string.menu_zoom), onClick = {
                window.extendedState = if (window.extendedState and Frame.MAXIMIZED_BOTH != 0) Frame.NORMAL else Frame.MAXIMIZED_BOTH
            }),
        )
    } else {
        null
    }

    val updates = app.updates
    val help = buildList {
        if (updates != null) {
            add(MenuItemNode(stringResource(Res.string.common_app_update_check_button)) {
                app.showSettings = true
                app.showUpdatesInSettings = true
                updates.checkNow()
            })
        }
        add(MenuItemNode(stringResource(Res.string.menu_help_site)) {
            runCatching { Desktop.getDesktop().browse(URI(HELP_URL)) }
        })
    }

    return listOfNotNull(
        TopMenu(stringResource(Res.string.menu_file), true, file),
        TopMenu(stringResource(Res.string.menu_archive), hasArchive, archive),
        TopMenu(stringResource(Res.string.menu_view), true, view),
        windowMenu?.let { TopMenu(stringResource(Res.string.menu_window), true, it) },
        TopMenu(stringResource(Res.string.menu_help), true, help),
    )
}

@Composable
private fun FrameWindowScope.NativeMenuBar(menus: List<TopMenu>) {
    MenuBar {
        menus.forEach { top -> Menu(top.label, enabled = top.enabled) { nativeItems(top.items) } }
    }
}

@Composable
private fun MenuScope.nativeItems(items: List<MenuNode>) {
    items.forEach { node ->
        when (node) {
            MenuSeparator -> Separator()
            is MenuItemNode -> when {
                node.children != null -> Menu(node.label, enabled = node.enabled) { nativeItems(node.children) }
                node.checked != null -> CheckboxItem(node.label, checked = node.checked, enabled = node.enabled, onCheckedChange = { node.onClick() })
                else -> Item(node.label, enabled = node.enabled, shortcut = node.shortcut?.toKeyShortcut(), onClick = node.onClick)
            }
        }
    }
}

private val windowIcon: Painter? by lazy {
    val resName = if (DesktopVariant.isDev) "/zipextractor-icon-dev.png" else "/zipextractor-icon.png"
    runCatching {
        val stream = DesktopConfig::class.java.getResourceAsStream(resName) ?: return@runCatching null
        val image = stream.use { ImageIO.read(it) }
        BitmapPainter(image.toComposeImageBitmap())
    }.getOrNull()
}

private const val HELP_URL = "https://github.com/kumasumit/ks-zipextractor"

private class DesktopHost(
    private val nativeFolderDialog: Boolean,
    private val folderPicker: ((Frame?, String?, (File?) -> Unit) -> Unit)?,
    private val multiFilePicker: ((Frame?, String?, Boolean, (List<File>) -> Unit) -> Unit)?,
    private val saveFilePicker: ((Frame?, String, String, (File?) -> Unit) -> Unit)?,
    override val theme: ThemeSetting,
    private val window: () -> Frame?,
) : PlatformHost {
    override val isDev: Boolean = DesktopVariant.isDev

    override fun pickArchiveToOpen(onPicked: (String?) -> Unit) {
        val picker = multiFilePicker
        if (picker != null) {
            picker(window(), null, false) { files -> onPicked(files.firstOrNull()?.absolutePath) }
            return
        }
        val dialog = FileDialog(window(), null as String?, FileDialog.LOAD)
        dialog.isVisible = true
        val file = dialog.file?.let { File(dialog.directory, it) }
        onPicked(file?.absolutePath)
    }

    override fun pickExtractDestination(suggestedDir: String?, onPicked: (String?) -> Unit) {
        val picker = folderPicker
        if (picker != null) {
            picker(window(), suggestedDir) { chosen -> onPicked(chosen?.absolutePath) }
            return
        }
        onPicked(chooseFolderSwingOrMac(suggestedDir)?.absolutePath)
    }

    override fun pickCreateInputsFiles(onPicked: (List<String>) -> Unit) {
        val picker = multiFilePicker
        if (picker != null) {
            picker(window(), null, true) { files -> onPicked(files.map { it.absolutePath }) }
            return
        }
        val dialog = FileDialog(window(), null as String?, FileDialog.LOAD)
        dialog.isMultipleMode = true
        dialog.isVisible = true
        val selected = dialog.files.orEmpty().map { it.absolutePath }
        onPicked(selected)
    }

    override fun pickCreateInputFolder(onPicked: (String?) -> Unit) {
        pickExtractDestination(null, onPicked)
    }

    override fun pickCreateOutputFile(suggestedPath: String, formatExtension: String, onPicked: (String?) -> Unit) {
        val picker = saveFilePicker
        if (picker != null) {
            picker(window(), suggestedPath, formatExtension) { chosen -> onPicked(chosen?.absolutePath) }
            return
        }
        val suggestedFile = File(suggestedPath)
        val dialog = FileDialog(window(), null as String?, FileDialog.SAVE)
        suggestedFile.parentFile?.takeIf { it.isDirectory }?.let { dialog.directory = it.absolutePath }
        dialog.file = suggestedFile.name
        dialog.isVisible = true
        val chosen = dialog.file?.let { File(dialog.directory, it) }
        onPicked(chosen?.absolutePath)
    }

    private fun chooseFolderSwingOrMac(suggestedDir: String?): File? {
        if (nativeFolderDialog) {
            System.setProperty("apple.awt.fileDialogForDirectories", "true")
            try {
                val dialog = FileDialog(window(), null as String?, FileDialog.LOAD)
                suggestedDir?.let { File(it).takeIf(File::isDirectory) }?.let { dialog.directory = it.absolutePath }
                dialog.isVisible = true
                val name = dialog.file ?: return null
                return File(dialog.directory, name)
            } finally {
                System.setProperty("apple.awt.fileDialogForDirectories", "false")
            }
        }
        val chooser = JFileChooser(suggestedDir).apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY }
        return if (chooser.showOpenDialog(window()) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
    }

    override fun openFolderInSystem(path: String) {
        val target = File(path).let { if (it.isFile) it.parentFile else it } ?: return
        runCatching { Desktop.getDesktop().open(target) }
    }

    override fun shortenPath(path: String): String {
        if (path.isBlank()) return ""
        return shortLocation(File(path, "x"))
    }
}
