"""Build Glossa's 2600 px page assets and validate every selectable segment.

python3 tools/build_original_png_all_pages.py GENERATOR_DIR PNG_DIR BOUNDS_TSV TARGET_DIR
Run from this repo with libgd-dev, libpng-dev, libopencv-dev, g++, pkg-config, numpy and Pillow.
"""

import json
import shlex
import subprocess
import sys
from collections import defaultdict
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path
from tempfile import TemporaryDirectory

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SIZE = (2600, 4206)
FRAME_WIDTH, FRAME_HEIGHT = 2472, 248
READING_SIZE = (2600, 4720)
BODY_WIDTH, BODY_HEIGHT = 2460, 4608
OPENING_BODY_WIDTH, OPENING_HEIGHT_WITH_FRAME = 2160, 2688


def glyph_index(generator):
    # Pinned quran.com-images dump. Match each row by page, line and glyph
    # position, not by an assumed sequential font code.
    dump = (generator / "sql/02-database.sql").read_bytes()

    def records(table):
        for part in dump.split(b"INSERT INTO `" + table + b"` VALUES (")[1:]:
            for row in part.split(b");", 1)[0].split(b"),("):
                yield row.decode().split(",")

    types = {i: name.strip("'") for i, name, *_ in records(b"glyph_type")}
    glyphs = {gid: (font.strip("'"), code, types.get(kind))
              for gid, font, code, _, kind, *_ in records(b"glyph")}
    verses = {gid: (int(surah), int(ayah)) for _, gid, surah, ayah, *_ in records(b"glyph_ayah")}
    return {(int(page), int(line), int(pos)): (*verses[gid], *glyphs[gid])
            for _, gid, page, line, pos, kind in records(b"glyph_page_line") if kind == "'ayah'"}


def read_bounds(generator, path):
    expected_rows = glyph_index(generator)
    pages = defaultdict(list)
    for row in path.read_text().splitlines():
        fields = row.split("\t")
        if len(fields) != 10:
            raise ValueError(f"Invalid generator bounds row: {row[:80]}")
        values = tuple(map(int, fields[:9]))
        page, line, surah, ayah, pos = values[:5]
        verse_s, verse_a, font, code, kind = expected_rows.pop((page, line, pos))
        if (surah, ayah, fields[9]) != (verse_s, verse_a, kind):
            raise ValueError(f"Glyph identity mismatch on page {page}, line {line}")
        pages[page].append((*values[1:], kind, font, code))
    if expected_rows:
        raise ValueError(f"Missing glyphs including {next(iter(expected_rows))}")
    if set(pages) != set(range(1, 605)):
        raise ValueError("Generator bounds must cover pages 1–604")
    old = json.loads((ROOT / "app/src/main/assets/mushaf/ayah_bounds.json").read_text())
    total_ends = 0
    for page in range(1, 605):
        refs = {(row[1], row[2]) for row in pages[page]}
        expected = {(row[1], row[2]) for row in old[str(page)]}
        ends = [(row[1], row[2]) for row in pages[page] if row[8] == "end"]
        if refs != expected or set(ends) != expected or len(ends) != len(expected):
            raise ValueError(f"Page {page}: verse identities or end markers disagree")
        total_ends += len(ends)
    if total_ends != 6236:
        raise ValueError(f"Expected 6,236 verse markers, found {total_ends}")
    return pages


def page_bounds(page, rows, centers):
    groups = defaultdict(list)
    for line, surah, ayah, _, x1, x2, y1, y2, kind, *_ in rows:
        key = line, surah, ayah
        if kind == "end":
            cx, cy, radius = centers[key]
            groups[key].append((cx - radius, cx + radius + 1, cy - radius, cy + radius + 1))
        else:
            groups[key].append((min(x1, x2), max(x1, x2), min(y1, y2), max(y1, y2)))
    result = []
    for key, boxes in groups.items():
        left, right, top, bottom = (fn(values) for fn, values in
                                    zip((min, max, min, max), zip(*boxes)))
        if not (0 <= left < right <= SIZE[0] and 0 <= top < bottom <= SIZE[1]):
            raise ValueError(f"Invalid area on page {page}: {key}")
        result.append([*key, left, right, top, bottom])
    result.sort(key=lambda box: (box[0], -box[4]))
    # Navigation consumes the same right-to-left order as hit testing.
    ordered = [box[1:3] for box in result]
    if ordered != sorted(ordered):
        raise ValueError(f"Unexpected verse order on page {page}")
    for key, boxes in groups.items():
        for left, right, top, bottom in boxes:
            x, y = (left + right) / 2, (top + bottom) / 2
            hits = {(s, a) for _, s, a, x1, x2, y1, y2 in result
                    if x1 <= x < x2 and y1 <= y < y2}
            if hits != {key[1:]}:
                raise ValueError(f"Ambiguous glyph on page {page}: {key}")
    return result


def reading_layout(page, pixels, areas, frame_tops):
    """Find transparent seams without splitting ink, marks, or a selectable segment."""
    mask = pixels != 0
    occupied = mask.any(axis=1)
    for *_, top, bottom in areas:
        occupied[top:bottom] = True

    titles = {}
    for top in frame_tops:
        bottom = top + FRAME_HEIGHT
        strip = pixels[top:bottom]
        # The center contains the intact title, isolated from both floral ends.
        y, x = np.where((strip > 0) & (strip < 128))
        if (x.min() < 808 or x.max() >= 1792 or y.min() < 18 or y.max() >= FRAME_HEIGHT - 18
                or (strip[12:-12, 800:1800] >= 128).any()):
            raise ValueError(f"Title cannot be isolated on page {page}")
        titles[top] = int(y.max() - y.min() + 1)
        mask[top:bottom] = False

    cols = np.flatnonzero(mask.any(axis=0))
    left, right = int(cols[0]), int(cols[-1] + 1)
    rows = np.flatnonzero(occupied)
    # Keep adjacent lines together if even a single stroke crosses their gap.
    groups = np.split(rows, np.flatnonzero(np.diff(rows) > 3) + 1)
    bands = [(int(g[0]), int(g[-1] + 1)) for g in groups]
    if len(bands) < 2 or bands[0][0] < 1 or bands[-1][1] >= SIZE[1]:
        raise ValueError(f"Missing transparent band margins on page {page}")
    if page <= 2:
        bands = [bands[0], (bands[1][0], bands[-1][1])]
    if any((top, top + FRAME_HEIGHT) not in bands for top in titles):
        raise ValueError(f"Frame touches a line on page {page}")
    if any(not any(a <= t < b <= z and a not in titles for a, z in bands)
           for *_, t, b in areas):
        raise ValueError(f"Hit area crosses a band on page {page}")

    width, height = ((OPENING_BODY_WIDTH, OPENING_HEIGHT_WITH_FRAME)
                     if page <= 2 else (BODY_WIDTH, BODY_HEIGHT))
    scale = width / (right - left)
    if not 0 < left < right < SIZE[0] or max(width, FRAME_WIDTH) > READING_SIZE[0]:
        raise ValueError(f"Invalid reading width on page {page}")
    # Keep letters and circles proportional. Add any spare height to blank
    # gaps only, treating each title as a fixed-height independent band.
    fixed = FRAME_HEIGHT * len(titles)
    span = (bands[-1][1] - bands[0][0] - fixed) * scale + fixed
    extra = (height - span) / (len(bands) - 1)
    # On the opening pair the only gap is between frame and seven-line block.
    if page <= 2:
        if height - fixed - (bands[-1][1] - bands[-1][0]) * scale < 240:
            raise ValueError(f"Opening frame too close to text on page {page}")
    elif extra < 0:
        raise ValueError(f"Insufficient vertical space on page {page}")
    y = (READING_SIZE[1] - height) / 2
    result = [page, left, right, width]
    previous = bands[0][0]
    gaps = []
    last_end = None
    for top, bottom in bands:
        y += (top - previous) * scale
        if last_end is not None:
            gaps.append(round(y) - last_end)
        values = [top, bottom, round(y)]
        if top in titles:
            values.append(titles[top])
        result.append(",".join(map(str, values)))
        band_height = (bottom - top) * (1 if top in titles else scale)
        last_end = round(y) + band_height
        y += band_height + extra
        previous = bottom
    # Short screens shrink the same gaps proportionally down to the original
    # canvas height. Even there, the padded source bands must not overlap.
    if page > 2:
        compact_ratio = 1 - (READING_SIZE[1] - SIZE[1]) / sum(gaps)
        if compact_ratio * min(gaps) < 3 * scale:
            raise ValueError(f"Insufficient space between lines on compact page {page}")
    return "\t".join(map(str, result))


def measure(page, rows, png, records):
    frames = []
    centers = {}
    for record in records.splitlines():
        kind, *fields = record.split()
        if kind == "title":
            frames.append(int(fields[0]))
        else:
            line, surah, ayah, cx, cy, radius = map(int, fields)
            centers[line, surah, ayah] = (cx, cy, radius)
    areas = page_bounds(page, rows, centers)
    with Image.open(png) as im:
        if im.size != SIZE or im.mode != "P":
            raise ValueError(f"Unexpected bitmap on page {page}")
        layout = reading_layout(page, np.asarray(im), areas, frames)
    return areas, len(frames), len(centers), layout


def render(exe, generator, source, page, rows, target):
    png = target / f"{page}.png"
    metadata = "".join(
        f'{line} {s} {a} {x} {right} {y} {bottom} {kind} "{generator / "res/fonts" / font}" {code}\n'
        for line, s, a, pos, x, right, y, bottom, kind, font, code in rows
    )
    result = subprocess.run([exe, str(page), source / png.name,
                             ROOT / "design/surah-title-floral-mask.png", png],
                            text=True, input=metadata, capture_output=True)
    if result.returncode:
        raise RuntimeError(f"Page {page}: {result.stderr.strip()}")
    return measure(page, rows, png, result.stdout)


def main(generator, source, bounds_file, target):
    if source.resolve() == target.resolve():
        raise ValueError("Keep the Docker output intact")
    target.mkdir(parents=True, exist_ok=True)
    bounds = read_bounds(generator, bounds_file)
    mapping = {}
    layouts = []
    titles = markers = 0
    with TemporaryDirectory() as tmp, ProcessPoolExecutor(max_workers=4) as pool:
        exe = Path(tmp) / "mushaf_ink"
        flags = subprocess.check_output(["pkg-config", "--cflags", "--libs", "opencv4", "libpng", "gdlib"], text=True)
        subprocess.run(["g++", "-std=c++17", "-O3", str(ROOT / "tools/mushaf_ink.cpp"),
                        "-o", exe, *shlex.split(flags)], check=True)
        jobs = {p: pool.submit(render, exe, generator, source, p, bounds[p], target) for p in range(1, 605)}
        for page, job in jobs.items():
            areas, count_titles, count_markers, layout = job.result()
            layouts.append(layout)
            mapping[str(page)] = areas
            titles += count_titles
            markers += count_markers
            if page % 50 == 0:
                print(f"Rendered {page}/604", flush=True)
    if titles != 114 or markers != 6236:
        raise ValueError(f"Expected 114 titles and 6236 markers, got {titles} and {markers}")
    (target / "original_png_ayah_bounds.json").write_text(
        json.dumps(mapping, separators=(",", ":")) + "\n")
    (target / "reading_layout.tsv").write_text("\n".join(layouts) + "\n")
    print(f"PASS: 604 pages, {titles} titles, {markers} markers")


if __name__ == "__main__":
    main(*(Path(argument) for argument in sys.argv[1:]))
