package com.secure.codereviewer.data.api

import com.google.gson.annotations.SerializedName

data class StructureRequest(
    val code: String
)

data class ConditionCounts(
    @SerializedName("if_count") val ifCount: Int = 0,
    @SerializedName("else_if_count") val elseIfCount: Int = 0,
    @SerializedName("else_count") val elseCount: Int = 0,
    @SerializedName("switch_count") val switchCount: Int = 0,
    @SerializedName("case_count") val caseCount: Int = 0,
    @SerializedName("default_count") val defaultCount: Int = 0,
    @SerializedName("ternary_count") val ternaryCount: Int = 0,
    val total: Int = 0
)

data class BooleanCounts(
    @SerializedName("and_count") val andCount: Int = 0,
    @SerializedName("or_count") val orCount: Int = 0,
    @SerializedName("not_count") val notCount: Int = 0,
    val total: Int = 0
)

data class LoopCounts(
    @SerializedName("for_count") val forCount: Int = 0,
    @SerializedName("range_for_count") val rangeForCount: Int = 0,
    @SerializedName("while_count") val whileCount: Int = 0,
    @SerializedName("do_while_count") val doWhileCount: Int = 0,
    val total: Int = 0
)

data class ScopeItem(
    val kind: String,
    val label: String,
    @SerializedName("start_line") val startLine: Int,
    @SerializedName("end_line") val endLine: Int
)

data class LoopDetail(
    val id: Int,
    @SerializedName("loop_type") val loopType: String,
    val header: String,
    @SerializedName("start_line") val startLine: Int,
    @SerializedName("end_line") val endLine: Int,
    @SerializedName("nesting_depth") val nestingDepth: Int,
    val scopes: List<ScopeItem> = emptyList(),
    val code: String
)

data class FunctionBreakdown(
    val name: String,
    @SerializedName("start_line") val startLine: Int,
    @SerializedName("end_line") val endLine: Int,
    @SerializedName("line_count") val lineCount: Int,
    val conditions: ConditionCounts,
    val booleans: BooleanCounts,
    val loops: LoopCounts,
    val code: String
)

data class StructureResponse(
    val conditions: ConditionCounts,
    val booleans: BooleanCounts,
    @SerializedName("loops_summary") val loopsSummary: LoopCounts,
    val functions: List<FunctionBreakdown> = emptyList(),
    val loops: List<LoopDetail> = emptyList(),
    val parser: String = "tree-sitter"
)
