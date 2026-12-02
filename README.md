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

Requires JDK 17. Use the committed Gradle wrapper (`./gradlew`), currently configured for Gradle 9.9.2.

```bash
./gradlew :library:allTests
./gradlew :library:assemble
```

## Android host integration

See [Android host integration](docs/ANDROID_HOST_INTEGRATION.md) for a concrete host-provided HTTP transport, registry setup, and the dependency publication gate. VMOX PLAY is intentionally not modified until a versioned artifact and exact coordinate are verified.

## JitPack

The project contains Maven publication metadata. A version tag and successful JitPack build are still required before the consuming app can rely on a published coordinate. The exact dependency coordinate must be copied from the successful JitPack build result; it must not be guessed.

## Integration boundaries

Adapters must respect provider terms, copyright, authentication, geographic availability, rate limits, and technical access controls. This project does not implement DRM circumvention, paywall bypass, credential/session theft, or geographic restriction evasion.

## Current status

- [x] Shared catalog models and validation.
- [x] Source registry and public library facade.
- [x] Multiplatform HTTP transport contract.
- [x] HTTPS and exact-host request policy.
- [x] Reusable HTTP catalog adapter.
- [x] Common tests for model validation, request policy, and catalog adapter behavior.
- [ ] Concrete provider adapter using an authorized catalog interface.
- [x] Successful GitHub Actions build (common/JVM tests and multiplatform assemble passed on the current mainline before this documentation-only update).
- [ ] Successful JitPack publication and verified Gradle coordinate.
- [ ] VMOX PLAY dependency integration.
