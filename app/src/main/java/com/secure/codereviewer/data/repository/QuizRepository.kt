package com.secure.codereviewer.data.repository

import com.google.gson.Gson
import com.secure.codereviewer.data.api.ApiErrorResponse
import com.secure.codereviewer.data.api.CreateQuizRequest
import com.secure.codereviewer.data.api.QuizDetailResponse
import com.secure.codereviewer.data.api.QuizReportResponse
import com.secure.codereviewer.data.api.QuizSubmissionHistoryResponse
import com.secure.codereviewer.data.api.QuizSubmissionResult
import com.secure.codereviewer.data.api.QuizSummary
import com.secure.codereviewer.data.api.RetrofitClient
import com.secure.codereviewer.data.api.SubmitQuizRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response

class QuizRepository {
    private val gson = Gson()

    suspend fun createQuiz(request: CreateQuizRequest): Result<QuizSummary> =
        withContext(Dispatchers.IO) {
            try {
                val response = RetrofitClient.api.createQuiz(request)
                val body = response.body()
                if (response.isSuccessful && body != null) Result.success(body)
                else Result.failure(Exception(errorMessage(response)))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun created(): Result<List<QuizSummary>> =
        withContext(Dispatchers.IO) {
            try {
                val response = RetrofitClient.api.getCreatedQuizzes()
                val body = response.body()
                if (response.isSuccessful && body != null) Result.success(body.items)
                else Result.failure(Exception(errorMessage(response)))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun assigned(): Result<List<QuizSummary>> =
        withContext(Dispatchers.IO) {
            try {
                val response = RetrofitClient.api.getAssignedQuizzes()
                val body = response.body()
                if (response.isSuccessful && body != null) Result.success(body.items)
                else Result.failure(Exception(errorMessage(response)))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun detail(quizId: Int): Result<QuizDetailResponse> =
        withContext(Dispatchers.IO) {
            try {
                val response = RetrofitClient.api.getQuizDetail(quizId)
                val body = response.body()
                if (response.isSuccessful && body != null) Result.success(body)
                else Result.failure(Exception(errorMessage(response)))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun submit(quizId: Int, fileName: String, code: String): Result<QuizSubmissionResult> =
        withContext(Dispatchers.IO) {
            try {
                val response = RetrofitClient.api.submitQuiz(
                    quizId,
                    SubmitQuizRequest(fileName = fileName, code = code)
                )
                val body = response.body()
                if (response.isSuccessful && body != null) Result.success(body)
                else Result.failure(Exception(errorMessage(response)))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun report(quizId: Int): Result<QuizReportResponse> =
        withContext(Dispatchers.IO) {
            try {
                val response = RetrofitClient.api.getQuizReport(quizId)
                val body = response.body()
                if (response.isSuccessful && body != null) Result.success(body)
                else Result.failure(Exception(errorMessage(response)))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun studentHistory(quizId: Int, studentId: Int): Result<QuizSubmissionHistoryResponse> =
        withContext(Dispatchers.IO) {
            try {
                val response = RetrofitClient.api.getStudentQuizHistory(quizId, studentId)
                val body = response.body()
                if (response.isSuccessful && body != null) Result.success(body)
                else Result.failure(Exception(errorMessage(response)))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun <T> errorMessage(response: Response<T>): String {
        val parsed = try {
            response.errorBody()?.string()?.takeIf { it.isNotBlank() }?.let {
                gson.fromJson(it, ApiErrorResponse::class.java)
            }
        } catch (_: Exception) {
            null
        }
        return parsed?.detail ?: "Request failed (${response.code()})"
    }
}
