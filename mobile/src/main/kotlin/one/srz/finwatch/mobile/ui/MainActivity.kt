package one.srz.finwatch.mobile.ui

import android.app.SearchManager
import android.content.Intent
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.MediaItem
import one.srz.finwatch.mobile.library.LibraryRepository
import one.srz.finwatch.mobile.library.NodeId
import one.srz.finwatch.mobile.playback.ArtworkProvider
import one.srz.finwatch.mobile.playback.VideoGate
import one.srz.jellywear.data.JellyfinSession

private val JellyfinBlue = Color(0xFF00A4DC)

/**
 * The whole phone UI. Android Auto launches this same activity on the car's
 * display (see CAR_LAUNCHER in the manifest), so every screen has to work in
 * landscape, by touch alone and without a system back button.
 */
class MainActivity : ComponentActivity() {
    private var playerOpen by mutableStateOf(false)

    // Waits here until the player screen is up and the service connected.
    private var request by mutableStateOf<MediaItem?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handle(intent)
        } else {
            playerOpen = savedInstanceState.getBoolean(STATE_PLAYER_OPEN)
        }
        setContent {
            val colors = if (isSystemInDarkTheme()) {
                darkColorScheme(primary = JellyfinBlue, onPrimary = Color.Black)
            } else {
                lightColorScheme(primary = Color(0xFF00678B))
            }
            MaterialTheme(colorScheme = colors) {
                Surface {
                    App(
                        playerOpen = playerOpen,
                        onPlayerOpenChange = { playerOpen = it },
                        request = request,
                        onRequestChange = { request = it },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        if (intent.action == MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
            request = searchRequest(intent.getStringExtra(SearchManager.QUERY).orEmpty())
            playerOpen = true
        } else if (intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)) {
            playerOpen = true
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_PLAYER_OPEN, playerOpen)
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "one.srz.finwatch.mobile.OPEN_PLAYER"
        private const val STATE_PLAYER_OPEN = "player_open"
    }
}

/** A list on the back stack. */
private data class Destination(val node: NodeId, val title: String)

private val backStackSaver = listSaver<MutableList<Destination>, String>(
    save = { stack -> stack.flatMap { listOf(it.node.toString(), it.title) } },
    restore = { saved ->
        saved.chunked(2).mapNotNull { (id, title) -> NodeId.parse(id)?.let { Destination(it, title) } }
            .let { mutableStateListOf(*it.toTypedArray()) }
    },
)

@Composable
private fun App(
    playerOpen: Boolean,
    onPlayerOpenChange: (Boolean) -> Unit,
    request: MediaItem?,
    onRequestChange: (MediaItem?) -> Unit,
) {
    val context = LocalContext.current
    val session = remember { JellyfinSession.getInstance(context) }
    var signedIn by remember { mutableStateOf(session.isLoggedIn) }
    if (!signedIn) {
        LoginScreen(session, onSignedIn = { signedIn = true })
        return
    }

    val library = remember { LibraryRepository(session) }
    val player = rememberPlayerState()
    val backStack = rememberSaveable(saver = backStackSaver) { mutableStateListOf() }
    // Keeps each list's scroll position while a deeper one is showing.
    val savedStates = rememberSaveableStateHolder()

    // Not before the gate is open: a fast server would otherwise deliver the
    // video while the player screen is still on its way, and it would be
    // paused for not being visible.
    val playerVisible by VideoGate.isOpen.collectAsState()
    LaunchedEffect(request, player.controller, playerVisible) {
        if (request != null && player.controller != null && playerVisible) {
            player.play(request)
            onRequestChange(null)
        }
    }

    if (playerOpen) {
        val close = { onPlayerOpenChange(false) }
        BackHandler(onBack = close)
        PlayerScreen(player, onBack = close)
        return
    }

    val goBack = {
        val left = backStack.removeAt(backStack.lastIndex)
        savedStates.removeState(left.node.toString())
    }
    BackHandler(enabled = backStack.isNotEmpty(), onBack = goBack)
    val play = { node: NodeId ->
        onRequestChange(playRequest(node))
        onPlayerOpenChange(true)
    }
    val current = backStack.lastOrNull()
    savedStates.SaveableStateProvider(current?.node?.toString() ?: NodeId.ROOT.toString()) {
        if (current == null) {
            HomeScreen(
                player = player,
                onOpen = { node, title -> backStack.add(Destination(node, title)) },
                onOpenPlayer = { onPlayerOpenChange(true) },
                onSignOut = {
                    player.stop()
                    session.logout()
                    ArtworkProvider.clear(context)
                    signedIn = false
                },
            )
        } else {
            BrowseScreen(
                library = library,
                node = current.node,
                title = current.title,
                player = player,
                onOpen = { node, title -> backStack.add(Destination(node, title)) },
                onPlay = play,
                onOpenPlayer = { onPlayerOpenChange(true) },
                onBack = goBack,
            )
        }
    }
}
