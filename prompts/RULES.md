# Rules for every prompt (read this first, it is short)

1. Read only: this file, your prompt file, the last section of `HANDOFF.md`, and the files your prompt names.
   Do not explore the repo.
2. Never open `DesktopApp.kt` whole (9,000+ lines). Use grep for the marker comments named in your prompt
   (`// STUDIO S1 hook`, `// VOICE V4 hook` ...) and view ranges of at most 150 lines.
3. Put new code in NEW files. Edit `DesktopApp.kt` only for small hooks (under 30 lines changed per prompt).
   Whole files are returned as parcels, so two prompts that return the same file overwrite each other.
4. You cannot ask questions. Decide the safest option and write it under "Decisions" in your handoff.
5. Nothing is compiled. GitHub Actions is the compiler. Say "NOT compiled, tests NOT run" unless you really ran them.
   Write plain, explicit Kotlin: give types, avoid clever overloads, never `+=` onto a `List<Path>` (use `.add`).
6. Keep every `// ... hook` comment. Do not rename or delete public things unless the prompt says so.
7. Lyrics code is frozen (`PlayerLyrics.kt`, anything lyric-related). Do not touch it.
8. No new libraries unless the prompt says so. Never touch secrets, signing, `local.properties`.
9. Parcel: `Muses-<PromptID>.zip` containing ONLY changed and new files at their repo paths. A zip cannot delete,
   so list every file to delete under "Deleted" in the handoff.
10. Handoff: append one section to `HANDOFF.md` titled `## P<nn> <title> (NOT compiled)` with: Did / Files /
    Deleted / Decisions / Deferred / Exact next step. Max 25 lines.
11. **Budget rule.** Prompts are sized to fit one free session. Do the steps in order. If you feel you are
    running low, STOP after finishing the current step, ship what is done, and write
    "Exact next step: P<nn> step N". Never leave a file half-edited. The owner will send
    "continue P<nn> from step N" to a fresh account.
12. Final chat reply: 5 lines max. What was done, what was not, which file is the parcel.
