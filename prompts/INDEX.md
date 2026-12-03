# Muses prompt index (desktop only)

## How to hand a prompt to a Claude account
Attach the repo zip and send exactly this (change the number):

> Use the attached Muses zip. Read `prompts/RULES.md` and `prompts/P05.md` and do prompt P05.

If an account stopped early, send this to a fresh one with the parcel applied:

> Use the attached Muses zip. Read `prompts/RULES.md` and `prompts/P05.md`. Continue P05 from step 3.

Every account returns a parcel `Muses-P05.zip` (changed files only). Unzip it over the repo, in order.

## The one rule that avoids merge pain
Prompts marked **yes** under "Touches DesktopApp.kt" must run one at a time, each on the repo that already has
the previous parcel applied. Everything else can run at the same time as anything else.

## Owner steps (no AI needed)
- Before P01: `mkdir -p docs/handoff docs/plans`, `git mv HANDOFF.md docs/handoff/archive-2026-11.md`,
  `git mv MUSES_*PLAN*.md MUSES_VOICE_X2_PART_B_CODEX.md CI_FIX_REPORT.md docs/plans/`,
  `git rm CLEAN_OLD_FOLDERS.sh ADDITIONAL.md`. Zip the repo and give it with P01.
- Before P08: copy your working sherpa folder (has `sherpa-onnx-offline.exe` and the DLLs) to
  `desktopApp/runtime/windows-x64/sherpa/`.
- Before P22: `git checkout -b android-legacy && git push origin android-legacy`, then on main
  `git rm -r app`, delete `sharedUi/src/androidMain`, `.github/workflows/android.yml`, `keystore.properties.example`.
- After every few parcels: push, wait for the Windows build, and send me the raw compile log plus the
  `HANDOFF.md` section. I review and write the fix prompt.

## Decisions I assumed (tell me if you disagree)
- D1 Android is removed (branch `android-legacy` keeps it).
- D5 Cast may add one library: JmDNS 3.5.9 (for finding devices). Everything else is hand-written.
- Lyrics are frozen. Muses Web is frozen until later.

## Run order
| Step | Prompts | Notes |
|---|---|---|
| 1 | P01, P02, P22 | foundation; run at the same time |
| 2 | P08, P09, P10, P13 | independent of the shell; run at the same time, any day |
| 3 | P03 -> P04 -> P05 -> P06 -> P07 | settings clean-up, strictly one after another (all touch DesktopApp.kt) |
| 4 | P11 -> P12 | compact layout, after step 3 |
| 5 | P14, P16, then P15 | data export/import; P15 after step 3 and P14 |
| 6 | P17, P18, P19 together, then P20, then P21 | Cast; P21 after step 3 |

## All prompts
| ID | What | Size | DesktopApp.kt |
|---|---|---|---|
| P01 | New short HANDOFF.md | S | no |
| P02 | Fast CI gate + precheck script | S | no |
| P22 | Remove Android | M | no |
| P03 | About area: credits, licences, memory report | M | yes |
| P04 | Voice gets its own settings area | S | yes |
| P05 | Experimental gets its own settings area | M | yes |
| P06 | Collapsible groups, applied to Appearance | M | yes |
| P07 | Declutter all other settings | M | yes |
| P08 | Bundle the voice recognizer (no download) | M | no |
| P09 | Fix "tap once, then speak" | M | no |
| P10 | Real snap and resize sizes | M | no |
| P11 | Compact layout 1: window classes, top bar, sidebar | M | yes |
| P12 | Compact layout 2: mini-player, shelves, mini mode | M | yes |
| P13 | Data export core | M | no |
| P14 | Data import core | M | no |
| P15 | Export/import buttons | S | yes |
| P16 | Real per-play history from now on | M | no |
| P17 | Cast: design + discovery | M | no |
| P18 | Cast: protocol client | L | no |
| P19 | Cast: LAN audio server | M | no |
| P20 | Cast: controller | M | no |
| P21 | Cast: button, picker, settings | M | yes |

## Backlog (I write these as full prompts when you reach them)
Splitting `DesktopApp.kt` into small files (6 prompts), safe mode, copy-diagnostics button, memory round
(remove the leftover tracking flag, bound caches), recomposition audit, liquid-glass frame-time guard, command
palette (Ctrl+K), keyboard and accessibility pass, screenshot tests, Muses Web round 2, lyrics pronunciation
option (parked, lyrics frozen). Full detail in `MUSES_MASTER_PLAN.md`.
