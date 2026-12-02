package com.vmox.enginee.network

/**
 * Platform-provided HTTP transport. The Android/JVM host supplies the implementation,
 * so MOV-ENGINEE does not bundle an app-specific networking stack.
 *
 * Implementations must not follow redirects automatically. If redirects are needed,
 * each redirect destination must be revalidated against the same request policy.
 */
interface ProviderHttpTransport {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): ProviderHttpResponse
}

data class ProviderHttpResponse(
    val statusCode: Int,
    val headers: Map<String, String>,
    val body: String
) {
    val isSuccessful: Boolean
        get() = statusCode in 200..299
}

/**
 * Restricts provider requests to explicitly configured HTTPS hosts.
 * Host matching is exact; subdomains must be listed separately.
 */
class ProviderRequestPolicy(allowedHosts: Set<String>) {
    private val hosts = allowedHosts
        .map { it.trim().lowercase() }
        .filter { it.isNotEmpty() }
        .toSet()

    init {
        require(hosts.isNotEmpty()) { "At least one provider host must be allowed" }
        require(hosts.all { HOST_PATTERN.matches(it) }) {
            "Allowed hosts must be valid hostnames without ports or paths"
        }
    }

    fun validate(url: String) {
        require(url.startsWith("https://", ignoreCase = true)) {
            "Provider requests must use HTTPS"
        }
        require(url.none { it.isWhitespace() || it == '\\\\' }) {
            "Provider URL contains invalid whitespace or backslash"
        }

        val authority = url.substringAfter("://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
        require(authority.isNotBlank() && '@' !in authority) {
            "Provider URL must contain a hostname and no user information"
        }

        val host = authority.substringBefore(':').lowercase()
        val port = authority.substringAfter(':', missingDelimiterValue = "")
        require(host in hosts) {
            "The URL host is not in the provider allowlist"
        }
        require(':' !in authority || (port.toIntOrNull()?.let { it in 1..65535 } == true)) {
            "Provider URL contains an invalid port"
        }
    }

    private companion object {
        val HOST_PATTERN = Regex(
            "^(?=.{1,253}$)[a-z0-9](?:[a-z0-9.-]*[a-z0-9])?$"
        )
    }
}

/** Validates the destination before delegating the request to the platform transport. */
class SafeProviderClient(
    private val transport: ProviderHttpTransport,
    private val policy: ProviderRequestPolicy
) {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): ProviderHttpResponse {
        policy.validate(url)
        return transport.get(url, headers)
    }
}
