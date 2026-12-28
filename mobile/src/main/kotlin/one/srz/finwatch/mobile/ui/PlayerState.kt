package one.srz.finwatch.mobile.ui

import android.content.ComponentName
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import one.srz.finwatch.mobile.library.NodeId
import one.srz.finwatch.mobile.playback.PlaybackService
import one.srz.finwatch.mobile.playback.VideoGate
import one.srz.finwatch.mobile.playback.isVideo

/** Asks the service to play [node] and whatever comes after it. */
fun playRequest(node: NodeId): MediaItem = MediaItem.Builder().setMediaId(node.toString()).build()

/** A voice request; the service finds out what is meant. */
fun searchRequest(query: String): MediaItem = MediaItem.Builder()
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setSearchQuery(query).build())
    .build()

/** What the UI shows about the player, mirrored from [controller]. */
@Stable
class PlayerState {
    var controller by mutableStateOf<MediaController?>(null)
        internal set
    var item by mutableStateOf<MediaItem?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var hasFailed by mutableStateOf(false)
        private set
    var hasNext by mutableStateOf(false)
        private set

    val isVideo: Boolean get() = item.isVideo

    internal val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = update(player)
    }

    internal fun update(player: Player) {
        item = player.currentMediaItem
        // The user's intention, so the button doesn't flicker while buffering.
        isPlaying = player.playWhenReady && player.playbackState != Player.STATE_ENDED && player.playerError == null
        isLoading = player.playbackState == Player.STATE_BUFFERING
        hasFailed = player.playerError != null
        hasNext = player.hasNextMediaItem()
    }

    /** Only to be called with the player screen up, or [VideoGate] stops a video right away. */
    fun play(request: MediaItem) {
        val player = controller ?: return
        player.setMediaItem(request)
        player.prepare()
        player.play()
    }

    fun togglePlay() {
        val player = controller ?: return
        when {
            isPlaying -> player.pause()
            player.playbackState == Player.STATE_ENDED -> {
                player.seekToDefaultPosition()
                player.play()
            }
            else -> {
                // Also the way out of an error.
                player.prepare()
                player.play()
            }
        }
    }

    fun stop() {
        controller?.stop()
        controller?.clearMediaItems()
    }
}

/** Connected to PlaybackService for as long as the activity is visible. */
@Composable
fun rememberPlayerState(): PlayerState {
    val context = LocalContext.current
    val state = remember { PlayerState() }
    LifecycleStartEffect(state) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                state.controller = try {
                    future.get()
                } catch (e: CancellationException) {
                    null
                } catch (e: ExecutionException) {
                    null
                }
            },
            ContextCompat.getMainExecutor(context),
        )
        onStopOrDispose {
            state.controller = null
            MediaController.releaseFuture(future)
        }
    }
    DisposableEffect(state.controller) {
        val controller = state.controller
        controller?.addListener(state.listener)
        controller?.let(state::update)
        onDispose { controller?.removeListener(state.listener) }
    }
    return state
}
