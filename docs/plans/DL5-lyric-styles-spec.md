# Muses desktop lyrics: approved new styles

Visual reference: `muses-approved-styles.html` (needs internet for fonts). Sizes are % of screen width.

## Shared
- Files (desktopApp/.../desktop): `DesktopDeskLyricsModel.kt` (style list, settings), `DesktopDeskLyricsRender.kt` (drawing), `DesktopDeskLyricsScene.kt` (layout), `DesktopDeskLyrics.kt` (tray, saving).
- Word timing: use `DeskTiming.words`. Pronunciation: use the app's romanizer and `DeskPronunciation` (UNDER, REPLACE, OFF).
- UNDER puts each reading below its own word, Inter Medium 1.4%. If word counts differ, use one line underneath.
- "Larger: original / pronunciation" is a new setting that swaps the two.
- Bundle font files in the app; check each font's licence file is included.
- Lyrics column: 30% wide, left or right, clear of the clock.

## Soft focus
Instrument Serif Italic, 5%. Unsung words: 25% opacity, blurred. Each sharpens over the first ~55% of its duration and keeps a faint peach glow. Next line small and faint.

## Magazine
Instrument Serif Italic, 4.4%. Longest word on its own row: Bricolage Grotesque ExtraBold, capitals, 1.75x. Unsung words 14% opacity, slightly low; they rise into place in 350 ms.

## Text messages
Inter Medium 2%. One bubble per line, alternating grey (left) and blue #0A84FF (right). Current line plus two older ones at 60% opacity. Bubble pops in (350 ms, slight overshoot). Unsung words 18% opacity. Typing dots between lines.

## Window lights
Line drawn in Inter Bold into a 92-column grid; each covered cell is a small square window. Unsung: faint blue-white. Sung: warm #FFC572 / #FF9F55, a few #FFF6DC, with an orange glow, lighting left to right through each word. Cache the cell list per line.
