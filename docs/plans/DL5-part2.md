# DL5 part 2: Text messages and Window lights

Part 1 (Soft focus, Magazine, keywords, "Larger pronunciation") is done. This file is all you need, with
`DL5-lyric-styles-spec.md` and `DL5-approved-styles.html` beside it (the wallpaper image is stripped from the HTML).

## Owner's words, on top of the spec
The mock-ups were placeholders: tune how the gone and coming lines look. Keep the dark backdrop as it is done today.

### Text messages (`DeskStyle.TEXTS`, label "Text messages")
- Show TWO already-sung bubbles, ONE being sung, and the coming one as the typing dots.
- The coming line comes out of the dots, like a real chat: the dots sit on the side the next bubble will use
  (grey left, blue right, alternating by sung line number), then turn into that bubble (350 ms, slight overshoot).
  Check this in rendered frames for both sides.
- The mock-up shows the dots only after a line ends. The owner wants them as the "upcoming" slot, so show them
  whenever there is a next line.
- No keyword colouring was asked for here.

### Window lights (`DeskStyle.WINDOWS`, label "Window lights")
- The look is approved. Only add a slight, themed treatment for the gone and coming lines (small, dim window text).
- Love words (`DeskKeywords.isRomantic`) light in rose red, not amber: unsung faint rose (255,150,170, about 25 %),
  lit `DeskColumnLook.ROSE` with some #FF7A8A and a few #FFD6DC, red glow. Stays red when sung, gone and coming.

## How to add them
- `DesktopDeskLyricsColumn.kt`: `DeskColumn` draws a whole pane (gone, current, coming). `DesktopDeskLyricsScene.kt`
  hands over to it when `style.isColumn`. Either extend `isColumn` and branch inside, or add sibling classes with
  the same `draw` shape. Text messages needs one more gone line passed in (`DeskTiming.neighbour(lines, prev, -1)`).
- Line text comes from the `text(i)` callback: pronunciation settings are already applied there.
- Fonts are already bundled: `inter-medium.ttf` (`DeskFonts.medium`), `inter-bold.ttf` (add a loader).
- Readings go under their own word (`Unit.reading` shows how); Window lights uses one caption if counts differ.
- Typing dots and any motion must also stop when `reduced` is true. A paused song is not redrawn after 600 ms
  (`DesktopDeskLyrics.frame`), so do not rely on an endless blink while paused.
- Window lights: cache the lit cell list per line (92 columns, see the HTML).
