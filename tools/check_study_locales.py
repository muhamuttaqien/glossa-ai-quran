"""Check offline study files against the original ordered notes, without network access."""
from collections import Counter
from pathlib import Path
import re

from import_morphology import REFERENCES

ROOT = Path(__file__).resolve().parents[1] / "app/src/main/assets/morphology"


def rows(name):
    for line in (ROOT / name).read_text(encoding="utf-8").splitlines():
        if line.strip() and not line.startswith("#"):
            yield line.split("\t")


def check():
    glossary = list(rows("grammar.tsv"))
    cards = list(rows("cards.tsv"))
    names = {row[0] for row in glossary}
    assert len(names) == len(glossary) == len(cards) == 169
    assert names == {row[0] for row in cards}
    for name, definition, arabic, examples, sentence, analysis, explanation in cards:
        examples = examples.split("/")
        assert len(examples) == 3
        assert all(x.strip() for x in (definition, *examples, sentence, analysis)), name
        for text in (arabic, explanation):
            assert re.search("[ء-ي]", text) and not re.search("[A-Za-z]", text), name

    positions = Counter()
    glosses = {}
    counts = (
        2522, 2578, 2622, 2506, 2579, 2503, 2774, 2566, 2486, 2389,
        2657, 2693, 2613, 2499, 2684, 2747, 2443, 2641, 2611, 2554,
        2582, 2638, 2627, 2520, 2668, 2612, 2528, 2618, 2661, 2308,
    )
    assert len(counts) == len(REFERENCES)
    for juz, expected in enumerate(counts, 1):
        source = list(rows(f"juz{juz}.tsv"))
        notes = list(rows(f"gloss{juz}.tsv"))
        assert len(notes) == len(source) == expected
        assert [word[0] for i, word in enumerate(source)
                if i == 0 or word[0] != source[i - 1][0]] == REFERENCES[juz], juz
        for word, (key, indonesian, arabic) in zip(source, notes):
            ref = word[0]
            positions[ref] += 1
            assert key == f"{ref}:{positions[ref]}", key
            assert re.search("[A-Za-z]", indonesian) and "??" not in indonesian, key
            assert re.search("[ء-ي]", arabic) and not re.search("[A-Za-z]", arabic), key
            assert indonesian == " ".join(indonesian.split()), key
            assert not re.search(r"orang-oang|orang-oarng|sesunguhnya|dmikian|apai neraka|nereka|dam Allah|RAsul", indonesian), key
            if key in ("4:3:24", "4:24:7", "4:25:13", "4:36:24"):
                assert "المملوكون" in arabic, key
            if key == "4:33:10":
                assert "الحلف" in arabic
            assert len(word) in (3, 4) and all(field.strip() for field in word), key
            if key == "37:130:3":
                assert word[1] == "إِلْ يَاسِينَ", key
            if key == "114:6:2":
                assert arabic == "جماعة الجن", key
            glosses[key] = indonesian
            if len(word) == 3:
                assert ref in ("2:1", "3:1")
                continue
            for term in word[3].split("; "):
                assert term in names or term == "Majrur", (key, term)
    assert len(positions) == 6236 and len(glosses) == 77429
    # Regression checks for a source split, nulls and the final word after realignment.
    for key, expected in {"2:2:4": "keraguan", "2:181:3": "setelah", "2:181:11": "Allah",
                          "2:197:29": "akal budi", "4:147:11": "Maha Mengetahui",
                          "4:24:3": "para perempuan", "4:56:2": "orang-orang yang",
                          "7:36:8": "neraka", "9:24:29": "dan Allah",
                          "4:148:1": "tidak", "5:100:12": "wahai para pemilik",
                          "7:1:1": "Alif Lām Mīm Ṣād", "8:6:4": "setelah",
                          "8:6:5": "menjadi jelas", "9:92:23": "mereka infakkan",
                          "9:93:1": "hanyalah", "13:37:8": "setelah apa yang",
                          "13:37:9": "datang kepadamu", "18:86:16": "dua tanduk",
                          "37:130:3": "Ilyas", "37:131:1": "sesungguhnya Kami",
                          "61:7:12": "dan Allah", "114:6:3": "dan manusia"}.items():
        assert glosses[key] == expected, key
    print(f"Checked {len(positions)} verses, {len(glosses)} words and {len(cards)} cards")


if __name__ == "__main__":
    check()
