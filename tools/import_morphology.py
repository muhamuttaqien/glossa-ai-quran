"""Convert reviewed Juz 1–30 notes (UTF-8 plain text exports) to ordered word rows."""
import argparse
import json
import re
from pathlib import Path

OUTPUT = Path(__file__).resolve().parents[1] / "app/src/main/assets/morphology"
# Canonical verse boundaries from JuzIndex.kt, separate from the page-based reading plan.
JUZ_STARTS = (
    "1:1", "2:142", "2:253", "3:93", "4:24", "4:148",
    "5:82", "6:111", "7:88", "8:41", "9:93", "11:6",
    "12:53", "15:1", "17:1", "18:75", "21:1", "23:1",
    "25:21", "27:56", "29:46", "33:31", "36:28", "39:32",
    "41:47", "46:1", "51:31", "58:1", "67:1", "78:1",
)


def juz_references():
    surahs = json.loads((OUTPUT.parent / "surahs.json").read_text(encoding="utf-8"))
    verses = [f"{s['number']}:{ayah}" for s in surahs for ayah in range(1, s["numberOfAyahs"] + 1)]
    offsets = [verses.index(first) for first in JUZ_STARTS] + [len(verses)]
    return {j: verses[start:end] for j, (start, end) in enumerate(zip(offsets, offsets[1:]), 1)}


REFERENCES = juz_references()


def convert(source: Path, juz: int) -> str:
    lines = [s.strip() for s in source.read_text(encoding="utf-8-sig").splitlines() if s.strip()]
    glossary = {
        line.split("\t", 1)[0]
        for line in (OUTPUT / "grammar.tsv").read_text(encoding="utf-8").splitlines()
        if line and not line.startswith("#")
    }
    # Match the same alias used when the app looks up each term card.
    if "Majrur / Isim Majrur" in glossary:
        glossary.add("Majrur")
    cursor = 0
    rows = []
    for ref in REFERENCES[juz]:
        if cursor + 1 >= len(lines):
            raise ValueError(f"Missing heading or text for {ref}")
        if not lines[cursor].startswith(f"{ref} — "):
            raise ValueError(f"Expected heading for {ref} at {lines[cursor]!r}")
        verse = lines[cursor + 1]
        cursor += 2
        words = []
        while cursor < len(lines):
            line = lines[cursor]
            # A standalone slash separates two rows in the original 2:24 notes.
            if ref == "2:24" and line == "/":
                cursor += 1
                continue
            # The third entry of 37:130 is written with an internal space.
            match = re.fullmatch(r"(\d+)\. (\S+(?: \S+)?) = (.+)", line)
            if not match:
                break
            position, arabic, meaning = match.groups()
            if " " in arabic and (ref, position, arabic) != ("37:130", "3", "إِلْ يَاسِينَ"):
                raise ValueError(f"Unexpected multi-part entry at {ref}, word {position}")
            gloss, _, grammar = meaning.partition(" — ")
            if int(position) != len(words) + 1 or "\t" in line or not gloss:
                raise ValueError(f"Invalid word at {ref}: {line!r}")
            if not grammar and ref not in {"2:1", "3:1"}:
                raise ValueError(f"Missing grammar at {ref}, word {position}")
            if grammar:
                for term in grammar.split("; "):
                    if term not in glossary:
                        raise ValueError(f"Unknown term at {ref}, word {position}: {term!r}")
            words.append(arabic)
            fields = [ref, arabic, gloss]
            if grammar:
                fields.append(grammar)
            rows.append("\t".join(fields))
            cursor += 1
        if not words or " ".join(words) != verse:
            raise ValueError(f"Word sequence does not match the complete Arabic text at {ref}")

    if cursor >= len(lines) or lines[cursor] != "Notes on Grammar Terminology" or not any(
        s.startswith("Tanzil Quran Text") for s in lines[cursor:]
    ):
        raise ValueError("Missing notes or attribution")
    notes = [
        f"Glossa AI — Juz {juz} study notes. Fields: surah:ayah, Arabic, English, optional grammar.",
        *lines[cursor:],
        "https://tanzil.net/ • https://corpus.quran.com/download/",
        "MASAQ v6: https://doi.org/10.17632/9yvrzxktmr.6 • https://creativecommons.org/licenses/by-nc/3.0/",
    ]
    return "\n".join([*("# " + note for note in notes), *rows]) + "\n"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--start-juz", type=int, default=1, choices=REFERENCES, metavar="JUZ")
    parser.add_argument("exports", type=Path, nargs="+", help="Consecutive plain-text files in Juz order")
    args = parser.parse_args()
    if args.start_juz + len(args.exports) - 1 > len(REFERENCES):
        parser.error("The supplied files extend past Juz 30")
    exports = [convert(path, juz) for juz, path in enumerate(args.exports, args.start_juz)]
    OUTPUT.mkdir(parents=True, exist_ok=True)
    for number, data in enumerate(exports, args.start_juz):
        (OUTPUT / f"juz{number}.tsv").write_text(data, encoding="utf-8")
        print(f"Juz {number}: {len(REFERENCES[number])} ayahs, {sum(not s.startswith('#') for s in data.splitlines())} words")
