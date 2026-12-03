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

The Android Maven POM and AAR are successfully resolved from JitPack for commit `74cd675eb96c71aff69cb8fedc04171126e1536a`. VMOX PLAY pins this exact commit as its external Gradle dependency. GitHub Actions run `47172874669` completed successfully: Gradle resolved the published artifact, unit tests passed, and the debug APK was generated and uploaded from VMOX PLAY commit `9c378c997495f71f5068942488040f0d887c567b`.

## Integration boundaries

Adapters must respect provider terms, copyright, authentication, geographic availability, rate limits, and technical access controls. This project does not implement DRM circumvention, paywall bypass, credential/session theft, or geographic restriction evasion.

## Current status

- [x] Shared catalog models and validation.
- [x] Source registry and public library facade.
- [x] Multiplatform HTTP transport contract.
- [x] HTTPS and exact-host request policy.
- [x] Reusable HTTP catalog adapter.
- [x] Common tests for model validation, request policy, and catalog adapter behavior.
- [x] JitPack Android artifact resolved and compiled from commit `74cd675eb96c71aff69cb8fedc04171126e1536a` by VMOX PLAY CI.
- [x] VMOX PLAY consumes the published artifact through an external Gradle dependency; the source repository is not checked out or included in the app build.
- [x] VMOX PLAY CI run `47172874669` passed unit tests, generated the debug APK, and uploaded it for app commit `9c378c997495f71f5068942488040f0d887c567b`.
- [ ] Concrete provider adapter using an authorized catalog interface.
- [ ] Real catalog and playback integration; the app still displays demonstration catalog data.
