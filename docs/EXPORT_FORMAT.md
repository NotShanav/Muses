# Muses export format (`muses.export`, version 1)

One JSON file (optionally gzip-compressed, `.json.gz`) that holds the owner's listening data, so another program or Muses on another PC can read it.

## Top level

| Field | Type | Meaning |
|---|---|---|
| `schema` | string | Always `muses.export`. |
| `version` | integer | Format version. This document describes `1`. |
| `exportedAt` | string | ISO-8601 UTC instant, e.g. `2026-12-03T10:15:00Z`. |
| `app` | object | `{ "name": "Muses", "version": "1.0.0" }` of the writer. |
| `sections` | object | The data, see below. |

## Sections

### `listeningMonths` (array, oldest month first)
One entry per month:
- `month`: `YYYY-MM`. The special value `0000-00` holds plays carried over from the old undated store.
- `tracks`: array of `{ videoId, title, artists, album, durationMs, artworkUrl, listenedMs, plays }`.
  `artists` is the credit as one string (for example `"A, B"`). `album`, `artworkUrl` may be absent. `durationMs` is 0 when unknown.
- `hours`: exactly 24 numbers, listened milliseconds per hour of day (local time of the writer).
- `days`: map `YYYY-MM-DD` to listened milliseconds.

### `history`
`{ "local": [...], "account": [...] }`, newest first. Each item is `{ videoId, title, artists, album, durationMs, artworkUrl }`.
`local` is this computer's recent plays. `account` is reserved for the signed-in account's history; the desktop app does not keep a copy, so it is written as an empty list.

### `searches` (array, newest first)
`{ id, title, subtitle, artworkUrl, entityType, timestamp }`. `entityType` is `TRACK`, `ALBUM`, `ARTIST` or `PLAYLIST`; `timestamp` is epoch milliseconds.

### `events` (array, oldest first)
The per-play log (`plays.jsonl`), present only when it holds at least one play. One object per play: `{ t, id, title, artists, album, durMs, playedMs, counted, src }`. `t` is the play start in epoch milliseconds, `id` the track id, `artists` an array of names, `durMs` the track length (0 if unknown), `playedMs` how long it was heard, `counted` whether it counted as a play, `src` where it was played (`desktop`). Readers must treat `t` + `id` as the identity of a play; importing the same file twice adds nothing.

## Never included
Cookies, tokens, account ids, e-mail addresses, device identifiers. The schema has no field for them. Titles and other text are exported as plain text exactly as stored.

## Rule for readers
**Unknown fields must be ignored.** A reader must also refuse a `version` newer than it understands with a clear message, rather than guessing.

## Example
```json
{
  "schema": "muses.export",
  "version": 1,
  "exportedAt": "2026-12-03T10:15:00Z",
  "app": { "name": "Muses", "version": "1.0.0" },
  "sections": {
    "listeningMonths": [
      {
        "month": "2026-11",
        "tracks": [
          { "videoId": "abc123", "title": "Shayar", "artists": "Prabhakar Raj", "album": "Shayar",
            "durationMs": 201000, "artworkUrl": "https://example.invalid/a.jpg", "listenedMs": 600000, "plays": 3 }
        ],
        "hours": [0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,600000,0],
        "days": { "2026-11-10": 600000 }
      }
    ],
    "history": { "local": [], "account": [] },
    "searches": [
      { "id": "abc123", "title": "Shayar", "subtitle": "Song", "artworkUrl": null, "entityType": "TRACK", "timestamp": 1764756900000 }
    ]
  }
}
```
