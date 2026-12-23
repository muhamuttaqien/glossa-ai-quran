"""Import the Arabic Grammar: Concepts and Examples tab from a UTF-8 text export."""
import argparse
from pathlib import Path
import re

OUTPUT = Path(__file__).resolve().parents[1] / "app/src/main/assets/morphology"


def convert(source: Path) -> str:
    lines = [s.strip() for s in source.read_text(encoding="utf-8-sig").splitlines() if s.strip()]
    titles = set()
    rows = ["# Arabic Grammar: Concepts and Examples — term, Arabic, definition, explanation, three examples, sentence, analysis"]
    i = 0
    while i < len(lines):
        if re.fullmatch(r"[^()]+ \([^()]+\)", lines[i]):  # Section heading
            i += 1
            continue
        title = re.fullmatch(r"(.+?) \((.+?)\) — (.+)", lines[i])
        block = lines[i:i + 9]
        if not title or len(block) != 9 or block[2] != "Examples:" or block[6] != "Example in a sentence:":
            raise ValueError(f"Invalid entry at {lines[i]!r}")
        name, arabic, definition = title.groups()
        examples = [*block[3:6], block[7]]
        fields = [name, arabic, definition, block[1], *examples, block[8]]
        if name in titles or any("\t" in s for s in fields) or any(s.count(" — ") != 1 for s in examples):
            raise ValueError(f"Duplicate term or invalid example at {name}")
        titles.add(name)
        rows.append("\t".join(fields))
        i += 9
    if len(titles) != 169:
        raise ValueError(f"Expected 169 terms, got {len(titles)}")
    return "\n".join(rows) + "\n"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("concepts", type=Path)
    data = convert(parser.parse_args().concepts)
    (OUTPUT / "grammar.tsv").write_text(data, encoding="utf-8")
