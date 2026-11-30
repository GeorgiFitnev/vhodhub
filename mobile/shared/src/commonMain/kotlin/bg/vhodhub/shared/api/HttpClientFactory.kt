package bg.vhodhub.shared.api

import bg.vhodhub.shared.config.AppConfig
import bg.vhodhub.shared.session.ActiveContextHolder
import bg.vhodhub.shared.session.SessionEvent
import bg.vhodhub.shared.session.SessionEvents
import bg.vhodhub.shared.storage.TokenStore
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.authProviders
import io.ktor.client.plugins.auth.providers.BearerAuthProvider
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodedPath
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

const val CONTEXT_HEADER = "X-Membership-Id"

/** Paths that must NOT carry the context header: the server validates the header when present, and a stale one would 403 /me/contexts. */
internal fun isContextFree(encodedPath: String): Boolean {
    val p = encodedPath.trimStart('/')
    return p.startsWith("api/v1/auth/") || p.startsWith("api/v1/me/")
}

fun createJson(): Json = Json {
    ignoreUnknownKeys = true      // newer server => older app keeps working
    explicitNulls = false         // absent == null (server uses non_null inclusion)
    encodeDefaults = true
    coerceInputValues = true
}

fun createHttpClient(
    config: AppConfig, tokens: TokenStore, holder: ActiveContextHolder, events: SessionEvents, json: Json,
    engine: HttpClientEngine? = null,                      // tests inject MockEngine; production picks the platform engine
): HttpClient {
    val setup: HttpClientConfig<*>.() -> Unit = {
        expectSuccess = false                              // errors are mapped in ApiExecutor; keeps Auth's 401 handling untouched

        install(ContentNegotiation) { json(json) }
        install(HttpTimeout) { connectTimeoutMillis = 10_000; requestTimeoutMillis = 30_000 }
        defaultRequest { url(config.baseUrl) }

        install(createClientPlugin("ActiveContextHeader") {
            onRequest { request, _ ->
                if (!isContextFree(request.url.encodedPath)) holder.membershipId?.let { request.headers.append(CONTEXT_HEADER, it) }
            }
        })

        install(Auth) {
            bearer {
                loadTokens { tokens.load()?.let { BearerTokens(it.accessToken, it.refreshToken) } }
                refreshTokens {
                    val current = tokens.load() ?: return@refreshTokens null
                    try {
                        val resp = client.post("api/v1/auth/refresh") {
                            markAsRefreshTokenRequest()
                            contentType(ContentType.Application.Json)
                            setBody(RefreshRequest(current.refreshToken))
                        }
                        when {
                            resp.status.value in 200..299 -> {
                                val p = resp.body<TokenPair>()
                                tokens.save(p)
                                BearerTokens(p.accessToken, p.refreshToken)
                            }
                            resp.status.value in 400..499 -> {          // token rejected or reuse detected => session is dead
                                tokens.clear(); events.emit(SessionEvent.SessionExpired); null
                            }
                            else -> null                                // 5xx: keep the session, fail this request only
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (e: Throwable) { null }                        // offline: do NOT sign the user out
                }
                // Send the token proactively on API calls (saves a 401 round-trip); never on /auth/*.
                sendWithoutRequest { req -> !req.url.encodedPath.trimStart('/').startsWith("api/v1/auth/") }
            }
        }
    }
    return if (engine != null) HttpClient(engine, setup) else HttpClient(setup)
}

/** Ktor caches the bearer tokens it loaded; call after login/logout so the next request reloads from TokenStore. */
fun HttpClient.resetAuthTokens() {
    authProviders.filterIsInstance<BearerAuthProvider>().forEach { it.clearToken() }
}
