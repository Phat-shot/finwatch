package one.srz.finwatch.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import one.srz.finwatch.mobile.R
import one.srz.finwatch.mobile.library.Entry
import one.srz.finwatch.mobile.library.LibraryRepository
import one.srz.finwatch.mobile.library.NodeId
import one.srz.finwatch.mobile.library.NotSignedInException
import one.srz.finwatch.mobile.playback.ArtworkProvider
import one.srz.finwatch.mobile.playback.artworkId
import one.srz.finwatch.mobile.playback.categoryTitleRes
import one.srz.finwatch.mobile.playback.subtitle
import org.jellyfin.sdk.api.client.exception.ApiClientException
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
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            items(NodeId.PHONE_CATEGORIES) { category ->
                val title = stringResource(category.categoryTitleRes())
                ListItem(
                    headlineContent = { Text(title) },
                    leadingContent = { Icon(category.icon(), contentDescription = null) },
                    modifier = Modifier.clickable { onOpen(category, title) },
                )
            }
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
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                items(list) { entry ->
                    EntryRow(entry) {
                        if (entry.id.isPlayable) onPlay(entry.id) else onOpen(entry.id, entry.item.name.orEmpty())
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryRow(entry: Entry, onClick: () -> Unit) {
    val context = LocalContext.current
    val item = entry.item
    ListItem(
        headlineContent = { Text(item.name.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = item.subtitle()?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        leadingContent = {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                val artwork = item.artworkId()
                if (artwork != null) {
                    AsyncImage(
                        model = ArtworkProvider.uriFor(context, artwork),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)),
                    )
                } else {
                    val icon = when {
                        !entry.id.isPlayable -> Icons.Filled.Folder
                        item.mediaType == MediaType.VIDEO -> Icons.Filled.Movie
                        else -> Icons.Filled.MusicNote
                    }
                    Icon(icon, contentDescription = null)
                }
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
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
