package bg.vhodhub.shared

import bg.vhodhub.shared.api.Role
import bg.vhodhub.shared.nav.Screen
import bg.vhodhub.shared.push.PushRouter
import kotlin.test.*

class PushRouterTest {
    private val owner3 = ctx(Role.OWNER, "apt-3", "b1")
    private val tenant9 = ctx(Role.TENANT, "apt-9", "b2")
    private val manager = ctx(Role.MANAGER, null, "b1")
    private val all = listOf(manager, owner3, tenant9)

    @Test fun parcelTapSwitchesToTheResidentContextOfThatApartment() {
        val t = PushRouter.resolve(mapOf("type" to "PARCEL_RECEIVED", "apartmentId" to "apt-9"), all, active = manager)!!
        assertEquals(tenant9.membershipId, t.membershipId)
        assertEquals(Screen.Parcels, t.screen)
    }

    @Test fun staysInActiveContextWhenItAlreadyMatches() {
        val t = PushRouter.resolve(mapOf("type" to "PARCEL_RECEIVED", "apartmentId" to "apt-3"), all, active = owner3)!!
        assertEquals(owner3.membershipId, t.membershipId)
    }

    @Test fun weatherAlertOpensTheMatchingBuildingWithoutSelectingPorterContext() {
        val porter = ctx(Role.PORTER, building = "b1")
        val t = PushRouter.resolve(mapOf("type" to "WEATHER_ALERT", "buildingId" to "b1"),
            listOf(porter, owner3, manager), active = tenant9)!!
        assertEquals(Screen.Weather, t.screen)
        assertEquals(manager.membershipId, t.membershipId)
        assertNull(PushRouter.resolve(mapOf("type" to "WEATHER_ALERT", "buildingId" to "b1"),
            listOf(porter), active = porter))
    }

    @Test fun ignoresApartmentsTheUserNoLongerBelongsTo_andUnknownTypes() {
        assertNull(PushRouter.resolve(mapOf("type" to "PARCEL_RECEIVED", "apartmentId" to "apt-404"), all, manager))
        assertNull(PushRouter.resolve(mapOf("type" to "SOMETHING_NEW"), all, manager))
        assertNull(PushRouter.resolve(mapOf("type" to "PARCEL_RECEIVED"), all, manager))
    }
}
