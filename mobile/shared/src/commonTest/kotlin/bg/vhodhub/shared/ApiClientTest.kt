package bg.vhodhub.shared

import bg.vhodhub.shared.api.*
import bg.vhodhub.shared.config.AppConfig
import bg.vhodhub.shared.session.ActiveContextHolder
import bg.vhodhub.shared.session.SessionEvent
import bg.vhodhub.shared.session.SessionEvents
import bg.vhodhub.shared.storage.TokenStore
import io.ktor.client.engine.mock.*
import io.ktor.client.request.get
import io.ktor.http.*
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ApiClientTest {
    private val json = createJson()
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val store = FakeSecureStore()
    private val tokens = TokenStore(store, json)
    private val holder = ActiveContextHolder()
    private val events = SessionEvents()
    private val seen = mutableListOf<io.ktor.client.request.HttpRequestData>()

    private fun client(handler: MockRequestHandler) =
        createHttpClient(AppConfig("http://localhost/"), tokens, holder, events, json, MockEngine { req -> seen += req; handler(this, req) })

    @Test fun contextHeaderIsSentToBuildingEndpointsButNeverToMeOrAuth() = runTest {
        tokens.save(TokenPair("a1", "r1", 900)); holder.membershipId = "m-1"
        val http = client { respond("[]", HttpStatusCode.OK, jsonHeaders) }
        http.get("api/v1/finance/balances"); http.get("api/v1/me/contexts")
        assertEquals("m-1", seen[0].headers[CONTEXT_HEADER])
        assertNull(seen[1].headers[CONTEXT_HEADER])                         // stale header on /me would 403 on the server
        assertEquals("Bearer a1", seen[1].headers[HttpHeaders.Authorization])
    }

    @Test fun expired_accessToken_isRefreshedOnce_andTheRequestRetried() = runTest {
        tokens.save(TokenPair("old", "r1", 900))
        val http = client { req ->
            when (req.url.encodedPath) {
                "/api/v1/auth/refresh" -> respond("""{"accessToken":"new","refreshToken":"r2","expiresInSeconds":900}""", HttpStatusCode.OK, jsonHeaders)
                else -> if (req.headers[HttpHeaders.Authorization] == "Bearer old")
                    respond("", HttpStatusCode.Unauthorized, headersOf(HttpHeaders.WWWAuthenticate, "Bearer realm=\"vhodhub\""))
                else respond("[]", HttpStatusCode.OK, jsonHeaders)
            }
        }
        assertEquals(HttpStatusCode.OK, http.get("api/v1/finance/balances").status)
        assertEquals("new", tokens.load()?.accessToken)
        assertEquals("r2", tokens.load()?.refreshToken)
        assertEquals(1, seen.count { it.url.encodedPath == "/api/v1/auth/refresh" })
    }

    @Test fun rejectedRefresh_clearsSession_andEmitsSessionExpired() = runTest {
        tokens.save(TokenPair("old", "r1", 900))
        val http = client { req ->
            if (req.url.encodedPath == "/api/v1/auth/refresh") respond("""{"error":"REFRESH_TOKEN_REUSED"}""", HttpStatusCode.Unauthorized, jsonHeaders)
            else respond("", HttpStatusCode.Unauthorized, headersOf(HttpHeaders.WWWAuthenticate, "Bearer"))
        }
        val event = async(start = CoroutineStart.UNDISPATCHED) { events.flow.first() }
        http.get("api/v1/finance/balances")
        assertEquals(SessionEvent.SessionExpired, event.await())
        assertNull(tokens.load())
    }

    @Test fun errorBodiesMapToTypedErrors() = runTest {
        tokens.save(TokenPair("a1", "r1", 900))
        fun api(status: HttpStatusCode, body: String) = ApiExecutor(client { respond(body, status, jsonHeaders) }, json, events)

        assertEquals(AppError.Forbidden, api(HttpStatusCode.Forbidden, """{"error":"FORBIDDEN"}""").get<List<BalanceRow>>("api/v1/finance/balances").exceptionOrNull())
        assertEquals(AppError.ContextInvalid, api(HttpStatusCode.Forbidden, """{"error":"CONTEXT_INVALID"}""").get<List<BalanceRow>>("api/v1/x").exceptionOrNull())
        assertEquals(AppError.Business("OWNERSHIP_SHARE_EXCEEDS_100", 422, null),
            api(HttpStatusCode.UnprocessableEntity, """{"error":"OWNERSHIP_SHARE_EXCEEDS_100"}""").get<ApartmentView>("api/v1/apartments").exceptionOrNull())
        val v = api(HttpStatusCode.UnprocessableEntity, """{"error":"VALIDATION_FAILED","fields":{"number":"must not be blank"}}""")
            .get<ApartmentView>("api/v1/apartments").exceptionOrNull()
        assertEquals(AppError.Validation(mapOf("number" to "must not be blank")), v)
        // wrong password must not look like an expired session
        assertIs<AppError.Business>(api(HttpStatusCode.Unauthorized, """{"error":"INVALID_CREDENTIALS"}""").get<TokenPair>("api/v1/auth/login").exceptionOrNull())
    }

    @Test fun serverPayloadsDecode_includingAbsentFieldsForTenantsAndPorters() {
        val tenantApt = json.decodeFromString(ApartmentView.serializer(), """{"id":"a","number":"4","residentCount":2,"tenantCanViewFees":true,"extra":1}""")
        assertNull(tenantApt.ownershipShare)
        val ledger = json.decodeFromString(Ledger.serializer(),
            """{"apartmentId":"a","charges":[{"chargeId":"c","category":"OPERATIONAL","description":"d","amountMinor":500,"dueDate":"2026-12-10"}]}""")
        assertNull(ledger.balanceMinor); assertNull(ledger.charges[0].outstandingMinor)
        val parcel = json.decodeFromString(ParcelView.serializer(),
            """{"id":"p","apartmentId":"a","status":"AWAITING_PICKUP","receivedAt":"2026-11-28T10:15:30.123456Z"}""")
        assertEquals(ParcelStatus.AWAITING_PICKUP, parcel.status)
    }
}
