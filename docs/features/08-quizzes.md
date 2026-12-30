# 08 — Coding Quizzes

Teacher-assigned C++ quizzes with automated compile + rule checks and per-student
reports. Deep dive: [../QUIZZES.md](../QUIZZES.md) (backend contract in the backend repo `docs/QUIZZES.md`).

## How it works

- **Teacher** creates a quiz (title, description, required rules, allow-resubmit toggle,
  a student list) on the **Create Quiz** screen. The student picker reuses the *sharing*
  directory (`ShareRepository.recipients("")`) — there is no separate users endpoint.
- The quiz appears under **Assigned** for each student (and under **Created** for the teacher).
- **Student** picks the file to submit (SAF), enters the code, and submits. The backend
  compiles it (`g++`/`clang++`), runs the AST rule checks (`quiz_rule_checker`) and the
  duplication scan (`deduplication_service`), stores the latest submission per
  (quiz, student) with an `attempt_count` (updated in place), and appends each accepted
  attempt to `quiz_submission_history`.
- Teacher opens **Quiz Report** on a created quiz: counts (assigned/submitted/pending/
  compiled/passing/duplicate) plus one card per student with their code, rule results,
  duplicate matches, and submission timestamp. Tapping a student card opens the
  attempt-history dialog (`studentHistory`) with `#N PASS/FAIL` chips, the latest attempt
  preselected, a fallback to the report row if history fails, and a note when fewer
  history rows exist than `attempt_count`.
- All four screens load their own data (`LaunchedEffect` + repository). There is no
  shared ViewModel. `MainApp` flows only `quizId` (`activeQuizId`) — no ViewModel — so it
  is lost on rotation.

## Screens & files

| Screen | File |
|--------|------|
| List (Assigned / Created tabs + Create Quiz button) | `ui/screens/quiz/QuizListScreen.kt` |
| Create | `ui/screens/quiz/CreateQuizScreen.kt` |
| Submit | `ui/screens/quiz/QuizSubmitScreen.kt` |
| Report (teacher-only) | `ui/screens/quiz/QuizReportScreen.kt` |

## Data & API

- `data/api/QuizModels.kt` — `CreateQuizRequest`, `SubmitQuizRequest`, `QuizSummary`,
  `QuizDetailResponse`, `QuizSubmissionResult`, `QuizReportResponse`,
  `QuizSubmissionAttempt`, `QuizSubmissionHistoryResponse`, etc.
- `data/api/CodeApiService.kt` — `POST quizzes`, `GET quizzes/created`,
  `GET quizzes/assigned`, `GET quizzes/{id}`, `POST quizzes/{id}/submit`,
  `GET quizzes/{id}/report`, `GET quizzes/{id}/report/{studentId}/history`.
- `data/repository/QuizRepository.kt` — `createQuiz()`, `created()`, `assigned()`,
  `detail()`, `submit()`, `report()`, `studentHistory()`. Never caches; every screen
  refetches on entry.
- Rules (`required_rules`) are the closed set `recursion, no_loops, linked_list, bst,
  array, vector, stack, queue, map` — the same ids the backend checks
  (`SUPPORTED_RULES` in `quiz_rule_checker.py`).

## Navigation (MainApp.kt)

`Screen.Quizzes` → `QuizListScreen` (onCreateQuiz → `Screen.CreateQuiz`;
onOpenAssignedQuiz → `Screen.QuizSubmit`;
onOpenQuizReport → `Screen.QuizReport`). `Screen.CreateQuiz` → `CreateQuizScreen`.
`Screen.QuizSubmit` → `QuizSubmitScreen(quizId = activeQuizId)`;
`Screen.QuizReport` → `QuizReportScreen(quizId = activeQuizId)`. No bottom-bar entry — it
is a library card on the Dashboard (`Coding Quizzes`, `onOpenQuizzes`). It has no own
`AppConfig` flag: the card sits inside the `if (AppConfig.SHOW_FAVORITES || AppConfig.SHOW_SHARES)`
block, so hiding both Favourites and Shares also hides the quiz card.

## Update the UI design

- Card/surface colours: `CppTheme*` tokens in `ui/theme/Color.kt`.
- List/detail layout: `QuizListScreen.kt`, `QuizSubmitScreen.kt`, `QuizReportScreen.kt`
  (literal sizes/paddings at each call site).
- Shared strings: card/section strings live inline in each file.

## Hide / unhide

| Piece | Hide | Unhide |
|-------|------|--------|
| Dashboard card | delete/comment the "Coding Quizzes" `DashboardLinkCard` in `DashboardScreen.kt` (also hidden when `SHOW_FAVORITES` and `SHOW_SHARES` are both false) | restore |
| Whole feature | remove `Screen.Quizzes/CreateQuiz/QuizSubmit/QuizReport` branches + the `onOpenQuizzes` callback in `MainApp.kt` and `DashboardScreen.kt` | git revert |

Hiding UI never deletes data and never disables the backend — `/quizzes/*` keeps working.

## Show on another screen

Reuse `QuizListScreen`-style `LaunchedEffect` + repository pattern rather than the
bottom-bar/`when` navigation for new contexts. Reusing the created/assigned lists on another
screen means calling `QuizRepository().assigned()` / `.created()` and rendering
`QuizSummary` rows — the per-screen composables are screen-private, so copy the layout.
