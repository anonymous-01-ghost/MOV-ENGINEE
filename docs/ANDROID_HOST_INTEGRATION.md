# Android host integration

MOV-ENGINEE is a separate library. The consuming Android app provides the HTTP transport and registers only catalog/playback adapters that use provider-authorized interfaces.

## 1. Dependency status

The Android POM and AAR are resolved successfully from JitPack for commit `74cd675eb96c71aff69cb8fedc04171126e1536a`. VMOX PLAY pins this published version as an external Gradle dependency. GitHub Actions run `47172874669` verified it in a clean app build: dependency resolution, unit tests, debug APK generation, and artifact upload all passed.

```kotlin
dependencies {
    implementation("com.github.anonymous-01-ghost.MOV-ENGINEE:library-android:74cd675eb96c71aff69cb8fedc04171126e1536a")
}
```

The JitPack repository must be present in `dependencyResolutionManagement.repositories` in `settings.gradle.kts`.

## 2. Host-provided HTTP transport

The host app can implement the transport with Android/JVM APIs. This minimal implementation uses `HttpURLConnection`, performs I/O on `Dispatchers.IO`, applies timeouts, and disables automatic redirects. It intentionally does not follow 3xx responses; a provider adapter must not treat a redirect as a playable URL.

```kotlin
package com.appsmarttechnology.vmoxplay.data

import com.vmox.enginee.network.ProviderHttpResponse
import com.vmox.enginee.network.ProviderHttpTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class AndroidProviderHttpTransport : ProviderHttpTransport {
    override suspend fun get(
        url: String,
        headers: Map<String, String>
    ): ProviderHttpResponse = withContext(Dispatchers.IO) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = false
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }

        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val responseHeaders = connection.headerFields
                .mapNotNull { (name, values) ->
                    name?.let { it to values.orEmpty().joinToString(", ") }
                }
                .toMap()

            ProviderHttpResponse(
                statusCode = status,
                headers = responseHeaders,
                body = body
            )
        } finally {
            connection.disconnect()
        }
    }
}
```

Use it behind `SafeProviderClient` with a narrow exact-host allowlist. Do not use a wildcard domain or accept a hostname supplied by a search result.

## 3. Registering a catalog adapter

The application creates the transport, request policy, provider-specific parser and URL builders, then registers the source:

```kotlin
val transport = AndroidProviderHttpTransport()
val client = SafeProviderClient(
    transport = transport,
    policy = ProviderRequestPolicy(setOf("api.example-authorized.com"))
)

val registry = SourceRegistry().apply {
    register(
        HttpCatalogSource(
            id = "authorized-provider",
            displayName = "Authorized Provider",
            client = client,
            parser = providerCatalogParser,
            searchUrl = providerSearchUrl,
            detailsUrl = providerDetailsUrl
        )
    )
}
val library = VMOXLibrary(registry)
```

`providerCatalogParser`, `providerSearchUrl`, and `providerDetailsUrl` are provider-specific application code and must follow the provider's documented/authorized API contract. They are intentionally not fabricated by the library.

## 4. Search and playback

- Call `library.search(CatalogQuery(text = "…"))` from a coroutine.
- Use `library.details(item)` for metadata.
- Register a `PlaybackResolver` only when the provider explicitly authorizes a playback interface.
- Pass a resolved HTTPS `PlaybackAsset.url` to Media3 in the host app. MOV-ENGINEE does not extract media from third-party pages or bypass access controls.

## 5. Integration gate

Before treating the integration as complete, all of the following must be true:

1. The exact published artifact is available from JitPack for commit `74cd675eb96c71aff69cb8fedc04171126e1536a` (resolved by the VMOX PLAY build).
2. A clean VMOX PLAY CI build resolves and compiles against it; run `47172874669` passed and uploaded the debug APK.
3. A device-level test of runtime catalog behavior remains separate from the successful compile/packaging check.
