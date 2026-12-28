package one.srz.finwatch.mobile

import one.srz.finwatch.mobile.library.NodeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The ids travel through Android Auto and back as opaque strings. */
class NodeIdTest {
    private val album = NodeId(NodeId.Type.ALBUM, "0a1b")

    @Test
    fun `ids survive the round trip, including their parents`() {
        val ids = NodeId.PHONE_CATEGORIES + listOf(
            NodeId.ROOT,
            album,
            NodeId(NodeId.Type.ITEM, "2c3d", album),
            NodeId(NodeId.Type.SHUFFLE, parent = NodeId.MUSIC),
        )
        for (id in ids) assertEquals(id, NodeId.parse(id.toString()))
    }

    @Test
    fun `malformed ids are rejected instead of crashing`() {
        for (text in listOf("", "album", "nonsense:1", "item:1@nonsense", "@", ":")) {
            assertNull(text, NodeId.parse(text))
        }
    }

    @Test
    fun `Android Auto shows at most four tabs, none of them video`() {
        assert(NodeId.CAR_CATEGORIES.size <= 4)
        assert(NodeId.MOVIES !in NodeId.CAR_CATEGORIES && NodeId.SERIES !in NodeId.CAR_CATEGORIES)
    }
}
