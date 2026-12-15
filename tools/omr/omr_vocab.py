"""Vocabulaire visuel-sémantique et décodeur musical pour le prototype OMR de Fredonne."""

from dataclasses import dataclass
from fractions import Fraction
from typing import Dict, List, Optional, Sequence, Tuple

STEPS: Tuple[str, ...] = ("C", "D", "E", "F", "G", "A", "B")
STEP_TO_ORD: Dict[str, int] = {s: i for i, s in enumerate(STEPS)}
FIFTHS_LINE: Tuple[str, ...] = ("F", "C", "G", "D", "A", "E", "B")

# Position diatonique de la ligne du bas (octave * 7 + step_ordinal), alignée sur core/music/Pitch.kt et Instruments.kt
CLEF_BOTTOM_DIATONIC: Dict[str, int] = {
    "G2": 4 * 7 + STEP_TO_ORD["E"],  # Mi4 (clé de Sol)
    "F4": 2 * 7 + STEP_TO_ORD["G"],  # Sol2 (clé de Fa)
}

TIME_SIGNATURES: Dict[str, Tuple[int, int]] = {
    "2/4": (2, 4),
    "3/4": (3, 4),
    "4/4": (4, 4),
    "6/8": (6, 8),
}

# Durées en fraction de ronde -> (type MusicXML, pointée)
DURATION_SPECS: Dict[str, Tuple[Fraction, str, bool]] = {
    "whole": (Fraction(1, 1), "whole", False),
    "half.": (Fraction(3, 4), "half", True),
    "half": (Fraction(1, 2), "half", False),
    "quarter.": (Fraction(3, 8), "quarter", True),
    "quarter": (Fraction(1, 4), "quarter", False),
    "eighth.": (Fraction(3, 16), "eighth", True),
    "eighth": (Fraction(1, 8), "eighth", False),
    "16th": (Fraction(1, 16), "16th", False),
}

REST_KEYS: Tuple[str, ...] = ("whole", "half", "quarter.", "quarter", "eighth.", "eighth", "16th")
STAFF_STEP_MIN = -6
STAFF_STEP_MAX = 14
FIFTHS_MIN = -5
FIFTHS_MAX = 5

BLANK_TOKEN = "<blank>"
BLANK_ID = 0


def build_vocab() -> List[str]:
    """Construit le vocabulaire ordonné des jetons CTC (0 réservé à <blank>)."""
    tokens: List[str] = [BLANK_TOKEN]
    for clef in ("G2", "F4"):
        tokens.append(f"clef:{clef}")
    for fifths in range(FIFTHS_MIN, FIFTHS_MAX + 1):
        if fifths != 0:
            sign = "+" if fifths > 0 else ""
            tokens.append(f"key:{sign}{fifths}")
    for ts in TIME_SIGNATURES:
        tokens.append(f"time:{ts}")
    tokens.append("barline")
    for acc in ("#", "b", "n"):
        tokens.append(f"vis_acc:{acc}")
    for step in range(STAFF_STEP_MIN, STAFF_STEP_MAX + 1):
        tokens.append(f"staff_step:{step}")
    for dur in DURATION_SPECS:
        tokens.append(f"dur:{dur}")
    for rest in REST_KEYS:
        tokens.append(f"rest:{rest}")
    return tokens


VOCAB: List[str] = build_vocab()
TOKEN_TO_ID: Dict[str, int] = {tok: idx for idx, tok in enumerate(VOCAB)}
ID_TO_TOKEN: Dict[int, str] = {idx: tok for idx, tok in enumerate(VOCAB)}


def key_diatonic_alter(fifths: int, step: str) -> int:
    """Altération portée par l'armure pour un degré diatonique (identique à Key.diatonicAlter)."""
    f = max(-7, min(7, fifths))
    if f > 0:
        return 1 if FIFTHS_LINE.index(step) < f else 0
    if f < 0:
        return -1 if list(reversed(FIFTHS_LINE)).index(step) < -f else 0
    return 0


class MeasureAccidentals:
    """Suivi des altérations accidentelles dans une mesure (identique à StaffHeader.kt)."""

    def __init__(self, fifths: int) -> None:
        self.fifths = fifths
        self._active: Dict[int, int] = {}

    def visible_accidental(self, diatonic: int, step: str, alter: int) -> Optional[str]:
        """Enregistre la hauteur et renvoie '#', 'b', 'n' si un signe doit être imprimé, sinon None."""
        previous = self._active.get(diatonic, key_diatonic_alter(self.fifths, step))
        self._active[diatonic] = alter
        if previous == alter:
            return None
        if alter > 0:
            return "#"
        if alter < 0:
            return "b"
        return "n"

    def resolve_alter(self, diatonic: int, step: str, visible_acc: Optional[str]) -> int:
        """Déduit l'altération réelle à partir d'un éventuel signe visible et de l'état de la mesure."""
        if visible_acc is not None:
            alter = {"#": 1, "b": -1, "n": 0}[visible_acc]
            self._active[diatonic] = alter
            return alter
        return self._active.get(diatonic, key_diatonic_alter(self.fifths, step))


@dataclass(frozen=True)
class DecodedNote:
    step: str
    alter: int
    octave: int
    duration: Fraction

    @property
    def name(self) -> str:
        acc = {1: "#", -1: "b", 0: ""}[self.alter]
        return f"{self.step}{acc}{self.octave}"


@dataclass(frozen=True)
class DecodedRest:
    duration: Fraction


DecodedEvent = Tuple[str, str]  # ("note", "C#4:1/4") ou ("rest", "R:1/4")


@dataclass
class DecodedScore:
    clef: str
    fifths: int
    time_signature: str
    measures: List[List[object]]

    def rhythm_valid_rate(self) -> float:
        if not self.measures:
            return 0.0
        beats, unit = TIME_SIGNATURES.get(self.time_signature, (4, 4))
        expected_len = Fraction(beats, unit)
        valid_measures = sum(
            1
            for m in self.measures
            if sum((ev.duration for ev in m if isinstance(ev, (DecodedNote, DecodedRest))), Fraction(0, 1))
            == expected_len
        )
        return valid_measures / len(self.measures)

    def event_signatures(self) -> List[DecodedEvent]:
        events: List[DecodedEvent] = []
        for measure in self.measures:
            for ev in measure:
                if isinstance(ev, DecodedNote):
                    events.append(("note", f"{ev.name}:{ev.duration}"))
                elif isinstance(ev, DecodedRest):
                    events.append(("rest", f"R:{ev.duration}"))
        return events


def pitch_from_staff_step(clef: str, staff_step: int) -> Tuple[int, str, int]:
    """Renvoie (diatonic, step, octave) depuis le pas vertical sur la portée."""
    bottom = CLEF_BOTTOM_DIATONIC.get(clef, CLEF_BOTTOM_DIATONIC["G2"])
    diatonic = bottom + staff_step
    step = STEPS[diatonic % 7]
    octave = diatonic // 7
    return diatonic, step, octave


def decode_tokens_to_score(tokens: Sequence[str]) -> DecodedScore:
    """Reconstruit une partition structurée à partir d'une séquence de jetons visuels-sémantiques."""
    clef = "G2"
    fifths = 0
    time_sig = "4/4"
    measures: List[List[object]] = []
    current_measure: List[object] = []
    acc_tracker = MeasureAccidentals(fifths)
    pending_acc: Optional[str] = None
    pending_pitch: Optional[Tuple[int, str, int, int]] = None

    for tok in tokens:
        if tok == BLANK_TOKEN:
            continue
        if tok.startswith("clef:"):
            clef = tok.split(":", 1)[1]
        elif tok.startswith("key:"):
            fifths = int(tok.split(":", 1)[1])
            acc_tracker = MeasureAccidentals(fifths)
        elif tok.startswith("time:"):
            candidate = tok.split(":", 1)[1]
            if candidate in TIME_SIGNATURES:
                time_sig = candidate
        elif tok == "barline":
            measures.append(current_measure)
            current_measure = []
            acc_tracker = MeasureAccidentals(fifths)
            pending_acc = None
            pending_pitch = None
        elif tok.startswith("vis_acc:"):
            pending_acc = tok.split(":", 1)[1]
        elif tok.startswith("staff_step:"):
            staff_step = int(tok.split(":", 1)[1])
            diatonic, step, octave = pitch_from_staff_step(clef, staff_step)
            alter = acc_tracker.resolve_alter(diatonic, step, pending_acc)
            pending_pitch = (diatonic, step, alter, octave)
            pending_acc = None
        elif tok.startswith("dur:"):
            dur_key = tok.split(":", 1)[1]
            if dur_key in DURATION_SPECS and pending_pitch is not None:
                _, step, alter, octave = pending_pitch
                dur_frac = DURATION_SPECS[dur_key][0]
                current_measure.append(DecodedNote(step=step, alter=alter, octave=octave, duration=dur_frac))
            pending_pitch = None
            pending_acc = None
        elif tok.startswith("rest:"):
            rest_key = tok.split(":", 1)[1]
            if rest_key in DURATION_SPECS:
                dur_frac = DURATION_SPECS[rest_key][0]
                current_measure.append(DecodedRest(duration=dur_frac))
            pending_pitch = None
            pending_acc = None

    if current_measure:
        measures.append(current_measure)

    return DecodedScore(clef=clef, fifths=fifths, time_signature=time_sig, measures=measures)


def ctc_greedy_decode(frame_ids: Sequence[int]) -> List[str]:
    """Décodage CTC glouton : fusionne les répétitions consécutives et retire <blank>."""
    out: List[str] = []
    prev = BLANK_ID
    for idx in frame_ids:
        if idx != prev and idx != BLANK_ID:
            tok = ID_TO_TOKEN.get(idx)
            if tok is not None:
                out.append(tok)
        prev = idx
    return out


def levenshtein_distance(seq_a: Sequence[object], seq_b: Sequence[object]) -> int:
    """Distance d'édition exacte entre deux séquences."""
    n, m = len(seq_a), len(seq_b)
    if n == 0:
        return m
    if m == 0:
        return n
    prev = list(range(m + 1))
    for i, a in enumerate(seq_a, 1):
        curr = [i] + [0] * m
        for j, b in enumerate(seq_b, 1):
            cost = 0 if a == b else 1
            curr[j] = min(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
        prev = curr
    return prev[m]


def evaluate_prediction(pred_tokens: Sequence[str], target_tokens: Sequence[str]) -> Dict[str, float]:
    """Calcule SER, NER, exactitude d'en-tête (clé/armure/chiffrage) et validité rythmique."""
    sym_dist = levenshtein_distance(pred_tokens, target_tokens)
    sym_len = max(len(target_tokens), 1)
    ser = sym_dist / sym_len

    pred_score = decode_tokens_to_score(pred_tokens)
    target_score = decode_tokens_to_score(target_tokens)
    pred_events = pred_score.event_signatures()
    target_events = target_score.event_signatures()
    ev_dist = levenshtein_distance(pred_events, target_events)
    ev_len = max(len(target_events), 1)
    ner = ev_dist / ev_len

    header_ok = (
        pred_score.clef == target_score.clef
        and pred_score.fifths == target_score.fifths
        and pred_score.time_signature == target_score.time_signature
    )

    rhythm_valid_rate = pred_score.rhythm_valid_rate()

    return {
        "ser": ser,
        "ner": ner,
        "header_ok": 1.0 if header_ok else 0.0,
        "rhythm_valid_rate": rhythm_valid_rate,
        "exact_sequence": 1.0 if list(pred_tokens) == list(target_tokens) else 0.0,
        "exact_notes": 1.0 if pred_events == target_events else 0.0,
    }
