package one.srz.finwatch.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import one.srz.finwatch.mobile.R
import one.srz.finwatch.mobile.library.Entry
import one.srz.finwatch.mobile.library.LibraryRepository
import one.srz.finwatch.mobile.library.NodeId
import one.srz.finwatch.mobile.library.NotSignedInException
import one.srz.finwatch.mobile.library.letterPositions
import one.srz.finwatch.mobile.library.lettersToOffer
import one.srz.finwatch.mobile.playback.ArtworkProvider
import one.srz.finwatch.mobile.playback.artworkId
import one.srz.finwatch.mobile.playback.categoryTitleRes
import one.srz.finwatch.mobile.playback.subtitle
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    player: PlayerState,
    onOpen: (NodeId, String) -> Unit,
    onOpenPlayer: () -> Unit,
    onSignOut: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onSignOut) {
                        Icon(Icons.AutoMirrored.Filled.Logout, stringResource(R.string.settings_logout))
                    }
                },
            )
        },
        bottomBar = { MiniPlayer(player, onOpenPlayer) },
    ) { padding ->
        CategoryGrid(Modifier.padding(padding)) { category, cell ->
            val title = stringResource(category.categoryTitleRes())
            Surface(
                onClick = { onOpen(category, title) },
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = cell,
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        category.icon(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** From here on there is room for a car's or tablet's layout. */
private val WIDE = 600.dp

/** Tiles that share the screen's height; scrolls if they don't fit. */
@Composable
private fun CategoryGrid(modifier: Modifier, tile: @Composable (NodeId, Modifier) -> Unit) {
    val gap = 12.dp
    BoxWithConstraints(modifier.fillMaxSize()) {
        val columns = if (maxWidth >= WIDE) 3 else 2
        val rows = NodeId.PHONE_CATEGORIES.size / columns
        val height = ((maxHeight - gap * (rows + 1)) / rows).coerceIn(112.dp, 220.dp)
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            contentPadding = PaddingValues(gap),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            items(NodeId.PHONE_CATEGORIES) { tile(it, Modifier.fillMaxWidth().height(height)) }
        }
    }
}

private fun NodeId.icon(): ImageVector = when (this) {
    NodeId.MOVIES -> Icons.Filled.Movie
    NodeId.SERIES -> Icons.Filled.Tv
    NodeId.PLAYLISTS -> Icons.AutoMirrored.Filled.PlaylistPlay
    NodeId.FAVORITES -> Icons.Filled.Favorite
    NodeId.AUDIOBOOKS -> Icons.Filled.Headphones
    else -> Icons.Filled.MusicNote
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    library: LibraryRepository,
    node: NodeId,
    title: String,
    player: PlayerState,
    onOpen: (NodeId, String) -> Unit,
    onPlay: (NodeId) -> Unit,
    onOpenPlayer: () -> Unit,
    onBack: () -> Unit,
) {
    var entries by remember(node) { mutableStateOf<List<Entry>?>(null) }
    var errorRes by remember(node) { mutableStateOf<Int?>(null) }
    var attempt by remember(node) { mutableIntStateOf(0) }
    val gridState = rememberLazyGridState()
    // Only a category's own list is long and alphabetical.
    val letters = remember(node, entries) {
        if (node.type == NodeId.Type.CATEGORY) letterPositions(node, entries.orEmpty()) else emptyMap()
    }

    LaunchedEffect(node, attempt) {
        errorRes = null
        try {
            entries = library.children(node, audioOnly = false)
        } catch (e: ApiClientException) {
            errorRes = errorMessageRes(e)
        } catch (e: NotSignedInException) {
            errorRes = R.string.error_auth
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (node.canShuffle && !entries.isNullOrEmpty()) {
                        IconButton(onClick = { onPlay(NodeId(NodeId.Type.SHUFFLE, parent = node)) }) {
                            Icon(Icons.Filled.Shuffle, stringResource(R.string.action_shuffle))
                        }
                    }
                },
            )
        },
        bottomBar = {
            Column {
                if (letters.size > 1) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                        LetterBar(
                            letters,
                            onPick = gridState::requestScrollToItem,
                            // The mini player keeps clear of the navigation bar itself.
                            modifier = if (player.item == null) Modifier.navigationBarsPadding() else Modifier,
                        )
                    }
                }
                MiniPlayer(player, onOpenPlayer)
            }
        },
    ) { padding ->
        val list = entries
        val error = errorRes
        when {
            error != null -> Centered(padding) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(error))
                    Button(onClick = { attempt++ }, Modifier.padding(top = 16.dp)) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }
            list == null -> Centered(padding) { CircularProgressIndicator() }
            list.isEmpty() -> Centered(padding) { Text(stringResource(R.string.library_empty)) }
            else -> EntryGrid(list, gridState, padding) { entry ->
                if (entry.id.isPlayable) onPlay(entry.id) else onOpen(entry.id, entry.item.name.orEmpty())
            }
        }
    }
}

/** Narrower than this, a letter is hard to hit; the bar gets another row instead. */
private val MIN_LETTER_WIDTH = 24.dp

/**
 * Jumps to a letter, by tapping it or by sliding along the bar. Letters
 * nothing starts with are greyed out.
 */
@Composable
private fun LetterBar(positions: Map<String, Int>, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val letters = remember(positions) { lettersToOffer(positions) }
    val currentOnPick by rememberUpdatedState(onPick)
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        val fitting = (maxWidth / MIN_LETTER_WIDTH).toInt().coerceAtLeast(1)
        val rowCount = (letters.size + fitting - 1) / fitting
        val perRow = (letters.size + rowCount - 1) / rowCount
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        Column(
            Modifier
                // Or sliding in from # or Z would count as "back".
                .systemGestureExclusion()
                .pointerInput(positions, perRow, rtl) {
                    var last: Int? = null
                    detectDragGestures(onDragStart = { last = null }) { change, _ ->
                        change.consume()
                        val fromLeft = (change.position.x * perRow / size.width).toInt().coerceIn(0, perRow - 1)
                        val column = if (rtl) perRow - 1 - fromLeft else fromLeft
                        val row = (change.position.y * rowCount / size.height).toInt().coerceIn(0, rowCount - 1)
                        val position = letters.getOrNull(row * perRow + column)?.let(positions::get)
                        if (position != null && position != last) {
                            last = position
                            currentOnPick(position)
                        }
                    }
                },
        ) {
            letters.chunked(perRow).forEach { row ->
                Row(Modifier.height(if (rowCount == 1) 56.dp else 40.dp)) {
                    row.forEach { letter ->
                        val position = positions[letter]
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(MaterialTheme.shapes.small)
                                .clickable(
                                    enabled = position != null,
                                    onClickLabel = stringResource(R.string.action_jump_to_letter),
                                    role = Role.Button,
                                ) { position?.let(onPick) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                letter,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (position != null) 1f else 0.38f),
                                softWrap = false,
                            )
                        }
                    }
                    // Keeps a shorter last row in line with the others.
                    if (row.size < perRow) Spacer(Modifier.weight((perRow - row.size).toFloat()))
                }
            }
        }
    }
}

private val POSTER_KINDS = setOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.SEASON)

/** Posters for films and series, plain rows for everything else. */
@Composable
private fun EntryGrid(entries: List<Entry>, state: LazyGridState, padding: PaddingValues, onClick: (Entry) -> Unit) {
    val posters = remember(entries) { entries.all { it.item.type in POSTER_KINDS } }
    if (!posters) {
        LazyVerticalGrid(GridCells.Fixed(1), Modifier.fillMaxSize(), state, contentPadding = padding) {
            items(entries) { entry -> EntryRow(entry) { onClick(entry) } }
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        LazyVerticalGrid(
            GridCells.Adaptive(if (maxWidth >= WIDE) 140.dp else 100.dp),
            state = state,
            contentPadding = padding,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(entries) { entry -> Poster(entry) { onClick(entry) } }
        }
    }
}

@Composable
private fun Poster(entry: Entry, onClick: () -> Unit) {
    Column(Modifier.clip(MaterialTheme.shapes.small).clickable(onClick = onClick)) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f),
        ) {
            Artwork(entry)
        }
        Text(
            entry.item.name.orEmpty(),
            style = MaterialTheme.typography.bodyLarge,
            // Always two, so that a row's posters end at the same height.
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(4.dp),
        )
    }
}

@Composable
private fun EntryRow(entry: Entry, onClick: () -> Unit) {
    val item = entry.item
    ListItem(
        headlineContent = { Text(item.name.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = item.subtitle()?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        leadingContent = {
            Artwork(entry, Modifier.size(48.dp).clip(RoundedCornerShape(4.dp)))
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** The entry's picture, or an icon if it has none. */
@Composable
private fun Artwork(entry: Entry, modifier: Modifier = Modifier) {
    val item = entry.item
    Box(modifier, contentAlignment = Alignment.Center) {
        val artwork = item.artworkId()
        if (artwork != null) {
            AsyncImage(
                model = ArtworkProvider.uriFor(LocalContext.current, artwork),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val icon = when {
                item.type == BaseItemKind.SERIES || item.type == BaseItemKind.SEASON -> Icons.Filled.Tv
                !entry.id.isPlayable -> Icons.Filled.Folder
                item.mediaType == MediaType.VIDEO -> Icons.Filled.Movie
                else -> Icons.Filled.MusicNote
            }
            Icon(icon, contentDescription = null)
        }
    }
}

@Composable
private fun Centered(padding: PaddingValues, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { content() }
}

/** What's playing, one tap away from the player screen. */
@Composable
private fun MiniPlayer(player: PlayerState, onOpen: () -> Unit) {
    val metadata = player.item?.mediaMetadata ?: return
    Surface(tonalElevation = 3.dp, modifier = Modifier.clickable(onClick = onOpen)) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(metadata.title?.toString().orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                metadata.artist?.let {
                    Text(
                        it.toString(),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // A video only plays on its own screen, so open that instead.
            IconButton(onClick = { if (player.isVideo) onOpen() else player.togglePlay() }) {
                if (player.isPlaying) {
                    Icon(Icons.Filled.Pause, stringResource(R.string.player_pause))
                } else {
                    Icon(Icons.Filled.PlayArrow, stringResource(R.string.player_play))
                }
            }
        }
    }
}
