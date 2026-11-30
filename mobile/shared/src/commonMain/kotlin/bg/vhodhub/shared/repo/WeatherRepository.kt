package bg.vhodhub.shared.repo

import bg.vhodhub.shared.api.*

class WeatherRepository(private val api: ApiExecutor) {
    suspend fun forecast(): Result<WeatherForecast> =
        api.get("$V1/weather/forecast")

    suspend fun setLocation(latitude: Double, longitude: Double): Result<WeatherLocation> =
        api.put("$V1/weather/location", WeatherLocation(latitude, longitude))

    suspend fun refresh(): Result<WeatherForecast> =
        api.post("$V1/weather/refresh")
}
