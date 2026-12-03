# Provider adapter integration guide

This guide describes how to connect a catalog provider to MOV-ENGINEE through an interface that the provider documents or explicitly authorizes.

MOV-ENGINEE is an integration framework, not a catalog provider. It does not include provider domains, credentials, account sessions, catalog data, or playback URLs. A source must be implemented and registered by the host application.

## 1. Required provider information

Before implementation, obtain the provider's official integration documentation or written authorization and identify:

- HTTPS base URL and documented catalog endpoints.
- Supported query parameters, pagination rules, and response schemas.
- Whether details and episode metadata are available.
- Rate limits, attribution requirements, and caching rules.
- Whether playback resolution is explicitly supported for third-party clients.

Do not infer undocumented endpoints or imitate private app traffic. Do not bypass authentication, subscription checks, DRM, regional restrictions, or other access controls.

## 2. Catalog-only adapter

Implement `MediaSource` when the provider authorizes catalog search and details:

```kotlin
class ExampleCatalogSource(
    private val client: SafeProviderClient,
    private val parser: CatalogResponseParser,
    private val apiBaseUrl: String
) : MediaSource {
    override val id: String = "example-provider"
    override val displayName: String = "Example Provider"

    override suspend fun search(query: CatalogQuery): CatalogPage {
        val url = documentedSearchUrl(apiBaseUrl, query)
        val response = client.get(url)
        check(response.isSuccessful) {
            "Catalog search failed with HTTP ${response.statusCode}"
        }
        return parser.parseSearch(response.body, query)
    }

    override suspend fun getDetails(item: CatalogItem): MediaDetails? {
        require(item.sourceId == id)
        val url = documentedDetailsUrl(apiBaseUrl, item.id)
        val response = client.get(url)
        if (response.statusCode == 404) return null
        check(response.isSuccessful) {
            "Catalog details failed with HTTP ${response.statusCode}"
        }
        return parser.parseDetails(response.body, item)
    }
}
```

The `documentedSearchUrl` and `documentedDetailsUrl` functions above are provider-specific placeholders. Implement them only from the provider's published API contract. Keep parsing in a dedicated `CatalogResponseParser` and map provider records to validated `CatalogItem`, `MediaDetails`, `Season`, and `Episode` models.

Alternatively, use the reusable `HttpCatalogSource` class by supplying its parser and documented URL builders.

## 3. Register the source in the Android host

The host application supplies the allowed host list and transport:

```kotlin
val client = MovEngineeRuntime.httpClient(
    allowedHosts = setOf("api.example-provider.com")
)

val repository = MovEngineeRuntime.catalogRepository(
    sources = listOf(exampleCatalogSource)
)
```

The host must keep the allowed-host list narrow. Do not accept arbitrary hosts from search results or user input. Redirects are intentionally not followed automatically by the Android transport.

## 4. Playback is a separate capability

Catalog access does not imply playback access. Only implement `PlaybackResolver` when the provider explicitly authorizes playback resolution for this application.

```kotlin
class ExamplePlaybackResolver : PlaybackResolver {
    override val sourceId: String = "example-provider"

    override suspend fun resolve(
        item: CatalogItem,
        episodeId: String?
    ): PlaybackAsset? {
        // Resolve only through the provider's documented, authorized interface.
        // Return null when playback is unavailable.
        TODO("Implement from the provider's official contract")
    }
}
```

Register the resolver separately with `MovEngineeRuntime.catalogRepository(..., playbackResolvers)`. A valid catalog item without a registered resolver is not playable through the engine.

## 5. Validation checklist

- [ ] Provider documentation or authorization is recorded in the project.
- [ ] All requests use HTTPS and an explicitly allowed host.
- [ ] Search handles empty queries, pagination, and provider errors.
- [ ] Parsing rejects malformed records and maps stable provider IDs.
- [ ] Details handle missing records and optional metadata.
- [ ] Rate limits and attribution requirements are respected.
- [ ] Playback resolver is omitted unless playback access is authorized.
- [ ] Unit tests cover parser fixtures, pagination, errors, and malformed data.
- [ ] No credentials, cookies, private tokens, or personal data are committed.
- [ ] Host app tests and a clean Android build pass.

## Current integration status

The MOV-ENGINEE library, Android transport, repository bridge, and Android dependency are integrated and build-tested. No real provider adapter is included yet. The app's visible catalog remains demonstration data until an authorized provider contract and adapter are supplied.
