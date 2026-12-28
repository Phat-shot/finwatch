package one.srz.finwatch.mobile.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import one.srz.finwatch.mobile.R
import one.srz.finwatch.mobile.library.Entry
import one.srz.finwatch.mobile.library.NodeId
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.MediaType

@StringRes
fun NodeId.categoryTitleRes(): Int = when (this) {
    NodeId.MUSIC -> R.string.category_music
    NodeId.AUDIOBOOKS -> R.string.category_audiobooks
    NodeId.PLAYLISTS -> R.string.category_playlists
    NodeId.FAVORITES -> R.string.category_favorites
    NodeId.SERIES -> R.string.category_series
    NodeId.MOVIES -> R.string.category_movies
    else -> R.string.app_name
}

/** Tab icons in the car; monochrome, tinted by Android Auto. */
@DrawableRes
private fun NodeId.categoryIconRes(): Int = when (this) {
    NodeId.AUDIOBOOKS -> R.drawable.ic_audiobooks
    NodeId.PLAYLISTS -> R.drawable.ic_playlists
    NodeId.FAVORITES -> R.drawable.ic_favorites
    else -> R.drawable.ic_music
}

/** Second line: performer for music, series for episodes. */
fun BaseItemDto.subtitle(): String? =
    artists?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: albumArtist ?: seriesName

/** Tracks rarely have a picture of their own, so fall back to the album's. */
fun BaseItemDto.artworkId(): UUID? = when {
    imageTags?.containsKey(ImageType.PRIMARY) == true -> id
    albumId != null && albumPrimaryImageTag != null -> albumId
    else -> null
}

/** Whether this queue entry has a picture and thus must not run while driving. */
val MediaItem?.isVideo: Boolean
    get() = this?.mediaMetadata?.mediaType == MediaMetadata.MEDIA_TYPE_VIDEO

class MediaItemFactory(private val context: Context) {

    fun root(): MediaItem = folder(NodeId.ROOT, context.getString(R.string.app_name))

    fun category(id: NodeId): MediaItem =
        folder(id, context.getString(id.categoryTitleRes()), resourceUri(id.categoryIconRes()))

    fun shuffle(parent: NodeId): MediaItem = MediaItem.Builder()
        .setMediaId(NodeId(NodeId.Type.SHUFFLE, parent = parent).toString())
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(context.getString(R.string.action_shuffle))
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .build(),
        )
        .build()

    /** A list row; without a stream URL, that comes with [playable]. */
    fun browsable(entry: Entry): MediaItem =
        MediaItem.Builder().setMediaId(entry.id.toString()).setMediaMetadata(metadata(entry)).build()

    fun playable(entry: Entry, api: ApiClient): MediaItem {
        val plan = StreamPlan.of(entry.item, DeviceCodecs::canDecode)
        return MediaItem.Builder()
            .setMediaId(entry.id.toString())
            .setMediaMetadata(metadata(entry))
            .setUri(streamUrl(api, entry.item, plan))
            .apply { if (plan is StreamPlan.Hls) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
    }

    private fun metadata(entry: Entry): MediaMetadata {
        val item = entry.item
        val playable = entry.id.isPlayable
        return MediaMetadata.Builder()
            .setTitle(item.name)
            .setArtist(item.subtitle())
            .setAlbumTitle(item.album)
            .setArtworkUri(item.artworkId()?.let { ArtworkProvider.uriFor(context, it) })
            .setIsBrowsable(!playable)
            .setIsPlayable(playable)
            .setMediaType(
                when (entry.id.type) {
                    NodeId.Type.ARTIST -> MediaMetadata.MEDIA_TYPE_ARTIST
                    NodeId.Type.ALBUM -> MediaMetadata.MEDIA_TYPE_ALBUM
                    NodeId.Type.PLAYLIST -> MediaMetadata.MEDIA_TYPE_PLAYLIST
                    NodeId.Type.ITEM ->
                        if (item.mediaType == MediaType.VIDEO) {
                            MediaMetadata.MEDIA_TYPE_VIDEO
                        } else {
                            MediaMetadata.MEDIA_TYPE_MUSIC
                        }
                    else -> MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
                },
            )
            .build()
    }

    private fun folder(id: NodeId, title: String, icon: Uri? = null): MediaItem = MediaItem.Builder()
        .setMediaId(id.toString())
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtworkUri(icon)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build(),
        )
        .build()

    private fun resourceUri(@DrawableRes id: Int): Uri =
        Uri.parse("android.resource://${context.packageName}/$id")
}
