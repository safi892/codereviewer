package com.secure.codereviewer.ui.screens.documentation

import com.secure.codereviewer.data.api.AnalyzeResponse
import com.secure.codereviewer.data.api.ChangeExplanation
import com.secure.codereviewer.data.api.DefectsResponse
import com.secure.codereviewer.data.api.DiffRow
import com.secure.codereviewer.data.api.FunctionAnalysisItem
import com.secure.codereviewer.data.api.FunctionOptimizationItem
import com.secure.codereviewer.data.api.OptimizeResponse
import com.secure.codereviewer.data.api.deriveFunctionsFromCommentedCode

/**
 * Everything the Documentation screen needs, in one value.
 *
 * Before this existed the screen took seven separate `pendingDoc*` values from
 * MainApp. Adding per-function data would have made that nine or ten. Keeping
 * the payload as one object also makes it safe to hoist into MainApp: passing
 * an immutable value across screens cannot leave half the arguments stale.
 *
 * The two function lists are optional on purpose. The backend only returns
 * them for fresh analyses. History rows and older servers are rebuilt from the
 * Doxygen markers in the stored code, and stay empty when there are none — the
 * screen then falls back to its whole-file view.
 */
data class DocumentationPayload(
    val explanation: String = "",
    val commentedCode: String = "",
    val optimizedCode: String? = null,
    val optimizationVerified: Boolean = false,
    val speedup: Double = 0.0,
    val optimizationNote: String? = null,
    val fileName: String = "analysis.cpp",
    val analysisFunctions: List<FunctionAnalysisItem> = emptyList(),
    val optimizationFunctions: List<FunctionOptimizationItem> = emptyList(),
    val needsReview: Boolean = false,
    val reviewReasons: List<String> = emptyList(),
    val changes: List<ChangeExplanation> = emptyList(),
    val changesSummary: String = "",
    val diff: List<DiffRow> = emptyList(),
    val defects: DefectsResponse? = null
) {
    companion object {
        /** Payload for the Analyze button, optionally merged with a concurrent optimize result. */
        fun fromAnalysis(
            result: AnalyzeResponse,
            optimized: OptimizeResponse?,
            fileName: String,
            defects: DefectsResponse? = null
        ): DocumentationPayload = DocumentationPayload(
            explanation = result.explanation.ifBlank { optimized?.explanation ?: "" },
            commentedCode = result.commented_code,
            // Show the annotated rewrite when the backend sent one. It is the
            // same code the web client shows, and its Doxygen markers keep
            // function names tappable in the Optimized view too.
            optimizedCode = optimized?.commented_code?.takeIf { it.isNotBlank() } ?: optimized?.code,
            optimizationVerified = optimized?.verified ?: false,
            speedup = optimized?.speedup ?: 0.0,
            optimizationNote = optimized?.note?.takeIf { it.isNotBlank() },
            fileName = fileName,
            // Older servers omit functions[]; rebuild them from the Doxygen
            // markers the backend already wrote into commented_code.
            analysisFunctions = result.functions.orEmpty()
                .ifEmpty { deriveFunctionsFromCommentedCode(result.commented_code) },
            optimizationFunctions = optimized?.functions.orEmpty(),
            needsReview = result.needs_review == true,
            reviewReasons = result.review_reasons.orEmpty(),
            changes = optimized?.changes.orEmpty(),
            changesSummary = optimized?.changes_summary.orEmpty(),
            diff = optimized?.diff.orEmpty(),
            defects = defects
        )

        /** Payload for the Optimize button, which runs without a preceding analysis. */
        fun fromOptimization(
            optimized: OptimizeResponse,
            fileName: String,
            defects: DefectsResponse? = null
        ): DocumentationPayload = DocumentationPayload(
            explanation = optimized.explanation,
            // The web client shows the annotated rewrite when the server sent
            // one. `code` alone drops every Doxygen comment on this screen.
            commentedCode = optimized.commented_code?.takeIf { it.isNotBlank() } ?: optimized.code,
            optimizedCode = optimized.commented_code?.takeIf { it.isNotBlank() } ?: optimized.code,
            optimizationVerified = optimized.verified,
            speedup = optimized.speedup,
            optimizationNote = optimized.note.takeIf { it.isNotBlank() },
            fileName = fileName,
            // An optimize-only run still benefits from a Functions tab when the
            // optimized code keeps the Doxygen markers.
            analysisFunctions = deriveFunctionsFromCommentedCode(
                optimized.commented_code?.takeIf { it.isNotBlank() } ?: optimized.code
            ),
            optimizationFunctions = optimized.functions.orEmpty(),
            needsReview = false,
            reviewReasons = emptyList(),
            changes = optimized.changes.orEmpty(),
            changesSummary = optimized.changes_summary.orEmpty(),
            diff = optimized.diff.orEmpty(),
            defects = defects
        )

        /**
         * Payload for a row restored from history.
         *
         * History stores the commented code but never the `functions[]` array,
         * so the list is rebuilt from the same markers the backend generated.
         * Without this, a cached result loses its Functions tab and its
         * clickable calls as soon as the app restarts.
         */
        fun fromHistory(
            explanation: String,
            commentedCode: String,
            inputCode: String,
            optimizedCode: String?,
            optimizationVerified: Boolean,
            speedup: Double,
            optimizationNote: String?,
            fileName: String
        ): DocumentationPayload {
            val code = commentedCode.ifBlank { inputCode }
            return DocumentationPayload(
                explanation = explanation,
                commentedCode = code,
                optimizedCode = optimizedCode,
                optimizationVerified = optimizationVerified,
                speedup = speedup,
                optimizationNote = optimizationNote,
                fileName = fileName,
                analysisFunctions = deriveFunctionsFromCommentedCode(code),
                optimizationFunctions = emptyList()
            )
        }
        /**
         * Payload for code another user shared. When the sender's analysis was
         * shared with it, the reader sees the same explanation and annotated
         * code; a code-only share (from the editor) falls back to the sender's
         * note and the raw source.
         */
        fun fromShare(
            senderName: String,
            note: String?,
            code: String,
            fileName: String,
            createdAt: String,
            explanation: String? = null,
            commentedCode: String? = null
        ): DocumentationPayload {
            val header = "Shared by $senderName · ${createdAt.take(16).replace('T', ' ')}"
            val shownCode = commentedCode?.takeIf { it.isNotBlank() } ?: code
            return DocumentationPayload(
                explanation = explanation?.takeIf { it.isNotBlank() }
                    ?: listOfNotNull(header, note?.takeIf { it.isNotBlank() }).joinToString("\n\n"),
                commentedCode = shownCode,
                fileName = fileName,
                analysisFunctions = deriveFunctionsFromCommentedCode(shownCode)
            )
        }
    }
}
