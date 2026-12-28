package one.srz.finwatch.mobile.library

import one.srz.jellywear.data.JellyfinSession
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.artistsApi
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.playlistsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.serializer.toUUIDOrNull

class NotSignedInException : IllegalStateException("Not signed in")

/** One row of a list: where it leads and what the server knows about it. */
data class Entry(val id: NodeId, val item: BaseItemDto)

/** What to play: the items and where to start. */
data class Queue(val entries: List<Entry>, val startIndex: Int = 0)

private const val MAX_QUEUE = 500
private const val QUEUE_LOOKBACK = 100
private const val MAX_SEARCH_RESULTS = 50

/** Disc, then track; for series season, then episode. */
private val RUNNING_ORDER = listOf(ItemSortBy.PARENT_INDEX_NUMBER, ItemSortBy.INDEX_NUMBER, ItemSortBy.SORT_NAME)

/**
 * The library as a tree of [NodeId]s, for both the phone UI and Android Auto.
 *
 * With `audioOnly` no video ever shows up: that is what the car's media UI
 * gets, since it stays usable while driving.
 */
class LibraryRepository(private val session: JellyfinSession) {

    private fun api(): ApiClient = session.api ?: throw NotSignedInException()

    suspend fun children(node: NodeId, audioOnly: Boolean): List<Entry> =
        childItems(node).mapNotNull { entry(node, it, audioOnly) }

    private suspend fun childItems(node: NodeId): List<BaseItemDto> {
        val api = api()
        return when (node.type) {
            NodeId.Type.CATEGORY -> when (node) {
                // Artists have their own endpoint; /Items is unreliable for
                // them on some servers (see the watch app's CategoryScreen).
                NodeId.MUSIC -> api.artistsApi.getArtists(
                    userId = session.userId,
                    sortBy = listOf(ItemSortBy.SORT_NAME),
                    fields = listOf(ItemFields.SORT_NAME),
                ).content.items
                // Book by book, and each one's chapters in their order.
                NodeId.AUDIOBOOKS -> session.fetchAudiobooks().sortedWith(
                    compareBy({ sortKey(node, it) }, { it.parentIndexNumber }, { it.indexNumber }),
                )
                NodeId.FAVORITES -> items(isFavorite = true, kinds = listOf(BaseItemKind.AUDIO), withStreams = true)
                    .sortedBy { sortKey(node, it) }
                NodeId.PLAYLISTS -> items(kinds = listOf(BaseItemKind.PLAYLIST))
                NodeId.SERIES -> items(kinds = listOf(BaseItemKind.SERIES))
                NodeId.MOVIES -> items(kinds = listOf(BaseItemKind.MOVIE))
                else -> emptyList()
            }
            NodeId.Type.ARTIST -> albumsOf(node.uuid() ?: return emptyList())
            // Its own endpoint keeps the playlist's order.
            NodeId.Type.PLAYLIST -> api.playlistsApi.getPlaylistItems(
                playlistId = node.uuid() ?: return emptyList(),
                userId = session.userId,
                fields = listOf(ItemFields.MEDIA_STREAMS),
            ).content.items
            NodeId.Type.ALBUM, NodeId.Type.FOLDER -> items(
                parentId = node.uuid() ?: return emptyList(),
                recursive = false,
                sortBy = RUNNING_ORDER,
                withStreams = true,
            )
            NodeId.Type.ROOT, NodeId.Type.ITEM, NodeId.Type.SHUFFLE -> emptyList()
        }
    }

    // Both filters, because albums whose artist differs from the track
    // artists (classical music) only match one of them.
    private suspend fun albumsOf(artist: UUID): List<BaseItemDto> {
        val kinds = listOf(BaseItemKind.MUSIC_ALBUM)
        return (items(kinds = kinds, albumArtistIds = listOf(artist)) + items(kinds = kinds, artistIds = listOf(artist)))
            .distinctBy { it.id }
            .sortedBy { it.name.orEmpty().lowercase() }
    }

    suspend fun item(id: UUID): BaseItemDto =
        api().userLibraryApi.getItem(itemId = id, userId = session.userId).content

    /** Turns a playable node into a queue: the whole list it came from. */
    suspend fun queueFor(node: NodeId, audioOnly: Boolean): Queue = when (node.type) {
        NodeId.Type.SHUFFLE -> Queue(
            node.parent?.let { allPlayable(it, audioOnly) }.orEmpty().shuffled().take(MAX_QUEUE),
        )
        NodeId.Type.ITEM -> {
            val parent = node.parent
            val siblings = if (parent == null || parent == NodeId.MOVIES || parent.type == NodeId.Type.ROOT) {
                emptyList()
            } else {
                children(parent, audioOnly).filter { it.id.type == NodeId.Type.ITEM }
            }
            val index = siblings.indexOfFirst { it.id == node }
            if (index >= 0) {
                window(siblings, index)
            } else {
                Queue(
                    listOfNotNull(
                        node.uuid()?.let { entry(parent ?: NodeId.ROOT, item(it), audioOnly) },
                    ),
                )
            }
        }
        else -> Queue(allPlayable(node, audioOnly).take(MAX_QUEUE))
    }

    /** Everything playable below [node], however deep. */
    private suspend fun allPlayable(node: NodeId, audioOnly: Boolean): List<Entry> {
        val audio = listOf(BaseItemKind.AUDIO)
        val found = when {
            node == NodeId.MUSIC -> items(
                kinds = audio,
                sortBy = listOf(ItemSortBy.RANDOM),
                limit = MAX_QUEUE,
                withStreams = true,
            )
            node.type == NodeId.Type.ARTIST -> items(
                kinds = audio,
                artistIds = listOf(node.uuid() ?: return emptyList()),
                sortBy = listOf(ItemSortBy.ALBUM) + RUNNING_ORDER,
                withStreams = true,
            )
            node.type == NodeId.Type.FOLDER -> items(
                parentId = node.uuid() ?: return emptyList(),
                mediaTypes = listOf(MediaType.AUDIO, MediaType.VIDEO),
                sortBy = RUNNING_ORDER,
                withStreams = true,
            )
            else -> childItems(node)
        }
        return found.mapNotNull { entry(node, it, audioOnly) }.filter { it.id.type == NodeId.Type.ITEM }
    }

    /** Audio search across tracks, albums, playlists and artists. */
    suspend fun search(query: String): List<Entry> {
        val artists = api().artistsApi.getArtists(
            userId = session.userId,
            searchTerm = query,
            limit = MAX_SEARCH_RESULTS,
        ).content.items
        val others = items(
            kinds = listOf(BaseItemKind.MUSIC_ALBUM, BaseItemKind.PLAYLIST, BaseItemKind.AUDIO),
            searchTerm = query,
            limit = MAX_SEARCH_RESULTS,
            withStreams = true,
        )
        return (artists + others).mapNotNull { entry(NodeId.ROOT, it, audioOnly = true) }
    }

    /** "Play ..." by voice. An empty query means "just play something". */
    suspend fun queueForQuery(query: String): Queue {
        if (query.isBlank()) return queueFor(NodeId(NodeId.Type.SHUFFLE, parent = NodeId.MUSIC), audioOnly = true)
        val results = search(query)
        val containers = results.filter { it.id.type != NodeId.Type.ITEM }
        val tracks = results.filter { it.id.type == NodeId.Type.ITEM }
        val exact = containers.find { it.item.name.equals(query.trim(), ignoreCase = true) }
        return when {
            exact != null -> queueFor(exact.id, audioOnly = true)
            tracks.isNotEmpty() -> Queue(tracks)
            containers.isNotEmpty() -> queueFor(containers.first().id, audioOnly = true)
            else -> Queue(emptyList())
        }
    }

    private suspend fun items(
        kinds: List<BaseItemKind>? = null,
        parentId: UUID? = null,
        recursive: Boolean = true,
        artistIds: List<UUID>? = null,
        albumArtistIds: List<UUID>? = null,
        mediaTypes: List<MediaType>? = null,
        isFavorite: Boolean? = null,
        searchTerm: String? = null,
        sortBy: List<ItemSortBy> = listOf(ItemSortBy.SORT_NAME),
        limit: Int? = null,
        withStreams: Boolean = false,
    ): List<BaseItemDto> = api().itemsApi.getItems(
        GetItemsRequest(
            userId = session.userId,
            parentId = parentId,
            recursive = recursive,
            includeItemTypes = kinds,
            artistIds = artistIds,
            albumArtistIds = albumArtistIds,
            mediaTypes = mediaTypes,
            isFavorite = isFavorite,
            searchTerm = searchTerm,
            sortBy = sortBy,
            limit = limit,
            fields = listOfNotNull(
                ItemFields.SORT_NAME,
                // Needed to pick direct play or transcoding, see StreamPlan.
                ItemFields.MEDIA_STREAMS.takeIf { withStreams },
            ),
        ),
    ).content.items

    companion object {
        internal fun NodeId.uuid(): UUID? = value.toUUIDOrNull()

        /** Null for things this app can't open (photos, e-books, ...). */
        internal fun entry(parent: NodeId, item: BaseItemDto, audioOnly: Boolean): Entry? {
            val id = item.id.toString()
            val node = when {
                item.type == BaseItemKind.MUSIC_ARTIST -> NodeId(NodeId.Type.ARTIST, id)
                item.type == BaseItemKind.MUSIC_ALBUM -> NodeId(NodeId.Type.ALBUM, id)
                item.type == BaseItemKind.PLAYLIST -> NodeId(NodeId.Type.PLAYLIST, id)
                item.isFolder == true -> NodeId(NodeId.Type.FOLDER, id)
                item.mediaType == MediaType.AUDIO -> NodeId(NodeId.Type.ITEM, id, parent)
                item.mediaType == MediaType.VIDEO && !audioOnly -> NodeId(NodeId.Type.ITEM, id, parent)
                else -> return null
            }
            return Entry(node, item)
        }

        /** Caps huge lists, keeping some history before the chosen item. */
        internal fun window(entries: List<Entry>, index: Int): Queue {
            if (entries.size <= MAX_QUEUE) return Queue(entries, index)
            val from = (index - QUEUE_LOOKBACK).coerceIn(0, entries.size - MAX_QUEUE)
            return Queue(entries.subList(from, from + MAX_QUEUE), index - from)
        }
    }
}
