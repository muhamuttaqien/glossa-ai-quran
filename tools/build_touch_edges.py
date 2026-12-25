"""Index original word boxes only where two displayed ayah segments intersect."""
import json
import sys
from collections import defaultdict
from itertools import combinations
from pathlib import Path

ASSETS = Path(__file__).resolve().parents[1] / 'app/src/main/assets/mushaf'


def build(source):
    pages = json.loads((ASSETS / 'original_png_ayah_bounds.json').read_text())
    needed = set()
    for page, segments in pages.items():
        for a, b in combinations(segments, 2):
            if a[1:3] == b[1:3]:
                continue
            if max(a[3], b[3]) < min(a[4], b[4]) and max(a[5], b[5]) < min(a[6], b[6]):
                for row in (a, b):
                    needed.add((int(page), *row[:3]))
    edges = defaultdict(list)
    found = set()
    for line in source.read_text().splitlines():
        page, row, surah, ayah, _, left, right, top, bottom, kind = line.split()
        key = tuple(map(int, (page, row, surah, ayah)))
        if key in needed:
            found.add(key)
            # Some RTL pause glyphs have reversed horizontal endpoints in the export.
            x1, x2 = sorted((int(left), int(right)))
            if not (0 <= x1 < x2 <= 2600 and 0 <= int(top) < int(bottom) <= 4206):
                raise ValueError(f'Invalid touch bounds for {key}')
            edges[page].append([*key[1:], x1, x2, int(top), int(bottom)])
    if found != needed:
        raise ValueError('Incomplete generator bounds')
    (ASSETS / 'touch_edges.json').write_text(json.dumps(edges, separators=(',', ':')) + '\n')


if __name__ == '__main__':
    build(Path(sys.argv[1]))
