# API Reference

Short endpoint index for the backend. For DTO fields, error paths and curl recipes, see
[guide/23-api-reference-deep-dive.md](guide/23-api-reference-deep-dive.md). For sharing
details see [SHARING.md](SHARING.md), and for quizzes see
[features/08-quizzes.md](features/08-quizzes.md).

## Health

`GET /health` (not called by the app)

```json
{ "status": "ok" }
```

## Full endpoint list (27)

All protected routes send `Authorization: Bearer <session-token>`.

| # | Method | Path | Purpose |
|---:|---|---|---|
| 1 | `POST` | `/auth/register` | Create account |
| 2 | `POST` | `/auth/login` | Log in |
| 3 | `GET` | `/auth/me` | Current user (not used by UI) |
| 4 | `POST` | `/auth/logout` | Invalidate session |
| 5 | `POST` | `/analyze` | Explain + comment code |
| 6 | `POST` | `/validate-code` | Syntax check + suggested fix |
| 7 | `POST` | `/optimize` | Recursion → loop optimization |
| 8 | `POST` | `/defects` | Deterministic defect checks |
| 9 | `GET` | `/analyze/history?limit&offset` | Paginated analysis history |
| 10 | `POST` | `/deduplicate` | Multi-file duplicate detection |
| 11 | `GET` | `/users/top?sort_by&limit` | Top users leaderboard |
| 12 | `POST` | `/shares` | Send code to another user |
| 13 | `GET` | `/shares/recipients?q` | People you can share with |
| 14 | `GET` | `/shares/stats` | Received/sent counts per user |
| 15 | `GET` | `/shares/inbox?limit&offset` | Shared with me |
| 16 | `GET` | `/shares/sent?limit&offset` | Shared by me |
| 17 | `POST` | `/shares/{id}/read` | Mark a share as read |
| 18 | `POST` | `/shares/{id}/return` | Send updated code back |
| 19 | `GET` | `/shares/{id}/history` | Share update history |
| 20 | `DELETE` | `/shares/{id}` | Delete a share |
| 21 | `POST` | `/quizzes` | Create a quiz |
| 22 | `GET` | `/quizzes/created` | Quizzes I created |
| 23 | `GET` | `/quizzes/assigned` | Quizzes assigned to me |
| 24 | `GET` | `/quizzes/{id}` | Quiz detail + my submission |
| 25 | `POST` | `/quizzes/{id}/submit` | Submit a C++ solution |
| 26 | `GET` | `/quizzes/{id}/report` | Teacher report |
| 27 | `GET` | `/quizzes/{id}/report/{student_id}/history` | Per-student attempt history (teacher only) |

## Analyze

`POST /analyze`

Request:

```json
{
  "code": "int add(int a, int b) { return a + b; }"
}
```

Response:

```json
{
  "input_code": "...",
  "commented_code": "...",
  "explanation": "..."
}
```

## Auth

`POST /auth/register`

```json
{
  "name": "John Doe",
  "email": "john@example.com",
  "password": "secret123",
  "confirmPassword": "secret123"
}
```

`POST /auth/login`

```json
{
  "email": "john@example.com",
  "password": "secret123"
}
```

`GET /auth/me` and `POST /auth/logout` send the bearer header and have no request body.
