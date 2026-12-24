"""Convert reviewed Juz 1–10 notes (UTF-8 plain text exports) to ordered word rows."""
import argparse
import re
from pathlib import Path

OUTPUT = Path(__file__).resolve().parents[1] / "app/src/main/assets/morphology"
REFERENCES = {
    1: [f"1:{i}" for i in range(1, 8)] + [f"2:{i}" for i in range(1, 142)],
    2: [f"2:{i}" for i in range(142, 253)],
    3: [f"2:{i}" for i in range(253, 287)] + [f"3:{i}" for i in range(1, 93)],
    4: [f"3:{i}" for i in range(93, 201)] + [f"4:{i}" for i in range(1, 24)],
    5: [f"4:{i}" for i in range(24, 148)],
    6: [f"4:{i}" for i in range(148, 177)] + [f"5:{i}" for i in range(1, 82)],
    7: [f"5:{i}" for i in range(82, 121)] + [f"6:{i}" for i in range(1, 111)],
    8: [f"6:{i}" for i in range(111, 166)] + [f"7:{i}" for i in range(1, 88)],
    9: [f"7:{i}" for i in range(88, 207)] + [f"8:{i}" for i in range(1, 41)],
    10: [f"8:{i}" for i in range(41, 76)] + [f"9:{i}" for i in range(1, 93)],
}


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
            match = re.fullmatch(r"(\d+)\. (\S+) = (.+)", line)
            if not match:
                break
            position, arabic, meaning = match.groups()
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
    parser.add_argument("exports", type=Path, nargs="+", help="Plain-text files in Juz order starting with Juz 1")
    args = parser.parse_args()
    if len(args.exports) > len(REFERENCES):
        parser.error(f"Expected at most {len(REFERENCES)} files")
    exports = [convert(path, juz) for juz, path in enumerate(args.exports, 1)]
    OUTPUT.mkdir(parents=True, exist_ok=True)
    for number, data in enumerate(exports, 1):
        (OUTPUT / f"juz{number}.tsv").write_text(data, encoding="utf-8")
        print(f"Juz {number}: {len(REFERENCES[number])} ayahs, {sum(not s.startswith('#') for s in data.splitlines())} words")
