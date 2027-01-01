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
    val source: String = "android",
    @SerializedName("title")
    val title: String? = null,
    @SerializedName("parent_id")
    val parent_id: Int? = null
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
 * `auto` is deliberate: `loop` makes the backend short-circuit on code that
 * is already iterative, so the Optimize button could only ever echo the input.
 */
data class OptimizeRequest(
    @SerializedName("code")
    val code: String,
    @SerializedName("source")
    val source: String = "android",
    @SerializedName("mode")
    val mode: String = "auto",
    @SerializedName("title")
    val title: String? = null,
    @SerializedName("parent_id")
    val parent_id: Int? = null
)

/** One line the rewrite changed, with a reason from a deterministic check. */
data class ChangeExplanation(
    @SerializedName("kind")
    val kind: String,
    @SerializedName("line")
    val line: Int,
    @SerializedName("code")
    val code: String,
    @SerializedName("reason")
    val reason: String? = null,
    @SerializedName("rule")
    val rule: String? = null
)

/** One finding from POST /defects (compiler, cppcheck, parse tree or timeout). */
data class DefectFinding(
    @SerializedName("rule")
    val rule: String,
    @SerializedName("line")
    val line: Int,
    @SerializedName("code")
    val code: String = "",
    @SerializedName("message")
    val message: String,
    @SerializedName("certain")
    val certain: Boolean = false,
    @SerializedName("tier")
    val tier: Int = 0
)

data class DefectsRequest(
    @SerializedName("code")
    val code: String
)

data class DefectsResponse(
    @SerializedName("input_code")
    val input_code: String = "",
    @SerializedName("compile_error")
    val compile_error: String? = null,
    @SerializedName("findings")
    val findings: List<DefectFinding>? = null,
    @SerializedName("tiers_run")
    val tiers_run: Map<String, Boolean>? = null
)

data class CodeFileItem(
    @SerializedName("name")
    val name: String,
    @SerializedName("content")
    val content: String
)

data class DeduplicateRequest(
    @SerializedName("files")
    val files: List<CodeFileItem>
)

data class DuplicateFinding(
    @SerializedName("file")
    val file: String = "",
    @SerializedName("start_line")
    val startLine: Int = 0,
    @SerializedName("end_line")
    val endLine: Int = 0,
    @SerializedName("duplicate_of_file")
    val duplicateOfFile: String = "",
    @SerializedName("duplicate_of_line")
    val duplicateOfLine: Int = 0,
    @SerializedName("snippet")
    val snippet: String = ""
)

data class DeduplicateResponse(
    @SerializedName("duplicates")
    val duplicates: List<DuplicateFinding> = emptyList(),
    @SerializedName("deduplicated_files")
    val deduplicatedFiles: List<CodeFileItem> = emptyList(),
    @SerializedName("total_duplicates")
    val totalDuplicates: Int = 0
)

data class TopUserItem(
    @SerializedName("id")
    val id: Int = 0,
    @SerializedName("name")
    val name: String = "",
    @SerializedName("analyze_count")
    val analyzeCount: Int = 0,
    @SerializedName("optimize_count")
    val optimizeCount: Int = 0,
    @SerializedName("total_count")
    val totalCount: Int = 0
)

data class TopUsersResponse(
    @SerializedName("sort_by")
    val sortBy: String = "total",
    @SerializedName("users")
    val users: List<TopUserItem> = emptyList()
)

/**
 * Response returned from POST /optimize.
 * Contains the rewritten code, verification status and the evidence for it.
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
    @SerializedName("commented_code")
    val commented_code: String? = null,
    @SerializedName("changes")
    val changes: List<ChangeExplanation>? = null,
    @SerializedName("changes_summary")
    val changes_summary: String? = null,
    @SerializedName("diff")
    val diff: List<DiffRow>? = null,
    @SerializedName("functions")
    val functions: List<FunctionOptimizationItem>? = null
)

/**
 * Individual analysis history entry from the database.
 */
data class HistoryEntry(
    @SerializedName("id")
    val id: Int,
    @SerializedName("title")
    val title: String? = null,
    @SerializedName("parent_id")
    val parent_id: Int? = null,
    @SerializedName("version")
    val version: Int = 1,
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

data class HistoryVersionsResponse(
    @SerializedName("root_id")
    val root_id: Int,
    @SerializedName("title")
    val title: String? = null,
    @SerializedName("versions")
    val versions: List<HistoryEntry> = emptyList()
)

data class HistoryDiffLine(
    @SerializedName("kind")
    val kind: String,
    @SerializedName("text")
    val text: String
)

data class HistoryDiffResponse(
    @SerializedName("old_id")
    val old_id: Int,
    @SerializedName("new_id")
    val new_id: Int,
    @SerializedName("old_version")
    val old_version: Int,
    @SerializedName("new_version")
    val new_version: Int,
    @SerializedName("title")
    val title: String? = null,
    @SerializedName("added_functions")
    val added_functions: List<String> = emptyList(),
    @SerializedName("removed_functions")
    val removed_functions: List<String> = emptyList(),
    @SerializedName("modified_functions")
    val modified_functions: List<String> = emptyList(),
    @SerializedName("complexity_delta")
    val complexity_delta: Int = 0,
    @SerializedName("complexity_increased")
    val complexity_increased: Boolean = false,
    @SerializedName("lines")
    val lines: List<HistoryDiffLine> = emptyList()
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
