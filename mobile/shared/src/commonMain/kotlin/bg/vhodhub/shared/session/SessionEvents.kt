package bg.vhodhub.shared.session

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface SessionEvent {
    /** Refresh token rejected / reused: the user must sign in again. */
    data object SessionExpired : SessionEvent
    /** Server rejected the active membership (revoked, user disabled): reload contexts. */
    data object ContextRevoked : SessionEvent
}

/** Decouples the HTTP layer from SessionManager (which itself depends on repositories => no dependency cycle). */
class SessionEvents {
    private val _flow = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val flow: SharedFlow<SessionEvent> = _flow.asSharedFlow()
    fun emit(e: SessionEvent) { _flow.tryEmit(e) }
}

/** Read by the HTTP layer on every request to stamp X-Membership-Id; written only by SessionManager. */
class ActiveContextHolder {
    private val id = MutableStateFlow<String?>(null)          // atomic, safe to read from Ktor's dispatcher threads
    var membershipId: String?
        get() = id.value
        set(v) { id.value = v }
}
