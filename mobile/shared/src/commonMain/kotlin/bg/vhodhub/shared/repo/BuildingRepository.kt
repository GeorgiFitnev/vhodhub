package bg.vhodhub.shared.repo

import bg.vhodhub.shared.api.*

/** Building metadata + apartments. The building is implied by the active context, never passed. */
class BuildingRepository(private val api: ApiExecutor) {
    suspend fun current(): Result<BuildingView> = api.get("$V1/buildings/current")
    suspend fun update(req: BuildingRequest): Result<BuildingView> = api.put<BuildingRequest, BuildingView>("$V1/buildings/current", req)

    suspend fun apartments(): Result<List<ApartmentView>> = api.get("$V1/apartments")                        // MANAGER
    suspend fun apartment(id: Id): Result<ApartmentView> = api.get("$V1/apartments/$id")                     // MANAGER / own unit
    suspend fun createApartment(req: ApartmentRequest): Result<ApartmentView> = api.post<ApartmentRequest, ApartmentView>("$V1/apartments", req)
    suspend fun updateApartment(id: Id, req: ApartmentRequest): Result<ApartmentView> = api.put<ApartmentRequest, ApartmentView>("$V1/apartments/$id", req)
    suspend fun setTenantFeeVisibility(id: Id, visible: Boolean): Result<ApartmentView> =
        api.put<VisibilityRequest, ApartmentView>("$V1/apartments/$id/tenant-fee-visibility", VisibilityRequest(visible))
}
