package one.srz.finwatch.mobile.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Process
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import one.srz.finwatch.mobile.R
import one.srz.finwatch.mobile.library.Entry
import one.srz.finwatch.mobile.library.LibraryRepository
import one.srz.finwatch.mobile.library.NodeId
import one.srz.finwatch.mobile.library.NotSignedInException
import one.srz.finwatch.mobile.ui.MainActivity
import one.srz.jellywear.data.ErrorKind
import one.srz.jellywear.data.JellyfinSession
import org.jellyfin.sdk.api.client.exception.ApiClientException

// Rides out tunnels and dead spots: with Media3's backoff (up to 5 s per
// attempt) this keeps trying for well over half a minute.
private const val LOAD_RETRIES = 12

/**
 * The player, its media session, and the browse tree Android Auto draws its
 * UI from. The phone UI is just another client: it asks for a [NodeId] to be
 * played, and the queue is put together here.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var jellyfin: JellyfinSession
    private lateinit var library: LibraryRepository
    private lateinit var mediaItems: MediaItemFactory
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaLibrarySession

    override fun onCreate() {
        super.onCreate()
        jellyfin = JellyfinSession.getInstance(this)
        library = LibraryRepository(jellyfin)
        mediaItems = MediaItemFactory(this)

        // Adds the token per request, so it is current after a new sign-in,
        // and only ever for the user's own server.
        val http = ResolvingDataSource.Factory(DefaultHttpDataSource.Factory()) { spec ->
            val header = jellyfin.authorizationHeader()
            if (header != null && isOwnServer(spec.uri)) {
                spec.withAdditionalHeaders(mapOf("Authorization" to header))
            } else {
                spec
            }
        }
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http))
                    .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(LOAD_RETRIES)),
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus= */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(
            object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = enforceVideoGate()
            },
        )
        scope.launch { VideoGate.isOpen.collect { enforceVideoGate() } }

        session = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_PLAYER, true),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()
    }

    private fun isOwnServer(uri: Uri): Boolean {
        val server = Uri.parse(jellyfin.serverUrl ?: return false)
        return uri.scheme == server.scheme && uri.host.equals(server.host, ignoreCase = true) && uri.port == server.port
    }

    /** See [VideoGate]. */
    private fun enforceVideoGate() {
        if (player.playWhenReady && player.currentMediaItem.isVideo && !VideoGate.isOpen.value) player.pause()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession = session

    override fun onDestroy() {
        scope.cancel()
        if (::session.isInitialized) session.release()
        if (::player.isInitialized) player.release()
        super.onDestroy()
    }

    private fun playable(entries: List<Entry>): List<MediaItem> {
        val api = jellyfin.api ?: throw NotSignedInException()
        return entries.map { mediaItems.playable(it, api) }
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult =
            if (controller.isTrusted ||
                CallerPolicy.isAllowed(this@PlaybackService, controller.packageName, controller.uid)
            ) {
                MediaSession.ConnectionResult.AcceptedResultBuilder(session).build()
            } else {
                MediaSession.ConnectionResult.reject()
            }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(
            if (params?.isRecent == true) {
                LibraryResult.ofError(SessionError.ERROR_NOT_SUPPORTED)
            } else {
                LibraryResult.ofItem(mediaItems.root(), params)
            },
        )

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = result {
            val node = NodeId.parse(parentId)
                ?: return@result LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            if (!jellyfin.isLoggedIn) throw NotSignedInException()
            val children = if (node == NodeId.ROOT) {
                NodeId.CAR_CATEGORIES.map(mediaItems::category)
            } else {
                val entries = library.children(node, audioOnly = true).map(mediaItems::browsable)
                if (node.canShuffle && entries.isNotEmpty()) listOf(mediaItems.shuffle(node)) + entries else entries
            }
            LibraryResult.ofItemList(children.page(page, pageSize), params)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = result {
            session.notifySearchResultChanged(browser, query, library.search(query).size, params)
            LibraryResult.ofVoid(params)
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = result {
            val found = library.search(query).map(mediaItems::browsable)
            LibraryResult.ofItemList(found.page(page, pageSize), params)
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val single = mediaItems.singleOrNull()
            if (single == null) {
                MediaSession.MediaItemsWithStartPosition(resolve(mediaItems, controller), startIndex, startPositionMs)
            } else {
                val queue = queueFor(single, controller)
                MediaSession.MediaItemsWithStartPosition(playable(queue.entries), queue.startIndex, startPositionMs)
            }
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = scope.future {
            resolve(mediaItems, controller).toMutableList()
        }

        /** Items added one by one stand for themselves, not for their list. */
        private suspend fun resolve(items: List<MediaItem>, controller: MediaSession.ControllerInfo): List<MediaItem> =
            items.flatMap { item ->
                val queue = queueFor(item, controller)
                playable(queue.entries.drop(queue.startIndex).take(1))
            }

        private suspend fun queueFor(item: MediaItem, controller: MediaSession.ControllerInfo) =
            item.requestMetadata.searchQuery?.let { library.queueForQuery(it) }
                ?: library.queueFor(
                    requireNotNull(NodeId.parse(item.mediaId)) { "Unknown media id" },
                    // Only this app's own UI has a screen for video.
                    audioOnly = controller.uid != Process.myUid(),
                )
    }

    /** Runs [block], turning failures into errors Android Auto can show. */
    private fun <T : Any> result(block: suspend () -> LibraryResult<T>): ListenableFuture<LibraryResult<T>> =
        scope.future {
            try {
                block()
            } catch (e: NotSignedInException) {
                signInError()
            } catch (e: ApiClientException) {
                when (ErrorKind.of(e)) {
                    ErrorKind.AUTH -> signInError()
                    ErrorKind.NETWORK -> LibraryResult.ofError(
                        SessionError(SessionError.ERROR_IO, getString(R.string.error_network)),
                    )
                    else -> LibraryResult.ofError(
                        SessionError(SessionError.ERROR_UNKNOWN, getString(R.string.error_generic)),
                    )
                }
            }
        }

    private fun <T : Any> signInError(): LibraryResult<T> = LibraryResult.ofError(
        SessionError(SessionError.ERROR_SESSION_AUTHENTICATION_EXPIRED, getString(R.string.car_sign_in)),
    )
}

/** Android Auto asks for everything at once (pageSize = Int.MAX_VALUE). */
internal fun <T> List<T>.page(page: Int, pageSize: Int): List<T> {
    val from = page.toLong() * pageSize
    if (from >= size) return emptyList()
    return subList(from.toInt(), minOf(from + pageSize, size.toLong()).toInt())
}
