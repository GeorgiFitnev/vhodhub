package bg.vhodhub.shared.nav

import bg.vhodhub.shared.api.ContextDto
import bg.vhodhub.shared.api.Role
import bg.vhodhub.shared.api.Role.*
import bg.vhodhub.shared.session.UnitFlags

enum class TabId { Home, Billing, Building, Parcels, Directory, Weather }

/** One bottom-bar tab: a root screen plus screens reachable from it. */
data class TabSpec(val id: TabId, val root: Screen, val reachable: List<Screen> = emptyList()) {
    val screens: List<Screen> get() = listOf(root) + reachable
}

/**
 * Role-based navigation as DATA: pure, no UI, trivially unit-testable.
 * The UI renders whatever this returns; it never contains `if (role == ...)` itself.
 * Defence in depth only — the server remains the authority and answers 403 regardless.
 */
object NavModel {
    fun tabs(ctx: ContextDto, flags: UnitFlags): List<TabSpec> = when (ctx.role) {
        MANAGER -> listOf(
            TabSpec(TabId.Home, Screen.Balances, listOf(Screen.Fund)),
            TabSpec(TabId.Billing, Screen.FeeTemplates, listOf(Screen.ChargeRuns, Screen.RecordPayment)),
            TabSpec(TabId.Building, Screen.Apartments, listOf(Screen.Team, Screen.BuildingInfo)),
            TabSpec(TabId.Parcels, Screen.Parcels, listOf(Screen.Directory)),
            TabSpec(TabId.Weather, Screen.Weather),
        )
        OWNER -> listOf(
            TabSpec(TabId.Home, Screen.MyLedger, listOf(Screen.Fund)),
            TabSpec(TabId.Building, Screen.BuildingInfo, listOf(Screen.Team)),
            TabSpec(TabId.Parcels, Screen.Parcels),
            TabSpec(TabId.Weather, Screen.Weather),
        )
        TENANT -> buildList {
            if (flags.tenantCanViewFees) add(TabSpec(TabId.Home, Screen.MyLedger))
            add(TabSpec(TabId.Building, Screen.BuildingInfo))
            add(TabSpec(TabId.Parcels, Screen.Parcels))
            add(TabSpec(TabId.Weather, Screen.Weather))
        }
        PORTER -> listOf(
            TabSpec(TabId.Parcels, Screen.Parcels, listOf(Screen.LogParcel)),
            TabSpec(TabId.Directory, Screen.Directory),
            TabSpec(TabId.Building, Screen.BuildingInfo),
        )
    }

    fun canOpen(ctx: ContextDto, flags: UnitFlags, screen: Screen): Boolean {
        if (ctx.role !in screen.roles) return false
        if (ctx.role == TENANT && screen == Screen.MyLedger && !flags.tenantCanViewFees) return false
        return true
    }

    fun tabFor(ctx: ContextDto, flags: UnitFlags, screen: Screen): TabId? =
        tabs(ctx, flags).firstOrNull { screen in it.screens }?.id

    /** Every role a given screen can be reached by — used by the invariant test. */
    fun rolesReaching(screen: Screen): Set<Role> = screen.roles
}
