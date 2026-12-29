# Android Integration

Minimal notes for the first flows. The current app uses **26 endpoints**. The full
list is in [API.md](API.md), and DTO details are in
[guide/23-api-reference-deep-dive.md](guide/23-api-reference-deep-dive.md).

## Analyze flow

Send only:

```json
{ "code": "user code" }
```

Receive:

```json
{
  "input_code": "...",
  "commented_code": "...",
  "explanation": "..."
}
```

## Register flow

Use:

```kotlin
data class RegisterRequest(
    val name: String,
    val email: String,
    val password: String,
    @SerializedName("confirmPassword") val confirmPassword: String
)
```

## Login flow

Use:

```kotlin
data class LoginRequest(
    val email: String,
    val password: String
)
```

## Token storage

Save only the token locally.

Example header when calling protected endpoints:

```kotlin
Authorization: Bearer your-session-token
```

If the token is removed from local storage, treat the user as logged out on the device.

## Other endpoints used by the app

Beyond analyze and auth, the client also calls: `validate-code`, `optimize`, `defects`,
`analyze/history`, `deduplicate`, `users/top`, 9 `/shares/*` endpoints, and 6
`/quizzes/*` endpoints. See [API.md](API.md) for the full list.
