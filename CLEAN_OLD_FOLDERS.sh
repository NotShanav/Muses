#!/bin/sh
# Run from the repo root AFTER unzipping Muses over it. A zip cannot delete, so the old
# com/music/bitchord source folders (and old-named files) stay behind and break the build.
find . -type d -path "*/com/music/bitchord" -prune -exec rm -rf {} +
find . -type f \( -name "BitChord*" -o -name "bitchord-*" \) -not -path "./.git/*" -delete
echo "old folders removed"
