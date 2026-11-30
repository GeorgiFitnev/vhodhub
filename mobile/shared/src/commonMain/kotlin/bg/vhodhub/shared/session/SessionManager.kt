package bg.vhodhub.shared.session

import bg.vhodhub.shared.api.*
import bg.vhodhub.shared.push.PushBridge
import bg.vhodhub.shared.repo.AccountRepository
import bg.vhodhub.shared.repo.AuthRepository
import bg.vhodhub.shared.repo.BuildingRepository
import bg.vhodhub.shared.storage.TokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Owns "who am I and in which building/role am I acting". Single writer of ActiveContextHolder.
 * Public functions take the mutex; private helpers assume it is held (no re-entrancy needed).
 */
class SessionManager(
    scope: CoroutineScope,
    private val auth: AuthRepository,
    private val account: AccountRepository,
    private val buildings: BuildingRepository,
    private val tokens: TokenStore,
    private val holder: ActiveContextHolder,
    private val push: PushBridge,
    events: SessionEvents,
) {
    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()
    private val mutex = Mutex()

    init {
        scope.launch {
            events.flow.collect {
                when (it) {
                    SessionEvent.SessionExpired -> mutex.withLock { resetLocally() }
                    SessionEvent.ContextRevoked -> mutex.withLock { holder.membershipId = null; loadContexts(preferred = null) }
                }
            }
        }
    }

    /** Call once at app start and for "Retry". */
    suspend fun bootstrap() = mutex.withLock {
        if (!auth.hasSession()) _state.value = SessionState.SignedOut else loadContexts(tokens.activeMembershipId)
    }

    suspend fun signIn(email: String, password: String): Result<Unit> =
        auth.login(email, password).map { mutex.withLock { loadContexts(preferred = null) } }

    suspend fun register(email: String, password: String, fullName: String, phone: String? = null): Result<Unit> =
        auth.register(email, password, fullName, phone).map { mutex.withLock { loadContexts(preferred = null) } }

    suspend fun redeemInvite(code: String): Result<Unit> =
        account.redeemInvite(code).map { ctx -> mutex.withLock { loadContexts(preferred = ctx.membershipId) } }

    suspend fun createBuilding(req: BuildingRequest): Result<Unit> =
        account.createBuilding(req).map { ctx -> mutex.withLock { loadContexts(preferred = ctx.membershipId) } }

    /** Context switch. UI keys every screen/ViewModel on membershipId, so old state disappears with the old context. */
    suspend fun selectContext(membershipId: Id) = mutex.withLock {
        val all = when (val s = _state.value) { is SessionState.Active -> s.all; is SessionState.PickContext -> s.contexts; else -> return@withLock }
        all.firstOrNull { it.membershipId == membershipId }?.let { activate(it, all) }
    }

    /** Pull-to-refresh on the switcher, or after accepting a new invite elsewhere. */
    suspend fun refreshContexts() = mutex.withLock {
        loadContexts(preferred = (_state.value as? SessionState.Active)?.context?.membershipId)
    }

    suspend fun signOut() = mutex.withLock {
        push.lastToken?.let { account.unregisterDevice(it) }      // best effort, while the access token still works
        resetLocally()
    }

    // ---- private (mutex held) ----

    private suspend fun loadContexts(preferred: Id?) {
        account.contexts().fold(
            onSuccess = { list -> route(list, preferred) },
            onFailure = { e ->
                if (e is AppError.Unauthorized) {
                    resetLocally()
                } else {
                    _state.value = SessionState.Failed(e as? AppError ?: AppError.Unknown(null, e.message))
                }
                Unit
            },
        )
    }

    private suspend fun route(list: List<ContextDto>, preferred: Id?) {
        if (list.isEmpty()) { holder.membershipId = null; _state.value = SessionState.Onboarding; return }
        val pick = list.firstOrNull { it.membershipId == preferred } ?: list.singleOrNull()
        if (pick != null) activate(pick, list) else { holder.membershipId = null; _state.value = SessionState.PickContext(list) }
    }

    private suspend fun activate(ctx: ContextDto, all: List<ContextDto>) {
        holder.membershipId = ctx.membershipId                      // from now on every request carries this header
        tokens.activeMembershipId = ctx.membershipId
        val flags = if (ctx.role.isApartmentScoped && ctx.apartmentId != null)
            buildings.apartment(ctx.apartmentId).fold(onSuccess = { UnitFlags(it.tenantCanViewFees) }, onFailure = { UnitFlags() })
        else UnitFlags()
        _state.value = SessionState.Active(ctx, all, flags)
    }

    private fun resetLocally() {
        holder.membershipId = null
        auth.logout()                                                // clears tokens + active membership + Ktor's token cache
        _state.value = SessionState.SignedOut
    }
}
