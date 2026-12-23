"""Rebuild all 604 app pages from the 1300-pixel Quran.com PNG generator.

Usage:
    python3 tools/build_original_png_all_pages.py SOURCE_DIR BOUNDS_TSV TARGET_DIR

BOUNDS_TSV comes from export_original_png_bounds.sql after the generator has
rendered all pages. Keep its source PNGs unchanged. The 114 printed surah names
and 6,236 printed ayah numerals are reused, never retyped or regenerated.
"""

import json
import sys
from collections import defaultdict
from pathlib import Path

import cv2
import numpy as np
from PIL import Image

from build_original_png_opening_pilot import (
    TITLE_SCALE, crisp_banner, crisp_circle, render as render_opening,
)


SOURCE_SIZE = (1300, 2103)
TARGET_SIZE = (884, 1430)
SCALE_X = TARGET_SIZE[0] / SOURCE_SIZE[0]
SCALE_Y = TARGET_SIZE[1] / SOURCE_SIZE[1]
ROOT = Path(__file__).resolve().parent.parent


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


def marker_centers(alpha, ends, page):
    centers = {}
    for row in ends:
        line, surah, ayah, position, x1, x2, y1, y2, kind = row
        left, top = max(0, x1 - 10), max(0, y1 - 10)
        right, bottom = min(1300, x2 + 10), min(2103, y2 + 10)
        circles = cv2.HoughCircles(
            255 - alpha[top:bottom, left:right], cv2.HOUGH_GRADIENT,
            dp=1, minDist=30, param1=100, param2=27,
            minRadius=24, maxRadius=48,
        )
        if circles is None:
            raise ValueError(f"Page {page}, {surah}:{ayah}: source ring not found")
        middle = ((x1 + x2) / 2, (y1 + y2) / 2)
        cx, cy, _ = min(circles[0], key=lambda item:
                        (item[0] + left - middle[0]) ** 2 +
                        (item[1] + top - middle[1]) ** 2)
        cx, cy = round(float(cx + left)), round(float(cy + top))
        if not (x1 - 5 <= cx <= x2 + 5 and y1 - 8 <= cy <= y2 + 8):
            raise ValueError(f"Page {page}, {surah}:{ayah}: ring outside its glyph box")
        centers[(line, surah, ayah)] = (cx, cy)
    if len(centers) != len(ends):
        raise ValueError(f"Page {page}: duplicate verse markers")
    return centers


def printed_titles(pixels, labels, stats, page):
    frames = [(index, int(y), int(h))
              for index, (x, y, w, h, area) in enumerate(stats)
              if index and (w, h, area) == (1162, 141, 52048) and x == 67]
    # Remove only the source frame component when extracting printed titles.
    title_pixels = pixels.copy()
    for index, _, _ in frames:
        frame_mask = cv2.dilate((labels == index).astype(np.uint8),
                                np.ones((3, 3), np.uint8)).astype(bool)
        title_pixels[frame_mask] = 0
    title_pixels[:, :, 3] = np.minimum(
        title_pixels[:, :, 3], 255 - title_pixels[:, :, 0]
    )
    title_pixels[:, :, :3] = 0
    title_image = Image.fromarray(title_pixels, "RGBA")
    titles = []
    for _, y, height in frames:
        middle = title_image.crop((450, y, 850, y + height))
        box = middle.getbbox()
        if box is None or box[0] < 8 or box[2] > 392 or box[1] < 3 or box[3] > 137:
            raise ValueError(f"Page {page}: source surah title is missing or clipped: {box}")
        titles.append((y, height, middle.crop(box)))
        # Every title occupies its own printed line; clear the black frame and
        # its detached flourishes without touching adjacent verse lines.
        pixels[max(0, y - 2):min(2103, y + height + 2)] = 0
    return titles


def erase_source_ring(pixels, center):
    cx, cy = center
    left, right = max(0, cx - 52), min(1300, cx + 53)
    top, bottom = max(0, cy - 55), min(2103, cy + 56)
    yy, xx = np.ogrid[top:bottom, left:right]
    dx, dy = xx - cx, yy - cy
    numeral = dx * dx + dy * dy <= 18 ** 2
    pixels[top:bottom, left:right][~numeral] = 0


def page_bounds(rows, centers):
    groups = defaultdict(list)
    for line, surah, ayah, position, x1, x2, y1, y2, kind in rows:
        if kind == "end":
            cx, cy = centers[(line, surah, ayah)]
            x1, x2, y1, y2 = cx - 41, cx + 41, cy - 44, cy + 44
        if x2 > x1 and y2 > y1:
            groups[(line, surah, ayah)].append((x1, x2, y1, y2))
    result = []
    for (line, surah, ayah), boxes in groups.items():
        left = max(0, int(min(b[0] for b in boxes) * SCALE_X))
        right = min(TARGET_SIZE[0], int(np.ceil(max(b[1] for b in boxes) * SCALE_X)))
        top = max(0, int(min(b[2] for b in boxes) * SCALE_Y))
        bottom = min(TARGET_SIZE[1], int(np.ceil(max(b[3] for b in boxes) * SCALE_Y)))
        if right <= left or bottom <= top:
            raise ValueError(f"Empty ayah area: {line}, {surah}:{ayah}")
        result.append([line, surah, ayah, left, right, top, bottom])
    result.sort(key=lambda box: (box[0], -box[4]))
    return result


def render_regular(source, page, rows):
    image = Image.open(source / f"{page}.png").convert("RGBA")
    if image.size != SOURCE_SIZE:
        raise ValueError(f"Page {page}: unexpected generator size {image.size}")
    pixels = np.asarray(image).copy()
    alpha = pixels[:, :, 3].copy()
    _, labels, stats, _ = cv2.connectedComponentsWithStats(
        (alpha > 16).astype(np.uint8), 8
    )
    titles = printed_titles(pixels, labels, stats, page)
    ends = [row for row in rows if row[-1] == "end"]
    centers = marker_centers(alpha, ends, page)
    for center in centers.values():
        erase_source_ring(pixels, center)
    pixels[:, :, 3] = np.minimum(pixels[:, :, 3], 255 - pixels[:, :, 0])
    pixels[:, :, :3] = 0
    output = Image.fromarray(pixels, "RGBA").resize(
        TARGET_SIZE, Image.Resampling.LANCZOS
    )
    for y, height, title in titles:
        top = round(y * SCALE_Y)
        bottom = round((y + height) * SCALE_Y) - 1
        title = title.resize(
            (round(title.width * SCALE_X * TITLE_SCALE),
             round(title.height * SCALE_Y * TITLE_SCALE)),
            Image.Resampling.LANCZOS,
        )
        if title.width > 400 or title.height > bottom - top - 18:
            raise ValueError(f"Page {page}: enlarged surah title would touch frame")
        output.alpha_composite(title, ((output.width - title.width) // 2,
                                       (top + bottom - title.height) // 2))
        crisp_banner(output, top, bottom)
    for cx, cy in centers.values():
        crisp_circle(output, round(cx * SCALE_X), round(cy * SCALE_Y))
    return output, page_bounds(rows, centers), len(titles), len(ends)


def main(source, bounds_file, target):
    target.mkdir(parents=True, exist_ok=True)
    bounds = read_bounds(bounds_file)
    for page in (1, 2):
        render_opening(source, page).save(target / f"{page}.png", optimize=True)
    mapping = {}
    titles = 2
    markers = 12
    for page in range(3, 605):
        image, areas, count_titles, count_markers = render_regular(source, page, bounds[page])
        image.save(target / f"{page}.png", optimize=True)
        mapping[str(page)] = areas
        titles += count_titles
        markers += count_markers
        if page % 25 == 0 or page == 604:
            print(f"Rendered {page}/604 pages", flush=True)
    if titles != 114 or markers != 6236:
        raise ValueError(f"Expected 114 titles and 6,236 circles; got {titles}, {markers}")
    (target / "original_png_ayah_bounds.json").write_text(
        json.dumps(mapping, ensure_ascii=False, separators=(",", ":")) + "\n"
    )
    print("PASS: 604 pages, 114 printed titles, 6,236 printed numerals and red circles")


if __name__ == "__main__":
    main(*(Path(argument) for argument in sys.argv[1:4]))
