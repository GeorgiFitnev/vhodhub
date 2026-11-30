package bg.vhodhub.shared.feature.weather

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bg.vhodhub.shared.api.ContextDto
import bg.vhodhub.shared.api.Role
import bg.vhodhub.shared.api.WeatherForecast
import bg.vhodhub.shared.mvi.ErrorKey
import bg.vhodhub.shared.mvi.toErrorKey
import bg.vhodhub.shared.repo.WeatherRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class WeatherState(
    val loading: Boolean = false,
    val working: Boolean = false,
    val forecast: WeatherForecast? = null,
    val error: ErrorKey? = null,
)

class WeatherViewModel(
    val ctx: ContextDto,
    private val repository: WeatherRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(WeatherState())
    val state: StateFlow<WeatherState> = mutableState
    val canConfigureLocation: Boolean = ctx.role == Role.MANAGER

    init {
        load()
    }

    fun load() = viewModelScope.launch {
        mutableState.value = mutableState.value.copy(loading = true, error = null)
        repository.forecast().fold(
            onSuccess = { mutableState.value = WeatherState(forecast = it) },
            onFailure = { mutableState.value = WeatherState(error = it.toErrorKey()) },
        )
    }

    fun refresh() = viewModelScope.launch {
        mutableState.value = mutableState.value.copy(working = true, error = null)
        repository.refresh().fold(
            onSuccess = { mutableState.value = WeatherState(forecast = it) },
            onFailure = { mutableState.value = mutableState.value.copy(working = false, error = it.toErrorKey()) },
        )
    }

    fun configureLocation(latitude: String, longitude: String) = viewModelScope.launch {
        val lat = latitude.toDoubleOrNull()
        val lon = longitude.toDoubleOrNull()
        if (lat == null || lon == null) {
            mutableState.value = mutableState.value.copy(error = ErrorKey.Validation)
            return@launch
        }

        mutableState.value = mutableState.value.copy(working = true, error = null)
        repository.setLocation(lat, lon).fold(
            onSuccess = {
                repository.refresh().fold(
                    onSuccess = { mutableState.value = WeatherState(forecast = it) },
                    onFailure = { mutableState.value = mutableState.value.copy(working = false, error = it.toErrorKey()) },
                )
            },
            onFailure = { mutableState.value = mutableState.value.copy(working = false, error = it.toErrorKey()) },
        )
    }
}
