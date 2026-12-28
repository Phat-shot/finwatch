package one.srz.finwatch.mobile.library

/**
 * Address of a place in the library, used as Media3 mediaId and as the phone
 * UI's navigation target, so the car and the phone browse the same tree.
 *
 * Written as `type:value`, plus `@parent` for nodes that only make sense in
 * context: a track remembers the list it was picked from, so that playing it
 * can queue up the rest of that list.
 */
data class NodeId(val type: Type, val value: String = "", val parent: NodeId? = null) {

    enum class Type(val key: String) {
        ROOT("root"),
        CATEGORY("cat"),
        ARTIST("artist"),
        ALBUM("album"),
        PLAYLIST("playlist"),
        FOLDER("folder"),
        ITEM("item"),
        SHUFFLE("shuffle"),
    }

    val isPlayable: Boolean get() = type == Type.ITEM || type == Type.SHUFFLE

    /** Whether "shuffle everything in here" is a sensible offer. */
    val canShuffle: Boolean
        get() = when (type) {
            Type.ARTIST, Type.ALBUM, Type.PLAYLIST, Type.FOLDER -> true
            Type.CATEGORY -> this == MUSIC || this == FAVORITES
            else -> false
        }

    override fun toString(): String = "${type.key}:$value" + (parent?.let { "@$it" } ?: "")

    companion object {
        val ROOT = NodeId(Type.ROOT)
        val MUSIC = NodeId(Type.CATEGORY, "music")
        val AUDIOBOOKS = NodeId(Type.CATEGORY, "audiobooks")
        val PLAYLISTS = NodeId(Type.CATEGORY, "playlists")
        val FAVORITES = NodeId(Type.CATEGORY, "favorites")
        val SERIES = NodeId(Type.CATEGORY, "series")
        val MOVIES = NodeId(Type.CATEGORY, "movies")

        /** The car's tabs. Android Auto shows at most four, audio only. */
        val CAR_CATEGORIES = listOf(MUSIC, PLAYLISTS, FAVORITES, AUDIOBOOKS)

        val PHONE_CATEGORIES = listOf(MUSIC, MOVIES, SERIES, PLAYLISTS, FAVORITES, AUDIOBOOKS)

        /** Null for anything malformed: ids also arrive from other apps. */
        fun parse(text: String): NodeId? {
            val own = text.substringBefore('@')
            val type = Type.entries.find { it.key == own.substringBefore(':') } ?: return null
            if (':' !in own) return null
            val parent = if ('@' in text) parse(text.substringAfter('@')) ?: return null else null
            return NodeId(type, own.substringAfter(':'), parent)
        }
    }
}
