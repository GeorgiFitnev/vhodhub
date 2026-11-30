package bg.vhodhub.shared.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bg.vhodhub.shared.api.Id
import bg.vhodhub.shared.nav.NavModel
import bg.vhodhub.shared.nav.TabId
import bg.vhodhub.shared.nav.TabSpec
import bg.vhodhub.shared.push.PushBridge
import bg.vhodhub.shared.push.PushRouter
import bg.vhodhub.shared.session.SessionManager
import bg.vhodhub.shared.session.SessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Everything the root composable needs: which "app" to show and, if active, the role-derived tabs. */
data class ShellState(val session: SessionState, val tabs: List<TabSpec>, val selectedTab: TabId?)

class AppViewModel(private val session: SessionManager, private val push: PushBridge) : ViewModel() {
    private val selected = MutableStateFlow<TabId?>(null)

    val state: StateFlow<ShellState> = combine(session.state, selected) { s, sel ->
        val tabs = (s as? SessionState.Active)?.let { NavModel.tabs(it.context, it.unit) }.orEmpty()
        ShellState(s, tabs, sel?.takeIf { id -> tabs.any { it.id == id } } ?: tabs.firstOrNull()?.id)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ShellState(SessionState.Loading, emptyList(), null))

    init {
        viewModelScope.launch { session.bootstrap() }
        viewModelScope.launch {
            push.taps.collect { tap ->
                // Cold start from a notification: the tap arrives while we are still Loading, so wait (bounded) for an active context.
                val active = withTimeoutOrNull(30_000) { session.state.first { it is SessionState.Active } } as? SessionState.Active
                if (active != null) handleTap(tap, active)
                push.consumeTap()
            }
        }
    }

    fun selectTab(id: TabId) { selected.value = id }
    fun switchContext(membershipId: Id) { selected.value = null; viewModelScope.launch { session.selectContext(membershipId) } }
    fun retry() { viewModelScope.launch { session.bootstrap() } }
    fun signOut() { selected.value = null; viewModelScope.launch { session.signOut() } }

    private suspend fun handleTap(data: Map<String, String>, active: SessionState.Active) {
        val target = PushRouter.resolve(data, active.all, active.context) ?: return
        if (target.membershipId != active.context.membershipId) session.selectContext(target.membershipId)
        (session.state.value as? SessionState.Active)?.let { a -> NavModel.tabFor(a.context, a.unit, target.screen)?.let { selected.value = it } }
    }
}
