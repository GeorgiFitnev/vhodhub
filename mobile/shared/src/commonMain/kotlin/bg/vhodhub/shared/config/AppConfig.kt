package bg.vhodhub.shared.config

/** baseUrl must end with '/', e.g. "https://api.vhodhub.bg/" or "http://10.0.2.2:8080/" for the Android emulator. */
data class AppConfig(val baseUrl: String) {
    init { require(baseUrl.endsWith("/")) { "baseUrl must end with '/'" } }
}

/** Provided by each platform module. Values match the server's device_tokens.platform CHECK constraint. */
class PlatformInfo(val devicePlatform: String)
