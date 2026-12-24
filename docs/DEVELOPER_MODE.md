# Keeping your data across test builds (Developer mode)

## What was going wrong
The Windows installer is per-user, so it installs to `%LOCALAPPDATA%\Muses`. The voice model (NVIDIA Parakeet),
the trained wake word, the playlist covers and the start-up pictures live *inside* that same folder
(`%LOCALAPPDATA%\Muses\voice`, `covers`, `boot-images`). Removing or replacing the installed app can take them with
it, while the settings (kept in the registry) survive. Hence: settings fine, voice model and wake word gone after a
reinstall.

## Normal people vs. people who build Muses
- **Default (everyone):** nothing changes. The data stays with the app, so a clean uninstall removes it, like any
  other app.
- **Opt in:** Settings > Experimental > Developer mode > **Keep my data when Muses is uninstalled**. The data then
  lives in `%LOCALAPPDATA%\MusesData`, which no installer owns, so uninstalling, reinstalling, updating or running a
  test build leaves it alone. The switch is itself a saved setting, so it survives the reinstalls it exists for.
  Turning it on or off moves your data by itself (instant on one drive); nothing is ever overwritten, and if a move
  fails the data simply stays where it is and keeps working.

## Developer mode screen
Shows the data folder, whether an uninstall would keep or remove it, what is in it (voice model, wake word, covers,
pictures), and has: Open data folder, Open log folder, Change data folder... (moves your data there at the next start,
e.g. to `D:\MusesData`), Use the default folder. It changes no behaviour of the player.

## Portable test builds (no install, no uninstall)
The Windows workflow also uploads **Muses-Windows-Portable**: the unpacked app as a zip. Unzip anywhere, close the
installed Muses, run `Muses.exe`. Same settings, same data folder. Delete the folder when done.
`MUSES_DATA_DIR=<folder>` (environment variable) points a run at a different data folder; such a run never moves or
takes data from anywhere else.

## First time for the developer (one-time)
1. **Before** installing the first build that has this change, copy `%LOCALAPPDATA%\Muses\voice` (and `covers`,
   `boot-images` if you use them) to `%LOCALAPPDATA%\MusesData\` (create `MusesData` first). Installing a new MSI over
   an old one can itself delete the old install folder.
2. Install, open Settings > Experimental > Developer mode, turn on **Keep my data when Muses is uninstalled**. Muses
   finds your model and wake word in `MusesData` straight away.
3. From then on, reinstalls and test builds keep them.
