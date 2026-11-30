package bg.vhodhub.shared.api

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/** UUIDs travel as strings; the client never needs to interpret them. */
typealias Id = String

// ---------- enums (names identical to the server) ----------
@Serializable enum class Role { MANAGER, OWNER, TENANT, PORTER }
@Serializable enum class SplitRule { EQUAL_PER_UNIT, PER_RESIDENT, BY_OWNERSHIP_SHARE }
@Serializable enum class FeeCategory { OPERATIONAL, REPAIR_FUND, OTHER }
@Serializable enum class PaymentMethod { CASH, BANK_TRANSFER }
@Serializable enum class ParcelStatus { AWAITING_PICKUP, COLLECTED }
@Serializable enum class SnowCleaningAssignmentStatus { SCHEDULED, SKIPPED }
@Serializable enum class WeatherHazard { HIGH_WIND, HEAVY_SNOW, HEAVY_RAIN }

val Role.isApartmentScoped: Boolean get() = this == Role.OWNER || this == Role.TENANT

// ---------- auth / identity ----------
@Serializable data class RegisterRequest(val email: String, val password: String, val fullName: String, val phone: String? = null)
@Serializable data class LoginRequest(val email: String, val password: String)
@Serializable data class RefreshRequest(val refreshToken: String)
@Serializable data class TokenPair(val accessToken: String, val refreshToken: String, val expiresInSeconds: Long)

/** One selectable "active context" = one membership. */
@Serializable data class ContextDto(
    val membershipId: Id, val buildingId: Id, val buildingName: String, val entrance: String? = null,
    val role: Role, val apartmentId: Id? = null, val apartmentNumber: String? = null,
)
@Serializable data class RedeemRequest(val code: String)
@Serializable data class DeviceTokenRequest(val fcmToken: String, val platform: String)

// ---------- building / apartments ----------
@Serializable data class BuildingRequest(
    val name: String, val addressLine: String, val city: String, val postalCode: String? = null, val entrance: String? = null,
    val iban: String? = null, val bankName: String? = null, val feeDueDay: Int? = null,
)
@Serializable data class BuildingView(
    val id: Id, val name: String, val addressLine: String, val city: String, val postalCode: String? = null, val entrance: String? = null,
    val iban: String? = null, val bankName: String? = null, val currency: String? = null, val feeDueDay: Int? = null,   // porter: iban/bank/currency absent
)
@Serializable data class ApartmentRequest(val number: String, val floor: Int? = null, val residentCount: Int, val ownershipShare: Double? = null)
@Serializable data class ApartmentView(
    val id: Id, val number: String, val floor: Int? = null, val residentCount: Int,
    val ownershipShare: Double? = null,                     // absent for TENANT
    val tenantCanViewFees: Boolean,
)
@Serializable data class VisibilityRequest(val visible: Boolean)

// ---------- team ----------
@Serializable data class CreateInviteRequest(val role: Role, val apartmentId: Id? = null, val email: String? = null, val ttlDays: Int? = null)
@Serializable data class InviteCreated(val inviteId: Id, val code: String, val role: Role, val apartmentId: Id? = null, val expiresAt: Instant)
@Serializable data class OpenInvite(
    val id: Id, val role: Role, val apartmentId: Id? = null, val apartmentNumber: String? = null, val invitedEmail: String? = null, val expiresAt: Instant,
)
@Serializable data class Member(
    val membershipId: Id, val userId: Id, val fullName: String, val email: String, val role: Role,
    val apartmentId: Id? = null, val apartmentNumber: String? = null,
)

// ---------- finance (all money = minor units / euro cents) ----------
@Serializable data class TemplateRequest(
    val name: String, val category: FeeCategory, val splitRule: SplitRule, val totalAmountMinor: Long,
    val startPeriod: LocalDate, val endPeriod: LocalDate? = null,
)
@Serializable data class IdResponse(val id: Id)
@Serializable data class TemplateView(
    val id: Id, val name: String, val category: FeeCategory, val splitRule: SplitRule, val totalAmountMinor: Long,
    val startPeriod: LocalDate? = null, val endPeriod: LocalDate? = null, val active: Boolean,
)
/** period is "YYYY-MM" (server YearMonth). */
@Serializable data class MonthlyRequest(val period: String)
@Serializable data class OneOffRequest(val name: String, val category: FeeCategory, val splitRule: SplitRule, val totalAmountMinor: Long, val dueDate: LocalDate)
@Serializable data class RunSummary(val runId: Id, val name: String, val totalAmountMinor: Long, val unitsCharged: Int)
@Serializable data class GenerationResult(val period: String, val created: List<RunSummary>, val alreadyGenerated: List<String>)
@Serializable data class RunView(
    val id: Id, val name: String, val category: FeeCategory, val splitRule: SplitRule, val totalAmountMinor: Long,
    val dueDate: LocalDate, val period: LocalDate? = null,
)
@Serializable data class PaymentRequest(val apartmentId: Id, val amountMinor: Long, val method: PaymentMethod, val paidOn: LocalDate, val reference: String? = null)
@Serializable data class Allocation(val chargeId: Id, val amountMinor: Long)
@Serializable data class PaymentResult(val paymentId: Id, val amountMinor: Long, val allocatedMinor: Long, val creditMinor: Long, val allocations: List<Allocation>)
@Serializable data class PaymentView(val id: Id, val amountMinor: Long, val method: PaymentMethod, val status: String, val paidOn: LocalDate, val reference: String? = null)
@Serializable data class ChargeLine(
    val chargeId: Id, val category: FeeCategory, val description: String, val amountMinor: Long,
    val allocatedMinor: Long? = null, val outstandingMinor: Long? = null,       // null for TENANT
    val dueDate: LocalDate, val period: LocalDate? = null,
)
@Serializable data class Ledger(
    val apartmentId: Id, val chargedMinor: Long? = null, val paidMinor: Long? = null,
    val balanceMinor: Long? = null, val overdueMinor: Long? = null,             // null for TENANT; balance > 0 = owes, < 0 = credit
    val charges: List<ChargeLine>,
)
@Serializable data class BalanceRow(val apartmentId: Id, val number: String, val chargedMinor: Long, val paidMinor: Long, val balanceMinor: Long, val overdueMinor: Long)
@Serializable data class FundSummary(val repairCollectedMinor: Long, val repairSpentMinor: Long, val repairBalanceMinor: Long)

// ---------- front desk ----------
@Serializable data class LogParcelRequest(val apartmentId: Id, val carrier: String? = null, val trackingRef: String? = null, val description: String? = null)
@Serializable data class CollectRequest(val collectedByName: String)
@Serializable data class ParcelView(
    val id: Id, val apartmentId: Id, val carrier: String? = null, val trackingRef: String? = null, val description: String? = null,
    val status: ParcelStatus, val receivedAt: Instant, val collectedAt: Instant? = null, val collectedByName: String? = null,
)
@Serializable data class DirectoryEntry(val apartmentId: Id, val number: String, val floor: Int? = null, val residents: String = "")

// ---------- snow cleaning ----------
@Serializable data class CreateSnowCleaningSeasonRequest(val startDate: LocalDate, val endDate: LocalDate)
@Serializable data class SwapSnowCleaningAssignmentsRequest(val firstDate: LocalDate, val secondDate: LocalDate)
@Serializable data class SnowCleaningSettings(val enabled: Boolean)
@Serializable data class SnowCleaningSeason(val id: Id, val startDate: LocalDate, val endDate: LocalDate)
@Serializable data class SnowCleaningSeasonSchedule(
    val id: Id,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val assignments: List<SnowCleaningAssignment>,
)
@Serializable data class SnowCleaningAssignment(
    val id: Id,
    val date: LocalDate,
    val apartmentId: Id,
    val apartmentNumber: String,
    val scheduledApartmentId: Id,
    val scheduledApartmentNumber: String,
    val status: SnowCleaningAssignmentStatus,
)

// ---------- weather ----------
@Serializable data class WeatherLocation(val latitude: Double, val longitude: Double)
@Serializable data class WeatherForecast(
    val fetchedAt: Instant,
    val days: List<WeatherForecastDay>,
)
@Serializable data class WeatherForecastDay(
    val date: LocalDate,
    val weatherCode: Int,
    val minTemperatureC: Double,
    val maxTemperatureC: Double,
    val precipitationProbability: Int,
    val rainMm: Double,
    val snowfallCm: Double,
    val windGustKmh: Double,
    val severeHazards: List<WeatherHazard>,
)

// ---------- error body ----------
@Serializable data class ApiErrorBody(val error: String, val message: String? = null, val fields: Map<String, String>? = null)
