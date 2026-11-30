# VhodHub

Condominium management platform for Bulgarian/European apartment buildings (entrances, apartments, ownership shares).
Roles: MANAGER · OWNER · TENANT · PORTER, with switchable building/role contexts.

```
vhodhub/
├─ backend/    Java 25 · Spring Boot 3 · Spring Security · JPA + JdbcTemplate · Flyway · PostgreSQL
├─ mobile/     Kotlin Multiplatform shared module (Ktor, Koin, MVI) + Compose Multiplatform shell
├─ docs/       RBAC_AND_STRUCTURE.md · KMP_ARCHITECTURE.md · api-flow.http
└─ docker-compose.yml   local PostgreSQL
```

## Status
Phase 1 MVP slice, **written but not yet compiled in CI** (the authoring sandbox had no Maven/Gradle access).
Only the fee-split algorithm was compiled and run (60k random splits sum exactly). Expect small compile fixes on first build.

Included: auth + refresh rotation, invites/memberships/context resolution, building & apartments (100% share rule),
monthly/one-off fee generation (EQUAL_PER_UNIT · PER_RESIDENT · BY_OWNERSHIP_SHARE), payments with FIFO allocation,
role-shaped ledger, porter parcel logging with transactional push outbox (FCM), RBAC default-deny + invariant tests,
KMP API/session/navigation/push layers.

Not yet: Gradle wrappers (run `gradle wrapper` once in `backend/` and `mobile/`), payment-proof upload (S3), announcements,
polls, documents, issues, visitors, real mobile screens, localisation.

## Run the backend
```bash
docker compose up -d                     # PostgreSQL on :5432 (db/user/password = vhodhub)
cd backend
gradle wrapper                           # first time only (Gradle 8.x)
./gradlew test                           # unit tests; PolicyInvariantTest needs Docker (Testcontainers)
./gradlew bootRun                        # http://localhost:8080  (Flyway applies V1 automatically)
```
Config via env: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET` (>= 32 bytes, **change it**), `FCM_CREDENTIALS` + `vhodhub.fcm.enabled=true` for real pushes
(default is a logging dry-run sender). Walk through the whole flow with `docs/api-flow.http`.

## Build the mobile shared module
Open `mobile/` in Android Studio (or IntelliJ with the KMP plugin), then:
```bash
cd mobile && gradle wrapper
./gradlew :shared:allTests               # Ktor MockEngine, nav-model, push-router, money tests
```
To get a runnable app: generate a `composeApp` module with the KMP wizard, add `implementation(project(":shared"))`,
copy `composeApp/src/commonMain/.../App.kt`, then wire Koin/push as described in `docs/KMP_ARCHITECTURE.md` §8.
Android emulator reaches the host backend at `http://10.0.2.2:8080/`.

## Security notes before any deployment
* Replace `JWT_SECRET`; terminate TLS in front of the API; rate-limit `/auth/**` and `/me/invites/redeem` (gateway or Bucket4j).
* Keep `V1__core_schema.sql` immutable once applied anywhere; add `V2__…` for changes.
* Consider Postgres RLS on `building_id` as an extra isolation layer (see docs/RBAC_AND_STRUCTURE.md).
