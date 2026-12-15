"""Générateur de portées monophoniques synthétiques (MusicXML + jetons OMR alignés)."""

from fractions import Fraction
import random
from typing import Dict, List, Optional, Sequence, Tuple
import xml.sax.saxutils as xml_escape

from omr_vocab import (
    CLEF_BOTTOM_DIATONIC,
    DURATION_SPECS,
    FIFTHS_MAX,
    FIFTHS_MIN,
    MeasureAccidentals,
    STEPS,
    TIME_SIGNATURES,
    key_diatonic_alter,
)

DIVISIONS = 48  # 1 ronde = 4 * 48 = 192 unités ; toutes les durées jusqu'à 1/16 pointée sont entières.

ACCIDENTAL_XML = {
    "#": "sharp",
    "b": "flat",
    "n": "natural",
}

# Motifs rythmiques exacts par temps (ou groupe de temps) pour éviter des mesures mal groupées
SIMPLE_BEAT_PATTERNS: Tuple[Tuple[str, ...], ...] = (
    ("quarter",),
    ("quarter",),
    ("eighth", "eighth"),
    ("eighth", "eighth"),
    ("eighth.", "16th"),
    ("16th", "16th", "16th", "16th"),
    ("eighth", "16th", "16th"),
)

COMPOUND_BEAT_PATTERNS: Tuple[Tuple[str, ...], ...] = (
    ("quarter.",),
    ("quarter", "eighth"),
    ("eighth", "eighth", "eighth"),
    ("eighth", "quarter"),
)


def _fill_measure_durations(time_sig: str, rng: random.Random) -> List[Tuple[bool, str]]:
    """Construit une liste d'événements (is_rest, dur_key) dont la somme vaut exactement la mesure."""
    beats, unit = TIME_SIGNATURES[time_sig]
    measure_len = Fraction(beats, unit)

    if time_sig == "6/8":
        seq: List[Tuple[bool, str]] = []
        for _ in range(2):
            if rng.random() < 0.08:
                seq.append((True, "quarter."))
            else:
                pat = rng.choice(COMPOUND_BEAT_PATTERNS)
                for d in pat:
                    is_rest = d == "eighth" and rng.random() < 0.08
                    seq.append((is_rest, d))
        return seq

    # Mesures simples (2/4, 3/4, 4/4)
    if time_sig == "4/4" and rng.random() < 0.05:
        return [(rng.random() < 0.25, "whole")]

    events: List[Tuple[bool, str]] = []
    remaining_beats = beats

    while remaining_beats > 0:
        if remaining_beats >= 3 and rng.random() < 0.14:
            events.append((False, "half."))
            remaining_beats -= 3
        elif remaining_beats >= 2 and rng.random() < 0.28:
            is_rest = rng.random() < 0.12
            events.append((is_rest, "half"))
            remaining_beats -= 2
        elif remaining_beats >= 2 and rng.random() < 0.14:
            events.append((False, "quarter."))
            events.append((False, "eighth"))
            remaining_beats -= 2
        else:
            if rng.random() < 0.10:
                events.append((True, "quarter"))
            else:
                pat = rng.choice(SIMPLE_BEAT_PATTERNS)
                for d in pat:
                    is_rest = d in ("quarter", "eighth") and rng.random() < 0.06
                    events.append((is_rest, d))
            remaining_beats -= 1

    total = sum((DURATION_SPECS[d][0] for _, d in events), Fraction(0, 1))
    assert total == measure_len, f"Durée invalide {total} != {measure_len}"
    return events


def serialize_monophonic_measures(
    clef: str,
    fifths: int,
    time_sig: str,
    measures_events: Sequence[Sequence[Tuple[bool, str, str, int, int]]],
) -> Tuple[str, List[str], Dict[str, object]]:
    """
    Sérialise une séquence de mesures monophoniques en `(musicxml_str, tokens, metadata)`.

    Chaque événement d'une mesure est `(is_rest, dur_key, step, alter, octave)`.
    """
    beats, unit = TIME_SIGNATURES[time_sig]
    bottom_diatonic = CLEF_BOTTOM_DIATONIC[clef]
    tokens: List[str] = [f"clef:{clef}"]
    if fifths != 0:
        sign = "+" if fifths > 0 else ""
        tokens.append(f"key:{sign}{fifths}")
    tokens.append(f"time:{time_sig}")

    xml_lines: List[str] = [
        '<?xml version="1.0" encoding="UTF-8"?>',
        '<score-partwise version="4.0">',
        '  <part-list>',
        '    <score-part id="P1"><part-name></part-name></score-part>',
        '  </part-list>',
        '  <part id="P1">',
    ]

    clef_sign, clef_line = ("G", 2) if clef == "G2" else ("F", 4)
    note_count = 0
    rest_count = 0
    num_measures = len(measures_events)

    for m_idx, events in enumerate(measures_events):
        xml_lines.append(f'    <measure number="{m_idx + 1}">')
        if m_idx == 0:
            xml_lines.extend([
                "      <attributes>",
                f"        <divisions>{DIVISIONS}</divisions>",
                "        <key>",
                f"          <fifths>{fifths}</fifths>",
                "          <mode>major</mode>",
                "        </key>",
                "        <time>",
                f"          <beats>{beats}</beats>",
                f"          <beat-type>{unit}</beat-type>",
                "        </time>",
                "        <clef>",
                f"          <sign>{clef_sign}</sign>",
                f"          <line>{clef_line}</line>",
                "        </clef>",
                "      </attributes>",
            ])

        acc_tracker = MeasureAccidentals(fifths)
        for is_rest, dur_key, step, alter, octave in events:
            dur_frac, xml_type, is_dotted = DURATION_SPECS[dur_key]
            dur_units = int(dur_frac * 4 * DIVISIONS)

            xml_lines.append("      <note>")
            if is_rest:
                rest_count += 1
                tokens.append(f"rest:{dur_key}")
                xml_lines.append("        <rest/>")
                xml_lines.append(f"        <duration>{dur_units}</duration>")
                xml_lines.append(f"        <type>{xml_type}</type>")
                if is_dotted:
                    xml_lines.append("        <dot/>")
            else:
                note_count += 1
                diatonic = octave * 7 + STEPS.index(step)
                staff_step = diatonic - bottom_diatonic
                vis_acc = acc_tracker.visible_accidental(diatonic, step, alter)
                if vis_acc is not None:
                    tokens.append(f"vis_acc:{vis_acc}")
                tokens.append(f"staff_step:{staff_step}")
                tokens.append(f"dur:{dur_key}")

                xml_lines.append("        <pitch>")
                xml_lines.append(f"          <step>{step}</step>")
                if alter != 0:
                    xml_lines.append(f"          <alter>{alter}</alter>")
                xml_lines.append(f"          <octave>{octave}</octave>")
                xml_lines.append("        </pitch>")
                xml_lines.append(f"        <duration>{dur_units}</duration>")
                xml_lines.append(f"        <type>{xml_type}</type>")
                if is_dotted:
                    xml_lines.append("        <dot/>")
                if vis_acc is not None:
                    xml_lines.append(f"        <accidental>{ACCIDENTAL_XML[vis_acc]}</accidental>")

            xml_lines.append("      </note>")

        if m_idx == num_measures - 1:
            xml_lines.append('      <barline location="right"><bar-style>light-heavy</bar-style></barline>')
        xml_lines.append("    </measure>")
        tokens.append("barline")

    xml_lines.extend([
        "  </part>",
        "</score-partwise>",
    ])
    metadata = {
        "clef": clef,
        "fifths": fifths,
        "time_signature": time_sig,
        "num_measures": num_measures,
        "note_count": note_count,
        "rest_count": rest_count,
    }
    return "\n".join(xml_lines), tokens, metadata


def generate_synthetic_score(
    seed: Optional[int] = None,
    min_measures: int = 2,
    max_measures: int = 4,
) -> Tuple[str, List[str], Dict[str, object]]:
    """
    Génère une portée monophonique aléatoire réaliste.

    Retourne `(musicxml_str, tokens, metadata)`.
    """
    rng = random.Random(seed)
    clef = rng.choice(("G2", "F4"))
    fifths = rng.choices(
        population=list(range(FIFTHS_MIN, FIFTHS_MAX + 1)),
        weights=[1, 2, 3, 4, 5, 8, 5, 4, 3, 2, 1],
        k=1,
    )[0]
    time_sig = rng.choice(("2/4", "3/4", "4/4", "6/8"))
    num_measures = rng.randint(min_measures, max_measures)

    bottom_diatonic = CLEF_BOTTOM_DIATONIC[clef]
    staff_step = rng.randint(1, 7)

    measures_events: List[List[Tuple[bool, str, str, int, int]]] = []
    for _ in range(num_measures):
        raw_events = _fill_measure_durations(time_sig, rng)
        ev_list: List[Tuple[bool, str, str, int, int]] = []
        for is_rest, dur_key in raw_events:
            if is_rest:
                ev_list.append((True, dur_key, "C", 0, 4))
            else:
                delta = rng.choices(
                    population=[-4, -3, -2, -1, 0, 1, 2, 3, 4],
                    weights=[1, 2, 4, 8, 3, 8, 4, 2, 1],
                    k=1,
                )[0]
                staff_step = max(-4, min(12, staff_step + delta))
                diatonic = bottom_diatonic + staff_step
                step = STEPS[diatonic % 7]
                octave = diatonic // 7
                alter = key_diatonic_alter(fifths, step)
                if rng.random() < 0.12:
                    alter = rng.choice((-1, 0, 1))
                ev_list.append((False, dur_key, step, alter, octave))
        measures_events.append(ev_list)

    return serialize_monophonic_measures(clef, fifths, time_sig, measures_events)


def format_tokens(tokens: Sequence[str]) -> str:
    return xml_escape.escape(" ".join(tokens))
