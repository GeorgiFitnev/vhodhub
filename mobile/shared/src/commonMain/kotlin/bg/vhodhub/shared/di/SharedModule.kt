package bg.vhodhub.shared.di

import bg.vhodhub.shared.api.ApiExecutor
import bg.vhodhub.shared.api.ContextDto
import bg.vhodhub.shared.api.createHttpClient
import bg.vhodhub.shared.api.createJson
import bg.vhodhub.shared.app.AppViewModel
import bg.vhodhub.shared.config.AppConfig
import bg.vhodhub.shared.feature.parcels.ParcelsViewModel
import bg.vhodhub.shared.feature.weather.WeatherViewModel
import bg.vhodhub.shared.push.PushBridge
import bg.vhodhub.shared.push.PushRegistrar
import bg.vhodhub.shared.repo.*
import bg.vhodhub.shared.session.ActiveContextHolder
import bg.vhodhub.shared.session.SessionEvents
import bg.vhodhub.shared.session.SessionManager
import bg.vhodhub.shared.storage.TokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Platform modules must provide: SecureStore, PlatformInfo. */
expect fun platformModule(): Module

fun sharedModule(config: AppConfig): Module = module {
    single { config }
    single { createJson() }
    single { SessionEvents() }
    single { ActiveContextHolder() }
    single { PushBridge() }
    single { TokenStore(get(), get()) }
    single { createHttpClient(get(), get(), get(), get(), get()) }
    single { ApiExecutor(get(), get(), get()) }

    single { AuthRepository(get(), get(), get()) }
    single { AccountRepository(get()) }
    single { BuildingRepository(get()) }
    single { TeamRepository(get()) }
    single { FinanceRepository(get()) }
    single { FrontDeskRepository(get()) }
    single { SnowCleaningRepository(get()) }
    single { WeatherRepository(get()) }

    single { CoroutineScope(SupervisorJob() + Dispatchers.Default) }          // app-lifetime scope
    single { SessionManager(get(), get(), get(), get(), get(), get(), get(), get()) }
    single(createdAtStart = true) { PushRegistrar(get(), get(), get(), get(), get()).also { it.start() } }

    viewModel { AppViewModel(get(), get()) }
    // Per-context ViewModels take the ContextDto as a parameter; the UI keys them by membershipId.
    viewModel { (ctx: ContextDto) -> ParcelsViewModel(ctx, get()) }
    viewModel { (ctx: ContextDto) -> WeatherViewModel(ctx, get()) }
}
