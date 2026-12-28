package one.srz.finwatch.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
        FillingGrid(
            NodeId.PHONE_CATEGORIES,
            columns = { wide -> if (wide) 3 else 2 },
            cellHeight = 112.dp..220.dp,
            modifier = Modifier.padding(padding),
        ) { category, cell ->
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

/**
 * A few big cells that share the screen's height, for easy tapping in the
 * car. Scrolls if they don't fit.
 */
@Composable
private fun <T> FillingGrid(
    cells: List<T>,
    columns: (wide: Boolean) -> Int,
    cellHeight: ClosedRange<Dp>,
    modifier: Modifier = Modifier,
    content: @Composable (T, Modifier) -> Unit,
) {
    val gap = 12.dp
    BoxWithConstraints(modifier.fillMaxSize()) {
        val count = columns(maxWidth >= WIDE)
        val rows = (cells.size + count - 1) / count
        val height = ((maxHeight - gap * (rows + 1)) / rows).coerceIn(cellHeight)
        LazyVerticalGrid(
            GridCells.Fixed(count),
            contentPadding = PaddingValues(gap),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            items(cells) { content(it, Modifier.fillMaxWidth().height(height)) }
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
    var pickingLetter by remember(node) { mutableStateOf(false) }
    // Only a category's own list is long and alphabetical.
    val letters = remember(node, entries) {
        if (node.type == NodeId.Type.CATEGORY) letterPositions(node, entries.orEmpty()) else emptyMap()
    }
    BackHandler(enabled = pickingLetter) { pickingLetter = false }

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
                    IconButton(onClick = { if (pickingLetter) pickingLetter = false else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (letters.size > 1) {
                        val label = stringResource(R.string.action_jump_to_letter)
                        FilledTonalButton(
                            onClick = { pickingLetter = !pickingLetter },
                            modifier = Modifier.padding(horizontal = 8.dp).semantics { contentDescription = label },
                        ) {
                            Text(stringResource(R.string.a_to_z), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    if (node.canShuffle && !entries.isNullOrEmpty()) {
                        IconButton(onClick = { onPlay(NodeId(NodeId.Type.SHUFFLE, parent = node)) }) {
                            Icon(Icons.Filled.Shuffle, stringResource(R.string.action_shuffle))
                        }
                    }
                },
            )
        },
        bottomBar = { MiniPlayer(player, onOpenPlayer) },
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
            else -> {
                // Outside the branch below, so that it outlives the picker.
                val gridState = rememberLazyGridState()
                if (pickingLetter) {
                    LetterPicker(letters, Modifier.padding(padding)) { position ->
                        gridState.requestScrollToItem(position)
                        pickingLetter = false
                    }
                } else {
                    EntryGrid(list, gridState, padding) { entry ->
                        if (entry.id.isPlayable) onPlay(entry.id) else onOpen(entry.id, entry.item.name.orEmpty())
                    }
                }
            }
        }
    }
}

/** Big letters instead of a thin strip at the edge, which is hard to hit in a car. */
@Composable
private fun LetterPicker(positions: Map<String, Int>, modifier: Modifier, onPick: (Int) -> Unit) {
    FillingGrid(
        lettersToOffer(positions),
        columns = { wide -> if (wide) 9 else 5 },
        cellHeight = 56.dp..112.dp,
        modifier = modifier,
    ) { letter, cell ->
        val position = positions[letter]
        FilledTonalButton(
            onClick = { position?.let(onPick) },
            enabled = position != null,
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(0.dp),
            modifier = cell,
        ) {
            Text(letter, style = MaterialTheme.typography.headlineSmall)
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
