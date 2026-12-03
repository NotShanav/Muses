#!/usr/bin/env bash
# Quick checks on Kotlin files before you push. No dependencies besides bash, awk, grep, git.
#
# Usage:
#   scripts/precheck.sh          files changed vs HEAD (git diff) plus new untracked files
#   scripts/precheck.sh --all    every .kt file under desktopApp/src/main (use after a big merge)
#   scripts/precheck.sh FILE...  just these files
#
# Checks (each problem is printed with its file name; exit code 1 if there is any):
#   (a) { } and ( ) counts balance (strings, char literals and comments are ignored)
#   (b) a top-level class / object / interface / enum class NAME is not declared twice in the same
#       package anywhere under desktopApp/src/main
#   (c) no "+= Paths.get(" and no "+= path" (a Path list must use .add)
set -u

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT" || exit 2
MAIN_DIR="desktopApp/src/main"

FILES=()
if [ "$#" -ge 1 ] && [ "$1" = "--all" ]; then
  while IFS= read -r f; do FILES+=("$f"); done < <(find "$MAIN_DIR" -name '*.kt' | sort)
elif [ "$#" -ge 1 ]; then
  for f in "$@"; do FILES+=("$f"); done
elif git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  while IFS= read -r f; do
    case "$f" in *.kt) [ -f "$f" ] && FILES+=("$f") ;; esac
  done < <( { git diff --name-only HEAD 2>/dev/null; git ls-files --others --exclude-standard 2>/dev/null; } | sort -u )
else
  echo "precheck: not a git checkout, checking every .kt file under $MAIN_DIR"
  while IFS= read -r f; do FILES+=("$f"); done < <(find "$MAIN_DIR" -name '*.kt' | sort)
fi

if [ "${#FILES[@]}" -eq 0 ]; then
  echo "precheck: no changed .kt files, nothing to check."
  exit 0
fi

PROBLEMS=0
report() { echo "PROBLEM: $1"; PROBLEMS=$((PROBLEMS + 1)); }

# Print a .kt file with comments, string literals and char literals blanked out, one output line per
# input line. Handles // and nested /* */ comments, "..." with escapes, """...""" and '.'.
strip_kotlin() {
  awk '
    BEGIN { depth = 0; raw = 0 }
    {
      line = $0; out = ""; n = length(line); i = 1
      while (i <= n) {
        c = substr(line, i, 1); c2 = substr(line, i, 2); c3 = substr(line, i, 3)
        if (depth > 0) {
          if (c2 == "/*") { depth++; i += 2 }
          else if (c2 == "*/") { depth--; i += 2 }
          else i++
          continue
        }
        if (raw) {
          if (c3 == "\"\"\"") {
            # a run of 3 or more quotes ends a raw string; the extra quotes belong to its content
            raw = 0; i += 3
            while (substr(line, i, 1) == "\"") i++
          } else i++
          continue
        }
        if (c2 == "//") break
        if (c2 == "/*") { depth = 1; i += 2; continue }
        if (c3 == "\"\"\"") { raw = 1; i += 3; continue }
        if (c == "\"") {
          i++
          while (i <= n) {
            d = substr(line, i, 1)
            if (d == "\\") { i += 2; continue }
            if (d == "\"") { i++; break }
            if (d == "$" && substr(line, i + 1, 1) == "{") {
              # string template: skip to the matching } (inner strings may hold quotes and braces)
              k = 1; i += 2
              while (i <= n && k > 0) {
                e = substr(line, i, 1)
                if (e == "\"") {
                  i++
                  while (i <= n) {
                    g = substr(line, i, 1)
                    if (g == "\\") { i += 2; continue }
                    if (g == "\"") { i++; break }
                    i++
                  }
                  continue
                }
                if (e == "{") k++
                else if (e == "}") k--
                i++
              }
              continue
            }
            i++
          }
          out = out "\"\""
          continue
        }
        if (c == "\x27") {
          # char literal: \x27a\x27 or \x27\\n\x27 or \x27\\u0041\x27 ; otherwise it is not a literal
          if (substr(line, i + 1, 1) == "\\") {
            j = index(substr(line, i + 2), "\x27")
            if (j > 0 && j <= 8) { i += 2 + j; out = out "0"; continue }
          } else if (substr(line, i + 2, 1) == "\x27") { i += 3; out = out "0"; continue }
        }
        out = out c
        i++
      }
      print out
    }
  ' "$1"
}

count_char() { # count_char CHAR  (reads stdin)
  awk -v ch="$1" '{ n += gsub(ch, "") } END { print n + 0 }'
}

# (a) braces and parentheses
for f in "${FILES[@]}"; do
  stripped="$(strip_kotlin "$f")"
  ob=$(printf '%s\n' "$stripped" | count_char '\\{')
  cb=$(printf '%s\n' "$stripped" | count_char '\\}')
  op=$(printf '%s\n' "$stripped" | count_char '\\(')
  cp=$(printf '%s\n' "$stripped" | count_char '\\)')
  [ "$ob" -ne "$cb" ] && report "$f: braces { } do not balance ($ob open, $cb close)"
  [ "$op" -ne "$cp" ] && report "$f: parentheses ( ) do not balance ($op open, $cp close)"
done

# (b) duplicate top-level declarations. Table of "package|Name|file" for the whole main tree.
DECL_TABLE="$(mktemp)"
trap 'rm -f "$DECL_TABLE"' EXIT
find "$MAIN_DIR" -name '*.kt' | sort | while IFS= read -r f; do
  awk -v file="$f" '
    /^package[ \t]/ { pkg = $2; next }
    /^(expect|actual)[ \t]/ { next }
    {
      line = $0
      if (line !~ /^[A-Za-z]/) next
      # drop modifiers at the start of the line
      while (match(line, /^(public|internal|private|protected|data|sealed|abstract|open|final|inner|value|annotation|fun|inline|enum)[ \t]+/)) {
        word = substr(line, RSTART, RLENGTH)
        if (word ~ /^enum[ \t]/ && line ~ /^enum[ \t]+class[ \t]/) break
        line = substr(line, RLENGTH + 1)
      }
      if (line ~ /^enum[ \t]+class[ \t]+[A-Za-z_]/) { sub(/^enum[ \t]+class[ \t]+/, "", line) }
      else if (line ~ /^class[ \t]+[A-Za-z_]/) { sub(/^class[ \t]+/, "", line) }
      else if (line ~ /^object[ \t]+[A-Za-z_]/) { sub(/^object[ \t]+/, "", line) }
      else if (line ~ /^interface[ \t]+[A-Za-z_]/) { sub(/^interface[ \t]+/, "", line) }
      else next
      match(line, /^[A-Za-z_][A-Za-z0-9_]*/)
      if (RLENGTH > 0) print pkg "|" substr(line, 1, RLENGTH) "|" file
    }
  ' "$f"
done > "$DECL_TABLE"

for f in "${FILES[@]}"; do
  awk -F'|' -v file="$f" '$3 == file { print $1 "|" $2 }' "$DECL_TABLE" | sort -u | while IFS='|' read -r pkg name; do
    total=$(awk -F'|' -v p="$pkg" -v n="$name" '$1 == p && $2 == n' "$DECL_TABLE" | wc -l)
    if [ "$total" -gt 1 ]; then
      others=$(awk -F'|' -v p="$pkg" -v n="$name" '$1 == p && $2 == n { print $3 }' "$DECL_TABLE" | tr '\n' ' ')
      echo "PROBLEM: $f: top-level '$name' is declared $total times in package $pkg: $others"
    fi
  done
done > "$DECL_TABLE.out"
if [ -s "$DECL_TABLE.out" ]; then
  cat "$DECL_TABLE.out"
  PROBLEMS=$((PROBLEMS + $(wc -l < "$DECL_TABLE.out")))
fi
rm -f "$DECL_TABLE.out"

# (c) "+=" onto a Path list
for f in "${FILES[@]}"; do
  hits="$(strip_kotlin "$f" | grep -nE '\+=[[:space:]]*(java\.nio\.file\.)?(Paths\.get\(|Path\.of\()|\+=[[:space:]]*path[[:space:]]*$' || true)"
  if [ -n "$hits" ]; then
    while IFS= read -r h; do
      report "$f:${h%%:*}: '+=' onto a Path list, use .add(...)"
    done <<< "$hits"
  fi
done

if [ "$PROBLEMS" -gt 0 ]; then
  echo "precheck: $PROBLEMS problem(s) in ${#FILES[@]} file(s)."
  exit 1
fi
echo "precheck: ${#FILES[@]} file(s) OK."
exit 0
