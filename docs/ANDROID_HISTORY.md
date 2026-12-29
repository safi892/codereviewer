# Android History Guide

This note explains how the Android app loads analysis history from the API and caches the first page offline.

## Prerequisites

- A valid access token from `POST /auth/login` or `POST /auth/register`.
- The app stores the token in `auth_prefs` (`AuthStorage`) and sends it as `Authorization: Bearer <token>`.
- The history screen uses `HistoryViewModel`, `CodeRepository`, and `HistoryStorage`.

## Endpoint

- Method: `GET`
- URL: `/analyze/history`
- Auth: `Authorization: Bearer <token>`
- Query params:
  - `limit`: number of items (1..100), default 20
  - `offset`: pagination offset, default 0

The Android client requests 20 items per page.

## Example request (curl)

```bash
curl -X GET "http://<HOST>:<PORT>/analyze/history?limit=20&offset=0" \
  -H "Authorization: Bearer <TOKEN>"
```

## Response shape

```json
{
  "items": [
    {
      "id": 123,
      "input_code": "...",
      "commented_code": "...",
      "explanation": "...",
      "source": "android",
      "created_at": "2026-05-01T10:00:00+00:00",
      "optimized_code": "...",
      "optimization_verified": true,
      "speedup": 2.4,
      "optimization_note": "..."
    }
  ],
  "total": 42,
  "limit": 20,
  "offset": 0
}
```

The four optimization fields are optional on older rows; the client defaults them to `false`, `0.0`, and `null`.

## Kotlin models (current)

From `data/api/AnalyzeModels.kt`:

```kotlin
data class HistoryEntry(
    @SerializedName("id") val id: Int,
    @SerializedName("input_code") val input_code: String,
    @SerializedName("commented_code") val commented_code: String,
    @SerializedName("explanation") val explanation: String,
    @SerializedName("source") val source: String?,
    @SerializedName("created_at") val created_at: String,
    @SerializedName("optimized_code") val optimized_code: String? = null,
    @SerializedName("optimization_verified") val optimization_verified: Boolean? = null,
    @SerializedName("speedup") val speedup: Double? = null,
    @SerializedName("optimization_note") val optimization_note: String? = null
)

data class HistoryListResponse(
    @SerializedName("items") val items: List<HistoryEntry>,
    @SerializedName("total") val total: Int,
    @SerializedName("limit") val limit: Int,
    @SerializedName("offset") val offset: Int
)
```

Service method in `data/api/CodeApiService.kt`:

```kotlin
@GET("analyze/history")
suspend fun getHistory(
    @Query("limit") limit: Int = 20,
    @Query("offset") offset: Int = 0
): Response<HistoryListResponse>
```

`CodeRepository.getHistory(limit, offset)` runs the call on `Dispatchers.IO`. When `offset == 0`, it saves the page to the cache with `HistoryStorage.saveHistoryCache(items, total)`.

## UI behaviour (current)

- `HistoryScreen` loads through `HistoryViewModel.loadInitial()` on composition and whenever `HistoryEvents.revision` changes (after a successful analyze/optimize).
- The cached first page (`cacheDir/history_cache.json`) renders immediately while the network request runs.
- Search filters rows by title or `inputCode` with `derivedStateOf`.
- Infinite scroll loads the next page (`offset += response.items.size`) when the user is within three rows of the end. Duplicate ids are removed before display.
- Tapping a row calls `onItemClick(item)`. `MainApp` builds `DocumentationPayload.fromHistory(...)` and opens the Documentation screen; Back returns to History via `docOriginScreen`.
- History rows are read-only; sharing from a row opens `ShareCodeDialog`.

## Error handling

- `401`: `CodeRepository` maps it to `"Session expired. Please log in again."`; the app does not log out automatically.
- `503` or other non-2xx: the server reason phrase is used, or a generic history error.
- Network failure with no rows yet: the cached page is shown with `"Showing cached history (offline)"`.
- Network failure with rows already shown: the rows stay and the error appears as a warning line above the list.
- Timeout: `"History request timed out. Please try again."`
