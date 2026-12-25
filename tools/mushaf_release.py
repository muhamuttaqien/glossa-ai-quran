"""Build and verify the v1 Mushaf data release without editing the Android source assets."""

import argparse
from hashlib import sha256
import json
from pathlib import Path
import shutil
from struct import pack
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
OUTPUT = ROOT / "build/mushaf-delivery"
TAG = "mushaf-2600-v1"
MANIFEST = "manifest.json"
PIN = Path(__file__).with_name(TAG + ".sha256")
PAGES = range(1, 605)
BUNDLED = 3
WIDTH, HEIGHT = 2600, 4206
MAPS = ("reading_layout.tsv", "original_png_ayah_bounds.json", "touch_edges.json")
HEADER = b"\x89PNG\r\n\x1a\n" + pack(">I4sII", 13, b"IHDR", WIDTH, HEIGHT)


def check(condition, message):
    if not condition:
        raise ValueError(message)


def digest(path):
    with path.open("rb") as stream:
        result = sha256()
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            result.update(chunk)
    return result.hexdigest()


def ranges():
    # Keep the last 31 pages together instead of creating a single-page pack.
    for start in range(BUNDLED + 1, 604, 30):
        yield range(start, 605 if start + 30 == 604 else start + 30)


def filename(pages):
    return f"pages-{pages[0]:03}-{pages[-1]:03}.zip"


def read_page(number):
    path = ASSETS / "mushaf" / f"{number}.png"
    data = path.read_bytes()
    check(data.startswith(HEADER), f"Unexpected artwork or dimensions at page {number}")
    return data


def create_release(folder):
    folder.mkdir()
    pages = []
    packages = []
    source = ASSETS / "mushaf"
    check({p.name for p in source.glob("*.png")} == {f"{n}.png" for n in PAGES},
          "Expected exactly 604 numbered PNGs")
    for number in PAGES:
        data = read_page(number)
        pages.append(dict(page=number, size=len(data), sha256=sha256(data).hexdigest()))
    for numbers in ranges():
        path = folder / filename(numbers)
        with ZipFile(path, "x") as archive:
            for n in numbers:
                # Fixed timestamp, permissions and stored PNGs give reproducible bytes.
                info = ZipInfo(f"{n}.png")
                info.create_system = 3
                info.external_attr = 0o100644 << 16
                archive.writestr(info, read_page(n))
        packages.append(dict(file=path.name, first=numbers[0], last=numbers[-1],
                             size=path.stat().st_size, sha256=digest(path)))
    manifest = dict(schema=1, version=TAG, width=WIDTH, height=HEIGHT, bundledThrough=BUNDLED,
                    baseUrl=f"https://github.com/muhamuttaqien/glossa-ai-quran/releases/download/{TAG}/",
                    maps={name: digest(source / name) for name in MAPS},
                    packages=packages, pages=pages)
    (folder / MANIFEST).write_bytes((json.dumps(manifest, separators=(",", ":")) + "\n").encode())


def verify(folder):
    path = folder / MANIFEST
    check(digest(path) == PIN.read_text().strip(), "Manifest differs from the trusted v1 checksum")
    manifest = json.loads(path.read_bytes())
    check([p["page"] for p in manifest["pages"]] == list(PAGES), "Invalid page order")
    for name in MAPS:
        check(digest(ASSETS / "mushaf" / name) == manifest["maps"][name], f"{name} changed")
    check({p.name for p in folder.iterdir()} == {MANIFEST, *(filename(r) for r in ranges())},
          "Unexpected or missing release files")
    for row in manifest["pages"]:
        data = read_page(row["page"])
        check(len(data) == row["size"] and sha256(data).hexdigest() == row["sha256"],
              f"Page {row['page']} differs from the manifest")
    for numbers, record in zip(ranges(), manifest["packages"], strict=True):
        path = folder / filename(numbers)
        check(record == dict(file=path.name, first=numbers[0], last=numbers[-1],
                             size=path.stat().st_size, sha256=digest(path)), f"Invalid pack {path.name}")
        with ZipFile(path) as archive:
            check(archive.namelist() == [f"{n}.png" for n in numbers], f"Wrong pages in {path.name}")
            for n in numbers:
                check(archive.read(f"{n}.png") == read_page(n), f"Page {n} differs from the source")
    print(f"Verified {len(PAGES)} pages, {len(manifest['packages'])} packs and {len(MAPS)} maps.")


def build():
    OUTPUT.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=OUTPUT) as temp:
        release = Path(temp) / "release"
        create_release(release)
        verify(release)
        assets = Path(temp) / "assets"
        external = {ASSETS / "mushaf" / f"{n}.png" for n in PAGES if n > BUNDLED}
        for src in ASSETS.rglob("*"):
            if src.is_file() and src not in external:
                target = assets / src.relative_to(ASSETS)
                target.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(src, target)
        shutil.copyfile(release / MANIFEST, assets / "mushaf" / MANIFEST)
        for directory in (release, assets):
            dest = OUTPUT / directory.name
            if dest.exists():
                shutil.rmtree(dest)
            directory.rename(dest)
    print(f"Prepared Android assets and separate release files under {OUTPUT}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=["build", "verify"])
    parser.add_argument("--directory", type=Path, default=OUTPUT / "release",
                        help="directory of downloaded release files for verification")
    args = parser.parse_args()
    if args.action == "build":
        build()
    else:
        verify(args.directory)
