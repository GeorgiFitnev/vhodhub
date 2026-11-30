package bg.vhodhub.shared.repo

import bg.vhodhub.shared.api.*

/** Invites and memberships. MANAGER: whole building. OWNER: tenants of own apartment only (server-enforced). */
class TeamRepository(private val api: ApiExecutor) {
    suspend fun openInvites(): Result<List<OpenInvite>> = api.get("$V1/invites")
    suspend fun createInvite(req: CreateInviteRequest): Result<InviteCreated> = api.post<CreateInviteRequest, InviteCreated>("$V1/invites", req)
    suspend fun revokeInvite(id: Id): Result<Unit> = api.delete("$V1/invites/$id")
    suspend fun members(): Result<List<Member>> = api.get("$V1/memberships")
    suspend fun revokeMembership(id: Id): Result<Unit> = api.delete("$V1/memberships/$id")
}
