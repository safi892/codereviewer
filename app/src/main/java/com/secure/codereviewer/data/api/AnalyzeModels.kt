package com.secure.codereviewer.data.api

import com.google.gson.annotations.SerializedName

/**
 * Request sent to POST /analyze.
 * - [code]: C++ code to analyze.
 * - [output_language]: "english" or "roman_urdu".
 * - [source]: Client tag, e.g. "android".
 */
data class AnalyzeRequest(
    @SerializedName("code")
    val code: String,
    @SerializedName("output_language")
    val output_language: String = "english",
    @SerializedName("source")
    val source: String = "android"
)

/**
 * Response returned from POST /analyze.
 */
data class AnalyzeResponse(
    @SerializedName("input_code")
    val input_code: String,
    @SerializedName("commented_code")
    val commented_code: String,
    @SerializedName("explanation")
    val explanation: String,
    // Gson allocates Kotlin data classes without calling the constructor, so
    // defaults are NOT applied for missing JSON keys. Optional fields must be
    // nullable and defaulted at the use site or an older backend will NPE.
    @SerializedName("needs_review")
    val needs_review: Boolean? = null,
    @SerializedName("review_reasons")
    val review_reasons: List<String>? = null,
    @SerializedName("functions")
    val functions: List<FunctionAnalysisItem>? = null
)

/**
 * Rule-based documentation for one function (name, description, parameters, return type).
 */
data class DocEntry(
    @SerializedName("function")
    val function: String,
    @SerializedName("description")
    val description: String? = null,
    @SerializedName("parameters")
    val parameters: List<String>? = null,
    @SerializedName("returns")
    val returns: String? = null
)

/**
 * One function from POST /analyze, isolated from the rest of the file.
 *
 * Line numbers refer to the ORIGINAL source, not to [commented_code]. The
 * backend slices [commented_code] using its own AST, so the client should use
 * [commented_code] for display and never slice [input_code] with these ranges.
 */
data class FunctionAnalysisItem(
    @SerializedName("name")
    val name: String,
    @SerializedName("start_line")
    val start_line: Int,
    @SerializedName("end_line")
    val end_line: Int,
    @SerializedName("code")
    val code: String,
    @SerializedName("commented_code")
    val commented_code: String,
    @SerializedName("documentation")
    val documentation: DocEntry? = null,
    @SerializedName("explanation")
    val explanation: String? = null
)

/**
 * One row of a unified diff. [kind] is "context", "added" or "removed".
 */
data class DiffRow(
    @SerializedName("kind")
    val kind: String,
    @SerializedName("old_line")
    val old_line: Int? = null,
    @SerializedName("new_line")
    val new_line: Int? = null,
    @SerializedName("text")
    val text: String
)

/**
 * One function from POST /optimize, with its own rewrite, verification and diff.
 */
data class FunctionOptimizationItem(
    @SerializedName("name")
    val name: String,
    @SerializedName("start_line")
    val start_line: Int,
    @SerializedName("end_line")
    val end_line: Int,
    @SerializedName("original_code")
    val original_code: String,
    @SerializedName("optimized_code")
    val optimized_code: String,
    @SerializedName("changed")
    val changed: Boolean = false,
    @SerializedName("verified")
    val verified: Boolean = true,
    @SerializedName("speedup")
    val speedup: Double = 1.0,
    @SerializedName("note")
    val note: String? = null,
    @SerializedName("diff")
    val diff: List<DiffRow>? = null
)

/**
 * Request sent to POST /validate-code.
 * Lightweight syntax check without calling the AI model or database.
 */
data class CodeValidationRequest(
    @SerializedName("code")
    val code: String
)

/**
 * Single line edit proposed inside [SuggestedFix].
 */
data class CodeFixEdit(
    @SerializedName("line")
    val line: Int,
    @SerializedName("before")
    val before: String,
    @SerializedName("after")
    val after: String
)

/**
 * Candidate punctuation/syntax auto-fix (e.g. missing semicolon or closing bracket).
 */
data class SuggestedFix(
    @SerializedName("code")
    val code: String,
    @SerializedName("description")
    val description: String,
    @SerializedName("edits")
    val edits: List<CodeFixEdit> = emptyList()
)

/**
 * Response returned from POST /validate-code.
 */
data class CodeValidationResponse(
    @SerializedName("valid")
    val valid: Boolean,
    @SerializedName("message")
    val message: String,
    @SerializedName("line")
    val line: Int? = null,
    @SerializedName("suggested_fix")
    val suggested_fix: SuggestedFix? = null
)

/**
 * Request sent to POST /optimize.
 * Asks the backend to convert recursion into an iterative loop.
 */
data class OptimizeRequest(
    @SerializedName("code")
    val code: String,
    @SerializedName("source")
    val source: String = "android",
    @SerializedName("mode")
    val mode: String = "loop"
)

/**
 * Response returned from POST /optimize.
 * Contains the rewritten loop code and verification status.
 */
data class OptimizeResponse(
    @SerializedName("input_code")
    val input_code: String,
    @SerializedName("code")
    val code: String,
    @SerializedName("changed")
    val changed: Boolean,
    @SerializedName("verified")
    val verified: Boolean,
    @SerializedName("speedup")
    val speedup: Double = 0.0,
    @SerializedName("note")
    val note: String = "",
    @SerializedName("explanation")
    val explanation: String = "",
    @SerializedName("functions")
    val functions: List<FunctionOptimizationItem>? = null
)

/**
 * Individual analysis history entry from the database.
 */
data class HistoryEntry(
    @SerializedName("id")
    val id: Int,
    @SerializedName("input_code")
    val input_code: String,
    @SerializedName("commented_code")
    val commented_code: String,
    @SerializedName("explanation")
    val explanation: String,
    @SerializedName("source")
    val source: String?,
    @SerializedName("created_at")
    val created_at: String,
    @SerializedName("optimized_code")
    val optimized_code: String? = null,
    @SerializedName("optimization_verified")
    val optimization_verified: Boolean? = null,
    @SerializedName("speedup")
    val speedup: Double? = null,
    @SerializedName("optimization_note")
    val optimization_note: String? = null
)

/**
 * Paginated list response from GET /analyze/history.
 */
data class HistoryListResponse(
    @SerializedName("items")
    val items: List<HistoryEntry>,
    @SerializedName("total")
    val total: Int,
    @SerializedName("limit")
    val limit: Int,
    @SerializedName("offset")
    val offset: Int
)
