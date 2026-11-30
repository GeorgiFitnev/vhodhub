package bg.vhodhub.shared

import bg.vhodhub.shared.api.ContextDto
import bg.vhodhub.shared.api.Role
import bg.vhodhub.shared.storage.SecureStore

class FakeSecureStore : SecureStore {
    val data = mutableMapOf<String, String>()
    override fun get(key: String) = data[key]
    override fun put(key: String, value: String) { data[key] = value }
    override fun remove(key: String) { data.remove(key) }
}

fun ctx(role: Role, apartmentId: String? = null, building: String = "b1", membership: String = "m-$role-${apartmentId ?: building}") =
    ContextDto(membership, building, "бл. 12", "А", role, apartmentId, apartmentId?.let { "N$it" })
