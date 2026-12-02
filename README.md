# MOV ENGINEE (VMOX Library)

Independent Kotlin library for VMOX PLAY.

## Scope
MOV ENGINEE is the source-integration layer between VMOX PLAY and external catalog/content providers that explicitly authorize access. It runs on the user's device and requires no proprietary relay server.

The library does not provide a movie catalog by itself. Each provider adapter must use that provider's documented API, permitted public feeds, or another authorized integration method.

## Modules
- library: Kotlin/JVM module consumable by Android through Gradle.
- model: normalized movie/series and episode models.
- source: catalog provider contracts.
- playback: authorized playback-resolution contract.
- registry: provider registration and lookup.

## Build
Requires JDK 17 and Gradle 9.3.1 or compatible.

    gradle test
    gradle :library:build

## Boundaries
Adapters must respect provider terms, copyright, authentication, geographic availability, rate limits, and technical access controls. No DRM circumvention, paywall bypass, credential/session theft, or region-lock evasion.

## Status
Initial public API and module skeleton. No external providers are connected yet.
