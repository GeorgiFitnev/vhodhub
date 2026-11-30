package bg.vhodhub.shared.api

import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json

/** Every failure a repository can return. Stable codes come from the server's ApiError.error. */
sealed class AppError(message: String? = null) : Exception(message) {
    /** 401 — token missing/expired and refresh failed. */
    data object Unauthorized : AppError("Unauthorized")
    /** 403 FORBIDDEN — role/row policy said no. */
    data object Forbidden : AppError("Forbidden")
    /** 403 CONTEXT_INVALID — the active membership was revoked or doesn't belong to this user. */
    data object ContextInvalid : AppError("Context invalid")
    /** 400 CONTEXT_REQUIRED — client bug: endpoint needs X-Membership-Id. */
    data object ContextRequired : AppError("Context required")
    /** 422 VALIDATION_FAILED with per-field messages. */
    data class Validation(val fields: Map<String, String>) : AppError("Validation failed")
    /** Any other coded business error, e.g. EMAIL_TAKEN, ALREADY_COLLECTED, OWNERSHIP_SHARE_EXCEEDS_100. */
    data class Business(val code: String, val status: Int, val serverMessage: String?) : AppError(code)
    data class Network(val reason: Throwable?) : AppError("Network error")
    data class Unknown(val status: Int?, val detail: String?) : AppError("Unknown error")
}

@PublishedApi
internal suspend fun HttpResponse.toAppError(json: Json): AppError {
    val text = runCatching { bodyAsText() }.getOrDefault("")
    val body = runCatching { json.decodeFromString(ApiErrorBody.serializer(), text) }.getOrNull()
    val code = body?.error
    val http = status.value
    return when {
        code == "VALIDATION_FAILED"  -> AppError.Validation(body?.fields.orEmpty())
        code == "CONTEXT_INVALID"    -> AppError.ContextInvalid
        code == "CONTEXT_REQUIRED"   -> AppError.ContextRequired
        http == 401 && code == "INVALID_CREDENTIALS" -> AppError.Business(code, http, body?.message)   // wrong password is NOT a session expiry
        http == 401                  -> AppError.Unauthorized
        http == 403                  -> AppError.Forbidden
        code != null && http in 400..499 -> AppError.Business(code, http, body?.message)
        else                         -> AppError.Unknown(http, text.take(300))
    }
}
