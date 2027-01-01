package com.secure.codereviewer.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit service interface defining the backend endpoints.
 * Everything is suspended so coroutines run these off the main thread.
 */
interface CodeApiService {
    // --- Auth Endpoints ---
    @POST("auth/register")
    suspend fun register(
        @Body request: RegisterRequest
    ): Response<AuthResponse>

    @POST("auth/login")
    suspend fun login(
        @Body request: LoginRequest
    ): Response<AuthResponse>

    @GET("auth/me")
    suspend fun getCurrentUser(): Response<CurrentUserResponse>

    @POST("auth/logout")
    suspend fun logout(): Response<AuthResponse>

    // --- Code Analysis Endpoints ---

    // 1. Full AI analysis (explanation + commented code)
    @POST("analyze")
    suspend fun analyzeCode(
        @Body request: AnalyzeRequest
    ): Response<AnalyzeResponse>

    // 2. Syntax validation & auto-fix proposal (fast, tree-sitter based)
    @POST("validate-code")
    suspend fun validateCode(
        @Body request: CodeValidationRequest
    ): Response<CodeValidationResponse>

    // 3. Optimization endpoint (converts recursion to loop and verifies equivalence)
    @POST("optimize")
    suspend fun optimizeCode(
        @Body request: OptimizeRequest
    ): Response<OptimizeResponse>

    // 4. Deterministic checks (dead stores, dead branches, unreachable code)
    @POST("defects")
    suspend fun getDefects(
        @Body request: DefectsRequest
    ): Response<DefectsResponse>

    // 5. Analysis history
    @GET("analyze/history")
    suspend fun getHistory(
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
        @Query("sort_by") sortBy: String = "newest",
        @Query("q") query: String? = null,
        @Query("has_optimization") hasOptimization: Boolean? = null,
        @Query("from_date") fromDate: String? = null,
        @Query("to_date") toDate: String? = null
    ): Response<HistoryListResponse>

    @DELETE("analyze/history")
    suspend fun clearHistory(): Response<ShareActionResponse>

    @DELETE("analyze/history/{id}")
    suspend fun deleteHistoryEntry(
        @Path("id") id: Int
    ): Response<ShareActionResponse>

    @GET("analyze/history/{id}/versions")
    suspend fun getHistoryVersions(
        @Path("id") id: Int
    ): Response<HistoryVersionsResponse>

    @GET("analyze/history/diff")
    suspend fun getHistoryDiff(
        @Query("old_id") oldId: Int,
        @Query("new_id") newId: Int
    ): Response<HistoryDiffResponse>

    // 6. Multi-file duplicate detection & removal
    @POST("deduplicate")
    suspend fun deduplicate(
        @Body request: DeduplicateRequest
    ): Response<DeduplicateResponse>

    // 7. Top users leaderboard
    @GET("users/top")
    suspend fun getTopUsers(
        @Query("sort_by") sortBy: String = "total",
        @Query("limit") limit: Int = 10
    ): Response<TopUsersResponse>

    // 8. Code sharing between users
    @POST("shares")
    suspend fun shareCode(
        @Body request: CreateShareRequest
    ): Response<ShareItem>

    @GET("shares/recipients")
    suspend fun getShareRecipients(
        @Query("q") query: String? = null
    ): Response<ShareRecipientsResponse>

    @GET("shares/stats")
    suspend fun getShareStats(): Response<ShareStats>

    @GET("shares/inbox")
    suspend fun getSharedWithMe(
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0
    ): Response<ShareListResponse>

    @GET("shares/sent")
    suspend fun getSharedByMe(
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0
    ): Response<ShareListResponse>

    @POST("shares/{id}/read")
    suspend fun markShareRead(
        @Path("id") id: Int
    ): Response<ShareItem>

    @POST("shares/{id}/return")
    suspend fun returnShare(
        @Path("id") id: Int,
        @Body request: ReturnShareRequest
    ): Response<ShareItem>

    @GET("shares/{id}/history")
    suspend fun getShareHistory(
        @Path("id") id: Int
    ): Response<ShareUpdateHistoryResponse>

    @DELETE("shares/{id}")
    suspend fun deleteShare(
        @Path("id") id: Int
    ): Response<ShareActionResponse>

    // Teacher coding quizzes
    @POST("quizzes")
    suspend fun createQuiz(
        @Body request: CreateQuizRequest
    ): Response<QuizSummary>

    @GET("quizzes/created")
    suspend fun getCreatedQuizzes(): Response<QuizListResponse>

    @GET("quizzes/assigned")
    suspend fun getAssignedQuizzes(): Response<QuizListResponse>

    @GET("quizzes/{id}")
    suspend fun getQuizDetail(
        @Path("id") id: Int
    ): Response<QuizDetailResponse>

    @POST("quizzes/{id}/submit")
    suspend fun submitQuiz(
        @Path("id") id: Int,
        @Body request: SubmitQuizRequest
    ): Response<QuizSubmissionResult>

    @GET("quizzes/{id}/report")
    suspend fun getQuizReport(
        @Path("id") id: Int
    ): Response<QuizReportResponse>

    @GET("quizzes/{id}/report/{studentId}/history")
    suspend fun getStudentQuizHistory(
        @Path("id") id: Int,
        @Path("studentId") studentId: Int
    ): Response<QuizSubmissionHistoryResponse>

    // --- Notes Endpoints ---
    @POST("notes")
    suspend fun createNote(
        @Body request: CreateNoteRequest
    ): Response<NoteItem>

    @GET("notes")
    suspend fun getNotes(
        @Query("share_id") shareId: Int? = null
    ): Response<NoteListResponse>

    @PUT("notes/{id}")
    suspend fun updateNote(
        @Path("id") id: Int,
        @Body request: UpdateNoteRequest
    ): Response<NoteItem>

    @DELETE("notes/{id}")
    suspend fun deleteNote(
        @Path("id") id: Int
    ): Response<ShareActionResponse>

    // --- Deterministic Structure Breakdown ---
    @POST("analyze/structure")
    suspend fun analyzeStructure(
        @Body request: StructureRequest
    ): Response<StructureResponse>

}
