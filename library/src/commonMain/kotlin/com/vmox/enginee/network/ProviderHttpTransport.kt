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
        require(url.none { it.isWhitespace() || it == '\\' }) {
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
    private val policy: ProviderRequestPolicy,
    private val maxRedirects: Int = 5
) {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): ProviderHttpResponse {
        var currentUrl = ensureHttps(url)
        var redirectCount = 0
        val visitedUrls = mutableSetOf<String>()

        while (true) {
            policy.validate(currentUrl)
            if (!visitedUrls.add(currentUrl)) {
                throw IllegalStateException("Circular redirect detected for URL: $currentUrl")
            }

            val response = transport.get(currentUrl, headers)
            if (response.statusCode in 300..399) {
                val location = response.headers["Location"] ?: response.headers["location"]
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Server returned redirection status ${response.statusCode} without Location header for URL: $currentUrl")
                }
                val resolvedLocation = ensureHttps(resolveRedirectUrl(currentUrl, location))
                redirectCount++
                if (redirectCount > maxRedirects) {
                    throw IllegalStateException("Maximum redirect limit ($maxRedirects) exceeded while following redirects from $url")
                }
                currentUrl = resolvedLocation
                continue
            }
            return response
        }
    }

    private fun ensureHttps(url: String): String {
        return if (url.startsWith("http://", ignoreCase = true)) {
            url.replaceFirst("http://", "https://", ignoreCase = true)
        } else {
            url
        }
    }

    private fun resolveRedirectUrl(baseUrl: String, location: String): String {
        if (location.startsWith("https://", ignoreCase = true) || location.startsWith("http://", ignoreCase = true)) {
            return ensureHttps(location)
        }
        val scheme = "https"
        val authority = baseUrl.substringAfter("://").substringBefore('/')
        return if (location.startsWith("/")) {
            "$scheme://$authority$location"
        } else {
            val baseDir = baseUrl.substringAfter("://").substringBefore('?').substringBefore('#').substringBeforeLast('/', "")
            if (baseDir.isEmpty()) {
                "$scheme://$authority/$location"
            } else {
                "$scheme://$authority/$baseDir/$location"
            }
        }
    }
}
