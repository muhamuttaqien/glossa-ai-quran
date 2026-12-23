"""Convert the two reviewed Juz notes (UTF-8 plain text exports) to ordered word rows."""
import argparse
import re
from pathlib import Path

OUTPUT = Path(__file__).resolve().parents[1] / "app/src/main/assets/morphology"
REFERENCES = {
    1: [f"1:{i}" for i in range(1, 8)] + [f"2:{i}" for i in range(1, 142)],
    2: [f"2:{i}" for i in range(142, 253)],
}


def convert(source: Path, juz: int) -> str:
    lines = [s.strip() for s in source.read_text(encoding="utf-8-sig").splitlines() if s.strip()]
    cursor = 0
    rows = []
    for ref in REFERENCES[juz]:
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
            match = re.fullmatch(r"(\d+)\. (\S+) = (.+)", line)
            if not match:
                break
            position, arabic, meaning = match.groups()
            gloss, _, grammar = meaning.partition(" — ")
            if int(position) != len(words) + 1 or "\t" in line or not gloss:
                raise ValueError(f"Invalid word at {ref}: {line!r}")
            if not grammar and ref != "2:1":
                raise ValueError(f"Missing grammar at {ref}, word {position}")
            words.append(arabic)
            fields = [ref, arabic, gloss]
            if grammar:
                fields.append(grammar)
            rows.append("\t".join(fields))
            cursor += 1
        if not words or " ".join(words) != verse:
            raise ValueError(f"Word sequence does not match the complete Arabic text at {ref}")

    if lines[cursor] != "Notes on Grammar Terminology" or not any(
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
    parser.add_argument("juz1", type=Path)
    parser.add_argument("juz2", type=Path)
    args = parser.parse_args()
    exports = [convert(args.juz1, 1), convert(args.juz2, 2)]
    OUTPUT.mkdir(parents=True, exist_ok=True)
    for number, data in enumerate(exports, 1):
        (OUTPUT / f"juz{number}.tsv").write_text(data, encoding="utf-8")
        print(f"Juz {number}: {len(REFERENCES[number])} ayahs, {sum(not s.startswith('#') for s in data.splitlines())} words")
