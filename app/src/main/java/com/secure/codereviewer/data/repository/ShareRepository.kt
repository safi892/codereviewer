package com.secure.codereviewer.data.repository

import com.google.gson.Gson
import com.secure.codereviewer.data.api.ApiErrorResponse
import com.secure.codereviewer.data.api.CreateShareRequest
import com.secure.codereviewer.data.api.RetrofitClient
import com.secure.codereviewer.data.api.ReturnShareRequest
import com.secure.codereviewer.data.api.ShareItem
import com.secure.codereviewer.data.api.ShareListResponse
import com.secure.codereviewer.data.api.ShareRecipient
import com.secure.codereviewer.data.api.ShareStats
import com.secure.codereviewer.data.api.ShareUpdateItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response

/**
 * Server-side code sharing. Shares are not cached offline: the recipient list
 * can change at any time, so a stale local copy would be misleading.
 */
class ShareRepository {
    private val gson = Gson()

    suspend fun share(
        recipientId: Int,
        title: String,
        code: String,
        explanation: String? = null,
        commentedCode: String? = null,
        note: String? = null
    ): Result<ShareItem> = withContext(Dispatchers.IO) {
        try {
            val response = RetrofitClient.api.shareCode(
                CreateShareRequest(
                    recipientId = recipientId,
                    title = title,
                    code = code,
                    note = note,
                    explanation = explanation?.takeIf { it.isNotBlank() },
                    commentedCode = commentedCode?.takeIf { it.isNotBlank() }
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                Result.success(body)
            } else {
                Result.failure(Exception(errorMessage(response)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Send updated code back to the original sender of [shareId]. */
    suspend fun returnShare(
        shareId: Int,
        code: String,
        explanation: String? = null,
        commentedCode: String? = null,
        note: String? = null
    ): Result<ShareItem> = withContext(Dispatchers.IO) {
        try {
            val response = RetrofitClient.api.returnShare(
                id = shareId,
                request = ReturnShareRequest(
                    code = code,
                    note = note,
                    explanation = explanation?.takeIf { it.isNotBlank() },
                    commentedCode = commentedCode?.takeIf { it.isNotBlank() }
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                Result.success(body)
            } else {
                Result.failure(Exception(errorMessage(response)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recipients(query: String? = null): Result<List<ShareRecipient>> =
        withContext(Dispatchers.IO) {
            try {
                val response = RetrofitClient.api.getShareRecipients(
                    query = query?.trim()?.takeIf { it.isNotBlank() }
                )
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    Result.success(body.recipients)
                } else {
                    Result.failure(Exception(errorMessage(response)))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun inbox(limit: Int = 50, offset: Int = 0): Result<ShareListResponse> =
        withContext(Dispatchers.IO) {
            try {
                val response = RetrofitClient.api.getSharedWithMe(limit = limit, offset = offset)
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    Result.success(body)
                } else {
                    Result.failure(Exception(errorMessage(response)))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun sent(limit: Int = 50, offset: Int = 0): Result<ShareListResponse> =
        withContext(Dispatchers.IO) {
            try {
                val response = RetrofitClient.api.getSharedByMe(limit = limit, offset = offset)
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    Result.success(body)
                } else {
                    Result.failure(Exception(errorMessage(response)))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /** Distinct-user counts for both directions. The API computes; UI displays. */
    suspend fun stats(): Result<ShareStats> =
        withContext(Dispatchers.IO) {
            try {
                val response = RetrofitClient.api.getShareStats()
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    Result.success(body)
                } else {
                    Result.failure(Exception(errorMessage(response)))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun markRead(id: Int): Result<ShareItem> = withContext(Dispatchers.IO) {
        try {
            val response = RetrofitClient.api.markShareRead(id)
            val body = response.body()
            if (response.isSuccessful && body != null) {
                Result.success(body)
            } else {
                Result.failure(Exception(errorMessage(response)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun history(shareId: Int): Result<List<ShareUpdateItem>> =
        withContext(Dispatchers.IO) {
            try {
                val response = RetrofitClient.api.getShareHistory(shareId)
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    Result.success(body.updates)
                } else {
                    Result.failure(Exception(errorMessage(response)))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun delete(id: Int): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = RetrofitClient.api.deleteShare(id)
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception(errorMessage(response)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun <T> errorMessage(response: Response<T>): String {
        val parsedError = try {
            response.errorBody()?.string()?.takeIf { it.isNotBlank() }?.let {
                gson.fromJson(it, ApiErrorResponse::class.java)
            }
        } catch (_: Exception) {
            null
        }

        return parsedError?.detail
            ?: parsedError?.message
            ?: response.message().takeIf { it.isNotBlank() }
            ?: "Request failed. Please try again."
    }
}
