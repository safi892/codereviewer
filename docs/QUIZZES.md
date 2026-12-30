# Coding Quizzes

Teacher-assigned C++ quizzes with automated compile + AST rule checks and
per-student reports. The backend contract lives in the separate backend repo:
`docs/QUIZZES.md` (router: `app/routers/quiz.py`; service: `app/services/quiz_service.py`;
rules: `app/services/quiz_rule_checker.py`; models: `app/schemas/quiz.py`).
Android screens: [features/08-quizzes.md](features/08-quizzes.md).

---

## 1. What it does

- A teacher creates a quiz (title, description, required rules, allow-resubmit
  toggle, a student list) and assigns it to students.
- The quiz appears under **Assigned** for each student and under **Created** for
  the teacher.
- A student submits one C++ file per quiz. The backend compiles it with
  `g++`/`clang++`, checks every required rule (tree-sitter AST, no LLM), flags
  duplication across other students' submissions (reuses the deduplication
  service), and stores the latest attempt in one row per `(quiz, student)` with
  an `attempt_count`. Resubmitting updates that row in place when
  `allow_resubmit = true` and appends an independent snapshot to
  `quiz_submission_history`.
- The teacher opens a report: counts (assigned / submitted / pending / compiled /
  passing / duplicate) plus one card per student with code, rule results,
  duplicate matches and submission timestamp. Tapping a card opens the
  attempt-history dialog (`#N PASS/FAIL` chips, latest preselected).
- All four Android screens load their own data (`LaunchedEffect` + repository).
  There is no shared ViewModel; `MainApp` keeps only `activeQuizId`, so it is lost
  on rotation.

## 2. API (7 endpoints)

Prefix `/quizzes`. All routes require `Authorization: Bearer <token>`.

| Method | Endpoint | Purpose |
|---|---|---|
| `POST` | `/quizzes` | Create a quiz and assign it to students |
| `GET` | `/quizzes/created` | Quizzes the caller created |
| `GET` | `/quizzes/assigned` | Quizzes assigned to the caller |
| `GET` | `/quizzes/{id}` | Quiz detail + the caller's submission |
| `POST` | `/quizzes/{id}/submit` | Submit a C++ solution |
| `GET` | `/quizzes/{id}/report` | Teacher report (teacher only) |
| `GET` | `/quizzes/{id}/report/{student_id}/history` | Teacher-only attempt history for one student |

### `POST /quizzes`

```json
{
  "title": "Linked list review",
  "description": "Implement a linked list with the required rules",
  "required_rules": ["linked_list", "recursion"],
  "student_ids": [1459, 1141],
  "allow_resubmit": true
}
```

- `title` 1–200 chars; `description` 1–5000 chars.
- `required_rules`: max 20 entries from the closed rule set below; unknown rules
  fail at check time with `Unsupported rule`.
- `student_ids`: 1–500; must contain at least one other user (400 otherwise). The
  teacher's own id is filtered out silently.
- `allow_resubmit`: default `true`.

### `GET /quizzes/created` / `GET /quizzes/assigned`

Return `{ "items": [QuizSummary, ...] }`. `created` always has `my_submitted=false`,
`my_attempt_count=0`. `assigned` includes `my_submitted`, `my_is_passing` and
`my_attempt_count`. Ordering: `id DESC`.

### `GET /quizzes/{id}`

Teacher and assigned students can read a quiz; everyone else gets 404. Returns
`{ "quiz": QuizSummary, "my_submission": QuizSubmissionResult | null }`.

### `POST /quizzes/{id}/submit`

```json
{ "file_name": "solution.cpp", "code": "..." }
```

`code` must be non-blank (whitespace-only → 422). The submission is evaluated
(compile check + rule checker), the latest attempt is stored in one row per
`(quiz, student)`, and each accepted attempt is appended to
`quiz_submission_history` with its `attempt_number`.
`is_passing = compiles && all rules passed`.

| Status | When |
|---|---|
| 404 | quiz not found / not assigned to caller |
| 409 | already submitted and `allow_resubmit = false` |
| 422 | blank or oversized code / invalid file_name |
| 401 | unauthenticated |

### `GET /quizzes/{id}/report`

Teacher only (teacher_id match, else 404). Response fields:

```json
{
  "quiz_id": 1,
  "title": "Linked list review",
  "required_rules": ["linked_list", "recursion"],
  "assigned_count": 3,
  "submitted_count": 2,
  "pending_count": 1,
  "compiled_count": 2,
  "compile_error_count": 0,
  "rules_passed_count": 2,
  "passing_count": 1,
  "duplicate_count": 1,
  "submissions": [
    {
      "student_id": 1, "student_name": "Alice", "file_name": "solution.cpp",
      "code": "...", "compiles": true, "compile_error": null,
      "rules_passed": ["linked_list"], "rules_failed": ["recursion"],
      "rule_details": { "linked_list": "...", "recursion": "..." },
      "is_passing": false, "attempt_count": 2, "submitted_at": "...",
      "duplicate_matches": ["Bob"]
    }
  ],
  "pending_students": [ { "id": 3, "name": "Carol" } ]
}
```

### `GET /quizzes/{id}/report/{student_id}/history`

Teacher only (`teacher_id` match and the student must be assigned to the quiz,
else 404). Returns `{ quiz_id, student_id, student_name, attempts: [...] }`,
newest first. Each attempt has `attempt_number, file_name, code, compiles,
compile_error, rules_passed, rules_failed, is_passing, submitted_at`.
Submissions created before history tracking was enabled fall back to the
`quiz_submissions` row; the Android dialog shows the latest row as fallback and
notes when fewer attempts exist than `attempt_count`.

## 3. Rules (`quiz_rule_checker.py`)

`SUPPORTED_RULES` is a closed set, matched case-insensitively:

`recursion`, `no_loops`, `linked_list`, `bst`, `array`, `vector`, `stack`,
`queue`, `map`.

- `recursion`: a function that calls itself is present.
- `no_loops`: no `for` / `while` / `do` loops.
- `linked_list`: self-referential node struct or STL `list` / `forward_list`.
- `bst`: node struct with ≥ 2 self-referential pointers and an ordering comparison.
- `array`: C-style array or `std::array`.
- `vector` / `stack` / `queue` / `map`: the matching STL container (`queue` also
  accepts `priority_queue` and `deque`; `map` also accepts `unordered_map`).

Unknown rules are reported as failed with `Unsupported rule '<rule>'`.

## 4. Database tables

| Table | Keys | Notes |
|---|---|---|
| `quizzes` | `id`, `teacher_id` | `required_rules_json` is a JSON array |
| `quiz_assignments` | `(quiz_id, student_id)` composite PK | cascades |
| `quiz_submissions` | `id`, `UNIQUE(quiz_id, student_id)` | rule JSON columns are text; stores the latest attempt |
| `quiz_submission_history` | `id` | append-only snapshot per attempt (`attempt_number`), drives the teacher's attempt-history dialog |

## 5. Files (Android side)

| Concern | Android |
|---|---|
| Endpoints | `data/api/CodeApiService.kt` (7 quiz methods) |
| DTOs | `data/api/QuizModels.kt` |
| Client calls | `data/repository/QuizRepository.kt` |
| UI | `ui/screens/quiz/{QuizListScreen,CreateQuizScreen,QuizSubmitScreen,QuizReportScreen}.kt` |
| Entry point | Dashboard “Coding Quizzes” card → `Screen.Quizzes` |

## 6. Known limits

- **One latest row per (quiz, student)** in `quiz_submissions` — the report reads
  the latest; full attempt history is in `quiz_submission_history`, but attempts
  made before history tracking existed are reconstructed from the latest row only.
- **No sandbox** — compiling runs submitted code in the same environment as the
  API (`-w` flags only, timeouts via compile tiers).
- Teacher self-assignment is filtered out.
- Duplicate detection is best-effort (AST alpha-renaming across submissions in the
  same quiz), not a plagiarism score.
