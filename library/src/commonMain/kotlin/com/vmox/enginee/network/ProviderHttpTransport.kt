package com.vmox.enginee.network

/**
 * Platform-provided HTTP transport. The Android/JVM host supplies the implementation,
 * so MOV-ENGINEE does not bundle an app-specific networking stack.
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
        require(hosts.all { '/' !in it && ':' !in it && ' ' !in it }) {
            "Allowed hosts must contain hostnames only"
        }
    }

    fun validate(url: String) {
        require(url.startsWith("https://", ignoreCase = true)) {
            "Provider requests must use HTTPS"
        }
        val authority = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        val host = authority.substringAfterLast('@').substringBefore(':').lowercase()
        require(host.isNotBlank() && host in hosts) {
            "The URL host is not in the provider allowlist"
        }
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
