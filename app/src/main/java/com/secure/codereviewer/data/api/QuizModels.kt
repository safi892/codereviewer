package com.secure.codereviewer.data.api

import com.google.gson.annotations.SerializedName

data class CreateQuizRequest(
    @SerializedName("title")
    val title: String,
    @SerializedName("description")
    val description: String,
    @SerializedName("required_rules")
    val requiredRules: List<String>,
    @SerializedName("student_ids")
    val studentIds: List<Int>,
    @SerializedName("allow_resubmit")
    val allowResubmit: Boolean = true
)

data class SubmitQuizRequest(
    @SerializedName("file_name")
    val fileName: String = "solution.cpp",
    @SerializedName("code")
    val code: String
)

data class QuizSummary(
    @SerializedName("id")
    val id: Int = 0,
    @SerializedName("teacher_id")
    val teacherId: Int = 0,
    @SerializedName("teacher_name")
    val teacherName: String = "",
    @SerializedName("title")
    val title: String = "",
    @SerializedName("description")
    val description: String = "",
    @SerializedName("required_rules")
    val requiredRules: List<String> = emptyList(),
    @SerializedName("allow_resubmit")
    val allowResubmit: Boolean = true,
    @SerializedName("created_at")
    val createdAt: String = "",
    @SerializedName("assigned_count")
    val assignedCount: Int = 0,
    @SerializedName("submitted_count")
    val submittedCount: Int = 0,
    @SerializedName("my_submitted")
    val mySubmitted: Boolean = false,
    @SerializedName("my_is_passing")
    val myIsPassing: Boolean? = null,
    @SerializedName("my_attempt_count")
    val myAttemptCount: Int = 0
)

data class QuizListResponse(
    @SerializedName("items")
    val items: List<QuizSummary> = emptyList()
)

data class QuizSubmissionResult(
    @SerializedName("id")
    val id: Int = 0,
    @SerializedName("quiz_id")
    val quizId: Int = 0,
    @SerializedName("student_id")
    val studentId: Int = 0,
    @SerializedName("student_name")
    val studentName: String = "",
    @SerializedName("file_name")
    val fileName: String = "",
    @SerializedName("code")
    val code: String = "",
    @SerializedName("compiles")
    val compiles: Boolean = false,
    @SerializedName("compile_error")
    val compileError: String? = null,
    @SerializedName("rules_passed")
    val rulesPassed: List<String> = emptyList(),
    @SerializedName("rules_failed")
    val rulesFailed: List<String> = emptyList(),
    @SerializedName("rule_details")
    val ruleDetails: Map<String, String> = emptyMap(),
    @SerializedName("is_passing")
    val isPassing: Boolean = false,
    @SerializedName("attempt_count")
    val attemptCount: Int = 1,
    @SerializedName("submitted_at")
    val submittedAt: String = ""
)

data class QuizDetailResponse(
    @SerializedName("quiz")
    val quiz: QuizSummary,
    @SerializedName("my_submission")
    val mySubmission: QuizSubmissionResult? = null
)

data class QuizPendingStudent(
    @SerializedName("id")
    val id: Int = 0,
    @SerializedName("name")
    val name: String = ""
)

data class QuizReportStudentRow(
    @SerializedName("student_id")
    val studentId: Int = 0,
    @SerializedName("student_name")
    val studentName: String = "",
    @SerializedName("file_name")
    val fileName: String = "",
    @SerializedName("code")
    val code: String = "",
    @SerializedName("compiles")
    val compiles: Boolean = false,
    @SerializedName("compile_error")
    val compileError: String? = null,
    @SerializedName("rules_passed")
    val rulesPassed: List<String> = emptyList(),
    @SerializedName("rules_failed")
    val rulesFailed: List<String> = emptyList(),
    @SerializedName("rule_details")
    val ruleDetails: Map<String, String> = emptyMap(),
    @SerializedName("is_passing")
    val isPassing: Boolean = false,
    @SerializedName("attempt_count")
    val attemptCount: Int = 1,
    @SerializedName("submitted_at")
    val submittedAt: String = "",
    @SerializedName("duplicate_matches")
    val duplicateMatches: List<String> = emptyList()
)

data class QuizReportResponse(
    @SerializedName("quiz_id")
    val quizId: Int = 0,
    @SerializedName("title")
    val title: String = "",
    @SerializedName("required_rules")
    val requiredRules: List<String> = emptyList(),
    @SerializedName("assigned_count")
    val assignedCount: Int = 0,
    @SerializedName("submitted_count")
    val submittedCount: Int = 0,
    @SerializedName("pending_count")
    val pendingCount: Int = 0,
    @SerializedName("compiled_count")
    val compiledCount: Int = 0,
    @SerializedName("compile_error_count")
    val compileErrorCount: Int = 0,
    @SerializedName("rules_passed_count")
    val rulesPassedCount: Int = 0,
    @SerializedName("passing_count")
    val passingCount: Int = 0,
    @SerializedName("duplicate_count")
    val duplicateCount: Int = 0,
    @SerializedName("submissions")
    val submissions: List<QuizReportStudentRow> = emptyList(),
    @SerializedName("pending_students")
    val pendingStudents: List<QuizPendingStudent> = emptyList()
)

data class QuizSubmissionAttempt(
    @SerializedName("attempt_number")
    val attemptNumber: Int = 1,
    @SerializedName("file_name")
    val fileName: String = "",
    @SerializedName("code")
    val code: String = "",
    @SerializedName("compiles")
    val compiles: Boolean = false,
    @SerializedName("compile_error")
    val compileError: String? = null,
    @SerializedName("rules_passed")
    val rulesPassed: List<String> = emptyList(),
    @SerializedName("rules_failed")
    val rulesFailed: List<String> = emptyList(),
    @SerializedName("is_passing")
    val isPassing: Boolean = false,
    @SerializedName("submitted_at")
    val submittedAt: String = ""
)

data class QuizSubmissionHistoryResponse(
    @SerializedName("quiz_id")
    val quizId: Int = 0,
    @SerializedName("student_id")
    val studentId: Int = 0,
    @SerializedName("student_name")
    val studentName: String = "",
    @SerializedName("attempts")
    val attempts: List<QuizSubmissionAttempt> = emptyList()
)
