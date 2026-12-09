#!/usr/bin/env python3
"""Fetch high-quality public-domain / CC0 pictures for the Muses start-up animation (BOOT B3).

Usage (on your PC, from the repo root):
    pip install requests pillow
    python scripts/boot_art_fetch.py              # fill up to 48 pictures
    python scripts/boot_art_fetch.py --count 60

It writes, under desktopApp/src/main/resources/boot/art/:
    *.webp            the pictures (max 2048 px wide, landscape only)
    manifest.txt      file|title|credit|licence|page|focalX|focalY
    contact_sheet.jpg thumbnails with numbers: open it and look
and docs/third_party/BOOT_ART_CREDITS.md.

To drop a weak picture: delete its .webp AND its line in manifest.txt, then run the script again. The script
remembers deleted pictures in rejected.txt and fills the gap with a new one. Pictures already in the folder are kept.

Sources (all open access, no keys): The Metropolitan Museum of Art (CC0), the Art Institute of Chicago (CC0 public
domain), Wikimedia Commons (only files marked public domain or CC0). Nothing is downloaded unless it is marked so.
"""
import argparse
import hashlib
import io
import random
import re
import sys
import time
from pathlib import Path

try:
    import requests
    from PIL import Image, ImageDraw
except ImportError:
    sys.exit("Please run:  pip install requests pillow")

ROOT = Path(__file__).resolve().parent.parent
ART_DIR = ROOT / "desktopApp" / "src" / "main" / "resources" / "boot" / "art"
MANIFEST = ART_DIR / "manifest.txt"
REJECTED = ART_DIR / "rejected.txt"
CREDITS = ROOT / "docs" / "third_party" / "BOOT_ART_CREDITS.md"
SHEET = ART_DIR / "contact_sheet.jpg"

MAX_WIDTH = 2048
MIN_WIDTH = 1600          # below this the picture is too soft for a full window
MIN_RATIO, MAX_RATIO = 1.2, 2.4   # landscape only: the window crops, so portrait pictures are not used
MAX_DOWNLOAD = 60 * 1024 * 1024
WEBP_QUALITY = 88
PER_QUERY = 2             # at most this many pictures per search phrase, so the scenes stay varied

# Themes: instruments, art, music, culture, classical and other styles, people.
QUERIES = [
    "violin", "cello", "piano", "grand piano", "harp", "lute", "guitar", "flute", "trumpet", "organ",
    "drum", "orchestra", "string quartet", "concert", "musicians playing", "singer", "choir", "opera",
    "dancers", "ballet", "festival", "carnival", "masquerade", "theatre", "tavern music", "street musicians",
    "woodblock music", "geisha shamisen", "court musicians", "angel musicians", "sheet music", "portrait of a composer",
    "portrait of a musician", "woman playing", "dance", "jazz", "folk music", "village dance", "serenade",
    "gramophone", "banjo", "accordion", "bagpipe", "tambourine", "wedding procession", "lyre", "kora", "sitar",
]

# Fixed shuffle: the list above is grouped (11 instrument phrases first), and the run stops at --count, so an
# unshuffled run would fill up with instruments only. Same seed = same order every time.
random.Random(7).shuffle(QUERIES)

HEADERS = {"User-Agent": "MusesBootArt/1.0 (open-access picture fetch; contact via the Muses repo)"}
session = requests.Session()
session.headers.update(HEADERS)


def get_json(url, **params):
    for attempt in range(3):
        try:
            r = session.get(url, params=params, timeout=30)
            if r.status_code == 200:
                return r.json()
            if r.status_code in (403, 404):
                return None
        except (requests.RequestException, ValueError):
            pass
        time.sleep(1.5 * (attempt + 1))
    return None


def get_image(url):
    try:
        with session.get(url, timeout=90, stream=True) as r:
            if r.status_code != 200:
                return None
            length = int(r.headers.get("Content-Length") or 0)
            if length > MAX_DOWNLOAD:
                return None
            data = io.BytesIO()
            for chunk in r.iter_content(1 << 16):
                data.write(chunk)
                if data.tell() > MAX_DOWNLOAD:
                    return None
        data.seek(0)
        img = Image.open(data)
        img.load()
        return img.convert("RGB")
    except (requests.RequestException, OSError, Image.DecompressionBombError):
        return None


def good_shape(img):
    w, h = img.size
    return w >= MIN_WIDTH and MIN_RATIO <= w / h <= MAX_RATIO


def clean(text, limit=140):
    return re.sub(r"[|\r\n]+", " ", re.sub(r"<[^>]+>", "", text or "")).strip()[:limit] or "Untitled"


# --- sources: each yields dicts {id, title, credit, licence, page, image_url} -----------------------------------

def met_candidates(query):
    found = get_json("https://collectionapi.metmuseum.org/public/collection/v1/search",
                     q=query, hasImages="true", isPublicDomain="true")
    for object_id in (found or {}).get("objectIDs", [])[:40]:
        obj = get_json(f"https://collectionapi.metmuseum.org/public/collection/v1/objects/{object_id}")
        time.sleep(0.15)
        if not obj or not obj.get("isPublicDomain") or not obj.get("primaryImage"):
            continue
        yield {
            "id": f"met_{object_id}",
            "title": clean(obj.get("title")),
            "credit": clean(obj.get("artistDisplayName") or obj.get("culture") or "Unknown artist") + ", The Metropolitan Museum of Art",
            "licence": "CC0 (Open Access)",
            "page": obj.get("objectURL", ""),
            "image_url": obj["primaryImage"],
        }


def aic_candidates(query):
    found = get_json("https://api.artic.edu/api/v1/artworks/search", q=query, limit=30,
                     **{"query[term][is_public_domain]": "true"},
                     fields="id,title,artist_display,image_id,is_public_domain,thumbnail")
    for item in (found or {}).get("data", []):
        thumb = item.get("thumbnail") or {}
        w, h = thumb.get("width") or 0, thumb.get("height") or 0
        if not item.get("is_public_domain") or not item.get("image_id") or not h or not (MIN_RATIO <= w / h <= MAX_RATIO):
            continue
        yield {
            "id": f"aic_{item['id']}",
            "title": clean(item.get("title")),
            "credit": clean(item.get("artist_display") or "Unknown artist").split("\n")[0] + ", Art Institute of Chicago",
            "licence": "CC0 (public domain)",
            "page": f"https://www.artic.edu/artworks/{item['id']}",
            "image_url": f"https://www.artic.edu/iiif/2/{item['image_id']}/full/1686,/0/default.jpg",
        }


def commons_candidates(query):
    found = get_json("https://commons.wikimedia.org/w/api.php", action="query", format="json", generator="search",
                     gsrsearch=f"{query} filetype:bitmap", gsrnamespace=6, gsrlimit=25, prop="imageinfo",
                     iiprop="url|size|extmetadata", iiurlwidth=MAX_WIDTH)
    for page in ((found or {}).get("query", {}).get("pages", {})).values():
        info = (page.get("imageinfo") or [None])[0]
        if not info:
            continue
        meta = info.get("extmetadata") or {}
        licence = (meta.get("LicenseShortName") or {}).get("value", "")
        if not re.fullmatch(r"(Public domain|PD[- ].*|CC0.*)", licence, re.I):
            continue
        w, h = info.get("width", 0), info.get("height", 0)
        if not h or w < MIN_WIDTH or not (MIN_RATIO <= w / h <= MAX_RATIO):
            continue
        if re.search(r"watermark|logo|stock", clean((meta.get("ImageDescription") or {}).get("value")), re.I):
            continue
        yield {
            "id": f"wc_{page['pageid']}",
            "title": clean(page.get("title", "").replace("File:", "").rsplit(".", 1)[0]),
            "credit": clean((meta.get("Artist") or {}).get("value") or "Unknown") + ", via Wikimedia Commons",
            "licence": licence,
            "page": info.get("descriptionurl", ""),
            "image_url": info.get("thumburl") or info["url"],
        }


SOURCES = [met_candidates, aic_candidates, commons_candidates]


# --- manifest ---------------------------------------------------------------------------------------------------

def read_manifest():
    rows = []
    if MANIFEST.exists():
        for line in MANIFEST.read_text(encoding="utf-8").splitlines():
            if line.strip() and not line.startswith("#"):
                rows.append(line.split("|"))
    return rows


def write_manifest(rows):
    head = "# file|title|credit|licence|page|focalX|focalY  (generated by scripts/boot_art_fetch.py; edit focal points freely)\n"
    MANIFEST.write_text(head + "\n".join("|".join(r) for r in rows) + "\n", encoding="utf-8")


def write_credits(rows):
    lines = ["# Start-up animation pictures: credits", "",
             "All pictures are public domain or CC0 and come from the sources named below.",
             "This file is generated by `scripts/boot_art_fetch.py`; do not edit it by hand.", ""]
    for r in rows:
        r = r + [""] * (7 - len(r))
        link = f" ([source]({r[4]}))" if r[4] else ""
        lines.append(f"- **{r[1]}**: {r[2]}. Licence: {r[3]}.{link} File: `{r[0]}`")
    CREDITS.parent.mkdir(parents=True, exist_ok=True)
    CREDITS.write_text("\n".join(lines) + "\n", encoding="utf-8")


def contact_sheet(rows):
    cols, tw, th = 5, 384, 216
    n = len(rows)
    if not n:
        return
    sheet = Image.new("RGB", (cols * tw, ((n + cols - 1) // cols) * th), (20, 20, 20))
    draw = ImageDraw.Draw(sheet)
    for i, r in enumerate(rows):
        try:
            img = Image.open(ART_DIR / r[0]).convert("RGB")
            img.thumbnail((tw, th))
            sheet.paste(img, ((i % cols) * tw, (i // cols) * th))
        except OSError:
            pass
        x, y = (i % cols) * tw, (i // cols) * th
        draw.rectangle([x, y, x + 150, y + 14], fill=(0, 0, 0))
        draw.text((x + 3, y + 1), f"{i + 1}  {r[0][:20]}", fill=(255, 255, 255))
    sheet.save(SHEET, quality=85)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--count", type=int, default=48, help="how many pictures the folder should hold")
    args = parser.parse_args()
    ART_DIR.mkdir(parents=True, exist_ok=True)

    rows = read_manifest()
    rejected = set(REJECTED.read_text().split()) if REJECTED.exists() else set()
    kept = []
    for r in rows:
        if (ART_DIR / r[0]).exists():
            kept.append(r)
        else:
            rejected.add(Path(r[0]).stem)   # you deleted the file: never fetch it again
    rows = kept
    REJECTED.write_text("\n".join(sorted(rejected)) + "\n")
    have = {Path(r[0]).stem for r in rows}
    seen_hashes = set()
    for r in rows:
        try:
            seen_hashes.add(hashlib.md5(Image.open(ART_DIR / r[0]).resize((16, 16)).tobytes()).hexdigest())
        except OSError:
            pass
    print(f"{len(rows)} pictures kept, {len(rejected)} rejected earlier, target {args.count}")

    # round robin over queries and sources so the playlist stays varied
    for query in QUERIES:
        if len(rows) >= args.count:
            break
        taken = 0
        for source in SOURCES:
            if taken >= PER_QUERY or len(rows) >= args.count:
                break
            try:
                for cand in source(query):
                    if taken >= PER_QUERY or len(rows) >= args.count:
                        break
                    if cand["id"] in have or cand["id"] in rejected:
                        continue
                    img = get_image(cand["image_url"])
                    if img is None or not good_shape(img):
                        continue
                    key = hashlib.md5(img.resize((16, 16)).tobytes()).hexdigest()
                    if key in seen_hashes:
                        continue
                    if img.width > MAX_WIDTH:
                        img = img.resize((MAX_WIDTH, round(img.height * MAX_WIDTH / img.width)), Image.LANCZOS)
                    name = cand["id"] + ".webp"
                    img.save(ART_DIR / name, "WEBP", quality=WEBP_QUALITY, method=6)
                    rows.append([name, cand["title"], cand["credit"], cand["licence"], cand["page"], "0.5", "0.5"])
                    have.add(cand["id"])
                    seen_hashes.add(key)
                    taken += 1
                    print(f"[{len(rows):3}] {query:22} {name}  {cand['title'][:50]}")
            except Exception as error:  # one broken source must not stop the run
                print(f"   ({source.__name__} failed for '{query}': {error})")
    write_manifest(rows)
    write_credits(rows)
    contact_sheet(rows)
    print(f"Done: {len(rows)} pictures. Open {SHEET} and delete weak ones (file AND manifest line), then run again.")


if __name__ == "__main__":
    main()
