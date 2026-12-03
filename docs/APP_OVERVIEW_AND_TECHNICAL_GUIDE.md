# Muses — Product and Technical Reference

**Repository snapshot reviewed:** 12 November 2026  
**Purpose:** A source-grounded guide for the person maintaining Muses and for AI tools researching or proposing future work.

> This document describes the code in this repository snapshot. It distinguishes implemented behavior from platform-specific, optional, beta, or externally dependent behavior. Service availability, credentials, APIs, and build outputs can change; check the code and current CI before relying on a claim for a release.

## 1. What Muses is

Muses is an open-source music discovery and playback application. It combines a YouTube Music-oriented catalog client with a configurable source system, local and offline music features, lyrics, artwork-driven presentation, and desktop integrations. It is a Windows and Linux desktop application, with a small optional Go service for synchronized listening parties.

The desktop application shares Kotlin data models, the networking and source layer, and the Compose UI through the `:shared` and `:sharedUi` modules. Playback runs on a JVM audio pipeline (FFmpeg through JavaCPP) and desktop integrations. Muses was also an Android app; that code now lives only on the `android-legacy` branch.

The repository's Gradle project is named **Muses**, while the product name shown to users is **Muses**.

Muses is an independent project. It is not affiliated with YouTube, Google, Spotify, Deezer, Telegram, or the other services it can connect to. It is distributed under GPL-3.0; see [`LICENSE`](../LICENSE) and [`NOTICE.md`](../NOTICE.md).

## 2. At a glance

| Area | Current implementation |
|---|---|
| Desktop | Compose Multiplatform/JVM app for Windows and Linux, built with Java 21. macOS is not a configured target. |
| Shared code | Kotlin Multiplatform modules (JVM target) for data/models and UI used by the desktop app. |
| Playback | Custom JVM audio engine using FFmpeg/JavaCPP. |
| Catalog and sources | YouTube Music/InnerTube-based catalog access plus configurable source adapters/modules. Results and streams depend on the source and its availability. |
| Visuals | Compose Material 3, artwork-derived palettes, animated artwork/canvas options, Haze-based blur, custom glass and backdrop effects. |
| Optional server | Go WebSocket service for Listen Together parties. Party state is held in memory; the server has no database. |
| Build system | Gradle 8.11.1 wrapper, Kotlin Gradle plugins 2.3.20. Modules: `:shared`, `:sharedUi`, `:desktopApp`. |

## 3. Platforms and user experience

### Windows and Linux desktop

The desktop app has its own window chrome, system media integration, audio output/device UI, settings, and local music support. Windows uses Windows media controls and the Windows window-frame bridge where available. Linux integrates with MPRIS over D-Bus. Both are JVM desktop builds; macOS is not configured in this repository.

Desktop navigation supports two persisted modes:

- **Modern:** compact Home / Explore / Library navigation at the top, expanding search, profile menu, an artwork-aware home feed, and a floating glass mini-player.
- **Legacy:** the classic sidebar navigation and its previous desktop chrome.

The desktop Modern appearance settings also include advanced floating-player controls: left/center/right alignment, maximum width, bottom spacing, corner radius, glass contrast, and rim highlight. The renderer provides smoked tint, blur, sheen/rim effects, and rounded shapes; it does not implement physical optical refraction or arbitrary drag-and-drop positioning of every icon.

The desktop Appearance page now includes an Advanced customisation editor for desktop-owned appearance values. It supports live typography scaling and bundled/system font-family selection, desktop background black level, contrast-checked fixed accent, artwork-palette strength, Home shelf spacing and lead artwork, the existing Modern/Legacy, Fluidity, blur-reduction, motion, player-background and dock settings, mini-player size/artwork/progress/material/shortcut options, built-in presets, saved user presets, and validated JSON import/export. Existing desktop keys remain the source for settings that already existed. The current desktop editor does not expose custom fonts/images, full-player/lyrics layout controls, per-control mini-player button ordering, arbitrary navigation rearrangement, or automatic safe-mode launch recovery; physical refraction is not supported by the renderer.

Both desktop modes use the same full-screen player. Its separate Player background setting selects the album-reactive backdrop or the acrylic/glass-style backdrop path. The app also has global Fluidity and Reduce dynamic blur controls. Reduce animation is a separate accessibility/performance preference.

### Listen Together service

The optional Go service allows a small group of devices to share a playback timeline and queue. The client can be pointed at the hosted service or at a user-operated deployment. It is not a streaming relay: each device resolves and plays audio locally using its own account, source, and quality settings.

## 4. What users can do

Feature availability varies by platform, account state, configured source, region, device capabilities, and service API behavior.

| Capability | Windows/Linux desktop | Notes |
|---|---|---|
| Home, Explore, search, library, history, queue and full player | Yes | Shared models and Compose UI; desktop shell. |
| Modern/Legacy shell and advanced floating-dock appearance | Yes | Desktop-only settings. |
| Catalog playback and configurable sources | Yes | Availability and format depend on provider/session/network. |
| Lyrics and artwork-driven presentation | Yes | Providers/canvases are conditional. |
| Local and downloaded music | Yes | Desktop has its own local-file/download path. |
| Spotify library import | Not the same library flow | Desktop has Spotify Canvas/artwork code; Muses does not ship Spotify's playback SDK. |
| Google/YouTube account sessions | Yes | Browser-session import is platform-specific. |
| Windows media controls or Linux MPRIS | Yes | Windows and Linux use different OS adapters. |
| Listen Together | Yes | Requires a reachable party server URL and network connection. |
| Last.fm / ListenBrainz scrobbling and Discord presence | Yes | Optional and account/configuration dependent. |

### Find and browse music

- Browse personalized Home shelves and Explore sections.
- Search catalog items, use filters and suggestions/typeahead, and revisit search history.
- Open song, artist, album, and playlist details where the selected provider supplies them.
- Browse a user's library, playlists, liked songs, listening history, downloads, and local music.
- Use account/channel switching where supported by the connected account.
- Import or browse supported Spotify library/playlist data through the integration. Spotify artwork/canvas integrations are also present. The repository does not include a Spotify playback SDK; do not assume protected Spotify audio is decoded by Muses. Playback is performed through Muses' configured playback sources.

### Play and manage tracks

- Play, pause, seek, skip forward/back, shuffle, and repeat.
- Build and edit queues, add tracks to play next, reorder items, and continue through autoplay/recommendation flows.
- Adjust playback speed; use silence skipping and sleep-timer controls where the platform's playback path supports them.
- Use gapless transitions and adjustable crossfade (0–12 seconds in the product documentation).
- Set separate audio-quality ceilings for Wi-Fi and mobile data connections.
- Use Muses audio processing/output options where supported by the device. Output capability depends on the DAC, route, and active processing.
- Select a better-quality match or original version when the configured sources provide one.
- See codec, bitrate, sample-rate, and other playback diagnostics through Stats for nerds where available.

### Audio sources and quality

- YouTube Music/YouTube catalog and stream resolution are central source paths.
- The source registry supports built-in and configurable providers. The repository contains source/module machinery, health checks, search and stream calls, quality matching, and add-on handling. A source may be unavailable, rate-limited, region-limited, or return different formats over time.
- Configured module sources can supply higher-quality formats such as FLAC or ALAC when the provider returns them. “Hi-res” is conditional on the source, actual stream format, device output path, and settings; it is not guaranteed for every track.
- JioSaavn-related source support and configurable module/add-on paths are present in the codebase.
- Desktop uses FFmpeg through JavaCPP and a custom audio engine. Some output capabilities are platform- and hardware-specific.

### Offline and local music

- Desktop can download tracks for offline playback. Download formats and tagging depend on the selected stream.
- Desktop has local-file/library watching and its own download/cache/persistence paths.
- Local library items and downloaded tracks are distinct from catalog streams; the local file remains on the user's device or configured storage.

### Lyrics and track presentation

- Fetch lyrics from multiple providers; the code includes timed/LRC and enhanced word/phrase timing paths.
- Align lyrics, adjust offsets, select providers, and translate lyrics where the chosen provider/translation service supports it.
- Display an active lyric line with focused styling and surrounding context; share lyric artwork/cards on supported platforms.
- Show animated artwork/canvas content from available providers. Canvas availability and rights are provider-dependent; a missing canvas falls back to ordinary artwork.
- Artwork colors feed the visual palette and background treatments. Rendering is implemented in the shared and desktop UI code.

### Personalization, integrations, and social playback

- Sign in to a Google/YouTube account through the app's account/session flows. On desktop, browser session import is available for supported Chromium-based browser stores; Windows cookie protection uses Windows facilities. These flows do not mean Muses is an official Google client.
- Scrobble listening to Last.fm and ListenBrainz when configured.
- Share Discord Rich Presence when enabled and connected.
- Connect to Listen Together to create/join a party, synchronize playback, and manage a shared queue.
- Desktop provides OS-level media controls (Windows media session; Linux MPRIS), tray/window controls, and keyboard transport shortcuts.
- View listening statistics/Replay-style summaries and export/share supported recap artwork where implemented.

## 5. Architecture

```mermaid
flowchart TD
    Desktop[Windows/Linux desktop application\nCompose Multiplatform + JVM audio engine]
    Shared[shared\nmodels, source and playback-domain logic]
    SharedUI[sharedUi\nCompose screens and full-screen player]
    Sources[Catalog and source adapters\nYouTube/InnerTube + modules/add-ons]
    Media[Playback pipeline\nresolve → decode → process → output]
    Backend[Optional Go Listen Together service\nREST + WebSocket]
    Desktop --> Shared
    Desktop --> SharedUI
    Shared --> Sources
    Sources --> Media
    Desktop <-->|party state, queue, clock| Backend
```

### Gradle modules

| Module | Responsibility |
|---|---|
| `:shared` | Kotlin models and shared domain/data logic. `commonMain` holds platform-light models and algorithms; `jvmSharedMain` contains networking/source and JVM-compatible code used by the desktop app. |
| `:sharedUi` | Compose Multiplatform UI used by the desktop app. A substantial part of the screens and full-screen player sits in `jvmSharedMain`; `jvmMain` provides desktop behavior/resources. |
| `:desktopApp` | Desktop shell, desktop audio engine, desktop account/source/session adapters, window and OS media integration, native packaging, and desktop-specific UI/settings. |
| `backend/` | Independent Go module for Listen Together. It is not a Gradle module and can be built/tested separately. |
| `native/`, `desktopApp/native/` and `app/src/main/cpp` | Audio analysis and native bridges used by the desktop build. `app/src/main/cpp` and the two ONNX models in `app/src/main/assets` are still read by `desktopApp/build.gradle.kts`; see HANDOFF P22. |

### Main playback path

1. A screen or system media control asks the platform playback owner to play a selected `Song`.
2. The source resolver chooses a playable source/format, using account/session state, source preferences, quality ceilings, and available matches.
3. The desktop engine opens a decoded audio track through the JVM engine and FFmpeg/JavaCPP.
4. Queue, playhead, playback state, and system media-session state are updated. Track history/statistics, scrobbling, artwork, and presence features observe playback state when enabled.
5. Cache/download systems may retain media or metadata according to the user's action and settings; Muses is not a media-hosting service.


### Source/module path

The source layer describes catalog search and stream resolution behind provider interfaces. Source settings can enable, prioritize, test, or health-check configured providers. The module system uses JavaScript runtimes appropriate to the host (GraalVM on desktop) to call user/configured modules. Stream matching associates a catalog song with a provider result; it can fail or select a fallback when metadata differs.

Useful starting points include `shared/src/commonMain/kotlin/com/music/muses/data/model/Models.kt`, `shared/src/jvmSharedMain/kotlin/com/music/muses/data/YtMusicRepository.kt`, `shared/src/jvmSharedMain/kotlin/com/music/muses/data/sources/`, and `desktopApp/src/main/kotlin/com/music/muses/desktop/DesktopModules.kt`.

## 6. Technology stack

Versions below are the pinned values found in the reviewed build files; transitive versions and platform resolution can differ.

| Layer | Technology |
|---|---|
| Main language | Kotlin; Kotlin Multiplatform for shared modules. Go for the party server. C/C++ for selected native/audio-analysis paths. |
| Shared/desktop UI | Compose Multiplatform 1.10.3 baseline; JVM UI dependency resolution is deliberately platform-specific (Windows and Linux differ). |
| Desktop runtime | Java 21 toolchain; Gradle wrapper 8.11.1. |
| Network and serialization | Ktor clients, Kotlin coroutines, kotlinx.serialization, OkHttp on shared paths; CIO on desktop paths. |
| Catalog extraction | InnerTubeX and NewPipe Extractor-related code. These are not official YouTube Music SDKs. |
| Artwork and glass | Coil 3 image loading, artwork palette code, Haze blur/materials, custom Compose canvas/mesh/backdrop rendering. |
| Desktop decoding/analysis | FFmpeg/JavaCPP 1.5.12 with FFmpeg 7.1.1 artifacts; ONNX Runtime for Automix models. |
| Desktop browser/session support | JavaFX 21 WebKit components, SQLite JDBC for Chromium cookie stores, JNA platform helpers for Windows DPAPI-related handling. |
| Desktop OS controls | D-Bus Java/MPRIS on Linux; Windows media session and native/window bridges on Windows. |
| Listen Together | Go 1.27 module and Gorilla WebSocket; HTTP REST plus WebSocket frames. In-memory party storage. |

## 7. Listen Together service details

The Go service keeps party membership, a shared playback anchor, and a queue in memory. Clients exchange a monotonically sequenced state and queue updates over WebSockets. Clock pings estimate client/server offset; play/seek controls are scheduled slightly ahead so devices can converge on a common start time. Periodic heartbeats re-state the authoritative timeline.

The documented defaults are five devices per party, 25 upcoming tracks, a five-second state heartbeat, a 350 ms play lead, and bounded request/frame/control rates. Party tokens authorize operations after a join, but the server does **not** validate the claimed Google identity with Google. The service is designed as a single in-memory instance; a restart loses active parties, and multiple instances do not share state without a storage/pub-sub change.

Key service files: `backend/main.go`, `backend/party/party.go`, `backend/hub/hub.go`, `backend/clock/clock.go`, `backend/protocol/protocol.go`, and `backend/config/config.go`. The complete route and protocol notes are in [`backend/README.md`](../backend/README.md).

## 8. Persistence, credentials, and privacy boundaries

- Most user settings, playback state, histories, queues, downloads, and caches are stored locally by the desktop implementation.
- Desktop settings use the OS/JVM preference store; supported browser-session import has platform-specific cookie handling, including Windows DPAPI support.
- Last.fm API key/secret and the optional Listen Together server default are supplied from ignored local properties or environment variables for builds.
- Listen Together transmits track identity/display metadata, playback timing, queue operations, member identity claims, and party-control events. It does not relay the audio stream or the source's stream URL.
- Do not commit browser cookies, account tokens, local.properties, keystores, passwords, or service secrets. Do not paste them into bug reports or AI prompts.
- Muses relies on online third-party services for many catalog, stream, artwork, lyrics, and integration features. Network requests and service availability are part of normal operation; the client does not host the catalog or media.

The main legal notice is in [`README.md`](../README.md). Users are responsible for following the terms and laws applicable to services and media they access.

## 9. Build, test, and release map

### Prerequisites

- **Desktop:** JDK 21. Native packaging requires platform tools in addition to Gradle. The Windows workflow installs WiX Toolset 3 and configures MSVC; Linux packaging uses Linux package tools and platform libraries.
- **Backend:** Go 1.27 as declared in `backend/go.mod`.

### Useful commands

```bash
# Shared JVM tests and desktop tests (also used by desktop CI)
./gradlew :shared:jvmTest :desktopApp:test

# Compile desktop and shared JVM UI sources
./gradlew :sharedUi:compileKotlinJvm :desktopApp:compileKotlin

# Run desktop app
./gradlew :desktopApp:run

# Build the Go service
cd backend
go test ./...
go build ./...
```

On Windows, use `gradlew.bat` and set `JAVA_HOME` to JDK 21 for desktop tasks. For Windows packages, see [`DESKTOP.md`](../DESKTOP.md).

### CI workflows

- `.github/workflows/check.yml` runs Linux desktop, Windows desktop, and Go checks/builds.
- `.github/workflows/windows-desktop-build.yml` is a manual Windows test/MSI workflow. It runs JVM/desktop tests, sets up JDK 21, WiX, and MSVC, packages the MSI, then checks included native media/session components.
- `.github/workflows/release.yml` handles desktop release packages.

Build success is target-specific: a JVM compile does not prove native binaries, installer behavior, or runtime audio-device behavior.

## 10. Where to start when changing a feature

| If the change is about… | Start with… |
|---|---|
| Shared models, song/provider identity, shelves, account/page data | `shared/src/commonMain/kotlin/com/music/muses/data/model/Models.kt` |
| YouTube Music catalog or stream resolution | `shared/src/jvmSharedMain/kotlin/com/music/muses/data/YtMusicRepository.kt`, `shared/src/jvmSharedMain/kotlin/com/music/muses/data/innertube/`, and `shared/src/jvmSharedMain/kotlin/com/music/muses/data/sources/` |
| Desktop audio engine and track transition | `desktopApp/src/main/kotlin/com/music/muses/desktop/DesktopAudioEngine.kt`, `DesktopPlayback.kt`, `DesktopAudioPipeline.kt`, and `DesktopPlayhead.kt` |
| Shared Home/Explore/Library/Search or full-screen player | `sharedUi/src/jvmSharedMain/kotlin/com/music/muses/ui/` |
| Desktop shell, Modern/Legacy, player dock, window, or desktop setting | `desktopApp/src/main/kotlin/com/music/muses/desktop/DesktopApp.kt`, `DesktopAdvancedAppearance.kt`, `DesktopInterfaceSettings.kt`, `DesktopMiniPlayerAppearance.kt`, and related `Desktop*` files |
| Background/glass/palette | `desktopApp/.../DesktopFluidity.kt`, `DesktopPlayerBackground.kt`, `DesktopArtworkPalette.kt`; shared UI palette/backdrop files under `sharedUi/` |
| Lyrics retrieval, alignment, or translation | `shared/src/jvmSharedMain/kotlin/com/music/muses/data/lyrics/`, `sharedUi/.../player/PlayerLyrics.kt`, and platform lyrics clients; see [`LYRICS_TRANSLATION.md`](LYRICS_TRANSLATION.md) |
| Audio provider/module/add-on | Shared models and `shared/.../data/sources/`; desktop `DesktopModules.kt`, `DesktopSourceConfig.kt`, `DesktopSourceRegistry.kt` |
| Listen Together UI/protocol/server | shared `data/listentogether/`, the desktop party client, and `backend/` |
| Packaging or release | `desktopApp/build.gradle.kts`, `DESKTOP.md`, `docs/DESKTOP_RELEASES.md`, and `.github/workflows/` |

## 11. Current limitations and interpretation notes

1. **Catalog and stream availability are not guaranteed.** YouTube Music/InnerTube and third-party provider behavior can change, and modules may stop working. Many network-backed features need a working connection.
2. **Quality is conditional.** A lossless label, source metadata, or output device alone does not prove an end-to-end lossless path. The chosen stream, decoder, processing, OS mixer/device route, and hardware all matter.
3. **Desktop only.** Android was removed from this repository (see the `android-legacy` branch). Features that existed only on Android are not present.
4. **Desktop is Windows/Linux only in this build.** macOS is not a configured target.
5. **Listen Together is not a streaming service.** It coordinates state and queues, trusts identity claims from clients, holds parties in memory, and needs a single instance unless its storage architecture is extended.
6. **Spotify integration is not Spotify audio decoding.** The repository has Spotify library/canvas-related flows but does not ship the Spotify playback SDK.
7. **Glass effects are renderer effects.** Haze blur, smoked tint, palette glow, sheen, rim, and rounded shapes are available; true optical refraction is not.
8. **Automix is marked Beta** in the product feature list and depends on native analysis/model availability and device performance.
9. **Desktop updates are manual.** `docs/DESKTOP_RELEASES.md` states that the desktop app does not show an update prompt.
10. **Visual/runtime claims require a target build.** Source inspection and JVM tests cannot prove a Windows MSI installs correctly, a Linux package starts with its native libraries, or a specific DAC provides bit-perfect output.

## 12. Guidance for AI tools using this document

Use this file as an orientation map, not as a replacement for source inspection. Before proposing or making a change:

1. Confirm the feature and target in the current source. Use the capability table above and do not claim Android behavior exists in this repository.
2. Trace a feature from UI to state/model to service/source/engine. Keep UI, source resolution, playback, and persistence responsibilities in their existing layers.
3. Treat external service behavior as conditional and verify current APIs/terms before changing integrations. Never invent stable guarantees for unofficial endpoints.
4. Keep secrets, cookies, signing keys, user media, and local properties out of commits, generated documentation, and logs.
5. Build/test the target that owns the changed code. Native packaging and target-specific runtime checks must be reported separately from Kotlin compilation.
6. Preserve the distinction between implemented features, Beta features, platform-only features, and research ideas. This guide intentionally does not present speculative future features as existing behavior.

### Short context block to give another AI

> Muses is a GPL-3.0 Kotlin music client for Windows/Linux desktop, with shared Kotlin models/UI, a desktop JVM playback engine, configurable catalog/source modules, lyrics/artwork integrations, offline/local features, and an optional in-memory Go Listen Together service. Read `docs/APP_OVERVIEW_AND_TECHNICAL_GUIDE.md` first, then inspect the specific source files it links. Treat provider availability and high-resolution output as conditional, do not assume platform parity, never claim Spotify SDK playback, and do not put credentials/cookies/keystores in code or logs.

## 13. Reference index

- Product summary and feature claims: [`README.md`](../README.md)
- Desktop run/install/build instructions: [`DESKTOP.md`](../DESKTOP.md)
- Desktop release checklist: [`DESKTOP_RELEASES.md`](DESKTOP_RELEASES.md)
- Lyrics translation notes: [`LYRICS_TRANSLATION.md`](LYRICS_TRANSLATION.md)
- Listen Together service/protocol/deployment: [`backend/README.md`](../backend/README.md)
- Shared model/network module: [`shared/build.gradle.kts`](../shared/build.gradle.kts)
- Shared UI module: [`sharedUi/build.gradle.kts`](../sharedUi/build.gradle.kts)
- Desktop dependencies and packaging: [`desktopApp/build.gradle.kts`](../desktopApp/build.gradle.kts)
- Linux/Windows/Go CI: [`.github/workflows/check.yml`](../.github/workflows/check.yml)
- Manual Windows desktop test/MSI workflow: [`.github/workflows/windows-desktop-build.yml`](../.github/workflows/windows-desktop-build.yml)
