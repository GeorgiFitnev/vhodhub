package bg.vhodhub.shared.di

import bg.vhodhub.shared.config.AppConfig
import bg.vhodhub.shared.config.PlatformInfo
import bg.vhodhub.shared.push.PushBridge
import bg.vhodhub.shared.storage.KVaultSecureStore
import bg.vhodhub.shared.storage.SecureStore
import com.liftric.kvault.KVault
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.mp.KoinPlatform

actual fun platformModule(): Module = module {
    single<SecureStore> { KVaultSecureStore(KVault()) }          // Keychain
    single { PlatformInfo("IOS") }
}

/** Swift: `IosEntryKt.doInitKoin(baseUrl: "https://api.vhodhub.bg/")` in the App initializer. */
fun doInitKoin(baseUrl: String) {
    startKoin { modules(sharedModule(AppConfig(baseUrl)), platformModule()) }
}

/** Swift: forward APNs/FCM callbacks. `IosPush.shared.onToken(token)` / `.onTap(userInfo)`. */
object IosPush {
    private val bridge: PushBridge get() = KoinPlatform.getKoin().get()
    fun onToken(token: String) = bridge.onNewToken(token)
    fun onTap(userInfo: Map<String, String>) = bridge.onNotificationTap(userInfo)
}
