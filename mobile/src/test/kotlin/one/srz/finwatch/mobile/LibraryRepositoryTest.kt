package one.srz.finwatch.mobile

import java.util.UUID
import one.srz.finwatch.mobile.library.Entry
import one.srz.finwatch.mobile.library.LibraryRepository
import one.srz.finwatch.mobile.library.NodeId
import one.srz.finwatch.mobile.playback.page
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryRepositoryTest {
    private val playlist = NodeId(NodeId.Type.PLAYLIST, "p")

    private fun item(kind: BaseItemKind, mediaType: MediaType, folder: Boolean = false) =
        BaseItemDto(id = UUID.randomUUID(), type = kind, mediaType = mediaType, isFolder = folder)

    @Test
    fun `video never reaches the car's media browser`() {
        val movie = item(BaseItemKind.MOVIE, MediaType.VIDEO)
        val clip = item(BaseItemKind.MUSIC_VIDEO, MediaType.VIDEO)
        assertNull(LibraryRepository.entry(playlist, movie, audioOnly = true))
        assertNull(LibraryRepository.entry(playlist, clip, audioOnly = true))
        assertNotNull(LibraryRepository.entry(playlist, movie, audioOnly = false))
    }

    @Test
    fun `tracks remember the list they came from`() {
        val track = item(BaseItemKind.AUDIO, MediaType.AUDIO)
        val id = LibraryRepository.entry(playlist, track, audioOnly = true)?.id
        assertEquals(NodeId(NodeId.Type.ITEM, track.id.toString(), playlist), id)
    }

    @Test
    fun `things that cannot be played are left out`() {
        assertNull(LibraryRepository.entry(playlist, item(BaseItemKind.PHOTO, MediaType.PHOTO), audioOnly = false))
        assertNull(LibraryRepository.entry(playlist, item(BaseItemKind.BOOK, MediaType.BOOK), audioOnly = false))
    }

    @Test
    fun `long queues are cut around the chosen track`() {
        val entries = List(2000) {
            Entry(NodeId(NodeId.Type.ITEM, "$it"), item(BaseItemKind.AUDIO, MediaType.AUDIO))
        }
        for (index in listOf(0, 50, 1000, 1999)) {
            val queue = LibraryRepository.window(entries, index)
            assertEquals(500, queue.entries.size)
            assertEquals("$index", queue.entries[queue.startIndex].id.value)
        }
    }

    @Test
    fun `paging copes with Android Auto asking for everything`() {
        val list = List(5) { it }
        assertEquals(list, list.page(0, Int.MAX_VALUE))
        assertEquals(emptyList<Int>(), list.page(3, Int.MAX_VALUE))
        assertEquals(listOf(2, 3), list.page(1, 2))
        assertEquals(listOf(4), list.page(2, 2))
    }
}
