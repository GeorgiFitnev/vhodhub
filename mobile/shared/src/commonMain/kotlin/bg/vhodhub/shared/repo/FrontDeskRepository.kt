package bg.vhodhub.shared.repo

import bg.vhodhub.shared.api.*
import io.ktor.client.request.parameter

class FrontDeskRepository(private val api: ApiExecutor) {
    /** Staff: building-wide (default AWAITING_PICKUP). Residents: server ignores status and returns own unit's recent parcels. */
    suspend fun parcels(status: ParcelStatus? = null): Result<List<ParcelView>> =
        api.get("$V1/frontdesk/parcels") { status?.let { parameter("status", it.name) } }
    suspend fun logParcel(req: LogParcelRequest): Result<ParcelView> = api.post<LogParcelRequest, ParcelView>("$V1/frontdesk/parcels", req)
    suspend fun collect(id: Id, collectedByName: String): Result<ParcelView> =
        api.post<CollectRequest, ParcelView>("$V1/frontdesk/parcels/$id/collect", CollectRequest(collectedByName))
    suspend fun directory(): Result<List<DirectoryEntry>> = api.get("$V1/frontdesk/directory")
}
