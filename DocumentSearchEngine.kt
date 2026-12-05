package com.medad.reader.search

data class SearchMatch(
    val globalIndex: Int,
    val pageIndex: Int,
    val startOffset: Int,
    val endOffset: Int,
    val snippet: String
)

object DocumentSearchEngine {

    fun searchAcrossPages(
        pagesText: Map<Int, String>,
        query: String,
        ignoreCase: Boolean = true
    ): List<SearchMatch> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        val matches = mutableListOf<SearchMatch>()
        var globalIdx = 0

        for (pageIndex in pagesText.keys.sorted()) {
            val text = pagesText[pageIndex].orEmpty()
            if (text.isEmpty()) continue

            var searchFrom = 0
            while (searchFrom < text.length) {
                val foundAt = text.indexOf(trimmed, startIndex = searchFrom, ignoreCase = ignoreCase)
                if (foundAt < 0) break

                val snippetStart = (foundAt - 28).coerceAtLeast(0)
                val snippetEnd = (foundAt + trimmed.length + 36).coerceAtMost(text.length)
                val prefix = if (snippetStart > 0) "…" else ""
                val suffix = if (snippetEnd < text.length) "…" else ""
                val snippet = prefix + text.substring(snippetStart, snippetEnd).replace('\n', ' ') + suffix

                matches.add(
                    SearchMatch(
                        globalIndex = globalIdx++,
                        pageIndex = pageIndex,
                        startOffset = foundAt,
                        endOffset = foundAt + trimmed.length,
                        snippet = snippet
                    )
                )
                searchFrom = foundAt + trimmed.length.coerceAtLeast(1)
            }
        }
        return matches
    }

    fun nextMatchIndex(currentIndex: Int, totalMatches: Int): Int {
        if (totalMatches <= 0) return -1
        return (currentIndex + 1) % totalMatches
    }

    fun previousMatchIndex(currentIndex: Int, totalMatches: Int): Int {
        if (totalMatches <= 0) return -1
        return if (currentIndex <= 0) totalMatches - 1 else currentIndex - 1
    }
}
