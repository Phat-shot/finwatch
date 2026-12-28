package one.srz.finwatch.mobile.library

import java.text.Normalizer
import java.util.Locale
import org.jellyfin.sdk.model.api.BaseItemDto

/** Stands for everything that doesn't start with a letter. */
const val OTHER_LETTER = "#"

private val LATIN = ('A'..'Z').map { it.toString() }
private val DIACRITICS = Regex("\\p{Mn}+")

/** What a category's list is sorted by, folded so that Ä counts as A. */
internal fun sortKey(category: NodeId, item: BaseItemDto): String {
    val text = when (category) {
        // The server's sort name of a track starts with its track number.
        NodeId.FAVORITES -> item.name
        // Most audiobooks are one track per chapter, with the book as album.
        NodeId.AUDIOBOOKS -> item.album ?: item.name
        // Leaves out articles: "The Matrix" is found under M.
        else -> item.sortName ?: item.name
    }
    return Normalizer.normalize(text.orEmpty().trim(), Normalizer.Form.NFD)
        .replace(DIACRITICS, "")
        .lowercase(Locale.ROOT)
}

/** Where each letter starts in a category's list. */
fun letterPositions(category: NodeId, entries: List<Entry>): Map<String, Int> {
    val positions = mutableMapOf<String, Int>()
    entries.forEachIndexed { index, entry ->
        val first = sortKey(category, entry.item).firstOrNull()
        val letter = if (first?.isLetter() == true) first.uppercase(Locale.ROOT) else OTHER_LETTER
        positions.putIfAbsent(letter, index)
    }
    return positions
}

/** The letters to offer: always A to Z, plus other scripts where they occur. */
fun lettersToOffer(positions: Map<String, Int>): List<String> =
    listOf(OTHER_LETTER) + LATIN + (positions.keys - OTHER_LETTER - LATIN.toSet()).sorted()
