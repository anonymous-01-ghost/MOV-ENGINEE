# MOV-ENGINEE

Independent Kotlin Multiplatform library consumed by VMOX PLAY through a Gradle dependency.

## Architecture

- **Separate repository:** engine source remains in this repository.
- **Client-side integration:** requests originate from the consuming app/device; no proprietary media relay server is included.
- **Kotlin Multiplatform:** shared API in `commonMain`, Android and JVM targets.
- **Provider adapters:** integrations must use documented APIs, permitted feeds, or another access method the provider authorizes.
- **Network boundary:** the host app supplies a `ProviderHttpTransport`; `SafeProviderClient` enforces HTTPS, an exact hostname allowlist, and valid authority/port syntax before requests are sent. Transport implementations must disable automatic redirects or revalidate every redirect destination.
- **Catalog parsing:** `HttpCatalogSource` is reusable infrastructure; each provider supplies its own URL builders and parser.
- **Playback:** only integrations with an authorized playback interface may implement `PlaybackResolver`.

## Modules

- `:library` — multiplatform library.
- `commonMain` — shared models, registry, facade, transport contract, request policy, and catalog adapter.
- `commonTest` — model validation, malformed/unauthorized URL rejection, and HTTP catalog adapter behavior tests.

## Build

Requires JDK 17. Use the committed Gradle wrapper (currently configured for Gradle 9.9.2).

```bash
./gradlew :library:allTests
./gradlew :library:assemble
```

## Android host integration

See [Android host integration](docs/ANDROID_HOST_INTEGRATION.md) for the host-provided HTTP transport, registry setup, and the verified Android dependency coordinate.

See [Provider adapter integration guide](docs/PROVIDER_ADAPTER_GUIDE.md) for the implementation contract, validation checklist, and separation between catalog access and playback authorization.

## JitPack

The Android Maven POM and AAR were successfully resolved from JitPack for commit `8521ca3409a0e6c164858b04e820a4264fdd824c`. CI downloaded the AAR (41,442 bytes) and passed ZIP integrity validation. VMOX PLAY currently pins its Android dependency to that verified commit.

## Integration boundaries

Adapters must respect provider terms, copyright, authentication, geographic availability, rate limits, and technical access controls. This project does not implement DRM circumvention, paywall bypass, credential/session theft, or geographic restriction evasion.

## Current status

- [x] Shared catalog models and validation.
- [x] Source registry and public library facade.
- [x] Multiplatform HTTP transport contract.
- [x] HTTPS and exact-host request policy.
- [x] Reusable HTTP catalog adapter.
- [x] Common tests for model validation, request policy, and catalog adapter behavior.
- [x] JitPack Android POM and AAR resolved; AAR ZIP integrity verified for commit `8521ca3409a0e6c164858b04e820a4264fdd824c`.
- [x] VMOX PLAY declares the library dependency and contains the Android transport/repository bridge.
- [x] VMOX PLAY CI passed unit tests and generated/uploaded a debug APK for integration commit `b314d78160b1407457b16c8361c2261deb7496b9`; latest CI run `47091520430` also passed.
- [ ] Concrete provider adapter using an authorized catalog interface.
- [ ] Real catalog and playback integration; the app still displays demonstration catalog data.
