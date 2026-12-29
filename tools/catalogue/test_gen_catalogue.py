import pytest

from gen_catalogue import (
    build_catalogue,
    extract_animations,
    extract_characters,
    extract_fields,
    extract_stick_moves,
)

# Task 1: glyphs

GLYPH_FIXTURE = '''
private val GLYPHS = """
A|0.70|0,1 0.35,0 0.70,1;0.14,0.62 0.56,0.62
(|0.22|@0.45,0.5,0.45,0.62,122,238
'|0.00|0,0 0,0.20
""".trim()
'''


def test_counts_strokes_and_reads_quote_char():
    chars = extract_characters(GLYPH_FIXTURE)
    assert chars[0] == {"char": "A", "width": 0.70, "strokes": 2}
    assert chars[1] == {"char": "(", "width": 0.22, "strokes": 1}
    assert chars[2]["char"] == "'"


def test_glyph_line_without_three_fields_fails():
    with pytest.raises(ValueError):
        extract_characters('GLYPHS = """\nA|0.7\n""".trim()')


# Task 2: stick-man moves

def test_reads_enum_entries_with_titles():
    src = 'enum class StickMove(val title: String) {\n    WAVE("Wave"), DANCE("Dance"), SIT("Sit")\n}'
    assert extract_stick_moves(src) == [
        {"id": "wave", "title": "Wave"},
        {"id": "dance", "title": "Dance"},
        {"id": "sit", "title": "Sit"},
    ]


# Task 3: animations

ANIM_FIXTURE = '''enum class Animation(
    val id: String,
    val title: String,
    private val words: String,
    private val motion: Actor.(Float) -> Unit,
) {
    JUMP("jump", "Jump", "jump|jumps|jumping|hop", Actor::jump),
    SLIM("slim", "Slim", "slim|thin", Actor::slim);
'''

PROMPT_FIXTURE = '''private val Animation.looks: String
    get() = when (this) {
        Animation.JUMP -> "crouches and hops high"
        Animation.SLIM -> "squeezes thin"
    }'''


def test_reads_id_title_words_and_looks():
    anims = extract_animations(ANIM_FIXTURE, PROMPT_FIXTURE)
    assert anims[0] == {
        "id": "jump",
        "title": "Jump",
        "words": ["jump", "jumps", "jumping", "hop"],
        "looks": "crouches and hops high",
    }
    assert anims[1]["words"] == ["slim", "thin"]


def test_missing_looks_fails_loudly():
    with pytest.raises(ValueError):
        extract_animations(ANIM_FIXTURE, PROMPT_FIXTURE.replace('Animation.SLIM -> "squeezes thin"', ""))


# Task 4: fields

SPEC_FIXTURE = '''data class TextStyle(
    val sizeFraction: Double = 0.12,
    val color: String = "#000000",
    val backgroundImage: String? = null,
)
data class AnimationSpec(
    val text: String,
    val typewriter: Boolean = false,
)'''


def test_style_fields_with_defaults():
    assert extract_fields(SPEC_FIXTURE, "TextStyle") == [
        {"name": "sizeFraction", "type": "Double", "default": 0.12},
        {"name": "color", "type": "String", "default": "#000000"},
        {"name": "backgroundImage", "type": "String?", "default": None},
    ]


def test_spec_field_without_default_and_boolean():
    fields = extract_fields(SPEC_FIXTURE, "AnimationSpec")
    assert fields[0] == {"name": "text", "type": "String", "default": None}
    assert fields[1] == {"name": "typewriter", "type": "Boolean", "default": False}


# Task 5: assemble

def test_wrong_count_fails():
    with pytest.raises(ValueError, match="characters"):
        build_catalogue(
            {
                "Rigs.kt": 'GLYPHS = """\nA|0.7|0,1\n""".trim()',
                "Sticker.kt": "",
                "Animations.kt": "",
                "Prompt.kt": "",
                "AnimationSpec.kt": "",
            }
        )
