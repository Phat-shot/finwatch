package one.srz.finwatch.mobile

import androidx.media3.common.MimeTypes
import one.srz.finwatch.mobile.playback.StreamPlan
import one.srz.finwatch.mobile.ui.formatTime
import org.junit.Assert.assertEquals
import org.junit.Test

class StreamPlanTest {
    private val phone: (String) -> Boolean = {
        it in setOf(MimeTypes.VIDEO_H264, MimeTypes.VIDEO_H265, MimeTypes.VIDEO_VP9, MimeTypes.AUDIO_AAC, MimeTypes.AUDIO_FLAC)
    }

    @Test
    fun `plays directly whatever the phone can decode`() {
        assertEquals(StreamPlan.Direct, StreamPlan.forVideo("h264", listOf("aac"), phone))
        assertEquals(StreamPlan.Direct, StreamPlan.forVideo("HEVC", listOf("dts", "aac"), phone))
        assertEquals(StreamPlan.Direct, StreamPlan.forVideo("h264", emptyList(), phone))
        assertEquals(StreamPlan.Direct, StreamPlan.forVideo(null, emptyList(), phone))
    }

    @Test
    fun `converts only the sound if the picture is fine`() {
        assertEquals(StreamPlan.Hls("h264", copiesVideo = true), StreamPlan.forVideo("h264", listOf("dts"), phone))
        assertEquals(StreamPlan.Hls("hevc", copiesVideo = true), StreamPlan.forVideo("hevc", listOf("truehd"), phone))
    }

    @Test
    fun `converts the picture if there is no decoder or HLS can't carry it`() {
        val converted = StreamPlan.Hls("h264", copiesVideo = false)
        assertEquals(converted, StreamPlan.forVideo("av1", listOf("aac"), phone))
        assertEquals(converted, StreamPlan.forVideo("vc1", listOf("aac"), phone))
        assertEquals(converted, StreamPlan.forVideo("vp9", listOf("dts"), phone))
    }

    @Test
    fun `audio falls back to MP3`() {
        assertEquals(StreamPlan.Direct, StreamPlan.forAudio("flac", phone))
        assertEquals(StreamPlan.Direct, StreamPlan.forAudio("pcm_s16le", phone))
        assertEquals(StreamPlan.Direct, StreamPlan.forAudio(null, phone))
        assertEquals(StreamPlan.Mp3, StreamPlan.forAudio("wmav2", phone))
    }

    @Test
    fun `time shows hours only when there are any`() {
        assertEquals("03:05", formatTime(185_000))
        assertEquals("1:01:01", formatTime(3_661_000))
    }
}
