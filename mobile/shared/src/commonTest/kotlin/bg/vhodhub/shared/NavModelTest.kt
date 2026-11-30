package bg.vhodhub.shared

import bg.vhodhub.shared.api.Role
import bg.vhodhub.shared.nav.NavModel
import bg.vhodhub.shared.nav.Screen
import bg.vhodhub.shared.nav.TabId
import bg.vhodhub.shared.nav.Zone
import bg.vhodhub.shared.session.UnitFlags
import kotlin.test.*

/** Client-side twin of the server's PolicyInvariantTest. */
class NavModelTest {
    private val everyone = listOf(ctx(Role.MANAGER), ctx(Role.OWNER, "a1"), ctx(Role.TENANT, "a1"), ctx(Role.PORTER))

    @Test fun porterNeverSeesFinanceOrGovernance() {
        val tabs = NavModel.tabs(ctx(Role.PORTER), UnitFlags(tenantCanViewFees = true))
        val zones = tabs.flatMap { it.screens }.map { it.zone }.toSet()
        assertTrue(zones.none { it == Zone.FINANCE || it == Zone.GOVERNANCE }, "porter reached $zones")
        assertEquals(Screen.Parcels, tabs.first().root)
    }

    @Test fun everyTabScreenIsOpenableByItsRole() {
        for (c in everyone) for (flags in listOf(UnitFlags(false), UnitFlags(true)))
            NavModel.tabs(c, flags).flatMap { it.screens }.forEach { s ->
                assertTrue(NavModel.canOpen(c, flags, s), "${c.role} shown $s but cannot open it")
            }
    }

    @Test fun tenantLedgerFollowsOwnerToggle() {
        val tenant = ctx(Role.TENANT, "a1")
        assertTrue(NavModel.tabs(tenant, UnitFlags(false)).none { it.root == Screen.MyLedger })
        assertTrue(NavModel.tabs(tenant, UnitFlags(true)).any { it.root == Screen.MyLedger })
        assertFalse(NavModel.canOpen(tenant, UnitFlags(false), Screen.MyLedger))   // deep link / push can't bypass the toggle either
    }

    @Test fun managerOnlyScreensAreNotOfferedToOthers() {
        val managerOnly = Screen.entries.filter { it.roles == setOf(Role.MANAGER) }
        for (c in everyone.filter { it.role != Role.MANAGER })
            assertTrue(NavModel.tabs(c, UnitFlags(true)).flatMap { it.screens }.none { it in managerOnly })
    }

    @Test fun managerGetsBillingTab_ownerDoesNot() {
        assertTrue(NavModel.tabs(ctx(Role.MANAGER), UnitFlags()).any { it.id == TabId.Billing })
        assertTrue(NavModel.tabs(ctx(Role.OWNER, "a1"), UnitFlags()).none { it.id == TabId.Billing })
    }

    @Test fun weatherIsAvailableToResidentsButNotPorters() {
        for (c in everyone.filter { it.role != Role.PORTER }) {
            assertTrue(NavModel.tabs(c, UnitFlags(true)).flatMap { it.screens }.contains(Screen.Weather))
        }
        assertFalse(NavModel.tabs(ctx(Role.PORTER), UnitFlags(true)).flatMap { it.screens }.contains(Screen.Weather))
    }
}
