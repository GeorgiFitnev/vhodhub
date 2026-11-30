package bg.vhodhub.shared.di

import bg.vhodhub.shared.config.PlatformInfo
import bg.vhodhub.shared.storage.KVaultSecureStore
import bg.vhodhub.shared.storage.SecureStore
import com.liftric.kvault.KVault
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

actual fun platformModule(): Module = module {
    single<SecureStore> { KVaultSecureStore(KVault(androidContext())) }
    single { PlatformInfo("ANDROID") }
}
