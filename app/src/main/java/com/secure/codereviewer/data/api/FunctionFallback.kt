package com.secure.codereviewer.data.api

/**
 * Rebuilds the per-function list from a stored `commented_code` block.
 *
 * Why this exists: the backend returns `functions[]` only from a live
 * `/analyze` call. The history table stores `commented_code`, not that array,
 * so a history row arrives with no function data and the Functions tab and the
 * tappable calls disappear after a restart.
 *
 * The commented code already contains everything needed, because the backend
 * writes one Doxygen block per function:
 *
 * ```
 * ┌ Doxygen block ──────────────────────────────
 * │ Function: calculateTotal
 * │ Summary: Computes the sum of elements.
 * │ Inputs: const vector<double>& marks
 * │ Returns: double
 * └─────────────────────────────────────────────
 * double calculateTotal(const vector<double>& marks) { ... }
 * ```
 *
 * So we find every such block, slice from one block to the next, and rebuild
 * the same [FunctionAnalysisItem] shape the live API returns. Line numbers
 * refer to the commented code (what the screen displays), not the original
 * source — good enough for the "Lines X–Y" label, and no slicing is done with
 * them anywhere.
 *
 * Returns an empty list when the code has no markers, so callers can keep the
 * existing "no per-function data" fallback message.
 */
fun deriveFunctionsFromCommentedCode(commentedCode: String): List<FunctionAnalysisItem> {
    if (commentedCode.isBlank()) return emptyList()

    val markers = DOC_BLOCK.findAll(commentedCode)
        .mapNotNull { block ->
            val name = FUNCTION_MARKER.find(block.value)?.groupValues?.get(1)
                ?: return@mapNotNull null
            Marker(
                name = name,
                start = block.range.first,
                blockEndExclusive = block.range.last + 1,
                block = block.value
            )
        }
        .toList()

    if (markers.isEmpty()) return emptyList()

    return markers.mapIndexed { index, marker ->
        // One function runs until the next Doxygen block starts.
        val endExclusive = markers.getOrNull(index + 1)?.start ?: commentedCode.length
        val slice = commentedCode.substring(marker.start, endExclusive).trimEnd()

        // `code` is the same slice without the leading doc block, matching the
        // backend's contract (commented_code = docs + code, code = code only).
        val bodyStart = (marker.blockEndExclusive - marker.start).coerceIn(0, slice.length)
        val rawCode = slice.substring(bodyStart).trimStart()

        val summary = SUMMARY_LINE.find(marker.block)?.groupValues?.get(1)?.trim()
        val inputs = INPUTS_LINE.find(marker.block)?.groupValues?.get(1)?.trim()
            ?.takeUnless { it.startsWith("none", ignoreCase = true) }
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.takeIf { it.isNotEmpty() }
        val returns = RETURNS_LINE.find(marker.block)?.groupValues?.get(1)?.trim()

        FunctionAnalysisItem(
            name = marker.name,
            start_line = lineNumberAt(commentedCode, marker.start),
            end_line = lineNumberAt(
                commentedCode,
                (marker.start + slice.length - 1).coerceAtLeast(marker.start)
            ),
            code = rawCode,
            commented_code = slice,
            documentation = DocEntry(
                function = marker.name,
                description = summary,
                parameters = inputs,
                returns = returns
            ),
            // Deliberately null: the Summary already appears under
            // "Documentation". Setting it here would print the same sentence twice.
            explanation = null
        )
    }
}

private data class Marker(
    val name: String,
    val start: Int,
    val blockEndExclusive: Int,
    val block: String
)

private val DOC_BLOCK = Regex("/\\*\\*[\\s\\S]*?\\*/")
private val FUNCTION_MARKER = Regex("Function:\\s*([A-Za-z_]\\w*)")
private val SUMMARY_LINE = Regex("Summary:\\s*(.+)")
private val INPUTS_LINE = Regex("Inputs:\\s*(.+)")
private val RETURNS_LINE = Regex("Returns:\\s*(.+)")

/** 1-based line number of [index] inside [text]. */
private fun lineNumberAt(text: String, index: Int): Int {
    if (index <= 0) return 1
    val limit = index.coerceAtMost(text.lastIndex)
    var line = 1
    var i = 0
    while (i < limit) {
        if (text[i] == '\n') line++
        i++
    }
    return line
}
