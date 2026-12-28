package one.srz.finwatch.mobile

import java.util.UUID
import one.srz.finwatch.mobile.library.Entry
import one.srz.finwatch.mobile.library.NodeId
import one.srz.finwatch.mobile.library.letterPositions
import one.srz.finwatch.mobile.library.lettersToOffer
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

class LettersTest {
    private fun entry(name: String?, sortName: String? = null, album: String? = null) = Entry(
        NodeId(NodeId.Type.ITEM, "x"),
        BaseItemDto(
            id = UUID.randomUUID(),
            type = BaseItemKind.MOVIE,
            mediaType = MediaType.VIDEO,
            name = name,
            sortName = sortName,
            album = album,
        ),
    )

    @Test
    fun `each letter leads to its first entry`() {
        val list = listOf(entry("12 Lamps"), entry("Ärger"), entry("azure"), entry("The Cave", sortName = "cave"))
        assertEquals(mapOf("#" to 0, "A" to 1, "C" to 3), letterPositions(NodeId.MOVIES, list))
    }

    @Test
    fun `track numbers in sort names don't count`() {
        val list = listOf(entry("Mike", sortName = "0001 - 0003 - Mike", album = "Zoo"))
        assertEquals(mapOf("M" to 0), letterPositions(NodeId.FAVORITES, list))
    }

    @Test
    fun `chapters are filed under their book`() {
        val list = listOf(entry("Chapter 1", album = "Emma"), entry("Chapter 2", album = "Emma"), entry("Faust"))
        assertEquals(mapOf("E" to 0, "F" to 2), letterPositions(NodeId.AUDIOBOOKS, list))
    }

    @Test
    fun `nameless entries and other scripts are reachable`() {
        val positions = letterPositions(NodeId.MUSIC, listOf(entry(null), entry("Bach"), entry("فيروز")))
        assertEquals(mapOf("#" to 0, "B" to 1, "ف" to 2), positions)
        val offered = lettersToOffer(positions)
        assertEquals(28, offered.size)
        assertEquals("ف", offered.last())
    }
}
