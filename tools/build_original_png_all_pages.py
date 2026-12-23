"""Build Glossa pages from the original 1300 px Docker PNGs and glyph export.

python3 tools/build_original_png_all_pages.py SOURCE_DIR BOUNDS_TSV TARGET_DIR
Use export_original_png_bounds.sql after generating pages 1..604. Source
artwork is read-only. The app uses one pixel coordinate system on every page.
"""
import json
import sys
from collections import defaultdict
from concurrent.futures import ProcessPoolExecutor
from functools import lru_cache
from math import ceil, floor
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw

from build_highres_mushaf import MOTIF, RED

ROOT = Path(__file__).resolve().parent.parent
SIZE = (1300, 2103)
FRAME_WIDTH, FRAME_HEIGHT = 1236, 124
RADIUS = 40
# The two opening pages use a smaller typeface (70 vs 94 px markers).
# Center their seven-line block on the same canvas, using one isotropic scale.
OPENING_SCALE = 4 / 3
OPENING_TOP = 175
OPENING_BOTTOM = 1000
OPENING_WIDTH = round(SIZE[0] * OPENING_SCALE)
OPENING_HEIGHT = round((OPENING_BOTTOM - OPENING_TOP) * OPENING_SCALE)
OPENING_X = (SIZE[0] - OPENING_WIDTH) // 2
OPENING_Y = 613


def read_bounds(path):
    pages = defaultdict(list)
    for row in path.read_text().splitlines():
        fields = row.split("\t")
        if len(fields) != 10:
            raise ValueError(f"Invalid generator bounds row: {row[:80]}")
        values = tuple(map(int, fields[:9]))
        pages[values[0]].append((*values[1:], fields[9]))
    if set(pages) != set(range(1, 605)):
        raise ValueError("Generator bounds must cover pages 1–604")
    old = json.loads((ROOT / "app/src/main/assets/mushaf/ayah_bounds.json").read_text())
    total_ends = 0
    for page in range(1, 605):
        refs = {(row[1], row[2]) for row in pages[page]}
        expected = {(row[1], row[2]) for row in old[str(page)]}
        ends = [(row[1], row[2]) for row in pages[page] if row[-1] == "end"]
        if refs != expected or set(ends) != expected or len(ends) != len(expected):
            raise ValueError(f"Page {page}: verse identities or end markers disagree")
        total_ends += len(ends)
    if total_ends != 6236:
        raise ValueError(f"Expected 6,236 verse markers, found {total_ends}")
    return pages


def body_point(page, x, y):
    if page > 2:
        return x, y
    return (OPENING_X + x * OPENING_WIDTH / SIZE[0],
            OPENING_Y + (y - OPENING_TOP) * OPENING_HEIGHT / (OPENING_BOTTOM - OPENING_TOP))


@lru_cache
def ring_templates(source):
    # A few ornaments touch a neighbouring word. Isolate just the ornament
    # using clean examples of the same printed size from this edition.
    masks = []
    for page, x, y, w, h in [
        (3, 317, 298, 101, 93), (578, 525, 310, 98, 90), (566, 1008, 1391, 101, 93)
    ]:
        ink = np.asarray(Image.open(source / f"{page}.png")) > 0
        _, labels, stats, _ = cv2.connectedComponentsWithStats(ink.astype("uint8"))
        index, = np.where(np.all(stats[:, :4] == [x, y, w, h], axis=1))[0]
        masks.append((labels[y:y+h, x:x+w] == index).astype("uint8"))
    return masks


def remove_ring(source, ink, labels, stats, row):
    _, surah, ayah, _, x1, x2, y1, y2, _ = row
    for index in np.unique(labels[y1:y2, x1:x2]):
        x, y, w, h, count = map(int, stats[index])
        if (74 <= w <= 105 and 70 <= h <= 93 and 900 <= count <= 1610
                and x1 - 4 <= x <= x2 - w + 14 and y1 - 4 <= y <= y2 - h + 4):
            mask = labels[y:y+h, x:x+w] == index
            break
    else:
        # Match in a small window around the exported end glyph. Do not
        # clear its bounding box, which also contains the printed number.
        left, top = x1 - 15, y1 - 10
        patch = (ink[top:y2+10, left:x2+15] > 0).astype("uint8")
        matches = []
        for sample in ring_templates(source):
            scores = cv2.matchTemplate(patch, sample, cv2.TM_CCORR)
            _, overlap, _, pos = cv2.minMaxLoc(scores)
            matches.append((overlap / sample.sum(), pos, sample))
        score, (dx, dy), sample = max(matches, key=lambda item: item[0])
        if score < .93:
            raise ValueError(f"Uncertain ornament at {surah}:{ayah}: {score:.3f}")
        x, y = left + dx, top + dy
        h, w = sample.shape
        # Include subpixel variations of the outline only on its own
        # connected component, leaving nearby letters and digits intact.
        segment = labels[y:y+h, x:x+w]
        index = np.bincount(segment[sample > 0]).argmax()
        mask = (segment == index) & (cv2.dilate(sample, np.ones((3, 3), "uint8")) > 0)
    crop = ink[y:y+h, x:x+w]
    crop[mask] = 0
    if not crop[h//4:3*h//4, w//4:3*w//4].any():
        raise ValueError(f"Missing numeral at {surah}:{ayah}")
    return x + w//2, y + h//2


@lru_cache
def banner():
    frame = Image.new("L", (FRAME_WIDTH, FRAME_HEIGHT))
    ImageDraw.Draw(frame).rectangle((0, 0, FRAME_WIDTH - 1, FRAME_HEIGHT - 1),
                                    outline=255, width=4)
    for start, end in [(0, 82), (272, 357)]:
        width = round((end - start) * FRAME_HEIGHT / MOTIF.height)
        alpha = MOTIF.getchannel("A").crop((start, 0, end, MOTIF.height))
        mask = alpha.resize((width * 4, FRAME_HEIGHT * 4), Image.Resampling.LANCZOS)
        mask = mask.point(lambda v: 255 if v >= 128 else 0)
        mask = mask.resize((width, FRAME_HEIGHT), Image.Resampling.LANCZOS)
        frame.paste(255, (0 if not start else FRAME_WIDTH - width, 0), mask)
    return frame


@lru_cache
def circle():
    size = 2 * RADIUS + 1
    image = Image.new("L", (size * 4, size * 4))
    ImageDraw.Draw(image).ellipse((0, 0, size * 4 - 1, size * 4 - 1), outline=255, width=16)
    return image.resize((size, size), Image.Resampling.LANCZOS)


def extract_titles(ink, labels, stats):
    titles = []
    for index, (x, y, w, h, area) in enumerate(stats):
        if (x, w, h, area) != (67, 1162, 141, 52048):
            continue
        y, h = int(y), int(h)
        strip = ink[y:y+h, 450:850].copy()
        strip[labels[y:y+h, 450:850] == index] = 0
        title = Image.fromarray(strip)
        rect = title.getbbox()
        if not rect or rect[0] < 8 or rect[2] > 392 or rect[1] < 3 or rect[3] > 137:
            raise ValueError(f"Clipped title at {y}: {rect}")
        title = title.crop(rect)
        # Preserve aspect ratio. Reserve at least ten pixels above and below.
        scale = min(1.35, (FRAME_HEIGHT - 20) / title.height, 520 / title.width)
        titles.append((y + h//2, title.resize(
            (round(title.width * scale), round(title.height * scale)), Image.Resampling.LANCZOS
        )))
        ink[y:y+h] = 0
    return titles


def page_bounds(page, rows, centers):
    groups = defaultdict(list)
    for line, surah, ayah, _, x1, x2, y1, y2, kind in rows:
        key = line, surah, ayah
        if kind == "end":
            cx, cy = centers[key]
            groups[key].append((cx - RADIUS, cx + RADIUS + 1, cy - RADIUS, cy + RADIUS + 1))
        else:
            left, top = body_point(page, min(x1, x2), min(y1, y2))
            right, bottom = body_point(page, max(x1, x2), max(y1, y2))
            groups[key].append((floor(left), ceil(right), floor(top), ceil(bottom)))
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


# Logical reader canvas shared with MushafPageFit. These are layout units, not
# resampled pixels. The Android canvas scales each source band only once.
READING_SIZE = (1300, 2360)
BODY_WIDTH, BODY_HEIGHT = 1230, 2304
OPENING_BODY_WIDTH, OPENING_HEIGHT_WITH_FRAME = 1080, 1344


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
        if (x.min() < 404 or x.max() >= 896 or y.min() < 9 or y.max() >= FRAME_HEIGHT - 9
                or (strip[6:-6, 400:900] >= 128).any()):
            raise ValueError(f"Title cannot be isolated on page {page}")
        titles[top] = int(y.max() - y.min() + 1)
        mask[top:bottom] = False

    cols = np.flatnonzero(mask.any(axis=0))
    left, right = int(cols[0]), int(cols[-1] + 1)
    rows = np.flatnonzero(occupied)
    # Keep adjacent lines together if even a single stroke crosses their gap.
    groups = np.split(rows, np.flatnonzero(np.diff(rows) > 2) + 1)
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
    if scale < 1 or max(width, FRAME_WIDTH) > READING_SIZE[0]:
        raise ValueError(f"Invalid reading width on page {page}")
    # Keep letters and circles proportional. Add any spare height to blank
    # gaps only, treating each title as a fixed-height independent band.
    fixed = FRAME_HEIGHT * len(titles)
    span = (bands[-1][1] - bands[0][0] - fixed) * scale + fixed
    extra = (height - span) / (len(bands) - 1)
    # On the opening pair the only gap is between frame and seven-line block.
    if page <= 2:
        if height - fixed - (bands[-1][1] - bands[-1][0]) * scale < 120:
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
        if compact_ratio * min(gaps) < 2 * scale:
            raise ValueError(f"Insufficient space between lines on compact page {page}")
    return "\t".join(map(str, result))


def render(source, page, rows, target):
    cv2.setNumThreads(1)
    with Image.open(source / f"{page}.png") as image:
        if image.size != SIZE or image.mode != "P" or image.info.get("transparency") != 0:
            raise ValueError(f"Unexpected Docker PNG on page {page}")
        ink = 255 - np.asarray(image.convert("L"))
    _, labels, stats, _ = cv2.connectedComponentsWithStats((ink > 0).astype("uint8"))
    titles = extract_titles(ink, labels, stats)
    centers = {}
    for row in rows:
        if row[-1] == "end":
            x, y = remove_ring(source, ink, labels, stats, row)
            centers[row[:3]] = tuple(round(v) for v in body_point(page, x, y))
    body = Image.fromarray(ink)
    if page <= 2:
        left, top, right, bottom = body.getbbox()
        if (top < OPENING_TOP or bottom > OPENING_BOTTOM or
                body_point(page, left, top)[0] < 0 or body_point(page, right, bottom)[0] > SIZE[0]):
            raise ValueError(f"Opening crop would clip page {page}")
        block = body.crop((0, OPENING_TOP, SIZE[0], OPENING_BOTTOM)).resize(
            (OPENING_WIDTH, OPENING_HEIGHT), Image.Resampling.LANCZOS)
        body = Image.new("L", SIZE)
        body.paste(block, (OPENING_X, OPENING_Y))
    ornaments = Image.new("L", SIZE)
    frame_tops = []
    for cy, title in titles:
        if page <= 2:
            cy = 450
        top = cy - FRAME_HEIGHT//2
        frame_tops.append(top)
        if body.crop((0, top, SIZE[0], top + FRAME_HEIGHT)).getbbox():
            raise ValueError(f"Frame overlaps text on page {page}")
        body.paste(title, ((SIZE[0] - title.width)//2, cy - title.height//2))
        ornaments.paste(banner(), ((SIZE[0] - FRAME_WIDTH)//2, top))
    for cx, cy in centers.values():
        ornaments.paste(circle(), (cx - RADIUS, cy - RADIUS))

    # Two alpha ramps retain the original grayscale ink levels and Glossa red.
    # Only the antialiasing of newly resized artwork needs intermediate levels.
    pixels = np.asarray(body) >> 1
    red = np.asarray(ornaments) >> 1
    # Where a trace of printed ink reaches a ring, the ink wins.
    np.copyto(pixels, red + 128, where=(red > 0) & (pixels == 0))
    output = Image.fromarray(pixels)
    output.putpalette([0, 0, 0] * 128 + list(RED[:3]) * 128)
    alpha = bytes([*range(0, 254, 2), 255] * 2)
    output.save(target / f"{page}.png", transparency=alpha, optimize=True)
    areas = page_bounds(page, rows, centers)
    return areas, len(titles), len(centers), reading_layout(page, pixels, areas, frame_tops)


def main(source, bounds_file, target):
    if source.resolve() == target.resolve():
        raise ValueError("Keep the Docker output intact")
    target.mkdir(parents=True, exist_ok=True)
    bounds = read_bounds(bounds_file)
    mapping = {}
    layouts = []
    titles = markers = 0
    with ProcessPoolExecutor(max_workers=4) as pool:
        jobs = {p: pool.submit(render, source, p, bounds[p], target) for p in range(1, 605)}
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
    main(*(Path(argument) for argument in sys.argv[1:4]))
