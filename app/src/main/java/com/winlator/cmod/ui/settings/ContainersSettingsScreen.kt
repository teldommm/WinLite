package com.winlator.cmod.ui.settings

import com.winlator.cmod.ui.theme.WinZSpinner
import com.winlator.cmod.R
import com.winlator.cmod.ui.uiStr
import com.winlator.cmod.ui.theme.tabularNumbers
import com.winlator.cmod.ui.theme.ThemedDialogScrollBody
import com.winlator.cmod.ui.theme.ThemedDialogTitle
import android.content.Intent
import android.widget.Toast
import com.winlator.cmod.ui.toast.WinToast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.appcompat.app.AppCompatActivity
import com.winlator.cmod.XServerDisplayActivity
import com.winlator.cmod.container.Container
import com.winlator.cmod.container.ContainerManager
import com.winlator.cmod.core.ContainerSessionGate
import com.winlator.cmod.core.FileUtils
import com.winlator.cmod.core.StringUtils
import com.winlator.cmod.ui.ThemedAlertHost
import com.winlator.cmod.ui.theme.controlAccentColor
import com.winlator.cmod.ui.theme.destructiveListColor
import com.winlator.cmod.ui.theme.ThemedDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.ArrayDeque
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.winlator.cmod.ui.theme.findActivity
import com.winlator.cmod.ui.theme.WinZShapes
import com.winlator.cmod.ui.theme.hairlineColor
import com.winlator.cmod.ui.theme.fitSingleLineLabels
import com.winlator.cmod.ui.theme.dividerColor
import com.winlator.cmod.ui.theme.TablerIcons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.itemsIndexed
import com.winlator.cmod.ui.theme.RevealOnEnter

// Containers list as a MainShell detail entry (replaces ContainersSettingsFragment). The
// container editor opens as another detail entry on top (onOpenEditor); when it closes and this
// screen is on top again, the list reloads (isTop), as the fragment's onResume used to.
@Composable
fun ContainersSettingsRoute(isTop: Boolean, onBack: () -> Unit, onOpenEditor: (Int?) -> Unit) {
    val activity = LocalContext.current.findActivity() as AppCompatActivity
    // Read up front (not from emptyList() + an effect): the list used to start empty, which put
    // the "No containers" state on screen for a frame before the real cards popped in.
    var containers by remember { mutableStateOf(ContainerManager(activity).containers.toList()) }
    var propertiesContainer by remember { mutableStateOf<Container?>(null) }
    val refresh = { containers = ContainerManager(activity).containers.toList() }

    LaunchedEffect(isTop) { if (isTop) refresh() }
    LifecycleResumeEffect(Unit) {
        if (isTop) refresh()
        onPauseOrDispose { }
    }

    ContainersSettingsScreen(
        containers = containers,
        propertiesContainer = propertiesContainer,
        onBack = onBack,
        onAdd = {
            propertiesContainer = null
            onOpenEditor(null)
        },
        onEdit = { id ->
            propertiesContainer = null
            onOpenEditor(id)
        },
        onProperties = { id -> propertiesContainer = ContainerManager(activity).getContainerById(id) },
        onDismissProperties = { propertiesContainer = null },
        onRun = { id ->
            activity.startActivity(Intent(activity, XServerDisplayActivity::class.java).putExtra("container_id", id))
        },
        onDuplicate = { id -> duplicateContainer(activity, id, refresh) },
        onRemove = { id -> removeContainer(activity, id, refresh) }
    )
}

private fun duplicateContainer(activity: AppCompatActivity, id: Int, refresh: () -> Unit) {
    val manager = ContainerManager(activity)
    val container = manager.getContainerById(id) ?: return
    ThemedAlertHost.confirm(
        activity,
        uiStr(R.string.ui_duplicate_container),
        uiStr(R.string.ui_a_copy_of_and_its_container_files_will_be, container.name),
        uiStr(R.string.duplicate),
        onConfirm = {
            manager.duplicateContainerAsync(container) {
                refresh()
                WinToast.show(activity, uiStr(R.string.ui_container_duplicated), Toast.LENGTH_SHORT)
            }
        }
    )
}

private fun removeContainer(activity: AppCompatActivity, id: Int, refresh: () -> Unit) {
    val manager = ContainerManager(activity)
    val container = manager.getContainerById(id) ?: return
    val shortcuts = manager.loadShortcuts().filter { it.container.id == id }
    val others = manager.containers.filter { it.id != id }

    fun doRemove() {
        manager.removeContainerAsync(container) {
            refresh()
            WinToast.show(activity, uiStr(R.string.ui_container_removed), Toast.LENGTH_SHORT)
        }
    }

    ThemedAlertHost.confirm(
        activity,
        uiStr(R.string.ui_remove_container),
        uiStr(R.string.ui_and_its_container_files_will_be_deleted, container.name),
        uiStr(R.string.remove),
        onConfirm = {
            // Games installed on shared drives (D:/Downloads, F:/...) survive the container;
            // only their shortcuts live in it. Offer to salvage them into another container
            // instead of silently deleting the library entries with it.
            if (shortcuts.isEmpty() || others.isEmpty()) {
                doRemove()
                return@confirm
            }
            ThemedAlertHost.choice(
                activity,
                uiStr(R.string.ui_container_has_games, container.name),
                uiStr(R.string.ui_move_games_before_removal, shortcuts.size),
                others.map { target ->
                    ThemedAlertHost.Option(target.name, Runnable {
                        val (moved, skipped) = com.winlator.cmod.container.ShortcutRelocation
                            .moveAll(container, target, activity)
                        when {
                            skipped == 0 -> WinToast.show(
                                activity,
                                uiStr(R.string.ui_games_moved_to, moved, target.name),
                                Toast.LENGTH_SHORT
                            )
                            else -> WinToast.show(
                                activity,
                                uiStr(R.string.ui_games_moved_some_skipped, moved, skipped, target.name),
                                Toast.LENGTH_LONG
                            )
                        }
                        doRemove()
                    })
                } + ThemedAlertHost.Option(uiStr(R.string.ui_delete_games_with_container), Runnable {
                    doRemove()
                }, destructive = true),
                filledOptions = true
            )
        },
        destructive = true
    )
}

@Composable
private fun ContainersSettingsScreen(
    containers: List<Container>,
    propertiesContainer: Container?,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Int) -> Unit,
    onProperties: (Int) -> Unit,
    onDismissProperties: () -> Unit,
    onRun: (Int) -> Unit,
    onDuplicate: (Int) -> Unit,
    onRemove: (Int) -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(uiStr(R.string.ui_containers)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(TablerIcons.ArrowLeft, uiStr(R.string.ui_back)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAdd,
                containerColor = controlAccentColor(),
                contentColor = androidx.compose.ui.graphics.Color.White
            ) { Icon(TablerIcons.Plus, uiStr(R.string.ui_new_container)) }
        }
    ) { padding ->
        if (containers.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        modifier = Modifier.size(74.dp),
                        shape = WinZShapes.ExtraLarge,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Box(contentAlignment = Alignment.Center) { Icon(TablerIcons.Server, null, modifier = Modifier.size(36.dp)) }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(uiStr(R.string.ui_no_containers), style = MaterialTheme.typography.titleLarge)
                    Text(uiStr(R.string.ui_create_a_windows_environment_for_your_gam), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            val revealed = remember { HashSet<String>() }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(containers, key = { _, c -> c.id }) { index, container ->
                    RevealOnEnter(container.id.toString(), index, revealed, Modifier.animateItem(fadeInSpec = null)) {
                        SettingsContainerCard(container, onEdit, onProperties, onRun, onDuplicate, onRemove)
                    }
                }
            }
        }
    }

    propertiesContainer?.let {
        ContainerPropertiesDialog(it, onDismissProperties)
    }
}

@Composable
private fun SettingsContainerCard(
    container: Container,
    onEdit: (Int) -> Unit,
    onProperties: (Int) -> Unit,
    onRun: (Int) -> Unit,
    onDuplicate: (Int) -> Unit,
    onRemove: (Int) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = WinZShapes.Medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, hairlineColor())
    ) {
        Column {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(Modifier.size(50.dp), shape = WinZShapes.Medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                    Box(contentAlignment = Alignment.Center) { Icon(TablerIcons.Server, null, modifier = Modifier.size(26.dp)) }
                }
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) {
                    Text(container.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(container.wineVersion, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Surface(
                    onClick = { onRun(container.id) },
                    modifier = Modifier.size(46.dp),
                    shape = WinZShapes.Medium,
                    color = controlAccentColor(),
                    contentColor = androidx.compose.ui.graphics.Color.White
                ) {
                    Box(contentAlignment = Alignment.Center) { Icon(TablerIcons.PlayerPlay, null) }
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                val edit = uiStr(R.string.ui_edit)
                val properties = uiStr(R.string.ui_properties)
                val more = uiStr(R.string.ui_more)
                val fit = fitSingleLineLabels(
                    listOf(edit, properties, more), MaterialTheme.typography.bodyLarge,
                    regularBudget = maxWidth - 123.dp,
                    compactBudget = maxWidth - 81.dp,
                    maxHeight = Dp.Infinity
                )
                val chrome = if (fit.compact) 27.dp else 41.dp
                val weights = fit.cellWeights(maxWidth, chrome)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    ActionButton(TablerIcons.Pencil, edit, fit.style, fit.compact, Modifier.weight(weights[0])) {
                        onEdit(container.id)
                    }
                    ActionButton(TablerIcons.InfoCircle, properties, fit.style, fit.compact, Modifier.weight(weights[1])) {
                        onProperties(container.id)
                    }
                    ContainerMoreButton(
                        label = more, labelStyle = fit.style, compact = fit.compact,
                        modifier = Modifier.weight(weights[2]),
                        onDuplicate = { onDuplicate(container.id) },
                        onRemove = { onRemove(container.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionButton(
    icon: ImageVector,
    label: String,
    labelStyle: TextStyle,
    compact: Boolean,
    modifier: Modifier,
    action: () -> Unit
) {
    Surface(
        onClick = action,
        modifier = modifier,
        color = Color.Transparent,
        shape = WinZShapes.Small
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = if (compact) 4.dp else 8.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, modifier = Modifier.size(if (compact) 16.dp else 19.dp))
            Spacer(Modifier.width(if (compact) 3.dp else 6.dp))
            Text(label, style = labelStyle, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun ContainerMoreButton(
    label: String,
    labelStyle: TextStyle,
    compact: Boolean,
    modifier: Modifier,
    onDuplicate: () -> Unit,
    onRemove: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        ActionButton(TablerIcons.DotsVertical, label, labelStyle, compact, Modifier.fillMaxWidth()) { expanded = true }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = WinZShapes.Medium,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            DropdownMenuItem(
                text = { Text(uiStr(R.string.duplicate)) },
                leadingIcon = { Icon(TablerIcons.Copy, null) },
                onClick = {
                    expanded = false
                    onDuplicate()
                }
            )
            DropdownMenuItem(
                text = { Text(uiStr(R.string.remove), color = destructiveListColor()) },
                leadingIcon = { Icon(TablerIcons.Trash, null, tint = destructiveListColor()) },
                onClick = {
                    expanded = false
                    onRemove()
                }
            )
        }
    }
}

@Composable
private fun ContainerPropertiesDialog(container: Container, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshKey by remember(container.id) { mutableIntStateOf(0) }
    var loading by remember(container.id) { mutableStateOf(true) }
    var clearing by remember(container.id) { mutableStateOf(false) }
    var driveSize by remember(container.id) { mutableStateOf(0L) }
    var cacheSize by remember(container.id) { mutableStateOf(0L) }
    var totalSize by remember(container.id) { mutableStateOf(0L) }

    val rootDir = container.rootDir
    val driveCDir = remember(container.id) { File(rootDir, ".wine/drive_c") }

    LaunchedEffect(container.id, refreshKey) {
        loading = true
        val sizes = withContext(Dispatchers.IO) {
            Triple(
                directorySize(driveCDir),
                (container.cacheDir?.let(::directorySize) ?: 0L) +
                    (container.wrapperPipelineCacheRoot?.let(::directorySize) ?: 0L),
                directorySize(rootDir)
            )
        }
        driveSize = sizes.first
        cacheSize = sizes.second
        totalSize = sizes.third
        loading = false
    }

    val storageSize = FileUtils.getInternalStorageSize().coerceAtLeast(1L)
    val usedPercent = ((totalSize.toDouble() / storageSize.toDouble()) * 100.0)
        .toInt()
        .coerceIn(0, 100)

    ThemedDialog(onDismissRequest = onDismiss) {
        ThemedDialogTitle(uiStr(R.string.ui_container_properties), leading = { Icon(TablerIcons.Database, null) })
        ThemedDialogScrollBody(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                container.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            HorizontalDivider(color = dividerColor())
            // Spinner -> values cross-fade (and the dialog eases to the new height) instead of swapping.
            AnimatedContent(
                targetState = loading,
                transitionSpec = {
                    fadeIn(tween(240, delayMillis = 60)) togetherWith fadeOut(tween(120)) using SizeTransform()
                },
                label = "containerStorage"
            ) { isLoading ->
            if (isLoading) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WinZSpinner(28.dp, 3.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(uiStr(R.string.ui_calculating_storage), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        StorageValue(uiStr(R.string.ui_drive_c), driveSize)
                        StorageValue(uiStr(R.string.ui_cache), cacheSize)
                        StorageValue(uiStr(R.string.ui_total), totalSize, emphasize = true)
                    }
                    Surface(
                        modifier = Modifier.size(90.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, hairlineColor())
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$usedPercent%", style = MaterialTheme.typography.headlineSmall.tabularNumbers(), fontWeight = FontWeight.SemiBold)
                                Text("storage", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onDismiss,
                colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                border = BorderStroke(1.dp, hairlineColor())
            ) { Text(uiStr(R.string.ui_close)) }
            Button(
                enabled = !clearing,
                onClick = {
                    if (!clearing) {
                        clearing = true
                        scope.launch {
                            val error = withContext(Dispatchers.IO) {
                                if (!ContainerSessionGate.edit(container.id)) {
                                    R.string.ui_clear_cache_busy
                                } else {
                                    try {
                                        if (container.clearCaches()) null else R.string.ui_clear_cache_failed
                                    } finally {
                                        ContainerSessionGate.edited(container.id)
                                    }
                                }
                            }
                            clearing = false
                            refreshKey++
                            if (error != null) WinToast.show(context, uiStr(error), Toast.LENGTH_SHORT)
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = controlAccentColor(), contentColor = androidx.compose.ui.graphics.Color.White)
            ) {
                if (clearing) {
                    WinZSpinner(16.dp, 2.dp, color = androidx.compose.ui.graphics.Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text(uiStr(R.string.ui_clearing))
                } else {
                    Text(uiStr(R.string.ui_clear_cache))
                }
            }
        }
    }
}

@Composable
private fun StorageValue(label: String, bytes: Long, emphasize: Boolean = false) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            StringUtils.formatBytes(bytes),
            style = if (emphasize) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            fontWeight = if (emphasize) FontWeight.Bold else FontWeight.SemiBold
        )
    }
}

private fun directorySize(root: File): Long {
    if (!root.exists()) return 0L
    if (root.isFile) return root.length().coerceAtLeast(0L)

    var total = 0L
    val stack = ArrayDeque<File>()
    stack.add(root)
    while (stack.isNotEmpty()) {
        val current = stack.removeLast()
        if (FileUtils.isSymlink(current)) continue
        val files = current.listFiles() ?: continue
        for (file in files) {
            if (file.isDirectory) {
                if (!FileUtils.isSymlink(file)) stack.add(file)
            } else {
                total += file.length().coerceAtLeast(0L)
            }
        }
    }
    return total
}
