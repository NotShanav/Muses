# Contributing to Muses

Thank you for contributing to Muses. Follow these guidelines to ensure an efficient development and review process.

## Proposing Contributions
- Substantial features, refactors, or UI redesigns should normally be discussed before implementation. Open an issue on GitHub to outline your proposal.
- Straightforward bug fixes, documentation improvements, or minor corrections can be submitted directly as a Pull Request.

## Branch and Pull Request Workflow
Always check the repository for the current active version or development branch before starting work.

New work should normally be based on the latest active version or development branch rather than `main`, unless maintainers explicitly instruct otherwise. For example, during the `v1.6.x` release cycle, contributions branch from `v1.6.1`. As new release cycles begin, the target branch will advance accordingly.

When contributing:
- Fork the repository and create a descriptive branch (e.g., `fix/streaming-buffer`, `docs/translation-guide`).
- Keep pull requests focused on a single change or bug fix. Avoid mixing unrelated refactors, cosmetic tweaks, or mass reformatting with functional changes.
- Keep your branch reasonably synchronized with the target base branch.
- Provide a clear PR description explaining what was changed and why.
- Include relevant testing and validation details with your PR.
- Address review feedback promptly and keep discussions focused on technical merits.

## Development Setup
Muses is a Windows and Linux desktop application. The project requires the following tools:
- **JDK**: Java Development Kit 21 (Eclipse Temurin 21 recommended) for the desktop build.
- **C/C++ toolchain & CMake**: CMake 3.22.1+ and a C++ compiler (for the native audio analysis and window components built by `desktopApp`).
- **Listen Together Backend (Optional)**: Go 1.22+ if developing or testing the party server (`backend/`).

## Build and Test Commands
Run Gradle commands from the repository root.

Compile the desktop code:
```bash
./gradlew :sharedUi:compileKotlinJvm :desktopApp:compileKotlin
```

Tests:
```bash
./gradlew :shared:jvmTest :desktopApp:test
```

Windows:
```powershell
.\gradlew.bat :shared:jvmTest :desktopApp:test
```

Run the desktop app:
```bash
./gradlew :desktopApp:run
```

Run a specific test:
```bash
./gradlew :desktopApp:test --tests "com.music.muses.desktop.DesktopAdaptiveTest"
```

## Code Quality
- Follow idiomatic Kotlin and Compose Multiplatform conventions.
- Maintain the project's existing architecture and separation of concerns (UI, domain logic, the audio engine, and data repositories).
- Write unit tests for new logic, fixes, and edge cases.
- Contributors should run relevant tests, must not introduce new failures, and should document known pre-existing failures when applicable.
- Keep diffs focused and minimal. Avoid unnecessary third-party dependencies.

## Audio Changes and Telemetry
For audio changes: application telemetry must not be presented as proof of physical hardware behavior unless that hardware behavior was actually verified.

Distinguish clearly between source metadata, decoder format, internal DSP format, audio output, OS mixer state, advertised device capability, and external physical endpoint behavior.

## Review Process
All pull requests require review and approval by repository maintainers before merging. Maintainers review changes for correctness, architecture fit, and maintainability.

## Dependencies and Licensing
Muses is licensed under the **GNU General Public License v3.0 (GPLv3)**.

All contributed code and dependencies must be strictly compatible with GPLv3. Avoid introducing external dependencies unless strictly necessary; any new dependency must be evaluated for necessity, binary size, and license compliance.

## Quick checks before you push
Run `bash scripts/precheck.sh` (changed `.kt` files only; add `--all` for every file). It checks balanced `{ }` and `( )`, duplicate top-level class names, and `+=` onto a Path list.
The `Desktop Fast` workflow (`.github/workflows/desktop-fast.yml`) runs on every push and compiles and tests the desktop code; its job summary lists the first compile errors.
