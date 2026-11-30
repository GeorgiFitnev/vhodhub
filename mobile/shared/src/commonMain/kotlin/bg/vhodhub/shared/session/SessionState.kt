package bg.vhodhub.shared.session

import bg.vhodhub.shared.api.AppError
import bg.vhodhub.shared.api.ContextDto

/** Per-apartment switches that change what the UI may show (fetched once per context activation). */
data class UnitFlags(val tenantCanViewFees: Boolean = false)

sealed interface SessionState {
    data object Loading : SessionState
    data object SignedOut : SessionState
    /** Signed in but has no membership yet: show "enter invite code" / "create my building". */
    data object Onboarding : SessionState
    /** Several memberships and none remembered: show the context picker. */
    data class PickContext(val contexts: List<ContextDto>) : SessionState
    data class Active(val context: ContextDto, val all: List<ContextDto>, val unit: UnitFlags) : SessionState
    /** Could not load contexts (offline/5xx). UI offers Retry; the session itself is intact. */
    data class Failed(val error: AppError) : SessionState
}

val SessionState.isAuthenticated: Boolean
    get() = this is SessionState.Active || this is SessionState.PickContext || this is SessionState.Onboarding
