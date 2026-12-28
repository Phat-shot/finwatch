package one.srz.finwatch.mobile.playback

import android.media.MediaCodecList
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.audioApi
import org.jellyfin.sdk.api.client.extensions.dynamicHlsApi
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.MediaType

private const val AUDIO_BITRATE = 320_000
private const val VIDEO_AUDIO_BITRATE = 192_000
private const val VIDEO_BITRATE = 8_000_000

/** How to get an item onto this device: as is, or converted by the server. */
sealed interface StreamPlan {
    data object Direct : StreamPlan

    /** Audio the phone can't decode, as MP3. */
    data object Mp3 : StreamPlan

    /** Video as HLS with AAC sound; [videoCodec] equals the source's when only the sound needs converting. */
    data class Hls(val videoCodec: String, val copiesVideo: Boolean) : StreamPlan

    companion object {
        fun of(item: BaseItemDto, canDecode: (String) -> Boolean): StreamPlan {
            val streams = item.mediaStreams.orEmpty()
            val video = streams.firstOrNull { it.type == MediaStreamType.VIDEO }?.codec
            val audio = streams.filter { it.type == MediaStreamType.AUDIO }.mapNotNull { it.codec }
            return if (item.mediaType == MediaType.VIDEO) {
                forVideo(video, audio, canDecode)
            } else {
                forAudio(audio.firstOrNull(), canDecode)
            }
        }

        internal fun forAudio(codec: String?, canDecode: (String) -> Boolean): StreamPlan =
            if (codec == null || supports(codec, canDecode)) Direct else Mp3

        /** Unknown codecs (null, empty) are given a try as they are. */
        internal fun forVideo(video: String?, audio: List<String>, canDecode: (String) -> Boolean): StreamPlan {
            val videoOk = video == null || supports(video, canDecode)
            val audioOk = audio.isEmpty() || audio.any { supports(it, canDecode) }
            return when {
                videoOk && audioOk -> Direct
                // Only codecs that HLS can carry are passed through.
                videoOk && video?.lowercase() in HLS_COPY_CODECS -> Hls(video!!.lowercase(), copiesVideo = true)
                else -> Hls("h264", copiesVideo = false)
            }
        }

        private fun supports(codec: String, canDecode: (String) -> Boolean): Boolean {
            val name = codec.lowercase()
            if (name.startsWith("pcm_")) return true
            return CODEC_MIME_TYPES[name]?.let(canDecode) ?: false
        }

        private val HLS_COPY_CODECS = setOf("h264", "hevc")

        // ffmpeg's codec names, as Jellyfin reports them.
        @OptIn(UnstableApi::class)
        private val CODEC_MIME_TYPES = mapOf(
            "h264" to MimeTypes.VIDEO_H264,
            "hevc" to MimeTypes.VIDEO_H265,
            "av1" to MimeTypes.VIDEO_AV1,
            "vp9" to MimeTypes.VIDEO_VP9,
            "vp8" to MimeTypes.VIDEO_VP8,
            "mpeg4" to MimeTypes.VIDEO_MP4V,
            "mpeg2video" to MimeTypes.VIDEO_MPEG2,
            "aac" to MimeTypes.AUDIO_AAC,
            "mp3" to MimeTypes.AUDIO_MPEG,
            "flac" to MimeTypes.AUDIO_FLAC,
            "opus" to MimeTypes.AUDIO_OPUS,
            "vorbis" to MimeTypes.AUDIO_VORBIS,
            "alac" to MimeTypes.AUDIO_ALAC,
            "ac3" to MimeTypes.AUDIO_AC3,
            "eac3" to MimeTypes.AUDIO_E_AC3,
            "dts" to MimeTypes.AUDIO_DTS,
            "truehd" to MimeTypes.AUDIO_TRUEHD,
        )
    }
}

/** What this phone has decoders for. */
object DeviceCodecs {
    private val mimeTypes: Set<String> by lazy {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .filterNot { it.isEncoder }
            .flatMap { it.supportedTypes.asList() }
            .mapTo(HashSet()) { it.lowercase() }
    }

    fun canDecode(mimeType: String): Boolean = mimeType.lowercase() in mimeTypes
}

/**
 * Never contains the access token: PlaybackService adds it as a header, which
 * keeps it out of logs and away from the apps connected to the media session.
 */
fun streamUrl(api: ApiClient, item: BaseItemDto, plan: StreamPlan): String {
    val deviceId = api.deviceInfo.id
    val isVideo = item.mediaType == MediaType.VIDEO
    return when (plan) {
        StreamPlan.Direct ->
            if (isVideo) {
                api.videosApi.getVideoStreamUrl(itemId = item.id, static = true, deviceId = deviceId)
            } else {
                api.audioApi.getAudioStreamUrl(itemId = item.id, static = true, deviceId = deviceId)
            }
        StreamPlan.Mp3 -> api.audioApi.getAudioStreamUrl(
            itemId = item.id,
            static = false,
            deviceId = deviceId,
            container = "mp3",
            audioCodec = "mp3",
            audioBitRate = AUDIO_BITRATE,
        )
        is StreamPlan.Hls -> api.dynamicHlsApi.getMasterHlsVideoPlaylistUrl(
            itemId = item.id,
            // A single-version item's media source shares the item's id.
            mediaSourceId = item.mediaSources?.firstOrNull()?.id ?: item.id.toString().replace("-", ""),
            deviceId = deviceId,
            // One transcoding job per playback, not per device.
            playSessionId = java.util.UUID.randomUUID().toString().replace("-", ""),
            videoCodec = plan.videoCodec,
            audioCodec = "aac",
            // HEVC in HLS is only specified for fragmented MP4.
            segmentContainer = if (plan.videoCodec == "hevc") "mp4" else "ts",
            videoBitRate = if (plan.copiesVideo) null else VIDEO_BITRATE,
            audioBitRate = VIDEO_AUDIO_BITRATE,
            maxAudioChannels = 2,
        )
    }
}
