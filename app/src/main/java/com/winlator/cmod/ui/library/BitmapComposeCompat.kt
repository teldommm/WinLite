package com.winlator.cmod.ui.library

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.winlator.cmod.ui.KeepLandscapeChromeHidden
import com.winlator.cmod.ui.ShellChrome
import com.winlator.cmod.ui.shell.LandscapeStatusCluster
import com.winlator.cmod.MainActivity
import com.winlator.cmod.R
import com.winlator.cmod.ui.theme.controlAccentColor
import com.winlator.cmod.ui.theme.destructiveListColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.asImageBitmap as composeAsImageBitmap
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import com.winlator.cmod.ui.theme.WinZShapes
import com.winlator.cmod.ui.theme.hairlineColor
import com.winlator.cmod.ui.theme.dividerColor
import androidx.compose.animation.animateColorAsState
import com.winlator.cmod.ui.theme.FadeInOnShow
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import com.winlator.cmod.ui.theme.SlidingPillHost
import com.winlator.cmod.ui.theme.SlidingPillState
import com.winlator.cmod.ui.theme.WinZMotion
import com.winlator.cmod.ui.theme.rememberSlidingPillState
import com.winlator.cmod.ui.theme.slidingPillTarget
import com.winlator.cmod.ui.theme.TablerIcons
import com.winlator.cmod.ui.theme.DialogSystemBarsPolicy

internal fun Bitmap.asImageBitmap(): ImageBitmap = this.composeAsImageBitmap()

@Composable
internal fun LibraryRoot(
    items: List<LibraryItem>,
    grid: Boolean,
    query: String,
    selectedShortcutPath: MutableState<String?>,
    cb: LibraryCallbacks
) {
    var filterName by rememberSaveable { mutableStateOf(LibraryFilter.All.name) }
    val filter = LibraryFilter.valueOf(filterName)
    val chipPill = rememberSlidingPillState()
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val visible = remember(items, filter, query) {
        val source = when (filter) {
            LibraryFilter.All -> items
            LibraryFilter.Favorites -> items.filter { it.favorite }
            LibraryFilter.Recent -> items.sortedByDescending { it.lastRunAt }
        }
        if (query.isBlank()) source else source.filter { it.name.contains(query, true) }
    }
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val activity = LocalContext.current as? MainActivity
    val selection = visible.firstOrNull { it.shortcutPath == selectedShortcutPath.value } ?: visible.firstOrNull()
    val bottomPadding = if (landscape) 14.dp else ShellChrome.PortraitNavClearance

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 14.dp)) {
        if (landscape) {
            LibraryLandscapeHeader(activity, grid, query, cb)
        } else {
            LibraryPortraitHeader(activity, grid, query, cb)
        }
        LibraryFilterChips(filter, chipPill, { filterName = it.name }, Modifier.padding(vertical = 8.dp))
        if (visible.isEmpty()) {
            if (query.isNotBlank() || (filter != LibraryFilter.All && items.isNotEmpty())) {
                FadeInOnShow {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            if (query.isNotBlank()) stringResource(R.string.ui_no_games_match_search) else stringResource(R.string.ui_no_games_in_section),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Surface(
                        onClick = cb::onOpenFileManager,
                        modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
                        shape = WinZShapes.ExtraLarge,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, hairlineColor())
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                modifier = Modifier.size(72.dp),
                                shape = WinZShapes.ExtraLarge,
                                color = controlAccentColor(),
                                contentColor = Color.White
                            ) {
                                Box(contentAlignment = Alignment.Center) { Icon(TablerIcons.Plus, null, modifier = Modifier.size(34.dp)) }
                            }
                            Spacer(Modifier.height(16.dp))
                            Text(stringResource(R.string.ui_add_games), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.ui_my_games), style = MaterialTheme.typography.titleMedium)
                Text(
                    pluralStringResource(R.plurals.ui_library_game_count, visible.size, visible.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            var previousLandscape by remember { mutableStateOf(landscape) }
            val rotationAlpha = remember { Animatable(1f) }
            LaunchedEffect(landscape) {
                if (landscape != previousLandscape) {
                    previousLandscape = landscape
                    rotationAlpha.snapTo(.8f)
                    rotationAlpha.animateTo(1f, tween(180))
                }
            }
            val gamesModifier = Modifier.weight(1f).graphicsLayer { alpha = rotationAlpha.value }
            if (grid && selection != null) {
                if (landscape || visible.size > 1) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(172.dp),
                        state = gridState,
                        modifier = gamesModifier,
                        contentPadding = PaddingValues(bottom = bottomPadding),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(visible, key = { it.id }) { item ->
                            GridArtworkCard(item, cb, Modifier.animateItem())
                        }
                    }
                } else {
                    Column(gamesModifier.verticalScroll(rememberScrollState()).padding(bottom = bottomPadding)) {
                        LibraryPreviewCard(selection, cb, bannerHeight = 155.dp)
                    }
                }
            } else {
                val selectionPosition = if (landscape && selection != null) {
                    val selectedIndex = remember(visible, selection.id) {
                        visible.indexOfFirst { it.id == selection.id }
                    }
                    key(filter, query) {
                        animateFloatAsState(
                            targetValue = selectedIndex.toFloat(),
                            animationSpec = WinZMotion.selection(),
                            label = "librarySelectionPosition"
                        )
                    }
                } else null
                Row(gamesModifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(if (landscape) .38f else 1f),
                        contentPadding = PaddingValues(bottom = bottomPadding),
                        verticalArrangement = Arrangement.spacedBy(LibraryRowSpacing)
                    ) {
                        itemsIndexed(visible, key = { _, item -> item.id }) { index, item ->
                            CompactArtworkCard(
                                item = item,
                                cb = cb,
                                modifier = Modifier.animateItem(),
                                showPlay = !landscape,
                                selected = landscape && item.id == selection?.id,
                                index = index,
                                hasNextRow = index < visible.lastIndex,
                                selectionPosition = selectionPosition,
                                onClick = {
                                    if (landscape) cb.onPreviewSelected(item.shortcutPath)
                                    else cb.onOpen(item.shortcutPath)
                                }
                            )
                        }
                    }
                    if (landscape && selection != null) {
                        BoxWithConstraints(Modifier.weight(.62f).padding(bottom = bottomPadding)) {
                            // A wide tablet can show a 16:9 banner. Leave room beneath it for
                            // the game title, runtime and both actions on shorter displays.
                            val bannerWidth = (maxWidth - 16.dp).coerceAtLeast(0.dp)
                            val bannerHeight = minOf(bannerWidth * (9f / 16f), (maxHeight - 136.dp).coerceAtLeast(72.dp))
                            AnimatedContent(
                                targetState = selection,
                                contentKey = { it.id },
                                transitionSpec = { fadeIn(tween(170)) togetherWith fadeOut(tween(90)) },
                                label = "libraryPreview"
                            ) { item ->
                                Column(Modifier.verticalScroll(rememberScrollState())) {
                                    LibraryPreviewCard(
                                        item, cb, bannerHeight,
                                        offlineIconSize = (bannerHeight * 0.36f).coerceIn(40.dp, 144.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val LIBRARY_CHIP_SPACING = 8.dp
private val LibraryHeaderActionWidth = 54.dp
private const val LIBRARY_HEADER_FADE_IN_MS = 170
private const val LIBRARY_HEADER_FADE_OUT_MS = 90

@Composable
private fun LibraryLandscapeHeader(activity: MainActivity?, grid: Boolean, query: String, cb: LibraryCallbacks) {
    KeepLandscapeChromeHidden(activity)
    val compact = ShellChrome.isCompactLandscape()
    val centerReserve = ShellChrome.landscapeStatusWidth(compact) / 2 + ShellChrome.LandscapeChromeGap
    BoxWithConstraints(Modifier.fillMaxWidth().height(ShellChrome.LandscapeHeaderHeight)) {
        val actionsWidth = maxOf(0.dp, maxWidth / 2 - centerReserve)
        LandscapeStatusCluster(Modifier.align(Alignment.Center))
        LibraryHeaderActions(
            activity, grid, query, cb,
            modifier = Modifier.align(Alignment.CenterEnd).width(actionsWidth).height(ShellChrome.LandscapeHeaderHeight),
            actionSize = minOf(LibraryHeaderActionWidth, actionsWidth / 5)
        )
    }
}

@Composable
private fun LibraryPortraitHeader(activity: MainActivity?, grid: Boolean, query: String, cb: LibraryCallbacks) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(ShellChrome.PortraitHeaderHeight)) {
        val actionsWidth = (maxWidth - 98.dp).coerceAtLeast(0.dp)
        LibraryHeaderActions(
            activity, grid, query, cb,
            modifier = Modifier.fillMaxSize(),
            actionSize = minOf(LibraryHeaderActionWidth, actionsWidth / 5),
            showTitle = true
        )
    }
}

@Composable
private fun LibraryHeaderActions(
    activity: MainActivity?,
    grid: Boolean,
    query: String,
    cb: LibraryCallbacks,
    modifier: Modifier,
    actionSize: Dp,
    showTitle: Boolean = false
) {
    var searchActive by LocalLibrarySearchActive.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val transition = updateTransition(searchActive, label = "libraryHeader")
    transition.AnimatedContent(
        modifier = modifier,
        contentAlignment = Alignment.CenterEnd,
        transitionSpec = {
            fadeIn(tween(LIBRARY_HEADER_FADE_IN_MS)) togetherWith fadeOut(tween(LIBRARY_HEADER_FADE_OUT_MS))
        }
    ) { searching ->
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (searching) {
                LibraryTopIcon(TablerIcons.ArrowLeft, stringResource(R.string.ui_close_search), actionSize) {
                    searchActive = false
                    keyboard?.hide()
                    focusManager.clearFocus()
                    cb.onSearchQueryChanged("")
                }
                LibrarySearchField(
                    query,
                    cb::onSearchQueryChanged,
                    active = searchActive,
                    focusOnOpen = searchActive && transition.currentState && !transition.isRunning,
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
            } else {
                if (showTitle) {
                    Text(
                        stringResource(R.string.ui_library),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                LibraryTopIcon(TablerIcons.Search, stringResource(R.string.ui_search), actionSize) { searchActive = true }
                LibraryTopIcon(
                    if (grid) TablerIcons.LayoutList else TablerIcons.LayoutGrid,
                    stringResource(if (grid) R.string.ui_list_view else R.string.ui_grid_view),
                    actionSize
                ) { cb.onGridViewChanged(!grid) }
                LibrarySteamButton(actionSize)
                LibraryTopIcon(TablerIcons.Plus, stringResource(R.string.ui_add_games), actionSize, cb::onOpenFileManager)
                LibraryOrientationMenu(activity, actionSize)
            }
        }
    }
}

// Opens the Steam store/manager (SteamActivity); hidden while Steam is switched off in Steam settings.
@Composable
private fun LibrarySteamButton(actionSize: Dp) {
    val context = androidx.compose.ui.platform.LocalContext.current
    if (!com.winlator.cmod.steam.SteamSettings.enabled(context)) return
    LibraryTopIcon(TablerIcons.BrandSteam, "Steam", actionSize) {
        context.startActivity(android.content.Intent(context, com.winlator.cmod.steam.SteamActivity::class.java))
    }
}

@Composable
private fun LibraryOrientationMenu(activity: MainActivity?, actionSize: Dp) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        LibraryTopIcon(TablerIcons.DotsVertical, stringResource(R.string.ui_more_options), actionSize) { expanded = true }
        LibraryOrientationDropdown(activity, expanded) { expanded = false }
    }
}

@Composable
private fun LibraryOrientationDropdown(activity: MainActivity?, expanded: Boolean, onDismiss: () -> Unit) {
    var orientationRevision by remember { mutableStateOf(0) }
    val orientationState = remember(activity, orientationRevision) {
        Triple(
            activity?.isOrientationLocked ?: false,
            activity?.isVerticalModeEnabled ?: false,
            activity?.isHorizontalModeEnabled ?: false
        )
    }
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = WinZShapes.Medium,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        OrientationToggleMenuItem(stringResource(R.string.ui_lock_orientation), orientationState.first) {
            activity?.toggleOrientationLock()
            orientationRevision++
        }
        OrientationToggleMenuItem(stringResource(R.string.ui_vertical_mode), orientationState.second) {
            activity?.toggleVerticalMode()
            orientationRevision++
        }
        OrientationToggleMenuItem(stringResource(R.string.ui_horizontal_mode), orientationState.third) {
            activity?.toggleHorizontalMode()
            orientationRevision++
        }
    }
}

@Composable
private fun OrientationToggleMenuItem(label: String, checked: Boolean, onClick: () -> Unit) {
    val accent = controlAccentColor()
    DropdownMenuItem(
        text = {
            Text(
                label,
                color = if (checked) accent else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal
            )
        },
        trailingIcon = { if (checked) Icon(TablerIcons.Check, null, tint = accent) },
        onClick = onClick
    )
}

@Composable
// description: read by TalkBack (these buttons have no visible label).
private fun LibraryTopIcon(icon: ImageVector, description: String, size: Dp, click: () -> Unit) {
    Box(
        Modifier.size(width = size, height = 48.dp)
            .padding(horizontal = if (size >= LibraryHeaderActionWidth) 3.dp else 0.dp)
            .clip(WinZShapes.Medium)
            .clickable(onClick = click),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, tint = MaterialTheme.colorScheme.onBackground.copy(alpha = .68f), modifier = Modifier.size(23.dp))
    }
}

// Fill of small controls that sit over the content: the selected All / Favorites / Recent chip and
// the back arrow of the game page. It used to be the opaque surfaceVariant, a dark slab (near-black on
// AMOLED) that hid whatever is behind it, e.g. the artwork. Now a translucent tint of the text colour
// - light on the dark themes, dark on White - so the backdrop shows through. Raise the alphas for a
// stronger highlight; both controls follow.
@Composable
internal fun translucentControlFill(): Color {
    val light = MaterialTheme.colorScheme.background.luminance() > .65f
    return MaterialTheme.colorScheme.onSurface.copy(alpha = if (light) 0.06f else 0.10f)
}

// Shown text of a filter; the enum name stays the saved state (rememberSaveable).
@Composable
internal fun libraryFilterLabel(filter: LibraryFilter): String = when (filter) {
    LibraryFilter.All -> stringResource(R.string.ui_filter_all)
    LibraryFilter.Favorites -> stringResource(R.string.ui_filter_favorites)
    LibraryFilter.Recent -> stringResource(R.string.ui_filter_recent)
}

// All / Favorites / Recent: one translucent pill slides between the chips (SlidingPillHost); the
// chips themselves stay transparent and only cross-fade their text colour.
// Corner radius of the pill = WinZShapes.Medium (same 14dp as the landscape nav / status cards).
private val LIBRARY_CHIP_PILL_RADIUS = 14.dp

@Composable
private fun LibraryFilterChips(
    filter: LibraryFilter,
    pill: SlidingPillState,
    onFilter: (LibraryFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    SlidingPillHost(
        state = pill,
        selectedKey = filter,
        color = translucentControlFill(),
        cornerRadius = LIBRARY_CHIP_PILL_RADIUS,
        modifier = modifier
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(LIBRARY_CHIP_SPACING)) {
            LibraryFilter.values().forEach { option ->
                LibraryFilterChip(pill, option, libraryFilterLabel(option), option == filter) { onFilter(option) }
            }
        }
    }
}

@Composable
private fun LibraryFilterChip(pill: SlidingPillState, key: LibraryFilter, label: String, selected: Boolean, click: () -> Unit) {
    val content by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(WinZMotion.DurationSelectionTint),
        label = "libraryChipTint"
    )
    val outline by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .55f) else hairlineColor(),
        animationSpec = tween(WinZMotion.DurationSelectionTint),
        label = "libraryChipOutline"
    )
    Surface(
        onClick = click,
        shape = WinZShapes.Medium,
        color = Color.Transparent,
        contentColor = content,
        border = BorderStroke(1.dp, outline)
    ) {
        // The target sits on the content, not on the Surface's modifier: a clickable Surface pads
        // itself up to the 48dp touch target OUTSIDE its border, so a target on the Surface would
        // make the pill taller than the outlined chip.
        Box(Modifier.slidingPillTarget(pill, key)) {
            Text(label, Modifier.padding(horizontal = 15.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
        }
    }
}

private val LibraryRowHeight = 92.dp
private val LibraryRowSpacing = 6.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactArtworkCard(
    item: LibraryItem,
    cb: LibraryCallbacks,
    modifier: Modifier,
    showPlay: Boolean,
    selected: Boolean,
    index: Int,
    hasNextRow: Boolean,
    selectionPosition: State<Float>?,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val outline = hairlineColor()
    val selectionDecoration = if (selectionPosition != null) {
        Modifier.libraryRowSelection(
            index, hasNextRow, selectionPosition, colors.surface, colors.surfaceVariant,
            outline, colors.primary.copy(alpha = .55f)
        )
    } else Modifier
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(selectionDecoration)
            .clip(WinZShapes.Medium)
            .semantics { this.selected = selected }
            .combinedClickable(
                onClick = onClick,
                onLongClick = { cb.onAction(item.shortcutPath, LibraryComposeHost.ACTION_SETTINGS) }
            ),
        shape = WinZShapes.Medium,
        color = if (selectionPosition == null) colors.surface else Color.Transparent,
        contentColor = colors.onSurface,
        border = if (selectionPosition == null) BorderStroke(1.dp, outline) else null
    ) {
        Row(
            Modifier.fillMaxWidth().height(LibraryRowHeight)
                .padding(start = 14.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LibraryAvatar(
                item, cb,
                Modifier.size(68.dp).clip(WinZShapes.Small)
            )
            Spacer(Modifier.width(13.dp))
            LibraryGameLabels(item, Modifier.weight(1f), listRow = true)
            if (showPlay) PlayCompat(item, cb)
            MenuButtonCompat(item, cb)
        }
    }
}

// Each row draws its slice of the moving highlight behind its content, including the gap below it.
private fun Modifier.libraryRowSelection(
    index: Int,
    hasNextRow: Boolean,
    position: State<Float>,
    cardFill: Color,
    selectedFill: Color,
    outline: Color,
    selectedOutline: Color
): Modifier = drawBehind {
    val radius = WinZShapes.Medium.topStart.toPx(size, this)
    val stroke = 1.dp.toPx()
    val inset = Offset(stroke / 2f, stroke / 2f)
    val borderSize = Size(size.width - stroke, size.height - stroke)
    val borderRadius = CornerRadius((radius - stroke / 2f).coerceAtLeast(0f))
    drawRoundRect(cardFill, cornerRadius = CornerRadius(radius))
    drawRoundRect(outline, inset, borderSize, borderRadius, style = Stroke(stroke))

    val rowSpacing = LibraryRowSpacing.roundToPx()
    val sliceBottom = size.height + if (hasNextRow) rowSpacing else 0
    val top = (position.value - index) * (size.height + rowSpacing)
    if (top > -size.height && top < sliceBottom) {
        clipRect(bottom = sliceBottom) {
            val offset = Offset(0f, top)
            drawRoundRect(selectedFill, offset, size, CornerRadius(radius))
            drawRoundRect(selectedOutline, offset + inset, borderSize, borderRadius, style = Stroke(stroke))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridArtworkCard(item: LibraryItem, cb: LibraryCallbacks, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(WinZShapes.Large)
            .combinedClickable(
                onClick = { cb.onOpen(item.shortcutPath) },
                onLongClick = { cb.onAction(item.shortcutPath, LibraryComposeHost.ACTION_SETTINGS) }
            ),
        shape = WinZShapes.Large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, hairlineColor())
    ) {
        Column(Modifier.padding(5.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(WinZShapes.Medium)) {
                LibraryAvatar(item, cb, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopEnd)) { MenuButtonCompat(item, cb, onArtwork = true) }
            }
            Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 5.dp, end = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                LibraryGameLabels(item, Modifier.weight(1f))
                PlayCompat(item, cb)
            }
        }
    }
}

@Composable
private fun LibraryPreviewCard(
    item: LibraryItem,
    cb: LibraryCallbacks,
    bannerHeight: Dp,
    offlineIconSize: Dp = 34.dp
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = WinZShapes.Large,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, hairlineColor())
    ) {
        Column(Modifier.padding(8.dp)) {
            LibraryBanner(
                item, cb,
                Modifier.fillMaxWidth().height(bannerHeight).clip(WinZShapes.Medium),
                offlineIconSize
            )
            Layout(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                content = {
                    LibraryGameLabels(item, Modifier, large = true)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayCompat(item, cb, showLabel = true)
                        Surface(
                            onClick = { cb.onOpen(item.shortcutPath) },
                            shape = WinZShapes.Small,
                            color = Color.Transparent,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(1.dp, hairlineColor())
                        ) {
                            Box(
                                Modifier.heightIn(min = LibraryPreviewActionHeight).padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                LibraryActionLabel(stringResource(R.string.ui_view_details))
                            }
                        }
                    }
                }
            ) { measurables, constraints ->
                val width = constraints.maxWidth
                val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
                val actions = measurables[1].measure(childConstraints)
                val labelWidth = width - actions.width - 12.dp.roundToPx()
                val inline = labelWidth >= 144.dp.roundToPx()
                val labels = measurables[0].measure(
                    childConstraints.copy(maxWidth = if (inline) labelWidth else width)
                )
                val rowGap = 8.dp.roundToPx()
                val height = constraints.constrainHeight(
                    if (inline) maxOf(labels.height, actions.height) else labels.height + rowGap + actions.height
                )
                layout(width, height) {
                    if (inline) {
                        labels.placeRelative(0, (height - labels.height) / 2)
                        actions.placeRelative(width - actions.width, (height - actions.height) / 2)
                    } else {
                        labels.placeRelative(0, 0)
                        actions.placeRelative(0, labels.height + rowGap)
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryGameLabels(
    item: LibraryItem,
    modifier: Modifier,
    large: Boolean = false,
    listRow: Boolean = false
) {
    val typography = MaterialTheme.typography
    val titleStyle = when {
        large -> typography.titleLarge
        listRow -> typography.titleSmall.copy(fontSize = 16.sp)
        else -> typography.titleSmall
    }
    val subtitleStyle = if (listRow) typography.bodySmall.copy(fontSize = 13.sp) else typography.bodySmall
    Column(modifier = modifier) {
        Text(
            item.name,
            style = titleStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (large) Spacer(Modifier.height(4.dp))
        Text(
            item.containerName,
            style = subtitleStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LibraryAvatar(item: LibraryItem, cb: LibraryCallbacks, modifier: Modifier) {
    RequestArtworkCompat(item, cb)
    ArtworkCompat(item.coverPath ?: item.bannerPath ?: item.iconPath, item.fallbackIcon, modifier)
}

@Composable
private fun LibraryBanner(item: LibraryItem, cb: LibraryCallbacks, modifier: Modifier, offlineIconSize: Dp) {
    RequestArtworkCompat(item, cb)
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (item.bannerPath != null || item.coverPath != null) {
            ArtBackdrop(item.bannerPath, item.coverPath, item.coverIsUser, Modifier.fillMaxSize(), animated = true)
        } else if (item.generatedCoverPath != null) {
            ArtBackdrop(null, item.generatedCoverPath, false, Modifier.fillMaxSize(), animated = true)
            ArtworkCompat(
                item.iconPath,
                item.fallbackIcon,
                Modifier.align(Alignment.Center).size(offlineIconSize).clip(WinZShapes.Small)
            )
        } else {
            IconTile(item.iconPath, item.fallbackIcon, Modifier.fillMaxSize(), iconSize = offlineIconSize)
        }
    }
}

@Composable
private fun RequestArtworkCompat(item: LibraryItem, cb: LibraryCallbacks) {
    LaunchedEffect(item.id, item.coverPath, item.bannerPath) {
        if (item.coverPath == null) cb.onArtworkNeeded(item.shortcutPath, "cover")
        if (item.bannerPath == null) cb.onArtworkNeeded(item.shortcutPath, "banner")
    }
}

@Composable
private fun ArtworkCompat(path: String?, fallback: Bitmap?, modifier: Modifier) {
    // Start from the cached decode when there is one (see LibraryImageCache), so a tile that
    // comes back into view doesn't flash the fallback icon first.
    val key = remember(path) { LibraryImageCache.keyFor(path) }
    val bitmap by produceState(LibraryImageCache.peek(key) ?: fallback, key) {
        value = withContext(Dispatchers.IO) { LibraryImageCache.load(path) } ?: fallback
    }
    if (bitmap != null) Image(bitmap!!.asImageBitmap(), null, modifier, contentScale = ContentScale.Crop)
    else Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
}

private val LibraryPreviewActionHeight = 42.dp

@Composable
private fun LibraryActionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun PlayCompat(item: LibraryItem, cb: LibraryCallbacks, showLabel: Boolean = false) {
    val label = stringResource(R.string.ui_play)
    Surface(
        onClick = { cb.onRun(item.shortcutPath) },
        shape = WinZShapes.Small,
        color = controlAccentColor(),
        contentColor = Color.White
    ) {
        Row(
            modifier = if (showLabel) {
                Modifier.heightIn(min = LibraryPreviewActionHeight).padding(horizontal = 14.dp)
            } else {
                Modifier.size(38.dp)
            },
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(TablerIcons.PlayerPlay, if (showLabel) null else label, modifier = Modifier.size(22.dp))
            if (showLabel) LibraryActionLabel(label)
        }
    }
}

@Composable
private fun MenuButtonCompat(item: LibraryItem, cb: LibraryCallbacks, onArtwork: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = Modifier.size(40.dp)) {
        Box(
            Modifier.size(29.dp).clip(WinZShapes.Small)
                .background(if (onArtwork) Color.Black.copy(alpha = .55f) else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                TablerIcons.DotsVertical, stringResource(R.string.ui_more_options),
                tint = if (onArtwork) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }
    }
    if (open) LibraryItemMenuCompat(item, cb) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryActionSheet(
    close: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val landscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        dragHandle = {
            Surface(
                modifier = Modifier.padding(top = 10.dp, bottom = 8.dp).size(width = 36.dp, height = 4.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .42f)
            ) {}
        }
    ) {
        DialogSystemBarsPolicy()
        Column(
            Modifier
                .fillMaxWidth()
                .widthIn(max = if (landscape) 920.dp else 760.dp)
                // Scrolls if the actions don't fit a short landscape screen.
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (landscape) 22.dp else 16.dp)
                .padding(bottom = if (landscape) 10.dp else 24.dp)
                .align(Alignment.CenterHorizontally),
            content = content
        )
    }
}

@Composable
internal fun LibraryItemMenuCompat(item: LibraryItem, cb: LibraryCallbacks, close: () -> Unit) {
    val landscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    LibraryActionSheet(close) {
        Text(
            item.name,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        androidx.compose.material3.HorizontalDivider(
            color = dividerColor()
        )
        val favoriteLabel = if (item.favorite) stringResource(R.string.ui_unfavorite) else stringResource(R.string.ui_favorite)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LibraryActionTileCompat(
                if (item.favorite) TablerIcons.StarFilled else TablerIcons.Star,
                favoriteLabel,
                Modifier.weight(1f),
                horizontal = landscape
            ) {
                close()
                cb.onAction(item.shortcutPath, LibraryComposeHost.ACTION_FAVORITE)
            }
            LibraryActionTileCompat(TablerIcons.Settings, stringResource(R.string.ui_configure), Modifier.weight(1f), horizontal = landscape) {
                close()
                cb.onAction(item.shortcutPath, LibraryComposeHost.ACTION_SETTINGS)
            }
            LibraryActionTileCompat(TablerIcons.Photo, stringResource(R.string.ui_artwork), Modifier.weight(1f), horizontal = landscape) {
                close()
                cb.onAction(item.shortcutPath, LibraryComposeHost.ACTION_ICON)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LibraryActionTileCompat(TablerIcons.Home, stringResource(R.string.ui_home_screen), Modifier.weight(1f), horizontal = landscape) {
                close()
                cb.onAction(item.shortcutPath, LibraryComposeHost.ACTION_HOME)
            }
            LibraryActionTileCompat(TablerIcons.Copy, stringResource(R.string.ui_clone), Modifier.weight(1f), horizontal = landscape) {
                close()
                cb.onAction(item.shortcutPath, LibraryComposeHost.ACTION_CLONE)
            }
            LibraryActionTileCompat(TablerIcons.Upload, stringResource(R.string.ui_export), Modifier.weight(1f), horizontal = landscape) {
                close()
                cb.onAction(item.shortcutPath, LibraryComposeHost.ACTION_EXPORT)
            }
        }
        LibraryActionTileCompat(
            TablerIcons.Trash,
            stringResource(R.string.ui_remove_from_library),
            Modifier.fillMaxWidth().padding(top = 8.dp),
            destructive = true,
            horizontal = landscape
        ) {
            close()
            cb.onAction(item.shortcutPath, LibraryComposeHost.ACTION_REMOVE)
        }
    }
}

@Composable
internal fun LibraryActionTileCompat(
    icon: ImageVector,
    label: String,
    modifier: Modifier,
    destructive: Boolean = false,
    horizontal: Boolean = false,
    primary: Boolean = false,
    maxLines: Int = 1,
    click: () -> Unit
) {
    val tint = when {
        primary -> Color.White
        destructive -> destructiveListColor()
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = click,
        modifier = modifier,
        shape = WinZShapes.Medium,
        color = if (primary) controlAccentColor() else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .42f),
        border = if (primary) null else BorderStroke(1.dp, hairlineColor())
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (horizontal) 13.dp else 12.dp,
                vertical = if (horizontal) 9.dp else 10.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (primary) Arrangement.Center else Arrangement.Start
        ) {
            Icon(icon, null, modifier = Modifier.size(if (horizontal) 21.dp else 23.dp), tint = tint)
            Spacer(Modifier.width(9.dp))
            Text(
                label,
                style = if (horizontal) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                color = tint,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// Compact search field shared by both Library headers: 44dp tall so it fits the header band
// (a Material OutlinedTextField is at least 56dp).
@Composable
private fun LibrarySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    active: Boolean,
    focusOnOpen: Boolean,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(focusOnOpen) {
        if (focusOnOpen) {
            // Let the header finish its cross-fade before the keyboard can resize the viewport.
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    val shape = WinZShapes.Medium
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        enabled = active,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(controlAccentColor()),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = modifier.focusRequester(focusRequester),
        decorationBox = { innerTextField ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(BorderStroke(1.dp, hairlineColor()), shape)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    TablerIcons.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Box(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    if (query.isEmpty()) {
                        Text(
                            stringResource(R.string.ui_search_games),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    innerTextField()
                }
                AnimatedVisibility(
                    visible = query.isNotEmpty(),
                    enter = fadeIn(tween(130)) + scaleIn(tween(130), initialScale = 0.8f),
                    exit = fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.8f)
                ) {
                    // The touch area is the field's full height and 36dp wide (it used to be just
                    // the 20dp glyph). Shifted 8dp into the end padding so the cross stays exactly
                    // where it was drawn before.
                    Box(
                        modifier = Modifier
                            .offset(x = 8.dp)
                            .size(width = 36.dp, height = 44.dp)
                            .clip(WinZShapes.Small)
                            .clickable(onClickLabel = stringResource(R.string.ui_clear_search)) { onQueryChange("") },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            TablerIcons.X,
                            contentDescription = stringResource(R.string.ui_clear),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    )
}
