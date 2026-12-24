"""Record the complete visible ink bounds for responsive, uncropped page display.

Usage: python3 tools/export_mushaf_visible_bounds.py APP_MUSHAF_DIR
The resulting JSON is written beside the bundled page images.
"""

import json
import sys
from pathlib import Path

from PIL import Image


def main(directory: Path) -> None:
    bounds = {}
    for page in range(1, 605):
        with Image.open(directory / f"{page}.png") as image:
            box = image.convert("RGBA").getchannel("A").getbbox()
            if box is None:
                raise ValueError(f"Page {page} has no visible artwork")
            bounds[str(page)] = box
    (directory / "visible_bounds.json").write_text(
        json.dumps(bounds, separators=(",", ":")) + "\n"
    )
    print(f"Recorded visible bounds for {len(bounds)} pages")


if __name__ == "__main__":
    main(Path(sys.argv[1]))
