package bg.vhodhub.shared.push

import bg.vhodhub.shared.config.PlatformInfo
import bg.vhodhub.shared.repo.AccountRepository
import bg.vhodhub.shared.session.SessionManager
import bg.vhodhub.shared.session.isAuthenticated
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * (Re)registers the FCM token whenever the user becomes authenticated or FCM rotates the token.
 * Registration needs only a valid login, not a building context, so it also runs during onboarding.
 */
class PushRegistrar(
    private val scope: CoroutineScope,
    private val session: SessionManager,
    private val bridge: PushBridge,
    private val account: AccountRepository,
    private val platform: PlatformInfo,
) {
    fun start() {
        scope.launch {
            combine(session.state.map { it.isAuthenticated }.distinctUntilChanged(), bridge.tokens) { authed, token -> if (authed) token else null }
                .filterNotNull()
                .collect { account.registerDevice(it, platform.devicePlatform) }   // best effort; retried on next token/login
        }
    }
}
