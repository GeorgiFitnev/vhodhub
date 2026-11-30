package bg.vhodhub.shared.repo

import bg.vhodhub.shared.api.*
import io.ktor.client.request.parameter

/** Account operations that do not need an active context. */
class AccountRepository(private val api: ApiExecutor) {
    suspend fun contexts(): Result<List<ContextDto>> = api.get("$V1/me/contexts")
    suspend fun redeemInvite(code: String): Result<ContextDto> = api.post<RedeemRequest, ContextDto>("$V1/me/invites/redeem", RedeemRequest(code.trim()))
    suspend fun createBuilding(req: BuildingRequest): Result<ContextDto> = api.post<BuildingRequest, ContextDto>("$V1/me/buildings", req)
    suspend fun registerDevice(fcmToken: String, platform: String): Result<Unit> =
        api.put<DeviceTokenRequest, Unit>("$V1/me/device-tokens", DeviceTokenRequest(fcmToken, platform))
    suspend fun unregisterDevice(fcmToken: String): Result<Unit> = api.delete("$V1/me/device-tokens") { parameter("token", fcmToken) }
}
