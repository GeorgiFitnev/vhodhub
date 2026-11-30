package bg.vhodhub.shared.nav

import bg.vhodhub.shared.api.Role
import bg.vhodhub.shared.api.Role.*

/** Mirrors the server's URL zoning. PORTER may only ever see FRONT_DESK or GENERAL screens (enforced by a test). */
enum class Zone { GENERAL, FINANCE, GOVERNANCE, FRONT_DESK }

/** Every destination the app can show, with the roles the SERVER allows for its backing endpoints. */
enum class Screen(val zone: Zone, vararg allowed: Role) {
    // finance
    Balances(Zone.FINANCE, MANAGER),
    FeeTemplates(Zone.FINANCE, MANAGER),
    ChargeRuns(Zone.FINANCE, MANAGER),
    RecordPayment(Zone.FINANCE, MANAGER),
    MyLedger(Zone.FINANCE, OWNER, TENANT),             // TENANT additionally gated by UnitFlags.tenantCanViewFees
    Fund(Zone.FINANCE, MANAGER, OWNER),
    // general
    Weather(Zone.GENERAL, MANAGER, OWNER, TENANT),
    BuildingInfo(Zone.GENERAL, MANAGER, OWNER, TENANT, PORTER),
    Apartments(Zone.GENERAL, MANAGER),
    Team(Zone.GENERAL, MANAGER, OWNER),                // OWNER sees/invites tenants of own unit only
    // front desk
    Parcels(Zone.FRONT_DESK, PORTER, MANAGER, OWNER, TENANT),
    LogParcel(Zone.FRONT_DESK, PORTER),
    Directory(Zone.FRONT_DESK, PORTER, MANAGER);

    val roles: Set<Role> = allowed.toSet()
}
