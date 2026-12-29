# Catalogue generator Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a script that reads the Android app's Kotlin source and writes one `catalogue.json` listing every character, stick-man move, animation (with description) and style field.

**Architecture:** A single Python script, `tools/catalogue/gen_catalogue.py`, with one extractor function per source file. Each extractor is a pure function from source text to a list of plain dicts, so it can be tested with small fixture strings. A `main()` reads the real files and writes the JSON. The Rust server reads only the JSON, never Kotlin.

**Tech Stack:** Python 3 (standard library only), pytest for tests.

**Spec:** `docs/superpowers/specs/2026-12-29-text-animation-server-design.md`

## Global Constraints

- Source of truth files are fixed: `scene/Rigs.kt`, `spec/Sticker.kt`, `scene/Animations.kt`, `ai/Prompt.kt`, `spec/AnimationSpec.kt`, all under `app/src/main/java/com/example/textanimation/`.
- Expected counts from the code: 73 characters, 7 stick-man moves, 27 animations.
- Output file: `tools/catalogue/catalogue.json`, UTF-8, 2-space indent, keys in the order shown below.
- Standard library only; no third-party packages in the script.
- The script must fail loudly (non-zero exit, clear message) if a count is not what is expected, so a future change to the app is noticed.

## Review Focus

- A glyph line with a `@` arc token or a `;`-separated stroke list must parse exactly as `Rigs.kt` does; a naive split would break the arcs.
- A punctuation glyph written as `'` or `"` must keep its quote character in JSON, not an empty string.
- An animation whose `words` string contains `|` must be split into separate trigger words, not kept as one.
- A `looks` description with a `when` branch missing must fail the run, not produce an empty description.
- A default style value written as `null` in Kotlin (`backgroundImage`) must become JSON `null`, not the string `"null"`.

## Output shape

```json
{
  "characters": [{"char": "A", "width": 0.70, "strokes": 2}],
  "stickManMoves": [{"id": "wave", "title": "Wave"}],
  "animations": [{"id": "jump", "title": "Jump", "words": ["jump", "jumps", "jumping", "hop"], "looks": "crouches and hops high"}],
  "styleFields": [{"name": "sizeFraction", "type": "Double", "default": 0.12}]
}
```

`strokes` is the number of stroke lists in the glyph line (the `;`-separated parts). `words` is the `|`-separated trigger list. `styleFields` covers the `TextStyle` fields only; the `AnimationSpec` fields (`text`, `acts`, `durationMs`, `scenes`, `typewriter`, `stickers`, `figures`) are listed under `specFields` the same way, with `default` as `null` when the field has no default.

---

### Task 1: Glyph extraction

**Files:**
- Create: `tools/catalogue/gen_catalogue.py`
- Test: `tools/catalogue/test_gen_catalogue.py`

**Interfaces:**
- Produces: `extract_characters(rigs_source: str) -> list[dict]`, each dict `{"char": str, "width": float, "strokes": int}`.

- [ ] **Step 1: Write the failing test**

```python
from gen_catalogue import extract_characters

FIXTURE = '''
private val GLYPHS = """
A|0.70|0,1 0.35,0 0.70,1;0.14,0.62 0.56,0.62
(|0.22|@0.45,0.5,0.45,0.62,122,238
'|0.00|0,0 0,0.20
""".trim()
'''

def test_counts_strokes_and_reads_quote_char():
    chars = extract_characters(FIXTURE)
    assert chars[0] == {"char": "A", "width": 0.70, "strokes": 2}
    assert chars[1] == {"char": "(", "width": 0.22, "strokes": 1}
    assert chars[2]["char"] == "'"
```

- [ ] **Step 2: Run test to verify it fails**

Run: `pytest tools/catalogue/test_gen_catalogue.py::test_counts_strokes_and_reads_quote_char -v`
Expected: FAIL with `ModuleNotFoundError: gen_catalogue`

- [ ] **Step 3: Implement `extract_characters` in `tools/catalogue/gen_catalogue.py`**

Take the text between `GLYPHS = """` and the closing `"""`, split on lines, and for each non-empty line split on `|` into character, width and stroke text. `strokes` is the count of `;`-separated parts. Keep the character exactly as written (one character). Raise `ValueError` if a line does not have three fields.

- [ ] **Step 4: Run test to verify it passes**

Run: `pytest tools/catalogue/test_gen_catalogue.py::test_counts_strokes_and_reads_quote_char -v`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add tools/catalogue/gen_catalogue.py tools/catalogue/test_gen_catalogue.py
git commit -m "add glyph extraction for the catalogue generator"
```

---

### Task 2: Stick-man moves

**Files:**
- Modify: `tools/catalogue/gen_catalogue.py`
- Test: `tools/catalogue/test_gen_catalogue.py`

**Interfaces:**
- Consumes: nothing from Task 1.
- Produces: `extract_stick_moves(sticker_source: str) -> list[dict]`, each `{"id": str, "title": str}`. The `id` is the enum name lowercased, matching `StickMove.id`.

- [ ] **Step 1: Write the failing test**

```python
from gen_catalogue import extract_stick_moves

def test_reads_enum_entries_with_titles():
    src = 'enum class StickMove(val title: String) {\n    WAVE("Wave"), DANCE("Dance"), SIT("Sit")\n}'
    assert extract_stick_moves(src) == [
        {"id": "wave", "title": "Wave"},
        {"id": "dance", "title": "Dance"},
        {"id": "sit", "title": "Sit"},
    ]
```

- [ ] **Step 2: Run test to verify it fails**

Run: `pytest tools/catalogue/test_gen_catalogue.py::test_reads_enum_entries_with_titles -v`
Expected: FAIL with `ImportError` for `extract_stick_moves`

- [ ] **Step 3: Implement `extract_stick_moves`**

Regex over the enum body for `NAME("Title")`. Lowercase the name for `id`.

- [ ] **Step 4: Run test to verify it passes**

Run: `pytest tools/catalogue/test_gen_catalogue.py::test_reads_enum_entries_with_titles -v`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add tools/catalogue/gen_catalogue.py tools/catalogue/test_gen_catalogue.py
git commit -m "add stick-man move extraction"
```

---

### Task 3: Animations with descriptions

**Files:**
- Modify: `tools/catalogue/gen_catalogue.py`
- Test: `tools/catalogue/test_gen_catalogue.py`

**Interfaces:**
- Consumes: nothing from Tasks 1–2.
- Produces: `extract_animations(animations_source: str, prompt_source: str) -> list[dict]`, each `{"id": str, "title": str, "words": list[str], "looks": str}`. Raises `ValueError` if the enum has 27 entries is not met (the count is checked in `main`, not here).

- [ ] **Step 1: Write the failing test**

```python
from gen_catalogue import extract_animations

ANIM = '''enum class Animation(
    val id: String,
    val title: String,
    private val words: String,
    private val motion: Actor.(Float) -> Unit,
) {
    JUMP("jump", "Jump", "jump|jumps|jumping|hop", Actor::jump),
    SLIM("slim", "Slim", "slim|thin", Actor::slim);
'''
PROMPT = '''private val Animation.looks: String
    get() = when (this) {
        Animation.JUMP -> "crouches and hops high"
        Animation.SLIM -> "squeezes thin"
    }'''

def test_reads_id_title_words_and_looks():
    anims = extract_animations(ANIM, PROMPT)
    assert anims[0] == {
        "id": "jump", "title": "Jump",
        "words": ["jump", "jumps", "jumping", "hop"],
        "looks": "crouches and hops high",
    }
    assert anims[1]["words"] == ["slim", "thin"]

def test_missing_looks_fails_loudly():
    import pytest
    with pytest.raises(ValueError):
        extract_animations(ANIM, PROMPT.replace('Animation.SLIM -> "squeezes thin"', ""))
```

- [ ] **Step 2: Run test to verify it fails**

Run: `pytest tools/catalogue/test_gen_catalogue.py -k animations -v`
Expected: FAIL with `ImportError`

- [ ] **Step 3: Implement `extract_animations`**

Match each enum entry `NAME("id", "Title", "words", ...)`. Split `words` on `|`. Find the `when` arm `Animation.NAME -> "..."` in the prompt source for `looks`; raise `ValueError` naming the animation if it is missing.

- [ ] **Step 4: Run test to verify it passes**

Run: `pytest tools/catalogue/test_gen_catalogue.py -k animations -v`
Expected: PASS (both tests)

- [ ] **Step 5: Commit**

```bash
git add tools/catalogue/gen_catalogue.py tools/catalogue/test_gen_catalogue.py
git commit -m "add animation extraction with descriptions"
```

---

### Task 4: Style and spec fields

**Files:**
- Modify: `tools/catalogue/gen_catalogue.py`
- Test: `tools/catalogue/test_gen_catalogue.py`

**Interfaces:**
- Consumes: nothing from earlier tasks.
- Produces: `extract_fields(spec_source: str, class_name: str) -> list[dict]`, each `{"name": str, "type": str, "default": object}`. `default` is a float, a string, `None` (for `null`), or `None` when the field has no default. Used with `"TextStyle"` for `styleFields` and `"AnimationSpec"` for `specFields`.

- [ ] **Step 1: Write the failing test**

```python
from gen_catalogue import extract_fields

SPEC = '''data class TextStyle(
    val sizeFraction: Double = 0.12,
    val color: String = "#000000",
    val backgroundImage: String? = null,
)
data class AnimationSpec(
    val text: String,
    val typewriter: Boolean = false,
)'''

def test_style_fields_with_defaults():
    assert extract_fields(SPEC, "TextStyle") == [
        {"name": "sizeFraction", "type": "Double", "default": 0.12},
        {"name": "color", "type": "String", "default": "#000000"},
        {"name": "backgroundImage", "type": "String?", "default": None},
    ]

def test_spec_field_without_default():
    fields = extract_fields(SPEC, "AnimationSpec")
    assert fields[0] == {"name": "text", "type": "String", "default": None}
    assert fields[1] == {"name": "typewriter", "type": "Boolean", "default": False}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `pytest tools/catalogue/test_gen_catalogue.py -k fields -v`
Expected: FAIL with `ImportError`

- [ ] **Step 3: Implement `extract_fields`**

Find the `data class <class_name>(` block, read until its closing `)`. For each `val name: Type [= default]` line, convert the default: `true`/`false` to booleans, `null` to `None`, quoted text to a string, numbers to float, anything else left as the raw text so the test catches it later.

- [ ] **Step 4: Run test to verify it passes**

Run: `pytest tools/catalogue/test_gen_catalogue.py -k fields -v`
Expected: PASS (both tests)

- [ ] **Step 5: Commit**

```bash
git add tools/catalogue/gen_catalogue.py tools/catalogue/test_gen_catalogue.py
git commit -m "add style and spec field extraction"
```

---

### Task 5: Assemble, check counts, write catalogue.json

**Files:**
- Modify: `tools/catalogue/gen_catalogue.py`
- Test: `tools/catalogue/test_gen_catalogue.py`
- Create (generated): `tools/catalogue/catalogue.json`

**Interfaces:**
- Consumes: `extract_characters` (Task 1), `extract_stick_moves` (Task 2), `extract_animations` (Task 3), `extract_fields` (Task 4).
- Produces: `build_catalogue(sources: dict[str, str]) -> dict` and `main(app_root: str) -> int`. `sources` keys are the five file names. `build_catalogue` raises `ValueError` unless there are 73 characters, 7 stick-man moves and 27 animations.

- [ ] **Step 1: Write the failing test**

```python
import pytest
from gen_catalogue import build_catalogue

def test_wrong_count_fails():
    with pytest.raises(ValueError, match="characters"):
        build_catalogue({"Rigs.kt": 'GLYPHS = """\nA|0.7|0,1\n""".trim()', "Sticker.kt": "", "Animations.kt": "", "Prompt.kt": "", "AnimationSpec.kt": ""})
```

- [ ] **Step 2: Run test to verify it fails**

Run: `pytest tools/catalogue/test_gen_catalogue.py::test_wrong_count_fails -v`
Expected: FAIL with `ImportError` for `build_catalogue`

- [ ] **Step 3: Implement `build_catalogue` and `main`**

`build_catalogue` runs the four extractors, checks the three counts, and returns the dict in the output shape above. `main(app_root)` reads the five files from `app/src/main/java/com/example/textanimation/` under `app_root`, calls `build_catalogue`, and writes `tools/catalogue/catalogue.json` with `json.dump(indent=2, ensure_ascii=False)`. Add `if __name__ == "__main__": sys.exit(main(sys.argv[1]))`.

- [ ] **Step 4: Run test to verify it passes**

Run: `pytest tools/catalogue/ -v`
Expected: all tests PASS

- [ ] **Step 5: Run against the real source and check the counts**

Run: `python tools/catalogue/gen_catalogue.py /home/dinesh/AndroidStudioProjects/TextAnimation`
Expected: exit 0, and `tools/catalogue/catalogue.json` contains 73 characters, 7 stickManMoves, 27 animations.

- [ ] **Step 6: Commit**

```bash
git add tools/catalogue/gen_catalogue.py tools/catalogue/test_gen_catalogue.py tools/catalogue/catalogue.json
git commit -m "generate the catalogue from the app source"
```

---

## Self-review notes

- Spec coverage: characters, stick-man moves, animations with descriptions, style fields, and the generated JSON are each a task. The server itself, the APIs and the job queue are separate plans, as the spec places them outside this one.
- Type names match across tasks: each extractor returns plain dicts, and `build_catalogue` consumes exactly those.
- The test for Task 5 uses a stub with one glyph, so it fails on the character count before reaching the other files.
