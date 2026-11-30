# VhodHub — KMP shared module (Step 4)

## 1. Layers (`mobile/shared/src/commonMain/.../shared`)
```
 composeApp (Compose MP)  ── renders state, sends intents. NO role logic, NO HTTP.
        │
 app/AppViewModel ─ ShellState(session, tabs, selectedTab)         feature/*/XxxViewModel (MVI, one per ACTIVE CONTEXT)
        │                                                                   │
 session/SessionManager ──── nav/NavModel (role -> tabs, pure)       repo/*Repository (one-liners)
   │  ▲ state: Loading|SignedOut|Onboarding|PickContext|Active|Failed          │
   │  └── push/PushRouter (tap -> context + screen, pure)                      ▼
   ▼                                                              api/ApiExecutor  (HTTP -> Result<T>, errors -> AppError)
 ActiveContextHolder ──────────────────────────────────────────►  api/HttpClientFactory (Ktor: JSON, Bearer+refresh, X-Membership-Id)
 SessionEvents (SessionExpired | ContextRevoked) ◄───────────────  storage/TokenStore ─ SecureStore (Keychain / encrypted prefs)
```
Dependency rule: UI → ViewModels → SessionManager/Repositories → ApiExecutor → Ktor. Nothing points upward; `SessionEvents` is the
one-way channel from the HTTP layer back to the session (this is what removes the SessionManager ⇄ repository cycle).

## 2. The active-context contract (mirrors the server)
| Step | Client | Server |
|---|---|---|
| Sign in | `AuthRepository.login` → tokens in `TokenStore` | JWT has only `sub` |
| List contexts | `GET /me/contexts` (no context header) | memberships of the caller |
| Choose | `SessionManager.selectContext(id)` sets `ActiveContextHolder` + persists id | — |
| Every API call | `X-Membership-Id: <id>` added by a Ktor plugin, **except** `/api/v1/auth/**` and `/api/v1/me/**` | `ContextResolutionFilter` verifies ACTIVE + owned by caller |
| Revoked meanwhile | server answers `403 CONTEXT_INVALID` → `AppError.ContextInvalid` → `ContextRevoked` event → contexts reloaded, auto-picks the remaining one or shows the picker | revocation is instant (no roles in JWT) |

Why the header is skipped on `/me/**`: the server validates the header whenever it is present, so a stale id would turn
`GET /me/contexts` — the very call that repairs the situation — into a 403.

**No cross-context leakage.** UI subtree and ViewModels are keyed by `membershipId` (`key(ctx.membershipId) { … }`,
`koinViewModel(key = …) { parametersOf(ctx) }`). Switching building/role disposes everything; there is no shared cache to clear.

## 3. Role-based navigation
`NavModel.tabs(context, UnitFlags)` returns `List<TabSpec>`; the UI renders it blindly.
`Screen` carries `zone` + `roles` copied from the server matrix. Tested invariants (`NavModelTest`, client twin of `PolicyInvariantTest`):
* PORTER never reaches FINANCE/GOVERNANCE screens.
* Every screen a role is shown, that role can open (`canOpen`), for both values of the tenant-fee flag.
* Manager-only screens are never offered to other roles; tenant ledger follows the owner's `tenantCanViewFees` toggle
  (loaded once per context from `GET /apartments/{id}`, which the server allows for TENANT).
This is defence in depth for UX; the server stays the authority and answers 403 regardless.

## 4. Error contract (`AppError`)
| HTTP / body | AppError | Effect |
|---|---|---|
| network / timeout | `Network` | UI: offline message; session untouched |
| 401 (after refresh failed) | `Unauthorized` | `SessionExpired` → local sign-out |
| 401 `INVALID_CREDENTIALS` | `Business` | wrong password ≠ expired session |
| 403 `FORBIDDEN` | `Forbidden` | |
| 403 `CONTEXT_INVALID` | `ContextInvalid` | `ContextRevoked` → reload contexts |
| 400 `CONTEXT_REQUIRED` | `ContextRequired` | client bug |
| 422 `VALIDATION_FAILED` | `Validation(fields)` | per-field errors |
| other 4xx with `error` | `Business(code,…)` | `toErrorKey()` → localized string in UI |

Shared code contains no user-facing text; `ErrorKey` is mapped to bg/en strings by the UI.

## 5. Token refresh (Ktor `Auth` + `TokenStore`)
* Access token sent proactively on all `/api/v1/**` except `/auth/**`; on 401 Ktor calls `refreshTokens` once (serialised), then retries.
* Refresh response 4xx ⇒ tokens cleared + `SessionExpired`; 5xx or offline ⇒ request fails but the user stays signed in.
* Server rotates refresh tokens and revokes **all** sessions if a rotated token is replayed; the client surfaces this as a normal sign-out.
* Gotcha handled: Ktor caches loaded bearer tokens, so `resetAuthTokens()` runs after login/logout.
* `expectSuccess = false` on purpose: errors are mapped in `ApiExecutor`, so Auth's 401 handling is never pre-empted by a validator.

## 6. Push
`PushBridge` (shared) ← Android `FirebaseMessagingService` / iOS AppDelegate. `PushRegistrar` registers the token when the user is
authenticated (no building needed) and on every FCM rotation; sign-out calls `DELETE /me/device-tokens?token=` first so a handed-over phone
stops receiving the previous user's alerts (endpoint added to the backend in this step). A tap carries `{type, apartmentId, parcelId}`;
`PushRouter` picks the resident membership **of that apartment**, `AppViewModel` switches context if needed and selects the Parcels tab.
Cold-start taps are held (replay=1, 30 s bound) until a context is active.

## 7. Server contract this client relies on
1. Spring's resource server answers expired/invalid JWTs with `401` + `WWW-Authenticate: Bearer…` (default). Ktor's Auth plugin keys its refresh on that header.
2. Jackson: `non_null` inclusion, ISO dates (`write-dates-as-timestamps: false`) so `YearMonth` is `"2026-12"` — set in `application.yml`.
3. `PUT /me/device-tokens` and `DELETE …` return 204.
4. Money is minor units everywhere; ownership share is a JSON number (client uses `Double`; ≤4 decimals, display-only).
5. Unknown enum values from a newer server would fail decoding (`coerceInputValues` only helps for defaulted fields) — add `@JsonClassDiscriminator`-style
   fallbacks or `UNKNOWN` entries before shipping a version that must survive server upgrades.

## 8. Wiring the platforms
**Android** (`Application.onCreate`):
```kotlin
startKoin {
    androidContext(this@App)
    modules(sharedModule(AppConfig("http://10.0.2.2:8080/")), platformModule())
}
```
```kotlin
class VhodHubMessagingService : FirebaseMessagingService() {
    private val bridge: PushBridge by inject()
    override fun onNewToken(token: String) = bridge.onNewToken(token)
}
// MainActivity: in onCreate/onNewIntent -> intent.extras?.keySet()?.associateWith { intent.extras!!.getString(it) ?: "" }?.let(bridge::onNotificationTap)
```
**iOS** (`iOSApp.swift`): `IosEntryKt.doInitKoin(baseUrl: "https://api.vhodhub.bg/")`; in `didReceiveRemoteNotification` / `userNotificationCenter(_:didReceive:)`
call `IosPush.shared.onTap(userInfo: …)`; in `messaging(_:didReceiveRegistrationToken:)` call `IosPush.shared.onToken(token:)`.

## 9. Not in this step
Real screens (auth, onboarding, ledger, fees, apartments, team) — each is: new `Screen` entry → ViewModel (same MVI shape as `ParcelsViewModel`) → composable.
Payment-proof upload (needs the S3 presign endpoint), announcements/polls/documents/issues/visitors (backend phases 2–3), localisation resources, offline cache.
