# MOV-ENGINEE

Independent Kotlin Multiplatform library consumed by VMOX PLAY through a Gradle dependency.

## Architecture

- **Separate repository:** the engine source remains in this repository.
- **Client-side integration:** provider requests are performed by the host app/device; no proprietary media relay server is part of this project.
- **Kotlin Multiplatform:** shared API in `commonMain`, Android and JVM targets.
- **Provider adapters:** each adapter must use documented APIs, permitted feeds, or another access method the provider authorizes.
- **Playback:** only integrations with an authorized playback interface may implement `PlaybackResolver`.

The library normalizes catalog items, search queries, movie/series details, seasons, episodes, source registration, and authorized playback references.

## Modules

- `:library` — published multiplatform library.
- `commonMain` — shared public API and source registry.
- `commonTest` — shared model validation tests.

## Build

Requires JDK 17 and Gradle 9.3.1 or compatible.

```bash
./gradlew :library:allTests
./gradlew :library:assemble
```

## JitPack

The repository is configured to publish its Kotlin Multiplatform metadata and Android variant through JitPack. After a version tag is built successfully, the consuming Android project can add the JitPack repository and depend on the published Android artifact. The exact coordinate must be confirmed from the successful JitPack build log before adding it to VMOX PLAY.

## Integration boundaries

Adapters must respect provider terms, copyright, authentication, geographic availability, rate limits, and technical access controls. This project does not implement DRM circumvention, paywall bypass, credential/session theft, or geographic restriction evasion.

## Current status

Core multiplatform API and publication configuration are in place. No external provider adapter has been connected or validated yet.
