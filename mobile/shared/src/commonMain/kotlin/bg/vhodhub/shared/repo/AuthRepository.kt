package bg.vhodhub.shared.repo

import bg.vhodhub.shared.api.*
import bg.vhodhub.shared.storage.TokenStore
import io.ktor.client.HttpClient

internal const val V1 = "api/v1"

class AuthRepository(private val api: ApiExecutor, private val tokens: TokenStore, private val http: HttpClient) {
    fun hasSession(): Boolean = tokens.load() != null

    suspend fun register(email: String, password: String, fullName: String, phone: String? = null): Result<TokenPair> =
        api.post<RegisterRequest, TokenPair>("$V1/auth/register", RegisterRequest(email.trim(), password, fullName.trim(), phone)).onSuccess(::persist)

    suspend fun login(email: String, password: String): Result<TokenPair> =
        api.post<LoginRequest, TokenPair>("$V1/auth/login", LoginRequest(email.trim(), password)).onSuccess(::persist)

    /** Local only; the server has no logout (access tokens are short-lived, refresh tokens expire server-side). */
    fun logout() { tokens.clear(); http.resetAuthTokens() }

    private fun persist(p: TokenPair) { tokens.save(p); http.resetAuthTokens() }
}
