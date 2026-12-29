"""Builds catalogue.json from the Android app's Kotlin source.

Reads the five source files the catalogue needs and writes one JSON file the
Rust server can serve. Standard library only. Run from the repository root:

    python tools/catalogue/gen_catalogue.py <repo-root>
"""

import json
import re
import sys
from pathlib import Path

APP_DIR = "app/src/main/java/com/example/textanimation"
OUTPUT = Path(__file__).resolve().parent / "catalogue.json"

EXPECTED_CHARACTERS = 73
EXPECTED_STICK_MOVES = 7
EXPECTED_ANIMATIONS = 27


def extract_characters(rigs_source: str) -> list[dict]:
    """The glyph table in Rigs.kt: one line per character, `char|width|strokes`."""
    match = re.search(r'GLYPHS = """\n(.*?)"""', rigs_source, re.S)
    if match is None:
        raise ValueError("GLYPHS table not found in Rigs.kt")
    characters = []
    for line in match.group(1).splitlines():
        if not line.strip():
            continue
        fields = line.split("|")
        if len(fields) != 3:
            raise ValueError(f"glyph line does not have three fields: {line!r}")
        char, width, strokes = fields
        characters.append(
            {
                "char": char,
                "width": float(width),
                "strokes": len(strokes.split(";")),
            }
        )
    return characters


def extract_stick_moves(sticker_source: str) -> list[dict]:
    """The StickMove enum in spec/Sticker.kt: `NAME("Title")` entries."""
    return [
        {"id": name.lower(), "title": title}
        for name, title in re.findall(r'\b([A-Z_]+)\("([^"]+)"\)', sticker_source)
    ]


def extract_animations(animations_source: str, prompt_source: str) -> list[dict]:
    """Animation entries in scene/Animations.kt, with descriptions from ai/Prompt.kt."""
    looks = dict(re.findall(r'Animation\.([A-Z_]+)\s*->\s*"([^"]*)"', prompt_source))
    animations = []
    entries = re.findall(
        r'^\s*([A-Z_]+)\("([^"]+)",\s*"([^"]+)",\s*"([^"]+)"',
        animations_source,
        re.M,
    )
    for name, animation_id, title, words in entries:
        if name not in looks:
            raise ValueError(f"no description for animation {name} in Prompt.kt")
        animations.append(
            {
                "id": animation_id,
                "title": title,
                "words": words.split("|"),
                "looks": looks[name],
            }
        )
    return animations


def _default_value(raw: str):
    if raw == "true":
        return True
    if raw == "false":
        return False
    if raw == "null":
        return None
    if raw.startswith('"') and raw.endswith('"'):
        return raw[1:-1]
    try:
        return float(raw)
    except ValueError:
        return raw


def extract_fields(spec_source: str, class_name: str) -> list[dict]:
    """The `val` fields of a `data class` in spec/AnimationSpec.kt."""
    block = re.search(
        rf"data class {class_name}\((.*?)\n\)",
        spec_source,
        re.S,
    )
    if block is None:
        return []
    fields = []
    for line in block.group(1).splitlines():
        match = re.match(r"\s*val (\w+): ([^=,\n]+?)\s*(?:=\s*([^,\n]+?))?\s*,?\s*$", line)
        if match is None:
            continue
        name, type_name, raw_default = match.groups()
        default = None if raw_default is None else _default_value(raw_default)
        fields.append({"name": name, "type": type_name, "default": default})
    return fields


def build_catalogue(sources: dict[str, str]) -> dict:
    """Runs the extractors and checks the counts the app is known to have."""
    characters = extract_characters(sources["Rigs.kt"])
    if len(characters) != EXPECTED_CHARACTERS:
        raise ValueError(f"expected {EXPECTED_CHARACTERS} characters, found {len(characters)}")
    stick_moves = extract_stick_moves(sources["Sticker.kt"])
    if len(stick_moves) != EXPECTED_STICK_MOVES:
        raise ValueError(f"expected {EXPECTED_STICK_MOVES} stick-man moves, found {len(stick_moves)}")
    animations = extract_animations(sources["Animations.kt"], sources["Prompt.kt"])
    if len(animations) != EXPECTED_ANIMATIONS:
        raise ValueError(f"expected {EXPECTED_ANIMATIONS} animations, found {len(animations)}")
    return {
        "characters": characters,
        "stickManMoves": stick_moves,
        "animations": animations,
        "styleFields": extract_fields(sources["AnimationSpec.kt"], "TextStyle"),
        "specFields": extract_fields(sources["AnimationSpec.kt"], "AnimationSpec"),
    }


def main(app_root: str) -> int:
    base = Path(app_root) / APP_DIR
    sources = {
        "Rigs.kt": (base / "scene/Rigs.kt").read_text(encoding="utf-8"),
        "Sticker.kt": (base / "spec/Sticker.kt").read_text(encoding="utf-8"),
        "Animations.kt": (base / "scene/Animations.kt").read_text(encoding="utf-8"),
        "Prompt.kt": (base / "ai/Prompt.kt").read_text(encoding="utf-8"),
        "AnimationSpec.kt": (base / "spec/AnimationSpec.kt").read_text(encoding="utf-8"),
    }
    try:
        catalogue = build_catalogue(sources)
    except ValueError as error:
        print(f"catalogue not written: {error}", file=sys.stderr)
        return 1
    OUTPUT.write_text(json.dumps(catalogue, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"wrote {OUTPUT}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]))
