package bg.vhodhub.shared.push

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Platform push code (Android FirebaseMessagingService, iOS AppDelegate) feeds this; shared code consumes it.
 * replay = 1 so a token/tap that arrives before the UI subscribes (cold start from a notification) is not lost.
 */
class PushBridge {
    private val _tokens = MutableSharedFlow<String>(replay = 1)
    private val _taps = MutableSharedFlow<Map<String, String>>(replay = 1, extraBufferCapacity = 4)

    val tokens: SharedFlow<String> = _tokens.asSharedFlow()
    val taps: SharedFlow<Map<String, String>> = _taps.asSharedFlow()

    var lastToken: String? = null
        private set

    fun onNewToken(token: String) { lastToken = token; _tokens.tryEmit(token) }
    fun onNotificationTap(data: Map<String, String>) { _taps.tryEmit(data) }
    fun consumeTap() = _taps.resetReplayCache()
}
