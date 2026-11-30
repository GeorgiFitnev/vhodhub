package bg.vhodhub.shared.mvi

import bg.vhodhub.shared.api.AppError

/** UI maps these to localized strings (bg/en). Shared code never contains user-facing text. */
enum class ErrorKey {
    Offline, SessionExpired, Forbidden, Validation, InvalidCredentials, EmailTaken, InviteNotFound, InviteUnusable,
    AlreadyMember, OwnershipExceeds100, ApartmentNumberTaken, AlreadyCollected, NoActiveTemplates, NoApartments,
    LastManager, WeatherLocationNotConfigured, WeatherForecastNotReady, SnowCleaningDisabled, Generic,
}

fun Throwable.toErrorKey(): ErrorKey = when (this) {
    is AppError.Network -> ErrorKey.Offline
    AppError.Unauthorized -> ErrorKey.SessionExpired
    AppError.Forbidden, AppError.ContextInvalid -> ErrorKey.Forbidden
    is AppError.Validation -> ErrorKey.Validation
    is AppError.Business -> when (code) {
        "INVALID_CREDENTIALS" -> ErrorKey.InvalidCredentials
        "EMAIL_TAKEN" -> ErrorKey.EmailTaken
        "INVITE_NOT_FOUND" -> ErrorKey.InviteNotFound
        "INVITE_UNUSABLE" -> ErrorKey.InviteUnusable
        "ALREADY_MEMBER" -> ErrorKey.AlreadyMember
        "OWNERSHIP_SHARE_EXCEEDS_100" -> ErrorKey.OwnershipExceeds100
        "APARTMENT_NUMBER_TAKEN" -> ErrorKey.ApartmentNumberTaken
        "ALREADY_COLLECTED" -> ErrorKey.AlreadyCollected
        "NO_ACTIVE_TEMPLATES" -> ErrorKey.NoActiveTemplates
        "NO_APARTMENTS" -> ErrorKey.NoApartments
        "LAST_MANAGER" -> ErrorKey.LastManager
        "WEATHER_LOCATION_NOT_CONFIGURED" -> ErrorKey.WeatherLocationNotConfigured
        "WEATHER_FORECAST_NOT_READY" -> ErrorKey.WeatherForecastNotReady
        "SNOW_CLEANING_DISABLED" -> ErrorKey.SnowCleaningDisabled
        else -> ErrorKey.Generic
    }
    else -> ErrorKey.Generic
}
