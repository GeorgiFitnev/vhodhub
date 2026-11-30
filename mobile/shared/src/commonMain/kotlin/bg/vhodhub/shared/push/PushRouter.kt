package bg.vhodhub.shared.push

import bg.vhodhub.shared.api.ContextDto
import bg.vhodhub.shared.api.Id
import bg.vhodhub.shared.api.isApartmentScoped
import bg.vhodhub.shared.nav.Screen

data class PushTarget(val membershipId: Id, val screen: Screen)

/**
 * Pure function: a notification tap -> which context to activate and which screen to open.
 * The server payload carries apartmentId (not buildingId), so we pick the resident membership of THAT apartment.
 * A user who is owner of apt 3 and tenant of apt 9 gets switched to the right context automatically.
 */
object PushRouter {
    fun resolve(data: Map<String, String>, contexts: List<ContextDto>, active: ContextDto?): PushTarget? {
        when (data["type"]) {
            "PARCEL_RECEIVED" -> {
                val apartmentId = data["apartmentId"] ?: return null
                val candidates = contexts.filter { it.apartmentId == apartmentId && it.role.isApartmentScoped }
                val pick = candidates.firstOrNull { it.membershipId == active?.membershipId } ?: candidates.firstOrNull()
                return pick?.let { PushTarget(it.membershipId, Screen.Parcels) }
            }
            "WEATHER_ALERT" -> {
                val buildingId = data["buildingId"] ?: return null
                val candidates = contexts.filter { it.buildingId == buildingId && it.role in Screen.Weather.roles }
                val pick = candidates.firstOrNull { it.membershipId == active?.membershipId } ?: candidates.firstOrNull()
                return pick?.let { PushTarget(it.membershipId, Screen.Weather) }
            }
            else -> return null          // unknown/newer type: ignore rather than guess
        }
    }
}
