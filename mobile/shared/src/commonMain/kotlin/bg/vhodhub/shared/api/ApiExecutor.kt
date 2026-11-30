package bg.vhodhub.shared.api

import bg.vhodhub.shared.session.SessionEvent
import bg.vhodhub.shared.session.SessionEvents
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

/**
 * The only place that turns HTTP into Result<T>. Repositories stay one-liners and never see Ktor exceptions.
 * Cancellation is always rethrown (structured concurrency), everything else becomes an AppError.
 */
class ApiExecutor(
    @PublishedApi internal val http: HttpClient,
    @PublishedApi internal val json: Json,
    @PublishedApi internal val events: SessionEvents,
) {
    suspend inline fun <reified T> call(block: suspend () -> HttpResponse): Result<T> {
        val response = try { block() }
        catch (e: CancellationException) { throw e }
        catch (e: Throwable) { return fail(AppError.Network(e)) }

        if (!response.status.isSuccess()) return fail(response.toAppError(json))
        return try { Result.success(response.body<T>()) }
        catch (e: CancellationException) { throw e }
        catch (e: Throwable) { fail(AppError.Unknown(response.status.value, "decode: ${e.message}")) }
    }

    @PublishedApi
    internal fun <T> fail(error: AppError): Result<T> {
        when (error) {
            AppError.ContextInvalid -> events.emit(SessionEvent.ContextRevoked)
            AppError.Unauthorized -> events.emit(SessionEvent.SessionExpired)
            else -> Unit
        }
        return Result.failure(error)
    }

    suspend inline fun <reified T> get(path: String, noinline configure: HttpRequestBuilder.() -> Unit = {}): Result<T> =
        call { http.get(path, configure) }

    suspend inline fun <reified B : Any, reified T> post(path: String, body: B): Result<T> =
        call { http.post(path) { contentType(ContentType.Application.Json); setBody(body) } }

    suspend inline fun <reified T> post(path: String): Result<T> =
        call { http.post(path) }

    suspend inline fun <reified B : Any, reified T> put(path: String, body: B): Result<T> =
        call { http.put(path) { contentType(ContentType.Application.Json); setBody(body) } }

    suspend inline fun delete(path: String, noinline configure: HttpRequestBuilder.() -> Unit = {}): Result<Unit> =
        call { http.delete(path, configure) }
}
