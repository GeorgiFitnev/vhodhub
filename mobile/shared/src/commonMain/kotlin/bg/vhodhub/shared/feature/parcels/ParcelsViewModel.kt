package bg.vhodhub.shared.feature.parcels

import androidx.lifecycle.viewModelScope
import bg.vhodhub.shared.api.*
import bg.vhodhub.shared.mvi.ErrorKey
import bg.vhodhub.shared.mvi.MviViewModel
import bg.vhodhub.shared.mvi.toErrorKey
import bg.vhodhub.shared.repo.FrontDeskRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

data class ParcelsState(
    val loading: Boolean = false,
    val submitting: Boolean = false,
    val parcels: List<ParcelView> = emptyList(),
    val directory: List<DirectoryEntry> = emptyList(),   // porter / manager only
    val error: ErrorKey? = null,
)

sealed interface ParcelsIntent {
    data object Load : ParcelsIntent
    data class Log(val apartmentId: Id, val carrier: String?, val description: String?) : ParcelsIntent
    data class Collect(val parcelId: Id, val collectedByName: String) : ParcelsIntent
    data object DismissError : ParcelsIntent
}

sealed interface ParcelsEffect {
    data object Logged : ParcelsEffect
    data object HandedOver : ParcelsEffect
}

/**
 * One instance PER ACTIVE CONTEXT (constructed with that context, keyed by membershipId in the UI),
 * so switching building/role discards it and nothing from the previous context can leak into the next.
 * Same role-aware screen serves all four roles; only what it loads/offers differs.
 */
class ParcelsViewModel(
    val ctx: ContextDto,
    private val repo: FrontDeskRepository,
) : MviViewModel<ParcelsState, ParcelsIntent, ParcelsEffect>(ParcelsState()) {

    val canLog: Boolean = ctx.role == Role.PORTER
    private val loadsDirectory: Boolean = ctx.role == Role.PORTER || ctx.role == Role.MANAGER

    init { onIntent(ParcelsIntent.Load) }

    override fun onIntent(intent: ParcelsIntent) {
        when (intent) {
            ParcelsIntent.Load -> load()
            is ParcelsIntent.Log -> if (canLog) log(intent)
            is ParcelsIntent.Collect -> if (canLog) collect(intent)
            ParcelsIntent.DismissError -> reduce { copy(error = null) }
        }
    }

    private fun load() = viewModelScope.launch {
        reduce { copy(loading = true, error = null) }
        coroutineScope {
            val parcels = async { repo.parcels() }
            val directory = async { if (loadsDirectory) repo.directory() else Result.success(emptyList<DirectoryEntry>()) }
            val p = parcels.await(); val d = directory.await()
            reduce {
                copy(
                    loading = false,
                    parcels = p.getOrDefault(parcels),          // keep the stale list visible if a refresh fails
                    directory = d.getOrDefault(emptyList()),
                    error = (p.exceptionOrNull() ?: d.exceptionOrNull())?.toErrorKey(),
                )
            }
        }
    }

    private fun log(i: ParcelsIntent.Log) = viewModelScope.launch {
        reduce { copy(submitting = true, error = null) }
        repo.logParcel(LogParcelRequest(i.apartmentId, i.carrier?.ifBlank { null }, null, i.description?.ifBlank { null })).fold(
            onSuccess = { created -> reduce { copy(submitting = false, parcels = listOf(created) + parcels) }; emit(ParcelsEffect.Logged) },
            onFailure = { e -> reduce { copy(submitting = false, error = e.toErrorKey()) } },
        )
    }

    private fun collect(i: ParcelsIntent.Collect) = viewModelScope.launch {
        reduce { copy(submitting = true, error = null) }
        repo.collect(i.parcelId, i.collectedByName.trim()).fold(
            onSuccess = { done -> reduce { copy(submitting = false, parcels = parcels.filterNot { it.id == done.id }) }; emit(ParcelsEffect.HandedOver) },
            onFailure = { e -> reduce { copy(submitting = false, error = e.toErrorKey()) } },
        )
    }

}
