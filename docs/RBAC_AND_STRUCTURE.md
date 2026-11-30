# VhodHub — RBAC Matrix & Backend Structure (Java 25 / Spring Boot 3)

## 1. Context model
- JWT (`sub` = userId) proves **who**. Header `X-Membership-Id` selects the **active context** (one membership = building + role + optional apartment).
- `ContextResolutionFilter` verifies the membership is ACTIVE and belongs to the caller; the client never sends `buildingId`/`apartmentId`/`role` for scoping.
- Endpoints do **not** carry `{buildingId}` in the path; the building always comes from `ActiveContext` (removes a whole class of IDOR bugs).
- Switching context in the app = sending a different `X-Membership-Id`. `GET /api/v1/me/contexts` lists the caller's memberships.

## 2. Enforcement layers (all must pass)
| # | Layer | Mechanism |
|---|-------|-----------|
| 1 | Authentication | JWT resource server |
| 2 | Context validity | `ContextResolutionFilter` |
| 3 | Role gate, **default deny** | `@RequiresRole` + `RoleAuthorizationInterceptor` (no annotation = 403) |
| 4 | Porter zone | Interceptor allowlist `PORTER_ALLOWED_PREFIXES` |
| 5 | Row scope | `UnitAccessGuard`, repositories always filter by `ctx.buildingId` (and `apartmentId` for residents) |
| 6 | Field scope | Separate DTOs per role (e.g. `PorterApartmentView`, tenant ledger = OPERATIONAL only) |
| 7 | DB integrity | Composite FKs `(apartment_id, building_id)`; optional Postgres RLS on `app.building_id` as hardening |
| 8 | CI invariant | `PolicyInvariantTest` fails build on missing policy or porter outside front-desk |

## 3. Authorization matrix
`RW` full · `R` read · `own` only own apartment · `—` denied (403)

| Resource | MANAGER | OWNER | TENANT | PORTER |
|---|---|---|---|---|
| Building metadata (address, entrance, IBAN) | RW | R | R (no IBAN edit) | R (name/address only) |
| Apartments (share %, residents, floor) | RW | own R | own R (no share %) | — |
| Restricted directory (number, floor, resident names) | R | — | — | R |
| Invites / memberships | create/revoke all roles | create/revoke **TENANT** for own apt | — | — |
| `tenant_can_view_fees` toggle | RW | own RW | — | — |
| Fee templates & charge runs (generate) | RW | — | — | — |
| Unit charges / ledger | RW all | own R (all categories) | own R, **OPERATIONAL only, if toggle on** | — |
| Balances & overdue | R all | own R | — | — |
| Payments: record cash/bank | RW | — | — | — |
| Payments: upload proof | review (approve/reject) | own create + R | — | — |
| Repair fund summary | R | R | — | — |
| Expenses / repair costs | RW | R (fund-level) | — | — |
| Announcements | RW | R (ALL + OWNERS_ONLY) | R (ALL_RESIDENTS) | — |
| Documents | RW | R (all) | R (ALL_RESIDENTS) | — |
| Polls | RW | R + vote (1 per apartment) | R if ALL_RESIDENTS, no vote | — |
| Issues | RW triage + costs | create; R own + COMMON_AREA | create; R own + COMMON_AREA | create/R own, scope LOBBY only |
| Parcels | R | own R (+push) | own R (+push) | create, mark collected |
| Visitors | R | own pre-authorize/cancel | own pre-authorize/cancel | log walk-ins, R pre-authorized |
| Shift handover notes | R | — | — | RW |
| Notifications inbox / device tokens | own | own | own | own |
| Snow-cleaning rota | RW | R | R | — |
| Weather forecast / severe alerts | R | R | R | — |

Snow cleaning is disabled by default. A manager must opt a building in with
`PUT /api/v1/snow-cleaning/settings` and `{"enabled":true}` before seasons can
be created or viewed. Snow-cleaning seasons are generated for an explicit date range (maximum 366 days).
All apartments present at generation are snapshotted and assigned once per calendar day,
cycling in apartment-number order. Managers can swap two scheduled dates, skip a date
without shifting later assignments, or reinstate a skipped date. Overlapping seasons
within one building are rejected.

## 4. URL zoning
```
/api/v1/auth/**          PublicEndpoint
/api/v1/me/**            NoContext   (contexts, invite redeem, device tokens)
/api/v1/buildings, /apartments, /invites        MANAGER | OWNER (tenant invites)
/api/v1/finance/**       MANAGER | OWNER | TENANT   (never PORTER)
/api/v1/governance/**    MANAGER | OWNER | TENANT   (announcements, documents, polls; never PORTER)
/api/v1/issues           all roles (service filters by role/scope)
/api/v1/snow-cleaning/** MANAGER (create/edit); MANAGER, OWNER, TENANT (read); never PORTER
/api/v1/frontdesk/**     PORTER (+ MANAGER read, OWNER/TENANT own parcels & visitor pre-auth)
```

## 5. Project structure
```
backend/
├─ build.gradle.kts
└─ src/main/java/bg/vhodhub/
   ├─ VhodHubApplication.java
   ├─ common/        errors (ControllerAdvice), Money (minor units + allocate()), Clock, audit
   ├─ security/      Role, ActiveContext, RequiresRole, ContextResolutionFilter, interceptor, guards, AudiencePolicy
   ├─ identity/      user, auth (login/refresh), invite (create/redeem/revoke), membership (MembershipLookup impl)
   ├─ building/      building, apartment (+ share validation)
   ├─ finance/       feetemplate, chargerun (SplitCalculator), payment (record/review/allocate FIFO), balance
   ├─ snow/          dated snow-cleaning rota generation, manager overrides, resident read access
   ├─ governance/    announcement, document, poll
   ├─ issues/        issue, photo, expense
   ├─ frontdesk/     parcel, visitor, shiftnote, directory   (own DTOs, no imports from finance/governance)
   ├─ notification/  Notifier (writes outbox row), FcmDispatcher (@Scheduled, SKIP LOCKED), DeviceToken
   └─ storage/       S3 presigned upload/download
src/main/resources/db/migration/V1__core_schema.sql through V5__snow_cleaning_opt_in.sql
src/test/java/bg/vhodhub/security/PolicyInvariantTest.java
```
Add an ArchUnit rule: `frontdesk..` must not depend on `finance..` or `governance..`.

## 6. Split rule contract (for the next step)
`SplitCalculator.split(totalMinor, List<Basis>)` uses the **largest-remainder method** so shares sum exactly to the total:
- `EQUAL_PER_UNIT` → basis 1 per apartment
- `PER_RESIDENT` → basis `resident_count` (apartments with 0 residents pay 0)
- `BY_OWNERSHIP_SHARE` → basis `ownership_share` (requires shares > 0)
The basis used is stored in `unit_charges.basis_value` for auditability.

## 7. Snow-cleaning rota API
All routes use the active building context (`X-Membership-Id`).
- `GET /api/v1/snow-cleaning/settings` (MANAGER, OWNER, TENANT) reports whether the building opted in; `PUT /api/v1/snow-cleaning/settings` (MANAGER) enables or disables the rota.
- `POST /api/v1/snow-cleaning/seasons` (MANAGER): body `{"startDate":"2026-12-01","endDate":"2027-03-31"}`; generates one assignment per calendar day, cycling through the apartments present when the season is created.
- `GET /api/v1/snow-cleaning/seasons` and `GET /api/v1/snow-cleaning/seasons/{id}/assignments` (MANAGER, OWNER, TENANT): view the building rota.
- `POST /api/v1/snow-cleaning/seasons/{id}/swap` (MANAGER): body `{"firstDate":"2026-12-01","secondDate":"2026-12-02"}`; swaps the responsible apartments on two scheduled dates.
- `POST /api/v1/snow-cleaning/seasons/{id}/assignments/{date}/skip` and `/reinstate` (MANAGER): change that date's status without shifting later turns.

Season dates are inclusive, must not overlap another season in the same building, and are limited to 366 days. PORTER is denied by both the role policy and the front-desk-only URL allowlist.

## 8. Weather forecast and alerts
Managers set the building latitude/longitude with `PUT /api/v1/weather/location`; these coordinates are sent to Open-Meteo, but the street address is not. `GET /api/v1/weather/forecast` is available to MANAGER, OWNER, and TENANT, and `POST /api/v1/weather/refresh` lets a manager fetch an update immediately. Configured buildings refresh every six hours and cache a seven-day forecast. New severe hazards create an in-app notification and push at most once per hazard per forecast date for active managers, owners, and tenants; porters are excluded. Thresholds are wind gusts >= 70 km/h, daily snowfall >= 10 cm, and daily rain >= 30 mm.
