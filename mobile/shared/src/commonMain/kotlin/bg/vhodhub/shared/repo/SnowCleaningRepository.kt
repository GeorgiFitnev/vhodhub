package bg.vhodhub.shared.repo

import bg.vhodhub.shared.api.*
import kotlinx.datetime.LocalDate

class SnowCleaningRepository(private val api: ApiExecutor) {
    suspend fun settings(): Result<SnowCleaningSettings> =
        api.get("$V1/snow-cleaning/settings")

    suspend fun setEnabled(enabled: Boolean): Result<SnowCleaningSettings> =
        api.put("$V1/snow-cleaning/settings", SnowCleaningSettings(enabled))

    suspend fun seasons(): Result<List<SnowCleaningSeason>> =
        api.get("$V1/snow-cleaning/seasons")

    suspend fun assignments(seasonId: Id): Result<List<SnowCleaningAssignment>> =
        api.get("$V1/snow-cleaning/seasons/$seasonId/assignments")

    suspend fun createSeason(startDate: LocalDate, endDate: LocalDate): Result<SnowCleaningSeasonSchedule> =
        api.post<CreateSnowCleaningSeasonRequest, SnowCleaningSeasonSchedule>(
            "$V1/snow-cleaning/seasons", CreateSnowCleaningSeasonRequest(startDate, endDate))

    suspend fun swap(seasonId: Id, firstDate: LocalDate, secondDate: LocalDate): Result<List<SnowCleaningAssignment>> =
        api.post<SwapSnowCleaningAssignmentsRequest, List<SnowCleaningAssignment>>(
            "$V1/snow-cleaning/seasons/$seasonId/swap", SwapSnowCleaningAssignmentsRequest(firstDate, secondDate))

    suspend fun skip(seasonId: Id, date: LocalDate): Result<List<SnowCleaningAssignment>> =
        api.post("$V1/snow-cleaning/seasons/$seasonId/assignments/$date/skip")

    suspend fun reinstate(seasonId: Id, date: LocalDate): Result<List<SnowCleaningAssignment>> =
        api.post("$V1/snow-cleaning/seasons/$seasonId/assignments/$date/reinstate")
}
