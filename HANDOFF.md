# HANDOFF

Old history: docs/handoff/archive-2026-11.md. Read only the last section of this file.
Rules for every prompt: `prompts/RULES.md`. Plans: `docs/plans/`.

## Current state
- Muses is a Kotlin Multiplatform music app (YouTube Music client): Android (`app/`), desktop (`desktopApp/`, Compose Desktop, Windows is the main target), shared code (`shared/`, `sharedUi/`), Go party server (`backend/`).
- Desktop works up to: player backgrounds, Home/Library/Explore, Pill Studio, liquid glass (pill, nav, bars), side panel (edge), voice commands, earbuds (experimental), Muses Web (experimental), art transition, local cover override.
- Renamed from BitChord to Muses; `DesktopLegacyMigration.kt` copies old data on first launch.
- Almost everything since Cycle 3 is **NOT compiled and tests NOT run**. GitHub Actions is the compiler.
- Unverified: all liquid glass visuals (needs screenshots), voice on a real machine, earbuds on real hardware, web UI in a browser.
- `DesktopApp.kt` is 9,000+ lines. Never open it whole; grep a hook marker and view at most 150 lines.

## Open issues (from the last 4 archive sections, Deferred)
- Liquid bars: call sites clip BEFORE `desktopBarGlass`, so the outer shadow and swell are cut at the bar bounds. Move the clip after the glass if screenshots show it.
- Nav group as a glass capsule: unclear it reads well over the chrome; tint spring and glass spring can disagree.
- Visual tuning of `DesktopLiquidMaterial` (in `DesktopLiquidMath.kt`) after screenshots.
- `glassSurface`, `glassOverlay`, `DesktopGlassShader` stay as the fallback (Glass, Classic, reduced blur, shader failure); delete only when the fallback is no longer needed.
- Possible unused imports in `DesktopPillStudio.kt`.
- Safety pass to confirm when CI is green: no `time` input in the liquid shader, ids removed on dispose, nothing drawn when suspended.
- Invite domain is `muses.invalid` (set `JamInvite.ORIGIN`, `JamInviteLink`, manifest); backend Go module path still has the original owner's name; Android applicationId is `com.music.muses`.
- `DesktopGlassLab.kt` must be deleted from the repo if still present (a zip cannot delete).

## Decisions log
- Liquid mode gate: `desktopLiquidEngineActive(pillMaterial, shader available, reduceDynamicBlur, host ready)`; when false the old frosted code runs unchanged.
- Liquid ids are unique and tested: `nav`, `navSelection`, `bar:nav`, `bar:mini`, `pill`, `pill-preview`.
- Old saved glass JSON still loads: `DesktopGlassParams` and `DesktopPillConfig.glass` stay in the config though nothing reads them for liquid.
- Cover change is per playlist (key `playlist:<id>`), local to the device, never per song.
- Voice: recognizer is Sherpa-ONNX with the four-file Parakeet export; commands are typed and deterministic, no LLM.
- Voice settings live in the Experimental group of the Advanced category; nothing runs while the switch is off.
- Earbuds: no new settings category; rows sit in the Experimental group. Protocol written from QuickBuds docs, no code copied (`docs/third_party/BUDS_CREDITS.md`).
- Web: every `/api` call needs the cookie and `X-Muses-Web: 1`, except `/api/stream/*`, `/api/art`, `/api/events`. `/api/voice` takes 16 kHz mono WAV only.
- Edge panel: `enterPanel()` docks hidden; the button path slides in once; pin is sticky across a hide.
- Touch: AUTO means tablet posture, not "digitizer present".
- Settings: every `DesktopSettingsSection` is in exactly one `DesktopSettingsCategory` (tested); Memory report is a collapsible block in DIAGNOSTICS.
- Strings: new text uses `DesktopStrings["key", "Default"]`, no catalogue edit.
- Kept on purpose: `LICENSE`, `NOTICE.md`, "(BitChord adaptation)" headers (GPL-3.0 requires them).
- Whole files come back as parcels, so new code goes in new files and `DesktopApp.kt` gets small hooks only.

## Hook map (grep the marker text; file = where it lives)
All files are under `desktopApp/src/main/kotlin/com/music/muses/desktop/`.
| Marker comment | File(s) |
|---|---|
| `// BUDS B3 hook` | DesktopApp.kt |
| `// BUDS B4 hook` | DesktopApp.kt, DesktopLiquidPill.kt, DesktopPillStudio.kt |
| `// EDGE 2 hook` | DesktopApp.kt, DesktopDisplayWatcher.kt, DesktopWindowVisibility.kt, Main.kt |
| `// EDGE 3 hook` | DesktopApp.kt, DesktopTrayMenu.kt, DesktopWindowChrome.kt |
| `// LIQUID L2 hook` | DesktopApp.kt |
| `// LIQUID L3 hook` | DesktopLiquidPill.kt |
| `// LIQUID L4 hook` | DesktopApp.kt |
| `// LIQUID L5 hook` | DesktopOverlays.kt, DesktopPillStudio.kt |
| `// REVEAL FIX hook` | DesktopEdgePanel.kt |
| `// STUDIO G2 hook` | DesktopApp.kt |
| `// STUDIO G3 hook` | DesktopApp.kt, DesktopFluidity.kt, DesktopGlassParams.kt, DesktopPillStudio.kt |
| `// STUDIO G4 hook` | DesktopPillStudio.kt |
| `// STUDIO G5 hook` | DesktopGlassSurface.kt, DesktopLiquidPill.kt, DesktopStudioHub.kt |
| `// STUDIO S1 hook` (settings shell, licences) | DesktopApp.kt |
| `// STUDIO S2 hook` (Customise hub) | DesktopApp.kt, DesktopOverlays.kt |
| `// UI U1 hook` | DesktopApp.kt, DesktopLiquidPill.kt |
| `// UI U2 hook` (Library playlists) | DesktopApp.kt |
| `// UI U3 hook` (window buttons) | DesktopApp.kt |
| `// UI U4 hook` | DesktopEdgeWatcher.kt, DesktopEdgeWindows.kt |
| `// UI U5 hook` | DesktopEdgePanel.kt |
| `// UI U6 hook` | DesktopApp.kt, DesktopArtTransitionWiring.kt, DesktopLiquidPill.kt |
| `// UI U7 hook` | DesktopArtTransition.kt |
| `// UI U8 hook` (Appearance, Memory report) | DesktopApp.kt |
| `// UI U9 hook` | DesktopApp.kt |
| `// VOICE V3 hook` | DesktopApp.kt, Main.kt |
| `// VOICE V4 hook` | DesktopApp.kt, DesktopVoiceController.kt, DesktopVoiceSettingsUi.kt |
| `// VOICE V5 hook` | DesktopApp.kt, DesktopVoiceCommands.kt, DesktopVoiceController.kt, DesktopVoiceDownloads.kt, DesktopVoiceModel.kt, DesktopVoiceRecorder.kt, DesktopVoiceSettingsUi.kt |
| `// WEB 1 hook` | DesktopApp.kt, DesktopTrayMenu.kt, Main.kt |
| `// WEB 2 hook` | DesktopWebRuntime.kt |

## Where things live (same folder as above unless noted)
- Settings: pages and rows in `DesktopApp.kt` (`enum class DesktopSettingsSection`, `DesktopSettingsFooter`, `DesktopLicensesPage`); category mapping in `DesktopSettingsCategories.kt`; sub-pages in `DesktopOverlays.kt` (`DesktopSettingsPage`); appearance in `DesktopAppearanceSettings.kt`, `DesktopAdvancedAppearance.kt`; strings in `DesktopStrings.kt` and `desktopApp/src/main/resources/strings`.
- Memory report: `DesktopMemoryReport.kt` (shown in the DIAGNOSTICS block of settings).
- Voice: `DesktopVoice*.kt` (Controller, Commands, Matcher, Recognizer, Recorder, Model, Downloads, SettingsUi, Overlay).
- Earbuds: `DesktopBuds*.kt` (Protocol, Session, Controller, Windows transport, SettingsUi, Chip).
- Web: `DesktopWeb*.kt` (Server, Router, Api, Auth, Runtime, Settings); browser UI in `desktopApp/src/main/resources/web` (`js/`, `js/pages/`).
- Edge (side) panel: `DesktopEdge*.kt` (Geometry, Watcher, Windows, Panel, Machine, Settings), tray in `DesktopTrayMenu.kt`.
- Liquid glass: `DesktopLiquid*.kt` (Math has `DesktopLiquidMaterial`, Shader, Registry, Surface, Motion, Pill, Chrome); frosted fallback in `DesktopGlass*.kt`.
- Pill and Studio: `DesktopPillStudio.kt`, `DesktopPillPresets.kt`, `DesktopStudioHub.kt`, `DesktopLiquidPill.kt`.
- Art transition: `DesktopArtTransition*.kt` (engine, physics, overlay, wiring).
- Player background and album colours: `DesktopPlayerBackground.kt`, `DesktopAlbumPalette.kt`, `DesktopFluidity.kt`, `MusesMotion.kt`.
- Licences and legal: `DesktopLicenses.kt`, `NOTICE.md`, `LICENSE`, `docs/third_party/BUDS_CREDITS.md`.
- Tests: `desktopApp/src/test/kotlin/com/music/muses/desktop/`.
- CI: `.github/workflows/` (`windows-desktop-build.yml` is the release build; `check.yml` is manual).

## P01 New short HANDOFF.md (NOT compiled)
### Did
Wrote this short `HANDOFF.md` (sections: Current state, Open issues, Decisions log, Hook map, Where things live). No source touched.
### Files
`HANDOFF.md` (replaced).
### Deleted
None.
### Decisions
- The `Muses-main.zip` I got still had the OLD 2,011-line `HANDOFF.md` at the root and no `docs/handoff/` or `docs/plans/`. I read the headings and the last 4 sections from it. I did NOT put a copy of the archive in the parcel: you said you already moved it, and this parcel would overwrite your root file. If `docs/handoff/archive-2026-11.md` does not exist in your repo, copy the old `HANDOFF.md` there BEFORE applying this parcel.
- Hook map lists marker prefixes (for example `// UI U8 hook`), because many hooks carry trailing text. Each prefix was found by grep in `desktopApp/src/main/kotlin`.
- Open issues and decisions are condensed from the last 4 sections plus one-line picks from older Decisions lists; the archive is the full source.
- Links: grep of `README.md`, `CONTRIBUTING.md`, `DESKTOP.md`, `ADDITIONAL.md`, `docs/*.md` found no link to the moved plans (`MUSES_*`). The only `HANDOFF.md` mentions (`docs/BUDS_SYNC.md`) still point at the root file, which still exists. No edits needed.
- `prompts/` is not in the zip; RULES and prompts are referenced as `prompts/RULES.md`.
### Deferred
Hook map has no line numbers on purpose.
### Exact next step
P02, then P03 (this HANDOFF.md in those parcels already includes the earlier sections).

## P02 Fast CI gate and precheck script (NOT compiled)
### Did
Added `desktop-fast.yml` (push and pull_request, ubuntu-22.04, JDK 21): compile step, test step, a job summary with the first 30 `e: ` lines of `compile.log`, and uploads of the logs and test reports (`if: always()`). Added `scripts/precheck.sh` and 3 lines in `CONTRIBUTING.md`.
### Files
New: `.github/workflows/desktop-fast.yml`, `scripts/precheck.sh`. Edited: `CONTRIBUTING.md`, `HANDOFF.md`.
### Deleted
None.
### Decisions
- Both steps use `shell: bash` and `set -o pipefail`, so a Gradle failure fails the step even with `tee`. If compile fails, the test step is skipped (the summary and uploads still run).
- `precheck.sh` ignores comments and string literals when counting brackets (raw strings and `${...}` templates included), otherwise real files give false alarms. Duplicate names are matched per package (a Kotlin top-level class clashes only inside one package, private or not). New untracked `.kt` files are checked too. `--all` checks every file; or pass file names.
- `+= path` is flagged only when it ends the line, to catch the Path-list mistake without flagging `+= pathSomething`.
- The Windows and release workflows are untouched.
### Verified
YAML parses (python yaml). `bash scripts/precheck.sh --all`: 214 files OK. A probe file with an unclosed brace, a duplicate `DesktopLiquidChrome`, `+= Paths.get(` and `+= path` was caught on all four, exit 1 (probe deleted). The workflow itself has NOT run; Gradle task names `:sharedUi:compileKotlinJvm` and `:desktopApp:compileKotlin` are from the prompt, and `sharedUi` does declare a `jvm` target.
### Deferred
Nothing. Cache or matrix tuning not needed.
### Exact next step
P03.

## P03 About area: Credits, licences, memory report (NOT compiled)
### Did
New settings category **About** (`ABOUT`, last in the rail) with sections CREDITS (version row, "Credits and licences" row) and DIAGNOSTICS (Memory report, rows unchanged). The Credits and licences page now lists credits first (Built on, Libraries, Models and runtimes), then the old licence groups. The licences footer under Advanced is gone.
### Files
New: `DesktopCredits.kt`, `DesktopCreditsUi.kt`, test `DesktopCreditsTest.kt`. Edited: `DesktopApp.kt` (26 lines: enum `CREDITS`, CREDITS block, footer removed, one call in `DesktopLicensesPage`; marked `// ABOUT P03 hook`), `DesktopSettingsCategories.kt` (ABOUT, icon `MusesIcons.Heart`, DIAGNOSTICS moved), `DesktopLicenses.kt` (one word), `HANDOFF.md`.
### Deleted
None.
### Decisions
- Licences are written only where a repo file states them (NOTICE.md, BUDS_CREDITS.md, README, `DesktopLicenses.kt`, your prompt for sherpa-onnx). Not stated anywhere here, so they show "See the project page": Coil, InnerTubeX, JNA, jsoup, ZXing, SQLite JDBC, ONNX Runtime, am-lyrics. Fill them in after checking each project (`DesktopCredits.SEE_PROJECT_PAGE`).
- BitChord's link is the GPL-3.0 page: no repo file gives its project address. Replace it when you know it.
- `DesktopLicenses.kt` had two "Muses" entries; the second ("a modified version of this program") was clearly BitChord renamed by accident. Changed to "BitChord".
- Prompt said `DesktopVoiceModel.LICENCE_URL`; the real name is `DesktopVoiceModelSpec.LICENCE_URL`.
- `DesktopSettingsFooter` is now unused (private, warning only); kept so nothing public is deleted. Search finds the About rows (every category is searched).
- Lyrics providers in the README are not listed (services, licences unknown).
### Verified
Brace/paren balance by `scripts/precheck.sh` (all main files and the new test OK). NOT compiled, tests NOT run. Unsure without a compiler: `settingsRowVisible` used inside the CREDITS block, `MusesIcons.Heart` is an `ImageVector`.
### Deferred
Android-only credits (Beat This!, etc.); the licences marked above.
### Exact next step
Push, read the Desktop Fast summary, send the `e: ` lines if any.

## P04 Voice becomes its own settings area (NOT compiled)
### Did
New category **Voice commands** (`VOICE`, right after Sound) with its own section and group. The voice switch is the only row while voice is off. When on: Privacy, a collapsed **Setup** row (model and recognizer program blocks; opens on a search), hotkey, single-key trigger, "ask before playing", microphone test.
### Files
Edited: `DesktopApp.kt` (about 25 lines, `// VOICE V4 hook` kept at both places), `DesktopSettingsCategories.kt` (VOICE, icon `MusesIcons.Lyrics`, no microphone icon exists), `DesktopVoiceSettingsUi.kt` (rows function only), `HANDOFF.md`.
### Deleted
None.
### Decisions
- `DesktopVoiceSettingsRows` has two new required parameters: `navigation` (the page's `SettingsNavigationRow`, private to DesktopApp.kt) and `searching` (query not blank). One call site.
- The Privacy row now also hides while voice is off (the prompt says every other row); the switch subtitle already says nothing runs until it is on.
- "(experimental)" removed from the switch title only; the comment at `// VOICE V3 hook` in DesktopApp.kt still says experimental (comment, left).
- Search inside the group: if the group name itself matches, the page shows the whole group and Setup stays collapsed.
### Deferred
Nothing.
### Exact next step
P05.

## P05 Experimental becomes its own settings area (NOT compiled)
### Did
New category **Experimental** (`EXPERIMENTAL`, between System and Advanced) with a grey intro line (hidden while searching) and four groups: Artwork transition, Earbuds, Muses Web, Side panel. Advanced now holds only "Advanced interface customization" and "Advanced options" (Show stats for nerds). Muses Web: port, "Allow other devices on my network" and the pairing code are in one collapsed **Network** row (opens on a search); status and background mode stay outside it.
### Files
Edited: `DesktopApp.kt`, `DesktopSettingsCategories.kt` (icon `MusesIcons.Performance`), `DesktopWebSettingsUi.kt` (new params `navigation`, `searching`), `HANDOFF.md`.
### Deleted
None.
### Decisions
- Earbuds and Side panel files already hide every row but the switch while off (`if (!enabled) return`), so they are unchanged. The artwork transition has no sub-rows (its mode lives in Pill Studio), so nothing to hide.
- Hooks kept: `BUDS B3`, `WEB 1`, `EDGE 3`, `VOICE V4` (comment now says the group moved). Toggle titles keep "(experimental)" for these four; only Voice lost it (P04).
- `DesktopApp.kt` changed by more than 30 lines because a whole group moved; no logic changed.
### Deferred
Nothing. HANDOFF.md is now over 150 lines; trim old P-sections once built.
### Exact next step
Push, read the Desktop Fast summary, send any `e: ` lines.

## P06 Collapsible groups, applied to Appearance (NOT compiled, tests NOT run)
### Did
New `CollapsibleSettingsGroup(title, startOpen = false, content)`: same look and same search behaviour as `SettingsGroup` (name hit shows the whole group, else only matching rows, heading hides when nothing matches, reports to the category match list), plus a chevron. Open/closed rule is the pure `settingsGroupExpanded(open, query)` = `open || query.isNotBlank()`, so a search forces every group open. Applied to the nine Appearance groups: Interface (`startOpen = true`), Background, Player, Floating pill, Advanced appearance, Player background, Home, Studio and customisation, Window and performance (all closed). No row inside a group was touched.
### Files
New: `DesktopSettingsWidgets.kt`, test `DesktopSettingsWidgetsTest.kt` (3 tests). Edited: `DesktopApp.kt` (11 lines: 9 group calls, 2 visibility changes).
### Deleted
None.
### Decisions
- `LocalSettingsQuery` and `LocalSettingsMatches` went from `private` to `internal` (a private top-level val is invisible to the new file). Nothing else in `DesktopApp.kt` was widened.
- The UI U8 gate (`advancedAppearanceOpen`, the "Advanced appearance" row) is kept untouched (RULES 6). It is now partly redundant: Player background, Home, Studio, Window are hidden behind it AND collapsed. Suggest dropping the gate in a later prompt.
- Floating pill and Advanced appearance each hold one navigation row, so they now cost a tap to reveal that row. Done as the prompt lists them.
- A collapsed group leaves a 6 dp gap below it (open: 20 dp as before) so nine closed headings sit as a tidy list.
### Deferred
Looks and chevron animation unchecked on screen. The "Advanced customisation" sub-groups inside `DesktopAdvancedCustomizationSettings` still use `SettingsGroup` (not in Appearance's block).
### Exact next step
Owner: apply `Muses-P06.zip`, push, run CI, send the compile log. Then P07 (its parcel already contains this P06's `DesktopApp.kt` changes).

## P07 Declutter the remaining settings (NOT compiled, tests NOT run)
### Did
Rows can now carry an optional `detail` behind a small info icon (state remembered, no change when null): `SettingsRow(icon, title, subtitle, detail = null, onClick)` and a new `SettingsToggle(title, subtitle, detail, checked, onCheckedChange)`. A search matches title, subtitle and detail; a hit inside a closed detail opens it (`settingsDetailShown`). Walked PLAYBACK, SOUND_EFFECTS, DESKTOP_PLAYBACK, AUDIO_OUTPUT, STORAGE, MISCELLANEOUS: exactly one subtitle was over 80 characters; it is fixed (table below).
### Changed subtitles
| Where | Old | New |
|---|---|---|
| Storage > Song cache limit (only when limit > 2 GB) | Keeps up to {size} of downloaded audio on disk. This can take a noticeable share of your free space. (about 110 chars) | subtitle: Keeps up to {size} of audio on disk. May use a lot of free space (about 64); detail: Downloaded audio stays on disk for instant seeking and replays. A large limit can take a noticeable share of your free space. |
### Files
Edited: `DesktopApp.kt` (carries P06 too), `DesktopSettingsWidgets.kt` (adds `settingsDetailShown`, `settingsMatchText`, `SettingsDetailButton`, `SettingsDetailText`), `DesktopSettingsWidgetsTest.kt` (+2 tests, 5 total), `HANDOFF.md`. Deleted: none.
### Decisions
- `SettingsToggle` got a second 5-argument form instead of a default parameter: three callers pass `onCheckedChange` as a trailing lambda and many pass it positionally, so a new trailing or middle parameter would not compile. The 4-argument form delegates with `detail = null`. `SettingsRow` takes `detail` before `onClick` (all callers use a trailing lambda).
- Lengths were measured on the English text actually shown: catalogue values from `strings/en.xml` + `desktop-en.xml` for keyed strings, literals as written, concatenations joined. Longest others: Atmos unavailable 72, Autoplay won't suggest 70. Other languages and the dynamic Output device name were not measured.
- No group in the six sections has more than five rows (largest: Desktop playback, 5), so no `CollapsibleSettingsGroup` was applied there.
- RULES 3: this prompt changed about 100 lines of `DesktopApp.kt`, not under 30, mostly re-indenting the two row bodies inside a `Column`; step 1 needs it.
### Deferred
On-screen check of the info icon and detail spacing; whether nothing else is "too much text" (the row subtitles were already short).
### Exact next step
Owner: apply `Muses-P06.zip` then `Muses-P07.zip` (P07's `DesktopApp.kt` replaces P06's), push, run CI, send the compile log.

## P08 Voice: bundle the recognizer so nothing is downloaded (NOT compiled, tests NOT run)
### Did
The recognizer now ships in the installer. `build.gradle.kts` sets `appResourcesRootDir` to `desktopApp/runtime` (every other `nativeDistributions` setting kept). New `DesktopVoiceBundledRuntime.kt`: pure `bundledRecognizer(resourcesDir: Path?, windows: Boolean)` (looks for `sherpa/sherpa-onnx-offline(.exe)` under the property `compose.application.resources.dir`), plus `VoiceProgramFailure` (failure text). Locate order in `DesktopVoiceSidecar.findExisting` is now: bundled, owner-picked path, downloaded copy, then app folder and PATH (the old extras, kept after the three asked for); the download only runs when the owner presses it and nothing is found. All five callers use `findExisting`, so none changed.
Download failure: the downloader now records every address it tried with its status (no silent retry), and the Settings row shows them, the `RELEASES_PAGE` link, an "Open releases page" button and a "Choose the program yourself..." button. The Download button is hidden while a program is found.
### Files
New: `DesktopVoiceBundledRuntime.kt`, `DesktopVoiceBundledRuntimeTest.kt` (11 tests), `desktopApp/runtime/windows-x64/sherpa/sherpa-onnx-offline.exe` (the owner's upload, 19 MB, unmodified), `.../sherpa/NOTICE.txt`. Edited: `build.gradle.kts`, `DesktopVoiceDownloads.kt`, `DesktopVoiceSettings.kt` (`Failed(code, detail = null)`, `detailOf`), `DesktopVoiceSettingsUi.kt` (program row only), `HANDOFF.md`. `DesktopApp.kt` not touched.
### Deleted
None.
### Decisions
- OWNER STEP done from the upload: the exe imports only Windows system DLLs, so it is a self-contained build and ships alone. If your working folder also has DLLs, copy them next to it.
- `bundled` is the LAST parameter of `findExisting` (default = the property lookup), so the existing positional test calls still compile. The old order tested appDirs before dataDir; each old test case has one source only, so it still holds.
- The upload does not say which sherpa-onnx version it is; `NOTICE.txt` says so rather than guess. Licence text (Apache-2.0) is not included because nothing may be downloaded here.
- P03 (`DesktopCredits`) is not in this repo: add sherpa-onnx (Apache-2.0, https://github.com/k2-fsa/sherpa-onnx) there when P03 lands.
### Deferred
Model download untouched (works). Not run: the packaged installer, so please check that `Muses/app/resources/sherpa/` exists after install; for `gradlew run` the property is set by the plugin.
### Exact next step
Owner: apply `Muses-P08.zip` (the exe goes to `desktopApp/runtime/windows-x64/sherpa/`), build the Windows installer, open Settings > Voice on a clean install: "Recognizer program" should read Ready with no download. Send the compile log.

## P09 Voice: tap once, then speak (NOT compiled)
### Did
Traced the tap path (static, not run on a device). Cause, in order of impact: (1) the recorder ran the silence check BEFORE the length check, so any clip cut early (about 100 ms, flushed and still quiet) was reported as `MIC_SILENT`, which showed the "allow your microphone in Windows Privacy" text at once; (2) the only guard against OS auto-repeat was a 1.2 s timer in `DesktopVoiceKeyTrigger`; a repeat arriving later (long repeat delay, Filter Keys) was a "second tap" and ended the recording after the first 100 ms chunk; the controller itself had no key state; (3) the Windows hint was shared by `NO_MICROPHONE`, `MIC_SILENT` and `TOO_SHORT`. Suspects (b) and (c) are not the cause: the window starts after the tone (listenStartNanos is set after `tick()`), and key-up already returns early in tap mode.
Fix: controller tracks key state (`keyDown`, `lastKeyNanos`); a key-down with no key-up since the last event is a repeat and is ignored; a lost key-up is forgiven after 2.5 s. Second tap ends early only 400 ms or more after "Listening". Recorder: raw clip under 300 ms is `TOO_SHORT`, then peak check `MIC_SILENT`. Messages: only `NO_MICROPHONE` has the privacy hint. Injectable `clockNanos` on the controller.
### Files
- `desktopApp/src/main/kotlin/com/music/muses/desktop/DesktopVoiceController.kt`
- `desktopApp/src/main/kotlin/com/music/muses/desktop/DesktopVoiceRecorder.kt`
- `desktopApp/src/main/kotlin/com/music/muses/desktop/DesktopVoiceKeyTrigger.kt` (forwards every key-down; repeat handling moved to the controller)
- `desktopApp/src/test/kotlin/com/music/muses/desktop/DesktopVoiceTapTest.kt` (new)
- `desktopApp/src/test/kotlin/com/music/muses/desktop/DesktopVoiceControllerTest.kt` (one assertion: `MIC_SILENT` no longer has the hint)
### Deleted
None.
### Decisions
Cause is from reading code; confirm on a device. Hold-to-talk and single-key hold behave as before (repeats were already ignored; they now stop at the controller). Added the 400 ms second-tap guard and `TOO_SHORT` text "Too short. Start speaking right after the beep" (hold mode no longer says "Hold the keys"; `NO_AUDIO` keeps the old text).
### Deferred
Nothing.
### Exact next step
Push, run CI, then try tap mode with the 4 s window: tap, wait for the beep, speak.

## P10 Window: allow real snap and resize sizes (NOT compiled)
### Did
New `DesktopWindowLimits` holds every limit: min 420 x 320 dp (was 900 x 600); narrow values 360 x 480 dp stay and now apply only when the work area is narrower than 420 dp. `DesktopDisplayGeometry.minimumSize` reads them; its old constant names (`MIN_WIDTH_DP` ...) remain as aliases to the same numbers. Edge panel: `applyRect` no longer builds its own 480 dp height from `NARROW_MIN_HEIGHT_DP`; it uses `DesktopWindowLimits.floorSize(scale)` (its `minimumSize` calls already went through `minimumSize`). Added `fitsSnap(work, scale, columns, rows)` and tests for half (2x1), third (3x1), quarter (2x2) on 1366x728 at 100% and 125%, 1920x1040 at 125% and 150%, 2560x1400 at 150%. Half always fits on all five.
Restore check: saved sizes only come back through `DesktopEdgePanelMachine` (`minimumSize` then `clampToWorkArea`, unchanged); a test confirms an oversized saved window ends inside the work area and a tiny one is raised to the new floor.
Resize audit: `DesktopWindowChrome.kt` has caption and drag only, no resize zones. Resize is native, in `desktopApp/native/window/window_jni.cpp` (`WM_NCHITTEST`): all four edges and four corners are handled, zone = `SM_CXFRAME + SM_CXPADDEDBORDER` at the window DPI (about 8 px at 100%, scales up), so at least 6 px. A side is client, not a border, only when that edge lies on the work area (snapped, maximized, dragged to the edge). `WM_GETMINMAXINFO` already clamps the minimum to the work area. No change made.
### Files
- `desktopApp/src/main/kotlin/com/music/muses/desktop/DesktopWindowLimits.kt` (new)
- `desktopApp/src/main/kotlin/com/music/muses/desktop/DesktopDisplayGeometry.kt`
- `desktopApp/src/main/kotlin/com/music/muses/desktop/DesktopEdgePanel.kt`
- `desktopApp/src/test/kotlin/com/music/muses/desktop/DesktopWindowLimitsTest.kt` (new)
- `desktopApp/src/test/kotlin/com/music/muses/desktop/DesktopDisplayGeometryTest.kt` (portrait, landscape and 200% expectations updated; intent kept)
### Deleted
None.
### Decisions
Thirds and quarters do NOT fit on 1366x728 at 125% (about 364 dp wide third, 291 dp high quarter, under the 420 x 320 floor). Tests assert that on purpose; lowering the floor further was out of scope. Panel window minimum height drops from 480 dp to 320 dp (it is not user-resizable).
### Deferred
Nothing.
### Warning
Below about 900 dp wide the layout is squeezed until P11 and P12 land (compact breakpoint is still 980 dp, narrow 520 dp).
### Exact next step
Apply P11 (window classes, top bar, sidebar), push, run CI.

## P11 Compact layout part 1: window classes, top bar, sidebar (NOT compiled)
### Did
New `DesktopWindowClass.kt`: `DesktopSizeClass { WIDE, MEDIUM, COMPACT, MINI }` (1100 / 700 / 500 dp, boundary belongs to the wider class, NaN is Mini), pure `sizeClassFor(widthDp)`, `LocalDesktopSizeClass`, and pure helpers in `DesktopSizeClassMath` (page padding factor, icon-only tabs, `sidebarPlacement`). New `DesktopCompactShell.kt`: sidebar mode local, drawer state, `DesktopSidebarSlot`, `DesktopSidebarDrawerHost` (scrim, closes on navigation), `DesktopSidebarRail` (64 dp, icons only). Hooks in `DesktopApp.kt`, all marked `// COMPACT P11 hook`: `DesktopFrame` measures the shell width (the existing 360 T2 `BoxWithConstraints`) and provides the local; Modern top bar: tabs icon-only and Back / Forward / Customise fold into the profile menu below 700 dp (profile menu always reachable); legacy sidebar: Wide full, Medium rail, Compact and Mini hidden behind a menu button in the legacy top bar that opens a drawer; `pagePadding` horizontal factor 1 / 0.75 / 0.5 / 0.5.
### Files
- `desktopApp/src/main/kotlin/com/music/muses/desktop/DesktopApp.kt` (whole file, hooks only)
- `desktopApp/src/main/kotlin/com/music/muses/desktop/DesktopWindowClass.kt` (new)
- `desktopApp/src/main/kotlin/com/music/muses/desktop/DesktopCompactShell.kt` (new)
- `desktopApp/src/test/kotlin/com/music/muses/desktop/DesktopWindowClassTest.kt` (new)
### Deleted
None.
### Decisions
NAME CLASH: `DesktopWindowClass { COMPACT, MEDIUM, EXPANDED }` and `LocalDesktopWindowClass` already exist (DesktopAdaptive.kt, 360 T2, 600 / 980 dp). Left untouched; the new four-way class is `DesktopSizeClass` / `LocalDesktopSizeClass` / `sizeClassFor`. P12 must read `LocalDesktopSizeClass`.
Search in the Medium top bar was already an icon that expands, so only the tabs and folding changed. Caption buttons: in rail and drawer the sidebar head has none (the legacy top bar draws them), so there are never two sets. Hook size is about 65 lines, over the 30-line guideline, because the prompt asked for five separate hooks.
The 360 T2 `compact` flag (under 980 dp: top bar transport, dock, page bottom padding) is unchanged. Wide (1100 and up) takes the same code path as before (factor 1, FULL sidebar, same caption rule).
### Deferred
Rail has no playlists. Search page in rail and drawer-closed states relies on the page's own field (not checked on screen). Sidebar playlist list and shelves not touched (P12).
### Exact next step
Apply P09, P10, P11 parcels (P11's `DesktopApp.kt` must be merged with any other parcel that edits it; find the hooks with grep "COMPACT P11 hook"), push, run CI, send the raw compile log. Then P12.

## P12 Compact layout part 2: mini-player, shelves, player, mini mode (NOT compiled)
### Did
Steps 1-5. Pill: Medium hides shuffle/repeat/buds (they are in More), Compact shows art, title, play, next only and no progress line; width already followed the window. Shelf cards 88% (Medium) / 76% (Compact) of 158 dp, floor 96 dp. Collection song rows: album column only in Wide, duration column dropped and action cluster at natural width in Compact. Mini mode (< 500 dp): the player opens by itself and a back-to-library button sits top start. Wide unchanged (every rule returns the old value for EXPANDED).
### Files
New: `DesktopCompactLayout.kt` (rules + 2 small composables), `DesktopCompactLayoutTest.kt`. Edited: `DesktopApp.kt` (about 14 lines, all marked `// P12 hook`: pill gating/`pillTrim`/`pillProgress`, shelf card width, collection row x3, mini-mode auto-open and back button).
### Deleted
None.
### Decisions
- `DesktopWindowClass.kt` (P11) was NOT in the zip. I used the existing `DesktopWindowClass` in `DesktopAdaptive.kt` (COMPACT < 600, MEDIUM < 980, EXPANDED) and a 500 dp mini-mode constant in `DesktopCompactMath`. If P11 adds its own file with another class name, change only `DesktopCompactLayout.kt`.
- Step 3: `NowPlayingScreen` already receives `windowWidth`/`windowHeight`, so no compact flag was added and `NowPlayingScreen.kt` is untouched.
- The sheet already covers the top bar, so mini mode needs no top-bar change; back closes the player and shows the library with its normal top bar, the pill reopens it.
- `DesktopSongRow` has no album column; the one that does is `DesktopCollectionSongRow`. Settings already switch to one column (chips) under 760 dp, so no edit.
### Deferred
Back button may overlap the player's own top-left control; `More` is hidden in Compact (Lyrics/Queue are reached from the player).
### Exact next step
Owner: push, read the compile log, check a 420 dp and a 560 dp window by eye.

## P13 Data export core (schema + exporter) (NOT compiled, tests NOT run)
### Did
Steps 1-5. `docs/EXPORT_FORMAT.md` (`muses.export` v1), model, streaming exporter (plain or gzip, one record at a time), live source, tests (round trip, gzip, 24 hours, cookie-like title).
### Files
New: `docs/EXPORT_FORMAT.md`, `DesktopExportModel.kt`, `DesktopExporter.kt`, `DesktopExporterTest.kt`. Edited: `DesktopListeningStats.kt` (one read-only `snapshotMonths()`).
### Deleted
None.
### Decisions
- `artists` is the credit as one string (that is all the store keeps); `durationMs` is parsed from `durationText`.
- `account` history is written empty (nothing is kept locally); `events` is reserved for P16.
- Undated plays use month `0000-00` so they survive a move.
- `DesktopListeningStats.kt` here is also edited by P14: apply P14's copy last.
### Deferred
UI (P15), events (P16).
### Exact next step
P14, then push and read the compile log.

## P14 Data import core (validate + merge) (NOT compiled, tests NOT run)
### Did
Steps 1-5. `DesktopImporter.preview/apply`, validation with caps (200 MB after unzipping too, string caps, no negatives, 24 hours, `YYYY-MM`), merge (larger listenedMs/plays, larger hour/day, unions by id), `DesktopListeningStats.importMonths` + pure `mergeBuckets`, one write, none when nothing changed.
### Files
New: `DesktopImporter.kt`, `DesktopImporterTest.kt`. Edited: `DesktopListeningStats.kt` (also holds P13's `snapshotMonths`, so it supersedes P13's copy).
### Deleted
None.
### Decisions
- Skip unit: an invalid month is skipped whole, a bad history/search row alone, a wrongly shaped section whole; only non-JSON, wrong schema, too new or too big refuses the file.
- Local data wins on titles; imports only fill blanks. Nothing is lowered or deleted: history stops at 100 and searches at 20 total, so a full list takes nothing new. New searches land on top. Account history is counted but not imported.
- `ImportTarget` interface lets tests use an in-memory store with the real merge.
### Deferred
UI (P15). Importing very large files reads them fully into memory (cap 200 MB).
### Exact next step
P15 (buttons), after CI is green.

## P15 Data export/import buttons (NOT compiled)
### Did
Steps 1-3. "Your data" group under Settings > Account and sync: Export all my data (save dialog, default `muses-export-YYYY-MM-DD.json`, checkbox for `.json.gz`), Import data (open dialog, preview dialog with counts, skipped items and notes, then "Merge into my library"). File work runs on `Dispatchers.IO`; a progress bar and a one-sentence result or plain-words error show under the buttons.
### Files
New: `DesktopDataTransferUi.kt`. Edited: `DesktopApp.kt` (one line, `// DATA P15 hook`, in the ACCOUNT section). This `DesktopApp.kt` also carries the P12 hooks, so it supersedes P12's copy: apply P15 last.
### Deleted
None.
### Decisions
- Export writes to `<name>.part` and renames when done, so a failed export never leaves a half file.
- The group draws its own heading in the style of `SettingsGroup` (that one is private to `DesktopApp.kt`), so Settings search does not filter it.
- The file choosers run on the UI thread like the appearance export does; they are modal.
- Exporter/importer logic untouched.
### Deferred
No cancel for a running export/import; no events (P16).
### Exact next step
Push, read the compile log, try export then import twice and check the second says "Nothing new".

## P16 Real per-play history from now on (NOT compiled)
**Did:** `plays.jsonl` log (one JSON line per play: t, id, title, artists, album, durMs, playedMs, counted, src), written on every counted or skipped play; streaming reader that skips corrupt lines; `events` export/import helpers (union by t+id); tests incl. corrupt last line.
**Files:** NEW `DesktopPlayLog.kt` (event, accumulator, log), NEW `DesktopPlayLogExport.kt`, EDIT `DesktopListeningStats.kt` (one line in `record`), NEW test `DesktopPlayLogTest.kt`, EDIT `HANDOFF.md`.
**Deleted:** none.
**Decisions:**
- `record` is called every 5 s with a small delta, not once per play. `DesktopPlayAccumulator` joins the samples; a play ends when another track arrives, after 30 s of silence (daemon timer), a second "counted" for the same track, or app exit (shutdown hook). `t` is the play start (first sample minus its delta).
- A skip under one sample (no delta) never reaches `record`, so it is not logged. `src` is always "desktop". `durMs` is parsed from `durationText` (0 if unknown). `artists` splits the credit on "," and " & ".
- Folder = same root as voice files (`%LOCALAPPDATA%\Muses`, or `$XDG_DATA_HOME/muses`). Append writes a newline first if the last byte is not one, so a half-written line never merges with the next.
- NO desktop stats exporter/importer exists in this repo. `DesktopPlayLogExport.section()` (fills `"events"`) and `importSection(array)` are the contract; nothing calls them yet.
**write() findings (recommend only, nothing changed):** YES. Every `record` call (each 5 s of playback) runs `read()` (joins all chunks, Base64-decodes every field of every line) then `write()` builds the whole text and rewrites every 4,096-char chunk key, then `flush()`. Size is about 350 to 450 chars per track per month (title, artist, thumbnail URL, album, ids all Base64'd), plus about 60 small hour/day lines. Estimate: 200 distinct tracks a month is about 80 KB a month, 1 MB a year, so about 250 registry values (Windows) or one growing XML file (Linux) rewritten 720 times an hour; a heavy listener is several times that. Not measured.
- Recommend: (1) keep buckets in memory and write at most every 30 to 60 s and on exit; (2) store each month under its own key and rewrite only the current one; (3) drop `thumbnailUrl` from stored lines; (4) longer term, derive the monthly totals from `plays.jsonl`.
**Deferred:** wiring the exporter/importer; a Settings button to open/clear the log; deriving monthly stats from the log.
**Exact next step:** apply the parcel, let CI compile, play a track for 10 s, check `plays.jsonl` has one line after skipping to the next. Then P17.

## P17 Cast: design note + device discovery (NOT compiled)
**Did:** `docs/CAST_DESIGN.md` (mDNS, TLS 8009, framing, namespaces, DMR `CC1AD845`, session order, limits, security); JmDNS dependency; `CastDevice`; `CastDiscovery` (interface, JmDNS implementation, pure `CastDeviceParser`); parser tests; fake discovery.
**Files:** NEW `docs/CAST_DESIGN.md`; EDIT `desktopApp/build.gradle.kts` (+`org.jmdns:jmdns:3.5.9`, 2 lines); NEW `cast/CastDevice.kt`, `cast/CastDiscovery.kt`; NEW tests `cast/CastDeviceParserTest.kt`, `cast/FakeCastDiscovery.kt`; EDIT `HANDOFF.md`.
**Deleted:** none.
**Decisions:**
- Package `com.music.muses.desktop.cast`, folder `desktop/cast/`.
- Only private IPv4 (10/8, 172.16/12, 192.168/16) is accepted, checked on the text form, no DNS. Link-local 169.254 is refused.
- `id` falls back to the mDNS instance name, `fn` to the instance name, `md` to "". A device with no usable name or id is dropped.
- JmDNS is bound to the first up, multicast, non-loopback, non-virtual NIC that has a private IPv4 address (so a VPN/VM adapter is not used); if none, JmDNS picks its default.
- `start()`/`stop()` return at once; `JmDNS.create`/`close` run on one private daemon thread so they cannot overlap. `stop()` clears the list.
- The fake lives in the TEST source set (`FakeCastDiscovery`).
- `java.logging` is already in the jpackage modules list, which JmDNS needs. `slf4j-nop` is already present.
**Deferred:** real-device check (Windows may prompt the firewall for multicast); UI picker that calls start/stop.
**Exact next step:** CI compile; then P18.

## P18 Cast: protocol client (NOT compiled)
**Did:** `CastMessage` protobuf encode/decode with varints and 4-byte framing (`CastFrameReader` handles split frames and several frames per read); TLS channel with heartbeat; `CastSession` (CONNECT, GET_STATUS, LAUNCH CC1AD845, wait for transportId, CONNECT; load, play, pause, seek, stop, setVolume, refresh, disconnect) with `state: StateFlow<CastState>`.
**Files:** NEW `cast/CastProtocol.kt`, `cast/CastChannel.kt` (interface, `CastHeartbeat`, `TlsCastChannel`), `cast/CastSession.kt`; NEW tests `CastProtocolTest.kt` (golden bytes checked against an independent encoder, round trip, split, two-in-one, oversize), `CastSessionTest.kt` (exact order and fields of connect, full load, seek, controls, failures, disconnect), `FakeCastChannel.kt`; EDIT `HANDOFF.md`.
**Deleted:** none.
**Decisions:**
- `CastChannel` exposes `messages`, `isConnected`, `connect`, `send`, `close`. PING is answered and PONG swallowed inside the channel. Ping every 5 s, 15 s of silence closes the socket.
- Trust-all TLS only inside `TlsCastChannel.connect`, after the private-IPv4 check (`CastDeviceParser.isPrivateIpv4`, from P17). All socket work is on `Dispatchers.IO`; session calls only suspend.
- `load()` waits (10 s) for the first MEDIA_STATUS with a new session id; LOAD_FAILED, INVALID_REQUEST or IDLE+ERROR throw `CastException`. Controls before a load throw "Nothing is loaded".
- requestIds count 1, 2, 3 ... across all requests; CONNECT/CLOSE carry none. LOAD sends metadataType 3, `images` only when `artUrl` is non-blank.
- The device sends MEDIA_STATUS only on events; for a moving position the caller calls `refresh()` about once a second while the UI shows it (not done here, no timer).
- A RECEIVER_STATUS that no longer lists the app marks `appRunning=false` (someone else cast).
- Tests use `runBlocking` with real time (no coroutines-test dependency added).
**Deferred:** audio server (P19); UI; wiring `CastState` to the player; reconnect; queue/next-track handling (needs the player hook).
**Exact next step:** CI compile and run `CastProtocolTest`, `CastSessionTest`, `DesktopPlayLogTest`, `CastDeviceParserTest`; then P19.

## P19 Cast: serve the audio on the LAN (NOT compiled)
**Did:** `CastMediaServer`: JDK `HttpServer` bound only to the local private IPv4 address that faces the device, random port, random 32-char per-session token, URL `/cast/<token>/<videoId>`. Only the device's IP and only authorised ids are served; everything else (wrong IP, token, id, path) gets 403. `Range`, `Content-Type` and the upstream work are `DesktopWebMedia.stream`, reused as is. CORS `*` on this server only. AAC/MP4 is preferred, WebM/Opus is the fallback.
**Files:** NEW `cast/CastMediaServer.kt` (`CastServeRules`, `CastStreamChoice`, `CastStreamSource`, `CastMediaServer`, `routeAddressTo`); NEW test `cast/CastMediaServerTest.kt` (pure rules plus the real server on loopback with a fake source); EDIT `HANDOFF.md`.
**Deleted:** none. `DesktopWebServer.kt`, `DesktopWebMedia.kt`, `StreamResolver` untouched.
**Decisions:**
- Reuse: `DesktopWebMedia(resolve = ...)` already takes the resolver as a parameter, so the cast gets its own instance (own 3-stream limit) with a cast resolver; windows, 206/416, refresh after 403/410 and the googlevideo allowlist are the Web server's code. `CastServeRules.sanitizeRange` lets only one plain `bytes=` range through; `rangeFor` evaluates it with `WebRange`.
- AAC: `StreamResolver.resolveForDownload(id, 1000, requireM4a = true)` (does not touch the playback URL cache); if it throws or is not m4a, `StreamResolver.resolve(id)` is used. The type comes from the URL's `mime`, so WebM/Opus is served as `audio/webm`.
- Bind address = the local address the OS routes to the device (UDP connect, nothing sent). It must be private IPv4, not loopback, not wildcard, else `start` fails and nothing listens.
- `authorize(id)` returns the URL and keeps the last 16 ids. The controller should authorise the next track before sending LOAD.
- `stopWhenDisconnected(session, scope)` stops the server after a connected session drops or `disconnect()`. If `connect()` fails the caller must call `stop()` (no state change to detect).
- No logging parameter exists, so no URL, token or id can be logged. Art is not proxied: the device fetches the public art URL itself.
- Paths outside `/cast/` also get 403 (context is "/"), so a scan learns nothing.
**Deferred:** a controller that starts the server, authorises, sends LOAD and stops it; Windows firewall prompt on first bind; real-device test (Chromecast, Google Home Mini); a LAN address that changes mid-cast.
**Exact next step:** CI compile, run `CastMediaServerTest` and `CastServeRulesTest`; then the cast controller and UI prompt.

## MERGE of P01 to P19 (manager, NOT compiled, tests NOT run)
**Did:** applied Muses-P01..P19 onto the original source with a three-way merge; the parcels came from five separate chains (P01-P05, P06-P08, P09-P11, P12-P15, P16-P19), each started from the original source, so shared files were merged by hand where they overlapped. No conflict markers are left.
**Files:** the old long log is now `docs/handoff/archive-2026-11.md` (unchanged); this file is the short log plus every prompt's section P01 to P19 in order. Plans moved to `docs/plans/`; `CLEAN_OLD_FOLDERS.sh` and `ADDITIONAL.md` deleted; `prompts/` added.
**Merge decisions:**
- `DesktopApp.kt`, `DesktopSettingsCategories.kt`: took P05's version (it already contains P03 and P04), then merged P07 (contains P06), P11, P12, P15 on top; all merged without conflicts.
- `DesktopListeningStats.kt`: P14's version (contains P13) plus P16's one-line hook.
- `DesktopVoiceSettingsUi.kt`: P04 and P08 merged (different regions). `build.gradle.kts`: P08 (bundled runtime) and P17 (JmDNS) merged.
- **Two size-class systems collided:** P11 added `DesktopSizeClass` (Wide 1100, Medium 700, Compact 500, Mini) while P12 was written against the older `DesktopWindowClass` from `DesktopAdaptive.kt` (980 / 600). Fixed: `DesktopCompactLayout.kt`, its test and the P12 hooks in `DesktopApp.kt` now use `DesktopSizeClass`/`LocalDesktopSizeClass`, so the top bar, sidebar, pill, shelves and rows all switch at the same widths. The older `DesktopAdaptive` class stays for what the 360 plan already used it for (pill height cap, side panel overlay, popups). Wide is now 1100 dp and up, so between 980 and 1099 dp shelves and the pill use the Medium rules (they used the Wide rules before P12).
- **Play log was not connected to the exporter:** P16 had no exporter or importer to attach to. Added: `ExportSource.events()`, the `events` section in `DesktopExporter`, `ImportPreview.events`, `ImportTarget.addEvents`, `ImportResult.eventsAdded`, a validated `readEvents` (cap 2,000,000 rows), the P15 dialog and result texts, and the `events` section in `docs/EXPORT_FORMAT.md`. Rows are validated one by one when applied (`DesktopPlayLog.decode`), bad ones are skipped.
**Checked without a compiler:** every changed Kotlin file has balanced braces and parentheses; no duplicate top-level type names; no duplicate top-level functions; API shapes of P13/P14 against P15, P08 against the voice settings call site, P17/P18/P19 cast files, P10 against P11.
**Not checked:** real compilation (CI), the new tests, any UI. Names that only the compiler can judge (imports, overload resolution, nullability) are the most likely first failures.
**Deferred:** P20 (cast controller), P21 (cast UI), P22 (remove Android) not done. P16 findings still open: `DesktopListeningStats.write()` rewrites all stats on every 5-second record call.
**Exact next step:** push, let `desktop-fast.yml` and the Windows build run, send the raw compile log. Then P20.

## P20 Cast: controller that mirrors playback (NOT compiled)
**Did:** `CastController`: `startCasting(device)` (start server, connect, pause local, load current track at its position; a paused player stays paused on the device), `stopCasting()` (disconnect, stop server, reopen the song paused at the last position). While casting: the player's load/play/pause/seek/volume go to the device, the app's position/play state/volume/duration follow `CastState`, a track that ends (`IDLE` + `FINISHED`) runs the app's own end-of-track path, which advances the queue and loads the next track. `status: StateFlow<CastControllerState>` (`casting`, `connecting`, `device`, `lastError`). No UI.
**Files:** NEW `cast/CastController.kt` (controller + 4 small interfaces), `cast/CastAdapters.kt` (`CastSessionLink`, `CastMediaServerHost`, `EngineCastPort`, `createCastController(engine, scope)`); EDIT `DesktopAudioEngine.kt` (11 lines, 7 marked `// CAST P20 hook`); NEW test `cast/CastControllerTest.kt` (fake link, fake audio host, fake player; 12 tests); EDIT `HANDOFF.md`.
**Deleted:** none.
**Decisions:**
- The hook is in `DesktopAudioEngine.kt`, not `DesktopPlayback.kt`: that file only holds the state and the resolver; `DesktopPlaybackEngine` is where load/play/pause/seek/volume are. `engine.remote` routes them; `applyRemote` and `notifyRemoteEnded` (calls the engine's own `onEnded`) are the other two members. Decode, sink and Automix untouched.
- The queue lives in `DesktopApp.kt` and is not touched: `playNext()` ends in `engine.load(...)`, which goes to the device while `remote` is set. So queue, repeat-one and scrobbling work unchanged.
- One FIFO command queue, so pause then seek cannot swap. Only `stopCasting()` cuts in, and only while a connect waits.
- Reconnect: a lost link gets one try after 1.5 s (server kept up), then reloads the track at the last position; if that fails, stop and `lastError` "Lost the connection to <name>". Another app taking the device stops casting ("Another app took over the device"). `IDLE`+`ERROR` sets `lastError` and does not stop.
- LOAD content type is always `audio/mp4` (the server prefers AAC). `CastMediaServer.authorize` does not say when it fell back to WebM; `contentTypeFor` is injectable.
- Position follows the device only when the device reports; the controller calls `refresh()` every 1 s while playing or buffering.
**Deferred:** UI and the one place that builds the controller (P21); a WebM content type; re-checking the LAN address after a reconnect; volume keys outside the app.
**Exact next step:** CI compile, run `CastControllerTest`; then P21. Watch-list: `remote?.let { ...; return }` in `DesktopAudioEngine`, `Channel<suspend () -> Unit>`, internal interface types in the public engine's internal members.

## P21 Cast: button, device picker, settings (NOT compiled)
**Did:** Settings > Experimental > group "Cast (experimental)" with one switch (off by default). Picker dialog: devices from discovery (name and model), a scanning indicator, the empty text "Same Wi-Fi, no VPN, and allow Muses on private networks in Windows Firewall", the device being cast to with "Stop casting", and `lastError` in red. While casting the entry is highlighted (connected icon, accent colour) and shows the device name. Volume needs nothing new: the volume bar already ends in `engine.setVolume`, which P20 routes to the device. Switch off hides every cast control and stops a running cast.
**Files:** NEW `cast/CastUi.kt` (`DesktopCastSettings`, `DesktopCastHub`, `DesktopCastSettingsRows`, `DesktopCastMenuItem`, `CastPickerDialog`); EDIT `DesktopApp.kt` (4 hooks, 9 lines: settings group, `bind`, mini-player menu item + dialog); EDIT `DesktopPlayerHost.kt` (1 hook, 6 lines: `castState`, `CastDialog`); EDIT `HANDOFF.md` (this file already holds the P20 section, so apply P20 then P21).
**Deleted:** none.
**Decisions:**
- The player's cast button is the **Cast row the shared player already has in its audio output drawer** (`AudioOutputSheet`, shown when `PlayerHost.castState.supported`, lit with the receiver name while `connectedName` is set, picker from `PlayerHost.CastDialog`). The desktop host now answers both. No new button in `sharedUi` (Android unchanged). The mini-player has a menu item in More ("Cast to device…" / "Casting to <name>").
- `DesktopCastHub` owns discovery and controller with its own `Dispatchers.Default` scope, not the window's UI scope (the server bind and mDNS are blocking). Discovery runs only while a picker is open.
- `lastError` is also sent once to `DesktopPlayerHost.showMessage`, so a lost connection is seen with the picker closed.
- Choosing a device while casting to another switches (the controller stops the first). The row of the current device is not clickable.
- Setting is the preference key `cast_enabled`.
**Deferred:** a dedicated cast icon on the pill and the full player's own button row; tests for the UI (nothing to run without a window); real-device check; localised strings (English literals, like the other experimental rows).
**Exact next step:** CI compile; then a hand test on a Chromecast or Google Home Mini: switch on, open the mini-player More menu (or the output drawer) > Cast, pick the device, pause, seek, let a track end, Stop casting. Watch-list: `DropdownMenuItem(leadingIcon = ...)`, `stateIn` in the `DesktopCastHub` initializer, `override fun CastDialog(...) = CastPickerDialog(...)` returning `Unit`.

## P22 Remove Android from the repo (desktop only) (NOT compiled)
**Did:** Gradle is desktop-only. Modules are `:shared`, `:sharedUi`, `:desktopApp`. `settings.gradle.kts`: removed the SDK detection and `:app` include. Root build: removed AGP/Android plugins and the R8 `buildscript` override. `shared` and `sharedUi`: removed the Android plugin, `androidTarget`, `androidMain` wiring, `androidMain.dependencies` and the `android { }` blocks. `jvmSharedMain` and every JVM setting are unchanged. `gradle.properties`: removed all `android.*` lines. Docs and CI: `check.yml` lost its `android` job; CONTRIBUTING, README line 78 and the technical guide now say Windows and Linux desktop only.
**Files:** `settings.gradle.kts`, `build.gradle.kts`, `shared/build.gradle.kts`, `sharedUi/build.gradle.kts`, `desktopApp/build.gradle.kts` (comments and two path comments only, no logic), `gradle.properties`, `.github/workflows/check.yml`, `README.md`, `CONTRIBUTING.md`, `docs/APP_OVERVIEW_AND_TECHNICAL_GUIDE.md`, `HANDOFF.md`.
**Deleted (owner, by hand):** `app/` EXCEPT the two keepers below, `sharedUi/src/androidMain`, `.github/workflows/android.yml`, `keystore.properties.example`. `shared/src/androidMain` does not exist.
**WARNING, owner step must change:** `desktopApp` still reads `app/src/main/cpp` (CMake: `analysis_jni.cpp`, `mel_jni.cpp`, `vocal_jni.cpp` plus the include dir `app/src/main/cpp`) and `app/src/main/assets/*.onnx` (`beat_this_int8.onnx`, `vocals_umxhq_int8.onnx`). Deleting all of `app/` breaks the desktop build. After `git rm -r app` run `git checkout HEAD -- app/src/main/cpp app/src/main/assets/beat_this_int8.onnx app/src/main/assets/vocals_umxhq_int8.onnx`.
**Decisions:**
- Did not move those files (a zip cannot move them, and the rules say only delete). A later prompt can `git mv` them to `native/` and fix `desktopApp/build.gradle.kts` (2 paths) and `desktopApp/native/CMakeLists.txt` (4 paths).
- Kept `google()` in repositories: Compose artifacts may still resolve androidx pieces from it. Kept the JetBrains coordinate `org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose`; it is multiplatform, not Android-only. A case-insensitive "android" search still hits it and the `androidx/compose/runtime/Composer.class` check in `desktopApp`.
- `libs.versions.toml` does not exist. Kept `applyDefaultHierarchyTemplate()`.
**Still mentions Android (owner or later prompt):** `docs/LYRICS_TRANSLATION.md` (links to `app/...`), `docs/BUDS_SYNC.md`, `backend/README.md`, `native/ffmpeg/build.sh` (Android Media3 FFmpeg, writes `app/src/main/jniLibs`), `desktopApp/native/CMakeLists.txt` comment line 5, `.gitignore` (`/app/build/`, harmless).
**Deferred:** anything that needs a compiler. Unchecked: the `expect` declarations in `sharedUi` `jvmSharedMain` (Haptics, ContextClick, StatusBarIcons, PlayerPlatformUi, ArtworkPixels) must each have a `jvmMain` actual. No `import android.*` remains in the JVM source sets.
**Exact next step:** owner runs the delete steps above (with the keep-checkout), pushes, lets `desktop-fast.yml` compile, sends the log.

## P22-fix1 First CI compile errors (NOT compiled)
**Did:** fixed the 3 errors from the first Windows build. `cast/CastChannel.kt`: `BufferOverflow` lives in `kotlinx.coroutines.channels`, not `.flow` (import fixed). `DesktopApp.kt` ~7225: the Account row passed `onOpenIntegrations` positionally; since P07 added `detail` before `onClick` it bound to `detail`; now `onClick = onOpenIntegrations`. Scanned every `SettingsRow` call: no other positional 4th argument.
**Files:** `cast/CastChannel.kt`, `DesktopApp.kt`.
**Exact next step:** push, send the next compile log (more errors may be hidden behind these, the compiler stops per module).

## P22-fix2 Test compile error (NOT compiled)
**Did:** main sources now compile (`:desktopApp:compileKotlin` passed, only warnings). `compileTestKotlin` failed: `src/test/.../cast/FakeCastChannel.kt` had the same wrong `BufferOverflow` import (`flow` instead of `channels`). Fixed; no other file has it.
**Files:** `desktopApp/src/test/kotlin/com/music/muses/desktop/cast/FakeCastChannel.kt`, `HANDOFF.md`.
**Exact next step:** push; send the next log (test failures, if any, come after this).

## P22-fix3 Cast picker finds no devices (NOT compiled, tests NOT run)
**Did:** the app builds and the picker opens, but it lists nothing while Chrome on the same PC sees the speaker and a Fire TV Stick. Likely cause: `JmdnsCastDiscovery` bound ONE adapter (the first up private IPv4), which on this PC can be a virtual one (Hyper-V/WSL, VirtualBox, Voicemeeter, VPN). Now it opens one JmDNS per usable adapter (max 4): first the adapter the OS uses to reach the internet (UDP connect to 8.8.8.8, nothing is sent), then every other up, multicast, private-IPv4 adapter whose name does not look virtual. Devices from all are merged. `CastDeviceParser` and the `CastDiscovery` interface are unchanged.
**Files:** `cast/CastDiscovery.kt` only.
**Decisions:** errors are still swallowed per adapter (an adapter without multicast is skipped). A removal seen on one adapter removes the device from the list even if another adapter still sees it (minor).
**If it still finds nothing:** Windows Firewall. The first time, Windows asks to allow `java.exe` / Muses on private networks; if that prompt was closed or "Cancel" was pressed, inbound mDNS replies are blocked. Allow it in Windows Security > Firewall > Allow an app, tick Private (and Public if the Wi-Fi is set to Public). Also set the Wi-Fi network profile to Private.
**Exact next step:** push, open the picker with the speaker on the same Wi-Fi. If still empty, add a debug line listing the adapters tried (next prompt).

## P22-fix4 Cast discovery: diagnostics and a second finder that does not use JmDNS (NOT compiled, tests NOT run)
**Did:** the picker still listed nothing after one-JmDNS-per-adapter and the firewall rule, and every failure was swallowed (`catch (_: Exception) {}`, and the app's `slf4j-nop` hides JmDNS's own log). Now: (1) `CastDiagnostics` records every adapter and why it was used or skipped, whether each `JmDNS.create` worked and how long it took, every service event, and every rejected device with the reason. The picker shows a one-line counter summary plus Details and Copy buttons; the same lines go to `muses-cast-discovery.log` in the system temp folder. (2) A second finder, `RawMdnsCastDiscovery`, sends a PTR query for `_googlecast._tcp.local` from a plain IPv4 NIO `DatagramChannel` on each adapter (ephemeral port, so the device answers by unicast and UDP 5353 ownership does not matter), plus a best-effort 5353 listener. It parses the replies by hand. (3) `HybridCastDiscovery` runs both and merges by address and port; the picker uses it. (4) JmDNS: `JmDNS.create(address, name)` (no reverse DNS lookup), uses `event.info` already on `serviceAdded`, logs IPv6-only and null-info cases instead of dropping them silently. (5) `CastDeviceParser.rejectReason` says why `parse` refuses; `parse` behaves as before.
**Files:** NEW `cast/CastDiagnostics.kt`, `cast/CastNetworks.kt`, `cast/CastMdnsPacket.kt`, `cast/CastMdnsCollector.kt`, `cast/CastRawMdnsDiscovery.kt`, `cast/CastHybridDiscovery.kt`; EDIT `cast/CastDiscovery.kt` (parser `rejectReason`; `JmdnsCastDiscovery` rewritten, now takes diagnostics and an adapter source), `cast/CastUi.kt` (hub uses `HybridCastDiscovery`; picker shows diagnostics); NEW test `CastMdnsPacketTest.kt`; EDIT `docs/CAST_DESIGN.md`, `HANDOFF.md`. `CastDiscovery` and the old `CastDeviceParser` tests are unchanged.
**How to test:** Windows, speaker on the same Wi-Fi, Wi-Fi profile Private, VPN off, firewall rule for Muses allowed. Open the picker, wait 10 s, press Details. Lines starting `mDNS device:` or `JmDNS device:` mean a device was found; with Copy, send me the text if the list is still empty. The summary line reads: Adapters N, JmDNS started/failed/events, mDNS replies (Cast), rejected.
**What the lines mean:** `JmDNS[..] create FAILED` = JmDNS could not open its socket (see the exception). `raw mDNS: could not bind UDP 5353` = something owns 5353 exclusively (harmless, unicast replies still work). `mDNS replies: 0` with `query round` lines = nothing came back: firewall, network profile, Wi-Fi client isolation, or the wrong adapter. `Cast answer from <ip>` but no `mDNS device` = see the `mDNS rejected` or `resolved only to IPv6` line.
**Unsure:** (a) I did not run anything. (b) That this speaker answers a legacy unicast query (RFC 6762 section 6.7 says it should; not verified on the device). (c) IP_MULTICAST_IF on a Windows IPv4 NIO channel per adapter; the logs will show send failures. (d) The exact root cause is not proven; the research points at candidates (JmDNS on Windows 11 / Java 17+, port 5353 sharing, wrong adapter, firewall), and the diagnostics are there to pick one. (e) The Fire TV Stick may be listed by Chrome through DIAL/SSDP and may not offer the Cast protocol on 8009; SSDP is not implemented. (f) Instance names containing a dot would be re-queried wrongly (Cast names do not). (g) I did not change `jvmArgs` (no `-Djava.net.preferIPv4Stack=true` in the packaged app; only Gradle has it) because that is global; the raw finder opens IPv4-only channels itself.
**Exact next step:** push, let `desktop-fast.yml` compile and run the tests, open the picker, send the Details text if the list is empty.

## P22-fix4 Cast: JmDNS create failed (NOT compiled, tests NOT run)
**Did:** the other AI's diagnostics show one usable adapter (192.168.1.3), the raw mDNS sockets open and send queries, but `JmDNS[192.168.1.3] create FAILED: SocketException Invalid argument: setsockopt` and 0 mDNS replies. The log also shows `java.net.preferIPv4Stack=null`. Added `-Djava.net.preferIPv4Stack=true` to `compose.desktop.application.jvmArgs` (packaged app and `gradle run`). Side effect: the whole JVM stops using IPv6 sockets.
**Files:** `desktopApp/build.gradle.kts` (one line plus a comment).
**Not fixed / unknown:** raw mDNS still got 0 replies, even though its query sockets and the 5353 group join succeeded. Firewall allow rules for `Muses.exe` exist and no block rule does. Next checks: Wi-Fi network profile (Private or Public), firewall off test, `netstat -ano -p UDP | findstr 5353`.
**Exact next step:** reinstall the new MSI, open the picker, send the log.

## P22-fix5 Cast discovery speed-up (NOT compiled, tests NOT run)
**Did:** discovery worked but took about a minute to list the device. The raw mDNS query rounds were at 0, 1, 3, 7 s, then every 10 s; if the first few multicast packets are lost (Wi-Fi power save) the next chance was seconds away. Now rounds go at 0, 0.4, 0.9, 1.7, 2.8, 4.2, 6, 8.5, 12, 16 s, then every 5 s. The collector's follow-up questions (SRV/TXT/A) now retry after 0.7 s (was 1.5 s) up to 8 times (was 5).
**Files:** `cast/CastRawMdnsDiscovery.kt` (`queryTime`), `cast/CastMdnsCollector.kt` (one condition), `cast/CastUi.kt` (warm-up), `HANDOFF.md`.
**Also did (pre-warm):** `DesktopCastHub.warmUp()` starts the scan when the mini-player "more" menu composes its Cast item (a few seconds before the picker), stops itself after 30 s unless the picker opened; `pickerOpened()`/`pickerClosed()` replace the direct start/stop in `CastPickerDialog`. No `DesktopApp.kt` change. **Deferred:** warming from the full player output drawer (shared UI, no hook) and showing last-known devices at once.
**Unsure:** I do not know whether the minute was discovery or connecting/starting playback; only discovery was changed.
**Exact next step:** push, reinstall, time the picker. Send the Details log if it is still slow (the timestamps show when each device first appeared).

## MAXFIX Maximized window edges: cursor, strip, clicks (NOT compiled, tests NOT run)
**Did:** (1) Native `WM_WINDOWPOSCHANGING` in `frame_proc`: while zoomed, a proposed rectangle that covers the work area is rewritten to exactly the work area, so window rect = client = AWT size = Skia surface (log showed [-9,-9,1929,1209] on 421 of 431 maximizes; `WM_MUSES_FIXMAX` is kept as a backup). (2) `Main.kt`: `resizable` is false while `state.placement != Floating` on Windows: Compose (undecorated + resizable) lays an 8dp `UndecoratedWindowResizer` strip on every edge whatever the placement, which is the likely source of the resize cursor and lost edge clicks (native `WM_NCHITTEST` never sees them). (3) Native `WM_STYLECHANGING` keeps WS_CAPTION/THICKFRAME/SYSMENU/MIN/MAXBOX while zoomed in case AWT drops them on `setResizable(false)`. (4) `WM_NCCALCSIZE` picks the monitor of the new rectangle. (5) Diagnostics 0.4 s and 2 s after each maximize: `maxfix[...]` lines in desktop.log (AWT bounds/insets/canvas tree, window/client/DWM/monitor/work rects, styles, child windows, clamp counters, WindowFromPoint and WM_NCHITTEST at 8 edge pixels).
**Files:** `desktopApp/native/window/window_jni.cpp`, `desktopApp/src/main/kotlin/com/music/muses/desktop/{Main.kt, DesktopWindowsFrame.kt, DesktopMaximizeDiagnostics.kt (new)}`, `HANDOFF.md`. **Deleted:** none.
**Test (Windows 11, 125%):** maximize by button, by dragging to the top, by Win+Up. No resize cursor at top/left/right; no wallpaper strip at right/bottom; clicks at the screen edge land in Muses. Then restore, drag, snap left/right, minimize, close, resize a restored window from its edges. Send `C:\Users\<name>\.local\state\muses\desktop.log` if anything is wrong. To compare without the native clamp: set env `MUSES_NO_MAX_CLAMP=1` and start Muses.
**Unsure:** (a) cause of the right/bottom wallpaper strip and of clicks reaching the app behind is NOT proven; the clamp targets the 18 px size mismatch, the diagnostics should settle it. (b) I assumed Windows has WS_MAXIMIZE set when `WM_WINDOWPOSCHANGING` arrives during a maximize; if not, the clamp does nothing and FIXMAX still runs. (c) Whether `Window(resizable=false)` on an undecorated AWT frame touches native styles (the style guard covers it). (d) Compose 1.10.3 may not have `WindowDecoration.Undecorated(resizerThickness)` (seen in 1.12.1), so it is not used. (e) Edge panel mode while maximized would have its style change overridden by the guard (panel mode is off by default).
**Exact next step:** push, install the MSI, run the test, send desktop.log (look at the `maxfix[` lines).

## B1 (part 1 of 2) Boot logo and assembly (NOT compiled, tests NOT run)
**Did:** the logo traced to 4 vector pieces (STEM, RIBBON incl. right leg, FOLD, NOTE) from `Gradient_M_Ribbon_App_Icon.png`; the trace was drawn over the icon and checked by eye. `BootPalette`, `bootLogoPath`, `bootAssemblyLayers` and `BootIconAssembly` exactly as in the contract. Assembly: stem, ribbon, fold, note head arrive with overlapping windows (ease-out), pieces fly in from the sides/below with a small turn, then a white shimmer sweeps across.
**Files (new only):** `DesktopBootLogo.kt`, `DesktopBootAssembly.kt`, test `DesktopBootAssemblyTest.kt`. `Main.kt` and `DesktopApp.kt` untouched.
**Deleted:** none.
**Decisions:** (1) Extra internal helpers beyond the contract, all in `DesktopBootLogo.kt`: `BootSeg`, `BootLogoSource`, `BootLogoFit`, `bootLogoFit(size)` (the ribbons part should reuse `bootLogoFit` so streaming ribbons line up with the logo). (2) The logo is fitted into the composable's own box and centred; B2 sets the size and must NOT clip it (pieces start outside the box). (3) Draw order is STEM, RIBBON, FOLD, NOTE. FOLD overlaps the ribbon's right leg between y 603 and 650 (hard edge, tune later). (4) Layer windows on 0..1: stem 0-.35, ribbon .15-.55, fold .35-.70, note .50-.85, shimmer .70-1 (shimmer = sweep position). (5) Tests avoid `Path` and Skia on purpose (no test in the repo builds one); they check the pure layers and the traced data (closed contours, bounds, fit math).
**Unsure:** nothing was compiled; Compose calls used: `Brush.linearGradient(vararg stops, start, end)`, `Brush.verticalGradient(vararg stops, startY, endY)`, `withTransform`, `clipRect`. Path and brushes are rebuilt every frame (4 small paths): fine for now, cache later if the `boot[` timing shows cost. Gradient colours were sampled from the icon, so the look is close but not pixel exact.
**Left in B1 (step 2):** `DesktopBootRibbons.kt` with `@Composable BootRibbons(phase: Float, speed: Float, modifier)` (streaming gradient ribbons over every scene, count and speed rise with `speed` 0..1, phase in seconds, logo gradient only) and `bootRibbonWipe(size, progress, variant): Path` (ribbon-shaped mask, 0 = nothing revealed, 1 = everything revealed; must cover the whole box at exactly 1). Plus a small pure test (`DesktopBootRibbonsTest.kt`: wipe progress bounds, count/speed maths). Use `BootPalette` and `bootLogoFit`; do not edit the two files above.
**Exact next step:** send "continue B1 from step 2" with `MUSES_BOOT_PLAN.md` and the parcel/zip to a fresh account. Owner: merge this parcel, push, CI compile; send errors if any.

## B1 (part 2 of 2) Streaming ribbons and wipe mask (NOT compiled, tests NOT run)
**Did:** `DesktopBootRibbons.kt` as in the contract: `BootRibbons(phase, speed, modifier)` and `bootRibbonWipe(size, progress, variant): Path`. B1 is now complete.
**Files (new only):** `DesktopBootRibbons.kt`, test `DesktopBootRibbonsTest.kt` (14 pure tests, no Path/Skia). `HANDOFF.md` appended. Nothing else touched. **Deleted:** none.
**Decisions:**
- Ribbons: 12 slots, 3 fully visible at speed 0, the next fades in as speed rises (no popping). Even slots travel left to right, odd right to left; each pass gets a new lane/sway/length from a pure hash (`bootRibbonSpec(index, cycle)`). Outline is a tapered, twisting band (`bootRibbonOutline`), filled with the peach-pink-purple gradient tail to head plus a faint white edge line. Transparent, no clip, no scene dependence.
- `phase` is seconds as the contract says, but `speed` changes over time, so `BootRibbonClock` (remember'd inside `BootRibbons`) integrates `dt * rate(speed)`. Ribbons accelerate smoothly; a backwards phase adds nothing, one stall adds at most 0.25 s. B2 just passes elapsed seconds and `BootFrame.speed`. Rate 0.12 to 0.90 passes/s (about 8 s to about 1.1 s per pass).
- Wipe: 6 horizontal-or-vertical stripes with rounded tips, each starting later than the one above (45% stagger), smoothstep eased. At 0 nothing is inside the box, at exactly 1 the box is fully covered (tested for variants -5..99). `variant` is taken modulo 4: 0 left to right, 1 right to left, 2 down, 3 up. B2: use `clipPath(bootRibbonWipe(size, wipeT, sceneIndex))` for the next scene. A box with no area gives an empty Path.
- `bootLogoFit` was NOT needed: the streaming ribbons are logo-gradient but not tied to the logo's position; they only share `BootPalette`.
- Extra internal names (all in `DesktopBootRibbons.kt`): `bootRibbonSpeed/Rate/Visibility/RateFactor/Offset`, `bootUnit`, `BootRibbonSpec`, `BootRibbonClock`, `BootWipeBand`, `bootWipeBands`, `bootWipeAxisLength`, `BOOT_RIBBON_*`, `BOOT_WIPE_BANDS`. `precheck.sh` finds no duplicate names.
**Unsure (compiler only):** `Brush.linearGradient(colors = List<Color>, start, end)`, `drawPath(path, Color, alpha, style = Stroke(...))`, `Float.isFinite()`, `Float.pow`. Local funs `px`/`py` with `when` inside `bootRibbonWipe`. Look unchecked on screen: ribbon thickness, count and speed are the first things to tune (constants at the top of each function). Per-frame cost: up to 12 small paths plus 12 edge strokes; cache later if `boot[` timing says so.
**Exact next step:** merge this parcel with B1 part 1, push, CI compile, send errors. B2 and B4 can now proceed; B2 needs `BootIconAssembly`, `BootRibbons`, `bootRibbonWipe`.

## B2 (part 2) Boot host, timeline, signal, Main.kt hook (NOT compiled, tests NOT run)
**Did:** the host overlay and the pure timeline. `Main.kt`: `main()` calls `DesktopBootSession.markMainStart()`; the Window content is `DesktopBootHost { MusesDesktopApp() }` (both lines marked `// BOOT B2 hook`). Contract names as in the plan: `DesktopBootSession` (+ `started`, `markMainStart`, `msSinceMain`), `DesktopBootSignal`, `DesktopBootHost`, `BootFrame`, `BootTimeline.frame(elapsedMs, readyAtMs, quick)`.
**Files (new):** `DesktopBootHost.kt`, `DesktopBootTimeline.kt`, `DesktopBootSignal.kt`, test `DesktopBootTimelineTest.kt` (12 pure tests). **Edited:** `Main.kt` (2 lines). **Deleted:** none.
**Decisions:**
- One run per process, decided at the host's first composition: no run if already finished, the window was rebuilt mid-run, the window is not visible (tray, `--web`, side panel), or `DesktopBootSettings.shouldPlayNow()` is false. A run calls `recordPlayed()`.
- The host `Box` always exists, so the app keeps its place in the tree when the overlay goes. The app is composed after 2 boot frames; "ready" = 2 more frames drawn after that, then `DesktopBootSignal.markReady()`. Timeout 9 s.
- Extra helpers beyond the contract: `BootPhase` (SCENES, ASSEMBLY, HOLD, EXIT, DONE), `frame(..., maxBeatMs = 450)` (default keeps the contract), `assemblyStartMs`, `totalMs`, `frameFor(reduce, elapsed, readyAt, skipAt)`, `reducedFrame`. Wipe = last 35% of each scene, reveals scene `i+1` through `clipPath(bootRibbonWipe(size, wipeT, sceneIndex))`. Scene speed = `1 - duration/950`.
- Scenes are prepared for current, +1, +2 (indices taken modulo `sceneCount()`), older ones released; all released on dispose. Scene draw calls are wrapped in `runCatching`.
- Skip (click or any key) is accepted only while still in SCENES; it cuts the beat to 0. Before ready it waits for ready, then goes straight to the assembly. The overlay consumes all pointer and key events while it runs. Focus is not restored afterwards.
- Preview: `DesktopBootSession.requestPreview()` plays over the live app, "ready" at 4.5 s, ignored while a run is on. Reduce animation: logo fade only.
- Scenes and ribbons fade out with `assemblyT`; logo is half the shorter side (140 to 420 dp), unclipped; on exit it scales up to 1.08 while the overlay fades.
- Log lines (all start `boot[`): host, compose, ready, scenes, skip, hitch (gaps over 50 ms, first 8), timeout, preview, end (frames, longest gap).
**Unsure (compiler only):** `Dp.coerceIn`, `minOf(Dp, Dp)`, delegated `var` captured in the `skip` lambda, `BoxWithConstraints` modifier chain order, `EdgeWindowFlags.shown`. Needs B3/B4 files (`DesktopBootScenes`, `DesktopBootSettings`) to exist or it will not compile.
**Deferred:** B5 (native splash, earlier window), focus restore after the overlay.
**Exact next step:** merge B1, B2, B3, B4, push, CI. Then run Settings > Experimental > Startup animation, send the `boot[` lines.

## B3 Boot art loader, layout, fetch script (NOT compiled, tests NOT run)
**Did:** `DesktopBootArt` exactly as in the contract (`count`, `load`, `draw`, `release`), the pure layout rules, the fetch script and an empty manifest. No pictures are bundled yet: with an empty manifest `count()` is 0 and `draw` returns false, so B4 plays only procedural scenes until you run the script.
**Files (new only):** `DesktopBootArt.kt`, `DesktopBootArtLayout.kt`, test `DesktopBootArtLayoutTest.kt` (7 pure tests), `scripts/boot_art_fetch.py`, `desktopApp/src/main/resources/boot/art/manifest.txt` (header only), `docs/third_party/BOOT_ART_CREDITS.md` (placeholder, the script rewrites it). `HANDOFF.md` appended (it also holds the B2 section). **Deleted:** none.
**Decisions:**
- Manifest line: `file|title|credit|licence|page|focalX|focalY`; only the file is required; `#` lines, blank lines, names with a path and unknown extensions are ignored. Index = position in the manifest, any index wraps.
- Decode: resource bytes -> Skia `Image.makeFromEncoded` on `Dispatchers.IO` -> scaled with a mipmapped surface to the window size x 1.12 (never up) -> `ImageBitmap`. At most 3 live (oldest dropped); a `release` during a running load throws the result away.
- Draw: window cover-fit with a 10% slow zoom towards the focal point (even indices zoom in, odd out), then a light vignette. Returns false when the picture is not loaded.
- Script (Met Open Access, Art Institute of Chicago, Wikimedia Commons only when marked public domain or CC0): landscape only (ratio 1.2 to 2.4), at least 1600 px wide, saved as WebP q88 at most 2048 wide, 2 per search phrase over about 48 themes (instruments, orchestra, dance, theatre, festivals, portraits of musicians, world instruments), near-duplicate check, `contact_sheet.jpg`, credits file. A picture whose file you deleted is added to `rejected.txt` and never fetched again; the manifest focal point is 0.5/0.5 and can be edited by hand.
**Unsure:** nothing was compiled or run, and there was no network: the three APIs were written from memory (Met `search` + `objects/<id>`, AIC `artworks/search` with IIIF `full/1686,`, Commons `generator=search` with `extmetadata`). If one source returns nothing the script prints it and carries on. Skia names to check: `FilterMipmap(FilterMode, MipmapMode)`, `Canvas.drawImageRect(image, src, dst, sampling, paint, strict)`, `Image.toComposeImageBitmap()`. A Commons file might not be a "good" picture even if landscape and PD: that is what the contact sheet is for.
**Exact next step:** B4 (scenes, playlist, settings). Owner: run the script, review the contact sheet, merge the parcels.

## B4 Boot scenes, playlist, settings (NOT compiled, tests NOT run)
**Did:** `DesktopBootScenes` (playlist, exactly the contract), five procedural scenes, the play-mode setting with its rules, and the Settings group. B1 to B4 are now all written.
**Files (new):** `DesktopBootScenes.kt` (also `BootPlaylist`, `BootSceneRef`), `DesktopBootProcedural.kt` (`BootProcedural`, `BootProceduralMath`), `DesktopBootSettings.kt` (`BootPlayMode`, `BootPlayRules`, `DesktopBootSettings`), `DesktopBootSettingsUi.kt`, test `DesktopBootScenesTest.kt` (9 pure tests). **Edited:** `DesktopApp.kt` (3 lines, `// BOOT B4 hook`, a new group "Startup animation" in the Experimental category, right before the Cast group; it is otherwise the `DesktopApp.kt` of `Muses-main`, so merge that one hook if your copy has changed). `HANDOFF.md` appended (also holds B2 and B3). **Deleted:** none.
**Decisions:**
- Playlist per cycle: one procedural scene first (needs no loading, so the first frame is never an empty picture), then two pictures, one procedural, and so on; leftover procedural scenes are appended. With no pictures (empty manifest) it is the five procedural scenes. Scene order of the five: vinyl, waveform landscape, staff and notes, equaliser, colour wash. All draw from `t` only and use `BootPalette`.
- A picture that is not loaded yet draws the dark base (`BootProcedural.drawBase`), never an exception.
- Setting keys `boot_anim_mode` (int code, default 3 = NEVER), `boot_anim_last_day`, `boot_anim_last_boot_minute`, stored through `DesktopPersistence` (it has int but no long, so the day is an epoch day and the boot time epoch minutes).
- "After restart" = the first start after the PC itself restarted. Boot time: Windows reads the start time of the System process (pid 4), Linux `btime` from `/proc/stat`. If that cannot be read (a protected process may hide it) the mode behaves like "Once a day". Two readings within 2 minutes are the same boot.
- UI: one block with the four options as chips and a "Preview animation" button (calls `DesktopBootSession.requestPreview()`); it follows the settings search filter like the other experimental rows. English literals, no string catalogue.
**Unsure (compiler only):** `Brush.sweepGradient(List<Color>, Offset)`, `DrawScope.rotate(angle, pivot) {}` used with an outer `s.` receiver, `drawArc(brush, ...)`, `Optional.flatMap` on `ProcessHandle.info().startInstant()`, `desktopChipColors()` visibility. Look is unchecked on screen; the five scenes are the first thing to tune. Note the `rotate` blocks call `s.draw...` and not the lambda receiver on purpose (same object).
**Deferred:** B5 (native splash, earlier window). Preview from the tray. Scenes tied to themes (instruments, art...) are only the pictures from B3 for now.
**Exact next step:** Owner: run `python scripts/boot_art_fetch.py`, review the contact sheet, merge the four parcels (`Main.kt` from B2, `DesktopApp.kt` from B4, `HANDOFF.md` last), push, send the compile log. Then Settings > Experimental > Startup animation > Always > Preview animation, and send the `boot[` lines of `desktop.log`.

## Open maximized

- Main.kt: the window maximizes once at launch (after the native frame install). Skipped in side panel mode. Not compiled.

## IMG Boot pictures from your folder, random order, drop-down Experimental groups (NOT compiled, tests NOT run)
**Did:** (1) Startup animation can use your own pictures: Settings > Experimental > Startup animation > "Animation pictures" = Built-in (default, the bundled ones) / My images / Both, with "Open images folder" and "Rescan folder". Folder: `%LOCALAPPDATA%\Muses\boot-images`. 10 to 80 pictures are used; with fewer than 10 the built-in ones are used and the status line says so; with more than 80, 80 are drawn at random (first 80 by name when Random order is off). (2) "Random order" switch (on by default): pictures and procedural scenes are shuffled on every run and the first picture never repeats the last run's. (3) Every Experimental group is a drop-down with an Enabled / Disabled tag and a chevron, closed by default; a search opens them.
**Files (new):** `DesktopBootImages.kt` (`BootImageSource`, `BootImageRules`, `BootExif`, `DesktopBootImages`), test `DesktopBootImagesTest.kt` (16 pure tests). **Edited:** `DesktopBootArt.kt`, `DesktopBootArtLayout.kt`, `DesktopBootScenes.kt`, `DesktopBootSettingsUi.kt`, `DesktopBootHost.kt` (2 lines, `// BOOT IMG hook`), `DesktopApp.kt` (`// SETTINGS FOLD hook`: `SettingsGroup` got `foldEnabled`, new `SettingsFoldHeader`, the six Experimental groups pass their state; Startup animation group passes `toggle`). **Deleted:** none.
**Decisions:**
- Formats: JPG/JPEG/JFIF, PNG, WebP, BMP, GIF (first frame), any size or aspect (cover-fit as before). AVIF/HEIC are not decoded by Skia. JPEG EXIF orientation is applied to the user's files (phone photos). Over 64 MB or over 100 megapixels: skipped.
- Flash: decode is capped at 2560 px on the long side, `BootArtLayout.MAX_LIVE` 3 -> 4 and the host prepares current + 3 ahead. A picture that is not decoded yet draws a procedural scene instead of the dark base.
- Each run (start-up and preview) calls `DesktopBootScenes.beginRun()`: re-reads the folder, rebuilds and reshuffles the list, drops pictures decoded for the old list.
- Fold: the drop-down tag follows each feature's own switch (artwork transition mode, earbuds, Muses Web, side panel, startup mode != Never, Cast). The feature's own switch is still the first row inside.
- Settings keys: `boot_art_source` (int), `boot_art_shuffle` (bool).
**Unsure (compiler only):** `Matrix33(vararg Float)` with 9 values, `Canvas.concat(Matrix33)`, `Canvas.scale(Float, Float)`, fully qualified `androidx.compose.animation.AnimatedVisibility` inside a `Column`, `Desktop.getDesktop().open`. Look of the fold header is unchecked on screen.
**Deferred:** a "Choose folder" picker (fixed folder for now), focal point for portrait photos, live thumbnails of the chosen pictures.
**Exact next step:** merge, push, CI. Then drop 10+ pictures into the folder, choose My images, Preview animation, and send the `boot[` lines.

## IMG-2 Nav press: rectangular dark patch (NOT compiled, tests NOT run)
**Did:** holding a click on a top-nav tab showed a slightly rectangular dark area. Cause (read from code, not seen on screen): the nav selector is clipped to a 1 px skin (`DesktopLiquidClip.inflate`), and the clip was a plain rectangle, so the glass shadow in the four corners outside its capsule, stronger while it swells, showed as a rectangle. Now a piece whose clip is a skin (`DesktopLiquidClip.roundsCorners(grow)`, grow <= 2 px) is clipped to a rounded rectangle of its own corner radius. Other pieces keep the rectangle clip. `inflate` is unchanged (its tests still hold).
**Files:** `DesktopLiquidSurface.kt` (`// NAV PRESS FIX hook`), test `DesktopLiquidRegistryTest.kt` (+1). **Deleted:** none.
**Unsure:** unverified on screen; if the patch is still there, the next suspect is the tab's press ripple (`LocalIndication.current` in the nav `Row`, `// LIQUID L4 hook`): set `indication = null` there, the selector already reacts to the press.


## P23 BitChord port 1 (NOT compiled, tests NOT run)
**Done, all 7 steps.**
1. Musixmatch and PaxSenix removed: both files deleted, the 4 `LyricsSource` entries, their `LyricsRepository` branches, the PaxSenix-only bearer helpers in `LyricsHttp.kt`, README credits and comment mentions. Saved names of removed sources are dropped on read (`mapNotNull(lyricsSourceNamed)`; `LyricsSource.ordered` refills an empty order); `lyricsEnabledSources()` also drops unknown names. Repo grep for both names is empty. There was no PaxSenix key field in Settings.
2. Sleep timer: `DesktopSleepFade.kt` (+test), `DesktopSleepTimer.startCustom(5..720)` (never throws), `DesktopSleepDriver.kt` replaces the 1 s poll (100 ms ticks only in the last ~31 s; pause at expiry, wait for it, restore user volume x ducking). Custom slider and "Start for 1 h 30 min" row in `DesktopSongMenuUi.kt`.
3. Motion ported to `sharedUi/.../ui/player/` (+2 tests); `TransportRow`/`TransportGlyph` use the expanded play/pause and the skip bounce with press disc; reduce-animation turns it off. `PlayerPlayPauseMotion` ported, not wired (mini-player morph).
4. `app:top-picks` and `app:radio` in `known`, shown by default even when "show new shelves" is off (+3 tests).
5. `LyricsAnchor` (TOP default), `LyricsAnchorMath.kt` (+test), `lyricsAnchor` in `PlayerSettingsSource`/`DesktopPlayerSettings` (key `lyrics_anchor`), chip row `DesktopLyricsAnchorUi.kt`.
6. Top Picks: model `data/model/TopPicks.kt`, `data/TopPicks.kt` (ported), NEW `data/TopPicksYt.kt` (artist landing with Mix/Shuffle `WatchTarget`s, `watchQueue`, `mixedForYou`), one hook `Innertube.nextPlaylist`. Desktop glue `DesktopTopPicks.kt`; hook `// TOP PICKS P23 hook` x2 in DesktopApp Home (shelves put on top before the section manager; a station tap queues via `TopPicks.queue` and `playSongs`).
7. Radio: `TopPicks.radioStations()` = up to 8 top-ranked artists, each with their page's Mix button queue (the same queue the Top Picks artist cards use). Shelf `app:radio`. No bottom-bar tab.
**Files:** see `Muses-P23.zip`. **Deleted:** `shared/src/jvmSharedMain/kotlin/com/music/muses/data/lyrics/Musixmatch.kt`, `.../PaxSenix.kt`.
**Decisions:** (a) `PlayerLyrics.kt` touched 6 lines inside the named range, not 2: the two calls, the on-screen branch (`offset + anchorOffset`), the effect key and one settings line; without them CENTER only applies after a seek. TOP adds 0. (b) A track change mid-fade restores volume and the next tick fades again; seeking does not move the deadline. (c) `TopPicksShelf.kt` NOT ported: it needs ~25 BitChord-only components and strings plus Apple-style clip and emblem art. Cards are ordinary Home cards instead (same row, hover, scroll as other shelves). (d) No Apple photo or clip lookups at all (legal clean-up): faces are YouTube's own artist thumbnails off pages already fetched. (e) The Mixed for you page is read with `InnertubeParser.parseLibraryItems` (same two-row cards).
**Deferred:** "After this track" has no fade; a volume-slider move mid-fade is overridden within 100 ms. Mood cards and stations without a mix cover have no art (placeholder). The row is rebuilt each time Home loads (the `Stored` cache and the app's own Replay chart `LocalTaste` are not used); `history()` is fetched twice per build (Top Picks and Radio). Station failure on tap is silent. Release cards open their album page as before.
**Manual check (Windows):** signed in, Home shows Top Picks and Radio on top; tap a station and it queues; hide Radio in Customise Home and it disappears; sign out and Home still loads.

## P24 BitChord port 2 (NOT compiled, tests NOT run)
**Done, all 6 steps.** Apply after P23 (the P24 zip carries P23's edits in `DesktopApp.kt` and `Innertube.kt`).
1. Data layer: `data/spotify/SpotifyLibrary.kt`, `SpotifyImporter.kt` + `SpotifyLibraryTest.kt`, package renamed, `SPOTIFY_PAGE_PREFIX` kept. Nothing needed fixing by reading (`Http.client`, `TrackMatcher`, `SearchResult.Track` all match); a compile may still find something.
2. Auth: `DesktopSpotifyAuth.kt` on `DesktopSpotifyToken.accessToken()/clientToken()`, installed by one line in `Main.kt`. No cookie or an expired token gives "Sign in with your Spotify cookie", never a crash.
3. UI: `DesktopSpotifyLibraryUi.kt` (playlists + Liked Songs, playlist page, bounded matcher of 4, cancelled on leaving the page, language chips, default no filter), `DesktopSpotifyRows.kt` (pure row rules + session match cache, found matches only), wired to the Library's `onImportSpotifyPlaylist` (hooks `// SPOTIFY P24 hook` in `DesktopApp.kt`). Rows queue through `playSongs` with `PlaybackSourceType.BROWSE`. Cookie paste/clear: the existing Spotify Canvas setup dialog is reused (button on the sign-in message; "Forget my Spotify cookie" on the list), no new Settings row.
4. Check A (search): live results already used the cookie-free `searchTypeahead`. The full search sent the cookie and so did every other `search()` caller (the new Spotify matcher, autoplay, source lookups), recording them in YouTube history. Now `Innertube.search`, `YtMusicRepository.searchPage/search`, `DesktopSearchClient/SourceRegistry/MusicSources.search` take `anonymous` (default true); only `DesktopApp.search()` (Enter or tapping a suggestion) passes false. Voice search stays anonymous. `searchSuggestions` (the typeahead text list) still sends the cookie on purpose, so history suggestions work; the cookie-free option is one line if you prefer.
5. Check B: new `DesktopNetGuard.kt` + tests. (a) addon stream URLs checked in `DesktopAddonSource.stream` (loopback, 10/8, 172.16/12, 192.168/16, link-local, fc00::/7, mapped IPv4); (b) `DesktopRangeStream` no longer lets the JDK follow redirects (it forwarded every header to the new host): it follows by hand, checks each hop, drops credential headers on a host change or https-to-http; (c) shared `Http` already sends WebDAV auth only to the configured host (OkHttp also drops it on a cross-host redirect), pinned by a test; (d) `redact` (BitChord's rules + `sp_dc`, `Client-Token`) applied to `DesktopTrackLog` and, through a new `TrackLog.redactor` hook, to the held lines Copy Log exports. Decision written down: the addon base URL typed in Settings is trusted (localhost/LAN fine), and a returned URL on that same origin is allowed too; everything else returned must be public.
   **Storage (not changed):** `sp_dc`, the Discord token and addon configs (base URLs, which can carry a token in the path) are plain text in `java.util.prefs` (Windows registry, `HKCU\Software\JavaSoft\Prefs\com\music\muses\desktop`), chunked, not protected.
   **Limits:** the name is resolved here and again by the player (DNS rebinding not caught); FFmpeg opened URLs follow their own redirects.
6. Check C (Discord): fixed two clear bugs in `DesktopDiscordRpc.kt`: the local client was only searched for when the Integrations dialog opened, so a Discord restart was never reconnected (now retried every 15 s while enabled and playing, presence re-sent); a presence lost to a dead socket was not re-sent (`lastKey` reset); plus the status is cleared by a shutdown hook. Pause clears, disabled sends nothing (already right). Sign-out: removing the last Google account calls `DesktopDiscordRpc.signOut()`, clears the Spotify cookie and match cache (hook in `onRemoveAccount`; removing one of several accounts leaves both alone).
**Deferred:** a seek while playing does not move the presence's timeline (key lacks `state.seeks`; adding it risks Discord's rate limit, wants a debounce). Changing status/activity type mid-track applies from the next track. The Integrations dialog connects to the local client even when disabled (nothing is sent). Confirm raw https `large_image` over IPC on a real client. Tracks matched with a language use the importer's simpler matcher (no duration/album).
**Windows manual test:** Spotify: no cookie shows the message; paste cookie, playlists and Liked Songs list, rows resolve and play. Search: type (no history entry), press Enter (entry appears). Discord running: track change updates, pause clears, quit Discord then restart it, within ~15 s the next state change brings the presence back; quit Muses clears it. Remove the only Google account: Discord signs out, Spotify cookie gone.
**Exact next step: none (P24 complete).**

## W1 Wake detector core (NOT compiled, tests NOT run)
**Did:** the pure-maths wake word matcher, API exactly as in `prompts/wake/CONTRACT.md` (W1 section). All five steps.
- `DesktopWakeFeatures.kt`: `WakeFeatures.mfcc` (25 ms Hamming, 10 ms hop, FFT 512, 26 mel 100-7600 Hz, orthonormal DCT, c1..c12, clip mean removed). Tables built once and read-only, so thread-safe. Extra internals: `WakeFrameExtractor` (one frame, own scratch), `WakeFeatures.subtractMean(frames, use)`.
- `DesktopWakeGate.kt`: `WakeGate` (3x floor, absolute minimum 80 RMS, floor falls fast and rises slowly, 200 ms hangover). Extra: `reset()`.
- `DesktopWakeDtw.kt`: `distance` (band 30 percent, never narrower than the length difference) and `subsequence` (free start and end). Both divide by path length. `WakeDtw.NO_MATCH` = `Float.MAX_VALUE`.
- `DesktopWakeModel.kt`: `WakeTemplate`, `WakeModel`, `WakeMatch`. `DesktopWakeDetector.kt`: `WakeHit`, `WakeScanner`, `WakeDetector`.
- Test: `DesktopWakeDetectorTest.kt` (features, gate, DTW, detector, synthetic audio only, 20 tests).
**Files:** the 5 above + the test, all new. Nothing existing touched except this `HANDOFF.md`.
**Deleted:** none.
**Decisions:** (a) Pre-emphasis is inside each frame, so a frame never depends on the one before it and chunk size cannot change results. (b) The live window is mean-normalised over its speech-like frames only (templates are normalised over their whole clip, so W2 should trim silence from takes). (c) `subsequence` rejects a path whose stretch of window is under 65 percent or over 170 percent of the template (false-alarm guard). (d) Checks need the gate open and at least the shortest template's frames in the window; two good checks in a row, 150-frame cooldown, a skipped or bad check resets the streak. (e) `feed` handles the whole chunk and returns only the first hit, so W2 should feed 20 to 100 ms chunks. (f) A hit can come a little BEFORE the last syllable ends (about 0.1 to 0.2 s early in my checks); `WakeTail` keeps recording from the same line, so nothing is lost. `endSampleIndex` is the end of the best-matching window frame, not the end of the word.
**Checked without a compiler:** I re-implemented the maths in Python (same algorithm) to pick the test threshold: on the synthetic word, matches (0.8x, 1.0x, 1.2x speed) cost about 3.5 to 4.8, a different sweep or noise 11 or more; test threshold is 7. The FFT was compared with numpy. Real voices will need W2's calibration; these numbers say nothing about real speech.
**Unsure (compiler only):** `arrayOf(*a, *b, *c)` on `Array<FloatArray>` in the test, `minOf`/`maxOf` lambdas, smart cast after `assertNotNull(x, message)`.
**Exact next step:** merge Muses-W1, W2, W3 (round 1), then W4 and W5 (round 2), push, let CI compile and run `DesktopWakeDetectorTest`. If a test threshold is off, change `THRESHOLD` in the test, not the detector.

## W2 Wake runtime (NOT compiled, tests NOT run)
**Did:** everything between the microphone and a `WakeFire`, no UI, API as in `prompts/wake/CONTRACT.md` (W2 section). All 4 steps.
- `DesktopWakeSettings.kt`: `DesktopWakeSettings` (keys `wake_*`), `DesktopWakeStats` (int counters), `WakePlayingMode`, `WakeCounts`. Setters for enabled and model call `DesktopWakeRuntime.refresh()`.
- `DesktopWakeModelStore.kt`: `WakeModelStore` (version byte 1, templates, base threshold, aliases; temp file then replace; bad file = null). `setModel(null)` deletes it.
- `DesktopWakeCalibration.kt`: `thresholdFor`, `buildModel` (leave-one-out, x1.15, floor 1.0), extra `withAliases(model, aliases)` for W5 after W4's `learnWakeAliases`.
- `DesktopWakeEnrollment.kt`: `WakeEnrollment`, `WakeTakeResult`, `WakeEndpoint` (stop rule), `WakeMonitoredLine`. Extra `judge(clip)` so tests need no line.
- `DesktopWakeListener.kt`: `DesktopWakeListener`, `WakeTail`, `WakeFire`, `WakeListenerConfig`, `WakeListenerMath`, `WakeRing`.
- `DesktopWakeRuntime.kt`: `refresh()`, `stop()`, `isPlaying`.
- Tests (new): `DesktopWakeEnrollmentTest`, `DesktopWakeStoreTest`, `DesktopWakeListenerTest`.
**Files:** the 6 above + 3 tests, all new. Nothing existing touched.
**Deleted:** none.
**Decisions:** (a) `WakeTail`/`WakeFire` live in the listener file. (b) Takes are re-trimmed tight (60 ms pad) before judging; "too quiet" = peak under 4000 after the recorder's gain (max 4x), or a silent mic. A mic failure gives `Rejected("microphone problem")`. (c) "Too different" = mean distance to accepted takes over 2x their mean pairwise distance (spread floor 0.5), only from the 3rd take. (d) Stop rule: speech level = max(150 RMS, 3x floor); floor starts at 50 and follows the quietest chunk, rising 5 percent per chunk. (e) The first `tail.record` assumes speech was just heard (so 900 ms of quiet ends it); later calls wait for speech, giving up after 4 s. (f) `preRoll` ends at the end of the chunk holding the hit (up to 100 ms after it). (g) The listener does not read while a fire is out (waits for `release()`, 90 s safety), then resets the scanner, clears the ring and flushes the line. (h) Stats `recordFired` is NOT called here: W4 does it. (i) Base threshold comes from take-vs-take DTW; live `subsequence` costs may sit higher, so sensitivity is the knob. Counters in Settings will show if the base is off.
**Unsure (compiler only):** `smart cast after assertNotNull`, `ensureActive()` inside `withContext`, lambda-typed constructor defaults in `DesktopWakeListener`, per-chunk resampling edge effects at non-16 kHz rates (tiny, untested on a real mic).
**Needs after merge:** `controller.onWake(fire)` in `DesktopWakeRuntime.handleFire` compiles only once W4 is merged. Someone must call `DesktopWakeRuntime.refresh()` at start (W4 adds it to the controller's `start()`/`refresh()`).
**Exact next step:** merge Muses-W1, W2, W3, then do W4 and W5.

## W3 Wake text side (NOT compiled, tests NOT run)
**Did:** all text logic for the wake word, API exactly as in `prompts/wake/CONTRACT.md` (W3 section). All 4 steps.
- `DesktopWakeAliases.kt`: `WakeAliasLearner.learn` plus shared `WakeWords` (normalise, stem, edit distance, `same`, `sameSequence`).
- `DesktopWakeVerifier.kt`: `WakeVerdict`, `WakeVerifier.verify`.
- `DesktopWakePresets.kt`: `WakePreset` (@Serializable), `DesktopWakePresets` (key `wake_presets`), pure `WakePresetJson` (encode, decode, upserted, removed, MAX 30). Extra: `DesktopWakePresets.newId()` for W5.
- `DesktopWakePresetMatcher.kt`: `WakePresetMatcher.match`, `WakePresetValidation.trigger/command`.
- Test (new): `DesktopWakeTextTest.kt` (19 tests, pure text, no storage).
**Files:** the 4 above + the test, all new. Nothing existing touched.
**Deleted:** none.
**Decisions:** (a) Word match = equal, or same stem ("daddys", "daddies" both become "daddy"), or both over 4 letters and one edit apart, or same phonetic key (2+ chars). (b) `learn`: keeps the most common word count (max 4; a tie goes to the longer), ignores shorter transcripts, so a lone "muses" is dropped when most takes are two words. (c) Verifier tries alias length, then one fewer and one more as a joined string ("heymuses"); one opening filler (um, uh, hmm, okay, ok, so) may come first. `rest` keeps apostrophes ("don't"), other punctuation is gone. (d) Presets ignore the fillers please, now, okay, ok, hey anywhere, in triggers too; longest trigger (words, then letters) wins. (e) Trigger validation uses the filler-free words for the 2-word or 6-letter rule. (f) `WakePresetJson.decode` drops rows with a blank id, trigger or command and duplicate ids. (g) `DesktopWakePresets` itself is untested (needs real `DesktopPersistence`).
**Unsure (compiler only):** `json.decodeFromString<List<WakePreset>>` import, `@Serializable` on an `internal data class`, `return` inside a `return try {}` expression in `learn` and `verify`. Test assumptions about the command parser: "daddy's home", "housewarming" and "blah blah blah" parse to Unknown; "next song" and "play bad guy" do not.
**Exact next step:** merge Muses-W1, W2, W3, then do W4 and W5.

## W4 Wake flow in controller (NOT compiled, tests NOT run)
**Did:** the wake word flow inside the voice controller, as in `prompts/wake/CONTRACT.md` ("Flow after a hit"). All 4 steps except the playing flag (see Deferred).
- `DesktopWakeSession.kt` (new): `WakeDecision` (Rejected, NeedMore, Preset, Normal), `WakeSession.joinClips`, `decide`, `decideRest`, `padForRecognizer`.
- `DesktopVoiceController.kt` (changed, 120 added lines, nothing removed, every change marked `// WAKE W4 hook`): `onWake(fire)`, private `runWake`, `learnWakeAliases(takes)`, two defaulted constructor params `wakeAliases` and `wakePresets` (last in the list, so existing call sites and tests compile unchanged), constants `WAKE_END_SILENCE_MILLIS` 900 and `WAKE_MORE_MILLIS` 6000, one line each in `refresh()` and `stop()` calling `DesktopWakeRuntime`.
- Test (new): `DesktopWakeSessionTest.kt` (own fake rig; existing tests untouched).
**Files:** `DesktopWakeSession.kt`, `DesktopVoiceController.kt` (whole file, it replaces the old one), `DesktopWakeSessionTest.kt`.
**Deleted:** none.
**Decisions:** (a) Flow: fired counted, duck, Listening (no tick), record 12 s / 900 ms, un-duck, `joinClips`, Thinking, transcribe, `decide`. Rejected: counted, back to Idle with no Done or Failed. NeedMore: tick, duck, record 6 s, `decideRest`, a blank result goes idle silently. Preset: verified counted, parsed with the normal parser, silent = tick then Idle (but if the command is Unknown or returns choices the overlay is shown). Normal: verified counted, same path as the hotkey. (b) The overlay can flash "Listening" and "Thinking" before a reject or silent preset, because the state must show while the owner talks. (c) The tail is released before the command runs, and again in `finally`. On a recognizer failure it is released only after the error message (about 3 s), so the listener is paused that long. (d) A failed tail recording falls back to the pre-roll alone. (e) `learnWakeAliases` pads each take with 300 ms of silence before transcribing and skips failures. (f) `refresh()` calls `DesktopWakeRuntime.refresh()` first, so a voice switch change starts or stops wake. (g) Wake counters are the real `DesktopWakeStats`; tests compare before and after.
**Deferred:** `DesktopWakeRuntime.isPlaying` is NOT set: playing state is local to `DesktopApp.kt` (no global flag in `DesktopPlayback*.kt`), and W4 may not edit it. W5's hook (or a one-line addition in the existing `DesktopApp.kt` voice setup near `DesktopVoiceRuntime.controller.value = voiceController`) should set `DesktopWakeRuntime.isPlaying = { <current playing state> }`; until then STRICTER and OFF act as if nothing is playing. Also the NeedMore tick is played while the microphone line is open, so the tick may be recorded; it is a short beep and the recognizer should ignore it.
**Unsure (compiler only):** `return fire.tail.release()` in a `Unit` function, `return` from `getOrElse` lambdas, the `duck` lambda assigning a captured `var`, `when (val d = decision)` with object and class branches.
**Exact next step:** merge Muses-W1 to W4 (W4's controller replaces the old file), then run W5, push, and let CI compile. Send compile errors in one small fix prompt.

## W5 Wake settings UI (NOT compiled, tests NOT run)
**Did:** all 4 steps. The "Wake word (experimental)" group in Settings > Experimental, after Cast, folded like the others.
- Rows (only while the switch is on): status line (voice off / not set up / ready, with whether the speech check is on), Set up or Re-train, Remove (asks "Yes, remove it" first), name field, sensitivity slider (saved when you let go), While music plays chips (Same / Stricter / Off) with a one-line detail, counters block (Heard / Verified / Rejected / "I said it and nothing happened" button / Reset / one explaining line), phrase list (switch, Edit, Delete) and Add phrase dialog (Trigger, Command text, Silent switch, W3 messages under the fields, Save disabled until both pass, 30 max).
- Enroll dialog: name, then "Say it now" x 6 with take n of 6, a progress bar and the plain-words rejection, retry freely, Start over, then "Learning how I hear it..." (`learnWakeAliases`), `WakeCalibration.withAliases`, `setPhraseLabel`, `setModel`, `clear()`. No controller or no speech model = no aliases and the last screen says the speech check is off.
**Files:** new `DesktopWakeSettingsUi.kt`, test `DesktopWakeSettingsUiTest.kt` (17 pure tests); changed `DesktopApp.kt` (8 lines, 3 hooks marked `// WAKE W5 hook`; it is the `DesktopApp.kt` of `Muses-main`, so merge just those lines if yours changed). **Deleted:** none.
**Decisions:** (a) The listener is paused while the dialog is open (`DesktopWakeRuntime.stop()` before each take) and resumed on leaving it, otherwise it would fire on every take. (b) **Bug found in W2:** `WakeEnrollment.build()` makes a model that shares its arrays with the kept takes, and `clear()` zero-fills them, which would blank the live templates. W5 copies the model (`WakeSettingsLogic.detach`) before `setModel` and `clear()`; a test pins it. Better fixed in `WakeCalibration.buildModel` later (copy there). (c) Closing the dialog while a take is recording clears when the take returns (at most 3 s). (d) `playlistNames` is an optional third parameter of `DesktopWakeSettingsRows` (default empty): the settings screen has no library, so a command naming a playlist is validated without names. (e) `DesktopWakeRuntime.isPlaying` is now set in `DesktopApp.kt` next to `DesktopVoiceRuntime.controller.value = voiceController` (the item W4 deferred): `{ playbackEngine.state.value.isPlaying }`. STRICTER and OFF work from this.
**Unsure (compiler only):** `when (result)` on `WakeTakeResult.Accepted` (an object) next to `is Rejected`, local `fun`s that write delegated `var`s inside `AlertDialog`'s composable, `LinearProgressIndicator()` with no progress, `supportingText` on `OutlinedTextField`, `playbackEngine` (a local `lateinit var`) captured in a lambda. Test assumption: `"blah blah blah"` is Unknown and `"next song"` is not, as in W3.
**Deferred:** a playlist picker for the command field, testing a preset by voice from Settings, showing the model's base threshold.
**Exact next step:** merge W1 to W5 (`HANDOFF_W2..W5_section.md` into `HANDOFF.md`), push, CI. Send the compile errors in one small fix prompt. Then on Windows: Voice commands on, Wake word on, Set up, say it, watch the counters.

## X1 Wake follow-up: pick a song for a phrase, tray mute (NOT compiled, tests NOT run)
**Asked for:** (1) in Settings > Wake word phrases, choose the exact song from search or a playlist so the phrase never shows "Did you mean...?"; (2) a tray menu line under Side panel mode to mute and unmute the wake word listening.
**Did:**
- `WakePreset` has 4 new optional fields (`songId`, `songTitle`, `songArtist`, `songThumb`); old saved presets load unchanged. A pinned preset keeps a readable `command` ("play X by Y") for display only.
- Add / Edit phrase dialog: "Pick a song" opens a picker with two tabs: Search (same search as the app, results as you type after 2 letters) and Playlists (local first, then the account's; tap one to see its songs). Tapping a song pins it. "Change song" and "Type a command instead" are there. No typed command is checked while a song is pinned.
- Controller (`DesktopVoiceController`, preset branch): a pinned preset calls `actions.playSong` with that exact song. Silent: a tick only. Loud: overlay "Playing ...". Typed-command presets run as before.
- Mute: `DesktopWakeSettings.muted` (saved as `wake_muted`), `setMuted`, `toggleMuted`; `DesktopWakeRuntime.shouldRun(..., muted = false)` stops the listener while muted. Tray: "Mute wake word" / "Unmute wake word" under the side panel entries, shown only while the wake word is on and set up. Settings status block has a Mute / Unmute button and says "Muted".
**Files:** new `DesktopWakeSongPick.kt`, `DesktopWakeSongPickerUi.kt`; changed `DesktopWakePresets.kt`, `DesktopVoiceController.kt`, `DesktopWakeSettings.kt`, `DesktopWakeRuntime.kt`, `DesktopTrayMenu.kt`, `DesktopWakeSettingsUi.kt`, `DesktopApp.kt` (+1 line: `DesktopWakePickSources.accountPlaylists = { currentVoiceUserPlaylists() }`, marked `// WAKE X1 hook`); tests: new `DesktopWakeSongPickTest.kt` (14), 2 added to `DesktopWakeSessionTest.kt`.
**Decisions:** mute is saved, so a restart does not start listening by surprise; the tray line is hidden when there is nothing to mute. The picker lists the account's playlists from the app's loaded library (empty until the library has loaded) and fetches only the first page of one.
**Unsure (compiler only):** `LazyColumn` with `items(..., key = ...)` and `clickable` rows inside `AlertDialog`; early `return` inside `synchronized` in `setWakeMute` (copied from `setEdgePanel`); `DesktopWakeSettings` now calls `DesktopTrayMenu` from its `init` block.
**Not done:** the false-positive tuning from the earlier chat (wider sensitivity range, cap on the base threshold, stricter match) is still open.
**Exact next step:** merge, push, CI, then on Windows: add a phrase, Pick a song, say it; tray right-click should show Mute wake word under Side panel mode.

## X2 Wake flow: one listen, one think (NOT compiled, tests NOT run)
**Bug:** after the wake word the overlay showed Listening, then Thinking, then (when nothing followed the wake word, or the owner paused) a beep and Listening again. Two jumps, and it was unclear when to speak.
**Cause:** the first `tail.record` treated the wake word as already-heard speech, so 900 ms of quiet right after it ended the recording; the controller then transcribed (Thinking), saw "wake word only", ticked and listened a second time.
**Fix:** `LineTail.record` (first call) no longer takes speech as heard and ignores the first 300 ms (`TAIL_WARMUP_MILLIS`, the fading wake word). It waits for the command (up to the existing 4 s `NO_SPEECH_GRACE_MILLIS`), then ends 900 ms after the command stops. So "hey muses next song" in one breath, and "hey muses" ... pause ... "next song", are both a single Listening, then a single Thinking, then the result. The controller's second listen and its beep are removed (`WAKE_MORE_MILLIS` deleted); a wake word with no command after the 4 s just ends quietly.
**Files:** `DesktopWakeListener.kt`, `DesktopVoiceController.kt` (includes the X1 preset change), tests `DesktopWakeListenerTest.kt` (first test's audio changed, 2 new), `DesktopWakeSessionTest.kt` (the old "listens once more" test now asserts one record, no tick, quiet end).
**Unsure:** whether 4 s is long enough to wait for a command after the wake word (one constant to change), and whether a very short command spoken inside the first 300 ms after the hit is still caught (it should be, since the recording keeps all audio and only the stop decision ignores that window).
**Exact next step:** merge X1 then X2, CI, then on Windows say "hey muses" alone, then "hey muses next song", then "hey muses" + 2 s pause + "next song": each should show Listening once, Thinking once, no beep.

## X3 Wake flow: strip the wake word even with no learned spoken form (NOT compiled, tests NOT run)
**Bug seen:** overlay "Hey Javis Protocol Broken Heart" then "Didn't catch that", with the phrase "Protocol broken heart" saved. The whole sentence was treated as the command, so the phrase never matched.
**Cause found in code:** `WakeVerifier.verify` returned the whole transcript untouched whenever the wake model had no aliases (no learned spoken form). That happens if `learnWakeAliases` came back empty at enrollment. Reading the code, that needs the speech program or model missing at that moment, or the recogniser returning blank text for the short takes; the owner says Voice commands and the speech model were ready, so the exact reason is NOT confirmed. The model file does save and load aliases, and nothing else was found that drops them.
**Fix:** `verify(heard, aliases, fallbackLabel)`: with no aliases it still takes the owner's typed wake name (`phraseLabel`) off the front when it matches (same fuzzy word match as aliases, so "Javis" matches "Jarvis"; an opening um/uh/okay is skipped). If the text does not start with the name it is left unchanged. Nothing is rejected in this state (still no speech check). `WakeSession.decide` and the controller (`wakeLabel` constructor param, default `DesktopWakeSettings.phraseLabel`) pass the name through. With aliases present nothing changes.
**Files:** `DesktopWakeVerifier.kt`, `DesktopWakeSession.kt`, `DesktopVoiceController.kt` (includes X1 and X2), tests: new `DesktopWakeLabelFallbackTest.kt` (7), `DesktopWakeSessionTest.kt` (Rig passes `wakeLabel = { "" }`).
**Unsure:** only helps if the typed name is what the owner says (a name that differs from the spoken one is not stripped). False alarms are still not filtered in this state; only Re-train with a working speech check does that.
**Exact next step:** merge X1, X2, X3 in order, CI. Then in Settings read the wake word status line: "speech check is on" or "off". If off after a fresh Re-train with Voice commands ready, send me that, because then the takes are coming back blank from the recogniser and enrollment needs a different way to learn the spoken form.

## Fixes round (not compiled)
- Podcast rows (musicMultiRowListItemRenderer) now parsed.
- Narrow top bar: search field replaces nav tabs while open.
- Side panel player forced edge-to-edge (sidePanelPlayer).
- Still open: offline art and lyrics for downloads, preloading/caching tabs and Home, scroll smoothness.
- Recents and History now refresh live (30 s focused, 90 s otherwise, and on focus). Not compiled.

## DL1 Desktop lyrics, experimental (NOT compiled by Gradle, project tests NOT run)
### Did
Lyrics on the Windows wallpaper layer: five styles, genre-based Auto, pronunciation, tray submenu, Experimental settings group. Off by default.
### Files
New: `DesktopDeskLyrics{,Model,Render,Scene,Genre,Windows,SettingsUi}.kt`, `DesktopDeskLyricsTest.kt`, `resources/desklyrics/`. Edited (`// DESKLYRICS DL1 hook`): `DesktopApp.kt`, `DesktopTrayMenu.kt`, `DesktopAwtTray.kt`, `NOTICE.md`. Lyrics code untouched.
### Deleted
None.
### Decisions
Drawn with Java2D into layered windows (no new library). No per-song genre exists in the app, so Auto asks iTunes (switchable). Primary monitor only. Background vocals and duet sides not drawn.
### Deferred
Multi-monitor. Real Windows testing (24H2 and older).
### Exact next step
Push, send CI `e: ` lines. Then on 24H2: icons stay above the text, clicks pass through, Explorer restart reattaches, 150 % scaling, fullscreen pauses.

## DL2 Compile fix in Developer mode (NOT compiled)
### Did
`DesktopDevMode.kt` line 76 named `DesktopWakeModelStore`; the object is `WakeModelStore`. One name changed. It was in the repo before DL1.
### Files
`DesktopDevMode.kt`, `HANDOFF.md`. Deleted: none.
### Exact next step
Push again; send any new `e: ` lines.

## DL3 Desktop lyrics not visible (NOT compiled by Gradle, project tests NOT run)
### Did
On Windows build 26300 a layered child of Progman is never painted, above or below the icon view. A layered top-level window is. The panes are now top-level click-through windows kept just above Progman.
### Files
`DesktopDeskLyricsWindows.kt`, `DesktopDeskLyricsSettingsUi.kt`, `HANDOFF.md`. Deleted: none.
### Decisions
Lyrics now draw over desktop icons instead of behind them. Cover detection ignores windows below the desktop.
### Exact next step
Push, then on the laptop check: lyrics visible, Win+D keeps them, clicks pass through, apps stay above.

## DL4 Lyrics drag, black backdrop, microphone report (NOT compiled by Gradle, project tests NOT run)
### Did
Ctrl+Alt+drag moves the lyrics; each style and side keeps its own spot, with a reset button. Lyrics windows are disabled, window ghosting is off and the thread wakes on messages (suspected fix for the black backdrop after minimize, not reproduced). Microphone opening tries every capture device and logs why all failed.
### Files
`DesktopDeskLyrics{,Scene,SettingsUi,Windows}.kt`, `DesktopVoiceRecorder.kt`, `HANDOFF.md`. Deleted: none.
### Exact next step
Push, test minimize and dragging; if the mic still fails send the `mic:` line from desktop.log.

## DL5 New lyric styles, part 1 of 2 (NOT compiled by Gradle)
### Did
Soft focus and Magazine, with faint gone and coming lines, reading under each word, rose-red love words (Magazine) and a "Larger pronunciation" switch (settings and tray). Magazine is smaller than the mock-up (3.7 %, big word 1.6x).
The lyric files and `DesktopDeskLyricsTest` were compiled alone with kotlinc 2.2.0: 10 tests pass, frames rendered on the wallpaper. Settings UI and tray edits NOT compiled.
### Files
New: `DesktopDeskLyrics{Column,Keywords}.kt`, 4 fonts and 2 licences in `resources/desklyrics/`, `docs/plans/DL5-*`. Edited: `DesktopDeskLyrics{,Model,Render,Scene,SettingsUi}.kt`, the test, `NOTICE.md`.
### Deleted
None.
### Decisions
Big word = longest, the later one on a tie. "heart" and "dil" are not keywords (too frequent). Auto does not pick the new styles. Backdrop unchanged.
### Deferred
Text messages, Window lights. Real Windows check.
### Exact next step
DL5 part 2: read `docs/plans/DL5-part2.md`.

## DL5 New lyric styles, part 2 of 2 (NOT compiled by Gradle)
### Did
Text messages (two sung bubbles, the current one, typing dots that pop into the next bubble on its side) and Window lights (92-column window grid, small warm gone and cool coming lines, rose-red love words).
The lyric files and `DesktopDeskLyricsTest` were compiled alone with kotlinc 2.2.0: 14 tests pass, frames rendered on the mock-up wallpaper. The older styles (`AUTO` aside) render pixel-identical to part 1 on one mid-line frame each, left, right and alternate. The one-line change in `DesktopDeskLyrics.kt` was NOT compiled. Nothing was run on Windows.
### Files
New: `DesktopDeskLyrics{Chat,Lights}.kt`. Edited: `DesktopDeskLyrics{,Column,Keywords,Model,Render,Scene}.kt`, the test, `HANDOFF.md`.
### Deleted
None.
### Decisions
Text messages: the dots stay at a fixed height and older bubbles move up. Readings are 1.2 % as in the mock-up (spec says 1.4 %). Position "Alternate" splits one chat: grey on the left of the screen, blue on the right. The dots' wave follows the song, so it holds still when paused; with reduced motion it is off. Very long lines can leave room for only one older bubble.
Window lights: right side is right-aligned. Reduced motion lights a whole word at once. Gone and coming lines shrink, or are left out, beside a very long line. A small soft edge sits behind them only.
Auto does not pick either style. Backdrop unchanged.
### Deferred
Real Windows check (fonts for non-Latin scripts, frame cost, animation smoothness).
### Exact next step
Build the desktop app on Windows, then pick each new style from the tray and try left, right, pause, seek and Reduce animations.

### Owner's report (26 Dec 2026)
DL5 is built, tested on Windows and working, both parts, all styles. The "NOT compiled" and "Real Windows check" notes above for DL1 to DL5 are history.

## DL6 Comic styles and Ctrl+Alt+scroll resize (NOT compiled by Gradle, NOT run on Windows)
### Did
Comic bubbles, Animated text bubbles (the lab's "Text bubbles", renamed) and Verse captions, ported from `Muses_comic_lyrics_lab.html`. Water is dropped. Ctrl+Alt+scroll resizes any style, 50 to 200 %, 6 % a notch; in Alternate each side keeps its own size and spot.
Compiled with kotlinc 2.2.0 against stand-ins for the rest of the app: the desktop lyrics files (controller and Windows code included) build, 18 tests pass, and 140 frames of the older styles at default size are pixel-identical to before. New styles checked in rendered frames only. Settings UI (two strings changed) not compiled.
### Files
New: `DesktopDeskLyricsComic.kt`, Bangers and Comic Neue fonts with licences in `resources/desklyrics/`. Edited: `DesktopDeskLyrics{,Model,Scene,Column,Windows,SettingsUi}.kt`, the test, `NOTICE.md`, `HANDOFF.md`. Lyric fetching, timing and pronunciation code untouched.
### Deleted
None.
### Decisions
Resize re-lays the text out (sharp), about the side's outer edge. Below 100 % the window keeps its size. A column enlarged past 100 % may reach into the clock area.
The wheel needs a low-level mouse hook because the panes are click-through. It exists only while Ctrl+Alt are held, on its own thread, and swallows the wheel only over lyrics on the bare desktop, so desktop icons do not zoom.
Comic styles have no dark backdrop. Letters bounce one by one only in Latin, Greek and Cyrillic; other scripts move word by word so joined letters stay whole. Pronunciation shows as a smaller row under the line.
Verse captions in Alternate scatter round the screen as in the lab, in two overlapping panes (left and right of the middle). Reflection is centred, so it has one size and spot. Auto does not pick the new styles.
The lab's frame-rate and sync sliders were not ported (fixed at 11 fps for the bubbles and captions).
### Deferred
Frame cost on the laptop: in a one-core sandbox Verse captions took about 15 to 20 ms a frame at 100 % and 50 ms at 200 %.
### Exact next step
Build on Windows. For each new style try Left, Right and Alternate; drag and Ctrl+Alt+scroll each side; scroll over empty desktop (icons should zoom as usual with Ctrl); pause, seek, Reduce animations.

## PLAYER MOTION + KARAOKE BUTTON (not compiled)
- PlayerExtras.kt: karaoke button hook, menu anchor, skip direction, Modifier.trackChange.
- LandscapePlayer.kt: panes slide; with lyrics/queue up, credits, seek and transport dock under the sleeve.
- NowPlayingScreen.kt: those three are shared lambdas now.
- DesktopSongMenuUi.kt: player "…" menu hangs under the button, pops in, neutral styling.
- Not done: menu close animation, portrait layout.
- Pill to full screen: DesktopPlayerSheet blooms from the pill, cover flies to the sleeve (close reverses it; drag still slides).
- Pill motion: DesktopPillMotion.kt (skip conveyor, play/pause morph), stronger hover, title slide (liquid). Art transition: controls stay visible, 320 ms reveal, no artwork rebuild (classic pill).

## DL7 Style picker with pictures (NOT compiled by Gradle, NOT run on Windows)
### Did
Settings > Experimental > Desktop lyrics: the sideways row of style chips is now a grid (2 to 5 columns) at the top of the group. Each tile is a still picture of the style writing its own name. Pictures are drawn once per run by the real scene code (`DeskStylePreview`), so no image files to keep in step.
### Files
New: `DesktopDeskLyricsPreview.kt`. Edited: `DesktopDeskLyricsSettingsUi.kt`, `DesktopDeskLyricsComic.kt` (wobble cache made thread safe), `DesktopDeskLyricsTest.kt`, `HANDOFF.md`.
### Checked
Preview renderer compiled with kotlinc 2.2.0 and all 13 pictures looked at. Compose UI and the new test not compiled.
### Exact next step
Build on Windows. Open the group, check the grid at a narrow and a wide window, pick a few styles, search "verse" in Settings.


## DL8 Tray side panel (NOT built by Gradle, NOT run on Windows)
Desktop lyrics in the tray popup now opens beside the menu (left or right by room) with a 4-column style grid; picking keeps it open. `DesktopTrayPopup.kt` and the preview cache. Compiled with kotlinc against stubs and rendered headless. Next: on Windows check side, scaling and click-away.
